package io.github.amandhakar.pinpoint.live

import io.github.amandhakar.pinpoint.nav.TravelMode
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class MeetupRoutesTest {
    private val from = Point(17.4486, 78.3908)
    private val to = Point(17.4401, 78.3489)

    @Test
    fun bodyAsksForTheModeWithoutTraffic() {
        val body = JSONObject(MeetupRoutes.body(from, to, "WALK"))
        assertEquals("WALK", body.getString("travelMode"))
        assertEquals(17.4486, body.getJSONObject("origin").getJSONObject("location").getJSONObject("latLng").getDouble("latitude"), 1e-9)
        assertEquals(78.3489, body.getJSONObject("destination").getJSONObject("location").getJSONObject("latLng").getDouble("longitude"), 1e-9)
        // Traffic-aware routing costs more; leaving it out keeps the default, traffic-unaware.
        assertFalse(body.has("routingPreference"))
    }

    @Test
    fun modesMapToTheApisNames() {
        assertEquals("DRIVE", MeetupRoutes.apiMode(TravelMode.CAR, exactTwoWheeler = true))
        assertEquals("WALK", MeetupRoutes.apiMode(TravelMode.WALK, exactTwoWheeler = false))
        assertEquals("TWO_WHEELER", MeetupRoutes.apiMode(TravelMode.TWO_WHEELER, exactTwoWheeler = true))
    }

    @Test
    fun twoWheelerUsesCarRoutesUnlessAskedBecauseItCostsMore() {
        assertEquals("DRIVE", MeetupRoutes.apiMode(TravelMode.TWO_WHEELER, exactTwoWheeler = false))
    }

    @Test
    fun parsesTimeDistanceAndLine() {
        val line = RouteLine.encode(listOf(from, to))
        // Built with JSONObject: an encoded line can hold a backslash, which JSON must escape.
        val route0 = JSONObject()
            .put("distanceMeters", 5230)
            .put("duration", "754s")
            .put("polyline", JSONObject().put("encodedPolyline", line))
        val json = JSONObject().put("routes", org.json.JSONArray().put(route0)).toString()
        val route = MeetupRoutes.parse(json)!!
        assertEquals(754L, route.seconds)
        assertEquals(5230, route.meters)
        assertEquals(2, route.points.size)
        assertEquals(from.lat, route.points[0].lat, 1e-5)
    }

    @Test
    fun stopsGoInAsIntermediates() {
        assertFalse(JSONObject(MeetupRoutes.body(from, to, "DRIVE")).has("intermediates"))
        val body = JSONObject(MeetupRoutes.body(from, to, "DRIVE", listOf(from)))
        assertEquals(1, body.getJSONArray("intermediates").length())
    }

    @Test
    fun parsesEachStepsTimeAndLine() {
        val line = RouteLine.encode(listOf(from, to))
        val step = JSONObject().put("staticDuration", "90s").put("polyline", JSONObject().put("encodedPolyline", line))
        val leg = JSONObject().put("steps", org.json.JSONArray().put(step))
        val route0 = JSONObject().put("distanceMeters", 5230).put("duration", "90s").put("legs", org.json.JSONArray().put(leg))
        val route = MeetupRoutes.parse(JSONObject().put("routes", org.json.JSONArray().put(route0)).toString())!!
        assertEquals(90L, route.steps.single().seconds)
        assertEquals(2, route.steps.single().points.size)
    }

    @Test
    fun parsesEachLegsLength() {
        val legs = org.json.JSONArray().put(JSONObject().put("distanceMeters", 23_000)).put(JSONObject().put("distanceMeters", 28_500))
        val route0 = JSONObject().put("distanceMeters", 51_500).put("duration", "4620s").put("legs", legs)
        val route = MeetupRoutes.parse(JSONObject().put("routes", org.json.JSONArray().put(route0)).toString())!!
        assertEquals(listOf(23_000, 28_500), route.legMeters)
        assertEquals(listOf(0L, 0L), route.legSeconds)
    }

    @Test
    fun noRouteIsNull() {
        assertNull(MeetupRoutes.parse("{}"))
        assertNull(MeetupRoutes.parse("""{"routes":[]}"""))
    }
}
