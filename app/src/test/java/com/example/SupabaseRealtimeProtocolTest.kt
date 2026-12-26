package com.example

import com.example.data.SupabaseRealtimeClient
import com.example.data.SupabaseRealtimeEvent
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SupabaseRealtimeProtocolTest {

    @Test
    fun buildRealtimeWsUrl_enforcesSafeSchemesAndEncodesKey() {
        assertEquals(
            "wss://kcnmrfoaaczmjvrfbiul.supabase.co/realtime/v1/websocket?apikey=sb_publishable_abc%2B123&vsn=1.0.0",
            SupabaseRealtimeClient.buildRealtimeWsUrl(
                "https://kcnmrfoaaczmjvrfbiul.supabase.co/",
                "sb_publishable_abc+123",
            ),
        )
        assertEquals(
            "ws://10.0.2.2:54321/realtime/v1/websocket?apikey=test_key&vsn=1.0.0",
            SupabaseRealtimeClient.buildRealtimeWsUrl("http://10.0.2.2:54321", "test_key"),
        )
        assertNull(SupabaseRealtimeClient.buildRealtimeWsUrl("http://evil.example.com", "key"))
        assertNull(SupabaseRealtimeClient.buildRealtimeWsUrl("https://kcnmrfoaaczmjvrfbiul.supabase.co", ""))
    }

    @Test
    fun buildJoinFrame_matchesRoomSharedChannelConfig() {
        val raw = SupabaseRealtimeClient.buildJoinFrame(
            accessToken = "jwt.token.here",
            ref = "1",
            joinRef = "1",
        )
        val frame = JSONObject(raw)
        assertEquals("realtime:room:shared", frame.getString("topic"))
        assertEquals("phx_join", frame.getString("event"))
        assertEquals("1", frame.getString("ref"))
        assertEquals("1", frame.getString("join_ref"))

        val payload = frame.getJSONObject("payload")
        assertEquals("jwt.token.here", payload.getString("access_token"))

        val config = payload.getJSONObject("config")
        assertFalse(config.getJSONObject("broadcast").getBoolean("self"))
        assertFalse(config.getJSONObject("broadcast").getBoolean("ack"))
        assertFalse(config.getJSONObject("presence").getBoolean("enabled"))
        assertFalse(config.getBoolean("private"))

        val pgChanges = config.getJSONArray("postgres_changes")
        assertEquals(SupabaseRealtimeClient.SUBSCRIBED_TABLES.size, pgChanges.length())
        assertTrue(SupabaseRealtimeClient.SUBSCRIBED_TABLES.contains("cuntybets_wallets"))
        assertTrue(SupabaseRealtimeClient.SUBSCRIBED_TABLES.contains("cuntybets_bets"))
        assertTrue(SupabaseRealtimeClient.SUBSCRIBED_TABLES.contains("cuntybets_events"))
        assertEquals("profiles", pgChanges.getJSONObject(0).getString("table"))
        assertEquals("public", pgChanges.getJSONObject(0).getString("schema"))
        assertEquals("*", pgChanges.getJSONObject(0).getString("event"))
    }

    @Test
    fun buildHeartbeatAndAccessTokenFrames_areWellFormed() {
        val hb = JSONObject(SupabaseRealtimeClient.buildHeartbeatFrame("42"))
        assertEquals("phoenix", hb.getString("topic"))
        assertEquals("heartbeat", hb.getString("event"))
        assertEquals("42", hb.getString("ref"))

        val at = JSONObject(SupabaseRealtimeClient.buildAccessTokenFrame("fresh-jwt", "43", "1"))
        assertEquals("realtime:room:shared", at.getString("topic"))
        assertEquals("access_token", at.getString("event"))
        assertEquals("fresh-jwt", at.getJSONObject("payload").getString("access_token"))
        assertEquals("43", at.getString("ref"))
        assertEquals("1", at.getString("join_ref"))
    }

    @Test
    fun buildBroadcastFrames_enforceByteCapAndWrapRoomBroadcast() {
        val bigDickRaw = SupabaseRealtimeClient.buildBroadcastFrame(
            eventName = "big_dick",
            innerPayload = JSONObject().put("id", "e1").put("clipId", "c1"),
            ref = "2",
            joinRef = "1",
        )
        assertNotNull(bigDickRaw)
        val bdFrame = JSONObject(bigDickRaw!!)
        assertEquals("broadcast", bdFrame.getString("event"))
        assertEquals("big_dick", bdFrame.getJSONObject("payload").getString("event"))
        assertEquals("e1", bdFrame.getJSONObject("payload").getJSONObject("payload").getString("id"))

        val oversized = JSONObject().put("note", "x".repeat(SupabaseRealtimeClient.MAX_BROADCAST_BYTES + 100))
        assertNull(SupabaseRealtimeClient.buildBroadcastFrame("big_dick", oversized, "3", "1"))

        val wrappedRaw = SupabaseRealtimeClient.buildRoomBroadcastFrame(
            channel = "christmas",
            event = "christmas_toggle",
            payload = JSONObject().put("on", true).put("by", "Rafael"),
            ref = "4",
            joinRef = "1",
        )
        assertNotNull(wrappedRaw)
        val wrapped = JSONObject(wrappedRaw!!).getJSONObject("payload")
        assertEquals("room:broadcast", wrapped.getString("event"))
        val inner = wrapped.getJSONObject("payload")
        assertEquals("christmas", inner.getString("channel"))
        assertEquals("christmas_toggle", inner.getString("event"))
        assertTrue(inner.getJSONObject("payload").getBoolean("on"))
    }

    @Test
    fun parseIncomingFrame_decodesLifecyclePostgresBroadcastAndSystemEvents() {
        val joined = SupabaseRealtimeClient.parseIncomingFrame(
            """{"topic":"realtime:room:shared","event":"phx_reply","ref":"1","payload":{"status":"ok","response":{}}}""",
            expectedJoinRef = "1",
        )
        assertTrue(joined is SupabaseRealtimeEvent.Joined)

        val wrongRefReply = SupabaseRealtimeClient.parseIncomingFrame(
            """{"topic":"realtime:room:shared","event":"phx_reply","ref":"99","payload":{"status":"ok"}}""",
            expectedJoinRef = "1",
        )
        assertNull(wrongRefReply)

        val expired = SupabaseRealtimeClient.parseIncomingFrame(
            """{"topic":"realtime:room:shared","event":"phx_reply","ref":"1","payload":{"status":"error","response":{"reason":"InvalidJWTExpiration"}}}""",
            expectedJoinRef = "1",
        ) as SupabaseRealtimeEvent.JoinError
        assertTrue(expired.isAuthExpired)
        assertFalse(expired.isAuthInvalid)

        val invalid = SupabaseRealtimeClient.parseIncomingFrame(
            """{"topic":"realtime:room:shared","event":"phx_reply","ref":"1","payload":{"status":"error","response":{"reason":"MalformedJWT"}}}""",
            expectedJoinRef = "1",
        ) as SupabaseRealtimeEvent.JoinError
        assertFalse(invalid.isAuthExpired)
        assertTrue(invalid.isAuthInvalid)

        val pg = SupabaseRealtimeClient.parseIncomingFrame(
            """{"topic":"realtime:room:shared","event":"postgres_changes","payload":{"data":{"table":"party_state","type":"UPDATE","record":{"id":1,"web_url":"https://radio.example.com"}}}}""",
            expectedJoinRef = "1",
        ) as SupabaseRealtimeEvent.PostgresChange
        assertEquals("party_state", pg.table)
        assertEquals("UPDATE", pg.eventType)
        assertEquals("https://radio.example.com", pg.record?.optString("web_url"))

        val broadcast = SupabaseRealtimeClient.parseIncomingFrame(
            """{"topic":"realtime:room:shared","event":"broadcast","payload":{"event":"room:broadcast","payload":{"channel":"ffxiv","event":"ffxiv_toggle","payload":{"on":true}}}}""",
            expectedJoinRef = "1",
        ) as SupabaseRealtimeEvent.Broadcast
        assertEquals("room:broadcast", broadcast.event)
        assertEquals("ffxiv", broadcast.payload.getString("channel"))

        val sys = SupabaseRealtimeClient.parseIncomingFrame(
            """{"topic":"realtime:room:shared","event":"system","payload":{"extension":"postgres_changes","status":"error","message":"Token expired"}}""",
            expectedJoinRef = "1",
        ) as SupabaseRealtimeEvent.SystemStatus
        assertEquals("error", sys.status)
        assertEquals("Token expired", sys.message)

        val closed = SupabaseRealtimeClient.parseIncomingFrame(
            """{"topic":"realtime:room:shared","event":"phx_close","payload":{}}""",
            expectedJoinRef = "1",
        )
        assertTrue(closed is SupabaseRealtimeEvent.ChannelClosed)
    }
}
