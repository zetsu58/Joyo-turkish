package com.example

import com.example.data.repository.AuthRateLimitException
import com.example.data.repository.SimpleRateLimiter
import com.example.domain.model.Gender
import com.example.domain.model.UserProfile
import com.example.domain.validation.AccountValidators
import com.example.domain.validation.ValidationResult
import com.example.security.PasswordHasher
import com.example.security.TokenManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class AccountValidationUnitTest {

    @Test
    fun `age gate rejects under 18 and accepts exact 18th birthday`() {
        val refCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 13, 10, 0, 0)
        }
        assertFalse(AccountValidators.isAdult("2008-12-14", refCal))
        assertTrue(AccountValidators.isAdult("2008-12-13", refCal))
        assertFalse(AccountValidators.isAdult("2010-05-01", refCal))
        assertFalse(AccountValidators.isAdult("2026-02-30", refCal))
    }

    @Test
    fun `profile validation enforces 150 char bio and max 5 interests`() {
        val overBio = "a".repeat(151)
        assertTrue(AccountValidators.validateBio(overBio) is ValidationResult.Invalid)
        assertTrue(AccountValidators.validateBio("a".repeat(150)) is ValidationResult.Valid)

        val sixTags = listOf("Kahve", "Müzik", "Sinema", "Kitap", "Seyahat", "Spor")
        assertTrue(AccountValidators.validateInterests(sixTags) is ValidationResult.Invalid)
        assertTrue(AccountValidators.validateInterests(sixTags.take(5)) is ValidationResult.Valid)

        val validProfile = UserProfile(
            id = "u1",
            email = "test@example.com",
            username = "deniz_34",
            birthDateIso = "1998-05-14",
            gender = Gender.WOMAN,
            country = "Türkiye",
            city = "İstanbul",
            bio = "Kafede sohbet etmeyi severim.",
            interests = listOf("Kahve", "Sinema")
        )
        assertTrue(AccountValidators.validateProfileForSave(validProfile) is ValidationResult.Valid)
    }

    @Test
    fun `password hasher produces salted PBKDF2 hash and verifies safely`() {
        val hasher = PasswordHasher(iterations = 1_000)
        val first = hasher.hashPassword("Karsima2026!")
        val second = hasher.hashPassword("Karsima2026!")

        assertNotEquals(first.hashBase64, second.hashBase64)
        assertTrue(hasher.verifyPassword("Karsima2026!", first.hashBase64, first.saltBase64))
        assertFalse(hasher.verifyPassword("Yanlis123", first.hashBase64, first.saltBase64))
    }

    @Test
    fun `token manager issues short-lived access and 7-day refresh tokens`() {
        val manager = TokenManager()
        val now = 1_765_600_000_000L
        val tokens = manager.issueTokens(userId = "user_1", deviceId = "dev_1", nowMillis = now)

        val accessClaims = manager.parseClaims(tokens.accessToken)
        val refreshClaims = manager.parseClaims(tokens.refreshToken)
        assertNotNull(accessClaims)
        assertNotNull(refreshClaims)
        assertEquals("access", accessClaims?.typ)
        assertEquals("refresh", refreshClaims?.typ)
        assertEquals("user_1", accessClaims?.sub)
        assertEquals("dev_1", accessClaims?.did)
        assertFalse(manager.isAccessTokenExpired(tokens.accessExpiresAtMillis, now + 10_000L))
        assertTrue(manager.isAccessTokenExpired(tokens.accessExpiresAtMillis, now + TokenManager.ACCESS_TTL_MILLIS + 1L))
    }

    @Test
    fun `rate limiter blocks after 5 attempts within 60 seconds and recovers afterwards`() {
        var now = 1_000_000L
        val limiter = SimpleRateLimiter(maxAttempts = 5, windowMillis = 60_000L) { now }
        repeat(5) {
            limiter.checkAndRecord("login:test@example.com")
        }
        var blocked = false
        try {
            limiter.checkAndRecord("login:test@example.com")
        } catch (e: AuthRateLimitException) {
            blocked = true
            assertTrue(e.retryAfterSeconds in 1..60)
        }
        assertTrue(blocked)

        now += 61_000L
        limiter.checkAndRecord("login:test@example.com")
    }
    @Test
    fun `birth date parser rejects impossible dates and accepts leap day`() {
        assertTrue(AccountValidators.parseBirthDate("2000-02-29") != null)
        assertTrue(AccountValidators.parseBirthDate("1900-02-29") == null)
        assertTrue(AccountValidators.parseBirthDate("2024-04-31") == null)
        assertTrue(AccountValidators.parseBirthDate("2024-13-01") == null)
        assertTrue(AccountValidators.parseBirthDate("1899-12-31") == null)
        assertTrue(AccountValidators.parseBirthDate("2024/01/01") == null)
    }

    @Test
    fun `age validation rejects future dates and ages above 110`() {
        val refCal = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.DECEMBER, 13, 12, 0, 0)
        }
        assertTrue(AccountValidators.validateBirthDateAndAge("2027-01-01", refCal) is ValidationResult.Invalid)
        assertTrue(AccountValidators.validateBirthDateAndAge("1916-12-13", refCal) is ValidationResult.Valid)
        assertTrue(AccountValidators.validateBirthDateAndAge("1915-12-12", refCal) is ValidationResult.Invalid)
    }

}
