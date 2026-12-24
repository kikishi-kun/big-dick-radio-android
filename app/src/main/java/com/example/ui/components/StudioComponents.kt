package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.audio.PlaybackStatus
import com.example.audio.RadioPlayerState
import com.example.data.RadioCategory
import com.example.data.RadioGenre
import com.example.data.RadioStation
import com.example.data.RoomUser
import com.example.data.StudioCatalog
import com.example.ui.BeerCheerEvent
import com.example.ui.ReactionParticle
import com.example.ui.theme.BeerAmber
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonCard
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CornerBlue
import com.example.ui.theme.CornerRed
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.LiveRed
import com.example.ui.theme.PartyMagenta
import com.example.ui.theme.StudioBlue
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

@Composable
fun StudioCard(
    modifier: Modifier = Modifier,
    borderColor: Color = CarbonBorder,
    containerColor: Color = CarbonCard,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 1.dp,
    ) {
        content()
    }
}

@Composable
fun UserBadgeAvatar(user: RoomUser, size: Dp = 36.dp) {
    val bg = if (user == RoomUser.RAFAEL) CornerBlue.copy(alpha = 0.2f) else CornerRed.copy(alpha = 0.2f)
    val ring = if (user == RoomUser.RAFAEL) CornerBlue else CornerRed
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(bg)
            .padding(2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            shape = CircleShape,
            color = CarbonElevated,
            border = BorderStroke(1.5.dp, ring),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(text = user.emoji, fontSize = (size.value * 0.45f).sp)
            }
        }
    }
}

@Composable
fun LivePill(label: String = "LIVE", color: Color = LiveRed) {
    val infinite = rememberInfiniteTransition(label = "live_dot")
    val alpha by infinite.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
        label = "pulse",
    )
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.18f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.5f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .alpha(alpha)
                    .clip(CircleShape)
                    .background(color)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = color,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
fun EqualizerBars(
    isActive: Boolean,
    color: Color = StudioBlue,
    barCount: Int = 4,
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition(label = "eq")
    val heights = List(barCount) { idx ->
        infinite.animateFloat(
            initialValue = 0.2f,
            targetValue = if (isActive) 1f else 0.25f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 360 + idx * 120, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "bar_$idx",
        )
    }
    Row(
        modifier = modifier.height(22.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        heights.forEach { state ->
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height((if (isActive) state.value * 20f else 5f).dp.coerceAtLeast(4.dp))
                    .clip(RoundedCornerShape(2.dp))
                    .background(color)
            )
        }
    }
}

fun stationGradient(station: RadioStation): Brush {
    val colors = when {
        station.genre == RadioGenre.METAL -> listOf(Color(0xFF450A0A), Color(0xFF1C1917))
        station.genre == RadioGenre.ELECTRONIC -> listOf(Color(0xFF4A044E), Color(0xFF1E1B4B))
        station.genre == RadioGenre.LOFI -> listOf(Color(0xFF2E1065), Color(0xFF451A03))
        station.genre == RadioGenre.JAZZ -> listOf(Color(0xFF451A03), Color(0xFF4C0519))
        station.genre == RadioGenre.ROCK -> listOf(Color(0xFF431407), Color(0xFF27272A))
        station.category == RadioCategory.NEWS -> listOf(Color(0xFF082F49), Color(0xFF172554))
        station.category == RadioCategory.SPORTS -> listOf(Color(0xFF064E3B), Color(0xFF134E4A))
        station.category == RadioCategory.COMEDY -> listOf(Color(0xFF422006), Color(0xFF500724))
        station.category == RadioCategory.AMBIENT -> listOf(Color(0xFF083344), Color(0xFF042F2E))
        else -> listOf(Color(0xFF3F0D24), Color(0xFF1E1B4B))
    }
    return Brush.linearGradient(colors)
}

@Composable
fun MiniRadioPlayerBar(
    radioState: RadioPlayerState,
    onAirSeconds: Long,
    onOpenRadio: () -> Unit,
    onTogglePlay: () -> Unit,
    onToggleMute: () -> Unit,
    onClose: () -> Unit,
) {
    val station = radioState.station ?: return
    val accent = when (radioState.status) {
        PlaybackStatus.PLAYING -> EmeraldLive
        PlaybackStatus.BUFFERING -> StudioBlue
        PlaybackStatus.SIGNAL_LOST -> LiveRed
        PlaybackStatus.IDLE -> TextSecondary
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clickable(onClick = onOpenRadio)
            .testTag("mini_radio_player"),
        shape = RoundedCornerShape(16.dp),
        color = CarbonElevated,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        tonalElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(stationGradient(station)),
                contentAlignment = Alignment.Center,
            ) {
                if (radioState.status == PlaybackStatus.PLAYING) {
                    EqualizerBars(isActive = true, color = EmeraldLive, barCount = 3)
                } else {
                    Text(text = station.flag, fontSize = 18.sp)
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = station.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val statusLabel = when (radioState.status) {
                    PlaybackStatus.PLAYING -> "ON AIR · ${StudioCatalog.formatClock(onAirSeconds)}"
                    PlaybackStatus.BUFFERING -> "Tuning stream…"
                    PlaybackStatus.SIGNAL_LOST -> "Signal Lost — tap to retry"
                    PlaybackStatus.IDLE -> "Paused · ${station.country}"
                }
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (radioState.status == PlaybackStatus.BUFFERING) {
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = StudioBlue)
                }
            } else {
                IconButton(onClick = onTogglePlay, modifier = Modifier.testTag("mini_player_toggle")) {
                    Icon(
                        imageVector = if (radioState.status == PlaybackStatus.PLAYING) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (radioState.status == PlaybackStatus.PLAYING) "Pause radio" else "Play radio",
                        tint = TextPrimary,
                    )
                }
            }
            IconButton(onClick = onToggleMute, modifier = Modifier.testTag("mini_player_mute")) {
                Icon(
                    imageVector = if (radioState.isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = if (radioState.isMuted) "Unmute" else "Mute",
                    tint = if (radioState.isMuted) LiveRed else TextSecondary,
                )
            }
            IconButton(onClick = onClose, modifier = Modifier.testTag("mini_player_close")) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Stop radio",
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
fun ReactionBurstOverlay(particles: List<ReactionParticle>, nowMs: Long) {
    if (particles.isEmpty()) return
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val widthPx = constraints.maxWidth.toFloat()
        val heightPx = constraints.maxHeight.toFloat()
        particles.forEach { p ->
            val progress = ((nowMs - p.createdAt).toFloat() / 2500f).coerceIn(0f, 1f)
            val yOffset = heightPx * (0.72f - progress * 0.58f)
            val xOffset = widthPx * p.xFraction
            Text(
                text = p.emoji,
                fontSize = (26 + progress * 10).sp,
                modifier = Modifier
                    .offset { IntOffset(xOffset.roundToInt(), yOffset.roundToInt()) }
                    .alpha(1f - progress * progress),
            )
        }
    }
}

@Composable
fun BeerCheerDialog(event: BeerCheerEvent?, onDismiss: () -> Unit) {
    AnimatedVisibility(visible = event != null, enter = fadeIn() + scaleIn(), exit = fadeOut()) {
        if (event != null) {
            Dialog(onDismissRequest = onDismiss) {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = CarbonElevated,
                    border = BorderStroke(2.dp, BeerAmber),
                    tonalElevation = 8.dp,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(BeerAmber.copy(alpha = 0.22f), CarbonElevated)
                                )
                            )
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(text = "🍻", fontSize = 56.sp)
                        Text(
                            text = "CHEERS!",
                            style = MaterialTheme.typography.displaySmall,
                            color = BeerAmber,
                        )
                        Text(
                            text = "${event.senderName} poured another one! Room total: ${event.totalDrinks} drink${if (event.totalDrinks == 1) "" else "s"}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                        )
                        Spacer(Modifier.height(4.dp))
                        Button(
                            onClick = onDismiss,
                            colors = ButtonDefaults.buttonColors(containerColor = BeerAmber, contentColor = Color(0xFF1A1200)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("beer_cheers_dismiss_button"),
                        ) {
                            Text("Cheers! Back to Studio")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StudioEmptyState(iconEmoji: String, title: String, subtitle: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 28.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(text = iconEmoji, fontSize = 36.sp)
        Text(text = title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
    }
}

@Composable
fun ModeChip(
    label: String,
    emoji: String,
    active: Boolean,
    activeColor: Color = PartyMagenta,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(12.dp),
        color = if (active) activeColor.copy(alpha = 0.2f) else CarbonCard,
        border = BorderStroke(1.dp, if (active) activeColor else CarbonBorder),
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(text = emoji, fontSize = 14.sp)
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (active) activeColor else TextSecondary,
                maxLines = 1,
            )
        }
    }
}
