package io.github.amandhakar.pinpoint.places

import io.github.amandhakar.pinpoint.live.PlanRoute
import io.github.amandhakar.pinpoint.live.Point
import io.github.amandhakar.pinpoint.live.RouteLine
import org.json.JSONObject
import java.time.Instant
import kotlin.math.cos
import kotlin.math.hypot

/** A kind of stop on the way: what to search for, and how far out of the way it may be. */
enum class StopKind(val query: String, val type: String?, val strictType: Boolean, val maxExtraSeconds: Long) {
    FOOD("restaurant", "restaurant", false, 20 * 60L),
    // No type: roadside tea stalls are listed as cafes, tea houses, shops or nothing at all.
    CHAI("chai tea stall", null, false, 10 * 60L),
    FUEL("petrol pump", "gas_station", true, 15 * 60L),
    TOILET("public toilet", "public_bathroom", true, 15 * 60L),
    STAY("hotel", "lodging", false, 40 * 60L),
}

enum class Meal { BREAKFAST, LUNCH, DINNER }

/** What to look for, and how many seconds into the drive. */
data class StopPlan(val kind: StopKind, val atSeconds: Long, val meal: Meal? = null)

/** A place found on the way. Times come from Google's routing, never from a guess. */
data class StopOption(
    val name: String,
    val address: String?,
    val point: Point,
    val placeId: String?,
    val rating: Double?,
    val ratings: Int,
    /** From the start of the trip to this place. */
    val toSeconds: Long,
    /** How much longer the trip gets by going through it. */
    val extraSeconds: Long,
    /** By road from the start of the trip to this place, when Google says. */
    val toMeters: Int? = null,
)

/** "17.4,78.3; ChIJabc" as its parts. Agents give several stops this way. */
fun splitStops(raw: String): List<String> = raw.split(';').map { it.trim() }.filter { it.isNotEmpty() }

/** The most stops one trip takes. */
const val MAX_STOPS = 3

/** Which stop suits a drive, from how long it is and when it starts. */
object StopPlans {
    /** Shorter drives get no suggestion of their own, only "Add a stop". */
    const val SUGGEST_FROM = 45 * 60L

    /** A drive with no mealtime in it suggests a fuel and toilet break from here. */
    const val BREAK_FROM = 2 * 3600L

    /** A two-wheeler ride this long suggests a chai break, about [CHAI_AT] in or halfway. */
    const val CHAI_FROM = 90 * 60L
    const val CHAI_AT = 75 * 60L

    /** Stays are offered only from here. */
    const val LONG_TRIP = 6 * 3600L

    private const val DAY = 24 * 60
    private const val NIGHT_FROM = 21 * 60
    private const val NIGHT_UNTIL = 3 * 60

    private class MealTime(val meal: Meal, val from: Int, val best: Int, val until: Int)

    private val meals = listOf(
        MealTime(Meal.BREAKFAST, 8 * 60, 8 * 60 + 30, 9 * 60 + 30),
        MealTime(Meal.LUNCH, 12 * 60 + 30, 13 * 60, 14 * 60),
        MealTime(Meal.DINNER, 19 * 60 + 30, 20 * 60, 21 * 60),
    )

    fun isLong(seconds: Long): Boolean = seconds >= LONG_TRIP

    /**
     * The one stop worth suggesting unasked for a drive of [seconds] starting at [departMinute]
     * (minutes past midnight), or null. Riders ([twoWheeler]) get a chai break sooner than others
     * get a fuel one.
     */
    fun suggest(seconds: Long, departMinute: Int, twoWheeler: Boolean = false): StopPlan? {
        if (seconds < SUGGEST_FROM) return null
        stayAt(seconds, departMinute)?.let { return StopPlan(StopKind.STAY, it) }
        meal(seconds, departMinute)?.let { return it }
        if (twoWheeler && seconds >= CHAI_FROM) return StopPlan(StopKind.CHAI, chaiAt(seconds))
        return if (seconds >= BREAK_FROM) StopPlan(StopKind.FUEL, breakAt(seconds)) else null
    }

    /** Where along the drive to look for [kind], when someone asks for it. */
    fun forKind(kind: StopKind, seconds: Long, departMinute: Int): StopPlan = when (kind) {
        StopKind.FOOD -> meal(seconds, departMinute) ?: StopPlan(kind, seconds / 2)
        StopKind.CHAI -> StopPlan(kind, chaiAt(seconds))
        StopKind.FUEL, StopKind.TOILET -> StopPlan(kind, breakAt(seconds))
        StopKind.STAY -> StopPlan(kind, stayAt(seconds, departMinute) ?: (seconds * 3 / 4))
    }

    private fun chaiAt(seconds: Long): Long = minOf(CHAI_AT, seconds / 2)

    private fun breakAt(seconds: Long): Long = minOf(BREAK_FROM, seconds / 2)

    /** When a long drive that runs into the night should stop to sleep, or null. */
    private fun stayAt(seconds: Long, departMinute: Int): Long? {
        if (!isLong(seconds)) return null
        if (departMinute >= NIGHT_FROM || departMinute < NIGHT_UNTIL) return 3600L
        // An early start (3 to 9 in the morning) isn't a night drive until the evening.
        val night = (NIGHT_FROM - departMinute) * 60L
        return night.takeIf { it < seconds - 30 * 60 }?.coerceAtLeast(3600L)
    }

    /** The first mealtime the drive passes through, not right at its start or end. */
    private fun meal(seconds: Long, departMinute: Int): StopPlan? {
        val first = departMinute + 20
        val last = departMinute + (seconds / 60).toInt() - 15
        for (day in 0..2) {
            for (m in meals) {
                val from = maxOf(first, day * DAY + m.from)
                val until = minOf(last, day * DAY + m.until)
                if (from > until) continue
                val at = (day * DAY + m.best).coerceIn(from, until)
                return StopPlan(StopKind.FOOD, (at - departMinute) * 60L, m.meal)
            }
        }
        return null
    }
}

/** A route with the time at each of its points, so a stretch of it can be picked by time. */
class RouteTimes private constructor(private val points: List<Point>, private val times: DoubleArray) {
    /** The part of the route between two times, and the seconds from the start to its last point. */
    data class Slice(val points: List<Point>, val endSeconds: Long)

    /** The stretch to search for a stop wanted [atSeconds] in: wider on a longer drive. */
    fun around(atSeconds: Long): Slice {
        val reach = (times.last().toLong() / 10).coerceIn(15 * 60L, 45 * 60L)
        return slice(atSeconds - reach, atSeconds + reach)
    }

    fun slice(fromSeconds: Long, toSeconds: Long): Slice {
        var first = times.indexOfLast { it <= fromSeconds }.coerceAtLeast(0)
        first = first.coerceAtMost(points.lastIndex - 1)
        var last = times.indexOfFirst { it >= toSeconds }.let { if (it < 0) points.lastIndex else it }
        last = last.coerceAtLeast(first + 1)
        return Slice(points.subList(first, last + 1).toList(), times[last].toLong())
    }

    companion object {
        /** Null when Google didn't say how long each step takes: times aren't guessed from distance. */
        fun of(route: PlanRoute): RouteTimes? {
            val points = mutableListOf<Point>()
            val times = mutableListOf<Double>()
            var elapsed = 0.0
            for (step in route.steps) {
                if (step.points.isEmpty()) {
                    elapsed += step.seconds
                    continue
                }
                val along = step.points.runningFold(0.0 to step.points.first()) { (total, previous), point ->
                    (total + meters(previous, point)) to point
                }.drop(1)
                val length = along.last().first
                along.forEach { (distance, point) ->
                    if (points.lastOrNull() != point) {
                        points += point
                        times += elapsed + if (length > 0) step.seconds * distance / length else 0.0
                    }
                }
                elapsed += step.seconds
            }
            if (points.size < 2 || elapsed <= 0) return null
            // Scaled so the last point is at the route's own total.
            val scale = route.seconds / elapsed
            return RouteTimes(points, DoubleArray(times.size) { times[it] * scale })
        }

        /** Close enough over the length of one step. */
        private fun meters(a: Point, b: Point): Double {
            val lat = Math.toRadians((a.lat + b.lat) / 2)
            return hypot((b.lng - a.lng) * cos(lat), b.lat - a.lat) * 111_320
        }
    }
}

/**
 * Places API (New) Text Search along a stretch of the route. Google returns each place's time from
 * the start and from the place to the stretch's end, which gives the extra time for going there.
 * Asking for those times bills as Text Search Enterprise + Atmosphere.
 */
object StopSearch {
    const val FIELDS = "places.id,places.displayName,places.formattedAddress,places.location,places.rating," +
        "places.userRatingCount,places.currentOpeningHours.openNow,places.currentOpeningHours.nextOpenTime," +
        "places.currentOpeningHours.nextCloseTime,routingSummaries"

    private const val MAX_LINE_POINTS = 400

    /** [origin] is where the trip starts, which may be well before the stretch searched. */
    fun body(kind: StopKind, slice: RouteTimes.Slice, origin: Point, travelMode: String): String {
        val line = RouteLine.encode(RouteLine.thin(slice.points, MAX_LINE_POINTS))
        return JSONObject()
            .put("textQuery", kind.query)
            .apply { kind.type?.let { put("includedType", it).put("strictTypeFiltering", kind.strictType) } }
            .put("pageSize", 10)
            .put("searchAlongRouteParameters", JSONObject().put("polyline", JSONObject().put("encodedPolyline", line)))
            .put(
                "routingParameters",
                JSONObject()
                    .put("origin", JSONObject().put("latitude", origin.lat).put("longitude", origin.lng))
                    .put("travelMode", travelMode),
            )
            .toString()
    }

    /**
     * The places worth stopping at, best first. Leaves out places Google gave no times for, ones too
     * far out of the way, and ones that will be closed when you get there.
     */
    fun parse(json: String, kind: StopKind, endSeconds: Long, depart: Instant): List<StopOption> {
        val root = JSONObject(json)
        val places = root.optJSONArray("places") ?: return emptyList()
        val summaries = root.optJSONArray("routingSummaries") ?: return emptyList()
        return (0 until places.length()).mapNotNull { i ->
            val place = places.optJSONObject(i) ?: return@mapNotNull null
            val legs = summaries.optJSONObject(i)?.optJSONArray("legs") ?: return@mapNotNull null
            if (legs.length() < 2) return@mapNotNull null
            val to = seconds(legs.optJSONObject(0)) ?: return@mapNotNull null
            val on = seconds(legs.optJSONObject(1)) ?: return@mapNotNull null
            val extra = to + on - endSeconds
            // Far below zero means the times don't describe this trip.
            if (extra < -10 * 60 || extra > kind.maxExtraSeconds) return@mapNotNull null
            if (closedAt(place.optJSONObject("currentOpeningHours"), depart.plusSeconds(to))) return@mapNotNull null
            val location = place.optJSONObject("location") ?: return@mapNotNull null
            if (!location.has("latitude") || !location.has("longitude")) return@mapNotNull null
            val name = place.optJSONObject("displayName")?.optString("text")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            StopOption(
                name = name,
                address = place.optString("formattedAddress").takeIf { it.isNotBlank() },
                point = Point(location.getDouble("latitude"), location.getDouble("longitude")),
                placeId = place.optString("id").takeIf { it.isNotBlank() },
                rating = place.optDouble("rating").takeIf { !it.isNaN() && it > 0 },
                ratings = place.optInt("userRatingCount"),
                toSeconds = to,
                extraSeconds = extra.coerceAtLeast(0),
                toMeters = legs.optJSONObject(0)?.optInt("distanceMeters", -1)?.takeIf { it >= 0 },
            )
        }.sortedByDescending(::score)
    }

    /** A good rating counts, less so from a handful of people; every extra minute counts against. */
    private fun score(option: StopOption): Double {
        val rating = option.rating?.takeIf { option.ratings >= 10 } ?: 3.5
        return rating - option.extraSeconds / 60.0 * 0.08
    }

    private fun seconds(leg: JSONObject?): Long? =
        leg?.optString("duration")?.removeSuffix("s")?.toDoubleOrNull()?.toLong()

    /** Whether the hours say it's shut at [arrival]. A place with no hours listed is kept. */
    private fun closedAt(hours: JSONObject?, arrival: Instant): Boolean {
        if (hours == null || !hours.has("openNow")) return false
        fun time(key: String) = runCatching { Instant.parse(hours.optString(key)) }.getOrNull()
        return if (hours.optBoolean("openNow")) {
            time("nextCloseTime")?.isBefore(arrival) == true
        } else {
            time("nextOpenTime")?.isAfter(arrival) != false
        }
    }
}
