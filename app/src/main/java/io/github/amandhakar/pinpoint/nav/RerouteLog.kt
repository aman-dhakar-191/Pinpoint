package io.github.amandhakar.pinpoint.nav

import kotlin.math.roundToInt

/** One GPS fix as the phone reported it. [atMs] counts from the phone's start, not the clock. */
data class Fix(
    val atMs: Long,
    val lat: Double,
    val lng: Double,
    val accuracy: Float?,
    val speed: Float?,
    val bearing: Float?,
)

/**
 * What the phone knew when Google asked for a new route because it thought you'd left the old
 * one, as one line of text. A wide accuracy or a heading that swings between the two readings
 * points to GPS; steady, close readings point to Google's map of the road.
 */
object RerouteLog {
    const val MAX_LINES = 50
    /** The earlier reading is at least this much older, to show what changed. */
    private const val BEFORE_MS = 5_000L
    /** A latest fix older than this is worth saying. */
    private const val STALE_MS = 3_000L

    /** The newest of [fixes] (oldest first) and, if there is one, a reading from a few seconds before it. */
    fun line(time: String, nowMs: Long, fixes: List<Fix>): String {
        val last = fixes.lastOrNull() ?: return "$time · no GPS fix"
        val before = fixes.lastOrNull { last.atMs - it.atMs >= BEFORE_MS }
        return buildString {
            append(time)
            append(" · ").append(degrees5(last.lat)).append(", ").append(degrees5(last.lng))
            append(" · GPS ").append(reading(last))
            val age = nowMs - last.atMs
            if (age > STALE_MS) append(" (").append(age / 1000).append(" s old)")
            if (before != null) {
                append(" · ").append((last.atMs - before.atMs) / 1000).append(" s before: ").append(reading(before))
            }
        }
    }

    /** [lines] with [line] added, the oldest dropped past [MAX_LINES]. */
    fun add(lines: List<String>, line: String): List<String> = (lines + line).takeLast(MAX_LINES)

    private fun reading(fix: Fix): String = listOfNotNull(
        fix.accuracy?.let { "±${it.roundToInt()} m" },
        fix.speed?.let { "${(it * 3.6f).roundToInt()} km/h" },
        fix.bearing?.let { "heading ${it.roundToInt()}°" },
    ).joinToString(", ").ifEmpty { "no detail" }

    private fun degrees5(value: Double): String = ((value * 100_000).roundToInt() / 100_000.0).toString()
}
