package com.example.data

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

enum class CuntyLeagueId(
    val id: String,
    val displayName: String,
    val shortName: String,
    val country: String,
    val flag: String,
) {
    POR_1("por.1", "Liga Portugal", "Liga Portugal", "Portugal", "🇵🇹"),
    BRA_1("bra.1", "Brasileirão Série A", "Brasileirão", "Brazil", "🇧🇷"),
    UEFA_CHAMPIONS("uefa.champions", "UEFA Champions League", "Champions League", "Europe", "🏆");

    companion object {
        fun fromId(id: String?): CuntyLeagueId? {
            val clean = id?.trim()?.lowercase(Locale.US) ?: return null
            return entries.firstOrNull { it.id == clean }
        }
    }
}

enum class BetPick(val wireValue: String) {
    HOME("home"),
    DRAW("draw"),
    AWAY("away");

    companion object {
        fun fromWire(raw: String?): BetPick? {
            val clean = raw?.trim()?.lowercase(Locale.US) ?: return null
            return entries.firstOrNull { it.wireValue == clean }
        }
    }
}

enum class MatchStatus(val wireValue: String) {
    LIVE("live"),
    UPCOMING("upcoming"),
    FINAL("final"),
    POSTPONED("postponed");

    companion object {
        fun fromWire(raw: String?): MatchStatus = when (raw?.trim()?.lowercase(Locale.US)) {
            "live" -> LIVE
            "final" -> FINAL
            "postponed" -> POSTPONED
            else -> UPCOMING
        }
    }
}

enum class BetStatus(val wireValue: String) {
    OPEN("open"),
    WON("won"),
    LOST("lost"),
    REFUNDED("refunded");

    companion object {
        fun fromWire(raw: String?): BetStatus = when (raw?.trim()?.lowercase(Locale.US)) {
            "won" -> WON
            "lost" -> LOST
            "refunded" -> REFUNDED
            else -> OPEN
        }
    }
}

enum class SaltyTagTone {
    UPSET,
    COINFLIP,
    TRAP,
    CLASH,
    LIVE,
}

enum class SaltRankTone {
    HOT,
    SALT,
    NEUTRAL,
}

enum class CuntyEventType(val wireValue: String) {
    BET("bet"),
    ALL_IN("all_in"),
    WIN("win"),
    LOSS("loss"),
    UPSET("upset"),
    BAILOUT("bailout"),
    REFUND("refund"),
    SHOUT("shout");

    companion object {
        fun fromWire(raw: String?): CuntyEventType {
            val clean = raw?.trim()?.lowercase(Locale.US) ?: return BET
            return entries.firstOrNull { it.wireValue == clean } ?: BET
        }
    }
}

data class SaltyShoutPreset(
    val id: String,
    val emoji: String,
    val label: String,
    val text: String,
)

data class SoccerTeam(
    val id: String,
    val name: String,
    val shortName: String,
    val abbreviation: String,
    val logo: String? = null,
    val score: Int? = null,
    val record: String? = null,
    val form: String? = null,
    val color: String? = null,
)

data class SoccerOdds(
    val home: Double,
    val draw: Double,
    val away: Double,
    val source: String = "salty_engine",
)

data class SaltyTag(
    val label: String,
    val emoji: String,
    val tone: SaltyTagTone,
)

data class SoccerMatch(
    val id: String,
    val espnId: String,
    val league: CuntyLeagueId,
    val kickoffAt: String,
    val status: MatchStatus,
    val statusDetail: String,
    val clockMinute: Int? = null,
    val venue: String? = null,
    val home: SoccerTeam,
    val away: SoccerTeam,
    val scorers: List<String> = emptyList(),
    val baseOdds: SoccerOdds,
    val bettingOpen: Boolean,
    val lockReason: String? = null,
)

data class CuntyBetsWallet(
    val userId: String,
    val balanceCents: Int,
    val totalWageredCents: Int = 0,
    val totalWonCents: Int = 0,
    val betsSettled: Int = 0,
    val betsWon: Int = 0,
    val streak: Int = 0,
    val bestStreak: Int = 0,
    val bestPayoutCents: Int = 0,
    val bailouts: Int = 0,
    val lastBailoutOn: String? = null,
    val updatedAt: String = "",
)

data class CuntyBetsBet(
    val id: String,
    val matchId: String,
    val leagueId: CuntyLeagueId,
    val homeTeam: String,
    val awayTeam: String,
    val kickoffAt: String,
    val userId: String,
    val pick: BetPick,
    val amountCents: Int,
    val lockedOdds: Double,
    val status: BetStatus,
    val payoutCents: Int? = null,
    val finalScore: String? = null,
    val settledAt: String? = null,
    val createdAt: String = "",
)

data class CuntyBetsEvent(
    val id: String,
    val matchId: String? = null,
    val userId: String? = null,
    val eventType: CuntyEventType,
    val message: String,
    val amountCents: Int? = null,
    val createdAt: String = "",
)

data class LeagueFeedStatus(
    val league: CuntyLeagueId,
    val live: Boolean,
    val count: Int,
    val error: String? = null,
)

data class CuntyBetsStatePayload(
    val updatedAt: String,
    val matches: List<SoccerMatch> = emptyList(),
    val feeds: List<LeagueFeedStatus> = emptyList(),
    val wallets: List<CuntyBetsWallet> = emptyList(),
    val bets: List<CuntyBetsBet> = emptyList(),
    val events: List<CuntyBetsEvent> = emptyList(),
)

data class SaltySplit(
    val homePct: Int,
    val drawPct: Int,
    val awayPct: Int,
)

data class SaltyPoolSummary(
    val odds: SoccerOdds,
    val split: SaltySplit,
    val roomPotCents: Int,
    val tag: SaltyTag,
)

data class SaltRankInfo(
    val label: String,
    val emoji: String,
    val tone: SaltRankTone,
)

data class CuntyBetsUiState(
    val payload: CuntyBetsStatePayload? = null,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isMutating: Boolean = false,
    val error: String? = null,
    val isReadOnlyFallback: Boolean = false,
    val lastLoadedAtMs: Long? = null,
) {
    val liveMatchCount: Int
        get() = payload?.matches?.count { it.status == MatchStatus.LIVE } ?: 0

    val openBetCount: Int
        get() = payload?.bets?.count { it.status == BetStatus.OPEN } ?: 0
}

/**
 * Pure CuntyBets rules, ESPN soccer scoreboard parser, dynamic SaltyBet pool engine,
 * Radio Coins integer-cent math, and JSON decoders. Mirrors `src/lib/cuntybets.ts`.
 */
object CuntyBetsEngine {
    const val STARTING_BALANCE_CENTS = 500
    const val MIN_BET_CENTS = 1
    const val MAX_BET_CENTS = 100_000_000
    const val BAILOUT_CENTS = 500
    const val LIVE_BET_LOCK_MINUTE = 80

    val QUICK_STAKE_CENTS: List<Int> = listOf(5, 10, 25, 50, 100, 250)

    val SALTY_SHOUTS: List<SaltyShoutPreset> = listOf(
        SaltyShoutPreset("underdog", "🔥", "Always Bet Underdog", "ALWAYS BET UNDERDOG! 🔥"),
        SaltyShoutPreset("rigged", "🧂", "Rigged!", "THIS MATCH IS 100% RIGGED! 🧂"),
        SaltyShoutPreset("coins", "💀", "RIP My Coins", "MY RADIO COINS ARE GONE 💀"),
        SaltyShoutPreset("ez", "👑", "EZ Clap", "FREE RADIO COINS — EZ CLAP 👑"),
        SaltyShoutPreset("upset", "🚨", "Upset Alert", "UPSET INCOMING — LOCK IT IN! 🚨"),
        SaltyShoutPreset("goal", "⚽", "GOAAAL!", "GOAAAAAL!! PAY ME MY COINS!! ⚽"),
    )

    private val euroInputRegex = Regex("^\\d+(?:\\.\\d{1,2})?$")
    private val espnIdRegex = Regex("^[a-zA-Z0-9_-]{1,40}$")
    private val hexColorRegex = Regex("^[0-9a-fA-F]{6}$")
    private val recordRegex = Regex("^(\\d+)-(\\d+)(?:-(\\d+))?")
    private val nonWdlRegex = Regex("[^WDL]")
    private val clockMinuteRegex = Regex("^(\\d{1,3})(?:\\+\\d+)?'?$")
    private val postponedRegex = Regex("POSTPONED|CANCELED|CANCELLED|SUSPENDED|ABANDONED")
    private val digitsOnlyRegex = Regex("^\\d+$")
    private val fractionalSecondsRegex = Regex("\\.(\\d{1,9})")
    private val spotlightClubRegex = Regex(
        "benfica|sporting|porto|real madrid|barcelona|arsenal|liverpool|bayern|psg|flamengo|palmeiras",
        RegexOption.IGNORE_CASE,
    )

    private val CLUB_STRENGTH_HINTS: List<Pair<Regex, Double>> = listOf(
        Regex(
            "real madrid|manchester city|bayern|arsenal|liverpool|barcelona|inter milan|internazionale|psg|paris saint",
            RegexOption.IGNORE_CASE,
        ) to 86.0,
        Regex(
            "atletico|atlético|dortmund|juventus|milan|napoli|leverkusen|chelsea|benfica|sporting|porto|flamengo|palmeiras|botafogo",
            RegexOption.IGNORE_CASE,
        ) to 78.0,
        Regex(
            "braga|vitória|vitoria|são paulo|sao paulo|internacional|atlético mineiro|atletico mineiro|corinthians|fluminense|bahia|fortaleza|cruzeiro|grêmio|gremio|monaco|lille|aston villa|atalanta|psv|feyenoord|celtic|salzburg",
            RegexOption.IGNORE_CASE,
        ) to 70.0,
    )

    fun formatRadioCoins(cents: Int): String {
        val neg = cents < 0
        val absVal = abs(cents.toLong())
        val euros = absVal / 100L
        val rem = absVal % 100L
        return "${if (neg) "-" else ""}€$euros.${rem.toString().padStart(2, '0')}"
    }

    fun formatOdds(odds: Double): String =
        String.format(Locale.US, "%.2f", if (odds.isFinite()) odds else 1.0)

    fun parseEuroInputToCents(raw: String): Int? {
        val cleaned = raw.trim()
            .replace("€", "")
            .replace(Regex("\\s+"), "")
            .replace(',', '.')
        if (cleaned.isEmpty() || !euroInputRegex.matches(cleaned)) return null
        val num = cleaned.toDoubleOrNull() ?: return null
        if (!num.isFinite()) return null
        val centsLong = (num * 100.0).roundToLong()
        if (centsLong < MIN_BET_CENTS || centsLong > MAX_BET_CENTS) return null
        return centsLong.toInt()
    }

    fun roundOdds(value: Double): Double = (value * 100.0).roundToLong() / 100.0

    fun americanToDecimalOdds(moneyline: Double): Double? {
        if (!moneyline.isFinite() || moneyline == 0.0) return null
        val raw = if (moneyline > 0.0) 1.0 + moneyline / 100.0 else 1.0 + 100.0 / abs(moneyline)
        return roundOdds(raw.coerceIn(1.08, 25.0))
    }

    private fun hashUnit(seed: String): Double {
        var h = -2128831035 // 0x811c9dc5 (FNV-1a 32-bit offset basis)
        for (ch in seed) {
            h = h xor ch.code
            h *= 16777619
        }
        return (h.toLong() and 0xFFFFFFFFL).toDouble() / 4294967296.0
    }

    private fun clubBaselineRating(name: String, league: CuntyLeagueId): Double {
        for ((pattern, rating) in CLUB_STRENGTH_HINTS) {
            if (pattern.containsMatchIn(name)) return rating
        }
        return if (league == CuntyLeagueId.UEFA_CHAMPIONS) 66.0 else 60.0
    }

    private fun recordRatingOffset(record: String?): Double {
        if (record.isNullOrBlank()) return 0.0
        val match = recordRegex.find(record.trim()) ?: return 0.0
        val w = match.groupValues[1].toIntOrNull() ?: return 0.0
        val d = match.groupValues[2].toIntOrNull() ?: return 0.0
        val l = match.groupValues.getOrNull(3)?.takeIf { it.isNotEmpty() }?.toIntOrNull() ?: 0
        val games = w + d + l
        if (games < 2) return 0.0
        val ppg = (w * 3.0 + d.toDouble()) / games.toDouble()
        return ((ppg - 1.35) * 9.0).coerceIn(-12.0, 12.0)
    }

    private fun formRatingOffset(form: String?): Double {
        if (form.isNullOrBlank()) return 0.0
        val chars = form.uppercase(Locale.US).replace(nonWdlRegex, "").takeLast(5)
        if (chars.isEmpty()) return 0.0
        var score = 0.0
        for (c in chars) {
            if (c == 'W') score += 1.2
            else if (c == 'L') score -= 1.2
        }
        return score.coerceIn(-6.0, 6.0)
    }

    fun computeMatchOdds(
        matchId: String,
        league: CuntyLeagueId,
        homeName: String,
        awayName: String,
        homeRecord: String? = null,
        awayRecord: String? = null,
        homeForm: String? = null,
        awayForm: String? = null,
        status: MatchStatus,
        homeScore: Int? = null,
        awayScore: Int? = null,
        clockMinute: Int? = null,
    ): SoccerOdds {
        val jitter = (hashUnit(matchId) - 0.5) * 4.0
        val homePower = clubBaselineRating(homeName, league) +
            recordRatingOffset(homeRecord) +
            formRatingOffset(homeForm) +
            4.5 +
            jitter
        val awayPower = clubBaselineRating(awayName, league) +
            recordRatingOffset(awayRecord) +
            formRatingOffset(awayForm)

        var diff = (homePower - awayPower) / 14.0
        var drawBase = (0.28 - abs(diff) * 0.045).coerceIn(0.14, 0.31)

        if (status == MatchStatus.LIVE && homeScore != null && awayScore != null) {
            val goalDiff = homeScore - awayScore
            val minFactor = ((clockMinute ?: 45) / 90.0).coerceIn(0.15, 0.96)
            if (goalDiff != 0) {
                diff += goalDiff * (1.15 + minFactor * 1.45)
                drawBase = (drawBase * (1.0 - minFactor * 0.55) / (1.0 + abs(goalDiff) * 0.45))
                    .coerceIn(0.05, 0.28)
            } else {
                drawBase = (0.29 + minFactor * 0.28).coerceIn(0.28, 0.62)
            }
        }

        val remaining = 1.0 - drawBase
        val homeShare = 1.0 / (1.0 + exp(-diff))
        val pHome = (remaining * homeShare).coerceIn(0.04, 0.9)
        val pAway = (remaining * (1.0 - homeShare)).coerceIn(0.04, 0.9)
        val pDraw = (1.0 - pHome - pAway).coerceIn(0.05, 0.72)

        val margin = 1.05
        return SoccerOdds(
            home = roundOdds((1.0 / (pHome * margin)).coerceIn(1.08, 22.0)),
            draw = roundOdds((1.0 / (pDraw * margin)).coerceIn(1.35, 16.0)),
            away = roundOdds((1.0 / (pAway * margin)).coerceIn(1.08, 22.0)),
            source = "salty_engine",
        )
    }

    fun computeSaltyPool(
        match: SoccerMatch,
        matchBets: List<CuntyBetsBet>,
    ): SaltyPoolSummary {
        val activeBets = matchBets.filter {
            it.status == BetStatus.OPEN || it.status == BetStatus.WON || it.status == BetStatus.LOST
        }
        val invHome = 1.0 / max(1.05, match.baseOdds.home)
        val invDraw = 1.0 / max(1.05, match.baseOdds.draw)
        val invAway = 1.0 / max(1.05, match.baseOdds.away)
        val invTotal = invHome + invDraw + invAway

        val virtualSeed = 1000.0
        var potHome = virtualSeed * (invHome / invTotal)
        var potDraw = virtualSeed * (invDraw / invTotal)
        var potAway = virtualSeed * (invAway / invTotal)

        var roomPotCents = 0
        for (bet in activeBets) {
            roomPotCents += bet.amountCents
            val weight = bet.amountCents * 1.5
            when (bet.pick) {
                BetPick.HOME -> potHome += weight
                BetPick.DRAW -> potDraw += weight
                BetPick.AWAY -> potAway += weight
            }
        }

        val totalPot = potHome + potDraw + potAway
        val homePct = ((potHome / totalPot) * 100.0).roundToInt()
        val awayPct = ((potAway / totalPot) * 100.0).roundToInt()
        val drawPct = max(1, 100 - homePct - awayPct)

        fun drift(base: Double, impliedShare: Double, poolShare: Double): Double {
            if (roomPotCents == 0) return base
            val ratio = impliedShare / max(0.04, poolShare)
            val blended = base * (0.65 + 0.35 * ratio.coerceIn(0.72, 1.45))
            return roundOdds(blended.coerceIn(1.08, 25.0))
        }

        val odds = SoccerOdds(
            home = drift(match.baseOdds.home, invHome / invTotal, potHome / totalPot),
            draw = drift(match.baseOdds.draw, invDraw / invTotal, potDraw / totalPot),
            away = drift(match.baseOdds.away, invAway / invTotal, potAway / totalPot),
            source = match.baseOdds.source,
        )

        return SaltyPoolSummary(
            odds = odds,
            split = SaltySplit(homePct = homePct, drawPct = drawPct, awayPct = awayPct),
            roomPotCents = roomPotCents,
            tag = saltyTagForMatch(match, odds),
        )
    }

    fun saltyTagForMatch(match: SoccerMatch, odds: SoccerOdds): SaltyTag {
        if (match.status == MatchStatus.LIVE) {
            return SaltyTag("LIVE IN-PLAY", "⚡", SaltyTagTone.LIVE)
        }
        val fav = min(odds.home, odds.away)
        val dog = max(odds.home, odds.away)
        if (abs(odds.home - odds.away) <= 0.35) {
            return SaltyTag("COIN FLIP", "⚔️", SaltyTagTone.COINFLIP)
        }
        if (dog >= 4.2) {
            return SaltyTag("UPSET SPECIAL", "🔥", SaltyTagTone.UPSET)
        }
        if (fav <= 1.55) {
            return SaltyTag("TRAP GAME", "💀", SaltyTagTone.TRAP)
        }
        if (match.league == CuntyLeagueId.UEFA_CHAMPIONS) {
            return SaltyTag("CLASH OF TITANS", "👑", SaltyTagTone.CLASH)
        }
        return SaltyTag("SALTY PICK", "🧂", SaltyTagTone.COINFLIP)
    }

    fun calculatePayoutCents(stakeCents: Int, lockedOdds: Double): Int {
        if (stakeCents <= 0) return 0
        val computed = (stakeCents * lockedOdds).roundToLong()
        return max(stakeCents + 1, computed.toInt())
    }

    fun determineMatchOutcome(homeScore: Int, awayScore: Int): BetPick = when {
        homeScore > awayScore -> BetPick.HOME
        awayScore > homeScore -> BetPick.AWAY
        else -> BetPick.DRAW
    }

    fun pickLabel(pick: BetPick, homeName: String, awayName: String): String = when (pick) {
        BetPick.HOME -> homeName
        BetPick.AWAY -> awayName
        BetPick.DRAW -> "Draw"
    }

    fun saltRank(streak: Int): SaltRankInfo = when {
        streak >= 4 -> SaltRankInfo("GODLIKE", "👑", SaltRankTone.HOT)
        streak >= 2 -> SaltRankInfo("HOT ×$streak", "🔥", SaltRankTone.HOT)
        streak <= -3 -> SaltRankInfo("SALT MINES", "🧂", SaltRankTone.SALT)
        streak <= -1 -> SaltRankInfo("SALTY", "💀", SaltRankTone.SALT)
        else -> SaltRankInfo("READY", "⚡", SaltRankTone.NEUTRAL)
    }

    fun safeHttpsUrl(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val trimmed = url.trim()
        if (!trimmed.startsWith("https://") || trimmed.length > 500) return null
        return trimmed
    }

    fun isSafeTeamLogoUrl(url: String?): Boolean {
        val safe = safeHttpsUrl(url) ?: return false
        val uri = runCatching { URI(safe) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        if (uri.rawUserInfo != null) return false
        val host = uri.host?.lowercase(Locale.US) ?: return false
        return host == "espncdn.com" || host.endsWith(".espncdn.com")
    }

    fun parseIsoMillis(iso: String?): Long? {
        if (iso.isNullOrBlank()) return null
        val trimmed = iso.trim()
        // Normalize fractional seconds to exactly 3 digits for SimpleDateFormat compatibility.
        val normalized = fractionalSecondsRegex.replace(trimmed) { mr ->
            val digits = mr.groupValues[1]
            "." + digits.take(3).padEnd(3, '0')
        }
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mmXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm'Z'",
        )
        for (pattern in patterns) {
            runCatching {
                val fmt = SimpleDateFormat(pattern, Locale.US)
                if (pattern.endsWith("'Z'")) {
                    fmt.timeZone = TimeZone.getTimeZone("UTC")
                }
                fmt.isLenient = false
                fmt.parse(normalized)?.time
            }.getOrNull()?.let { return it }
        }
        return null
    }

    fun nowIsoTimestamp(nowMs: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date(nowMs))

    fun formatKickoffLabel(iso: String, nowMs: Long = System.currentTimeMillis()): String {
        val ms = parseIsoMillis(iso) ?: return "TBD"
        val matchCal = Calendar.getInstance().apply { timeInMillis = ms }
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val tomorrowCal = (nowCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
        val yesterdayCal = (nowCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }

        fun sameDay(a: Calendar, b: Calendar): Boolean =
            a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
                a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)

        val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ms))
        return when {
            sameDay(matchCal, nowCal) -> "Today · $timeStr"
            sameDay(matchCal, tomorrowCal) -> "Tomorrow · $timeStr"
            sameDay(matchCal, yesterdayCal) -> "Yesterday · $timeStr"
            else -> {
                val dateStr = SimpleDateFormat("dd MMM", Locale.getDefault()).format(Date(ms))
                "$dateStr · $timeStr"
            }
        }
    }

    fun formatKickoffCountdown(iso: String, nowMs: Long = System.currentTimeMillis()): String? {
        val ms = parseIsoMillis(iso) ?: return null
        val diffSec = floor((ms - nowMs) / 1000.0).toLong()
        if (diffSec <= 0L) return null
        if (diffSec < 60L) return "Kickoff now"
        val mins = diffSec / 60L
        if (mins < 60L) return "In ${mins}m"
        val hours = mins / 60L
        if (hours < 48L) return "In ${hours}h ${mins % 60L}m"
        val days = hours / 24L
        return "In ${days}d"
    }

    fun formatEventTime(iso: String): String {
        val ms = parseIsoMillis(iso) ?: return ""
        return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ms))
    }

    private fun parseClockMinute(displayClock: String?, detail: String?): Int? {
        for (c in listOf(displayClock, detail)) {
            if (c.isNullOrBlank()) continue
            val trimmed = c.trim()
            if (trimmed.equals("HT", ignoreCase = true)) return 45
            val m = clockMinuteRegex.matchEntire(trimmed)
            if (m != null) return m.groupValues[1].toIntOrNull()
        }
        return null
    }

    private fun parseEspnOdds(rawOdds: JSONArray?): SoccerOdds? {
        if (rawOdds == null || rawOdds.length() == 0) return null
        val first = rawOdds.optJSONObject(0) ?: return null
        val homeMl = first.optJSONObject("homeTeamOdds")?.optDouble("moneyLine", Double.NaN) ?: Double.NaN
        val awayMl = first.optJSONObject("awayTeamOdds")?.optDouble("moneyLine", Double.NaN) ?: Double.NaN
        val drawMl = first.optJSONObject("drawOdds")?.optDouble("moneyLine", Double.NaN) ?: Double.NaN
        val home = americanToDecimalOdds(homeMl)
        val away = americanToDecimalOdds(awayMl)
        val draw = americanToDecimalOdds(drawMl)
        if (home == null || away == null || draw == null) return null
        return SoccerOdds(home = home, draw = draw, away = away, source = "bookmaker")
    }

    private fun parseEspnStatus(rawStatus: JSONObject?): Triple<MatchStatus, String, Int?> {
        val typeObj = rawStatus?.optJSONObject("type")
        val state = typeObj?.optNullableString("state")?.lowercase(Locale.US) ?: "pre"
        val name = typeObj?.optNullableString("name")?.uppercase(Locale.US).orEmpty()
        val completed = typeObj?.optBoolean("completed", false) == true
        val shortDetail = typeObj?.optNullableString("shortDetail")
            ?: typeObj?.optNullableString("description")
            ?: ""
        val displayClock = rawStatus?.optNullableString("displayClock")

        if (postponedRegex.containsMatchIn(name)) {
            return Triple(MatchStatus.POSTPONED, shortDetail.ifBlank { "Postponed" }, null)
        }
        if (state == "in") {
            val minute = parseClockMinute(displayClock, shortDetail)
            val detail = if (!displayClock.isNullOrBlank() && displayClock != "0'") {
                displayClock
            } else {
                shortDetail.ifBlank { "LIVE" }
            }
            return Triple(MatchStatus.LIVE, detail, minute)
        }
        if (state == "post" || completed) {
            return Triple(MatchStatus.FINAL, shortDetail.ifBlank { "FT" }, 90)
        }
        return Triple(MatchStatus.UPCOMING, shortDetail.ifBlank { "Scheduled" }, null)
    }

    private fun parseEspnSide(rawSide: JSONObject?): SoccerTeam? {
        if (rawSide == null) return null
        val team = rawSide.optJSONObject("team") ?: return null
        val name = team.optNullableString("displayName") ?: return null
        val shortName = team.optNullableString("shortDisplayName") ?: name
        val abbreviation = team.optNullableString("abbreviation")?.take(5)
            ?: shortName.take(3).uppercase(Locale.US)
        val logo = safeHttpsUrl(team.optNullableString("logo"))
        val rawScore = rawSide.opt("score")
        val parsedScore = when (rawScore) {
            is Number -> rawScore.toInt()
            is String -> rawScore.trim().takeIf { digitsOnlyRegex.matches(it) }?.toIntOrNull()
            else -> null
        }
        val records = rawSide.optJSONArray("records")
        val record = records?.optJSONObject(0)?.optNullableString("summary")
        val form = rawSide.optNullableString("form")
        val rawColor = team.optNullableString("color")?.takeIf { hexColorRegex.matches(it) }?.let { "#$it" }
        return SoccerTeam(
            id = team.optNullableString("id") ?: abbreviation,
            name = name,
            shortName = shortName,
            abbreviation = abbreviation,
            logo = logo,
            score = parsedScore,
            record = record,
            form = form,
            color = rawColor,
        )
    }

    fun parseEspnScoreboard(raw: JSONObject, league: CuntyLeagueId): List<SoccerMatch> {
        val events = raw.optJSONArray("events") ?: return emptyList()
        val matches = mutableListOf<SoccerMatch>()

        for (i in 0 until events.length()) {
            val event = events.optJSONObject(i) ?: continue
            val espnId = event.optNullableString("id") ?: continue
            if (!espnIdRegex.matches(espnId)) continue

            val comp = event.optJSONArray("competitions")?.optJSONObject(0) ?: continue
            val competitors = comp.optJSONArray("competitors") ?: continue
            if (competitors.length() < 2) continue

            var rawHome: JSONObject? = null
            var rawAway: JSONObject? = null
            for (cIdx in 0 until competitors.length()) {
                val c = competitors.optJSONObject(cIdx) ?: continue
                val ha = c.optNullableString("homeAway")
                if (ha == "home" && rawHome == null) rawHome = c
                if (ha == "away" && rawAway == null) rawAway = c
            }
            if (rawHome == null) rawHome = competitors.optJSONObject(0)
            if (rawAway == null) rawAway = competitors.optJSONObject(1)

            val home = parseEspnSide(rawHome) ?: continue
            val away = parseEspnSide(rawAway) ?: continue

            val (status, statusDetail, clockMinute) = parseEspnStatus(comp.optJSONObject("status") ?: event.optJSONObject("status"))
            val kickoffAt = comp.optNullableString("date")
                ?: event.optNullableString("date")
                ?: nowIsoTimestamp()
            val venue = comp.optJSONObject("venue")?.optNullableString("fullName")

            val scorers = mutableListOf<String>()
            val details = comp.optJSONArray("details")
            if (details != null) {
                for (dIdx in 0 until details.length()) {
                    val det = details.optJSONObject(dIdx) ?: continue
                    if (!det.optBoolean("scoringPlay", false)) continue
                    val clockStr = det.optJSONObject("clock")?.optNullableString("displayValue").orEmpty()
                    val firstAthlete = det.optJSONArray("athletesInvolved")?.optJSONObject(0)
                    val player = firstAthlete?.optNullableString("shortName")
                        ?: firstAthlete?.optNullableString("displayName")
                        ?: ""
                    val entry = listOf(clockStr, player).filter { it.isNotBlank() }.joinToString(" ").trim()
                    if (entry.isNotEmpty()) scorers.add(entry)
                }
            }

            val matchId = "espn:${league.id}:$espnId"
            val bookmakerOdds = if (status == MatchStatus.UPCOMING) parseEspnOdds(comp.optJSONArray("odds")) else null
            val baseOdds = bookmakerOdds ?: computeMatchOdds(
                matchId = matchId,
                league = league,
                homeName = home.name,
                awayName = away.name,
                homeRecord = home.record,
                awayRecord = away.record,
                homeForm = home.form,
                awayForm = away.form,
                status = status,
                homeScore = home.score,
                awayScore = away.score,
                clockMinute = clockMinute,
            )

            val bettingOpen: Boolean
            val lockReason: String?
            when (status) {
                MatchStatus.UPCOMING -> {
                    bettingOpen = true
                    lockReason = null
                }
                MatchStatus.LIVE -> {
                    if (clockMinute != null && clockMinute >= LIVE_BET_LOCK_MINUTE) {
                        bettingOpen = false
                        lockReason = "Locked ($LIVE_BET_LOCK_MINUTE'+)"
                    } else {
                        bettingOpen = true
                        lockReason = null
                    }
                }
                MatchStatus.FINAL -> {
                    bettingOpen = false
                    lockReason = "Full Time"
                }
                MatchStatus.POSTPONED -> {
                    bettingOpen = false
                    lockReason = "Postponed"
                }
            }

            matches.add(
                SoccerMatch(
                    id = matchId,
                    espnId = espnId,
                    league = league,
                    kickoffAt = kickoffAt,
                    status = status,
                    statusDetail = statusDetail,
                    clockMinute = clockMinute,
                    venue = venue,
                    home = if (status == MatchStatus.UPCOMING) home.copy(score = null) else home,
                    away = if (status == MatchStatus.UPCOMING) away.copy(score = null) else away,
                    scorers = scorers.take(6),
                    baseOdds = baseOdds,
                    bettingOpen = bettingOpen,
                    lockReason = lockReason,
                )
            )
        }

        return sortMatches(matches)
    }

    fun sortMatches(matches: List<SoccerMatch>): List<SoccerMatch> {
        fun rank(status: MatchStatus): Int = when (status) {
            MatchStatus.LIVE -> 0
            MatchStatus.UPCOMING -> 1
            MatchStatus.FINAL -> 2
            MatchStatus.POSTPONED -> 3
        }
        return matches.sortedWith { a, b ->
            val r = rank(a.status) - rank(b.status)
            if (r != 0) return@sortedWith r
            val ta = parseIsoMillis(a.kickoffAt) ?: 0L
            val tb = parseIsoMillis(b.kickoffAt) ?: 0L
            if (a.status == MatchStatus.FINAL) tb.compareTo(ta) else ta.compareTo(tb)
        }
    }

    fun pickSpotlightMatch(matches: List<SoccerMatch>, bets: List<CuntyBetsBet>): SoccerMatch? {
        val bettable = matches.filter { it.bettingOpen }
        if (bettable.isEmpty()) return matches.firstOrNull()

        val potByMatch = mutableMapOf<String, Int>()
        for (b in bets) {
            if (b.status == BetStatus.OPEN) {
                potByMatch[b.matchId] = (potByMatch[b.matchId] ?: 0) + b.amountCents
            }
        }

        var best = bettable.first()
        var bestScore = Double.NEGATIVE_INFINITY
        for (i in bettable.indices) {
            val m = bettable[i]
            var score = 0.0
            if (m.status == MatchStatus.LIVE) score += 100.0
            val pot = potByMatch[m.id] ?: 0
            if (pot > 0) score += 40.0 + min(30.0, pot / 25.0)
            if (m.league == CuntyLeagueId.POR_1) score += 16.0
            if (m.league == CuntyLeagueId.UEFA_CHAMPIONS) score += 18.0
            val names = "${m.home.name} ${m.away.name}"
            if (spotlightClubRegex.containsMatchIn(names)) score += 22.0
            score -= i * 1.8
            if (score > bestScore) {
                bestScore = score
                best = m
            }
        }
        return best
    }

    fun buildShareSlipChatMessage(bet: CuntyBetsBet): String {
        val pickText = pickLabel(bet.pick, bet.homeTeam, bet.awayTeam)
        val est = calculatePayoutCents(bet.amountCents, bet.lockedOdds)
        val flag = bet.leagueId.flag
        val body = if (bet.status == BetStatus.WON) {
            "🏆 CuntyBets CASHED! Won ${formatRadioCoins(bet.payoutCents ?: est)} Radio Coins on $pickText @ ${formatOdds(bet.lockedOdds)}× ($flag ${bet.homeTeam} ${bet.finalScore.orEmpty()} ${bet.awayTeam})!"
        } else {
            "🪙 Bet my Radio Coins in CuntyBets: ${formatRadioCoins(bet.amountCents)} on $pickText @ ${formatOdds(bet.lockedOdds)}× ($flag ${bet.homeTeam} vs ${bet.awayTeam} — pays ${formatRadioCoins(est)})!"
        }
        return body.take(2000)
    }

    // ── JSON Decoders ───────────────────────────────────────────────────────

    fun parseStatePayload(json: JSONObject): CuntyBetsStatePayload {
        val matchesArr = json.optJSONArray("matches")
        val matches = buildList {
            if (matchesArr != null) {
                for (i in 0 until matchesArr.length()) {
                    matchesArr.optJSONObject(i)?.let { parseMatch(it) }?.let(::add)
                }
            }
        }
        val feedsArr = json.optJSONArray("feeds")
        val feeds = buildList {
            if (feedsArr != null) {
                for (i in 0 until feedsArr.length()) {
                    feedsArr.optJSONObject(i)?.let { parseFeedStatus(it) }?.let(::add)
                }
            }
        }
        val walletsArr = json.optJSONArray("wallets")
        val wallets = buildList {
            if (walletsArr != null) {
                for (i in 0 until walletsArr.length()) {
                    walletsArr.optJSONObject(i)?.let { parseWallet(it) }?.let(::add)
                }
            }
        }
        val betsArr = json.optJSONArray("bets")
        val bets = buildList {
            if (betsArr != null) {
                for (i in 0 until betsArr.length()) {
                    betsArr.optJSONObject(i)?.let { parseBet(it) }?.let(::add)
                }
            }
        }
        val eventsArr = json.optJSONArray("events")
        val events = buildList {
            if (eventsArr != null) {
                for (i in 0 until eventsArr.length()) {
                    eventsArr.optJSONObject(i)?.let { parseEvent(it) }?.let(::add)
                }
            }
        }
        return CuntyBetsStatePayload(
            updatedAt = json.optNullableString("updatedAt") ?: nowIsoTimestamp(),
            matches = sortMatches(matches),
            feeds = feeds,
            wallets = wallets,
            bets = bets,
            events = events,
        )
    }

    fun parseMatch(obj: JSONObject): SoccerMatch? {
        val id = obj.optNullableString("id") ?: return null
        val league = CuntyLeagueId.fromId(obj.optNullableString("league")) ?: return null
        val homeObj = obj.optJSONObject("home") ?: return null
        val awayObj = obj.optJSONObject("away") ?: return null
        val home = parseTeam(homeObj) ?: return null
        val away = parseTeam(awayObj) ?: return null
        val oddsObj = obj.optJSONObject("baseOdds") ?: return null
        val baseOdds = SoccerOdds(
            home = oddsObj.optDouble("home", 2.0).takeIf { it.isFinite() } ?: 2.0,
            draw = oddsObj.optDouble("draw", 3.2).takeIf { it.isFinite() } ?: 3.2,
            away = oddsObj.optDouble("away", 2.8).takeIf { it.isFinite() } ?: 2.8,
            source = oddsObj.optNullableString("source") ?: "salty_engine",
        )
        val scorers = buildList {
            val arr = obj.optJSONArray("scorers")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    arr.optString(i).takeIf { it.isNotBlank() && it != "null" }?.let(::add)
                }
            }
        }
        return SoccerMatch(
            id = id,
            espnId = obj.optNullableString("espnId") ?: id.substringAfterLast(':'),
            league = league,
            kickoffAt = obj.optNullableString("kickoffAt") ?: nowIsoTimestamp(),
            status = MatchStatus.fromWire(obj.optNullableString("status")),
            statusDetail = obj.optNullableString("statusDetail") ?: "",
            clockMinute = obj.optNullableInt("clockMinute"),
            venue = obj.optNullableString("venue"),
            home = home,
            away = away,
            scorers = scorers,
            baseOdds = baseOdds,
            bettingOpen = obj.optBoolean("bettingOpen", false),
            lockReason = obj.optNullableString("lockReason"),
        )
    }

    private fun parseTeam(obj: JSONObject): SoccerTeam? {
        val name = obj.optNullableString("name") ?: return null
        val shortName = obj.optNullableString("shortName") ?: name
        return SoccerTeam(
            id = obj.optNullableString("id") ?: shortName.take(3).uppercase(Locale.US),
            name = name,
            shortName = shortName,
            abbreviation = obj.optNullableString("abbreviation") ?: shortName.take(3).uppercase(Locale.US),
            logo = safeHttpsUrl(obj.optNullableString("logo")),
            score = obj.optNullableInt("score"),
            record = obj.optNullableString("record"),
            form = obj.optNullableString("form"),
            color = obj.optNullableString("color"),
        )
    }

    fun parseFeedStatus(obj: JSONObject): LeagueFeedStatus? {
        val league = CuntyLeagueId.fromId(obj.optNullableString("league")) ?: return null
        return LeagueFeedStatus(
            league = league,
            live = obj.optBoolean("live", false),
            count = obj.optInt("count", 0),
            error = obj.optNullableString("error"),
        )
    }

    fun parseWallet(obj: JSONObject): CuntyBetsWallet? {
        val userId = obj.optNullableString("user_id") ?: return null
        return CuntyBetsWallet(
            userId = userId,
            balanceCents = obj.optInt("balance_cents", STARTING_BALANCE_CENTS),
            totalWageredCents = obj.optInt("total_wagered_cents", 0),
            totalWonCents = obj.optInt("total_won_cents", 0),
            betsSettled = obj.optInt("bets_settled", 0),
            betsWon = obj.optInt("bets_won", 0),
            streak = obj.optInt("streak", 0),
            bestStreak = obj.optInt("best_streak", 0),
            bestPayoutCents = obj.optInt("best_payout_cents", 0),
            bailouts = obj.optInt("bailouts", 0),
            lastBailoutOn = obj.optNullableString("last_bailout_on"),
            updatedAt = obj.optNullableString("updated_at") ?: "",
        )
    }

    fun parseBet(obj: JSONObject): CuntyBetsBet? {
        val id = obj.optNullableString("id") ?: return null
        val matchId = obj.optNullableString("match_id") ?: return null
        val league = CuntyLeagueId.fromId(obj.optNullableString("league_id")) ?: return null
        val userId = obj.optNullableString("user_id") ?: return null
        val pick = BetPick.fromWire(obj.optNullableString("pick")) ?: return null
        val lockedOdds = obj.optDouble("locked_odds", 1.0).takeIf { it.isFinite() } ?: 1.0
        return CuntyBetsBet(
            id = id,
            matchId = matchId,
            leagueId = league,
            homeTeam = obj.optNullableString("home_team") ?: "Home",
            awayTeam = obj.optNullableString("away_team") ?: "Away",
            kickoffAt = obj.optNullableString("kickoff_at") ?: "",
            userId = userId,
            pick = pick,
            amountCents = obj.optInt("amount_cents", 0),
            lockedOdds = lockedOdds,
            status = BetStatus.fromWire(obj.optNullableString("status")),
            payoutCents = obj.optNullableInt("payout_cents"),
            finalScore = obj.optNullableString("final_score"),
            settledAt = obj.optNullableString("settled_at"),
            createdAt = obj.optNullableString("created_at") ?: "",
        )
    }

    fun parseEvent(obj: JSONObject): CuntyBetsEvent? {
        val id = obj.optNullableString("id") ?: return null
        val message = obj.optNullableString("message") ?: return null
        return CuntyBetsEvent(
            id = id,
            matchId = obj.optNullableString("match_id"),
            userId = obj.optNullableString("user_id"),
            eventType = CuntyEventType.fromWire(obj.optNullableString("event_type")),
            message = message,
            amountCents = obj.optNullableInt("amount_cents"),
            createdAt = obj.optNullableString("created_at") ?: "",
        )
    }

    private fun JSONObject.optNullableString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key).trim().takeIf { it.isNotEmpty() && it != "null" }
    }

    private fun JSONObject.optNullableInt(key: String): Int? {
        if (!has(key) || isNull(key)) return null
        val raw = opt(key) ?: return null
        return when (raw) {
            is Number -> raw.toInt()
            is String -> raw.trim().toIntOrNull()
            else -> null
        }
    }
}
