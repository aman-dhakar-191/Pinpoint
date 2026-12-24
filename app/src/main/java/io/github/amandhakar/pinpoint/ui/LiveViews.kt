package io.github.amandhakar.pinpoint.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.clickable
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalView
import android.icu.text.ListFormatter
import android.text.format.DateFormat
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.amandhakar.pinpoint.R
import io.github.amandhakar.pinpoint.live.GroupWatch
import io.github.amandhakar.pinpoint.live.SosLogic
import io.github.amandhakar.pinpoint.live.SosContact
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Switch
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.alpha
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.foundation.selection.toggleable
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import io.github.amandhakar.pinpoint.live.LiveGoal
import io.github.amandhakar.pinpoint.live.QrImage
import io.github.amandhakar.pinpoint.live.ShareCode
import java.util.Date

/** Everything a press about live locations can ask for. MainActivity does the work. */
interface LiveActions {
    fun openLive()
    fun chooseLive(dialog: LiveDialog)
    fun closeLiveDialog()
    fun startSharing(minutes: Int, name: String, showQr: Boolean)
    fun join(code: String, name: String)
    fun shareCode()

    /** Shows your code as a QR code, for a friend who is with you. */
    fun showQr()

    /** Opens the scanner for a friend's QR code, then the Join box with their code. */
    fun scanQr()
    /** Navigates to someone in the group, following them as they move. */
    fun followFriend(uid: String)

    /** Navigates to the middle of the group. */
    fun meetHalfway()

    /** Drops a pin where someone is heading, so you can navigate there too. */
    fun goToFriendPlace(uid: String)

    /**
     * Puts up your stop for the group, where you are or at the pin, with an optional reason. A
     * leader's [final] stop ends the group once everyone is in.
     */
    fun addStop(reason: String?, atPin: Boolean, final: Boolean)

    /** Shows a quick status to the group, or clears yours when [text] is null. */
    fun sendStatus(text: String?)

    /** Sends an SOS to the group from where you are. */
    fun sendSos()

    /** Takes your SOS back. */
    fun cancelSos()

    /** Says how to send an SOS, after a tap that wasn't held long enough. */
    fun sosHint()

    /** Turns your SOS button on or off. It's experimental and off until you turn it on. */
    fun setSosOn(on: Boolean)

    /** Picks someone from your contacts to text when an SOS can't get through online. */
    fun addSosContact()
    fun removeSosContact(contact: SosContact)

    /** Asks for the SMS permission, so an SOS can text without opening the messaging app. */
    fun allowSms()

    /** Texts your SOS with your location: by itself where this build can, or through the messaging app. */
    fun textSos()

    /** Opens Pinpoint's app info, where battery saver and Autostart are. */
    fun openBatterySettings()

    /** Brings the group back together at the leader's stop, as [LiveUi.regroup] says. */
    fun regroup()

    fun clearStop()

    /** Drops a pin on someone's stop, so you can see it or navigate there. */
    fun goToStop(uid: String)

    /** The leader sets how far anyone may drift, or no limit. */
    fun setMaxGap(meters: Int?)
    fun stopLive()

    /** Turns Pinpoint's notifications on, so a friend's SOS can reach you. */
    fun allowNotifications()

    /** Moves the map to someone in the group. */
    fun showOnMap(uid: String)

    /** Fits everyone in the group on the map. */
    fun showEveryone()
}

private const val MAX_NAME = 40

@Composable
private fun clockTime(ms: Long): String {
    val context = LocalContext.current
    return remember(ms) { DateFormat.getTimeFormat(context).format(Date(ms)) }
}

/** How old a friend's position is before it shows as old. Pinpoint sends one at least every minute. */
const val STALE_MS = 3 * 60_000L

/**
 * The group card. It fills the sheet opened from the group bar. SOS sits below it in a fixed
 * place (see [GroupSheet]).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiveCard(live: LiveUi, state: PinpointState, actions: LiveActions) {
    // While navigating, Follow and the like would do nothing, so they're off until End.
    val canGo = state.phase == NavPhase.IDLE
    val until = clockTime(live.expiresAt)
    val friends = live.friends
    // Ticks so "Updated 6 min ago" stays true while the card is open.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(20_000)
            now = System.currentTimeMillis()
        }
    }
    // Ending the group for everyone asks first, and stands out in red.
    val endsAll = live.isOwner && (friends.isNotEmpty() || !live.loaded)
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    when (friends.size) {
                        0 -> stringResource(R.string.live_waiting_title)
                        1 -> stringResource(R.string.live_with, friends[0].name)
                        else -> pluralStringResource(R.plurals.live_with_group, friends.size - 1, friends[0].name, friends.size - 1)
                    },
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    stringResource(R.string.live_until, until),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (friends.isNotEmpty()) {
                IconButton(onClick = actions::showEveryone) {
                    Icon(painterResource(R.drawable.ic_fit), contentDescription = stringResource(R.string.show_everyone))
                }
                IconButton(onClick = actions::shareCode) {
                    Icon(painterResource(R.drawable.ic_group), contentDescription = stringResource(R.string.live_invite))
                }
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(painterResource(R.drawable.ic_more), contentDescription = stringResource(R.string.more_options))
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    fun pick(action: () -> Unit): () -> Unit = {
                        menu = false
                        action()
                    }
                    if (live.myStop == null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.live_add_stop)) },
                            onClick = pick { actions.chooseLive(LiveDialog.AddStop) },
                        )
                    } else {
                        DropdownMenuItem(text = { Text(stringResource(R.string.live_remove_stop)) }, onClick = pick(actions::clearStop))
                    }
                    if (live.isOwner && friends.isNotEmpty()) {
                        DropdownMenuItem(
                            text = {
                                Text(stringResource(R.string.live_gap_button, live.maxGapM?.let { gapText(it) } ?: stringResource(R.string.gap_off)))
                            },
                            onClick = pick { actions.chooseLive(LiveDialog.Gap) },
                        )
                    }
                    DropdownMenuItem(text = { Text(stringResource(R.string.show_qr)) }, onClick = pick(actions::showQr))
                    if (state.sosRemote != false) {
                        DropdownMenuItem(
                            text = { Text(stringResource(if (state.sosOn) R.string.sos_settings else R.string.sos_try)) },
                            onClick = pick { actions.chooseLive(LiveDialog.Sos) },
                        )
                    }
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(
                                    when {
                                        !live.isOwner -> R.string.live_leave
                                        friends.isEmpty() -> R.string.live_stop
                                        else -> R.string.live_end_for_all
                                    },
                                ),
                                color = if (live.isOwner && friends.isNotEmpty()) MaterialTheme.colorScheme.error else Color.Unspecified,
                            )
                        },
                        onClick = pick { if (endsAll) actions.chooseLive(LiveDialog.EndGroup) else actions.stopLive() },
                    )
                }
            }
        }
        if (state.online == false) Banner(stringResource(R.string.offline), danger = false) {}
        if (state.notificationsOff) {
            Banner(stringResource(R.string.notifications_off), danger = false) {
                TextButton(onClick = actions::allowNotifications) { Text(stringResource(R.string.turn_on_notifications)) }
            }
        }
        if (!canGo && friends.isNotEmpty()) {
            Text(
                stringResource(R.string.live_end_first),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (live.mySos) {
            val reach = live.mySosReach
            val sent = when {
                state.sosSending && state.online == false -> stringResource(R.string.sos_waiting_signal)
                state.sosSending -> stringResource(R.string.sos_sending)
                reach != null && reach.of > 0 && !state.sosRulesOld ->
                    pluralStringResource(R.plurals.sos_reached, reach.of, reach.seen, reach.of)
                else -> stringResource(R.string.sos_you_sent)
            }
            val texted = state.sosTexted?.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.sos_texted_count, it, it) }
            MySosBanner(listOfNotNull(sent, texted).joinToString(" "), actions)
        }
        friends.filter { it.sosAt != null }.forEach { friend ->
            Banner(stringResource(R.string.sos_from, friend.name, clockTime(friend.sosAt!!)), danger = true) {
                TextButton(onClick = { actions.followFriend(friend.uid) }, enabled = live.following == null && canGo) {
                    Text(stringResource(R.string.live_follow))
                }
            }
        }
        live.stops.forEach { StopRow(it, live, actions, canGo) }
        if (friends.isEmpty()) {
            Text(
                stringResource(R.string.live_waiting_body, ShareCode.pretty(live.code)),
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = actions::showQr, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Icon(painterResource(R.drawable.ic_qr_code), contentDescription = null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.show_qr))
                }
                Button(onClick = actions::shareCode, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.live_share_code))
                }
            }
        } else {
            // Each person gets a row; a big group scrolls inside the card.
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column(
                    Modifier
                        .heightIn(max = 280.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    friends.forEachIndexed { index, friend ->
                        if (index > 0) HorizontalDivider(Modifier.padding(vertical = 4.dp))
                        FriendRow(friend, live, actions, canGo, now)
                    }
                }
            }
            val regroup = live.regroup
            if (regroup == null) {
                OutlinedButton(
                    onClick = actions::meetHalfway,
                    enabled = live.following == null && canGo,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text(stringResource(if (friends.size == 1) R.string.live_meet_halfway else R.string.live_meet_middle))
                }
            } else if (regroup != Regroup.AT_YOUR_STOP) {
                val leader = live.leaderName ?: stringResource(R.string.live_the_leader)
                OutlinedButton(
                    onClick = actions::regroup,
                    enabled = regroup != Regroup.TO_STOP || (live.following == null && canGo),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text(
                        when (regroup) {
                            Regroup.TO_STOP -> stringResource(R.string.live_regroup_at, leader)
                            Regroup.PUT_UP_STOP -> stringResource(R.string.live_regroup_here)
                            Regroup.ASK_LEADER -> stringResource(R.string.live_regroup_ask, leader)
                            Regroup.AT_YOUR_STOP -> ""
                        },
                    )
                }
            }
            // A preset sends at once; "Write status" opens the rest.
            live.myStatus?.let {
                Text(
                    stringResource(R.string.live_your_status, it),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(R.string.status_on_my_way, R.string.status_5_min, R.string.status_traffic).forEach { preset ->
                    val text = stringResource(preset)
                    FilterChip(selected = live.myStatus == text, onClick = { actions.sendStatus(text) }, label = { Text(text) })
                }
                AssistChip(
                    onClick = { actions.chooseLive(LiveDialog.Status) },
                    label = { Text(stringResource(R.string.status_custom)) },
                )
            }
        }
    }
}

/** Your own SOS while it's out. Taking it back asks once more, so one stray tap can't. */
@Composable
private fun MySosBanner(text: String, actions: LiveActions) {
    var confirming by remember { mutableStateOf(false) }
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (confirming) {
                    OutlinedButton(onClick = { confirming = false }, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.sos_keep))
                    }
                    Button(onClick = actions::cancelSos, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.sos_confirm_ok))
                    }
                } else {
                    OutlinedButton(onClick = actions::textSos, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.sos_text))
                    }
                    Button(onClick = { confirming = true }, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.sos_ok))
                    }
                }
            }
        }
    }
}

/** One person: what they're doing, how far away they are, when they'll arrive, and what you can do. */
@Composable
private fun FriendRow(friend: Friend, live: LiveUi, actions: LiveActions, canGo: Boolean, now: Long) {
    val doing = when (friend.goal) {
        LiveGoal.FOLLOW -> when {
            friend.followsYou -> stringResource(R.string.live_friend_following_you)
            friend.followingName != null -> stringResource(R.string.live_friend_following_other, friend.followingName)
            else -> stringResource(R.string.live_friend_following_someone)
        }
        LiveGoal.MEET -> stringResource(R.string.live_friend_meeting)
        LiveGoal.PLACE -> friend.placeName?.let { stringResource(R.string.live_friend_heading, it) }
            ?: stringResource(R.string.live_friend_heading_somewhere)
        null -> null
    }
    val age = now - friend.updatedAt
    val stale = friend.updatedAt > 0 && age > STALE_MS
    val old = if (stale) stringResource(R.string.friend_updated, durationText(age)) else null
    val gap = buildList {
        friend.distanceM?.let { add(distanceText(it)) }
        friend.etaAt?.takeIf { friend.goal != null && it > now }?.let {
            add(stringResource(R.string.live_arrives_in, durationText(it - now)))
        }
        if (live.following == friend.uid) {
            live.myEtaAt?.takeIf { it > now }?.let { add(stringResource(R.string.live_you_arrive_in, durationText(it - now))) }
        }
    }.joinToString(" · ")
    val gapWarning = live.maxGapM?.takeIf { friend.pastGap }?.let { gapM ->
        val text = gapText(gapM)
        when {
            friend.isLeader -> stringResource(R.string.live_you_past_gap, text)
            live.isOwner -> stringResource(R.string.live_past_gap_you, text)
            else -> stringResource(R.string.live_past_gap_from, text, live.leaderName.orEmpty())
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(R.string.stop_show)) { actions.showOnMap(friend.uid) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).alpha(if (stale) 0.6f else 1f)) {
            val tags = listOfNotNull(
                stringResource(R.string.live_leader).takeIf { friend.isLeader },
                stringResource(R.string.live_at_stop).takeIf { friend.atStop },
            ).joinToString(" · ")
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Their colour on the map, so you can tell whose route is whose.
                Box(Modifier.size(10.dp).background(Color(FriendColors.argb(friend.color)), CircleShape))
                Spacer(Modifier.width(8.dp))
                Text(
                    if (tags.isEmpty()) friend.name else "${friend.name} · $tags",
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            old?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error) }
            // Announced when it changes, such as someone starting to follow you.
            doing?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            if (gap.isNotEmpty()) {
                Text(gap, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            friend.status?.let {
                Text(
                    "\u201C$it\u201D",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            friend.battery?.let { level ->
                val low = level <= GroupWatch.LOW_BATTERY && !friend.charging
                Text(
                    when {
                        low -> stringResource(R.string.live_battery_low, level)
                        friend.charging -> stringResource(R.string.live_battery_charging, level)
                        else -> stringResource(R.string.live_battery, level)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (low) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            gapWarning?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
        if (friend.place != null && live.following != friend.uid) {
            TextButton(onClick = { actions.goToFriendPlace(friend.uid) }, enabled = canGo) {
                Text(stringResource(R.string.live_go_there))
            }
        }
        if (live.following == friend.uid) {
            Text(
                stringResource(R.string.live_you_follow),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        } else {
            // Read as "Follow Riya", since every row has a Follow button.
            val label = stringResource(R.string.live_follow_name, friend.name)
            OutlinedButton(
                onClick = { actions.followFriend(friend.uid) },
                enabled = live.following == null && canGo,
                modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = label },
            ) {
                Text(stringResource(R.string.live_follow))
            }
        }
    }
}

/** A stop: whose it is, why, and for the leader's, who has reached it and who is still coming. */
@Composable
private fun StopRow(stop: StopUi, live: LiveUi, actions: LiveActions, canGo: Boolean) {
    val place = stop.placeName
    val title = when {
        stop.byLeader && stop.mine -> if (place != null) stringResource(R.string.stop_card_you_wait_at, place) else stringResource(R.string.stop_card_you_wait)
        stop.byLeader -> if (place != null) stringResource(R.string.stop_card_leader_at, stop.name, place) else stringResource(R.string.stop_card_leader, stop.name)
        stop.mine -> if (place != null) stringResource(R.string.stop_card_you_at, place) else stringResource(R.string.stop_card_you)
        else -> if (place != null) stringResource(R.string.stop_card_other_at, stop.name, place) else stringResource(R.string.stop_card_other, stop.name)
    }
    val details = buildList {
        stop.reason?.let { add(it) }
        if (stop.byLeader && stop.total > 0) add(pluralStringResource(R.plurals.stop_reached, stop.reached, stop.reached, stop.total))
    }.joinToString(" · ")
    Card(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = if (stop.byLeader) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                if (details.isNotEmpty()) {
                    Text(details, style = MaterialTheme.typography.bodySmall, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
                if (stop.byLeader && stop.total > 0) {
                    stop.arrived.forEachIndexed { i, (name, at) ->
                        Text(stringResource(R.string.stop_arrived_line, i + 1, name, clockTime(at)), style = MaterialTheme.typography.bodySmall)
                    }
                    Text(
                        if (stop.coming.isEmpty()) stringResource(R.string.stop_everyone_here)
                        else stringResource(R.string.stop_coming, stop.coming.joinToString(", ")),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (stop.final) {
                        Text(stringResource(R.string.stop_final_note), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (!stop.mine) {
                TextButton(onClick = { actions.goToStop(stop.uid) }, enabled = live.following == null && canGo) {
                    Text(stringResource(R.string.stop_show))
                }
            }
        }
    }
}

/** "500 m" or "2 km": a gap the leader picked. */
@Composable
private fun gapText(meters: Int): String =
    if (meters < 1000) stringResource(R.string.gap_m, meters)
    else stringResource(R.string.gap_km, if (meters % 1000 == 0) "${meters / 1000}" else String.format("%.1f", meters / 1000.0))

/** "8 min" or "1 h 5 min". */
@Composable
internal fun durationText(ms: Long): String {
    val minutes = ((ms + 59_999) / 60_000).toInt().coerceAtLeast(1)
    return if (minutes < 60) stringResource(R.string.duration_min, minutes)
    else stringResource(R.string.duration_h_min, minutes / 60, minutes % 60)
}

@Composable
fun LiveDialogs(state: PinpointState, actions: LiveActions) {
    when (val dialog = state.liveDialog) {
        null -> Unit
        LiveDialog.Start -> StartSheet(state, actions)
        is LiveDialog.Join -> JoinDialog(dialog.prefill, state, actions)
        LiveDialog.Qr -> state.live?.let { QrDialog(it.code, actions) }
        LiveDialog.AddStop -> AddStopDialog(state, actions)
        LiveDialog.Gap -> state.live?.let { GapDialog(it.maxGapM, actions) }
        LiveDialog.Status -> state.live?.let { StatusDialog(it.myStatus, actions) }
        LiveDialog.Sos -> SosDialog(state, actions)
        LiveDialog.EndGroup -> state.live?.let { EndGroupDialog(it, actions) }
    }
}

/** The leader confirms ending the group, with the names of who loses it. */
@Composable
private fun EndGroupDialog(live: LiveUi, actions: LiveActions) {
    val names = live.friends.map { it.name }
    val alone = live.loaded && names.isEmpty()
    AlertDialog(
        onDismissRequest = actions::closeLiveDialog,
        title = { Text(stringResource(if (alone) R.string.live_stop_confirm_title else R.string.live_end_confirm_title)) },
        text = {
            Text(
                when {
                    alone -> stringResource(R.string.live_stop_confirm_body)
                    names.isEmpty() -> stringResource(R.string.live_end_confirm_all)
                    else -> stringResource(R.string.live_end_confirm_names, ListFormatter.getInstance().format(names))
                },
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    actions.closeLiveDialog()
                    actions.stopLive()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) { Text(stringResource(if (alone) R.string.live_stop else R.string.live_end_for_all)) }
        },
        dismissButton = {
            TextButton(onClick = actions::closeLiveDialog) { Text(stringResource(R.string.live_keep_sharing)) }
        },
    )
}

/**
 * The experimental SOS: what it does and doesn't do, its switch, whom to text when there's no
 * internet, and what everyone should set so the alert gets through.
 */
@Composable
private fun SosDialog(state: PinpointState, actions: LiveActions) {
    val remoteOff = state.sosRemote == false
    ActionSheet(
        onDismissRequest = actions::closeLiveDialog,
        title = { Text(stringResource(R.string.sos_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.sos_about))
                if (state.notificationsOff) {
                    Text(stringResource(R.string.notifications_off), color = MaterialTheme.colorScheme.error)
                    OutlinedButton(onClick = actions::allowNotifications) { Text(stringResource(R.string.turn_on_notifications)) }
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .toggleable(
                            value = state.sosOn,
                            enabled = !remoteOff,
                            onValueChange = actions::setSosOn,
                            role = Role.Switch,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.sos_switch), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = state.sosOn && !remoteOff, onCheckedChange = null, enabled = !remoteOff)
                }
                if (remoteOff) {
                    Text(stringResource(R.string.sos_off_for_everyone), color = MaterialTheme.colorScheme.error)
                }
                HorizontalDivider()
                Text(stringResource(R.string.sos_offline_title), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(if (state.sosDirectSms) R.string.sos_offline_direct else R.string.sos_offline_compose),
                    style = MaterialTheme.typography.bodyMedium,
                )
                state.sosContacts.forEach { contact ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(contact.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                contact.number,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { actions.removeSosContact(contact) }) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.sos_remove_contact, contact.name))
                        }
                    }
                }
                OutlinedButton(
                    onClick = actions::addSosContact,
                    enabled = state.sosContacts.size < SosLogic.MAX_CONTACTS,
                ) { Text(stringResource(R.string.sos_add_contact)) }
                if (state.sosDirectSms && state.sosContacts.isNotEmpty() && !state.sosSmsAllowed) {
                    Text(stringResource(R.string.sos_sms_needed), color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = actions::allowSms) { Text(stringResource(R.string.sos_allow_sms)) }
                }
                HorizontalDivider()
                Text(stringResource(R.string.sos_reliable_title), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.sos_reliable_body), style = MaterialTheme.typography.bodyMedium)
                if (!state.sosBatteryFree) {
                    Text(stringResource(R.string.sos_battery_restricted), color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = actions::openBatterySettings) { Text(stringResource(R.string.sos_open_app_info)) }
            }
        },
        confirmButton = {
            TextButton(onClick = actions::closeLiveDialog) { Text(stringResource(R.string.done)) }
        },
    )
}

/** Put up a stop: where you are or at the pin, with a reason if you like. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddStopDialog(state: PinpointState, actions: LiveActions) {
    val hasPin = state.pin != null
    var atPin by rememberSaveable { mutableStateOf(false) }
    var reason by rememberSaveable { mutableStateOf("") }
    var final by rememberSaveable { mutableStateOf(false) }
    val leader = state.live?.isOwner == true
    val reasons = listOf(R.string.stop_reason_waiting, R.string.stop_reason_fuel, R.string.stop_reason_food, R.string.stop_reason_break)
        .map { stringResource(it) }
    ActionSheet(
        onDismissRequest = actions::closeLiveDialog,
        title = { Text(stringResource(R.string.add_stop_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.add_stop_body))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    reasons.forEach { value ->
                        FilterChip(
                            selected = reason == value,
                            onClick = { reason = if (reason == value) "" else value },
                            label = { Text(value) },
                        )
                    }
                }
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it.take(40) },
                    label = { Text(stringResource(R.string.stop_reason_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (leader) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .toggleable(value = final, onValueChange = { final = it }, role = Role.Checkbox),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = final, onCheckedChange = null)
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.stop_final), style = MaterialTheme.typography.bodyLarge)
                    }
                }
                if (hasPin) {
                    Column(Modifier.selectableGroup()) {
                        ChoiceRow(stringResource(R.string.stop_where_here), selected = !atPin) { atPin = false }
                        ChoiceRow(
                            state.pinName?.let { stringResource(R.string.stop_where_pin, it) } ?: stringResource(R.string.stop_where_pin_unnamed),
                            selected = atPin,
                        ) { atPin = true }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { actions.addStop(reason.trim().ifEmpty { null }, atPin && hasPin, final && leader) }) {
                Text(stringResource(R.string.add_stop_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = actions::closeLiveDialog) { Text(stringResource(R.string.cancel)) }
        },
    )
}

/** The leader picks how far anyone may drift before both are told. */
@Composable
private fun GapDialog(current: Int?, actions: LiveActions) {
    var picked by rememberSaveable { mutableStateOf(current ?: 0) }
    ActionSheet(
        onDismissRequest = actions::closeLiveDialog,
        title = { Text(stringResource(R.string.gap_title)) },
        text = {
            Column {
                Text(stringResource(R.string.gap_body), Modifier.padding(bottom = 8.dp))
                Column(Modifier.selectableGroup()) {
                    ChoiceRow(stringResource(R.string.gap_off), selected = picked == 0) { picked = 0 }
                    GroupWatch.GAP_CHOICES.forEach { meters ->
                        ChoiceRow(gapText(meters), selected = picked == meters) { picked = meters }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { actions.setMaxGap(picked.takeIf { it > 0 }) }) { Text(stringResource(R.string.gap_save)) }
        },
        dismissButton = {
            TextButton(onClick = actions::closeLiveDialog) { Text(stringResource(R.string.cancel)) }
        },
    )
}

/** A highlighted line in the live card, with one action at its end. */
@Composable
private fun Banner(text: String, danger: Boolean, action: @Composable () -> Unit) {
    Surface(
        color = if (danger) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
        contentColor = if (danger) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    ) {
        Row(Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Assertive },
            )
            action()
        }
    }
}

/**
 * Sends an SOS after a 2-second hold, so a pocket tap can't. It fills as you hold and buzzes when
 * it starts and when it's sent. A short tap says how. With a screen reader, its long-press action
 * sends it. [large] is the full-width button in the group sheet; otherwise the small one on the
 * group bar.
 */
@Composable
internal fun SosButton(actions: LiveActions, large: Boolean = false) {
    val scope = rememberCoroutineScope()
    var progress by remember { mutableFloatStateOf(0f) }
    val send by rememberUpdatedState(actions::sendSos)
    val hint by rememberUpdatedState(actions::sosHint)
    val view = LocalView.current
    val label = stringResource(R.string.sos_hold)
    val sendLabel = stringResource(R.string.sos_send)
    val red = if (large) Color(0xFFC5221F) else MaterialTheme.colorScheme.errorContainer
    val ink = if (large) Color.White else MaterialTheme.colorScheme.onErrorContainer
    val fill = if (large) Color(0x59000000) else MaterialTheme.colorScheme.error.copy(alpha = 0.3f)
    Surface(
        color = red,
        contentColor = ink,
        shape = CircleShape,
        modifier = Modifier
            .then(if (large) Modifier.fillMaxWidth().heightIn(min = 60.dp) else Modifier.heightIn(min = 48.dp))
            .semantics(mergeDescendants = true) {
                role = Role.Button
                onClick(label = label) { hint(); true }
                onLongClick(label = sendLabel) { send(); true }
            }
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    var sent = false
                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    val job = scope.launch {
                        val start = System.currentTimeMillis()
                        while (!sent) {
                            progress = ((System.currentTimeMillis() - start) / SOS_HOLD_MS.toFloat()).coerceAtMost(1f)
                            if (progress >= 1f) {
                                sent = true
                                view.performHapticFeedback(
                                    if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS,
                                )
                                send()
                            }
                            delay(16)
                        }
                    }
                    tryAwaitRelease()
                    job.cancel()
                    progress = 0f
                    if (!sent) hint()
                })
            },
    ) {
        Box(
            Modifier.drawBehind { drawRect(fill, size = Size(size.width * progress, size.height)) },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label,
                style = if (large) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = if (large) 18.dp else 12.dp),
            )
        }
    }
}

private const val SOS_HOLD_MS = 2_000L

/** A quick status everyone sees, from a few presets or your own words. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatusDialog(current: String?, actions: LiveActions) {
    var text by rememberSaveable { mutableStateOf("") }
    val presets = listOf(R.string.status_on_my_way, R.string.status_5_min, R.string.status_traffic, R.string.status_late, R.string.status_here)
        .map { stringResource(it) }
    ActionSheet(
        onDismissRequest = actions::closeLiveDialog,
        title = { Text(stringResource(R.string.status_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.status_body))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    presets.forEach { value ->
                        FilterChip(selected = current == value, onClick = { actions.sendStatus(value) }, label = { Text(value) })
                    }
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(40) },
                    label = { Text(stringResource(R.string.status_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (current != null) {
                    TextButton(onClick = { actions.sendStatus(null) }) { Text(stringResource(R.string.status_clear)) }
                }
            }
        },
        confirmButton = {
            Button(onClick = { actions.sendStatus(text.trim()) }, enabled = text.isNotBlank()) { Text(stringResource(R.string.status_send)) }
        },
        dismissButton = {
            TextButton(onClick = actions::closeLiveDialog) { Text(stringResource(R.string.cancel)) }
        },
    )
}

/** A distance without "away", such as "850 m" or "2.3 km", for the meetup list. */
internal fun shortDistance(meters: Double): String =
    if (meters < 1000) "${((meters / 10).roundToInt() * 10).coerceAtLeast(10)} m"
    else String.format("%.1f km", meters / 1000)

/** A radio button with its label, the whole row tappable. */
@Composable
private fun ChoiceRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

/** Start sharing: one sheet, with a way to join instead for someone who has a code. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StartSheet(state: PinpointState, actions: LiveActions) {
    var name by rememberSaveable { mutableStateOf(state.savedName) }
    var minutes by rememberSaveable { mutableIntStateOf(60) }
    val busy = state.liveBusy
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = actions::closeLiveDialog, sheetState = sheet) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.start_title), style = MaterialTheme.typography.headlineSmall)
            Text(
                stringResource(R.string.start_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            NameField(name) { name = it }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.start_for), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15 to R.string.for_15_min, 60 to R.string.for_1_hour, 240 to R.string.for_4_hours)
                        .forEach { (value, label) ->
                            FilterChip(
                                selected = minutes == value,
                                onClick = { minutes = value },
                                label = { Text(stringResource(label)) },
                            )
                        }
                }
            }
            Problem(state)
            if (busy) {
                TextButton(onClick = actions::closeLiveDialog, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.cancel))
                }
            }
            Button(
                enabled = !busy && name.isNotBlank(),
                onClick = { actions.startSharing(minutes, name.trim(), showQr = false) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text(stringResource(R.string.start_button))
            }
            // For starting together in person: your friend scans the code off your screen.
            OutlinedButton(
                enabled = !busy && name.isNotBlank(),
                onClick = { actions.startSharing(minutes, name.trim(), showQr = true) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Icon(painterResource(R.drawable.ic_qr_code), contentDescription = null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.start_button_qr))
            }
            HorizontalDivider()
            Text(stringResource(R.string.start_have_code), style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = !busy, onClick = actions::scanQr, modifier = Modifier.weight(1f)) {
                    Icon(painterResource(R.drawable.ic_qr_code_scanner), contentDescription = null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.scan_qr))
                }
                OutlinedButton(
                    enabled = !busy,
                    onClick = { actions.chooseLive(LiveDialog.Join("")) },
                    modifier = Modifier.weight(1f),
                ) { Text(stringResource(R.string.start_enter_code)) }
            }
        }
    }
}

@Composable
private fun JoinDialog(prefill: String, state: PinpointState, actions: LiveActions) {
    var code by rememberSaveable(prefill) { mutableStateOf(prefill) }
    var name by rememberSaveable { mutableStateOf(state.savedName) }
    val busy = state.liveBusy
    ActionSheet(
        onDismissRequest = actions::closeLiveDialog,
        title = { Text(stringResource(R.string.join_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.join_body))
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.take(80) },
                    label = { Text(stringResource(R.string.join_code)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    trailingIcon = {
                        IconButton(enabled = !busy, onClick = actions::scanQr) {
                            Icon(
                                painterResource(R.drawable.ic_qr_code_scanner),
                                contentDescription = stringResource(R.string.scan_qr),
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                NameField(name) { name = it }
                Problem(state)
            }
        },
        confirmButton = {
            Button(
                enabled = !busy && ShareCode.normalize(code) != null && name.isNotBlank(),
                onClick = { actions.join(code, name.trim()) },
            ) { Text(stringResource(R.string.join)) }
        },
        dismissButton = {
            TextButton(onClick = actions::closeLiveDialog) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
private fun NameField(name: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = name,
        onValueChange = { onChange(it.take(MAX_NAME)) },
        label = { Text(stringResource(R.string.your_name)) },
        supportingText = { Text(stringResource(R.string.your_name_hint)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun Problem(state: PinpointState) {
    state.liveProblem?.let {
        Text(
            stringResource(it),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

/** Your code as a QR code. It holds the join link, so a camera app opens Pinpoint too. */
@Composable
private fun QrDialog(code: String, actions: LiveActions) {
    val link = ShareCode.link(code)
    val pretty = ShareCode.pretty(code)
    val image = remember(link) { QrImage.of(link)?.asImageBitmap() }
    ActionSheet(
        onDismissRequest = actions::closeLiveDialog,
        title = { Text(stringResource(R.string.qr_title)) },
        text = {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.qr_body))
                if (image != null) {
                    // Always dark on white with a margin, as scanners expect, even in dark theme.
                    Image(
                        bitmap = image,
                        contentDescription = stringResource(R.string.qr_description, pretty),
                        filterQuality = FilterQuality.None,
                        modifier = Modifier
                            .size(240.dp)
                            .background(Color.White, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                    )
                }
                Text(pretty, style = MaterialTheme.typography.titleLarge)
            }
        },
        confirmButton = {
            TextButton(onClick = actions::closeLiveDialog) { Text(stringResource(R.string.done)) }
        },
        dismissButton = {
            TextButton(onClick = actions::shareCode) { Text(stringResource(R.string.live_share_code)) }
        },
    )
}
