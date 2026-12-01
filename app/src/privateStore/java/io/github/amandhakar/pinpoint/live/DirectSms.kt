package io.github.amandhakar.pinpoint.live

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import android.util.Log
import androidx.core.content.ContextCompat

/**
 * Texts an SOS by itself, in the private store build. It needs the SEND_SMS permission, which
 * Google Play restricts, so the play build has a stand-in that never texts (see src/play).
 */
object DirectSms {
    private const val TAG = "PinpointSos"

    /** Whether this build can text by itself. */
    const val AVAILABLE = true

    /**
     * Texts [text] to each of [numbers], as normal SMS from this phone. Returns how many were
     * handed to the phone to send; it doesn't know whether they arrived.
     */
    @SuppressLint("MissingPermission") // Checked just below.
    fun send(context: Context, numbers: List<String>, text: String): Int {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) return 0
        val manager = smsManager(context) ?: return 0
        val parts = manager.divideMessage(text)
        return numbers.count { number ->
            try {
                manager.sendMultipartTextMessage(number, null, parts, null, null)
                true
            } catch (e: RuntimeException) {
                Log.w(TAG, "Couldn't text an SOS contact", e)
                false
            }
        }
    }

    private fun smsManager(context: Context): SmsManager? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java)
        } else {
            @Suppress("DEPRECATION")
            SmsManager.getDefault()
        }
}
