package io.github.amandhakar.pinpoint.live

/** Something in the group worth a notification. */
sealed interface GroupEvent {
    /** Someone else put up a stop, or moved theirs. */
    data class StopAdded(val uid: String, val name: String, val byLeader: Boolean, val placeName: String?, val reason: String?) : GroupEvent

    /** Someone reached the leader's stop. [reached] counts everyone there now, out of [total]. */
    data class ReachedStop(val uid: String, val name: String, val leaderName: String, val reached: Int, val total: Int) : GroupEvent

    /** You drifted further from the leader than the group's gap. */
    data class YouDrifted(val leaderName: String, val distanceM: Double, val maxGapM: Int) : GroupEvent

    /** Someone drifted further from you, the leader, than the group's gap. */
    data class MemberDrifted(val uid: String, val name: String, val distanceM: Double, val maxGapM: Int) : GroupEvent
}

/**
 * Turns each new look at a session into the events worth telling [me] about. The leader is the
 * person who started the session. It only reports changes it saw happen: the first look, someone
 * who just joined and a new gap setting are taken as they are, without events, so opening the app
 * or changing the gap doesn't set off a burst of notifications.
 *
 * Everyone works this out on their own phone from the locations they already receive, so it
 * costs no extra database reads or writes.
 */
class GroupWatch(private val me: String) {
    private var seeded = false
    private val seenStops = mutableMapOf<String, Long>()
    private var leaderStopAt: Long? = null
    private val reached = mutableSetOf<String>()
    private var gapFor: Int? = null
    private val gapKnown = mutableSetOf<String>()
    private val beyond = mutableSetOf<String>()

    /** Who has reached the leader's current stop, by user id. */
    val reachedStop: Set<String> get() = reached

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

        // Who has reached the leader's stop. Once there, they count as there until it moves.
        val stop = session.stops[leader]
        if (stop == null) {
            leaderStopAt = null
            reached.clear()
        } else {
            val newStop = leaderStopAt != stop.updatedAt
            if (newStop) {
                leaderStopAt = stop.updatedAt
                reached.clear()
            }
            reached.retainAll(members.keys)
            members.values.filter { fresh(it) && it.uid !in reached && distanceMeters(it.point, stop.point) <= REACH_M }.forEach { m ->
                reached += m.uid
                if (seeded && !newStop && m.uid != me) {
                    events += GroupEvent.ReachedStop(m.uid, nameOf(m.uid), nameOf(leader), reached.count { it in members }, members.size)
                }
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
        if (gap != null && fresh(leaderMember)) {
            val pairs = if (me == leader) members.values.filter { it.uid != leader } else listOfNotNull(members[me])
            pairs.filter { fresh(it) }.forEach { m ->
                val d = distanceMeters(m.point, leaderMember!!.point)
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
    }
}
