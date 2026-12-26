package dev.fit3companion

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

data class LatLng(val lat: Double, val lng: Double)

/** Flat-earth helpers around a reference point: fine for the few kilometres a watch screen shows. */
object Geo {
    private const val R = 6371000.0

    fun distance(a: LatLng, b: LatLng): Double {
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLng = Math.toRadians(b.lng - a.lng)
        val h = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLng / 2) * sin(dLng / 2)
        return 2 * R * atan2(sqrt(h), sqrt(1 - h))
    }

    /** Initial bearing from a to b, degrees clockwise from north, 0..360. */
    fun bearing(a: LatLng, b: LatLng): Double {
        val p1 = Math.toRadians(a.lat)
        val p2 = Math.toRadians(b.lat)
        val dl = Math.toRadians(b.lng - a.lng)
        val y = sin(dl) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
        return (Math.toDegrees(atan2(y, x)) + 360) % 360
    }

    /** Metres east (x) and north (y) of `origin`. */
    fun toLocal(origin: LatLng, p: LatLng): Pair<Double, Double> {
        val x = Math.toRadians(p.lng - origin.lng) * R * cos(Math.toRadians(origin.lat))
        val y = Math.toRadians(p.lat - origin.lat) * R
        return x to y
    }

    /** Projection of p onto segment a-b in local metres: (t in 0..1, distance from p). */
    fun projectOnSegment(p: LatLng, a: LatLng, b: LatLng): Pair<Double, Double> {
        val (bx, by) = toLocal(a, b)
        val (px, py) = toLocal(a, p)
        val len2 = bx * bx + by * by
        val t = if (len2 < 1e-6) 0.0 else ((px * bx + py * by) / len2).coerceIn(0.0, 1.0)
        return t to hypot(px - t * bx, py - t * by)
    }

    fun lerp(a: LatLng, b: LatLng, t: Double) = LatLng(a.lat + (b.lat - a.lat) * t, a.lng + (b.lng - a.lng) * t)
}
