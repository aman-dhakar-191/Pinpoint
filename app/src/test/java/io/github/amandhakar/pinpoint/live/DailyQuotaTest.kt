package io.github.amandhakar.pinpoint.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyQuotaTest {
    @Test
    fun capsTheDay() {
        val q = DailyQuota("2026-11-29", 58)
        assertTrue(q.allows("2026-11-29", 2, 60))
        assertFalse(q.allows("2026-11-29", 3, 60))
    }

    @Test
    fun aNewDayStartsAgain() {
        val q = DailyQuota("2026-11-28", 60)
        assertTrue(q.allows("2026-11-29", 5, 60))
        assertEquals(DailyQuota("2026-11-29", 5), q.spend("2026-11-29", 5))
    }

    @Test
    fun survivesStorage() {
        val q = DailyQuota("2026-11-29", 7)
        assertEquals(q, DailyQuota.parse(q.encode()))
        assertEquals(0, DailyQuota.parse(null).usedOn("2026-11-29"))
        assertEquals(0, DailyQuota.parse("garbage").usedOn("2026-11-29"))
    }
}
