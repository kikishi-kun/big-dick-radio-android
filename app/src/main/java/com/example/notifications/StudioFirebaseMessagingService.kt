package com.example.notifications

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/**
 * Receives Firebase Cloud Messaging pushes even when the app is completely closed
 * or killed by the OS, routing them through the app's anti-spam guard and inbox.
 */
class StudioFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        NotificationCenter.saveAndRegisterFcmToken(applicationContext, token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        NotificationCenter.ensureInitialized(applicationContext)
        if (!BackgroundSyncController.isSignedInAndApproved(applicationContext)) {
            return
        }

        val data = message.data
        val title = message.notification?.title
            ?: data["title"]
            ?: "Big Dick Radio"
        val body = message.notification?.body
            ?: data["body"]
            ?: data["message"]
            ?: return

        val kindRaw = data["kind"] ?: data["type"] ?: ""
        val kind = mapKind(kindRaw)
        val dedupKey = data["dedupKey"]
            ?: data["id"]
            ?: message.messageId
            ?: "fcm:${kind.id}:${body.hashCode()}:${System.currentTimeMillis() / 5000L}"

        val myRemoteId = NotificationCenter.getLastRemoteUserId(applicationContext)
        val senderId = data["userId"] ?: data["senderId"]
        val isOwnAction = !myRemoteId.isNullOrBlank() && senderId == myRemoteId

        NotificationCenter.dispatchAlert(
            context = applicationContext,
            kind = kind,
            title = title,
            body = body,
            dedupKey = dedupKey,
            isOwnAction = isOwnAction,
        )
    }

    private fun mapKind(raw: String): NotificationKind {
        val key = raw.trim().lowercase()
        return NotificationKind.entries.find { it.id == key } ?: when {
            key.contains("chat") -> NotificationKind.CHAT_MESSAGES
            key.contains("video") || key.contains("queue") || key.contains("news") -> NotificationKind.VIDEOS_AND_NEWS
            key.contains("radio") || key.contains("station") -> NotificationKind.RADIO_ON_AIR
            key.contains("stream") || key.contains("clock") || key.contains("720") -> NotificationKind.STREAM_CLOCK
            key.contains("cheer") || key.contains("drink") || key.contains("party") -> NotificationKind.CHEERS_AND_MODES
            key.contains("rumble") || key.contains("duel") -> NotificationKind.DUEL_AND_RUMBLE
            key.contains("rec") || key.contains("pic") || key.contains("photo") -> NotificationKind.PICTURES_AND_RECS
            key.contains("sound") || key.contains("big_dick") -> NotificationKind.SOUNDBOARD_ALERTS
            key.contains("update") || key.contains("apk") -> NotificationKind.APP_UPDATES
            else -> NotificationKind.STATUS_CHANGES
        }
    }
}
