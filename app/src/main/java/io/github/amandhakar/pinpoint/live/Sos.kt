package io.github.amandhakar.pinpoint.live

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** Someone you text when your SOS can't reach the group over the internet. Kept on this phone only. */
data class SosContact(val name: String, val number: String)

/** How many of the others in the group have Pinpoint confirm it got your SOS. */
data class SosReach(val seen: Int, val of: Int)

/**
 * The experimental SOS: who has it switched on, who got it, and the text sent when there's no
 * internet. Everything here is plain logic, so it's unit tested.
 */
object SosLogic {
    /** The most people an SOS texts. */
    const val MAX_CONTACTS = 5

    /**
     * Whether this phone shows the SOS button: your own switch is on, and it hasn't been turned off
     * for everyone ([remote] false). A missing remote flag (null) leaves it to your switch.
     */
    fun enabled(local: Boolean, remote: Boolean?): Boolean = local && remote != false

    /** How many of the others in the group confirmed [sender]'s SOS, or null when they have none out. */
    fun reach(session: LiveSession, sender: String): SosReach? {
        val sos = session.sos[sender] ?: return null
        val others = session.members.map { it.uid }.filter { it != sender }
        val seen = session.sosSeen[sender].orEmpty()
        return SosReach(seen = others.count { seen[it] == sos.at }, of = others.size)
    }

    /** A link that opens [point] in any maps app or browser. */
    fun mapsLink(point: Point): String =
        String.format(Locale.US, "https://maps.google.com/?q=%.6f,%.6f", point.lat, point.lng)

    /** Keeps the digits of a phone number, and a leading +. Null when nothing usable is left. */
    fun cleanNumber(raw: String): String? {
        val trimmed = raw.trim()
        val digits = trimmed.filter { it.isDigit() }
        if (digits.length < 3) return null
        return if (trimmed.startsWith("+")) "+$digits" else digits
    }

    /** Adds [contact] unless its number is already there, keeping at most [MAX_CONTACTS]. */
    fun add(contacts: List<SosContact>, contact: SosContact): List<SosContact> =
        if (contacts.any { it.number == contact.number }) contacts else (contacts + contact).take(MAX_CONTACTS)

    fun encode(contacts: List<SosContact>): String =
        JSONArray().apply {
            contacts.forEach { put(JSONObject().put("name", it.name).put("number", it.number)) }
        }.toString()

    fun decode(json: String?): List<SosContact> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(json)
            (0 until array.length()).mapNotNull { i ->
                val o = array.optJSONObject(i) ?: return@mapNotNull null
                val number = cleanNumber(o.optString("number")) ?: return@mapNotNull null
                SosContact(o.optString("name").ifBlank { number }, number)
            }.take(MAX_CONTACTS)
        } catch (e: org.json.JSONException) {
            emptyList()
        }
    }
}

/**
 * Remembers which SOS acknowledgements this phone has already written, so each SOS is
 * acknowledged once even though the session is seen many times.
 */
class SosAcks(private val me: String) {
    private val written = mutableMapOf<String, Long>()

    /**
     * The SOSes, as sender to its time, that this phone should now confirm it got: someone else's,
     * recent, not yet confirmed in the session and not already written.
     */
    fun due(session: LiveSession, now: Long): List<Pair<String, Long>> {
        if (session.members.none { it.uid == me }) return emptyList()
        return session.sos.mapNotNull { (sender, sos) ->
            when {
                sender == me -> null
                now - sos.at > GroupWatch.SOS_FRESH_MS -> null
                session.sosSeen[sender]?.get(me) == sos.at -> null
                written[sender] == sos.at -> null
                else -> {
                    written[sender] = sos.at
                    sender to sos.at
                }
            }
        }
    }
}
