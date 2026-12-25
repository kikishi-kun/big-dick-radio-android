package com.example.update

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.HttpAuthException
import com.example.notifications.BackgroundSyncController
import com.example.notifications.NotificationCenter
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

/**
 * Periodic WorkManager job that checks for new APK builds every 6 hours while signed in
 * and posts a deduplicated push notification when an update is available.
 */
class AppUpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        NotificationCenter.ensureInitialized(ctx)
        AppUpdateCoordinator.ensureInitialized(ctx)

        if (!BackgroundSyncController.isSignedInAndApproved(ctx)) {
            return Result.success()
        }
        if (runCatching { Firebase.auth.currentUser }.getOrNull() == null) {
            return Result.success()
        }

        val checkResult = AppUpdateCoordinator.checkForUpdates(
            context = ctx,
            force = true,
            allowNotification = true,
        )
        return checkResult.fold(
            onSuccess = { Result.success() },
            onFailure = { err ->
                if (err is HttpAuthException) {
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
