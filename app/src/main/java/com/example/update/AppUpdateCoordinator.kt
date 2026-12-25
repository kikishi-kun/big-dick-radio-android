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
        if (initialized) {
            promotePendingInstallIfCompleted(appCtx)
            return
        }
        synchronized(this) {
            if (initialized) {
                promotePendingInstallIfCompleted(appCtx)
                return
            }
            prefs = AppUpdatePrefs(appCtx)
            initialized = true
            val promoted = promotePendingInstallIfCompleted(appCtx)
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
                    _state.value = AppUpdateUiState(
                        status = if (existingApk != null) AppUpdateStatus.READY_TO_INSTALL else AppUpdateStatus.UPDATE_AVAILABLE,
                        manifest = cached,
                        downloadedApkPath = existingApk?.absolutePath,
                        lastCheckedAtMs = lastChecked,
                    )
                } else {
                    if (cached != null) {
                        prefs.saveCachedManifest(null)
                        ApkInstaller.cleanupCachedApks(appCtx)
                    }
                    _state.value = AppUpdateUiState(lastCheckedAtMs = lastChecked)
                }
            } else {
                _state.value = AppUpdateUiState(
                    status = AppUpdateStatus.UP_TO_DATE,
                    lastCheckedAtMs = lastChecked,
                )
            }
        }
    }

    private fun promotePendingInstallIfCompleted(appCtx: Context): Boolean {
        val pending = prefs.loadPendingInstall() ?: return false
        val currentPkgUpdateTime = ApkInstaller.currentPackageLastUpdateTime(appCtx)
        val buildTimestampChanged = BuildConfig.BUILD_TIMESTAMP_MS != pending.buildTimestampMs
        val packageUpdated = pending.packageLastUpdateTimeMs > 0L &&
            currentPkgUpdateTime > pending.packageLastUpdateTimeMs
        if (!buildTimestampChanged && !packageUpdated) return false

        if (pending.remoteUpdatedAtMs > 0L) {
            val nextRemoteMs = maxOf(prefs.loadLastInstalledRemoteUpdatedAtMs(), pending.remoteUpdatedAtMs)
            prefs.saveLastInstalledRemoteUpdatedAtMs(nextRemoteMs)
        }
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
            )
        }
        return true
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
        val body = "${manifest.releaseName?.takeIf { it.isNotBlank() } ?: manifest.filename}$sizePart — tap to download & install."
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

    suspend fun checkForUpdates(
        context: Context,
        force: Boolean = false,
        allowNotification: Boolean = true,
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
        val shouldShowChecking = force || previousState.status in setOf(
            AppUpdateStatus.IDLE,
            AppUpdateStatus.UP_TO_DATE,
            AppUpdateStatus.ERROR,
        )
        if (shouldShowChecking) {
            _state.update { it.copy(status = AppUpdateStatus.CHECKING, errorMessage = null) }
        }

        val result = AppUpdateClient.fetchManifest()
        return result.fold(
            onSuccess = { manifest ->
                val checkedAt = System.currentTimeMillis()
                prefs.saveLastCheckedAtMs(checkedAt)
                val available = AppUpdateVersionComparator.isUpdateAvailable(
                    manifest = manifest,
                    installedVersionName = BuildConfig.VERSION_NAME,
                    installedBuildTimestampMs = BuildConfig.BUILD_TIMESTAMP_MS,
                    lastInstalledRemoteUpdatedAtMs = prefs.loadLastInstalledRemoteUpdatedAtMs(),
                    installedVersionCode = BuildConfig.VERSION_CODE,
                )
                if (available) {
                    prefs.saveCachedManifest(manifest)
                    val existingApk = findMatchingDownloadedApk(appCtx, manifest)
                    val nextStatus = when {
                        existingApk != null && ApkInstaller.canRequestPackageInstalls(appCtx) ->
                            AppUpdateStatus.READY_TO_INSTALL
                        existingApk != null -> AppUpdateStatus.NEEDS_INSTALL_PERMISSION
                        else -> AppUpdateStatus.UPDATE_AVAILABLE
                    }
                    _state.update {
                        it.copy(
                            status = nextStatus,
                            manifest = manifest,
                            downloadedApkPath = existingApk?.absolutePath,
                            lastCheckedAtMs = checkedAt,
                            errorMessage = null,
                        )
                    }
                    if (allowNotification) {
                        maybeNotifyUpdateAvailable(appCtx, manifest)
                    }
                } else {
                    prefs.saveCachedManifest(null)
                    ApkInstaller.cleanupCachedApks(appCtx)
                    _state.update {
                        it.copy(
                            status = AppUpdateStatus.UP_TO_DATE,
                            manifest = null,
                            downloadedApkPath = null,
                            downloadBytesRead = 0L,
                            downloadTotalBytes = 0L,
                            lastCheckedAtMs = checkedAt,
                            errorMessage = null,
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
                if (force) {
                    _state.update {
                        it.copy(
                            status = AppUpdateStatus.ERROR,
                            errorMessage = friendlyError,
                        )
                    }
                } else {
                    _state.value = previousState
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
                    if (ApkInstaller.canRequestPackageInstalls(appCtx)) {
                        recordPendingAndLaunch(appCtx, manifest, apkFile)
                    } else {
                        _state.update {
                            it.copy(
                                status = AppUpdateStatus.NEEDS_INSTALL_PERMISSION,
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
        _state.value = AppUpdateUiState()
    }

    private fun recordPendingAndLaunch(appCtx: Context, manifest: ApkUpdateManifest, apkFile: File) {
        prefs.savePendingInstall(
            remoteUpdatedAtMs = manifest.updatedAtMs ?: 0L,
            buildTimestampMs = BuildConfig.BUILD_TIMESTAMP_MS,
            packageLastUpdateTimeMs = ApkInstaller.currentPackageLastUpdateTime(appCtx),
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
