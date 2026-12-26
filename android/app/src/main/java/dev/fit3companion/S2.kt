package dev.fit3companion

import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Google Maps place ids look like "0x2e7a58349f9c6ce9:0x389570d853cce9aa": the first number is the S2 cell of the
 * place (S2 is the sphere grid Google uses) for most places, so it gives the position even when a shared link carries
 * no coordinates. Checked against links that do carry them: mostly the same point (1e-7 degrees, or ~40 m), but one
 * new place's id pointed 7 km away, so callers check it against the address (Places.fromText).
 * A port of the parts of the S2 geometry library (Apache-2.0) needed to turn a cell id into its centre.
 */
object S2 {
    private val lookupPos = IntArray(1024).also { table ->
        val posToIj = arrayOf(intArrayOf(0, 1, 3, 2), intArrayOf(0, 2, 3, 1), intArrayOf(3, 2, 0, 1), intArrayOf(3, 1, 0, 2))
        val posToOrient = intArrayOf(1, 0, 0, 3)
        fun fill(level: Int, i: Int, j: Int, origOrient: Int, pos: Int, orient: Int) {
            if (level == 4) {
                table[(pos shl 2) + origOrient] = (((i shl 4) + j) shl 2) + orient
                return
            }
            val r = posToIj[orient]
            for (idx in 0 until 4) {
                fill(level + 1, (i shl 1) + (r[idx] shr 1), (j shl 1) + (r[idx] and 1), origOrient, (pos shl 2) + idx, orient xor posToOrient[idx])
            }
        }
        for (o in 0 until 4) fill(0, 0, 0, o, 0, o)
    }

    /** the centre of the cell, or null if the number is not a valid S2 cell id */
    fun centre(id: Long): LatLng? {
        if (id == 0L) return null
        val face = (id ushr 61).toInt()
        if (face > 5) return null
        val lsb = id and -id
        val lsbIndex = java.lang.Long.numberOfTrailingZeros(lsb)
        if (lsbIndex % 2 != 0) return null
        val level = 30 - lsbIndex / 2
        if (level < 12) return null                      // a cell kilometres wide is no place
        var bits = face and 1
        var i = 0L
        var j = 0L
        for (k in 7 downTo 0) {
            val n = if (k == 7) 2 else 4
            bits += ((id ushr (k * 8 + 1)).toInt() and ((1 shl (2 * n)) - 1)) shl 2
            bits = lookupPos[bits]
            i += (bits shr 6).toLong() shl (k * 4)
            j += ((bits shr 2) and 15).toLong() shl (k * 4)
            bits = bits and 3
        }
        val size = 1L shl (30 - level)
        val s = (2 * i + size).toDouble() / (1L shl 31)
        val t = (2 * j + size).toDouble() / (1L shl 31)
        val u = stToUv(s)
        val v = stToUv(t)
        val (x, y, z) = when (face) {
            0 -> Triple(1.0, u, v)
            1 -> Triple(-u, 1.0, v)
            2 -> Triple(-u, -v, 1.0)
            3 -> Triple(-1.0, -v, -u)
            4 -> Triple(v, -1.0, -u)
            else -> Triple(v, u, -1.0)
        }
        return LatLng(Math.toDegrees(atan2(z, hypot(x, y))), Math.toDegrees(atan2(y, x)))
    }

    private fun stToUv(s: Double) = if (s >= 0.5) (4 * s * s - 1) / 3 else (1 - 4 * (1 - s) * (1 - s)) / 3

    /** the position in a Google Maps address or text with a place id ("!1s0x...:0x..." or "ftid=0x...:0x...") */
    fun fromGoogle(s: String): LatLng? {
        val m = Regex("0x([0-9a-fA-F]{9,16}):0x[0-9a-fA-F]+").find(s) ?: return null
        return centre(java.lang.Long.parseUnsignedLong(m.groupValues[1], 16))
    }
}
