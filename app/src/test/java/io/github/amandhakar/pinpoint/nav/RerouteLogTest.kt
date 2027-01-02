package io.github.amandhakar.pinpoint.nav

import org.junit.Assert.assertEquals
import org.junit.Test

class RerouteLogTest {
    @Test
    fun showsTheLatestReadingAndOneFromBefore() {
        val fixes = listOf(
            Fix(1_000, 13.1, 77.3, 6f, 10f, 352f),
            Fix(6_000, 13.2, 77.4, 9f, 10f, 350f),
            Fix(7_000, 13.123456, 77.394561, 23.4f, 11.7f, 95f),
        )
        assertEquals(
            "12:07 · 13.12346, 77.39456 · GPS ±23 m, 42 km/h, heading 95° · 6 s before: ±6 m, 36 km/h, heading 352°",
            RerouteLog.line("12:07", 7_500, fixes),
        )
    }

    @Test
    fun saysWhenTheFixIsOldOrMissing() {
        assertEquals("12:07 · no GPS fix", RerouteLog.line("12:07", 0, emptyList()))
        assertEquals(
            "12:07 · 13.5, 77.5 · GPS no detail (12 s old)",
            RerouteLog.line("12:07", 13_000, listOf(Fix(1_000, 13.5, 77.5, null, null, null))),
        )
    }

    @Test
    fun keepsOnlyTheNewestLines() {
        val full = (1..RerouteLog.MAX_LINES).map { "$it" }
        val next = RerouteLog.add(full, "new")
        assertEquals(RerouteLog.MAX_LINES, next.size)
        assertEquals("2", next.first())
        assertEquals("new", next.last())
    }
}
