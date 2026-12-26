package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonChip
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.StudioBlue
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.update.ApkUpdateManifest
import com.example.update.AppChangelogParser
import com.example.update.ChangelogEntry
import com.example.update.PostUpdateNotice

@Composable
fun IncomingUpdateChangelogCard(
    manifest: ApkUpdateManifest,
    accent: Color,
    modifier: Modifier = Modifier,
    isLoadingNotes: Boolean = false,
    onRefreshNotes: (() -> Unit)? = null,
) {
    val entries = manifest.changelogEntries
    val directChanges = manifest.displayChanges()
    val hasSpecificNotes = manifest.hasSpecificReleaseNotes()
    val matchedSingleTitle = if (entries.size == 1) {
        entries.first().title?.takeIf { title ->
            title.isNotBlank() &&
                !title.equals(manifest.releaseName, ignoreCase = true) &&
                !title.equals(manifest.displayVersionOrRelease(), ignoreCase = true)
        }
    } else {
        null
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = CarbonChip,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("update_incoming_changelog"),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "What's in this update",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = accent,
            )
            when {
                entries.size > 1 -> {
                    entries.forEach { entry ->
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = entry.displayVersionLabel() + (entry.title?.let { " · $it" }.orEmpty()),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                            )
                            entry.changes.forEach { line ->
                                ChangelogBulletRow(text = line, bulletColor = accent)
                            }
                        }
                    }
                }
                hasSpecificNotes && directChanges.isNotEmpty() -> {
                    matchedSingleTitle?.let { title ->
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                        )
                    }
                    directChanges.forEach { line ->
                        ChangelogBulletRow(text = line, bulletColor = accent)
                    }
                }
                isLoadingNotes -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            color = accent,
                            strokeWidth = 2.dp,
                        )
                        Text(
                            text = "Loading release notes…",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                }
                else -> {
                    Text(
                        text = manifest.message?.takeIf { it.isNotBlank() && !AppChangelogParser.isGenericPlaceholder(it) }
                            ?: "Release notes haven't been published for this build yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    if (onRefreshNotes != null) {
                        TextButton(
                            onClick = onRefreshNotes,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("update_refresh_notes_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh release notes",
                                tint = accent,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Refresh release notes", color = accent)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ChangelogEntryCard(
    entry: ChangelogEntry,
    isInstalled: Boolean,
    modifier: Modifier = Modifier,
) {
    val borderColor = if (isInstalled) EmeraldLive.copy(alpha = 0.5f) else CarbonBorder
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = CarbonChip,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .testTag("changelog_entry_${entry.normalizedVersion}"),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = "Version ${entry.normalizedVersion.ifBlank { entry.version }}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                    )
                    if (isInstalled) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = EmeraldLive.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, EmeraldLive.copy(alpha = 0.55f)),
                        ) {
                            Text(
                                text = "Installed",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldLive,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
                entry.date?.takeIf { it.isNotBlank() }?.let { date ->
                    Text(
                        text = date,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                }
            }
            entry.title?.takeIf { it.isNotBlank() }?.let { title ->
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isInstalled) EmeraldLive else StudioBlue,
                )
            }
            entry.changes.forEach { change ->
                ChangelogBulletRow(
                    text = change,
                    bulletColor = if (isInstalled) EmeraldLive else StudioBlue,
                )
            }
        }
    }
}

@Composable
fun ChangelogHistoryList(
    entries: List<ChangelogEntry>,
    installedVersion: String,
    installedVersionCode: Int,
    sectionTitle: String = "Changelog",
    modifier: Modifier = Modifier,
) {
    if (entries.isEmpty()) return
    val normInstalled = AppChangelogParser.normalizeVersion(installedVersion)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("changelog_history_section"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = sectionTitle,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = EmeraldLive,
        )
        entries.forEach { entry ->
            val isInstalled = entry.normalizedVersion == normInstalled ||
                (installedVersionCode > 0 && entry.versionCode == installedVersionCode)
            ChangelogEntryCard(
                entry = entry,
                isInstalled = isInstalled,
            )
        }
    }
}

@Composable
fun WhatsNewDialog(
    notice: PostUpdateNotice,
    onViewFullChangelog: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CarbonElevated,
        modifier = Modifier.testTag("whats_new_dialog"),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.NewReleases,
                    contentDescription = null,
                    tint = EmeraldLive,
                    modifier = Modifier.size(24.dp),
                )
                Column {
                    Text(
                        text = "Updated to v${notice.currentVersion}",
                        color = TextPrimary,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    if (notice.previousVersion.isNotBlank() && notice.previousVersion != notice.currentVersion) {
                        Text(
                            text = "Upgraded from v${notice.previousVersion}",
                            color = EmeraldLive,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState())
                    .testTag("whats_new_changes_list"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Here's what changed in this update:",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                notice.entries.forEach { entry ->
                    ChangelogEntryCard(
                        entry = entry,
                        isInstalled = entry.normalizedVersion == AppChangelogParser.normalizeVersion(notice.currentVersion),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmeraldLive,
                    contentColor = Color.Black,
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("whats_new_dismiss_button"),
            ) {
                Text("Got it", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onViewFullChangelog,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("whats_new_full_changelog_button"),
            ) {
                Text("Full Changelog", color = StudioBlue)
            }
        },
    )
}

@Composable
private fun ChangelogBulletRow(
    text: String,
    bulletColor: Color,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = "•",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            color = bulletColor,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = TextPrimary,
            modifier = Modifier.weight(1f),
        )
    }
}
