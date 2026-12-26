package dev.fit3companion

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Lays out the watch screen (256 x 402) for one moment of the trip:
 *   top banner   0..100   next manoeuvre: arrow, distance, road name
 *   map        100..346   heading-up: route ahead (blue), route behind (grey), next turn (white dot),
 *                         destination (red dot), you (chevron, fixed near the bottom)
 *   bottom bar 346..402   arrival time and distance left
 */
object SceneBuilder {
    private const val MAP_TOP = 100
    private const val MAP_BOTTOM = 346
    private const val ME_X = 128.0
    private const val ME_Y = 296.0

    private val BANNER = Scene.rgb(20, 110, 95)
    private val BOTTOM = Scene.rgb(28, 28, 30)
    private val WHITE = 0xFFFF
    private val MUTED = Scene.rgb(170, 178, 190)
    private val AHEAD = Scene.rgb(60, 150, 255)
    private val BEHIND = Scene.rgb(95, 95, 100)
    private val DEST = Scene.rgb(240, 70, 70)
    private val ME = Scene.rgb(255, 214, 64)

    fun idle(title: String, body: String): Scene {
        val sc = Scene()
        sc.keepAwake = false
        sc.labels.add(Scene.Label(0, 150, 256, 5, Scene.ALIGN_CENTER, WHITE, title))
        sc.labels.add(Scene.Label(16, 200, 224, 8, Scene.ALIGN_CENTER, MUTED, body))
        return sc
    }

    /**
     * me: the real GPS position (null: on the route at s); joinS: where the route is nearest to it. More than 30 m
     * away from the route, the map shows a line from you to the route and the banner points there.
     */
    fun nav(route: Route, s: Double, heading: Double, step: Step?, nowMs: Long, me: LatLng? = null, joinS: Double? = null,
            lastLeg: Boolean = false, google: GMaps? = null): Scene {
        val sc = Scene()
        val joinAt = if (me != null && joinS != null) route.pointAt(joinS).first else null
        val off = if (me != null && joinAt != null) Geo.distance(me, joinAt) else 0.0
        // the road network can end before the place (an alley or a campus that is not in OpenStreetMap):
        // past the end of the route, the banner points straight at the place
        val target = route.target
        val pos = me ?: route.pointAt(s).first
        val joining = off > 30 && !lastLeg
        val dist = when {
            lastLeg && target != null -> Geo.distance(pos, target)
            joining -> off
            else -> (step?.startS ?: route.total) - s
        }
        // backgrounds first: boxes 0..3 are drawn under the lines
        sc.rects.add(Scene.Rect(0, 0, 256, MAP_TOP, BANNER))
        sc.rects.add(Scene.Rect(0, MAP_BOTTOM, 256, Scene.H - MAP_BOTTOM, BOTTOM))

        // ---- map (drawn first: the banner and the bottom bar are separate boxes, nothing overlaps)
        val mpp = when {             // metres per pixel: zoom in near the turn
            lastLeg -> maxOf(1.0, dist / 80)         // keep the place on the screen
            dist < 150 -> 1.0
            dist < 400 -> 2.0
            dist < 1200 -> 3.5
            else -> 6.0
        }
        val centre = me ?: route.pointAt(s).first
        val h = Math.toRadians(heading)
        fun screen(p: LatLng): Pair<Double, Double> {
            val (x, y) = Geo.toLocal(centre, p)
            val fwd = x * sin(h) + y * cos(h)
            val right = x * cos(h) - y * sin(h)
            return (ME_X + right / mpp) to (ME_Y - fwd / mpp)
        }
        val reach = 420 * mpp                                   // farther than any corner of the map
        val behind = polyline(route, s - reach * 0.4, s).map(::screen)
        val ahead = polyline(route, s, s + reach).map(::screen)
        // leave room for the arrow (up to 4 lines), the dots and the chevron: route pieces get 16 lines, 330 points
        for (piece in clip(behind)) if (sc.lines.size < 6) sc.addLine(BEHIND, 7, piece.take(maxOf(0, 120 - sc.pointCount())))
        for (piece in clip(ahead)) if (sc.lines.size < (if (joining) 15 else 16)) sc.addLine(AHEAD, 10, piece.take(maxOf(0, 330 - sc.pointCount())))
        if (joining && joinAt != null) {
            // from you to the route: a thin white line, clipped to the map, and a ring where you join
            for (piece in clip(listOf(ME_X to ME_Y, screen(joinAt)))) sc.addLine(WHITE, 4, piece)
            dot(sc, screen(joinAt), WHITE, 14)
        }
        if (!joining && step != null && step.type != "arrive") dot(sc, screen(route.pointAt(step.startS).first), WHITE, 16)
        if (target != null && Geo.distance(route.points.last(), target) > 20) {
            // from the end of the road to the place itself: a thin white line
            for (piece in clip(listOf(screen(route.points.last()), screen(target)))) sc.addLine(WHITE, 4, piece)
            dot(sc, screen(target), DEST, 16)
        } else dot(sc, screen(route.points.last()), DEST, 16)
        val chevron = listOf(0.0 to -16.0, 11.0 to 10.0, 0.0 to 4.0, -11.0 to 10.0, 0.0 to -16.0)
            .map { (x, y) -> (ME_X + x).roundToInt() to (ME_Y + y).roundToInt() }
        sc.addLine(Scene.rgb(0, 0, 0), 9, chevron)               // dark outline under the chevron
        sc.addLine(ME, 5, chevron)

        // ---- banner: arrow, distance, road
        val arrow = when {
            google != null -> google.arrow                 // Google Maps mode: Google's instruction in the banner
            lastLeg && target != null -> Maneuver.towards(Geo.bearing(pos, target) - heading)
            joining && joinAt != null && me != null -> Maneuver.towards(Geo.bearing(me, joinAt) - heading)
            step == null -> Arrow.ARRIVE
            else -> Maneuver.arrow(step)
        }
        for (poly in Maneuver.shape(arrow)) {
            sc.addLine(WHITE, 7, poly.map { (x, y) -> (14 + x * 1.05).roundToInt() to (16 + y * 1.05).roundToInt() })
        }
        sc.labels.add(Scene.Label(88, 12, 160, 4, Scene.ALIGN_LEFT, WHITE, when {
            google == null -> formatDistance(dist)
            google.arrived -> Str.arrivedShort
            else -> shorten(google.distance.ifBlank { Str.now }, 9)
        }))
        val road = when {
            google != null -> google.road
            lastLeg -> Str.lastLeg
            joining -> Str.toRoute
            step == null || step.type == "arrive" -> Str.destination
            step.name.isNotBlank() -> step.name
            else -> Maneuver.text(step)
        }
        sc.labels.add(Scene.Label(88, 58, 164, 9, Scene.ALIGN_LEFT, WHITE, shorten(road, 15)))

        // ---- bottom bar: arrival time, distance left (Google's own summary in Google Maps mode)
        if (google != null && google.summary.isNotBlank()) {
            sc.labels.add(Scene.Label(8, 356, 240, 8, Scene.ALIGN_CENTER, MUTED, shorten(google.summary.replace("·", "-"), 26)))
            return sc
        }
        val left = if (lastLeg) dist else route.total - s + (target?.let { Geo.distance(route.points.last(), it) } ?: 0.0)
        val etaMs = nowMs + (route.durationS * (left / route.total).coerceIn(0.0, 1.0) * 1000).toLong()
        sc.labels.add(Scene.Label(20, 356, 110, 8, Scene.ALIGN_LEFT, WHITE, SimpleDateFormat("HH:mm", Locale.US).format(Date(etaMs))))
        sc.labels.add(Scene.Label(126, 356, 110, 8, Scene.ALIGN_RIGHT, MUTED, formatDistance(left)))
        return sc
    }

    /**
     * Google Maps mode: Google's instruction in the banner (arrow, distance, road), its trip summary at the bottom,
     * and in the map your trail and the way you face (Google does not share the route's shape).
     */
    fun google(g: GMaps, trail: List<LatLng>, me: LatLng?, heading: Double): Scene {
        val sc = Scene()
        sc.rects.add(Scene.Rect(0, 0, 256, MAP_TOP, BANNER))
        sc.rects.add(Scene.Rect(0, MAP_BOTTOM, 256, Scene.H - MAP_BOTTOM, BOTTOM))
        if (me != null && trail.size >= 2) {
            val mpp = if ((g.metres ?: 1000.0) < 150) 1.0 else 2.0
            val h = Math.toRadians(heading)
            val pts = trail.map { p ->
                val (x, y) = Geo.toLocal(me, p)
                val fwd = x * sin(h) + y * cos(h)
                val right = x * cos(h) - y * sin(h)
                (ME_X + right / mpp) to (ME_Y - fwd / mpp)
            } + listOf(ME_X to ME_Y)
            for (piece in clip(pts)) if (sc.lines.size < 12) sc.addLine(AHEAD, 8, piece.take(maxOf(0, 300 - sc.pointCount())))
        }
        val chevron = listOf(0.0 to -16.0, 11.0 to 10.0, 0.0 to 4.0, -11.0 to 10.0, 0.0 to -16.0)
            .map { (x, y) -> (ME_X + x).roundToInt() to (ME_Y + y).roundToInt() }
        sc.addLine(Scene.rgb(0, 0, 0), 9, chevron)
        sc.addLine(ME, 5, chevron)
        for (poly in Maneuver.shape(g.arrow)) {
            sc.addLine(WHITE, 7, poly.map { (x, y) -> (14 + x * 1.05).roundToInt() to (16 + y * 1.05).roundToInt() })
        }
        sc.labels.add(Scene.Label(88, 12, 160, 4, Scene.ALIGN_LEFT, WHITE,
            if (g.arrived) Str.arrivedShort else shorten(g.distance.ifBlank { Str.now }, 9)))
        sc.labels.add(Scene.Label(88, 58, 164, 9, Scene.ALIGN_LEFT, WHITE, shorten(g.road, 15)))
        sc.labels.add(Scene.Label(8, 356, 240, 8, Scene.ALIGN_CENTER, MUTED, shorten(g.summary.replace("·", "-"), 26)))
        sc.labels.add(Scene.Label(8, 104, 240, 8, Scene.ALIGN_CENTER, Scene.rgb(110, 120, 130), "Google Maps"))
        return sc
    }

    fun formatDistance(m: Double): String = when {
        m < 0 -> "0 m"
        m < 1000 -> "${((m / 10).roundToInt() * 10)} m"
        m < 10000 -> String.format(if (Str.id) Locale("in", "ID") else Locale.US, "%.1f km", m / 1000)
        else -> "${(m / 1000).roundToInt()} km"
    }

    private fun shorten(s: String, n: Int): String {
        val a = Scene.ascii(s)
        return if (a.length <= n) a else a.take(n - 1).trimEnd() + "."
    }

    /** the route between s0 and s1 as points, with exact end points */
    private fun polyline(route: Route, s0: Double, s1: Double): List<LatLng> {
        val a = s0.coerceIn(0.0, route.total)
        val b = s1.coerceIn(0.0, route.total)
        if (b - a < 1.0) return emptyList()
        val out = ArrayList<LatLng>()
        out.add(route.pointAt(a).first)
        for (i in route.points.indices) if (route.cum[i] > a && route.cum[i] < b) out.add(route.points[i])
        out.add(route.pointAt(b).first)
        return out
    }

    private fun dot(sc: Scene, p: Pair<Double, Double>, color: Int, width: Int) {
        val (x, y) = p
        val r = width / 2.0
        if (x < r || x > 256 - r || y < MAP_TOP + r || y > MAP_BOTTOM - r || sc.rects.size >= Scene.MAX_RECTS - 2) return
        // a round box: the watch's lines have flat ends, so a dot is a box with radius = half its size.
        // Boxes 0..3 are drawn under the lines, 4.. above: pad with empty boxes so the dot lands on top.
        while (sc.rects.size < Scene.RECTS_UNDER) sc.rects.add(Scene.Rect(0, 0, 0, 0, 0))
        sc.rects.add(Scene.Rect((x - r).roundToInt(), (y - r).roundToInt(), width, width, color, width / 2))
    }

    /**
     * Clips a screen polyline to the map area (Liang-Barsky per segment) and thins it out (points at least 3 px
     * apart); returns the visible pieces.
     */
    private fun clip(pts: List<Pair<Double, Double>>): List<List<Pair<Int, Int>>> {
        val x0 = 0.0; val x1 = 255.0; val y0 = MAP_TOP + 4.0; val y1 = MAP_BOTTOM - 4.0
        val pieces = ArrayList<List<Pair<Int, Int>>>()
        var cur = ArrayList<Pair<Int, Int>>()
        fun add(x: Double, y: Double) {
            val p = x.roundToInt() to y.roundToInt()
            val last = cur.lastOrNull()
            if (last == null || Math.abs(last.first - p.first) + Math.abs(last.second - p.second) >= 3) cur.add(p)
        }
        fun close() { if (cur.size >= 2) pieces.add(cur); cur = ArrayList() }
        for (i in 0 until pts.size - 1) {
            val (ax, ay) = pts[i]; val (bx, by) = pts[i + 1]
            val dx = bx - ax; val dy = by - ay
            var t0 = 0.0; var t1 = 1.0; var visible = true
            for ((p, q) in listOf(-dx to ax - x0, dx to x1 - ax, -dy to ay - y0, dy to y1 - ay)) {
                if (p == 0.0) { if (q < 0) { visible = false; break } }
                else {
                    val r = q / p
                    if (p < 0) { if (r > t1) { visible = false; break }; if (r > t0) t0 = r }
                    else { if (r < t0) { visible = false; break }; if (r < t1) t1 = r }
                }
            }
            if (!visible) { close(); continue }
            if (t0 > 0.0) close()
            add(ax + t0 * dx, ay + t0 * dy)
            add(ax + t1 * dx, ay + t1 * dy)
            if (t1 < 1.0) close()
        }
        close()
        return pieces
    }
}
