package com.example.audio

import android.content.Context
import io.livekit.android.LiveKit
import io.livekit.android.room.Room
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Owns one LiveKit room connection for the active JOYO voice room.
 * Tokens are obtained from the authenticated JOYO backend; no LiveKit secret is stored here.
 */
class LiveKitVoiceRoomSession(context: Context) {
    private val appContext = context.applicationContext
    private val mutex = Mutex()
    private var room: Room? = null
    private var activeRoomId: String? = null
    private var microphonePublishAllowed: Boolean = false

    suspend fun connect(
        roomId: String,
        serverUrl: String,
        participantToken: String,
        canPublishAudio: Boolean
    ) = mutex.withLock {
        require(serverUrl.startsWith("wss://") || serverUrl.startsWith("https://")) {
            "LiveKit sunucu adresi güvenli bir bağlantı olmalıdır."
        }
        room?.disconnect()
        room = null
        activeRoomId = null
        microphonePublishAllowed = false

        val nextRoom = LiveKit.create(appContext)
        try {
            nextRoom.connect(serverUrl, participantToken)
            // Joining never opens the microphone automatically. The user must explicitly unmute.
            nextRoom.localParticipant.setMicrophoneEnabled(false)
            room = nextRoom
            activeRoomId = roomId
            microphonePublishAllowed = canPublishAudio
        } catch (error: Throwable) {
            nextRoom.disconnect()
            throw error
        }
    }

    suspend fun updatePublishPermission(allowed: Boolean) = mutex.withLock {
        microphonePublishAllowed = allowed
        if (!allowed) room?.localParticipant?.setMicrophoneEnabled(false)
    }

    suspend fun setMicrophoneEnabled(enabled: Boolean): Boolean = mutex.withLock {
        val active = room ?: return@withLock false
        if (enabled && !microphonePublishAllowed) return@withLock false
        runCatching {
            active.localParticipant.setMicrophoneEnabled(enabled)
        }.getOrDefault(false)
    }

    suspend fun disconnect() = mutex.withLock {
        room?.disconnect()
        room = null
        activeRoomId = null
        microphonePublishAllowed = false
    }

    fun isConnectedTo(roomId: String): Boolean = activeRoomId == roomId && room != null
}
