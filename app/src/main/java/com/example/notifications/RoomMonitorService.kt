package com.example.notifications

import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkRequest
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import com.example.auth.SupabaseAuthManager
import com.example.data.HttpAuthException
import com.example.data.SupabaseClient
import com.example.data.SupabaseConfig
import com.example.data.SupabaseRealtimeClient
import com.example.data.SupabaseRealtimeEvent
import com.example.data.SupabaseRealtimeSession
import com.example.update.AppUpdateCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Keeps an authenticated Supabase Realtime connection alive in the background so push
 * notifications fire immediately even when the app is closed or swiped away from Recents.
 *
 * When MainActivity is visible in the foreground, this service enters lightweight standby
 * so StudioViewModel owns the single live Realtime socket with zero duplicate connections.
 */
class RoomMonitorService : Service() {
    companion object {
        const val ACTION_START = "com.example.notifications.ACTION_START_MONITOR"
        const val ACTION_STOP = "com.example.notifications.ACTION_STOP_MONITOR"
        const val ACTION_PAUSE_FROM_NOTIFICATION = "com.example.notifications.ACTION_PAUSE_FROM_NOTIFICATION"

        private const val POLL_INTERVAL_DISCONNECTED_MS = 15_000L
        private const val INVALIDATE_DEBOUNCE_MS = 350L
        private const val UPDATE_CHECK_INTERVAL_MS = 5L * 60L * 1000L
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeRealtime: SupabaseRealtimeSession? = null
    private var connectJob: Job? = null
    private var pollJob: Job? = null
    private var updateCheckJob: Job? = null
    private var reconnectJob: Job? = null
    private var invalidateSyncJob: Job? = null
    private var reconnectAttempt = 0
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    override fun onCreate() {
        super.onCreate()
        NotificationCenter.ensureInitialized(this)
        registerNetworkCallback()
        observeForegroundTransitions()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        NotificationCenter.ensureInitialized(this)

        when (intent?.action) {
            ACTION_PAUSE_FROM_NOTIFICATION -> {
                val cur = NotificationCenter.settings.value
                NotificationCenter.updateSettings(this, cur.copy(backgroundEnabled = false))
                stopForegroundSafely()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_STOP -> {
                disconnectAll()
                stopForegroundSafely()
                stopSelf()
                return START_NOT_STICKY
            }
        }

        if (!BackgroundSyncController.shouldRunBackground(this)) {
            disconnectAll()
            stopForegroundSafely()
            stopSelf()
            return START_NOT_STICKY
        }

        if (!promoteToForeground("Live alerts active in background")) {
            BackgroundSyncController.enqueueImmediateSync(this, delaySeconds = 10L)
            NotificationCenter.updateBackgroundStatus(
                mode = BackgroundMonitorMode.WORKMANAGER_ONLY,
                detail = "Scheduled periodic background checks (15 min)",
            )
            stopSelf()
            return START_NOT_STICKY
        }

        evaluateConnectionMode()
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        NotificationCenter.setAppForeground(false)
        if (BackgroundSyncController.shouldRunBackground(this)) {
            BackgroundSyncController.schedulePeriodicWorker(this)
            BackgroundSyncController.enqueueImmediateSync(this, delaySeconds = 8L)
            evaluateConnectionMode()
        }
    }

    override fun onDestroy() {
        unregisterNetworkCallback()
        disconnectAll()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun observeForegroundTransitions() {
        serviceScope.launch {
            NotificationCenter.isAppForeground.collectLatest {
                evaluateConnectionMode()
            }
        }
    }

    private fun evaluateConnectionMode() {
        if (!BackgroundSyncController.shouldRunBackground(this)) {
            disconnectAll()
            stopForegroundSafely()
            stopSelf()
            return
        }
        if (NotificationCenter.isAppForeground.value) {
            disconnectAll()
            updateServiceStatus(
                mode = BackgroundMonitorMode.STANDBY_FOREGROUND,
                text = "App open · Ready for background alerts",
            )
        } else {
            connectBackgroundMonitor()
            startBackgroundUpdateChecks()
        }
    }

    private fun connectBackgroundMonitor() {
        if (connectJob?.isActive == true || activeRealtime != null) return
        val session = SupabaseAuthManager.currentSession(this) ?: return
        if (!SupabaseConfig.isConfigured) return

        reconnectJob?.cancel()
        connectJob = serviceScope.launch {
            updateServiceStatus(
                mode = BackgroundMonitorMode.CONNECTING,
                text = "Connecting to Supabase Realtime…",
            )
            val token = SupabaseAuthManager.getFreshAccessToken(this@RoomMonitorService, forceRefresh = reconnectAttempt > 0)
            if (token == null) {
                startPollingFallback()
                scheduleReconnect()
                return@launch
            }
            activeRealtime = SupabaseRealtimeClient.connect(token) { event ->
                handleRealtimeEvent(event, session.userId)
            }
        }
    }

    private fun handleRealtimeEvent(event: SupabaseRealtimeEvent, userId: String) {
        when (event) {
            SupabaseRealtimeEvent.Joined -> {
                reconnectAttempt = 0
                stopPollingFallback()
                updateServiceStatus(
                    mode = BackgroundMonitorMode.CONNECTED_REALTIME,
                    text = "Live room alerts active",
                    lastCheckMs = System.currentTimeMillis(),
                )
                serviceScope.launch { pullAndProcessSnapshot(userId) }
            }
            is SupabaseRealtimeEvent.JoinError -> {
                activeRealtime?.close()
                activeRealtime = null
                if (event.isAuthInvalid) {
                    serviceScope.launch {
                        val check = SupabaseClient.verifyAuthorizedUser(this@RoomMonitorService, userId)
                        if (check.isFailure) {
                            revokeAndStop()
                        } else {
                            startPollingFallback()
                            scheduleReconnect()
                        }
                    }
                } else {
                    if (event.isAuthExpired) reconnectAttempt = maxOf(reconnectAttempt, 1)
                    startPollingFallback()
                    scheduleReconnect()
                }
            }
            is SupabaseRealtimeEvent.PostgresChange -> {
                invalidateSyncJob?.cancel()
                invalidateSyncJob = serviceScope.launch {
                    delay(INVALIDATE_DEBOUNCE_MS)
                    pullAndProcessSnapshot(userId)
                }
            }
            is SupabaseRealtimeEvent.Broadcast -> {
                val myRemoteId = NotificationCenter.getLastRemoteUserId(this)
                when (event.event) {
                    "big_dick" -> {
                        val payload = event.payload
                        val who = payload.optString("displayName").ifBlank { "Someone" }
                        val note = payload.optString("note")
                        val body = if (note.isNotBlank() && note != "null") "$who: $note" else "$who triggered a soundboard clip"
                        NotificationCenter.dispatchAlert(
                            context = this,
                            kind = NotificationKind.SOUNDBOARD_ALERTS,
                            title = "Soundboard alert",
                            body = body,
                            dedupKey = "soundboard:${payload.optString("id").ifBlank { (System.currentTimeMillis() / 3000L).toString() }}",
                            isOwnAction = payload.optString("userId") == myRemoteId,
                        )
                    }
                    "room:broadcast" -> {
                        val channel = event.payload.optString("channel")
                        val evName = event.payload.optString("event")
                        val inner = event.payload.optJSONObject("payload")
                        when (channel) {
                            "big_dick" -> {
                                val who = inner?.optString("displayName").orEmpty().ifBlank { "Someone" }
                                NotificationCenter.dispatchAlert(
                                    context = this,
                                    kind = NotificationKind.SOUNDBOARD_ALERTS,
                                    title = "Soundboard alert",
                                    body = "$who triggered $evName",
                                    dedupKey = "soundboard:${inner?.optString("id") ?: System.currentTimeMillis() / 3000L}",
                                    isOwnAction = inner?.optString("userId") == myRemoteId,
                                )
                            }
                            "notifications" -> {
                                val title = inner?.optString("title").orEmpty().ifBlank { "Room update" }
                                val body = inner?.optString("body").orEmpty().ifBlank { evName }
                                NotificationCenter.dispatchAlert(
                                    context = this,
                                    kind = NotificationKind.STATUS_CHANGES,
                                    title = title,
                                    body = body,
                                    dedupKey = "broadcast:$channel:$evName:${System.currentTimeMillis() / 4000L}",
                                    isOwnAction = inner?.optString("userId") == myRemoteId,
                                )
                            }
                        }
                    }
                }
            }
            is SupabaseRealtimeEvent.SystemStatus -> {
                if (event.status == "error" && event.message.contains("expired", ignoreCase = true)) {
                    activeRealtime?.close()
                    activeRealtime = null
                    reconnectAttempt = maxOf(reconnectAttempt, 1)
                    scheduleReconnect()
                }
            }
            is SupabaseRealtimeEvent.ChannelClosed,
            is SupabaseRealtimeEvent.Failure,
            -> {
                activeRealtime?.close()
                activeRealtime = null
                if (!NotificationCenter.isAppForeground.value &&
                    BackgroundSyncController.shouldRunBackground(this@RoomMonitorService)
                ) {
                    startPollingFallback()
                    updateServiceStatus(
                        mode = BackgroundMonitorMode.POLLING_REST,
                        text = "Reconnecting live room alerts…",
                    )
                    scheduleReconnect()
                }
            }
        }
    }

    private fun revokeAndStop() {
        NotificationCenter.resetSession(this, clearInbox = true)
        BackgroundSyncController.stopAll(this)
        disconnectAll()
        stopForegroundSafely()
        stopSelf()
    }

    private suspend fun pullAndProcessSnapshot(expectedUserId: String) {
        if (!BackgroundSyncController.shouldRunBackground(this)) return
        SupabaseClient.pullRoomSnapshot(this).onSuccess { snapshot ->
            if (!SupabaseClient.isAuthorizedMe(snapshot.me, expectedUserId)) {
                revokeAndStop()
                return@onSuccess
            }
            NotificationCenter.processSnapshotForAlerts(this, snapshot, expectedUserId)
            val now = System.currentTimeMillis()
            val mode = if (activeRealtime != null) {
                BackgroundMonitorMode.CONNECTED_REALTIME
            } else {
                BackgroundMonitorMode.POLLING_REST
            }
            updateServiceStatus(
                mode = mode,
                text = if (mode == BackgroundMonitorMode.CONNECTED_REALTIME) {
                    "Live room alerts active"
                } else {
                    "Listening for room alerts"
                },
                lastCheckMs = now,
            )
        }.onFailure { err ->
            if (err is HttpAuthException) {
                revokeAndStop()
            }
        }
    }

    private fun startPollingFallback() {
        if (pollJob?.isActive == true) return
        pollJob = serviceScope.launch {
            while (!NotificationCenter.isAppForeground.value &&
                activeRealtime == null &&
                BackgroundSyncController.shouldRunBackground(this@RoomMonitorService)
            ) {
                val uid = SupabaseAuthManager.currentSession(this@RoomMonitorService)?.userId
                if (uid != null) {
                    pullAndProcessSnapshot(uid)
                }
                delay(POLL_INTERVAL_DISCONNECTED_MS)
            }
        }
    }

    private fun stopPollingFallback() {
        pollJob?.cancel()
        pollJob = null
    }

    private fun startBackgroundUpdateChecks() {
        if (updateCheckJob?.isActive == true) return
        updateCheckJob = serviceScope.launch {
            while (!NotificationCenter.isAppForeground.value &&
                BackgroundSyncController.shouldRunBackground(this@RoomMonitorService)
            ) {
                AppUpdateCoordinator.checkForUpdates(
                    context = this@RoomMonitorService,
                    force = false,
                    allowNotification = true,
                )
                delay(UPDATE_CHECK_INTERVAL_MS)
            }
        }
    }

    private fun scheduleReconnect() {
        reconnectJob?.cancel()
        val delaySec = minOf(60L, 2L shl reconnectAttempt.coerceAtMost(5))
        reconnectAttempt++
        reconnectJob = serviceScope.launch {
            delay(delaySec * 1000L)
            if (!NotificationCenter.isAppForeground.value &&
                activeRealtime == null &&
                BackgroundSyncController.shouldRunBackground(this@RoomMonitorService)
            ) {
                connectBackgroundMonitor()
            }
        }
    }

    private fun disconnectAll() {
        connectJob?.cancel()
        connectJob = null
        reconnectJob?.cancel()
        reconnectJob = null
        invalidateSyncJob?.cancel()
        invalidateSyncJob = null
        updateCheckJob?.cancel()
        updateCheckJob = null
        stopPollingFallback()
        activeRealtime?.close()
        activeRealtime = null
        reconnectAttempt = 0
    }

    private fun promoteToForeground(statusText: String): Boolean {
        val notification = RoomNotificationManager.buildServiceNotification(this, statusText)
        return try {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING
            } else {
                0
            }
            ServiceCompat.startForeground(
                this,
                RoomNotificationManager.SERVICE_NOTIFICATION_ID,
                notification,
                type,
            )
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun stopForegroundSafely() {
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
    }

    private fun updateServiceStatus(
        mode: BackgroundMonitorMode,
        text: String,
        lastCheckMs: Long? = NotificationCenter.backgroundStatus.value.lastCheckMs,
    ) {
        NotificationCenter.updateBackgroundStatus(mode = mode, detail = text, lastCheckMs = lastCheckMs)
        val manager = getSystemService(NotificationManager::class.java) ?: return
        runCatching {
            manager.notify(
                RoomNotificationManager.SERVICE_NOTIFICATION_ID,
                RoomNotificationManager.buildServiceNotification(this, text),
            )
        }
    }

    private fun registerNetworkCallback() {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (!NotificationCenter.isAppForeground.value &&
                    activeRealtime == null &&
                    BackgroundSyncController.shouldRunBackground(this@RoomMonitorService)
                ) {
                    reconnectAttempt = 0
                    connectBackgroundMonitor()
                }
            }
        }
        runCatching {
            cm.registerNetworkCallback(NetworkRequest.Builder().build(), callback)
            networkCallback = callback
        }
    }

    private fun unregisterNetworkCallback() {
        val cb = networkCallback ?: return
        networkCallback = null
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        runCatching { cm.unregisterNetworkCallback(cb) }
    }
}
