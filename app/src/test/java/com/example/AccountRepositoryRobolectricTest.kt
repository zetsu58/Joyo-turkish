package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.KarsimaDatabase
import com.example.data.local.SessionDataStore
import com.example.data.repository.AuthRateLimitException
import com.example.data.repository.LocalAccountRepository
import com.example.data.repository.SimpleRateLimiter
import com.example.domain.model.AccountStatus
import com.example.domain.model.Gender
import com.example.security.PasswordHasher
import com.example.security.TokenManager
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AccountRepositoryRobolectricTest {

    private lateinit var database: KarsimaDatabase
    private lateinit var repository: LocalAccountRepository
    private var currentTimeMillis = 1_765_600_000_000L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, KarsimaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val sessionStore = SessionDataStore(context)
        repository = LocalAccountRepository(
            dao = database.accountDao(),
            sessionDataStore = sessionStore,
            passwordHasher = PasswordHasher(iterations = 1_000),
            tokenManager = TokenManager(),
            rateLimiter = SimpleRateLimiter(maxAttempts = 5, windowMillis = 60_000L) { currentTimeMillis },
            clock = { currentTimeMillis }
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `register rejects under 18 and succeeds for adult with email verification and profile save`() = runTest {
        val underAge = repository.registerWithEmail(
            email = "genc@example.com",
            password = "Password123",
            birthDateIso = "2012-06-10",
            kvkkAccepted = true
        )
        assertTrue(underAge.isFailure)

        val reg = repository.registerWithEmail(
            email = "deniz@example.com",
            password = "Password123",
            birthDateIso = "1998-05-14",
            kvkkAccepted = true
        ).getOrThrow()

        assertEquals("deniz@example.com", reg.profile.email)
        assertFalse(reg.profile.emailVerified)

        val verified = repository.verifyEmailCode(reg.profile.id, reg.pendingVerificationCode).getOrThrow()
        assertTrue(verified.emailVerified)

        val saved = repository.saveProfile(
            userId = reg.profile.id,
            username = "deniz_kahve",
            birthDateIso = "1998-05-14",
            gender = Gender.WOMAN,
            country = "Türkiye",
            city = "İstanbul",
            bio = "Kafede sohbet etmeyi severim.",
            avatarUri = null,
            interests = listOf("Kahve", "Sinema", "Kitap")
        ).getOrThrow()

        assertEquals("deniz_kahve", saved.username)
        assertEquals(3, saved.interests.size)
        assertTrue(saved.isProfileComplete)
    }

    @Test
    fun `login rate limiting triggers after 5 failed attempts and freeze-delete lifecycle works`() = runTest {
        val reg = repository.registerWithEmail(
            email = "mert@example.com",
            password = "Password123",
            birthDateIso = "1997-04-20",
            kvkkAccepted = true
        ).getOrThrow()

        repeat(5) {
            val failed = repository.loginWithEmail("mert@example.com", "WrongPass1")
            assertTrue(failed.isFailure)
        }
        val sixth = repository.loginWithEmail("mert@example.com", "Password123")
        assertTrue(sixth.exceptionOrNull() is AuthRateLimitException)

        currentTimeMillis += 61_000L
        val success = repository.loginWithEmail("mert@example.com", "Password123").getOrThrow()
        assertEquals(AccountStatus.ACTIVE, success.status)

        repository.freezeAccount(reg.profile.id).getOrThrow()
        assertEquals(AccountStatus.FROZEN, repository.getUser(reg.profile.id)?.status)

        val reactivated = repository.loginWithEmail("mert@example.com", "Password123").getOrThrow()
        assertEquals(AccountStatus.ACTIVE, reactivated.status)

        val scheduledAt = repository.requestAccountDeletion(reg.profile.id).getOrThrow()
        val pending = repository.getUser(reg.profile.id)
        assertEquals(AccountStatus.PENDING_DELETION, pending?.status)
        assertEquals(scheduledAt, pending?.deletionScheduledAtMillis)

        currentTimeMillis = scheduledAt + 1_000L
        val purged = repository.purgeExpiredDeletions()
        assertEquals(1, purged)
        assertEquals(null, repository.getUser(reg.profile.id))
    }
}
