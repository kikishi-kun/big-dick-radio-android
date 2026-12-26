package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.BeerAmber
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonChip
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.LiveRed
import com.example.ui.theme.StudioBlue
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.update.ApkUpdateManifest
import com.example.update.AppUpdateStatus
import com.example.update.AppUpdateUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun AppUpdateHeaderTitle(
    updateState: AppUpdateUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp, horizontal = 2.dp)
            .testTag("top_app_title_header"),
    ) {
        Image(
            painter = painterResource(R.drawable.app_icon_rooster),
            contentDescription = "Big Dick Radio app icon",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(8.dp)),
        )
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = "Big Dick Radio",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = "v${updateState.installedVersion}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.testTag("header_app_version"),
                )
                if (updateState.hasUpdate) {
                    AppUpdateHeaderBadge(
                        updateState = updateState,
                        modifier = Modifier.testTag("header_update_badge"),
                    )
                }
            }
        }
    }
}

@Composable
fun AppUpdateHeaderBadge(
    updateState: AppUpdateUiState,
    modifier: Modifier = Modifier,
) {
    val (accent, label) = when (updateState.status) {
        AppUpdateStatus.READY_TO_INSTALL -> EmeraldLive to "Install"
        AppUpdateStatus.NEEDS_INSTALL_PERMISSION -> BeerAmber to "Allow"
        AppUpdateStatus.DOWNLOADING -> {
            val pct = updateState.downloadProgress?.times(100f)?.roundToInt()
            StudioBlue to if (pct != null) "$pct%" else "DL…"
        }
        else -> StudioBlue to (updateState.manifest?.displayBadgeLabel() ?: "Update")
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = accent.copy(alpha = 0.18f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.7f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            if (updateState.status == AppUpdateStatus.UPDATE_AVAILABLE) {
                Icon(
                    imageVector = Icons.Rounded.ArrowUpward,
                    contentDescription = "Update available",
                    tint = accent,
                    modifier = Modifier.size(10.dp),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .background(accent, CircleShape),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
fun AppUpdateDialog(
    state: AppUpdateUiState,
    onCheckAgain: () -> Unit,
    onDownloadAndInstall: () -> Unit,
    onInstallNow: () -> Unit,
    onOpenInstallSettings: () -> Unit,
    onCancelDownload: () -> Unit,
    onDismiss: () -> Unit,
    onRefreshNotes: (() -> Unit)? = null,
) {
    val dateFmt = remember { SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.getDefault()) }
    val incomingManifest = state.effectiveIncomingManifest()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CarbonElevated,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = null,
                    tint = when (state.status) {
                        AppUpdateStatus.READY_TO_INSTALL -> EmeraldLive
                        AppUpdateStatus.NEEDS_INSTALL_PERMISSION -> BeerAmber
                        AppUpdateStatus.ERROR -> LiveRed
                        else -> StudioBlue
                    },
                )
                Text("App Updates", color = TextPrimary)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 430.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CarbonChip,
                    border = BorderStroke(1.dp, CarbonBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Installed version",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                        )
                        Text(
                            text = "v${state.installedVersion} (build ${state.installedVersionCode})",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                        )
                        state.lastCheckedAtMs?.let { checkedAt ->
                            Text(
                                text = "Last checked: ${dateFmt.format(Date(checkedAt))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                            )
                        }
                    }
                }

                when (state.status) {
                    AppUpdateStatus.CHECKING -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = CarbonChip,
                            border = BorderStroke(1.dp, StudioBlue.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = StudioBlue,
                                    strokeWidth = 2.dp,
                                )
                                Text(
                                    text = "Checking for new APK builds…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary,
                                )
                            }
                        }
                    }

                    AppUpdateStatus.UP_TO_DATE,
                    AppUpdateStatus.IDLE,
                    -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = EmeraldLive.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, EmeraldLive.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = EmeraldLive,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = if (state.status == AppUpdateStatus.UP_TO_DATE) {
                                        "You're running the latest build."
                                    } else {
                                        "Check for the latest Big Dick Radio APK build."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EmeraldLive,
                                )
                            }
                        }
                    }

                    AppUpdateStatus.UPDATE_AVAILABLE -> {
                        incomingManifest?.let { manifest ->
                            ReleaseInfoCard(
                                manifest = manifest,
                                accent = StudioBlue,
                                headerText = "Update available",
                                dateFmt = dateFmt,
                                isLoadingNotes = state.isRefreshingReleaseNotes,
                                onRefreshNotes = onRefreshNotes,
                            )
                        }
                    }

                    AppUpdateStatus.DOWNLOADING -> {
                        incomingManifest?.let { manifest ->
                            ReleaseInfoCard(
                                manifest = manifest,
                                accent = StudioBlue,
                                headerText = "Downloading update…",
                                dateFmt = dateFmt,
                                isLoadingNotes = state.isRefreshingReleaseNotes,
                                onRefreshNotes = null,
                            )
                        }
                        val progress = state.downloadProgress
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (progress != null) {
                                LinearProgressIndicator(
                                    progress = { progress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("update_download_progress"),
                                    color = StudioBlue,
                                    trackColor = CarbonChip,
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("update_download_progress"),
                                    color = StudioBlue,
                                    trackColor = CarbonChip,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                val readMb = state.downloadBytesRead.toDouble() / (1024.0 * 1024.0)
                                val sizeLabel = if (state.downloadTotalBytes > 0L) {
                                    val totalMb = state.downloadTotalBytes.toDouble() / (1024.0 * 1024.0)
                                    String.format(Locale.US, "%.1f / %.1f MB", readMb, totalMb)
                                } else {
                                    String.format(Locale.US, "%.1f MB downloaded", readMb)
                                }
                                Text(sizeLabel, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                progress?.let {
                                    Text(
                                        "${(it * 100f).roundToInt()}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = StudioBlue,
                                    )
                                }
                            }
                        }
                    }

                    AppUpdateStatus.NEEDS_INSTALL_PERMISSION -> {
                        incomingManifest?.let { manifest ->
                            ReleaseInfoCard(
                                manifest = manifest,
                                accent = BeerAmber,
                                headerText = "Permission needed to install",
                                dateFmt = dateFmt,
                                isLoadingNotes = state.isRefreshingReleaseNotes,
                                onRefreshNotes = onRefreshNotes,
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = BeerAmber.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, BeerAmber.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Security,
                                    contentDescription = null,
                                    tint = BeerAmber,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = "Enable \"Install unknown apps\" for Big Dick Radio to finish installing this update. Installation will resume automatically when you return.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BeerAmber,
                                )
                            }
                        }
                    }

                    AppUpdateStatus.READY_TO_INSTALL -> {
                        incomingManifest?.let { manifest ->
                            ReleaseInfoCard(
                                manifest = manifest,
                                accent = EmeraldLive,
                                headerText = "Ready to install",
                                dateFmt = dateFmt,
                                isLoadingNotes = state.isRefreshingReleaseNotes,
                                onRefreshNotes = onRefreshNotes,
                            )
                        }
                        Text(
                            text = "The update APK is downloaded and verified. Tap Install Now to open Android's package installer.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }

                    AppUpdateStatus.ERROR -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = LiveRed.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, LiveRed.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = LiveRed,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = state.errorMessage ?: "Could not check or download the update.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LiveRed,
                                )
                            }
                        }
                    }
                }

                if (state.changelogHistory.isNotEmpty()) {
                    ChangelogHistoryList(
                        entries = state.changelogHistory,
                        installedVersion = state.installedVersion,
                        installedVersionCode = state.installedVersionCode,
                        sectionTitle = if (state.hasUpdate) "Installed Changelog" else "What's New & Changelog",
                    )
                }
            }
        },
        confirmButton = {
            when (state.status) {
                AppUpdateStatus.UPDATE_AVAILABLE -> {
                    Button(
                        onClick = onDownloadAndInstall,
                        colors = ButtonDefaults.buttonColors(containerColor = StudioBlue),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("update_download_install_button"),
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Download & Install")
                    }
                }
                AppUpdateStatus.NEEDS_INSTALL_PERMISSION -> {
                    Button(
                        onClick = onOpenInstallSettings,
                        colors = ButtonDefaults.buttonColors(containerColor = BeerAmber, contentColor = Color.Black),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("update_open_install_settings_button"),
                    ) {
                        Text("Allow & Install")
                    }
                }
                AppUpdateStatus.READY_TO_INSTALL -> {
                    Button(
                        onClick = onInstallNow,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive, contentColor = Color.Black),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("update_install_now_button"),
                    ) {
                        Text("Install Now")
                    }
                }
                AppUpdateStatus.ERROR -> {
                    Button(
                        onClick = if (state.manifest != null) onDownloadAndInstall else onCheckAgain,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("update_retry_button"),
                    ) {
                        Text(if (state.manifest != null) "Retry" else "Check again")
                    }
                }
                AppUpdateStatus.DOWNLOADING -> {
                    TextButton(
                        onClick = onCancelDownload,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("update_cancel_download_button"),
                    ) {
                        Text("Cancel", color = LiveRed)
                    }
                }
                AppUpdateStatus.UP_TO_DATE,
                AppUpdateStatus.IDLE,
                -> {
                    TextButton(
                        onClick = onCheckAgain,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("update_check_again_button"),
                    ) {
                        Text("Check again", color = StudioBlue)
                    }
                }
                AppUpdateStatus.CHECKING -> Unit
            }
        },
        dismissButton = {
            if (state.status != AppUpdateStatus.DOWNLOADING) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(if (state.status == AppUpdateStatus.UPDATE_AVAILABLE) "Later" else "Close")
                }
            }
        },
    )
}

@Composable
private fun ReleaseInfoCard(
    manifest: ApkUpdateManifest,
    accent: Color,
    headerText: String,
    dateFmt: SimpleDateFormat,
    isLoadingNotes: Boolean = false,
    onRefreshNotes: (() -> Unit)? = null,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = headerText,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = accent,
            )
            Text(
                text = manifest.displayVersionOrRelease(),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
            )
            if (!manifest.releaseName.isNullOrBlank() && manifest.releaseName != manifest.displayVersionOrRelease()) {
                Text(
                    text = manifest.releaseName,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary,
                )
            }
            val metaParts = buildList {
                add(manifest.filename)
                manifest.formattedSize()?.let { add(it) }
                manifest.tagName?.takeIf { it.isNotBlank() }?.let { tag ->
                    if (tag != manifest.displayVersionOrRelease()) add("tag: $tag")
                }
            }
            Text(
                text = metaParts.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
            )
            manifest.updatedAtMs?.let { updatedMs ->
                Text(
                    text = "Published: ${dateFmt.format(Date(updatedMs))}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                )
            }
            IncomingUpdateChangelogCard(
                manifest = manifest,
                accent = accent,
                modifier = Modifier.padding(top = 4.dp),
                isLoadingNotes = isLoadingNotes,
                onRefreshNotes = onRefreshNotes,
            )
        }
    }
}
