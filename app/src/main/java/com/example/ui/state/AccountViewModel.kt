package com.example.ui.state

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.KarsimaDatabase
import com.example.data.local.SessionDataStore
import com.example.data.local.StoredSessionState
import com.example.data.repository.AccountRepository
import com.example.data.repository.LocalAccountRepository
import com.example.data.repository.RemoteAccountRepository
import com.example.data.repository.MediaUploadRepository
import com.example.data.remote.KarsimaApiClient
import com.example.BuildConfig
import com.example.domain.model.Gender
import com.example.domain.model.UserProfile
import com.example.security.GoogleCredentialAccount
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppStep {
    WELCOME,
    AUTH,
    EMAIL_VERIFY,
    PROFILE_SETUP,
    PERMISSIONS,
    MAIN_SHELL
}

data class AccountUiState(
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    val devVerificationCode: String? = null,
    val devResetCode: String? = null,
    val devPhoneCode: String? = null,
    val passwordResetEmailSentTo: String? = null,
    val passwordResetCompleted: Boolean = false,
    val pendingGoogleAccount: GoogleCredentialAccount? = null,
    val stepOverride: AppStep? = null,
    val permissionsPromptCompleted: Boolean = false
)

class AccountViewModel(
    private val repository: AccountRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AccountUiState())
    val uiState: StateFlow<AccountUiState> = _uiState.asStateFlow()

    val sessionState: StateFlow<StoredSessionState> = repository.sessionFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = StoredSessionState()
        )

    @Suppress("OPT_IN_USAGE")
    val currentUser: StateFlow<UserProfile?> = sessionState
        .flatMapLatest { session ->
            val uid = session.userId
            if (uid.isNullOrBlank()) flowOf(null) else repository.observeUser(uid)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = null
        )

    init {
        viewModelScope.launch {
            repository.purgeExpiredDeletions()
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, infoMessage = null) }
    }

    fun navigateTo(step: AppStep) {
        _uiState.update { it.copy(stepOverride = step, errorMessage = null) }
    }

    fun registerWithEmail(
        email: String,
        password: String,
        birthDateIso: String,
        kvkkAccepted: Boolean
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
            repository.registerWithEmail(email, password, birthDateIso, kvkkAccepted)
                .onSuccess { result ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            devVerificationCode = result.pendingVerificationCode.takeIf { it.matches(Regex("^\\d{6}$")) },
                            stepOverride = AppStep.EMAIL_VERIFY,
                            infoMessage = "Kayıt tamamlandı. E-postanı doğrula."
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.message ?: "Kayıt sırasında bir hata oluştu."
                        )
                    }
                }
        }
    }

    fun loginWithEmail(email: String, password: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
            repository.loginWithEmail(email, password)
                .onSuccess { profile ->
                    val nextStep = if (!profile.emailVerified) {
                        AppStep.EMAIL_VERIFY
                    } else if (profile.isProfileComplete) {
                        AppStep.MAIN_SHELL
                    } else {
                        AppStep.PROFILE_SETUP
                    }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            stepOverride = nextStep,
                            infoMessage = "Tekrar hoş geldin!"
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.message ?: "Giriş yapılamadı."
                        )
                    }
                }
        }
    }

    fun verifyEmailCode(code: String) {
        val uid = currentUser.value?.id ?: sessionState.value.userId ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            repository.verifyEmailCode(uid, code)
                .onSuccess { profile ->
                    val nextStep = if (profile.isProfileComplete) AppStep.MAIN_SHELL else AppStep.PROFILE_SETUP
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            devVerificationCode = null,
                            stepOverride = nextStep,
                            infoMessage = "E-posta adresin doğrulandı."
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = err.message ?: "Kod doğrulanamadı.")
                    }
                }
        }
    }

    fun resendEmailCode() {
        val uid = currentUser.value?.id ?: sessionState.value.userId ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            repository.resendEmailVerificationCode(uid)
                .onSuccess { code ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            devVerificationCode = code.takeIf { it.matches(Regex("^\\d{6}$")) },
                            infoMessage = if (code.matches(Regex("^\\d{6}$"))) "Yeni doğrulama kodu gönderildi." else code
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = err.message ?: "Kod gönderilemedi.")
                    }
                }
        }
    }

    fun skipEmailVerificationForNow() {
        if (!BuildConfig.DEBUG) {
            _uiState.update { it.copy(errorMessage = "Devam etmek için e-posta adresini doğrulamalısın.") }
            return
        }
        val profile = currentUser.value
        val nextStep = if (profile?.isProfileComplete == true) AppStep.MAIN_SHELL else AppStep.PROFILE_SETUP
        _uiState.update { it.copy(stepOverride = nextStep, errorMessage = null) }
    }

    fun requestPasswordReset(email: String) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                    passwordResetCompleted = false
                )
            }
            repository.requestPasswordReset(email)
                .onSuccess { code ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            passwordResetEmailSentTo = email.trim(),
                            devResetCode = code.takeIf { it.matches(Regex("^\\d{6}$")) },
                            infoMessage = code
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = err.message ?: "Sıfırlama kodu oluşturulamadı.")
                    }
                }
        }
    }

    fun confirmPasswordReset(email: String, code: String, newPassword: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            repository.confirmPasswordReset(email, code, newPassword)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            devResetCode = null,
                            passwordResetEmailSentTo = null,
                            passwordResetCompleted = true,
                            infoMessage = "Şifren güncellendi. Yeni şifrenle giriş yapabilirsin."
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = err.message ?: "Şifre sıfırlanamadı.")
                    }
                }
        }
    }

    fun clearPasswordResetState() {
        _uiState.update {
            it.copy(
                passwordResetEmailSentTo = null,
                devResetCode = null,
                passwordResetCompleted = false
            )
        }
    }

    fun handleGoogleAccountReceived(account: GoogleCredentialAccount) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val existing = repository.findUserByGoogleId(account.googleId)
            if (existing != null) {
                repository.signInWithGoogle(
                    googleId = account.googleId,
                    email = account.email,
                    birthDateIso = existing.birthDateIso,
                    kvkkAccepted = true,
                    idToken = account.idToken
                ).onSuccess { profile ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            pendingGoogleAccount = null,
                            stepOverride = if (profile.isProfileComplete) AppStep.MAIN_SHELL else AppStep.PROFILE_SETUP
                        )
                    }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = err.message)
                    }
                }
            } else {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        pendingGoogleAccount = account
                    )
                }
            }
        }
    }

    fun completeGoogleRegistration(birthDateIso: String, kvkkAccepted: Boolean) {
        val account = _uiState.value.pendingGoogleAccount ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            repository.signInWithGoogle(
                googleId = account.googleId,
                email = account.email,
                birthDateIso = birthDateIso,
                kvkkAccepted = kvkkAccepted,
                idToken = account.idToken
            ).onSuccess { profile ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        pendingGoogleAccount = null,
                        stepOverride = if (profile.isProfileComplete) AppStep.MAIN_SHELL else AppStep.PROFILE_SETUP
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = err.message)
                }
            }
        }
    }

    fun dismissPendingGoogleAccount() {
        _uiState.update { it.copy(pendingGoogleAccount = null) }
    }

    fun showAuthError(message: String) {
        _uiState.update { it.copy(isLoading = false, errorMessage = message) }
    }

    fun saveProfile(
        username: String,
        birthDateIso: String,
        gender: Gender,
        country: String,
        city: String,
        bio: String,
        avatarUri: String?,
        interests: List<String>,
        isEditingExistingProfile: Boolean
    ) {
        val uid = currentUser.value?.id ?: sessionState.value.userId ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            repository.saveProfile(
                userId = uid,
                username = username,
                birthDateIso = birthDateIso,
                gender = gender,
                country = country,
                city = city,
                bio = bio,
                avatarUri = avatarUri,
                interests = interests
            ).onSuccess {
                val nextStep = if (isEditingExistingProfile || _uiState.value.permissionsPromptCompleted) {
                    AppStep.MAIN_SHELL
                } else {
                    AppStep.PERMISSIONS
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        stepOverride = nextStep,
                        infoMessage = "Profilin kaydedildi."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = err.message ?: "Profil kaydedilemedi.")
                }
            }
        }
    }

    fun importPickedAvatar(context: Context, uri: Uri, onCopied: (String) -> Unit) {
        val uid = currentUser.value?.id ?: sessionState.value.userId ?: return
        viewModelScope.launch {
            repository.copyPickedAvatarToInternalStorage(context, uid, uri)
                .onSuccess { storedUri -> onCopied(storedUri) }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "Fotoğraf yüklenemedi.") }
                }
        }
    }

    fun requestPhoneVerification(phoneNumber: String) {
        val uid = currentUser.value?.id ?: sessionState.value.userId ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            repository.requestPhoneVerification(uid, phoneNumber)
                .onSuccess { code ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            devPhoneCode = code,
                            infoMessage = "Telefon doğrulama kodu gönderildi."
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = err.message)
                    }
                }
        }
    }

    fun confirmPhoneVerification(phoneNumber: String, code: String) {
        val uid = currentUser.value?.id ?: sessionState.value.userId ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            repository.confirmPhoneVerification(uid, phoneNumber, code)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            devPhoneCode = null,
                            infoMessage = "Telefon numaran doğrulandı. Rozet eklendi."
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = err.message)
                    }
                }
        }
    }

    fun completePermissionsStep() {
        _uiState.update {
            it.copy(
                permissionsPromptCompleted = true,
                stepOverride = AppStep.MAIN_SHELL
            )
        }
    }

    fun refreshSessionToken() {
        val uid = currentUser.value?.id ?: return
        viewModelScope.launch {
            repository.refreshAccessTokenIfNeeded(uid)
                .onSuccess {
                    _uiState.update { it.copy(infoMessage = "Erişim jetonu yenilendi.") }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            stepOverride = AppStep.AUTH,
                            errorMessage = err.message ?: "Oturum yenilenemedi."
                        )
                    }
                }
        }
    }

    fun freezeAccount() {
        val uid = currentUser.value?.id ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            repository.freezeAccount(uid)
                .onSuccess {
                    _uiState.update {
                        AccountUiState(
                            stepOverride = AppStep.AUTH,
                            infoMessage = "Hesabın donduruldu. İstediğin zaman tekrar giriş yaparak açabilirsin."
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = err.message) }
                }
        }
    }

    fun requestAccountDeletion() {
        val uid = currentUser.value?.id ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            repository.requestAccountDeletion(uid)
                .onSuccess {
                    _uiState.update {
                        AccountUiState(
                            stepOverride = AppStep.AUTH,
                            infoMessage = "Hesabın 30 gün içinde kalıcı olarak silinmek üzere işaretlendi. Güvenlik kayıtları anonimleştirilerek saklanır."
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = err.message) }
                }
        }
    }

    fun logout() {
        val uid = currentUser.value?.id ?: sessionState.value.userId
        viewModelScope.launch {
            repository.logout(uid)
            _uiState.value = AccountUiState(stepOverride = AppStep.AUTH)
        }
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val appContext = context.applicationContext
            val db = KarsimaDatabase.getInstance(appContext)
            val sessionStore = SessionDataStore(appContext)
            val api = KarsimaApiClient.createOrNull()
            val repo = when {
                api != null -> RemoteAccountRepository(
                    db.accountDao(), sessionStore, db.featureDao(), api,
                    MediaUploadRepository(appContext.contentResolver, api)
                )
                BuildConfig.DEBUG -> LocalAccountRepository(db.accountDao(), sessionStore, db.featureDao())
                else -> error("Üretim sürümü için KARSIMA_API_BASE_URL tanımlanmalıdır.")
            }
            return AccountViewModel(repo) as T
        }
    }
}
