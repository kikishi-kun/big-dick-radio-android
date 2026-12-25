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
import com.example.auth.getFreshFirebaseIdToken
import com.example.data.CloudSqlApiClient
import com.example.data.HttpAuthException
import com.example.update.AppUpdateCoordinator
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import okhttp3.WebSocket
import org.json.JSONObject

/**
 * Keeps an authenticated room connection alive in the background so push notifications
 * fire immediately even when the app is closed or swiped away from Recents.
 *
 * When MainActivity is visible in the foreground, this service enters lightweight standby
 * so StudioViewModel owns the single live WebSocket with zero duplicate connections.
 */
class RoomMonitorService : Service() {
    companion object {
        const val ACTION_START = "com.example.notifications.ACTION_START_MONITOR"
        const val ACTION_STOP = "com.example.notifications.ACTION_STOP_MONITOR"
        const val ACTION_PAUSE_FROM_NOTIFICATION = "com.example.notifications.ACTION_PAUSE_FROM_NOTIFICATION"

        private const val POLL_INTERVAL_DISCONNECTED_MS = 15_000L
        private const val POLL_INTERVAL_WS_404_MS = 10_000L
        private const val INVALIDATE_DEBOUNCE_MS = 350L
        private const val UPDATE_CHECK_INTERVAL_MS = 5L * 60L * 1000L
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeWebSocket: WebSocket? = null
    private var wsConnectJob: Job? = null
    private var pollJob: Job? = null
    private var updateCheckJob: Job? = null
    private var reconnectJob: Job? = null
    private var invalidateSyncJob: Job? = null
    private var reconnectAttempt = 0
    private var wsGot404 = false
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
            // OS blocked FGS start right now; rely on WorkManager fallback cleanly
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
        // App was swiped away from Recents: ensure WorkManager fallback is armed and try to stay alive.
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
            // App UI owns the active WebSocket while on screen
            disconnectAll()
            updateServiceStatus(
                mode = BackgroundMonitorMode.STANDBY_FOREGROUND,
                text = "App open · Ready for background alerts",
            )
        } else {
            // App is backgrounded or closed: take over live connection
            connectBackgroundMonitor()
            startBackgroundUpdateChecks()
        }
    }

    private fun connectBackgroundMonitor() {
        if (wsConnectJob?.isActive == true || activeWebSocket != null) return
        val firebaseUser = runCatching { Firebase.auth.currentUser }.getOrNull() ?: return
        if (!CloudSqlApiClient.isConfigured) return

        reconnectJob?.cancel()
        wsConnectJob = serviceScope.launch {
            updateServiceStatus(
                mode = BackgroundMonitorMode.CONNECTING,
                text = "Connecting for background alerts…",
            )
            val token = getFreshFirebaseIdToken(forceRefresh = reconnectAttempt > 0)
            if (token == null) {
                startPollingFallback()
                scheduleReconnect()
                return@launch
            }
            activeWebSocket = CloudSqlApiClient.openWebSocket(
                token = token,
                onOpen = {
                    updateServiceStatus(
                        mode = BackgroundMonitorMode.CONNECTING,
                        text = "Authenticating live room alerts…",
                    )
                },
                onMessage = { raw ->
                    handleFrame(raw, firebaseUser.uid)
                },
                onFailure = { reason, httpCode ->
                    activeWebSocket = null
                    wsGot404 = httpCode == 404 || reason.contains("404")
                    startPollingFallback()
                    updateServiceStatus(
                        mode = BackgroundMonitorMode.POLLING_REST,
                        text = if (wsGot404) {
                            "Checking room every 10s for alerts"
                        } else {
                            "Reconnecting · Checking room for alerts"
                        },
                    )
                    scheduleReconnect(slowBackoff = wsGot404)
                },
                onClosed = {
                    activeWebSocket = null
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
                },
            )
        }
    }

    private fun handleFrame(raw: String, fallbackUid: String) {
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return
        when (json.optString("type")) {
            "ready" -> {
                reconnectAttempt = 0
                wsGot404 = false
                stopPollingFallback()
                updateServiceStatus(
                    mode = BackgroundMonitorMode.CONNECTED_WS,
                    text = "Live room alerts active",
                    lastCheckMs = System.currentTimeMillis(),
                )
                serviceScope.launch { pullAndProcessSnapshot(fallbackUid) }
            }
            "room:invalidate" -> {
                invalidateSyncJob?.cancel()
                invalidateSyncJob = serviceScope.launch {
                    delay(INVALIDATE_DEBOUNCE_MS)
                    pullAndProcessSnapshot(fallbackUid)
                }
            }
            "big_dick" -> {
                val payload = json.optJSONObject("payload")
                val who = payload?.optString("displayName").orEmpty().ifBlank { "Someone" }
                val note = payload?.optString("note").orEmpty()
                val body = if (note.isNotBlank()) "$who: $note" else "$who triggered a soundboard clip"
                val myRemoteId = NotificationCenter.getLastRemoteUserId(this)
                NotificationCenter.dispatchAlert(
                    context = this,
                    kind = NotificationKind.SOUNDBOARD_ALERTS,
                    title = "Soundboard alert",
                    body = body,
                    dedupKey = "soundboard:${payload?.optString("id") ?: System.currentTimeMillis() / 3000L}",
                    isOwnAction = payload?.optString("userId") == myRemoteId,
                )
            }
            "room:broadcast" -> {
                val channel = json.optString("channel")
                val event = json.optString("event")
                val payload = json.optJSONObject("payload")
                val myRemoteId = NotificationCenter.getLastRemoteUserId(this)
                when (channel) {
                    "big_dick" -> {
                        val who = payload?.optString("displayName").orEmpty().ifBlank { "Someone" }
                        NotificationCenter.dispatchAlert(
                            context = this,
                            kind = NotificationKind.SOUNDBOARD_ALERTS,
                            title = "Soundboard alert",
                            body = "$who triggered $event",
                            dedupKey = "soundboard:${payload?.optString("id") ?: System.currentTimeMillis() / 3000L}",
                            isOwnAction = payload?.optString("userId") == myRemoteId,
                        )
                    }
                    "notifications" -> {
                        val title = payload?.optString("title").orEmpty().ifBlank { "Room update" }
                        val body = payload?.optString("body").orEmpty().ifBlank { event }
                        NotificationCenter.dispatchAlert(
                            context = this,
                            kind = NotificationKind.STATUS_CHANGES,
                            title = title,
                            body = body,
                            dedupKey = "broadcast:$channel:$event:${System.currentTimeMillis() / 4000L}",
                            isOwnAction = payload?.optString("userId") == myRemoteId,
                        )
                    }
                }
            }
            "snapshot" -> {
                val snapshotObj = json.optJSONObject("data") ?: json.optJSONObject("payload") ?: json
                val snapshot = CloudSqlApiClient.parseSnapshot(snapshotObj)
                if (!CloudSqlApiClient.isAuthorizedMe(snapshot.me, fallbackUid)) {
                    revokeAndStop()
                    return
                }
                NotificationCenter.processSnapshotForAlerts(this, snapshot, fallbackUid)
                updateServiceStatus(
                    mode = BackgroundMonitorMode.CONNECTED_WS,
                    text = "Live room alerts active",
                    lastCheckMs = System.currentTimeMillis(),
                )
            }
            "error", "unauthorized", "forbidden" -> {
                val code = json.optInt("code", json.optInt("status", 0))
                val type = json.optString("type")
                if (type == "unauthorized" || type == "forbidden" || code == 401 || code == 403) {
                    revokeAndStop()
                }
            }
            else -> {
                if (json.has("queue") || json.has("party_state") || json.has("party")) {
                    val snapshot = CloudSqlApiClient.parseSnapshot(json)
                    if (!CloudSqlApiClient.isAuthorizedMe(snapshot.me, fallbackUid)) {
                        revokeAndStop()
                        return
                    }
                    NotificationCenter.processSnapshotForAlerts(this, snapshot, fallbackUid)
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

    private suspend fun pullAndProcessSnapshot(fallbackUid: String) {
        if (!BackgroundSyncController.shouldRunBackground(this)) return
        CloudSqlApiClient.pullRoomSnapshot().onSuccess { snapshot ->
            if (!CloudSqlApiClient.isAuthorizedMe(snapshot.me, fallbackUid)) {
                revokeAndStop()
                return@onSuccess
            }
            NotificationCenter.processSnapshotForAlerts(this, snapshot, fallbackUid)
            val now = System.currentTimeMillis()
            val mode = if (activeWebSocket != null) {
                BackgroundMonitorMode.CONNECTED_WS
            } else {
                BackgroundMonitorMode.POLLING_REST
            }
            updateServiceStatus(
                mode = mode,
                text = if (mode == BackgroundMonitorMode.CONNECTED_WS) {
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
                activeWebSocket == null &&
                BackgroundSyncController.shouldRunBackground(this@RoomMonitorService)
            ) {
                val uid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
                if (uid != null) {
                    pullAndProcessSnapshot(uid)
                }
                delay(if (wsGot404) POLL_INTERVAL_WS_404_MS else POLL_INTERVAL_DISCONNECTED_MS)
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

    private fun scheduleReconnect(slowBackoff: Boolean = false) {
        reconnectJob?.cancel()
        val delaySec = if (slowBackoff) 60L else minOf(60L, 2L shl reconnectAttempt.coerceAtMost(5))
        if (!slowBackoff) reconnectAttempt++
        reconnectJob = serviceScope.launch {
            delay(delaySec * 1000L)
            if (!NotificationCenter.isAppForeground.value &&
                activeWebSocket == null &&
                BackgroundSyncController.shouldRunBackground(this@RoomMonitorService)
            ) {
                connectBackgroundMonitor()
            }
        }
    }

    private fun disconnectAll() {
        wsConnectJob?.cancel()
        wsConnectJob = null
        reconnectJob?.cancel()
        reconnectJob = null
        invalidateSyncJob?.cancel()
        invalidateSyncJob = null
        updateCheckJob?.cancel()
        updateCheckJob = null
        stopPollingFallback()
        activeWebSocket?.close(1000, "monitor_standby")
        activeWebSocket = null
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
                    activeWebSocket == null &&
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
