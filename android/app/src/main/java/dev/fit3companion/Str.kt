package dev.fit3companion

import java.util.Locale

/**
 * The app's text in English and Indonesian, picked from the phone's language. Plain Kotlin (no Android
 * resources) so the scene builder and its unit tests use the same strings. The watch fonts are ASCII only.
 */
object Str {
    /** true when the phone is set to Indonesian ("in" on older Android, "id" on newer) */
    @Volatile var id: Boolean = Locale.getDefault().language in setOf("in", "id")

    private fun t(en: String, idn: String) = if (id) idn else en

    // ---- watch
    val waitGps get() = t("Waiting for GPS", "Menunggu GPS")
    val waitGpsBody get() = t("Make sure location is on", "Pastikan lokasi HP menyala")
    val routing get() = t("Finding route", "Menghitung rute")
    val finished get() = t("Trip finished", "Navigasi selesai")
    val finishedBody get() = t("Pick a new place on the phone", "Pilih tujuan baru di HP")
    val arrived get() = t("You have arrived", "Tiba di tujuan")
    val destination get() = t("Destination", "Tujuan")
    val googleTitle get() = t("Google Maps mode", "Mode Google Maps")
    val googleStart get() = t("Start navigation in Google Maps", "Mulai navigasi di Google Maps")
    val googleStartAgain get() = t("Start a new trip in Google Maps", "Mulai rute baru di Google Maps")
    val googleWaiting get() = t("Waiting for Google Maps navigation...", "Menunggu navigasi Google Maps...")
    val arrivedShort get() = t("Arrived", "Tiba")
    val now get() = t("Now", "Sekarang")
    val modeOwn get() = t("Own route", "Rute sendiri")
    val modeGoogle get() = t("Google Maps", "Google Maps")
    val googleHow get() = t(
        "Pick a place below (search, or Share from Google Maps), then tap Start in Google Maps: Google gives the turns, distance and arrival, the watch also draws the route line.\nOr tap Connect and start navigation in Google Maps yourself: turns and your trail only, no route line.",
        "Pilih tujuan di bawah (cari, atau Bagikan dari Google Maps), lalu tekan Mulai di Google Maps: belokan, jarak, dan status tiba dari Google, jam juga menggambar garis rutenya.\nAtau tekan Hubungkan lalu mulai navigasi sendiri di Google Maps: hanya belokan dan jejakmu, tanpa garis rute.")
    val connect get() = t("Connect to Google Maps", "Hubungkan ke Google Maps")
    val clear get() = t("✕ Clear", "✕ Hapus")
    val startGoogle get() = t("Start in Google Maps", "Mulai di Google Maps")
    val allowAccess get() = t(
        "Allow notification access for Fit3 Companion. If Android says it is restricted: App info → ⋮ → Allow restricted settings, then try again. Google Maps notifications must be on.",
        "Izinkan akses notifikasi untuk Fit3 Companion. Kalau Android bilang dibatasi: Info aplikasi → ⋮ → Izinkan setelan terbatas, lalu coba lagi. Notifikasi Google Maps harus menyala.")
    val toRoute get() = t("Go to the route", "Menuju jalur")
    val lastLeg get() = t("Place, straight", "Tujuan, lurus")
    val testRoad get() = t("Example St", "Jl. Contoh")

    // ---- manoeuvres
    val left get() = t("Turn left", "Belok kiri")
    val right get() = t("Turn right", "Belok kanan")
    val slightLeft get() = t("Keep left", "Agak ke kiri")
    val slightRight get() = t("Keep right", "Agak ke kanan")
    val sharpLeft get() = t("Sharp left", "Belok tajam kiri")
    val sharpRight get() = t("Sharp right", "Belok tajam kanan")
    val uturn get() = t("Make a U-turn", "Putar balik")
    val straight get() = t("Continue straight", "Lurus terus")
    val roundabout get() = t("Enter the roundabout", "Masuk bundaran")
    fun roundaboutExit(n: Int) = t("Roundabout, exit $n", "Bundaran, keluar $n")
    fun inDistance(what: String, d: String) = t("$what in $d", "$what dalam $d")

    // ---- phone: status
    val ready get() = t("Ready", "Siap")
    val stopped get() = t("Stopped", "Berhenti")
    val routingDots get() = t("Finding route...", "Menghitung rute...")
    val reroutingDots get() = t("Finding a new route...", "Menghitung ulang rute...")
    val noLocationPermission get() = t("Location permission not granted", "Izin lokasi belum diberikan")
    val gpsOff get() = t("GPS is off: turn location on", "GPS mati: nyalakan lokasi")
    fun routeSummary(d: String, min: Int) = t("Route $d, $min min", "Rute $d, $min menit")
    fun simRoute(d: String) = t("Simulation: route $d", "Simulasi: rute $d")
    fun routeFailed(e: String?) = t("Route failed: $e", "Rute gagal: $e")
    fun routingTo(name: String) = t("Finding route to $name", "Menghitung rute ke $name")
    val pickFirst get() = t("Pick a destination first", "Pilih tujuan dulu")
    val picked get() = t("Destination set. Tap Start.", "Tujuan dipilih. Tekan Mulai.")
    val readingShare get() = t("Reading the place from Google Maps...", "Membaca lokasi dari Google Maps...")
    val shareFailed get() = t("Could not read that link: try searching", "Link tidak terbaca: coba cari manual")

    // ---- phone: watch link
    val linkNone get() = t("Watch: nothing sent yet", "Jam: belum ada kiriman")
    val linkSendingTest get() = t("Watch: sending test...", "Jam: mengirim tes...")
    fun linkSent(time: String) = t("Watch: sent $time", "Jam: terkirim $time")
    fun linkFailed(e: String) = t("Watch: failed ($e)", "Jam: gagal ($e)")
    val btMissing get() = t("no Bluetooth", "Bluetooth tidak ada")
    val btOff get() = t("Bluetooth is off", "Bluetooth mati")
    val notPaired get() = t("Galaxy Fit3 is not paired", "Galaxy Fit3 belum di-pair")

    // ---- phone: screen
    val tagline get() = t("Turn-by-turn on your Galaxy Fit3", "Navigasi langsung di Galaxy Fit3")
    val searchHint get() = t("Search a place or paste a link", "Cari tempat atau tempel link")
    val searching get() = t("Searching...", "Mencari...")
    val searchFailed get() = t("Search failed: check the internet", "Gagal mencari: cek internet")
    val notFound get() = t("Nothing found in OpenStreetMap.", "Tidak ketemu di OpenStreetMap.")
    val shareTip get() = t("Tip: in Google Maps, open a place → Share → Fit3 Companion", "Tips: di Google Maps buka tempat → Bagikan → Fit3 Companion")
    fun searchInGoogle(q: String) = t("Not there? Search \"$q\" in Google Maps →", "Tidak ada? Cari \"$q\" di Google Maps →")
    val shareBack get() = t("In Google Maps: open the place → Share → Fit3 Companion", "Di Google Maps: buka tempatnya → Bagikan → Fit3 Companion")
    val approxWarn get() = t(
        "Approximate point: Google did not send coordinates and the place is not in OpenStreetMap, so this is its street or village; it can be off by up to a few km. For the exact point: tap here, long-press the place in Google Maps (Dropped pin) → Share → Fit3 Companion.",
        "Titik perkiraan: Google tidak mengirim koordinat dan tempat ini tidak ada di OpenStreetMap, jadi ini titik jalan/kelurahannya; bisa meleset sampai beberapa km. Untuk titik tepat: ketuk di sini, tekan lama tempatnya di Google Maps (Pin dijatuhkan) → Bagikan → Fit3 Companion.")
    fun noExact(q: String) = t("\"$q\" is not in OpenStreetMap. Find it in Google Maps, then Share it here:",
        "\"$q\" tidak ada di OpenStreetMap. Cari di Google Maps, lalu Bagikan ke sini:")
    val similar get() = t("Similar, but not the same", "Mirip, tapi tidak persis")
    val recent get() = t("Recent", "Terakhir")
    val destTitle get() = t("Destination", "Tujuan")
    val noDest get() = t("Not set yet", "Belum dipilih")
    val start get() = t("Start navigation", "Mulai navigasi")
    val stop get() = t("Stop", "Berhenti")
    val simulate get() = t("Simulate the drive (12 m/s, no walking needed)", "Simulasi perjalanan (12 m/s, tanpa jalan)")
    val sendTest get() = t("Send a test screen to the watch", "Kirim layar tes ke jam")
    val footer get() = t(
        "The watch needs fit3-toolkit's Application Hub. Open \"Companion\" on the watch. The phone can stay in your pocket: GPS and Bluetooth keep running with the screen off.",
        "Jam harus memakai Application Hub dari fit3-toolkit. Buka \"Companion\" di jam. HP boleh di kantong: GPS dan Bluetooth tetap jalan saat layar mati.")
    val batteryWarn get() = t(
        "Battery saver can pause navigation with the screen off. Tap to allow Fit3 Companion to run, and remove it from Samsung's Sleeping apps.",
        "Penghemat baterai bisa menghentikan navigasi saat layar mati. Ketuk untuk mengizinkan, dan keluarkan Fit3 Companion dari Aplikasi tidur di Samsung.")
    val notifChannel get() = t("Navigation", "Navigasi")
    val yourLocation get() = t("Coordinates", "Koordinat")
}
