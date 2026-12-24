package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.RadioGenre
import com.example.data.RoomUser
import com.example.data.StudioCatalog
import com.example.ui.RumbleStats
import com.example.ui.StudioUiState
import com.example.ui.components.LivePill
import com.example.ui.components.StudioCard
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.UserBadgeAvatar
import com.example.ui.theme.BeerAmber
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonChip
import com.example.ui.theme.CornerBlue
import com.example.ui.theme.CornerRed
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.LiveRed
import com.example.ui.theme.StudioBlue
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletRumble

@Composable
fun RumbleScreen(
    state: StudioUiState,
    rafaelStats: RumbleStats,
    texasStats: RumbleStats,
    onToggleLifeStatus: (String) -> Unit,
    onStartMatch: (RoomUser, Int) -> Unit,
    onClaimBailout: () -> Unit,
) {
    var pickedFighter by remember { mutableStateOf(RoomUser.RAFAEL) }
    var betAmount by remember { mutableIntStateOf(25) }
    val activeGenre = state.radioState.station?.genre ?: RadioGenre.LOFI
    val r = state.roomState
    val rumble = state.liveRumble

    val rafaelHpAnim by animateFloatAsState(rumble.rafaelHp / 100f, label = "r_hp")
    val texasHpAnim by animateFloatAsState(rumble.texasHp / 100f, label = "t_hp")

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("rumble_screen"),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header Wallet + Active Genre Buff
        item {
            StudioCard(borderColor = VioletRumble.copy(alpha = 0.55f)) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("⚔️ Radio Rumble Arena", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                            Text("W ${r.rafaelWins} – ${r.texasWins} W", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = BeerAmber.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, BeerAmber.copy(alpha = 0.5f)),
                        ) {
                            Text(
                                "🪙 ${r.buzzBucks} Bucks",
                                style = MaterialTheme.typography.labelLarge,
                                color = BeerAmber,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = CarbonChip,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "🎵 Station Buff: ${activeGenre.label} (${activeGenre.bpm} BPM)",
                                style = MaterialTheme.typography.labelLarge,
                                color = StudioBlue,
                            )
                            Text(activeGenre.effect, style = MaterialTheme.typography.labelSmall, color = EmeraldLive)
                        }
                    }
                    if (r.buzzBucks < 20) {
                        TextButton(onClick = onClaimBailout) {
                            Text("Low on Bucks? Claim +${StudioCatalog.BAILOUT_BUCKS} Bailout", color = BeerAmber)
                        }
                    }
                }
            }
        }

        // Arena Ring (Fighters + HP Bars)
        item {
            StudioCard(borderColor = if (rumble.isFighting) LiveRed else CarbonBorder) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (rumble.isFighting) {
                        LivePill("FIGHT IN PROGRESS", LiveRed)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FighterCard(
                            user = RoomUser.RAFAEL,
                            displayName = state.displayNameOf(RoomUser.RAFAEL),
                            stats = rafaelStats,
                            hpFraction = rafaelHpAnim,
                            hpText = "${rumble.rafaelHp} HP",
                            accent = CornerBlue,
                            selected = pickedFighter == RoomUser.RAFAEL,
                            onSelect = { pickedFighter = RoomUser.RAFAEL },
                            modifier = Modifier.weight(1f),
                        )
                        FighterCard(
                            user = RoomUser.TEXAS,
                            displayName = state.displayNameOf(RoomUser.TEXAS),
                            stats = texasStats,
                            hpFraction = texasHpAnim,
                            hpText = "${rumble.texasHp} HP",
                            accent = CornerRed,
                            selected = pickedFighter == RoomUser.TEXAS,
                            onSelect = { pickedFighter = RoomUser.TEXAS },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    // Bet Picker
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Bet:", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                        listOf(0, 25, 50, 100).forEach { amt ->
                            val active = betAmount == amt
                            Surface(
                                modifier = Modifier
                                    .clickable { betAmount = amt }
                                    .testTag("rumble_bet_$amt"),
                                shape = RoundedCornerShape(8.dp),
                                color = if (active) BeerAmber else CarbonChip,
                            ) {
                                Text(
                                    if (amt == 0) "Free" else "$amt",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (active) Color(0xFF1A1200) else TextPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }

                    Button(
                        onClick = { onStartMatch(pickedFighter, betAmount) },
                        enabled = !rumble.isFighting,
                        colors = ButtonDefaults.buttonColors(containerColor = LiveRed, contentColor = Color.White),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("rumble_start_button"),
                    ) {
                        Text(
                            if (rumble.isFighting) "Rumble in progress…" else "Start Rumble (Pick: ${state.displayNameOf(pickedFighter)})",
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    if (rumble.lines.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = CarbonChip,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                rumble.lines.forEach { line ->
                                    Text(line, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Life Status Buff Chips
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (state.isIdentityVerified) {
                        "Your Life Status Buffs (${state.displayNameOf(state.activeUser)})"
                    } else {
                        "Life Status Buffs (Syncing…)"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StudioCatalog.LIFE_STATUSES.forEach { status ->
                        val active = state.activeStatusKeys.contains(status.key)
                        val editable = state.isIdentityVerified
                        Surface(
                            modifier = Modifier
                                .then(if (editable) Modifier.clickable { onToggleLifeStatus(status.key) } else Modifier)
                                .testTag("rumble_status_${status.key}"),
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) EmeraldLive.copy(alpha = 0.2f) else CarbonChip,
                            border = BorderStroke(1.dp, if (active) EmeraldLive else CarbonBorder),
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                Text(
                                    "${status.icon} ${status.label}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (active) EmeraldLive else TextPrimary,
                                )
                                Text(status.effect, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                        }
                    }
                }
            }
        }

        // Match History
        item {
            Text("Recent Matches", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        }
        if (state.rumbleMatches.isEmpty()) {
            item {
                StudioEmptyState("🏟️", "No matches yet", "Pick a corner, place your Buzz Bucks bet, and start a rumble.")
            }
        } else {
            items(state.rumbleMatches, key = { it.id }) { match ->
                StudioCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(match.summary, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                            Text("Radio: ${match.stationName}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                        Spacer(Modifier.width(8.dp))
                        val payoutText = when {
                            match.payout > 0 -> "+${match.payout}"
                            match.payout < 0 -> "${match.payout}"
                            else -> "0"
                        }
                        Text(
                            text = "🪙 $payoutText",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (match.payout > 0) EmeraldLive else if (match.payout < 0) LiveRed else TextSecondary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FighterCard(
    user: RoomUser,
    displayName: String,
    stats: RumbleStats,
    hpFraction: Float,
    hpText: String,
    accent: Color,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .clickable(onClick = onSelect)
            .testTag("fighter_card_${user.id}"),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) accent.copy(alpha = 0.14f) else CarbonChip,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) accent else CarbonBorder),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            UserBadgeAvatar(user, size = 44.dp)
            Text(displayName, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            LinearProgressIndicator(
                progress = { hpFraction.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                color = accent,
                trackColor = Color.Black.copy(alpha = 0.4f),
            )
            Text(hpText, style = MaterialTheme.typography.labelSmall, color = accent)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("STR ${stats.strength}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Text("SPD ${stats.speed}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("END ${stats.endurance}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Text("CHA ${stats.chaos}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            }
            Text("LCK ${stats.luck}", style = MaterialTheme.typography.labelSmall, color = BeerAmber)
            if (selected) {
                Text("✓ Your pick", style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.Bold)
            }
        }
    }
}
