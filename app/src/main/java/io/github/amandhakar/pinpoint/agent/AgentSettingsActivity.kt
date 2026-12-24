package io.github.amandhakar.pinpoint.agent

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.amandhakar.agenttools.AgentTools
import io.github.amandhakar.pinpoint.R
import io.github.amandhakar.pinpoint.ui.PinpointTheme

/** Settings > AI agents: lets agent apps (like Agent Bridge) use Pinpoint's tools. */
class AgentSettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PinpointTheme {
                Surface(Modifier.fillMaxSize()) {
                    var on by remember { mutableStateOf(AgentPrefs.toolsOn(this)) }
                    Column(
                        Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = ::finish) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back))
                            }
                            Text(stringResource(R.string.agent_title), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                        }
                        // The whole row turns it on and off.
                        Row(
                            Modifier.fillMaxWidth().toggleable(value = on, role = Role.Switch) {
                                on = it
                                AgentPrefs.setToolsOn(this@AgentSettingsActivity, it)
                            },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.agent_switch), style = MaterialTheme.typography.titleMedium)
                                Text(stringResource(R.string.agent_switch_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(Modifier.width(12.dp))
                            Switch(checked = on, onCheckedChange = null)
                        }
                        Text(stringResource(R.string.agent_tools_list), style = MaterialTheme.typography.bodyMedium)
                        BackgroundLocationRow()
                        Text(stringResource(R.string.agent_no_prompt), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedButton(onClick = { AgentTools.openAccessSettings(this@AgentSettingsActivity) }) {
                            Text(stringResource(R.string.agent_apps))
                        }
                    }
                }
            }
        }
    }

    /** In the private store build only: lets agents read the location while Pinpoint isn't open. */
    @androidx.compose.runtime.Composable
    private fun BackgroundLocationRow() {
        val declared = remember {
            Build.VERSION.SDK_INT >= 29 && runCatching {
                packageManager.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS)
                    .requestedPermissions?.contains(Manifest.permission.ACCESS_BACKGROUND_LOCATION) == true
            }.getOrDefault(false)
        }
        if (!declared) return
        fun granted(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
        var always by remember { mutableStateOf(granted(Manifest.permission.ACCESS_BACKGROUND_LOCATION)) }
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { always = it }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.agent_bg_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(if (always) R.string.agent_bg_on else R.string.agent_bg_off),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val foreground = granted(Manifest.permission.ACCESS_FINE_LOCATION) || granted(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (!always && foreground) {
                OutlinedButton(onClick = { launcher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION) }) {
                    Text(stringResource(R.string.agent_bg_allow))
                }
            }
        }
    }
}
