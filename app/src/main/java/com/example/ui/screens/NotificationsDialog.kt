package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.notifications.BackgroundMonitorMode
import com.example.notifications.BackgroundSyncStatus
import com.example.notifications.NotificationKind
import com.example.notifications.NotificationLogEntry
import com.example.notifications.NotificationSettings
import com.example.ui.theme.BeerAmber
import com.example.ui.theme.CarbonBorder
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
fun NotificationsDialog(
    settings: NotificationSettings,
    inbox: List<NotificationLogEntry>,
    backgroundStatus: BackgroundSyncStatus,
    hasOsPermission: Boolean,
    nowMs: Long,
    onRequestPermission: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onUpdateSettings: (NotificationSettings) -> Unit,
    onToggleKind: (NotificationKind, Boolean) -> Unit,
    onMuteForMinutes: (Int?) -> Unit,
    onMarkAllRead: () -> Unit,
    onClearInbox: () -> Unit,
    onSendTestAlert: () -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val isMuted = settings.mutedUntilMs > nowMs
    val unreadCount = inbox.count { !it.isRead }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CarbonElevated,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Notifications", color = TextPrimary)
                if (unreadCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = LiveRed.copy(alpha = 0.2f),
                        border = BorderStroke(1.dp, LiveRed.copy(alpha = 0.6f)),
                    ) {
                        Text(
                            text = "$unreadCount new",
                            style = MaterialTheme.typography.labelSmall,
                            color = LiveRed,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = CarbonChip,
                    contentColor = StudioBlue,
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        modifier = Modifier.testTag("notif_tab_settings"),
                        text = { Text("Alerts & Spam") },
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = {
                            selectedTab = 1
                            onMarkAllRead()
                        },
                        modifier = Modifier.testTag("notif_tab_inbox"),
                        text = { Text("Inbox (${inbox.size})") },
                    )
                }

                if (selectedTab == 0) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 400.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (!hasOsPermission) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = BeerAmber.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, BeerAmber.copy(alpha = 0.55f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = "Allow Android notifications so alerts pop up outside the app.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = BeerAmber,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Button(
                                            onClick = onRequestPermission,
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("notif_grant_permission_button"),
                                        ) {
                                            Text("Allow")
                                        }
                                    }
                                }
                            }
                        }

                        // Master switch & Quick mute
                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = CarbonChip,
                                border = BorderStroke(1.dp, CarbonBorder),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                "Push notifications",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = TextPrimary,
                                            )
                                            Text(
                                                when {
                                                    !settings.masterEnabled -> "Paused — no alerts will fire"
                                                    isMuted -> {
                                                        val minsLeft = ((settings.mutedUntilMs - nowMs) / 60_000L).coerceAtLeast(1L)
                                                        "Snoozed for ${minsLeft}m"
                                                    }
                                                    settings.isQuietHourNow(nowMs) -> "Quiet hours active (${settings.quietStartHour}:00–${settings.quietEndHour}:00)"
                                                    else -> "Active with anti-spam protection"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (!settings.masterEnabled || isMuted) BeerAmber else EmeraldLive,
                                            )
                                        }
                                        Switch(
                                            checked = settings.masterEnabled,
                                            onCheckedChange = {
                                                onUpdateSettings(settings.copy(masterEnabled = it))
                                                if (it && !hasOsPermission) onRequestPermission()
                                            },
                                            modifier = Modifier.testTag("notif_master_switch"),
                                            colors = SwitchDefaults.colors(checkedThumbColor = EmeraldLive),
                                        )
                                    }

                                    Text("Quick snooze", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        val presets = listOf(null to "Active", 30 to "30m", 60 to "1h", 240 to "4h")
                                        items(presets) { (mins, label) ->
                                            val selected = (mins == null && !isMuted) ||
                                                (mins != null && isMuted && kotlin.math.abs((settings.mutedUntilMs - nowMs) / 60_000L - mins) < 20)
                                            FilterChip(
                                                selected = selected,
                                                onClick = { onMuteForMinutes(mins) },
                                                label = { Text(label) },
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("notif_snooze_${mins ?: "off"}"),
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = BeerAmber.copy(alpha = 0.22f),
                                                    selectedLabelColor = BeerAmber,
                                                ),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Background execution & closed-app push delivery card
                        item {
                            val bgActive = settings.masterEnabled && settings.backgroundEnabled && hasOsPermission
                            val statusColor = when {
                                !settings.masterEnabled || !settings.backgroundEnabled -> BeerAmber
                                !hasOsPermission -> BeerAmber
                                backgroundStatus.mode == BackgroundMonitorMode.CONNECTED_WS ||
                                    backgroundStatus.mode == BackgroundMonitorMode.STANDBY_FOREGROUND ||
                                    backgroundStatus.mode == BackgroundMonitorMode.POLLING_REST -> EmeraldLive
                                backgroundStatus.mode == BackgroundMonitorMode.WORKMANAGER_ONLY -> StudioBlue
                                else -> TextSecondary
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = CarbonChip,
                                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                "Run in background",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = TextPrimary,
                                            )
                                            Text(
                                                when {
                                                    !settings.masterEnabled -> "Paused with push notifications"
                                                    !settings.backgroundEnabled -> "Off — alerts only arrive while app is open"
                                                    !hasOsPermission -> "Allow notifications to keep alerts running"
                                                    else -> backgroundStatus.detail
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = statusColor,
                                            )
                                        }
                                        Switch(
                                            checked = settings.backgroundEnabled,
                                            onCheckedChange = { enabled ->
                                                onUpdateSettings(settings.copy(backgroundEnabled = enabled))
                                                if (enabled && !hasOsPermission) onRequestPermission()
                                            },
                                            modifier = Modifier.testTag("notif_background_switch"),
                                            colors = SwitchDefaults.colors(checkedThumbColor = EmeraldLive),
                                        )
                                    }
                                    Text(
                                        buildString {
                                            append("Keeps a lightweight connection + 15m fallback checks so alerts arrive after you close the app or reboot.")
                                            if (backgroundStatus.fcmTokenReady) {
                                                append(" Firebase push ready.")
                                            }
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary,
                                    )
                                    if (bgActive) {
                                        OutlinedButton(
                                            onClick = onOpenBatterySettings,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("notif_battery_settings_button"),
                                        ) {
                                            Text("Battery optimization settings", color = StudioBlue)
                                        }
                                    }
                                }
                            }
                        }

                        // Per-kind toggles
                        item {
                            Text(
                                "Alert kinds",
                                style = MaterialTheme.typography.labelLarge,
                                color = StudioBlue,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }

                        items(NotificationKind.entries, key = { it.id }) { kind ->
                            val enabled = settings.isKindEnabled(kind)
                            val isSoundboard = kind == NotificationKind.SOUNDBOARD_ALERTS
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = CarbonChip,
                                border = if (isSoundboard && !enabled) {
                                    BorderStroke(1.dp, CarbonBorder)
                                } else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onToggleKind(kind, !enabled)
                                        if (!enabled && !hasOsPermission) onRequestPermission()
                                    }
                                    .testTag("notif_kind_${kind.id}"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(kind.emoji, style = MaterialTheme.typography.titleMedium)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = kind.title,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                            color = if (enabled) TextPrimary else TextSecondary,
                                        )
                                        Text(
                                            text = kind.subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isSoundboard && !enabled) BeerAmber else TextSecondary,
                                        )
                                    }
                                    Switch(
                                        checked = enabled,
                                        onCheckedChange = { next ->
                                            onToggleKind(kind, next)
                                            if (next && !hasOsPermission) onRequestPermission()
                                        },
                                        modifier = Modifier.testTag("notif_switch_${kind.id}"),
                                    )
                                }
                            }
                        }

                        // Anti-spam section
                        item {
                            HorizontalDivider(color = CarbonBorder, modifier = Modifier.padding(vertical = 4.dp))
                            Text(
                                "Anti-spam protection",
                                style = MaterialTheme.typography.labelLarge,
                                color = EmeraldLive,
                            )
                        }

                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = CarbonChip,
                                border = BorderStroke(1.dp, EmeraldLive.copy(alpha = 0.3f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        "Cooldown per kind (prevents rapid buzzes)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary,
                                    )
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        items(listOf(5, 15, 30, 60, 120)) { sec ->
                                            FilterChip(
                                                selected = settings.cooldownSeconds == sec,
                                                onClick = { onUpdateSettings(settings.copy(cooldownSeconds = sec)) },
                                                label = { Text(if (sec >= 60) "${sec / 60}m" else "${sec}s") },
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("notif_cooldown_$sec"),
                                            )
                                        }
                                    }

                                    Text(
                                        "Hourly cap per kind",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary,
                                    )
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        items(listOf(5, 12, 20, 30)) { cap ->
                                            FilterChip(
                                                selected = settings.maxPerHourPerKind == cap,
                                                onClick = { onUpdateSettings(settings.copy(maxPerHourPerKind = cap)) },
                                                label = { Text("$cap/hr") },
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("notif_cap_$cap"),
                                            )
                                        }
                                    }

                                    AntiSpamSwitchRow(
                                        title = "Ignore my own actions",
                                        subtitle = "Don't alert for your own messages, cheers, or picks",
                                        checked = settings.ignoreOwnActions,
                                        tag = "notif_ignore_own_switch",
                                        onToggle = { onUpdateSettings(settings.copy(ignoreOwnActions = it)) },
                                    )
                                    AntiSpamSwitchRow(
                                        title = "Bundle burst alerts",
                                        subtitle = "Replace in place per kind instead of stacking",
                                        checked = settings.bundleBursts,
                                        tag = "notif_bundle_switch",
                                        onToggle = { onUpdateSettings(settings.copy(bundleBursts = it)) },
                                    )
                                    AntiSpamSwitchRow(
                                        title = "Quiet hours (${settings.quietStartHour}:00–${settings.quietEndHour}:00)",
                                        subtitle = "Log alerts silently into Inbox during sleep window",
                                        checked = settings.quietHoursEnabled,
                                        tag = "notif_quiet_hours_switch",
                                        onToggle = { onUpdateSettings(settings.copy(quietHoursEnabled = it)) },
                                    )

                                    Text(
                                        "• Soundboard alerts keep a 30s+ minimum cooldown even when enabled.\n• Initial room load never blasts old history.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary,
                                    )
                                }
                            }
                        }

                        item {
                            TextButton(
                                onClick = {
                                    if (!hasOsPermission) onRequestPermission()
                                    onSendTestAlert()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("notif_test_button"),
                            ) {
                                Text("Send test notification", color = StudioBlue)
                            }
                        }
                    }
                } else {
                    if (inbox.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = CarbonChip,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                "No room alerts yet. Live changes from the web room will appear here.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    } else {
                        val fmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                TextButton(
                                    onClick = onClearInbox,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("notif_clear_inbox_button"),
                                ) {
                                    Text("Clear inbox", color = LiveRed)
                                }
                            }
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 360.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                items(inbox, key = { it.id }) { entry ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = CarbonChip,
                                        border = if (entry.suppressedReason != null) {
                                            BorderStroke(1.dp, BeerAmber.copy(alpha = 0.35f))
                                        } else null,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.Top,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(entry.kind.emoji, style = MaterialTheme.typography.titleMedium)
                                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                ) {
                                                    Text(
                                                        entry.title,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = TextPrimary,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(
                                                        fmt.format(Date(entry.timestampMs)),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = TextSecondary,
                                                    )
                                                }
                                                Text(
                                                    entry.body,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = TextSecondary,
                                                )
                                                if (entry.suppressedReason != null) {
                                                    Text(
                                                        "Quiet/anti-spam: ${entry.suppressedReason}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = BeerAmber,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Done")
            }
        },
    )
}

@Composable
private fun AntiSpamSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    tag: String,
    onToggle: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle(!checked) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onToggle,
            modifier = Modifier.testTag(tag),
        )
    }
}
