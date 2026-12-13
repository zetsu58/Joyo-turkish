package com.example

import android.app.Activity
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            KarsimaTheme {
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

    Crossfade(targetState = resolvedStep, label = "joyo_step_transition") { step ->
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

                    // Görüşme sırasında ekran görüntüsü / ekran kaydı engelleme (FLAG_SECURE)
                    val shouldSecureScreen = joyoState.stage == MatchFlowStage.IN_CALL &&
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
