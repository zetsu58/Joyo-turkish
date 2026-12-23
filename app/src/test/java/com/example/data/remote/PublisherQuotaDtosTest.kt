package com.example.data.remote

import com.squareup.moshi.Moshi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PublisherQuotaDtosTest {
    private val moshi = Moshi.Builder().build()

    @Test
    fun parsesServerQuotaProgressAndRewardFields() {
        val json = """
            {
              "weekStartsAt":"2026-12-21T00:00:00.000Z",
              "weekEndsAt":"2026-12-28T00:00:00.000Z",
              "isActivePublisher":true,
              "diamonds":"620",
              "micSeconds":7200,
              "micMinutes":120,
              "plans":[{
                "id":"e3f8fbd2-ef28-4df7-aaf7-4a2e11319a10",
                "name":"Başlangıç",
                "targetDiamonds":"500",
                "targetMicMinutes":120,
                "rewardDiamonds":"50",
                "diamondsMet":true,
                "micTimeMet":true,
                "eligible":true,
                "diamondsRemaining":"0",
                "micSecondsRemaining":0,
                "micMinutes":120,
                "claimed":false,
                "claimedAt":null
              }]
            }
        """.trimIndent()

        val snapshot = moshi.adapter(PublisherQuotaSnapshotDto::class.java).fromJson(json)!!

        assertTrue(snapshot.isActivePublisher)
        assertEquals("620", snapshot.diamonds)
        assertEquals(120, snapshot.micMinutes)
        assertEquals(1, snapshot.plans.size)
        assertTrue(snapshot.plans.single().eligible)
        assertEquals("50", snapshot.plans.single().rewardDiamonds)
        assertFalse(snapshot.plans.single().claimed)
    }

    @Test
    fun parsesClaimHistoryAndDuplicateClaimResponse() {
        val historyJson = """
            {"page":1,"pageSize":20,"total":1,"claims":[{
              "id":"a7b0a9b1-ef80-4d80-a72c-8b2a2a90fd34",
              "planId":"e3f8fbd2-ef28-4df7-aaf7-4a2e11319a10",
              "planName":"Başlangıç",
              "weekStartsAt":"2026-12-21T00:00:00.000Z",
              "weekEndsAt":"2026-12-28T00:00:00.000Z",
              "rewardDiamonds":"50",
              "createdAt":"2026-12-23T12:00:00.000Z"
            }]}
        """.trimIndent()
        val claimJson = """{"claimed":true,"duplicate":true,"rewardDiamonds":"50"}"""

        val history = moshi.adapter(PublisherQuotaHistoryResponseDto::class.java).fromJson(historyJson)!!
        val claim = moshi.adapter(PublisherQuotaClaimResponseDto::class.java).fromJson(claimJson)!!

        assertEquals(1, history.total)
        assertEquals("Başlangıç", history.claims.single().planName)
        assertTrue(claim.claimed == true)
        assertTrue(claim.duplicate == true)
        assertEquals("50", claim.rewardDiamonds)
    }
}
