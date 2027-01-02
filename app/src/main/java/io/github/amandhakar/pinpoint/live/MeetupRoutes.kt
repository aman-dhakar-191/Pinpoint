package io.github.amandhakar.pinpoint.live

import io.github.amandhakar.pinpoint.nav.TravelMode
import org.json.JSONArray
import org.json.JSONObject

/** A road route from Google's Routes API. [steps] is only filled when asked for (see [MeetupRoutes.TIMED_FIELDS]). */
data class PlanRoute(
    val seconds: Long,
    val meters: Int,
    val points: List<Point>,
    val steps: List<RouteStep> = emptyList(),
    /** Each leg's length in order: one more than the stops the route goes through. */
    val legMeters: List<Int> = emptyList(),
    /** Each leg's time, in the same order. */
    val legSeconds: List<Long> = emptyList(),
)

/** One stretch of a route and how long it takes. */
data class RouteStep(val seconds: Long, val points: List<Point>)

/**
 * Asks Google's Routes API (Compute Routes) for one person's way to a spot. Pinpoint asks only for
 * the spot on the card, one request per person, with no traffic, no tolls and no more than the
 * few stops someone added, which keeps each request on the Compute Routes Essentials price. Two-wheeler routing is an
 * Enterprise feature, so unless you turn on exact two-wheeler routes, two-wheeler asks for car
 * routes.
 */
object MeetupRoutes {
    const val URL = "https://routes.googleapis.com/directions/v2:computeRoutes"
    const val FIELDS = "routes.duration,routes.distanceMeters,routes.polyline.encodedPolyline,routes.legs.distanceMeters,routes.legs.duration"

    /** With each step's time and line, for finding stops along the way. */
    const val TIMED_FIELDS = "$FIELDS,routes.legs.steps.staticDuration,routes.legs.steps.polyline.encodedPolyline"

    fun body(from: Point, to: Point, apiMode: String, via: List<Point> = emptyList()): String = JSONObject()
        .put("origin", waypoint(from))
        .put("destination", waypoint(to))
        .apply { if (via.isNotEmpty()) put("intermediates", JSONArray(via.map(::waypoint))) }
        .put("travelMode", apiMode)
        .put("polylineQuality", "OVERVIEW")
        .toString()

    fun apiMode(mode: TravelMode, exactTwoWheeler: Boolean): String = when (mode) {
        TravelMode.CAR -> "DRIVE"
        TravelMode.TWO_WHEELER -> if (exactTwoWheeler) "TWO_WHEELER" else "DRIVE"
        TravelMode.WALK -> "WALK"
    }

    /** The first route in a Compute Routes reply, or null if there's none. */
    fun parse(json: String): PlanRoute? {
        val route = JSONObject(json).optJSONArray("routes")?.optJSONObject(0) ?: return null
        val seconds = route.optString("duration").removeSuffix("s").toDoubleOrNull()?.toLong() ?: return null
        val meters = route.optInt("distanceMeters", -1).takeIf { it >= 0 } ?: return null
        val line = route.optJSONObject("polyline")?.optString("encodedPolyline").orEmpty()
        return PlanRoute(seconds, meters, RouteLine.decode(line), steps(route), legMeters(route), legSeconds(route))
    }

    private fun legMeters(route: JSONObject): List<Int> {
        val legs = route.optJSONArray("legs") ?: return emptyList()
        return (0 until legs.length()).map { legs.optJSONObject(it)?.optInt("distanceMeters") ?: 0 }
    }

    private fun legSeconds(route: JSONObject): List<Long> {
        val legs = route.optJSONArray("legs") ?: return emptyList()
        return (0 until legs.length()).map {
            legs.optJSONObject(it)?.optString("duration")?.removeSuffix("s")?.toDoubleOrNull()?.toLong() ?: 0
        }
    }

    private fun steps(route: JSONObject): List<RouteStep> {
        val legs = route.optJSONArray("legs") ?: return emptyList()
        return (0 until legs.length()).flatMap { l ->
            val steps = legs.optJSONObject(l)?.optJSONArray("steps") ?: return@flatMap emptyList<RouteStep>()
            (0 until steps.length()).mapNotNull { i ->
                val step = steps.optJSONObject(i) ?: return@mapNotNull null
                val seconds = step.optString("staticDuration").removeSuffix("s").toDoubleOrNull()?.toLong() ?: 0
                val line = step.optJSONObject("polyline")?.optString("encodedPolyline").orEmpty()
                RouteStep(seconds, RouteLine.decode(line))
            }
        }
    }

    private fun waypoint(p: Point) = JSONObject().put(
        "location",
        JSONObject().put("latLng", JSONObject().put("latitude", p.lat).put("longitude", p.lng)),
    )
}
