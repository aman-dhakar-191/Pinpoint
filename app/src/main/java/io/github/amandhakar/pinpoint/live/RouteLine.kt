package io.github.amandhakar.pinpoint.live

import kotlin.math.roundToLong

/**
 * A route sent to a friend as text: Google's encoded polyline format, thinned to at most
 * [MAX_POINTS] points so it stays small in the database.
 */
object RouteLine {
    const val MAX_POINTS = 150

    /** Matches the database rules' limit on a route's length. */
    const val MAX_LENGTH = 8000

    /** Keeps the first and last point and spreads the rest evenly. */
    fun thin(points: List<Point>, max: Int = MAX_POINTS): List<Point> {
        if (points.size <= max || max < 2) return points
        val step = (points.size - 1).toDouble() / (max - 1)
        return List(max) { i -> points[(i * step).roundToLong().toInt().coerceAtMost(points.lastIndex)] }
    }

    fun encode(points: List<Point>): String = buildString {
        var lastLat = 0L
        var lastLng = 0L
        for (p in points) {
            val lat = (p.lat * 1e5).roundToLong()
            val lng = (p.lng * 1e5).roundToLong()
            appendValue(lat - lastLat)
            appendValue(lng - lastLng)
            lastLat = lat
            lastLng = lng
        }
    }

    /** The points in [text], or an empty list if it isn't a valid encoded polyline. */
    fun decode(text: String): List<Point> {
        val points = mutableListOf<Point>()
        var i = 0
        var lat = 0L
        var lng = 0L
        while (i < text.length) {
            val dLat = next(text, i) ?: return emptyList()
            i = dLat.second
            val dLng = next(text, i) ?: return emptyList()
            i = dLng.second
            lat += dLat.first
            lng += dLng.first
            points += Point(lat / 1e5, lng / 1e5)
        }
        return points
    }

    private fun StringBuilder.appendValue(delta: Long) {
        var value = if (delta < 0) (delta shl 1).inv() else delta shl 1
        while (value >= 0x20) {
            append(((0x20 or (value and 0x1f).toInt()) + 63).toChar())
            value = value shr 5
        }
        append((value.toInt() + 63).toChar())
    }

    /** One value starting at [start]: the value and where the next one starts. */
    private fun next(text: String, start: Int): Pair<Long, Int>? {
        var result = 0L
        var shift = 0
        var i = start
        while (true) {
            if (i >= text.length || shift > 60) return null
            val b = text[i].code - 63
            if (b < 0 || b > 0x3f) return null
            i++
            result = result or ((b and 0x1f).toLong() shl shift)
            shift += 5
            if (b < 0x20) break
        }
        val value = if (result and 1L != 0L) (result shr 1).inv() else result shr 1
        return value to i
    }
}
