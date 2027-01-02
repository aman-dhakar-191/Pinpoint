package io.github.amandhakar.pinpoint.places

import io.github.amandhakar.pinpoint.live.PlanRoute
import io.github.amandhakar.pinpoint.live.Point
import io.github.amandhakar.pinpoint.live.RouteLine
import io.github.amandhakar.pinpoint.live.RouteStep
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class StopsTest {
    private val hour = 3600L

    private fun at(h: Int, m: Int = 0) = h * 60 + m

    @Test
    fun shortDrivesSuggestNothing() {
        assertNull(StopPlans.suggest(30 * 60L, at(12, 45)))
        assertNull(StopPlans.suggest(hour, at(15)))
    }

    @Test
    fun aMealtimeOnTheWaySuggestsFood() {
        assertEquals(StopPlan(StopKind.FOOD, 90 * 60L, Meal.LUNCH), StopPlans.suggest(3 * hour, at(11, 30)))
        assertEquals(Meal.DINNER, StopPlans.suggest(hour, at(19, 30))?.meal)
        assertEquals(Meal.BREAKFAST, StopPlans.suggest(4 * hour, at(6))?.meal)
    }

    @Test
    fun aDriveWithNoMealSuggestsABreakFromTwoHours() {
        assertEquals(StopPlan(StopKind.FUEL, 90 * 60L), StopPlans.suggest(3 * hour, at(15)))
    }

    @Test
    fun ridersGetAChaiBreakFromNinetyMinutes() {
        assertEquals(StopPlan(StopKind.CHAI, 45 * 60L), StopPlans.suggest(90 * 60L, at(15), twoWheeler = true))
        assertEquals(StopPlan(StopKind.CHAI, 75 * 60L), StopPlans.suggest(3 * hour, at(15), twoWheeler = true))
        assertNull(StopPlans.suggest(80 * 60L, at(15), twoWheeler = true))
        // A mealtime on the way still comes first.
        assertEquals(StopKind.FOOD, StopPlans.suggest(3 * hour, at(11, 30), twoWheeler = true)?.kind)
    }

    @Test
    fun chaiSearchesWithoutAPlaceType() {
        val body = JSONObject(StopSearch.body(StopKind.CHAI, RouteTimes.Slice(listOf(b, c), hour), a, "TWO_WHEELER"))
        assertTrue(!body.has("includedType") && !body.has("strictTypeFiltering"))
    }

    @Test
    fun staysAreOnlyForLongDrivesIntoTheNight() {
        assertEquals(StopPlan(StopKind.STAY, 5 * hour), StopPlans.suggest(8 * hour, at(16)))
        assertEquals(StopPlan(StopKind.STAY, hour), StopPlans.suggest(7 * hour, at(23)))
        // Long but all in daylight, and late but short.
        assertEquals(StopKind.FOOD, StopPlans.suggest(7 * hour, at(6))?.kind)
        assertEquals(StopKind.FUEL, StopPlans.suggest(5 * hour, at(22))?.kind)
    }

    @Test
    fun askingForAKindPicksAPointOnTheDrive() {
        assertEquals(30 * 60L, StopPlans.forKind(StopKind.TOILET, hour, at(15)).atSeconds)
        assertEquals(2 * hour, StopPlans.forKind(StopKind.FUEL, 5 * hour, at(15)).atSeconds)
        assertEquals(30 * 60L, StopPlans.forKind(StopKind.FOOD, hour, at(15)).atSeconds)
    }

    private val a = Point(17.0, 78.0)
    private val b = Point(17.0, 78.1)
    private val c = Point(17.0, 78.2)

    @Test
    fun timesFollowEachStepNotTheDistance() {
        // The same distance twice, the first three times as slow.
        val route = PlanRoute(4 * hour, 20_000, listOf(a, b, c), listOf(RouteStep(3 * hour, listOf(a, b)), RouteStep(hour, listOf(b, c))))
        val times = RouteTimes.of(route)!!
        assertEquals(RouteTimes.Slice(listOf(a, b), 3 * hour), times.slice(0, 2 * hour))
        assertEquals(RouteTimes.Slice(listOf(b, c), 4 * hour), times.slice(3 * hour, 4 * hour))
    }

    @Test
    fun noStepTimesMeansNoGuess() {
        assertNull(RouteTimes.of(PlanRoute(hour, 1000, listOf(a, b))))
    }

    @Test
    fun searchSendsTheStretchAndWhereTheTripStarts() {
        val body = JSONObject(StopSearch.body(StopKind.FUEL, RouteTimes.Slice(listOf(b, c), hour), a, "DRIVE"))
        assertEquals("gas_station", body.getString("includedType"))
        assertEquals(a.lat, body.getJSONObject("routingParameters").getJSONObject("origin").getDouble("latitude"), 1e-9)
        val line = body.getJSONObject("searchAlongRouteParameters").getJSONObject("polyline").getString("encodedPolyline")
        assertEquals(2, RouteLine.decode(line).size)
    }

    private val depart = Instant.parse("2027-01-02T06:00:00Z")

    private fun place(name: String, rating: Double, hours: JSONObject? = null) = JSONObject()
        .put("id", name)
        .put("displayName", JSONObject().put("text", name))
        .put("location", JSONObject().put("latitude", 17.0).put("longitude", 78.05))
        .put("rating", rating)
        .put("userRatingCount", 200)
        .apply { hours?.let { put("currentOpeningHours", it) } }

    private fun legs(to: Long, on: Long) = JSONObject().put(
        "legs",
        JSONArray()
            .put(JSONObject().put("duration", "${to}s").put("distanceMeters", 23_000))
            .put(JSONObject().put("duration", "${on}s")),
    )

    @Test
    fun extraTimeIsTheDetourAndTheBestComesFirst() {
        val json = JSONObject()
            .put(
                "places",
                JSONArray()
                    .put(place("Far round", 4.9))
                    .put(place("Fine", 4.0))
                    .put(place("Good", 4.5))
                    .put(place("No times", 5.0))
                    .put(place("Shuts first", 5.0, JSONObject().put("openNow", true).put("nextCloseTime", "2027-01-02T06:30:00Z"))),
            )
            .put(
                "routingSummaries",
                JSONArray()
                    .put(legs(3600, 3600))
                    .put(legs(3600, 1920))
                    .put(legs(3600, 2040))
                    .put(JSONObject())
                    .put(legs(3600, 1900)),
            )
            .toString()
        val found = StopSearch.parse(json, StopKind.FOOD, endSeconds = 5280, depart = depart)
        assertEquals(listOf("Good", "Fine"), found.map { it.name })
        assertEquals(360L, found[0].extraSeconds)
        assertEquals(3600L, found[0].toSeconds)
        assertEquals(23_000, found[0].toMeters)
    }

    @Test
    fun aPlaceThatOpensBeforeYouGetThereIsKept() {
        val opens = JSONObject().put("openNow", false).put("nextOpenTime", "2027-01-02T06:30:00Z")
        val json = JSONObject()
            .put("places", JSONArray().put(place("Opens soon", 4.0, opens)))
            .put("routingSummaries", JSONArray().put(legs(3600, 1800)))
            .toString()
        assertTrue(StopSearch.parse(json, StopKind.FOOD, endSeconds = 5280, depart = depart).isNotEmpty())
    }

    @Test
    fun severalStopsSplitOnSemicolons() {
        assertEquals(listOf("17.4,78.3", "ChIJabc"), splitStops(" 17.4,78.3 ; ChIJabc;"))
        assertTrue(splitStops("").isEmpty())
    }

    @Test
    fun noPlacesIsEmpty() {
        assertTrue(StopSearch.parse("{}", StopKind.TOILET, 100, depart).isEmpty())
    }
}
