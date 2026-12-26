package com.example.ui.screens

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BetPick
import com.example.data.BetStatus
import com.example.data.CuntyBetsBet
import com.example.data.CuntyBetsClient
import com.example.data.CuntyBetsEngine
import com.example.data.CuntyBetsEvent
import com.example.data.CuntyBetsWallet
import com.example.data.CuntyEventType
import com.example.data.CuntyLeagueId
import com.example.data.LeagueFeedStatus
import com.example.data.MatchStatus
import com.example.data.RoomUser
import com.example.data.SaltRankTone
import com.example.data.SaltyTagTone
import com.example.data.SoccerMatch
import com.example.data.SoccerTeam
import com.example.ui.StudioUiState
import com.example.ui.components.LivePill
import com.example.ui.components.StudioCard
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.UserBadgeAvatar
import com.example.ui.theme.BeerAmber
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonCard
import com.example.ui.theme.CarbonChip
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CornerBlue
import com.example.ui.theme.CornerRed
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.LiveRed
import com.example.ui.theme.PartyMagenta
import com.example.ui.theme.StudioBlue
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

private val teamLogoCache = LruCache<String, ImageBitmap>(48)

private enum class CuntySubTab(val id: String, val label: String) {
    MATCHES("matches", "Matches"),
    FEED("feed", "Salt Feed"),
    SLIPS("slips", "Slips"),
    BOARD("board", "Board"),
}

private enum class CuntyStatusFilter(val label: String) {
    ALL("All"),
    LIVE("🔴 Live"),
    OPEN("🟢 Bettable"),
    FINAL("✅ Results"),
}

@Composable
fun CuntyBetsScreen(
    state: StudioUiState,
    onRefresh: (force: Boolean) -> Unit,
    onPlaceBet: (matchId: String, pick: BetPick, amountCents: Int, allIn: Boolean, label: String) -> Unit,
    onCancelBet: (matchId: String) -> Unit,
    onClaimBailout: () -> Unit,
    onPostShout: (shoutId: String) -> Unit,
    onShareSlipToChat: (CuntyBetsBet) -> Unit,
) {
    var activeSubTab by remember { mutableStateOf(CuntySubTab.MATCHES) }
    var leagueFilter by remember { mutableStateOf<CuntyLeagueId?>(null) }
    var statusFilter by remember { mutableStateOf(CuntyStatusFilter.ALL) }
    var searchText by remember { mutableStateOf("") }
    var showOpenSlips by remember { mutableStateOf(true) }

    val cb = state.cuntyBets
    val payload = cb.payload
    val matches = payload?.matches.orEmpty()
    val wallets = payload?.wallets.orEmpty()
    val bets = payload?.bets.orEmpty()
    val events = payload?.events.orEmpty()
    val feeds = payload?.feeds.orEmpty()

    val myRemoteUid = state.myRemoteUserId ?: state.remoteUserIdFor(state.activeUser)
    val myBalanceCents = state.myCuntyBetsBalanceCents
    val myOpenBets = remember(bets, myRemoteUid) {
        if (myRemoteUid == null) emptyList()
        else bets.filter { it.userId == myRemoteUid && it.status == BetStatus.OPEN }
    }
    val canClaimBailout = !cb.isReadOnlyFallback &&
        myRemoteUid != null &&
        myBalanceCents == 0 &&
        myOpenBets.isEmpty()

    val betsByMatch = remember(bets) {
        bets.groupBy { it.matchId }
    }

    val counts = remember(matches) {
        val live = matches.count { it.status == MatchStatus.LIVE }
        val open = matches.count { it.bettingOpen }
        val finals = matches.count { it.status == MatchStatus.FINAL }
        val byLeague = CuntyLeagueId.entries.associateWith { lg -> matches.count { it.league == lg } }
        MatchCounts(live = live, open = open, finalCount = finals, byLeague = byLeague)
    }

    val filteredMatches = remember(matches, leagueFilter, statusFilter, searchText) {
        val q = searchText.trim().lowercase(Locale.US)
        matches.filter { m ->
            if (leagueFilter != null && m.league != leagueFilter) return@filter false
            if (statusFilter == CuntyStatusFilter.LIVE && m.status != MatchStatus.LIVE) return@filter false
            if (statusFilter == CuntyStatusFilter.OPEN && !m.bettingOpen) return@filter false
            if (statusFilter == CuntyStatusFilter.FINAL && m.status != MatchStatus.FINAL) return@filter false
            if (q.isNotEmpty()) {
                val hay = "${m.home.name} ${m.home.shortName} ${m.away.name} ${m.away.shortName} ${m.league.displayName}"
                    .lowercase(Locale.US)
                if (!hay.contains(q)) return@filter false
            }
            true
        }
    }

    val isUnfiltered = leagueFilter == null && statusFilter == CuntyStatusFilter.ALL && searchText.isBlank()
    val spotlightMatch = remember(filteredMatches, bets, isUnfiltered) {
        if (!isUnfiltered) null else CuntyBetsEngine.pickSpotlightMatch(filteredMatches, bets)
    }
    val gridMatches = remember(filteredMatches, spotlightMatch) {
        if (spotlightMatch == null) filteredMatches else filteredMatches.filter { it.id != spotlightMatch.id }
    }

    val openSlipsCount = remember(bets) { bets.count { it.status == BetStatus.OPEN } }
    val settledSlipsCount = remember(bets) { bets.count { it.status != BetStatus.OPEN } }
    val displayedSlips = remember(bets, showOpenSlips) {
        bets.filter { if (showOpenSlips) it.status == BetStatus.OPEN else it.status != BetStatus.OPEN }
    }

    val interactionsEnabled = !cb.isMutating && !cb.isReadOnlyFallback && state.isIdentityVerified

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("cuntybets_screen"),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header + Radio Coins Wallets
        item(key = "header") {
            CuntyBetsHeaderCard(
                state = state,
                wallets = wallets,
                bets = bets,
                liveCount = counts.live,
                isRefreshing = cb.isRefreshing || cb.isLoading,
                isMutating = cb.isMutating,
                isReadOnlyFallback = cb.isReadOnlyFallback,
                canClaimBailout = canClaimBailout,
                onRefresh = { onRefresh(true) },
                onClaimBailout = onClaimBailout,
            )
        }

        // Sub-Tab Switcher
        item(key = "subtabs") {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = CarbonCard,
                border = BorderStroke(1.dp, CarbonBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    CuntySubTab.entries.forEach { tab ->
                        val selected = activeSubTab == tab
                        val label = when (tab) {
                            CuntySubTab.SLIPS -> "Slips ($openSlipsCount)"
                            else -> tab.label
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) BeerAmber.copy(alpha = 0.2f) else Color.Transparent,
                            border = if (selected) BorderStroke(1.dp, BeerAmber.copy(alpha = 0.55f)) else null,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { activeSubTab = tab }
                                .testTag("cuntybets_subtab_${tab.id}"),
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) BeerAmber else TextSecondary,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(vertical = 9.dp, horizontal = 4.dp),
                            )
                        }
                    }
                }
            }
        }

        when (activeSubTab) {
            CuntySubTab.MATCHES -> {
                item(key = "filters") {
                    MatchesFilterBar(
                        totalCount = matches.size,
                        counts = counts,
                        leagueFilter = leagueFilter,
                        statusFilter = statusFilter,
                        searchText = searchText,
                        onLeagueChange = { leagueFilter = it },
                        onStatusChange = { statusFilter = it },
                        onSearchChange = { searchText = it },
                    )
                }

                when {
                    cb.isLoading && payload == null -> {
                        item(key = "loading") {
                            StudioCard {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    CircularProgressIndicator(
                                        color = BeerAmber,
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        "Loading live scores & SaltyBet odds…",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                    )
                                }
                            }
                        }
                    }
                    cb.error != null && payload == null -> {
                        item(key = "error") {
                            StudioCard(
                                borderColor = LiveRed.copy(alpha = 0.5f),
                                containerColor = LiveRed.copy(alpha = 0.08f),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(18.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        "Couldn't load CuntyBets matches right now.",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = LiveRed,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        cb.error,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        textAlign = TextAlign.Center,
                                    )
                                    Button(
                                        onClick = { onRefresh(true) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = CarbonElevated,
                                            contentColor = TextPrimary,
                                        ),
                                    ) {
                                        Text("Try again")
                                    }
                                }
                            }
                        }
                    }
                    filteredMatches.isEmpty() -> {
                        item(key = "empty_matches") {
                            StudioCard {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text("⚽", fontSize = 28.sp)
                                    Text(
                                        "No matches found for this filter right now.",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                        textAlign = TextAlign.Center,
                                    )
                                    Text(
                                        "Try switching back to All Leagues or clearing your club search.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        textAlign = TextAlign.Center,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                leagueFilter = null
                                                statusFilter = CuntyStatusFilter.ALL
                                                searchText = ""
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = CarbonElevated,
                                                contentColor = TextPrimary,
                                            ),
                                        ) {
                                            Text("Show all games")
                                        }
                                        OutlinedButton(
                                            onClick = { onRefresh(true) },
                                            border = BorderStroke(1.dp, CarbonBorder),
                                        ) {
                                            Text("Refresh ESPN feed", color = TextPrimary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        if (spotlightMatch != null) {
                            item(key = "spotlight_${spotlightMatch.id}") {
                                CuntyBetsMatchCard(
                                    match = spotlightMatch,
                                    myRemoteUid = myRemoteUid,
                                    myBalanceCents = myBalanceCents,
                                    matchBets = betsByMatch[spotlightMatch.id].orEmpty(),
                                    nowMs = state.nowMs,
                                    busy = !interactionsEnabled,
                                    featured = true,
                                    nameOfRemote = state::displayNameForRemoteUser,
                                    onPlaceBet = onPlaceBet,
                                    onCancelBet = onCancelBet,
                                )
                            }
                        }
                        items(gridMatches, key = { it.id }) { match ->
                            CuntyBetsMatchCard(
                                match = match,
                                myRemoteUid = myRemoteUid,
                                myBalanceCents = myBalanceCents,
                                matchBets = betsByMatch[match.id].orEmpty(),
                                nowMs = state.nowMs,
                                busy = !interactionsEnabled,
                                featured = false,
                                nameOfRemote = state::displayNameForRemoteUser,
                                onPlaceBet = onPlaceBet,
                                onCancelBet = onCancelBet,
                            )
                        }
                    }
                }

                if (feeds.isNotEmpty()) {
                    item(key = "feed_footer") {
                        FeedStatusFooter(
                            feeds = feeds,
                            updatedAt = payload?.updatedAt,
                        )
                    }
                }
            }

            CuntySubTab.FEED -> {
                item(key = "shout_bar") {
                    SaltShoutBar(
                        enabled = interactionsEnabled,
                        onPostShout = onPostShout,
                    )
                }
                if (events.isEmpty()) {
                    item(key = "empty_feed") {
                        StudioEmptyState(
                            iconEmoji = "🧂",
                            title = "Salt Feed is quiet",
                            subtitle = "Pick any odds button (1 · X · 2) on an open match to bet your Radio Coins — wagers, upsets, and salt show up live here!",
                        )
                    }
                } else {
                    items(events, key = { it.id }) { ev ->
                        SaltEventCard(event = ev)
                    }
                }
            }

            CuntySubTab.SLIPS -> {
                item(key = "slips_toggle") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TogglePillButton(
                            text = "Open ($openSlipsCount)",
                            selected = showOpenSlips,
                            onClick = { showOpenSlips = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("cuntybets_slips_open_tab"),
                        )
                        TogglePillButton(
                            text = "Settled ($settledSlipsCount)",
                            selected = !showOpenSlips,
                            onClick = { showOpenSlips = false },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("cuntybets_slips_settled_tab"),
                        )
                    }
                }
                if (displayedSlips.isEmpty()) {
                    item(key = "empty_slips") {
                        StudioEmptyState(
                            iconEmoji = "🎟️",
                            title = if (showOpenSlips) "No open slips right now" else "No settled slips yet",
                            subtitle = if (showOpenSlips) {
                                "Pick a game in Matches to get action!"
                            } else {
                                "Open bets settle automatically at Full Time."
                            },
                        )
                    }
                } else {
                    items(displayedSlips, key = { it.id }) { bet ->
                        SlipCard(
                            bet = bet,
                            playerName = state.displayNameForRemoteUser(bet.userId),
                            isMine = myRemoteUid != null && bet.userId == myRemoteUid,
                            onShareSlip = { onShareSlipToChat(bet) },
                        )
                    }
                }
            }

            CuntySubTab.BOARD -> {
                items(RoomUser.entries, key = { "board_${it.id}" }) { user ->
                    val uid = state.remoteUserIdFor(user)
                    val wallet = uid?.let { id -> wallets.firstOrNull { it.userId == id } }
                    LeaderboardPlayerCard(
                        user = user,
                        displayName = state.displayNameOf(user),
                        wallet = wallet,
                    )
                }
                item(key = "rules") {
                    SaltyRulesCard()
                }
            }
        }
    }
}

private data class MatchCounts(
    val live: Int,
    val open: Int,
    val finalCount: Int,
    val byLeague: Map<CuntyLeagueId, Int>,
)

@Composable
private fun CuntyBetsHeaderCard(
    state: StudioUiState,
    wallets: List<CuntyBetsWallet>,
    bets: List<CuntyBetsBet>,
    liveCount: Int,
    isRefreshing: Boolean,
    isMutating: Boolean,
    isReadOnlyFallback: Boolean,
    canClaimBailout: Boolean,
    onRefresh: () -> Unit,
    onClaimBailout: () -> Unit,
) {
    StudioCard(
        borderColor = BeerAmber.copy(alpha = 0.45f),
        containerColor = CarbonCard,
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.linearGradient(
                        listOf(
                            Color(0xFF1A1610),
                            CarbonCard,
                            Color(0xFF23180A),
                        )
                    )
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    Brush.linearGradient(listOf(BeerAmber, CornerRed))
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("🪙", fontSize = 18.sp)
                        }
                        Column {
                            Text(
                                text = "CuntyBets",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Black,
                                color = TextPrimary,
                            )
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = BeerAmber.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, BeerAmber.copy(alpha = 0.45f)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = BeerAmber,
                                        modifier = Modifier.size(11.dp),
                                    )
                                    Text(
                                        "BET YOUR RADIO COINS",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = BeerAmber,
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = "Live results & SaltyBet-style odds for 🇵🇹 Liga Portugal, 🇧🇷 Brasileirão & 🏆 Champions League · €5.00 Radio Coins each · bet €0.01 to all-in!",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }

                Spacer(Modifier.width(8.dp))

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (liveCount > 0) {
                        LivePill("$liveCount LIVE", LiveRed)
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = CarbonElevated,
                        border = BorderStroke(1.dp, CarbonBorder),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(enabled = !isRefreshing, onClick = onRefresh)
                            .testTag("cuntybets_refresh_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            if (isRefreshing) {
                                CircularProgressIndicator(
                                    color = BeerAmber,
                                    strokeWidth = 1.8.dp,
                                    modifier = Modifier.size(13.dp),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Refresh scores",
                                    tint = TextPrimary,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                            Text(
                                "Refresh",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                            )
                        }
                    }
                }
            }

            if (isReadOnlyFallback) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = StudioBlue.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, StudioBlue.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Read-only live view — reconnect web server to place, cancel, or shout bets.",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioBlue,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }

            // Both players' wallets
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RoomUser.entries.forEach { user ->
                    val uid = state.remoteUserIdFor(user)
                    val wallet = uid?.let { id -> wallets.firstOrNull { it.userId == id } }
                    val balanceCents = wallet?.balanceCents ?: CuntyBetsEngine.STARTING_BALANCE_CENTS
                    val openCents = if (uid == null) 0 else bets
                        .filter { it.userId == uid && it.status == BetStatus.OPEN }
                        .sumOf { it.amountCents }
                    val isMe = state.activeUser == user && state.isIdentityVerified
                    WalletCard(
                        user = user,
                        displayName = state.displayNameOf(user),
                        isMe = isMe,
                        wallet = wallet,
                        balanceCents = balanceCents,
                        openCents = openCents,
                        showBailout = isMe && canClaimBailout,
                        bailoutBusy = isMutating,
                        onClaimBailout = onClaimBailout,
                    )
                }
            }
        }
    }
}

@Composable
private fun WalletCard(
    user: RoomUser,
    displayName: String,
    isMe: Boolean,
    wallet: CuntyBetsWallet?,
    balanceCents: Int,
    openCents: Int,
    showBailout: Boolean,
    bailoutBusy: Boolean,
    onClaimBailout: () -> Unit,
) {
    val baseline = CuntyBetsEngine.STARTING_BALANCE_CENTS + (wallet?.bailouts ?: 0) * CuntyBetsEngine.BAILOUT_CENTS
    val netPnl = (balanceCents + openCents) - baseline
    val rank = CuntyBetsEngine.saltRank(wallet?.streak ?: 0)
    val won = wallet?.betsWon ?: 0
    val lost = ((wallet?.betsSettled ?: 0) - won).coerceAtLeast(0)

    val rankColor = when (rank.tone) {
        SaltRankTone.HOT -> EmeraldLive
        SaltRankTone.SALT -> CornerRed
        SaltRankTone.NEUTRAL -> TextSecondary
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF111111).copy(alpha = 0.85f),
        border = BorderStroke(
            width = 1.dp,
            color = if (isMe) BeerAmber.copy(alpha = 0.5f) else CarbonBorder,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    UserBadgeAvatar(user = user, size = 34.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(
                                text = displayName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (isMe) {
                                Text(
                                    text = "(You)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BeerAmber,
                                )
                            }
                        }
                        Text(
                            text = "🪙 Radio Coins",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = BeerAmber.copy(alpha = 0.8f),
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = rankColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, rankColor.copy(alpha = 0.45f)),
                ) {
                    Text(
                        text = "${rank.emoji} ${rank.label}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.ExtraBold,
                        color = rankColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column {
                    Text(
                        text = CuntyBetsEngine.formatRadioCoins(balanceCents),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace,
                        color = BeerAmber,
                    )
                    Text(
                        text = "In play: ${CuntyBetsEngine.formatRadioCoins(openCents)} · Record: ${won}W-${lost}L",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                }

                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val pnlColor = when {
                        netPnl > 0 -> EmeraldLive
                        netPnl < 0 -> CornerRed
                        else -> TextSecondary
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = pnlColor.copy(alpha = 0.14f),
                    ) {
                        Text(
                            text = "${if (netPnl > 0) "+" else ""}${CuntyBetsEngine.formatRadioCoins(netPnl)} P&L",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = pnlColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                    val bestPayout = wallet?.bestPayoutCents ?: 0
                    if (bestPayout > 0) {
                        Text(
                            text = "Best: ${CuntyBetsEngine.formatRadioCoins(bestPayout)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = TextMuted,
                        )
                    }
                }
            }

            if (showBailout) {
                Button(
                    onClick = onClaimBailout,
                    enabled = !bailoutBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BeerAmber,
                        contentColor = Color(0xFF1A1200),
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cuntybets_bailout_button"),
                ) {
                    Text(
                        text = "🧂 Broke! Claim Salty Bailout (+${CuntyBetsEngine.formatRadioCoins(CuntyBetsEngine.BAILOUT_CENTS)} Radio Coins)",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun MatchesFilterBar(
    totalCount: Int,
    counts: MatchCounts,
    leagueFilter: CuntyLeagueId?,
    statusFilter: CuntyStatusFilter,
    searchText: String,
    onLeagueChange: (CuntyLeagueId?) -> Unit,
    onStatusChange: (CuntyStatusFilter) -> Unit,
    onSearchChange: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // League chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FilterPill(
                label = "⚽ All Leagues ($totalCount)",
                selected = leagueFilter == null,
                onClick = { onLeagueChange(null) },
                testTag = "cuntybets_league_all",
            )
            CuntyLeagueId.entries.forEach { lg ->
                val count = counts.byLeague[lg] ?: 0
                FilterPill(
                    label = "${lg.flag} ${lg.shortName} ($count)",
                    selected = leagueFilter == lg,
                    onClick = { onLeagueChange(lg) },
                    testTag = "cuntybets_league_${lg.id}",
                )
            }
        }

        // Status chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            CuntyStatusFilter.entries.forEach { sf ->
                val label = when (sf) {
                    CuntyStatusFilter.ALL -> "All"
                    CuntyStatusFilter.LIVE -> "🔴 Live (${counts.live})"
                    CuntyStatusFilter.OPEN -> "🟢 Bettable (${counts.open})"
                    CuntyStatusFilter.FINAL -> "✅ Results (${counts.finalCount})"
                }
                FilterPill(
                    label = label,
                    selected = statusFilter == sf,
                    onClick = { onStatusChange(sf) },
                    accent = TextPrimary,
                    selectedBg = TextPrimary,
                    selectedContent = Color(0xFF111111),
                )
            }
        }

        // Club search input
        OutlinedTextField(
            value = searchText,
            onValueChange = onSearchChange,
            placeholder = {
                Text(
                    "Find club (Benfica, Porto…)",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp),
                )
            },
            trailingIcon = {
                if (searchText.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear search",
                            tint = TextSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(50),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = BeerAmber.copy(alpha = 0.65f),
                unfocusedBorderColor = CarbonBorder,
                focusedContainerColor = CarbonCard,
                unfocusedContainerColor = CarbonCard,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
            ),
            textStyle = MaterialTheme.typography.bodySmall,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("cuntybets_search_input"),
        )
    }
}

@Composable
private fun FilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    accent: Color = BeerAmber,
    selectedBg: Color = BeerAmber.copy(alpha = 0.22f),
    selectedContent: Color = BeerAmber,
    testTag: String? = null,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) selectedBg else CarbonChip,
        border = BorderStroke(1.dp, if (selected) accent.copy(alpha = 0.7f) else CarbonBorder),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .let { if (testTag != null) it.testTag(testTag) else it },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) selectedContent else TextPrimary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CuntyBetsMatchCard(
    match: SoccerMatch,
    myRemoteUid: String?,
    myBalanceCents: Int,
    matchBets: List<CuntyBetsBet>,
    nowMs: Long,
    busy: Boolean,
    featured: Boolean,
    nameOfRemote: (String?) -> String,
    onPlaceBet: (matchId: String, pick: BetPick, amountCents: Int, allIn: Boolean, label: String) -> Unit,
    onCancelBet: (matchId: String) -> Unit,
) {
    val myBet = remember(matchBets, myRemoteUid) {
        if (myRemoteUid == null) null else matchBets.firstOrNull { it.userId == myRemoteUid }
    }
    val friendBets = remember(matchBets, myRemoteUid) {
        if (myRemoteUid == null) matchBets else matchBets.filter { it.userId != myRemoteUid }
    }
    val pool = remember(match, matchBets) { CuntyBetsEngine.computeSaltyPool(match, matchBets) }

    var selectedPick by remember(match.id) { mutableStateOf<BetPick?>(null) }
    var stakeText by remember(match.id) { mutableStateOf("0.50") }

    val canEditExisting = myBet != null && myBet.status == BetStatus.OPEN && match.status == MatchStatus.UPCOMING
    val maxStakeCents = myBalanceCents + (if (canEditExisting) myBet.amountCents else 0)

    LaunchedEffect(selectedPick, canEditExisting, myBet?.amountCents, maxStakeCents) {
        if (selectedPick == null) return@LaunchedEffect
        if (canEditExisting && myBet != null) {
            stakeText = String.format(Locale.US, "%.2f", myBet.amountCents / 100.0)
        } else if (maxStakeCents in 1 until 50) {
            stakeText = String.format(Locale.US, "%.2f", maxStakeCents / 100.0)
        }
    }

    val winnerPick = if (match.status == MatchStatus.FINAL && match.home.score != null && match.away.score != null) {
        CuntyBetsEngine.determineMatchOutcome(match.home.score, match.away.score)
    } else {
        null
    }

    val parsedStakeCents = CuntyBetsEngine.parseEuroInputToCents(stakeText)
    val selectedOdds = selectedPick?.let {
        when (it) {
            BetPick.HOME -> pool.odds.home
            BetPick.DRAW -> pool.odds.draw
            BetPick.AWAY -> pool.odds.away
        }
    } ?: 0.0
    val estPayoutCents = if (parsedStakeCents != null && selectedPick != null) {
        CuntyBetsEngine.calculatePayoutCents(parsedStakeCents, selectedOdds)
    } else {
        0
    }
    val estProfitCents = if (parsedStakeCents != null) (estPayoutCents - parsedStakeCents).coerceAtLeast(0) else 0
    val stakeTooHigh = parsedStakeCents != null && parsedStakeCents > maxStakeCents
    val lockedInPlay = myBet != null && match.status == MatchStatus.LIVE
    val canBetThisMatch = match.bettingOpen && !lockedInPlay
    val canSubmitBet = canBetThisMatch && selectedPick != null && parsedStakeCents != null && !stakeTooHigh && !busy

    val cardBorder = when {
        featured -> BeerAmber.copy(alpha = 0.65f)
        match.status == MatchStatus.LIVE -> LiveRed.copy(alpha = 0.55f)
        myBet?.status == BetStatus.WON -> EmeraldLive.copy(alpha = 0.55f)
        myBet?.status == BetStatus.OPEN -> BeerAmber.copy(alpha = 0.45f)
        else -> CarbonBorder
    }

    val leagueBadgeColor = when (match.league) {
        CuntyLeagueId.POR_1 -> EmeraldLive
        CuntyLeagueId.BRA_1 -> BeerAmber
        CuntyLeagueId.UEFA_CHAMPIONS -> StudioBlue
    }

    val tagColor = when (pool.tag.tone) {
        SaltyTagTone.LIVE -> LiveRed
        SaltyTagTone.UPSET -> BeerAmber
        SaltyTagTone.TRAP -> PartyMagenta
        SaltyTagTone.CLASH -> StudioBlue
        SaltyTagTone.COINFLIP -> TextSecondary
    }

    StudioCard(borderColor = cardBorder) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .let { mod ->
                    if (featured) {
                        mod.background(
                            Brush.linearGradient(
                                listOf(
                                    CornerRed.copy(alpha = 0.14f),
                                    CarbonCard,
                                    StudioBlue.copy(alpha = 0.12f),
                                )
                            )
                        )
                    } else {
                        mod
                    }
                }
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (featured) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "⚡ SALTYBET MAIN EVENT · RED VS BLUE",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Black,
                        color = BeerAmber,
                    )
                    Text(
                        text = "Pick 1 / X / 2",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = TextMuted,
                    )
                }
                HorizontalDivider(color = BeerAmber.copy(alpha = 0.25f))
            }

            // Meta Row: League, clock/kickoff, Salty Tag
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
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = leagueBadgeColor.copy(alpha = 0.15f),
                        border = BorderStroke(1.dp, leagueBadgeColor.copy(alpha = 0.45f)),
                    ) {
                        Text(
                            text = "${match.league.flag} ${match.league.shortName}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            fontWeight = FontWeight.Bold,
                            color = leagueBadgeColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                    when (match.status) {
                        MatchStatus.LIVE -> LivePill(match.statusDetail.ifBlank { "LIVE" }, LiveRed)
                        MatchStatus.FINAL -> Surface(
                            shape = RoundedCornerShape(50),
                            color = CarbonChip,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = EmeraldLive,
                                    modifier = Modifier.size(11.dp),
                                )
                                Text(
                                    text = match.statusDetail.ifBlank { "FT" },
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = TextSecondary,
                                )
                            }
                        }
                        MatchStatus.POSTPONED -> Surface(
                            shape = RoundedCornerShape(50),
                            color = CarbonChip,
                        ) {
                            Text(
                                text = "Postponed",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = BeerAmber,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                        MatchStatus.UPCOMING -> {
                            val cd = CuntyBetsEngine.formatKickoffCountdown(match.kickoffAt, nowMs)
                            val label = CuntyBetsEngine.formatKickoffLabel(match.kickoffAt, nowMs) +
                                (if (cd != null) " · $cd" else "")
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Spacer(Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = tagColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, tagColor.copy(alpha = 0.45f)),
                ) {
                    Text(
                        text = "${pool.tag.emoji} ${pool.tag.label}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        fontWeight = FontWeight.Bold,
                        color = tagColor,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }

            // Scoreboard Row: Red Corner (Home) vs Blue Corner (Away)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TeamDisplay(
                    team = match.home,
                    alignRight = false,
                    cornerAccent = CornerRed,
                    winner = winnerPick == BetPick.HOME,
                    modifier = Modifier.weight(1f),
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 4.dp),
                ) {
                    if (match.status == MatchStatus.LIVE || match.status == MatchStatus.FINAL) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "${match.home.score ?: 0}",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Black,
                                fontFamily = FontFamily.Monospace,
                                color = if (winnerPick == BetPick.HOME) EmeraldLive else TextPrimary,
                            )
                            Text(
                                text = "-",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextMuted,
                            )
                            Text(
                                text = "${match.away.score ?: 0}",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Black,
                                fontFamily = FontFamily.Monospace,
                                color = if (winnerPick == BetPick.AWAY) EmeraldLive else TextPrimary,
                            )
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = CarbonChip,
                            border = BorderStroke(1.dp, CarbonBorder),
                        ) {
                            Text(
                                text = "VS",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = TextSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                    if (!match.venue.isNullOrBlank()) {
                        Text(
                            text = match.venue,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }

                TeamDisplay(
                    team = match.away,
                    alignRight = true,
                    cornerAccent = CornerBlue,
                    winner = winnerPick == BetPick.AWAY,
                    modifier = Modifier.weight(1f),
                )
            }

            // Goal Scorers Strip
            if (match.scorers.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = CarbonChip.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "⚽ ${match.scorers.joinToString(" · ")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            // SaltyBet Crowd Split Tug-of-War Bar
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "${match.home.abbreviation} ${pool.split.homePct}%",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.Bold,
                        color = CornerRed,
                    )
                    val potText = if (pool.roomPotCents > 0) {
                        " · Pot ${CuntyBetsEngine.formatRadioCoins(pool.roomPotCents)}"
                    } else ""
                    Text(
                        text = "Draw ${pool.split.drawPct}%$potText",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = BeerAmber,
                    )
                    Text(
                        text = "${pool.split.awayPct}% ${match.away.abbreviation}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.Bold,
                        color = CornerBlue,
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(CarbonChip),
                ) {
                    val hWeight = pool.split.homePct.coerceAtLeast(1).toFloat()
                    val dWeight = pool.split.drawPct.coerceAtLeast(1).toFloat()
                    val aWeight = pool.split.awayPct.coerceAtLeast(1).toFloat()
                    Box(modifier = Modifier.weight(hWeight).fillMaxHeight().background(CornerRed))
                    Box(modifier = Modifier.weight(dWeight).fillMaxHeight().background(BeerAmber))
                    Box(modifier = Modifier.weight(aWeight).fillMaxHeight().background(CornerBlue))
                }
            }

            // 3-Way Odds Buttons (1 / X / 2)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val options = listOf(
                    OddsOption(BetPick.HOME, "1", match.home.shortName, pool.odds.home, pool.split.homePct, CornerRed),
                    OddsOption(BetPick.DRAW, "X", "Draw", pool.odds.draw, pool.split.drawPct, BeerAmber),
                    OddsOption(BetPick.AWAY, "2", match.away.shortName, pool.odds.away, pool.split.awayPct, CornerBlue),
                )
                options.forEach { opt ->
                    val isSelected = selectedPick == opt.pick
                    val isMyPick = myBet?.pick == opt.pick
                    val isWinner = winnerPick == opt.pick
                    val enabled = canBetThisMatch && !busy

                    val bg = when {
                        isSelected -> opt.accent.copy(alpha = 0.22f)
                        isWinner -> EmeraldLive.copy(alpha = 0.16f)
                        isMyPick -> BeerAmber.copy(alpha = 0.12f)
                        else -> CarbonChip
                    }
                    val border = when {
                        isSelected -> opt.accent
                        isWinner -> EmeraldLive.copy(alpha = 0.75f)
                        isMyPick -> BeerAmber.copy(alpha = 0.7f)
                        else -> CarbonBorder
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = bg,
                        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, border),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = enabled) {
                                selectedPick = if (selectedPick == opt.pick) null else opt.pick
                            }
                            .testTag("cuntybets_pick_${match.id}_${opt.pick.wireValue}"),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "${opt.code} · ${opt.label}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = if (isSelected) TextPrimary else TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text(
                                    text = "${CuntyBetsEngine.formatOdds(opt.odds)}×",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Black,
                                    fontFamily = FontFamily.Monospace,
                                    color = TextPrimary,
                                )
                                Text(
                                    text = "${opt.pct}%",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    color = TextMuted,
                                )
                            }
                            if (isMyPick && myBet != null) {
                                val badgeText = when (myBet.status) {
                                    BetStatus.WON -> "WON ${CuntyBetsEngine.formatRadioCoins(myBet.payoutCents ?: 0)}"
                                    BetStatus.LOST -> "LOST ${CuntyBetsEngine.formatRadioCoins(myBet.amountCents)}"
                                    else -> "YOU ${CuntyBetsEngine.formatRadioCoins(myBet.amountCents)}"
                                }
                                Text(
                                    text = badgeText,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = when (myBet.status) {
                                        BetStatus.WON -> EmeraldLive
                                        BetStatus.LOST -> CornerRed
                                        else -> BeerAmber
                                    },
                                    maxLines = 1,
                                )
                            } else if (isWinner) {
                                Text(
                                    text = "WINNER",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldLive,
                                )
                            }
                        }
                    }
                }
            }

            // Friend slips & lock strip
            if (friendBets.isNotEmpty() || lockedInPlay || (!match.bettingOpen && match.lockReason != null && match.status != MatchStatus.FINAL)) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    friendBets.forEach { fb ->
                        val fbColor = when (fb.status) {
                            BetStatus.WON -> EmeraldLive
                            BetStatus.LOST -> CornerRed
                            else -> StudioBlue
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = fbColor.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, fbColor.copy(alpha = 0.4f)),
                        ) {
                            Text(
                                text = "👀 ${nameOfRemote(fb.userId)}: ${CuntyBetsEngine.formatRadioCoins(fb.amountCents)} on ${CuntyBetsEngine.pickLabel(fb.pick, match.home.abbreviation, match.away.abbreviation)} @ ${CuntyBetsEngine.formatOdds(fb.lockedOdds)}×",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = fbColor,
                                textDecoration = if (fb.status == BetStatus.LOST) TextDecoration.LineThrough else null,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                    if (lockedInPlay) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = BeerAmber, modifier = Modifier.size(12.dp))
                            Text("Slip locked in-play", style = MaterialTheme.typography.labelSmall, color = BeerAmber)
                        }
                    } else if (!match.bettingOpen && match.lockReason != null && match.status != MatchStatus.FINAL) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(12.dp))
                            Text(match.lockReason, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                    }
                }
            }

            // Expandable Inline Radio Coins Bet Slip Drawer
            val activePick = selectedPick
            if (activePick != null && canBetThisMatch) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CarbonElevated,
                    border = BorderStroke(1.dp, BeerAmber.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "🪙 ${CuntyBetsEngine.pickLabel(activePick, match.home.shortName, match.away.shortName)} @ ${CuntyBetsEngine.formatOdds(selectedOdds)}×",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = BeerAmber,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "Avail: ${CuntyBetsEngine.formatRadioCoins(maxStakeCents)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                            )
                        }

                        OutlinedTextField(
                            value = stakeText,
                            onValueChange = { stakeText = it },
                            label = { Text("Wager (Radio Coins €)") },
                            prefix = { Text("€", color = BeerAmber, fontWeight = FontWeight.Bold) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = BeerAmber,
                                unfocusedBorderColor = CarbonBorder,
                                focusedContainerColor = CarbonCard,
                                unfocusedContainerColor = CarbonCard,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cuntybets_stake_input"),
                        )

                        // Quick Stake Chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            CuntyBetsEngine.QUICK_STAKE_CENTS.forEach { cents ->
                                val enabled = cents <= maxStakeCents
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = CarbonChip,
                                    border = BorderStroke(1.dp, CarbonBorder),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(enabled = enabled) {
                                            stakeText = String.format(Locale.US, "%.2f", cents / 100.0)
                                        },
                                ) {
                                    Text(
                                        text = CuntyBetsEngine.formatRadioCoins(cents),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (enabled) TextPrimary else TextMuted,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = CarbonChip,
                                border = BorderStroke(1.dp, CarbonBorder),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(enabled = maxStakeCents >= 2) {
                                        val half = (maxStakeCents / 2).coerceAtLeast(1)
                                        stakeText = String.format(Locale.US, "%.2f", half / 100.0)
                                    },
                            ) {
                                Text(
                                    text = "50%",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (maxStakeCents >= 2) TextPrimary else TextMuted,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = BeerAmber.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, BeerAmber.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(enabled = maxStakeCents >= 1) {
                                        stakeText = String.format(Locale.US, "%.2f", maxStakeCents / 100.0)
                                    },
                            ) {
                                Text(
                                    text = "MAX",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (maxStakeCents >= 1) BeerAmber else TextMuted,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                )
                            }
                        }

                        // Payout preview or error
                        when {
                            stakeTooHigh -> Text(
                                text = "Exceeds your ${CuntyBetsEngine.formatRadioCoins(maxStakeCents)} Radio Coins balance.",
                                style = MaterialTheme.typography.labelSmall,
                                color = LiveRed,
                                fontWeight = FontWeight.SemiBold,
                            )
                            parsedStakeCents != null -> Text(
                                text = "Est. payout: ${CuntyBetsEngine.formatRadioCoins(estPayoutCents)} (+${CuntyBetsEngine.formatRadioCoins(estProfitCents)} profit)",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldLive,
                                fontWeight = FontWeight.SemiBold,
                            )
                            else -> Text(
                                text = "Enter any amount from €0.01 to ${CuntyBetsEngine.formatRadioCoins(maxStakeCents)}.",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                            )
                        }

                        // Action Buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = {
                                    val cents = parsedStakeCents ?: return@Button
                                    val lbl = "${CuntyBetsEngine.pickLabel(activePick, match.home.shortName, match.away.shortName)} @ ${CuntyBetsEngine.formatOdds(selectedOdds)}×"
                                    onPlaceBet(match.id, activePick, cents, false, lbl)
                                    selectedPick = null
                                },
                                enabled = canSubmitBet,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = BeerAmber,
                                    contentColor = Color(0xFF1A1200),
                                ),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("cuntybets_submit_bet"),
                            ) {
                                Text(
                                    text = (if (canEditExisting) "Update Bet" else "Lock Bet") +
                                        (if (parsedStakeCents != null && !stakeTooHigh) " (${CuntyBetsEngine.formatRadioCoins(parsedStakeCents)})" else ""),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            if (maxStakeCents > 0) {
                                OutlinedButton(
                                    onClick = {
                                        val lbl = "${CuntyBetsEngine.pickLabel(activePick, match.home.shortName, match.away.shortName)} @ ${CuntyBetsEngine.formatOdds(selectedOdds)}×"
                                        onPlaceBet(match.id, activePick, maxStakeCents, true, lbl)
                                        selectedPick = null
                                    },
                                    enabled = !busy,
                                    border = BorderStroke(1.dp, BeerAmber.copy(alpha = 0.65f)),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.testTag("cuntybets_all_in_bet"),
                                ) {
                                    Text(
                                        text = "⚔️ All-In",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = BeerAmber,
                                    )
                                }
                            }
                        }

                        if (canEditExisting) {
                            TextButton(
                                onClick = {
                                    onCancelBet(match.id)
                                    selectedPick = null
                                },
                                enabled = !busy,
                                modifier = Modifier.align(Alignment.End),
                            ) {
                                Icon(Icons.Rounded.Undo, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Cancel slip", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }

            // Collapsed active slip & quick Cancel link
            if (canEditExisting && selectedPick == null && myBet != null) {
                HorizontalDivider(color = CarbonBorder.copy(alpha = 0.6f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val est = CuntyBetsEngine.calculatePayoutCents(myBet.amountCents, myBet.lockedOdds)
                    Text(
                        text = "🎟️ ${CuntyBetsEngine.formatRadioCoins(myBet.amountCents)} on ${CuntyBetsEngine.pickLabel(myBet.pick, match.home.shortName, match.away.shortName)} @ ${CuntyBetsEngine.formatOdds(myBet.lockedOdds)}× → ${CuntyBetsEngine.formatRadioCoins(est)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = BeerAmber,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = { onCancelBet(match.id) },
                        enabled = !busy,
                        modifier = Modifier.testTag("cuntybets_cancel_bet_${match.id}"),
                    ) {
                        Text("Cancel", color = CornerRed, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private data class OddsOption(
    val pick: BetPick,
    val code: String,
    val label: String,
    val odds: Double,
    val pct: Int,
    val accent: Color,
)

@Composable
private fun TeamDisplay(
    team: SoccerTeam,
    alignRight: Boolean,
    cornerAccent: Color,
    winner: Boolean,
    modifier: Modifier = Modifier,
) {
    val formChars = remember(team.form) {
        team.form.orEmpty()
            .uppercase(Locale.US)
            .filter { it == 'W' || it == 'D' || it == 'L' }
            .takeLast(5)
            .toList()
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (alignRight) Arrangement.End else Arrangement.Start,
    ) {
        if (!alignRight) {
            TeamCrestBadge(team = team, cornerAccent = cornerAccent, winner = winner, size = 38.dp)
            Spacer(Modifier.width(8.dp))
        }
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = if (alignRight) Alignment.End else Alignment.Start,
        ) {
            Text(
                text = team.shortName,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (winner) EmeraldLive else TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!team.record.isNullOrBlank()) {
                Text(
                    text = team.record,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = TextMuted,
                    maxLines = 1,
                )
            }
            if (formChars.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(top = 2.dp),
                ) {
                    formChars.forEach { ch ->
                        val fc = when (ch) {
                            'W' -> EmeraldLive
                            'D' -> BeerAmber
                            else -> CornerRed
                        }
                        Box(
                            modifier = Modifier
                                .size(13.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(fc.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = ch.toString(),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                                fontWeight = FontWeight.Black,
                                color = fc,
                            )
                        }
                    }
                }
            }
        }
        if (alignRight) {
            Spacer(Modifier.width(8.dp))
            TeamCrestBadge(team = team, cornerAccent = cornerAccent, winner = winner, size = 38.dp)
        }
    }
}

@Composable
private fun TeamCrestBadge(
    team: SoccerTeam,
    cornerAccent: Color,
    winner: Boolean,
    size: Dp,
) {
    val logoUrl = team.logo?.takeIf { CuntyBetsEngine.isSafeTeamLogoUrl(it) }
    var bitmap by remember(logoUrl) { mutableStateOf(logoUrl?.let { teamLogoCache.get(it) }) }

    LaunchedEffect(logoUrl) {
        if (logoUrl == null || bitmap != null) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            val bytes = CuntyBetsClient.fetchTeamLogoBytes(logoUrl) ?: return@withContext null
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
        }
        if (loaded != null) {
            teamLogoCache.put(logoUrl, loaded)
            bitmap = loaded
        }
    }

    Box(modifier = Modifier.size(size)) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = CarbonElevated,
            border = BorderStroke(
                width = if (winner) 1.5.dp else 1.dp,
                color = if (winner) EmeraldLive else cornerAccent.copy(alpha = 0.45f),
            ),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(4.dp)) {
                val img = bitmap
                if (img != null) {
                    Image(
                        bitmap = img,
                        contentDescription = team.shortName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        text = team.abbreviation.take(4),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.Black,
                        color = TextPrimary,
                        maxLines = 1,
                    )
                }
            }
        }
        if (winner) {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .align(Alignment.TopEnd)
                    .clip(CircleShape)
                    .background(EmeraldLive),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.EmojiEvents,
                    contentDescription = "Winner",
                    tint = Color(0xFF0A1F16),
                    modifier = Modifier.size(10.dp),
                )
            }
        }
    }
}

@Composable
private fun FeedStatusFooter(
    feeds: List<LeagueFeedStatus>,
    updatedAt: String?,
) {
    StudioCard(containerColor = CarbonCard.copy(alpha = 0.7f)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                feeds.forEach { f ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (f.live) EmeraldLive else CornerRed)
                        )
                        Text(
                            text = "${f.league.flag} ${f.league.shortName}: ${f.count}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = TextSecondary,
                        )
                    }
                }
            }
            val timePart = updatedAt?.let { CuntyBetsEngine.formatEventTime(it) }?.takeIf { it.isNotBlank() }
            Text(
                text = "Play-money Radio Coins only · Auto-settles at Full Time" +
                    (if (timePart != null) " · Updated $timePart" else ""),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = TextMuted,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SaltShoutBar(
    enabled: Boolean,
    onPostShout: (shoutId: String) -> Unit,
) {
    StudioCard {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = BeerAmber, modifier = Modifier.size(16.dp))
                Text(
                    "SaltyBet Callouts",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CuntyBetsEngine.SALTY_SHOUTS.forEach { preset ->
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = CarbonChip,
                        border = BorderStroke(1.dp, CarbonBorder),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(enabled = enabled) { onPostShout(preset.id) }
                            .testTag("cuntybets_shout_${preset.id}"),
                    ) {
                        Text(
                            text = "${preset.emoji} ${preset.label}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (enabled) TextPrimary else TextMuted,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SaltEventCard(event: CuntyBetsEvent) {
    val accent = when (event.eventType) {
        CuntyEventType.UPSET -> BeerAmber
        CuntyEventType.ALL_IN -> CornerRed
        CuntyEventType.WIN -> EmeraldLive
        CuntyEventType.SHOUT -> PartyMagenta
        CuntyEventType.LOSS -> TextSecondary
        CuntyEventType.BAILOUT -> BeerAmber
        CuntyEventType.REFUND -> StudioBlue
        CuntyEventType.BET -> CarbonBorder
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (event.eventType == CuntyEventType.BET) CarbonCard else accent.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, if (event.eventType == CuntyEventType.BET) CarbonBorder else accent.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = event.message,
                style = MaterialTheme.typography.bodySmall,
                color = if (event.eventType == CuntyEventType.LOSS) TextSecondary else TextPrimary,
            )
            val timeStr = CuntyBetsEngine.formatEventTime(event.createdAt)
            if (timeStr.isNotBlank()) {
                Text(
                    text = timeStr,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = TextMuted,
                )
            }
        }
    }
}

@Composable
private fun TogglePillButton(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) CarbonElevated else CarbonCard,
        border = BorderStroke(1.dp, if (selected) BeerAmber.copy(alpha = 0.6f) else CarbonBorder),
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) BeerAmber else TextSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 9.dp),
        )
    }
}

@Composable
private fun SlipCard(
    bet: CuntyBetsBet,
    playerName: String,
    isMine: Boolean,
    onShareSlip: () -> Unit,
) {
    val est = CuntyBetsEngine.calculatePayoutCents(bet.amountCents, bet.lockedOdds)
    val badgeColor = when (bet.status) {
        BetStatus.WON -> EmeraldLive
        BetStatus.LOST -> CornerRed
        BetStatus.REFUNDED -> TextSecondary
        BetStatus.OPEN -> BeerAmber
    }
    val badgeText = when (bet.status) {
        BetStatus.WON -> "WON ${CuntyBetsEngine.formatRadioCoins(bet.payoutCents ?: 0)}"
        BetStatus.LOST -> "LOST"
        BetStatus.REFUNDED -> "REFUNDED"
        BetStatus.OPEN -> "OPEN"
    }

    StudioCard(
        borderColor = when (bet.status) {
            BetStatus.WON -> EmeraldLive.copy(alpha = 0.5f)
            BetStatus.LOST -> CornerRed.copy(alpha = 0.35f)
            else -> CarbonBorder
        },
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ReceiptLong, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(14.dp))
                    Text(
                        text = "${bet.leagueId.flag} $playerName",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = badgeColor.copy(alpha = 0.18f),
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.ExtraBold,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
            Text(
                text = "${bet.homeTeam} ${if (!bet.finalScore.isNullOrBlank()) "(${bet.finalScore})" else "vs"} ${bet.awayTeam}",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Pick: ${CuntyBetsEngine.pickLabel(bet.pick, bet.homeTeam, bet.awayTeam)} @ ${CuntyBetsEngine.formatOdds(bet.lockedOdds)}×",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${CuntyBetsEngine.formatRadioCoins(bet.amountCents)} → ${CuntyBetsEngine.formatRadioCoins(bet.payoutCents ?: est)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldLive,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                )
            }
            if (isMine && (bet.status == BetStatus.OPEN || bet.status == BetStatus.WON)) {
                HorizontalDivider(color = CarbonBorder.copy(alpha = 0.6f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = onShareSlip,
                        modifier = Modifier.testTag("cuntybets_share_slip_${bet.id}"),
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, tint = BeerAmber, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (bet.status == BetStatus.WON) "Flex win in chat" else "Share slip in chat",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = BeerAmber,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LeaderboardPlayerCard(
    user: RoomUser,
    displayName: String,
    wallet: CuntyBetsWallet?,
) {
    val settled = wallet?.betsSettled ?: 0
    val won = wallet?.betsWon ?: 0
    val hitRate = if (settled > 0) Math.round((won.toDouble() / settled.toDouble()) * 100.0).toInt() else 0

    StudioCard {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    UserBadgeAvatar(user = user, size = 34.dp)
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                    )
                }
                Text(
                    text = CuntyBetsEngine.formatRadioCoins(wallet?.balanceCents ?: CuntyBetsEngine.STARTING_BALANCE_CENTS),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    color = BeerAmber,
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Hit rate: $hitRate% ($won/$settled)",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "Best streak: ${wallet?.bestStreak ?: 0}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Wagered: ${CuntyBetsEngine.formatRadioCoins(wallet?.totalWageredCents ?: 0)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "Salt bailouts: ${wallet?.bailouts ?: 0}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun SaltyRulesCard() {
    StudioCard(
        borderColor = BeerAmber.copy(alpha = 0.35f),
        containerColor = BeerAmber.copy(alpha = 0.06f),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Rounded.Bolt, contentDescription = null, tint = BeerAmber, modifier = Modifier.size(16.dp))
                Text(
                    text = "SaltyBet Rules",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = BeerAmber,
                )
            }
            val rules = listOf(
                "Each player starts with €5.00 in Radio Coins (play money only).",
                "Bet any amount from €0.01 to all-in on Home (1), Draw (X), or Away (2).",
                "Backing one side shifts the crowd pool & boosts underdog odds.",
                "Live in-play betting stays open with dynamic score odds until 80'.",
                "Hit €0.00 with no open bets? Claim a daily €5.00 Salty Bailout!",
            )
            rules.forEach { rule ->
                Text(
                    text = "• $rule",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
        }
    }
}
