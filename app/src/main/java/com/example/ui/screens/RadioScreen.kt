package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.PlaybackStatus
import com.example.data.RadioCategory
import com.example.data.RadioMood
import com.example.data.RadioStation
import com.example.data.StudioCatalog
import com.example.ui.StudioUiState
import com.example.ui.components.EqualizerBars
import com.example.ui.components.LivePill
import com.example.ui.components.StudioCard
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.stationGradient
import com.example.ui.theme.BeerAmber
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonChip
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.LiveRed
import com.example.ui.theme.StudioBlue
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun RadioScreen(
    state: StudioUiState,
    onPlayStation: (RadioStation) -> Unit,
    onTogglePlay: () -> Unit,
    onSkip: (Int) -> Unit,
    onShuffle: (RadioMood?) -> Unit,
    onToggleMute: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onSetSleepTimer: (Int?) -> Unit,
    onAddCustomStation: (String, String, RadioCategory) -> Unit,
    onDeleteCustomStation: (RadioStation) -> Unit,
) {
    var search by remember { mutableStateOf("") }
    var selectedChip by remember { mutableStateOf("all") }
    var selectedMood by remember { mutableStateOf<RadioMood?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }

    val filteredStations = remember(state.allStations, state.favoriteStationIds, selectedChip, selectedMood, search) {
        val q = search.trim().lowercase()
        state.allStations.filter { station ->
            val chipMatch = when (selectedChip) {
                "all" -> true
                "favorites" -> state.favoriteStationIds.contains(station.id)
                "custom" -> station.isCustom
                else -> station.category.id == selectedChip
            }
            val moodMatch = selectedMood == null || station.moods.contains(selectedMood)
            val searchMatch = q.isEmpty() ||
                "${station.name} ${station.source} ${station.country} ${station.tagline} ${station.genre.label}".lowercase().contains(q)
            chipMatch && moodMatch && searchMatch
        }
    }

    val activeStation = state.radioState.station

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("radio_screen"),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Now Playing Studio Deck
        item {
            StudioCard(
                borderColor = when (state.radioState.status) {
                    PlaybackStatus.PLAYING -> EmeraldLive.copy(alpha = 0.7f)
                    PlaybackStatus.SIGNAL_LOST -> LiveRed.copy(alpha = 0.7f)
                    else -> CarbonBorder
                },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (activeStation != null) stationGradient(activeStation)
                            else androidx.compose.ui.graphics.Brush.linearGradient(listOf(CarbonElevated, CarbonChip))
                        )
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.Black.copy(alpha = 0.35f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            when (state.radioState.status) {
                                PlaybackStatus.PLAYING -> EqualizerBars(true, EmeraldLive, 4)
                                PlaybackStatus.BUFFERING -> CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = StudioBlue)
                                else -> Text(activeStation?.flag ?: "📻", fontSize = 26.sp)
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                when (state.radioState.status) {
                                    PlaybackStatus.PLAYING -> LivePill("ON AIR", EmeraldLive)
                                    PlaybackStatus.SIGNAL_LOST -> LivePill("SIGNAL LOST", LiveRed)
                                    PlaybackStatus.BUFFERING -> LivePill("TUNING", StudioBlue)
                                    PlaybackStatus.IDLE -> LivePill("STANDBY", TextSecondary)
                                }
                                if (state.onAirSeconds > 0 && state.radioState.status == PlaybackStatus.PLAYING) {
                                    Text(
                                        StudioCatalog.formatClock(state.onAirSeconds),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.85f),
                                    )
                                }
                            }
                            Text(
                                text = activeStation?.name ?: "Pick a live station below",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = state.radioState.errorMessage ?: activeStation?.tagline?.ifBlank { activeStation.source }
                                    ?: "Real HTTPS internet radio · no account needed",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (state.radioState.errorMessage != null) Color(0xFFFFB4C1) else Color.White.copy(alpha = 0.78f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    // Transport Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = { onSkip(-1) }, modifier = Modifier.testTag("radio_prev")) {
                            Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous station", tint = Color.White)
                        }
                        Button(
                            onClick = {
                                if (activeStation == null) onShuffle(selectedMood) else onTogglePlay()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (state.radioState.status == PlaybackStatus.PLAYING) LiveRed else EmeraldLive,
                                contentColor = Color(0xFF06150E),
                            ),
                            modifier = Modifier.testTag("radio_main_play"),
                        ) {
                            Icon(
                                imageVector = when (state.radioState.status) {
                                    PlaybackStatus.PLAYING -> Icons.Rounded.Pause
                                    PlaybackStatus.SIGNAL_LOST -> Icons.Rounded.Refresh
                                    else -> Icons.Rounded.PlayArrow
                                },
                                contentDescription = null,
                                tint = if (state.radioState.status == PlaybackStatus.PLAYING) Color.White else Color(0xFF06150E),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = when (state.radioState.status) {
                                    PlaybackStatus.PLAYING -> "Stop"
                                    PlaybackStatus.SIGNAL_LOST -> "Retry"
                                    else -> "Play"
                                },
                                color = if (state.radioState.status == PlaybackStatus.PLAYING) Color.White else Color(0xFF06150E),
                            )
                        }
                        IconButton(onClick = { onSkip(1) }, modifier = Modifier.testTag("radio_next")) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = "Next station", tint = Color.White)
                        }
                        IconButton(onClick = { onShuffle(selectedMood) }, modifier = Modifier.testTag("radio_shuffle")) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle station", tint = Color.White)
                        }
                        IconButton(onClick = { showSleepDialog = true }, modifier = Modifier.testTag("radio_sleep_timer")) {
                            Icon(
                                Icons.Rounded.Bedtime,
                                contentDescription = "Sleep timer",
                                tint = if (state.sleepTimerRemainingSec != null) BeerAmber else Color.White,
                            )
                        }
                    }

                    // Volume + Sleep status
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        IconButton(onClick = onToggleMute) {
                            Icon(
                                imageVector = if (state.radioState.isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = "Toggle mute",
                                tint = if (state.radioState.isMuted) LiveRed else Color.White,
                            )
                        }
                        Slider(
                            value = if (state.radioState.isMuted) 0f else state.radioState.volume,
                            onValueChange = onVolumeChange,
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = EmeraldLive,
                                inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        state.sleepTimerRemainingSec?.let { rem ->
                            Text(
                                text = "💤 ${StudioCatalog.formatClock(rem)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = BeerAmber,
                            )
                        }
                    }
                }
            }
        }

        // Mood Cards Strip
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RadioMood.entries.forEach { mood ->
                    val selected = selectedMood == mood
                    Surface(
                        modifier = Modifier
                            .clickable { selectedMood = if (selected) null else mood }
                            .testTag("radio_mood_${mood.id}"),
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) StudioBlue.copy(alpha = 0.2f) else CarbonElevated,
                        border = BorderStroke(1.dp, if (selected) StudioBlue else CarbonBorder),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text("${mood.emoji} ${mood.label}", style = MaterialTheme.typography.labelLarge, color = if (selected) StudioBlue else TextPrimary)
                            Text(mood.description, style = MaterialTheme.typography.labelSmall, color = TextSecondary, maxLines = 1)
                        }
                    }
                }
            }
        }

        // Search + Add Custom Station
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search stations, country, genre…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("radio_search_input"),
                )
                Surface(
                    modifier = Modifier
                        .clickable { showAddDialog = true }
                        .testTag("radio_add_custom"),
                    shape = RoundedCornerShape(14.dp),
                    color = CarbonChip,
                    border = BorderStroke(1.dp, CarbonBorder),
                ) {
                    Box(modifier = Modifier.size(52.dp), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add custom station", tint = StudioBlue)
                    }
                }
            }
        }

        // Category Filter Chips
        item {
            val chips = buildList {
                add("all" to "All")
                add("favorites" to "❤️ Favorites")
                RadioCategory.entries.forEach { add(it.id to it.label) }
                add("custom" to "Custom")
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                chips.forEach { (id, label) ->
                    val active = selectedChip == id
                    Surface(
                        modifier = Modifier
                            .clickable { selectedChip = id }
                            .testTag("radio_chip_$id"),
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) TextPrimary else CarbonChip,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (active) Color(0xFF0F0F0F) else TextSecondary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        }

        if (filteredStations.isEmpty()) {
            item {
                StudioEmptyState("📡", "No matching stations", "Try clearing your search or mood filter.")
            }
        } else {
            items(filteredStations, key = { it.id }) { station ->
                val isCurrent = activeStation?.id == station.id
                val isPlaying = isCurrent && state.radioState.status == PlaybackStatus.PLAYING
                val isFav = state.favoriteStationIds.contains(station.id)
                StudioCard(
                    borderColor = if (isPlaying) EmeraldLive else if (isCurrent) StudioBlue else CarbonBorder,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPlayStation(station) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(stationGradient(station)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isPlaying) {
                                EqualizerBars(true, EmeraldLive, 3)
                            } else {
                                Text(station.flag, fontSize = 22.sp)
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = station.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isPlaying) EmeraldLive else TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${station.genre.label} · ${station.country} · ${station.source}",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioBlue,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (station.tagline.isNotBlank()) {
                                Text(
                                    text = station.tagline,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        IconButton(onClick = { onToggleFavorite(station.id) }) {
                            Icon(
                                imageVector = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = "Toggle favorite",
                                tint = if (isFav) LiveRed else TextSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        if (station.isCustom && state.isOwnItem(station.addedBy)) {
                            IconButton(
                                onClick = { onDeleteCustomStation(station) },
                                modifier = Modifier.testTag("radio_delete_${station.id}"),
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete custom station", tint = TextSecondary, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSleepDialog) {
        AlertDialog(
            onDismissRequest = { showSleepDialog = false },
            containerColor = CarbonElevated,
            title = { Text("Sleep Timer", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(null to "Off", 15 to "15 minutes", 30 to "30 minutes", 60 to "60 minutes", 90 to "90 minutes").forEach { (mins, label) ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSetSleepTimer(mins)
                                    showSleepDialog = false
                                },
                            shape = RoundedCornerShape(10.dp),
                            color = CarbonChip,
                        ) {
                            Text(label, style = MaterialTheme.typography.bodyLarge, color = TextPrimary, modifier = Modifier.padding(14.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSleepDialog = false }) { Text("Close") } },
        )
    }

    if (showAddDialog) {
        AddCustomStationDialog(
            onDismiss = { showAddDialog = false },
            onAdd = { name, url, cat ->
                onAddCustomStation(name, url, cat)
                showAddDialog = false
            },
        )
    }
}

@Composable
private fun AddCustomStationDialog(
    onDismiss: () -> Unit,
    onAdd: (String, String, RadioCategory) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("https://") }
    var category by remember { mutableStateOf(RadioCategory.MUSIC) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CarbonElevated,
        title = { Text("Add Custom Station", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Station name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Stream URL (https://…)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(RadioCategory.MUSIC, RadioCategory.TALK, RadioCategory.NEWS, RadioCategory.AMBIENT).forEach { cat ->
                        Surface(
                            modifier = Modifier.clickable { category = cat },
                            shape = RoundedCornerShape(8.dp),
                            color = if (category == cat) StudioBlue else CarbonChip,
                        ) {
                            Text(
                                cat.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (category == cat) Color(0xFF0A141E) else TextSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onAdd(name, url, category) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
