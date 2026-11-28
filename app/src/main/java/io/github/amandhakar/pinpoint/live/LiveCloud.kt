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

enum class LiveMode(val key: String) {
    /** One person shares; the other navigates to them. */
    FOLLOW("follow"),

    /** Both share; each navigates to the point halfway between them. */
    MEET("meet"),
    ;

    companion object {
        fun of(key: String?): LiveMode? = entries.firstOrNull { it.key == key }
    }
}

data class Member(val uid: String, val name: String, val point: Point, val updatedAt: Long)

data class LiveSession(
    val code: String,
    val owner: String,
    val mode: LiveMode,
    val expiresAt: Long,
    val members: List<Member>,
)

/**
 * Live locations in Firebase Realtime Database, signed in anonymously.
 *
 * Layout (rules in firebase/database.rules.json):
 * sessions/{code}/meta = {owner, mode, expiresAt}
 * sessions/{code}/members/{uid} = {name, lat, lng, updatedAt}
 *
 * The code is the only way into a session: nobody can list sessions, and a member can only write
 * their own entry, only until the session expires.
 */
object LiveCloud {
    private const val TAG = "PinpointLive"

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

    /** Removes this person's location. The owner removes the whole session. */
    fun leave(code: String, uid: String, isOwner: Boolean) {
        val ref = if (isOwner) session(code) else session(code).child("members").child(uid)
        ref.removeValue().addOnFailureListener { Log.w(TAG, "Couldn't leave session", it) }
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
        return LiveSession(code, owner, mode, expiresAt, members)
    }
}
