package dev.fit3companion

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import java.util.concurrent.Executors

/** One screen: where to (search, recent places, or Share from Google Maps), start/stop, and the watch link. */
class MainActivity : Activity() {
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var testLink: FitLink? = null
    private var searchToken = 0

    private lateinit var status: TextView
    private lateinit var linkDot: View
    private lateinit var linkText: TextView
    private lateinit var destName: TextView
    private lateinit var destAddr: TextView
    private lateinit var approx: TextView
    private lateinit var query: EditText
    private lateinit var results: LinearLayout
    private lateinit var simulate: Switch
    private lateinit var startStop: TextView
    private lateinit var battery: TextView
    private lateinit var modeOwn: TextView
    private lateinit var modeGoogle: TextView
    private lateinit var destTitle: TextView
    private lateinit var clear: TextView
    private lateinit var searchBox: LinearLayout

    // ---- palette (matches the watch screens and the README banner)
    private val BG = Color.rgb(13, 16, 18)
    private val CARD = Color.rgb(24, 28, 31)
    private val FIELD = Color.rgb(34, 39, 43)
    private val TEXT = Color.rgb(236, 239, 241)
    private val MUTED = Color.rgb(150, 160, 170)
    private val ACCENT = Color.rgb(34, 181, 154)
    private val DANGER = Color.rgb(229, 72, 77)
    private val OK = Color.rgb(70, 200, 120)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = BG
        window.navigationBarColor = BG
        GoogleGeocode.install(this)
        buildUi()
        askPermissions()
        handleShare(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    override fun onResume() {
        super.onResume()
        NavState.listener = { refresh() }
        refresh()
        refreshBatteryWarning()
        if (query.text.isEmpty()) showRecent()
    }

    override fun onPause() {
        NavState.listener = null
        super.onPause()
    }

    override fun onDestroy() {
        testLink?.close()
        io.shutdown()
        super.onDestroy()
    }

    // ---- UI helpers ----

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun round(color: Int, radius: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }

    private fun pressable(color: Int, radius: Int) =
        RippleDrawable(ColorStateList.valueOf(Color.argb(50, 255, 255, 255)), round(color, radius), null)

    private fun text(size: Float, color: Int = TEXT, bold: Boolean = false) = TextView(this).apply {
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = round(CARD, 20)
        setPadding(dp(18), dp(16), dp(18), dp(16))
    }

    private fun LinearLayout.add(v: View, top: Int = 0, w: Int = LinearLayout.LayoutParams.MATCH_PARENT) {
        addView(v, LinearLayout.LayoutParams(w, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(top) })
    }

    // ---- the screen ----

    private fun buildUi() {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(28), dp(20), dp(32)) }

        // header: name, tagline, watch link
        col.add(text(28f, bold = true).apply { text = "Fit3 Companion" })
        col.add(text(15f, MUTED).apply { text = Str.tagline }, 2)
        val chip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = round(CARD, 50); setPadding(dp(12), dp(8), dp(14), dp(8))
        }
        linkDot = View(this).apply { background = round(MUTED, 6) }
        chip.addView(linkDot, LinearLayout.LayoutParams(dp(10), dp(10)))
        linkText = text(13f, MUTED).apply { setPadding(dp(8), 0, 0, 0) }
        chip.addView(linkText)
        col.add(chip, 14, LinearLayout.LayoutParams.WRAP_CONTENT)
        battery = text(14f, Color.WHITE).apply {
            text = Str.batteryWarn; background = pressable(Color.rgb(150, 70, 20), 16)
            setPadding(dp(16), dp(12), dp(16), dp(12)); isClickable = true
            setOnClickListener { askBatteryExemption() }
        }
        col.add(battery, 14)

        // mode: our own route (OpenStreetMap) or Google Maps' directions
        val modes = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; background = round(CARD, 14); setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        fun modeButton(label: String, google: Boolean) = text(15f, TEXT, bold = true).apply {
            text = label; gravity = Gravity.CENTER; setPadding(0, dp(10), 0, dp(10)); isClickable = true
            setOnClickListener { setMode(google) }
        }
        modeOwn = modeButton(Str.modeOwn, false)
        modeGoogle = modeButton(Str.modeGoogle, true)
        modes.addView(modeOwn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        modes.addView(modeGoogle, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        col.add(modes, 18)

        // destination card with the big start button
        val dest = card()
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        destTitle = text(13f, MUTED).apply { text = Str.destTitle }
        head.addView(destTitle, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        clear = text(14f, MUTED, bold = true).apply {
            text = Str.clear; setPadding(dp(12), dp(6), dp(4), dp(6)); isClickable = true
            setOnClickListener { clearDestination() }
        }
        head.addView(clear)
        dest.add(head)
        destName = text(22f, bold = true).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END }
        dest.add(destName, 4)
        destAddr = text(13f, MUTED).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END }
        dest.add(destAddr, 2)
        approx = text(13f, Color.WHITE).apply {
            text = Str.approxWarn; background = pressable(Color.rgb(150, 70, 20), 12)
            setPadding(dp(12), dp(10), dp(12), dp(10)); isClickable = true
            setOnClickListener { NavState.destination?.let { openInGoogle(it.name + ", " + it.address) } }
        }
        dest.add(approx, 10)
        status = text(14f, ACCENT)
        dest.add(status, 10)
        startStop = text(17f, Color.WHITE, bold = true).apply {
            gravity = Gravity.CENTER; minHeight = dp(54); isClickable = true
            setOnClickListener { toggle() }
        }
        dest.add(startStop, 14)
        col.add(dest, 12)

        // search
        val field = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = round(FIELD, 16); setPadding(dp(14), 0, dp(6), 0)
        }
        field.addView(ImageView(this).apply {
            setImageResource(android.R.drawable.ic_menu_search); imageTintList = ColorStateList.valueOf(MUTED)
        }, LinearLayout.LayoutParams(dp(22), dp(22)))
        query = EditText(this).apply {
            hint = Str.searchHint; setHintTextColor(MUTED); setTextColor(TEXT); textSize = 16f
            background = null; setSingleLine(); setPadding(dp(10), dp(14), dp(10), dp(14))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setOnEditorActionListener { _, id, _ -> if (id == EditorInfo.IME_ACTION_SEARCH) { search(); true } else false }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) { typed(s?.toString().orEmpty()) }
            })
        }
        field.addView(query, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        searchBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        searchBox.add(field, 24)
        searchBox.add(text(12f, MUTED).apply { text = Str.shareTip; setPadding(dp(4), 0, dp(4), 0) }, 8)
        results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        searchBox.add(results, 6)
        col.add(searchBox)

        // options
        val opts = card()
        simulate = Switch(this).apply {
            text = Str.simulate; setTextColor(TEXT); textSize = 14f
            thumbTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(ACCENT, MUTED))
            setOnCheckedChangeListener { _, on -> NavState.simulate = on }
        }
        opts.add(simulate)
        opts.add(text(15f, ACCENT, bold = true).apply {
            text = Str.sendTest; setPadding(0, dp(12), 0, dp(4)); isClickable = true
            setOnClickListener { sendTest() }
        }, 6)
        col.add(opts, 22)

        col.add(text(12f, MUTED).apply { text = Str.footer; setLineSpacing(0f, 1.2f); setPadding(dp(4), 0, dp(4), 0) }, 18)

        setContentView(ScrollView(this).apply { setBackgroundColor(BG); isFillViewport = true; addView(col) })
    }

    private fun refresh() {
        status.text = NavState.status
        linkText.text = NavState.link + (NavState.accuracy?.takeIf { NavState.running && !NavState.simulate }?.let { "  ·  GPS ±$it m" } ?: "")
        val l = NavState.link
        (linkDot.background as GradientDrawable).setColor(
            when { l == Str.linkNone -> MUTED; l.contains("(") -> DANGER; else -> OK })
        val d = NavState.destination
        destName.text = d?.name ?: Str.noDest
        destName.setTextColor(if (d == null) MUTED else TEXT)
        // the point itself, and how far it is from you: easy to compare with Google Maps before leaving
        val where = d?.let { dd ->
            String.format(java.util.Locale.US, "%.5f, %.5f", dd.pos.lat, dd.pos.lng) +
                (near()?.let { "  ·  " + SceneBuilder.formatDistance(Geo.distance(it, dd.pos)) } ?: "")
        }
        destAddr.text = listOfNotNull(d?.address?.ifBlank { null }, where).joinToString("\n")
        destAddr.maxLines = 3
        destAddr.visibility = if (d == null) View.GONE else View.VISIBLE
        approx.visibility = if (d?.approx == true) View.VISIBLE else View.GONE
        simulate.isChecked = NavState.simulate
        startStop.text = if (NavState.running) Str.stop else Str.start
        startStop.background = pressable(if (NavState.running) DANGER else if (d == null) FIELD else ACCENT, 16)

        // the mode switch, and the Google Maps mode's own card
        val google = Prefs.google(this)
        modeOwn.background = if (google) null else round(ACCENT, 11)
        modeGoogle.background = if (google) round(ACCENT, 11) else null
        modeOwn.setTextColor(if (google) MUTED else Color.WHITE)
        modeGoogle.setTextColor(if (google) Color.WHITE else MUTED)
        simulate.visibility = if (google) View.GONE else View.VISIBLE
        (query.parent as View).visibility = if (google) View.GONE else View.VISIBLE   // Google mode: places come by Share
        clear.visibility = if (d != null && !NavState.running) View.VISIBLE else View.GONE
        if (google) {
            destTitle.text = Str.googleTitle
            if (!GoogleListener.granted(this)) {
                destName.text = Str.googleTitle
                destName.setTextColor(TEXT)
                destAddr.text = Str.allowAccess
                destAddr.maxLines = 8
                destAddr.visibility = View.VISIBLE
            } else if (d == null) {
                // Google Maps mode starts from a place shared from Google Maps
                destName.text = Str.noDest
                destAddr.text = Str.googleHow
                destAddr.maxLines = 8
                destAddr.visibility = View.VISIBLE
            }
            startStop.text = if (NavState.running) Str.stop else Str.startGoogle
            startStop.background = pressable(if (NavState.running) DANGER else if (d == null) FIELD else ACCENT, 16)
        } else {
            destTitle.text = Str.destTitle
        }
    }

    private fun setMode(google: Boolean) {
        if (NavState.running && google != Prefs.google(this)) {
            startService(Intent(this, NavService::class.java).setAction(NavService.ACTION_STOP))
        }
        if (!NavState.running && google != Prefs.google(this)) clearDestination()   // a fresh choice in the other mode
        Prefs.setGoogle(this, google)
        NavState.google = google
        if (google && !GoogleListener.granted(this)) askNotificationAccess()
        refresh()
    }

    private fun clearDestination() {
        if (NavState.running) return
        NavState.destination = null
        NavState.status = Str.ready
        refresh()
        if (query.text.isEmpty()) showRecent()
    }

    private fun askNotificationAccess() {
        try { startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } catch (_: Exception) {}
    }

    // ---- search ----

    private fun near() = NavState.lastFix ?: lastKnown()

    /** while typing: suggestions after a short pause */
    private fun typed(q: String) {
        val token = ++searchToken
        main.removeCallbacksAndMessages(null)
        if (q.trim().length < 3) { if (q.isBlank()) showRecent(); return }
        if (q.contains("://")) return                    // a pasted link: resolved on Enter, not suggested
        main.postDelayed({
            val n = near()
            io.execute {
                val found = try { Places.suggest(q.trim(), n) } catch (e: Exception) { null }
                runOnUiThread { if (token == searchToken && found != null && found.isNotEmpty()) showResults(found, n) }
            }
        }, 450)
    }

    private fun search() {
        val q = query.text.toString().trim()
        if (q.isEmpty()) return
        val token = ++searchToken
        main.removeCallbacksAndMessages(null)
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(query.windowToken, 0)
        results.removeAllViews()
        results.add(text(14f, MUTED).apply { text = Str.searching; setPadding(dp(4), dp(10), 0, 0) })
        val n = near()
        io.execute {
            val found = try { Places.search(q, n) } catch (e: Exception) { null }
            runOnUiThread { if (token == searchToken) showResults(found, n) }
        }
    }

    private fun showResults(found: List<Place>?, near: LatLng?, title: String? = null) {
        results.removeAllViews()
        if (found == null) { results.add(text(14f, DANGER).apply { text = Str.searchFailed; setPadding(dp(4), dp(10), 0, 0) }); return }
        if (found.isEmpty()) {
            results.add(text(14f, MUTED).apply { text = Str.notFound; setPadding(dp(4), dp(10), 0, 0) })
            if (title == null) results.add(googleRow(), 8)
            return
        }
        if (title != null) {                                   // recent places: as they are
            results.add(text(13f, MUTED).apply { text = title; setPadding(dp(4), 0, 0, 0) }, 14)
            for (p in found) results.add(placeRow(p, near), 8)
            return
        }
        // a search: places with every word typed first; look-alikes apart, far-away look-alikes not at all
        val q = query.text.toString().trim()
        val direct = q.contains("://") || Regex("""^-?[0-9.]+\s*,\s*-?[0-9.]+$""").matches(q)
        val exact = if (direct) found else found.filter { Places.matchesAll(it, q) }
        val similar = if (direct) emptyList() else found.filter { p ->
            !Places.matchesAll(p, q) && (near == null || Geo.distance(near, p.pos) < 300_000)
        }
        if (exact.isEmpty()) {
            results.add(text(14f, MUTED).apply { text = Str.noExact(q); setPadding(dp(4), dp(10), dp(4), 0) })
            results.add(googleRow(), 8)
        } else {
            for (p in exact) results.add(placeRow(p, near), 8)
            results.add(googleRow(), 8)
        }
        if (similar.isNotEmpty()) {
            results.add(text(13f, MUTED).apply { text = Str.similar; setPadding(dp(4), 0, 0, 0) }, 16)
            for (p in similar.take(4)) results.add(placeRow(p, near), 8)
        }
    }

    /** OpenStreetMap does not know every building: let Google Maps find it, then Share it back here */
    private fun googleRow(): View = text(15f, ACCENT, bold = true).apply {
        val q = query.text.toString().trim()
        text = Str.searchInGoogle(q)
        background = pressable(BG, 16); setPadding(dp(16), dp(14), dp(16), dp(14)); isClickable = true
        setOnClickListener { openInGoogle(q) }
    }

    private fun openInGoogle(q: String) {
        val maps = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("geo:0,0?q=" + android.net.Uri.encode(q)))
            .setPackage("com.google.android.apps.maps")
        try { startActivity(maps) } catch (_: Exception) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW,
                    android.net.Uri.parse("https://www.google.com/maps/search/?api=1&query=" + android.net.Uri.encode(q))))
            } catch (_: Exception) {}
        }
        NavState.status = Str.shareBack; refresh()
    }

    private fun placeRow(p: Place, near: LatLng?): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = pressable(CARD, 16); setPadding(dp(16), dp(12), dp(16), dp(12)); isClickable = true
            setOnClickListener { choose(p) }
        }
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.add(text(16f, bold = true).apply { text = p.name; maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
        if (p.address.isNotBlank()) texts.add(text(13f, MUTED).apply { text = p.address; maxLines = 2; ellipsize = TextUtils.TruncateAt.END }, 2)
        row.addView(texts, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        if (near != null) {
            row.addView(text(13f, ACCENT, bold = true).apply {
                text = SceneBuilder.formatDistance(Geo.distance(near, p.pos)); setPadding(dp(12), 0, 0, 0)
            })
        }
        return row
    }

    private fun showRecent() {
        val r = Recent.load(this)
        if (r.isEmpty()) results.removeAllViews() else showResults(r, near(), Str.recent)
    }

    private fun choose(p: Place) {
        NavState.destination = p
        Recent.add(this, p)
        searchToken++
        query.setText("")
        query.clearFocus()
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(query.windowToken, 0)
        results.removeAllViews()
        NavState.status = Str.picked
        refresh()
    }

    // ---- actions ----

    private fun toggle() {
        if (NavState.running) {
            startService(Intent(this, NavService::class.java).setAction(NavService.ACTION_STOP))
            return
        }
        if (Prefs.google(this)) {
            // Google Maps mode: a place shared from Google Maps, and notification access
            if (NavState.destination == null) { NavState.status = Str.shareBack; refresh(); return }
            if (!GoogleListener.granted(this)) { askNotificationAccess(); return }
            if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) { askPermissions(); return }
            askBatteryExemption()
            val i = Intent(this, NavService::class.java)
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
            // Google Maps navigates to the shared place, the watch also draws the route
            NavState.destination?.let { d ->
                // a place shared from Google Maps: Google's own name and address, so Google finds the exact place;
                // otherwise (found in OpenStreetMap) the point
                val q = if (d.query.isNotBlank()) android.net.Uri.encode(d.query)
                    else String.format(java.util.Locale.US, "%.6f,%.6f", d.pos.lat, d.pos.lng)
                val nav = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("google.navigation:q=$q"))
                    .setPackage(GoogleListener.MAPS)
                try { startActivity(nav) } catch (_: Exception) {}
            }
            return
        }
        if (NavState.destination == null) { NavState.status = Str.pickFirst; refresh(); query.requestFocus(); return }
        if (!NavState.simulate && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            askPermissions(); return
        }
        askBatteryExemption()
        val i = Intent(this, NavService::class.java)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
    }

    private fun sendTest() {
        val link = testLink ?: FitLink(this) { NavState.link = it; NavState.changed() }.also { testLink = it }
        val seq = System.currentTimeMillis() / 1000
        link.send(Scene.path(seq), TestScene.build().encode(seq))
        NavState.link = Str.linkSendingTest
        refresh()
    }

    private fun handleShare(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val shared = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
        NavState.status = Str.readingShare
        refresh()
        val n = near()
        io.execute {
            var why = ""
            val p = try { Places.fromShared(shared, n) } catch (e: Exception) { why = e.message ?: e.javaClass.simpleName; null }
            runOnUiThread {
                if (p != null) choose(refine(p))
                else { NavState.status = Str.shareFailed + if (why.isNotEmpty()) " ($why)" else ""; refresh() }
            }
        }
    }

    /** a dropped pin shared to fix an approximate destination keeps the destination's name, with the exact point */
    private fun refine(p: Place): Place {
        val old = NavState.destination ?: return p
        if (!old.approx || p.approx || Geo.distance(old.pos, p.pos) > 8000) return p
        return Place(old.name, p.pos, old.address)
    }

    @SuppressLint("MissingPermission")
    private fun lastKnown(): LatLng? = try {
        val lm = getSystemService(LOCATION_SERVICE) as LocationManager
        (lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER))
            ?.let { LatLng(it.latitude, it.longitude) }
    } catch (_: SecurityException) { null }

    /** Samsung and others freeze apps with the screen off unless they are exempt from battery optimisation */
    @SuppressLint("BatteryLife")
    private fun askBatteryExemption() {
        val pm = getSystemService(POWER_SERVICE) as android.os.PowerManager
        if (pm.isIgnoringBatteryOptimizations(packageName)) return
        try {
            startActivity(Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                .setData(android.net.Uri.parse("package:$packageName")))
        } catch (_: Exception) {
            try { startActivity(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } catch (_: Exception) {}
        }
    }

    private fun refreshBatteryWarning() {
        val pm = getSystemService(POWER_SERVICE) as android.os.PowerManager
        battery.visibility = if (pm.isIgnoringBatteryOptimizations(packageName)) View.GONE else View.VISIBLE
    }

    private fun askPermissions() {
        val want = ArrayList<String>()
        want.add(Manifest.permission.ACCESS_FINE_LOCATION)
        want.add(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= 31) want.add(Manifest.permission.BLUETOOTH_CONNECT)
        if (Build.VERSION.SDK_INT >= 33) want.add(Manifest.permission.POST_NOTIFICATIONS)
        val missing = want.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), 1)
    }
}

/** The last places picked, newest first (kept on the phone only). */
object Recent {
    private const val MAX = 6

    fun load(a: Activity): List<Place> =
        a.getSharedPreferences("recent", 0).getString("places", "").orEmpty().lines().mapNotNull { line ->
            val f = line.split('\t')
            if (f.size < 4) null else Place(f[0], LatLng(f[1].toDoubleOrNull() ?: return@mapNotNull null, f[2].toDoubleOrNull() ?: return@mapNotNull null), f[3], f.getOrNull(4) == "1", f.getOrNull(5).orEmpty())
        }

    fun add(a: Activity, p: Place) {
        val list = listOf(p) + load(a).filter { Geo.distance(it.pos, p.pos) > 50 }
        val clean = { s: String -> s.replace('\t', ' ').replace('\n', ' ') }
        a.getSharedPreferences("recent", 0).edit().putString("places",
            list.take(MAX).joinToString("\n") { "${clean(it.name)}\t${it.pos.lat}\t${it.pos.lng}\t${clean(it.address)}\t${if (it.approx) 1 else 0}\t${clean(it.query)}" }).apply()
    }
}
