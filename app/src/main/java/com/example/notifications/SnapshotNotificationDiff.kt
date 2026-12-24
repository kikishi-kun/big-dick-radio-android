package com.example.notifications

import android.content.Context
import android.content.SharedPreferences
import com.example.data.RemoteRoomSnapshot
import com.example.data.RoomUser
import com.example.data.StudioCatalog
import org.json.JSONArray
import org.json.JSONObject

data class PendingRoomAlert(
    val kind: NotificationKind,
    val title: String,
    val body: String,
    val dedupKey: String,
    val isOwnAction: Boolean,
)

class SnapshotNotificationDiff(context: Context? = null) {
    private val prefs: SharedPreferences? =
        context?.applicationContext?.getSharedPreferences("bbc_radio2_snapshot_diff", Context.MODE_PRIVATE)
    private var hasBaseline = false
    private val seenChatIds = LinkedHashSet<String>()
    private val seenQueueIds = LinkedHashSet<String>()
    private val seenRecIds = LinkedHashSet<String>()
    private var lastPlayingQueueId: String? = null
    private var lastPartyMode: Boolean? = null
    private var lastStationId: String? = null
    private var lastDrinkTotal: Int? = null
    private val lastActiveActivityByUser = mutableMapOf<String, String>()

    init {
        loadLocked()
    }

    @Synchronized
    fun reset() {
        hasBaseline = false
        seenChatIds.clear()
        seenQueueIds.clear()
        seenRecIds.clear()
        lastPlayingQueueId = null
        lastPartyMode = null
        lastStationId = null
        lastDrinkTotal = null
        lastActiveActivityByUser.clear()
        prefs?.edit()?.clear()?.apply()
    }

    private fun loadLocked() {
        val p = prefs ?: return
        hasBaseline = p.getBoolean("has_baseline", false)
        if (!hasBaseline) return
        seenChatIds.addAll(p.getString("seen_chat", null).toStringList())
        seenQueueIds.addAll(p.getString("seen_queue", null).toStringList())
        seenRecIds.addAll(p.getString("seen_rec", null).toStringList())
        lastPlayingQueueId = p.getString("last_playing_queue_id", null)?.takeIf(String::isNotBlank)
        lastPartyMode = if (p.contains("last_party_mode")) p.getBoolean("last_party_mode", false) else null
        lastStationId = p.getString("last_station_id", null)?.takeIf(String::isNotBlank)
        lastDrinkTotal = if (p.contains("last_drink_total")) p.getInt("last_drink_total", 0) else null
        p.getString("last_activities", null)?.let { raw ->
            runCatching {
                val obj = JSONObject(raw)
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = obj.optString(k)
                    if (k.isNotBlank() && v.isNotBlank()) lastActiveActivityByUser[k] = v
                }
            }
        }
    }

    private fun persistLocked() {
        val p = prefs ?: return
        val actObj = JSONObject()
        lastActiveActivityByUser.forEach { (k, v) -> actObj.put(k, v) }
        val editor = p.edit()
            .putBoolean("has_baseline", hasBaseline)
            .putString("seen_chat", seenChatIds.toBoundedJsonArray(MAX_SEEN_IDS))
            .putString("seen_queue", seenQueueIds.toBoundedJsonArray(MAX_SEEN_IDS))
            .putString("seen_rec", seenRecIds.toBoundedJsonArray(MAX_SEEN_IDS))
            .putString("last_playing_queue_id", lastPlayingQueueId)
            .putString("last_station_id", lastStationId)
            .putString("last_activities", actObj.toString())
        if (lastPartyMode != null) editor.putBoolean("last_party_mode", lastPartyMode!!)
        else editor.remove("last_party_mode")
        if (lastDrinkTotal != null) editor.putInt("last_drink_total", lastDrinkTotal!!)
        else editor.remove("last_drink_total")
        editor.apply()
    }

    private fun String?.toStringList(): List<String> {
        if (this.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(this)
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf(String::isNotBlank) }
        }.getOrDefault(emptyList())
    }

    private fun LinkedHashSet<String>.toBoundedJsonArray(maxItems: Int): String {
        val list = if (size > maxItems) toList().takeLast(maxItems) else toList()
        return JSONArray(list).toString()
    }

    @Synchronized
    fun diff(
        snapshot: RemoteRoomSnapshot,
        currentUserId: String,
        profileIdToUser: Map<String, RoomUser>,
    ): List<PendingRoomAlert> {
        val alerts = mutableListOf<PendingRoomAlert>()

        val currentChatIds = snapshot.chatMessages.mapNotNull { it.optString("id").takeIf(String::isNotBlank) }
        val currentQueueIds = snapshot.queueItems.mapNotNull { it.optString("id").takeIf(String::isNotBlank) }
        val currentRecIds = snapshot.recommendations.mapNotNull { it.optString("id").takeIf(String::isNotBlank) }
        val playingItem = snapshot.nowPlaying
            ?: snapshot.queueItems.firstOrNull { it.optString("status").equals("playing", ignoreCase = true) }
            ?: snapshot.nowPlayingId?.let { id -> snapshot.queueItems.firstOrNull { it.optString("id") == id } }
        val playingId = playingItem?.optString("id")?.takeIf { it.isNotBlank() && it != "null" }
            ?: snapshot.nowPlayingId
        val party = snapshot.party
        val drinkTotal = if (party != null) party.drinkUser1 + party.drinkUser2 else null

        val currentActivities = mutableMapOf<String, String>()
        snapshot.activeSessions.forEach { obj ->
            val uid = obj.optString("user_id")
            val act = obj.optString("activity")
            if (uid.isNotBlank() && act.isNotBlank()) {
                currentActivities[uid] = act
            }
        }

        // First poll after launch / sign-in only records baseline to prevent notification flood!
        if (!hasBaseline) {
            seenChatIds.addAll(currentChatIds)
            seenQueueIds.addAll(currentQueueIds)
            seenRecIds.addAll(currentRecIds)
            lastPlayingQueueId = playingId
            lastPartyMode = party?.partyMode
            lastStationId = party?.radioStationId
            lastDrinkTotal = drinkTotal
            lastActiveActivityByUser.putAll(currentActivities)
            hasBaseline = true
            persistLocked()
            return emptyList()
        }

        // 1. Real chat messages
        snapshot.chatMessages.forEach { msg ->
            val id = msg.optString("id").takeIf(String::isNotBlank) ?: return@forEach
            if (seenChatIds.add(id)) {
                val senderUuid = msg.optString("user_id")
                val senderName = profileIdToUser[senderUuid]?.displayName ?: "Roommate"
                val body = msg.optString("body").take(140)
                alerts.add(
                    PendingRoomAlert(
                        kind = NotificationKind.CHAT_MESSAGES,
                        title = senderName,
                        body = body,
                        dedupKey = "chat:$id",
                        isOwnAction = senderUuid == currentUserId,
                    )
                )
            }
        }

        // 2. New big-screen queue videos
        snapshot.queueItems.forEach { item ->
            val id = item.optString("id").takeIf(String::isNotBlank) ?: return@forEach
            if (seenQueueIds.add(id)) {
                val addedBy = item.optString("added_by")
                val who = profileIdToUser[addedBy]?.displayName ?: "Room"
                val title = item.optString("title").ifBlank { item.optString("url") }
                alerts.add(
                    PendingRoomAlert(
                        kind = NotificationKind.VIDEOS_AND_NEWS,
                        title = "Added to big screen",
                        body = "$who queued: $title",
                        dedupKey = "queue_add:$id",
                        isOwnAction = addedBy == currentUserId,
                    )
                )
            }
        }

        // Now playing switch
        if (playingId != null && playingId != lastPlayingQueueId) {
            val title = playingItem?.optString("title")?.ifBlank { playingItem.optString("url") }
                ?: snapshot.playbackSync?.title
                ?: snapshot.playbackSync?.url
                ?: "New video"
            val addedBy = playingItem?.optString("added_by").orEmpty()
            alerts.add(
                PendingRoomAlert(
                    kind = NotificationKind.VIDEOS_AND_NEWS,
                    title = "Now playing on big screen",
                    body = title,
                    dedupKey = "queue_play:$playingId",
                    isOwnAction = addedBy.isNotBlank() && addedBy == currentUserId,
                )
            )
        }
        lastPlayingQueueId = playingId

        // 3. New pictures & recommendations
        snapshot.recommendations.forEach { rec ->
            val id = rec.optString("id").takeIf(String::isNotBlank) ?: return@forEach
            if (seenRecIds.add(id)) {
                val createdBy = rec.optString("created_by")
                val who = profileIdToUser[createdBy]?.displayName ?: "Room"
                val title = rec.optString("title")
                alerts.add(
                    PendingRoomAlert(
                        kind = NotificationKind.PICTURES_AND_RECS,
                        title = "New recommendation",
                        body = "$who suggested: $title",
                        dedupKey = "rec:$id",
                        isOwnAction = createdBy == currentUserId,
                    )
                )
            }
        }

        // 4. Party mode & cheers
        if (party != null) {
            if (lastPartyMode != null && party.partyMode != lastPartyMode) {
                alerts.add(
                    PendingRoomAlert(
                        kind = NotificationKind.CHEERS_AND_MODES,
                        title = if (party.partyMode) "Party Mode ON" else "Party Mode OFF",
                        body = if (party.partyMode) "Lights and studio vibes turned up!" else "Room returned to normal studio mode.",
                        dedupKey = "party:${party.partyMode}",
                        isOwnAction = false,
                    )
                )
            }
            lastPartyMode = party.partyMode

            val prevDrinks = lastDrinkTotal
            if (drinkTotal != null && prevDrinks != null && drinkTotal > prevDrinks) {
                val gained = drinkTotal - prevDrinks
                alerts.add(
                    PendingRoomAlert(
                        kind = NotificationKind.CHEERS_AND_MODES,
                        title = "Cheers!",
                        body = "Drink counter +$gained (total $drinkTotal).",
                        dedupKey = "drink:$drinkTotal",
                        isOwnAction = false,
                    )
                )
            }
            lastDrinkTotal = drinkTotal

            // 5. Radio on air
            val newStationId = party.radioStationId
            if (newStationId != null && newStationId != lastStationId) {
                val stationName = StudioCatalog.BUILTIN_STATIONS.find { it.id == newStationId }?.name ?: newStationId
                alerts.add(
                    PendingRoomAlert(
                        kind = NotificationKind.RADIO_ON_AIR,
                        title = "Radio on air",
                        body = "Tuned into $stationName",
                        dedupKey = "radio:$newStationId",
                        isOwnAction = false,
                    )
                )
            }
            lastStationId = newStationId
        }

        // 6. Live status changes & FFXIV stream milestones
        currentActivities.forEach { (uid, actId) ->
            val prev = lastActiveActivityByUser[uid]
            if (prev != actId) {
                val who = profileIdToUser[uid]?.displayName ?: "Roommate"
                val act = StudioCatalog.activityOf(actId)
                val isStreamMilestone = actId.contains("stream") || actId.contains("ffxiv") || actId.contains("720")
                alerts.add(
                    PendingRoomAlert(
                        kind = if (isStreamMilestone) NotificationKind.STREAM_CLOCK else NotificationKind.STATUS_CHANGES,
                        title = if (isStreamMilestone) "$who · Stream status" else "$who updated status",
                        body = "${act.emoji} ${act.label}",
                        dedupKey = "activity:$uid:$actId",
                        isOwnAction = uid == currentUserId,
                    )
                )
            }
        }
        lastActiveActivityByUser.clear()
        lastActiveActivityByUser.putAll(currentActivities)
        persistLocked()

        return alerts
    }

    companion object {
        private const val MAX_SEEN_IDS = 120
    }
}
