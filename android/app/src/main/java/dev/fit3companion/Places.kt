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

/** approx: only the street or village of the address was found, the point may be off by hundreds of metres */
/** query: Google's own "name, address" of a place shared from Google Maps; Google Maps mode navigates with it, so
 *  Google finds the exact place itself (our point is only used to draw the route line) */
data class Place(val name: String, val pos: LatLng, val address: String = "", val approx: Boolean = false, val query: String = "")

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

    /** Google's geocoder on the phone (GoogleGeocode.kt), set by the app; null in unit tests */
    @Volatile var googleGeocoder: ((String, LatLng?) -> LatLng?)? = null

    /**
     * Text shared by Google Maps ("Pantai Parangtritis" + a maps.app.goo.gl link): follows the link and reads the
     * coordinates in the final address. Links shared from the Google Maps app often lead to an address with no
     * coordinates, only "/maps/place/<name>, <street>, ...>/data=...!1s0x<cell>:0x...": then Google's geocoder on the
     * phone is asked for the place by its name and address. Without it, the place id (S2.kt) or the address text
     * give an approximate point.
     */
    @Throws(IOException::class)
    fun fromShared(text: String, near: LatLng?): Place? {
        coords(text)?.let { return Place(latinName(nameOf(text)).ifBlank { Str.yourLocation }, it) }
        val link = Regex("""https?://\S+""").find(text)?.value
        if (link != null) {
            val finalUrl = decode(resolve(link))
            val raw = placeText(finalUrl).orEmpty()
            val label = placeText(finalUrl)?.let(::latinName)
            val name = label?.substringBefore(",")?.trim()?.ifBlank { null } ?: latinName(nameOf(text)).ifBlank { Str.destination }
            val address = label?.substringAfter(",", "")?.trim().orEmpty()
            coords(finalUrl)?.let { return Place(name, it, address) }   // Google's own coordinates: exact
            // no coordinates in the link: ask Google's geocoder (on the phone) for the place by its name and address
            if (raw.isNotBlank()) googleGeocoder?.let { geo -> try { geo(raw, near) } catch (_: Exception) { null } }
                ?.let { return Place(name, it, address, query = raw) }
            // no coordinates in the address: the place id ("0x<S2 cell>:0x...") usually says where the place is,
            // but not always (seen 7 km off for a new place), so it is checked against the address
            val hint = S2.fromGoogle(finalUrl)
            if (label != null) fromText(label, near, hint)?.let { return it.copy(query = raw) }
            if (hint != null) return Place(name, hint, address, approx = true, query = raw)
        }
        val name = latinName(nameOf(text))
        if (name.isBlank()) return null
        return fromText(name, near)
    }

    /** "<name>, <street>, <village>, <district>, <city> <postcode>" from a Google Maps address */
    private fun placeText(url: String): String? {
        val m = Regex("/maps/place/([^/?@]+)").find(url) ?: Regex("[?&]q=([^&]+)").find(url) ?: return null
        return m.groupValues[1].replace('+', ' ').trim().takeIf { it.isNotEmpty() && coords("q=$it") == null }
    }

    /**
     * A place from its name and address: the address is looked up (made shorter until something is found), then the
     * name is searched near it. The exact place if it is in OpenStreetMap within 2 km, else the address point,
     * marked as approximate.
     */
    fun fromText(label: String, near: LatLng?, hint: LatLng? = null): Place? {
        val parts = label.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return null
        val name = parts[0]
        val addr = parts.drop(1)
        // the search engines want short addresses: two parts at a time (street + village, village + district, ...)
        val clean = addr.map(::cleanPart).filter { it.length >= 3 }
        var anchor: Place? = null
        for (k in 0 until maxOf(1, clean.size - 1)) {
            if (clean.isEmpty()) break
            val q = clean.subList(k, minOf(clean.size, k + 2)).joinToString(", ")
            anchor = try { search(q, near).firstOrNull() } catch (_: IOException) { null }
            if (anchor != null) break
        }
        // the place id's point, if it agrees with the address (within 2 km of its street or village)
        if (hint != null && anchor != null && Geo.distance(hint, anchor.pos) < 2000) return Place(name, hint, addr.joinToString(", "))
        if (hint != null && anchor == null && addr.isEmpty()) return Place(name, hint, "", approx = true)
        val around = anchor?.pos ?: near
        val named = try { search(name, around) } catch (_: IOException) { emptyList() }
            .firstOrNull { p -> matchesAll(p, name) && (anchor == null || Geo.distance(p.pos, anchor.pos) < 2000) }
        if (named != null) return named.copy(name = name, address = addr.joinToString(", ").ifBlank { named.address })
        if (anchor != null) return Place(name, anchor.pos, addr.joinToString(", "), approx = true)
        return null
    }

    /** "Kec. Kasihan" -> "Kasihan", "Jl. Kartini No.4" -> "Jl. Kartini", "... Yogyakarta 55223" -> "... Yogyakarta" */
    private fun cleanPart(p: String): String = p
        .replace(Regex("""\b\d{5}\b"""), "")
        .replace(Regex("""\b(No|Nomor|Blok|RT|RW)\.?\s*[\w/.-]*""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\b(Kec|Kecamatan|Kab|Kabupaten|Kota|Kel|Kelurahan|Desa|Provinsi|Daerah Istimewa|Special Region of|Regency|City|Province|Sub-?district)\b\.?""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\s+"""), " ").trim()

    /** every word of the query appears in the place's name or address */
    fun matchesAll(p: Place, query: String): Boolean {
        val hay = words(p.name + " " + p.address)
        return words(query).filter { it.length >= 2 }.all { w -> hay.any { it.startsWith(w) } }
    }

    private fun nameOf(text: String) = text.replace(Regex("https?://\\S+"), "").trim().lines().firstOrNull()?.trim().orEmpty()

    /** "!3d-8.02!4d110.33" (a place), "@-8.02,110.33" (the map view), "q=-8.02,110.33", "geo:-8.02,110.33" */
    fun coords(s: String): LatLng? {
        val num = "(-?\\d{1,3}\\.\\d+)"
        fun ok(lat: Double, lng: Double) = lat in -90.0..90.0 && lng in -180.0..180.0
        // a shared route ("/maps/dir/..."): its last stop is the destination, either "!1d<lng>!2d<lat>" in the data
        // part, or "/<lat>,<lng>" in the path
        if (s.contains("/maps/dir/")) {
            Regex("!1d$num!2d$num").findAll(s).lastOrNull()?.let { m ->
                val lng = m.groupValues[1].toDouble(); val lat = m.groupValues[2].toDouble()
                if (ok(lat, lng)) return LatLng(lat, lng)
            }
            Regex("/$num,\\s*$num(?=/|$|\\?)").findAll(s.substringBefore("/data=").substringBefore("/@")).lastOrNull()?.let { m ->
                val lat = m.groupValues[1].toDouble(); val lng = m.groupValues[2].toDouble()
                if (ok(lat, lng)) return LatLng(lat, lng)
            }
        }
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
    /**
     * Follows the short link by hand (HttpURLConnection does not follow redirects across hosts) until an address
     * with coordinates; if a phone user agent gets none, tries again as a desktop browser. Pages answered with
     * 200 are searched for a Google Maps address inside them.
     */
    private fun resolve(start: String): String {
        var best = start
        for (ua in listOf(UA_PHONE, UA_DESKTOP)) {
            val got = follow(start, ua)
            if (coords(decode(got)) != null) return got
            if (best == start) best = got
        }
        return best
    }

    private fun follow(start: String, ua: String): String {
        var url = start
        repeat(8) {
            val c = URL(url).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 12000
            c.readTimeout = 12000
            c.setRequestProperty("User-Agent", ua)
            c.setRequestProperty("Accept-Language", if (Str.id) "id,en" else "en")
            try {
                val code = c.responseCode
                val loc = c.getHeaderField("Location")
                if (code in 300..399 && loc != null) {
                    // Android browsers get "intent://...;S.browser_fallback_url=<the web address>;end"
                    url = if (loc.startsWith("intent:")) {
                        Regex("""S\.browser_fallback_url=([^;]+)""").find(loc)?.groupValues?.get(1)?.let(::decode)
                            ?: ("https://" + loc.removePrefix("intent://").substringBefore("#"))
                    } else URL(URL(url), loc).toString()
                    if (coords(decode(url)) != null) return url
                } else {
                    // a page instead of a redirect: look for a Google Maps address in it
                    val body = try { c.inputStream.bufferedReader().use { it.readText() } } catch (_: IOException) { "" }
                    Regex("""https://www\.google\.[a-z.]+/maps/[^"'\s<>\\]+""").findAll(body)
                        .map { it.value.replace("\u0026", "&").replace("&amp;", "&") }
                        .firstOrNull { coords(decode(it)) != null }?.let { return it }
                    return url
                }
            } finally {
                c.disconnect()
            }
        }
        return url
    }

    /** URLDecoder throws on a stray '%': keep the text as it is then */
    fun decode(s: String): String = try { URLDecoder.decode(s, "UTF-8") } catch (_: IllegalArgumentException) { s }

    /** names from Google Maps can carry a second script (Javanese, Arabic...): the watch shows Latin letters only */
    fun latinName(s: String): String {
        val kept = s.filter { it.code < 0x0250 || it in "–—’‘“”" }.replace(Regex("""\s+"""), " ").trim().trimEnd('-', '|', '/', ',')
        return kept.ifBlank { s }.trim()
    }

    private const val UA_PHONE = "Mozilla/5.0 (Linux; Android 13)"   // a full Chrome one gets intent:// links
    private const val UA_DESKTOP = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36"
}
