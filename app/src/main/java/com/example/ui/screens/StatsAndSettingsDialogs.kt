package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.auth.SupabaseAuthManager
import com.example.data.BackendConnectionState
import com.example.data.StudioCatalog
import com.example.data.SupabaseConfig
import com.example.ui.StudioUiState
import com.example.update.AppChangelogParser
import com.example.update.AppUpdateStatus
import com.example.update.ChangelogEntry
import com.example.update.ChangelogSource
import com.example.ui.theme.BeerAmber
import com.example.ui.theme.CarbonChip
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.LiveRed
import com.example.ui.theme.StudioBlue
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun StatsDialog(state: StudioUiState, onDismiss: () -> Unit) {
    val totals = state.activitySessions
        .groupBy { it.activityId }
        .mapValues { (_, list) ->
            list.sumOf { ((it.endedAt ?: state.nowMs) - it.startedAt).coerceAtLeast(0L) / 1000L }
        }
        .entries
        .sortedByDescending { it.value }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CarbonElevated,
        title = { Text("📊 Studio Statistics", color = TextPrimary) },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = CarbonChip,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Big-Screen Watch Time", style = MaterialTheme.typography.labelLarge, color = StudioBlue)
                            Text(
                                StudioCatalog.formatDuration(state.roomState.watchTimeSeconds),
                                style = MaterialTheme.typography.headlineSmall,
                                color = TextPrimary,
                            )
                        }
                    }
                }
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatMiniCard("Drinks", "${state.roomState.rafaelDrinks + state.roomState.texasDrinks}", Modifier.weight(1f))
                        StatMiniCard("Water", "${state.roomState.rafaelWater + state.roomState.texasWater}", Modifier.weight(1f))
                        StatMiniCard("Radio Coins", com.example.data.CuntyBetsEngine.formatRadioCoins(state.myCuntyBetsBalanceCents), Modifier.weight(1f))
                    }
                }
                item {
                    Text("Activity Totals", style = MaterialTheme.typography.labelLarge, color = EmeraldLive)
                }
                if (totals.isEmpty()) {
                    item { Text("No activity sessions logged yet.", style = MaterialTheme.typography.bodySmall, color = TextSecondary) }
                } else {
                    items(totals, key = { it.key }) { (actId, secs) ->
                        val act = StudioCatalog.activityOf(actId, state.allRoomStatuses)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("${act.emoji} ${act.label}", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                            Text(StudioCatalog.formatDuration(secs), style = MaterialTheme.typography.labelLarge, color = StudioBlue)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun StatMiniCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = RoundedCornerShape(10.dp), color = CarbonChip) {
        Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        }
    }
}

@Composable
fun SettingsDialog(
    state: StudioUiState,
    onReconnectBackend: () -> Unit,
    onGoogleAuthError: (String) -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit,
    onOpenAppUpdates: () -> Unit = {},
    onOpenWebApp: (String) -> Unit = {},
    onOpenStatusManager: () -> Unit = {},
) {
    val context = LocalContext.current
    val backend = state.backendStatus
    val statusColor = when (backend.state) {
        BackendConnectionState.CONNECTED -> EmeraldLive
        BackendConnectionState.CONNECTING -> StudioBlue
        BackendConnectionState.ERROR -> LiveRed
        else -> BeerAmber
    }
    val updateState = state.appUpdate
    val updateDateFmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }
    val changelogEntries = remember(updateState.changelogHistory) {
        updateState.changelogHistory.ifEmpty {
            StudioCatalog.RELEASE_NOTES.map { note ->
                ChangelogEntry(
                    version = note.version,
                    changes = note.changes,
                    source = ChangelogSource.BUNDLED,
                )
            }
        }
    }
    val normInstalled = remember(updateState.installedVersion) {
        AppChangelogParser.normalizeVersion(updateState.installedVersion)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CarbonElevated,
        title = { Text("Big Dick Radio · v${updateState.installedVersion}", color = TextPrimary) },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    val updateAccent = when (updateState.status) {
                        AppUpdateStatus.UPDATE_AVAILABLE,
                        AppUpdateStatus.DOWNLOADING,
                        -> StudioBlue
                        AppUpdateStatus.READY_TO_INSTALL,
                        AppUpdateStatus.UP_TO_DATE,
                        -> EmeraldLive
                        AppUpdateStatus.NEEDS_INSTALL_PERMISSION -> BeerAmber
                        AppUpdateStatus.ERROR -> LiveRed
                        else -> StudioBlue
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = CarbonChip,
                        border = BorderStroke(1.dp, updateAccent.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("App Updates", style = MaterialTheme.typography.labelLarge, color = updateAccent)
                            Text(
                                text = "Installed: v${updateState.installedVersion} (build ${updateState.installedVersionCode})",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary,
                            )
                            val updateLine = when (updateState.status) {
                                AppUpdateStatus.CHECKING -> "Checking for new APK builds…"
                                AppUpdateStatus.UP_TO_DATE -> "Up to date"
                                AppUpdateStatus.UPDATE_AVAILABLE ->
                                    "Update available: ${updateState.manifest?.displayVersionOrRelease() ?: "New build"}"
                                AppUpdateStatus.DOWNLOADING -> "Downloading update…"
                                AppUpdateStatus.READY_TO_INSTALL -> "Update downloaded and ready to install"
                                AppUpdateStatus.NEEDS_INSTALL_PERMISSION -> "Allow unknown app installs to continue"
                                AppUpdateStatus.ERROR -> updateState.errorMessage ?: "Update check failed"
                                AppUpdateStatus.IDLE -> "Checks automatically for new builds"
                            }
                            Text(
                                text = updateLine,
                                style = MaterialTheme.typography.labelSmall,
                                color = updateAccent,
                            )
                            updateState.lastCheckedAtMs?.let { checkedAt ->
                                Text(
                                    text = "Last checked: ${updateDateFmt.format(Date(checkedAt))}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                )
                            }
                            if (updateState.hasUpdate) {
                                val allChanges = updateState.effectiveIncomingChanges()
                                val previewChanges = allChanges.take(3)
                                if (previewChanges.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "Upcoming changes:",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = StudioBlue,
                                        )
                                        previewChanges.forEach { change ->
                                            Text(
                                                text = "• $change",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextPrimary,
                                            )
                                        }
                                        if (allChanges.size > previewChanges.size) {
                                            Text(
                                                text = "+${allChanges.size - previewChanges.size} more in App Updates",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextSecondary,
                                            )
                                        }
                                    }
                                }
                            }
                            TextButton(
                                onClick = onOpenAppUpdates,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_check_updates_button"),
                            ) {
                                Text(
                                    text = when (updateState.status) {
                                        AppUpdateStatus.READY_TO_INSTALL -> "Install update"
                                        AppUpdateStatus.UPDATE_AVAILABLE,
                                        AppUpdateStatus.NEEDS_INSTALL_PERMISSION,
                                        AppUpdateStatus.DOWNLOADING,
                                        -> "View changelog & update"
                                        else -> "Check for updates"
                                    },
                                    color = updateAccent,
                                )
                            }
                        }
                    }
                }
                item {
                    val statusAccent = if (state.roomStatusesSynced) EmeraldLive else BeerAmber
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = CarbonChip,
                        border = BorderStroke(1.dp, statusAccent.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("Room Statuses", style = MaterialTheme.typography.labelLarge, color = statusAccent)
                            Text(
                                text = "${state.activeRoomStatuses.size} active statuses",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary,
                            )
                            if (!state.roomStatusesSynced) {
                                Text(
                                    text = "Using built-in fallback list until the room_statuses migration is applied in Supabase.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BeerAmber,
                                )
                            }
                            TextButton(
                                onClick = onOpenStatusManager,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_manage_statuses_button"),
                            ) {
                                Text("Manage Statuses", color = statusAccent)
                            }
                        }
                    }
                }
                item {
                    Text("Supabase Sync & Google Sign-In", style = MaterialTheme.typography.labelLarge, color = StudioBlue)
                }
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = CarbonChip,
                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(backend.message, style = MaterialTheme.typography.bodySmall, color = statusColor)
                            Text(
                                "Supabase host: ${SupabaseConfig.supabaseHost}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                            )
                            if (backend.webUrl != null) {
                                Text(
                                    "Radio Web URL: ${backend.webUrl}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextPrimary,
                                )
                                TextButton(
                                    onClick = { onOpenWebApp(backend.webUrl) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_open_web_app_button"),
                                ) {
                                    Text("Open Web App", color = StudioBlue)
                                }
                            } else {
                                Text(
                                    "Not set — configure Radio Web URL in Web Settings or party_state.web_url.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                )
                            }
                            if (backend.userEmail != null) {
                                Text(
                                    "Account: ${backend.userName ?: ""} (${backend.userEmail})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                )
                                val rtLabel = when {
                                    backend.realtimeConnected -> "Supabase Realtime (room:shared): connected"
                                    backend.state == BackendConnectionState.CONNECTED ->
                                        "Supabase Realtime: reconnecting — PostgREST sync active"
                                    else -> "Supabase Realtime: offline / reconnecting"
                                }
                                Text(
                                    rtLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (backend.realtimeConnected) EmeraldLive else BeerAmber,
                                )
                                if (!backend.realtimeConnected && !backend.realtimeNote.isNullOrBlank()) {
                                    Text(
                                        backend.realtimeNote,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(
                                        onClick = onReconnectBackend,
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("backend_reconnect_button"),
                                    ) {
                                        Text("Sync / Reconnect", color = StudioBlue)
                                    }
                                    TextButton(
                                        onClick = onSignOut,
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("backend_signout_button"),
                                    ) {
                                        Text("Sign out", color = LiveRed)
                                    }
                                }
                            } else {
                                Button(
                                    onClick = {
                                        SupabaseAuthManager.launchGoogleSignIn(context).onFailure { err ->
                                            onGoogleAuthError(err.message ?: "Unable to launch Google sign-in.")
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_google_signin_button"),
                                ) {
                                    Text("Sign in with Google")
                                }
                            }
                        }
                    }
                }
                item {
                    Text("Changelog & Release Notes", style = MaterialTheme.typography.labelLarge, color = EmeraldLive)
                }
                items(changelogEntries, key = { "${it.normalizedVersion}_${it.versionCode ?: 0}" }) { entry ->
                    val isInstalled = entry.normalizedVersion == normInstalled ||
                        (updateState.installedVersionCode > 0 && entry.versionCode == updateState.installedVersionCode)
                    ChangelogEntryCard(
                        entry = entry,
                        isInstalled = isInstalled,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Done")
            }
        },
    )
}
