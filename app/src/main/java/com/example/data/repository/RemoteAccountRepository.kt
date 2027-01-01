package com.example.data.repository

import android.net.Uri
import com.example.data.local.AccountDao
import com.example.data.local.FeatureDao
import com.example.data.local.SessionDataStore
import com.example.data.local.UserEntity
import com.example.data.remote.*
import com.example.domain.model.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import org.json.JSONObject

/** Server-authoritative account adapter with Room profile caching for the existing Compose UI. */
class RemoteAccountRepository(
    private val accountDao: AccountDao,
    private val sessionStore: SessionDataStore,
    featureDao: FeatureDao?,
    private val api: KarsimaApiService,
    private val mediaUploadRepository: MediaUploadRepository? = null
) : LocalAccountRepository(accountDao, sessionStore, featureDao) {

    private val refreshMutex = Mutex()

    private fun body(response: retrofit2.Response<*>): Any {
        if (!response.isSuccessful) {
            val raw = runCatching { response.errorBody()?.string() }.getOrNull()
            val code = runCatching { JSONObject(raw ?: "{}").optString("error") }.getOrDefault("")
            if (code == "GOOGLE_REGISTRATION_DETAILS_REQUIRED") {
                throw GoogleRegistrationDetailsRequiredException()
            }
            val message = when (code) {
                "EMAIL_IN_USE" -> "Bu e-posta adresi zaten kayıtlı."
                "INVALID_CREDENTIALS" -> "E-posta veya şifre hatalı."
                "AGE_RESTRICTED" -> "Joyo yalnızca 18 yaş ve üzeri kullanıcılar içindir."
                "USERNAME_IN_USE" -> "Bu kullanıcı adı başka biri tarafından kullanılıyor."
                "EMAIL_DELIVERY_FAILED" -> "Doğrulama e-postası gönderilemedi. Daha sonra tekrar dene."
                "INVALID_OR_EXPIRED_CODE" -> "Kod hatalı veya süresi dolmuş."
                "ACCOUNT_UNAVAILABLE" -> "Hesap şu anda kullanılamıyor."
                "GOOGLE_ACCOUNT_LINK_CONFLICT" -> "Bu e-posta başka bir Google hesabına bağlı. Güvenlik için otomatik giriş engellendi."
                else -> "Sunucu isteği başarısız oldu (" + response.code() + ")."
            }
            throw IllegalStateException(message)
        }
        return response.body() ?: Unit
    }

    private suspend fun authenticate(response: retrofit2.Response<AuthResponseDto>): Pair<AuthResponseDto, UserProfile> {
        val auth = body(response) as AuthResponseDto
        val device = sessionStore.getOrCreateDeviceId()
        sessionStore.saveSession(SessionTokens(auth.userId, auth.accessToken, auth.refreshToken, auth.accessExpiresAtMillis, device))
        val dto = body(api.getCurrentUser("Bearer " + auth.accessToken)) as UserProfileDto
        return auth to cacheWithMediaUrl(dto, "Bearer " + auth.accessToken)
    }

    private suspend fun cache(dto: UserProfileDto): UserProfile {
        val previous = accountDao.getUserWithInterests(dto.id)?.user
        val now = System.currentTimeMillis()
        val entity = UserEntity(
            id = dto.id, email = dto.email, googleId = previous?.googleId,
            username = dto.username, birthDateIso = dto.birthDateIso, gender = dto.gender,
            country = countryName(dto.country), city = dto.city, bio = dto.bio, avatarUri = dto.avatarUrl,
            emailVerified = dto.emailVerified, phoneVerified = dto.phoneVerified,
            phoneNumberMasked = previous?.phoneNumberMasked,
            biometricVerified = previous?.biometricVerified ?: false,
            voiceVerified = previous?.voiceVerified ?: false, agencyId = previous?.agencyId,
            hostStatus = previous?.hostStatus ?: "NONE",
            kvkkAcceptedAtMillis = previous?.kvkkAcceptedAtMillis ?: now,
            status = dto.status, deletionScheduledAtMillis = previous?.deletionScheduledAtMillis,
            createdAtMillis = previous?.createdAtMillis ?: now, lastSeenAtMillis = now
        )
        if (previous == null) accountDao.insertUser(entity) else accountDao.updateUser(entity)
        accountDao.replaceUserInterests(dto.id, dto.interests)
        return UserProfile(
            id = dto.id, email = dto.email, googleId = previous?.googleId,
            username = dto.username.orEmpty(), birthDateIso = dto.birthDateIso,
            gender = Gender.fromNameOrDefault(dto.gender), country = countryName(dto.country),
            city = dto.city, bio = dto.bio, avatarUri = dto.avatarUrl,
            emailVerified = dto.emailVerified, phoneVerified = dto.phoneVerified,
            phoneNumberMasked = previous?.phoneNumberMasked,
            biometricVerified = previous?.biometricVerified ?: false,
            voiceVerified = previous?.voiceVerified ?: false, agencyId = previous?.agencyId,
            hostStatus = HostStatus.fromNameOrDefault(previous?.hostStatus),
            kvkkAcceptedAtMillis = previous?.kvkkAcceptedAtMillis ?: now,
            status = AccountStatus.fromNameOrDefault(dto.status),
            deletionScheduledAtMillis = previous?.deletionScheduledAtMillis,
            interests = dto.interests, createdAtMillis = previous?.createdAtMillis ?: now,
            lastSeenAtMillis = now
        )
    }

    private suspend fun cacheWithMediaUrl(dto: UserProfileDto, bearerToken: String): UserProfile {
        val resolvedUrl = dto.avatarUrl ?: dto.avatarAssetId?.let { assetId ->
            runCatching {
                val response = api.getMediaUrl(bearerToken, assetId)
                if (response.isSuccessful) response.body()?.url else null
            }.getOrNull()
        }
        return cache(dto.copy(avatarUrl = resolvedUrl))
    }

    private suspend fun validAccessToken(): String {
        val session = sessionStore.sessionFlow.first()
        val token = session.accessToken ?: throw IllegalStateException("Oturum bulunamadı.")
        if (session.accessExpiresAtMillis <= System.currentTimeMillis() + 60_000L) {
            val userId = session.userId ?: throw IllegalStateException("Oturum sahibi bulunamadı.")
            return refreshAccessTokenIfNeeded(userId).getOrThrow().accessToken
        }
        return token
    }

    private suspend fun syncProfile(userId: String) {
        val session = sessionStore.sessionFlow.first()
        if (session.userId != userId) return
        runCatching {
            var token = validAccessToken()
            var response = api.getCurrentUser("Bearer " + token)
            if (response.code() == 401) {
                token = refreshAccessTokenIfNeeded(userId).getOrThrow().accessToken
                response = api.getCurrentUser("Bearer " + token)
            }
            cacheWithMediaUrl(body(response) as UserProfileDto, "Bearer " + token)
        }
    }

    override fun observeUser(userId: String): Flow<UserProfile?> {
        val cached = super.observeUser(userId)
        return flow {
            syncProfile(userId)
            emitAll(cached)
        }
    }

    override suspend fun getUser(userId: String): UserProfile? {
        syncProfile(userId)
        return super.getUser(userId)
    }

    private fun countryName(code: String) = when (code.uppercase()) {
        "TR" -> "Türkiye"; "DE" -> "Almanya"; "GB" -> "İngiltere"; "NL" -> "Hollanda"; "US" -> "ABD"; else -> code
    }
    private fun countryCode(name: String) = when (name.trim().lowercase()) {
        "türkiye", "turkiye" -> "TR"; "almanya" -> "DE"; "ingiltere", "birleşik krallık" -> "GB"; "hollanda" -> "NL"; "abd", "amerika" -> "US"; else -> name.trim().uppercase().take(2)
    }

    override suspend fun registerWithEmail(email: String, password: String, birthDateIso: String, kvkkAccepted: Boolean): Result<RegistrationResult> = runCatching {
        val device = sessionStore.getOrCreateDeviceId()
        val (auth, profile) = authenticate(api.register(RegisterRequestDto(email.trim(), password, birthDateIso, kvkkAccepted, device)))
        RegistrationResult(profile, SessionTokens(auth.userId, auth.accessToken, auth.refreshToken, auth.accessExpiresAtMillis, device), "")
    }

    override suspend fun loginWithEmail(email: String, password: String): Result<UserProfile> = runCatching {
        authenticate(api.login(LoginRequestDto(email.trim(), password, sessionStore.getOrCreateDeviceId()))).second
    }

    override suspend fun verifyEmailCode(userId: String, code: String): Result<UserProfile> = runCatching {
        val user = accountDao.getUserWithInterests(userId)?.user ?: throw IllegalStateException("Kullanıcı önbelleği bulunamadı.")
        body(api.verifyEmail(VerifyEmailRequestDto(user.email, code.trim())))
        accountDao.updateUser(user.copy(emailVerified = true, lastSeenAtMillis = System.currentTimeMillis()))
        getUser(userId) ?: throw IllegalStateException("Kullanıcı bulunamadı.")
    }

    override suspend fun resendEmailVerificationCode(userId: String): Result<String> = runCatching {
        val token = validAccessToken()
        body(api.resendEmailVerification("Bearer " + token))
        "Doğrulama e-postası gönderildiyse gelen kutunu kontrol et."
    }

    override suspend fun requestPasswordReset(email: String): Result<String> = runCatching {
        body(api.requestPasswordReset(PasswordResetRequestDto(email.trim())))
        "E-posta adresi kayıtlıysa şifre sıfırlama kodu gönderildi."
    }

    override suspend fun confirmPasswordReset(email: String, code: String, newPassword: String): Result<Unit> = runCatching {
        body(api.confirmPasswordReset(PasswordResetConfirmRequestDto(email.trim(), code.trim(), newPassword)))
        Unit
    }

    override suspend fun signInWithGoogle(googleId: String, email: String, birthDateIso: String?, kvkkAccepted: Boolean, idToken: String?): Result<UserProfile> = runCatching {
        val token = idToken?.takeIf { it.isNotBlank() } ?: throw IllegalStateException("Google kimlik belirteci alınamadı.")
        authenticate(api.loginWithGoogle(GoogleLoginRequestDto(token, birthDateIso, kvkkAccepted, sessionStore.getOrCreateDeviceId()))).second
    }

    override suspend fun saveProfile(userId: String, username: String, birthDateIso: String, gender: Gender, country: String, city: String, bio: String, avatarUri: String?, interests: List<String>): Result<UserProfile> = runCatching {
        val token = validAccessToken()
        val bearerToken = "Bearer " + token
        val currentProfile = runCatching {
            val response = api.getCurrentUser(bearerToken)
            if (response.isSuccessful) response.body() else null
        }.getOrNull()
        val localAvatar = avatarUri?.takeIf { it.startsWith("file://") || it.startsWith("content://") }
        val looksLikeTemporaryStorageUrl = avatarUri?.contains("X-Amz-Signature", ignoreCase = true) == true
        if (looksLikeTemporaryStorageUrl && currentProfile == null) {
            throw IllegalStateException("Mevcut profil fotoğrafı doğrulanamadı; geçici bağlantının kalıcı URL olarak kaydedilmesi engellendi.")
        }
        val hasAttachedAvatar = currentProfile?.avatarAssetId != null
        val remoteAvatarUrl = if (hasAttachedAvatar) null else avatarUri?.takeIf {
            it.startsWith("https://") || it.startsWith("http://")
        }
        val retainedAssetId = if (remoteAvatarUrl == null) currentProfile?.avatarAssetId else null
        val dto = ProfileUpdateRequestDto(
            username.trim(), birthDateIso, gender.name, countryCode(country), city.trim(), bio.trim(),
            remoteAvatarUrl, interests.distinct().take(5), retainedAssetId
        )
        var profile = body(api.updateProfile(bearerToken, dto)) as UserProfileDto
        if (localAvatar != null) {
            val uploader = mediaUploadRepository ?: throw IllegalStateException("Güvenli medya yükleme servisi yapılandırılmadı.")
            uploader.uploadAndAttachProfileAvatar(Uri.parse(localAvatar), bearerToken)
            profile = body(api.getCurrentUser(bearerToken)) as UserProfileDto
        }
        sessionStore.markOnboardingCompleted()
        cacheWithMediaUrl(profile, bearerToken)
    }

    override suspend fun refreshAccessTokenIfNeeded(userId: String): Result<SessionTokens> = runCatching {
        refreshMutex.withLock {
            val current = sessionStore.sessionFlow.first()
            if (current.userId != userId) {
                throw IllegalStateException("Oturum değişti. Yeniden giriş yap.")
            }
            // A concurrent caller may have completed refresh while this caller waited.
            val currentAccess = current.accessToken
            if (!currentAccess.isNullOrBlank() &&
                current.accessExpiresAtMillis > System.currentTimeMillis() + 60_000L
            ) {
                return@withLock SessionTokens(
                    userId = userId,
                    accessToken = currentAccess,
                    refreshToken = current.refreshToken
                        ?: throw IllegalStateException("Oturum süresi doldu. Yeniden giriş yap."),
                    accessExpiresAtMillis = current.accessExpiresAtMillis,
                    deviceId = current.deviceId
                )
            }
            val old = current.refreshToken
                ?: throw IllegalStateException("Oturum süresi doldu. Yeniden giriş yap.")
            val device = current.deviceId.ifBlank { sessionStore.getOrCreateDeviceId() }
            val auth = body(api.refreshToken(RefreshTokenRequestDto(old, device))) as AuthResponseDto
            val tokens = SessionTokens(auth.userId, auth.accessToken, auth.refreshToken, auth.accessExpiresAtMillis, device)
            sessionStore.saveSession(tokens)
            runCatching { cacheWithMediaUrl(body(api.getCurrentUser("Bearer " + auth.accessToken)) as UserProfileDto, "Bearer " + auth.accessToken) }
            tokens
        }
    }

    override suspend fun requestPhoneVerification(userId: String, phoneNumber: String): Result<String> =
        Result.failure(IllegalStateException("Telefon SMS sağlayıcısı bağlanmadan telefon doğrulaması kullanılamaz."))

    override suspend fun confirmPhoneVerification(userId: String, phoneNumber: String, code: String): Result<UserProfile> =
        Result.failure(IllegalStateException("Telefon SMS sağlayıcısı bağlanmadan telefon doğrulaması kullanılamaz."))

    override suspend fun freezeAccount(userId: String): Result<Unit> = runCatching {
        val token = validAccessToken()
        body(api.freezeAccount("Bearer " + token))
        sessionStore.clearSession()
    }

    override suspend fun requestAccountDeletion(userId: String): Result<Long> = runCatching {
        val token = validAccessToken()
        body(api.deleteAccount("Bearer " + token))
        sessionStore.clearSession()
        System.currentTimeMillis() + 30L * 24 * 60 * 60 * 1000
    }

    override suspend fun logout(userId: String?) {
        val session = sessionStore.sessionFlow.first()
        if (!session.accessToken.isNullOrBlank() && !session.refreshToken.isNullOrBlank()) {
            runCatching { api.logout(LogoutRequestDto(session.refreshToken, session.deviceId)) }
        }
        sessionStore.clearSession()
    }
}
