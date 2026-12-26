package dev.fit3companion

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/** One manoeuvre of the route: where it is (distance along the route) and what to do there. */
data class Step(
    val startS: Double,       // metres from the start of the route to this manoeuvre
    val type: String,         // OSRM maneuver.type: turn, new name, depart, arrive, roundabout, fork, ...
    val modifier: String,     // left, right, slight left, sharp right, straight, uturn, ...
    val exit: Int,            // roundabout exit number, 0 if none
    val name: String,         // the road after the manoeuvre
)

class Route(val points: List<LatLng>, val steps: List<Step>, val durationS: Double) {
    /** the place itself; the route ends on the nearest road, which can be some way off */
    var target: LatLng? = null

    /** cum[i] = metres from points[0] to points[i] */
    val cum: DoubleArray = DoubleArray(points.size).also { c ->
        for (i in 1 until points.size) c[i] = c[i - 1] + Geo.distance(points[i - 1], points[i])
    }
    val total: Double get() = cum.last()

    /** The point at distance s along the route and the index of the segment it lies on. */
    fun pointAt(s: Double): Pair<LatLng, Int> {
        val d = s.coerceIn(0.0, total)
        var i = cum.binarySearch(d).let { if (it >= 0) it else -it - 2 }.coerceIn(0, points.size - 2)
        while (i < points.size - 2 && cum[i + 1] < d) i++
        val seg = cum[i + 1] - cum[i]
        val t = if (seg < 1e-6) 0.0 else (d - cum[i]) / seg
        return Geo.lerp(points[i], points[i + 1], t) to i
    }

    /** Direction of travel at s: bearing from the point at s to the point 25 m further on. */
    fun bearingAt(s: Double): Double {
        val a = pointAt(s).first
        val b = pointAt(minOf(s + 25.0, total)).first
        return if (Geo.distance(a, b) < 1.0) Geo.bearing(pointAt(maxOf(0.0, s - 25.0)).first, a) else Geo.bearing(a, b)
    }

    /**
     * Snaps a GPS fix onto the route near the last known segment.
     * Returns (distance along the route, distance of the fix from the route), or null for an empty route.
     */
    fun locate(p: LatLng, hintIndex: Int, window: Int = 80): Pair<Double, Double>? {
        if (points.size < 2) return null
        val from = if (hintIndex < 0) 0 else maxOf(0, hintIndex - 5)
        val to = if (hintIndex < 0) points.size - 2 else minOf(points.size - 2, hintIndex + window)
        var bestS = 0.0
        var bestD = Double.MAX_VALUE
        for (i in from..to) {
            val (t, d) = Geo.projectOnSegment(p, points[i], points[i + 1])
            if (d < bestD) { bestD = d; bestS = cum[i] + t * (cum[i + 1] - cum[i]) }
        }
        return bestS to bestD
    }

    /** The next manoeuvre after s (skips the departure), or null after the last one. */
    fun nextStep(s: Double): Step? = steps.firstOrNull { it.type != "depart" && it.startS > s + 3.0 }

    companion object {
        private const val UA = "fit3-companion/0.1 (Android)"

        /** Driving route from OSRM's public server (OpenStreetMap data). Blocking: call off the main thread. */
        @Throws(IOException::class)
        fun fetch(from: LatLng, to: LatLng): Route {
            val url = String.format(
                Locale.US,
                "https://router.project-osrm.org/route/v1/driving/%.6f,%.6f;%.6f,%.6f?overview=false&steps=true&geometries=geojson",
                from.lng, from.lat, to.lng, to.lat,
            )
            val json = JSONObject(Http.get(url, UA))
            if (json.optString("code") != "Ok") throw IOException("OSRM: " + json.optString("message", json.optString("code")))
            val route = json.getJSONArray("routes").getJSONObject(0)
            val legs = route.getJSONArray("legs")
            val pts = ArrayList<LatLng>()
            val starts = ArrayList<Int>()   // index in pts where each step begins
            val raw = ArrayList<JSONObject>()
            for (l in 0 until legs.length()) {
                val steps = legs.getJSONObject(l).getJSONArray("steps")
                for (k in 0 until steps.length()) {
                    val st = steps.getJSONObject(k)
                    val coords = st.getJSONObject("geometry").getJSONArray("coordinates")
                    starts.add(maxOf(0, pts.size - 1).let { if (pts.isEmpty()) 0 else it })
                    raw.add(st)
                    for (c in 0 until coords.length()) {
                        val xy = coords.getJSONArray(c)
                        val p = LatLng(xy.getDouble(1), xy.getDouble(0))
                        if (pts.isEmpty() || Geo.distance(pts.last(), p) > 0.2) pts.add(p)
                    }
                }
            }
            if (pts.size < 2) throw IOException("OSRM returned an empty route")
            val partial = Route(pts, emptyList(), 0.0)
            val steps = raw.mapIndexed { k, st ->
                val m = st.getJSONObject("maneuver")
                Step(
                    startS = partial.cum[starts[k].coerceIn(0, pts.size - 1)],
                    type = m.optString("type"),
                    modifier = m.optString("modifier", "straight"),
                    exit = m.optInt("exit", 0),
                    name = st.optString("name").ifEmpty { st.optString("ref") },
                )
            }
            return Route(pts, steps, route.optDouble("duration", 0.0)).also { it.target = to }
        }
    }
}

object Http {
    @Throws(IOException::class)
    fun get(url: String, ua: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 20000
        c.setRequestProperty("User-Agent", ua)
        try {
            val code = c.responseCode
            val body = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText() ?: ""
            if (code !in 200..299 && !body.trimStart().startsWith("{")) throw IOException("HTTP $code")
            return body
        } finally {
            c.disconnect()
        }
    }
}
