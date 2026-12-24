package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.RoomUser
import com.example.data.StudioCatalog
import com.example.ui.StudioUiState
import com.example.ui.components.LivePill
import com.example.ui.components.StudioCard
import com.example.ui.components.UserBadgeAvatar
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
import com.example.ui.theme.WaterBlue

@Composable
fun LoungeScreen(
    state: StudioUiState,
    onToggleParty: () -> Unit,
    onStartActivity: (String) -> Unit,
    onStopActivity: () -> Unit,
    onAdjustDrinks: (RoomUser, Int) -> Unit,
    onAdjustWater: (RoomUser, Int) -> Unit,
    onToggleMeal: (RoomUser, Boolean) -> Unit,
    onSaveSleep: (RoomUser, String, String) -> Unit,
) {
    var showActivityPicker by remember { mutableStateOf(false) }
    var editingSleepFor by remember { mutableStateOf<RoomUser?>(null) }
    var selectedStoreId by remember { mutableStateOf(StudioCatalog.SUPERMARKET_DEALS.first().id) }

    val r = state.roomState
    val rafaelSession = state.activeRafaelSession
    val texasSession = state.activeTexasSession
    val mySession = if (state.activeUser == RoomUser.RAFAEL) rafaelSession else texasSession
    val myElapsedSec = mySession?.let { ((state.nowMs - it.startedAt) / 1000L).coerceAtLeast(0L) } ?: 0L
    val canEditRafael = state.isOwnUser(RoomUser.RAFAEL)
    val canEditTexas = state.isOwnUser(RoomUser.TEXAS)

    LaunchedEffect(state.activeUserIdVerified) {
        if (editingSleepFor != null && !state.isOwnUser(editingSleepFor!!)) {
            editingSleepFor = null
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("lounge_screen"),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Party Mode Banner Switch
        item {
            StudioCard(
                borderColor = if (r.partyMode) PartyMagenta else CarbonBorder,
                containerColor = if (r.partyMode) PartyMagenta.copy(alpha = 0.14f) else CarbonElevated,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (r.partyMode) "🪩 Party Mode ON" else "Party Mode",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (r.partyMode) PartyMagenta else TextPrimary,
                        )
                        Text(
                            text = if (r.partyMode) "Neon accents active & beer toast ready." else "Toggle for neon glow & drink counter vibes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                    Switch(
                        checked = r.partyMode,
                        onCheckedChange = { onToggleParty() },
                        modifier = Modifier.testTag("lounge_party_switch"),
                    )
                }
            }
        }

        // Live Status Tracker with Timer & Play-by-Play Commentary
        item {
            StudioCard(borderColor = if (mySession?.activityId?.startsWith("ffxiv_") == true) FfxivCyan.copy(alpha = 0.6f) else CarbonBorder) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Live Status Timer", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Button(
                            onClick = { showActivityPicker = true },
                            enabled = state.isIdentityVerified,
                            colors = ButtonDefaults.buttonColors(containerColor = CarbonChip, contentColor = StudioBlue),
                            modifier = Modifier.testTag("status_picker_button"),
                        ) {
                            Text("Set My Status")
                        }
                    }

                    UserStatusRow(
                        user = RoomUser.RAFAEL,
                        displayName = state.displayNameOf(RoomUser.RAFAEL),
                        isMe = canEditRafael,
                        sessionActivityId = rafaelSession?.activityId,
                        startedAt = rafaelSession?.startedAt,
                        nowMs = state.nowMs,
                        canStop = canEditRafael && rafaelSession != null,
                        onStop = onStopActivity,
                    )
                    UserStatusRow(
                        user = RoomUser.TEXAS,
                        displayName = state.displayNameOf(RoomUser.TEXAS),
                        isMe = canEditTexas,
                        sessionActivityId = texasSession?.activityId,
                        startedAt = texasSession?.startedAt,
                        nowMs = state.nowMs,
                        canStop = canEditTexas && texasSession != null,
                        onStop = onStopActivity,
                    )

                    if (mySession != null) {
                        val commentary = StudioCatalog.statusCommentary(mySession.activityId, myElapsedSec)
                        if (commentary != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = FfxivCyan.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, FfxivCyan.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(commentary.emoji, fontSize = 18.sp)
                                    Text(commentary.line, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Beer Counter Card
        item {
            StudioCard(borderColor = BeerAmber.copy(alpha = 0.5f)) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("🍺 Drink Counter", style = MaterialTheme.typography.titleMedium, color = BeerAmber)
                        Text(
                            "Total: ${r.rafaelDrinks + r.texasDrinks}",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextSecondary,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CounterTile(
                            user = RoomUser.RAFAEL,
                            displayName = state.displayNameOf(RoomUser.RAFAEL),
                            count = r.rafaelDrinks,
                            accent = BeerAmber,
                            isEditable = canEditRafael,
                            onMinus = { onAdjustDrinks(RoomUser.RAFAEL, -1) },
                            onPlus = { onAdjustDrinks(RoomUser.RAFAEL, 1) },
                            modifier = Modifier.weight(1f),
                            testTagPrefix = "drinks_rafael",
                        )
                        CounterTile(
                            user = RoomUser.TEXAS,
                            displayName = state.displayNameOf(RoomUser.TEXAS),
                            count = r.texasDrinks,
                            accent = BeerAmber,
                            isEditable = canEditTexas,
                            onMinus = { onAdjustDrinks(RoomUser.TEXAS, -1) },
                            onPlus = { onAdjustDrinks(RoomUser.TEXAS, 1) },
                            modifier = Modifier.weight(1f),
                            testTagPrefix = "drinks_texas",
                        )
                    }
                }
            }
        }

        // Wellbeing: Water, Meals & Sleep Tracker
        item {
            StudioCard {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Wellbeing & Daily Check", style = MaterialTheme.typography.titleMedium, color = TextPrimary)

                    // Water goal rows
                    WaterRow(
                        user = RoomUser.RAFAEL,
                        displayName = state.displayNameOf(RoomUser.RAFAEL),
                        glasses = r.rafaelWater,
                        isEditable = canEditRafael,
                        onMinus = { onAdjustWater(RoomUser.RAFAEL, -1) },
                        onPlus = { onAdjustWater(RoomUser.RAFAEL, 1) },
                    )
                    WaterRow(
                        user = RoomUser.TEXAS,
                        displayName = state.displayNameOf(RoomUser.TEXAS),
                        glasses = r.texasWater,
                        isEditable = canEditTexas,
                        onMinus = { onAdjustWater(RoomUser.TEXAS, -1) },
                        onPlus = { onAdjustWater(RoomUser.TEXAS, 1) },
                    )

                    // Meals ticks
                    val mealsDone = listOf(r.rafaelLunch, r.rafaelDinner, r.texasLunch, r.texasDinner).count { it }
                    val rName = state.displayNameOf(RoomUser.RAFAEL)
                    val tName = state.displayNameOf(RoomUser.TEXAS)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Meals Progress", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                            Text("$mealsDone / 4 ticked", style = MaterialTheme.typography.labelSmall, color = EmeraldLive)
                        }
                        LinearProgressIndicator(
                            progress = { mealsDone / 4f },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                            color = EmeraldLive,
                            trackColor = CarbonChip,
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MealChip(
                                label = "$rName · Lunch",
                                done = r.rafaelLunch,
                                isEditable = canEditRafael,
                                testTag = "meal_rafael_lunch",
                                modifier = Modifier.weight(1f),
                            ) { onToggleMeal(RoomUser.RAFAEL, true) }
                            MealChip(
                                label = "$rName · Dinner",
                                done = r.rafaelDinner,
                                isEditable = canEditRafael,
                                testTag = "meal_rafael_dinner",
                                modifier = Modifier.weight(1f),
                            ) { onToggleMeal(RoomUser.RAFAEL, false) }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MealChip(
                                label = "$tName · Lunch",
                                done = r.texasLunch,
                                isEditable = canEditTexas,
                                testTag = "meal_texas_lunch",
                                modifier = Modifier.weight(1f),
                            ) { onToggleMeal(RoomUser.TEXAS, true) }
                            MealChip(
                                label = "$tName · Dinner",
                                done = r.texasDinner,
                                isEditable = canEditTexas,
                                testTag = "meal_texas_dinner",
                                modifier = Modifier.weight(1f),
                            ) { onToggleMeal(RoomUser.TEXAS, false) }
                        }
                    }

                    // Sleep times & verdict
                    val rSleep = StudioCatalog.computeSleepMinutes(r.rafaelBed, r.rafaelWake)
                    val tSleep = StudioCatalog.computeSleepMinutes(r.texasBed, r.texasWake)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SleepCard(
                            user = RoomUser.RAFAEL,
                            displayName = rName,
                            bed = r.rafaelBed,
                            wake = r.rafaelWake,
                            sleepMin = rSleep,
                            isEditable = canEditRafael,
                            modifier = Modifier.weight(1f),
                        ) {
                            editingSleepFor = RoomUser.RAFAEL
                        }
                        SleepCard(
                            user = RoomUser.TEXAS,
                            displayName = tName,
                            bed = r.texasBed,
                            wake = r.texasWake,
                            sleepMin = tSleep,
                            isEditable = canEditTexas,
                            modifier = Modifier.weight(1f),
                        ) {
                            editingSleepFor = RoomUser.TEXAS
                        }
                    }
                    StudioCatalog.sleepVerdict(rSleep, tSleep)?.let { verdict ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = CarbonChip,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(verdict, style = MaterialTheme.typography.bodySmall, color = TextPrimary, modifier = Modifier.padding(10.dp))
                        }
                    }
                }
            }
        }

        // Studio Pets Card (reusing real repo sprites!)
        item {
            StudioCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
                        Image(
                            painter = painterResource(R.drawable.pet_cat_front),
                            contentDescription = "Studio cat",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(56.dp),
                        )
                        Image(
                            painter = painterResource(R.drawable.pet_kitten_front),
                            contentDescription = "Studio kitten",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(48.dp).align(Alignment.Bottom),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Room Pets on Duty", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text("Keeping watch over the broadcast desk while you stream & chat.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }
            }
        }

        // Portugal Supermarket Deals Snapshot
        item {
            val activeStore = StudioCatalog.SUPERMARKET_DEALS.find { it.id == selectedStoreId }
                ?: StudioCatalog.SUPERMARKET_DEALS.first()
            StudioCard(borderColor = EmeraldLive.copy(alpha = 0.4f)) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("🛒 Portugal Radio Deals", style = MaterialTheme.typography.titleMedium, color = EmeraldLive)
                        Text(activeStore.validity, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        StudioCatalog.SUPERMARKET_DEALS.forEach { store ->
                            val selected = store.id == activeStore.id
                            Surface(
                                modifier = Modifier
                                    .clickable { selectedStoreId = store.id }
                                    .testTag("deal_store_${store.id}"),
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) EmeraldLive else CarbonChip,
                            ) {
                                Text(
                                    store.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) Color(0xFF06150E) else TextSecondary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }
                    activeStore.items.forEach { deal ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (deal.delicious) BeerAmber.copy(alpha = 0.12f) else CarbonChip,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = LiveRed.copy(alpha = 0.2f),
                                ) {
                                    Text(
                                        "-${deal.discountPct}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LiveRed,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        (if (deal.delicious) "🍰 " else "") + deal.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(deal.note, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(deal.price, style = MaterialTheme.typography.labelLarge, color = EmeraldLive)
                                    deal.oldPrice?.let {
                                        Text(
                                            it,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary,
                                            textDecoration = TextDecoration.LineThrough,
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

    if (showActivityPicker) {
        ActivityPickerDialog(
            onDismiss = { showActivityPicker = false },
            onSelect = { id ->
                onStartActivity(id)
                showActivityPicker = false
            },
        )
    }

    editingSleepFor?.let { user ->
        if (state.isOwnUser(user)) {
            val curBed = if (user == RoomUser.RAFAEL) r.rafaelBed else r.texasBed
            val curWake = if (user == RoomUser.RAFAEL) r.rafaelWake else r.texasWake
            SleepEditDialog(
                user = user,
                displayName = state.displayNameOf(user),
                initialBed = curBed,
                initialWake = curWake,
                onDismiss = { editingSleepFor = null },
                onSave = { bed, wake ->
                    onSaveSleep(user, bed, wake)
                    editingSleepFor = null
                },
            )
        }
    }
}

@Composable
private fun UserStatusRow(
    user: RoomUser,
    displayName: String,
    isMe: Boolean,
    sessionActivityId: String?,
    startedAt: Long?,
    nowMs: Long,
    canStop: Boolean,
    onStop: () -> Unit,
) {
    val activity = sessionActivityId?.let { StudioCatalog.activityOf(it) }
    val elapsedSec = startedAt?.let { ((nowMs - it) / 1000L).coerceAtLeast(0L) } ?: 0L
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = CarbonChip,
        border = if (isMe) BorderStroke(1.dp, StudioBlue.copy(alpha = 0.45f)) else null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            UserBadgeAvatar(user, size = 32.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${displayName}${if (isMe) " (You)" else ""} · ${activity?.let { "${it.emoji} ${it.label}" } ?: "Idle"}",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (startedAt != null) {
                    Text(
                        text = StudioCatalog.formatFullClock(elapsedSec),
                        style = MaterialTheme.typography.labelMedium,
                        color = EmeraldLive,
                    )
                }
            }
            if (canStop) {
                IconButton(onClick = onStop) {
                    Icon(Icons.Rounded.Stop, contentDescription = "Stop timer", tint = LiveRed)
                }
            } else if (startedAt != null) {
                LivePill("ON", EmeraldLive)
            }
        }
    }
}

@Composable
private fun CounterTile(
    user: RoomUser,
    displayName: String,
    count: Int,
    accent: Color,
    isEditable: Boolean,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = CarbonChip,
        border = BorderStroke(1.dp, if (isEditable) accent.copy(alpha = 0.6f) else CarbonBorder),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "${user.emoji} $displayName",
                style = MaterialTheme.typography.labelLarge,
                color = if (isEditable) TextPrimary else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "$count",
                style = MaterialTheme.typography.headlineMedium,
                color = if (isEditable) accent else accent.copy(alpha = 0.7f),
            )
            if (isEditable) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = onMinus, modifier = Modifier.testTag("${testTagPrefix}_minus")) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Decrease drinks", tint = TextSecondary)
                    }
                    IconButton(onClick = onPlus, modifier = Modifier.testTag("${testTagPrefix}_plus")) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add drink", tint = accent)
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("${testTagPrefix}_readonly"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "View only",
                        tint = TextSecondary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text("View only", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
            }
        }
    }
}

@Composable
private fun WaterRow(
    user: RoomUser,
    displayName: String,
    glasses: Int,
    isEditable: Boolean,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("💧", fontSize = 18.sp)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = if (isEditable) "$displayName (You)" else displayName,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isEditable) TextPrimary else TextSecondary,
                )
                Text("$glasses / ${StudioCatalog.WATER_DAILY_GOAL}", style = MaterialTheme.typography.labelSmall, color = WaterBlue)
            }
            LinearProgressIndicator(
                progress = { (glasses.toFloat() / StudioCatalog.WATER_DAILY_GOAL).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                color = WaterBlue,
                trackColor = CarbonChip,
            )
        }
        if (isEditable) {
            IconButton(onClick = onMinus, modifier = Modifier.testTag("water_${user.id}_minus")) {
                Icon(Icons.Rounded.Remove, contentDescription = "Less water", tint = TextSecondary, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onPlus, modifier = Modifier.testTag("water_${user.id}_plus")) {
                Icon(Icons.Rounded.Add, contentDescription = "Add water glass", tint = WaterBlue, modifier = Modifier.size(18.dp))
            }
        } else {
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .height(48.dp)
                    .testTag("water_${user.id}_readonly"),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(end = 8.dp),
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = "View only", tint = TextSecondary, modifier = Modifier.size(14.dp))
                    Text("View only", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
            }
        }
    }
}

@Composable
private fun MealChip(
    label: String,
    done: Boolean,
    isEditable: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier
            .then(if (isEditable) Modifier.clickable(onClick = onClick) else Modifier)
            .testTag(testTag),
        shape = RoundedCornerShape(10.dp),
        color = if (done) EmeraldLive.copy(alpha = if (isEditable) 0.16f else 0.08f) else CarbonChip,
        border = BorderStroke(1.dp, if (done) EmeraldLive.copy(alpha = if (isEditable) 1f else 0.45f) else CarbonBorder),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (done) EmeraldLive.copy(alpha = if (isEditable) 1f else 0.6f) else TextSecondary,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (done) EmeraldLive.copy(alpha = if (isEditable) 1f else 0.7f) else if (isEditable) TextPrimary else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (!isEditable) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = "View only",
                    tint = TextSecondary,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}

@Composable
private fun SleepCard(
    user: RoomUser,
    displayName: String,
    bed: String,
    wake: String,
    sleepMin: Int?,
    isEditable: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier
            .then(if (isEditable) Modifier.clickable(onClick = onClick) else Modifier)
            .testTag("sleep_card_${user.id}"),
        shape = RoundedCornerShape(12.dp),
        color = CarbonChip,
        border = BorderStroke(1.dp, if (isEditable) StudioBlue.copy(alpha = 0.45f) else CarbonBorder),
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "😴 $displayName",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isEditable) TextPrimary else TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (!isEditable) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "View only",
                        tint = TextSecondary,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
            Text("$bed → $wake", style = MaterialTheme.typography.bodySmall, color = StudioBlue)
            Text(
                text = sleepMin?.let { "${it / 60}h ${it % 60}m" } ?: if (isEditable) "Tap to edit" else "Not set",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
            )
        }
    }
}

@Composable
private fun ActivityPickerDialog(onDismiss: () -> Unit, onSelect: (String) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CarbonElevated,
        title = { Text("What are you up to?", color = TextPrimary) },
        text = {
            LazyColumn(
                modifier = Modifier.height(340.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StudioCatalog.ACTIVITY_GROUPS.forEach { group ->
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(group.label, style = MaterialTheme.typography.labelLarge, color = StudioBlue)
                            group.activities.chunked(2).forEach { pair ->
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    pair.forEach { act ->
                                        Surface(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable { onSelect(act.id) },
                                            shape = RoundedCornerShape(10.dp),
                                            color = CarbonChip,
                                        ) {
                                            Text(
                                                "${act.emoji} ${act.label}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(10.dp),
                                            )
                                        }
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun SleepEditDialog(
    user: RoomUser,
    displayName: String,
    initialBed: String,
    initialWake: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var bed by remember { mutableStateOf(initialBed) }
    var wake by remember { mutableStateOf(initialWake) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CarbonElevated,
        title = { Text("Sleep Times · $displayName", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = bed, onValueChange = { bed = it }, label = { Text("Bedtime (HH:MM)") }, singleLine = true)
                OutlinedTextField(value = wake, onValueChange = { wake = it }, label = { Text("Wake time (HH:MM)") }, singleLine = true)
            }
        },
        confirmButton = { Button(onClick = { onSave(bed, wake) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
