package io.github.amandhakar.pinpoint.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.SnackbarHost
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import kotlinx.coroutines.delay
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.amandhakar.pinpoint.R
import io.github.amandhakar.pinpoint.live.DailyQuota
import io.github.amandhakar.pinpoint.live.SpotKind
import io.github.amandhakar.pinpoint.nav.TravelMode
import io.github.amandhakar.pinpoint.location.LocationAccess
import io.github.amandhakar.pinpoint.places.SavedPlace

/** What the meetup planner asks of the activity. */
interface MeetupActions {
    fun openMeetup()
    fun closeMeetup()

    /** Whether your own location counts as one of the people coming. */
    fun meetupIncludeMe(include: Boolean)
    fun startAddingFriend()
    fun cancelAddingFriend()

    /** Asks where [name] is coming from: by search or by long-pressing the map. */
    fun pickFriendPlace(name: String, onMap: Boolean)

    /** Adds [name] coming from the dropped pin. */
    fun addFriendAtPin(name: String)

    /** Adds [name] coming from a saved place. */
    fun addFriendAtSaved(name: String, saved: SavedPlace)
    fun cancelFriendPick()
    fun removeMeetupPerson(id: Long)
    fun findMeetupSpots(kind: SpotKind)
    fun showMeetupSpot(index: Int)
    fun goToMeetupSpot(index: Int)
    fun shareMeetupSpot(index: Int)
    fun clearMeetup()

    /** Settings for the paid Google requests Meetup makes. */
    fun setMeetupSpotsOn(on: Boolean)
    fun setMeetupRoutesOn(on: Boolean)
    fun setExactTwoWheeler(on: Boolean)
}

/** The planner's sheet: who's coming and from where, and the spots that suit everyone. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun MeetupSheet(state: PinpointState, actions: MeetupActions) {
    var kind by rememberSaveable { mutableStateOf(SpotKind.CAFE) }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = actions::closeMeetup, sheetState = sheet) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.meetup_title), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
            Text(stringResource(R.string.meetup_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

            Text(stringResource(R.string.meetup_people), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            val hasMe = state.access != LocationAccess.NONE && state.locationOn
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(value = state.meetupIncludeMe, onValueChange = actions::meetupIncludeMe, role = Role.Switch),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(if (hasMe) R.string.meetup_you_here else R.string.meetup_you_no_location),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                Switch(checked = state.meetupIncludeMe, onCheckedChange = null)
            }
            state.meetupPeople.forEach { person ->
                HorizontalDivider()
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(person.name, style = MaterialTheme.typography.bodyLarge)
                        person.placeName?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    IconButton(onClick = { actions.removeMeetupPerson(person.id) }) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.meetup_remove, person.name))
                    }
                }
            }
            OutlinedButton(onClick = actions::startAddingFriend) { Text(stringResource(R.string.meetup_add_friend)) }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    SpotKind.CAFE to R.string.meetup_kind_cafe,
                    SpotKind.FOOD to R.string.meetup_kind_food,
                    SpotKind.MALL to R.string.meetup_kind_mall,
                    SpotKind.PARK to R.string.meetup_kind_park,
                ).forEach { (value, label) ->
                    FilterChip(selected = kind == value, onClick = { kind = value }, label = { Text(stringResource(label)) })
                }
            }
            Button(
                onClick = { actions.findMeetupSpots(kind) },
                enabled = !state.meetupBusy && state.meetupSpotsOn,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).pressShrink(),
            ) {
                if (state.meetupBusy) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text(stringResource(if (state.meetupSpots.isEmpty()) R.string.meetup_search else R.string.meetup_search_again))
            }
            if (state.meetupPeople.isNotEmpty() || state.meetupSpots.isNotEmpty()) {
                TextButton(onClick = actions::clearMeetup) { Text(stringResource(R.string.meetup_clear)) }
            }
            if (!state.meetupSpotsOn) {
                Text(stringResource(R.string.meetup_spots_off), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            state.meetupProblem?.let {
                Text(
                    stringResource(it),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            SnackbarHost(LocalSnackbar.current)
            // Bring the first result into view when a search comes back.
            val results = remember { BringIntoViewRequester() }
            LaunchedEffect(state.meetupSpots) {
                if (state.meetupSpots.isNotEmpty()) {
                    delay(100)
                    results.bringIntoView()
                }
            }
            state.meetupSpots.forEachIndexed { i, spot ->
                Box(if (i == 0) Modifier.bringIntoViewRequester(results) else Modifier) {
                    SpotCard(spot, state.phase == NavPhase.IDLE, actions)
                }
            }

            var limits by rememberSaveable { mutableStateOf(false) }
            TextButton(onClick = { limits = !limits }) {
                Text(stringResource(R.string.meetup_limits))
                Spacer(Modifier.width(4.dp))
                Icon(if (limits) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, contentDescription = null)
            }
            if (limits) {
                SettingSwitch(
                    title = stringResource(R.string.meetup_setting_spots),
                    detail = stringResource(R.string.meetup_setting_spots_detail, state.meetupSpotsUsedToday, DailyQuota.SPOT_SEARCHES_PER_DAY),
                    checked = state.meetupSpotsOn,
                    onChange = actions::setMeetupSpotsOn,
                )
                SettingSwitch(
                    title = stringResource(R.string.meetup_setting_routes),
                    detail = stringResource(R.string.meetup_setting_routes_detail, state.meetupRoutesUsedToday, DailyQuota.ROUTES_PER_DAY),
                    checked = state.meetupRoutesOn,
                    onChange = actions::setMeetupRoutesOn,
                )
                SettingSwitch(
                    title = stringResource(R.string.meetup_setting_two_wheeler),
                    detail = stringResource(R.string.meetup_setting_two_wheeler_detail),
                    checked = state.meetupExactTwoWheeler,
                    onChange = actions::setExactTwoWheeler,
                    enabled = state.meetupRoutesOn,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpotCard(spot: SpotUi, canGo: Boolean, actions: MeetupActions) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("${spot.index + 1}. ${spot.name}", style = MaterialTheme.typography.titleMedium)
            spot.rating?.let { rating ->
                val count = spot.ratings?.let { if (it >= 1000) String.format("%.1fk", it / 1000.0) else "$it" } ?: "0"
                Text(stringResource(R.string.meetup_rating, String.format("%.1f", rating), count), style = MaterialTheme.typography.bodySmall)
            }
            spot.address?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Text(
                spot.distances.joinToString(" · ") { (name, m) -> "$name ${shortDistance(m)}" },
                style = MaterialTheme.typography.bodySmall,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { actions.goToMeetupSpot(spot.index) }, enabled = canGo) { Text(stringResource(R.string.meetup_go_there)) }
                OutlinedButton(onClick = { actions.shareMeetupSpot(spot.index) }) { Text(stringResource(R.string.meetup_share)) }
                TextButton(onClick = { actions.showMeetupSpot(spot.index) }, enabled = canGo) { Text(stringResource(R.string.meetup_show)) }
            }
        }
    }
}

/** Adding a friend: their name, then where they're coming from. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddMeetupFriendDialog(state: PinpointState, actions: MeetupActions) {
    var name by rememberSaveable { mutableStateOf("") }
    val fallback = stringResource(R.string.meetup_a_friend, state.meetupPeople.size + 1)
    val who = name.trim().ifEmpty { fallback }
    ActionSheet(
        onDismissRequest = actions::cancelAddingFriend,
        title = {
            Text(
                if (name.isBlank()) stringResource(R.string.meetup_add_title_blank)
                else stringResource(R.string.meetup_add_title, name.trim()),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text(stringResource(R.string.meetup_friend_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(onClick = { actions.pickFriendPlace(who, onMap = false) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.meetup_from_search))
                }
                OutlinedButton(onClick = { actions.pickFriendPlace(who, onMap = true) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.meetup_from_map))
                }
                if (state.pin != null) {
                    OutlinedButton(onClick = { actions.addFriendAtPin(who) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.meetup_from_pin))
                    }
                }
                if (state.savedPlaces.isNotEmpty()) {
                    Text(stringResource(R.string.meetup_from_saved), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.savedPlaces.forEach { saved ->
                            AssistChip(onClick = { actions.addFriendAtSaved(who, saved) }, label = { Text(savedTitle(saved)) })
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = actions::cancelAddingFriend) { Text(stringResource(R.string.cancel)) }
        },
    )
}

/** While picking a friend's place on the map: what to do, and a way out. */
@Composable
fun MeetupPickBanner(pick: MeetupPick, actions: MeetupActions) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.meetup_pick_map, pick.name),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            )
            TextButton(onClick = actions::cancelFriendPick) { Text(stringResource(R.string.meetup_pick_cancel)) }
        }
    }
}

/**
 * Each person's road time and distance to the meetup spot on the pin card, beside the same colour
 * as their route on the map.
 */
@Composable
internal fun MeetupRouteList(state: PinpointState) {
    if (state.meetupRouteSpot == null) return
    Column(
        Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val problem = state.meetupRoutesProblem
        when {
            state.meetupRoutesBusy -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.meetup_routes_loading), style = MaterialTheme.typography.bodySmall)
            }
            problem != null -> Text(
                stringResource(problem),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            else -> state.meetupRoutes.forEach { route ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val dot = route.color?.let { Color(FriendColors.argb(it)) } ?: YourRouteColor
                    Box(Modifier.size(10.dp).background(dot, CircleShape))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        route.name,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    val seconds = route.seconds
                    val meters = route.meters
                    Text(
                        if (seconds != null && meters != null) {
                            stringResource(R.string.meetup_route_time, durationText(seconds * 1000), shortDistance(meters.toDouble()))
                        } else {
                            stringResource(R.string.meetup_no_route)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (state.travelMode == TravelMode.TWO_WHEELER && !state.meetupExactTwoWheeler && state.meetupRoutes.isNotEmpty()) {
            Text(
                stringResource(R.string.meetup_two_wheeler_as_car),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** A setting with a short explanation, the whole row a switch. */
@Composable
private fun SettingSwitch(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, enabled = enabled, onValueChange = onChange, role = Role.Switch),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/** Your own route's colour, Google's blue like your dot. */
private val YourRouteColor = Color(0xFF1A73E8)
