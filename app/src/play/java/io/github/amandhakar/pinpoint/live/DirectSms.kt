package io.github.amandhakar.pinpoint.live

import android.content.Context

/**
 * The play build never texts by itself: Google Play restricts the SEND_SMS permission, so this
 * build doesn't declare it, and an SOS opens the messaging app with the text filled in instead.
 * The private store build texts directly (see src/privateStore).
 */
object DirectSms {
    /** Whether this build can text by itself. */
    const val AVAILABLE = false

    @Suppress("UNUSED_PARAMETER")
    fun send(context: Context, numbers: List<String>, text: String): Int = 0
}
