package dev.fit3companion

import org.json.JSONArray
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

data class Place(val name: String, val pos: LatLng)

/** Finding the destination: OpenStreetMap search (Nominatim) and links shared from Google Maps. Blocking calls. */
object Places {
    private const val UA = "fit3-companion/0.1 (Android)"

    @Throws(IOException::class)
    fun search(query: String, near: LatLng?): List<Place> {
        var url = "https://nominatim.openstreetmap.org/search?format=jsonv2&limit=6&countrycodes=id&accept-language=id&q=" +
            URLEncoder.encode(query, "UTF-8")
        if (near != null) {
            url += String.format(Locale.US, "&viewbox=%.4f,%.4f,%.4f,%.4f", near.lng - 0.6, near.lat + 0.6, near.lng + 0.6, near.lat - 0.6)
        }
        val arr = JSONArray(Http.get(url, UA))
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Place(o.optString("display_name"), LatLng(o.getString("lat").toDouble(), o.getString("lon").toDouble()))
        }
    }

    /**
     * Text shared by Google Maps ("Pantai Parangtritis\nhttps://maps.app.goo.gl/..."): follows the link and reads the
     * coordinates in the final address. Falls back to searching the place name.
     */
    @Throws(IOException::class)
    fun fromShared(text: String, near: LatLng?): Place? {
        coords(text)?.let { return Place(nameOf(text), it) }
        val link = Regex("https?://\\S+").find(text)?.value
        if (link != null) {
            val finalUrl = resolve(link)
            coords(URLDecoder.decode(finalUrl, "UTF-8"))?.let { return Place(nameOf(text), it) }
        }
        val name = nameOf(text)
        if (name.isBlank()) return null
        return search(name, near).firstOrNull()
    }

    private fun nameOf(text: String) = text.replace(Regex("https?://\\S+"), "").trim().lines().firstOrNull()?.trim().orEmpty()

    /** "!3d-8.02!4d110.33" (a place), "@-8.02,110.33" (the map view), "q=-8.02,110.33", "geo:-8.02,110.33" */
    fun coords(s: String): LatLng? {
        val num = "(-?\\d{1,3}\\.\\d+)"
        val patterns = listOf(
            Regex("!3d$num!4d$num"),
            Regex("[?&](?:q|query|destination|daddr|ll)=$num,\\s*$num"),
            Regex("geo:$num,$num"),
            Regex("@$num,$num"),
        )
        for (p in patterns) {
            val m = p.find(s) ?: continue
            val lat = m.groupValues[1].toDouble()
            val lng = m.groupValues[2].toDouble()
            if (lat in -90.0..90.0 && lng in -180.0..180.0) return LatLng(lat, lng)
        }
        return null
    }

    /** follows up to 8 redirects by hand (HttpURLConnection does not follow them across hosts) */
    private fun resolve(start: String): String {
        var url = start
        repeat(8) {
            val c = URL(url).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 10000
            c.readTimeout = 10000
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13)")
            try {
                val code = c.responseCode
                val loc = c.getHeaderField("Location")
                if (code in 300..399 && loc != null) {
                    url = URL(URL(url), loc).toString()
                    if (coords(URLDecoder.decode(url, "UTF-8")) != null) return url
                } else {
                    return url
                }
            } finally {
                c.disconnect()
            }
        }
        return url
    }
}
