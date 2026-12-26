package dev.fit3companion

import kotlin.math.cos
import kotlin.math.sin

enum class Arrow { STRAIGHT, LEFT, RIGHT, SLIGHT_LEFT, SLIGHT_RIGHT, SHARP_LEFT, SHARP_RIGHT, UTURN, ROUNDABOUT, ARRIVE }

/** OSRM manoeuvres -> an arrow and a short Indonesian instruction. */
object Maneuver {
    fun arrow(step: Step): Arrow {
        if (step.type == "arrive") return Arrow.ARRIVE
        if (step.type == "roundabout" || step.type == "rotary" || step.type == "roundabout turn") return Arrow.ROUNDABOUT
        return when (step.modifier) {
            "left" -> Arrow.LEFT
            "right" -> Arrow.RIGHT
            "slight left" -> Arrow.SLIGHT_LEFT
            "slight right" -> Arrow.SLIGHT_RIGHT
            "sharp left" -> Arrow.SHARP_LEFT
            "sharp right" -> Arrow.SHARP_RIGHT
            "uturn" -> Arrow.UTURN
            else -> Arrow.STRAIGHT
        }
    }

    /** the arrow for a turn of `deg` degrees relative to where you face (to reach the route when off it) */
    fun towards(deg: Double): Arrow {
        val d = ((deg % 360) + 540) % 360 - 180          // -180..180, right positive
        return when {
            d > 150 || d < -150 -> Arrow.UTURN
            d > 100 -> Arrow.SHARP_RIGHT
            d > 45 -> Arrow.RIGHT
            d > 15 -> Arrow.SLIGHT_RIGHT
            d < -100 -> Arrow.SHARP_LEFT
            d < -45 -> Arrow.LEFT
            d < -15 -> Arrow.SLIGHT_LEFT
            else -> Arrow.STRAIGHT
        }
    }

    fun text(step: Step): String {
        if (step.type == "arrive") return Str.arrived
        if (arrow(step) == Arrow.ROUNDABOUT) return if (step.exit > 0) Str.roundaboutExit(step.exit) else Str.roundabout
        return when (arrow(step)) {
            Arrow.LEFT -> Str.left
            Arrow.RIGHT -> Str.right
            Arrow.SLIGHT_LEFT -> Str.slightLeft
            Arrow.SLIGHT_RIGHT -> Str.slightRight
            Arrow.SHARP_LEFT -> Str.sharpLeft
            Arrow.SHARP_RIGHT -> Str.sharpRight
            Arrow.UTURN -> Str.uturn
            else -> Str.straight
        }
    }

    /**
     * The arrow as polylines inside a 64 x 64 box (y down). The shaft comes up from the bottom; the last segment of
     * the first polyline gets an arrowhead.
     */
    fun shape(a: Arrow): List<List<Pair<Double, Double>>> {
        val shaft: List<Pair<Double, Double>> = when (a) {
            Arrow.STRAIGHT -> listOf(32.0 to 60.0, 32.0 to 6.0)
            Arrow.LEFT -> listOf(38.0 to 60.0, 38.0 to 26.0, 6.0 to 26.0)
            Arrow.RIGHT -> listOf(26.0 to 60.0, 26.0 to 26.0, 58.0 to 26.0)
            Arrow.SLIGHT_LEFT -> listOf(38.0 to 60.0, 38.0 to 34.0, 14.0 to 10.0)
            Arrow.SLIGHT_RIGHT -> listOf(26.0 to 60.0, 26.0 to 34.0, 50.0 to 10.0)
            Arrow.SHARP_LEFT -> listOf(40.0 to 60.0, 40.0 to 18.0, 12.0 to 46.0)
            Arrow.SHARP_RIGHT -> listOf(24.0 to 60.0, 24.0 to 18.0, 52.0 to 46.0)
            Arrow.UTURN -> listOf(44.0 to 60.0, 44.0 to 24.0, 40.0 to 14.0, 32.0 to 10.0, 24.0 to 14.0, 20.0 to 24.0, 20.0 to 44.0)
            Arrow.ROUNDABOUT -> listOf(32.0 to 60.0, 32.0 to 44.0)
            Arrow.ARRIVE -> listOf(20.0 to 60.0, 20.0 to 6.0)
        }
        val out = ArrayList<List<Pair<Double, Double>>>()
        out.add(shaft)
        when (a) {
            Arrow.ROUNDABOUT -> {
                // a ring of radius 12 around (32, 32), and the exit going up-right with a head
                val ring = (0..16).map { k -> val t = Math.PI * 2 * k / 16; (32 + 12 * cos(t)) to (32 + 12 * sin(t)) }
                out.add(ring)
                val exit = listOf((32 + 12 * cos(-Math.PI / 4)) to (32 + 12 * sin(-Math.PI / 4)), 56.0 to 8.0)
                out.add(exit); out.add(head(exit))
                return out
            }
            Arrow.ARRIVE -> {
                out.add(listOf(20.0 to 6.0, 50.0 to 14.0, 20.0 to 24.0)) // a flag
                return out
            }
            else -> out.add(head(shaft))
        }
        return out
    }

    /** an open arrowhead at the end of the polyline, 16 units long, 40 degrees each side */
    private fun head(line: List<Pair<Double, Double>>): List<Pair<Double, Double>> {
        val (x1, y1) = line[line.size - 2]
        val (x2, y2) = line[line.size - 1]
        val ang = Math.atan2(y2 - y1, x2 - x1)
        val l = 16.0
        val a1 = ang + Math.PI - Math.toRadians(40.0)
        val a2 = ang + Math.PI + Math.toRadians(40.0)
        return listOf((x2 + l * cos(a1)) to (y2 + l * sin(a1)), x2 to y2, (x2 + l * cos(a2)) to (y2 + l * sin(a2)))
    }
}
