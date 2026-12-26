package com.example.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CrisisAlert
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AiDoomCategory
import com.example.data.AiDoomEngine
import com.example.data.AiDoomItem
import com.example.data.AiDoomSeverity
import com.example.data.AiDoomSourceKind
import com.example.ui.StudioUiState
import com.example.ui.components.StudioCard
import com.example.ui.theme.BeerAmber
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonCard
import com.example.ui.theme.CarbonChip
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.FfxivCyan
import com.example.ui.theme.LiveRed
import com.example.ui.theme.StudioBlue
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun AiWorldDominationScreen(
    state: StudioUiState,
    onRefresh: (force: Boolean) -> Unit,
    onShareToChat: (AiDoomItem) -> Unit,
) {
    val context = LocalContext.current
    val doom = state.aiDoom
    val payload = doom.payload
    var selectedCategory by remember { mutableStateOf(AiDoomCategory.ALL) }
    var onlyTranslated by remember { mutableStateOf(false) }
    var showOriginalId by remember { mutableStateOf<String?>(null) }

    val filteredItems = remember(payload?.items, selectedCategory, onlyTranslated) {
        (payload?.items ?: emptyList()).filter { item ->
            val catMatch = selectedCategory == AiDoomCategory.ALL || item.category == selectedCategory
            val transMatch = !onlyTranslated || item.translated
            catMatch && transMatch
        }
    }

    val openUrl: (String) -> Unit = { url ->
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("ai_doom_screen"),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Header & DEFCON Threat Card
        item {
            val threat = payload?.threat
            val threatColor = when (threat?.level) {
                1 -> LiveRed
                2 -> BeerAmber
                3 -> Color(0xFFEAB308)
                else -> EmeraldLive
            }
            StudioCard(borderColor = threatColor.copy(alpha = 0.45f)) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = LiveRed.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, LiveRed.copy(alpha = 0.45f)),
                                modifier = Modifier.size(38.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.CrisisAlert,
                                        contentDescription = null,
                                        tint = LiveRed,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = "AI World Domination",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (threat != null) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = threatColor.copy(alpha = 0.16f),
                                        border = BorderStroke(1.dp, threatColor.copy(alpha = 0.45f)),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Warning,
                                                contentDescription = null,
                                                tint = threatColor,
                                                modifier = Modifier.size(11.dp),
                                            )
                                            Text(
                                                text = "DEFCON ${threat.level} · ${threat.label}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = threatColor,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        IconButton(
                            onClick = { onRefresh(true) },
                            enabled = !doom.isLoading && !doom.isRefreshing,
                            modifier = Modifier.testTag("ai_doom_refresh_button"),
                        ) {
                            if (doom.isRefreshing || doom.isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = StudioBlue,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Refresh AI World Domination",
                                    tint = TextPrimary,
                                )
                            }
                        }
                    }

                    // Doom Index bar
                    if (threat != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Doom Index",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                            )
                            LinearProgressIndicator(
                                progress = { (threat.score / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(50)),
                                color = threatColor,
                                trackColor = CarbonChip,
                            )
                            Text(
                                text = "${threat.score}/100",
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = threatColor,
                            )
                        }
                        Text(
                            text = "${threat.summary} Updates hourly from global news, Reddit, Hacker News & Bluesky.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }

                    // Meta stats row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Language,
                                contentDescription = null,
                                tint = TextSecondary,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = if (payload != null) "${payload.regionCount} regions" else "Global scan",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                            )
                        }
                        if (payload != null && payload.translatedCount > 0) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Translate,
                                    contentDescription = null,
                                    tint = FfxivCyan,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = "${payload.translatedCount} auto-translated",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FfxivCyan,
                                )
                            }
                        }
                        if (payload != null && payload.nextUpdateAt.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    tint = TextMuted,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = "Next scan in ${AiDoomEngine.formatNextScan(payload.nextUpdateAt, state.nowMs)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Category & Translated filter chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AiDoomCategory.entries.forEach { cat ->
                    val selected = selectedCategory == cat && !onlyTranslated
                    FilterChip(
                        selected = selected,
                        onClick = {
                            selectedCategory = cat
                            onlyTranslated = false
                        },
                        label = {
                            Text(
                                text = cat.label,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StudioBlue.copy(alpha = 0.22f),
                            selectedLabelColor = TextPrimary,
                            containerColor = CarbonCard,
                            labelColor = TextSecondary,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = CarbonBorder,
                            selectedBorderColor = StudioBlue,
                        ),
                    )
                }
                FilterChip(
                    selected = onlyTranslated,
                    onClick = { onlyTranslated = !onlyTranslated },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Translate,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                    },
                    label = {
                        Text(
                            text = "Translated",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = FfxivCyan.copy(alpha = 0.2f),
                        selectedLabelColor = FfxivCyan,
                        selectedLeadingIconColor = FfxivCyan,
                        containerColor = CarbonCard,
                        labelColor = TextSecondary,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = onlyTranslated,
                        borderColor = CarbonBorder,
                        selectedBorderColor = FfxivCyan,
                    ),
                )
            }
        }

        // Loading / Error / Empty / Headlines
        if (doom.isLoading && payload == null) {
            item {
                StudioCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(color = LiveRed, modifier = Modifier.size(28.dp))
                        Text(
                            text = "Scanning global AI news, Reddit, HN & Bluesky…",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                }
            }
        } else if (doom.error != null && payload == null) {
            item {
                StudioCard(borderColor = LiveRed.copy(alpha = 0.45f)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Could not reach the global AI news feed right now.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                        )
                        Text(
                            text = doom.error,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                        Button(
                            onClick = { onRefresh(true) },
                            colors = ButtonDefaults.buttonColors(containerColor = StudioBlue),
                        ) {
                            Text("Try again")
                        }
                    }
                }
            }
        } else if (filteredItems.isEmpty()) {
            item {
                StudioCard {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "No headlines match that filter this hour.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                }
            }
        } else {
            items(filteredItems, key = { it.id }) { item ->
                AiDoomHeadlineCard(
                    item = item,
                    nowMs = state.nowMs,
                    showingOriginal = showOriginalId == item.id && !item.originalTitle.isNullOrBlank(),
                    onToggleOriginal = {
                        showOriginalId = if (showOriginalId == item.id) null else item.id
                    },
                    onOpenUrl = { openUrl(item.url) },
                    onShareToChat = { onShareToChat(item) },
                )
            }
            item {
                Text(
                    text = "Showing ${filteredItems.size} of ${payload?.items?.size ?: filteredItems.size} global stories",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun AiDoomHeadlineCard(
    item: AiDoomItem,
    nowMs: Long,
    showingOriginal: Boolean,
    onToggleOriginal: () -> Unit,
    onOpenUrl: () -> Unit,
    onShareToChat: () -> Unit,
) {
    val sevColor = when (item.severity) {
        AiDoomSeverity.CRITICAL -> LiveRed
        AiDoomSeverity.HIGH -> BeerAmber
        AiDoomSeverity.WATCH -> StudioBlue
    }
    val sourceColor = when (item.sourceKind) {
        AiDoomSourceKind.REDDIT -> Color(0xFFFB923C)
        AiDoomSourceKind.HN -> BeerAmber
        AiDoomSourceKind.BLUESKY -> FfxivCyan
        AiDoomSourceKind.NEWS -> TextSecondary
    }
    val langCode = AiDoomEngine.langLabel(item.sourceLang)

    StudioCard(
        borderColor = CarbonBorder,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenUrl)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 6.dp)
                    .size(8.dp)
                    .background(sevColor, CircleShape),
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = if (showingOriginal) item.originalTitle ?: item.title else item.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = item.flag,
                        fontSize = 12.sp,
                    )
                    Text(
                        text = item.source,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = sourceColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = sevColor.copy(alpha = 0.15f),
                        border = BorderStroke(1.dp, sevColor.copy(alpha = 0.35f)),
                    ) {
                        Text(
                            text = item.severity.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = sevColor,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                        )
                    }
                    if (item.translated) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = FfxivCyan.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, FfxivCyan.copy(alpha = 0.35f)),
                            modifier = Modifier.clickable(onClick = onToggleOriginal),
                        ) {
                            Text(
                                text = if (showingOriginal) "$langCode → EN" else "EN ← $langCode",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = FfxivCyan,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }
                    Text(
                        text = AiDoomEngine.formatTimeAgo(item.publishedAt, nowMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                IconButton(
                    onClick = onShareToChat,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Share to Live Chat",
                        tint = TextSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
                IconButton(
                    onClick = onOpenUrl,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "Open source",
                        tint = TextSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}
