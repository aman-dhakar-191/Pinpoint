package io.github.amandhakar.pinpoint.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteLineTest {
    @Test
    fun encodesGooglesExample() {
        // From Google's encoded polyline documentation.
        val points = listOf(Point(38.5, -120.2), Point(40.7, -120.95), Point(43.252, -126.453))
        assertEquals("_p~iF~ps|U_ulLnnqC_mqNvxq`@", RouteLine.encode(points))
    }

    @Test
    fun decodesWhatItEncodes() {
        val points = listOf(Point(17.44781, 78.37712), Point(17.44912, 78.38001), Point(17.4301, 78.4011))
        val back = RouteLine.decode(RouteLine.encode(points))
        assertEquals(points.size, back.size)
        points.zip(back).forEach { (a, b) ->
            assertEquals(a.lat, b.lat, 1e-5)
            assertEquals(a.lng, b.lng, 1e-5)
        }
    }

    @Test
    fun badTextDecodesToNothing() {
        assertTrue(RouteLine.decode("_p~").isEmpty())
        assertTrue(RouteLine.decode("  ").isEmpty())
    }

    @Test
    fun thinKeepsEndsAndLimit() {
        val points = List(1000) { Point(it / 1000.0, 0.0) }
        val thin = RouteLine.thin(points, 150)
        assertEquals(150, thin.size)
        assertEquals(points.first(), thin.first())
        assertEquals(points.last(), thin.last())
        assertTrue(RouteLine.encode(thin).length < RouteLine.MAX_LENGTH)
    }
}
