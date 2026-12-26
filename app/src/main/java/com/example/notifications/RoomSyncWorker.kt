package com.example.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.auth.SupabaseAuthManager
import com.example.data.HttpAuthException
import com.example.data.SupabaseClient
import com.example.data.SupabaseConfig
import com.example.update.AppUpdateCoordinator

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
        val session = SupabaseAuthManager.currentSession(ctx) ?: return Result.success()
        if (!SupabaseConfig.isConfigured) return Result.success()

        // Skip duplicate poll if the UI is actively open in the foreground
        if (NotificationCenter.isAppForeground.value) {
            return Result.success()
        }

        val pullResult = SupabaseClient.pullRoomSnapshot(ctx)
        return pullResult.fold(
            onSuccess = { snapshot ->
                if (!SupabaseClient.isAuthorizedMe(snapshot.me, session.userId)) {
                    NotificationCenter.resetSession(ctx, clearInbox = true)
                    BackgroundSyncController.stopAll(ctx)
                    return@fold Result.success()
                }
                NotificationCenter.processSnapshotForAlerts(ctx, snapshot, session.userId)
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
