package com.example.data.remote

import com.squareup.moshi.JsonClass

/**
 * Server-calculated monthly agency incentive snapshot.
 * All monetary/diamond amounts are supplied by the backend; Android only formats them.
 */
@JsonClass(generateAdapter = true)
data class AgencyIncentiveSnapshotDto(
    val periodStartsAt: String,
    val periodEndsAt: String,
    val calculatedAt: String? = null,
    val periodTimeZone: String? = null,
    val eligibleDiamonds: String,
    val activePublishers: Int,
    val p2RatePercent: Int,
    val p2NextTargetDiamonds: String?,
    val p2NextRatePercent: Int?,
    val p3RatePercent: Int,
    val totalRatePercent: Int,
    val p3NextPublisherTarget: Int?,
    val p3NextRatePercent: Int?,
    val estimatedRewardDiamonds: String,
    val estimatedRewardTry: Double?,
    val usdTryRate: Double?,
    val diamondsPerUsd: Int?,
    val isFinalized: Boolean,
    val activePublisherMinDiamonds: String? = null,
    val policyVersion: String? = null
)
