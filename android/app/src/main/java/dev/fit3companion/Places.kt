package dev.fit3companion

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

data class Place(val name: String, val pos: LatLng, val address: String = "")

/**
 * Finding the destination. Two free OpenStreetMap search engines are asked at once and merged:
 *   Photon (komoot): typo-tolerant, matches as you type, ranks places near you first;
 *   Nominatim: exact addresses and the official names.
 * No country limit, results sorted by relevance and then distance. Also reads coordinates and Google Maps
 * links typed or pasted into the search box. Blocking calls.
 */
object Places {
    private const val UA = "fit3-companion/0.2 (Android)"
    private val pool = Executors.newFixedThreadPool(2)

    /** quick search while typing: Photon only (it is built for this), at most every half second */
    @Throws(IOException::class)
    fun suggest(query: String, near: LatLng?): List<Place> = rank(photon(query, near, 10), query, near).take(8)

    /** full search (Enter): both engines, merged */
    @Throws(IOException::class)
    fun search(query: String, near: LatLng?): List<Place> {
        val q = query.trim()
        val plain = Regex("""^(-?\d{1,3}\.\d+)\s*,\s*(-?\d{1,3}\.\d+)$""").find(q)
            ?.let { LatLng(it.groupValues[1].toDouble(), it.groupValues[2].toDouble()) }
        (plain ?: if (q.contains("://")) null else coords(q))?.let { return listOf(Place(Str.yourLocation, it, String.format(Locale.US, "%.5f, %.5f", it.lat, it.lng))) }
        if (Regex("https?://").containsMatchIn(q)) return listOfNotNull(fromShared(q, near))
        val a = pool.submit(Callable { photon(q, near, 10) })
        val b = pool.submit(Callable { nominatim(q, near) })
        val pa = try { a.get(15, TimeUnit.SECONDS) } catch (e: Exception) { null }
        val pb = try { b.get(15, TimeUnit.SECONDS) } catch (e: Exception) { null }
        if (pa == null && pb == null) throw IOException("search failed")
        val out = ArrayList<Place>()
        for (p in (pa.orEmpty() + pb.orEmpty())) {
            // the same place from both engines: within 150 m and the same name
            if (out.none { Geo.distance(it.pos, p.pos) < 150 && it.name.equals(p.name, ignoreCase = true) }) out.add(p)
        }
        return rank(out, q, near).take(12)
    }

    /**
     * Keeps the engines' order, but places that miss a word of the query go down (searching "rektorat umy",
     * "Gedung Rektorat UII" matches only one word of two), and so do far-away places (beyond 50 / 300 km).
     */
    fun rank(list: List<Place>, query: String, near: LatLng?): List<Place> {
        val words = words(query).filter { it.length >= 2 }.toSet()
        return list.withIndex().sortedBy { (i, p) ->
            val hay = words(p.name + " " + p.address)
            val missing = words.count { w -> hay.none { it.startsWith(w) } }
            val km = if (near == null) 0.0 else Geo.distance(near, p.pos) / 1000
            i + missing * 20.0 + when { km < 50 -> 0.0; km < 300 -> 4.0; else -> 12.0 + km / 1000 }
        }.map { it.value }
    }

    /** lower case, no accents, a few common Indonesian / English words made the same */
    private fun words(s: String): List<String> {
        val n = java.text.Normalizer.normalize(s.lowercase(Locale.ROOT), java.text.Normalizer.Form.NFD)
            .replace(Regex("""\p{Mn}+"""), "")
        return n.split(Regex("""[^\p{L}\p{N}]+""")).filter { it.isNotEmpty() }.map { ALIAS[it] ?: it }
    }

    private val ALIAS = mapOf(
        "university" to "universitas", "univ" to "universitas", "faculty" to "fakultas", "fak" to "fakultas",
        "gd" to "gedung", "building" to "gedung", "jl" to "jalan", "street" to "jalan", "st" to "jalan",
        "hospital" to "rumah", "rs" to "rumah", "mosque" to "masjid", "station" to "stasiun",
        "beach" to "pantai", "market" to "pasar", "school" to "sekolah",
    )

    private fun lang() = if (Str.id) "id" else "en"

    private fun photon(q: String, near: LatLng?, limit: Int): List<Place> {
        var url = "https://photon.komoot.io/api/?limit=$limit&q=" + URLEncoder.encode(q, "UTF-8")
        if (!Str.id) url += "&lang=en"
        if (near != null) url += String.format(Locale.US, "&lat=%.5f&lon=%.5f&location_bias_scale=0.3", near.lat, near.lng)
        val arr = JSONObject(Http.get(url, UA)).getJSONArray("features")
        return (0 until arr.length()).mapNotNull { i ->
            val f = arr.getJSONObject(i)
            val c = f.getJSONObject("geometry").getJSONArray("coordinates")
            val pr = f.getJSONObject("properties")
            val street = listOf(pr.optString("street"), pr.optString("housenumber")).filter { it.isNotBlank() }.joinToString(" ")
            val name = pr.optString("name").ifBlank { street }.ifBlank { return@mapNotNull null }
            val addr = listOf(if (street == name) "" else street, pr.optString("district"), pr.optString("city"),
                pr.optString("county"), pr.optString("state"), pr.optString("country"))
                .filter { it.isNotBlank() && it != name }.distinct().joinToString(", ")
            Place(name, LatLng(c.getDouble(1), c.getDouble(0)), addr)
        }
    }

    private fun nominatim(q: String, near: LatLng?): List<Place> {
        var url = "https://nominatim.openstreetmap.org/search?format=jsonv2&limit=8&accept-language=${lang()}&q=" +
            URLEncoder.encode(q, "UTF-8")
        if (near != null) {
            url += String.format(Locale.US, "&viewbox=%.4f,%.4f,%.4f,%.4f", near.lng - 1.0, near.lat + 1.0, near.lng + 1.0, near.lat - 1.0)
        }
        val arr = JSONArray(Http.get(url, UA))
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val full = o.optString("display_name")
            val name = o.optString("name").ifBlank { full.substringBefore(",") }
            Place(name, LatLng(o.getString("lat").toDouble(), o.getString("lon").toDouble()),
                full.split(",").map { it.trim() }.filter { it != name }.joinToString(", "))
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
        return search(name, near).firstOrNull()?.copy(name = name)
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
