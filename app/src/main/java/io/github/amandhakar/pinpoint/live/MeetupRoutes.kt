package io.github.amandhakar.pinpoint.live

import io.github.amandhakar.pinpoint.nav.TravelMode
import org.json.JSONObject

/** One person's road route to a meetup spot, from Google's Routes API. */
data class PlanRoute(val seconds: Long, val meters: Int, val points: List<Point>)

/**
 * Asks Google's Routes API (Compute Routes) for one person's way to a spot. Pinpoint asks only for
 * the spot on the card, one request per person, without traffic, which keeps each request on the
 * Essentials price.
 */
object MeetupRoutes {
    const val URL = "https://routes.googleapis.com/directions/v2:computeRoutes"
    const val FIELDS = "routes.duration,routes.distanceMeters,routes.polyline.encodedPolyline"

    fun body(from: Point, to: Point, mode: TravelMode): String = JSONObject()
        .put("origin", waypoint(from))
        .put("destination", waypoint(to))
        .put("travelMode", apiMode(mode))
        .put("polylineQuality", "OVERVIEW")
        .toString()

    fun apiMode(mode: TravelMode): String = when (mode) {
        TravelMode.CAR -> "DRIVE"
        TravelMode.TWO_WHEELER -> "TWO_WHEELER"
        TravelMode.WALK -> "WALK"
    }

    /** The first route in a Compute Routes reply, or null if there's none. */
    fun parse(json: String): PlanRoute? {
        val route = JSONObject(json).optJSONArray("routes")?.optJSONObject(0) ?: return null
        val seconds = route.optString("duration").removeSuffix("s").toDoubleOrNull()?.toLong() ?: return null
        val meters = route.optInt("distanceMeters", -1).takeIf { it >= 0 } ?: return null
        val line = route.optJSONObject("polyline")?.optString("encodedPolyline").orEmpty()
        return PlanRoute(seconds, meters, RouteLine.decode(line))
    }

    private fun waypoint(p: Point) = JSONObject().put(
        "location",
        JSONObject().put("latLng", JSONObject().put("latitude", p.lat).put("longitude", p.lng)),
    )
}
