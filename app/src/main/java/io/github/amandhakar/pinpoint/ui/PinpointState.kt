package io.github.amandhakar.pinpoint.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.gms.maps.model.LatLng
import io.github.amandhakar.pinpoint.location.LocationAccess

enum class NavPhase {
    /** Browsing the map. */
    IDLE,

    /** Waiting for a route to the pin. */
    ROUTING,

    /** Turn-by-turn guidance is on. */
    GUIDING,
}

/** What the map screen shows. MainActivity owns it and changes it; the screen only reads it. */
class PinpointState {
    var access by mutableStateOf(LocationAccess.NONE)
    var locationOn by mutableStateOf(true)
    /** Android won't show the permission dialog again, so the button opens Settings. */
    var mustUseSettings by mutableStateOf(false)
    var locationCardHidden by mutableStateOf(false)

    var pin by mutableStateOf<LatLng?>(null)
    var droppedAPin by mutableStateOf(false)
    var phase by mutableStateOf(NavPhase.IDLE)

    /** The latest snackbar message. A new one replaces it. */
    var message by mutableStateOf<Message?>(null)
        private set
    private var messageCount = 0

    fun say(@StringRes text: Int) {
        messageCount += 1
        message = Message(text, messageCount)
    }
}

/** [id] makes each message new, so the same text can show twice in a row. */
data class Message(@StringRes val text: Int, val id: Int)
