package io.github.amandhakar.pinpoint.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.gms.maps.model.LatLng
import io.github.amandhakar.pinpoint.live.LiveMode
import io.github.amandhakar.pinpoint.location.LocationAccess
import io.github.amandhakar.pinpoint.places.Place
import io.github.amandhakar.pinpoint.places.SavedKind
import io.github.amandhakar.pinpoint.places.SavedPlace
import io.github.amandhakar.pinpoint.nav.TravelMode

enum class NavPhase {
    /** Browsing the map. */
    IDLE,

    /** Waiting for a route to the pin. */
    ROUTING,

    /** Turn-by-turn guidance is on. */
    GUIDING,
}

/** The live location you're part of, as the screen shows it. */
data class LiveUi(
    val code: String,
    val mode: LiveMode,
    val isOwner: Boolean,
    val sharing: Boolean,
    val expiresAt: Long,
    val friendName: String? = null,
    val friendUpdatedAt: Long? = null,
) {
    /** Whether there's someone to navigate to: your friend, or the point between you. */
    val canNavigate: Boolean
        get() = friendUpdatedAt != null && (mode == LiveMode.MEET || !isOwner)
}

/** Which live-location dialog is open. */
sealed interface LiveDialog {
    data object Menu : LiveDialog
    data class Share(val mode: LiveMode) : LiveDialog
    data class Join(val prefill: String) : LiveDialog
    data class ConsentMeet(val code: String, val friendName: String, val expiresAt: Long) : LiveDialog
}

/** What the map screen shows. MainActivity owns it and changes it; the screen only reads it. */
class PinpointState {
    var access by mutableStateOf(LocationAccess.NONE)
    var locationOn by mutableStateOf(true)
    /** Android won't show the permission dialog again, so the button opens Settings. */
    var mustUseSettings by mutableStateOf(false)
    var locationCardHidden by mutableStateOf(false)

    var pin by mutableStateOf<LatLng?>(null)
    /** The pin's place name, when known (a search result, a tapped place, or looked up). */
    var pinName by mutableStateOf<String?>(null)
    var pinAddress by mutableStateOf<String?>(null)
    /** Straight-line distance from you to the pin, in metres, when your location is known. */
    var pinDistance by mutableStateOf<Double?>(null)
    var droppedAPin by mutableStateOf(false)
    var phase by mutableStateOf(NavPhase.IDLE)

    // Search
    var searching by mutableStateOf(false)
    var searchQuery by mutableStateOf("")
    var searchResults by mutableStateOf<List<Place>>(emptyList())
    var searchBusy by mutableStateOf(false)
    var searchProblem by mutableStateOf<Int?>(null)
    var recentPlaces by mutableStateOf<List<Place>>(emptyList())
    var savedPlaces by mutableStateOf<List<SavedPlace>>(emptyList())
    /** Set while searching for a place to save as Home or Work. */
    var choosingFor by mutableStateOf<SavedKind?>(null)
    var travelMode by mutableStateOf(TravelMode.CAR)

    // Live locations
    var liveAvailable by mutableStateOf(false)
    var live by mutableStateOf<LiveUi?>(null)
    var liveDialog by mutableStateOf<LiveDialog?>(null)
    var liveBusy by mutableStateOf(false)
    var liveProblem by mutableStateOf<Int?>(null)
    var savedName by mutableStateOf("")
    /** Navigating to a friend or the meeting point, not a pin. */
    var liveNavigation by mutableStateOf(false)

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
