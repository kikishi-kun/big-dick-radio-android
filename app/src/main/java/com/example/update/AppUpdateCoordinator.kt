package com.example.update

import android.content.Context
import com.example.BuildConfig
import com.example.data.HttpAuthException
import com.example.notifications.BackgroundSyncController
import com.example.notifications.NotificationCenter
import com.example.notifications.NotificationKind
import com.example.notifications.RoomNotificationManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

/**
 * Process-wide coordinator for APK update checks, deduplicated push notifications,
 * authenticated downloads, and FileProvider installation handoff.
 */
object AppUpdateCoordinator {
    const val AUTO_CHECK_THROTTLE_MS = 2L * 60L * 1000L
    private const val PROGRESS_EMIT_MIN_BYTES = 64L * 1024L
    private const val PROGRESS_EMIT_MIN_INTERVAL_MS = 150L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var initialized = false
    @Volatile
    private var boundContext: Context? = null
    private lateinit var prefs: AppUpdatePrefs
    private var downloadJob: Job? = null

    private val _state = MutableStateFlow(AppUpdateUiState())
    val state: StateFlow<AppUpdateUiState> = _state.asStateFlow()

    private val _openDialogTrigger = MutableStateFlow(0L)
    val openDialogTrigger: StateFlow<Long> = _openDialogTrigger.asStateFlow()

    fun requestOpenUpdateDialog() {
        _openDialogTrigger.update { it + 1L }
    }

    fun ensureInitialized(context: Context) {
        val appCtx = context.applicationContext
        if (initialized && boundContext === appCtx) {
            val promoted = promotePendingInstallIfCompleted(appCtx)
            if (promoted) {
                refreshChangelogState(appCtx)
            }
            return
        }
        synchronized(this) {
            if (initialized && boundContext === appCtx) {
                val promoted = promotePendingInstallIfCompleted(appCtx)
                if (promoted) {
                    refreshChangelogState(appCtx)
                }
                return
            }
            boundContext = appCtx
            prefs = AppUpdatePrefs(appCtx)
            initialized = true
            val promoted = promotePendingInstallIfCompleted(appCtx)
            if (!promoted) {
                detectDirectAppUpdate(appCtx)
            }
            val fullHistory = AppChangelogRepository.loadFullHistory(appCtx, prefs)
            val postNotice = prefs.loadPendingPostUpdateNotice()
            val lastChecked = prefs.loadLastCheckedAtMs()
            if (!promoted) {
                val cached = prefs.loadCachedManifest()
                if (cached != null && AppUpdateVersionComparator.isUpdateAvailable(
                        manifest = cached,
                        installedVersionName = BuildConfig.VERSION_NAME,
                        installedBuildTimestampMs = BuildConfig.BUILD_TIMESTAMP_MS,
                        lastInstalledRemoteUpdatedAtMs = prefs.loadLastInstalledRemoteUpdatedAtMs(),
                        installedVersionCode = BuildConfig.VERSION_CODE,
                    )
                ) {
                    val existingApk = findMatchingDownloadedApk(appCtx, cached)
                    val hydrated = if (existingApk != null) {
                        enrichFromApkIfNeeded(cached, existingApk).also { updated ->
                            if (updated != cached) prefs.saveCachedManifest(updated)
                        }
                    } else {
                        cached
                    }
                    _state.value = AppUpdateUiState(
                        status = if (existingApk != null) AppUpdateStatus.READY_TO_INSTALL else AppUpdateStatus.UPDATE_AVAILABLE,
                        manifest = hydrated,
                        downloadedApkPath = existingApk?.absolutePath,
                        lastCheckedAtMs = lastChecked,
                        changelogHistory = fullHistory,
                        postUpdateNotice = postNotice,
                    )
                } else {
                    if (cached != null) {
                        prefs.saveCachedManifest(null)
                        ApkInstaller.cleanupCachedApks(appCtx)
                    }
                    _state.value = AppUpdateUiState(
                        lastCheckedAtMs = lastChecked,
                        changelogHistory = fullHistory,
                        postUpdateNotice = postNotice,
                    )
                }
            } else {
                _state.value = AppUpdateUiState(
                    status = AppUpdateStatus.UP_TO_DATE,
                    lastCheckedAtMs = lastChecked,
                    changelogHistory = fullHistory,
                    postUpdateNotice = postNotice,
                )
            }
        }
    }

    fun dismissPostUpdateNotice(context: Context) {
        val appCtx = context.applicationContext
        ensureInitialized(appCtx)
        prefs.savePendingPostUpdateNotice(null)
        _state.update { it.copy(postUpdateNotice = null) }
    }

    private fun refreshChangelogState(appCtx: Context) {
        val fullHistory = AppChangelogRepository.loadFullHistory(appCtx, prefs)
        val postNotice = prefs.loadPendingPostUpdateNotice()
        _state.update {
            it.copy(
                changelogHistory = fullHistory,
                postUpdateNotice = postNotice,
            )
        }
    }

    internal fun promotePendingInstallIfCompleted(
        appCtx: Context,
        installedVersionName: String = BuildConfig.VERSION_NAME,
        installedVersionCode: Int = BuildConfig.VERSION_CODE,
        installedBuildTimestampMs: Long = BuildConfig.BUILD_TIMESTAMP_MS,
    ): Boolean {
        val pending = prefs.loadPendingInstall() ?: return false
        val currentPkgUpdateTime = ApkInstaller.currentPackageLastUpdateTime(appCtx)
        val buildTimestampChanged = installedBuildTimestampMs != pending.buildTimestampMs
        val versionCodeIncreased = pending.previousVersionCode > 0 && installedVersionCode > pending.previousVersionCode
        val packageUpdated = pending.packageLastUpdateTimeMs > 0L &&
            currentPkgUpdateTime > pending.packageLastUpdateTimeMs
        if (!buildTimestampChanged && !versionCodeIncreased && !packageUpdated) return false

        if (pending.remoteUpdatedAtMs > 0L) {
            val nextRemoteMs = maxOf(prefs.loadLastInstalledRemoteUpdatedAtMs(), pending.remoteUpdatedAtMs)
            prefs.saveLastInstalledRemoteUpdatedAtMs(nextRemoteMs)
        }

        val pendingRemoteEntry = pending.changelog
            .takeIf { it.isNotEmpty() }
            ?.let { changes ->
                ChangelogEntry(
                    version = AppChangelogParser.normalizeVersion(installedVersionName)
                        .ifBlank { pending.targetVersion ?: installedVersionName },
                    versionCode = installedVersionCode.takeIf { it > 0 } ?: pending.targetVersionCode,
                    title = pending.releaseName,
                    changes = changes,
                    source = ChangelogSource.INSTALLED_HISTORY,
                )
            }

        val bundled = AppChangelogRepository.loadBundled(appCtx)
        val mergedHistory = AppChangelogParser.mergeEntries(
            bundled,
            prefs.loadChangelogHistory(),
            listOfNotNull(pendingRemoteEntry),
        )
        if (pendingRemoteEntry != null) {
            prefs.saveChangelogHistory(mergedHistory)
        }

        val prevVer = pending.previousVersion ?: prefs.loadLastSeenVersionName() ?: installedVersionName
        val prevCode = pending.previousVersionCode.takeIf { it > 0 } ?: prefs.loadLastSeenVersionCode()
        val noticeEntries = AppChangelogParser.entriesBetween(
            allEntries = mergedHistory,
            previousVersion = prevVer,
            previousVersionCode = prevCode,
            currentVersion = installedVersionName,
            currentVersionCode = installedVersionCode,
        ).ifEmpty { listOfNotNull(pendingRemoteEntry) }

        if (noticeEntries.isNotEmpty()) {
            prefs.savePendingPostUpdateNotice(
                PostUpdateNotice(
                    previousVersion = AppChangelogParser.normalizeVersion(prevVer).ifBlank { prevVer },
                    previousVersionCode = prevCode,
                    currentVersion = AppChangelogParser.normalizeVersion(installedVersionName).ifBlank { installedVersionName },
                    currentVersionCode = installedVersionCode,
                    entries = noticeEntries,
                )
            )
        }

        prefs.saveLastSeenVersion(installedVersionCode, installedVersionName)
        prefs.clearPendingInstall()
        prefs.saveCachedManifest(null)
        ApkInstaller.cleanupCachedApks(appCtx)
        _state.update {
            it.copy(
                status = AppUpdateStatus.UP_TO_DATE,
                manifest = null,
                downloadedApkPath = null,
                downloadBytesRead = 0L,
                downloadTotalBytes = 0L,
                errorMessage = null,
                changelogHistory = mergedHistory,
                postUpdateNotice = prefs.loadPendingPostUpdateNotice(),
            )
        }
        return true
    }

    internal fun detectDirectAppUpdate(
        appCtx: Context,
        installedVersionName: String = BuildConfig.VERSION_NAME,
        installedVersionCode: Int = BuildConfig.VERSION_CODE,
    ): PostUpdateNotice? {
        val lastCode = prefs.loadLastSeenVersionCode()
        val lastName = prefs.loadLastSeenVersionName()
        if (lastCode <= 0 && lastName.isNullOrBlank()) {
            prefs.saveLastSeenVersion(installedVersionCode, installedVersionName)
            return null
        }

        val normInstalled = AppChangelogParser.normalizeVersion(installedVersionName)
        val normLast = AppChangelogParser.normalizeVersion(lastName)
        val upgradedByCode = installedVersionCode > lastCode
        val upgradedByName = normLast.isNotBlank() && normInstalled.isNotBlank() && normInstalled != normLast
        if (!upgradedByCode && !upgradedByName) {
            return null
        }

        val fullHistory = AppChangelogRepository.loadFullHistory(appCtx, prefs)
        val entries = AppChangelogParser.entriesBetween(
            allEntries = fullHistory,
            previousVersion = normLast.ifBlank { lastName.orEmpty() },
            previousVersionCode = lastCode,
            currentVersion = normInstalled.ifBlank { installedVersionName },
            currentVersionCode = installedVersionCode,
        )
        prefs.saveLastSeenVersion(installedVersionCode, installedVersionName)
        if (entries.isEmpty()) return null

        val notice = PostUpdateNotice(
            previousVersion = normLast.ifBlank { lastName ?: installedVersionName },
            previousVersionCode = lastCode,
            currentVersion = normInstalled.ifBlank { installedVersionName },
            currentVersionCode = installedVersionCode,
            entries = entries,
        )
        prefs.savePendingPostUpdateNotice(notice)
        return notice
    }

    fun retryPendingUpdateNotification(context: Context) {
        val appCtx = context.applicationContext
        ensureInitialized(appCtx)
        if (!BackgroundSyncController.isSignedInAndApproved(appCtx)) return
        val current = _state.value
        val manifest = current.manifest ?: return
        if (!current.hasUpdate) return
        maybeNotifyUpdateAvailable(appCtx, manifest)
    }

    private fun maybeNotifyUpdateAvailable(appCtx: Context, manifest: ApkUpdateManifest): Boolean {
        if (manifest.fingerprint == prefs.loadLastNotifiedFingerprint()) return false
        NotificationCenter.ensureInitialized(appCtx)
        if (!RoomNotificationManager.hasNotificationPermission(appCtx)) return false
        val settings = NotificationCenter.settings.value
        if (!settings.masterEnabled ||
            settings.isMutedNow() ||
            !settings.isKindEnabled(NotificationKind.APP_UPDATES) ||
            settings.isQuietHourNow()
        ) {
            return false
        }
        val sizePart = manifest.formattedSize()?.let { " · $it" }.orEmpty()
        val sizeBadge = manifest.formattedSize()?.let { " ($it)" }.orEmpty()
        val firstChange = manifest.displayChanges().firstOrNull { !AppChangelogParser.isGenericPlaceholder(it) }
        val body = if (!firstChange.isNullOrBlank()) {
            "$firstChange$sizeBadge"
        } else {
            "${manifest.releaseName?.takeIf { it.isNotBlank() } ?: manifest.filename}$sizePart — tap to view changelog & install."
        }
        val posted = NotificationCenter.dispatchAlert(
            context = appCtx,
            kind = NotificationKind.APP_UPDATES,
            title = "Update available: ${manifest.displayVersionOrRelease()}",
            body = body,
            dedupKey = "app_update:${manifest.fingerprint}",
            isOwnAction = false,
        )
        if (posted) {
            prefs.saveLastNotifiedFingerprint(manifest.fingerprint)
        }
        return posted
    }

    suspend fun refreshReleaseNotesIfMissing(context: Context): Result<Boolean> {
        val appCtx = context.applicationContext
        ensureInitialized(appCtx)
        val current = _state.value
        if (!current.hasUpdate || current.hasIncomingReleaseNotes || current.isRefreshingReleaseNotes) {
            return Result.success(current.hasUpdate)
        }
        val manifest = current.manifest ?: return Result.success(false)
        val existingApk = current.downloadedApkPath?.let { File(it) }?.takeIf { it.exists() }
            ?: findMatchingDownloadedApk(appCtx, manifest)
        if (existingApk != null) {
            val fromApk = enrichFromApkIfNeeded(manifest, existingApk)
            if (fromApk.hasSpecificReleaseNotes()) {
                prefs.saveCachedManifest(fromApk)
                _state.update { it.copy(manifest = fromApk, downloadedApkPath = existingApk.absolutePath) }
                return Result.success(true)
            }
        }
        return checkForUpdates(
            context = appCtx,
            force = true,
            allowNotification = false,
            preserveExistingOnError = true,
        )
    }

    suspend fun checkForUpdates(
        context: Context,
        force: Boolean = false,
        allowNotification: Boolean = true,
        preserveExistingOnError: Boolean = false,
    ): Result<Boolean> {
        val appCtx = context.applicationContext
        ensureInitialized(appCtx)
        if (!BackgroundSyncController.isSignedInAndApproved(appCtx)) {
            return Result.success(false)
        }
        if (downloadJob?.isActive == true) {
            return Result.success(true)
        }

        val now = System.currentTimeMillis()
        val lastChecked = prefs.loadLastCheckedAtMs()
        if (!force && lastChecked != null && now - lastChecked < AUTO_CHECK_THROTTLE_MS) {
            return Result.success(_state.value.hasUpdate)
        }

        val previousState = _state.value
        val silentRefresh = preserveExistingOnError && previousState.hasUpdate
        val shouldShowChecking = !silentRefresh && (force || previousState.status in setOf(
            AppUpdateStatus.IDLE,
            AppUpdateStatus.UP_TO_DATE,
            AppUpdateStatus.ERROR,
        ))
        if (shouldShowChecking) {
            _state.update { it.copy(status = AppUpdateStatus.CHECKING, errorMessage = null) }
        } else if (silentRefresh) {
            _state.update { it.copy(isRefreshingReleaseNotes = true) }
        }

        val result = AppUpdateClient.fetchManifest(appCtx)
        return result.fold(
            onSuccess = { fetchedManifest ->
                val checkedAt = System.currentTimeMillis()
                prefs.saveLastCheckedAtMs(checkedAt)
                val available = AppUpdateVersionComparator.isUpdateAvailable(
                    manifest = fetchedManifest,
                    installedVersionName = BuildConfig.VERSION_NAME,
                    installedBuildTimestampMs = BuildConfig.BUILD_TIMESTAMP_MS,
                    lastInstalledRemoteUpdatedAtMs = prefs.loadLastInstalledRemoteUpdatedAtMs(),
                    installedVersionCode = BuildConfig.VERSION_CODE,
                )
                if (available) {
                    val prevManifest = previousState.manifest
                    val sameUpdate = prevManifest != null && prevManifest.fingerprint == fetchedManifest.fingerprint
                    val mergedManifest = if (sameUpdate && prevManifest.hasSpecificReleaseNotes() && !fetchedManifest.hasSpecificReleaseNotes()) {
                        fetchedManifest.enrichWith(
                            rawNotes = prevManifest.releaseNotes,
                            directChanges = prevManifest.changelog,
                            entries = prevManifest.changelogEntries,
                        )
                    } else {
                        fetchedManifest
                    }
                    val existingApk = findMatchingDownloadedApk(appCtx, mergedManifest)
                    val finalManifest = if (existingApk != null) {
                        enrichFromApkIfNeeded(mergedManifest, existingApk)
                    } else {
                        mergedManifest
                    }
                    prefs.saveCachedManifest(finalManifest)
                    val nextStatus = when {
                        existingApk != null && ApkInstaller.canRequestPackageInstalls(appCtx) ->
                            AppUpdateStatus.READY_TO_INSTALL
                        existingApk != null -> AppUpdateStatus.NEEDS_INSTALL_PERMISSION
                        else -> AppUpdateStatus.UPDATE_AVAILABLE
                    }
                    _state.update {
                        it.copy(
                            status = nextStatus,
                            manifest = finalManifest,
                            downloadedApkPath = existingApk?.absolutePath,
                            lastCheckedAtMs = checkedAt,
                            errorMessage = null,
                            isRefreshingReleaseNotes = false,
                        )
                    }
                    if (allowNotification) {
                        maybeNotifyUpdateAvailable(appCtx, finalManifest)
                    }
                } else {
                    prefs.saveCachedManifest(null)
                    ApkInstaller.cleanupCachedApks(appCtx)
                    val remoteInstalledEntry = fetchedManifest.toChangelogEntry(ChangelogSource.INSTALLED_HISTORY)
                    val remoteMatchesInstalled = remoteInstalledEntry != null && (
                        remoteInstalledEntry.normalizedVersion == AppChangelogParser.normalizeVersion(BuildConfig.VERSION_NAME) ||
                            (remoteInstalledEntry.versionCode != null && remoteInstalledEntry.versionCode == BuildConfig.VERSION_CODE)
                        )
                    val updatedHistory = if (remoteMatchesInstalled) {
                        val merged = AppChangelogParser.mergeEntries(
                            AppChangelogRepository.loadBundled(appCtx),
                            prefs.loadChangelogHistory(),
                            listOfNotNull(remoteInstalledEntry),
                        )
                        prefs.saveChangelogHistory(merged)
                        merged
                    } else {
                        AppChangelogRepository.loadFullHistory(appCtx, prefs)
                    }
                    _state.update {
                        it.copy(
                            status = AppUpdateStatus.UP_TO_DATE,
                            manifest = null,
                            downloadedApkPath = null,
                            downloadBytesRead = 0L,
                            downloadTotalBytes = 0L,
                            lastCheckedAtMs = checkedAt,
                            errorMessage = null,
                            changelogHistory = updatedHistory,
                            isRefreshingReleaseNotes = false,
                        )
                    }
                }
                Result.success(available)
            },
            onFailure = { err ->
                if (err is CancellationException) throw err
                val friendlyError = when {
                    err is HttpAuthException -> "Sign in again to check for updates."
                    !err.message.isNullOrBlank() -> "Update check failed: ${err.message}"
                    else -> "Could not reach update server."
                }
                if (silentRefresh) {
                    _state.update { it.copy(isRefreshingReleaseNotes = false) }
                } else if (force) {
                    _state.update {
                        it.copy(
                            status = AppUpdateStatus.ERROR,
                            errorMessage = friendlyError,
                            isRefreshingReleaseNotes = false,
                        )
                    }
                } else {
                    _state.value = previousState.copy(isRefreshingReleaseNotes = false)
                }
                Result.failure(err)
            },
        )
    }

    fun startDownloadAndInstall(context: Context) {
        val appCtx = context.applicationContext
        ensureInitialized(appCtx)
        val manifest = _state.value.manifest ?: return
        if (downloadJob?.isActive == true) return

        val totalHint = manifest.sizeBytes ?: 0L
        _state.update {
            it.copy(
                status = AppUpdateStatus.DOWNLOADING,
                downloadBytesRead = 0L,
                downloadTotalBytes = totalHint,
                errorMessage = null,
            )
        }

        downloadJob = scope.launch {
            var lastEmitBytes = 0L
            var lastEmitTimeMs = 0L
            val result = AppUpdateClient.downloadApk(
                context = appCtx,
                manifest = manifest,
            ) { bytesRead, totalBytes ->
                val now = System.currentTimeMillis()
                val reachedEnd = totalBytes > 0L && bytesRead >= totalBytes
                if (reachedEnd ||
                    bytesRead - lastEmitBytes >= PROGRESS_EMIT_MIN_BYTES ||
                    now - lastEmitTimeMs >= PROGRESS_EMIT_MIN_INTERVAL_MS
                ) {
                    lastEmitBytes = bytesRead
                    lastEmitTimeMs = now
                    _state.update {
                        it.copy(
                            status = AppUpdateStatus.DOWNLOADING,
                            downloadBytesRead = bytesRead,
                            downloadTotalBytes = totalBytes,
                        )
                    }
                }
            }

            result.fold(
                onSuccess = { apkFile ->
                    val enrichedManifest = enrichFromApkIfNeeded(manifest, apkFile)
                    if (enrichedManifest != manifest) {
                        prefs.saveCachedManifest(enrichedManifest)
                        _state.update { it.copy(manifest = enrichedManifest) }
                    }
                    if (ApkInstaller.canRequestPackageInstalls(appCtx)) {
                        recordPendingAndLaunch(appCtx, enrichedManifest, apkFile)
                    } else {
                        _state.update {
                            it.copy(
                                status = AppUpdateStatus.NEEDS_INSTALL_PERMISSION,
                                manifest = enrichedManifest,
                                downloadedApkPath = apkFile.absolutePath,
                                downloadBytesRead = apkFile.length(),
                                downloadTotalBytes = maxOf(it.downloadTotalBytes, apkFile.length()),
                                errorMessage = null,
                            )
                        }
                    }
                },
                onFailure = { err ->
                    if (err is CancellationException) {
                        _state.update {
                            it.copy(
                                status = if (it.manifest != null) AppUpdateStatus.UPDATE_AVAILABLE else AppUpdateStatus.IDLE,
                                downloadBytesRead = 0L,
                                downloadTotalBytes = 0L,
                                errorMessage = null,
                            )
                        }
                    } else {
                        val friendly = when {
                            err is HttpAuthException -> "Session expired — please sign in again to download."
                            !err.message.isNullOrBlank() -> "Download failed: ${err.message}"
                            else -> "Download failed. Please try again."
                        }
                        _state.update {
                            it.copy(
                                status = AppUpdateStatus.ERROR,
                                errorMessage = friendly,
                            )
                        }
                    }
                },
            )
        }
    }

    fun cancelDownload(context: Context) {
        val appCtx = context.applicationContext
        downloadJob?.cancel()
        downloadJob = null
        ApkInstaller.cleanupTempFiles(appCtx)
        _state.update {
            it.copy(
                status = if (it.manifest != null) AppUpdateStatus.UPDATE_AVAILABLE else AppUpdateStatus.IDLE,
                downloadBytesRead = 0L,
                downloadTotalBytes = 0L,
                errorMessage = null,
            )
        }
    }

    fun installDownloadedApk(context: Context) {
        val appCtx = context.applicationContext
        ensureInitialized(appCtx)
        val manifest = _state.value.manifest ?: return
        val path = _state.value.downloadedApkPath
        val apkFile = path?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
        if (apkFile == null) {
            startDownloadAndInstall(appCtx)
            return
        }
        if (!ApkInstaller.canRequestPackageInstalls(appCtx)) {
            _state.update {
                it.copy(
                    status = AppUpdateStatus.NEEDS_INSTALL_PERMISSION,
                    downloadedApkPath = apkFile.absolutePath,
                    errorMessage = null,
                )
            }
            return
        }
        recordPendingAndLaunch(appCtx, manifest, apkFile)
    }

    fun onInstallPermissionCheck(context: Context) {
        val appCtx = context.applicationContext
        ensureInitialized(appCtx)
        if (_state.value.status == AppUpdateStatus.NEEDS_INSTALL_PERMISSION &&
            ApkInstaller.canRequestPackageInstalls(appCtx)
        ) {
            installDownloadedApk(appCtx)
        }
    }

    fun resetSession(context: Context) {
        val appCtx = context.applicationContext
        downloadJob?.cancel()
        downloadJob = null
        ensureInitialized(appCtx)
        prefs.clearSession()
        ApkInstaller.cleanupCachedApks(appCtx)
        _state.value = AppUpdateUiState(
            changelogHistory = AppChangelogRepository.loadFullHistory(appCtx, prefs),
            postUpdateNotice = prefs.loadPendingPostUpdateNotice(),
        )
    }

    private fun recordPendingAndLaunch(appCtx: Context, manifest: ApkUpdateManifest, apkFile: File) {
        prefs.savePendingInstall(
            remoteUpdatedAtMs = manifest.updatedAtMs ?: 0L,
            buildTimestampMs = BuildConfig.BUILD_TIMESTAMP_MS,
            packageLastUpdateTimeMs = ApkInstaller.currentPackageLastUpdateTime(appCtx),
            previousVersion = BuildConfig.VERSION_NAME,
            previousVersionCode = BuildConfig.VERSION_CODE,
            targetVersion = manifest.parsedVersion?.toString() ?: manifest.displayVersionOrRelease(),
            targetVersionCode = manifest.parsedBuildCode,
            releaseName = manifest.releaseName,
            changelog = manifest.displayChanges(),
        )
        _state.update {
            it.copy(
                status = AppUpdateStatus.READY_TO_INSTALL,
                downloadedApkPath = apkFile.absolutePath,
                downloadBytesRead = apkFile.length(),
                downloadTotalBytes = maxOf(it.downloadTotalBytes, apkFile.length()),
                errorMessage = null,
            )
        }
        ApkInstaller.launchInstall(appCtx, apkFile).onFailure { err ->
            _state.update {
                it.copy(
                    status = AppUpdateStatus.ERROR,
                    errorMessage = err.message ?: "Unable to launch package installer.",
                )
            }
        }
    }

    internal fun enrichFromApkIfNeeded(manifest: ApkUpdateManifest, apkFile: File): ApkUpdateManifest {
        if (manifest.hasSpecificReleaseNotes()) return manifest
        val apkEntries = AppUpdateClient.readChangelogFromApk(apkFile)
        if (apkEntries.isEmpty()) return manifest
        val matched = AppChangelogParser.findMatchingEntry(
            entries = apkEntries,
            version = manifest.parsedVersion?.toString() ?: manifest.tagName ?: manifest.releaseName,
            versionCode = manifest.parsedBuildCode,
        ) ?: apkEntries.firstOrNull { AppChangelogParser.hasSpecificChanges(it.changes) }
            ?: return manifest
        return manifest.enrichWith(
            directChanges = matched.changes,
            entries = listOf(matched),
        )
    }

    private fun findMatchingDownloadedApk(appCtx: Context, manifest: ApkUpdateManifest): File? {
        val candidate = File(ApkInstaller.updatesDir(appCtx), AppUpdateClient.sanitizeApkFilename(manifest.filename))
        if (!candidate.exists() || candidate.length() <= 0L) return null
        val expectedSize = manifest.sizeBytes
        if (expectedSize != null && expectedSize > 0L && candidate.length() != expectedSize) {
            return null
        }
        return candidate
    }
}
