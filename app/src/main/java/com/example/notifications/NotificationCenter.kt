package com.example.notifications

import android.content.Context
import com.example.auth.SupabaseAuthManager
import com.example.data.RemoteRoomSnapshot
import com.example.data.StudioRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.random.Random

enum class BackgroundMonitorMode {
    STOPPED,
    STANDBY_FOREGROUND,
    CONNECTING,
    CONNECTED_REALTIME,
    POLLING_REST,
    WORKMANAGER_ONLY,
}

data class BackgroundSyncStatus(
    val mode: BackgroundMonitorMode = BackgroundMonitorMode.STOPPED,
    val detail: String = "Background alerts idle",
    val lastCheckMs: Long? = null,
)

/**
 * Process-wide notification coordinator shared by MainActivity/StudioViewModel,
 * RoomMonitorService, and RoomSyncWorker.
 */
object NotificationCenter {
    @Volatile
    private var initialized = false
    private lateinit var prefsStore: NotificationPrefsStore
    private lateinit var inboxStore: NotificationInboxStore
    private lateinit var snapshotDiff: SnapshotNotificationDiff
    private val antiSpamGuard = NotificationAntiSpamGuard()

    private val _settings = MutableStateFlow(NotificationSettings())
    val settings: StateFlow<NotificationSettings> = _settings.asStateFlow()

    private val _inbox = MutableStateFlow<List<NotificationLogEntry>>(emptyList())
    val inbox: StateFlow<List<NotificationLogEntry>> = _inbox.asStateFlow()

    private val _backgroundStatus = MutableStateFlow(BackgroundSyncStatus())
    val backgroundStatus: StateFlow<BackgroundSyncStatus> = _backgroundStatus.asStateFlow()

    private val _isAppForeground = MutableStateFlow(false)
    val isAppForeground: StateFlow<Boolean> = _isAppForeground.asStateFlow()

    fun ensureInitialized(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val appCtx = context.applicationContext
            RoomNotificationManager.ensureChannels(appCtx)
            prefsStore = NotificationPrefsStore(appCtx)
            inboxStore = NotificationInboxStore(appCtx)
            snapshotDiff = SnapshotNotificationDiff(appCtx)
            _settings.value = prefsStore.load()
            _inbox.value = inboxStore.load()
            initialized = true
        }
    }

    fun setAppForeground(inForeground: Boolean) {
        _isAppForeground.value = inForeground
    }

    fun updateSettings(context: Context, updated: NotificationSettings) {
        ensureInitialized(context)
        _settings.value = updated
        prefsStore.save(updated)
        BackgroundSyncController.sync(context.applicationContext, allowStartService = _isAppForeground.value)
    }

    fun toggleKind(context: Context, kind: NotificationKind, enabled: Boolean) {
        ensureInitialized(context)
        val cur = _settings.value
        val nextMap = cur.kindEnabled.toMutableMap().apply { put(kind, enabled) }
        updateSettings(context, cur.copy(kindEnabled = nextMap))
    }

    fun markAllRead(context: Context) {
        ensureInitialized(context)
        _inbox.update { list ->
            val updated = list.map { it.copy(isRead = true) }
            inboxStore.save(updated)
            updated
        }
    }

    fun clearInbox(context: Context) {
        ensureInitialized(context)
        _inbox.value = emptyList()
        inboxStore.save(emptyList())
    }

    fun resetSession(context: Context, clearInbox: Boolean = true) {
        ensureInitialized(context)
        snapshotDiff.reset()
        antiSpamGuard.resetSessionHistory()
        prefsStore.saveLastRemoteUserId(null)
        prefsStore.saveApprovedUserId(null)
        if (clearInbox) {
            _inbox.value = emptyList()
            inboxStore.save(emptyList())
        }
    }

    fun setApprovedUserId(context: Context, uid: String?) {
        ensureInitialized(context)
        prefsStore.saveApprovedUserId(uid)
    }

    fun isUidApproved(context: Context, uid: String?): Boolean {
        if (uid.isNullOrBlank()) return false
        ensureInitialized(context)
        return prefsStore.loadApprovedUserId() == uid
    }

    fun saveRemoteUserId(context: Context, userId: String?) {
        ensureInitialized(context)
        prefsStore.saveLastRemoteUserId(userId)
    }

    fun getLastRemoteUserId(context: Context): String? {
        ensureInitialized(context)
        return prefsStore.loadLastRemoteUserId()
    }

    fun updateBackgroundStatus(
        mode: BackgroundMonitorMode,
        detail: String,
        lastCheckMs: Long? = _backgroundStatus.value.lastCheckMs,
    ) {
        _backgroundStatus.update {
            it.copy(
                mode = mode,
                detail = detail,
                lastCheckMs = lastCheckMs,
            )
        }
    }

    fun processSnapshotForAlerts(
        context: Context,
        snapshot: RemoteRoomSnapshot,
        fallbackUserId: String,
    ) {
        ensureInitialized(context)
        val me = snapshot.me ?: return
        if (!me.approved) return
        val session = SupabaseAuthManager.currentSession(context) ?: return
        if (!isUidApproved(context, session.userId)) return
        val effectiveUserId = me.userId
        prefsStore.saveLastRemoteUserId(me.userId)
        val profileMap = StudioRepository.mapProfilesToRoomUsers(snapshot.profiles)
        val alerts = snapshotDiff.diff(snapshot, effectiveUserId, profileMap)
        alerts.forEach { alert ->
            dispatchAlert(
                context = context,
                kind = alert.kind,
                title = alert.title,
                body = alert.body,
                dedupKey = alert.dedupKey,
                isOwnAction = alert.isOwnAction,
            )
        }
    }

    fun dispatchAlert(
        context: Context,
        kind: NotificationKind,
        title: String,
        body: String,
        dedupKey: String,
        isOwnAction: Boolean,
        bypassCooldownForTest: Boolean = false,
    ): Boolean {
        ensureInitialized(context)
        val currentSettings = _settings.value
        val now = System.currentTimeMillis()
        return when (
            val decision = antiSpamGuard.evaluate(
                settings = currentSettings,
                kind = kind,
                dedupKey = dedupKey,
                isOwnAction = isOwnAction,
                bypassCooldownForTest = bypassCooldownForTest,
                nowMs = now,
            )
        ) {
            is AntiSpamDecision.Allow -> {
                val posted = RoomNotificationManager.postNotification(
                    context = context.applicationContext,
                    kind = kind,
                    title = title,
                    body = body,
                    bundleBursts = currentSettings.bundleBursts,
                    burstCount = decision.burstCount,
                )
                val entry = NotificationLogEntry(
                    id = now + Random.nextLong(1, 9999),
                    kind = kind,
                    title = title,
                    body = body,
                    timestampMs = now,
                    isRead = false,
                    deliveredAsPush = posted,
                    burstCount = decision.burstCount,
                )
                appendInboxEntry(entry)
                posted
            }
            is AntiSpamDecision.Suppress -> {
                if (decision.reason != "Ignored own action" && decision.reason != "Duplicate suppressed") {
                    val entry = NotificationLogEntry(
                        id = now + Random.nextLong(1, 9999),
                        kind = kind,
                        title = title,
                        body = body,
                        timestampMs = now,
                        isRead = true,
                        deliveredAsPush = false,
                        suppressedReason = decision.reason,
                    )
                    appendInboxEntry(entry)
                }
                false
            }
        }
    }

    private fun appendInboxEntry(entry: NotificationLogEntry) {
        _inbox.update { current ->
            val updated = (listOf(entry) + current).take(40)
            inboxStore.save(updated)
            updated
        }
    }
}
