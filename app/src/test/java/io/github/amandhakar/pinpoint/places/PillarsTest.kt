package io.github.amandhakar.pinpoint.places

import io.github.amandhakar.pinpoint.live.Point
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PillarsTest {
    private val spot = Point(17.4341, 78.4459)

    private fun hit(name: String, address: String? = null, at: Point = spot) = Pillars.Hit(name, name, address, at)

    @Test
    fun readsWhatPeopleType() {
        assertEquals(Pillars.Code('C', 1440), Pillars.parseQuery("C1440"))
        assertEquals(Pillars.Code('A', 750), Pillars.parseQuery("a-750"))
        assertEquals(Pillars.Code(null, 1055), Pillars.parseQuery("pillar 1055"))
        assertEquals(Pillars.Code('A', 1080), Pillars.parseQuery("Metro Pillar No. A 1080"))
        assertEquals(Pillars.Code(null, 1080), Pillars.parseQuery("near metro pillar 1080 ameerpet"))
        assertNull(Pillars.parseQuery("Ameerpet"))
        assertNull(Pillars.parseQuery("pillar 1"))
        assertNull(Pillars.parseQuery("C1450, Link Road"))
        assertNull(Pillars.parseQuery("Ashok Pillar Road"))
        assertNull(Pillars.parseQuery("Cafe near pillar 12"))
    }

    @Test
    fun tellsAPillarFromAPlaceBesideOne() {
        assertEquals(Pillars.Code('C', 1500), Pillars.fromName("Metro Pillar Number C1500"))
        assertEquals(Pillars.Code(null, 1055), Pillars.fromName("Metro Pillar no.1055"))
        assertEquals(Pillars.Code('A', 1285), Pillars.fromName("metro station, pillar no.A1285"))
        assertNull(Pillars.fromName("METRO PILLAR"))
        assertNull(Pillars.fromName("Pillar No"))
        assertNull(Pillars.fromName("Coffee Point, Metro Pillar A1077"))
        assertEquals(listOf(Pillars.Code('A', 1077)), Pillars.mentionedIn("Metro pillar no. A 1077, beside the mall"))
    }

    @Test
    fun searchPutsThePillarFirstAndNeverOffersAnother() {
        val hits = listOf(
            hit("Some Sweets", "Near Metro Pillar C1440, Ameerpet Rd"),
            hit("Metro Pillar Number C1445"),
            hit("Metro Pillar Number C1440", "Ameerpet Rd"),
            hit("Metro Pillar Number A1440"),
            hit("Ameerpet"),
        )
        val found = Pillars.results(Pillars.Code('C', 1440), hits)
        assertEquals(listOf("Metro pillar C1440", "Some Sweets"), found.map { it.name })
        assertEquals("Address mentions pillar C1440 · Near Metro Pillar C1440, Ameerpet Rd", found[1].address)
        assertEquals(emptyList<Place>(), Pillars.results(Pillars.Code('C', 1441), hits))
    }

    @Test
    fun onlyTheNearestPillarIsOfferedAndACloseOneComesFirst() {
        val dest = Point(17.4350, 78.4450)
        val found = Pillars.landmarks(
            listOf(
                hit("Metro Pillar Number C1452", at = Point(17.4352, 78.4450)),
                hit("Metro Pillar Number C1450", at = Point(17.4360, 78.4450)),
                hit("Some Shop, Pillar C1451", at = dest),
            ),
        ) + Landmark("Ameerpet", LandmarkKind.METRO, Point(17.4356, 78.4446), LandmarkSource.GOOGLE, reviews = 60_000)

        val options = Landmarks.rank(found, dest, "Corner Flat", from = null)
        assertEquals(listOf("Metro pillar C1452", "Ameerpet"), options.map { it.landmark.name })
        assertEquals("At Metro pillar C1452", DriverLine.build(options[0], null, DriverLang.EN))

        // Searched for a pillar itself: no other pillar is a useful landmark for it.
        val toPillar = Landmarks.rank(found, dest, "Metro pillar C1451", from = null)
        assertEquals(listOf("Ameerpet"), toPillar.map { it.landmark.name })
    }

    @Test
    fun aPillarFurtherOffIsStillOfferedInABusyPlace() {
        val dest = Point(17.4350, 78.4450)
        val busy = listOf("One Mall", "Two Theatre", "Three Temple", "Four Hospital").map {
            Landmark(it, LandmarkKind.MALL, Point(17.4355, 78.4450), LandmarkSource.GOOGLE, reviews = 20_000)
        }
        val pillar = Pillars.landmarks(listOf(hit("Metro pillar No.C, 1494", at = Point(17.4360, 78.4450))))

        val options = Landmarks.rank(busy + pillar, dest, "Corner Flat", from = null)

        assertEquals(5, options.size)
        assertEquals("Metro pillar C1494", options.last().landmark.name)
    }

    @Test
    fun looksForEachCorridorByItsLetter() {
        val queries = Pillars.LINES.map { org.json.JSONObject(Pillars.aroundBody(spot, it)).getString("textQuery") }
        assertEquals(listOf("Metro Pillar Number A", "Metro Pillar Number B", "Metro Pillar Number C"), queries)
    }

    @Test
    fun keepsAPillarThroughTheCache() {
        val pillar = Pillars.landmarks(listOf(hit("Metro Pillar Number C1440"))).single()
        assertEquals(pillar, Landmarks.fromJson(Landmarks.toJson(listOf(pillar))).single())
    }
}
