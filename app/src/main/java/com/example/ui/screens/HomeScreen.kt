package com.example.ui.screens

import android.content.Intent
import android.graphics.Rect as AndroidRect
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.example.R
import com.example.audio.SoundboardCatalog
import com.example.audio.SoundboardKind
import com.example.audio.SoundboardPlaybackState
import com.example.data.QueueItemEntity
import com.example.data.RoomUser
import com.example.data.StudioCatalog
import com.example.ui.QueueSortMode
import com.example.ui.StudioUiState
import com.example.ui.components.LivePill
import com.example.ui.components.StageVideoPlayer
import com.example.ui.components.StudioCard
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.UserBadgeAvatar
import com.example.ui.components.VideoSourceParser
import com.example.ui.theme.BeerAmber
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonChip
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.FfxivCyan
import com.example.ui.theme.LiveRed
import com.example.ui.theme.PartyMagenta
import com.example.ui.theme.StudioBlue
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.XmasCrimson
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    state: StudioUiState,
    onTogglePlayback: () -> Unit,
    onNextVideo: () -> Unit,
    onSortChange: (QueueSortMode) -> Unit,
    onVote: (QueueItemEntity, Int) -> Unit,
    onPlayItem: (QueueItemEntity) -> Unit,
    onDeleteItem: (QueueItemEntity) -> Unit,
    onAddQueueItem: (title: String, url: String) -> Unit,
    onOpenRadio: () -> Unit,
    onResyncVideo: () -> Unit = {},
    onVideoEnded: () -> Unit = {},
    isPipSupported: Boolean = false,
    onEnterPip: () -> Unit = {},
    onVideoBoundsChanged: (AndroidRect) -> Unit = {},
    stageVideoContent: (@Composable (Modifier) -> Unit)? = null,
    soundboardState: SoundboardPlaybackState = SoundboardPlaybackState(),
    onTriggerBigDick: (String?) -> Unit = {},
    onTriggerImPissed: (String?) -> Unit = {},
    onTriggerGoodMorning: (String?) -> Unit = {},
) {
    val context = LocalContext.current
    var showAddDialog by remember { mutableStateOf(false) }
    var pickerKind by remember { mutableStateOf<SoundboardKind?>(null) }
    val current = state.currentQueueItem
    val clockText = remember(state.nowMs / 1000L) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(state.nowMs))
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("home_screen"),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Soundboard Quick Buttons above the video player (mirrors web Going Big Dick, I'm Pissed & Good Morning)
        item {
            SoundboardBar(
                soundboardState = soundboardState,
                onTriggerBigDick = { onTriggerBigDick(null) },
                onPickBigDick = { pickerKind = SoundboardKind.BIG_DICK },
                onTriggerImPissed = { onTriggerImPissed(null) },
                onPickImPissed = { pickerKind = SoundboardKind.IM_PISSED },
                onTriggerGoodMorning = { onTriggerGoodMorning(null) },
                onPickGoodMorning = { pickerKind = SoundboardKind.GOOD_MORNING },
            )
        }

        // Featured Big-Screen Studio Stage
        item {
            val stageBorder = when {
                state.roomState.partyMode -> PartyMagenta.copy(alpha = 0.7f)
                state.roomState.christmasMode -> XmasCrimson.copy(alpha = 0.7f)
                state.roomState.ffxivMode -> FfxivCyan.copy(alpha = 0.7f)
                else -> CarbonBorder
            }
            StudioCard(borderColor = stageBorder) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .onGloballyPositioned { coords ->
                                if (coords.isAttached) {
                                    val bounds = coords.boundsInWindow()
                                    if (bounds.width > 0f && bounds.height > 0f) {
                                        onVideoBoundsChanged(
                                            AndroidRect(
                                                bounds.left.toInt(),
                                                bounds.top.toInt(),
                                                bounds.right.toInt(),
                                                bounds.bottom.toInt(),
                                            )
                                        )
                                    }
                                }
                            },
                    ) {
                        if (state.isVideoPlaying && current != null) {
                            if (stageVideoContent != null) {
                                stageVideoContent(Modifier.fillMaxSize())
                            } else {
                                val effectivePlaybackKey = remember(current.id, current.url, state.videoSync.playbackKey) {
                                    state.videoSync.playbackKey.ifBlank { "${current.id}|${current.url}|${current.playedAt ?: 0L}" }
                                }
                                val targetPositionSec = state.videoSync.computeTargetPositionSeconds(state.nowMs)
                                StageVideoPlayer(
                                    url = current.url,
                                    title = current.title,
                                    playbackKey = effectivePlaybackKey,
                                    startPositionSeconds = targetPositionSec,
                                    syncRevision = state.videoSync.syncRevision,
                                    onVideoEnded = onVideoEnded,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable(enabled = current != null, onClick = onTogglePlayback),
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.studio_banner_1798129640449),
                                    contentDescription = "Big Dick Radio Live Studio",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(
                                                    Color.Black.copy(alpha = 0.35f),
                                                    Color.Transparent,
                                                    Color.Black.copy(alpha = 0.85f),
                                                )
                                            )
                                        )
                                )
                                if (current != null) {
                                    Surface(
                                        shape = CircleShape,
                                        color = LiveRed.copy(alpha = 0.92f),
                                        modifier = Modifier
                                            .align(Alignment.Center)
                                            .size(58.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = "Play video",
                                                tint = Color.White,
                                                modifier = Modifier.size(34.dp),
                                            )
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    LivePill(
                                        label = "IDLE · $clockText",
                                        color = StudioBlue,
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color.Black.copy(alpha = 0.65f),
                                    ) {
                                        Text(
                                            text = "Watch: ${StudioCatalog.formatDuration(state.roomState.watchTimeSeconds)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextPrimary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = current?.title ?: "Nothing queued — tap + to add a link",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = Color.White,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (current != null) {
                                        val sourceLabel = remember(current.url) {
                                            VideoSourceParser.parse(current.url).type.label
                                        }
                                        Text(
                                            text = "$sourceLabel · Added by ${state.displayNameOfId(current.addedBy)} · ${current.score} votes · ${current.totalReactions} reactions",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.8f),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (state.isVideoPlaying && current != null) {
                        val sourceLabel = remember(current.url) {
                            VideoSourceParser.parse(current.url).type.label
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 12.dp, top = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            LivePill(
                                label = if (state.videoSync.isRemotelyActive) "SYNCED" else "PLAYING",
                                color = if (state.videoSync.isRemotelyActive) EmeraldLive else StudioBlue,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = current.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "$sourceLabel · Added by ${state.displayNameOfId(current.addedBy)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    // Player Action Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = onTogglePlayback,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (state.isVideoPlaying) LiveRed else StudioBlue,
                                contentColor = if (state.isVideoPlaying) Color.White else Color(0xFF0A141E),
                            ),
                            modifier = Modifier.testTag("stage_play_button"),
                        ) {
                            Icon(
                                imageVector = if (state.isVideoPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (state.isVideoPlaying) "Pause" else "Watch")
                        }
                        Surface(
                            modifier = Modifier
                                .clickable(onClick = onNextVideo)
                                .testTag("stage_next_button"),
                            shape = RoundedCornerShape(12.dp),
                            color = CarbonChip,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = "Next video", tint = TextPrimary, modifier = Modifier.size(18.dp))
                                Text("Next", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        if (current != null) {
                            if (isPipSupported && state.isVideoPlaying) {
                                IconButton(
                                    onClick = onEnterPip,
                                    modifier = Modifier.testTag("stage_pip_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PictureInPictureAlt,
                                        contentDescription = stringResource(R.string.pip_enter_description),
                                        tint = StudioBlue,
                                    )
                                }
                            }
                            IconButton(
                                onClick = onResyncVideo,
                                modifier = Modifier.testTag("stage_resync_button"),
                            ) {
                                Icon(Icons.Rounded.Sync, contentDescription = "Resync video with room", tint = EmeraldLive)
                            }
                            IconButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(current.url)))
                                    }
                                },
                                modifier = Modifier.testTag("stage_open_external"),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open link externally", tint = StudioBlue)
                            }
                        }
                    }
                }
            }
        }

        // Quick Radio Teaser Card
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenRadio)
                    .testTag("home_radio_teaser"),
                shape = RoundedCornerShape(16.dp),
                color = CarbonElevated,
                border = BorderStroke(1.dp, EmeraldLive.copy(alpha = 0.35f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(state.radioState.station?.flag ?: "📻", fontSize = 26.sp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.radioState.station?.name ?: "Tune into Live Internet Radio",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "35 built-in stations · Portugal Live, Japan, Lo-fi & Xmas FM",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                    Text("Open →", style = MaterialTheme.typography.labelLarge, color = EmeraldLive)
                }
            }
        }

        // Queue Header + Sort Chips
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Shared Queue", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    Text("${state.queue.size} video${if (state.queue.size == 1) "" else "s"} lined up", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
                Button(
                    onClick = { showAddDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = CarbonChip, contentColor = TextPrimary),
                    modifier = Modifier.testTag("add_queue_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add link")
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QueueSortMode.entries.forEach { mode ->
                    val active = state.queueSort == mode
                    Surface(
                        modifier = Modifier
                            .clickable { onSortChange(mode) }
                            .testTag("queue_sort_${mode.name.lowercase()}"),
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) StudioBlue else CarbonChip,
                    ) {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (active) Color(0xFF0A141E) else TextSecondary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        }

        if (state.sortedQueue.isEmpty()) {
            item {
                StudioEmptyState("📺", "Queue is empty", "Tap Add link to drop a YouTube, Vimeo, or stream link.")
            }
        } else {
            items(state.sortedQueue, key = { it.id }) { item ->
                val ownerDisplay = state.displayNameOfId(item.addedBy)
                val canDelete = state.isOwnItem(item.addedBy)
                QueueItemRow(
                    item = item,
                    ownerDisplayName = ownerDisplay,
                    canDelete = canDelete,
                    isCurrent = item.id == current?.id,
                    onVote = { pressed -> onVote(item, pressed) },
                    onPlay = { onPlayItem(item) },
                    onDelete = { onDeleteItem(item) },
                )
            }
        }

        // Top Reacted Hall of Fame
        if (state.topReactedVideos.isNotEmpty()) {
            item {
                Spacer(Modifier.height(4.dp))
                StudioCard(borderColor = BeerAmber.copy(alpha = 0.45f)) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("🏆 Top Reacted (10+)", style = MaterialTheme.typography.titleMedium, color = BeerAmber)
                        state.topReactedVideos.forEachIndexed { idx, vid ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${idx + 1}. ${vid.title}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${vid.totalReactions} 🔥",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = BeerAmber,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddQueueDialog(
            onDismiss = { showAddDialog = false },
            onAdd = { title, url ->
                onAddQueueItem(title, url)
                showAddDialog = false
            },
        )
    }

    pickerKind?.let { kind ->
        SoundboardTriggerPickerDialog(
            kind = kind,
            playingClipId = if (soundboardState.kind == kind) soundboardState.clipId else null,
            onDismiss = { pickerKind = null },
            onTrigger = { clipId ->
                when (kind) {
                    SoundboardKind.BIG_DICK -> onTriggerBigDick(clipId)
                    SoundboardKind.IM_PISSED -> onTriggerImPissed(clipId)
                    SoundboardKind.GOOD_MORNING -> onTriggerGoodMorning(clipId)
                }
            },
        )
    }
}

@Composable
private fun QueueItemRow(
    item: QueueItemEntity,
    ownerDisplayName: String,
    canDelete: Boolean,
    isCurrent: Boolean,
    onVote: (Int) -> Unit,
    onPlay: () -> Unit,
    onDelete: () -> Unit,
) {
    val adder = RoomUser.entries.find { it.id == item.addedBy }
    StudioCard(
        borderColor = if (isCurrent) StudioBlue else CarbonBorder,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onPlay)
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = { onVote(1) }) {
                    Icon(
                        imageVector = Icons.Rounded.ThumbUp,
                        contentDescription = "Upvote",
                        tint = if (item.myVote == 1) StudioBlue else TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Text(
                    text = "${item.score}",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (item.score > 0) StudioBlue else TextSecondary,
                    fontWeight = FontWeight.Bold,
                )
                IconButton(onClick = { onVote(-1) }) {
                    Icon(
                        imageVector = Icons.Rounded.ThumbDown,
                        contentDescription = "Downvote",
                        tint = if (item.myVote == -1) LiveRed else TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (isCurrent) LivePill("NOW", StudioBlue)
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (adder != null) {
                        UserBadgeAvatar(adder, size = 18.dp)
                    }
                    Text(
                        text = "$ownerDisplayName · 😂${item.laughCount} 😡${item.angryCount} 😭${item.cryCount}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
            if (canDelete) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("queue_delete_${item.id}"),
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove from queue", tint = TextSecondary, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun AddQueueDialog(onDismiss: () -> Unit, onAdd: (String, String) -> Unit) {
    var title by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CarbonElevated,
        title = { Text("Add to Shared Queue", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("queue_title_input"),
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Video or stream URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("queue_url_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onAdd(title, url) },
                enabled = title.isNotBlank() || url.isNotBlank(),
                modifier = Modifier.testTag("queue_confirm_add"),
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun SoundboardBar(
    soundboardState: SoundboardPlaybackState,
    onTriggerBigDick: () -> Unit,
    onPickBigDick: () -> Unit,
    onTriggerImPissed: () -> Unit,
    onPickImPissed: () -> Unit,
    onTriggerGoodMorning: () -> Unit,
    onPickGoodMorning: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("soundboard_bar"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SplitSoundboardButton(
                emoji = "⚔️",
                label = "Big Dick",
                contentColor = Color(0xFF09090B),
                gradient = Brush.horizontalGradient(
                    listOf(Color(0xFFF59E0B), Color(0xFFF97316), Color(0xFFEF4444))
                ),
                chevronBackground = Color(0xFFDC2626),
                borderColor = if (soundboardState.isPlayingBigDick) Color(0xFFFCD34D) else Color(0x80FBBF24),
                isPlaying = soundboardState.isPlayingBigDick,
                onClick = onTriggerBigDick,
                onOpenPicker = onPickBigDick,
                modifier = Modifier
                    .weight(1f)
                    .testTag("soundboard_big_dick_btn"),
            )
            SplitSoundboardButton(
                emoji = "🤬",
                label = "I'm Pissed",
                contentColor = Color.White,
                gradient = Brush.horizontalGradient(
                    listOf(Color(0xFFDC2626), Color(0xFFE11D48), Color(0xFFC026D3))
                ),
                chevronBackground = Color(0xFFA21CAF),
                borderColor = if (soundboardState.isPlayingImPissed) Color(0xFFFDA4AF) else Color(0x80FB7185),
                isPlaying = soundboardState.isPlayingImPissed,
                onClick = onTriggerImPissed,
                onOpenPicker = onPickImPissed,
                modifier = Modifier
                    .weight(1f)
                    .testTag("soundboard_im_pissed_btn"),
            )
        }
        SplitSoundboardButton(
            emoji = "☀️",
            label = "Good Morning · Howard Stern",
            contentColor = Color(0xFF09090B),
            gradient = Brush.horizontalGradient(
                listOf(Color(0xFFF59E0B), Color(0xFFF97316), Color(0xFFEAB308))
            ),
            chevronBackground = Color(0xFFD97706),
            borderColor = if (soundboardState.isPlayingGoodMorning) Color(0xFFFDE68A) else Color(0x99FCD34D),
            isPlaying = soundboardState.isPlayingGoodMorning,
            onClick = onTriggerGoodMorning,
            onOpenPicker = onPickGoodMorning,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("soundboard_good_morning_btn"),
        )
    }
}

@Composable
private fun SplitSoundboardButton(
    emoji: String,
    label: String,
    contentColor: Color,
    gradient: Brush,
    chevronBackground: Color,
    borderColor: Color,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onOpenPicker: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(50)
    Surface(
        modifier = modifier.height(38.dp),
        shape = shape,
        color = Color.Transparent,
        border = BorderStroke(if (isPlaying) 2.dp else 1.dp, borderColor),
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .background(gradient)
                    .clickable(onClick = onClick)
                    .padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isPlaying) {
                    Icon(
                        imageVector = Icons.Rounded.VolumeUp,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(16.dp),
                    )
                } else {
                    Text(text = emoji, fontSize = 14.sp)
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .width(34.dp)
                    .fillMaxSize()
                    .background(chevronBackground)
                    .clickable(onClick = onOpenPicker),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Pick $label clip",
                    tint = contentColor,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun SoundboardTriggerPickerDialog(
    kind: SoundboardKind,
    playingClipId: String?,
    onDismiss: () -> Unit,
    onTrigger: (String?) -> Unit,
) {
    val clips = remember(kind) { SoundboardCatalog.clipsFor(kind) }
    val accent = when (kind) {
        SoundboardKind.BIG_DICK -> Color(0xFFFBBF24)
        SoundboardKind.IM_PISSED -> Color(0xFFFB7185)
        SoundboardKind.GOOD_MORNING -> Color(0xFFFCD34D)
    }
    val accentBg = when (kind) {
        SoundboardKind.BIG_DICK -> Color(0x26F59E0B)
        SoundboardKind.IM_PISSED -> Color(0x26E11D48)
        SoundboardKind.GOOD_MORNING -> Color(0x26EAB308)
    }
    val title = when (kind) {
        SoundboardKind.BIG_DICK -> "⚔️ Going Big Dick — ${clips.size} Triggers"
        SoundboardKind.IM_PISSED -> "🤬 I'm Pissed — ${clips.size} Triggers"
        SoundboardKind.GOOD_MORNING -> "☀️ Good Morning — ${clips.size} Drops"
    }
    val confirmBg = when (kind) {
        SoundboardKind.BIG_DICK -> Color(0xFFF97316)
        SoundboardKind.IM_PISSED -> Color(0xFFE11D48)
        SoundboardKind.GOOD_MORNING -> Color(0xFFF59E0B)
    }
    val confirmFg = when (kind) {
        SoundboardKind.BIG_DICK, SoundboardKind.GOOD_MORNING -> Color(0xFF09090B)
        SoundboardKind.IM_PISSED -> Color.White
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CarbonElevated,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = accent,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "Plays live on both screens.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Spacer(Modifier.height(2.dp))
                clips.forEach { clip ->
                    val isPlaying = playingClipId == clip.id
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onTrigger(clip.id) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isPlaying) accentBg else CarbonChip,
                        border = BorderStroke(
                            1.dp,
                            if (isPlaying) accent else CarbonBorder,
                        ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(accentBg),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isPlaying) {
                                    Icon(
                                        imageVector = Icons.Rounded.VolumeUp,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(16.dp),
                                    )
                                } else {
                                    Text(text = clip.emoji, fontSize = 14.sp)
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = clip.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isPlaying) accent else TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "“${clip.quote}”",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onTrigger(null) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = confirmBg,
                    contentColor = confirmFg,
                ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("Random", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}
