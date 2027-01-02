package io.github.amandhakar.pinpoint.agent

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.material3.TextButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.clickable
import androidx.annotation.StringRes
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import io.github.amandhakar.pinpoint.BuildConfig
import io.github.amandhakar.pinpoint.R
import io.github.amandhakar.pinpoint.nav.RerouteRecorder
import io.github.amandhakar.pinpoint.ui.PinpointTheme

/** Settings > AI agents: lets agent apps (like Agent Bridge) use Pinpoint's tools. */
class AgentSettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PinpointTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Screen()
                }
            }
        }
    }

    /** The design system's settings screen: short headings over grouped rows. */
    @Composable
    private fun Screen() {
        var on by remember { mutableStateOf(AgentPrefs.toolsOn(this)) }
        Column(
            Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
        ) {
            IconButton(onClick = ::finish) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back))
            }
            Text(
                stringResource(R.string.agent_title),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() },
            )

            Heading(R.string.agent_section_access)
            Group {
                // The whole row turns it on and off, at once.
                SettingRow(
                    title = stringResource(R.string.agent_switch),
                    body = stringResource(R.string.agent_switch_body),
                    modifier = Modifier.toggleable(value = on, role = Role.Switch) {
                        on = it
                        AgentPrefs.setToolsOn(this@AgentSettingsActivity, it)
                    },
                ) {
                    Switch(checked = on, onCheckedChange = null)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingRow(
                    title = stringResource(R.string.agent_apps),
                    body = stringResource(R.string.agent_apps_body),
                    modifier = Modifier.clickable(role = Role.Button) { AgentTools.openAccessSettings(this@AgentSettingsActivity) },
                ) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
                }
            }

            BackgroundLocation()

            Heading(R.string.agent_section_can)
            Group {
                Note(stringResource(R.string.agent_tools_list))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Note(stringResource(R.string.agent_no_prompt))
            }

            About()
        }
    }

    /** Which version this is, and what the phone saw each time Google rerouted. */
    @Composable
    private fun About() {
        Heading(R.string.about_section)
        Group {
            SettingRow(title = stringResource(R.string.about_version)) {
                Text(BuildConfig.VERSION_NAME, style = MaterialTheme.typography.titleMedium)
            }
        }
        Heading(R.string.reroute_heading)
        val lines = remember { RerouteRecorder.read(this).asReversed() }
        Group {
            if (lines.isEmpty()) {
                Note(stringResource(R.string.reroute_none))
            } else {
                Note(stringResource(R.string.reroute_note))
                lines.forEach {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Note(it)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                TextButton(onClick = { copy(lines) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                    Text(stringResource(R.string.reroute_copy))
                }
            }
        }
    }

    private fun copy(lines: List<String>) {
        val text = (listOf("Pinpoint ${BuildConfig.VERSION_NAME}") + lines).joinToString("\n")
        getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Pinpoint reroutes", text))
    }

    /** In the private store build only: lets agents read the location while Pinpoint isn't open. */
    @Composable
    private fun BackgroundLocation() {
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
        Heading(R.string.agent_section_location)
        Group {
            SettingRow(
                title = stringResource(R.string.agent_bg_title),
                body = stringResource(if (always) R.string.agent_bg_on else R.string.agent_bg_off),
            ) {
                Text(
                    stringResource(if (always) R.string.agent_bg_value_always else R.string.agent_bg_value_open),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val foreground = granted(Manifest.permission.ACCESS_FINE_LOCATION) || granted(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (!always && foreground) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                TextButton(
                    onClick = { launcher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                ) {
                    Text(stringResource(R.string.agent_bg_allow))
                }
            }
        }
    }

    @Composable
    private fun Heading(@StringRes text: Int) {
        Text(
            stringResource(text),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 20.dp, bottom = 6.dp).semantics { heading() },
        )
    }

    @Composable
    private fun Group(content: @Composable ColumnScope.() -> Unit) {
        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Column(content = content)
        }
    }

    @Composable
    private fun SettingRow(title: String, modifier: Modifier = Modifier, body: String? = null, end: @Composable () -> Unit) {
        Row(
            modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (body != null) {
                    Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.width(12.dp))
            end()
        }
    }

    @Composable
    private fun Note(text: String) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
        )
    }
}
