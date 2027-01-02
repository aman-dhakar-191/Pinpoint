package io.github.amandhakar.pinpoint.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.gms.maps.model.LatLng
import io.github.amandhakar.pinpoint.live.LiveGoal
import io.github.amandhakar.pinpoint.live.Point
import io.github.amandhakar.pinpoint.live.SosLogic
import io.github.amandhakar.pinpoint.live.SosContact
import io.github.amandhakar.pinpoint.live.SosReach
import io.github.amandhakar.pinpoint.location.LocationAccess
import io.github.amandhakar.pinpoint.places.DriverLang
import io.github.amandhakar.pinpoint.places.Place
import io.github.amandhakar.pinpoint.places.PlaceDetails
import io.github.amandhakar.pinpoint.places.SavedKind
import io.github.amandhakar.pinpoint.places.SavedPlace
import io.github.amandhakar.pinpoint.places.StopKind
import io.github.amandhakar.pinpoint.places.StopOption
import io.github.amandhakar.pinpoint.places.StopPlan
import io.github.amandhakar.pinpoint.nav.TravelMode
import io.github.amandhakar.pinpoint.nav.TurnKind

enum class NavPhase {
    /** Browsing the map. */
    IDLE,

    /** Waiting for a route to the pin. */
    ROUTING,

    /** Turn-by-turn guidance is on. */
    GUIDING,
}

/** The next turn as the picture-in-picture window shows it. */
data class NavTurnUi(
    val kind: TurnKind,
    /** Metres to the turn. */
    val meters: Int,
    /** Google's words for it, such as "Turn left onto Road No. 2". */
    val instruction: String,
    val secondsLeft: Int?,
    val metersLeft: Int?,
    val rerouting: Boolean = false,
    /** Metres to the next stop or, past the last one, to the destination. */
    val nextStopMeters: Int? = null,
)

/** The live location you're part of, as the screen shows it. */
data class LiveUi(
    val code: String,
    val isOwner: Boolean,
    val sharing: Boolean,
    val expiresAt: Long,
    /** Everyone else in the group whose location is in, by name. */
    val friends: List<Friend> = emptyList(),
    /** Whether the group's details have arrived yet, so [friends] can be trusted. */
    val loaded: Boolean = false,
    /** Whom you are following, by user id. */
    val following: String? = null,
    /** When you expect to arrive, while you navigate to a friend or the middle. */
    val myEtaAt: Long? = null,
    /** The leader (who started the group), by name, or null when that's you. */
    val leaderName: String? = null,
    /** How far anyone may drift from the leader before both are told, or null for no limit. */
    val maxGapM: Int? = null,
    /** Stops people put up, the leader's first, then yours, then the rest. */
    val stops: List<StopUi> = emptyList(),
    /** Your own quick status, while it shows. */
    val myStatus: String? = null,
    /** Whether you have an SOS out. */
    val mySos: Boolean = false,
    /** How many of the others' phones confirmed getting your SOS, while you have one out. */
    val mySosReach: SosReach? = null,
    /**
     * On a ride with somewhere to be (anyone heading to a place, or the leader's stop up), Meet
     * halfway gives way to Regroup. Null when nobody has a destination.
     */
    val regroup: Regroup? = null,
) {
    val myStop: StopUi? get() = stops.firstOrNull { it.mine }

    /** Whether anyone else has joined and their location is in. */
    val friendHere: Boolean get() = friends.isNotEmpty()
}

/** What Regroup does for you. */
enum class Regroup {
    /** Head to the leader's stop. */
    TO_STOP,

    /** You lead and have no stop up: put one up where you are. */
    PUT_UP_STOP,

    /** No stop yet: ask the leader for one. */
    ASK_LEADER,

    /** You lead and your stop is up: the group is coming to you. */
    AT_YOUR_STOP,
}

/** Someone else in the group, as the card shows them. */
data class Friend(
    val uid: String,
    val name: String,
    val updatedAt: Long,
    /** What they are navigating to, if anything. */
    val goal: LiveGoal? = null,
    /** Whether they are following you. */
    val followsYou: Boolean = false,
    /** Whom else in the group they are following, by name. */
    val followingName: String? = null,
    /** The place they are heading to, when [goal] is a place. */
    val placeName: String? = null,
    val place: Point? = null,
    /** Straight-line distance from you, when your location is in. */
    val distanceM: Double? = null,
    /** When they expect to arrive where they're heading, from their navigation. */
    val etaAt: Long? = null,
    /** Whether they started the group. */
    val isLeader: Boolean = false,
    /** Whether they've reached the leader's stop. */
    val atStop: Boolean = false,
    /**
     * Whether they're further from the leader than the group's gap. On the leader's own row, it's
     * whether you are.
     */
    val pastGap: Boolean = false,
    /** Their quick status, while it shows. */
    val status: String? = null,
    /** Their battery percentage, when their Pinpoint sends it. */
    val battery: Int? = null,
    val charging: Boolean = false,
    /** When they sent an SOS, if they have one out, and where from. */
    val sosAt: Long? = null,
    val sosPoint: Point? = null,
    /** Their colour on the map: their marker, route and destination. An index into the map's palette. */
    val color: Int = 0,
)

/** A stop someone put up for the group. */
data class StopUi(
    val uid: String,
    /** Who put it up. */
    val name: String,
    val byLeader: Boolean,
    val mine: Boolean,
    val placeName: String?,
    val reason: String?,
    val point: Point,
    /** For the leader's stop: how many are there, out of everyone, and who is still coming. */
    val reached: Int = 0,
    val total: Int = 0,
    val coming: List<String> = emptyList(),
    /** For the leader's stop: who got there, in order, and when. */
    val arrived: List<Pair<String, Long>> = emptyList(),
    /** The leader's last stop: the group ends once everyone is in. */
    val final: Boolean = false,
)

/** A meetup spot as the planner shows it. */
data class SpotUi(
    val index: Int,
    val name: String,
    val address: String?,
    val point: Point,
    val rating: Double?,
    val ratings: Int?,
    /** Each person's straight-line distance to it, you first. */
    val distances: List<Pair<String, Double>>,
    val placeId: String? = null,
)

/** Someone in the meetup planner, and where they're coming from. Nobody shares anything. */
data class MeetupPerson(val id: Long, val name: String, val placeName: String?, val point: Point)

/** Choosing where a friend is coming from: by search, or by long-pressing the map. */
data class MeetupPick(val name: String, val onMap: Boolean)

/**
 * One person's way to the meetup spot on the card. [color] is an index into FriendColors, or
 * null for you. [seconds] and [meters] are null when there's no route for them.
 */
data class MeetupRoute(val name: String, val color: Int?, val seconds: Long?, val meters: Int?)

/** Which live-location dialog is open. */
sealed interface LiveDialog {
    /** Start sharing with a friend. */
    data object Start : LiveDialog

    /** Join a friend with the code they sent. */
    data class Join(val prefill: String) : LiveDialog

    /** Your code as a QR code, for a friend who is with you. */
    data object Qr : LiveDialog

    /** Put up a stop for the group: where you are, or at the pin. */
    data object AddStop : LiveDialog

    /** The leader picks how far anyone may drift. */
    data object Gap : LiveDialog

    /** The leader confirms ending the group for everyone. */
    data object EndGroup : LiveDialog

    /** Send a quick status such as "5 min away". */
    data object Status : LiveDialog

    /** The experimental SOS: its switch, whom to text without internet, and battery tips. */
    data object Sos : LiveDialog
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
    /** Google's id for the pinned place, when it's a known place rather than a spot on the map. */
    var pinPlaceId by mutableStateOf<String?>(null)
    /** Photos, rating, hours and more for the pinned place, once Google answers. */
    var pinDetails by mutableStateOf<PlaceDetails?>(null)
    var pinDetailsBusy by mutableStateOf(false)
    /** Why there are no details to show (today's limit, or no answer), or null. */
    var pinDetailsProblem by mutableStateOf<Int?>(null)
    var droppedAPin by mutableStateOf(false)
    /** "Long-press the map" shows until you've dropped your first pin ever. */
    var showHint by mutableStateOf(false)
    /** Navigation just got you to the pin: its card says so. */
    var arrived by mutableStateOf(false)
    /** Android is holding back Pinpoint's notifications, so a friend's SOS can't reach you. */
    var notificationsOff by mutableStateOf(false)
    var phase by mutableStateOf(NavPhase.IDLE)
    /** No spoken turns while navigating (the mute button). Kept between trips. */
    var navMuted by mutableStateOf(false)
    /** End was pressed: navigation stops in a few seconds unless Undo is pressed. */
    var endingNav by mutableStateOf(false)
    /** The full group card is open over the map, from its one-line bar. */
    var groupOpen by mutableStateOf(false)
    /** Shrunk to the picture-in-picture window while navigating. */
    var inPip by mutableStateOf(false)
    /** The next turn while navigating, for the picture-in-picture window. */
    var navTurn by mutableStateOf<NavTurnUi?>(null)
    /** Whether the last navigation ended by arriving, for the picture-in-picture window. */
    var navArrived by mutableStateOf(false)

    // Route preview on the pin card
    /** Where the preview starts, or null for My location. */
    var routeFrom by mutableStateOf<RouteStart?>(null)
    /** The pin card's list of starts is open. */
    var fromPicking by mutableStateOf(false)
    /** The search screen is open to pick a start, not a destination. */
    var searchingFrom by mutableStateOf(false)
    var preview by mutableStateOf<RoutePreview?>(null)
    var previewBusy by mutableStateOf(false)
    var previewProblem by mutableStateOf<Int?>(null)

    // Stops along the previewed route
    /** There's a route to search along, so "Add a stop" shows. */
    var stopsOffered by mutableStateOf(false)
    var addedStops by mutableStateOf<List<StopOption>>(emptyList())
    var stopCard by mutableStateOf<StopCard?>(null)
    var stopCardBusy by mutableStateOf(false)
    /** "No" was pressed, so nothing more is suggested for this place. */
    var stopDismissed by mutableStateOf(false)
    var stopSheet by mutableStateOf<StopSheetUi?>(null)
    /** When the preview was made, for the time you'd reach a stop. */
    var stopDepartMs by mutableStateOf(0L)
    /** Stops still ahead while navigating. */
    var navStops by mutableStateOf(0)
    /** "+ Stop" shows while navigating to a fixed place, not while following friends. */
    var canAddStop by mutableStateOf(false)
    /** The "+ Stop" sheet, while it's open. */
    var navStop by mutableStateOf<NavStopUi?>(null)
    var stopPreview by mutableStateOf<StopPreviewUi?>(null)
    /** The destination's name while navigating. */
    var navDestination by mutableStateOf<String?>(null)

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

    // Experimental SOS
    /** Your own switch for the SOS button. Off until you turn it on. */
    var sosOn by mutableStateOf(false)
    /** flags/sos in the database: false turns SOS off for everyone; null leaves it to [sosOn]. */
    var sosRemote by mutableStateOf<Boolean?>(null)
    /** Whom an SOS texts when it can't get through online. */
    var sosContacts by mutableStateOf<List<SosContact>>(emptyList())
    /** This build texts by itself (the private store build); otherwise it opens the messaging app. */
    var sosDirectSms by mutableStateOf(false)
    var sosSmsAllowed by mutableStateOf(false)
    /** Whether Android's battery optimisation leaves Pinpoint alone. */
    var sosBatteryFree by mutableStateOf(true)
    /** Your SOS is written on this phone but the database hasn't confirmed it yet. */
    var sosSending by mutableStateOf(false)
    /** How many people your current SOS was texted to, or null for none. */
    var sosTexted by mutableStateOf<Int?>(null)
    /** The database refuses SOS confirmations: its rules are older than this version. */
    var sosRulesOld by mutableStateOf(false)
    /** Whether this phone reaches the database right now, or null before it's known. */
    var online by mutableStateOf<Boolean?>(null)

    val sosEnabled: Boolean get() = SosLogic.enabled(sosOn, sosRemote)

    // Meetup planner
    var meetupOpen by mutableStateOf(false)
    var meetupPeople by mutableStateOf<List<MeetupPerson>>(emptyList())
    var meetupIncludeMe by mutableStateOf(true)
    var meetupAdding by mutableStateOf(false)
    var meetupPick by mutableStateOf<MeetupPick?>(null)
    var meetupSpots by mutableStateOf<List<SpotUi>>(emptyList())
    var meetupBusy by mutableStateOf(false)
    var meetupProblem by mutableStateOf<Int?>(null)
    /** The spot whose routes the pin card shows, or null. */
    var meetupRouteSpot by mutableStateOf<Point?>(null)
    var meetupRoutes by mutableStateOf<List<MeetupRoute>>(emptyList())
    var meetupRoutesBusy by mutableStateOf(false)
    var meetupRoutesProblem by mutableStateOf<Int?>(null)
    /** Meetup settings: each paid Google request can be turned off. */
    var meetupSpotsOn by mutableStateOf(true)
    var meetupRoutesOn by mutableStateOf(true)
    var meetupExactTwoWheeler by mutableStateOf(false)
    var meetupSpotsUsedToday by mutableStateOf(0)
    var meetupRoutesUsedToday by mutableStateOf(0)
    var savedName by mutableStateOf("")
    /** Following your friend or meeting halfway, rather than navigating to a pin. */
    var liveGoal by mutableStateOf<LiveGoal?>(null)

    /** Tell the driver, while its sheet is open. */
    var driver by mutableStateOf<DriverUi?>(null)
    var driverLang by mutableStateOf(DriverLang.EN)
    /** The line shown full screen, for the driver to read. */
    var driverBig by mutableStateOf(false)
    /** Marking a landmark on the map: the sheet steps aside until a spot is picked. */
    var driverMarking by mutableStateOf(false)
    /** The spot picked for a new landmark, waiting for its name. */
    var landmarkDraft by mutableStateOf<LandmarkDraft?>(null)

    /** The latest snackbar message. A new one replaces it. */
    var message by mutableStateOf<Message?>(null)
        private set
    private var messageCount = 0

    fun say(@StringRes text: Int, arg: String? = null, undo: (() -> Unit)? = null) {
        messageCount += 1
        message = Message(text, messageCount, arg, undo)
    }

    /** The message [id] was shown, so it doesn't show again when the screen is rebuilt. */
    fun shown(id: Int) {
        if (message?.id == id) message = null
    }
}

/** "+ Stop" while navigating: four choices, then places ahead or a search. */
data class NavStopUi(
    val kind: StopKind? = null,
    val searching: Boolean = false,
    val query: String = "",
    val busy: Boolean = false,
    val options: List<StopOption> = emptyList(),
    val places: List<Place> = emptyList(),
    @StringRes val problem: Int? = null,
    val pumpsForToilets: Boolean = false,
)

/** A stop shown on the map, waiting for "Add to route". */
data class StopPreviewUi(
    val option: StopOption,
    /** What going through it adds to the trip, once worked out. */
    val extraSeconds: Long? = null,
    val extraMeters: Int? = null,
    val busy: Boolean = true,
)

/** A start for the route preview other than My location. */
data class RouteStart(val name: String, val point: Point)

/**
 * The road route's time and length from the chosen start to the pin. [stopSeconds] and
 * [stopMeters] are what the added stops add to it, or null with none. [stopsAt] is how far along
 * the route each added stop is, in order.
 */
data class RoutePreview(
    val seconds: Long,
    val meters: Int,
    val stopSeconds: Long? = null,
    val stopMeters: Int? = null,
    val stopsAt: List<Int> = emptyList(),
)

/** The one stop suggested on the route preview. */
data class StopCard(val plan: StopPlan, val option: StopOption)

/** The list of places to stop at, while it's open. Stays are listed only on a [longTrip]. */
data class StopSheetUi(
    val kind: StopKind,
    val longTrip: Boolean,
    val busy: Boolean = true,
    val options: List<StopOption> = emptyList(),
    @StringRes val problem: Int? = null,
    /** No public toilets listed, so these are petrol pumps. */
    val pumpsForToilets: Boolean = false,
)

/** A spot picked on the map for a new landmark, and the name to suggest for it. */
data class LandmarkDraft(val point: Point, val name: String?)

/** [id] makes each message new, so the same text can show twice in a row. */
data class Message(@StringRes val text: Int, val id: Int, val arg: String? = null, val undo: (() -> Unit)? = null)
