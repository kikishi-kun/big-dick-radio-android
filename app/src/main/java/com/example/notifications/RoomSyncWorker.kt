package com.example.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.CloudSqlApiClient
import com.example.data.HttpAuthException
import com.example.update.AppUpdateCoordinator
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

/**
 * Periodic & catch-up WorkManager fallback that checks the room snapshot even if the OS
 * killed the foreground service or restarted the device.
 */
class RoomSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        NotificationCenter.ensureInitialized(ctx)

        if (!BackgroundSyncController.shouldRunBackground(ctx)) {
            return Result.success()
        }
        val firebaseUser = runCatching { Firebase.auth.currentUser }.getOrNull()
            ?: return Result.success()
        if (!CloudSqlApiClient.isConfigured) return Result.success()

        // Skip duplicate poll if the UI is actively open in the foreground
        if (NotificationCenter.isAppForeground.value) {
            return Result.success()
        }

        val pullResult = CloudSqlApiClient.pullRoomSnapshot()
        return pullResult.fold(
            onSuccess = { snapshot ->
                if (!CloudSqlApiClient.isAuthorizedMe(snapshot.me, firebaseUser.uid)) {
                    NotificationCenter.resetSession(ctx, clearInbox = true)
                    BackgroundSyncController.stopAll(ctx)
                    return@fold Result.success()
                }
                NotificationCenter.processSnapshotForAlerts(ctx, snapshot, firebaseUser.uid)
                AppUpdateCoordinator.checkForUpdates(ctx, force = false, allowNotification = true)
                val curMode = NotificationCenter.backgroundStatus.value.mode
                if (curMode == BackgroundMonitorMode.STOPPED || curMode == BackgroundMonitorMode.WORKMANAGER_ONLY) {
                    NotificationCenter.updateBackgroundStatus(
                        mode = BackgroundMonitorMode.WORKMANAGER_ONLY,
                        detail = "Background checks active (periodic)",
                        lastCheckMs = System.currentTimeMillis(),
                    )
                } else {
                    NotificationCenter.updateBackgroundStatus(
                        mode = curMode,
                        detail = NotificationCenter.backgroundStatus.value.detail,
                        lastCheckMs = System.currentTimeMillis(),
                    )
                }
                Result.success()
            },
            onFailure = { err ->
                if (err is HttpAuthException) {
                    NotificationCenter.resetSession(ctx, clearInbox = true)
                    BackgroundSyncController.stopAll(ctx)
                    Result.success()
                } else if (runAttemptCount < 2) {
                    Result.retry()
                } else {
                    Result.success()
                }
            },
        )
    }
}
