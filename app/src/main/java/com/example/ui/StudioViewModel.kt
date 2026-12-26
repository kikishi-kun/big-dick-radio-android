package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.audio.PlaybackStatus
import com.example.audio.RadioAudioPlayer
import com.example.audio.RadioPlayerState
import com.example.audio.SoundboardCatalog
import com.example.audio.SoundboardClip
import com.example.audio.SoundboardKind
import com.example.audio.SoundboardPlaybackState
import com.example.audio.SoundboardPlayer
import com.example.auth.AuthenticatedUser
import com.example.auth.SupabaseAuthManager
import com.example.data.ActivitySessionEntity
import com.example.data.AiDoomClient
import com.example.data.AiDoomEngine
import com.example.data.AiDoomItem
import com.example.data.AiDoomUiState
import com.example.data.BackendConnectionState
import com.example.data.BackendStatus
import com.example.data.BetPick
import com.example.data.BetStatus
import com.example.data.ChatMessageEntity
import com.example.data.CuntyBetsBet
import com.example.data.CuntyBetsClient
import com.example.data.CuntyBetsEngine
import com.example.data.CuntyBetsStatePayload
import com.example.data.CuntyBetsUiState
import com.example.data.CuntyBetsWallet
import com.example.data.CustomStationEntity
import com.example.data.FrequentStatusItem
import com.example.data.HttpAuthException
import com.example.data.OmnibarSearchEngine
import com.example.data.QueueItemEntity
import com.example.data.RadioCategory
import com.example.data.RadioGenre
import com.example.data.RadioMood
import com.example.data.RadioStation
import com.example.data.RecommendationEntity
import com.example.data.RemoteActivityStat
import com.example.data.RemoteMe
import com.example.data.RemotePlaybackSync
import com.example.data.RoomStateEntity
import com.example.data.RoomStatusEntity
import com.example.data.RoomStatusItem
import com.example.data.RoomUser
import com.example.data.StatusDraftResult
import com.example.data.StatusGroup
import com.example.data.StudioCatalog
import com.example.data.StudioDatabase
import com.example.data.StudioRepository
import com.example.data.SupabaseClient
import com.example.data.SupabaseConfig
import com.example.data.SupabaseRealtimeClient
import com.example.data.SupabaseRealtimeEvent
import com.example.data.SupabaseRealtimeSession
import com.example.data.YouTubeSearchVideo
import com.example.notifications.BackgroundSyncController
import com.example.notifications.BackgroundSyncStatus
import com.example.notifications.NotificationCenter
import com.example.notifications.NotificationKind
import com.example.notifications.NotificationLogEntry
import com.example.notifications.NotificationSettings
import com.example.notifications.RoomNotificationManager
import com.example.update.AppUpdateCoordinator
import com.example.update.AppUpdateScheduler
import com.example.update.AppUpdateUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import kotlin.random.Random

data class OmnibarSearchState(
    val query: String = "",
    val isLoading: Boolean = false,
    val suggestions: List<String> = emptyList(),
    val videos: List<YouTubeSearchVideo> = emptyList(),
    val queuedVideoIds: Set<String> = emptySet(),
    val error: String? = null,
)

enum class QueueSortMode(val label: String) {
    TOP("Top"),
    NEWEST("Newest"),
    OLDEST("Oldest"),
}

data class ReactionParticle(
    val id: Long,
    val emoji: String,
    val xFraction: Float,
    val createdAt: Long,
)

data class BeerCheerEvent(
    val senderName: String,
    val totalDrinks: Int,
    val id: Long,
)

data class VideoPlaybackSync(
    val playbackKey: String = "",
    val remoteQueueId: String? = null,
    val url: String? = null,
    val startedAtMs: Long? = null,
    val explicitPositionSec: Long? = null,
    val isRemotelyActive: Boolean = false,
    val syncRevision: Long = 0L,
) {
    fun computeTargetPositionSeconds(nowMs: Long): Long {
        if (explicitPositionSec != null && explicitPositionSec >= 0L) {
            return explicitPositionSec
        }
        val started = startedAtMs ?: return 0L
        return ((nowMs - started) / 1000L).coerceAtLeast(0L)
    }
}

data class StudioUiState(
    val roomState: RoomStateEntity = RoomStateEntity(),
    val queue: List<QueueItemEntity> = emptyList(),
    val queueSort: QueueSortMode = QueueSortMode.TOP,
    val chatMessages: List<ChatMessageEntity> = emptyList(),
    val recommendations: List<RecommendationEntity> = emptyList(),
    val customStations: List<CustomStationEntity> = emptyList(),
    val activitySessions: List<ActivitySessionEntity> = emptyList(),
    val cuntyBets: CuntyBetsUiState = CuntyBetsUiState(),
    val aiDoom: AiDoomUiState = AiDoomUiState(),
    val profileIdToUser: Map<String, RoomUser> = emptyMap(),
    val radioState: RadioPlayerState = RadioPlayerState(),
    val onAirSeconds: Long = 0L,
    val sleepTimerRemainingSec: Long? = null,
    val nowMs: Long = System.currentTimeMillis(),
    val isVideoPlaying: Boolean = true,
    val videoSync: VideoPlaybackSync = VideoPlaybackSync(),
    val reactionParticles: List<ReactionParticle> = emptyList(),
    val beerCheer: BeerCheerEvent? = null,
    val toastMessage: String? = null,
    val backendStatus: BackendStatus = BackendStatus(),
    val showAuthPrompt: Boolean = false,
    val notificationSettings: NotificationSettings = NotificationSettings(),
    val notificationInbox: List<NotificationLogEntry> = emptyList(),
    val backgroundSyncStatus: BackgroundSyncStatus = BackgroundSyncStatus(),
    val activeUserIdVerified: String? = null,
    val appUpdate: AppUpdateUiState = AppUpdateUiState(),
    val roomStatuses: List<RoomStatusEntity> = emptyList(),
    val roomStatusesSynced: Boolean = false,
    val activityStats: List<RemoteActivityStat> = emptyList(),
    val myRemoteUserId: String? = null,
) {
    val unreadNotificationCount: Int
        get() = notificationInbox.count { !it.isRead }
    val activeUser: RoomUser
        get() = (activeUserIdVerified?.let { id -> RoomUser.entries.find { it.id == id } })
            ?: RoomUser.entries.find { it.id == roomState.activeUserId }
            ?: RoomUser.RAFAEL

    val isIdentityVerified: Boolean
        get() = activeUserIdVerified != null

    val allRoomStatuses: List<RoomStatusItem>
        get() = if (roomStatusesSynced) roomStatuses.map { it.toCatalogItem() } else StudioCatalog.DEFAULT_ROOM_STATUSES

    val activeRoomStatuses: List<RoomStatusItem>
        get() = allRoomStatuses.filter { !it.removed }

    val removedRoomStatuses: List<RoomStatusItem>
        get() = allRoomStatuses.filter { it.removed }

    val activeRoomStatusGroups: List<StatusGroup>
        get() = StudioCatalog.groupRoomStatuses(allRoomStatuses)

    val frequentStatuses: List<FrequentStatusItem>
        get() = myRemoteUserId?.let { uid ->
            StudioCatalog.rankFrequentStatuses(activityStats, uid, allRoomStatuses, limit = 6)
        }.orEmpty()

    val myActiveSession: ActivitySessionEntity?
        get() = if (activeUser == RoomUser.RAFAEL) activeRafaelSession else activeTexasSession

    val otherActiveSession: ActivitySessionEntity?
        get() = if (activeUser == RoomUser.RAFAEL) activeTexasSession else activeRafaelSession

    val myCuntyBetsWallet: CuntyBetsWallet?
        get() {
            val myUid = myRemoteUserId ?: remoteUserIdFor(activeUser) ?: return null
            return cuntyBets.payload?.wallets?.firstOrNull { it.userId == myUid }
        }

    val myCuntyBetsBalanceCents: Int
        get() = myCuntyBetsWallet?.balanceCents ?: CuntyBetsEngine.STARTING_BALANCE_CENTS

    fun remoteUserIdFor(user: RoomUser): String? =
        profileIdToUser.entries.firstOrNull { it.value == user }?.key
            ?: if (user == activeUser) myRemoteUserId else null

    fun displayNameForRemoteUser(remoteUid: String?): String {
        if (remoteUid.isNullOrBlank()) return "CuntyBets"
        return profileIdToUser[remoteUid]?.let { displayNameOf(it) } ?: "Player"
    }

    fun isOwnUser(user: RoomUser): Boolean =
        activeUserIdVerified != null && activeUserIdVerified == user.id

    fun isOwnItem(ownerUserId: String): Boolean =
        activeUserIdVerified != null && ownerUserId.isNotBlank() && activeUserIdVerified == ownerUserId

    fun displayNameOf(user: RoomUser): String = when (user) {
        RoomUser.RAFAEL -> roomState.rafaelDisplayName.ifBlank { user.displayName }
        RoomUser.TEXAS -> roomState.texasDisplayName.ifBlank { user.displayName }
    }

    fun displayNameOfId(userId: String): String = when (userId) {
        RoomUser.RAFAEL.id -> displayNameOf(RoomUser.RAFAEL)
        RoomUser.TEXAS.id -> displayNameOf(RoomUser.TEXAS)
        else -> "Room member"
    }

    val allStations: List<RadioStation>
        get() = StudioCatalog.BUILTIN_STATIONS + customStations.map { custom ->
            RadioStation(
                id = "custom-${custom.id}",
                name = custom.name,
                category = RadioCategory.entries.find { it.id == custom.categoryId } ?: RadioCategory.MUSIC,
                genre = RadioGenre.POP,
                streamUrl = custom.streamUrl,
                source = "Custom stream",
                country = "Custom",
                flag = "📡",
                tagline = custom.streamUrl,
                isCustom = true,
                addedBy = custom.addedBy,
            )
        }

    val favoriteStationIds: Set<String>
        get() = roomState.favoriteStationIdsCsv.split(",").filter { it.isNotBlank() }.toSet()

    val recentStationIds: List<String>
        get() = roomState.recentStationIdsCsv.split(",").filter { it.isNotBlank() }

    val sortedQueue: List<QueueItemEntity>
        get() = when (queueSort) {
            QueueSortMode.TOP -> queue.sortedWith(compareByDescending<QueueItemEntity> { it.score }.thenBy { it.createdAt })
            QueueSortMode.NEWEST -> queue.sortedByDescending { it.createdAt }
            QueueSortMode.OLDEST -> queue.sortedBy { it.createdAt }
        }

    val currentQueueItem: QueueItemEntity?
        get() = queue.find { it.id == roomState.currentQueueId } ?: sortedQueue.firstOrNull()

    val activeRafaelSession: ActivitySessionEntity?
        get() = activitySessions.firstOrNull { it.userId == RoomUser.RAFAEL.id && it.endedAt == null }

    val activeTexasSession: ActivitySessionEntity?
        get() = activitySessions.firstOrNull { it.userId == RoomUser.TEXAS.id && it.endedAt == null }

    val topReactedVideos: List<QueueItemEntity>
        get() = queue.filter { it.totalReactions >= StudioCatalog.MIN_TOP_REACTIONS }
            .sortedByDescending { it.totalReactions }
}

class StudioViewModel(
    application: Application,
    private val authorizedUser: AuthenticatedUser,
    initialRemoteMe: RemoteMe,
    private val onAccessRevoked: () -> Unit,
) : AndroidViewModel(application) {
    private val repository = StudioRepository(StudioDatabase.getInstance(application).studioDao())
    private val radioPlayer = RadioAudioPlayer()
    private val soundboardPlayer = SoundboardPlayer(application)
    val soundboardState: StateFlow<SoundboardPlaybackState> = soundboardPlayer.state
    private val seenSoundboardIds = LinkedHashSet<String>()
    private var lastBigDickClipId: String? = null
    private var lastImPissedClipId: String? = null
    private var lastGoodMorningClipId: String? = null
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var sessionRevoked = false

    private val _queueSort = MutableStateFlow(QueueSortMode.TOP)
    private val _onAirSeconds = MutableStateFlow(0L)
    private val _sleepRemaining = MutableStateFlow<Long?>(null)
    private val _nowMs = MutableStateFlow(System.currentTimeMillis())
    private val _isVideoPlaying = MutableStateFlow(true)
    private val _videoSync = MutableStateFlow(VideoPlaybackSync())
    private val _particles = MutableStateFlow<List<ReactionParticle>>(emptyList())
    private val _beerCheer = MutableStateFlow<BeerCheerEvent?>(null)
    private val _cuntyBets = MutableStateFlow(CuntyBetsUiState())
    private val _profileIdToUser = MutableStateFlow<Map<String, RoomUser>>(emptyMap())
    private val _toast = MutableStateFlow<String?>(null)
    private val _authUser = MutableStateFlow<AuthenticatedUser?>(authorizedUser)
    private val _activeUserIdVerified = MutableStateFlow<String?>(null)
    private val _roomStatusesSynced = MutableStateFlow(false)
    private val _activityStats = MutableStateFlow<List<RemoteActivityStat>>(emptyList())
    private val _myRemoteUserId = MutableStateFlow<String?>(initialRemoteMe.userId)
    private var statsLoadedOnce = false
    private var cuntyBetsLoadedOnce = false
    private var cuntyBetsRefreshJob: Job? = null
    private var settledCuntyBetIds: MutableSet<String>? = null
    private val _aiDoom = MutableStateFlow(AiDoomUiState())
    private var aiDoomLoadedOnce = false
    private var activeRealtime: SupabaseRealtimeSession? = null
    private var reconnectJob: Job? = null
    private var restPollJob: Job? = null
    private var invalidateSyncJob: Job? = null
    private var reconnectAttempt = 0
    private var lastRestSyncOk = false
    private var remoteUserId: String? = initialRemoteMe.userId
    private var lastRemotePlaybackKey: String? = null
    private var userPausedPlaybackKey: String? = null
    private var lastAutoAdvancedRemoteId: String? = null
    private var lastRemoteRadioStationId: String? = null
    private var userStoppedRadioStationId: String? = null
    private var syncedMaps = StudioRepository.SyncedIdMaps(emptyMap(), emptyMap(), emptyMap(), emptyMap())
    private val _backendStatus = MutableStateFlow(
        BackendStatus(
            BackendConnectionState.CONNECTING,
            "Connecting as ${authorizedUser.displayName}…",
            userEmail = authorizedUser.email,
            userName = authorizedUser.displayName,
            webUrl = SupabaseConfig.getSyncedWebUrl(application),
        )
    )
    private val _showAuthPrompt = MutableStateFlow(false)
    private val _omnibarState = MutableStateFlow(OmnibarSearchState())
    val omnibarState: StateFlow<OmnibarSearchState> = _omnibarState.asStateFlow()
    private var omnibarSearchJob: Job? = null
    private val _notificationSettings = NotificationCenter.settings
    private val _notificationInbox = NotificationCenter.inbox
    private val _backgroundSyncStatus = NotificationCenter.backgroundStatus
    private val _appUpdate = AppUpdateCoordinator.state

    companion object {
        fun provideFactory(
            application: Application,
            user: AuthenticatedUser,
            remoteMe: RemoteMe,
            onAccessRevoked: () -> Unit,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                if (modelClass.isAssignableFrom(StudioViewModel::class.java)) {
                    return StudioViewModel(application, user, remoteMe, onAccessRevoked) as T
                }
                throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
            }
        }
    }

    private val persistedFlow = combine(
        repository.roomState,
        repository.queueItems,
        repository.chatMessages,
        repository.recommendations,
        repository.customStations,
    ) { room, queue, chat, recs, custom ->
        PersistedBundle(room, queue, chat, recs, custom)
    }

    private val extraPersistedFlow = combine(
        repository.activitySessions,
        _cuntyBets,
        radioPlayer.state,
        _queueSort,
        _appUpdate,
    ) { sessions, cuntyBets, radio, sort, appUpdate ->
        ExtraBundle(sessions, cuntyBets, radio, sort, appUpdate)
    }

    private val ephemeralFlow = combine(
        _onAirSeconds,
        _sleepRemaining,
        _nowMs,
        _isVideoPlaying,
        _particles,
    ) { onAir, sleep, now, playing, particles ->
        EphemeralBundle(onAir, sleep, now, playing, particles)
    }

    private val overlaysFlow = combine(
        _beerCheer,
        _profileIdToUser,
        _toast,
        _backendStatus,
        _showAuthPrompt,
    ) { cheer, profileMap, toast, backend, showAuth ->
        OverlayBundle(cheer, profileMap, toast, backend, showAuth)
    }

    private val statusCatalogBundleFlow = combine(
        repository.roomStatuses,
        _roomStatusesSynced,
        _activityStats,
        _myRemoteUserId,
        _aiDoom,
    ) { statuses, synced, stats, myRemoteId, aiDoom ->
        StatusCatalogBundle(statuses, synced, stats, myRemoteId, aiDoom)
    }

    private val notifBundleFlow = combine(
        combine(
            _notificationSettings,
            _notificationInbox,
            _backgroundSyncStatus,
            _activeUserIdVerified,
            _videoSync,
        ) { settings, inbox, bgStatus, verifiedId, videoSync ->
            NotifCoreBundle(settings, inbox, bgStatus, verifiedId, videoSync)
        },
        statusCatalogBundleFlow,
    ) { core, catalog ->
        NotifBundle(
            settings = core.settings,
            inbox = core.inbox,
            bgStatus = core.bgStatus,
            verifiedId = core.verifiedId,
            videoSync = core.videoSync,
            statusCatalog = catalog,
        )
    }

    val uiState: StateFlow<StudioUiState> = combine(
        persistedFlow,
        extraPersistedFlow,
        ephemeralFlow,
        overlaysFlow,
        notifBundleFlow,
    ) { persisted, extra, eph, overlays, notif ->
        StudioUiState(
            roomState = persisted.room,
            queue = persisted.queue,
            queueSort = extra.sort,
            chatMessages = persisted.chat,
            recommendations = persisted.recs,
            customStations = persisted.custom,
            activitySessions = extra.sessions,
            cuntyBets = extra.cuntyBets,
            aiDoom = notif.statusCatalog.aiDoom,
            profileIdToUser = overlays.profileIdToUser,
            radioState = extra.radio,
            onAirSeconds = eph.onAir,
            sleepTimerRemainingSec = eph.sleep,
            nowMs = eph.now,
            isVideoPlaying = eph.playing,
            videoSync = notif.videoSync,
            reactionParticles = eph.particles,
            beerCheer = overlays.cheer,
            toastMessage = overlays.toast,
            backendStatus = overlays.backendStatus,
            showAuthPrompt = overlays.showAuthPrompt,
            notificationSettings = notif.settings,
            notificationInbox = notif.inbox,
            backgroundSyncStatus = notif.bgStatus,
            activeUserIdVerified = notif.verifiedId,
            appUpdate = extra.appUpdate,
            roomStatuses = notif.statusCatalog.statuses,
            roomStatusesSynced = notif.statusCatalog.synced,
            activityStats = notif.statusCatalog.stats,
            myRemoteUserId = notif.statusCatalog.myRemoteUserId,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StudioUiState())

    init {
        val appCtx = getApplication<Application>()
        if (!SupabaseConfig.isConfigured || !SupabaseClient.isAuthorizedMe(initialRemoteMe, authorizedUser.uid)) {
            revokeSessionAndNotify()
        } else {
            NotificationCenter.ensureInitialized(appCtx)
            NotificationCenter.setApprovedUserId(appCtx, authorizedUser.uid)
            NotificationCenter.saveRemoteUserId(appCtx, initialRemoteMe.userId)
            AppUpdateCoordinator.ensureInitialized(appCtx)
            AppUpdateScheduler.schedulePeriodic(appCtx)
            BackgroundSyncController.sync(appCtx, allowStartService = true)
            viewModelScope.launch {
                AppUpdateCoordinator.checkForUpdates(appCtx, force = false, allowNotification = true)
            }
            viewModelScope.launch {
                SupabaseClient.closeStaleActivity(appCtx)
                val synced = syncSnapshotFromBackend(showToast = false)
                if (synced && !sessionRevoked) {
                    connectRealtime()
                }
            }
        }
        viewModelScope.launch {
            var tickCount = 0
            while (true) {
                delay(1000L)
                tickCount++
                val now = System.currentTimeMillis()
                _nowMs.value = now
                // Clean up old reaction particles
                _particles.update { list -> list.filter { now - it.createdAt < 2600L } }
                // Radio on-air counter & sleep timer
                if (radioPlayer.state.value.status == PlaybackStatus.PLAYING) {
                    _onAirSeconds.update { it + 1 }
                    val remaining = _sleepRemaining.value
                    if (remaining != null) {
                        if (remaining <= 1L) {
                            _sleepRemaining.value = null
                            radioPlayer.stop()
                            _toast.value = "Sleep timer finished — radio paused."
                        } else {
                            _sleepRemaining.value = remaining - 1
                        }
                    }
                }
                // Count watch time while big-screen playback is toggled on
                if (_isVideoPlaying.value && tickCount % 5 == 0 && hasAuthorizedSession()) {
                    repository.updateRoomState { it.copy(watchTimeSeconds = it.watchTimeSeconds + 5) }
                }
                // Periodic safety-net snapshot sync every 30s even while Realtime is open
                if (tickCount % 30 == 0 && hasAuthorizedSession() && activeRealtime != null) {
                    viewModelScope.launch {
                        syncSnapshotFromBackend(showToast = false)
                    }
                }
                // Presence heartbeat + watch-time touch + proactive Realtime JWT refresh every 30s
                if (tickCount % 30 == 0 && hasAuthorizedSession()) {
                    viewModelScope.launch {
                        val ctx = getApplication<Application>()
                        SupabaseClient.sendHeartbeat(ctx).onFailure { err ->
                            if (err is HttpAuthException) revokeSessionAndNotify()
                        }
                        if (_isVideoPlaying.value && !isRadioOn() && hasAuthorizedSession()) {
                            SupabaseClient.touchPlayback(ctx).onFailure { err ->
                                if (err is HttpAuthException) revokeSessionAndNotify()
                            }
                        }
                        val session = SupabaseAuthManager.currentSession(ctx)
                        if (session != null && session.isExpiringSoon(skewSec = 120L)) {
                            val fresh = SupabaseAuthManager.getFreshAccessToken(ctx, forceRefresh = true)
                            if (fresh != null) {
                                activeRealtime?.pushAccessToken(fresh)
                            }
                        }
                    }
                }
                // Periodic CuntyBets score/odds refresh (45s when live, 120s when idle)
                val cuntyInterval = if (_cuntyBets.value.liveMatchCount > 0) 45 else 120
                if (tickCount % cuntyInterval == 0 && hasAuthorizedSession()) {
                    refreshCuntyBets(force = false)
                }
                // Periodic hourly AI World Domination refresh
                if (tickCount % 3600 == 0 && hasAuthorizedSession()) {
                    refreshAiDoom(force = false)
                }
                // Periodic foreground APK update check every 5 minutes
                if (tickCount % 300 == 0 && hasAuthorizedSession()) {
                    viewModelScope.launch {
                        AppUpdateCoordinator.checkForUpdates(
                            context = getApplication(),
                            force = false,
                            allowNotification = true,
                        )
                    }
                }
            }
        }
    }

    fun onAppResumed() {
        if (!hasAuthorizedSession()) return
        AppUpdateCoordinator.onInstallPermissionCheck(getApplication())
        viewModelScope.launch {
            AppUpdateCoordinator.checkForUpdates(getApplication(), force = false, allowNotification = true)
        }
        viewModelScope.launch {
            syncSnapshotFromBackend(showToast = false)
            if (activeRealtime == null && !sessionRevoked) {
                connectRealtime()
            }
        }
    }

    fun checkForAppUpdates(manual: Boolean = true) {
        if (!hasAuthorizedSession()) return
        viewModelScope.launch {
            AppUpdateCoordinator.checkForUpdates(
                context = getApplication(),
                force = manual,
                allowNotification = true,
            )
        }
    }

    fun refreshUpdateReleaseNotesIfMissing() {
        if (!hasAuthorizedSession()) return
        viewModelScope.launch {
            AppUpdateCoordinator.refreshReleaseNotesIfMissing(getApplication())
        }
    }

    fun downloadAndInstallUpdate() {
        if (!hasAuthorizedSession()) return
        AppUpdateCoordinator.startDownloadAndInstall(getApplication())
    }

    fun installDownloadedUpdate() {
        if (!hasAuthorizedSession()) return
        AppUpdateCoordinator.installDownloadedApk(getApplication())
    }

    fun cancelUpdateDownload() {
        AppUpdateCoordinator.cancelDownload(getApplication())
    }

    fun onInstallPermissionReturned() {
        if (!hasAuthorizedSession()) return
        AppUpdateCoordinator.onInstallPermissionCheck(getApplication())
    }

    fun dismissPostUpdateNotice() {
        AppUpdateCoordinator.dismissPostUpdateNotice(getApplication())
    }

    override fun onCleared() {
        super.onCleared()
        disconnectRealtime()
        radioPlayer.release()
        soundboardPlayer.release()
    }

    fun clearToast() {
        _toast.value = null
    }

    fun updateNotificationSettings(updated: NotificationSettings) {
        NotificationCenter.updateSettings(getApplication(), updated)
        AppUpdateCoordinator.retryPendingUpdateNotification(getApplication())
    }

    fun toggleNotificationKind(kind: NotificationKind, enabled: Boolean) {
        NotificationCenter.toggleKind(getApplication(), kind, enabled)
        AppUpdateCoordinator.retryPendingUpdateNotification(getApplication())
    }

    fun muteNotificationsForMinutes(minutes: Int?) {
        val cur = _notificationSettings.value
        val until = if (minutes == null) 0L else System.currentTimeMillis() + minutes * 60_000L
        updateNotificationSettings(cur.copy(mutedUntilMs = until))
        _toast.value = if (minutes == null) "Notifications unmuted" else "Notifications snoozed for ${minutes}m"
    }

    fun markAllNotificationsRead() {
        NotificationCenter.markAllRead(getApplication())
    }

    fun clearNotificationInbox() {
        NotificationCenter.clearInbox(getApplication())
    }

    fun onNotificationPermissionUpdated() {
        BackgroundSyncController.sync(getApplication(), allowStartService = true)
        AppUpdateCoordinator.retryPendingUpdateNotification(getApplication())
    }

    fun sendTestNotification() {
        dispatchRoomAlert(
            kind = NotificationKind.STATUS_CHANGES,
            title = "Big Dick Radio Test Alert",
            body = "Notifications and background protection are active!",
            dedupKey = "test:${System.currentTimeMillis()}",
            isOwnAction = false,
            bypassCooldownForTest = true,
        )
    }

    private fun dispatchRoomAlert(
        kind: NotificationKind,
        title: String,
        body: String,
        dedupKey: String,
        isOwnAction: Boolean,
        bypassCooldownForTest: Boolean = false,
    ) {
        val posted = NotificationCenter.dispatchAlert(
            context = getApplication(),
            kind = kind,
            title = title,
            body = body,
            dedupKey = dedupKey,
            isOwnAction = isOwnAction,
            bypassCooldownForTest = bypassCooldownForTest,
        )
        if (bypassCooldownForTest && !posted) {
            _toast.value = "Logged in Inbox — allow Android notifications to see pop-ups"
        }
    }

    fun openAuthPrompt() {
        _showAuthPrompt.value = true
    }

    fun refreshNow() {
        when {
            _authUser.value == null -> _showAuthPrompt.value = true
            !SupabaseConfig.isConfigured -> {
                _backendStatus.value = BackendStatus(
                    BackendConnectionState.NOT_CONFIGURED,
                    "Supabase is not configured",
                    userEmail = _authUser.value?.email,
                    userName = _authUser.value?.displayName,
                    webUrl = SupabaseConfig.getSyncedWebUrl(getApplication()),
                )
                _toast.value = "Supabase is not configured"
            }
            else -> {
                viewModelScope.launch {
                    syncSnapshotFromBackend(showToast = true)
                    if (activeRealtime == null) connectRealtime()
                }
            }
        }
    }

    private fun requireVerifiedUser(): RoomUser? {
        if (_authUser.value == null) {
            _showAuthPrompt.value = true
            _toast.value = "Please sign in with Google first."
            return null
        }
        val verifiedId = _activeUserIdVerified.value
        val user = verifiedId?.let { id -> RoomUser.entries.find { it.id == id } }
        if (user == null) {
            _toast.value = if (SupabaseConfig.isConfigured) {
                "Syncing your profile — please wait a moment."
            } else {
                "Your profile could not be matched to a room member."
            }
            return null
        }
        return user
    }

    private fun requireOwnership(targetUser: RoomUser, actionLabel: String): Boolean {
        val me = requireVerifiedUser() ?: return false
        if (me != targetUser) {
            _toast.value = "You can only update your own $actionLabel."
            return false
        }
        return true
    }

    private fun hasAuthorizedSession(): Boolean =
        !sessionRevoked && _authUser.value != null && SupabaseConfig.isConfigured

    private fun revokeSessionAndNotify() {
        if (sessionRevoked) return
        sessionRevoked = true
        disconnectRealtime()
        cuntyBetsRefreshJob?.cancel()
        cuntyBetsRefreshJob = null
        cuntyBetsLoadedOnce = false
        settledCuntyBetIds = null
        _cuntyBets.value = CuntyBetsUiState()
        aiDoomLoadedOnce = false
        _aiDoom.value = AiDoomUiState()
        _profileIdToUser.value = emptyMap()
        radioPlayer.stop()
        lastRestSyncOk = false
        remoteUserId = null
        _activeUserIdVerified.value = null
        _authUser.value = null
        _showAuthPrompt.value = false
        SupabaseConfig.clearSyncedWebUrl(getApplication())
        NotificationCenter.resetSession(getApplication(), clearInbox = true)
        BackgroundSyncController.stopAll(getApplication())
        AppUpdateScheduler.cancel(getApplication())
        AppUpdateCoordinator.resetSession(getApplication())
        cleanupScope.launch {
            withContextNonCancellable {
                repository.clearAllLocalData()
            }
        }
        onAccessRevoked()
    }

    private suspend fun withContextNonCancellable(block: suspend () -> Unit) {
        kotlinx.coroutines.withContext(NonCancellable) { block() }
    }

    fun onGoogleAuthError(message: String) {
        _backendStatus.update {
            it.copy(
                state = BackendConnectionState.ERROR,
                message = message,
            )
        }
        _toast.value = message
    }

    fun onSignedOut() {
        revokeSessionAndNotify()
    }

    private fun connectRealtime() {
        val user = _authUser.value ?: return
        if (!SupabaseConfig.isConfigured) return
        val appCtx = getApplication<Application>()
        reconnectJob?.cancel()
        disconnectRealtime(resetBackoff = false)
        viewModelScope.launch {
            val token = SupabaseAuthManager.getFreshAccessToken(appCtx, forceRefresh = reconnectAttempt > 0)
            if (token == null) {
                _backendStatus.update {
                    it.copy(
                        state = BackendConnectionState.ERROR,
                        message = "Unable to refresh Supabase session",
                        userEmail = user.email,
                        userName = user.displayName,
                        realtimeConnected = false,
                        realtimeNote = "Session token unavailable.",
                    )
                }
                return@launch
            }
            _backendStatus.update {
                it.copy(
                    state = if (lastRestSyncOk) BackendConnectionState.CONNECTED else BackendConnectionState.CONNECTING,
                    message = if (lastRestSyncOk) "PostgREST sync · joining Realtime…" else "Connecting Supabase Realtime…",
                    userEmail = user.email,
                    userName = user.displayName,
                    realtimeConnected = false,
                    webUrl = SupabaseConfig.getSyncedWebUrl(appCtx),
                )
            }
            val session = SupabaseRealtimeClient.connect(token) { event ->
                handleRealtimeEvent(event, user)
            }
            if (session == null) {
                startRestFallbackPolling()
                _backendStatus.update {
                    it.copy(
                        state = if (lastRestSyncOk) BackendConnectionState.CONNECTED else BackendConnectionState.ERROR,
                        message = if (lastRestSyncOk) "PostgREST sync · Realtime unavailable" else "Realtime URL invalid",
                        realtimeConnected = false,
                        realtimeNote = "Could not build Supabase Realtime WebSocket URL.",
                    )
                }
            } else {
                activeRealtime = session
            }
        }
    }

    private fun startRestFallbackPolling() {
        if (restPollJob?.isActive == true || _authUser.value == null || !SupabaseConfig.isConfigured) return
        restPollJob = viewModelScope.launch {
            while (_authUser.value != null && activeRealtime == null && SupabaseConfig.isConfigured) {
                delay(5000L)
                if (_authUser.value != null && !_backendStatus.value.realtimeConnected) {
                    syncSnapshotFromBackend(showToast = false)
                }
            }
        }
    }

    private fun stopRestFallbackPolling() {
        restPollJob?.cancel()
        restPollJob = null
    }

    private fun scheduleRealtimeReconnect(slowBackoff: Boolean = false) {
        if (_authUser.value == null || !SupabaseConfig.isConfigured) return
        reconnectJob?.cancel()
        val delaySec = if (slowBackoff) 60L else minOf(30L, 1L shl reconnectAttempt.coerceAtMost(5))
        if (!slowBackoff) reconnectAttempt++
        reconnectJob = viewModelScope.launch {
            delay(delaySec * 1000L)
            if (_authUser.value != null && activeRealtime == null) {
                connectRealtime()
            }
        }
    }

    private fun disconnectRealtime(resetBackoff: Boolean = true) {
        if (resetBackoff) {
            reconnectJob?.cancel()
            reconnectJob = null
            stopRestFallbackPolling()
            invalidateSyncJob?.cancel()
            invalidateSyncJob = null
            reconnectAttempt = 0
        }
        activeRealtime?.close()
        activeRealtime = null
    }

    private fun scheduleInvalidatedSync() {
        invalidateSyncJob?.cancel()
        invalidateSyncJob = viewModelScope.launch {
            delay(150L)
            syncSnapshotFromBackend(showToast = false)
        }
    }

    private fun spawnBurstParticles(emoji: String, count: Int = 5) {
        val now = System.currentTimeMillis()
        val burst = List(count) { idx ->
            ReactionParticle(
                id = now + idx + Random.nextLong(1, 9999),
                emoji = emoji,
                xFraction = 0.14f + Random.nextFloat() * 0.72f,
                createdAt = now,
            )
        }
        _particles.update { (it + burst).takeLast(30) }
    }

    private fun handleBigDickPayload(payload: JSONObject) {
        val eventId = payload.optString("id")
        if (eventId.isNotBlank() && !markSoundboardSeen(eventId)) return
        val clip = SoundboardCatalog.findClip(
            SoundboardKind.BIG_DICK,
            payload.optString("clipId"),
        )
        lastBigDickClipId = clip.id
        soundboardPlayer.play(clip)
        val who = payload.optString("displayName").ifBlank { "Someone" }
        val note = payload.optString("note").takeIf { it != "null" }.orEmpty()
        val isOwn = payload.optString("userId") == remoteUserId
        val body = if (note.isNotBlank()) "$who: $note" else "$who · “${clip.quote}”"
        _toast.value = if (isOwn) {
            "${clip.emoji} GOING BIG DICK! · “${clip.quote}”"
        } else {
            "${clip.emoji} $who is GOING BIG DICK! · “${clip.quote}”"
        }
        dispatchRoomAlert(
            kind = NotificationKind.SOUNDBOARD_ALERTS,
            title = "Soundboard alert",
            body = body,
            dedupKey = "soundboard:${eventId.ifBlank { (System.currentTimeMillis() / 3000L).toString() }}",
            isOwnAction = isOwn,
        )
    }

    private fun handleRealtimeEvent(event: SupabaseRealtimeEvent, user: AuthenticatedUser) {
        if (!hasAuthorizedSession()) return
        val appCtx = getApplication<Application>()
        viewModelScope.launch {
            if (!hasAuthorizedSession()) return@launch
            when (event) {
                SupabaseRealtimeEvent.Joined -> {
                    reconnectAttempt = 0
                    stopRestFallbackPolling()
                    _backendStatus.update {
                        it.copy(
                            state = BackendConnectionState.CONNECTED,
                            message = "Live Supabase · ${user.displayName}",
                            userEmail = user.email,
                            userName = user.displayName,
                            realtimeConnected = true,
                            realtimeNote = null,
                        )
                    }
                    SupabaseClient.sendHeartbeat(appCtx)
                    syncSnapshotFromBackend(showToast = false)
                }
                is SupabaseRealtimeEvent.JoinError -> {
                    activeRealtime?.close()
                    activeRealtime = null
                    when {
                        event.isAuthExpired -> {
                            reconnectAttempt = maxOf(reconnectAttempt, 1)
                            startRestFallbackPolling()
                            _backendStatus.update {
                                it.copy(
                                    state = if (lastRestSyncOk) BackendConnectionState.CONNECTED else BackendConnectionState.CONNECTING,
                                    message = if (lastRestSyncOk) "PostgREST sync · refreshing session" else "Refreshing session…",
                                    realtimeConnected = false,
                                    realtimeNote = event.reason,
                                )
                            }
                            scheduleRealtimeReconnect()
                        }
                        event.isAuthInvalid -> {
                            val check = SupabaseClient.verifyAuthorizedUser(appCtx, user.uid)
                            val me = check.getOrNull()
                            val err = check.exceptionOrNull()
                            if (err is HttpAuthException || (check.isSuccess && !SupabaseClient.isAuthorizedMe(me, user.uid))) {
                                revokeSessionAndNotify()
                            } else {
                                startRestFallbackPolling()
                                _backendStatus.update {
                                    it.copy(
                                        state = if (lastRestSyncOk) BackendConnectionState.CONNECTED else BackendConnectionState.ERROR,
                                        message = if (lastRestSyncOk) "PostgREST sync · reconnecting Realtime" else "Realtime auth error",
                                        realtimeConnected = false,
                                        realtimeNote = event.reason,
                                    )
                                }
                                scheduleRealtimeReconnect()
                            }
                        }
                        else -> {
                            startRestFallbackPolling()
                            _backendStatus.update {
                                it.copy(
                                    state = if (lastRestSyncOk) BackendConnectionState.CONNECTED else BackendConnectionState.ERROR,
                                    message = if (lastRestSyncOk) "PostgREST sync · reconnecting Realtime" else "Realtime rejected (${event.reason})",
                                    realtimeConnected = false,
                                    realtimeNote = event.reason,
                                )
                            }
                            scheduleRealtimeReconnect()
                        }
                    }
                }
                is SupabaseRealtimeEvent.PostgresChange -> {
                    val record = event.record
                    when (event.table) {
                        "video_reactions" -> if (event.eventType.equals("INSERT", ignoreCase = true) && record != null) {
                            if (record.optString("user_id") != remoteUserId) {
                                val emoji = when (record.optString("emoji").lowercase()) {
                                    "laugh", "😂" -> "😂"
                                    "angry", "😡" -> "😡"
                                    "cry", "😭" -> "😭"
                                    else -> record.optString("emoji").ifBlank { "😂" }
                                }
                                spawnBurstParticles(emoji)
                            }
                        }
                        "beer_cheers" -> if (event.eventType.equals("INSERT", ignoreCase = true)) {
                            val senderUuid = record?.optString("user_id").orEmpty()
                            val senderName = syncedMaps.profileIdToUser[senderUuid]?.displayName ?: "The room"
                            val state = uiState.value.roomState
                            val total = state.rafaelDrinks + state.texasDrinks
                            _beerCheer.value = BeerCheerEvent(senderName, total, System.currentTimeMillis())
                        }
                        "party_state" -> if (record != null && record.has("web_url")) {
                            val rawWebUrl = if (record.isNull("web_url")) null else record.optString("web_url")
                            val effective = SupabaseConfig.updateSyncedWebUrl(appCtx, rawWebUrl)
                            _backendStatus.update { it.copy(webUrl = effective) }
                        }
                        "activity_sessions" -> refreshActivityStats()
                        "cuntybets_wallets", "cuntybets_bets", "cuntybets_events" -> {
                            if (event.table == "cuntybets_bets" &&
                                event.eventType.equals("INSERT", ignoreCase = true) &&
                                record != null
                            ) {
                                val betUserId = record.optString("user_id")
                                if (betUserId.isNotBlank() && betUserId != remoteUserId) {
                                    val who = uiState.value.displayNameForRemoteUser(betUserId)
                                    val amountCents = record.optInt("amount_cents", 0)
                                    val home = record.optString("home_team").ifBlank { "Home" }
                                    val away = record.optString("away_team").ifBlank { "Away" }
                                    val odds = record.optDouble("locked_odds", 1.0).takeIf { it.isFinite() } ?: 1.0
                                    val betId = record.optString("id").ifBlank { "${System.currentTimeMillis()}" }
                                    dispatchRoomAlert(
                                        kind = NotificationKind.DUEL_AND_CUNTYBETS,
                                        title = "🪙 $who placed a CuntyBets slip!",
                                        body = "${CuntyBetsEngine.formatRadioCoins(amountCents)} Radio Coins on $home vs $away @ ${CuntyBetsEngine.formatOdds(odds)}×",
                                        dedupKey = "cuntybet:$betId",
                                        isOwnAction = false,
                                    )
                                }
                            }
                            scheduleCuntyBetsRefresh()
                            return@launch
                        }
                    }
                    scheduleInvalidatedSync()
                }
                is SupabaseRealtimeEvent.Broadcast -> {
                    when (event.event) {
                        "room:invalidate" -> {
                            if (event.payload.optString("key") == "cuntybets") {
                                scheduleCuntyBetsRefresh()
                            }
                        }
                        "big_dick" -> handleBigDickPayload(event.payload)
                        "room:broadcast" -> {
                            val channel = event.payload.optString("channel")
                            val bEvent = event.payload.optString("event")
                            val payload = event.payload.optJSONObject("payload") ?: JSONObject()
                            when (channel) {
                                "christmas" -> {
                                    val enabled = when {
                                        payload.has("on") -> payload.optBoolean("on")
                                        payload.has("enabled") -> payload.optBoolean("enabled")
                                        else -> bEvent == "on"
                                    }
                                    repository.updateRoomState { it.copy(christmasMode = enabled) }
                                }
                                "ffxiv" -> {
                                    val enabled = when {
                                        payload.has("on") -> payload.optBoolean("on")
                                        payload.has("enabled") -> payload.optBoolean("enabled")
                                        else -> bEvent == "on"
                                    }
                                    repository.updateRoomState { it.copy(ffxivMode = enabled) }
                                }
                                "im_pissed" -> {
                                    val eventId = payload.optString("id")
                                    if (eventId.isBlank() || markSoundboardSeen(eventId)) {
                                        val clip = SoundboardCatalog.findClip(
                                            SoundboardKind.IM_PISSED,
                                            payload.optString("clipId"),
                                        )
                                        lastImPissedClipId = clip.id
                                        soundboardPlayer.play(clip)
                                        val who = payload.optString("displayName").ifBlank { "Room member" }
                                        val isOwn = payload.optString("userId") == remoteUserId
                                        _toast.value = if (isOwn) {
                                            "${clip.emoji} I'M PISSED! · “${clip.quote}”"
                                        } else {
                                            "${clip.emoji} $who is PISSED! · “${clip.quote}”"
                                        }
                                    }
                                }
                                "good_morning" -> {
                                    val eventId = payload.optString("id")
                                    if (eventId.isBlank() || markSoundboardSeen(eventId)) {
                                        val clip = SoundboardCatalog.findClip(
                                            SoundboardKind.GOOD_MORNING,
                                            payload.optString("clipId"),
                                        )
                                        lastGoodMorningClipId = clip.id
                                        soundboardPlayer.play(clip)
                                        val who = payload.optString("displayName").ifBlank { "Room member" }
                                        val isOwn = payload.optString("userId") == remoteUserId
                                        _toast.value = if (isOwn) {
                                            "${clip.emoji} HEY NOW! GOOD MORNING! · “${clip.quote}”"
                                        } else {
                                            "${clip.emoji} $who says GOOD MORNING! · “${clip.quote}”"
                                        }
                                        dispatchRoomAlert(
                                            kind = NotificationKind.SOUNDBOARD_ALERTS,
                                            title = "Soundboard alert",
                                            body = "$who says good morning! · ${clip.label}",
                                            dedupKey = "soundboard:${eventId.ifBlank { (System.currentTimeMillis() / 3000L).toString() }}",
                                            isOwnAction = isOwn,
                                        )
                                    }
                                }
                                "big_dick" -> handleBigDickPayload(payload)
                                "notifications" -> {
                                    val title = payload.optString("title").ifBlank { "Room update" }
                                    val body = payload.optString("body").ifBlank { bEvent }
                                    dispatchRoomAlert(
                                        kind = NotificationKind.STATUS_CHANGES,
                                        title = title,
                                        body = body,
                                        dedupKey = "broadcast:$channel:$bEvent:${System.currentTimeMillis() / 4000L}",
                                        isOwnAction = payload.optString("userId") == remoteUserId,
                                    )
                                }
                                "video_sync", "video", "player", "playback", "queue" -> {
                                    val senderId = payload.optString("userId").takeIf { it.isNotBlank() }
                                    if (senderId == null || senderId != remoteUserId) {
                                        if (bEvent in setOf("play", "switch", "next", "resync", "seek", "sync")) {
                                            userPausedPlaybackKey = null
                                            if (!isRadioOn()) {
                                                _isVideoPlaying.value = true
                                            }
                                        }
                                        scheduleInvalidatedSync()
                                    }
                                }
                                "radio", "party", "party_state" -> {
                                    scheduleInvalidatedSync()
                                }
                            }
                        }
                    }
                }
                is SupabaseRealtimeEvent.SystemStatus -> {
                    if (event.status.equals("error", ignoreCase = true) &&
                        event.message.contains("expired", ignoreCase = true)
                    ) {
                        val fresh = SupabaseAuthManager.getFreshAccessToken(appCtx, forceRefresh = true)
                        if (fresh != null) {
                            activeRealtime?.pushAccessToken(fresh)
                        } else {
                            reconnectAttempt = maxOf(reconnectAttempt, 1)
                            activeRealtime?.close()
                            activeRealtime = null
                            startRestFallbackPolling()
                            scheduleRealtimeReconnect()
                        }
                    }
                }
                is SupabaseRealtimeEvent.ChannelClosed -> {
                    activeRealtime = null
                    if (_authUser.value != null) {
                        startRestFallbackPolling()
                        _backendStatus.update {
                            it.copy(
                                state = if (lastRestSyncOk) BackendConnectionState.CONNECTED else BackendConnectionState.CONNECTING,
                                message = if (lastRestSyncOk) "PostgREST sync · reconnecting Realtime" else "Realtime closed — reconnecting…",
                                realtimeConnected = false,
                            )
                        }
                        scheduleRealtimeReconnect()
                    }
                }
                is SupabaseRealtimeEvent.Failure -> {
                    activeRealtime = null
                    if (event.httpCode == 401) {
                        reconnectAttempt = maxOf(reconnectAttempt, 1)
                    }
                    startRestFallbackPolling()
                    _backendStatus.update {
                        it.copy(
                            state = if (lastRestSyncOk) BackendConnectionState.CONNECTED else BackendConnectionState.ERROR,
                            message = if (lastRestSyncOk) "PostgREST sync · reconnecting Realtime" else "Reconnecting (${event.reason})",
                            realtimeConnected = false,
                            realtimeNote = event.reason,
                        )
                    }
                    scheduleRealtimeReconnect()
                }
            }
        }
    }

    private fun reconcileRemoteVideoSync(sync: RemotePlaybackSync?) {
        if (sync == null || (sync.remoteQueueId == null && sync.url == null)) {
            _videoSync.update { cur ->
                if (!cur.isRemotelyActive) cur else cur.copy(isRemotelyActive = false)
            }
            return
        }
        val prevSync = _videoSync.value
        val sameRemoteVideo = sync.remoteQueueId != null &&
            sync.remoteQueueId == prevSync.remoteQueueId &&
            (sync.url == null || sync.url == prevSync.url || prevSync.playbackKey.contains("|${sync.url}|"))
        val closeStartTimestamp = prevSync.startedAtMs != null &&
            sync.startedAtMs != null &&
            kotlin.math.abs(sync.startedAtMs - prevSync.startedAtMs) < 10_000L

        val key = if (sameRemoteVideo && closeStartTimestamp && prevSync.playbackKey.isNotBlank()) {
            prevSync.playbackKey
        } else {
            buildString {
                append(sync.remoteQueueId.orEmpty())
                append('|')
                append(sync.url.orEmpty())
                append('|')
                append(sync.startedAtMs ?: 0L)
            }
        }
        val prevKey = lastRemotePlaybackKey
        val switchedOrRestarted = key != prevKey
        lastRemotePlaybackKey = key

        val positionUpdated = sync.explicitPositionSec != null &&
            sync.explicitPositionSec != prevSync.explicitPositionSec
        val nextRevision = if (switchedOrRestarted || positionUpdated) {
            prevSync.syncRevision + 1L
        } else {
            prevSync.syncRevision
        }

        _videoSync.value = VideoPlaybackSync(
            playbackKey = key,
            remoteQueueId = sync.remoteQueueId,
            url = sync.url ?: prevSync.url,
            startedAtMs = sync.startedAtMs ?: prevSync.startedAtMs,
            explicitPositionSec = sync.explicitPositionSec,
            isRemotelyActive = true,
            syncRevision = nextRevision,
        )

        if (switchedOrRestarted) {
            userPausedPlaybackKey = null
            lastAutoAdvancedRemoteId = null
            _isVideoPlaying.value = !sync.isPaused && !isRadioOn()
        } else if (userPausedPlaybackKey != key && !sync.isPaused && !isRadioOn()) {
            _isVideoPlaying.value = true
        }
    }

    private fun isRadioOn(): Boolean {
        val status = radioPlayer.state.value.status
        return status == PlaybackStatus.PLAYING || status == PlaybackStatus.BUFFERING
    }

    private fun resolveRemoteStation(
        remoteStationId: String,
        customStations: List<JSONObject>,
    ): RadioStation? {
        StudioCatalog.BUILTIN_STATIONS.find { it.id == remoteStationId }?.let { return it }

        syncedMaps.stationLocalToRemote.entries
            .find { it.value == remoteStationId }
            ?.key
            ?.let { localId ->
                uiState.value.allStations.find { it.id == "custom-$localId" }?.let { return it }
            }

        uiState.value.allStations
            .find { it.id == remoteStationId || it.id == "custom-$remoteStationId" }
            ?.let { return it }

        customStations.find { obj ->
            val id = obj.optString("id")
            id == remoteStationId || "custom-$id" == remoteStationId
        }?.let { obj ->
            val streamUrl = obj.optString("stream_url").ifBlank { obj.optString("streamUrl") }
            if (streamUrl.isNotBlank()) {
                val categoryId = obj.optString("category").ifBlank { obj.optString("categoryId") }
                val remoteId = obj.optString("id")
                val localId = syncedMaps.stationLocalToRemote.entries.find { it.value == remoteId }?.key
                return RadioStation(
                    id = if (localId != null) "custom-$localId" else "custom-$remoteId",
                    name = obj.optString("name").ifBlank { "Custom Station" },
                    category = RadioCategory.entries.find { it.id == categoryId } ?: RadioCategory.MUSIC,
                    genre = RadioGenre.POP,
                    streamUrl = streamUrl,
                    source = "Custom stream",
                    country = "Custom",
                    flag = "📡",
                    tagline = streamUrl,
                    isCustom = true,
                )
            }
        }
        return null
    }

    private fun reconcileRemoteRadioSync(
        remoteStationIdRaw: String?,
        customStations: List<JSONObject>,
    ) {
        val remoteId = remoteStationIdRaw?.trim()?.takeIf { it.isNotBlank() && it != "null" }
        if (remoteId == null) {
            val wasRemotePlaying = lastRemoteRadioStationId != null
            lastRemoteRadioStationId = null
            userStoppedRadioStationId = null
            if (wasRemotePlaying && isRadioOn()) {
                _onAirSeconds.value = 0L
                radioPlayer.stop()
            }
            return
        }

        val switched = remoteId != lastRemoteRadioStationId
        lastRemoteRadioStationId = remoteId
        if (switched) {
            userStoppedRadioStationId = null
        } else if (userStoppedRadioStationId == remoteId) {
            return
        }

        val station = resolveRemoteStation(remoteId, customStations) ?: return
        val currentRadio = radioPlayer.state.value
        val alreadyPlayingSame = isRadioOn() &&
            (currentRadio.station?.id == station.id || currentRadio.station?.streamUrl == station.streamUrl)

        if (!alreadyPlayingSame) {
            _isVideoPlaying.value = false
            _onAirSeconds.value = 0L
            radioPlayer.play(station)
        } else if (_isVideoPlaying.value) {
            _isVideoPlaying.value = false
        }
    }

    private suspend fun applyRemoteSnapshotAndAlerts(
        snapshot: com.example.data.RemoteRoomSnapshot,
        user: AuthenticatedUser,
    ): Boolean {
        if (!hasAuthorizedSession()) return false
        if (!SupabaseClient.isAuthorizedMe(snapshot.me, user.uid)) {
            revokeSessionAndNotify()
            return false
        }
        val appCtx = getApplication<Application>()
        val effectiveUserId = snapshot.me!!.userId
        remoteUserId = effectiveUserId
        _myRemoteUserId.value = effectiveUserId
        _roomStatusesSynced.value = snapshot.roomStatusesSynced
        NotificationCenter.saveRemoteUserId(appCtx, effectiveUserId)
        syncedMaps = repository.applyRemoteSnapshot(snapshot, effectiveUserId)
        _profileIdToUser.value = syncedMaps.profileIdToUser
        _activeUserIdVerified.value = syncedMaps.myRoomUser?.id
        reconcileRemoteVideoSync(syncedMaps.playbackSync)
        reconcileRemoteRadioSync(syncedMaps.sharedRadioStationId, snapshot.customStations)
        NotificationCenter.processSnapshotForAlerts(appCtx, snapshot, user.uid)
        if (!statsLoadedOnce) {
            statsLoadedOnce = true
            refreshActivityStats()
        }
        if (!cuntyBetsLoadedOnce) {
            refreshCuntyBets(force = false)
        }
        lastRestSyncOk = true
        _backendStatus.update {
            val modeText = when {
                it.realtimeConnected -> "Live Supabase · ${user.displayName}"
                else -> "Synced · ${user.displayName}"
            }
            it.copy(
                state = BackendConnectionState.CONNECTED,
                message = modeText,
                userEmail = user.email,
                userName = user.displayName,
                lastSyncedAtMs = System.currentTimeMillis(),
                webUrl = SupabaseConfig.getSyncedWebUrl(appCtx),
            )
        }
        return true
    }

    private suspend fun syncSnapshotFromBackend(showToast: Boolean): Boolean {
        val user = _authUser.value ?: return false
        if (!hasAuthorizedSession()) return false
        return SupabaseClient.pullRoomSnapshot(getApplication()).fold(
            onSuccess = { snapshot ->
                val ok = applyRemoteSnapshotAndAlerts(snapshot, user)
                if (ok && showToast) _toast.value = "Synced with Supabase!"
                ok
            },
            onFailure = { err ->
                if (err is HttpAuthException) {
                    revokeSessionAndNotify()
                    return@fold false
                }
                lastRestSyncOk = false
                _backendStatus.update {
                    it.copy(
                        state = BackendConnectionState.ERROR,
                        message = err.message ?: "Sync failed",
                        userEmail = user.email,
                        userName = user.displayName,
                    )
                }
                if (showToast) _toast.value = "Sync failed: ${err.message ?: "check connection"}"
                false
            },
        )
    }

    private fun pushIfSignedIn(action: suspend () -> Result<Unit>) {
        if (!hasAuthorizedSession()) return
        viewModelScope.launch {
            action().onSuccess {
                if (activeRealtime == null && hasAuthorizedSession()) {
                    syncSnapshotFromBackend(showToast = false)
                }
            }.onFailure { err ->
                if (err is HttpAuthException) {
                    revokeSessionAndNotify()
                } else {
                    _toast.value = "Sync error: ${err.message ?: "failed"}"
                }
            }
        }
    }

    fun togglePartyMode() {
        if (!hasAuthorizedSession()) return
        viewModelScope.launch {
            val nextOn = !uiState.value.roomState.partyMode
            repository.updateRoomState { it.copy(partyMode = nextOn) }
            pushIfSignedIn { SupabaseClient.setPartyMode(getApplication(), nextOn) }
        }
    }

    fun toggleChristmasMode() {
        if (!hasAuthorizedSession()) return
        viewModelScope.launch {
            val nextOn = !uiState.value.roomState.christmasMode
            repository.updateRoomState { it.copy(christmasMode = nextOn) }
            activeRealtime?.sendRoomBroadcast(
                channel = "christmas",
                event = "christmas_toggle",
                payload = JSONObject()
                    .put("on", nextOn)
                    .put("enabled", nextOn)
                    .put("by", uiState.value.displayNameOf(uiState.value.activeUser)),
            )
        }
    }

    fun toggleFfxivMode() {
        if (!hasAuthorizedSession()) return
        viewModelScope.launch {
            val nextOn = !uiState.value.roomState.ffxivMode
            repository.updateRoomState { it.copy(ffxivMode = nextOn) }
            activeRealtime?.sendRoomBroadcast(
                channel = "ffxiv",
                event = "ffxiv_toggle",
                payload = JSONObject()
                    .put("on", nextOn)
                    .put("enabled", nextOn)
                    .put("by", uiState.value.displayNameOf(uiState.value.activeUser)),
            )
        }
    }

    private fun markSoundboardSeen(id: String): Boolean {
        synchronized(seenSoundboardIds) {
            if (!seenSoundboardIds.add(id)) return false
            if (seenSoundboardIds.size > 100) {
                val first = seenSoundboardIds.iterator().next()
                seenSoundboardIds.remove(first)
            }
            return true
        }
    }

    fun triggerBigDick(clipId: String? = null) {
        triggerBigDickWithContext(context = "radio", note = null, clipId = clipId)
    }

    fun triggerBigDickWithContext(
        context: String,
        note: String? = null,
        clipId: String? = null,
    ) {
        if (!hasAuthorizedSession()) return
        val clip = if (!clipId.isNullOrBlank()) {
            SoundboardCatalog.findClip(SoundboardKind.BIG_DICK, clipId)
        } else {
            SoundboardCatalog.pickNextClip(SoundboardKind.BIG_DICK, lastBigDickClipId)
        }
        lastBigDickClipId = clip.id
        val eventId = "${System.currentTimeMillis()}-${(100000..999999).random()}"
        markSoundboardSeen(eventId)
        soundboardPlayer.play(clip)
        _toast.value = if (!note.isNullOrBlank()) {
            "${clip.emoji} $note"
        } else {
            "${clip.emoji} GOING BIG DICK! · “${clip.quote}”"
        }

        val me = uiState.value.activeUser
        val payload = JSONObject()
            .put("id", eventId)
            .put("clipId", clip.id)
            .put("userId", remoteUserId ?: me.id)
            .put("displayName", uiState.value.displayNameOf(me))
            .put("context", context)
            .put("note", note ?: JSONObject.NULL)
            .put("at", System.currentTimeMillis())
        activeRealtime?.sendBigDick(payload)
    }

    fun triggerImPissed(clipId: String? = null) {
        if (!hasAuthorizedSession()) return
        val clip = if (!clipId.isNullOrBlank()) {
            SoundboardCatalog.findClip(SoundboardKind.IM_PISSED, clipId)
        } else {
            SoundboardCatalog.pickNextClip(SoundboardKind.IM_PISSED, lastImPissedClipId)
        }
        lastImPissedClipId = clip.id
        val eventId = "${System.currentTimeMillis()}-${(100000..999999).random()}"
        markSoundboardSeen(eventId)
        soundboardPlayer.play(clip)
        _toast.value = "${clip.emoji} I'M PISSED! · “${clip.quote}”"

        val me = uiState.value.activeUser
        val payload = JSONObject()
            .put("id", eventId)
            .put("clipId", clip.id)
            .put("userId", remoteUserId ?: me.id)
            .put("displayName", uiState.value.displayNameOf(me))
            .put("context", "radio")
            .put("at", System.currentTimeMillis())
        activeRealtime?.sendRoomBroadcast(
            channel = "im_pissed",
            event = "im_pissed",
            payload = payload,
        )
    }

    fun triggerGoodMorning(clipId: String? = null) {
        if (!hasAuthorizedSession()) return
        val clip = if (!clipId.isNullOrBlank()) {
            SoundboardCatalog.findClip(SoundboardKind.GOOD_MORNING, clipId)
        } else {
            SoundboardCatalog.pickNextClip(SoundboardKind.GOOD_MORNING, lastGoodMorningClipId)
        }
        lastGoodMorningClipId = clip.id
        val eventId = "${System.currentTimeMillis()}-${(100000..999999).random()}"
        markSoundboardSeen(eventId)
        soundboardPlayer.play(clip)
        _toast.value = "${clip.emoji} HEY NOW! GOOD MORNING! · “${clip.quote}”"

        val me = uiState.value.activeUser
        val payload = JSONObject()
            .put("id", eventId)
            .put("clipId", clip.id)
            .put("userId", remoteUserId ?: me.id)
            .put("displayName", uiState.value.displayNameOf(me))
            .put("context", "radio")
            .put("at", System.currentTimeMillis())
        activeRealtime?.sendRoomBroadcast(
            channel = "good_morning",
            event = "good_morning",
            payload = payload,
        )
    }

    fun setQueueSort(mode: QueueSortMode) {
        _queueSort.value = mode
    }

    fun pauseVideoLocally() {
        if (!_isVideoPlaying.value) return
        _isVideoPlaying.value = false
        userPausedPlaybackKey = _videoSync.value.playbackKey.ifBlank { "local_pause" }
    }

    fun toggleVideoPlayback() {
        if (!hasAuthorizedSession()) return
        val nextPlaying = !_isVideoPlaying.value
        _isVideoPlaying.value = nextPlaying
        if (!nextPlaying) {
            userPausedPlaybackKey = _videoSync.value.playbackKey.ifBlank { "local_pause" }
            viewModelScope.launch {
                SupabaseClient.touchPlayback(getApplication()).onFailure { err ->
                    if (err is HttpAuthException) revokeSessionAndNotify()
                }
            }
        } else {
            userPausedPlaybackKey = null
            val current = uiState.value.currentQueueItem
            val currentRemoteId = current?.let { syncedMaps.queueLocalToRemote[it.id] }
            if (current != null && currentRemoteId != null && syncedMaps.playbackSync?.remoteQueueId != currentRemoteId) {
                playQueueItem(current)
            } else {
                _videoSync.update { it.copy(syncRevision = it.syncRevision + 1L) }
                viewModelScope.launch {
                    SupabaseClient.resumePlayback(getApplication()).onFailure { err ->
                        if (err is HttpAuthException) revokeSessionAndNotify()
                    }
                }
            }
        }
    }

    fun resyncVideoPlayback() {
        if (!hasAuthorizedSession()) return
        userPausedPlaybackKey = null
        _isVideoPlaying.value = true
        _videoSync.update { it.copy(syncRevision = it.syncRevision + 1L) }
        viewModelScope.launch {
            syncSnapshotFromBackend(showToast = false)
        }
    }

    fun onStageVideoEnded() {
        if (!hasAuthorizedSession()) return
        val state = uiState.value
        val current = state.currentQueueItem ?: return
        val currentRemoteId = syncedMaps.queueLocalToRemote[current.id]
        if (state.sortedQueue.size <= 1) return
        if (currentRemoteId != null && currentRemoteId == lastAutoAdvancedRemoteId) return
        lastAutoAdvancedRemoteId = currentRemoteId
        playNextInQueue()
    }

    fun playQueueItem(item: QueueItemEntity) {
        if (!hasAuthorizedSession()) return
        userPausedPlaybackKey = null
        lastAutoAdvancedRemoteId = null
        val remoteId = syncedMaps.queueLocalToRemote[item.id]
        val now = System.currentTimeMillis()
        val optimisticKey = "${remoteId.orEmpty()}|${item.url}|$now"
        lastRemotePlaybackKey = optimisticKey
        _videoSync.update { cur ->
            VideoPlaybackSync(
                playbackKey = optimisticKey,
                remoteQueueId = remoteId,
                url = item.url,
                startedAtMs = now,
                explicitPositionSec = 0L,
                isRemotelyActive = true,
                syncRevision = cur.syncRevision + 1L,
            )
        }
        viewModelScope.launch {
            repository.markQueuePlaying(item)
            _isVideoPlaying.value = true
            remoteId?.let { rid ->
                pushIfSignedIn { SupabaseClient.playQueueItem(getApplication(), rid) }
                activeRealtime?.sendRoomBroadcast(
                    channel = "video_sync",
                    event = "play",
                    payload = JSONObject()
                        .put("queueItemId", rid)
                        .put("url", item.url)
                        .put("userId", remoteUserId.orEmpty()),
                )
            }
        }
    }

    fun playNextInQueue() {
        if (!hasAuthorizedSession()) return
        val state = uiState.value
        val sorted = state.sortedQueue
        if (sorted.isEmpty()) return
        val current = state.currentQueueItem
        val currentRemoteId = current?.let { syncedMaps.queueLocalToRemote[it.id] }
        val currentIdx = sorted.indexOfFirst { it.id == current?.id }
        val next = sorted[(currentIdx + 1) % sorted.size]
        val nextRemoteId = syncedMaps.queueLocalToRemote[next.id]
        userPausedPlaybackKey = null
        val now = System.currentTimeMillis()
        val optimisticKey = "${nextRemoteId.orEmpty()}|${next.url}|$now"
        lastRemotePlaybackKey = optimisticKey
        _videoSync.update { cur ->
            VideoPlaybackSync(
                playbackKey = optimisticKey,
                remoteQueueId = nextRemoteId,
                url = next.url,
                startedAtMs = now,
                explicitPositionSec = 0L,
                isRemotelyActive = true,
                syncRevision = cur.syncRevision + 1L,
            )
        }
        viewModelScope.launch {
            repository.markQueuePlaying(next)
            _isVideoPlaying.value = true
            if (currentRemoteId != null) {
                pushIfSignedIn { SupabaseClient.playNextQueueItem(getApplication(), currentRemoteId) }
            } else {
                nextRemoteId?.let { remoteId ->
                    pushIfSignedIn { SupabaseClient.playQueueItem(getApplication(), remoteId) }
                }
            }
            activeRealtime?.sendRoomBroadcast(
                channel = "video_sync",
                event = "next",
                payload = JSONObject()
                    .put("queueItemId", nextRemoteId.orEmpty())
                    .put("url", next.url)
                    .put("userId", remoteUserId.orEmpty()),
            )
        }
    }

    fun addQueueItem(title: String, url: String) {
        val me = requireVerifiedUser() ?: return
        if (title.isBlank() && url.isBlank()) return
        val cleanTitle = title.ifBlank { url }
        val cleanUrl = url.ifBlank { "https://www.youtube.com/results?search_query=${title.replace(" ", "+")}" }
        viewModelScope.launch {
            repository.addQueueItem(cleanTitle, cleanUrl, me.id)
            _toast.value = "Added to queue"
            pushIfSignedIn { SupabaseClient.addQueueItem(getApplication(), cleanTitle, cleanUrl) }
        }
    }

    private fun stopFmRadioForVideoIfNeeded(): Boolean {
        val wasActive = isRadioOn() || radioPlayer.state.value.station != null || lastRemoteRadioStationId != null
        if (!wasActive) return false
        lastRemoteRadioStationId = null
        userStoppedRadioStationId = null
        _onAirSeconds.value = 0L
        radioPlayer.stop()
        pushIfSignedIn { SupabaseClient.setSharedRadioStation(getApplication(), null) }
        return true
    }

    fun updateOmnibarQuery(raw: String, immediate: Boolean = false) {
        omnibarSearchJob?.cancel()
        val trimmed = raw.trim()
        if (!hasAuthorizedSession() || trimmed.length < 2 || OmnibarSearchEngine.detectMediaLink(trimmed) != null) {
            _omnibarState.update {
                it.copy(
                    query = raw,
                    isLoading = false,
                    suggestions = emptyList(),
                    videos = emptyList(),
                    error = null,
                )
            }
            return
        }
        _omnibarState.update { it.copy(query = raw, error = null) }
        omnibarSearchJob = viewModelScope.launch {
            if (!immediate) {
                delay(260L)
            }
            if (_omnibarState.value.query.trim() != trimmed) return@launch
            _omnibarState.update { it.copy(isLoading = true, error = null) }
            SupabaseClient.searchYouTube(getApplication(), trimmed, limit = 6, suggestLimit = 5)
                .onSuccess { result ->
                    if (_omnibarState.value.query.trim() != trimmed) return@onSuccess
                    _omnibarState.update {
                        it.copy(
                            isLoading = false,
                            suggestions = result.suggestions,
                            videos = result.videos,
                            error = null,
                        )
                    }
                }
                .onFailure { err ->
                    if (err is HttpAuthException) {
                        revokeSessionAndNotify()
                        return@onFailure
                    }
                    if (_omnibarState.value.query.trim() != trimmed) return@onFailure
                    _omnibarState.update {
                        it.copy(
                            isLoading = false,
                            error = "Couldn't reach YouTube search right now.",
                        )
                    }
                }
        }
    }

    fun clearOmnibar() {
        omnibarSearchJob?.cancel()
        omnibarSearchJob = null
        _omnibarState.value = OmnibarSearchState()
    }

    fun playOrQueueFromOmnibar(
        title: String,
        url: String,
        thumbnailUrl: String? = null,
        videoId: String? = null,
        playNow: Boolean,
    ) {
        val me = requireVerifiedUser() ?: return
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) return
        viewModelScope.launch {
            var resolvedTitle = title.trim()
            if (resolvedTitle.isBlank()) {
                val meta = SupabaseClient.fetchLinkMeta(getApplication(), cleanUrl).getOrNull()
                resolvedTitle = meta?.optString("title")?.takeIf { it.isNotBlank() && it != "null" }
                    ?: OmnibarSearchEngine.detectMediaLink(cleanUrl)?.fallbackTitle
                    ?: cleanUrl
            }
            if (playNow) {
                val stoppedRadio = stopFmRadioForVideoIfNeeded()
                userPausedPlaybackKey = null
                lastAutoAdvancedRemoteId = null
                val item = repository.addQueueItemAndPlay(resolvedTitle, cleanUrl, me.id)
                val now = System.currentTimeMillis()
                val optimisticKey = "|${item.url}|$now"
                lastRemotePlaybackKey = optimisticKey
                _videoSync.update { cur ->
                    VideoPlaybackSync(
                        playbackKey = optimisticKey,
                        remoteQueueId = null,
                        url = item.url,
                        startedAtMs = now,
                        explicitPositionSec = 0L,
                        isRemotelyActive = true,
                        syncRevision = cur.syncRevision + 1L,
                    )
                }
                _isVideoPlaying.value = true
                _toast.value = if (stoppedRadio) {
                    "Now playing on both screens — FM radio stopped"
                } else {
                    "Now playing on both screens"
                }
                SupabaseClient.addQueueItem(
                    context = getApplication(),
                    title = resolvedTitle,
                    url = cleanUrl,
                    playNow = true,
                    thumbnail = thumbnailUrl,
                ).onSuccess {
                    syncSnapshotFromBackend(showToast = false)
                }.onFailure { err ->
                    if (err is HttpAuthException) {
                        revokeSessionAndNotify()
                    } else {
                        _toast.value = "Sync error: ${err.message ?: "failed"}"
                    }
                }
            } else {
                repository.addQueueItem(resolvedTitle, cleanUrl, me.id)
                if (!videoId.isNullOrBlank()) {
                    _omnibarState.update { it.copy(queuedVideoIds = it.queuedVideoIds + videoId) }
                }
                _toast.value = "Added to shared queue"
                pushIfSignedIn {
                    SupabaseClient.addQueueItem(
                        context = getApplication(),
                        title = resolvedTitle,
                        url = cleanUrl,
                        playNow = false,
                        thumbnail = thumbnailUrl,
                    )
                }
            }
        }
    }

    fun voteQueueItem(item: QueueItemEntity, pressed: Int) {
        requireVerifiedUser() ?: return
        val newVote = if (item.myVote == pressed) 0 else pressed
        viewModelScope.launch {
            repository.voteQueueItem(item, pressed)
            syncedMaps.queueLocalToRemote[item.id]?.let { remoteId ->
                pushIfSignedIn { SupabaseClient.voteQueueItem(getApplication(), remoteId, newVote) }
            }
        }
    }

    fun deleteQueueItem(item: QueueItemEntity) {
        val me = requireVerifiedUser() ?: return
        if (item.addedBy != me.id) {
            _toast.value = "You can only remove videos you added."
            return
        }
        viewModelScope.launch {
            repository.deleteQueueItem(item.id)
            val uid = remoteUserId
            syncedMaps.queueLocalToRemote[item.id]?.let { remoteId ->
                if (!uid.isNullOrBlank()) {
                    pushIfSignedIn { SupabaseClient.removeQueueItem(getApplication(), remoteId, uid) }
                }
            }
        }
    }

    fun reactToCurrent(kind: String, emoji: String) {
        requireVerifiedUser() ?: return
        val item = uiState.value.currentQueueItem
        spawnBurstParticles(emoji)
        if (item != null) {
            viewModelScope.launch {
                repository.reactToQueueItem(item, kind)
                syncedMaps.queueLocalToRemote[item.id]?.let { remoteId ->
                    pushIfSignedIn { SupabaseClient.sendReaction(getApplication(), remoteId, kind) }
                }
            }
        }
    }

    // Radio controls
    fun playStation(station: RadioStation) {
        if (!hasAuthorizedSession()) return
        val remoteStationId = if (station.isCustom) {
            val localId = station.id.removePrefix("custom-").toLongOrNull()
            localId?.let { syncedMaps.stationLocalToRemote[it] } ?: station.id
        } else {
            station.id
        }
        lastRemoteRadioStationId = remoteStationId
        userStoppedRadioStationId = null
        _isVideoPlaying.value = false
        _onAirSeconds.value = 0L
        radioPlayer.play(station)
        viewModelScope.launch {
            repository.updateRoomState { state ->
                val updatedRecent = (listOf(station.id) + state.recentStationIdsCsv.split(",").filter { it.isNotBlank() && it != station.id }).take(12)
                state.copy(recentStationIdsCsv = updatedRecent.joinToString(","))
            }
            pushIfSignedIn { SupabaseClient.setSharedRadioStation(getApplication(), remoteStationId) }
        }
    }

    fun toggleRadioPlayPause() {
        if (!hasAuthorizedSession()) return
        val current = radioPlayer.state.value
        val wasOn = isRadioOn()
        if (wasOn) {
            userStoppedRadioStationId = lastRemoteRadioStationId
        } else if (current.station != null) {
            userStoppedRadioStationId = null
            _isVideoPlaying.value = false
        }
        radioPlayer.togglePlayPause()
    }
    fun stopRadio() {
        userStoppedRadioStationId = lastRemoteRadioStationId
        _onAirSeconds.value = 0L
        radioPlayer.stop()
    }
    fun toggleRadioMute() {
        if (!hasAuthorizedSession()) return
        radioPlayer.toggleMute()
    }
    fun setRadioVolume(volume: Float) {
        if (!hasAuthorizedSession()) return
        radioPlayer.setVolume(volume)
    }

    fun skipStation(direction: Int) {
        if (!hasAuthorizedSession()) return
        val stations = uiState.value.allStations
        if (stations.isEmpty()) return
        val currentId = uiState.value.radioState.station?.id
        val idx = stations.indexOfFirst { it.id == currentId }
        val target = if (idx < 0) stations.first() else stations[(idx + direction + stations.size) % stations.size]
        playStation(target)
    }

    fun shuffleStation(mood: RadioMood? = null) {
        if (!hasAuthorizedSession()) return
        val pool = uiState.value.allStations.filter { mood == null || it.moods.contains(mood) }
        if (pool.isEmpty()) return
        val currentId = uiState.value.radioState.station?.id
        val filtered = pool.filter { it.id != currentId }.ifEmpty { pool }
        playStation(filtered.random())
    }

    fun toggleFavoriteStation(stationId: String) {
        if (!hasAuthorizedSession()) return
        viewModelScope.launch {
            repository.updateRoomState { state ->
                val set = state.favoriteStationIdsCsv.split(",").filter { it.isNotBlank() }.toMutableSet()
                if (!set.add(stationId)) set.remove(stationId)
                state.copy(favoriteStationIdsCsv = set.joinToString(","))
            }
        }
    }

    fun setSleepTimerMinutes(minutes: Int?) {
        if (!hasAuthorizedSession()) return
        _sleepRemaining.value = minutes?.let { it * 60L }
        _toast.value = if (minutes == null) "Sleep timer cleared" else "Sleep timer set for ${minutes}m"
    }

    fun addCustomStation(name: String, url: String, category: RadioCategory) {
        val me = requireVerifiedUser() ?: return
        if (name.isBlank() || (!url.startsWith("https://") && !url.startsWith("http://"))) {
            _toast.value = "Enter a valid name and stream URL"
            return
        }
        viewModelScope.launch {
            repository.addCustomStation(name, url, category.id, me.id)
            _toast.value = "Added custom station: $name"
            pushIfSignedIn { SupabaseClient.addCustomStation(getApplication(), name, url, category.id) }
        }
    }

    fun deleteCustomStation(station: RadioStation) {
        val me = requireVerifiedUser() ?: return
        val dbId = station.id.removePrefix("custom-").toLongOrNull() ?: return
        val entity = uiState.value.customStations.find { it.id == dbId } ?: return
        if (entity.addedBy != me.id) {
            _toast.value = "You can only delete custom stations you added."
            return
        }
        viewModelScope.launch {
            repository.deleteCustomStation(dbId)
            val uid = remoteUserId
            syncedMaps.stationLocalToRemote[dbId]?.let { remoteId ->
                if (!uid.isNullOrBlank()) {
                    pushIfSignedIn { SupabaseClient.removeCustomStation(getApplication(), remoteId, uid) }
                }
            }
        }
    }

    // Chat & Recommendations
    fun sendChatMessage(body: String) {
        val me = requireVerifiedUser() ?: return
        if (body.isBlank()) return
        viewModelScope.launch {
            repository.sendChat(me.id, body)
            pushIfSignedIn { SupabaseClient.sendChatMessage(getApplication(), body) }
        }
    }

    fun addRecommendation(text: String) {
        val me = requireVerifiedUser() ?: return
        if (text.isBlank()) return
        viewModelScope.launch {
            repository.addRecommendation(text, me.id)
            pushIfSignedIn { SupabaseClient.addRecommendation(getApplication(), text) }
        }
    }

    fun toggleRecommendation(item: RecommendationEntity) {
        val me = requireVerifiedUser() ?: return
        if (item.addedBy != me.id) {
            _toast.value = "You can only update your own recommendations."
            return
        }
        val nextDone = !item.isDone
        viewModelScope.launch {
            repository.toggleRecommendation(item)
            val uid = remoteUserId
            syncedMaps.recLocalToRemote[item.id]?.let { remoteId ->
                if (!uid.isNullOrBlank()) {
                    pushIfSignedIn { SupabaseClient.toggleRecommendation(getApplication(), remoteId, nextDone, uid) }
                }
            }
        }
    }

    fun deleteRecommendation(item: RecommendationEntity) {
        val me = requireVerifiedUser() ?: return
        if (item.addedBy != me.id) {
            _toast.value = "You can only delete your own recommendations."
            return
        }
        viewModelScope.launch {
            repository.deleteRecommendation(item.id)
            val uid = remoteUserId
            syncedMaps.recLocalToRemote[item.id]?.let { remoteId ->
                if (!uid.isNullOrBlank()) {
                    pushIfSignedIn { SupabaseClient.removeRecommendation(getApplication(), remoteId, uid) }
                }
            }
        }
    }

    // Lounge & Presence: Status, Drinks, Water, Meals, Sleep
    fun refreshActivityStats() {
        if (!hasAuthorizedSession()) return
        viewModelScope.launch {
            SupabaseClient.fetchActivityStats(getApplication()).onSuccess { rows ->
                _activityStats.value = rows
            }
        }
    }

    fun startActivity(activityId: String) {
        val me = requireVerifiedUser() ?: return
        val clean = activityId.trim().take(StudioCatalog.CUSTOM_ACTIVITY_MAX)
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repository.startActivity(me.id, clean)
            if (clean == "big_dick") {
                triggerBigDick(null)
            }
            if (hasAuthorizedSession()) {
                SupabaseClient.startActivity(getApplication(), clean)
                    .onSuccess {
                        refreshActivityStats()
                        if (activeRealtime == null && hasAuthorizedSession()) {
                            syncSnapshotFromBackend(showToast = false)
                        }
                    }
                    .onFailure { err ->
                        if (err is HttpAuthException) revokeSessionAndNotify()
                        else _toast.value = "Sync error: ${err.message ?: "failed"}"
                    }
            }
        }
    }

    fun stopActivity() {
        val me = requireVerifiedUser() ?: return
        viewModelScope.launch {
            repository.stopActivity(me.id)
            _toast.value = "Status cleared"
            if (hasAuthorizedSession()) {
                SupabaseClient.stopActivity(getApplication())
                    .onSuccess {
                        refreshActivityStats()
                        if (activeRealtime == null && hasAuthorizedSession()) {
                            syncSnapshotFromBackend(showToast = false)
                        }
                    }
                    .onFailure { err ->
                        if (err is HttpAuthException) revokeSessionAndNotify()
                        else _toast.value = "Sync error: ${err.message ?: "failed"}"
                    }
            }
        }
    }

    fun addRoomStatus(label: String, emoji: String, groupLabel: String) {
        if (requireVerifiedUser() == null) return
        val state = uiState.value
        if (!state.roomStatusesSynced) {
            _toast.value = "Apply room_statuses migration in Supabase to edit statuses."
            return
        }
        val checked = StudioCatalog.validateStatusDraft(label, emoji, groupLabel)
        if (checked is StatusDraftResult.Invalid) {
            _toast.value = checked.error
            return
        }
        val valid = checked as StatusDraftResult.Valid
        val targetNorm = StudioCatalog.normalizeStatusSearch(valid.label)
        val duplicate = state.activeRoomStatuses.firstOrNull {
            StudioCatalog.normalizeStatusSearch(it.label) == targetNorm
        }
        if (duplicate != null) {
            _toast.value = "“${duplicate.label}” is already in the status list."
            return
        }
        val nextSortOrder = (state.allRoomStatuses.maxOfOrNull { it.sortOrder } ?: 0) + 10
        val removedMatch = state.removedRoomStatuses.firstOrNull {
            StudioCatalog.normalizeStatusSearch(it.label) == targetNorm ||
                StudioCatalog.normalizeStatusSearch(it.id) == targetNorm
        }
        viewModelScope.launch {
            if (removedMatch != null) {
                val restored = RoomStatusEntity(
                    id = removedMatch.id,
                    label = valid.label,
                    emoji = valid.emoji,
                    groupLabel = valid.groupLabel,
                    sortOrder = nextSortOrder,
                    removed = false,
                )
                repository.upsertRoomStatus(restored)
                val patch = JSONObject()
                    .put("removed", false)
                    .put("label", valid.label)
                    .put("emoji", valid.emoji)
                    .put("group_label", valid.groupLabel)
                    .put("sort_order", nextSortOrder)
                SupabaseClient.updateRoomStatus(getApplication(), removedMatch.id, patch)
                    .onSuccess { _toast.value = "Restored “${valid.label}”" }
                    .onFailure { err ->
                        if (err is HttpAuthException) revokeSessionAndNotify()
                        else {
                            _toast.value = "Could not restore status: ${err.message ?: "failed"}"
                            syncSnapshotFromBackend(showToast = false)
                        }
                    }
            } else {
                val existingIds = state.allRoomStatuses.map { it.id }.toSet()
                val id = StudioCatalog.makeStatusId(valid.label, existingIds)
                val created = RoomStatusEntity(
                    id = id,
                    label = valid.label,
                    emoji = valid.emoji,
                    groupLabel = valid.groupLabel,
                    sortOrder = nextSortOrder,
                    removed = false,
                )
                repository.upsertRoomStatus(created)
                SupabaseClient.addRoomStatus(
                    context = getApplication(),
                    id = id,
                    label = valid.label,
                    emoji = valid.emoji,
                    groupLabel = valid.groupLabel,
                    sortOrder = nextSortOrder,
                )
                    .onSuccess { _toast.value = "Added “${valid.label}”" }
                    .onFailure { err ->
                        if (err is HttpAuthException) revokeSessionAndNotify()
                        else {
                            _toast.value = "Could not add status: ${err.message ?: "failed"}"
                            syncSnapshotFromBackend(showToast = false)
                        }
                    }
            }
        }
    }

    fun updateRoomStatus(id: String, label: String, emoji: String, groupLabel: String) {
        if (requireVerifiedUser() == null) return
        val state = uiState.value
        if (!state.roomStatusesSynced) {
            _toast.value = "Apply room_statuses migration in Supabase to edit statuses."
            return
        }
        val existing = state.allRoomStatuses.firstOrNull { it.id == id } ?: return
        val checked = StudioCatalog.validateStatusDraft(label, emoji, groupLabel)
        if (checked is StatusDraftResult.Invalid) {
            _toast.value = checked.error
            return
        }
        val valid = checked as StatusDraftResult.Valid
        val targetNorm = StudioCatalog.normalizeStatusSearch(valid.label)
        val duplicate = state.activeRoomStatuses.firstOrNull {
            it.id != id && StudioCatalog.normalizeStatusSearch(it.label) == targetNorm
        }
        if (duplicate != null) {
            _toast.value = "“${duplicate.label}” is already in the status list."
            return
        }
        viewModelScope.launch {
            repository.upsertRoomStatus(
                RoomStatusEntity(
                    id = id,
                    label = valid.label,
                    emoji = valid.emoji,
                    groupLabel = valid.groupLabel,
                    sortOrder = existing.sortOrder,
                    removed = existing.removed,
                )
            )
            val patch = JSONObject()
                .put("label", valid.label)
                .put("emoji", valid.emoji)
                .put("group_label", valid.groupLabel)
            SupabaseClient.updateRoomStatus(getApplication(), id, patch)
                .onSuccess { _toast.value = "Updated “${valid.label}”" }
                .onFailure { err ->
                    if (err is HttpAuthException) revokeSessionAndNotify()
                    else {
                        _toast.value = "Could not update status: ${err.message ?: "failed"}"
                        syncSnapshotFromBackend(showToast = false)
                    }
                }
        }
    }

    fun removeRoomStatus(id: String) {
        if (requireVerifiedUser() == null) return
        val state = uiState.value
        if (!state.roomStatusesSynced) return
        val existing = state.allRoomStatuses.firstOrNull { it.id == id } ?: return
        viewModelScope.launch {
            repository.upsertRoomStatus(
                RoomStatusEntity(
                    id = existing.id,
                    label = existing.label,
                    emoji = existing.emoji,
                    groupLabel = existing.groupLabel,
                    sortOrder = existing.sortOrder,
                    removed = true,
                )
            )
            SupabaseClient.updateRoomStatus(
                getApplication(),
                id,
                JSONObject().put("removed", true),
            )
                .onSuccess { _toast.value = "Removed “${existing.label}”" }
                .onFailure { err ->
                    if (err is HttpAuthException) revokeSessionAndNotify()
                    else {
                        _toast.value = "Could not remove status: ${err.message ?: "failed"}"
                        syncSnapshotFromBackend(showToast = false)
                    }
                }
        }
    }

    fun restoreRoomStatus(id: String) {
        if (requireVerifiedUser() == null) return
        val state = uiState.value
        if (!state.roomStatusesSynced) return
        val existing = state.allRoomStatuses.firstOrNull { it.id == id } ?: return
        viewModelScope.launch {
            repository.upsertRoomStatus(
                RoomStatusEntity(
                    id = existing.id,
                    label = existing.label,
                    emoji = existing.emoji,
                    groupLabel = existing.groupLabel,
                    sortOrder = existing.sortOrder,
                    removed = false,
                )
            )
            SupabaseClient.updateRoomStatus(
                getApplication(),
                id,
                JSONObject().put("removed", false),
            )
                .onSuccess { _toast.value = "Restored “${existing.label}”" }
                .onFailure { err ->
                    if (err is HttpAuthException) revokeSessionAndNotify()
                    else {
                        _toast.value = "Could not restore status: ${err.message ?: "failed"}"
                        syncSnapshotFromBackend(showToast = false)
                    }
                }
        }
    }

    fun adjustDrinks(user: RoomUser, delta: Int) {
        if (!requireOwnership(user, "drink count")) return
        val displayName = uiState.value.displayNameOf(user)
        viewModelScope.launch {
            var newTotal = 0
            repository.updateRoomState { state ->
                val updated = if (user == RoomUser.RAFAEL) {
                    val v = (state.rafaelDrinks + delta).coerceAtLeast(0)
                    newTotal = v + state.texasDrinks
                    state.copy(rafaelDrinks = v)
                } else {
                    val v = (state.texasDrinks + delta).coerceAtLeast(0)
                    newTotal = state.rafaelDrinks + v
                    state.copy(texasDrinks = v)
                }
                updated
            }
            if (delta > 0) {
                _beerCheer.value = BeerCheerEvent(displayName, newTotal, System.currentTimeMillis())
                pushIfSignedIn { SupabaseClient.adjustDrinks(getApplication(), delta) }
                pushIfSignedIn { SupabaseClient.triggerCheers(getApplication()) }
            } else {
                pushIfSignedIn { SupabaseClient.adjustDrinks(getApplication(), delta) }
            }
        }
    }

    fun dismissBeerCheer() {
        _beerCheer.value = null
    }

    fun adjustWater(user: RoomUser, delta: Int) {
        if (!requireOwnership(user, "water count")) return
        viewModelScope.launch {
            var nextVal = 0
            repository.updateRoomState { state ->
                if (user == RoomUser.RAFAEL) {
                    nextVal = (state.rafaelWater + delta).coerceIn(0, 20)
                    state.copy(rafaelWater = nextVal)
                } else {
                    nextVal = (state.texasWater + delta).coerceIn(0, 20)
                    state.copy(texasWater = nextVal)
                }
            }
            pushIfSignedIn {
                SupabaseClient.updateProfile(
                    getApplication(),
                    JSONObject()
                        .put("water_glasses", nextVal)
                        .put("water_on", SupabaseClient.todayIsoDate()),
                )
            }
        }
    }

    fun toggleMeal(user: RoomUser, isLunch: Boolean) {
        if (!requireOwnership(user, "meals")) return
        viewModelScope.launch {
            var nextChecked = false
            repository.updateRoomState { state ->
                when {
                    user == RoomUser.RAFAEL && isLunch -> {
                        nextChecked = !state.rafaelLunch
                        state.copy(rafaelLunch = nextChecked)
                    }
                    user == RoomUser.RAFAEL && !isLunch -> {
                        nextChecked = !state.rafaelDinner
                        state.copy(rafaelDinner = nextChecked)
                    }
                    isLunch -> {
                        nextChecked = !state.texasLunch
                        state.copy(texasLunch = nextChecked)
                    }
                    else -> {
                        nextChecked = !state.texasDinner
                        state.copy(texasDinner = nextChecked)
                    }
                }
            }
            pushIfSignedIn {
                val field = if (isLunch) "ate_on" else "dinner_on"
                val patch = JSONObject()
                if (nextChecked) patch.put(field, SupabaseClient.todayIsoDate())
                else patch.put(field, JSONObject.NULL)
                SupabaseClient.updateProfile(getApplication(), patch)
            }
        }
    }

    fun updateSleepTimes(user: RoomUser, bed: String, wake: String) {
        if (!requireOwnership(user, "sleep times")) return
        val displayName = uiState.value.displayNameOf(user)
        viewModelScope.launch {
            repository.updateRoomState { state ->
                if (user == RoomUser.RAFAEL) state.copy(rafaelBed = bed, rafaelWake = wake)
                else state.copy(texasBed = bed, texasWake = wake)
            }
            _toast.value = "Saved sleep times for $displayName"
            pushIfSignedIn {
                SupabaseClient.updateProfile(
                    getApplication(),
                    JSONObject()
                        .put("bed_time", bed)
                        .put("wake_time", wake)
                        .put("sleep_on", SupabaseClient.todayIsoDate()),
                )
            }
        }
    }

    // CuntyBets Sportsbook (Radio Coins)
    fun ensureCuntyBetsFresh() {
        if (!hasAuthorizedSession()) return
        val cur = _cuntyBets.value
        val now = System.currentTimeMillis()
        val last = cur.lastLoadedAtMs
        if (!cuntyBetsLoadedOnce || last == null || now - last > 25_000L) {
            refreshCuntyBets(force = false)
        }
    }

    private fun scheduleCuntyBetsRefresh() {
        if (!hasAuthorizedSession()) return
        cuntyBetsRefreshJob?.cancel()
        cuntyBetsRefreshJob = viewModelScope.launch {
            delay(350L)
            if (hasAuthorizedSession()) {
                refreshCuntyBets(force = false)
            }
        }
    }

    fun refreshCuntyBets(force: Boolean = false) {
        if (!hasAuthorizedSession()) return
        val hadPayload = _cuntyBets.value.payload != null
        _cuntyBets.update {
            it.copy(
                isLoading = !hadPayload,
                isRefreshing = hadPayload || force,
                error = if (force) null else it.error,
            )
        }
        viewModelScope.launch {
            CuntyBetsClient.fetchState(getApplication(), force = force).fold(
                onSuccess = { fetched ->
                    cuntyBetsLoadedOnce = true
                    val payload = fetched.payload
                    _cuntyBets.update {
                        it.copy(
                            payload = payload,
                            isLoading = false,
                            isRefreshing = false,
                            error = null,
                            isReadOnlyFallback = fetched.isReadOnlyFallback,
                            lastLoadedAtMs = System.currentTimeMillis(),
                        )
                    }
                    detectNewlySettledBets(payload)
                    if (force) {
                        _toast.value = if (fetched.isReadOnlyFallback) {
                            "Scores refreshed (read-only mode)"
                        } else {
                            "Scores & odds refreshed"
                        }
                    }
                },
                onFailure = { err ->
                    if (err is HttpAuthException) {
                        revokeSessionAndNotify()
                        return@fold
                    }
                    val message = err.message?.takeIf { it.isNotBlank() } ?: "Couldn't load CuntyBets right now."
                    _cuntyBets.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            error = message,
                        )
                    }
                    if (force) {
                        _toast.value = message
                    }
                },
            )
        }
    }

    private fun detectNewlySettledBets(payload: CuntyBetsStatePayload) {
        val myUid = _myRemoteUserId.value ?: remoteUserId ?: return
        val mySettled = payload.bets.filter {
            it.userId == myUid && (it.status == BetStatus.WON || it.status == BetStatus.LOST)
        }
        val seen = settledCuntyBetIds
        if (seen == null) {
            settledCuntyBetIds = mySettled.map { it.id }.toMutableSet()
            return
        }
        for (bet in mySettled) {
            if (!seen.add(bet.id)) continue
            if (bet.status == BetStatus.WON) {
                val payoutStr = CuntyBetsEngine.formatRadioCoins(bet.payoutCents ?: 0)
                val title = "🏆 CuntyBets Winner! +$payoutStr Radio Coins"
                val body = "${bet.homeTeam} ${bet.finalScore.orEmpty()} ${bet.awayTeam} @ ${CuntyBetsEngine.formatOdds(bet.lockedOdds)}×"
                _toast.value = title
                dispatchRoomAlert(
                    kind = NotificationKind.DUEL_AND_CUNTYBETS,
                    title = title,
                    body = body,
                    dedupKey = "cuntybet_settled:${bet.id}",
                    isOwnAction = false,
                )
            } else {
                val title = "🧂 Salty L — ${bet.homeTeam} ${bet.finalScore.orEmpty()} ${bet.awayTeam}"
                val body = "Lost ${CuntyBetsEngine.formatRadioCoins(bet.amountCents)} Radio Coins on ${CuntyBetsEngine.pickLabel(bet.pick, bet.homeTeam, bet.awayTeam)}."
                _toast.value = title
                dispatchRoomAlert(
                    kind = NotificationKind.DUEL_AND_CUNTYBETS,
                    title = title,
                    body = body,
                    dedupKey = "cuntybet_settled:${bet.id}",
                    isOwnAction = false,
                )
            }
        }
    }

    fun placeCuntyBet(
        matchId: String,
        pick: BetPick,
        amountCents: Int,
        allIn: Boolean,
        label: String,
    ) {
        requireVerifiedUser() ?: return
        if (_cuntyBets.value.isMutating) return
        _cuntyBets.update { it.copy(isMutating = true) }
        viewModelScope.launch {
            CuntyBetsClient.placeBet(
                context = getApplication(),
                matchId = matchId,
                pick = pick,
                amountCents = amountCents,
                allIn = allIn,
            ).fold(
                onSuccess = { res ->
                    _cuntyBets.update { it.copy(isMutating = false) }
                    val formatted = CuntyBetsEngine.formatRadioCoins(res.amountCents)
                    if (allIn) {
                        triggerBigDickWithContext(
                            context = "cuntybets",
                            note = "ALL-IN $formatted Radio Coins on $label!",
                        )
                    } else {
                        _toast.value = "🪙 Locked $formatted Radio Coins on $label"
                    }
                    refreshCuntyBets(force = false)
                },
                onFailure = { err ->
                    _cuntyBets.update { it.copy(isMutating = false) }
                    if (err is HttpAuthException) {
                        revokeSessionAndNotify()
                    } else {
                        _toast.value = err.message ?: "Bet couldn't be placed."
                    }
                },
            )
        }
    }

    fun cancelCuntyBet(matchId: String) {
        requireVerifiedUser() ?: return
        if (_cuntyBets.value.isMutating) return
        _cuntyBets.update { it.copy(isMutating = true) }
        viewModelScope.launch {
            CuntyBetsClient.cancelBet(getApplication(), matchId).fold(
                onSuccess = { refunded ->
                    _cuntyBets.update { it.copy(isMutating = false) }
                    _toast.value = "Refunded ${CuntyBetsEngine.formatRadioCoins(refunded)} Radio Coins"
                    refreshCuntyBets(force = false)
                },
                onFailure = { err ->
                    _cuntyBets.update { it.copy(isMutating = false) }
                    if (err is HttpAuthException) {
                        revokeSessionAndNotify()
                    } else {
                        _toast.value = err.message ?: "Couldn't cancel that slip."
                    }
                },
            )
        }
    }

    fun claimCuntyBailout() {
        requireVerifiedUser() ?: return
        if (_cuntyBets.value.isMutating) return
        _cuntyBets.update { it.copy(isMutating = true) }
        viewModelScope.launch {
            CuntyBetsClient.claimBailout(getApplication()).fold(
                onSuccess = {
                    _cuntyBets.update { it.copy(isMutating = false) }
                    _toast.value = "🧂 Salty Bailout! +${CuntyBetsEngine.formatRadioCoins(CuntyBetsEngine.BAILOUT_CENTS)} Radio Coins credited."
                    refreshCuntyBets(force = false)
                },
                onFailure = { err ->
                    _cuntyBets.update { it.copy(isMutating = false) }
                    if (err is HttpAuthException) {
                        revokeSessionAndNotify()
                    } else {
                        _toast.value = err.message ?: "Bailout unavailable right now."
                    }
                },
            )
        }
    }

    fun postCuntyShout(shoutId: String) {
        requireVerifiedUser() ?: return
        if (_cuntyBets.value.isMutating) return
        _cuntyBets.update { it.copy(isMutating = true) }
        viewModelScope.launch {
            CuntyBetsClient.postShout(getApplication(), shoutId).fold(
                onSuccess = {
                    _cuntyBets.update { it.copy(isMutating = false) }
                    refreshCuntyBets(force = false)
                },
                onFailure = { err ->
                    _cuntyBets.update { it.copy(isMutating = false) }
                    if (err is HttpAuthException) {
                        revokeSessionAndNotify()
                    } else {
                        _toast.value = err.message ?: "Couldn't post callout right now."
                    }
                },
            )
        }
    }

    fun shareCuntyBetToChat(bet: CuntyBetsBet) {
        requireVerifiedUser() ?: return
        val body = CuntyBetsEngine.buildShareSlipChatMessage(bet)
        sendChatMessage(body)
        _toast.value = "Flexed slip in Room Chat!"
    }

    // AI World Domination (Global hourly AI bad news briefing)
    fun ensureAiDoomFresh() {
        if (!hasAuthorizedSession()) return
        val last = _aiDoom.value.lastLoadedAtMs
        val now = System.currentTimeMillis()
        if (!aiDoomLoadedOnce || last == null || now - last > AiDoomEngine.REFRESH_INTERVAL_MS) {
            refreshAiDoom(force = false)
        }
    }

    fun refreshAiDoom(force: Boolean = false) {
        if (!hasAuthorizedSession()) return
        val hadPayload = _aiDoom.value.payload != null
        _aiDoom.update {
            it.copy(
                isLoading = !hadPayload,
                isRefreshing = hadPayload || force,
                error = null,
            )
        }
        viewModelScope.launch {
            AiDoomClient.fetchHourlyFeed(getApplication(), force = force).fold(
                onSuccess = { payload ->
                    aiDoomLoadedOnce = true
                    _aiDoom.update {
                        it.copy(
                            payload = payload,
                            isLoading = false,
                            isRefreshing = false,
                            error = null,
                            lastLoadedAtMs = System.currentTimeMillis(),
                        )
                    }
                    if (force) {
                        _toast.value = "Global AI scan updated (${payload.items.size} headlines)"
                    }
                },
                onFailure = { err ->
                    if (err is HttpAuthException) {
                        revokeSessionAndNotify()
                        return@fold
                    }
                    val message = err.message?.takeIf { it.isNotBlank() }
                        ?: "Could not refresh AI World Domination feed."
                    _aiDoom.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            error = message,
                        )
                    }
                    if (force) {
                        _toast.value = message
                    }
                },
            )
        }
    }

    fun shareAiDoomToChat(item: AiDoomItem) {
        requireVerifiedUser() ?: return
        val body = AiDoomEngine.buildShareToChatMessage(item)
        sendChatMessage(body)
        _toast.value = "Shared to Live Chat"
    }

    private data class PersistedBundle(
        val room: RoomStateEntity,
        val queue: List<QueueItemEntity>,
        val chat: List<ChatMessageEntity>,
        val recs: List<RecommendationEntity>,
        val custom: List<CustomStationEntity>,
    )

    private data class ExtraBundle(
        val sessions: List<ActivitySessionEntity>,
        val cuntyBets: CuntyBetsUiState,
        val radio: RadioPlayerState,
        val sort: QueueSortMode,
        val appUpdate: AppUpdateUiState,
    )

    private data class EphemeralBundle(
        val onAir: Long,
        val sleep: Long?,
        val now: Long,
        val playing: Boolean,
        val particles: List<ReactionParticle>,
    )

    private data class OverlayBundle(
        val cheer: BeerCheerEvent?,
        val profileIdToUser: Map<String, RoomUser>,
        val toast: String?,
        val backendStatus: BackendStatus,
        val showAuthPrompt: Boolean,
    )

    private data class StatusCatalogBundle(
        val statuses: List<RoomStatusEntity>,
        val synced: Boolean,
        val stats: List<RemoteActivityStat>,
        val myRemoteUserId: String?,
        val aiDoom: AiDoomUiState,
    )

    private data class NotifCoreBundle(
        val settings: NotificationSettings,
        val inbox: List<NotificationLogEntry>,
        val bgStatus: BackgroundSyncStatus,
        val verifiedId: String?,
        val videoSync: VideoPlaybackSync,
    )

    private data class NotifBundle(
        val settings: NotificationSettings,
        val inbox: List<NotificationLogEntry>,
        val bgStatus: BackgroundSyncStatus,
        val verifiedId: String?,
        val videoSync: VideoPlaybackSync,
        val statusCatalog: StatusCatalogBundle,
    )
}
