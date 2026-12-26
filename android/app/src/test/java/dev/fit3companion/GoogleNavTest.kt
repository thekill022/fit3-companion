package dev.fit3companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Google Maps' navigation notification, in the shapes it comes in (title, text, sub text). */
class GoogleNavTest {
    private fun p(title: String, text: String, sub: String = "") = GMapsParser.parse(title, text, sub, null)!!

    @Test fun indonesian() {
        val a = p("250 m", "Belok kiri ke Jl. Brawijaya", "12 mnt · 4,3 km · 14.05")
        assertEquals(Arrow.LEFT, a.arrow); assertEquals("250 m", a.distance); assertEquals(250.0, a.metres!!, 0.1)
        assertEquals("Jl. Brawijaya", a.road)
        val b = p("1,2 km - Belok kanan", "Jl. Ringroad Selatan")
        assertEquals(Arrow.RIGHT, b.arrow); assertEquals(1200.0, b.metres!!, 0.1); assertEquals("Belok kanan", b.road)
        assertEquals(Arrow.UTURN, p("80 m", "Putar balik").arrow)
        assertEquals(Arrow.ROUNDABOUT, p("300 m", "Di bundaran, ambil jalan keluar ke-2 ke Jl. Godean").arrow)
        assertEquals(Arrow.SLIGHT_LEFT, p("500 m", "Tetap di kiri ke Jl. Magelang").arrow)
        assertEquals(Arrow.STRAIGHT, p("2 km", "Lurus terus di Jl. Wates").arrow)
        assertTrue(p("Anda telah tiba", "Buzzstop Coffee").arrived)
    }

    @Test fun english() {
        val a = p("0.3 mi", "Turn right onto Main St")
        assertEquals(Arrow.RIGHT, a.arrow); assertEquals("Main St", a.road); assertEquals(482.8, a.metres!!, 1.0)
        assertEquals(Arrow.SHARP_LEFT, p("50 m", "Sharp left").arrow)
        assertEquals(Arrow.SLIGHT_RIGHT, p("200 m", "Keep right at the fork").arrow)
        assertTrue(p("You have arrived", "").arrived)
    }

    @Test fun googleSpaces() {
        // Google puts a narrow no-break space between number and unit: the watch font has no such glyph
        val a = p("70 m", "Belok kanan ke Jl. Godean", "5 mnt · 1,2 km · 14.05")
        assertEquals("70 m", a.distance); assertEquals(70.0, a.metres!!, 0.1); assertEquals(Arrow.RIGHT, a.arrow)
        assertEquals("Jl. Godean", a.road)
        assertEquals("5 mnt - 1,2 km - 14.05", Scene.ascii(a.summary))
        assertEquals("70 m - Jl. Godean", Scene.ascii("70 m – Jl. Godean"))
    }

    @Test fun watchScene() {
        Str.id = true
        val g = p("250 m", "Belok kiri ke Jl. Brawijaya", "12 mnt · 4,3 km · 14.05")
        val me = LatLng(-7.8100, 110.3200)
        val trail = (0..20).map { LatLng(-7.8100 - (20 - it) * 0.0002, 110.3200) }   // came from the south
        val sc = SceneBuilder.google(g, trail, me, 0.0)
        assertTrue(sc.lines.size <= 24 && sc.labels.size <= 8 && sc.pointCount() <= 400)
        File("build/scenes-id").mkdirs()
        File("build/scenes-id/google.dat").writeBytes(sc.encode(1))
        // a place picked in the app: our route on the map, Google's instruction in the banner and at the bottom
        val pts = ArrayList<LatLng>()
        for (k in 0 until 12) pts.add(Geo.lerp(LatLng(-7.8000, 110.3600), LatLng(-7.8054, 110.3600), k / 12.0))
        for (k in 0..8) pts.add(Geo.lerp(LatLng(-7.8054, 110.3600), LatLng(-7.8054, 110.3636), k / 8.0))
        val r = Route(pts, listOf(Step(0.0, "depart", "straight", 0, ""), Step(600.0, "turn", "left", 0, "Jl. Brawijaya")), 120.0)
        val s = r.cum[12] - 250
        val withRoute = SceneBuilder.nav(r, s, r.bearingAt(s), r.nextStep(s), 1_700_000_000_000L, google = g)
        assertTrue(withRoute.labels.any { it.text.startsWith("12 mnt") })
        File("build/scenes-id/google-route.dat").writeBytes(withRoute.encode(1))
        Str.id = false
    }
}
