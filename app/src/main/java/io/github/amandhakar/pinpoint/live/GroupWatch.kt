package io.github.amandhakar.pinpoint.live

/** Something in the group worth a notification. */
sealed interface GroupEvent {
    /** Someone else put up a stop, or moved theirs. */
    data class StopAdded(val uid: String, val name: String, val byLeader: Boolean, val placeName: String?, val reason: String?) : GroupEvent

    /** Someone reached the leader's stop. [reached] counts everyone there now, out of [total]. */
    data class ReachedStop(val uid: String, val name: String, val leaderName: String, val reached: Int, val total: Int) : GroupEvent

    /** Everyone has reached the leader's stop. When it's the [final] one, the leader's phone ends the group. */
    data class AllArrived(val leaderName: String, val final: Boolean) : GroupEvent

    /** You drifted further from the leader than the group's gap. */
    data class YouDrifted(val leaderName: String, val distanceM: Double, val maxGapM: Int) : GroupEvent

    /** Someone drifted further from you, the leader, than the group's gap. */
    data class MemberDrifted(val uid: String, val name: String, val distanceM: Double, val maxGapM: Int) : GroupEvent

    /** Someone sent a quick status, such as "Stuck in traffic". */
    data class StatusPosted(val uid: String, val name: String, val text: String) : GroupEvent

    /** Someone's battery is low and they aren't charging. */
    data class BatteryLow(val uid: String, val name: String, val level: Int) : GroupEvent

    /** Someone sent an SOS from [point]. */
    data class SosSent(val uid: String, val name: String, val point: Point) : GroupEvent

    /** Someone found meetup spots for the group to vote on. */
    data class MeetupSuggested(val uid: String, val name: String, val count: Int) : GroupEvent
}

/**
 * Turns each new look at a session into the events worth telling [me] about. The leader is the
 * person who started the session. It only reports changes it saw happen: the first look, someone
 * who just joined and a new gap setting are taken as they are, without events, so opening the app
 * or changing the gap doesn't set off a burst of notifications. An SOS is the exception: a recent
 * one is always told.
 *
 * Everyone works this out on their own phone from what they already receive, so it costs no
 * extra database reads.
 */
class GroupWatch(private val me: String) {
    private var seeded = false
    private val seenStops = mutableMapOf<String, Long>()
    private var arrivalsFor: Long? = null
    private val seenArrivals = mutableSetOf<String>()
    private var allArrivedFor: Long? = null
    private var gapFor: Int? = null
    private val gapKnown = mutableSetOf<String>()
    private val beyond = mutableSetOf<String>()
    private val seenStatus = mutableMapOf<String, Long>()
    private val batteryKnown = mutableSetOf<String>()
    private val lowBattery = mutableSetOf<String>()
    private val seenSos = mutableMapOf<String, Long>()
    private var seenMeetupAt: Long? = null

    fun update(session: LiveSession, now: Long): List<GroupEvent> {
        val events = mutableListOf<GroupEvent>()
        val members = session.members.associateBy { it.uid }
        fun nameOf(uid: String) = members[uid]?.name.orEmpty()
        fun fresh(m: Member?) = m != null && now - m.updatedAt <= FRESH_MS
        val leader = session.owner

        // Stops other people put up.
        session.stops.values.forEach { stop ->
            if (seenStops[stop.uid] != stop.updatedAt) {
                if (seeded && stop.uid != me && stop.uid in members) {
                    events += GroupEvent.StopAdded(stop.uid, nameOf(stop.uid), stop.uid == leader, stop.placeName, stop.reason)
                }
                seenStops[stop.uid] = stop.updatedAt
            }
        }
        seenStops.keys.retainAll(session.stops.keys)

        // Arrivals at the leader's stop, which each person records for themselves.
        val stop = session.stops[leader]
        val arrived = session.arrivedInOrder
        if (stop == null) {
            arrivalsFor = null
            seenArrivals.clear()
        } else {
            val newStop = arrivalsFor != stop.updatedAt
            if (newStop) {
                arrivalsFor = stop.updatedAt
                seenArrivals.clear()
            }
            arrived.filter { it !in seenArrivals }.forEach { uid ->
                seenArrivals += uid
                if (seeded && !newStop && uid != me) {
                    events += GroupEvent.ReachedStop(uid, nameOf(uid), nameOf(leader), arrived.size, members.size)
                }
            }
            if (members.size >= 2 && arrived.size == members.size && allArrivedFor != stop.updatedAt) {
                allArrivedFor = stop.updatedAt
                if (seeded) events += GroupEvent.AllArrived(nameOf(leader), stop.final)
            }
        }

        // The gap: you against the leader, or, for the leader, everyone against them.
        val gap = session.maxGapM
        if (gap != gapFor) {
            gapFor = gap
            gapKnown.clear()
            beyond.clear()
        }
        val leaderMember = members[leader]
        if (gap != null && leaderMember != null && fresh(leaderMember)) {
            val pairs = if (me == leader) members.values.filter { it.uid != leader } else listOfNotNull(members[me])
            pairs.filter { fresh(it) }.forEach { m ->
                val d = distanceMeters(m.point, leaderMember.point)
                val known = m.uid in gapKnown
                gapKnown += m.uid
                when {
                    d > gap && m.uid !in beyond -> {
                        beyond += m.uid
                        if (seeded && known) {
                            events += if (me == leader) GroupEvent.MemberDrifted(m.uid, nameOf(m.uid), d, gap)
                            else GroupEvent.YouDrifted(nameOf(leader), d, gap)
                        }
                    }
                    // Back well inside, so a walk along the edge doesn't keep notifying.
                    d < gap * BACK_INSIDE -> beyond -= m.uid
                }
            }
        }
        gapKnown.retainAll(members.keys)
        beyond.retainAll(members.keys)

        // Quick status, only while it's recent.
        session.statuses.forEach { (uid, status) ->
            if (seenStatus[uid] != status.at) {
                if (seeded && uid != me && uid in members && now - status.at <= STATUS_FRESH_MS) {
                    events += GroupEvent.StatusPosted(uid, nameOf(uid), status.text)
                }
                seenStatus[uid] = status.at
            }
        }
        seenStatus.keys.retainAll(session.statuses.keys)

        // Low battery, once each time it drops.
        members.values.filter { it.uid != me }.forEach { m ->
            val level = m.battery ?: return@forEach
            val known = m.uid in batteryKnown
            batteryKnown += m.uid
            when {
                level <= LOW_BATTERY && !m.charging && m.uid !in lowBattery -> {
                    lowBattery += m.uid
                    if (seeded && known) events += GroupEvent.BatteryLow(m.uid, nameOf(m.uid), level)
                }
                level > LOW_BATTERY_CLEAR || m.charging -> lowBattery -= m.uid
            }
        }
        batteryKnown.retainAll(members.keys)
        lowBattery.retainAll(members.keys)

        // SOS: always told while recent, even on the first look.
        session.sos.forEach { (uid, sos) ->
            if (seenSos[uid] != sos.at) {
                if (uid != me && uid in members && now - sos.at <= SOS_FRESH_MS) {
                    events += GroupEvent.SosSent(uid, nameOf(uid), sos.point)
                }
                seenSos[uid] = sos.at
            }
        }
        seenSos.keys.retainAll(session.sos.keys)

        // Meetup spots someone else found.
        val meetup = session.meetup
        if (meetup?.at != seenMeetupAt) {
            if (seeded && meetup != null && meetup.by != me && meetup.spots.isNotEmpty()) {
                events += GroupEvent.MeetupSuggested(meetup.by, nameOf(meetup.by), meetup.spots.size)
            }
            seenMeetupAt = meetup?.at
        }

        seeded = true
        return events
    }

    companion object {
        /** Within this many metres of the leader's stop counts as there. */
        const val REACH_M = 150.0

        /** A location older than this is too old to judge by. */
        const val FRESH_MS = 5 * 60_000L

        /** Someone beyond the gap counts as back once inside this share of it. */
        const val BACK_INSIDE = 0.8

        /** The gaps a leader can choose from, in metres. */
        val GAP_CHOICES = listOf(500, 1_000, 2_000, 5_000, 10_000)

        /** A status shows, and is told, for this long. */
        const val STATUS_FRESH_MS = 30 * 60_000L

        /** A battery at or under this percentage, not charging, is low. Above the second, it's fine again. */
        const val LOW_BATTERY = 15
        const val LOW_BATTERY_CLEAR = 25

        /** An SOS is told to someone who opens the group within this long of it. */
        const val SOS_FRESH_MS = 60 * 60_000L

        /**
         * When [me], at [myPoint], has just reached the leader's stop and hasn't said so yet: the
         * stop's updatedAt, to write as an arrival. Otherwise null.
         */
        fun arrivalDue(session: LiveSession, me: String, myPoint: Point?): Long? {
            val stop = session.stops[session.owner] ?: return null
            if (myPoint == null || distanceMeters(myPoint, stop.point) > REACH_M) return null
            if (session.arrivals[me]?.stopAt == stop.updatedAt) return null
            return stop.updatedAt
        }
    }
}
