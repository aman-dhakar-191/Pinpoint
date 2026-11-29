package io.github.amandhakar.pinpoint.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.gms.maps.model.LatLng
import io.github.amandhakar.pinpoint.live.LiveGoal
import io.github.amandhakar.pinpoint.live.Point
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
    val isOwner: Boolean,
    val sharing: Boolean,
    val expiresAt: Long,
    val friendName: String? = null,
    val friendUpdatedAt: Long? = null,
    /** What your friend is navigating to, if anything. */
    val friendGoal: LiveGoal? = null,
    /** The place your friend is heading to, when [friendGoal] is a place. */
    val friendPlaceName: String? = null,
    val friendPlace: Point? = null,
) {
    /** Whether your friend has joined and their location is in. */
    val friendHere: Boolean get() = friendUpdatedAt != null
}

/** Which live-location dialog is open. */
sealed interface LiveDialog {
    /** Start sharing with a friend. */
    data object Start : LiveDialog

    /** Join a friend with the code they sent. */
    data class Join(val prefill: String) : LiveDialog

    /** Your code as a QR code, for a friend who is with you. */
    data object Qr : LiveDialog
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
    /** Following your friend or meeting halfway, rather than navigating to a pin. */
    var liveGoal by mutableStateOf<LiveGoal?>(null)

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
