package com.example.data.remote

import com.squareup.moshi.Moshi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomModerationDtosTest {
    private val moshi = Moshi.Builder().build()

    @Test
    fun parsesParticipantMuteStateWithBackwardCompatibleDefault() {
        val withMute = """{"participantKey":"0123456789abcdef0123456789abcdef01234567","displayName":"Gizli Kişi","role":"SPEAKER","seatIndex":2,"joinedAt":"2026-12-23T10:00:00.000Z","isMuted":true}"""
        val legacy = """{"participantKey":"0123456789abcdef0123456789abcdef01234567","displayName":"Joyo üyesi","role":"LISTENER","seatIndex":null,"joinedAt":"2026-12-23T10:00:00.000Z"}"""
        val adapter = moshi.adapter(VoiceRoomParticipantDto::class.java)

        assertTrue(adapter.fromJson(withMute)!!.isMuted)
        assertFalse(adapter.fromJson(legacy)!!.isMuted)
    }

    @Test
    fun parsesTimedAndPermanentBanResponses() {
        val adapter = moshi.adapter(RoomBanResponseDto::class.java)
        val timed = adapter.fromJson("""{"accepted":true,"actionId":"11111111-1111-4111-8111-111111111111","expiresAt":"2026-12-24T10:00:00.000Z"}""")!!
        val permanent = adapter.fromJson("""{"accepted":true,"actionId":"22222222-2222-4222-8222-222222222222","expiresAt":null}""")!!

        assertTrue(timed.accepted)
        assertEquals("11111111-1111-4111-8111-111111111111", timed.actionId)
        assertEquals("2026-12-24T10:00:00.000Z", timed.expiresAt)
        assertNull(permanent.expiresAt)
    }

    @Test
    fun parsesModerationHistoryAndOpaqueActionKey() {
        val json = """{"actions":[{"id":"33333333-3333-4333-8333-333333333333","participantKey":"0123456789abcdef0123456789abcdef01234567","action":"BAN","reason":"Spam","createdAt":"2026-12-23T10:00:00.000Z","expiresAt":null,"revokedAt":null}]}"""
        val history = moshi.adapter(RoomModerationActionsResponseDto::class.java).fromJson(json)!!

        assertEquals(1, history.actions.size)
        assertEquals("BAN", history.actions.single().action)
        assertEquals("0123456789abcdef0123456789abcdef01234567", history.actions.single().participantKey)
        assertNull(history.actions.single().revokedAt)
    }

    @Test
    fun moderationRequestUsesOpaqueKeyAndSupportsTimedBan() {
        val json = moshi.adapter(RoomModerationRequestDto::class.java).toJson(
            RoomModerationRequestDto(
                participantKey = "0123456789abcdef0123456789abcdef01234567",
                reason = "Spam",
                durationHours = 24
            )
        )

        assertTrue(json.contains("\"participantKey\""))
        assertTrue(json.contains("\"durationHours\":24"))
        assertFalse(json.contains("targetUserId"))
    }

    @Test
    fun moderatorRequestCarriesOnlyRoomScopedParticipantKey() {
        val json = moshi.adapter(RoomModeratorRequestDto::class.java)
            .toJson(RoomModeratorRequestDto("0123456789abcdef0123456789abcdef01234567", true, "Güvenilir ekip üyesi"))

        assertTrue(json.contains("\"participantKey\""))
        assertTrue(json.contains("\"moderator\":true"))
        assertFalse(json.contains("targetUserId"))
    }
}
