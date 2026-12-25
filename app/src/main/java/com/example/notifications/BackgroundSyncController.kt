package com.example.notifications

import android.app.ForegroundServiceStartNotAllowedException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.auth.isValidGoogleUser
import com.example.data.CloudSqlApiClient
import com.example.update.AppUpdateScheduler
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.messaging.FirebaseMessaging
import java.util.concurrent.TimeUnit

object BackgroundSyncController {
    private const val PERIODIC_WORK_NAME = "studio_room_sync_periodic"
    private const val IMMEDIATE_WORK_NAME = "studio_room_sync_immediate"

    fun isSignedInAndApproved(context: Context): Boolean {
        NotificationCenter.ensureInitialized(context)
        val user = runCatching { Firebase.auth.currentUser }.getOrNull() ?: return false
        return user.isValidGoogleUser() && NotificationCenter.isUidApproved(context, user.uid)
    }

    fun shouldRunBackground(context: Context): Boolean {
        NotificationCenter.ensureInitialized(context)
        val settings = NotificationCenter.settings.value
        return isSignedInAndApproved(context) &&
            CloudSqlApiClient.isConfigured &&
            settings.masterEnabled &&
            settings.backgroundEnabled &&
            RoomNotificationManager.hasNotificationPermission(context)
    }

    fun sync(context: Context, allowStartService: Boolean = true) {
        val appCtx = context.applicationContext
        NotificationCenter.ensureInitialized(appCtx)
        val settings = NotificationCenter.settings.value

        if (!isSignedInAndApproved(appCtx)) {
            stopAll(appCtx)
            return
        }

        AppUpdateScheduler.schedulePeriodic(appCtx)

        if (!CloudSqlApiClient.isConfigured || !settings.masterEnabled || !settings.backgroundEnabled) {
            stopRoomSyncOnly(appCtx)
            return
        }

        // Always keep WorkManager periodic fallback scheduled while enabled & signed in
        schedulePeriodicWorker(appCtx)

        if (!RoomNotificationManager.hasNotificationPermission(appCtx)) {
            stopServiceOnly(appCtx)
            NotificationCenter.updateBackgroundStatus(
                mode = BackgroundMonitorMode.WORKMANAGER_ONLY,
                detail = "Allow notification permission for instant background alerts",
            )
            return
        }

        if (allowStartService) {
            val started = startMonitorServiceSafely(appCtx)
            if (!started) {
                NotificationCenter.updateBackgroundStatus(
                    mode = BackgroundMonitorMode.WORKMANAGER_ONLY,
                    detail = "Scheduled periodic background checks (15 min)",
                )
            }
        }
    }

    fun schedulePeriodicWorker(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<RoomSyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()
        runCatching {
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }

    fun enqueueImmediateSync(context: Context, delaySeconds: Long = 5L) {
        if (!shouldRunBackground(context)) return
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<RoomSyncWorker>()
            .setConstraints(constraints)
            .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
            .build()
        runCatching {
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }
    }

    fun startMonitorServiceSafely(context: Context): Boolean {
        val intent = Intent(context.applicationContext, RoomMonitorService::class.java).apply {
            action = RoomMonitorService.ACTION_START
        }
        return try {
            ContextCompat.startForegroundService(context.applicationContext, intent)
            true
        } catch (e: Exception) {
            val isRestricted = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                e is ForegroundServiceStartNotAllowedException
            if (isRestricted || e is SecurityException || e is IllegalStateException) {
                enqueueImmediateSync(context.applicationContext, delaySeconds = 10L)
            }
            false
        }
    }

    fun stopServiceOnly(context: Context) {
        val intent = Intent(context.applicationContext, RoomMonitorService::class.java).apply {
            action = RoomMonitorService.ACTION_STOP
        }
        runCatching { context.applicationContext.stopService(intent) }
    }

    private fun stopRoomSyncOnly(context: Context) {
        val appCtx = context.applicationContext
        stopServiceOnly(appCtx)
        runCatching {
            WorkManager.getInstance(appCtx).cancelUniqueWork(PERIODIC_WORK_NAME)
            WorkManager.getInstance(appCtx).cancelUniqueWork(IMMEDIATE_WORK_NAME)
        }
        NotificationCenter.updateBackgroundStatus(
            mode = BackgroundMonitorMode.STOPPED,
            detail = "Background alerts paused",
        )
    }

    fun stopAll(context: Context) {
        val appCtx = context.applicationContext
        stopRoomSyncOnly(appCtx)
        AppUpdateScheduler.cancel(appCtx)
    }

    fun refreshFcmToken(context: Context) {
        val appCtx = context.applicationContext
        runCatching {
            FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                if (!token.isNullOrBlank()) {
                    NotificationCenter.saveAndRegisterFcmToken(appCtx, token)
                }
            }
        }
    }

    fun openBatteryOptimizationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val opened = runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        if (!opened) {
            val fallback = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(fallback) }
        }
    }
}
