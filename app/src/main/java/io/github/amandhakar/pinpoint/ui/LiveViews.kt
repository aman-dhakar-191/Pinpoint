package io.github.amandhakar.pinpoint.ui

import android.text.format.DateFormat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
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
    fun followFriend()
    fun meetHalfway()

    /** Drops a pin where your friend is heading, so you can navigate there too. */
    fun goToFriendPlace()
    fun stopLive()
}

private const val MAX_NAME = 40

@Composable
private fun clockTime(ms: Long): String {
    val context = LocalContext.current
    return remember(ms) { DateFormat.getTimeFormat(context).format(Date(ms)) }
}

/** The card at the top while you're sharing with a friend. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiveCard(live: LiveUi, actions: LiveActions) {
    val until = clockTime(live.expiresAt)
    val friend = live.friendName
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painterResource(R.drawable.ic_group),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    if (live.friendHere && friend != null) stringResource(R.string.live_with, friend)
                    else stringResource(R.string.live_waiting_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(4.dp))
            if (live.friendHere && friend != null) {
                val doing = when (live.friendGoal) {
                    LiveGoal.FOLLOW -> stringResource(R.string.live_friend_following, friend)
                    LiveGoal.MEET -> stringResource(R.string.live_friend_meeting, friend)
                    LiveGoal.PLACE -> live.friendPlaceName?.let { stringResource(R.string.live_friend_heading, friend, it) }
                        ?: stringResource(R.string.live_friend_heading_somewhere, friend)
                    null -> null
                }
                // Announced when it changes, such as your friend starting to follow you.
                doing?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                val updated = live.friendUpdatedAt?.let { clockTime(it) }
                Text(
                    if (updated != null) stringResource(R.string.live_until_updated, until, updated)
                    else stringResource(R.string.live_until, until),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    Modifier.fillMaxWidth().padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(onClick = actions::followFriend) {
                        Icon(painterResource(R.drawable.ic_navigation), contentDescription = null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.live_follow))
                    }
                    OutlinedButton(onClick = actions::meetHalfway) { Text(stringResource(R.string.live_meet_halfway)) }
                    if (live.friendPlace != null) {
                        OutlinedButton(onClick = actions::goToFriendPlace) { Text(stringResource(R.string.live_go_there)) }
                    }
                }
            } else {
                Text(
                    stringResource(R.string.live_waiting_body, ShareCode.pretty(live.code), until),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = actions::stopLive) {
                    Text(stringResource(if (live.isOwner) R.string.live_stop else R.string.live_leave))
                }
                Spacer(Modifier.weight(1f))
                if (live.isOwner) {
                    if (live.friendHere) {
                        TextButton(onClick = actions::shareCode) { Text(stringResource(R.string.live_share_code)) }
                    } else {
                        OutlinedButton(onClick = actions::showQr) {
                            Icon(painterResource(R.drawable.ic_qr_code), contentDescription = null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.show_qr))
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = actions::shareCode) { Text(stringResource(R.string.live_share_code)) }
                    }
                }
            }
        }
    }
}

@Composable
fun LiveDialogs(state: PinpointState, actions: LiveActions) {
    when (val dialog = state.liveDialog) {
        null -> Unit
        LiveDialog.Start -> StartSheet(state, actions)
        is LiveDialog.Join -> JoinDialog(dialog.prefill, state, actions)
        LiveDialog.Qr -> state.live?.let { QrDialog(it.code, actions) }
    }
}

/** Start sharing: one sheet, with a way to join instead for someone who has a code. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StartSheet(state: PinpointState, actions: LiveActions) {
    var name by rememberSaveable { mutableStateOf(state.savedName) }
    var minutes by rememberSaveable { mutableIntStateOf(60) }
    val busy = state.liveBusy
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { !busy })
    ModalBottomSheet(onDismissRequest = actions::closeLiveDialog, sheetState = sheet) {
        Column(
            Modifier
                .fillMaxWidth()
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
    AlertDialog(
        onDismissRequest = { if (!busy) actions.closeLiveDialog() },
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
            TextButton(enabled = !busy, onClick = actions::closeLiveDialog) { Text(stringResource(R.string.cancel)) }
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
    AlertDialog(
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
