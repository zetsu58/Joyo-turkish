package com.example.data.remote

import com.squareup.moshi.JsonClass

/**
 * Bölüm 7: Socket.IO Olay Sözleşmesi (İstemci <-> Sunucu)
 * İstemci -> Sunucu: join(mode, filters), next, signal(sdp|candidate), chat(text), report(reason, note), leave
 * Sunucu -> İstemci: waiting, matched({initiator, peerProfile, iceServers}), signal, chat, partner-left, force-end(reason), rate-limited(seconds)
 */
@JsonClass(generateAdapter = true)
data class SocketJoinPayload(
    val mode: String,
    val genderFilter: String,
    val country: String,
    val city: String,
    val minAge: Int,
    val maxAge: Int
)

@JsonClass(generateAdapter = true)
data class SocketSignalPayload(
    val sessionId: String,
    val type: String, // "offer", "answer", "candidate"
    val sdpOrCandidate: String
)

@JsonClass(generateAdapter = true)
data class SocketChatPayload(
    val sessionId: String,
    val text: String
)

@JsonClass(generateAdapter = true)
data class SocketReportPayload(
    val sessionId: String,
    val targetUserId: String,
    val reason: String,
    val note: String
)

@JsonClass(generateAdapter = true)
data class EphemeralIceServerDto(
    val urls: List<String>,
    val username: String? = null,
    val credential: String? = null,
    val expiresAtMillis: Long? = null
)

sealed interface SignalingOutboundEvent {
    data class Join(val payload: SocketJoinPayload) : SignalingOutboundEvent
    data object Next : SignalingOutboundEvent
    data class Signal(val payload: SocketSignalPayload) : SignalingOutboundEvent
    data class Chat(val payload: SocketChatPayload) : SignalingOutboundEvent
    data class Report(val payload: SocketReportPayload) : SignalingOutboundEvent
    data object Leave : SignalingOutboundEvent
}

sealed interface SignalingInboundEvent {
    data class Waiting(val queuePosition: Int, val onlineCount: Int) : SignalingInboundEvent
    data class Matched(
        val sessionId: String,
        val initiator: Boolean,
        val peerUserId: String,
        val iceServers: List<EphemeralIceServerDto>
    ) : SignalingInboundEvent
    data class Signal(val payload: SocketSignalPayload) : SignalingInboundEvent
    data class Chat(val senderId: String, val text: String, val sentAtMillis: Long) : SignalingInboundEvent
    data object PartnerLeft : SignalingInboundEvent
    data class ForceEnd(val reason: String) : SignalingInboundEvent
    data class RateLimited(val retryAfterSeconds: Long) : SignalingInboundEvent
}
