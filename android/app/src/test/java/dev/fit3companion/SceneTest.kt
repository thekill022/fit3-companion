package dev.fit3companion

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Builds a few scenes on the JVM and writes them to build/scenes/ (tools/render_scene.py draws them). */
class SceneTest {
    // a made-up drive: south 600 m, left (east) 400 m, right (south) 500 m, arrive
    private fun route(): Route {
        val pts = ArrayList<LatLng>()
        fun leg(a: LatLng, b: LatLng, n: Int) { for (k in 0 until n) pts.add(Geo.lerp(a, b, k / n.toDouble())) }
        val p0 = LatLng(-7.8000, 110.3600); val p1 = LatLng(-7.8054, 110.3600)
        val p2 = LatLng(-7.8054, 110.3636); val p3 = LatLng(-7.8099, 110.3636)
        leg(p0, p1, 12); leg(p1, p2, 8); leg(p2, p3, 10); pts.add(p3)
        val r0 = Route(pts, emptyList(), 0.0)
        val c1 = r0.cum[12]; val c2 = r0.cum[20]
        val steps = listOf(
            Step(0.0, "depart", "straight", 0, "Jl. Parangtritis"),
            Step(c1, "turn", "left", 0, "Jl. Sisingamangaraja"),
            Step(c2, "turn", "right", 0, "Jl. Imogiri Barat"),
            Step(r0.total, "arrive", "straight", 0, ""),
        )
        return Route(pts, steps, 240.0)
    }

    /** build/scenes: English (README pictures, emulator test); build/scenes-id: Indonesian (promo pictures) */
    @Test fun scenes() {
        for ((dir, indonesian) in listOf("build/scenes" to false, "build/scenes-id" to true)) {
            Str.id = indonesian
            val out = File(dir).apply { mkdirs() }
            val r = route()
            for ((name, s) in listOf("start" to 0.0, "near-left" to r.steps[1].startS - 90, "after-left" to r.steps[1].startS + 40, "near-end" to r.total - 120)) {
                val sc = SceneBuilder.nav(r, s, r.bearingAt(s), r.nextStep(s), 1_700_000_000_000L)
                val bytes = sc.encode(1)
                assertTrue("$name: ${sc.lines.size} lines, ${sc.pointCount()} points", sc.lines.size <= 24 && sc.pointCount() <= 400 && sc.labels.size <= 8)
                File(out, "$name.dat").writeBytes(bytes)
            }
            // standing in a car park 90 m west of the route, facing north: the route is to the right
            val me = LatLng(-7.8012, 110.3592)
            val js = r.locate(me, -1)!!.first
            val join = SceneBuilder.nav(r, 0.0, 0.0, r.nextStep(0.0), 1_700_000_000_000L, me, js)
            assertTrue("join: points right", join.lines.size <= 24 && join.labels.any { it.text == Str.toRoute })
            File(out, "join.dat").writeBytes(join.encode(1))
            // the place is 120 m past the end of the road (an alley not in OpenStreetMap); you stand at the end
            val r2 = route().also { it.target = LatLng(-7.8099, 110.3647) }
            val end = r2.points.last()
            val last = SceneBuilder.nav(r2, r2.total, 180.0, null, 1_700_000_000_000L, end, r2.total, lastLeg = true)
            assertTrue("last leg: points to the place", last.labels.any { it.text == Str.lastLeg })
            File(out, "last-leg.dat").writeBytes(last.encode(1))
            File(out, "test.dat").writeBytes(TestScene.build().encode(1))
            File(out, "idle.dat").writeBytes(SceneBuilder.idle(Str.routing, "Pantai Parangtritis").encode(1))
        }
        Str.id = false
    }
}
