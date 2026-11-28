package io.github.amandhakar.pinpoint.live

/**
 * Decides when a moving target (a friend, or the meeting point) has moved enough to set a new
 * destination.
 *
 * Google bills every destination the app sets, so a target that updates every few seconds must
 * not reroute every few seconds. Rerouting on the way to a fixed destination is free; only these
 * destination changes cost. Defaults: at least [minMoveMeters] moved, at least [minIntervalMs]
 * since the last change, and at most [maxPerTrip] changes in one trip.
 */
class RerouteThrottle(
    val minMoveMeters: Double = 100.0,
    val minIntervalMs: Long = 2 * 60_000L,
    val maxPerTrip: Int = 30,
) {
    private var lastTarget: Point? = null
    private var lastSetAt: Long = 0
    var changes: Int = 0
        private set

    /** Call when a trip starts with its first destination. That one counts too. */
    fun started(target: Point, nowMs: Long) {
        lastTarget = target
        lastSetAt = nowMs
        changes = 1
    }

    fun reset() {
        lastTarget = null
        lastSetAt = 0
        changes = 0
    }

    /** True if [target] should become the new destination now. */
    fun shouldReroute(target: Point, nowMs: Long): Boolean {
        val last = lastTarget ?: return false
        if (changes >= maxPerTrip) return false
        if (nowMs - lastSetAt < minIntervalMs) return false
        return distanceMeters(last, target) >= minMoveMeters
    }

    /** Call after a reroute to [target] was sent. */
    fun rerouted(target: Point, nowMs: Long) {
        lastTarget = target
        lastSetAt = nowMs
        changes += 1
    }

    val capReached: Boolean get() = changes >= maxPerTrip
}
