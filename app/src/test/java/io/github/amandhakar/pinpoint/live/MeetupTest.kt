package io.github.amandhakar.pinpoint.live

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MeetupTest {
    private val base = Point(28.6315, 77.2167)
    private fun north(m: Double) = Point(base.lat + m / 111_195.0, base.lng)

    @Test
    fun theFairSpotWins() {
        // Two people 4 km apart: a spot in the middle beats one next to the first person.
        val people = listOf(base, north(4_000.0))
        val middle = Spot("Middle", null, north(2_000.0), 4.2, 300)
        val nearOne = Spot("Near one", null, north(200.0), 4.2, 300)
        assertEquals(listOf("Middle", "Near one"), Meetup.rank(listOf(nearOne, middle), people, max = 2).map { it.name })
    }

    @Test
    fun aMuchBetterRatingTipsCloseCalls() {
        val people = listOf(base, north(4_000.0))
        val ok = Spot("OK", null, north(2_000.0), 3.9, 400)
        val great = Spot("Great", null, north(2_200.0), 4.8, 900)
        assertEquals("Great", Meetup.rank(listOf(ok, great), people, max = 1).single().name)
    }

    @Test
    fun poorlyRatedSpotsAreLeftOutWhenThereAreEnough() {
        val people = listOf(base, north(1_000.0))
        val spots = listOf(
            Spot("Bad", null, north(500.0), 2.9, 500),
            Spot("A", null, north(600.0), 4.5, 100),
            Spot("B", null, north(700.0), 4.4, 100),
            Spot("C", null, north(800.0), 4.3, 100),
        )
        assertTrue(Meetup.rank(spots, people).none { it.name == "Bad" })
        // With too few good ones, the rest still show.
        assertEquals(2, Meetup.rank(spots.take(2), people).size)
    }

    @Test
    fun theRadiusFollowsTheGroup() {
        assertEquals(800.0, Meetup.searchRadius(base, listOf(base, north(100.0))), 0.1)
        assertEquals(2_000.0, Meetup.searchRadius(base, listOf(north(5_000.0))), 5.0)
        assertEquals(5_000.0, Meetup.searchRadius(base, listOf(north(50_000.0))), 0.1)
    }

    @Test
    fun nearbyBodyAsksForTheKind() {
        val body = JSONObject(Meetup.nearbyBody(base, 1_500.0, SpotKind.CAFE))
        assertEquals("cafe", body.getJSONArray("includedTypes").getString(0))
        assertEquals(1_500.0, body.getJSONObject("locationRestriction").getJSONObject("circle").getDouble("radius"), 0.1)
    }

    @Test
    fun nearbySpotsSkipsClosedPlaces() {
        val json = """
            {"places": [
              {"displayName": {"text": "Open Cafe"}, "formattedAddress": "1 Road", "location": {"latitude": 28.6, "longitude": 77.2},
               "rating": 4.4, "userRatingCount": 120, "businessStatus": "OPERATIONAL"},
              {"displayName": {"text": "Closed Cafe"}, "location": {"latitude": 28.6, "longitude": 77.2}, "businessStatus": "CLOSED_PERMANENTLY"},
              {"displayName": {"text": "No rating"}, "location": {"latitude": 28.61, "longitude": 77.21}}
            ]}
        """.trimIndent()
        val spots = Meetup.nearbySpots(json)
        assertEquals(listOf("Open Cafe", "No rating"), spots.map { it.name })
        assertEquals(4.4, spots[0].rating!!, 0.001)
        assertEquals(120, spots[0].ratings)
        assertEquals(null, spots[1].rating)
    }
}
