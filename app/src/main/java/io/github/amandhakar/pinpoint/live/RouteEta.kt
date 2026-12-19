package io.github.amandhakar.pinpoint.live

import kotlin.math.roundToInt

/** How a trip's time and length read to people. Plain Kotlin so it can be unit tested. */
object RouteEta {
    /** Whole minutes, rounded up, and at least 1 for any trip. */
    fun minutes(seconds: Long): Int = if (seconds <= 0) 0 else ((seconds + 59) / 60).toInt()

    /** "25 min" or "1 h 5 min". */
    fun durationText(seconds: Long): String {
        val m = minutes(seconds)
        if (m < 60) return "$m min"
        val h = m / 60
        val rest = m % 60
        return if (rest == 0) "$h h" else "$h h $rest min"
    }

    /** "850 m" or "12.4 km". */
    fun distanceText(meters: Int): String =
        if (meters < 1000) "$meters m" else "%.1f km".format(java.util.Locale.ROOT, meters / 1000.0).replace(".0 km", " km")

    fun km(meters: Int): Double = (meters / 100.0).roundToInt() / 10.0
}
