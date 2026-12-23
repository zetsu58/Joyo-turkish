package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.data.local.AccountDao
import com.example.data.local.FeatureDao
import com.example.data.local.SessionDataStore
import com.example.data.local.SessionEntity
import com.example.data.local.StoredSessionState
import com.example.data.local.UserEntity
import com.example.data.local.UserWithInterests
import com.example.data.local.VerificationCodeEntity
import com.example.domain.model.AccountStatus
import com.example.domain.model.Gender
import com.example.domain.model.RegistrationResult
import com.example.domain.model.SessionTokens
import com.example.domain.model.UserProfile
import com.example.domain.validation.AccountValidators
import com.example.domain.validation.ValidationResult
import com.example.security.PasswordHasher
import com.example.security.TokenManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.security.SecureRandom
import java.util.UUID

class GoogleRegistrationDetailsRequiredException : IllegalStateException("Google ile ilk kayıtta doğum tarihi ve KVKK onayı gereklidir.")

class AuthRateLimitException(val retryAfterSeconds: Long) :
    IllegalStateException("Çok fazla deneme yaptınız. Lütfen $retryAfterSeconds saniye bekleyin.")

class SimpleRateLimiter(
    private val maxAttempts: Int = 5,
    private val windowMillis: Long = 60_000L,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private val attempts = mutableMapOf<String, MutableList<Long>>()

    @Synchronized
    fun checkAndRecord(key: String) {
        val now = clock()
        val list = attempts.getOrPut(key) { mutableListOf() }
        list.removeAll { now - it > windowMillis }
        if (list.size >= maxAttempts) {
            val oldest = list.minOrNull() ?: now
            val waitSeconds = ((windowMillis - (now - oldest)) / 1000L).coerceAtLeast(1L)
            throw AuthRateLimitException(waitSeconds)
        }
        list.add(now)
    }

    @Synchronized
    fun reset(key: String) {
        attempts.remove(key)
    }
}

interface AccountRepository {
    val sessionFlow: Flow<StoredSessionState>
    fun observeUser(userId: String): Flow<UserProfile?>
    suspend fun getUser(userId: String): UserProfile?
    suspend fun purgeExpiredDeletions(): Int

    suspend fun registerWithEmail(
        email: String,
        password: String,
        birthDateIso: String,
        kvkkAccepted: Boolean
    ): Result<RegistrationResult>

    suspend fun loginWithEmail(email: String, password: String): Result<UserProfile>
    suspend fun verifyEmailCode(userId: String, code: String): Result<UserProfile>
    suspend fun resendEmailVerificationCode(userId: String): Result<String>

    suspend fun requestPasswordReset(email: String): Result<String>
    suspend fun confirmPasswordReset(email: String, code: String, newPassword: String): Result<Unit>

    suspend fun findUserByGoogleId(googleId: String): UserProfile?
    suspend fun signInWithGoogle(
        googleId: String,
        email: String,
        birthDateIso: String?,
        kvkkAccepted: Boolean,
        idToken: String? = null
    ): Result<UserProfile>

    suspend fun saveProfile(
        userId: String,
        username: String,
        birthDateIso: String,
        gender: Gender,
        country: String,
        city: String,
        bio: String,
        avatarUri: String?,
        interests: List<String>
    ): Result<UserProfile>

    suspend fun requestPhoneVerification(userId: String, phoneNumber: String): Result<String>
    suspend fun confirmPhoneVerification(userId: String, phoneNumber: String, code: String): Result<UserProfile>

    suspend fun refreshAccessTokenIfNeeded(userId: String): Result<SessionTokens>
    suspend fun copyPickedAvatarToInternalStorage(context: Context, userId: String, sourceUri: Uri): Result<String>

    suspend fun freezeAccount(userId: String): Result<Unit>
    suspend fun requestAccountDeletion(userId: String): Result<Long>
    suspend fun logout(userId: String?)
}

open class LocalAccountRepository(
    private val dao: AccountDao,
    private val sessionDataStore: SessionDataStore,
    private val featureDao: FeatureDao? = null,
    private val passwordHasher: PasswordHasher = PasswordHasher(),
    private val tokenManager: TokenManager = TokenManager(),
    private val rateLimiter: SimpleRateLimiter = SimpleRateLimiter(),
    private val clock: () -> Long = { System.currentTimeMillis() }
) : AccountRepository {

    private val random = SecureRandom()

    override val sessionFlow: Flow<StoredSessionState> = sessionDataStore.sessionFlow

    override fun observeUser(userId: String): Flow<UserProfile?> =
        dao.observeUserWithInterests(userId).map { it?.toDomain() }

    override suspend fun getUser(userId: String): UserProfile? =
        dao.getUserWithInterests(userId)?.toDomain()

    override suspend fun purgeExpiredDeletions(): Int =
        dao.purgeExpiredDeletions(clock())

    override suspend fun registerWithEmail(
        email: String,
        password: String,
        birthDateIso: String,
        kvkkAccepted: Boolean
    ): Result<RegistrationResult> = runCatching {
        val normalizedEmail = email.trim().lowercase()
        rateLimiter.checkAndRecord("register:$normalizedEmail")

        when (val emailCheck = AccountValidators.validateEmail(normalizedEmail)) {
            is ValidationResult.Invalid -> throw IllegalArgumentException(emailCheck.message)
            ValidationResult.Valid -> Unit
        }
        when (val passCheck = AccountValidators.validatePassword(password)) {
            is ValidationResult.Invalid -> throw IllegalArgumentException(passCheck.message)
            ValidationResult.Valid -> Unit
        }
        when (val ageCheck = AccountValidators.validateBirthDateAndAge(birthDateIso)) {
            is ValidationResult.Invalid -> throw IllegalArgumentException(ageCheck.message)
            ValidationResult.Valid -> Unit
        }
        if (!kvkkAccepted) {
            throw IllegalArgumentException("Devam etmek için kuralları ve KVKK aydınlatma metnini onaylayın.")
        }

        val existing = dao.getUserByEmail(normalizedEmail)
        if (existing != null) {
            throw IllegalStateException("Bu e-posta adresiyle kayıtlı bir hesap zaten var.")
        }

        val deviceId = sessionDataStore.getOrCreateDeviceId()
        if (featureDao != null) {
            if (featureDao.isIdentifierBanned("EMAIL", normalizedEmail) ||
                featureDao.isIdentifierBanned("DEVICE", deviceId)
            ) {
                throw IllegalStateException("Bu e-posta veya cihaz kalıcı olarak engellendiği için yeni hesap açılamaz.")
            }
        }

        val now = clock()
        val userId = UUID.randomUUID().toString()
        val hashResult = passwordHasher.hashPassword(password)
        val user = UserEntity(
            id = userId,
            email = normalizedEmail,
            passwordHash = hashResult.hashBase64,
            passwordSalt = hashResult.saltBase64,
            birthDateIso = birthDateIso,
            kvkkAcceptedAtMillis = now,
            status = AccountStatus.ACTIVE.name,
            createdAtMillis = now,
            lastSeenAtMillis = now
        )
        dao.insertUser(user)

        val code = generateSixDigitCode()
        dao.insertVerificationCode(
            VerificationCodeEntity(
                id = UUID.randomUUID().toString(),
                userId = userId,
                purpose = PURPOSE_EMAIL_VERIFY,
                target = normalizedEmail,
                code = code,
                expiresAtMillis = now + CODE_TTL_MILLIS
            )
        )

        val tokens = tokenManager.issueTokens(userId = userId, deviceId = deviceId, nowMillis = now)
        dao.upsertSession(
            SessionEntity(
                userId = userId,
                deviceId = deviceId,
                refreshToken = tokens.refreshToken,
                updatedAtMillis = now
            )
        )
        sessionDataStore.saveSession(tokens)
        rateLimiter.reset("register:$normalizedEmail")

        RegistrationResult(
            profile = dao.getUserWithInterests(userId)!!.toDomain(),
            tokens = tokens,
            pendingVerificationCode = code
        )
    }

    override suspend fun loginWithEmail(email: String, password: String): Result<UserProfile> = runCatching {
        val normalizedEmail = email.trim().lowercase()
        rateLimiter.checkAndRecord("login:$normalizedEmail")

        if (normalizedEmail.isEmpty() || password.isEmpty()) {
            throw IllegalArgumentException("E-posta ve şifre alanlarını doldurun.")
        }

        val user = dao.getUserByEmail(normalizedEmail)
            ?: throw IllegalArgumentException("E-posta veya şifre hatalı.")

        val hash = user.passwordHash
        val salt = user.passwordSalt
        if (hash == null || salt == null || !passwordHasher.verifyPassword(password, hash, salt)) {
            throw IllegalArgumentException("E-posta veya şifre hatalı.")
        }

        val status = AccountStatus.fromNameOrDefault(user.status)
        when (status) {
            AccountStatus.BANNED -> throw IllegalStateException("Hesabınız topluluk kuralları ihlali nedeniyle kalıcı olarak kapatıldı.")
            AccountStatus.SUSPENDED -> throw IllegalStateException("Hesabınız geçici olarak askıya alındı.")
            AccountStatus.PENDING_DELETION -> {
                val scheduled = user.deletionScheduledAtMillis ?: 0L
                if (scheduled <= clock()) {
                    dao.purgeExpiredDeletions(clock())
                    throw IllegalStateException("Hesabınız 30 günlük süre dolduğu için kalıcı olarak silindi.")
                }
            }
            AccountStatus.FROZEN, AccountStatus.ACTIVE -> Unit
        }

        val now = clock()
        val reactivated = user.copy(
            status = AccountStatus.ACTIVE.name,
            deletionScheduledAtMillis = null,
            lastSeenAtMillis = now
        )
        dao.updateUser(reactivated)

        val deviceId = sessionDataStore.getOrCreateDeviceId()
        val tokens = tokenManager.issueTokens(userId = user.id, deviceId = deviceId, nowMillis = now)
        dao.upsertSession(
            SessionEntity(
                userId = user.id,
                deviceId = deviceId,
                refreshToken = tokens.refreshToken,
                updatedAtMillis = now
            )
        )
        sessionDataStore.saveSession(tokens)
        rateLimiter.reset("login:$normalizedEmail")

        dao.getUserWithInterests(user.id)!!.toDomain()
    }

    override suspend fun verifyEmailCode(userId: String, code: String): Result<UserProfile> = runCatching {
        rateLimiter.checkAndRecord("verify_email:$userId")
        val trimmedCode = code.trim()
        val record = dao.getLatestVerificationCode(userId, PURPOSE_EMAIL_VERIFY)
            ?: throw IllegalStateException("Aktif bir doğrulama kodu bulunamadı. Yeni kod isteyin.")

        if (record.expiresAtMillis < clock()) {
            throw IllegalStateException("Doğrulama kodunun süresi doldu. Yeni kod isteyin.")
        }
        if (record.attempts >= 5) {
            throw IllegalStateException("Çok fazla hatalı kod denemesi. Yeni kod isteyin.")
        }
        if (record.code != trimmedCode) {
            dao.incrementVerificationAttempts(record.id)
            throw IllegalArgumentException("Doğrulama kodu eşleşmiyor.")
        }

        dao.markVerificationCodeConsumed(record.id)
        val user = dao.getUserWithInterests(userId)?.user
            ?: throw IllegalStateException("Kullanıcı bulunamadı.")
        dao.updateUser(user.copy(emailVerified = true, lastSeenAtMillis = clock()))
        rateLimiter.reset("verify_email:$userId")

        dao.getUserWithInterests(userId)!!.toDomain()
    }

    override suspend fun resendEmailVerificationCode(userId: String): Result<String> = runCatching {
        rateLimiter.checkAndRecord("resend_email:$userId")
        val user = dao.getUserWithInterests(userId)?.user
            ?: throw IllegalStateException("Kullanıcı bulunamadı.")
        val now = clock()
        val code = generateSixDigitCode()
        dao.insertVerificationCode(
            VerificationCodeEntity(
                id = UUID.randomUUID().toString(),
                userId = user.id,
                purpose = PURPOSE_EMAIL_VERIFY,
                target = user.email,
                code = code,
                expiresAtMillis = now + CODE_TTL_MILLIS
            )
        )
        code
    }

    override suspend fun requestPasswordReset(email: String): Result<String> = runCatching {
        val normalizedEmail = email.trim().lowercase()
        rateLimiter.checkAndRecord("reset_req:$normalizedEmail")

        when (val check = AccountValidators.validateEmail(normalizedEmail)) {
            is ValidationResult.Invalid -> throw IllegalArgumentException(check.message)
            ValidationResult.Valid -> Unit
        }
        val user = dao.getUserByEmail(normalizedEmail)
            ?: throw IllegalStateException("Bu e-posta adresiyle eşleşen bir hesap bulunamadı.")

        val code = generateSixDigitCode()
        dao.insertVerificationCode(
            VerificationCodeEntity(
                id = UUID.randomUUID().toString(),
                userId = user.id,
                purpose = PURPOSE_PASSWORD_RESET,
                target = normalizedEmail,
                code = code,
                expiresAtMillis = clock() + CODE_TTL_MILLIS
            )
        )
        code
    }

    override suspend fun confirmPasswordReset(
        email: String,
        code: String,
        newPassword: String
    ): Result<Unit> = runCatching {
        val normalizedEmail = email.trim().lowercase()
        rateLimiter.checkAndRecord("reset_confirm:$normalizedEmail")

        when (val passCheck = AccountValidators.validatePassword(newPassword)) {
            is ValidationResult.Invalid -> throw IllegalArgumentException(passCheck.message)
            ValidationResult.Valid -> Unit
        }
        val user = dao.getUserByEmail(normalizedEmail)
            ?: throw IllegalStateException("Kullanıcı bulunamadı.")

        val record = dao.getLatestVerificationCode(user.id, PURPOSE_PASSWORD_RESET)
            ?: throw IllegalStateException("Aktif şifre sıfırlama kodu bulunamadı.")
        if (record.expiresAtMillis < clock()) {
            throw IllegalStateException("Sıfırlama kodunun süresi doldu.")
        }
        if (record.code != code.trim()) {
            dao.incrementVerificationAttempts(record.id)
            throw IllegalArgumentException("Sıfırlama kodu hatalı.")
        }

        dao.markVerificationCodeConsumed(record.id)
        val hashResult = passwordHasher.hashPassword(newPassword)
        dao.updateUser(
            user.copy(
                passwordHash = hashResult.hashBase64,
                passwordSalt = hashResult.saltBase64,
                lastSeenAtMillis = clock()
            )
        )
        rateLimiter.reset("reset_confirm:$normalizedEmail")
    }

    override suspend fun findUserByGoogleId(googleId: String): UserProfile? {
        val entity = dao.getUserByGoogleId(googleId) ?: return null
        return dao.getUserWithInterests(entity.id)?.toDomain()
    }

    override suspend fun signInWithGoogle(
        googleId: String,
        email: String,
        birthDateIso: String?,
        kvkkAccepted: Boolean,
        idToken: String?
    ): Result<UserProfile> = runCatching {
        val normalizedEmail = email.trim().lowercase()
        val now = clock()
        val existingByGoogle = dao.getUserByGoogleId(googleId)
        val existingByEmail = dao.getUserByEmail(normalizedEmail)
        val targetUser = existingByGoogle ?: existingByEmail

        val finalUser = if (targetUser != null) {
            val status = AccountStatus.fromNameOrDefault(targetUser.status)
            if (status == AccountStatus.BANNED) {
                throw IllegalStateException("Hesabınız kalıcı olarak kapatıldı.")
            }
            if (status == AccountStatus.SUSPENDED) {
                throw IllegalStateException("Hesabınız geçici olarak askıya alındı.")
            }
            val updated = targetUser.copy(
                googleId = targetUser.googleId ?: googleId,
                emailVerified = true,
                status = AccountStatus.ACTIVE.name,
                deletionScheduledAtMillis = null,
                lastSeenAtMillis = now
            )
            dao.updateUser(updated)
            updated
        } else {
            val birth = birthDateIso
                ?: throw GoogleRegistrationDetailsRequiredException()
            when (val ageCheck = AccountValidators.validateBirthDateAndAge(birth)) {
                is ValidationResult.Invalid -> throw IllegalArgumentException(ageCheck.message)
                ValidationResult.Valid -> Unit
            }
            if (!kvkkAccepted) {
                throw IllegalArgumentException("Kuralları ve KVKK metnini onaylayın.")
            }
            val newUser = UserEntity(
                id = UUID.randomUUID().toString(),
                email = normalizedEmail,
                googleId = googleId,
                birthDateIso = birth,
                emailVerified = true,
                kvkkAcceptedAtMillis = now,
                status = AccountStatus.ACTIVE.name,
                createdAtMillis = now,
                lastSeenAtMillis = now
            )
            dao.insertUser(newUser)
            newUser
        }

        val deviceId = sessionDataStore.getOrCreateDeviceId()
        val tokens = tokenManager.issueTokens(userId = finalUser.id, deviceId = deviceId, nowMillis = now)
        dao.upsertSession(
            SessionEntity(
                userId = finalUser.id,
                deviceId = deviceId,
                refreshToken = tokens.refreshToken,
                updatedAtMillis = now
            )
        )
        sessionDataStore.saveSession(tokens)

        dao.getUserWithInterests(finalUser.id)!!.toDomain()
    }

    override suspend fun saveProfile(
        userId: String,
        username: String,
        birthDateIso: String,
        gender: Gender,
        country: String,
        city: String,
        bio: String,
        avatarUri: String?,
        interests: List<String>
    ): Result<UserProfile> = runCatching {
        val current = dao.getUserWithInterests(userId)?.user
            ?: throw IllegalStateException("Kullanıcı oturumu bulunamadı.")

        val cleanUsername = username.trim()
        val candidateProfile = UserProfile(
            id = userId,
            email = current.email,
            username = cleanUsername,
            birthDateIso = birthDateIso,
            gender = gender,
            country = country.trim(),
            city = city.trim(),
            bio = bio.trim(),
            avatarUri = avatarUri,
            interests = interests.distinct()
        )

        when (val validation = AccountValidators.validateProfileForSave(candidateProfile)) {
            is ValidationResult.Invalid -> throw IllegalArgumentException(validation.message)
            ValidationResult.Valid -> Unit
        }

        val takenBy = dao.getUserByUsername(cleanUsername)
        if (takenBy != null && takenBy.id != userId) {
            throw IllegalStateException("Bu kullanıcı adı başka biri tarafından kullanılıyor.")
        }

        dao.updateUser(
            current.copy(
                username = cleanUsername,
                birthDateIso = birthDateIso,
                gender = gender.name,
                country = country.trim(),
                city = city.trim(),
                bio = bio.trim(),
                avatarUri = avatarUri,
                lastSeenAtMillis = clock()
            )
        )
        dao.replaceUserInterests(userId, interests.distinct())
        sessionDataStore.markOnboardingCompleted()

        dao.getUserWithInterests(userId)!!.toDomain()
    }

    override suspend fun requestPhoneVerification(userId: String, phoneNumber: String): Result<String> = runCatching {
        rateLimiter.checkAndRecord("phone_req:$userId")
        when (val check = AccountValidators.validatePhoneNumber(phoneNumber)) {
            is ValidationResult.Invalid -> throw IllegalArgumentException(check.message)
            ValidationResult.Valid -> Unit
        }
        val code = generateSixDigitCode()
        dao.insertVerificationCode(
            VerificationCodeEntity(
                id = UUID.randomUUID().toString(),
                userId = userId,
                purpose = PURPOSE_PHONE_VERIFY,
                target = phoneNumber.trim(),
                code = code,
                expiresAtMillis = clock() + CODE_TTL_MILLIS
            )
        )
        code
    }

    override suspend fun confirmPhoneVerification(
        userId: String,
        phoneNumber: String,
        code: String
    ): Result<UserProfile> = runCatching {
        rateLimiter.checkAndRecord("phone_confirm:$userId")
        val record = dao.getLatestVerificationCode(userId, PURPOSE_PHONE_VERIFY)
            ?: throw IllegalStateException("Aktif telefon doğrulama kodu bulunamadı.")
        if (record.expiresAtMillis < clock()) {
            throw IllegalStateException("Kodun süresi doldu. Yeni kod isteyin.")
        }
        if (record.code != code.trim()) {
            dao.incrementVerificationAttempts(record.id)
            throw IllegalArgumentException("Telefon doğrulama kodu hatalı.")
        }

        dao.markVerificationCodeConsumed(record.id)
        val user = dao.getUserWithInterests(userId)?.user
            ?: throw IllegalStateException("Kullanıcı bulunamadı.")
        dao.updateUser(
            user.copy(
                phoneVerified = true,
                phoneNumberMasked = AccountValidators.maskPhoneNumber(phoneNumber),
                lastSeenAtMillis = clock()
            )
        )
        dao.getUserWithInterests(userId)!!.toDomain()
    }

    override suspend fun refreshAccessTokenIfNeeded(userId: String): Result<SessionTokens> = runCatching {
        val deviceId = sessionDataStore.getOrCreateDeviceId()
        val active = dao.getActiveSession(userId)
            ?: throw IllegalStateException("Aktif oturum bulunamadı. Lütfen yeniden giriş yapın.")

        if (active.deviceId != deviceId) {
            sessionDataStore.clearSession()
            throw IllegalStateException("Hesabınız başka bir cihazda oturum açtı.")
        }

        val now = clock()
        val freshTokens = tokenManager.issueTokens(userId = userId, deviceId = deviceId, nowMillis = now)
        dao.upsertSession(
            active.copy(refreshToken = freshTokens.refreshToken, updatedAtMillis = now)
        )
        sessionDataStore.saveSession(freshTokens)
        freshTokens
    }

    override suspend fun copyPickedAvatarToInternalStorage(
        context: Context,
        userId: String,
        sourceUri: Uri
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.applicationContext.contentResolver
            val mimeType = resolver.getType(sourceUri)
            if (mimeType != null && !mimeType.startsWith("image/")) {
                throw IllegalArgumentException("Yalnızca görsel dosyaları yüklenebilir.")
            }

            val avatarDir = File(context.applicationContext.filesDir, "avatars").apply { mkdirs() }
            val extension = when (mimeType?.lowercase()) {
                "image/jpeg", "image/jpg" -> "jpg"
                "image/png" -> "png"
                "image/webp" -> "webp"
                "image/gif" -> "gif"
                else -> "img"
            }
            val targetFile = File(
                avatarDir,
                "avatar_${userId}_${System.currentTimeMillis()}.$extension"
            )

            var completed = false
            try {
                resolver.openInputStream(sourceUri)?.use { input ->
                    targetFile.outputStream().buffered().use { output ->
                        val buffer = ByteArray(8 * 1024)
                        var totalBytes = 0
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            totalBytes += count
                            if (totalBytes > MAX_AVATAR_BYTES) {
                                throw IllegalArgumentException("Profil fotoğrafı en fazla 5 MB olabilir.")
                            }
                            output.write(buffer, 0, count)
                        }
                        if (totalBytes == 0) {
                            throw IllegalArgumentException("Seçilen görsel boş.")
                        }
                    }
                } ?: throw IllegalStateException("Seçilen görsel okunamadı.")
                completed = true
            } finally {
                if (!completed) targetFile.delete()
            }

            Uri.fromFile(targetFile).toString()
        }
    }

    override suspend fun freezeAccount(userId: String): Result<Unit> = runCatching {
        val user = dao.getUserWithInterests(userId)?.user
            ?: throw IllegalStateException("Kullanıcı bulunamadı.")
        dao.updateUser(user.copy(status = AccountStatus.FROZEN.name, lastSeenAtMillis = clock()))
        dao.deleteActiveSession(userId)
        sessionDataStore.clearSession()
    }

    override suspend fun requestAccountDeletion(userId: String): Result<Long> = runCatching {
        val user = dao.getUserWithInterests(userId)?.user
            ?: throw IllegalStateException("Kullanıcı bulunamadı.")
        val scheduledAt = clock() + DELETION_GRACE_MILLIS
        dao.updateUser(
            user.copy(
                status = AccountStatus.PENDING_DELETION.name,
                deletionScheduledAtMillis = scheduledAt,
                lastSeenAtMillis = clock()
            )
        )
        dao.deleteActiveSession(userId)
        sessionDataStore.clearSession()
        scheduledAt
    }

    override suspend fun logout(userId: String?) {
        if (!userId.isNullOrBlank()) {
            dao.deleteActiveSession(userId)
        }
        sessionDataStore.clearSession()
    }

    private fun generateSixDigitCode(): String {
        val number = 100_000 + random.nextInt(900_000)
        return number.toString()
    }

    private fun UserWithInterests.toDomain(): UserProfile {
        return UserProfile(
            id = user.id,
            email = user.email,
            googleId = user.googleId,
            username = user.username ?: "",
            birthDateIso = user.birthDateIso,
            gender = Gender.fromNameOrDefault(user.gender),
            country = user.country,
            city = user.city,
            bio = user.bio,
            avatarUri = user.avatarUri,
            emailVerified = user.emailVerified,
            phoneVerified = user.phoneVerified,
            phoneNumberMasked = user.phoneNumberMasked,
            biometricVerified = user.biometricVerified,
            voiceVerified = user.voiceVerified,
            agencyId = user.agencyId,
            hostStatus = com.example.domain.model.HostStatus.fromNameOrDefault(user.hostStatus),
            kvkkAcceptedAtMillis = user.kvkkAcceptedAtMillis,
            status = AccountStatus.fromNameOrDefault(user.status),
            deletionScheduledAtMillis = user.deletionScheduledAtMillis,
            interests = interests.map { it.name },
            createdAtMillis = user.createdAtMillis,
            lastSeenAtMillis = user.lastSeenAtMillis
        )
    }

    companion object {
        private const val PURPOSE_EMAIL_VERIFY = "EMAIL_VERIFY"
        private const val PURPOSE_PASSWORD_RESET = "PASSWORD_RESET"
        private const val PURPOSE_PHONE_VERIFY = "PHONE_VERIFY"
        private const val CODE_TTL_MILLIS = 15L * 60L * 1000L
        private const val DELETION_GRACE_MILLIS = 30L * 24L * 60L * 60L * 1000L
        private const val MAX_AVATAR_BYTES = 5 * 1024 * 1024
    }
}
