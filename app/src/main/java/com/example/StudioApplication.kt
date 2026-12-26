package com.example

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.example.auth.SupabaseAuthManager
import com.example.data.SupabaseConfig
import com.example.notifications.BackgroundSyncController
import com.example.notifications.NotificationCenter
import com.example.update.AppUpdateCoordinator

class StudioApplication : Application() {
    private var startedActivityCount = 0

    override fun onCreate() {
        super.onCreate()
        SupabaseAuthManager.ensureInitialized(this)
        SupabaseConfig.getSyncedWebUrl(this)
        NotificationCenter.ensureInitialized(this)
        AppUpdateCoordinator.ensureInitialized(this)

        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                startedActivityCount++
                NotificationCenter.setAppForeground(true)
            }

            override fun onActivityStopped(activity: Activity) {
                startedActivityCount = (startedActivityCount - 1).coerceAtLeast(0)
                if (startedActivityCount == 0) {
                    NotificationCenter.setAppForeground(false)
                    if (BackgroundSyncController.isSignedInAndApproved(this@StudioApplication)) {
                        BackgroundSyncController.sync(this@StudioApplication, allowStartService = true)
                    }
                }
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }
}
