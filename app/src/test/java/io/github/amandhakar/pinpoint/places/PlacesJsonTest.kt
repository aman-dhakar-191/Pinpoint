package io.github.amandhakar.pinpoint.places

import io.github.amandhakar.pinpoint.live.Point
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlacesJsonTest {
    @Test
    fun readsPlaceSuggestionsAndSkipsQueries() {
        val json = """
            {"suggestions": [
              {"placePrediction": {"placeId": "abc", "text": {"text": "Taaza Kitchen, Madhapur"},
                "structuredFormat": {"mainText": {"text": "Taaza Kitchen"}, "secondaryText": {"text": "Madhapur, Hyderabad"}}}},
              {"queryPrediction": {"text": {"text": "taaza kitchen near me"}}},
              {"placePrediction": {"placeId": "def", "text": {"text": "Charminar"}}}
            ]}
        """.trimIndent()
        val places = PlacesJson.suggestions(json)
        assertEquals(2, places.size)
        assertEquals(Place("Taaza Kitchen", "Madhapur, Hyderabad", null, "abc"), places[0])
        assertEquals(Place("Charminar", null, null, "def"), places[1])
    }

    @Test
    fun emptyResponseHasNoSuggestions() {
        assertTrue(PlacesJson.suggestions("{}").isEmpty())
    }

    @Test
    fun readsLocation() {
        assertEquals(Point(17.45, 78.39), PlacesJson.location("""{"location": {"latitude": 17.45, "longitude": 78.39}}"""))
        assertNull(PlacesJson.location("{}"))
    }

    @Test
    fun biasesAroundYouWhenKnown() {
        val body = JSONObject(PlacesJson.autocompleteBody("tea", "t1", Point(17.0, 78.0)))
        assertEquals("tea", body.getString("input"))
        assertEquals("t1", body.getString("sessionToken"))
        assertEquals(17.0, body.getJSONObject("locationBias").getJSONObject("circle").getJSONObject("center").getDouble("latitude"), 0.0)
        assertFalse(JSONObject(PlacesJson.autocompleteBody("tea", "t1", null)).has("locationBias"))
    }

    @Test
    fun recentPlacesRoundTripAndStayUnique() {
        val a = Place("A", "Street 1", Point(1.0, 2.0))
        val b = Place("B", null, Point(3.0, 4.0))
        var recent = addRecent(emptyList(), a)
        recent = addRecent(recent, b)
        recent = addRecent(recent, a)
        assertEquals(listOf(a, b), recent)
        assertEquals(recent, PlacesJson.fromJson(PlacesJson.toJson(recent)))
        assertEquals(addRecent(recent, Place("C", null, null)), recent)
        assertTrue(PlacesJson.fromJson("not json").isEmpty())
    }

    @Test
    fun keepsAtMostEight() {
        var recent = emptyList<Place>()
        repeat(10) { recent = addRecent(recent, Place("P$it", null, Point(0.0, it.toDouble()))) }
        assertEquals(8, recent.size)
        assertEquals("P9", recent.first().name)
    }
}
