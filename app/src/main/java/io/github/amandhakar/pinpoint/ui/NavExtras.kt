package io.github.amandhakar.pinpoint.ui

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.amandhakar.pinpoint.R
import io.github.amandhakar.pinpoint.nav.TurnKind
import kotlin.math.roundToInt

/**
 * Mutes or unmutes the spoken turns while navigating. Muted, it says so in words on a red
 * button, so nobody wonders why the voice went quiet.
 */
@Composable
fun NavMuteButton(muted: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val unmute = stringResource(R.string.nav_unmute)
    if (muted) {
        ExtendedFloatingActionButton(
            onClick = onClick,
            icon = { Icon(painterResource(R.drawable.ic_volume_off), contentDescription = null) },
            text = { Text(stringResource(R.string.nav_muted)) },
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
            // Read as what a tap does, not just "Muted".
            modifier = modifier.semantics { contentDescription = unmute },
        )
    } else {
        FloatingActionButton(
            onClick = onClick,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = modifier,
        ) {
            Icon(painterResource(R.drawable.ic_volume_up), contentDescription = stringResource(R.string.nav_mute))
        }
    }
}

/**
 * The picture-in-picture window while navigating: the next turn's arrow, how far it is and
 * Google's words for it, then the time and distance left. It covers the map, which is too
 * small to read at this size.
 */
@Composable
fun PipTurnView(state: PinpointState) {
    Surface(
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier.fillMaxSize(),
    ) {
        val turn = state.navTurn
        Column(
            Modifier.padding(10.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when {
                state.phase != NavPhase.GUIDING -> {
                    Icon(Icons.Rounded.Place, contentDescription = null, modifier = Modifier.size(40.dp))
                    Text(
                        stringResource(if (state.navArrived) R.string.arrived else R.string.navigation_ended),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                    )
                }
                turn == null || turn.rerouting -> {
                    Icon(painterResource(R.drawable.ic_navigation), contentDescription = null, modifier = Modifier.size(40.dp))
                    Text(
                        stringResource(if (turn?.rerouting == true) R.string.nav_rerouting_short else R.string.nav_navigating),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                    )
                }
                else -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TurnArrow(turn.kind, Modifier.size(44.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            turnDistance(turn.meters),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                    Text(
                        turn.instruction,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            val left = turn?.takeIf { state.phase == NavPhase.GUIDING }?.let { timeAndDistanceLeft(it) }
            if (left != null || state.navMuted) {
                Spacer(Modifier.size(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (state.navMuted) {
                        Icon(
                            painterResource(R.drawable.ic_volume_off),
                            contentDescription = stringResource(R.string.nav_muted),
                            modifier = Modifier.size(16.dp),
                        )
                        if (left != null) Spacer(Modifier.width(4.dp))
                    }
                    if (left != null) {
                        Text(left, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** An arrow for [kind]. U-turns turn right, as in India, where Pinpoint is used. */
@Composable
fun TurnArrow(kind: TurnKind, modifier: Modifier = Modifier) {
    val (icon, angle, mirror) = when (kind) {
        TurnKind.LEFT -> Triple(R.drawable.ic_turn_left, 0f, false)
        TurnKind.RIGHT -> Triple(R.drawable.ic_turn_left, 0f, true)
        TurnKind.SLIGHT_LEFT -> Triple(R.drawable.ic_straight, -40f, false)
        TurnKind.SLIGHT_RIGHT -> Triple(R.drawable.ic_straight, 40f, false)
        TurnKind.SHARP_LEFT -> Triple(R.drawable.ic_straight, -135f, false)
        TurnKind.SHARP_RIGHT -> Triple(R.drawable.ic_straight, 135f, false)
        TurnKind.U_TURN -> Triple(R.drawable.ic_u_turn, 0f, true)
        TurnKind.ROUNDABOUT, TurnKind.OTHER -> Triple(R.drawable.ic_directions, 0f, false)
        TurnKind.DESTINATION, TurnKind.DESTINATION_LEFT, TurnKind.DESTINATION_RIGHT -> {
            Icon(Icons.Rounded.Place, contentDescription = null, modifier = modifier)
            return
        }
        TurnKind.STRAIGHT, TurnKind.DEPART -> Triple(R.drawable.ic_straight, 0f, false)
    }
    Icon(
        painterResource(icon),
        contentDescription = null,
        modifier = modifier
            .rotate(angle)
            .graphicsLayer { if (mirror) scaleX = -1f },
    )
}

private fun turnDistance(meters: Int): String {
    val m = meters.coerceAtLeast(0)
    return if (m < 1000) "${((m / 10.0).roundToInt() * 10).coerceAtLeast(10)} m" else String.format("%.1f km", m / 1000.0)
}

@Composable
private fun timeAndDistanceLeft(turn: NavTurnUi): String? {
    val seconds = turn.secondsLeft ?: return null
    val meters = turn.metersLeft ?: return null
    val minutes = (seconds / 60.0).roundToInt().coerceAtLeast(1)
    val time = if (minutes < 60) {
        stringResource(R.string.nav_minutes, minutes)
    } else {
        stringResource(R.string.nav_hours_minutes, minutes / 60, minutes % 60)
    }
    return stringResource(R.string.nav_left, time, turnDistance(meters))
}
