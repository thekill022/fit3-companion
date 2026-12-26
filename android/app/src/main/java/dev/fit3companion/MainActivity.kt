package dev.fit3companion

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.Executors

/** One screen: pick a destination (search, or Share from Google Maps), start/stop, and the link status. */
class MainActivity : Activity() {
    private val io = Executors.newSingleThreadExecutor()
    private var testLink: FitLink? = null

    private lateinit var status: TextView
    private lateinit var linkText: TextView
    private lateinit var destText: TextView
    private lateinit var query: EditText
    private lateinit var results: LinearLayout
    private lateinit var simulate: CheckBox
    private lateinit var startStop: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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

    // ---- UI ----

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun text(size: Float, bold: Boolean = false) = TextView(this).apply {
        textSize = size
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        setPadding(0, dp(4), 0, dp(4))
    }

    private fun buildUi() {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(24), dp(20), dp(24)) }
        col.addView(text(24f, true).apply { setText("Fit3 Companion") })
        col.addView(text(14f).apply { setText("Navigasi ke Galaxy Fit3 (Application Hub). Buka app \"Companion\" di jam.") })

        status = text(16f, true); col.addView(status)
        linkText = text(13f); col.addView(linkText)

        col.addView(text(18f, true).apply { setText("Tujuan"); setPadding(0, dp(16), 0, dp(4)) })
        destText = text(15f); col.addView(destText)
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        query = EditText(this).apply {
            hint = "Cari tempat, mis. Pantai Parangtritis"
            inputType = InputType.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setOnEditorActionListener { _, id, _ -> if (id == EditorInfo.IME_ACTION_SEARCH) { search(); true } else false }
        }
        row.addView(query, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(Button(this).apply { setText("Cari"); setOnClickListener { search() } })
        col.addView(row)
        col.addView(text(12f).apply { setText("Atau di Google Maps: pilih tempat → Bagikan → Fit3 Companion.") })
        results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(results)

        simulate = CheckBox(this).apply {
            setText("Simulasi perjalanan (tes tanpa jalan, 12 m/s)")
            setOnCheckedChangeListener { _, on -> NavState.simulate = on }
        }
        col.addView(simulate)
        startStop = Button(this).apply { setOnClickListener { toggle() } }
        col.addView(startStop)
        col.addView(Button(this).apply { setText("Kirim tes ke jam"); setOnClickListener { sendTest() } })
        col.addView(text(12f).apply {
            setText("Jam harus memakai firmware fit3-toolkit (Application Hub). HP tidak perlu menyala: GPS dan Bluetooth tetap jalan saat layar mati.")
            setPadding(0, dp(16), 0, 0)
        })
        setContentView(ScrollView(this).apply { addView(col) })
    }

    private fun refresh() {
        status.text = NavState.status
        linkText.text = NavState.link
        destText.text = NavState.destination?.name ?: "Belum dipilih"
        simulate.isChecked = NavState.simulate
        startStop.text = if (NavState.running) "Berhenti" else "Mulai navigasi"
    }

    // ---- actions ----

    private fun toggle() {
        if (NavState.running) {
            startService(Intent(this, NavService::class.java).setAction(NavService.ACTION_STOP))
            return
        }
        if (NavState.destination == null) { NavState.status = "Pilih tujuan dulu"; refresh(); return }
        if (!NavState.simulate && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            askPermissions(); return
        }
        val i = Intent(this, NavService::class.java)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
    }

    private fun sendTest() {
        val link = testLink ?: FitLink(this) { NavState.link = it; NavState.changed() }.also { testLink = it }
        val seq = System.currentTimeMillis() / 1000
        link.send(Scene.path(seq), TestScene.build().encode(seq))
        NavState.link = "Jam: mengirim tes..."
        refresh()
    }

    private fun search() {
        val q = query.text.toString().trim()
        if (q.isEmpty()) return
        results.removeAllViews()
        results.addView(text(13f).apply { setText("Mencari...") })
        val near = NavState.lastFix ?: lastKnown()
        io.execute {
            val found = try { Places.search(q, near) } catch (e: Exception) { null }
            runOnUiThread { showResults(found) }
        }
    }

    private fun showResults(found: List<Place>?) {
        results.removeAllViews()
        if (found == null) { results.addView(text(13f).apply { setText("Gagal mencari: cek internet") }); return }
        if (found.isEmpty()) { results.addView(text(13f).apply { setText("Tidak ditemukan") }); return }
        for (p in found) {
            results.addView(Button(this).apply {
                setText(p.name.take(90))
                isAllCaps = false
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setOnClickListener { choose(p) }
            })
        }
    }

    private fun choose(p: Place) {
        NavState.destination = Place(p.name.substringBefore(",").trim().ifEmpty { p.name }, p.pos)
        results.removeAllViews()
        NavState.status = "Tujuan dipilih. Tekan Mulai navigasi."
        refresh()
    }

    private fun handleShare(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val shared = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
        NavState.status = "Membaca lokasi dari Google Maps..."
        refresh()
        val near = NavState.lastFix ?: lastKnown()
        io.execute {
            val p = try { Places.fromShared(shared, near) } catch (e: Exception) { null }
            runOnUiThread {
                if (p != null) choose(p) else { NavState.status = "Lokasi dari link tidak terbaca: coba cari manual"; refresh() }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun lastKnown(): LatLng? = try {
        val lm = getSystemService(LOCATION_SERVICE) as LocationManager
        (lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER))
            ?.let { LatLng(it.latitude, it.longitude) }
    } catch (_: SecurityException) { null }

    private fun askPermissions() {
        val want = ArrayList<String>()
        want.add(Manifest.permission.ACCESS_FINE_LOCATION)
        want.add(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= 31) want.add(Manifest.permission.BLUETOOTH_CONNECT)
        if (Build.VERSION.SDK_INT >= 33) want.add(Manifest.permission.POST_NOTIFICATIONS)
        val missing = want.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), 1)
    }

    @Suppress("unused")
    private fun hide(v: View) { v.visibility = View.GONE }
}
