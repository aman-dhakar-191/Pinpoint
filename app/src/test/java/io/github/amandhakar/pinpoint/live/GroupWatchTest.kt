package io.github.amandhakar.pinpoint.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupWatchTest {
    private val now = 1_000_000_000L
    private val base = Point(28.6315, 77.2167)

    /** A point [meters] north of [base]. */
    private fun north(meters: Double) = Point(base.lat + meters / 111_195.0, base.lng)

    private fun member(uid: String, point: Point) = Member(uid, uid.replaceFirstChar { it.uppercase() }, point, now)

    private fun session(
        members: List<Member>,
        stops: Map<String, Stop> = emptyMap(),
        maxGapM: Int? = null,
    ) = LiveSession("CODE", "lead", LiveMode.FOLLOW, now + 3_600_000, members, emptyMap(), stops, maxGapM)

    @Test
    fun firstLookTellsNothing() {
        val watch = GroupWatch("ravi")
        val s = session(
            listOf(member("lead", base), member("ravi", north(5_000.0))),
            stops = mapOf("lead" to Stop("lead", base, "Dhaba", null, 1)),
            maxGapM = 1_000,
        )
        assertTrue(watch.update(s, now).isEmpty())
    }

    @Test
    fun aNewStopIsTold() {
        val watch = GroupWatch("ravi")
        val members = listOf(member("lead", base), member("ravi", north(3_000.0)), member("sam", north(100.0)))
        watch.update(session(members), now)
        val events = watch.update(session(members, stops = mapOf("sam" to Stop("sam", north(100.0), null, "Fuel", 5))), now)
        assertEquals(listOf(GroupEvent.StopAdded("sam", "Sam", false, null, "Fuel")), events)
        // Seen once, not again.
        assertTrue(watch.update(session(members, stops = mapOf("sam" to Stop("sam", north(100.0), null, "Fuel", 5))), now).isEmpty())
    }

    @Test
    fun yourOwnStopIsNotTold() {
        val watch = GroupWatch("ravi")
        val members = listOf(member("lead", base), member("ravi", north(300.0)))
        watch.update(session(members), now)
        assertTrue(watch.update(session(members, stops = mapOf("ravi" to Stop("ravi", north(300.0), null, null, 5))), now).isEmpty())
    }

    @Test
    fun reachingTheLeadersStopIsToldInOrder() {
        val watch = GroupWatch("lead")
        val stop = mapOf("lead" to Stop("lead", base, "Dhaba", null, 1))
        val members = listOf(member("lead", base), member("ravi", north(80.0)), member("sam", north(4_000.0)))
        val leadIn = mapOf("lead" to Arrival(1, 10))
        watch.update(session(members, stop).copy(arrivals = leadIn), now)

        val events = watch.update(session(members, stop).copy(arrivals = leadIn + ("ravi" to Arrival(1, 20))), now)
        assertEquals(listOf(GroupEvent.ReachedStop("ravi", "Ravi", "Lead", 2, 3)), events)
        val s = session(members, stop).copy(arrivals = leadIn + ("ravi" to Arrival(1, 20)) + ("sam" to Arrival(1, 15)))
        assertEquals(listOf("lead", "sam", "ravi"), s.arrivedInOrder)
        val last = watch.update(s, now)
        assertTrue(last.contains(GroupEvent.AllArrived("Lead", final = false)))
        // Told once.
        assertTrue(watch.update(s, now).isEmpty())
    }

    @Test
    fun arrivalsForAnOldStopDontCount() {
        val members = listOf(member("lead", base), member("ravi", north(50.0)))
        val s = session(members, mapOf("lead" to Stop("lead", base, null, null, 2))).copy(arrivals = mapOf("ravi" to Arrival(1, 5)))
        assertTrue(s.arrivedInOrder.isEmpty())
        assertEquals(2L, GroupWatch.arrivalDue(s, "ravi", north(50.0)))
        assertEquals(null, GroupWatch.arrivalDue(s, "ravi", north(1_000.0)))
        val after = s.copy(arrivals = mapOf("ravi" to Arrival(2, 9)))
        assertEquals(null, GroupWatch.arrivalDue(after, "ravi", north(50.0)))
    }

    @Test
    fun aMovedStopIsTold() {
        val watch = GroupWatch("sam")
        val members = listOf(member("lead", base), member("ravi", north(50.0)), member("sam", north(4_000.0)))
        watch.update(session(members, mapOf("lead" to Stop("lead", base, null, null, 1))), now)
        val moved = mapOf("lead" to Stop("lead", north(10_000.0), null, null, 2))
        assertEquals(listOf(GroupEvent.StopAdded("lead", "Lead", true, null, null)), watch.update(session(members, moved), now))
    }

    @Test
    fun statusBatteryAndMeetupAreTold() {
        val watch = GroupWatch("ravi")
        val full = listOf(member("lead", base), member("ravi", base), member("sam", base).copy(battery = 60))
        watch.update(session(full), now)
        val low = listOf(member("lead", base), member("ravi", base), member("sam", base).copy(battery = 12))
        val s = session(low).copy(
            statuses = mapOf("sam" to Status("Stuck in traffic", now - 1_000)),
            meetup = MeetupPost("lead", 7, SpotKind.CAFE, listOf(Spot("Cafe", null, base))),
        )
        val events = watch.update(s, now)
        assertTrue(events.contains(GroupEvent.StatusPosted("sam", "Sam", "Stuck in traffic")))
        assertTrue(events.contains(GroupEvent.BatteryLow("sam", "Sam", 12)))
        assertTrue(events.contains(GroupEvent.MeetupSuggested("lead", "Lead", 1)))
        assertTrue(watch.update(s, now).isEmpty())
        // Charging clears it, so a later drop is told again.
        watch.update(session(listOf(member("lead", base), member("ravi", base), member("sam", base).copy(battery = 12, charging = true))), now)
        assertEquals(listOf(GroupEvent.BatteryLow("sam", "Sam", 11)), watch.update(session(listOf(member("lead", base), member("ravi", base), member("sam", base).copy(battery = 11))), now))
    }

    @Test
    fun aRecentSosIsToldEvenOnTheFirstLook() {
        val watch = GroupWatch("ravi")
        val s = session(listOf(member("lead", base), member("ravi", base))).copy(sos = mapOf("lead" to Sos(north(10.0), now - 60_000)))
        assertEquals(listOf(GroupEvent.SosSent("lead", "Lead", north(10.0))), watch.update(s, now))
        val old = GroupWatch("ravi")
        assertTrue(old.update(s.copy(sos = mapOf("lead" to Sos(base, now - GroupWatch.SOS_FRESH_MS - 1))), now).isEmpty())
    }

    @Test
    fun driftingPastTheGapTellsYouOnce() {
        val watch = GroupWatch("ravi")
        fun look(d: Double) = watch.update(session(listOf(member("lead", base), member("ravi", north(d))), maxGapM = 1_000), now)
        look(300.0)
        assertEquals(1, look(1_200.0).size)
        assertTrue(look(1_500.0).isEmpty())
        // Back just inside isn't back: no new alert at the edge.
        look(950.0)
        assertTrue(look(1_100.0).isEmpty())
        // Back well inside, then out again: told again.
        look(500.0)
        val again = look(1_300.0).single()
        assertTrue(again is GroupEvent.YouDrifted && again.maxGapM == 1_000)
    }

    @Test
    fun theLeaderHearsAboutEachMember() {
        val watch = GroupWatch("lead")
        watch.update(session(listOf(member("lead", base), member("ravi", north(200.0)), member("sam", north(200.0))), maxGapM = 500), now)
        val events = watch.update(session(listOf(member("lead", base), member("ravi", north(900.0)), member("sam", north(200.0))), maxGapM = 500), now)
        assertEquals(1, events.size)
        assertEquals("ravi", (events.single() as GroupEvent.MemberDrifted).uid)
    }

    @Test
    fun someoneAlreadyFarAwayIsNotTold() {
        val watch = GroupWatch("ravi")
        val far = listOf(member("lead", base), member("ravi", north(5_000.0)))
        watch.update(session(far), now)
        // The leader sets a gap while Ravi is already beyond it: nothing until Ravi comes close and drifts again.
        assertTrue(watch.update(session(far, maxGapM = 1_000), now).isEmpty())
        assertTrue(watch.update(session(far, maxGapM = 1_000), now).isEmpty())
    }

    @Test
    fun oldLocationsAreNotJudged() {
        val watch = GroupWatch("ravi")
        watch.update(session(listOf(member("lead", base), member("ravi", north(100.0))), maxGapM = 500), now)
        val stale = Member("lead", "Lead", base, now - GroupWatch.FRESH_MS - 1)
        assertTrue(watch.update(session(listOf(stale, member("ravi", north(3_000.0))), maxGapM = 500), now).isEmpty())
    }
}
