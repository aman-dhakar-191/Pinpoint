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

data class Member(val uid: String, val name: String, val point: Point, val updatedAt: Long)

/** What someone in a session is navigating to: their friend, the point halfway, or a place. */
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
 * Where someone is heading, shown to their friend. [route] is an encoded polyline ([RouteLine]).
 * An empty plan (no goal) means they aren't navigating.
 */
data class Plan(
    val goal: LiveGoal? = null,
    val placeName: String? = null,
    val place: Point? = null,
    val route: String? = null,
)

data class LiveSession(
    val code: String,
    val owner: String,
    val mode: LiveMode,
    val expiresAt: Long,
    val members: List<Member>,
    val plans: Map<String, Plan> = emptyMap(),
)

/**
 * Live locations in Firebase Realtime Database, signed in anonymously.
 *
 * Layout (rules in firebase/database.rules.json):
 * sessions/{code}/meta = {owner, mode, expiresAt}
 * sessions/{code}/members/{uid} = {name, lat, lng, updatedAt}
 * sessions/{code}/plans/{uid} = {goal?, placeName?, placeLat?, placeLng?, route?, updatedAt}
 *
 * The code is the only way into a session: nobody can list sessions, and a member can only write
 * their own entries, only until the session expires.
 */
object LiveCloud {
    private const val TAG = "PinpointLive"
    private const val MAX_PLACE_NAME = 80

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

    fun writeLocation(code: String, uid: String, name: String, point: Point, onFailure: () -> Unit = {}) {
        val value = mapOf(
            "name" to name,
            "lat" to point.lat,
            "lng" to point.lng,
            "updatedAt" to ServerValue.TIMESTAMP,
        )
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
            plan.placeName?.let { put("placeName", it.take(MAX_PLACE_NAME)) }
            plan.place?.let {
                put("placeLat", it.lat)
                put("placeLng", it.lng)
            }
            plan.route?.takeIf { it.length <= RouteLine.MAX_LENGTH }?.let { put("route", it) }
            put("updatedAt", ServerValue.TIMESTAMP)
        }
        session(code).child("plans").child(uid).setValue(value, DatabaseReference.CompletionListener { error, _ ->
            if (error != null) Log.w(TAG, "Couldn't write plan: ${error.code} ${error.message}")
            onDone(error == null)
        })
    }

    /** Removes this person's location and plan. The owner removes the whole session. */
    fun leave(code: String, uid: String, isOwner: Boolean) {
        val done = if (isOwner) {
            session(code).removeValue()
        } else {
            session(code).updateChildren(mapOf<String, Any?>("members/$uid" to null, "plans/$uid" to null))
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
            )
        }
        val plans = snapshot.child("plans").children.mapNotNull { p ->
            val uid = p.key ?: return@mapNotNull null
            val lat = p.child("placeLat").getValue(Double::class.java)
            val lng = p.child("placeLng").getValue(Double::class.java)
            uid to Plan(
                goal = LiveGoal.of(p.child("goal").getValue(String::class.java)),
                placeName = p.child("placeName").getValue(String::class.java),
                place = if (lat != null && lng != null) Point(lat, lng) else null,
                route = p.child("route").getValue(String::class.java),
            )
        }.toMap()
        return LiveSession(code, owner, mode, expiresAt, members, plans)
    }
}
