package io.github.amandhakar.pinpoint.places

import io.github.amandhakar.pinpoint.live.Point
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapLinkTest {
    @Test
    fun geoSpot() {
        assertEquals(MapTarget(Point(17.4435, 78.3772), null, null), MapLink.parse("geo:17.4435,78.3772"))
        assertEquals(MapTarget(Point(17.4435, 78.3772), null, null), MapLink.parse("geo:17.4435,78.3772?z=16"))
    }

    @Test
    fun geoAddressSearch() {
        val t = MapLink.parse("geo:0,0?q=6-3-30%2C+Balanagar+Main+Road%2C+Hyderabad")!!
        assertNull(t.point)
        assertEquals("6-3-30, Balanagar Main Road, Hyderabad", t.query)
    }

    @Test
    fun geoNamedSpot() {
        assertEquals(
            MapTarget(Point(17.44, 78.38), null, "Smartworks Mindspace"),
            MapLink.parse("geo:0,0?q=17.44,78.38(Smartworks%20Mindspace)"),
        )
    }

    @Test
    fun geoSpotWithName() {
        val t = MapLink.parse("geo:17.44,78.38?q=Cafe+Niloufer")!!
        assertEquals(Point(17.44, 78.38), t.point)
        assertEquals("Cafe Niloufer", t.query)
    }

    @Test
    fun geoZeroAloneIsEmpty() {
        assertNull(MapLink.parse("geo:0,0"))
    }

    @Test
    fun mapsQuery() {
        val t = MapLink.parse("https://maps.google.com/?q=Durgam+Cheruvu+Cable+Bridge")!!
        assertEquals("Durgam Cheruvu Cable Bridge", t.query)
        assertEquals(Point(17.43, 78.39), MapLink.parse("https://maps.google.com/maps?q=17.43,78.39")!!.point)
    }

    @Test
    fun mapsApiLinks() {
        assertEquals("Charminar", MapLink.parse("https://www.google.com/maps/search/?api=1&query=Charminar")!!.query)
        assertEquals("Golconda Fort", MapLink.parse("https://www.google.com/maps/dir/?api=1&destination=Golconda%20Fort")!!.query)
        assertEquals(Point(17.38, 78.4), MapLink.parse("https://www.google.com/maps/dir/?api=1&destination=17.38,78.4")!!.point)
    }

    @Test
    fun mapsPlaceLinkUsesThePlaceSpot() {
        val t = MapLink.parse(
            "https://www.google.com/maps/place/Charminar/@17.3615636,78.4720583,17z/data=!3m1!4b1!4m6!3m5!1s0x0:0x0!8m2!3d17.3615687!4d78.4746767",
        )!!
        assertEquals(Point(17.3615687, 78.4746767), t.point)
        assertEquals("Charminar", t.label)
    }

    @Test
    fun mapsPlaceLinkWithoutSpotSearchesTheName() {
        val t = MapLink.parse("https://www.google.com/maps/place/Hussain+Sagar")!!
        assertEquals("Hussain Sagar", t.query)
    }

    @Test
    fun mapsCentre() {
        assertEquals(Point(17.4, 78.5), MapLink.parse("https://www.google.com/maps/@17.4,78.5,15z")!!.point)
    }

    @Test
    fun otherLinksAreNotMapLinks() {
        assertNull(MapLink.parse("https://www.google.com/search?q=maps"))
        assertNull(MapLink.parse("https://example.com/maps?q=Charminar"))
        assertFalse(MapLink.isGoogleMaps("https://www.google.com/mapsfoo"))
    }

    @Test
    fun shortLinks() {
        assertTrue(MapLink.isShort("https://maps.app.goo.gl/AbCd123"))
        assertTrue(MapLink.isShort("https://goo.gl/maps/AbCd123"))
        assertFalse(MapLink.isShort("https://goo.gl/AbCd123"))
        assertFalse(MapLink.isShort("https://maps.google.com/?q=x"))
    }
}
