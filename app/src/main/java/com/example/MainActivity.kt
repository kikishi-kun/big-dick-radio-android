package com.example

import android.Manifest
import android.app.Application
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Rect
import android.graphics.drawable.Icon as AndroidIcon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Celebration
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CrisisAlert
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MonetizationOn
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.CrisisAlert
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.audio.PlaybackStatus
import com.example.auth.AuthGateState
import com.example.auth.AuthenticatedUser
import com.example.auth.OAuthCallbackEvent
import com.example.auth.SupabaseAuthManager
import com.example.data.BackendConnectionState
import com.example.data.RemoteMe
import com.example.data.StudioDatabase
import com.example.data.StudioRepository
import com.example.data.SupabaseClient
import com.example.data.SupabaseConfig
import com.example.notifications.BackgroundSyncController
import com.example.notifications.NotificationCenter
import com.example.notifications.RoomNotificationManager
import com.example.ui.StudioViewModel
import com.example.ui.components.BeerCheerDialog
import com.example.ui.components.DiscordPresenceBar
import com.example.ui.components.DiscordStatusPickerSheet
import com.example.ui.components.HeaderOmnibarPill
import com.example.ui.components.MemberStatusBottomSheet
import com.example.ui.components.MiniRadioPlayerBar
import com.example.ui.components.OmnibarSearchOverlay
import com.example.ui.components.ReactionBurstOverlay
import com.example.ui.components.StageVideoPlayer
import com.example.ui.components.StatusManagerSheet
import com.example.ui.screens.AiWorldDominationScreen
import com.example.ui.screens.AppUpdateDialog
import com.example.ui.screens.AppUpdateHeaderTitle
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.CuntyBetsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.IncognitoSignInScreen
import com.example.ui.screens.LoungeScreen
import com.example.ui.screens.NotificationsDialog
import com.example.ui.screens.RadioScreen
import com.example.ui.screens.SettingsDialog
import com.example.ui.screens.StatsDialog
import com.example.ui.screens.WhatsNewDialog
import com.example.update.ApkInstaller
import com.example.update.AppUpdateCoordinator
import com.example.update.AppUpdateScheduler
import com.example.update.AppUpdateStatus
import com.example.ui.theme.BbcRadio2Theme
import com.example.ui.theme.BeerAmber
import com.example.ui.theme.CarbonCanvas
import com.example.ui.theme.CarbonCard
import com.example.ui.theme.CarbonChip
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.FfxivCyan
import com.example.ui.theme.LiveRed
import com.example.ui.theme.PartyMagenta
import com.example.ui.theme.StudioBlue
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.XmasCrimson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class RoomTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    HOME("Home", Icons.Rounded.Home, Icons.Outlined.Home),
    RADIO("Radio", Icons.Rounded.Radio, Icons.Outlined.Radio),
    CHAT("Chat", Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline),
    LOUNGE("Lounge", Icons.Rounded.Celebration, Icons.Outlined.Celebration),
    CUNTYBETS("Bets", Icons.Rounded.MonetizationOn, Icons.Outlined.MonetizationOn),
    AI_DOOM("AI Doom", Icons.Rounded.CrisisAlert, Icons.Outlined.CrisisAlert),
}

class MainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_OPEN_UPDATE_DIALOG = "open_update_dialog"
        const val ACTION_CLOSE_PIP = "com.example.action.CLOSE_PIP"
        private const val REQUEST_CLOSE_PIP = 1042
    }

    private val _isInPipMode = MutableStateFlow(false)
    val isInPipModeFlow: StateFlow<Boolean> = _isInPipMode

    private var shouldAutoEnterPip: Boolean = false
    private var pipSourceRect: Rect? = null
    private var exitedPipAwaitingStop: Boolean = false
    var onPipClosedByUser: (() -> Unit)? = null

    private val pipCloseReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ACTION_CLOSE_PIP) {
                onPipClosedByUser?.invoke()
                exitedPipAwaitingStop = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode) {
                    moveTaskToBack(true)
                }
            }
        }
    }

    val isPipSupported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SupabaseAuthManager.ensureInitialized(this)
        handleAuthIntent(intent)
        handleUpdateIntent(intent)
        ContextCompat.registerReceiver(
            this,
            pipCloseReceiver,
            IntentFilter(ACTION_CLOSE_PIP),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            BbcRadio2Theme {
                AppEntry()
            }
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(pipCloseReceiver) }
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        exitedPipAwaitingStop = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            _isInPipMode.value = isInPictureInPictureMode
        }
    }

    override fun onStop() {
        super.onStop()
        val inPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode
        if (exitedPipAwaitingStop && !inPip) {
            exitedPipAwaitingStop = false
            onPipClosedByUser?.invoke()
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT in Build.VERSION_CODES.O until Build.VERSION_CODES.S) {
            if (shouldAutoEnterPip && !isInPictureInPictureMode) {
                enterVideoPip()
            }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        val wasInPip = _isInPipMode.value
        _isInPipMode.value = isInPictureInPictureMode
        if (wasInPip && !isInPictureInPictureMode) {
            exitedPipAwaitingStop = true
        } else if (isInPictureInPictureMode) {
            exitedPipAwaitingStop = false
        }
    }

    fun updatePipConfig(autoEnterEnabled: Boolean, sourceRect: Rect?) {
        shouldAutoEnterPip = autoEnterEnabled
        pipSourceRect = sourceRect
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && isPipSupported) {
            runCatching {
                setPictureInPictureParams(buildPipParams(autoEnterEnabled, sourceRect))
            }
        }
    }

    fun enterVideoPip() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && isPipSupported) {
            runCatching {
                enterPictureInPictureMode(buildPipParams(shouldAutoEnterPip, pipSourceRect))
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun buildPipParams(autoEnterEnabled: Boolean, sourceRect: Rect?): PictureInPictureParams {
        val closeIntent = Intent(ACTION_CLOSE_PIP).setPackage(packageName)
        val closePendingIntent = PendingIntent.getBroadcast(
            this,
            REQUEST_CLOSE_PIP,
            closeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val closeAction = RemoteAction(
            AndroidIcon.createWithResource(this, R.drawable.ic_pip_close),
            getString(R.string.pip_close_title),
            getString(R.string.pip_close_description),
            closePendingIntent,
        )
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .setActions(listOf(closeAction))
        if (sourceRect != null && !sourceRect.isEmpty) {
            builder.setSourceRectHint(sourceRect)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnterEnabled)
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAuthIntent(intent)
        handleUpdateIntent(intent)
    }

    private fun handleAuthIntent(intent: Intent?) {
        if (SupabaseAuthManager.handleAuthCallbackUri(this, intent?.data)) {
            intent?.data = null
        }
    }

    private fun handleUpdateIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_UPDATE_DIALOG, false) == true) {
            intent.removeExtra(EXTRA_OPEN_UPDATE_DIALOG)
            AppUpdateCoordinator.requestOpenUpdateDialog()
        }
    }
}

@Composable
private fun AppEntry() {
    val context = LocalContext.current
    val application = context.applicationContext as Application
    val scope = rememberCoroutineScope()
    var authGate by remember { mutableStateOf<AuthGateState>(AuthGateState.Checking) }
    var verifyingUid by remember { mutableStateOf<String?>(null) }

    val clearLocalSessionState: () -> Unit = remember(context, scope) {
        {
            verifyingUid = null
            SupabaseConfig.clearSyncedWebUrl(context)
            NotificationCenter.resetSession(context, clearInbox = true)
            BackgroundSyncController.stopAll(context)
            AppUpdateScheduler.cancel(context)
            AppUpdateCoordinator.resetSession(context)
            scope.launch {
                withContext(NonCancellable + Dispatchers.IO) {
                    runCatching {
                        StudioRepository(StudioDatabase.getInstance(context).studioDao()).clearAllLocalData()
                    }
                }
            }
        }
    }

    val wipeAndSignOut: () -> Unit = remember(context, clearLocalSessionState) {
        {
            clearLocalSessionState()
            authGate = AuthGateState.SignedOut
            SupabaseAuthManager.signOut(context) {}
        }
    }

    val verifyAndAuthorize: (AuthenticatedUser) -> Unit = remember(context, scope, wipeAndSignOut) {
        { user ->
            if (verifyingUid == user.uid && (authGate is AuthGateState.Verifying || authGate is AuthGateState.Authorized)) {
                Unit
            } else {
                verifyingUid = user.uid
                authGate = AuthGateState.Verifying(user)
                scope.launch {
                    try {
                        val session = SupabaseAuthManager.currentSession(context)
                        if (session == null || session.userId != user.uid) {
                            wipeAndSignOut()
                            return@launch
                        }
                        if (!SupabaseClient.isConfigured) {
                            wipeAndSignOut()
                            return@launch
                        }
                        val verification = SupabaseClient.verifyAuthorizedUser(context, user.uid)
                        val remoteMe = verification.getOrNull()
                        if (remoteMe != null && SupabaseClient.isAuthorizedMe(remoteMe, user.uid)) {
                            NotificationCenter.setApprovedUserId(context, user.uid)
                            NotificationCenter.saveRemoteUserId(context, remoteMe.userId)
                            authGate = AuthGateState.Authorized(user = user, remoteMe = remoteMe)
                        } else {
                            wipeAndSignOut()
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        wipeAndSignOut()
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        SupabaseAuthManager.oauthEvents.collect { event ->
            when (event) {
                is OAuthCallbackEvent.Success -> verifyAndAuthorize(event.user)
                is OAuthCallbackEvent.Error -> wipeAndSignOut()
                OAuthCallbackEvent.Cancelled -> {
                    if (authGate !is AuthGateState.Authorized) {
                        verifyingUid = null
                        authGate = AuthGateState.SignedOut
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        SupabaseAuthManager.ensureInitialized(context)
        SupabaseAuthManager.sessionFlow.collect { session ->
            val currentGate = authGate
            when {
                session == null -> {
                    if (currentGate is AuthGateState.Authorized || currentGate is AuthGateState.Verifying) {
                        clearLocalSessionState()
                        authGate = AuthGateState.SignedOut
                    }
                }
                currentGate is AuthGateState.SignedOut || currentGate is AuthGateState.Checking -> {
                    verifyAndAuthorize(session.toAuthenticatedUser())
                }
                currentGate is AuthGateState.Authorized && currentGate.user.uid != session.userId -> {
                    wipeAndSignOut()
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        val existing = SupabaseAuthManager.currentSession(context)
        if (existing != null) {
            verifyAndAuthorize(existing.toAuthenticatedUser())
        } else {
            verifyingUid = null
            authGate = AuthGateState.SignedOut
        }
    }

    when (val gate = authGate) {
        is AuthGateState.Authorized -> {
            key(gate.user.uid) {
                val studioViewModel: StudioViewModel = viewModel(
                    key = gate.user.uid,
                    factory = StudioViewModel.provideFactory(
                        application = application,
                        user = gate.user,
                        remoteMe = gate.remoteMe,
                        onAccessRevoked = wipeAndSignOut,
                    ),
                )
                AuthenticatedStudioApp(
                    viewModel = studioViewModel,
                    onRequestSignOut = {
                        studioViewModel.onSignedOut()
                    },
                )
            }
        }
        AuthGateState.Checking,
        is AuthGateState.Verifying,
        -> {
            IncognitoSignInScreen(
                isBusy = true,
                onAuthError = wipeAndSignOut,
            )
        }
        AuthGateState.SignedOut -> {
            IncognitoSignInScreen(
                isBusy = false,
                onAuthError = wipeAndSignOut,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedStudioApp(
    viewModel: StudioViewModel,
    onRequestSignOut: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val soundboardState by viewModel.soundboardState.collectAsStateWithLifecycle()
    val tabs = RoomTab.entries
    val pagerState = rememberPagerState(
        initialPage = RoomTab.HOME.ordinal,
        pageCount = { tabs.size },
    )
    val activeTab by remember {
        derivedStateOf { tabs[pagerState.currentPage] }
    }
    val navigateToTab: (RoomTab) -> Unit = remember(pagerState, scope, focusManager) {
        { tab ->
            val targetPage = tab.ordinal
            if (pagerState.currentPage != targetPage || pagerState.targetPage != targetPage) {
                focusManager.clearFocus()
                scope.launch {
                    pagerState.animateScrollToPage(targetPage)
                }
            }
        }
    }
    LaunchedEffect(pagerState.currentPage) {
        focusManager.clearFocus()
    }
    LaunchedEffect(activeTab) {
        when (activeTab) {
            RoomTab.CUNTYBETS -> viewModel.ensureCuntyBetsFresh()
            RoomTab.AI_DOOM -> viewModel.ensureAiDoomFresh()
            else -> Unit
        }
    }
    var showStats by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showStatusPicker by remember { mutableStateOf(false) }
    var showMemberStatus by remember { mutableStateOf(false) }
    var showStatusManager by remember { mutableStateOf(false) }
    var showNotifications by remember { mutableStateOf(false) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var showOmnibar by remember { mutableStateOf(false) }
    val omnibarState by viewModel.omnibarState.collectAsStateWithLifecycle()
    val openUpdateTrigger by AppUpdateCoordinator.openDialogTrigger.collectAsStateWithLifecycle()
    var lastHandledUpdateTrigger by remember { mutableLongStateOf(0L) }
    LaunchedEffect(openUpdateTrigger) {
        if (openUpdateTrigger > lastHandledUpdateTrigger) {
            lastHandledUpdateTrigger = openUpdateTrigger
            showUpdateDialog = true
            if (!state.appUpdate.hasUpdate && state.appUpdate.status != AppUpdateStatus.CHECKING) {
                viewModel.checkForAppUpdates(manual = true)
            } else if (state.appUpdate.hasUpdate && !state.appUpdate.hasIncomingReleaseNotes) {
                viewModel.refreshUpdateReleaseNotesIfMissing()
            }
        }
    }
    val unknownSourcesLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.onInstallPermissionReturned()
    }
    var hasNotifPermission by remember {
        mutableStateOf(RoomNotificationManager.hasNotificationPermission(context))
    }
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted || RoomNotificationManager.hasNotificationPermission(context)
        viewModel.onNotificationPermissionUpdated()
    }
    val requestNotifPermission: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            hasNotifPermission = RoomNotificationManager.hasNotificationPermission(context)
        }
    }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.toastMessage) {
        state.toastMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onAppResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = activeTab != RoomTab.HOME) {
        navigateToTab(RoomTab.HOME)
    }

    val mainActivity = context as? MainActivity
    val isInPipMode by remember(mainActivity) {
        mainActivity?.isInPipModeFlow ?: MutableStateFlow(false)
    }.collectAsStateWithLifecycle()
    val isPipSupported = remember(mainActivity) { mainActivity?.isPipSupported == true }
    var videoBoundsRect by remember { mutableStateOf<Rect?>(null) }
    val shouldAutoEnterPip = state.isVideoPlaying &&
        state.currentQueueItem != null &&
        (activeTab == RoomTab.HOME || isInPipMode)

    DisposableEffect(mainActivity, viewModel) {
        mainActivity?.onPipClosedByUser = { viewModel.pauseVideoLocally() }
        onDispose {
            mainActivity?.onPipClosedByUser = null
            mainActivity?.updatePipConfig(autoEnterEnabled = false, sourceRect = null)
        }
    }

    LaunchedEffect(mainActivity, shouldAutoEnterPip, videoBoundsRect, activeTab) {
        val hint = if (activeTab == RoomTab.HOME && shouldAutoEnterPip) videoBoundsRect else null
        mainActivity?.updatePipConfig(autoEnterEnabled = shouldAutoEnterPip, sourceRect = hint)
    }

    val latestState by rememberUpdatedState(state)
    val latestIsInPipMode by rememberUpdatedState(isInPipMode)
    val latestAutoEnterPip by rememberUpdatedState(shouldAutoEnterPip)
    val stageVideoContent: @Composable (Modifier) -> Unit = remember(viewModel) {
        movableContentOf { mod ->
            val s = latestState
            val current = s.currentQueueItem
            if (current != null && s.isVideoPlaying) {
                val effectivePlaybackKey = remember(current.id, current.url, s.videoSync.playbackKey) {
                    s.videoSync.playbackKey.ifBlank { "${current.id}|${current.url}|${current.playedAt ?: 0L}" }
                }
                val targetPositionSec = s.videoSync.computeTargetPositionSeconds(s.nowMs)
                StageVideoPlayer(
                    url = current.url,
                    title = current.title,
                    playbackKey = effectivePlaybackKey,
                    startPositionSeconds = targetPositionSec,
                    syncRevision = s.videoSync.syncRevision,
                    onVideoEnded = viewModel::onStageVideoEnded,
                    isInPipMode = latestIsInPipMode,
                    keepAliveInPip = latestAutoEnterPip,
                    modifier = mod,
                )
            }
        }
    }

    val ambientGlow by animateColorAsState(
        targetValue = when {
            state.roomState.partyMode -> PartyMagenta.copy(alpha = 0.14f)
            state.roomState.christmasMode -> XmasCrimson.copy(alpha = 0.13f)
            state.roomState.ffxivMode -> FfxivCyan.copy(alpha = 0.12f)
            else -> Color.Transparent
        },
        label = "ambient_glow",
    )

    if (isInPipMode && state.currentQueueItem != null && state.isVideoPlaying) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .testTag("pip_video_container"),
        ) {
            stageVideoContent(Modifier.fillMaxSize())
        }
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CarbonCanvas)
            .background(
                Brush.verticalGradient(
                    listOf(ambientGlow, Color.Transparent, ambientGlow.copy(alpha = ambientGlow.alpha * 0.6f))
                )
            ),
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CarbonCanvas.copy(alpha = 0.94f)),
                ) {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Color.Transparent,
                            titleContentColor = TextPrimary,
                        ),
                        title = {
                            AppUpdateHeaderTitle(
                                updateState = state.appUpdate,
                                onClick = {
                                    showUpdateDialog = true
                                    if (!state.appUpdate.hasUpdate && state.appUpdate.status != AppUpdateStatus.CHECKING) {
                                        viewModel.checkForAppUpdates(manual = true)
                                    } else if (state.appUpdate.hasUpdate && !state.appUpdate.hasIncomingReleaseNotes) {
                                        viewModel.refreshUpdateReleaseNotesIfMissing()
                                    }
                                },
                            )
                        },
                        actions = {
                            val backend = state.backendStatus
                            val (pillColor, pillText) = when (backend.state) {
                                BackendConnectionState.CONNECTED -> EmeraldLive to "LIVE"
                                BackendConnectionState.CONNECTING -> StudioBlue to "SYNC"
                                BackendConnectionState.ERROR -> LiveRed to "Offline"
                                BackendConnectionState.NOT_CONFIGURED,
                                BackendConnectionState.READY,
                                -> BeerAmber to "Offline"
                            }
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable {
                                        when (backend.state) {
                                            BackendConnectionState.CONNECTED -> viewModel.refreshNow()
                                            BackendConnectionState.CONNECTING -> Unit
                                            else -> showSettings = true
                                        }
                                    }
                                    .padding(horizontal = 4.dp)
                                    .testTag("top_sync_status_pill"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = pillColor.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, pillColor.copy(alpha = 0.6f)),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .background(pillColor, CircleShape),
                                        )
                                        Text(
                                            text = pillText,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = pillColor,
                                        )
                                    }
                                }
                            }
                            val isMuted = state.notificationSettings.isMutedNow(state.nowMs)
                            val unread = state.unreadNotificationCount
                            IconButton(
                                onClick = {
                                    hasNotifPermission = RoomNotificationManager.hasNotificationPermission(context)
                                    showNotifications = true
                                },
                                modifier = Modifier.testTag("top_notifications_button"),
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (unread > 0) {
                                            Badge(containerColor = LiveRed) {
                                                Text(
                                                    text = if (unread > 9) "9+" else unread.toString(),
                                                    color = Color.White,
                                                    style = MaterialTheme.typography.labelSmall,
                                                )
                                            }
                                        }
                                    },
                                ) {
                                    Icon(
                                        imageVector = if (isMuted) Icons.Rounded.NotificationsOff else Icons.Rounded.Notifications,
                                        contentDescription = "Notifications",
                                        tint = if (isMuted) BeerAmber else if (unread > 0) StudioBlue else TextSecondary,
                                    )
                                }
                            }
                            IconButton(
                                onClick = { showStats = true },
                                modifier = Modifier.testTag("top_stats_button"),
                            ) {
                                Icon(Icons.Rounded.BarChart, contentDescription = "Statistics", tint = TextSecondary)
                            }
                            IconButton(
                                onClick = { showSettings = true },
                                modifier = Modifier.testTag("top_settings_button"),
                            ) {
                                Icon(Icons.Rounded.Settings, contentDescription = "Settings & Release Notes", tint = TextSecondary)
                            }
                        },
                    )
                    HeaderOmnibarPill(
                        onClick = { showOmnibar = true },
                        modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 6.dp),
                    )
                    DiscordPresenceBar(
                        state = state,
                        onOpenMyStatusSheet = {
                            viewModel.refreshActivityStats()
                            showStatusPicker = true
                        },
                        onOpenOtherStatusSheet = { showMemberStatus = true },
                        modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                    )
                }
            },
            bottomBar = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    AnimatedVisibility(
                        visible = activeTab != RoomTab.RADIO && state.radioState.station != null,
                        enter = expandVertically(expandFrom = Alignment.Bottom) + fadeIn(),
                        exit = shrinkVertically(shrinkTowards = Alignment.Bottom) + fadeOut(),
                    ) {
                        MiniRadioPlayerBar(
                            radioState = state.radioState,
                            onAirSeconds = state.onAirSeconds,
                            onOpenRadio = { navigateToTab(RoomTab.RADIO) },
                            onTogglePlay = viewModel::toggleRadioPlayPause,
                            onToggleMute = viewModel::toggleRadioMute,
                            onClose = viewModel::stopRadio,
                        )
                    }
                    NavigationBar(
                        containerColor = CarbonCard,
                        tonalElevation = 0.dp,
                    ) {
                        tabs.forEach { tab ->
                            val selected = activeTab == tab
                            val showDot = (tab == RoomTab.RADIO && state.radioState.status == PlaybackStatus.PLAYING) ||
                                (tab == RoomTab.LOUNGE && state.roomState.partyMode) ||
                                (tab == RoomTab.CUNTYBETS && state.cuntyBets.liveMatchCount > 0) ||
                                (tab == RoomTab.AI_DOOM && (state.aiDoom.payload?.threat?.level ?: 4) <= 2)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab) },
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (showDot) {
                                                Badge(
                                                    containerColor = when (tab) {
                                                        RoomTab.RADIO, RoomTab.CUNTYBETS, RoomTab.AI_DOOM -> LiveRed
                                                        else -> PartyMagenta
                                                    },
                                                    modifier = Modifier.size(8.dp),
                                                )
                                            }
                                        },
                                    ) {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label,
                                        )
                                    }
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = when (tab) {
                                        RoomTab.RADIO, RoomTab.AI_DOOM -> LiveRed
                                        RoomTab.CUNTYBETS -> BeerAmber
                                        else -> StudioBlue
                                    },
                                    selectedTextColor = TextPrimary,
                                    indicatorColor = CarbonChip,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary,
                                ),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 0,
                key = { page -> tabs[page].name },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .testTag("main_screen_pager"),
            ) { page ->
                when (tabs[page]) {
                    RoomTab.HOME -> HomeScreen(
                        state = state,
                        onTogglePlayback = viewModel::toggleVideoPlayback,
                        onNextVideo = viewModel::playNextInQueue,
                        onSortChange = viewModel::setQueueSort,
                        onVote = viewModel::voteQueueItem,
                        onPlayItem = viewModel::playQueueItem,
                        onDeleteItem = viewModel::deleteQueueItem,
                        onAddQueueItem = viewModel::addQueueItem,
                        onOpenRadio = { navigateToTab(RoomTab.RADIO) },
                        onResyncVideo = viewModel::resyncVideoPlayback,
                        onVideoEnded = viewModel::onStageVideoEnded,
                        isPipSupported = isPipSupported,
                        onEnterPip = { mainActivity?.enterVideoPip() },
                        onVideoBoundsChanged = { rect -> videoBoundsRect = rect },
                        stageVideoContent = stageVideoContent,
                        soundboardState = soundboardState,
                        onTriggerBigDick = viewModel::triggerBigDick,
                        onTriggerImPissed = viewModel::triggerImPissed,
                        onTriggerGoodMorning = viewModel::triggerGoodMorning,
                    )
                    RoomTab.RADIO -> RadioScreen(
                        state = state,
                        onPlayStation = viewModel::playStation,
                        onTogglePlay = viewModel::toggleRadioPlayPause,
                        onSkip = viewModel::skipStation,
                        onShuffle = viewModel::shuffleStation,
                        onToggleMute = viewModel::toggleRadioMute,
                        onVolumeChange = viewModel::setRadioVolume,
                        onToggleFavorite = viewModel::toggleFavoriteStation,
                        onSetSleepTimer = viewModel::setSleepTimerMinutes,
                        onAddCustomStation = viewModel::addCustomStation,
                        onDeleteCustomStation = viewModel::deleteCustomStation,
                    )
                    RoomTab.CHAT -> ChatScreen(
                        state = state,
                        onSendChat = viewModel::sendChatMessage,
                    )
                    RoomTab.LOUNGE -> LoungeScreen(
                        state = state,
                        onAdjustDrinks = viewModel::adjustDrinks,
                        onAdjustWater = viewModel::adjustWater,
                        onToggleMeal = viewModel::toggleMeal,
                        onSaveSleep = viewModel::updateSleepTimes,
                    )
                    RoomTab.CUNTYBETS -> CuntyBetsScreen(
                        state = state,
                        onRefresh = viewModel::refreshCuntyBets,
                        onPlaceBet = viewModel::placeCuntyBet,
                        onCancelBet = viewModel::cancelCuntyBet,
                        onClaimBailout = viewModel::claimCuntyBailout,
                        onPostShout = viewModel::postCuntyShout,
                        onShareSlipToChat = viewModel::shareCuntyBetToChat,
                    )
                    RoomTab.AI_DOOM -> AiWorldDominationScreen(
                        state = state,
                        onRefresh = { force -> viewModel.refreshAiDoom(force = force) },
                        onShareToChat = viewModel::shareAiDoomToChat,
                    )
                }
            }
        }

        ReactionBurstOverlay(particles = state.reactionParticles, nowMs = state.nowMs)

        BeerCheerDialog(event = state.beerCheer, onDismiss = viewModel::dismissBeerCheer)

        if (showStatusPicker) {
            DiscordStatusPickerSheet(
                state = state,
                onSelectStatus = viewModel::startActivity,
                onClearStatus = viewModel::stopActivity,
                onOpenStats = { showStats = true },
                onOpenStatusManager = { showStatusManager = true },
                onDismiss = { showStatusPicker = false },
            )
        }
        LaunchedEffect(showMemberStatus, state.otherActiveSession) {
            if (showMemberStatus && state.otherActiveSession == null) {
                showMemberStatus = false
            }
        }
        if (showMemberStatus) {
            val otherUser = state.activeUser.other()
            val otherSession = state.otherActiveSession
            if (otherSession != null) {
                MemberStatusBottomSheet(
                    user = otherUser,
                    displayName = state.displayNameOf(otherUser),
                    session = otherSession,
                    catalog = state.allRoomStatuses,
                    nowMs = state.nowMs,
                    onDismiss = { showMemberStatus = false },
                )
            }
        }
        if (showStatusManager) {
            StatusManagerSheet(
                state = state,
                onAddStatus = viewModel::addRoomStatus,
                onUpdateStatus = viewModel::updateRoomStatus,
                onRemoveStatus = viewModel::removeRoomStatus,
                onRestoreStatus = viewModel::restoreRoomStatus,
                onDismiss = { showStatusManager = false },
            )
        }
        if (showStats) {
            StatsDialog(state = state, onDismiss = { showStats = false })
        }
        if (showSettings) {
            SettingsDialog(
                state = state,
                onReconnectBackend = viewModel::refreshNow,
                onGoogleAuthError = viewModel::onGoogleAuthError,
                onSignOut = {
                    showSettings = false
                    onRequestSignOut()
                },
                onDismiss = { showSettings = false },
                onOpenAppUpdates = {
                    showSettings = false
                    showUpdateDialog = true
                    if (!state.appUpdate.hasUpdate && state.appUpdate.status != AppUpdateStatus.CHECKING) {
                        viewModel.checkForAppUpdates(manual = true)
                    } else if (state.appUpdate.hasUpdate && !state.appUpdate.hasIncomingReleaseNotes) {
                        viewModel.refreshUpdateReleaseNotesIfMissing()
                    }
                },
                onOpenWebApp = { rawUrl ->
                    val safeUrl = SupabaseConfig.normalizeWebUrl(rawUrl)
                    if (safeUrl != null) {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)))
                        }.onFailure {
                            viewModel.onGoogleAuthError("Couldn't open $safeUrl in a browser.")
                        }
                    }
                },
                onOpenStatusManager = {
                    showSettings = false
                    showStatusManager = true
                },
            )
        }
        if (showUpdateDialog) {
            AppUpdateDialog(
                state = state.appUpdate,
                onCheckAgain = { viewModel.checkForAppUpdates(manual = true) },
                onDownloadAndInstall = viewModel::downloadAndInstallUpdate,
                onInstallNow = viewModel::installDownloadedUpdate,
                onOpenInstallSettings = {
                    unknownSourcesLauncher.launch(ApkInstaller.buildUnknownSourcesSettingsIntent(context))
                },
                onCancelDownload = viewModel::cancelUpdateDownload,
                onDismiss = { showUpdateDialog = false },
                onRefreshNotes = viewModel::refreshUpdateReleaseNotesIfMissing,
            )
        } else {
            state.appUpdate.postUpdateNotice?.let { notice ->
                WhatsNewDialog(
                    notice = notice,
                    onViewFullChangelog = {
                        viewModel.dismissPostUpdateNotice()
                        showUpdateDialog = true
                    },
                    onDismiss = viewModel::dismissPostUpdateNotice,
                )
            }
        }
        if (showNotifications) {
            NotificationsDialog(
                settings = state.notificationSettings,
                inbox = state.notificationInbox,
                backgroundStatus = state.backgroundSyncStatus,
                hasOsPermission = hasNotifPermission,
                nowMs = state.nowMs,
                onRequestPermission = requestNotifPermission,
                onOpenBatterySettings = { BackgroundSyncController.openBatteryOptimizationSettings(context) },
                onUpdateSettings = viewModel::updateNotificationSettings,
                onToggleKind = viewModel::toggleNotificationKind,
                onMuteForMinutes = viewModel::muteNotificationsForMinutes,
                onMarkAllRead = viewModel::markAllNotificationsRead,
                onClearInbox = viewModel::clearNotificationInbox,
                onSendTestAlert = viewModel::sendTestNotification,
                onDismiss = { showNotifications = false },
            )
        }
        if (showOmnibar) {
            OmnibarSearchOverlay(
                omnibarState = omnibarState,
                stations = state.allStations,
                activeStationId = state.radioState.station?.id,
                onQueryChange = { viewModel.updateOmnibarQuery(it, immediate = false) },
                onSubmitQuery = { viewModel.updateOmnibarQuery(it, immediate = true) },
                onPickSuggestion = { viewModel.updateOmnibarQuery(it, immediate = true) },
                onClear = viewModel::clearOmnibar,
                onPlayVideo = { title, url, thumb, videoId ->
                    viewModel.playOrQueueFromOmnibar(
                        title = title,
                        url = url,
                        thumbnailUrl = thumb,
                        videoId = videoId,
                        playNow = true,
                    )
                    showOmnibar = false
                    viewModel.clearOmnibar()
                    navigateToTab(RoomTab.HOME)
                },
                onQueueVideo = { title, url, thumb, videoId ->
                    viewModel.playOrQueueFromOmnibar(
                        title = title,
                        url = url,
                        thumbnailUrl = thumb,
                        videoId = videoId,
                        playNow = false,
                    )
                },
                onPlayStation = { station ->
                    viewModel.playStation(station)
                    showOmnibar = false
                    viewModel.clearOmnibar()
                },
                onSelectTab = { tabId ->
                    RoomTab.entries.find { it.name.equals(tabId, ignoreCase = true) }?.let {
                        navigateToTab(it)
                    }
                    showOmnibar = false
                    viewModel.clearOmnibar()
                },
                onClose = {
                    showOmnibar = false
                    viewModel.clearOmnibar()
                },
            )
        }
    }
}
