package io.github.amandhakar.pinpoint.ui

import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.amandhakar.pinpoint.R
import io.github.amandhakar.pinpoint.live.LiveMode
import io.github.amandhakar.pinpoint.live.ShareCode
import java.util.Date

/** Everything a press about live locations can ask for. MainActivity does the work. */
interface LiveActions {
    fun openLive()
    fun chooseLive(dialog: LiveDialog)
    fun closeLiveDialog()
    fun startSharing(mode: LiveMode, minutes: Int, name: String)
    fun join(code: String)
    fun acceptMeet(name: String)
    fun shareCode()
    fun navigateLive()
    fun stopLive()
}

private const val MAX_NAME = 40

@Composable
private fun clockTime(ms: Long): String {
    val context = LocalContext.current
    return remember(ms) { DateFormat.getTimeFormat(context).format(Date(ms)) }
}

/** The card at the top while you're sharing, following or meeting someone. */
@Composable
fun LiveCard(live: LiveUi, actions: LiveActions) {
    val until = clockTime(live.expiresAt)
    val friend = live.friendName
    val title: String
    val body: String
    val showCode: Boolean
    when {
        live.mode == LiveMode.FOLLOW && live.isOwner -> {
            title = stringResource(R.string.live_sharing_title)
            body = stringResource(R.string.live_sharing_body, until, ShareCode.pretty(live.code))
            showCode = true
        }
        live.mode == LiveMode.FOLLOW -> {
            title = if (friend != null) stringResource(R.string.live_following_title, friend) else stringResource(R.string.live_waiting_location)
            body = stringResource(R.string.live_until, until)
            showCode = false
        }
        friend == null -> {
            title = stringResource(R.string.live_meet_waiting_title)
            body = stringResource(R.string.live_sharing_body, until, ShareCode.pretty(live.code))
            showCode = live.isOwner
        }
        else -> {
            title = stringResource(R.string.live_meet_title, friend)
            body = stringResource(R.string.live_until, until)
            showCode = false
        }
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium)
            live.friendUpdatedAt?.let {
                Text(
                    stringResource(R.string.live_last_update, clockTime(it)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = actions::stopLive) {
                    Text(stringResource(if (live.sharing) R.string.live_stop else R.string.live_leave))
                }
                if (showCode) {
                    Button(onClick = actions::shareCode) { Text(stringResource(R.string.live_share_code)) }
                } else if (live.mode == LiveMode.MEET || !live.isOwner) {
                    Button(onClick = actions::navigateLive, enabled = live.canNavigate) {
                        Text(stringResource(R.string.live_navigate))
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
        LiveDialog.Menu -> MenuDialog(actions)
        is LiveDialog.Share -> ShareDialog(dialog.mode, state, actions)
        is LiveDialog.Join -> JoinDialog(dialog.prefill, state, actions)
        is LiveDialog.ConsentMeet -> ConsentDialog(dialog, state, actions)
    }
}

@Composable
private fun MenuDialog(actions: LiveActions) {
    AlertDialog(
        onDismissRequest = actions::closeLiveDialog,
        title = { Text(stringResource(R.string.live_menu_title)) },
        text = {
            Column {
                MenuRow(R.string.live_menu_share, R.string.live_menu_share_body) {
                    actions.chooseLive(LiveDialog.Share(LiveMode.FOLLOW))
                }
                MenuRow(R.string.live_menu_meet, R.string.live_menu_meet_body) {
                    actions.chooseLive(LiveDialog.Share(LiveMode.MEET))
                }
                MenuRow(R.string.live_menu_join, R.string.live_menu_join_body) {
                    actions.chooseLive(LiveDialog.Join(""))
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = actions::closeLiveDialog) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
private fun MenuRow(title: Int, body: Int, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
    ) {
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShareDialog(mode: LiveMode, state: PinpointState, actions: LiveActions) {
    var name by rememberSaveable { mutableStateOf(state.savedName) }
    var minutes by rememberSaveable { mutableIntStateOf(60) }
    val busy = state.liveBusy
    AlertDialog(
        onDismissRequest = { if (!busy) actions.closeLiveDialog() },
        title = { Text(stringResource(if (mode == LiveMode.FOLLOW) R.string.share_title else R.string.meet_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(if (mode == LiveMode.FOLLOW) R.string.share_body else R.string.meet_body))
                NameField(name) { name = it }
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
                Problem(state)
            }
        },
        confirmButton = {
            Button(
                enabled = !busy && name.isNotBlank(),
                onClick = { actions.startSharing(mode, minutes, name.trim()) },
            ) { Text(stringResource(R.string.share_start)) }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = actions::closeLiveDialog) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
private fun JoinDialog(prefill: String, state: PinpointState, actions: LiveActions) {
    var code by rememberSaveable(prefill) { mutableStateOf(prefill) }
    val busy = state.liveBusy
    AlertDialog(
        onDismissRequest = { if (!busy) actions.closeLiveDialog() },
        title = { Text(stringResource(R.string.join_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.take(80) },
                    label = { Text(stringResource(R.string.join_code)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    modifier = Modifier.fillMaxWidth(),
                )
                Problem(state)
            }
        },
        confirmButton = {
            Button(
                enabled = !busy && ShareCode.normalize(code) != null,
                onClick = { actions.join(code) },
            ) { Text(stringResource(R.string.join)) }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = actions::closeLiveDialog) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
private fun ConsentDialog(dialog: LiveDialog.ConsentMeet, state: PinpointState, actions: LiveActions) {
    var name by rememberSaveable { mutableStateOf(state.savedName) }
    AlertDialog(
        onDismissRequest = actions::closeLiveDialog,
        title = { Text(stringResource(R.string.consent_title, dialog.friendName)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.consent_body, dialog.friendName, clockTime(dialog.expiresAt)))
                NameField(name) { name = it }
                Problem(state)
            }
        },
        confirmButton = {
            Button(enabled = name.isNotBlank(), onClick = { actions.acceptMeet(name.trim()) }) {
                Text(stringResource(R.string.consent_accept))
            }
        },
        dismissButton = {
            TextButton(onClick = actions::closeLiveDialog) { Text(stringResource(R.string.not_now)) }
        },
    )
}

@Composable
private fun NameField(name: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = name,
        onValueChange = { onChange(it.take(MAX_NAME)) },
        label = { Text(stringResource(R.string.your_name)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun Problem(state: PinpointState) {
    state.liveProblem?.let {
        Text(stringResource(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
    }
}
