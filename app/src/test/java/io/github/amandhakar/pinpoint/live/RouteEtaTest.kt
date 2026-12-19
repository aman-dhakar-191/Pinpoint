package io.github.amandhakar.pinpoint.live

import org.junit.Assert.assertEquals
import org.junit.Test

class RouteEtaTest {
    @Test
    fun minutesRoundUp() {
        assertEquals(0, RouteEta.minutes(0))
        assertEquals(1, RouteEta.minutes(20))
        assertEquals(2, RouteEta.minutes(61))
    }

    @Test
    fun durationText() {
        assertEquals("25 min", RouteEta.durationText(25 * 60))
        assertEquals("1 h", RouteEta.durationText(3600))
        assertEquals("1 h 5 min", RouteEta.durationText(3900))
    }

    @Test
    fun distanceText() {
        assertEquals("850 m", RouteEta.distanceText(850))
        assertEquals("12.4 km", RouteEta.distanceText(12_400))
        assertEquals("12 km", RouteEta.distanceText(12_020))
        assertEquals(12.4, RouteEta.km(12_389), 0.0)
    }
}
