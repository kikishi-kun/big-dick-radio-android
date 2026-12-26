package com.example.ui.components

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.ArrowOutward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CloudSqlApiClient
import com.example.data.DetectedMediaLink
import com.example.data.OmnibarSearchEngine
import com.example.data.OmnibarTabTarget
import com.example.data.RadioStation
import com.example.data.YouTubeSearchVideo
import com.example.ui.OmnibarSearchState
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonCanvas
import com.example.ui.theme.CarbonCard
import com.example.ui.theme.CarbonChip
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.LiveRed
import com.example.ui.theme.StudioBlue
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val thumbnailCache = object : LruCache<String, ImageBitmap>(48) {}

/** Compact YouTube-style pill trigger placed directly beneath the TopAppBar. */
@Composable
fun HeaderOmnibarPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .testTag("header_omnibar_pill"),
        shape = RoundedCornerShape(50),
        color = CarbonCard,
        border = BorderStroke(1.dp, CarbonBorder),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = "Search YouTube, stations, or paste link…",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Surface(
                shape = CircleShape,
                color = LiveRed.copy(alpha = 0.9f),
                modifier = Modifier.size(28.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun RemoteThumbnailImage(
    url: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    var bitmap by remember(url) { mutableStateOf(thumbnailCache.get(url)) }

    LaunchedEffect(url) {
        if (bitmap != null) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            val bytes = CloudSqlApiClient.fetchThumbnailBytes(url) ?: return@withContext null
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
        }
        if (loaded != null) {
            thumbnailCache.put(url, loaded)
            bitmap = loaded
        }
    }

    val current = bitmap
    if (current != null) {
        Image(
            bitmap = current,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    } else {
        Box(
            modifier = modifier.background(CarbonChip),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = TextSecondary.copy(alpha = 0.65f),
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
fun OmnibarSearchOverlay(
    omnibarState: OmnibarSearchState,
    stations: List<RadioStation>,
    activeStationId: String?,
    onQueryChange: (String) -> Unit,
    onSubmitQuery: (String) -> Unit,
    onPickSuggestion: (String) -> Unit,
    onClear: () -> Unit,
    onPlayVideo: (title: String, url: String, thumbnailUrl: String?, videoId: String?) -> Unit,
    onQueueVideo: (title: String, url: String, thumbnailUrl: String?, videoId: String?) -> Unit,
    onPlayStation: (RadioStation) -> Unit,
    onSelectTab: (String) -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    val query = omnibarState.query
    val trimmed = query.trim()
    val localMatches = remember(query, stations) {
        OmnibarSearchEngine.searchLocal(query, stations, limit = 5)
    }
    val hasMediaLink = localMatches.mediaLink != null
    val hasAnyResults =
        hasMediaLink ||
            omnibarState.suggestions.isNotEmpty() ||
            omnibarState.videos.isNotEmpty() ||
            localMatches.stations.isNotEmpty() ||
            localMatches.tabs.isNotEmpty()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CarbonCanvas)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("omnibar_overlay"),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top search bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CarbonCard)
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("omnibar_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Close search",
                        tint = TextPrimary,
                    )
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = CarbonCanvas,
                    border = BorderStroke(1.dp, CarbonBorder),
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        BasicTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
                            cursorBrush = SolidColor(StudioBlue),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    when {
                                        localMatches.mediaLink != null -> {
                                            val link = localMatches.mediaLink
                                            onQueueVideo(link.fallbackTitle, link.url, link.thumbnailUrl, null)
                                        }
                                        trimmed.length >= 2 -> onSubmitQuery(trimmed)
                                        localMatches.stations.isNotEmpty() -> onPlayStation(localMatches.stations.first())
                                        localMatches.tabs.isNotEmpty() -> onSelectTab(localMatches.tabs.first().id)
                                    }
                                },
                            ),
                            decorationBox = { innerTextField ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (query.isEmpty()) {
                                        Text(
                                            text = "Search YouTube, stations, or paste link…",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    innerTextField()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(focusRequester)
                                .testTag("omnibar_input"),
                        )

                        if (query.isNotEmpty()) {
                            IconButton(
                                onClick = onClear,
                                modifier = Modifier
                                    .size(28.dp)
                                    .testTag("omnibar_clear_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear search",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = CarbonBorder)

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (trimmed.isEmpty()) {
                    item {
                        StudioEmptyState(
                            iconEmoji = "🔎",
                            title = "Search YouTube or the room",
                            subtitle = "Type to get live autocomplete & video previews, tune an FM station, or paste a video URL.",
                        )
                    }
                }

                // 1. Detected media URL card
                localMatches.mediaLink?.let { link ->
                    item(key = "media_link") {
                        DetectedMediaLinkCard(
                            link = link,
                            onPlayNow = { onPlayVideo("", link.url, link.thumbnailUrl, null) },
                            onQueue = { onQueueVideo("", link.url, link.thumbnailUrl, null) },
                        )
                    }
                }

                // 2. Autocomplete suggestion chips
                if (!hasMediaLink && omnibarState.suggestions.isNotEmpty()) {
                    item(key = "suggestions") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SectionLabel("Suggestions")
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                itemsIndexed(omnibarState.suggestions) { idx, suggestion ->
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = CarbonChip,
                                        border = BorderStroke(1.dp, CarbonBorder),
                                        modifier = Modifier
                                            .clickable { onPickSuggestion(suggestion) }
                                            .testTag("omnibar_suggestion_$idx"),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Search,
                                                contentDescription = null,
                                                tint = TextSecondary,
                                                modifier = Modifier.size(14.dp),
                                            )
                                            Text(
                                                text = suggestion,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = TextPrimary,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. YouTube video preview cards
                if (!hasMediaLink && trimmed.length >= 2) {
                    item(key = "yt_header") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SectionLabel("YouTube videos")
                            if (omnibarState.isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = LiveRed,
                                )
                            }
                        }
                    }

                    if (omnibarState.isLoading && omnibarState.videos.isEmpty()) {
                        items(3, key = { "skeleton_$it" }) {
                            VideoPreviewSkeleton()
                        }
                    } else {
                        items(omnibarState.videos, key = { "yt_${it.videoId}" }) { video ->
                            YouTubeVideoPreviewCard(
                                video = video,
                                isQueued = omnibarState.queuedVideoIds.contains(video.videoId),
                                onPlayNow = { onPlayVideo(video.title, video.url, video.thumbnailUrl, video.videoId) },
                                onQueue = { onQueueVideo(video.title, video.url, video.thumbnailUrl, video.videoId) },
                            )
                        }
                    }
                }

                // 4. Radio stations
                if (localMatches.stations.isNotEmpty()) {
                    item(key = "stations_header") {
                        SectionLabel("Radio stations")
                    }
                    items(localMatches.stations, key = { "station_${it.id}" }) { station ->
                        StationMatchRow(
                            station = station,
                            isActive = station.id == activeStationId,
                            onClick = { onPlayStation(station) },
                        )
                    }
                }

                // 5. Jump to tab
                if (localMatches.tabs.isNotEmpty()) {
                    item(key = "tabs_header") {
                        SectionLabel("Jump to tab")
                    }
                    items(localMatches.tabs, key = { "tab_${it.id}" }) { tab ->
                        TabMatchRow(
                            tab = tab,
                            onClick = { onSelectTab(tab.id) },
                        )
                    }
                }

                // Error hint (non-blocking)
                if (!omnibarState.error.isNullOrBlank() && omnibarState.videos.isEmpty()) {
                    item(key = "yt_error") {
                        Text(
                            text = omnibarState.error,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                }

                // Empty state
                if (trimmed.length >= 2 && !omnibarState.isLoading && !hasAnyResults && omnibarState.error.isNullOrBlank()) {
                    item(key = "empty") {
                        StudioEmptyState(
                            iconEmoji = "🎵",
                            title = "No matches found",
                            subtitle = "Nothing matched \"$trimmed\". Try another query or paste a YouTube, Twitch, or Vimeo URL.",
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = TextSecondary,
        letterSpacing = 0.8.sp,
    )
}

@Composable
private fun DetectedMediaLinkCard(
    link: DetectedMediaLink,
    onPlayNow: () -> Unit,
    onQueue: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = CarbonElevated,
        border = BorderStroke(1.dp, StudioBlue.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("omnibar_link_card"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Link,
                    contentDescription = null,
                    tint = StudioBlue,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Link detected · ${link.domain}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = StudioBlue,
                )
            }
            Text(
                text = link.url,
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onPlayNow,
                    colors = ButtonDefaults.buttonColors(containerColor = LiveRed, contentColor = Color.White),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("omnibar_link_play_now"),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Play now", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onQueue,
                    border = BorderStroke(1.dp, CarbonBorder),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("omnibar_link_queue"),
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.PlaylistAdd,
                        contentDescription = null,
                        tint = TextPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("+ Queue", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                }
            }
        }
    }
}

@Composable
private fun YouTubeVideoPreviewCard(
    video: YouTubeSearchVideo,
    isQueued: Boolean,
    onPlayNow: () -> Unit,
    onQueue: () -> Unit,
) {
    val metaLine = remember(video.channel, video.views) {
        listOfNotNull(
            video.channel.takeIf { it.isNotBlank() },
            video.views?.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = CarbonCard,
        border = BorderStroke(1.dp, CarbonBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPlayNow)
            .testTag("omnibar_video_${video.videoId}"),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(112.dp)
                        .height(63.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(CarbonChip),
                ) {
                    RemoteThumbnailImage(
                        url = video.thumbnailUrl,
                        contentDescription = video.title,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (video.isLive) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = LiveRed,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp),
                        ) {
                            Text(
                                text = "LIVE",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    } else if (!video.duration.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = Color.Black.copy(alpha = 0.82f),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp),
                        ) {
                            Text(
                                text = video.duration,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = video.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (metaLine.isNotBlank()) {
                        Text(
                            text = metaLine,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onPlayNow,
                    colors = ButtonDefaults.buttonColors(containerColor = LiveRed, contentColor = Color.White),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("omnibar_play_${video.videoId}"),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Play now", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onQueue,
                    border = BorderStroke(1.dp, if (isQueued) EmeraldLive.copy(alpha = 0.6f) else CarbonBorder),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("omnibar_queue_${video.videoId}"),
                ) {
                    Icon(
                        imageVector = if (isQueued) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.PlaylistAdd,
                        contentDescription = null,
                        tint = if (isQueued) EmeraldLive else TextPrimary,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (isQueued) "Queued" else "+ Queue",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isQueued) EmeraldLive else TextPrimary,
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoPreviewSkeleton() {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = CarbonCard,
        border = BorderStroke(1.dp, CarbonBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(112.dp)
                    .height(63.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(CarbonChip),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.88f)
                        .height(14.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(CarbonChip),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.55f)
                        .height(11.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(CarbonChip.copy(alpha = 0.7f)),
                )
            }
        }
    }
}

@Composable
private fun StationMatchRow(
    station: RadioStation,
    isActive: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = CarbonCard,
        border = BorderStroke(1.dp, if (isActive) LiveRed.copy(alpha = 0.6f) else CarbonBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("omnibar_station_${station.id}"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(text = station.flag, fontSize = 20.sp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = station.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${station.category.label} · ${station.source}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = if (isActive) LiveRed else CarbonChip,
            ) {
                Text(
                    text = if (isActive) "ON AIR" else "Tune",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (isActive) Color.White else TextSecondary,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                )
            }
        }
    }
}

@Composable
private fun TabMatchRow(
    tab: OmnibarTabTarget,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = CarbonCard,
        border = BorderStroke(1.dp, CarbonBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("omnibar_tab_${tab.id}"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Radio,
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = tab.label,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.Rounded.ArrowOutward,
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
