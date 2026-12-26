package com.example.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class StudioRepository(private val dao: StudioDao) {
    val roomState: Flow<RoomStateEntity> = dao.observeRoomState().map { it ?: RoomStateEntity() }
    val queueItems: Flow<List<QueueItemEntity>> = dao.observeQueue()
    val chatMessages: Flow<List<ChatMessageEntity>> = dao.observeChatMessages()
    val recommendations: Flow<List<RecommendationEntity>> = dao.observeRecommendations()
    val customStations: Flow<List<CustomStationEntity>> = dao.observeCustomStations()
    val activitySessions: Flow<List<ActivitySessionEntity>> = dao.observeActivitySessions()
    val roomStatuses: Flow<List<RoomStatusEntity>> = dao.observeRoomStatuses()
    val rumbleMatches: Flow<List<RumbleMatchEntity>> = dao.observeRumbleMatches()

    suspend fun ensureInitialized() {
        if (dao.getRoomState() == null) {
            dao.saveRoomState(RoomStateEntity())
        }
        val now = System.currentTimeMillis()
        if (dao.countQueueItems() == 0) {
            val firstId = dao.insertQueueItem(
                QueueItemEntity(
                    title = "KEXP Live: Midnight Synthwave Session",
                    url = "https://www.youtube.com/watch?v=4xDzrJKXOOY",
                    addedBy = RoomUser.RAFAEL.id,
                    score = 3,
                    myVote = 1,
                    laughCount = 5,
                    angryCount = 1,
                    cryCount = 5,
                    playedAt = now - 3600_000L,
                    createdAt = now - 7200_000L,
                )
            )
            dao.insertQueueItem(
                QueueItemEntity(
                    title = "Final Fantasy XIV Dawntrail Launch Trailer",
                    url = "https://www.youtube.com/watch?v=2v0M4lK0g20",
                    addedBy = RoomUser.TEXAS.id,
                    score = 2,
                    laughCount = 4,
                    cryCount = 3,
                    createdAt = now - 5400_000L,
                )
            )
            dao.insertQueueItem(
                QueueItemEntity(
                    title = "Lo-Fi Radio Beats to Relax / Code To",
                    url = "https://www.youtube.com/watch?v=jfKfPfyJRdk",
                    addedBy = RoomUser.RAFAEL.id,
                    score = 1,
                    laughCount = 2,
                    createdAt = now - 1800_000L,
                )
            )
            updateRoomState { it.copy(currentQueueId = firstId) }
        }
        if (dao.countChatMessages() == 0) {
            dao.insertChatMessage(
                ChatMessageEntity(
                    sender = RoomUser.RAFAEL.id,
                    body = "Radio studio is live on Android! Pick a station or drop a link in the queue 🎧",
                    createdAt = now - 900_000L,
                )
            )
            dao.insertChatMessage(
                ChatMessageEntity(
                    sender = RoomUser.TEXAS.id,
                    body = "Portugal Live + Nightride FM locked in. Don't forget to hydrate 💧",
                    createdAt = now - 420_000L,
                )
            )
        }
        if (dao.countRecommendations() == 0) {
            dao.insertRecommendation(
                RecommendationEntity(
                    text = "Queue up SomaFM Mission Control for late-night coding",
                    addedBy = RoomUser.RAFAEL.id,
                    createdAt = now - 3600_000L,
                )
            )
            dao.insertRecommendation(
                RecommendationEntity(
                    text = "Try the new Japan & Anime mood filter in Radio tab",
                    addedBy = RoomUser.TEXAS.id,
                    createdAt = now - 1800_000L,
                )
            )
        }
        if (dao.countActivitySessions() == 0) {
            dao.insertActivitySession(
                ActivitySessionEntity(
                    userId = RoomUser.RAFAEL.id,
                    activityId = "radio",
                    startedAt = now - 25 * 60_000L,
                    endedAt = null,
                )
            )
            dao.insertActivitySession(
                ActivitySessionEntity(
                    userId = RoomUser.TEXAS.id,
                    activityId = "ffxiv_dawntrail_caught_up",
                    startedAt = now - 42 * 60_000L,
                    endedAt = null,
                )
            )
        }
    }

    suspend fun updateRoomState(transform: (RoomStateEntity) -> RoomStateEntity) {
        val current = dao.getRoomState() ?: RoomStateEntity()
        dao.saveRoomState(transform(current))
    }

    suspend fun addQueueItem(title: String, url: String, addedBy: String) {
        val insertedId = dao.insertQueueItem(
            QueueItemEntity(title = title.trim(), url = url.trim(), addedBy = addedBy, score = 1)
        )
        val state = dao.getRoomState() ?: RoomStateEntity()
        if (state.currentQueueId == null) {
            dao.saveRoomState(state.copy(currentQueueId = insertedId))
        }
    }

    suspend fun addQueueItemAndPlay(title: String, url: String, addedBy: String): QueueItemEntity {
        val now = System.currentTimeMillis()
        val entity = QueueItemEntity(
            title = title.trim(),
            url = url.trim(),
            addedBy = addedBy,
            score = 1,
            playedAt = now,
            createdAt = now,
        )
        val insertedId = dao.insertQueueItem(entity)
        updateRoomState { it.copy(currentQueueId = insertedId) }
        return entity.copy(id = insertedId)
    }

    suspend fun voteQueueItem(item: QueueItemEntity, pressed: Int) {
        val newVote = if (item.myVote == pressed) 0 else pressed
        val delta = newVote - item.myVote
        dao.updateQueueItem(item.copy(myVote = newVote, score = item.score + delta))
    }

    suspend fun reactToQueueItem(item: QueueItemEntity, kind: String) {
        val updated = when (kind) {
            "laugh" -> item.copy(laughCount = item.laughCount + 1)
            "angry" -> item.copy(angryCount = item.angryCount + 1)
            "cry" -> item.copy(cryCount = item.cryCount + 1)
            else -> item
        }
        dao.updateQueueItem(updated)
    }

    suspend fun markQueuePlaying(item: QueueItemEntity) {
        dao.updateQueueItem(item.copy(playedAt = System.currentTimeMillis()))
        updateRoomState { it.copy(currentQueueId = item.id) }
    }

    suspend fun deleteQueueItem(id: Long) {
        dao.deleteQueueItem(id)
    }

    suspend fun sendChat(sender: String, body: String) {
        if (body.isBlank()) return
        dao.insertChatMessage(ChatMessageEntity(sender = sender, body = body.trim()))
    }

    suspend fun addRecommendation(text: String, addedBy: String) {
        if (text.isBlank()) return
        dao.insertRecommendation(RecommendationEntity(text = text.trim(), addedBy = addedBy))
    }

    suspend fun toggleRecommendation(item: RecommendationEntity) {
        dao.updateRecommendation(item.copy(isDone = !item.isDone))
    }

    suspend fun deleteRecommendation(id: Long) = dao.deleteRecommendation(id)

    suspend fun addCustomStation(name: String, streamUrl: String, categoryId: String, addedBy: String) {
        dao.insertCustomStation(
            CustomStationEntity(
                name = name.trim(),
                streamUrl = streamUrl.trim(),
                categoryId = categoryId,
                addedBy = addedBy,
            )
        )
    }

    suspend fun deleteCustomStation(id: Long) = dao.deleteCustomStation(id)

    suspend fun startActivity(userId: String, activityId: String) {
        val now = System.currentTimeMillis()
        val active = dao.getActiveSession(userId)
        if (active != null && active.activityId == activityId) return
        if (active != null) {
            dao.updateActivitySession(active.copy(endedAt = now))
        }
        dao.insertActivitySession(
            ActivitySessionEntity(userId = userId, activityId = activityId, startedAt = now)
        )
    }

    suspend fun stopActivity(userId: String) {
        val active = dao.getActiveSession(userId) ?: return
        dao.updateActivitySession(active.copy(endedAt = System.currentTimeMillis()))
    }

    suspend fun upsertRoomStatus(status: RoomStatusEntity) {
        dao.upsertRoomStatus(status)
        lastRoomStatusSig = null
    }

    suspend fun replaceRoomStatuses(statuses: List<RoomStatusEntity>) {
        dao.clearRoomStatuses()
        if (statuses.isNotEmpty()) {
            dao.insertRoomStatuses(statuses)
        }
        lastRoomStatusSig = statuses.hashCode()
    }

    suspend fun recordRumbleMatch(match: RumbleMatchEntity, newBucks: Int) {
        dao.insertRumbleMatch(match)
        updateRoomState { state ->
            state.copy(
                buzzBucks = newBucks,
                rafaelWins = state.rafaelWins + if (match.winner == RoomUser.RAFAEL.id) 1 else 0,
                texasWins = state.texasWins + if (match.winner == RoomUser.TEXAS.id) 1 else 0,
            )
        }
    }

    data class SyncedIdMaps(
        val queueLocalToRemote: Map<Long, String>,
        val recLocalToRemote: Map<Long, String>,
        val stationLocalToRemote: Map<Long, String>,
        val profileIdToUser: Map<String, RoomUser>,
        val sharedRadioStationId: String? = null,
        val myRoomUser: RoomUser? = null,
        val playingLocalId: Long? = null,
        val playbackSync: RemotePlaybackSync? = null,
    )

    private var lastQueueSig: Int? = null
    private var lastChatSig: Int? = null
    private var lastRecSig: Int? = null
    private var lastStationSig: Int? = null
    private var lastSessionSig: Int? = null
    private var lastRoomStatusSig: Int? = null
    private var cachedQueueMap: Map<Long, String> = emptyMap()
    private var cachedRecMap: Map<Long, String> = emptyMap()
    private var cachedStationMap: Map<Long, String> = emptyMap()
    private var cachedPlayingLocalId: Long? = null

    fun resetSyncCache() {
        lastQueueSig = null
        lastChatSig = null
        lastRecSig = null
        lastStationSig = null
        lastSessionSig = null
        lastRoomStatusSig = null
        cachedQueueMap = emptyMap()
        cachedRecMap = emptyMap()
        cachedStationMap = emptyMap()
        cachedPlayingLocalId = null
    }

    suspend fun clearAllLocalData() {
        resetSyncCache()
        dao.clearQueue()
        dao.clearChat()
        dao.clearRecommendations()
        dao.clearCustomStations()
        dao.clearActivitySessions()
        dao.clearRoomStatuses()
        dao.clearRumbleMatches()
        dao.saveRoomState(RoomStateEntity())
    }

    companion object {
        /**
         * Deterministically maps remote profiles to the two studio slots without collisions.
         * Pass 1 matches explicit names ("rafael", "texas", "kikishi").
         * Pass 2 assigns any remaining profiles only to unused slots.
         */
        fun mapProfilesToRoomUsers(profiles: List<RemoteProfile>): Map<String, RoomUser> {
            val result = mutableMapOf<String, RoomUser>()
            val usedSlots = mutableSetOf<RoomUser>()

            // Pass 1: explicit name matching
            profiles.forEach { prof ->
                val lower = prof.displayName.trim().lowercase()
                when {
                    lower.contains("rafael") && RoomUser.RAFAEL !in usedSlots -> {
                        result[prof.id] = RoomUser.RAFAEL
                        usedSlots.add(RoomUser.RAFAEL)
                    }
                    (lower.contains("texas") || lower.contains("kikishi")) && RoomUser.TEXAS !in usedSlots -> {
                        result[prof.id] = RoomUser.TEXAS
                        usedSlots.add(RoomUser.TEXAS)
                    }
                }
            }

            // Pass 2: assign remaining unmatched profiles to remaining slots only
            profiles.forEach { prof ->
                if (prof.id !in result) {
                    val slot = RoomUser.entries.firstOrNull { it !in usedSlots } ?: return@forEach
                    result[prof.id] = slot
                    usedSlots.add(slot)
                }
            }
            return result
        }

        fun resolveRoomUserFromIdentity(displayName: String?, email: String?): RoomUser? {
            val combined = "${displayName.orEmpty()} ${email.orEmpty()}".lowercase()
            return when {
                combined.contains("rafael") -> RoomUser.RAFAEL
                combined.contains("kikishi") || combined.contains("texas") -> RoomUser.TEXAS
                else -> null
            }
        }
    }

    suspend fun applyRemoteSnapshot(
        snapshot: RemoteRoomSnapshot,
        currentUserId: String,
    ): SyncedIdMaps {
        val me = snapshot.me
        if (me == null || !me.approved) {
            throw SecurityException("Unauthorized room snapshot rejected.")
        }
        val profileMap = mapProfilesToRoomUsers(snapshot.profiles)
        val profileSig = profileMap.entries.sortedBy { it.key }.joinToString(",") { "${it.key}:${it.value.id}" }

        val today = SupabaseClient.todayIsoDate()
        val rProf = snapshot.profiles.find { profileMap[it.id] == RoomUser.RAFAEL }
        val tProf = snapshot.profiles.find { profileMap[it.id] == RoomUser.TEXAS }
        val effectiveUserId = snapshot.me?.userId ?: currentUserId
        val myUser = profileMap[effectiveUserId]
        val nowPlayingObj = snapshot.nowPlaying
        val nowPlayingId = snapshot.nowPlayingId
            ?: nowPlayingObj?.optString("id")?.takeIf { it.isNotBlank() && it != "null" }

        // Merge now_playing into the synced queue list if the backend omits it from `queue`
        val effectiveQueueObjects = buildList {
            val seenRemoteIds = mutableSetOf<String>()
            if (nowPlayingObj != null) {
                val npId = nowPlayingObj.optString("id").takeIf { it.isNotBlank() && it != "null" }
                val npUrl = nowPlayingObj.optString("url").takeIf { it.isNotBlank() && it != "null" }
                val alreadyInQueue = snapshot.queueItems.any { item ->
                    val id = item.optString("id").takeIf { it.isNotBlank() && it != "null" }
                    (npId != null && id == npId) || (npId == null && npUrl != null && item.optString("url") == npUrl)
                }
                if (!alreadyInQueue && npUrl != null) {
                    add(nowPlayingObj)
                    if (npId != null) seenRemoteIds.add(npId)
                }
            }
            snapshot.queueItems.forEach { obj ->
                if (!obj.optString("status").equals("removed", ignoreCase = true)) {
                    val id = obj.optString("id").takeIf { it.isNotBlank() && it != "null" }
                    if (id == null || seenRemoteIds.add(id)) {
                        add(obj)
                    }
                }
            }
        }

        val queueSig = (
            effectiveQueueObjects.map { it.toString() } +
                snapshot.myVotes.toString() +
                snapshot.reactionsByQueueId.toString() +
                profileSig +
                (nowPlayingId ?: "") +
                (nowPlayingObj?.toString().orEmpty()) +
                (snapshot.playbackSync?.toString().orEmpty())
            ).hashCode()
        if (queueSig != lastQueueSig) {
            val queueMap = mutableMapOf<Long, String>()
            var playingLocalId: Long? = null
            dao.clearQueue()
            effectiveQueueObjects.forEach { obj ->
                val remoteId = obj.optString("id")
                val addedByUuid = obj.optString("added_by")
                val addedByUser = profileMap[addedByUuid]?.id ?: ""
                val counts = snapshot.reactionsByQueueId[remoteId] ?: Triple(0, 0, 0)
                val isPlayingMatch = obj === nowPlayingObj ||
                    obj.optString("status").equals("playing", ignoreCase = true) ||
                    (nowPlayingId != null && remoteId == nowPlayingId)
                val playedAtMs = SupabaseClient.parseIsoToMillis(obj.optString("played_at"))
                    ?: if (isPlayingMatch) snapshot.playbackSync?.startedAtMs else null
                val localId = dao.insertQueueItem(
                    QueueItemEntity(
                        title = obj.optString("title").ifBlank { obj.optString("url") },
                        url = obj.optString("url"),
                        addedBy = addedByUser,
                        score = obj.optInt("score", 0),
                        myVote = snapshot.myVotes[remoteId] ?: 0,
                        laughCount = counts.first,
                        angryCount = counts.second,
                        cryCount = counts.third,
                        playedAt = playedAtMs,
                        createdAt = SupabaseClient.parseIsoToMillis(obj.optString("created_at")) ?: System.currentTimeMillis(),
                    )
                )
                if (remoteId.isNotBlank()) {
                    queueMap[localId] = remoteId
                }
                if (isPlayingMatch) {
                    playingLocalId = localId
                }
            }
            cachedQueueMap = queueMap
            cachedPlayingLocalId = playingLocalId
            lastQueueSig = queueSig
        }

        val chatSig = (snapshot.chatMessages.map { it.toString() } + profileSig).hashCode()
        if (chatSig != lastChatSig) {
            dao.clearChat()
            snapshot.chatMessages.forEach { obj ->
                val senderUuid = obj.optString("user_id")
                dao.insertChatMessage(
                    ChatMessageEntity(
                        sender = profileMap[senderUuid]?.id ?: "",
                        body = obj.optString("body"),
                        createdAt = SupabaseClient.parseIsoToMillis(obj.optString("created_at")) ?: System.currentTimeMillis(),
                    )
                )
            }
            lastChatSig = chatSig
        }

        val recSig = (snapshot.recommendations.map { it.toString() } + profileSig).hashCode()
        if (recSig != lastRecSig) {
            val recMap = mutableMapOf<Long, String>()
            dao.clearRecommendations()
            snapshot.recommendations.forEach { obj ->
                val remoteId = obj.optString("id")
                val localId = dao.insertRecommendation(
                    RecommendationEntity(
                        text = obj.optString("title"),
                        addedBy = profileMap[obj.optString("created_by")]?.id ?: "",
                        isDone = obj.optBoolean("done", false),
                        createdAt = SupabaseClient.parseIsoToMillis(obj.optString("created_at")) ?: System.currentTimeMillis(),
                    )
                )
                recMap[localId] = remoteId
            }
            cachedRecMap = recMap
            lastRecSig = recSig
        }

        val stationSig = (snapshot.customStations.map { it.toString() } + profileSig).hashCode()
        if (stationSig != lastStationSig) {
            val stationMap = mutableMapOf<Long, String>()
            dao.clearCustomStations()
            snapshot.customStations.forEach { obj ->
                val remoteId = obj.optString("id")
                val ownerUuid = obj.optString("created_by")
                    .ifBlank { obj.optString("added_by") }
                    .ifBlank { obj.optString("user_id") }
                val localId = dao.insertCustomStation(
                    CustomStationEntity(
                        name = obj.optString("name"),
                        streamUrl = obj.optString("stream_url"),
                        categoryId = obj.optString("category", "music"),
                        addedBy = profileMap[ownerUuid]?.id ?: "",
                        createdAt = SupabaseClient.parseIsoToMillis(obj.optString("created_at")) ?: System.currentTimeMillis(),
                    )
                )
                stationMap[localId] = remoteId
            }
            cachedStationMap = stationMap
            lastStationSig = stationSig
        }

        val sessionSig = (snapshot.activeSessions.map { it.toString() } + profileSig).hashCode()
        if (sessionSig != lastSessionSig) {
            dao.clearActivitySessions()
            snapshot.activeSessions.forEach { obj ->
                val userId = profileMap[obj.optString("user_id")]?.id ?: return@forEach
                dao.insertActivitySession(
                    ActivitySessionEntity(
                        userId = userId,
                        activityId = obj.optString("activity"),
                        startedAt = SupabaseClient.parseIsoToMillis(obj.optString("started_at")) ?: System.currentTimeMillis(),
                        endedAt = null,
                    )
                )
            }
            lastSessionSig = sessionSig
        }

        if (snapshot.roomStatusesSynced) {
            val statusEntities = snapshot.roomStatuses.map { row ->
                RoomStatusEntity(
                    id = row.id,
                    label = row.label,
                    emoji = row.emoji,
                    groupLabel = row.groupLabel,
                    sortOrder = row.sortOrder,
                    removed = row.removed,
                )
            }
            val roomStatusSig = statusEntities.hashCode()
            if (roomStatusSig != lastRoomStatusSig) {
                dao.clearRoomStatuses()
                if (statusEntities.isNotEmpty()) {
                    dao.insertRoomStatuses(statusEntities)
                }
                lastRoomStatusSig = roomStatusSig
            }
        }

        updateRoomState { cur ->
            val party = snapshot.party
            val resolvedCurrentQueueId = when {
                effectiveQueueObjects.isEmpty() -> null
                cachedPlayingLocalId != null -> cachedPlayingLocalId
                cur.currentQueueId != null && cachedQueueMap.containsKey(cur.currentQueueId) -> cur.currentQueueId
                else -> cachedQueueMap.keys.firstOrNull()
            }
            cur.copy(
                activeUserId = myUser?.id ?: cur.activeUserId,
                partyMode = party?.partyMode ?: cur.partyMode,
                rafaelDrinks = party?.drinkUser1 ?: cur.rafaelDrinks,
                texasDrinks = party?.drinkUser2 ?: cur.texasDrinks,
                currentQueueId = resolvedCurrentQueueId,
                rafaelWater = if (rProf != null) { if (rProf.waterOn == today) rProf.waterGlasses else 0 } else cur.rafaelWater,
                texasWater = if (tProf != null) { if (tProf.waterOn == today) tProf.waterGlasses else 0 } else cur.texasWater,
                rafaelLunch = if (rProf != null) rProf.ateOn == today else cur.rafaelLunch,
                rafaelDinner = if (rProf != null) rProf.dinnerOn == today else cur.rafaelDinner,
                texasLunch = if (tProf != null) tProf.ateOn == today else cur.texasLunch,
                texasDinner = if (tProf != null) tProf.dinnerOn == today else cur.texasDinner,
                rafaelBed = rProf?.bedTime?.take(5) ?: cur.rafaelBed,
                rafaelWake = rProf?.wakeTime?.take(5) ?: cur.rafaelWake,
                texasBed = tProf?.bedTime?.take(5) ?: cur.texasBed,
                texasWake = tProf?.wakeTime?.take(5) ?: cur.texasWake,
                rafaelDisplayName = rProf?.displayName?.takeIf { it.isNotBlank() } ?: cur.rafaelDisplayName,
                texasDisplayName = tProf?.displayName?.takeIf { it.isNotBlank() } ?: cur.texasDisplayName,
            )
        }

        return SyncedIdMaps(
            queueLocalToRemote = cachedQueueMap,
            recLocalToRemote = cachedRecMap,
            stationLocalToRemote = cachedStationMap,
            profileIdToUser = profileMap,
            sharedRadioStationId = snapshot.party?.radioStationId,
            myRoomUser = myUser,
            playingLocalId = cachedPlayingLocalId,
            playbackSync = snapshot.playbackSync,
        )
    }
}
