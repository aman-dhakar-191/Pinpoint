package io.github.amandhakar.pinpoint.live

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import io.github.amandhakar.pinpoint.BuildConfig

/**
 * The kind of session in the database. Pinpoint now starts every session as [FOLLOW] and both
 * people share; each picks whether to follow the other or meet halfway. [MEET] is still read,
 * for sessions started by older versions.
 */
enum class LiveMode(val key: String) {
    FOLLOW("follow"),
    MEET("meet"),
    ;

    companion object {
        fun of(key: String?): LiveMode? = entries.firstOrNull { it.key == key }
    }
}

/** Someone in the session. [battery] is a percentage, from Pinpoint 0.7 on. */
data class Member(
    val uid: String,
    val name: String,
    val point: Point,
    val updatedAt: Long,
    val battery: Int? = null,
    val charging: Boolean = false,
)

/** What someone in a session is navigating to: a friend, the middle of the group, or a place. */
enum class LiveGoal(val key: String) {
    FOLLOW("follow"),
    MEET("meet"),
    PLACE("place"),
    ;

    companion object {
        fun of(key: String?): LiveGoal? = entries.firstOrNull { it.key == key }
    }
}

/**
 * Where someone is heading, shown to the others. [route] is an encoded polyline ([RouteLine]).
 * An empty plan (no goal) means they aren't navigating.
 *
 * @property target whom they follow, by user id, when [goal] is [LiveGoal.FOLLOW]. Pinpoint 0.5
 *   didn't send it, because a session then had two people.
 * @property etaAt when they expect to arrive, in epoch milliseconds, from their navigation.
 * @property remainingM how far they still have to go along their route, in metres.
 */
data class Plan(
    val goal: LiveGoal? = null,
    val target: String? = null,
    val placeName: String? = null,
    val place: Point? = null,
    val route: String? = null,
    val etaAt: Long? = null,
    val remainingM: Int? = null,
)

/**
 * A stop someone added for the group to see: where they are waiting or have stopped, and why.
 * The leader's stop (the owner's) is where the group gathers, so Pinpoint counts who has reached it.
 */
data class Stop(
    val uid: String,
    val point: Point,
    val placeName: String? = null,
    val reason: String? = null,
    val updatedAt: Long,
    /** The leader's last stop: the group ends once everyone has arrived. */
    val final: Boolean = false,
)

/** When someone reached the leader's stop. [stopAt] is that stop's updatedAt, so a new stop starts afresh. */
data class Arrival(val stopAt: Long, val at: Long)

/** A one-tap status such as "5 min away", with when it was sent. */
data class Status(val text: String, val at: Long)

/** An SOS: where the sender was when they sent it. */
data class Sos(val point: Point, val at: Long)

/** Spots someone found for the group to meet at. Votes for it carry its [at]. */
data class MeetupPost(val by: String, val at: Long, val kind: SpotKind?, val spots: List<Spot>)

data class Vote(val spot: Int, val forAt: Long)

data class LiveSession(
    val code: String,
    val owner: String,
    val mode: LiveMode,
    val expiresAt: Long,
    val members: List<Member>,
    val plans: Map<String, Plan> = emptyMap(),
    /** Stops by user id: everyone can add one of their own. */
    val stops: Map<String, Stop> = emptyMap(),
    /** How far anyone may drift from the leader before both are told, or null for no limit. */
    val maxGapM: Int? = null,
    val arrivals: Map<String, Arrival> = emptyMap(),
    val statuses: Map<String, Status> = emptyMap(),
    val sos: Map<String, Sos> = emptyMap(),
    val meetup: MeetupPost? = null,
    val votes: Map<String, Vote> = emptyMap(),
) {
    /** Who has reached the leader's current stop, in the order they got there. */
    val arrivedInOrder: List<String>
        get() {
            val stop = stops[owner] ?: return emptyList()
            val here = members.map { it.uid }.toSet()
            return arrivals.filter { (uid, a) -> uid in here && a.stopAt == stop.updatedAt }
                .entries.sortedBy { it.value.at }.map { it.key }
        }

    /** Votes for the current meetup spots, by spot index. */
    val currentVotes: Map<String, Int>
        get() {
            val post = meetup ?: return emptyMap()
            return votes.filterValues { it.forAt == post.at && it.spot in post.spots.indices }.mapValues { it.value.spot }
        }
}

/**
 * Live locations in Firebase Realtime Database, signed in anonymously.
 *
 * Layout (rules in firebase/database.rules.json):
 * sessions/{code}/meta = {owner, mode, expiresAt}
 * sessions/{code}/members/{uid} = {name, lat, lng, updatedAt}
 * sessions/{code}/plans/{uid} = {goal?, target?, placeName?, placeLat?, placeLng?, route?, etaAt?, remainingM?, updatedAt}
 * sessions/{code}/stops/{uid} = {lat, lng, placeName?, reason?, updatedAt}
 * sessions/{code}/stops/{uid} gains final? (the leader's last stop)
 * sessions/{code}/arrivals/{uid} = {stopAt, at}: when they reached the leader's stop
 * sessions/{code}/status/{uid} = {text, at}
 * sessions/{code}/sos/{uid} = {lat, lng, at}
 * sessions/{code}/meetup = {by, at, kind?, spots: {0..4: {name, address?, lat, lng, rating?, ratings?}}}
 * sessions/{code}/votes/{uid} = {spot, for}: for is the meetup's at
 * sessions/{code}/settings = {maxGapM?}, which only the owner (the group's leader) can write
 *
 * A session is a group: anyone with the code can join, up to [MAX_MEMBERS]. The code is the only
 * way in: nobody can list sessions, and a member can only write their own entries, only until
 * the session expires.
 */
object LiveCloud {
    private const val TAG = "PinpointLive"
    private const val MAX_PLACE_NAME = 80
    private const val MAX_REASON = 40
    private const val MAX_ADDRESS = 160
    private const val MAX_SPOTS = 5

    /** The most people in one session, so the map and the card stay readable. */
    const val MAX_MEMBERS = 10

    /** False in builds made without google-services.json. Nothing here may be called then. */
    val available: Boolean get() = BuildConfig.HAS_FIREBASE

    private fun database(): FirebaseDatabase = FirebaseDatabase.getInstance(BuildConfig.FIREBASE_DB_URL)

    private fun session(code: String): DatabaseReference = database().getReference("sessions").child(code)

    /** Signs in anonymously if needed. [onReady] gets the user id, or null if it failed. */
    fun signIn(onReady: (String?) -> Unit) {
        val auth = FirebaseAuth.getInstance()
        auth.currentUser?.let {
            onReady(it.uid)
            return
        }
        auth.signInAnonymously()
            .addOnSuccessListener { onReady(it.user?.uid) }
            .addOnFailureListener {
                Log.w(TAG, "Anonymous sign-in failed", it)
                onReady(null)
            }
    }

    fun currentUid(): String? = if (available) FirebaseAuth.getInstance().currentUser?.uid else null

    /** Why a session couldn't be created. */
    enum class CreateProblem {
        /** Anonymous sign-in failed: often Anonymous isn't turned on under Authentication. */
        SIGN_IN,

        /** The database refused the write: usually its rules aren't published yet. */
        DENIED,

        /** Anything else, such as no connection. */
        OTHER,
    }

    /** Creates a session owned by the signed-in user. [onDone] gets the user id, or why it failed. */
    fun create(code: String, mode: LiveMode, expiresAt: Long, onDone: (uid: String?, problem: CreateProblem?) -> Unit) {
        signIn { uid ->
            if (uid == null) {
                onDone(null, CreateProblem.SIGN_IN)
                return@signIn
            }
            val meta = mapOf("owner" to uid, "mode" to mode.key, "expiresAt" to expiresAt)
            session(code).child("meta").setValue(meta, DatabaseReference.CompletionListener { error, _ ->
                when {
                    error == null -> onDone(uid, null)
                    else -> {
                        Log.w(TAG, "Couldn't create session: ${error.code} ${error.message}")
                        val problem = if (error.code == DatabaseError.PERMISSION_DENIED) CreateProblem.DENIED else CreateProblem.OTHER
                        onDone(null, problem)
                    }
                }
            })
        }
    }

    fun writeLocation(
        code: String,
        uid: String,
        name: String,
        point: Point,
        battery: Int? = null,
        charging: Boolean = false,
        onFailure: () -> Unit = {},
    ) {
        val value = buildMap<String, Any> {
            put("name", name)
            put("lat", point.lat)
            put("lng", point.lng)
            battery?.let {
                put("battery", it.coerceIn(0, 100))
                put("charging", charging)
            }
            put("updatedAt", ServerValue.TIMESTAMP)
        }
        session(code).child("members").child(uid).setValue(value).addOnFailureListener {
            Log.w(TAG, "Couldn't write location", it)
            onFailure()
        }
    }

    /**
     * Says where this person is heading. [onDone] gets false when the database refused it, which
     * happens when its rules are older than this version of Pinpoint.
     */
    fun writePlan(code: String, uid: String, plan: Plan, onDone: (Boolean) -> Unit = {}) {
        val value = buildMap<String, Any> {
            plan.goal?.let { put("goal", it.key) }
            plan.target?.let { put("target", it) }
            plan.placeName?.let { put("placeName", it.take(MAX_PLACE_NAME)) }
            plan.place?.let {
                put("placeLat", it.lat)
                put("placeLng", it.lng)
            }
            plan.route?.takeIf { it.length <= RouteLine.MAX_LENGTH }?.let { put("route", it) }
            plan.etaAt?.let { put("etaAt", it) }
            plan.remainingM?.let { put("remainingM", it.coerceAtLeast(0)) }
            put("updatedAt", ServerValue.TIMESTAMP)
        }
        session(code).child("plans").child(uid).setValue(value, DatabaseReference.CompletionListener { error, _ ->
            if (error != null) Log.w(TAG, "Couldn't write plan: ${error.code} ${error.message}")
            onDone(error == null)
        })
    }

    /**
     * Checks the database has this version's rules, by writing an empty plan and clearing this
     * person's status, which rules older than Pinpoint 0.7 refuse. [onDone] gets false when it doesn't.
     */
    fun checkRules(code: String, uid: String, onDone: (Boolean) -> Unit) {
        writePlan(code, uid, Plan()) { ok ->
            if (!ok) {
                onDone(false)
                return@writePlan
            }
            session(code).child("status").child(uid).setValue(null, DatabaseReference.CompletionListener { error, _ ->
                if (error != null) Log.w(TAG, "Status refused: ${error.code} ${error.message}")
                onDone(error == null)
            })
        }
    }

    /** Puts up this person's stop for the group, replacing any earlier one. */
    fun writeStop(
        code: String,
        uid: String,
        point: Point,
        placeName: String?,
        reason: String?,
        final: Boolean = false,
        onDone: (Boolean) -> Unit = {},
    ) {
        val value = buildMap<String, Any> {
            if (final) put("final", true)
            put("lat", point.lat)
            put("lng", point.lng)
            placeName?.takeIf { it.isNotBlank() }?.let { put("placeName", it.take(MAX_PLACE_NAME)) }
            reason?.trim()?.takeIf { it.isNotEmpty() }?.let { put("reason", it.take(MAX_REASON)) }
            put("updatedAt", ServerValue.TIMESTAMP)
        }
        session(code).child("stops").child(uid).setValue(value, DatabaseReference.CompletionListener { error, _ ->
            if (error != null) Log.w(TAG, "Couldn't write stop: ${error.code} ${error.message}")
            onDone(error == null)
        })
    }

    /** Says this person reached the leader's stop, the one put up at [stopAt]. */
    fun writeArrival(code: String, uid: String, stopAt: Long) {
        session(code).child("arrivals").child(uid)
            .setValue(mapOf("stopAt" to stopAt, "at" to ServerValue.TIMESTAMP))
            .addOnFailureListener { Log.w(TAG, "Couldn't write arrival", it) }
    }

    /** Shows a short status to the group, or clears it when [text] is null. */
    fun writeStatus(code: String, uid: String, text: String?, onDone: (Boolean) -> Unit = {}) {
        val value = text?.trim()?.takeIf { it.isNotEmpty() }?.let { mapOf("text" to it.take(MAX_REASON), "at" to ServerValue.TIMESTAMP) }
        session(code).child("status").child(uid).setValue(value, DatabaseReference.CompletionListener { error, _ ->
            if (error != null) Log.w(TAG, "Couldn't write status: ${error.code} ${error.message}")
            onDone(error == null)
        })
    }

    /** Sends an SOS from [point], or takes it back when [point] is null. */
    fun writeSos(code: String, uid: String, point: Point?, onDone: (Boolean) -> Unit = {}) {
        val value = point?.let { mapOf("lat" to it.lat, "lng" to it.lng, "at" to ServerValue.TIMESTAMP) }
        session(code).child("sos").child(uid).setValue(value, DatabaseReference.CompletionListener { error, _ ->
            if (error != null) Log.w(TAG, "Couldn't write SOS: ${error.code} ${error.message}")
            onDone(error == null)
        })
    }

    /** Shares meetup spots with the group, replacing any found before. */
    fun writeMeetup(code: String, uid: String, kind: SpotKind, spots: List<Spot>, onDone: (Boolean) -> Unit = {}) {
        val value = mapOf(
            "by" to uid,
            "at" to ServerValue.TIMESTAMP,
            "kind" to kind.key,
            "spots" to spots.take(MAX_SPOTS).mapIndexed { i, spot ->
                i.toString() to buildMap<String, Any> {
                    put("name", spot.name.take(MAX_PLACE_NAME))
                    spot.address?.let { put("address", it.take(MAX_ADDRESS)) }
                    put("lat", spot.point.lat)
                    put("lng", spot.point.lng)
                    spot.rating?.let { put("rating", it.coerceIn(0.0, 5.0)) }
                    spot.ratings?.let { put("ratings", it.coerceAtLeast(0)) }
                }
            }.toMap(),
        )
        session(code).child("meetup").setValue(value, DatabaseReference.CompletionListener { error, _ ->
            if (error != null) Log.w(TAG, "Couldn't write meetup: ${error.code} ${error.message}")
            onDone(error == null)
        })
    }

    /** Votes for spot [spot] of the meetup posted at [forAt], or takes the vote back when [spot] is null. */
    fun writeVote(code: String, uid: String, spot: Int?, forAt: Long) {
        val value = spot?.let { mapOf("spot" to it, "for" to forAt) }
        session(code).child("votes").child(uid).setValue(value).addOnFailureListener { Log.w(TAG, "Couldn't vote", it) }
    }

    fun clearStop(code: String, uid: String) {
        session(code).child("stops").child(uid).removeValue().addOnFailureListener { Log.w(TAG, "Couldn't clear stop", it) }
    }

    /** Sets how far anyone may drift from the leader, or no limit. Only the owner may. */
    fun writeMaxGap(code: String, meters: Int?, onDone: (Boolean) -> Unit = {}) {
        session(code).child("settings").child("maxGapM").setValue(meters, DatabaseReference.CompletionListener { error, _ ->
            if (error != null) Log.w(TAG, "Couldn't write the gap: ${error.code} ${error.message}")
            onDone(error == null)
        })
    }

    /** Removes this person's location, plan and stop. The owner removes the whole session. */
    fun leave(code: String, uid: String, isOwner: Boolean) {
        val done = if (isOwner) {
            session(code).removeValue()
        } else {
            val mine = listOf("members", "plans", "stops", "arrivals", "status", "sos", "votes")
            session(code).updateChildren(mine.associate<String, String, Any?> { "$it/$uid" to null })
        }
        done.addOnFailureListener { Log.w(TAG, "Couldn't leave session", it) }
    }

    /** Reads a session once. [onResult] gets null when it doesn't exist, has ended or can't be read. */
    fun fetch(code: String, onResult: (LiveSession?) -> Unit) {
        signIn { uid ->
            if (uid == null) {
                onResult(null)
                return@signIn
            }
            session(code).get()
                .addOnSuccessListener { onResult(parse(code, it)) }
                .addOnFailureListener {
                    Log.w(TAG, "Couldn't read session", it)
                    onResult(null)
                }
        }
    }

    /** Watches a session. [onChange] gets null when it doesn't exist (any more). */
    fun watch(code: String, onChange: (LiveSession?) -> Unit, onDenied: () -> Unit): () -> Unit {
        val ref = session(code)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) = onChange(parse(code, snapshot))

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "Watch cancelled: ${error.message}")
                onDenied()
            }
        }
        ref.addValueEventListener(listener)
        return { ref.removeEventListener(listener) }
    }

    private fun parse(code: String, snapshot: DataSnapshot): LiveSession? {
        val meta = snapshot.child("meta")
        val owner = meta.child("owner").getValue(String::class.java) ?: return null
        val mode = LiveMode.of(meta.child("mode").getValue(String::class.java)) ?: return null
        val expiresAt = meta.child("expiresAt").getValue(Long::class.java) ?: return null
        val members = snapshot.child("members").children.mapNotNull { m ->
            val lat = m.child("lat").getValue(Double::class.java) ?: return@mapNotNull null
            val lng = m.child("lng").getValue(Double::class.java) ?: return@mapNotNull null
            Member(
                uid = m.key ?: return@mapNotNull null,
                name = m.child("name").getValue(String::class.java).orEmpty(),
                point = Point(lat, lng),
                updatedAt = m.child("updatedAt").getValue(Long::class.java) ?: 0L,
                battery = m.child("battery").getValue(Long::class.java)?.toInt(),
                charging = m.child("charging").getValue(Boolean::class.java) ?: false,
            )
        }
        val plans = snapshot.child("plans").children.mapNotNull { p ->
            val uid = p.key ?: return@mapNotNull null
            val lat = p.child("placeLat").getValue(Double::class.java)
            val lng = p.child("placeLng").getValue(Double::class.java)
            uid to Plan(
                goal = LiveGoal.of(p.child("goal").getValue(String::class.java)),
                target = p.child("target").getValue(String::class.java),
                placeName = p.child("placeName").getValue(String::class.java),
                place = if (lat != null && lng != null) Point(lat, lng) else null,
                route = p.child("route").getValue(String::class.java),
                etaAt = p.child("etaAt").getValue(Long::class.java),
                remainingM = p.child("remainingM").getValue(Long::class.java)?.toInt(),
            )
        }.toMap()
        val stops = snapshot.child("stops").children.mapNotNull { st ->
            val uid = st.key ?: return@mapNotNull null
            val lat = st.child("lat").getValue(Double::class.java) ?: return@mapNotNull null
            val lng = st.child("lng").getValue(Double::class.java) ?: return@mapNotNull null
            uid to Stop(
                uid = uid,
                point = Point(lat, lng),
                placeName = st.child("placeName").getValue(String::class.java),
                reason = st.child("reason").getValue(String::class.java),
                updatedAt = st.child("updatedAt").getValue(Long::class.java) ?: 0L,
                final = st.child("final").getValue(Boolean::class.java) ?: false,
            )
        }.toMap()
        val arrivals = snapshot.child("arrivals").children.mapNotNull { a ->
            val stopAt = a.child("stopAt").getValue(Long::class.java) ?: return@mapNotNull null
            val at = a.child("at").getValue(Long::class.java) ?: return@mapNotNull null
            (a.key ?: return@mapNotNull null) to Arrival(stopAt, at)
        }.toMap()
        val statuses = snapshot.child("status").children.mapNotNull { st ->
            val text = st.child("text").getValue(String::class.java)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            (st.key ?: return@mapNotNull null) to Status(text, st.child("at").getValue(Long::class.java) ?: 0L)
        }.toMap()
        val sos = snapshot.child("sos").children.mapNotNull { st ->
            val lat = st.child("lat").getValue(Double::class.java) ?: return@mapNotNull null
            val lng = st.child("lng").getValue(Double::class.java) ?: return@mapNotNull null
            (st.key ?: return@mapNotNull null) to Sos(Point(lat, lng), st.child("at").getValue(Long::class.java) ?: 0L)
        }.toMap()
        val meetupNode = snapshot.child("meetup")
        val meetup = meetupNode.child("by").getValue(String::class.java)?.let { by ->
            val spots = (0 until MAX_SPOTS).mapNotNull { i ->
                val sp = meetupNode.child("spots").child(i.toString())
                val lat = sp.child("lat").getValue(Double::class.java) ?: return@mapNotNull null
                val lng = sp.child("lng").getValue(Double::class.java) ?: return@mapNotNull null
                Spot(
                    name = sp.child("name").getValue(String::class.java).orEmpty(),
                    address = sp.child("address").getValue(String::class.java),
                    point = Point(lat, lng),
                    rating = sp.child("rating").getValue(Double::class.java),
                    ratings = sp.child("ratings").getValue(Long::class.java)?.toInt(),
                )
            }
            MeetupPost(
                by = by,
                at = meetupNode.child("at").getValue(Long::class.java) ?: 0L,
                kind = SpotKind.of(meetupNode.child("kind").getValue(String::class.java)),
                spots = spots,
            )
        }
        val votes = snapshot.child("votes").children.mapNotNull { v ->
            val spot = v.child("spot").getValue(Long::class.java)?.toInt() ?: return@mapNotNull null
            val forAt = v.child("for").getValue(Long::class.java) ?: return@mapNotNull null
            (v.key ?: return@mapNotNull null) to Vote(spot, forAt)
        }.toMap()
        val maxGapM = snapshot.child("settings/maxGapM").getValue(Long::class.java)?.toInt()
        return LiveSession(code, owner, mode, expiresAt, members, plans, stops, maxGapM, arrivals, statuses, sos, meetup, votes)
    }
}
