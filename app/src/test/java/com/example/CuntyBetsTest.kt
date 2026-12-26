package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.example.data.BetPick
import com.example.data.BetStatus
import com.example.data.CuntyBetsBet
import com.example.data.CuntyBetsClient
import com.example.data.CuntyBetsEngine
import com.example.data.CuntyBetsEvent
import com.example.data.CuntyBetsStatePayload
import com.example.data.CuntyBetsUiState
import com.example.data.CuntyBetsWallet
import com.example.data.CuntyEventType
import com.example.data.CuntyLeagueId
import com.example.data.LeagueFeedStatus
import com.example.data.MatchStatus
import com.example.data.RoomStateEntity
import com.example.data.RoomUser
import com.example.data.SaltRankTone
import com.example.data.SoccerMatch
import com.example.data.SoccerOdds
import com.example.data.SoccerTeam
import com.example.ui.StudioUiState
import com.example.ui.screens.CuntyBetsScreen
import com.example.ui.theme.BbcRadio2Theme
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CuntyBetsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleMatch(
        id: String = "espn:por.1:1001",
        league: CuntyLeagueId = CuntyLeagueId.POR_1,
        status: MatchStatus = MatchStatus.UPCOMING,
        bettingOpen: Boolean = true,
        homeScore: Int? = null,
        awayScore: Int? = null,
    ) = SoccerMatch(
        id = id,
        espnId = id.substringAfterLast(':'),
        league = league,
        kickoffAt = "2026-12-27T20:30:00Z",
        status = status,
        statusDetail = if (status == MatchStatus.LIVE) "34'" else if (status == MatchStatus.FINAL) "FT" else "Scheduled",
        clockMinute = if (status == MatchStatus.LIVE) 34 else if (status == MatchStatus.FINAL) 90 else null,
        venue = "Estádio da Luz",
        home = SoccerTeam(
            id = "1",
            name = "SL Benfica",
            shortName = "Benfica",
            abbreviation = "SLB",
            logo = null,
            score = homeScore,
            record = "12-2-1",
            form = "WWDWW",
        ),
        away = SoccerTeam(
            id = "2",
            name = "FC Porto",
            shortName = "Porto",
            abbreviation = "FCP",
            logo = null,
            score = awayScore,
            record = "11-3-1",
            form = "WLWWW",
        ),
        scorers = if (status == MatchStatus.LIVE) listOf("12' Pavlidis") else emptyList(),
        baseOdds = SoccerOdds(home = 2.10, draw = 3.25, away = 3.40),
        bettingOpen = bettingOpen,
        lockReason = if (!bettingOpen) "Full Time" else null,
    )

    @Test
    fun currencyFormattingAndParsing_handlesCentsCommasAndBounds() {
        assertEquals(500, CuntyBetsEngine.STARTING_BALANCE_CENTS)
        assertEquals("€5.00", CuntyBetsEngine.formatRadioCoins(500))
        assertEquals("€0.05", CuntyBetsEngine.formatRadioCoins(5))
        assertEquals("-€0.25", CuntyBetsEngine.formatRadioCoins(-25))
        assertEquals("€0.00", CuntyBetsEngine.formatRadioCoins(0))

        assertEquals(50, CuntyBetsEngine.parseEuroInputToCents("0.50"))
        assertEquals(275, CuntyBetsEngine.parseEuroInputToCents("€2,75"))
        assertEquals(500, CuntyBetsEngine.parseEuroInputToCents("5"))
        assertEquals(1, CuntyBetsEngine.parseEuroInputToCents("0.01"))
        assertNull(CuntyBetsEngine.parseEuroInputToCents("0.00"))
        assertNull(CuntyBetsEngine.parseEuroInputToCents("-1.00"))
        assertNull(CuntyBetsEngine.parseEuroInputToCents("abc"))
        assertNull(CuntyBetsEngine.parseEuroInputToCents("1.234"))
    }

    @Test
    fun oddsPoolAndPayout_computeDeterministicallyAndDriftWithBets() {
        assertEquals(1.67, CuntyBetsEngine.americanToDecimalOdds(-150.0)!!, 0.01)
        assertEquals(3.40, CuntyBetsEngine.americanToDecimalOdds(240.0)!!, 0.01)
        assertNull(CuntyBetsEngine.americanToDecimalOdds(0.0))

        assertEquals(210, CuntyBetsEngine.calculatePayoutCents(100, 2.10))
        assertEquals(101, CuntyBetsEngine.calculatePayoutCents(100, 1.0))
        assertEquals(0, CuntyBetsEngine.calculatePayoutCents(0, 2.5))

        val match = sampleMatch()
        val basePool = CuntyBetsEngine.computeSaltyPool(match, emptyList())
        assertEquals(0, basePool.roomPotCents)
        assertEquals(100, basePool.split.homePct + basePool.split.drawPct + basePool.split.awayPct)

        val heavyHomeBet = CuntyBetsBet(
            id = "b1",
            matchId = match.id,
            leagueId = match.league,
            homeTeam = "Benfica",
            awayTeam = "Porto",
            kickoffAt = match.kickoffAt,
            userId = "u1",
            pick = BetPick.HOME,
            amountCents = 400,
            lockedOdds = 2.10,
            status = BetStatus.OPEN,
        )
        val drifted = CuntyBetsEngine.computeSaltyPool(match, listOf(heavyHomeBet))
        assertEquals(400, drifted.roomPotCents)
        assertTrue(drifted.split.homePct > basePool.split.homePct)
        assertTrue(drifted.odds.home < basePool.odds.home)
        assertTrue(drifted.odds.away > basePool.odds.away)
    }

    @Test
    fun saltRankAndOutcomesAndChatShare_workAccurately() {
        assertEquals(BetPick.HOME, CuntyBetsEngine.determineMatchOutcome(2, 1))
        assertEquals(BetPick.AWAY, CuntyBetsEngine.determineMatchOutcome(0, 3))
        assertEquals(BetPick.DRAW, CuntyBetsEngine.determineMatchOutcome(1, 1))

        assertEquals(SaltRankTone.HOT, CuntyBetsEngine.saltRank(4).tone)
        assertEquals("GODLIKE", CuntyBetsEngine.saltRank(4).label)
        assertEquals(SaltRankTone.SALT, CuntyBetsEngine.saltRank(-3).tone)
        assertEquals(SaltRankTone.NEUTRAL, CuntyBetsEngine.saltRank(0).tone)

        val wonBet = CuntyBetsBet(
            id = "b-won",
            matchId = "espn:por.1:1001",
            leagueId = CuntyLeagueId.POR_1,
            homeTeam = "Benfica",
            awayTeam = "Porto",
            kickoffAt = "2026-12-27T20:30:00Z",
            userId = "u1",
            pick = BetPick.HOME,
            amountCents = 100,
            lockedOdds = 2.50,
            status = BetStatus.WON,
            payoutCents = 250,
            finalScore = "2 - 1",
        )
        val wonMsg = CuntyBetsEngine.buildShareSlipChatMessage(wonBet)
        assertTrue(wonMsg.contains("CASHED"))
        assertTrue(wonMsg.contains("€2.50"))
        assertTrue(wonMsg.contains("Benfica 2 - 1 Porto"))

        val openMsg = CuntyBetsEngine.buildShareSlipChatMessage(wonBet.copy(status = BetStatus.OPEN, payoutCents = null, finalScore = null))
        assertTrue(openMsg.contains("€1.00"))
        assertTrue(openMsg.contains("pays €2.50"))
    }

    @Test
    fun safeLogoUrlAllowlist_acceptsOnlyEspnHttps() {
        assertTrue(CuntyBetsEngine.isSafeTeamLogoUrl("https://a.espncdn.com/i/teamlogos/soccer/500/1929.png"))
        assertTrue(CuntyBetsEngine.isSafeTeamLogoUrl("https://espncdn.com/logo.png"))
        assertFalse(CuntyBetsEngine.isSafeTeamLogoUrl("http://a.espncdn.com/logo.png"))
        assertFalse(CuntyBetsEngine.isSafeTeamLogoUrl("https://evil.example.com/logo.png"))
        assertFalse(CuntyBetsEngine.isSafeTeamLogoUrl("https://user:pass@a.espncdn.com/logo.png"))
        assertFalse(CuntyBetsEngine.isSafeTeamLogoUrl(null))
        assertEquals("Bad wager", CuntyBetsClient.extractServerError("""{"error":"Bad wager"}""", "Fallback"))
        assertEquals("Fallback", CuntyBetsClient.extractServerError("not-json", "Fallback"))
    }

    @Test
    fun parseEspnScoreboard_handlesLiveUpcomingFinalPostponedAnd80MinLock() {
        val raw = JSONObject(
            """
            {
              "events": [
                {
                  "id": "101",
                  "date": "2026-12-26T17:00Z",
                  "competitions": [{
                    "date": "2026-12-26T17:00Z",
                    "status": { "displayClock": "82'", "type": { "state": "in", "name": "STATUS_IN_PROGRESS", "shortDetail": "82'" } },
                    "competitors": [
                      { "homeAway": "home", "score": "1", "team": { "id": "1", "displayName": "Sporting CP", "shortDisplayName": "Sporting", "abbreviation": "SCP" } },
                      { "homeAway": "away", "score": "0", "team": { "id": "2", "displayName": "SC Braga", "shortDisplayName": "Braga", "abbreviation": "SCB" } }
                    ]
                  }]
                },
                {
                  "id": "102",
                  "date": "2026-12-27T20:00:00Z",
                  "competitions": [{
                    "date": "2026-12-27T20:00:00Z",
                    "status": { "type": { "state": "pre", "name": "STATUS_SCHEDULED", "shortDetail": "Sun 8:00 PM" } },
                    "odds": [{ "homeTeamOdds": { "moneyLine": -150 }, "drawOdds": { "moneyLine": 250 }, "awayTeamOdds": { "moneyLine": 350 } }],
                    "competitors": [
                      { "homeAway": "home", "team": { "id": "3", "displayName": "Flamengo", "shortDisplayName": "Flamengo", "abbreviation": "FLA" } },
                      { "homeAway": "away", "team": { "id": "4", "displayName": "Palmeiras", "shortDisplayName": "Palmeiras", "abbreviation": "PAL" } }
                    ]
                  }]
                },
                {
                  "id": "103",
                  "date": "2026-12-25T19:00:00Z",
                  "competitions": [{
                    "date": "2026-12-25T19:00:00Z",
                    "status": { "type": { "state": "post", "completed": true, "name": "STATUS_FULL_TIME", "shortDetail": "FT" } },
                    "competitors": [
                      { "homeAway": "home", "score": "2", "team": { "id": "5", "displayName": "FC Porto", "shortDisplayName": "Porto", "abbreviation": "FCP" } },
                      { "homeAway": "away", "score": "2", "team": { "id": "6", "displayName": "SL Benfica", "shortDisplayName": "Benfica", "abbreviation": "SLB" } }
                    ]
                  }]
                },
                {
                  "id": "104",
                  "date": "2026-12-28T19:00:00Z",
                  "competitions": [{
                    "date": "2026-12-28T19:00:00Z",
                    "status": { "type": { "state": "pre", "name": "STATUS_POSTPONED", "shortDetail": "PPD" } },
                    "competitors": [
                      { "homeAway": "home", "team": { "id": "7", "displayName": "Vitória SC", "shortDisplayName": "Vitória", "abbreviation": "VSC" } },
                      { "homeAway": "away", "team": { "id": "8", "displayName": "Boavista", "shortDisplayName": "Boavista", "abbreviation": "BFC" } }
                    ]
                  }]
                }
              ]
            }
            """.trimIndent()
        )

        val parsed = CuntyBetsEngine.parseEspnScoreboard(raw, CuntyLeagueId.POR_1)
        assertEquals(4, parsed.size)
        // Sort order: LIVE -> UPCOMING -> FINAL -> POSTPONED
        assertEquals(MatchStatus.LIVE, parsed[0].status)
        assertFalse(parsed[0].bettingOpen)
        assertEquals("Locked (80'+)", parsed[0].lockReason)

        assertEquals(MatchStatus.UPCOMING, parsed[1].status)
        assertTrue(parsed[1].bettingOpen)
        assertEquals("bookmaker", parsed[1].baseOdds.source)

        assertEquals(MatchStatus.FINAL, parsed[2].status)
        assertFalse(parsed[2].bettingOpen)
        assertEquals(2, parsed[2].home.score)

        assertEquals(MatchStatus.POSTPONED, parsed[3].status)
        assertFalse(parsed[3].bettingOpen)

        val spotlight = CuntyBetsEngine.pickSpotlightMatch(parsed, emptyList())
        assertNotNull(spotlight)
        assertEquals("espn:por.1:102", spotlight?.id)
    }

    @Test
    fun parseStatePayload_decodesFullServerSnapshot() {
        val raw = JSONObject(
            """
            {
              "updatedAt": "2026-12-26T17:15:00Z",
              "matches": [
                {
                  "id": "espn:uefa.champions:9001",
                  "espnId": "9001",
                  "league": "uefa.champions",
                  "kickoffAt": "2026-12-27T20:00:00Z",
                  "status": "live",
                  "statusDetail": "55'",
                  "clockMinute": 55,
                  "venue": "Santiago Bernabéu",
                  "home": {
                    "id": "10",
                    "name": "Real Madrid",
                    "shortName": "Real Madrid",
                    "abbreviation": "RMA",
                    "logo": "https://a.espncdn.com/i/teamlogos/soccer/500/86.png",
                    "score": 1,
                    "record": "5-1-0",
                    "form": "WWWDW"
                  },
                  "away": {
                    "id": "11",
                    "name": "SL Benfica",
                    "shortName": "Benfica",
                    "abbreviation": "SLB",
                    "logo": null,
                    "score": 1,
                    "record": "4-1-1",
                    "form": "WLWWW"
                  },
                  "scorers": ["21' Mbappé", "44' Pavlidis"],
                  "baseOdds": { "home": 1.85, "draw": 3.40, "away": 4.20, "source": "salty_engine" },
                  "bettingOpen": true,
                  "lockReason": null
                }
              ],
              "feeds": [
                { "league": "uefa.champions", "live": true, "count": 1, "error": null },
                { "league": "por.1", "live": false, "count": 0, "error": "Timeout" }
              ],
              "wallets": [
                {
                  "user_id": "uid-r",
                  "balance_cents": 625,
                  "total_wagered_cents": 200,
                  "total_won_cents": 325,
                  "bets_settled": 2,
                  "bets_won": 2,
                  "streak": 2,
                  "best_streak": 2,
                  "best_payout_cents": 225,
                  "bailouts": 0,
                  "last_bailout_on": null,
                  "updated_at": "2026-12-26T17:10:00Z"
                }
              ],
              "bets": [
                {
                  "id": "bet-1",
                  "match_id": "espn:uefa.champions:9001",
                  "league_id": "uefa.champions",
                  "home_team": "Real Madrid",
                  "away_team": "Benfica",
                  "kickoff_at": "2026-12-27T20:00:00Z",
                  "user_id": "uid-r",
                  "pick": "draw",
                  "amount_cents": 75,
                  "locked_odds": 3.40,
                  "status": "open",
                  "payout_cents": null,
                  "final_score": null,
                  "settled_at": null,
                  "created_at": "2026-12-26T17:05:00Z"
                }
              ],
              "events": [
                {
                  "id": "ev-99",
                  "match_id": "espn:uefa.champions:9001",
                  "user_id": "uid-r",
                  "event_type": "upset",
                  "message": "UPSET ALERT!",
                  "amount_cents": 75,
                  "created_at": "2026-12-26T17:05:01Z"
                }
              ]
            }
            """.trimIndent()
        )

        val payload = CuntyBetsEngine.parseStatePayload(raw)
        assertEquals("2026-12-26T17:15:00Z", payload.updatedAt)
        assertEquals(1, payload.matches.size)
        assertEquals(MatchStatus.LIVE, payload.matches[0].status)
        assertEquals(listOf("21' Mbappé", "44' Pavlidis"), payload.matches[0].scorers)
        assertEquals(2, payload.feeds.size)
        assertFalse(payload.feeds[1].live)
        assertEquals("Timeout", payload.feeds[1].error)
        assertEquals(1, payload.wallets.size)
        assertEquals(625, payload.wallets[0].balanceCents)
        assertEquals(1, payload.bets.size)
        assertEquals(BetPick.DRAW, payload.bets[0].pick)
        assertEquals(BetStatus.OPEN, payload.bets[0].status)
        assertEquals(1, payload.events.size)
        assertEquals(CuntyEventType.UPSET, payload.events[0].eventType)
        assertEquals(75, payload.events[0].amountCents)
    }

    @Test
    fun cuntyBetsScreen_placesRegularAndAllInBetsAndNavigatesSubTabs() {
        var placedPick: BetPick? = null
        var placedCents = 0
        var placedAllIn = false
        var shoutedId: String? = null
        var sharedBetId: String? = null

        val match = sampleMatch()
        val openBet = CuntyBetsBet(
            id = "slip-1",
            matchId = "espn:bra.1:2002",
            leagueId = CuntyLeagueId.BRA_1,
            homeTeam = "Flamengo",
            awayTeam = "Palmeiras",
            kickoffAt = "2026-12-27T21:00:00Z",
            userId = "uid-r",
            pick = BetPick.AWAY,
            amountCents = 50,
            lockedOdds = 2.80,
            status = BetStatus.OPEN,
        )
        val uiState = StudioUiState(
            roomState = RoomStateEntity(activeUserId = RoomUser.RAFAEL.id),
            activeUserIdVerified = RoomUser.RAFAEL.id,
            myRemoteUserId = "uid-r",
            profileIdToUser = mapOf("uid-r" to RoomUser.RAFAEL, "uid-t" to RoomUser.TEXAS),
            cuntyBets = CuntyBetsUiState(
                payload = CuntyBetsStatePayload(
                    updatedAt = "2026-12-26T17:00:00Z",
                    matches = listOf(match),
                    feeds = listOf(LeagueFeedStatus(CuntyLeagueId.POR_1, live = true, count = 1)),
                    wallets = listOf(
                        CuntyBetsWallet(userId = "uid-r", balanceCents = 500, betsSettled = 2, betsWon = 1, streak = 1),
                        CuntyBetsWallet(userId = "uid-t", balanceCents = 350, betsSettled = 2, betsWon = 0, streak = -2),
                    ),
                    bets = listOf(openBet),
                    events = listOf(
                        CuntyBetsEvent(
                            id = "ev-1",
                            eventType = CuntyEventType.BET,
                            message = "rafael967 bet €0.50 on Palmeiras",
                            createdAt = "2026-12-26T16:50:00Z",
                        )
                    ),
                ),
            ),
        )

        composeRule.setContent {
            BbcRadio2Theme {
                CuntyBetsScreen(
                    state = uiState,
                    onRefresh = {},
                    onPlaceBet = { _, pick, cents, allIn, _ ->
                        placedPick = pick
                        placedCents = cents
                        placedAllIn = allIn
                    },
                    onCancelBet = {},
                    onClaimBailout = {},
                    onPostShout = { shoutedId = it },
                    onShareSlipToChat = { sharedBetId = it.id },
                )
            }
        }

        composeRule.onNodeWithTag("cuntybets_screen").assertIsDisplayed()
        composeRule.onNodeWithText("CuntyBets").assertIsDisplayed()
        composeRule.onNodeWithText("€5.00").assertIsDisplayed()

        val list = composeRule.onNodeWithTag("cuntybets_screen")

        // Pick home team -> opens inline bet slip drawer
        list.performScrollToNode(hasTestTag("cuntybets_pick_${match.id}_home"))
        composeRule.onNodeWithTag("cuntybets_pick_${match.id}_home").performClick()
        list.performScrollToNode(hasTestTag("cuntybets_stake_input"))
        composeRule.onNodeWithTag("cuntybets_stake_input").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("cuntybets_stake_input").performTextInput("1.25")
        list.performScrollToNode(hasTestTag("cuntybets_submit_bet"))
        composeRule.onNodeWithTag("cuntybets_submit_bet").performScrollTo().performClick()

        assertEquals(BetPick.HOME, placedPick)
        assertEquals(125, placedCents)
        assertFalse(placedAllIn)

        // Open away pick -> click All-In
        list.performScrollToNode(hasTestTag("cuntybets_pick_${match.id}_away"))
        composeRule.onNodeWithTag("cuntybets_pick_${match.id}_away").performClick()
        list.performScrollToNode(hasTestTag("cuntybets_all_in_bet"))
        composeRule.onNodeWithTag("cuntybets_all_in_bet").performScrollTo().performClick()
        assertEquals(BetPick.AWAY, placedPick)
        assertEquals(500, placedCents)
        assertTrue(placedAllIn)

        // Switch to Salt Feed and post shout
        list.performScrollToNode(hasTestTag("cuntybets_subtab_feed"))
        composeRule.onNodeWithTag("cuntybets_subtab_feed").performClick()
        list.performScrollToNode(hasTestTag("cuntybets_shout_rigged"))
        composeRule.onNodeWithTag("cuntybets_shout_rigged").performClick()
        assertEquals("rigged", shoutedId)

        // Switch to Slips and share slip
        list.performScrollToNode(hasTestTag("cuntybets_subtab_slips"))
        composeRule.onNodeWithTag("cuntybets_subtab_slips").performClick()
        list.performScrollToNode(hasTestTag("cuntybets_share_slip_slip-1"))
        composeRule.onNodeWithTag("cuntybets_share_slip_slip-1").performClick()
        assertEquals("slip-1", sharedBetId)

        // Switch to Board and verify rules card
        list.performScrollToNode(hasTestTag("cuntybets_subtab_board"))
        composeRule.onNodeWithTag("cuntybets_subtab_board").performClick()
        list.performScrollToNode(hasText("SaltyBet Rules"))
        composeRule.onNodeWithText("SaltyBet Rules").assertIsDisplayed()
    }

    @Test
    fun cuntyBetsScreen_showsBailoutButtonWhenBrokeWithZeroOpenBets() {
        var claimed = false
        val uiState = StudioUiState(
            roomState = RoomStateEntity(activeUserId = RoomUser.RAFAEL.id),
            activeUserIdVerified = RoomUser.RAFAEL.id,
            myRemoteUserId = "uid-r",
            profileIdToUser = mapOf("uid-r" to RoomUser.RAFAEL),
            cuntyBets = CuntyBetsUiState(
                payload = CuntyBetsStatePayload(
                    updatedAt = "2026-12-26T17:00:00Z",
                    wallets = listOf(CuntyBetsWallet(userId = "uid-r", balanceCents = 0)),
                    bets = emptyList(),
                ),
            ),
        )

        composeRule.setContent {
            BbcRadio2Theme {
                CuntyBetsScreen(
                    state = uiState,
                    onRefresh = {},
                    onPlaceBet = { _, _, _, _, _ -> },
                    onCancelBet = {},
                    onClaimBailout = { claimed = true },
                    onPostShout = {},
                    onShareSlipToChat = {},
                )
            }
        }

        composeRule.onNodeWithTag("cuntybets_bailout_button").assertIsDisplayed().performClick()
        assertTrue(claimed)
    }
}
