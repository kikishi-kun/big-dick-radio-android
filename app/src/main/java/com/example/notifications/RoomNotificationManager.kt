package com.example.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object RoomNotificationManager {
    const val CHANNEL_ROOM_ALERTS = "bbc_radio2_room_alerts"
    const val CHANNEL_SOUNDBOARD = "bbc_radio2_soundboard_alerts"
    const val CHANNEL_APP_UPDATES = "bbc_radio2_app_updates_v2"
    private const val LEGACY_CHANNEL_APP_UPDATES = "bbc_radio2_app_updates"
    const val CHANNEL_BACKGROUND_SERVICE = "bbc_radio2_background_sync"
    const val SERVICE_NOTIFICATION_ID = 9001

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching { manager.deleteNotificationChannel(LEGACY_CHANNEL_APP_UPDATES) }
        val roomChannel = NotificationChannel(
            CHANNEL_ROOM_ALERTS,
            "Big Dick Radio Room Alerts",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Live status, radio, video queue, chat, cheers, CuntyBets, and recommendation alerts"
        }
        val soundboardChannel = NotificationChannel(
            CHANNEL_SOUNDBOARD,
            "Soundboard Alerts",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Optional alerts for room soundboard cues (off by default)"
        }
        val updatesChannel = NotificationChannel(
            CHANNEL_APP_UPDATES,
            "App Updates",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Alerts when a new Big Dick Radio APK build is ready to download and install"
        }
        val serviceChannel = NotificationChannel(
            CHANNEL_BACKGROUND_SERVICE,
            "Background Room Connection",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Keeps Big Dick Radio connected so push alerts arrive when the app is closed"
            setShowBadge(false)
            enableVibration(false)
            enableLights(false)
            setSound(null, null)
        }
        manager.createNotificationChannel(roomChannel)
        manager.createNotificationChannel(soundboardChannel)
        manager.createNotificationChannel(updatesChannel)
        manager.createNotificationChannel(serviceChannel)
    }

    fun buildServiceNotification(
        context: Context,
        statusText: String,
    ): Notification {
        ensureChannels(context)
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            context,
            SERVICE_NOTIFICATION_ID,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val pauseIntent = Intent(context, RoomMonitorService::class.java).apply {
            action = RoomMonitorService.ACTION_PAUSE_FROM_NOTIFICATION
        }
        val pausePending = PendingIntent.getService(
            context,
            SERVICE_NOTIFICATION_ID + 1,
            pauseIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, CHANNEL_BACKGROUND_SERVICE)
            .setSmallIcon(R.drawable.ic_stat_rooster)
            .setColor(ContextCompat.getColor(context, R.color.notification_accent))
            .setContentTitle("Big Dick Radio")
            .setContentText(statusText)
            .setContentIntent(openPending)
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_DEFERRED)
            .addAction(0, "Pause alerts", pausePending)
            .build()
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun postNotification(
        context: Context,
        kind: NotificationKind,
        title: String,
        body: String,
        bundleBursts: Boolean,
        burstCount: Int,
    ): Boolean {
        ensureChannels(context)
        if (!hasNotificationPermission(context)) return false

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (kind == NotificationKind.APP_UPDATES) {
                putExtra(MainActivity.EXTRA_OPEN_UPDATE_DIALOG, true)
            }
        }
        val requestCode = if (kind == NotificationKind.APP_UPDATES) 2000 + kind.ordinal else kind.ordinal
        val pendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val channelId = when (kind) {
            NotificationKind.SOUNDBOARD_ALERTS -> CHANNEL_SOUNDBOARD
            NotificationKind.APP_UPDATES -> CHANNEL_APP_UPDATES
            else -> CHANNEL_ROOM_ALERTS
        }

        val finalBody = if (bundleBursts && burstCount > 1) {
            "$body ($burstCount events bundled)"
        } else {
            body
        }

        val notificationId = if (bundleBursts || kind == NotificationKind.APP_UPDATES) {
            1000 + kind.ordinal
        } else {
            (System.currentTimeMillis() and 0xFFFFFFL).toInt()
        }

        val largeIcon = runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.app_icon_rooster)
        }.getOrNull()

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_rooster)
            .setColor(ContextCompat.getColor(context, R.color.notification_accent))
            .apply {
                if (largeIcon != null) {
                    setLargeIcon(largeIcon)
                }
            }
            .setContentTitle("${kind.emoji} $title")
            .setContentText(finalBody)
            .setStyle(NotificationCompat.BigTextStyle().bigText(finalBody))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setOnlyAlertOnce(if (kind == NotificationKind.APP_UPDATES) false else bundleBursts)
            .setPriority(
                when (kind) {
                    NotificationKind.SOUNDBOARD_ALERTS -> NotificationCompat.PRIORITY_LOW
                    NotificationKind.APP_UPDATES -> NotificationCompat.PRIORITY_HIGH
                    else -> NotificationCompat.PRIORITY_DEFAULT
                }
            )
            .apply {
                if (kind == NotificationKind.APP_UPDATES) {
                    setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
                }
            }
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setGroup("bbc_radio2_${kind.id}")
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            true
        }.getOrDefault(false)
    }
}
