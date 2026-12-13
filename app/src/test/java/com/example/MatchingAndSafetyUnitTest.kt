package com.example

import com.example.domain.matching.MatchingEngine
import com.example.domain.matching.NextSwipeDecision
import com.example.domain.matching.NextSwipeRateLimiter
import com.example.domain.model.AccountStatus
import com.example.domain.model.CallMode
import com.example.domain.model.FilterRelaxLevel
import com.example.domain.model.Gender
import com.example.domain.model.GenderFilter
import com.example.domain.model.MatchFilter
import com.example.domain.model.PeerCandidate
import com.example.domain.model.ReportReason
import com.example.domain.model.UserProfile
import com.example.domain.model.VoiceVibe
import com.example.safety.AudioSafetyVerdict
import com.example.safety.SafetyModerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class MatchingAndSafetyUnitTest {

    private fun fixedCalendar(): Calendar = Calendar.getInstance().apply {
        set(2026, Calendar.MAY, 15, 12, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }

    private fun user(
        id: String,
        gender: Gender = Gender.WOMAN,
        country: String = "Türkiye",
        city: String = "İstanbul",
        birthDateIso: String = "1998-04-10",
        phoneVerified: Boolean = false,
        biometricVerified: Boolean = false,
        voiceVerified: Boolean = false,
        createdAtMillis: Long = 0L,
        interests: List<String> = listOf("Kahve")
    ) = UserProfile(
        id = id,
        email = "$id@joyo.test",
        username = id,
        birthDateIso = birthDateIso,
        gender = gender,
        country = country,
        city = city,
        phoneVerified = phoneVerified,
        biometricVerified = biometricVerified,
        voiceVerified = voiceVerified,
        status = AccountStatus.ACTIVE,
        interests = interests,
        createdAtMillis = createdAtMillis
    )

    @Test
    fun `mutual filter matching requires both requester and peer filters to accept each other`() {
        val cal = fixedCalendar()
        val me = user("me", gender = Gender.MAN, country = "Türkiye", city = "İstanbul")
        val acceptsAll = PeerCandidate(
            profile = user("elif", gender = Gender.WOMAN, country = "Türkiye", city = "İstanbul"),
            filter = MatchFilter(mode = CallMode.AUDIO, genderFilter = GenderFilter.ALL, country = "Türkiye", city = "İstanbul"),
            mode = CallMode.AUDIO
        )
        val wantsOnlyWoman = PeerCandidate(
            profile = user("zeynep", gender = Gender.WOMAN, country = "Türkiye", city = "İstanbul"),
            filter = MatchFilter(mode = CallMode.AUDIO, genderFilter = GenderFilter.WOMAN, country = "Türkiye", city = "İstanbul"),
            mode = CallMode.AUDIO
        )

        val match = MatchingEngine.findBestMatch(
            requester = me,
            requesterFilter = MatchFilter(mode = CallMode.AUDIO, genderFilter = GenderFilter.WOMAN, country = "Türkiye", city = "İstanbul"),
            candidates = listOf(wantsOnlyWoman, acceptsAll),
            excludedUserIds = emptySet(),
            recentPeerIds = emptyList(),
            relaxLevel = FilterRelaxLevel.NONE,
            referenceCalendar = cal
        )
        assertEquals("elif", match?.profile?.id)
    }

    @Test
    fun `blocked users and last 10 recent peers are strictly excluded`() {
        val cal = fixedCalendar()
        val me = user("me", gender = Gender.MAN)
        val candidates = (1..12).map { idx ->
            PeerCandidate(
                profile = user("peer_$idx", gender = Gender.WOMAN),
                filter = MatchFilter(mode = CallMode.AUDIO),
                mode = CallMode.AUDIO
            )
        }
        val excluded = setOf("peer_11")
        val recent10 = (1..10).map { "peer_$it" }

        val match = MatchingEngine.findBestMatch(
            requester = me,
            requesterFilter = MatchFilter(mode = CallMode.AUDIO),
            candidates = candidates,
            excludedUserIds = excluded,
            recentPeerIds = recent10,
            relaxLevel = FilterRelaxLevel.NONE,
            referenceCalendar = cal
        )
        assertEquals("peer_12", match?.profile?.id)
    }

    @Test
    fun `gradual filter relaxation expands city then country after 30s and 45s thresholds`() {
        val cal = fixedCalendar()
        val me = user("me", gender = Gender.MAN, country = "Türkiye", city = "İstanbul")
        val ankaraPeer = PeerCandidate(
            profile = user("ankara_peer", gender = Gender.WOMAN, country = "Türkiye", city = "Ankara"),
            filter = MatchFilter(mode = CallMode.AUDIO, country = "Hepsi", city = "Hepsi"),
            mode = CallMode.AUDIO
        )
        val berlinPeer = PeerCandidate(
            profile = user("berlin_peer", gender = Gender.WOMAN, country = "Almanya", city = "Berlin"),
            filter = MatchFilter(mode = CallMode.AUDIO, country = "Hepsi", city = "Hepsi"),
            mode = CallMode.AUDIO
        )
        val strictFilter = MatchFilter(mode = CallMode.AUDIO, country = "Türkiye", city = "İstanbul")

        assertNull(
            MatchingEngine.findBestMatch(
                requester = me,
                requesterFilter = strictFilter,
                candidates = listOf(ankaraPeer, berlinPeer),
                excludedUserIds = emptySet(),
                recentPeerIds = emptyList(),
                relaxLevel = FilterRelaxLevel.NONE,
                referenceCalendar = cal
            )
        )

        val cityRelaxed = MatchingEngine.findBestMatch(
            requester = me,
            requesterFilter = strictFilter,
            candidates = listOf(ankaraPeer, berlinPeer),
            excludedUserIds = emptySet(),
            recentPeerIds = emptyList(),
            relaxLevel = FilterRelaxLevel.CITY_RELAXED,
            referenceCalendar = cal
        )
        assertEquals("ankara_peer", cityRelaxed?.profile?.id)

        val countryRelaxed = MatchingEngine.findBestMatch(
            requester = me,
            requesterFilter = strictFilter,
            candidates = listOf(berlinPeer),
            excludedUserIds = emptySet(),
            recentPeerIds = emptyList(),
            relaxLevel = FilterRelaxLevel.COUNTRY_RELAXED,
            referenceCalendar = cal
        )
        assertEquals("berlin_peer", countryRelaxed?.profile?.id)
    }

    @Test
    fun `first week and biometric verified voice users gain matching priority`() {
        val cal = fixedCalendar()
        val now = cal.timeInMillis
        val newUser = user("newbie", gender = Gender.MAN, createdAtMillis = now - 2L * 24L * 60L * 60L * 1000L)
        val unverifiedPeer = PeerCandidate(
            profile = user("unverified", gender = Gender.WOMAN, phoneVerified = false, biometricVerified = false, voiceVerified = false),
            filter = MatchFilter(mode = CallMode.AUDIO, vibe = VoiceVibe.MUZIK),
            mode = CallMode.AUDIO,
            totalReports = 1,
            reportCountLast24h = 0
        )
        val biometricTrustedPeer = PeerCandidate(
            profile = user("trusted", gender = Gender.WOMAN, phoneVerified = true, biometricVerified = true, voiceVerified = true),
            filter = MatchFilter(mode = CallMode.AUDIO, vibe = VoiceVibe.MUZIK),
            mode = CallMode.AUDIO,
            totalReports = 0,
            reportCountLast24h = 0
        )

        val picked = MatchingEngine.findBestMatch(
            requester = newUser,
            requesterFilter = MatchFilter(mode = CallMode.AUDIO, vibe = VoiceVibe.MUZIK),
            candidates = listOf(unverifiedPeer, biometricTrustedPeer),
            excludedUserIds = emptySet(),
            recentPeerIds = emptyList(),
            relaxLevel = FilterRelaxLevel.NONE,
            nowMillis = now,
            referenceCalendar = cal
        )
        assertEquals("trusted", picked?.profile?.id)
    }

    @Test
    fun `next swipe rate limiter allows 20 per minute and enforces 30s cooldown on 21st`() {
        var now = 1_000_000L
        val limiter = NextSwipeRateLimiter(
            maxTransitionsPerMinute = 20,
            windowMillis = 60_000L,
            cooldownMillis = 30_000L,
            clock = { now }
        )

        repeat(20) {
            assertEquals(NextSwipeDecision.Allowed, limiter.tryAdvance())
            now += 500L
        }
        val limited = limiter.tryAdvance()
        assertTrue(limited is NextSwipeDecision.RateLimited)
        assertEquals(30L, (limited as NextSwipeDecision.RateLimited).cooldownSeconds)

        now += 31_000L
        assertEquals(NextSwipeDecision.Allowed, limiter.tryAdvance())
    }

    @Test
    fun `safety moderator force ends high audio abuse or underage risk samples and sanitizes xss chat`() {
        val safe = SafetyModerator.evaluateAudioSample(abuseAudioScore = 0.1f, underageRiskScore = 0.05f)
        assertEquals(AudioSafetyVerdict.SAFE, safe.verdict)

        val abuse = SafetyModerator.evaluateAudioSample(abuseAudioScore = 0.85f, underageRiskScore = 0.1f)
        assertTrue(abuse.shouldForceEndCall)
        assertEquals(ReportReason.INAPPROPRIATE_AUDIO, SafetyModerator.mappedReportReasonForSafetyViolation(abuse.verdict))

        val underage = SafetyModerator.evaluateAudioSample(abuseAudioScore = 0.1f, underageRiskScore = 0.75f)
        assertTrue(underage.shouldForceEndCall)
        assertEquals(ReportReason.UNDERAGE_SUSPICION, SafetyModerator.mappedReportReasonForSafetyViolation(underage.verdict))

        val sanitized = SafetyModerator.sanitizePlainText("  <script>alert(1)</script>Merhaba Joyo!  ", 500)
        assertEquals("alert(1)Merhaba Joyo!", sanitized)
        assertNotNull(SafetyModerator.sanitizePlainText("a".repeat(600), 500))
        assertEquals(500, SafetyModerator.sanitizePlainText("a".repeat(600), 500).length)
    }
}
