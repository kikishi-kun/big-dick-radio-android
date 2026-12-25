package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.update.AppUpdateCoordinator
import com.example.update.AppUpdateScheduler

/**
 * Resumes background room notification checks after device reboot or app update.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        val appCtx = context.applicationContext
        NotificationCenter.ensureInitialized(appCtx)
        if (action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            AppUpdateCoordinator.ensureInitialized(appCtx)
        }
        if (BackgroundSyncController.isSignedInAndApproved(appCtx)) {
            AppUpdateScheduler.schedulePeriodic(appCtx)
        }
        if (!BackgroundSyncController.shouldRunBackground(appCtx)) return

        // WorkManager is always safe to schedule from BOOT_COMPLETED; attempt FGS cleanly too.
        BackgroundSyncController.schedulePeriodicWorker(appCtx)
        BackgroundSyncController.enqueueImmediateSync(appCtx, delaySeconds = 15L)
        BackgroundSyncController.startMonitorServiceSafely(appCtx)
    }
}
