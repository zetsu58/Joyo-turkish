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

        val nextRoom = LiveKit.create(appContext)
        try {
            nextRoom.connect(serverUrl, participantToken)
            // Joining never opens the microphone automatically. The user must explicitly unmute.
            if (!nextRoom.localParticipant.setMicrophoneEnabled(false)) {
                throw IllegalStateException("Mikrofon başlangıçta sessize alınamadı.")
            }
            room = nextRoom
            activeRoomId = roomId
        } catch (error: Throwable) {
            nextRoom.disconnect()
            throw error
        }
    }

    suspend fun setMicrophoneEnabled(enabled: Boolean): Boolean = mutex.withLock {
        val active = room ?: return@withLock false
        active.localParticipant.setMicrophoneEnabled(enabled)
    }

    suspend fun disconnect() = mutex.withLock {
        room?.disconnect()
        room = null
        activeRoomId = null
    }

    fun isConnectedTo(roomId: String): Boolean = activeRoomId == roomId && room != null
}
