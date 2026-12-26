package dev.fit3companion

import android.content.Context
import android.location.Geocoder

/**
 * Android's own geocoder. On phones with Google Play services it asks Google's place database, so it finds the
 * point of a place that is in Google Maps but not in OpenStreetMap. It is used for places shared from Google Maps
 * whose link carries only the name and address, not the coordinates.
 */
object GoogleGeocode {
    fun install(ctx: Context) {
        if (!Geocoder.isPresent()) return
        val app = ctx.applicationContext
        Places.googleGeocoder = { q, near -> lookup(app, q, near) }
    }

    @Suppress("DEPRECATION")   // the blocking call is fine here: share links are read on a worker thread
    private fun lookup(ctx: Context, q: String, near: LatLng?): LatLng? {
        val g = Geocoder(ctx)
        // first around you (1 degree, about 110 km), then anywhere
        val around = near?.let {
            try { g.getFromLocationName(q, 5, it.lat - 1, it.lng - 1, it.lat + 1, it.lng + 1) } catch (_: Exception) { null }
        }
        val list = around?.takeIf { it.isNotEmpty() } ?: try { g.getFromLocationName(q, 5) } catch (_: Exception) { null }
        val hit = list?.firstOrNull { it.hasLatitude() && it.hasLongitude() } ?: return null
        val p = LatLng(hit.latitude, hit.longitude)
        // a look-alike in another province is not the place you shared
        if (near != null && Geo.distance(near, p) > 300_000) return null
        return p
    }
}
