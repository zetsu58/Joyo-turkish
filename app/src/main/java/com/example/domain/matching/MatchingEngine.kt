package com.example.domain.matching

import com.example.domain.model.AccountStatus
import com.example.domain.model.FilterRelaxLevel
import com.example.domain.model.MatchFilter
import com.example.domain.model.PeerCandidate
import com.example.domain.model.UserProfile
import com.example.domain.validation.AccountValidators
import java.util.Calendar

sealed interface NextSwipeDecision {
    data object Allowed : NextSwipeDecision
    data class RateLimited(val cooldownSeconds: Long) : NextSwipeDecision
}

/**
 * Hızlı "Sonraki" kötüye kullanımını sınırlar:
 * Dakikada en çok 20 geçiş; aşılırsa 30 saniye bekleme uygular.
 */
class NextSwipeRateLimiter(
    private val maxTransitionsPerMinute: Int = 20,
    private val windowMillis: Long = 60_000L,
    private val cooldownMillis: Long = 30_000L,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private val timestamps = mutableListOf<Long>()
    private var blockedUntilMillis: Long = 0L

    @Synchronized
    fun tryAdvance(): NextSwipeDecision {
        val now = clock()
        if (now < blockedUntilMillis) {
            val remaining = ((blockedUntilMillis - now + 999L) / 1000L).coerceAtLeast(1L)
            return NextSwipeDecision.RateLimited(remaining)
        }
        timestamps.removeAll { now - it > windowMillis }
        if (timestamps.size >= maxTransitionsPerMinute) {
            blockedUntilMillis = now + cooldownMillis
            timestamps.clear()
            return NextSwipeDecision.RateLimited((cooldownMillis / 1000L).coerceAtLeast(1L))
        }
        timestamps.add(now)
        return NextSwipeDecision.Allowed
    }

    @Synchronized
    fun remainingCooldownSeconds(): Long {
        val now = clock()
        if (now >= blockedUntilMillis) return 0L
        return ((blockedUntilMillis - now + 999L) / 1000L).coerceAtLeast(1L)
    }

    @Synchronized
    fun reset() {
        timestamps.clear()
        blockedUntilMillis = 0L
    }
}

object MatchingEngine {
    private const val ONE_WEEK_MILLIS = 7L * 24L * 60L * 60L * 1000L

    fun findBestMatch(
        requester: UserProfile,
        requesterFilter: MatchFilter,
        candidates: List<PeerCandidate>,
        excludedUserIds: Set<String>,
        recentPeerIds: List<String>,
        relaxLevel: FilterRelaxLevel,
        nowMillis: Long = System.currentTimeMillis(),
        referenceCalendar: Calendar = Calendar.getInstance().apply { timeInMillis = nowMillis }
    ): PeerCandidate? {
        val requesterAge = parseAge(requester.birthDateIso, referenceCalendar) ?: return null
        if (requesterAge < AccountValidators.MIN_AGE) return null

        val recentSet = recentPeerIds.take(10).toSet()
        val isNewUserFirstWeek = requester.createdAtMillis > 0L &&
            (nowMillis - requester.createdAtMillis) <= ONE_WEEK_MILLIS

        val eligible = candidates.filter { candidate ->
            val peer = candidate.profile
            if (peer.id == requester.id) return@filter false
            if (peer.status != AccountStatus.ACTIVE) return@filter false
            if (peer.id in excludedUserIds) return@filter false
            if (peer.id in recentSet) return@filter false
            if (candidate.mode != requesterFilter.mode) return@filter false

            val peerAge = parseAge(peer.birthDateIso, referenceCalendar) ?: return@filter false
            if (peerAge < AccountValidators.MIN_AGE) return@filter false

            val requesterAcceptsPeer = filterMatchesProfile(
                filter = requesterFilter,
                target = peer,
                targetAge = peerAge,
                relaxLevel = relaxLevel
            )
            val peerAcceptsRequester = filterMatchesProfile(
                filter = candidate.filter,
                target = requester,
                targetAge = requesterAge,
                relaxLevel = FilterRelaxLevel.NONE
            )
            requesterAcceptsPeer && peerAcceptsRequester
        }

        if (eligible.isEmpty()) return null

        return eligible.maxByOrNull { candidate ->
            scoreCandidate(
                requester = requester,
                candidate = candidate,
                isNewUserFirstWeek = isNewUserFirstWeek
            )
        }
    }

    fun filterMatchesProfile(
        filter: MatchFilter,
        target: UserProfile,
        targetAge: Int,
        relaxLevel: FilterRelaxLevel
    ): Boolean {
        if (!filter.genderFilter.matches(target.gender)) return false
        if (targetAge !in filter.minAge..filter.maxAge) return false

        if (relaxLevel != FilterRelaxLevel.COUNTRY_RELAXED &&
            filter.country != "Hepsi" &&
            !filter.country.equals(target.country, ignoreCase = true)
        ) {
            return false
        }

        if (relaxLevel == FilterRelaxLevel.NONE &&
            filter.city != "Hepsi" &&
            !filter.city.equals(target.city, ignoreCase = true)
        ) {
            return false
        }
        return true
    }

    private fun scoreCandidate(
        requester: UserProfile,
        candidate: PeerCandidate,
        isNewUserFirstWeek: Boolean
    ): Int {
        var score = 0
        if (candidate.profile.phoneVerified) score += 25
        if (candidate.profile.biometricVerified) score += 20
        if (candidate.profile.voiceVerified) score += 10
        if (candidate.isVip) score += 20
        val sharedInterests = requester.interests.intersect(candidate.profile.interests.toSet()).size
        score += sharedInterests * 8

        if (isNewUserFirstWeek) {
            // İlk hafta yeni kullanıcılara şikayeti az ve güvenilir kullanıcılarla eşleşme önceliği
            if (candidate.totalReports == 0 && candidate.reportCountLast24h == 0) {
                score += 60
            } else {
                score -= candidate.totalReports * 30
            }
        } else {
            score -= candidate.reportCountLast24h * 15
        }

        if (!candidate.isSimulatedLocalPeer) {
            score += 100
        }
        return score
    }

    private fun parseAge(birthDateIso: String, referenceCalendar: Calendar): Int? {
        val parsed = AccountValidators.parseBirthDate(birthDateIso) ?: return null
        return AccountValidators.calculateAgeYears(parsed.first, parsed.second, parsed.third, referenceCalendar)
    }
}
