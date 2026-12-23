package com.example.data.remote

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class PublisherQuotaPlanDto(
    val id: String,
    val name: String,
    val targetDiamonds: String,
    val targetMicMinutes: Int,
    val rewardDiamonds: String,
    val diamondsMet: Boolean,
    val micTimeMet: Boolean,
    val eligible: Boolean,
    val diamondsRemaining: String,
    val micSecondsRemaining: Long,
    val micMinutes: Int,
    val claimed: Boolean,
    val claimedAt: String? = null
)

@JsonClass(generateAdapter = true)
data class PublisherQuotaSnapshotDto(
    val weekStartsAt: String,
    val weekEndsAt: String,
    val isActivePublisher: Boolean,
    val diamonds: String,
    val micSeconds: Long,
    val micMinutes: Int,
    val plans: List<PublisherQuotaPlanDto>
)

@JsonClass(generateAdapter = true)
data class PublisherQuotaClaimResponseDto(
    val claimed: Boolean? = null,
    val duplicate: Boolean? = null,
    val rewardDiamonds: String,
    val planId: String? = null
)

@JsonClass(generateAdapter = true)
data class PublisherQuotaHistoryItemDto(
    val id: String,
    val planId: String,
    val planName: String,
    val weekStartsAt: String,
    val weekEndsAt: String,
    val rewardDiamonds: String,
    val createdAt: String
)

@JsonClass(generateAdapter = true)
data class PublisherQuotaHistoryResponseDto(
    val page: Int,
    val pageSize: Int,
    val total: Int,
    val claims: List<PublisherQuotaHistoryItemDto>
)
