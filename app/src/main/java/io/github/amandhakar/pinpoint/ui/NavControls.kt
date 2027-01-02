package io.github.amandhakar.pinpoint.ui

import androidx.compose.material3.SnackbarHost
import androidx.compose.foundation.layout.height
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.amandhakar.pinpoint.R
import io.github.amandhakar.pinpoint.live.LiveGoal
import io.github.amandhakar.pinpoint.live.RouteEta

/** How long after End the navigation actually stops, for Undo. */
const val END_UNDO_MS = 5_000L

/**
 * Pinpoint's controls while navigating: the group bar, End and mute. MainActivity puts them in the
 * Navigation SDK's bottom-start control slot, so the SDK moves its own buttons out of their way.
 */
@Composable
fun NavControls(state: PinpointState, actions: MapActions, liveActions: LiveActions) {
    // Stops short of the end side, where the SDK keeps buttons of its own.
    val widest = (LocalConfiguration.current.screenWidthDp - 96).coerceIn(220, 360).dp
    Column(
        Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        state.live?.let { live ->
            GroupBar(live, state, liveActions, Modifier.widthIn(max = widest), onOpen = { state.groupOpen = true })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            EndButton(state, actions)
            NavMuteButton(muted = state.navMuted, onClick = actions::toggleNavMute)
        }
        if (state.navStops > 0) {
            // Without this a stop you drive past would keep pulling the route back to it.
            FilledTonalButton(onClick = actions::skipStop, modifier = Modifier.heightIn(min = 48.dp)) {
                val away = state.navTurn?.nextStopMeters
                Text(
                    if (away == null) stringResource(R.string.stop_skip)
                    else stringResource(R.string.stop_skip_away, RouteEta.distanceText(away)),
                )
            }
            // The SDK's bar below counts only to the stop, so say what's left to the end.
            val seconds = state.navTurn?.secondsLeft
            val meters = state.navTurn?.metersLeft
            if (seconds != null && meters != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Column(Modifier.widthIn(max = widest).padding(horizontal = 14.dp, vertical = 8.dp)) {
                        Text(
                            stringResource(R.string.nav_then_to, state.navDestination.orEmpty()),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            stringResource(
                                R.string.nav_final_left,
                                RouteEta.durationText(seconds.toLong()),
                                RouteEta.distanceText(meters),
                            ),
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }
            }
        }
    }
}

/**
 * "+ Stop", on the other side from End: MainActivity puts it in the SDK's bottom-end control slot,
 * above the time and distance bar. Big, to be hit while riding.
 */
@Composable
fun NavAddStop(state: PinpointState, actions: MapActions) {
    if (!state.canAddStop) return
    ExtendedFloatingActionButton(
        onClick = actions::openNavStop,
        icon = { Icon(Icons.Rounded.Add, contentDescription = null, Modifier.size(28.dp)) },
        text = { Text(stringResource(R.string.stop_nav_button), style = MaterialTheme.typography.titleMedium) },
        modifier = Modifier.padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 8.dp).heightIn(min = 64.dp),
    )
}

/** End, which turns into Undo while the few seconds before stopping run out. */
@Composable
private fun EndButton(state: PinpointState, actions: MapActions) {
    if (!state.endingNav) {
        ExtendedFloatingActionButton(
            onClick = actions::endNavigation,
            icon = { Icon(Icons.Rounded.Close, contentDescription = null) },
            text = {
                Text(stringResource(if (state.liveGoal == LiveGoal.FOLLOW) R.string.live_stop_following else R.string.end_navigation))
            },
        )
    } else {
        val left = remember { Animatable(1f) }
        LaunchedEffect(Unit) { left.animateTo(0f, tween(END_UNDO_MS.toInt(), easing = LinearEasing)) }
        ExtendedFloatingActionButton(
            onClick = actions::keepNavigating,
            containerColor = MaterialTheme.colorScheme.inverseSurface,
            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            icon = {
                CircularProgressIndicator(
                    progress = { left.value },
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                    strokeWidth = 3.dp,
                )
            },
            text = { Text(stringResource(R.string.nav_undo_end)) },
        )
    }
}

/**
 * The group card folded to one line: who you're with, or what needs you first (an SOS, someone
 * past the gap), with Hold for SOS on it. A tap opens the full card.
 */
@Composable
fun GroupBar(
    live: LiveUi,
    state: PinpointState,
    actions: LiveActions,
    modifier: Modifier = Modifier,
    onOpen: () -> Unit,
) {
    val friends = live.friends
    val sosFrom = friends.firstOrNull { it.sosAt != null }
    val far = friends.firstOrNull { it.pastGap }
    val danger = sosFrom != null || live.mySos
    val text = when {
        sosFrom != null -> stringResource(R.string.group_bar_sos, sosFrom.name)
        live.mySos -> stringResource(R.string.group_bar_my_sos)
        far != null && far.isLeader -> stringResource(R.string.group_bar_you_far)
        far != null -> stringResource(R.string.group_bar_far, far.name)
        friends.isEmpty() -> stringResource(R.string.live_waiting_title)
        friends.size == 1 -> stringResource(R.string.live_with, friends[0].name)
        else -> pluralStringResource(R.plurals.live_with_group, friends.size - 1, friends[0].name, friends.size - 1)
    }
    Surface(
        onClick = onOpen,
        color = if (danger) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (danger) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(28.dp),
        shadowElevation = 3.dp,
        modifier = modifier,
    ) {
        Row(
            Modifier.heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_group), contentDescription = null)
            Spacer(Modifier.width(12.dp))
            Text(
                text,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .padding(end = 12.dp)
                    .semantics { liveRegion = if (danger) LiveRegionMode.Assertive else LiveRegionMode.Polite },
            )
            if (friends.isNotEmpty() && !live.mySos && state.sosEnabled) SosButton(actions)
        }
    }
}

/** The full group card over the map, opened from its bar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupSheet(live: LiveUi, state: PinpointState, actions: LiveActions) {
    // Anything that sends you back to the map closes the sheet first.
    val closing = remember(actions) {
        object : LiveActions by actions {
            override fun followFriend(uid: String) {
                state.groupOpen = false
                actions.followFriend(uid)
            }

            override fun meetHalfway() {
                state.groupOpen = false
                actions.meetHalfway()
            }

            override fun goToFriendPlace(uid: String) {
                state.groupOpen = false
                actions.goToFriendPlace(uid)
            }

            override fun goToStop(uid: String) {
                state.groupOpen = false
                actions.goToStop(uid)
            }

            override fun regroup() {
                state.groupOpen = false
                actions.regroup()
            }

            override fun showOnMap(uid: String) {
                state.groupOpen = false
                actions.showOnMap(uid)
            }

            override fun showEveryone() {
                state.groupOpen = false
                actions.showEveryone()
            }

            override fun stopLive() {
                state.groupOpen = false
                actions.stopLive()
            }
        }
    }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = { state.groupOpen = false }, sheetState = sheet) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            // The card scrolls; SOS stays put below it.
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                LiveCard(live, state, closing)
            }
            SnackbarHost(LocalSnackbar.current)
            if (live.friends.isNotEmpty() && !live.mySos && state.sosEnabled) {
                Spacer(Modifier.height(10.dp))
                SosButton(actions, large = true)
            }
        }
    }
}
