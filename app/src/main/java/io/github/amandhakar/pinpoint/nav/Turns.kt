package io.github.amandhakar.pinpoint.nav

import kotlin.math.roundToInt

/** What kind of turn a step is, which picks the arrow and the short "now" words. */
enum class TurnKind {
    LEFT, RIGHT, SLIGHT_LEFT, SLIGHT_RIGHT, SHARP_LEFT, SHARP_RIGHT,
    U_TURN, ROUNDABOUT, STRAIGHT, DEPART,
    DESTINATION, DESTINATION_LEFT, DESTINATION_RIGHT,
    OTHER;

    val isDestination: Boolean get() = this == DESTINATION || this == DESTINATION_LEFT || this == DESTINATION_RIGHT

    companion object {
        /** Where the Navigation SDK keeps its maneuver constants. */
        private val MANEUVER_CLASSES = listOf(
            "com.google.android.libraries.mapsplatform.turnbyturn.model.Maneuver",
            "com.google.android.libraries.navigation.Maneuver",
        )

        /**
         * The Navigation SDK's maneuver constants by name, read once. Matching on names keeps
         * Pinpoint working when an SDK update adds or renumbers maneuvers.
         */
        private val names: Map<Int, String> by lazy {
            val holder = MANEUVER_CLASSES.firstNotNullOfOrNull { runCatching { Class.forName(it) }.getOrNull() }
            runCatching {
                holder?.fields
                    ?.filter { it.type == Int::class.javaPrimitiveType }
                    ?.associate { it.getInt(null) to it.name }
            }.getOrNull() ?: emptyMap()
        }

        fun ofManeuver(maneuver: Int?): TurnKind = ofName(maneuver?.let { names[it] })

        /** [name] is a Maneuver constant's name, such as TURN_SLIGHT_LEFT or ROUNDABOUT_LEFT_CLOCKWISE. */
        fun ofName(name: String?): TurnKind {
            val n = name ?: return OTHER
            return when {
                n.startsWith("DESTINATION") -> when {
                    n.endsWith("LEFT") -> DESTINATION_LEFT
                    n.endsWith("RIGHT") -> DESTINATION_RIGHT
                    else -> DESTINATION
                }
                n == "DEPART" -> DEPART
                n.startsWith("ROUNDABOUT") -> ROUNDABOUT
                n.contains("U_TURN") -> U_TURN
                n.contains("SHARP_LEFT") -> SHARP_LEFT
                n.contains("SHARP_RIGHT") -> SHARP_RIGHT
                n.contains("SLIGHT_LEFT") || n.contains("KEEP_LEFT") || n.contains("FORK_LEFT") ||
                    n.contains("RAMP_LEFT") || n.contains("MERGE_LEFT") -> SLIGHT_LEFT
                n.contains("SLIGHT_RIGHT") || n.contains("KEEP_RIGHT") || n.contains("FORK_RIGHT") ||
                    n.contains("RAMP_RIGHT") || n.contains("MERGE_RIGHT") -> SLIGHT_RIGHT
                n.contains("LEFT") -> LEFT
                n.contains("RIGHT") -> RIGHT
                n.contains("STRAIGHT") || n.contains("NAME_CHANGE") || n.contains("CONTINUE") -> STRAIGHT
                else -> OTHER
            }
        }
    }
}

/** A distance as it's spoken: metres, or kilometres from 1 km. */
data class SpokenDistance(val metres: Int?, val km: Double?)

/**
 * Rounds [meters] for speech: to 10 m below 200 m (so it matches the banner), to 50 m below
 * 500 m, to 100 m below 1 km, then to half a kilometre, and whole kilometres from 10 km.
 */
fun spokenDistance(meters: Int): SpokenDistance {
    val m = meters.coerceAtLeast(0)
    val rounded = when {
        m < 200 -> ((m / 10.0).roundToInt() * 10).coerceAtLeast(10)
        m < 500 -> (m / 50.0).roundToInt() * 50
        m < 1000 -> (m / 100.0).roundToInt() * 100
        else -> -1
    }
    if (rounded in 1..999) return SpokenDistance(rounded, null)
    val km = if (m < 10_000) (m / 500.0).roundToInt() / 2.0 else (m / 1000.0).roundToInt().toDouble()
    return SpokenDistance(null, km.coerceAtLeast(1.0))
}

enum class LaneSide { LEFT, RIGHT, MIDDLE }

/** The [lanes] to be in for the coming turn, and where they are on the road. */
data class LaneAdvice(val side: LaneSide, val lanes: Int)

/**
 * Which lanes to keep to, given for each lane from left to right whether Google recommends it.
 * Null when there's nothing to say: no lanes known, none or all of them recommended, or
 * recommended ones apart from each other, which a few words can't describe.
 */
fun laneAdvice(recommended: List<Boolean>): LaneAdvice? {
    val count = recommended.count { it }
    if (count == 0 || count == recommended.size) return null
    val first = recommended.indexOf(true)
    val last = recommended.lastIndexOf(true)
    if (last - first + 1 != count) return null
    val side = when {
        first == 0 -> LaneSide.LEFT
        last == recommended.lastIndex -> LaneSide.RIGHT
        else -> LaneSide.MIDDLE
    }
    return LaneAdvice(side, count)
}

/** What to say for a step, worked out by [TurnAnnouncer]. */
sealed class Announcement {
    /**
     * "In 130 metres, turn left onto Road No. 2". [changeLane] on the early warning, when there's
     * still time to move to the turn's side of the road.
     */
    data class Ahead(val meters: Int, val thenKind: TurnKind?, val changeLane: Boolean = false) : Announcement()

    /** "Turn left now", near the turn. */
    data class Now(val thenKind: TurnKind?) : Announcement()

    /** The step's own words, such as "Head north on Road No. 2" at the start. */
    data object Plain : Announcement()
}

/**
 * Riding speed in metres a second, from how fast the distance to the turn shrinks. Null until
 * there are a few seconds to judge from.
 */
class SpeedTracker {
    private val samples = ArrayDeque<Pair<Long, Int>>()
    private var speed: Double? = null

    fun reset() {
        samples.clear()
        speed = null
    }

    fun add(distance: Int, atMs: Long): Double? {
        // A new step: its distances don't compare, but the speed so far still holds.
        if (samples.isNotEmpty() && distance > samples.last().second + TurnAnnouncer.NEW_STEP_JUMP_M) samples.clear()
        samples.addLast(atMs to distance)
        while (atMs - samples.first().first > WINDOW_MS) samples.removeFirst()
        val (since, from) = samples.first()
        if (atMs - since >= SETTLE_MS) speed = ((from - distance) * 1000.0 / (atMs - since)).coerceAtLeast(0.0)
        return speed
    }

    private companion object {
        const val WINDOW_MS = 10_000L
        const val SETTLE_MS = 3_000L
    }
}

/**
 * Decides when to speak a turn, without spamming. Driving: an early warning about a minute before
 * the turn (never under 500 m, and about 1 km when the speed isn't known), one at 2 km too on fast
 * roads, one at 300 m, and a short "now" right at the turn. Walking: 200 m and "now". Each new step
 * is said at once when it's already that close, and a reminder is skipped when the last one was
 * close to it.
 */
class TurnAnnouncer {
    /** The reminders on the way to a turn, furthest first. */
    private enum class Tier { FAR, EARLY, NEAR }

    private var stepKey: String? = null
    private var lastDistance = Int.MAX_VALUE
    private var lastSpoken: Int? = null
    private var said: Tier? = null
    private var saidNow = false

    /** Forget the current step, for a new route or the end of guidance. */
    fun reset() {
        stepKey = null
        lastDistance = Int.MAX_VALUE
        lastSpoken = null
        said = null
        saidNow = false
    }

    /**
     * Called on each update (about once a second). [key] tells steps apart (the instruction),
     * [distance] is metres to the turn, [nextKind] and [nextGap] are the step after it and how
     * far that one is after this turn, when known, and [speed] is in metres a second.
     */
    fun update(
        key: String,
        kind: TurnKind,
        distance: Int,
        walking: Boolean,
        nextKind: TurnKind? = null,
        nextGap: Int? = null,
        speed: Double? = null,
    ): Announcement? {
        // A new step, or the same words again further on (two steps alike in a row).
        val newStep = key != stepKey || distance > lastDistance + NEW_STEP_JUMP_M
        lastDistance = distance
        if (newStep) {
            stepKey = key
            lastSpoken = null
            said = null
            saidNow = false
        }
        val now = if (walking) NOW_WALK_M else NOW_DRIVE_M
        val then = nextKind?.takeIf { nextGap != null && nextGap <= (if (walking) THEN_WALK_M else THEN_DRIVE_M) }

        if (newStep && kind == TurnKind.DEPART) {
            saidNow = true
            lastSpoken = distance
            return Announcement.Plain
        }
        if (saidNow) return null
        if (distance <= now) {
            saidNow = true
            val last = lastSpoken
            lastSpoken = distance
            // Already told within a short way of the turn: the "now" would only repeat it.
            if (last != null && last <= now * 2) return null
            return Announcement.Now(then)
        }
        val reminders = reminders(walking, speed)
        // The closest reminder we're within.
        val within = reminders.lastOrNull { distance <= it.second }
        if (newStep) {
            // Far away: wait for the first reminder rather than reading out a long distance.
            val (first, firstAt) = reminders.first()
            if (distance > firstAt * FIRST_SPEAK_FACTOR) return null
            val tier = within?.first ?: first
            said = tier
            lastSpoken = distance
            return Announcement.Ahead(distance, then, changeLane = !walking && tier == Tier.EARLY)
        }
        val (tier, at) = within ?: return null
        if (said?.let { tier <= it } == true) return null
        said = tier
        // Each says the distance once, unless the last words were already near it. The early
        // warning carries the side to move to, so it gives way less easily.
        val gap = if (tier == Tier.EARLY) EARLY_GAP_FACTOR else GAP_FACTOR
        val last = lastSpoken
        if (last != null && last <= at * gap) return null
        lastSpoken = distance
        return Announcement.Ahead(distance, then, changeLane = !walking && tier == Tier.EARLY)
    }

    private fun reminders(walking: Boolean, speed: Double?): List<Pair<Tier, Int>> {
        if (walking) return listOf(Tier.NEAR to WALK_REMINDER_M)
        val early = speed?.let { (it * EARLY_SECONDS).roundToInt().coerceIn(EARLY_MIN_M, EARLY_MAX_M) } ?: EARLY_DEFAULT_M
        // The 2 km one only when it comes clearly before the early warning.
        val far = speed != null && speed >= FAST_MPS && early * GAP_FACTOR <= FAR_M
        return listOfNotNull((Tier.FAR to FAR_M).takeIf { far }, Tier.EARLY to early, Tier.NEAR to NEAR_M)
    }

    companion object {
        /** Lanes are only worth mentioning within this of the turn. */
        const val LANES_WITHIN_M = 2500

        const val NOW_DRIVE_M = 60
        const val NOW_WALK_M = 20
        const val NEAR_M = 300
        const val WALK_REMINDER_M = 200

        /** The early warning comes this long before the turn, within these distances. */
        const val EARLY_SECONDS = 60
        const val EARLY_MIN_M = 500
        const val EARLY_MAX_M = 2500
        const val EARLY_DEFAULT_M = 1000

        const val FAR_M = 2000
        /** About 70 km/h. */
        const val FAST_MPS = 20.0

        const val THEN_DRIVE_M = 100
        const val THEN_WALK_M = 30

        /** A new step this much beyond the first reminder waits for it. */
        const val FIRST_SPEAK_FACTOR = 1.5

        /** A reminder at distance d is skipped if the last one was under d × this. */
        const val GAP_FACTOR = 1.5
        const val EARLY_GAP_FACTOR = 1.2

        const val NEW_STEP_JUMP_M = 80
    }
}
