package com.example

import android.app.Activity
import android.app.LocaleManager
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.data.local.SessionDataStore
import com.example.notifications.JoyoPushRegistration
import com.example.domain.model.UserSettingsPreferences
import com.example.security.BiometricAuthHelper
import com.example.ui.components.KarsimaMessageBanner
import com.example.ui.components.KarsimaPrimaryButton
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.EmailVerificationScreen
import com.example.ui.screens.MainShellScreen
import com.example.ui.screens.PermissionsScreen
import com.example.ui.screens.ProfileSetupScreen
import com.example.ui.screens.WelcomeScreen
import com.example.ui.state.AccountViewModel
import com.example.ui.state.AppStep
import com.example.ui.state.JoyoViewModel
import com.example.ui.state.MatchFlowStage
import com.example.ui.theme.KarsimaTheme
import java.util.Locale

class MainActivity : FragmentActivity() {
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val pushSessionStore = SessionDataStore(applicationContext)
        lifecycleScope.launch {
            val session = pushSessionStore.sessionFlow.first()
            if (!session.userId.isNullOrBlank()) {
                withContext(Dispatchers.IO) { JoyoPushRegistration.sync(applicationContext) }
            }
        }
        setContent {
            val sessionStore = remember(applicationContext) { SessionDataStore(applicationContext) }
            val appSettings by sessionStore.settingsFlow.collectAsStateWithLifecycle(
                initialValue = UserSettingsPreferences()
            )
            LaunchedEffect(appSettings.languageCode) {
                val tag = appSettings.languageCode.ifBlank { "tr" }
                Locale.setDefault(Locale.forLanguageTag(tag))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    getSystemService(LocaleManager::class.java)?.applicationLocales =
                        LocaleList.forLanguageTags(tag)
                }
            }
            KarsimaTheme(themeMode = appSettings.themeMode) {
                KarsimaApp()
            }
        }
    }
}

@Composable
fun KarsimaApp(
    viewModel: AccountViewModel = viewModel(
        factory = AccountViewModel.Factory(LocalContext.current)
    )
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val sessionState by viewModel.sessionState.collectAsStateWithLifecycle()
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var isEditingExistingProfile by remember { mutableStateOf(false) }

    val resolvedStep = when {
        uiState.stepOverride != null -> {
            val override = uiState.stepOverride!!
            if (currentUser == null && override !in setOf(AppStep.WELCOME, AppStep.AUTH)) {
                AppStep.AUTH
            } else {
                override
            }
        }
        currentUser != null -> {
            if (currentUser!!.isProfileComplete) AppStep.MAIN_SHELL else AppStep.PROFILE_SETUP
        }
        sessionState.onboardingCompleted -> AppStep.AUTH
        else -> AppStep.WELCOME
    }

    Crossfade(
        targetState = resolvedStep,
        animationSpec = tween(durationMillis = 220),
        label = "joyo_step_transition"
    ) { step ->
        when (step) {
            AppStep.WELCOME -> WelcomeScreen(
                onStartClick = { viewModel.navigateTo(AppStep.AUTH) }
            )

            AppStep.AUTH -> AuthScreen(
                uiState = uiState,
                onBackToWelcome = { viewModel.navigateTo(AppStep.WELCOME) },
                onRegister = { email, password, birthDate, kvkk ->
                    isEditingExistingProfile = false
                    viewModel.registerWithEmail(email, password, birthDate, kvkk)
                },
                onLogin = { email, password ->
                    isEditingExistingProfile = false
                    viewModel.loginWithEmail(email, password)
                },
                onRequestPasswordReset = viewModel::requestPasswordReset,
                onConfirmPasswordReset = viewModel::confirmPasswordReset,
                onClearPasswordReset = viewModel::clearPasswordResetState,
                onGoogleAccountReceived = { account ->
                    isEditingExistingProfile = false
                    viewModel.handleGoogleAccountReceived(account)
                },
                onCompleteGoogleRegistration = viewModel::completeGoogleRegistration,
                onDismissPendingGoogle = viewModel::dismissPendingGoogleAccount,
                onAuthError = viewModel::showAuthError
            )

            AppStep.EMAIL_VERIFY -> {
                val user = currentUser
                if (user == null) {
                    viewModel.navigateTo(AppStep.AUTH)
                } else {
                    EmailVerificationScreen(
                        email = user.email,
                        uiState = uiState,
                        onVerifyCode = viewModel::verifyEmailCode,
                        onResendCode = viewModel::resendEmailCode,
                        onSkipForNow = viewModel::skipEmailVerificationForNow
                    )
                }
            }

            AppStep.PROFILE_SETUP -> {
                val user = currentUser
                if (user == null) {
                    viewModel.navigateTo(AppStep.AUTH)
                } else {
                    ProfileSetupScreen(
                        currentProfile = user,
                        uiState = uiState,
                        isEditingExisting = isEditingExistingProfile,
                        onBack = if (isEditingExistingProfile) {
                            {
                                isEditingExistingProfile = false
                                viewModel.navigateTo(AppStep.MAIN_SHELL)
                            }
                        } else null,
                        onImportAvatar = { uri, onCopied ->
                            viewModel.importPickedAvatar(context, uri, onCopied)
                        },
                        onRequestPhoneCode = viewModel::requestPhoneVerification,
                        onConfirmPhoneCode = viewModel::confirmPhoneVerification,
                        onSaveProfile = { username, birthDate, gender, country, city, bio, avatarUri, interests ->
                            val wasEditing = isEditingExistingProfile
                            isEditingExistingProfile = false
                            viewModel.saveProfile(
                                username = username,
                                birthDateIso = birthDate,
                                gender = gender,
                                country = country,
                                city = city,
                                bio = bio,
                                avatarUri = avatarUri,
                                interests = interests,
                                isEditingExistingProfile = wasEditing
                            )
                        }
                    )
                }
            }

            AppStep.PERMISSIONS -> PermissionsScreen(
                onContinue = viewModel::completePermissionsStep
            )

            AppStep.MAIN_SHELL -> {
                val user = currentUser
                if (user == null) {
                    viewModel.navigateTo(AppStep.AUTH)
                } else {
                    val joyoViewModel: JoyoViewModel = viewModel(
                        key = "joyo_${user.id}",
                        factory = JoyoViewModel.Factory(context, user.id)
                    )
                    val joyoState by joyoViewModel.uiState.collectAsStateWithLifecycle()
                    val settings by joyoViewModel.settings.collectAsStateWithLifecycle()

                    var isBiometricSessionUnlocked by remember(user.id) { mutableStateOf(false) }

                    LaunchedEffect(settings.biometricAppLockEnabled) {
                        if (!settings.biometricAppLockEnabled) {
                            isBiometricSessionUnlocked = true
                        }
                    }

                    // Sesli görüşme veya oda sırasında ekran kaydı / görüntüsü koruması (FLAG_SECURE)
                    val shouldSecureScreen = (joyoState.stage == MatchFlowStage.IN_CALL ||
                        joyoState.activeVoiceRoomId != null) &&
                        settings.blockScreenshotsInCall
                    DisposableEffect(shouldSecureScreen) {
                        val activity = context as? Activity
                        if (shouldSecureScreen) {
                            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                        } else {
                            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                        }
                        onDispose {
                            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                        }
                    }

                    if (settings.biometricAppLockEnabled && !isBiometricSessionUnlocked) {
                        BiometricAppLockGate(
                            username = user.username,
                            onUnlocked = { isBiometricSessionUnlocked = true },
                            onLogout = viewModel::logout
                        )
                    } else {
                        MainShellScreen(
                            profile = user,
                            sessionState = sessionState,
                            uiState = uiState,
                            joyoViewModel = joyoViewModel,
                            onEditProfile = {
                                isEditingExistingProfile = true
                                viewModel.navigateTo(AppStep.PROFILE_SETUP)
                            },
                            onOpenEmailVerification = {
                                viewModel.resendEmailCode()
                                viewModel.navigateTo(AppStep.EMAIL_VERIFY)
                            },
                            onRefreshSessionToken = viewModel::refreshSessionToken,
                            onFreezeAccount = viewModel::freezeAccount,
                            onDeleteAccount = viewModel::requestAccountDeletion,
                            onLogout = viewModel::logout
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BiometricAppLockGate(
    username: String,
    onUnlocked: () -> Unit,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.widthIn(max = 420.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(88.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Fingerprint,
                        contentDescription = "Biyometrik kilit",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp)
                    )
                }
                Text(
                    text = "Joyo Biyometrik Kilit",
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "@$username hesabını açmak için parmak izi, yüz tanıma veya cihaz kilidini doğrula.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                if (errorMessage != null) {
                    KarsimaMessageBanner(message = errorMessage!!, isError = true)
                }
                Spacer(modifier = Modifier.height(4.dp))
                KarsimaPrimaryButton(
                    text = "Biyometrik kilidi aç",
                    leadingIcon = Icons.Outlined.Fingerprint,
                    onClick = {
                        val activity = context as? FragmentActivity
                        if (activity == null) {
                            errorMessage = "Güvenli doğrulama ekranı başlatılamadı. Uygulamayı yeniden aç veya hesabından çıkış yap."
                        } else {
                            val capability = BiometricAuthHelper.checkCapability(context)
                            if (!capability.isAvailable) {
                                // Fail closed: biometric/device-credential failure must never unlock the app.
                                errorMessage = capability.statusLabelTr
                            } else {
                                BiometricAuthHelper.authenticate(
                                    activity = activity,
                                    title = "Joyo Biyometrik Kilit",
                                    subtitle = "@$username hesabına erişimi onayla",
                                    onSuccess = onUnlocked,
                                    onError = { msg -> errorMessage = msg }
                                )
                            }
                        }
                    },
                    testTag = "biometric_lock_unlock_button"
                )
                TextButton(onClick = onLogout) {
                    Text("Hesaptan çıkış yap")
                }
            }
        }
    }
}
