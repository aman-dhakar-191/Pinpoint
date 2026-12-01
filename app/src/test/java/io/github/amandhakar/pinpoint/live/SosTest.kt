package io.github.amandhakar.pinpoint.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SosTest {
    private val now = 1_000_000_000L
    private val here = Point(17.385044, 78.486671)

    private fun member(uid: String) = Member(uid, uid, here, now)

    private fun session(
        members: List<String>,
        sos: Map<String, Sos> = emptyMap(),
        seen: Map<String, Map<String, Long>> = emptyMap(),
    ) = LiveSession("CODE", "lead", LiveMode.FOLLOW, now + 3_600_000, members.map(::member), sos = sos, sosSeen = seen)

    @Test
    fun theSwitchIsOffUntilYouTurnItOn() {
        assertFalse(SosLogic.enabled(local = false, remote = null))
        assertTrue(SosLogic.enabled(local = true, remote = null))
        assertTrue(SosLogic.enabled(local = true, remote = true))
    }

    @Test
    fun theRemoteFlagTurnsItOffForEveryone() {
        assertFalse(SosLogic.enabled(local = true, remote = false))
    }

    @Test
    fun reachCountsOnlyConfirmationsOfThisSos() {
        val s = session(
            listOf("lead", "ravi", "sam", "asha"),
            sos = mapOf("lead" to Sos(here, 500L)),
            // Sam confirmed an older SOS; the lead's own probe never counts.
            seen = mapOf("lead" to mapOf("ravi" to 500L, "sam" to 400L, "lead" to 0L)),
        )
        assertEquals(SosReach(seen = 1, of = 3), SosLogic.reach(s, "lead"))
    }

    @Test
    fun reachIgnoresPeopleWhoLeft() {
        val s = session(listOf("lead", "ravi"), sos = mapOf("lead" to Sos(here, 500L)), seen = mapOf("lead" to mapOf("gone" to 500L)))
        assertEquals(SosReach(0, 1), SosLogic.reach(s, "lead"))
    }

    @Test
    fun noReachWithoutAnSos() {
        assertNull(SosLogic.reach(session(listOf("lead", "ravi")), "lead"))
    }

    @Test
    fun acksAreWrittenOnceForEachSos() {
        val acks = SosAcks("ravi")
        val s = session(listOf("lead", "ravi"), sos = mapOf("lead" to Sos(here, now - 1_000)))
        assertEquals(listOf("lead" to now - 1_000), acks.due(s, now))
        assertTrue(acks.due(s, now).isEmpty())
        // A new SOS from the same person is confirmed again.
        val again = session(listOf("lead", "ravi"), sos = mapOf("lead" to Sos(here, now)))
        assertEquals(listOf("lead" to now), acks.due(again, now))
    }

    @Test
    fun noAckForYourOwnOldOrConfirmedSos() {
        val acks = SosAcks("ravi")
        val own = session(listOf("lead", "ravi"), sos = mapOf("ravi" to Sos(here, now)))
        assertTrue(acks.due(own, now).isEmpty())
        val old = session(listOf("lead", "ravi"), sos = mapOf("lead" to Sos(here, now - GroupWatch.SOS_FRESH_MS - 1)))
        assertTrue(acks.due(old, now).isEmpty())
        val done = session(listOf("lead", "ravi"), sos = mapOf("lead" to Sos(here, now)), seen = mapOf("lead" to mapOf("ravi" to now)))
        assertTrue(acks.due(done, now).isEmpty())
    }

    @Test
    fun noAckOnceYouLeft() {
        val s = session(listOf("lead"), sos = mapOf("lead" to Sos(here, now)))
        assertTrue(SosAcks("ravi").due(s, now).isEmpty())
    }

    @Test
    fun mapsLinkUsesDotsWhateverTheLanguage() {
        assertEquals("https://maps.google.com/?q=17.385044,78.486671", SosLogic.mapsLink(here))
    }

    @Test
    fun numbersAreCleaned() {
        assertEquals("+919876543210", SosLogic.cleanNumber(" +91 98765-43210 "))
        assertEquals("09876543210", SosLogic.cleanNumber("(098) 765 43210"))
        assertNull(SosLogic.cleanNumber("ab"))
    }

    @Test
    fun contactsRoundTripAndStayFew() {
        val list = (1..7).fold(emptyList<SosContact>()) { acc, i -> SosLogic.add(acc, SosContact("P$i", "98765000$i")) }
        assertEquals(SosLogic.MAX_CONTACTS, list.size)
        assertEquals(list, SosLogic.decode(SosLogic.encode(list)))
        // The same number twice is kept once.
        assertEquals(list, SosLogic.add(list, SosContact("Again", list[0].number)))
    }

    @Test
    fun badContactsDecodeToNothing() {
        assertTrue(SosLogic.decode(null).isEmpty())
        assertTrue(SosLogic.decode("not json").isEmpty())
        assertEquals(listOf(SosContact("+12345", "+12345")), SosLogic.decode("""[{"number":"+12345"},{"name":"x"}]"""))
    }
}
