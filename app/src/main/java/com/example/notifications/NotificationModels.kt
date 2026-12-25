package com.example.notifications

import android.content.Context
import android.content.SharedPreferences
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap

enum class NotificationKind(
    val id: String,
    val title: String,
    val subtitle: String,
    val emoji: String,
    val defaultEnabled: Boolean = true,
) {
    STATUS_CHANGES(
        id = "status_changes",
        title = "Live status changes",
        subtitle = "Activity and room status updates",
        emoji = "🟢",
        defaultEnabled = true,
    ),
    STREAM_CLOCK(
        id = "stream_clock",
        title = "Stream Starting Soon / We Are Live / 720h clock",
        subtitle = "Stream milestones and 720h clock cues",
        emoji = "⏰",
        defaultEnabled = true,
    ),
    RADIO_ON_AIR(
        id = "radio_on_air",
        title = "Radio on air",
        subtitle = "Shared station changes and live tunes",
        emoji = "📻",
        defaultEnabled = true,
    ),
    VIDEOS_AND_NEWS(
        id = "videos_and_news",
        title = "New big-screen videos and news",
        subtitle = "Queue additions and now-playing switches",
        emoji = "📺",
        defaultEnabled = true,
    ),
    CHAT_MESSAGES(
        id = "chat_messages",
        title = "Real chat messages",
        subtitle = "New messages in room chat",
        emoji = "💬",
        defaultEnabled = true,
    ),
    CHEERS_AND_MODES(
        id = "cheers_and_modes",
        title = "Cheers and room modes",
        subtitle = "Drink cheers, Party, Christmas & FFXIV modes",
        emoji = "🍺",
        defaultEnabled = true,
    ),
    DUEL_AND_RUMBLE(
        id = "duel_and_rumble",
        title = "Song Duel and Radio Rumble",
        subtitle = "Match results and duel callouts",
        emoji = "🥊",
        defaultEnabled = true,
    ),
    PICTURES_AND_RECS(
        id = "pictures_and_recs",
        title = "New pictures and recommendations",
        subtitle = "Shared picks and gallery updates",
        emoji = "🖼️",
        defaultEnabled = true,
    ),
    SOUNDBOARD_ALERTS(
        id = "soundboard_alerts",
        title = "Soundboard alerts",
        subtitle = "Off unless you switch them on",
        emoji = "🔊",
        defaultEnabled = false,
    ),
    APP_UPDATES(
        id = "app_updates",
        title = "App updates",
        subtitle = "New Big Dick Radio APK builds ready to install",
        emoji = "⬆️",
        defaultEnabled = true,
    ),
}

data class NotificationSettings(
    val masterEnabled: Boolean = true,
    val mutedUntilMs: Long = 0L,
    val kindEnabled: Map<NotificationKind, Boolean> = NotificationKind.entries.associateWith { it.defaultEnabled },
    // Anti-spam configurations
    val cooldownSeconds: Int = 15,
    val maxPerHourPerKind: Int = 12,
    val ignoreOwnActions: Boolean = true,
    val bundleBursts: Boolean = true,
    val quietHoursEnabled: Boolean = false,
    val quietStartHour: Int = 23,
    val quietEndHour: Int = 8,
    val backgroundEnabled: Boolean = true,
) {
    fun isKindEnabled(kind: NotificationKind): Boolean =
        kindEnabled[kind] ?: kind.defaultEnabled

    fun isMutedNow(nowMs: Long = System.currentTimeMillis()): Boolean =
        !masterEnabled || mutedUntilMs > nowMs

    fun isQuietHourNow(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (!quietHoursEnabled) return false
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        return if (quietStartHour == quietEndHour) {
            false
        } else if (quietStartHour < quietEndHour) {
            hour in quietStartHour until quietEndHour
        } else {
            hour >= quietStartHour || hour < quietEndHour
        }
    }
}

data class NotificationLogEntry(
    val id: Long,
    val kind: NotificationKind,
    val title: String,
    val body: String,
    val timestampMs: Long,
    val isRead: Boolean = false,
    val deliveredAsPush: Boolean = true,
    val suppressedReason: String? = null,
    val burstCount: Int = 1,
)

sealed class AntiSpamDecision {
    data class Allow(val burstCount: Int) : AntiSpamDecision()
    data class Suppress(val reason: String) : AntiSpamDecision()
}

class NotificationAntiSpamGuard {
    private val lastSentByKind = ConcurrentHashMap<NotificationKind, Long>()
    private val sentWindowByKind = ConcurrentHashMap<NotificationKind, ArrayDeque<Long>>()
    private val burstCountByKind = ConcurrentHashMap<NotificationKind, Int>()
    private val recentDedupKeys = ConcurrentHashMap<String, Long>()
    private var lastGlobalSentMs: Long = 0L

    companion object {
        private const val ONE_HOUR_MS = 60L * 60L * 1000L
        private const val DEDUP_WINDOW_MS = 5L * 60L * 1000L
        private const val GLOBAL_MIN_GAP_MS = 2000L
        private const val SOUNDBOARD_MIN_COOLDOWN_MS = 30_000L
    }

    @Synchronized
    fun evaluate(
        settings: NotificationSettings,
        kind: NotificationKind,
        dedupKey: String,
        isOwnAction: Boolean,
        bypassCooldownForTest: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
    ): AntiSpamDecision {
        // Prune stale dedup entries occasionally
        if (recentDedupKeys.size > 400) {
            recentDedupKeys.entries.removeIf { nowMs - it.value > DEDUP_WINDOW_MS }
        }

        if (!settings.masterEnabled) {
            return AntiSpamDecision.Suppress("Notifications paused")
        }
        if (settings.mutedUntilMs > nowMs) {
            return AntiSpamDecision.Suppress("Muted temporarily")
        }
        if (!settings.isKindEnabled(kind)) {
            return AntiSpamDecision.Suppress("${kind.title} is off")
        }
        if (isOwnAction && settings.ignoreOwnActions && !bypassCooldownForTest) {
            return AntiSpamDecision.Suppress("Ignored own action")
        }
        if (!bypassCooldownForTest) {
            val lastSeen = recentDedupKeys[dedupKey]
            if (lastSeen != null && nowMs - lastSeen < DEDUP_WINDOW_MS) {
                return AntiSpamDecision.Suppress("Duplicate suppressed")
            }
            recentDedupKeys[dedupKey] = nowMs

            if (settings.isQuietHourNow(nowMs)) {
                return AntiSpamDecision.Suppress("Quiet hours active")
            }

            if (kind != NotificationKind.APP_UPDATES) {
                val window = sentWindowByKind.getOrPut(kind) { ArrayDeque() }
                while (window.isNotEmpty() && nowMs - window.first() > ONE_HOUR_MS) {
                    window.removeFirst()
                }
                if (window.size >= settings.maxPerHourPerKind) {
                    return AntiSpamDecision.Suppress("Hourly cap (${settings.maxPerHourPerKind}/hr)")
                }

                val kindCooldownMs = if (kind == NotificationKind.SOUNDBOARD_ALERTS) {
                    maxOf(settings.cooldownSeconds * 1000L, SOUNDBOARD_MIN_COOLDOWN_MS)
                } else {
                    settings.cooldownSeconds * 1000L
                }
                val lastKind = lastSentByKind[kind] ?: 0L
                if (nowMs - lastKind < kindCooldownMs) {
                    val nextBurst = (burstCountByKind[kind] ?: 1) + 1
                    burstCountByKind[kind] = nextBurst
                    return AntiSpamDecision.Suppress("Cooldown active (${nextBurst} queued)")
                }

                if (nowMs - lastGlobalSentMs < GLOBAL_MIN_GAP_MS) {
                    return AntiSpamDecision.Suppress("Global anti-spam gap")
                }
            }
        }

        if (kind == NotificationKind.APP_UPDATES) {
            return AntiSpamDecision.Allow(burstCount = 1)
        }
        val burst = burstCountByKind[kind] ?: 1
        burstCountByKind[kind] = 1
        lastSentByKind[kind] = nowMs
        lastGlobalSentMs = nowMs
        sentWindowByKind.getOrPut(kind) { ArrayDeque() }.addLast(nowMs)
        return AntiSpamDecision.Allow(burstCount = burst)
    }

    fun resetSessionHistory() {
        recentDedupKeys.clear()
        burstCountByKind.clear()
        lastSentByKind.clear()
        lastGlobalSentMs = 0L
    }
}

class NotificationPrefsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("bbc_radio2_notification_prefs", Context.MODE_PRIVATE)

    fun load(): NotificationSettings {
        val kinds = NotificationKind.entries.associateWith { kind ->
            prefs.getBoolean("kind_${kind.id}", kind.defaultEnabled)
        }
        return NotificationSettings(
            masterEnabled = prefs.getBoolean("master_enabled", true),
            mutedUntilMs = prefs.getLong("muted_until_ms", 0L),
            kindEnabled = kinds,
            cooldownSeconds = prefs.getInt("cooldown_seconds", 15).coerceIn(5, 300),
            maxPerHourPerKind = prefs.getInt("max_per_hour", 12).coerceIn(1, 60),
            ignoreOwnActions = prefs.getBoolean("ignore_own_actions", true),
            bundleBursts = prefs.getBoolean("bundle_bursts", true),
            quietHoursEnabled = prefs.getBoolean("quiet_hours_enabled", false),
            quietStartHour = prefs.getInt("quiet_start_hour", 23).coerceIn(0, 23),
            quietEndHour = prefs.getInt("quiet_end_hour", 8).coerceIn(0, 23),
            backgroundEnabled = prefs.getBoolean("background_enabled", true),
        )
    }

    fun save(settings: NotificationSettings) {
        val editor = prefs.edit()
            .putBoolean("master_enabled", settings.masterEnabled)
            .putLong("muted_until_ms", settings.mutedUntilMs)
            .putInt("cooldown_seconds", settings.cooldownSeconds)
            .putInt("max_per_hour", settings.maxPerHourPerKind)
            .putBoolean("ignore_own_actions", settings.ignoreOwnActions)
            .putBoolean("bundle_bursts", settings.bundleBursts)
            .putBoolean("quiet_hours_enabled", settings.quietHoursEnabled)
            .putInt("quiet_start_hour", settings.quietStartHour)
            .putInt("quiet_end_hour", settings.quietEndHour)
            .putBoolean("background_enabled", settings.backgroundEnabled)
        NotificationKind.entries.forEach { kind ->
            editor.putBoolean("kind_${kind.id}", settings.isKindEnabled(kind))
        }
        editor.apply()
    }

    fun loadFcmToken(): String? = prefs.getString("fcm_token", null)?.takeIf { it.isNotBlank() }

    fun saveFcmToken(token: String) {
        prefs.edit().putString("fcm_token", token).apply()
    }

    fun loadLastRemoteUserId(): String? =
        prefs.getString("last_remote_user_id", null)?.takeIf { it.isNotBlank() }

    fun saveLastRemoteUserId(userId: String?) {
        prefs.edit().apply {
            if (userId.isNullOrBlank()) remove("last_remote_user_id")
            else putString("last_remote_user_id", userId)
        }.apply()
    }

    fun loadApprovedFirebaseUid(): String? =
        prefs.getString("approved_firebase_uid", null)?.takeIf { it.isNotBlank() }

    fun saveApprovedFirebaseUid(uid: String?) {
        prefs.edit().apply {
            if (uid.isNullOrBlank()) remove("approved_firebase_uid")
            else putString("approved_firebase_uid", uid)
        }.apply()
    }
}

class NotificationInboxStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("bbc_radio2_notification_inbox", Context.MODE_PRIVATE)

    fun load(): List<NotificationLogEntry> {
        val raw = prefs.getString("entries", null) ?: return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                val kindId = obj.optString("kind")
                val kind = NotificationKind.entries.find { it.id == kindId } ?: NotificationKind.STATUS_CHANGES
                NotificationLogEntry(
                    id = obj.optLong("id"),
                    kind = kind,
                    title = obj.optString("title"),
                    body = obj.optString("body"),
                    timestampMs = obj.optLong("timestampMs"),
                    isRead = obj.optBoolean("isRead", false),
                    deliveredAsPush = obj.optBoolean("deliveredAsPush", false),
                    suppressedReason = obj.optString("suppressedReason").takeIf { it.isNotBlank() && it != "null" },
                    burstCount = obj.optInt("burstCount", 1).coerceAtLeast(1),
                )
            }
        }.getOrDefault(emptyList())
    }

    fun save(entries: List<NotificationLogEntry>) {
        val arr = org.json.JSONArray()
        entries.take(40).forEach { entry ->
            val obj = org.json.JSONObject()
                .put("id", entry.id)
                .put("kind", entry.kind.id)
                .put("title", entry.title)
                .put("body", entry.body)
                .put("timestampMs", entry.timestampMs)
                .put("isRead", entry.isRead)
                .put("deliveredAsPush", entry.deliveredAsPush)
                .put("burstCount", entry.burstCount)
            if (entry.suppressedReason != null) {
                obj.put("suppressedReason", entry.suppressedReason)
            }
            arr.put(obj)
        }
        prefs.edit().putString("entries", arr.toString()).apply()
    }
}
