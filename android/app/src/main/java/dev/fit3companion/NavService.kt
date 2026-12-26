package dev.fit3companion

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import java.util.concurrent.Executors

/** A fixed demo scene (a left turn in 350 m), to check the watch link without a route. */
object TestScene {
    fun build(): Scene {
        val pts = listOf(LatLng(-7.800, 110.360), LatLng(-7.805, 110.360), LatLng(-7.805, 110.365), LatLng(-7.810, 110.370))
        val r = Route(pts, listOf(Step(555.0, "turn", "left", 0, Str.testRoad)), 600.0)
        return SceneBuilder.nav(r, 200.0, r.bearingAt(200.0), r.steps[0], System.currentTimeMillis())
    }
}

/** What the screen shows; updated by the service, read by MainActivity. */
object NavState {
    @Volatile var destination: Place? = null
    @Volatile var simulate = false
    @Volatile var running = false
    @Volatile var status = Str.ready
    @Volatile var link = Str.linkNone
    @Volatile var lastFix: LatLng? = null
    @Volatile var accuracy: Int? = null   // metres, of the fix in use
    @Volatile var google = false          // Google Maps mode: directions from its notification (GoogleNav.kt)
    @Volatile var gmaps: GMaps? = null    // the latest Google Maps instruction
    @Volatile var gmapsEnded = 0L
    @Volatile var onGmaps: (() -> Unit)? = null
    var listener: (() -> Unit)? = null
    private val main = Handler(Looper.getMainLooper())
    fun changed() = main.post { listener?.invoke() }
}

/**
 * Foreground service for one trip: GPS (or a simulated drive), the route, and a scene for the watch every ~2 s.
 * Keeps running with the phone's screen off.
 */
class NavService : Service(), LocationListener {
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private lateinit var link: FitLink
    private var wake: PowerManager.WakeLock? = null

    private var route: Route? = null
    private var s = 0.0                  // metres along the route
    private var index = -1               // segment of the last fix
    private var offRoute = 0
    private var rerouting = false
    private var lastReroute = 0L
    private var seq = System.currentTimeMillis() / 1000
    private var vibSeq = 0
    private var warnedFor = -1.0         // startS of the step we last buzzed for (one buzz at 150 m)
    private var lastScene = 0L
    private var arrived = false
    private var lastPushed: Scene? = null
    private var lastPushAt = 0L
    private var fix: LatLng? = null       // the real GPS position (null in the simulation: then it is on the route)
    private var joinS = -1.0             // nearest point of the route to the fix, metres along it
    private var gpsHeading: Double? = null

    /** Resends the last scene every 4 s even when nothing moves (no GPS fix indoors, phone in a pocket),
     *  so the watch knows the phone is still there and keeps its screen on. */
    private val heartbeat = object : Runnable {
        override fun run() {
            if (!NavState.running) return
            if (System.currentTimeMillis() - lastPushAt >= 3500) {
                val sc = lastPushed ?: if (route == null) SceneBuilder.idle(Str.waitGps, Str.waitGpsBody) else null
                if (sc != null) { sc.vibId = 0; push(sc) }
            }
            main.postDelayed(this, 4000)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        link = FitLink(this) { NavState.link = it; NavState.changed(); main.post { if (NavState.running && lastText.isNotEmpty()) updateNotification(lastText) } }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stopSelf(); return START_NOT_STICKY }
        if (Prefs.google(this)) {
            if (NavState.destination == null) stopSelf() else startGoogle()   // Google mode needs a shared place
            return START_NOT_STICKY
        }
        val dest = NavState.destination ?: run { stopSelf(); return START_NOT_STICKY }
        startInForeground(Str.routingTo(dest.name.take(40)))
        if (NavState.running) return START_NOT_STICKY
        NavState.running = true
        wake = (getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "fit3companion:nav").apply { acquire(6 * 3600_000L) }
        status(Str.routingDots)
        push(SceneBuilder.idle(Str.routing, dest.name.take(27)))
        if (NavState.simulate) startSimulation(dest) else startGps()
        main.postDelayed(heartbeat, 4000)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        NavState.running = false
        NavState.accuracy = null
        NavState.onGmaps = null
        main.removeCallbacksAndMessages(null)
        try { (getSystemService(Context.LOCATION_SERVICE) as LocationManager).removeUpdates(this) } catch (_: Exception) {}
        push(SceneBuilder.idle(Str.finished, Str.finishedBody))
        main.postDelayed({ link.close() }, 4000)
        io.shutdown()
        wake?.let { if (it.isHeld) it.release() }
        status(Str.stopped)
        super.onDestroy()
    }

    // ---- location ----

    @SuppressLint("MissingPermission")
    private fun startGps() {
        val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        try {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, this, Looper.getMainLooper())
            // Android 12+: the fused provider adds Wi-Fi and cell positions, much better between buildings
            if (Build.VERSION.SDK_INT >= 31 && lm.allProviders.contains(LocationManager.FUSED_PROVIDER)) {
                lm.requestLocationUpdates(LocationManager.FUSED_PROVIDER, 1000L, 0f, this, Looper.getMainLooper())
            }
            lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)?.let { onLocationChanged(it) }
        } catch (e: SecurityException) {
            status(Str.noLocationPermission); stopSelf()
        }
    }

    private var lastLoc: Location? = null

    /** two providers report: keep a fix unless it is clearly worse than the last one and that one is still fresh */
    private fun better(loc: Location): Boolean {
        val last = lastLoc ?: return true
        val age = (loc.elapsedRealtimeNanos - last.elapsedRealtimeNanos) / 1_000_000L
        if (age < 0) return false                                   // older than what we have
        if (loc.hasAccuracy() && loc.accuracy > 100f && age < 10_000) return false
        return age > 3000 || !last.hasAccuracy() || (loc.hasAccuracy() && loc.accuracy <= last.accuracy + 5f)
    }

    override fun onLocationChanged(loc: Location) {
        if (!better(loc)) return
        lastLoc = loc
        if (loc.hasAccuracy()) NavState.accuracy = loc.accuracy.toInt()
        val p = LatLng(loc.latitude, loc.longitude)
        if (googleMode) {
            NavState.lastFix = p
            fix = p
            if (loc.hasBearing() && loc.hasSpeed() && loc.speed > 1.5f) gpsHeading = loc.bearing.toDouble()
            if (trail.isEmpty() || Geo.distance(trail.last(), p) > 5) { trail.add(p); if (trail.size > 300) trail.removeAt(0) }
            if (!ownRoute()) { onGoogle(); return }
            // a destination with a known point: our own route is drawn on the map, Google gives the directions
        }
        NavState.lastFix = p
        val r = route
        if (r == null) { if (!rerouting) fetchRoute(p); return }
        val (along, off) = r.locate(p, index) ?: return
        fix = p
        joinS = along
        if (loc.hasBearing() && loc.hasSpeed() && loc.speed > 1.5f) gpsHeading = loc.bearing.toDouble()
        val nearEnd = r.total - s < 60          // walking from the end of the road to the place: not lost
        if (off > 45 && loc.accuracy < 35 && !nearEnd) {
            offRoute++
            if (offRoute >= 3 && System.currentTimeMillis() - lastReroute > 15000) { fetchRoute(p); return }
        } else {
            offRoute = 0
            s = maxOf(s - 20, along) // never jump far back because of GPS noise
            index = r.pointAt(s).second
        }
        onProgress()
    }

    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {}
    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) { status(Str.gpsOff) }

    private fun fetchRoute(from: LatLng) {
        val dest = NavState.destination ?: return
        rerouting = true
        lastReroute = System.currentTimeMillis()
        status(if (route == null) Str.routingDots else Str.reroutingDots)
        io.execute {
            try {
                val r = Route.fetch(from, dest.pos)
                main.post {
                    route = r; s = 0.0; index = -1; offRoute = 0; rerouting = false; warnedFor = -1.0; joinS = -1.0
                    r.locate(from, -1)?.let { s = it.first; index = r.pointAt(s).second }
                    status(Str.routeSummary(SceneBuilder.formatDistance(r.total), (r.durationS / 60).toInt()))
                    onProgress(force = true)
                }
            } catch (e: Exception) {
                main.post { rerouting = false; status(Str.routeFailed(e.message)) }
            }
        }
    }

    // ---- simulated drive (testing at a desk): starts at the last GPS fix, 12 m/s along the route ----

    private fun startSimulation(dest: Place) {
        val start = NavState.lastFix ?: lastKnown() ?: LatLng(dest.pos.lat + 0.02, dest.pos.lng - 0.02)
        rerouting = true
        io.execute {
            try {
                val r = Route.fetch(start, dest.pos)
                main.post {
                    route = r; s = 0.0; index = 0; rerouting = false
                    status(Str.simRoute(SceneBuilder.formatDistance(r.total)))
                    tickSimulation()
                }
            } catch (e: Exception) {
                main.post { status(Str.routeFailed(e.message)) }
            }
        }
    }

    private fun tickSimulation() {
        val r = route ?: return
        if (!NavState.running) return
        s = minOf(r.total, s + 12.0)
        index = r.pointAt(s).second
        NavState.lastFix = r.pointAt(s).first
        onProgress()
        if (!arrived) main.postDelayed({ tickSimulation() }, 1000)
    }

    @SuppressLint("MissingPermission")
    private fun lastKnown(): LatLng? = try {
        (getSystemService(Context.LOCATION_SERVICE) as LocationManager).getLastKnownLocation(LocationManager.GPS_PROVIDER)
            ?.let { LatLng(it.latitude, it.longitude) }
    } catch (_: SecurityException) { null }

    // ---- Google Maps mode: Google gives the directions, GPS only draws your trail and the way you face ----

    private var googleMode = false
    private val trail = ArrayList<LatLng>()
    private var gWarned = ""             // the instruction we last buzzed for
    private var gArrived = false
    private var gSeen = false

    /**
     * Draw our own route line only when we know the place's real point. A place shared without coordinates that
     * Google's geocoder could not place either is only approximate: a line to it would be a made-up route, so Google
     * finds the place itself and the watch shows its directions with your trail.
     */
    private fun ownRoute() = NavState.destination?.approx == false

    private fun startGoogle() {
        startInForeground(Str.googleWaiting)
        if (NavState.running) return
        NavState.running = true
        googleMode = true
        wake = (getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "fit3companion:nav").apply { acquire(6 * 3600_000L) }
        NavState.onGmaps = { main.post { onGoogle(force = true) } }
        NavState.destination?.let { push(SceneBuilder.idle(Str.routing, it.name.take(27))) }
        status(Str.googleWaiting)
        startGps()
        onGoogle(force = true)
        main.postDelayed(heartbeat, 4000)
    }

    private fun onGoogle(force: Boolean = false) {
        if (!googleMode || !NavState.running) return
        if (ownRoute()) {
            if (route != null) onProgress(force = true)
            return
        }
        val g = NavState.gmaps
        val now = System.currentTimeMillis()
        if (g == null) {
            // no navigation in Google Maps (yet, or any more)
            val ended = gSeen && now - NavState.gmapsEnded < 60_000
            if (force || lastPushed == null) {
                push(if (ended) SceneBuilder.idle(Str.finished, Str.googleStartAgain) else SceneBuilder.idle(Str.googleTitle, Str.googleStart).also { it.keepAwake = true })
                status(if (ended) Str.finished else Str.googleWaiting)
                updateNotification(if (ended) Str.finished else Str.googleWaiting)
            }
            return
        }
        gSeen = true
        var buzz = 0
        val key = g.arrow.name + g.road
        if (!g.arrived && g.metres != null && g.metres < 150 && key != gWarned) { gWarned = key; buzz = 1 }
        if (g.arrived && !gArrived) { gArrived = true; buzz = 4 }
        if (!g.arrived) gArrived = false
        if (!force && buzz == 0 && now - lastScene < 2000) return
        lastScene = now
        val heading = gpsHeading ?: 0.0
        val scene = SceneBuilder.google(g, trail, fix, heading)
        if (buzz != 0) { vibSeq = (vibSeq + 1) and 0xFF; scene.vibId = buzz }
        scene.vibSeq = vibSeq
        push(scene)
        val text = if (g.arrived) Str.arrived else listOf(g.distance, g.road).filter { it.isNotBlank() }.joinToString(" · ")
        status(text)
        updateNotification(text)
    }

    // ---- scenes ----

    private fun onProgress(force: Boolean = false) {
        val r = route ?: return
        val step = r.nextStep(s)
        val dist = (step?.startS ?: r.total) - s
        var buzz = 0
        if (step != null && step.type != "arrive" && dist < 150 && warnedFor != step.startS) { warnedFor = step.startS; buzz = 1 }
        val g = if (googleMode) NavState.gmaps?.takeIf { System.currentTimeMillis() - it.at < 60_000 } else null
        if (g != null) {
            buzz = 0
            val key = g.arrow.name + g.road
            if (!g.arrived && g.metres != null && g.metres < 150 && key != gWarned) { gWarned = key; buzz = 1 }
        }
        // arrived: near the place itself; the end of the route only counts if the place is right there
        val pos = fix ?: r.pointAt(s).first
        val target = r.target
        val gap = if (target == null) 0.0 else Geo.distance(r.points.last(), target)
        val atRouteEnd = r.total - s < 25
        val lastLeg = atRouteEnd && gap > 30 && !NavState.simulate
        if (!arrived && ((target != null && Geo.distance(pos, target) < 30) || (atRouteEnd && !lastLeg) || g?.arrived == true)) { arrived = true; buzz = 4 }
        val now = System.currentTimeMillis()
        if (!force && buzz == 0 && now - lastScene < 2000) return
        lastScene = now
        val scene = if (arrived) SceneBuilder.idle(Str.arrived, NavState.destination?.name?.take(27) ?: "")
        else SceneBuilder.nav(r, s, gpsHeading ?: r.bearingAt(s), step, now, fix, if (joinS >= 0) joinS else null, lastLeg, g)
        if (buzz != 0) { vibSeq = (vibSeq + 1) and 0xFF; scene.vibId = buzz }
        scene.vibSeq = vibSeq
        push(scene)
        val text = when {
            arrived -> Str.arrived
            g != null -> listOf(g.distance, g.road).filter { it.isNotBlank() }.joinToString(" · ")
            lastLeg && target != null -> Str.inDistance(Str.lastLeg, SceneBuilder.formatDistance(Geo.distance(pos, target)))
            else -> Str.inDistance(step?.let { Maneuver.text(it) } ?: Str.destination, SceneBuilder.formatDistance(dist))
        }
        status(text)
        updateNotification(text)
        if (arrived) main.postDelayed({ stopSelf() }, 15000)
    }

    private fun push(scene: Scene) {
        lastPushed = scene; lastPushAt = System.currentTimeMillis()
        seq++
        link.send(Scene.path(seq), scene.encode(seq))
    }

    // ---- notification ----

    private fun startInForeground(text: String) {
        val n = notification(text)
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        else startForeground(NOTIF_ID, n)
    }

    private var lastText = ""

    private fun updateNotification(text: String) {
        lastText = text
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(NOTIF_ID, notification(text))
    }

    private fun notification(text: String): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(CHANNEL, Str.notifChannel, NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, NavService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL) else @Suppress("DEPRECATION") Notification.Builder(this)
        return b.setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle("Fit3 Companion")
            .setContentText(text)
            .setSubText(NavState.link)            // "Watch: sent 12:34:56": on the lock screen, shows it keeps going
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, Str.stop, stop).build())
            .build()
    }

    private fun status(text: String) { NavState.status = text; NavState.changed() }

    companion object {
        const val ACTION_STOP = "dev.fit3companion.STOP"
        private const val CHANNEL = "nav"
        private const val NOTIF_ID = 7
    }
}
