package io.github.amandhakar.pinpoint.live

import java.security.SecureRandom

/**
 * The code a person shares so a friend can see their live location. It's the only key to the
 * session, so it's random and long enough not to guess (10 characters, 50 bits).
 */
object ShareCode {
    /** No 0/O, 1/I/L, so a code read out loud or typed by hand comes through. */
    private const val ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ"
    const val LENGTH = 10
    private val random = SecureRandom()

    fun generate(): String = buildString {
        repeat(LENGTH) { append(ALPHABET[random.nextInt(ALPHABET.length)]) }
    }

    /** Cleans up what someone typed or pasted: case, spaces, dashes, a whole share link. */
    fun normalize(input: String): String? {
        val cleaned = input.uppercase().filter { it.isLetterOrDigit() }
        // Only the code part of a pasted share link: pinpoint://join/CODE or .../Pinpoint/join/#CODE.
        val code = cleaned.substringAfter("PINPOINTJOIN")
        if (code.length != LENGTH) return null
        return code.takeIf { c -> c.all { it in ALPHABET } }
    }

    /** The tappable link a friend gets, also what the QR code holds. The code stays in the fragment,
     *  so it never reaches the web server. The page opens Pinpoint with it. */
    fun link(code: String): String = "https://aman-dhakar-191.github.io/Pinpoint/join/#$code"

    /** ABCDE-FGHJK, easier to read. */
    fun pretty(code: String): String = if (code.length == LENGTH) code.take(5) + "-" + code.drop(5) else code
}
