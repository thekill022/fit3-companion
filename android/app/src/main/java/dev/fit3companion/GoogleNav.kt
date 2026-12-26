package dev.fit3companion

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Google Maps mode: Google Maps plans the route, knows where you are and when you arrive; its turn-by-turn
 * notification (distance, instruction, road, trip summary, arrow picture) is read here and shown on the watch.
 */
data class GMaps(
    val arrow: Arrow,
    val distance: String,        // as Google wrote it, e.g. "250 m", "1,2 km"
    val metres: Double?,         // the same in metres, if it could be read
    val road: String,            // road or instruction for the banner
    val summary: String,         // "12 mnt · 4,3 km · 14.05"
    val arrived: Boolean,
    val at: Long = System.currentTimeMillis(),
)

object GMapsParser {
    private val DIST = Regex("""(\d+(?:[.,]\d+)?)\s*(km|m|mi|ft|yd)\b""", RegexOption.IGNORE_CASE)

    /** Google writes "70\u202Fm": turn its special spaces (no-break, narrow no-break, thin) into plain ones */
    private val ODD_SPACE = Regex("""[\p{Zs}\x{200B}\x{FEFF}]""")
    private fun plain(s: String) = s.replace(ODD_SPACE, " ")

    fun parse(title0: String, text0: String, sub0: String, icon: Bitmap?): GMaps? {
        val title = plain(title0); val text = plain(text0); val sub = plain(sub0)
        if (title.isBlank() && text.isBlank()) return null
        val dm = DIST.find(title) ?: DIST.find(text)
        val distance = dm?.value?.trim().orEmpty()
        val metres = dm?.let {
            val v = it.groupValues[1].replace(',', '.').toDoubleOrNull()
            when (it.groupValues[2].lowercase()) {
                "km" -> v?.times(1000)
                "mi" -> v?.times(1609.3)
                "ft" -> v?.times(0.3048)
                "yd" -> v?.times(0.9144)
                else -> v
            }
        }
        // the instruction: the title without its distance (Google writes "250 m - Belok kiri", or the two apart)
        val titleRest = if (dm != null && DIST.find(title) != null) title.replace(dm.value, "").trim(' ', '-', '·', '–', '/') else title
        val instruction = listOf(titleRest, text).firstOrNull { it.isNotBlank() && DIST.matchEntire(it.trim()) == null }.orEmpty()
        val all = "$title $text".lowercase()
        val arrived = ARRIVED.any { all.contains(it) }
        val arrow = if (arrived) Arrow.ARRIVE else fromText(all) ?: fromPicture(icon) ?: Arrow.STRAIGHT
        val road = roadOf(instruction, text)
        return GMaps(arrow, distance, metres, road, sub.trim(), arrived)
    }

    private val ARRIVED = listOf("telah tiba", "anda tiba", "tiba di", "you have arrived", "arrived", "you've arrived", "has arrived")

    /** the arrow from the words, Indonesian and English (most specific first) */
    fun fromText(s: String): Arrow? = when {
        has(s, "putar balik", "u-turn", "u turn", "uturn") -> Arrow.UTURN
        has(s, "bundaran", "roundabout", "rotary") -> Arrow.ROUNDABOUT
        has(s, "tajam ke kiri", "belok tajam kiri", "tajam kiri", "sharp left") -> Arrow.SHARP_LEFT
        has(s, "tajam ke kanan", "belok tajam kanan", "tajam kanan", "sharp right") -> Arrow.SHARP_RIGHT
        has(s, "agak ke kiri", "sedikit ke kiri", "serong kiri", "tetap di kiri", "tetap di lajur kiri", "jalur kiri",
            "slight left", "bear left", "keep left", "fork left") -> Arrow.SLIGHT_LEFT
        has(s, "agak ke kanan", "sedikit ke kanan", "serong kanan", "tetap di kanan", "tetap di lajur kanan", "jalur kanan",
            "slight right", "bear right", "keep right", "fork right") -> Arrow.SLIGHT_RIGHT
        has(s, "belok kiri", "ke kiri", "turn left", " left") -> Arrow.LEFT
        has(s, "belok kanan", "ke kanan", "turn right", " right") -> Arrow.RIGHT
        has(s, "lurus", "terus", "continue", "head ", "straight", "menuju") -> Arrow.STRAIGHT
        else -> null
    }

    private fun has(s: String, vararg w: String) = w.any { s.contains(it) }

    /**
     * The arrow from Google's picture when the words say nothing: where the head is. The picture is a light arrow
     * on a transparent ground; the top third holds the head: left of the shaft, right of it, or above it.
     */
    fun fromPicture(b: Bitmap?): Arrow? {
        if (b == null || b.width < 8 || b.height < 8) return null
        var n = 0; var sx = 0.0
        var nAll = 0; var sxAll = 0.0
        for (y in 0 until b.height) for (x in 0 until b.width) {
            val c = b.getPixel(x, y)
            if (Color.alpha(c) < 128 || Color.red(c) + Color.green(c) + Color.blue(c) < 300) continue
            nAll++; sxAll += x
            if (y < b.height / 3) { n++; sx += x }
        }
        if (n < 5 || nAll < 20) return null
        val head = sx / n / b.width - 0.5          // -0.5..0.5, where the head is
        val body = sxAll / nAll / b.width - 0.5
        val d = head - body
        return when {
            d < -0.12 -> Arrow.LEFT
            d > 0.12 -> Arrow.RIGHT
            else -> Arrow.STRAIGHT
        }
    }

    /** "Belok kiri ke Jl. Brawijaya" -> "Jl. Brawijaya"; otherwise the instruction itself */
    private fun roadOf(instruction: String, text: String): String {
        val m = Regex("""\b(?:ke|onto|on|toward|towards|menuju|ke arah)\s+(.+)$""", RegexOption.IGNORE_CASE).find(instruction)
        val r = m?.groupValues?.get(1)?.trim()
        return when {
            !r.isNullOrBlank() -> r
            instruction.isNotBlank() -> instruction
            else -> text
        }.trim()
    }
}

/** Reads Google Maps' navigation notification (needs "Notification access" for this app). */
class GoogleListener : NotificationListenerService() {
    override fun onListenerConnected() {
        try { activeNotifications?.filter { it.packageName == MAPS }?.forEach { read(it) } } catch (_: Exception) {}
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn?.packageName == MAPS) read(sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn?.packageName != MAPS || (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if (!sbn.isOngoing) return
        NavState.gmaps = null
        NavState.gmapsEnded = System.currentTimeMillis()
        NavState.onGmaps?.invoke()
    }

    private fun read(sbn: StatusBarNotification) {
        val n = sbn.notification
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0 || !sbn.isOngoing) return   // only the navigation one
        val e = n.extras ?: return
        fun cs(k: String) = e.getCharSequence(k)?.toString()?.trim().orEmpty()
        val title = cs(Notification.EXTRA_TITLE).ifBlank { cs(Notification.EXTRA_TITLE_BIG) }
        val text = cs(Notification.EXTRA_TEXT).ifBlank { cs(Notification.EXTRA_BIG_TEXT) }
        val g = GMapsParser.parse(title, text, cs(Notification.EXTRA_SUB_TEXT), icon(this, n)) ?: return
        NavState.gmaps = g
        NavState.onGmaps?.invoke()
        // Google Maps mode with a shared place, not running yet (the app was closed): start it
        if (!NavState.running && Prefs.google(this) && NavState.destination != null) {
            try {
                val i = Intent(this, NavService::class.java)
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
            } catch (_: Exception) {}
        }
    }

    private fun icon(ctx: Context, n: Notification): Bitmap? = try {
        val d = n.getLargeIcon()?.loadDrawable(ctx)
        if (d == null) null else Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888).also {
            d.setBounds(0, 0, 48, 48); d.draw(Canvas(it))
        }
    } catch (_: Exception) { null }

    companion object {
        const val MAPS = "com.google.android.apps.maps"

        fun granted(ctx: Context): Boolean {
            val flat = android.provider.Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners").orEmpty()
            return flat.split(':').any { it.startsWith(ctx.packageName + "/") }
        }
    }
}

/** Small saved settings. */
object Prefs {
    fun google(ctx: Context) = ctx.getSharedPreferences("settings", 0).getBoolean("google", false)
    fun setGoogle(ctx: Context, on: Boolean) = ctx.getSharedPreferences("settings", 0).edit().putBoolean("google", on).apply()
}
