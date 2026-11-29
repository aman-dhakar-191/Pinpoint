package io.github.amandhakar.pinpoint.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveLogicTest {
    private val connaughtPlace = Point(28.6315, 77.2167)
    private val indiaGate = Point(28.6129, 77.2295)

    @Test
    fun distanceIsAboutRight() {
        // Connaught Place to India Gate is about 2.4 km.
        val d = distanceMeters(connaughtPlace, indiaGate)
        assertTrue("was $d", d in 2_300.0..2_500.0)
        assertEquals(0.0, distanceMeters(indiaGate, indiaGate), 0.001)
    }

    @Test
    fun midpointIsHalfway() {
        val mid = midpoint(connaughtPlace, indiaGate)
        val toA = distanceMeters(mid, connaughtPlace)
        val toB = distanceMeters(mid, indiaGate)
        assertEquals(toA, toB, 1.0)
        assertEquals(distanceMeters(connaughtPlace, indiaGate) / 2, toA, 1.0)
    }

    @Test
    fun centroidOfTwoIsTheMidpoint() {
        val c = checkNotNull(centroid(listOf(connaughtPlace, indiaGate)))
        val mid = midpoint(connaughtPlace, indiaGate)
        assertEquals(0.0, distanceMeters(c, mid), 1.0)
    }

    @Test
    fun centroidOfAGroupIsInTheMiddle() {
        val east = Point(0.0, 1.0)
        val west = Point(0.0, -1.0)
        val north = Point(1.0, 0.0)
        val south = Point(-1.0, 0.0)
        val c = checkNotNull(centroid(listOf(east, west, north, south)))
        assertEquals(0.0, c.lat, 0.0001)
        assertEquals(0.0, c.lng, 0.0001)
        assertNull(centroid(emptyList()))
    }

    @Test
    fun midpointAcrossTheDateLine() {
        val mid = midpoint(Point(0.0, 179.0), Point(0.0, -179.0))
        assertEquals(180.0, kotlin.math.abs(mid.lng), 0.001)
    }

    @Test
    fun throttleWaitsForDistanceAndTime() {
        val t = RerouteThrottle(minMoveMeters = 100.0, minIntervalMs = 120_000, maxPerTrip = 3)
        assertFalse("nothing before start", t.shouldReroute(indiaGate, 0))
        t.started(connaughtPlace, 0)
        assertEquals(1, t.changes)
        assertFalse("too soon", t.shouldReroute(indiaGate, 60_000))
        val near = Point(connaughtPlace.lat + 0.0003, connaughtPlace.lng) // about 33 m
        assertFalse("too close", t.shouldReroute(near, 200_000))
        assertTrue(t.shouldReroute(indiaGate, 200_000))
        t.rerouted(indiaGate, 200_000)
        assertFalse("interval restarts", t.shouldReroute(connaughtPlace, 250_000))
        assertTrue(t.shouldReroute(connaughtPlace, 400_000))
        t.rerouted(connaughtPlace, 400_000)
        assertTrue(t.capReached)
        assertFalse("cap", t.shouldReroute(indiaGate, 10_000_000))
    }

    @Test
    fun codesAreRandomAndReadable() {
        val a = ShareCode.generate()
        val b = ShareCode.generate()
        assertEquals(ShareCode.LENGTH, a.length)
        assertTrue(a != b)
        assertEquals(a, ShareCode.normalize(a))
        assertEquals(a, ShareCode.normalize(ShareCode.pretty(a).lowercase()))
    }

    @Test
    fun normalizeCleansInputAndLinks() {
        assertEquals("2345678ABC", ShareCode.normalize(" 23456-78abc "))
        assertEquals("2345678ABC", ShareCode.normalize("pinpoint://join/2345678ABC"))
        assertEquals("2345678ABC", ShareCode.normalize("https://aman-dhakar-191.github.io/Pinpoint/join/#2345678ABC"))
        assertNull(ShareCode.normalize("too short"))
        assertNull(ShareCode.normalize("2345678AB!"))
        assertNull("0 isn't in the alphabet", ShareCode.normalize("2345678AB0"))
        assertNotNull(ShareCode.normalize("Join me: pinpoint://join/23456-78ABC"))
    }
}
