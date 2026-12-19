package io.github.amandhakar.pinpoint.places

import io.github.amandhakar.pinpoint.live.Point
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LandmarksTest {
    /** A made-up layout like Balanagar: the destination, with a flyover running north-south about 210 m east of it. */
    private val dest = Point(17.4700, 78.4440)

    private val overpass = """
        {"elements": [
          {"type": "way", "id": 1, "tags": {"highway": "primary", "bridge": "yes", "name": "Balanagar Flyover", "name:te": "బాలానగర్ ఫ్లైఓవర్"},
           "geometry": [{"lat": 17.4690, "lon": 78.4460}, {"lat": 17.4710, "lon": 78.4460}]},
          {"type": "way", "id": 2, "tags": {"highway": "primary", "bridge": "yes", "name": "Balanagar Flyover"},
           "geometry": [{"lat": 17.4710, "lon": 78.4460}, {"lat": 17.4730, "lon": 78.4460}]},
          {"type": "way", "id": 3, "tags": {"highway": "trunk", "bridge": "yes", "name": "NH44"},
           "geometry": [{"lat": 17.4650, "lon": 78.4450}, {"lat": 17.4660, "lon": 78.4450}]},
          {"type": "node", "id": 4, "lat": 17.4712, "lon": 78.4420, "tags": {"railway": "station", "station": "subway", "name": "Balanagar"}},
          {"type": "node", "id": 5, "lat": 17.4702, "lon": 78.4436, "tags": {"highway": "bus_stop", "name": "Balanagar Bus Stop"}},
          {"type": "node", "id": 6, "lat": 17.4702, "lon": 78.4436, "tags": {"amenity": "cafe", "name": "Some Cafe"}},
          {"type": "node", "id": 7, "lat": 17.4702, "lon": 78.4436, "tags": {"highway": "traffic_signals", "name": "12"}}
        ]}
    """.trimIndent()

    private val google = """
        {"places": [
          {"displayName": {"text": "Maithri Theatre"}, "location": {"latitude": 17.47002, "longitude": 78.44401},
           "userRatingCount": 9000, "primaryType": "movie_theater", "types": ["movie_theater", "point_of_interest"]},
          {"displayName": {"text": "Chai Point"}, "location": {"latitude": 17.4705, "longitude": 78.4440},
           "userRatingCount": 120, "types": ["cafe"]},
          {"displayName": {"text": "Balanagar Metro Station"}, "location": {"latitude": 17.4712, "longitude": 78.4421},
           "userRatingCount": 300, "primaryType": "subway_station"},
          {"displayName": {"text": "Far Mall"}, "location": {"latitude": 17.4760, "longitude": 78.4440}, "userRatingCount": 25000,
           "primaryType": "shopping_mall"},
          {"location": {"latitude": 17.47, "longitude": 78.44}}
        ]}
    """.trimIndent()

    @Test
    fun readsOverpassAndJoinsFlyoverPieces() {
        val found = Landmarks.parseOverpass(overpass)
        val flyover = found.single { it.kind == LandmarkKind.FLYOVER }
        assertEquals("Balanagar Flyover", flyover.name)
        assertEquals("బాలానగర్ ఫ్లైఓవర్", flyover.nameTe)
        assertEquals(4, flyover.shape.size)
        // A bridge on a road with an ordinary name, a cafe without Wikidata and a numbered signal aren't landmarks.
        assertTrue(found.none { it.name == "NH44" || it.name == "Some Cafe" || it.name == "12" })
        assertEquals(LandmarkKind.METRO, found.single { it.name == "Balanagar" }.kind)
        assertEquals(LandmarkKind.BUS_STOP, found.single { it.name == "Balanagar Bus Stop" }.kind)
    }

    @Test
    fun readsGoogleAndSkipsNamelessPlaces() {
        val found = Landmarks.parseGoogle(google)
        assertEquals(4, found.size)
        assertEquals(LandmarkKind.THEATRE, found[0].kind)
        assertEquals(9000, found[0].reviews)
        assertEquals(LandmarkKind.METRO, found[2].kind)
    }

    @Test
    fun flyoverBeatsTheCafeAndTheDestinationIsLeftOut() {
        val found = Landmarks.parseOverpass(overpass) + Landmarks.parseGoogle(google)
        val ranked = Landmarks.rank(found, dest, "Maithri Theatre", from = null)
        assertEquals("Balanagar Flyover", ranked.first().landmark.name)
        assertTrue(ranked.none { it.landmark.name == "Maithri Theatre" })
        assertTrue(ranked.none { it.landmark.name == "Far Mall" })
        // The Google and OpenStreetMap metro station are one landmark.
        val metro = ranked.filter { it.landmark.kind == LandmarkKind.METRO }
        assertEquals(1, metro.size)
        assertEquals(LandmarkSource.BOTH, metro.single().landmark.source)
        // The distance is to the flyover's nearest part, not its middle.
        assertEquals(212.0, ranked.first().distanceM, 5.0)
    }

    @Test
    fun aPickedLandmarkComesFirst() {
        val found = Landmarks.parseOverpass(overpass) + Landmarks.parseGoogle(google)
        val chai = Landmarks.parseGoogle(google).single { it.name == "Chai Point" }
        val ranked = Landmarks.rank(found, dest, "Maithri Theatre", from = null, picked = listOf(chai))
        assertEquals("Chai Point", ranked.first().landmark.name)
        assertTrue(ranked.first().picked)
    }

    @Test
    fun yourMarkedLandmarkAndSavedPlacesComeFirst() {
        val found = Landmarks.parseOverpass(overpass) + Landmarks.parseGoogle(google)
        val marked = Landmark("Ratnadeep", LandmarkKind.OTHER, Point(17.4700, 78.4452), LandmarkSource.MARKED)
        val saved = Landmark("Cult Gym", LandmarkKind.OTHER, Point(17.4712, 78.4440), LandmarkSource.SAVED)
        val atDest = Landmark("Maithri", LandmarkKind.OTHER, Point(17.47001, 78.44401), LandmarkSource.SAVED)
        val ranked = Landmarks.rank(found, dest, "Maithri Theatre", from = Point(17.4600, 78.4452), own = listOf(saved, marked, atDest))
        assertEquals(listOf("Ratnadeep", "Cult Gym"), ranked.take(2).map { it.landmark.name })
        // The way from your landmark is worked out like any other: coming north, the destination is to the west.
        assertEquals(Way.LEFT, ranked.first().directions.way)
        assertEquals("Ratnadeep, then 130 m left, Maithri Theatre".replace("130", ranked.first().directions.meters.toString()),
            DriverLine.build(ranked.first(), "Maithri Theatre", DriverLang.EN))
        // A saved place on top of the destination is the destination.
        assertTrue(ranked.none { it.landmark.name == "Maithri" })
    }

    @Test
    fun cutsAdvertsOffGoogleNames() {
        assertEquals("RNC Hospitals", Landmarks.cleanName("RNC Hospitals | Best Hospital in Balanagar Hyderabad"))
        assertEquals("Mythri Theatres – Vimal 70MM", Landmarks.cleanName("Mythri Theatres – Vimal 70MM"))
        assertEquals("Mythri Theatres", Landmarks.cleanName("Mythri Theatres – Vimal 70MM Balanagar Hyderabad"))
        assertEquals("| odd", Landmarks.cleanName("| odd"))
        assertEquals("Westin Hospitals (SRM)", Landmarks.cleanName("Westin Hospitals (SRM) - Best MultiSpeciality Hospital in Madhapur, Hyderabad"))
        assertEquals("Resonance College", Landmarks.cleanName("Resonance College - Kakatiya 2 Boys Campus, Madhapur"))
        assertEquals("Hi-Tech City", Landmarks.cleanName("Hi-Tech City"))
        // Names cached before they were cut are cut when read.
        val old = org.json.JSONArray().put(org.json.JSONObject().put("n", "MAA ENT Hospitals | Balanagar").put("k", "hospital")
            .put("lat", 17.4647).put("lng", 78.4501).put("s", "google"))
        assertEquals("MAA ENT Hospitals", Landmarks.fromJson(old).single().name)
    }

    @Test
    fun aCloseKnownPlaceBeatsAFamousFarOne() {
        // Like Madhapur: a college next door against a big theatre at the edge of the search.
        val college = Landmark("Resonance College", LandmarkKind.COLLEGE, Point(17.4705, 78.4440), LandmarkSource.GOOGLE, reviews = 98)
        val theatre = Landmark("BR Hitech Theatre", LandmarkKind.THEATRE, Point(17.4660, 78.4440), LandmarkSource.GOOGLE, reviews = 16494)
        val ranked = Landmarks.rank(listOf(college, theatre), dest, "PG", from = null)
        assertEquals("Resonance College", ranked.first().landmark.name)
    }

    @Test
    fun leftAndRightDependOnWhereYouComeFrom() {
        val near = Point(17.4700, 78.4460)
        // Coming up the flyover from the south, the destination is to the west: left.
        assertEquals(Way.LEFT, Landmarks.directions(Point(17.4600, 78.4460), near, dest).way)
        // From the north it's on the right.
        assertEquals(Way.RIGHT, Landmarks.directions(Point(17.4800, 78.4460), near, dest).way)
        // Coming from the east along the same line, it's straight on; from the west, before the landmark.
        assertEquals(Way.AHEAD, Landmarks.directions(Point(17.4700, 78.4560), near, dest).way)
        assertEquals(Way.BEFORE, Landmarks.directions(Point(17.4700, 78.4300), near, dest).way)
        // With no start, a compass direction.
        assertEquals(Directions(Way.WEST, 200), Landmarks.directions(null, near, dest))
        // Close by.
        assertEquals(Way.AT, Landmarks.directions(null, Point(17.4702, 78.4440), dest).way)
        assertEquals(Way.NEXT_TO, Landmarks.directions(null, Point(17.4706, 78.4440), dest).way)
    }

    @Test
    fun linesInThreeLanguages() {
        val found = Landmarks.parseOverpass(overpass)
        val best = Landmarks.rank(found, dest, "Maithri Theatre", from = Point(17.4600, 78.4460)).first()
        assertEquals("Balanagar Flyover, then 200 m left, Maithri Theatre", DriverLine.build(best, "Maithri Theatre", DriverLang.EN))
        assertEquals("బాలానగర్ ఫ్లైఓవర్ నుండి ఎడమ వైపు 200 మీటర్లు, Maithri Theatre", DriverLine.build(best, "Maithri Theatre", DriverLang.TE))
        // No Hindi name in the map data: the English name is used.
        assertEquals("Balanagar Flyover से 200 मीटर बाएँ, Maithri Theatre", DriverLine.build(best, "Maithri Theatre", DriverLang.HI))
        assertEquals("Balanagar Flyover, then 200 m left", DriverLine.build(best, null, DriverLang.EN))
        assertEquals("Behind Ratnadeep, Maithri Theatre", DriverLine.own(OwnLandmark("Behind Ratnadeep", dest), "Maithri Theatre"))
    }

    @Test
    fun namesMatchGiveOrTakeStationWords() {
        assertTrue(Landmarks.similar("Balanagar Metro Station", "Balanagar"))
        assertTrue(Landmarks.similar("Maithri Theatre", "maithri cinema"))
        assertFalse(Landmarks.similar("Balanagar", "Balanagar Flyover"))
        assertFalse(Landmarks.similar("Ratnadeep", "Maithri Theatre"))
    }

    @Test
    fun aPinNamedForTheAreaKeepsItsFlyover() {
        val ranked = Landmarks.rank(Landmarks.parseOverpass(overpass), dest, "Balanagar", from = null)
        assertEquals("Balanagar Flyover", ranked.first().landmark.name)
    }

    @Test
    fun roundsDistances() {
        assertEquals(10, Landmarks.roundMeters(4.0))
        assertEquals(50, Landmarks.roundMeters(47.0))
        assertEquals(150, Landmarks.roundMeters(130.0))
        assertEquals(200, Landmarks.roundMeters(212.0))
    }

    @Test
    fun cacheKeepsEverything() {
        val found = Landmarks.parseOverpass(overpass) + Landmarks.parseGoogle(google)
        assertEquals(found, Landmarks.fromJson(Landmarks.toJson(found)))
        assertTrue(Landmarks.fromJson(null).isEmpty())
    }

    @Test
    fun nearbyDestinationsShareACell() {
        assertEquals(Landmarks.cellKey(Point(17.47001, 78.44001)), Landmarks.cellKey(Point(17.47099, 78.44099)))
        val center = Landmarks.cellCenter(dest)
        assertTrue(io.github.amandhakar.pinpoint.live.distanceMeters(center, dest) < 170)
        assertNull(LandmarkKind.entries.firstOrNull { it.key == "nope" })
    }

    /** The Hyderabad file built into the app, read the way the app reads it. */
    private val hyderabad by lazy {
        val file = listOf("src/main/assets/landmarks/hyderabad.json", "app/src/main/assets/landmarks/hyderabad.json")
            .map { java.io.File(it) }.first { it.exists() }
        Landmarks.parseOverpass(file.readText())
    }

    @Test
    fun builtInHyderabadDataFindsTheBalanagarFlyover() {
        val mythri = Point(17.4637114, 78.4512683)
        val ranked = Landmarks.rank(hyderabad, mythri, "Mythri Theatres", from = null)
        assertEquals("Babu Jagjivan Ram Flyover", ranked.first().landmark.name)
        assertEquals(LandmarkKind.FLYOVER, ranked.first().landmark.kind)
    }

    @Test
    fun builtInHyderabadDataCoversMadhapur() {
        val pg = Point(17.4480848, 78.3899113)
        assertTrue(Landmarks.rank(hyderabad, pg, "VR Destiny Co-living PG", from = null).isNotEmpty())
    }
}
