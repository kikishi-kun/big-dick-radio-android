package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ActivitySessionEntity
import com.example.data.FrequentStatusItem
import com.example.data.RoomStatusItem
import com.example.data.RoomUser
import com.example.data.StudioCatalog
import com.example.ui.StudioUiState
import com.example.ui.theme.BeerAmber
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonCard
import com.example.ui.theme.CarbonChip
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.FfxivCyan
import com.example.ui.theme.LiveRed
import com.example.ui.theme.StudioBlue
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Discord-style presence strip shown persistently under the header omnibar.
 * The entire signed-in user card (avatar, name, timer, status) is clickable to open the status sheet.
 */
@Composable
fun DiscordPresenceBar(
    state: StudioUiState,
    onOpenMyStatusSheet: () -> Unit,
    onOpenOtherStatusSheet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val me = state.activeUser
    val other = me.other()
    val mySession = state.myActiveSession
    val otherSession = state.otherActiveSession
    val catalog = state.allRoomStatuses

    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag("discord_presence_bar"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PresenceCard(
            user = me,
            displayName = state.displayNameOf(me),
            isMe = true,
            session = mySession,
            catalog = catalog,
            nowMs = state.nowMs,
            onClick = onOpenMyStatusSheet,
            modifier = Modifier
                .weight(1f)
                .testTag("my_user_status_card"),
        )
        PresenceCard(
            user = other,
            displayName = state.displayNameOf(other),
            isMe = false,
            session = otherSession,
            catalog = catalog,
            nowMs = state.nowMs,
            onClick = if (otherSession != null) onOpenOtherStatusSheet else null,
            modifier = Modifier
                .weight(1f)
                .testTag("other_user_status_card"),
        )
    }
}

@Composable
private fun PresenceCard(
    user: RoomUser,
    displayName: String,
    isMe: Boolean,
    session: ActivitySessionEntity?,
    catalog: List<RoomStatusItem>,
    nowMs: Long,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val activity = session?.let { StudioCatalog.activityOf(it.activityId, catalog) }
    val isBigDick = session?.activityId == "big_dick" || session?.activityId == "locked_in"
    val isFfxiv = session?.activityId?.startsWith("ffxiv_") == true
    val elapsedSec = session?.let { ((nowMs - it.startedAt) / 1000L).coerceAtLeast(0L) } ?: 0L

    val borderColor = when {
        isBigDick -> BeerAmber.copy(alpha = 0.65f)
        isFfxiv -> FfxivCyan.copy(alpha = 0.65f)
        isMe -> StudioBlue.copy(alpha = 0.45f)
        else -> CarbonBorder
    }
    val containerColor = when {
        isBigDick -> BeerAmber.copy(alpha = 0.12f)
        isFfxiv -> FfxivCyan.copy(alpha = 0.10f)
        else -> CarbonCard
    }
    val statusColor = when {
        isBigDick -> BeerAmber
        isFfxiv -> FfxivCyan
        activity != null -> TextPrimary
        else -> TextSecondary
    }

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(contentAlignment = Alignment.BottomEnd) {
                UserBadgeAvatar(user = user, size = 30.dp)
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(CarbonCard)
                        .padding(1.5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (activity != null) LiveRed else EmeraldLive),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (session != null) {
                        Text(
                            text = StudioCatalog.formatCompactClock(elapsedSec),
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                isBigDick -> BeerAmber
                                isFfxiv -> FfxivCyan
                                else -> TextSecondary
                            },
                            fontSize = 10.sp,
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = when {
                            activity != null -> "${activity.emoji} ${activity.label}"
                            isMe -> "+ Set a status…"
                            else -> "In room"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (isMe) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Change status",
                            tint = TextSecondary,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscordStatusPickerSheet(
    state: StudioUiState,
    onSelectStatus: (String) -> Unit,
    onClearStatus: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenStatusManager: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CarbonElevated,
        contentColor = TextPrimary,
    ) {
        StatusPickerSheetContent(
            allStatuses = state.allRoomStatuses,
            frequentStatuses = state.frequentStatuses,
            currentSession = state.myActiveSession,
            nowMs = state.nowMs,
            onSelectStatus = { id ->
                onSelectStatus(id)
                onDismiss()
            },
            onClearStatus = {
                onClearStatus()
                onDismiss()
            },
            onOpenStats = {
                onDismiss()
                onOpenStats()
            },
            onOpenStatusManager = {
                onDismiss()
                onOpenStatusManager()
            },
        )
    }
}

@Composable
internal fun StatusPickerSheetContent(
    allStatuses: List<RoomStatusItem>,
    frequentStatuses: List<FrequentStatusItem>,
    currentSession: ActivitySessionEntity?,
    nowMs: Long,
    onSelectStatus: (String) -> Unit,
    onClearStatus: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenStatusManager: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val trimmed = query.trim()
    val groups = remember(allStatuses) { StudioCatalog.groupRoomStatuses(allStatuses) }
    val filtered = remember(allStatuses, trimmed) { StudioCatalog.filterRoomStatuses(allStatuses, trimmed) }
    val exactMatch = remember(allStatuses, trimmed) { StudioCatalog.findExactStatusMatch(allStatuses, trimmed) }
    val showCustomOption = trimmed.isNotEmpty() && exactMatch == null

    val currentActivity = currentSession?.let { StudioCatalog.activityOf(it.activityId, allStatuses) }
    val currentElapsedSec = currentSession?.let { ((nowMs - it.startedAt) / 1000L).coerceAtLeast(0L) } ?: 0L
    val currentIsBigDick = currentSession?.activityId == "big_dick" || currentSession?.activityId == "locked_in"
    val currentIsFfxiv = currentSession?.activityId?.startsWith("ffxiv_") == true

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Timer, contentDescription = null, tint = StudioBlue, modifier = Modifier.size(20.dp))
                Text("What are you up to?", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenStats, modifier = Modifier.testTag("status_sheet_stats_button")) {
                    Icon(Icons.Rounded.BarChart, contentDescription = "Statistics", tint = TextSecondary)
                }
                IconButton(onClick = onOpenStatusManager, modifier = Modifier.testTag("status_sheet_manage_button")) {
                    Icon(Icons.Rounded.Tune, contentDescription = "Manage statuses", tint = TextSecondary)
                }
            }
        }

        // Current status summary
        if (currentSession != null && currentActivity != null) {
            val accent = when {
                currentIsBigDick -> BeerAmber
                currentIsFfxiv -> FfxivCyan
                else -> StudioBlue
            }
            val commentary = StudioCatalog.statusCommentary(currentSession.activityId, currentElapsedSec)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = accent.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${currentActivity.emoji} ${currentActivity.label}",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = StudioCatalog.formatFullClock(currentElapsedSec),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = accent,
                            )
                        }
                        TextButton(
                            onClick = onClearStatus,
                            modifier = Modifier.testTag("clear_status_button"),
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, tint = LiveRed, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Clear", color = LiveRed)
                        }
                    }
                    if (commentary != null) {
                        Text(
                            text = "${commentary.emoji} ${commentary.line}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                }
            }
        }

        // Search bar / custom status input
        OutlinedTextField(
            value = query,
            onValueChange = { if (it.length <= StudioCatalog.CUSTOM_ACTIVITY_MAX) query = it },
            placeholder = { Text("Search statuses or type your own…") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = TextSecondary) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = TextSecondary)
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(
                onDone = {
                    if (trimmed.isNotEmpty()) {
                        val target = when {
                            filtered.isEmpty() -> trimmed
                            exactMatch != null -> exactMatch.id
                            else -> trimmed
                        }
                        onSelectStatus(target)
                    }
                },
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("status_search_input"),
            shape = RoundedCornerShape(14.dp),
        )

        if (trimmed.isNotEmpty()) {
            // Search results mode
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (filtered.isEmpty()) {
                    item {
                        CustomStatusOptionCard(
                            text = "✨ Set custom status “$trimmed”",
                            onClick = { onSelectStatus(trimmed) },
                            emphasized = true,
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { status ->
                        StatusPickerRow(
                            emoji = status.emoji,
                            label = status.label,
                            groupBadge = status.groupLabel,
                            selected = currentSession?.activityId == status.id,
                            accent = when {
                                status.id == "big_dick" -> BeerAmber
                                status.id.startsWith("ffxiv_") -> FfxivCyan
                                else -> StudioBlue
                            },
                            onClick = { onSelectStatus(status.id) },
                        )
                    }
                    if (showCustomOption) {
                        item {
                            Spacer(Modifier.height(4.dp))
                            CustomStatusOptionCard(
                                text = "✨ Set “$trimmed” as custom status",
                                onClick = { onSelectStatus(trimmed) },
                                emphasized = false,
                            )
                        }
                    }
                }
            }
        } else {
            // Most used + grouped catalog mode
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (frequentStatuses.isNotEmpty()) {
                    item(key = "most_used_section") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("most_used_statuses_section"),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocalFireDepartment,
                                    contentDescription = null,
                                    tint = BeerAmber,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = "MOST USED",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = TextSecondary,
                                )
                            }
                            frequentStatuses.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    pair.forEach { freq ->
                                        val isActive = currentSession?.activityId == freq.id
                                        Surface(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable { onSelectStatus(freq.id) },
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (isActive) StudioBlue.copy(alpha = 0.18f) else CarbonChip,
                                            border = BorderStroke(
                                                1.dp,
                                                if (isActive) StudioBlue else CarbonBorder,
                                            ),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Text(freq.emoji, fontSize = 15.sp)
                                                Text(
                                                    text = freq.label,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.Medium,
                                                    color = if (isActive) StudioBlue else TextPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                Text(
                                                    text = "${freq.sessions}×",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = TextSecondary,
                                                )
                                            }
                                        }
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                if (groups.isEmpty()) {
                    item {
                        Text(
                            text = "No saved statuses yet. Type anything above or add some in Manage Statuses.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    }
                } else {
                    groups.forEach { group ->
                        item(key = "group_${group.label}") {
                            Text(
                                text = group.label.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = TextSecondary,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                        items(group.statuses, key = { it.id }) { status ->
                            StatusPickerRow(
                                emoji = status.emoji,
                                label = status.label,
                                groupBadge = null,
                                selected = currentSession?.activityId == status.id,
                                accent = when {
                                    status.id == "big_dick" -> BeerAmber
                                    status.id.startsWith("ffxiv_") -> FfxivCyan
                                    else -> StudioBlue
                                },
                                onClick = { onSelectStatus(status.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomStatusOptionCard(
    text: String,
    onClick: () -> Unit,
    emphasized: Boolean,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("custom_status_button"),
        shape = RoundedCornerShape(12.dp),
        color = StudioBlue.copy(alpha = if (emphasized) 0.2f else 0.12f),
        border = BorderStroke(1.dp, StudioBlue.copy(alpha = if (emphasized) 0.8f else 0.5f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text("Set", style = MaterialTheme.typography.labelLarge, color = StudioBlue)
        }
    }
}

@Composable
private fun StatusPickerRow(
    emoji: String,
    label: String,
    groupBadge: String?,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) accent.copy(alpha = 0.16f) else CarbonChip,
        border = if (selected) BorderStroke(1.dp, accent.copy(alpha = 0.55f)) else null,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(emoji, fontSize = 16.sp)
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) accent else TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (groupBadge != null) {
                Text(
                    text = groupBadge,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                )
            }
            if (selected) {
                Icon(Icons.Rounded.Check, contentDescription = "Active", tint = accent, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemberStatusBottomSheet(
    user: RoomUser,
    displayName: String,
    session: ActivitySessionEntity,
    catalog: List<RoomStatusItem>,
    nowMs: Long,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val activity = StudioCatalog.activityOf(session.activityId, catalog)
    val elapsedSec = ((nowMs - session.startedAt) / 1000L).coerceAtLeast(0L)
    val isBigDick = session.activityId == "big_dick" || session.activityId == "locked_in"
    val isFfxiv = session.activityId.startsWith("ffxiv_")
    val accent = when {
        isBigDick -> BeerAmber
        isFfxiv -> FfxivCyan
        else -> StudioBlue
    }
    val commentary = StudioCatalog.statusCommentary(session.activityId, elapsedSec)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CarbonElevated,
        contentColor = TextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                UserBadgeAvatar(user = user, size = 44.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(displayName, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text(
                        text = "${activity.emoji} ${activity.label}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = accent,
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = CarbonChip,
                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = StudioCatalog.formatFullClock(elapsedSec),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                    )
                    if (commentary != null) {
                        Text(
                            text = "${commentary.emoji} ${commentary.line}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusManagerSheet(
    state: StudioUiState,
    onAddStatus: (label: String, emoji: String, groupLabel: String) -> Unit,
    onUpdateStatus: (id: String, label: String, emoji: String, groupLabel: String) -> Unit,
    onRemoveStatus: (id: String) -> Unit,
    onRestoreStatus: (id: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CarbonElevated,
        contentColor = TextPrimary,
    ) {
        StatusManagerSheetContent(
            allStatuses = state.allRoomStatuses,
            roomStatusesSynced = state.roomStatusesSynced,
            canEdit = state.isIdentityVerified && state.roomStatusesSynced,
            onAddStatus = onAddStatus,
            onUpdateStatus = onUpdateStatus,
            onRemoveStatus = onRemoveStatus,
            onRestoreStatus = onRestoreStatus,
            onClose = onDismiss,
        )
    }
}

@Composable
internal fun StatusManagerSheetContent(
    allStatuses: List<RoomStatusItem>,
    roomStatusesSynced: Boolean,
    canEdit: Boolean,
    onAddStatus: (label: String, emoji: String, groupLabel: String) -> Unit,
    onUpdateStatus: (id: String, label: String, emoji: String, groupLabel: String) -> Unit,
    onRemoveStatus: (id: String) -> Unit,
    onRestoreStatus: (id: String) -> Unit,
    onClose: () -> Unit,
) {
    val activeStatuses = remember(allStatuses) { allStatuses.filter { !it.removed } }
    val removedStatuses = remember(allStatuses) { allStatuses.filter { it.removed } }
    val categories = remember(activeStatuses) {
        activeStatuses.map { it.groupLabel.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
    }

    var newEmoji by remember { mutableStateOf("✨") }
    var newLabel by remember { mutableStateOf("") }
    var newGroup by remember { mutableStateOf("Custom") }

    var filterText by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var showRemoved by remember { mutableStateOf(false) }

    var editingId by remember { mutableStateOf<String?>(null) }
    var editEmoji by remember { mutableStateOf("") }
    var editLabel by remember { mutableStateOf("") }
    var editGroup by remember { mutableStateOf("") }

    val visibleStatuses = remember(activeStatuses, filterText, selectedCategory) {
        val matched = StudioCatalog.filterRoomStatuses(activeStatuses, filterText)
        if (selectedCategory == null) matched else matched.filter { it.groupLabel == selectedCategory }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text("Manage Room Statuses", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text(
                    text = "${activeStatuses.size} active statuses · synced with Supabase",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                )
            }
            TextButton(onClick = onClose) { Text("Done") }
        }

        // Single scrollable list under pinned header so form, filters, and statuses work on small screens & with IME open
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .testTag("status_manager_list"),
            contentPadding = PaddingValues(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!roomStatusesSynced) {
                item(key = "sync_warning") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = BeerAmber.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, BeerAmber.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Warning, contentDescription = null, tint = BeerAmber, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Database table room_statuses is not synced yet. Apply 20260104000000_add_room_statuses.sql in Supabase to edit statuses.",
                                style = MaterialTheme.typography.bodySmall,
                                color = BeerAmber,
                            )
                        }
                    }
                }
            }

            // Add form
            item(key = "add_form") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = CarbonCard,
                    border = BorderStroke(1.dp, CarbonBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = newEmoji,
                                onValueChange = { if (it.length <= 16) newEmoji = it },
                                singleLine = true,
                                enabled = canEdit,
                                label = { Text("Icon") },
                                modifier = Modifier
                                    .width(64.dp)
                                    .testTag("status_manager_new_emoji"),
                            )
                            OutlinedTextField(
                                value = newLabel,
                                onValueChange = { if (it.length <= StudioCatalog.CUSTOM_ACTIVITY_MAX) newLabel = it },
                                singleLine = true,
                                enabled = canEdit,
                                label = { Text("New status label") },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("status_manager_new_label"),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = newGroup,
                                onValueChange = { if (it.length <= 40) newGroup = it },
                                singleLine = true,
                                enabled = canEdit,
                                label = { Text("Category") },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("status_manager_new_group"),
                            )
                            Button(
                                onClick = {
                                    onAddStatus(newLabel, newEmoji, newGroup)
                                    newLabel = ""
                                    newEmoji = "✨"
                                },
                                enabled = canEdit && newLabel.trim().isNotEmpty(),
                                modifier = Modifier.testTag("status_manager_add_button"),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add")
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            StudioCatalog.QUICK_STATUS_EMOJIS.forEach { emoji ->
                                val picked = newEmoji == emoji
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .then(if (canEdit) Modifier.clickable { newEmoji = emoji } else Modifier),
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (picked) StudioBlue.copy(alpha = 0.25f) else CarbonChip,
                                    border = if (picked) BorderStroke(1.dp, StudioBlue) else null,
                                ) {
                                    Text(emoji, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Filter bar
            item(key = "filter_bar") {
                OutlinedTextField(
                    value = filterText,
                    onValueChange = { filterText = it },
                    placeholder = { Text("Filter statuses…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = TextSecondary) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("status_manager_filter_input"),
                )
            }

            item(key = "category_chips") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All") },
                    )
                    categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                            label = { Text(cat) },
                        )
                    }
                }
            }

            // Active statuses list
            if (visibleStatuses.isEmpty()) {
                item {
                    Text(
                        text = "No statuses match your filter.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            } else {
                items(visibleStatuses, key = { it.id }) { status ->
                    if (editingId == status.id) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = CarbonChip,
                            border = BorderStroke(1.dp, StudioBlue.copy(alpha = 0.7f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedTextField(
                                        value = editEmoji,
                                        onValueChange = { if (it.length <= 16) editEmoji = it },
                                        singleLine = true,
                                        label = { Text("Icon") },
                                        modifier = Modifier
                                            .width(64.dp)
                                            .testTag("status_edit_emoji"),
                                    )
                                    OutlinedTextField(
                                        value = editLabel,
                                        onValueChange = { if (it.length <= StudioCatalog.CUSTOM_ACTIVITY_MAX) editLabel = it },
                                        singleLine = true,
                                        label = { Text("Label") },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("status_edit_label"),
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    OutlinedTextField(
                                        value = editGroup,
                                        onValueChange = { if (it.length <= 40) editGroup = it },
                                        singleLine = true,
                                        label = { Text("Category") },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("status_edit_group"),
                                    )
                                    IconButton(
                                        onClick = {
                                            onUpdateStatus(status.id, editLabel, editEmoji, editGroup)
                                            editingId = null
                                        },
                                        enabled = canEdit && editLabel.trim().isNotEmpty(),
                                        modifier = Modifier.testTag("save_status_${status.id}"),
                                    ) {
                                        Icon(Icons.Rounded.Check, contentDescription = "Save ${status.label}", tint = StudioBlue)
                                    }
                                    IconButton(onClick = { editingId = null }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Cancel edit", tint = TextSecondary)
                                    }
                                }
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = CarbonChip,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(status.emoji, fontSize = 15.sp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = status.label,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = status.groupLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary,
                                        fontSize = 10.sp,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        editingId = status.id
                                        editEmoji = status.emoji
                                        editLabel = status.label
                                        editGroup = status.groupLabel
                                    },
                                    enabled = canEdit,
                                    modifier = Modifier.testTag("edit_status_${status.id}"),
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit ${status.label}", tint = TextSecondary, modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onRemoveStatus(status.id) },
                                    enabled = canEdit,
                                    modifier = Modifier.testTag("remove_status_${status.id}"),
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove ${status.label}", tint = LiveRed, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }

            if (removedStatuses.isNotEmpty()) {
                item(key = "removed_header") {
                    HorizontalDivider(color = CarbonBorder, modifier = Modifier.padding(vertical = 4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showRemoved = !showRemoved }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = if (showRemoved) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Removed statuses (${removedStatuses.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextSecondary,
                        )
                    }
                }
                if (showRemoved) {
                    items(removedStatuses, key = { "removed_${it.id}" }) { status ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = CarbonCard,
                            border = BorderStroke(1.dp, CarbonBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(status.emoji, fontSize = 14.sp)
                                Text(
                                    text = status.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    textDecoration = TextDecoration.LineThrough,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = { onRestoreStatus(status.id) },
                                    enabled = canEdit,
                                    modifier = Modifier.testTag("restore_status_${status.id}"),
                                ) {
                                    Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Restore")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
