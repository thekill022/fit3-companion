package dev.fit3companion

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32

/** The scene file of watch/cn_scene.h: boxes, polylines and labels in watch pixels (256 x 402). */
class Scene {
    data class Rect(val x: Int, val y: Int, val w: Int, val h: Int, val color: Int, val radius: Int = 0)
    data class Line(val color: Int, val width: Int, val pts: List<Pair<Int, Int>>)
    data class Label(val x: Int, val y: Int, val w: Int, val font: Int, val align: Int, val color: Int, val text: String)

    val rects = ArrayList<Rect>()
    val lines = ArrayList<Line>()
    val labels = ArrayList<Label>()
    var keepAwake = true
    var vibId = 0
    var vibSeq = 0

    fun pointCount() = lines.sumOf { it.pts.size }

    /** adds a line if there is room left (24 lines, 400 points, 255 points per line) */
    fun addLine(color: Int, width: Int, pts: List<Pair<Int, Int>>): Boolean {
        if (pts.size < 2 || lines.size >= MAX_LINES) return false
        val room = MAX_PTS - pointCount()
        if (room < 2) return false
        lines.add(Line(color, width, pts.take(minOf(255, room))))
        return true
    }

    fun encode(seq: Long): ByteArray {
        require(rects.size <= MAX_RECTS && labels.size <= MAX_LABELS)
        val n = pointCount()
        val size = 16 + 12 * rects.size + 4 * lines.size + 4 * n + 38 * labels.size + 4
        val b = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
        b.putInt(MAGIC).putInt(seq.toInt())
        b.put(rects.size.toByte()).put(lines.size.toByte()).put(labels.size.toByte()).put(((if (keepAwake) 1 else 0) or (if (Str.id) 2 else 0)).toByte())
        b.putShort(n.toShort()).put(vibId.toByte()).put(vibSeq.toByte())
        for (r in rects) {
            b.putShort(r.x.toShort()).putShort(r.y.toShort()).putShort(r.w.toShort()).putShort(r.h.toShort())
            b.putShort(r.color.toShort()).put(r.radius.toByte()).put(0)
        }
        for (l in lines) b.putShort(l.color.toShort()).put(l.width.toByte()).put(l.pts.size.toByte())
        for (l in lines) for ((x, y) in l.pts) b.putShort(x.toShort()).putShort(y.toShort())
        for (t in labels) {
            b.putShort(t.x.toShort()).putShort(t.y.toShort()).putShort(t.w.toShort())
            b.put(t.font.toByte()).put(t.align.toByte()).putShort(t.color.toShort())
            val raw = ascii(t.text).toByteArray(Charsets.US_ASCII).take(TEXT - 1)
            val field = ByteArray(TEXT)
            raw.forEachIndexed { i, v -> field[i] = v }
            b.put(field)
        }
        val crc = CRC32().apply { update(b.array(), 0, size - 4) }.value
        b.putInt(crc.toInt())
        return b.array()
    }

    companion object {
        const val MAGIC = 0x31534E43
        const val MAX_RECTS = 12
        const val RECTS_UNDER = 4   // boxes 0..3 under the lines, 4..11 above
        const val MAX_LINES = 24
        const val MAX_PTS = 400
        const val MAX_LABELS = 8
        const val TEXT = 28
        const val W = 256
        const val H = 402

        const val ALIGN_LEFT = 1
        const val ALIGN_CENTER = 2
        const val ALIGN_RIGHT = 3

        fun path(seq: Long) = "/user/cnsc${seq and 1}.dat"

        fun rgb(r: Int, g: Int, b: Int) = ((r and 0xF8) shl 8) or ((g and 0xFC) shl 3) or (b shr 3)

        /** the watch fonts are plain ASCII: drop accents, replace the rest */
        fun ascii(s: String): String {
            val n = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)
            val sb = StringBuilder()
            for (c in n) {
                if (Character.getType(c) == Character.NON_SPACING_MARK.toInt()) continue
                sb.append(when {
                    c.code in 32..126 -> c
                    Character.isSpaceChar(c) || c == '\u200B' || c == '\uFEFF' -> ' '
                    c in "\u2010\u2011\u2012\u2013\u2014\u2212\u00B7\u2022\u2027" -> '-'
                    c in "\u2018\u2019\u201A" -> '\''
                    c in "\u201C\u201D\u201E" -> '"'
                    c == '\u2026' -> '.'
                    else -> '?'
                })
            }
            return sb.toString()
        }
    }
}
