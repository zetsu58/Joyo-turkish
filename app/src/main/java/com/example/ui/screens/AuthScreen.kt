package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.LockReset
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.security.GoogleAuthHelper
import com.example.security.GoogleCredentialAccount
import com.example.security.GoogleSignInOutcome
import com.example.ui.components.BirthDateField
import com.example.ui.components.KarsimaInfoCallout
import com.example.ui.components.KarsimaMessageBanner
import com.example.ui.components.KarsimaPrimaryButton
import com.example.ui.components.KarsimaSecondaryButton
import com.example.ui.components.KarsimaTextField
import com.example.ui.components.KvkkPolicyDialog
import com.example.ui.state.AccountUiState
import kotlinx.coroutines.launch

private enum class AuthTab { REGISTER, LOGIN }

@Composable
fun AuthScreen(
    uiState: AccountUiState,
    onBackToWelcome: () -> Unit,
    onRegister: (email: String, password: String, birthDateIso: String, kvkkAccepted: Boolean) -> Unit,
    onLogin: (email: String, password: String) -> Unit,
    onRequestPasswordReset: (email: String) -> Unit,
    onConfirmPasswordReset: (email: String, code: String, newPassword: String) -> Unit,
    onClearPasswordReset: () -> Unit,
    onGoogleAccountReceived: (GoogleCredentialAccount) -> Unit,
    onCompleteGoogleRegistration: (birthDateIso: String, kvkkAccepted: Boolean) -> Unit,
    onDismissPendingGoogle: () -> Unit,
    onAuthError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by rememberSaveable { mutableStateOf(AuthTab.REGISTER) }
    var showPasswordReset by rememberSaveable { mutableStateOf(false) }

    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var birthDateIso by rememberSaveable { mutableStateOf("") }
    var kvkkAccepted by rememberSaveable { mutableStateOf(false) }
    var showKvkkDialog by rememberSaveable { mutableStateOf(false) }

    var resetEmail by rememberSaveable { mutableStateOf("") }
    var resetCode by rememberSaveable { mutableStateOf("") }
    var resetNewPassword by rememberSaveable { mutableStateOf("") }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    BackHandler {
        if (showPasswordReset) {
            showPasswordReset = false
            onClearPasswordReset()
        } else {
            onBackToWelcome()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = {
                        if (showPasswordReset) {
                            showPasswordReset = false
                            onClearPasswordReset()
                        } else {
                            onBackToWelcome()
                        }
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Geri"
                    )
                }
                Text(
                    text = if (showPasswordReset) "Şifre sıfırlama" else "Hesabınla devam et",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            if (!showPasswordReset) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
                    modifier = Modifier.fillMaxWidth().testTag("joyo_auth_brand_panel")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = "JOYO",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (selectedTab == AuthTab.REGISTER) "Yeni bir topluluğa katıl." else "Seni yeniden görmek güzel.",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = "Sesli odalar, yeni arkadaşlıklar ve canlı sohbetler burada.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.82f)
                        )
                    }
                }
            }

            if (uiState.errorMessage != null) {
                KarsimaMessageBanner(
                    message = uiState.errorMessage,
                    isError = true,
                    testTag = "auth_error_banner"
                )
            } else if (uiState.infoMessage != null) {
                KarsimaMessageBanner(
                    message = uiState.infoMessage,
                    isError = false,
                    testTag = "auth_info_banner"
                )
            }

            if (showPasswordReset) {
                PasswordResetSection(
                    email = resetEmail,
                    onEmailChange = { resetEmail = it },
                    code = resetCode,
                    onCodeChange = { resetCode = it },
                    newPassword = resetNewPassword,
                    onNewPasswordChange = { resetNewPassword = it },
                    uiState = uiState,
                    onRequestCode = { onRequestPasswordReset(resetEmail) },
                    onConfirmReset = { onConfirmPasswordReset(resetEmail, resetCode, resetNewPassword) },
                    onBackToLogin = {
                        showPasswordReset = false
                        onClearPasswordReset()
                        selectedTab = AuthTab.LOGIN
                    }
                )
            } else {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = selectedTab == AuthTab.REGISTER,
                        onClick = { selectedTab = AuthTab.REGISTER },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        modifier = Modifier.testTag("auth_tab_register")
                    ) {
                        Text("Kaydol")
                    }
                    SegmentedButton(
                        selected = selectedTab == AuthTab.LOGIN,
                        onClick = { selectedTab = AuthTab.LOGIN },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        modifier = Modifier.testTag("auth_tab_login")
                    ) {
                        Text("Giriş yap")
                    }
                }

                KarsimaTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = "E-posta",
                    placeholder = "ornek@eposta.com",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    testTag = "auth_email_input"
                )

                KarsimaTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = "Şifre",
                    placeholder = "En az 8 karakter, harf ve rakam",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (passwordVisible) "Şifreyi gizle" else "Şifreyi göster"
                            )
                        }
                    },
                    testTag = "auth_password_input"
                )

                if (selectedTab == AuthTab.REGISTER) {
                    BirthDateField(
                        birthDateIso = birthDateIso,
                        onBirthDateIsoChange = { birthDateIso = it },
                        testTag = "register_birthdate_input"
                    )

                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { kvkkAccepted = !kvkkAccepted }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = kvkkAccepted,
                                onCheckedChange = { kvkkAccepted = it },
                                modifier = Modifier.testTag("register_kvkk_checkbox")
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.kvkk_consent_label),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                TextButton(
                                    onClick = { showKvkkDialog = true },
                                    modifier = Modifier.padding(0.dp)
                                ) {
                                    Text("Kuralları ve KVKK metnini oku")
                                }
                            }
                        }
                    }

                    KarsimaPrimaryButton(
                        text = stringResource(R.string.action_register),
                        onClick = { onRegister(email, password, birthDateIso, kvkkAccepted) },
                        enabled = kvkkAccepted && email.isNotBlank() && password.isNotBlank() && birthDateIso.isNotBlank(),
                        isLoading = uiState.isLoading,
                        testTag = "register_submit_button"
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = {
                                resetEmail = email
                                showPasswordReset = true
                            },
                            modifier = Modifier.testTag("forgot_password_button")
                        ) {
                            Text("Şifremi unuttum")
                        }
                    }

                    KarsimaPrimaryButton(
                        text = stringResource(R.string.action_login),
                        onClick = { onLogin(email, password) },
                        enabled = email.isNotBlank() && password.isNotBlank(),
                        isLoading = uiState.isLoading,
                        testTag = "login_submit_button"
                    )
                }

                val googleSignInAvailable = remember { GoogleAuthHelper.isConfigured() }
                if (googleSignInAvailable) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(vertical = 4.dp)
                    ) {
                        HorizontalDivider(modifier = Modifier.weight(1f))
                        Text(
                            text = "veya",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider(modifier = Modifier.weight(1f))
                    }

                    KarsimaSecondaryButton(
                        text = stringResource(R.string.action_google_signin),
                        leadingIcon = Icons.Outlined.AccountCircle,
                        enabled = !uiState.isLoading,
                        onClick = {
                            scope.launch {
                                when (val outcome = GoogleAuthHelper.requestGoogleSignIn(context)) {
                                    is GoogleSignInOutcome.Success -> onGoogleAccountReceived(outcome.account)
                                    GoogleSignInOutcome.Cancelled -> Unit
                                    is GoogleSignInOutcome.NotConfigured -> onAuthError(outcome.message)
                                    is GoogleSignInOutcome.Error -> onAuthError(outcome.message)
                                }
                            }
                        },
                        testTag = "google_signin_button"
                    )
                }
            }
        }
    }

    if (showKvkkDialog) {
        KvkkPolicyDialog(
            onDismiss = { showKvkkDialog = false },
            onAccept = { kvkkAccepted = true }
        )
    }

    val pendingGoogle = uiState.pendingGoogleAccount
    if (pendingGoogle != null) {
        GoogleAgeGateDialog(
            email = pendingGoogle.email,
            onConfirm = onCompleteGoogleRegistration,
            onDismiss = onDismissPendingGoogle
        )
    }
}

@Composable
private fun PasswordResetSection(
    email: String,
    onEmailChange: (String) -> Unit,
    code: String,
    onCodeChange: (String) -> Unit,
    newPassword: String,
    onNewPasswordChange: (String) -> Unit,
    uiState: AccountUiState,
    onRequestCode: () -> Unit,
    onConfirmReset: () -> Unit,
    onBackToLogin: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            text = "Kayıtlı e-posta adresini gir, şifre sıfırlama kodunu gönderelim.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        KarsimaTextField(
            value = email,
            onValueChange = onEmailChange,
            label = "E-posta",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            testTag = "reset_email_input"
        )

        if (uiState.devResetCode != null) {
            KarsimaInfoCallout(
                title = "Yerel doğrulama kodu",
                body = "Harici e-posta sunucusu bağlı olmadığında test için sıfırlama kodun: ${uiState.devResetCode}"
            )
        }

        if (uiState.passwordResetEmailSentTo == null) {
            KarsimaPrimaryButton(
                text = "Sıfırlama kodu gönder",
                leadingIcon = Icons.Outlined.LockReset,
                isLoading = uiState.isLoading,
                onClick = onRequestCode,
                testTag = "reset_request_button"
            )
        } else {
            KarsimaTextField(
                value = code,
                onValueChange = onCodeChange,
                label = "6 haneli doğrulama kodu",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                testTag = "reset_code_input"
            )
            KarsimaTextField(
                value = newPassword,
                onValueChange = onNewPasswordChange,
                label = "Yeni şifre",
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                testTag = "reset_new_password_input"
            )
            KarsimaPrimaryButton(
                text = "Şifreyi güncelle",
                isLoading = uiState.isLoading,
                onClick = onConfirmReset,
                testTag = "reset_confirm_button"
            )
        }

        if (uiState.passwordResetCompleted) {
            KarsimaSecondaryButton(
                text = "Giriş ekranına dön",
                onClick = onBackToLogin
            )
        }
    }
}

@Composable
fun EmailVerificationScreen(
    email: String,
    uiState: AccountUiState,
    onVerifyCode: (String) -> Unit,
    onResendCode: () -> Unit,
    onSkipForNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    var code by rememberSaveable { mutableStateOf("") }

    BackHandler { onSkipForNow() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Email,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp)
            )

            Text(
                text = "E-postanı doğrula",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )

            Text(
                text = "$email adresine 6 haneli bir doğrulama kodu hazırladık.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (uiState.errorMessage != null) {
                KarsimaMessageBanner(message = uiState.errorMessage, isError = true)
            } else if (uiState.infoMessage != null) {
                KarsimaMessageBanner(message = uiState.infoMessage, isError = false)
            }

            if (uiState.devVerificationCode != null) {
                KarsimaInfoCallout(
                    title = "Yerel doğrulama kodu",
                    body = "Harici e-posta sunucusu bağlı olmadığında test için doğrulama kodun: ${uiState.devVerificationCode}"
                )
            }

            KarsimaTextField(
                value = code,
                onValueChange = { if (it.length <= 6) code = it },
                label = "6 haneli doğrulama kodu",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                testTag = "email_verify_code_input"
            )

            Spacer(modifier = Modifier.height(8.dp))

            KarsimaPrimaryButton(
                text = "Kodu doğrula",
                onClick = { onVerifyCode(code) },
                isLoading = uiState.isLoading,
                testTag = "email_verify_submit_button"
            )

            KarsimaSecondaryButton(
                text = "Yeni kod gönder",
                onClick = onResendCode,
                enabled = !uiState.isLoading,
                testTag = "email_verify_resend_button"
            )

            TextButton(
                onClick = onSkipForNow,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .testTag("email_verify_skip_button")
            ) {
                Text("Şimdilik geç, profil kurulumuna devam et")
            }
        }
    }
}

@Composable
private fun GoogleAgeGateDialog(
    email: String,
    onConfirm: (birthDateIso: String, kvkkAccepted: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var birthDate by remember { mutableStateOf("") }
    var accepted by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = "Yaş ve kural onayı",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "$email hesabı ile devam etmek için doğum tarihini ve kuralları onayla.",
                    style = MaterialTheme.typography.bodyMedium
                )
                BirthDateField(
                    birthDateIso = birthDate,
                    onBirthDateIsoChange = { birthDate = it }
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { accepted = !accepted }
                ) {
                    Checkbox(checked = accepted, onCheckedChange = { accepted = it })
                    Text(
                        text = stringResource(R.string.kvkk_consent_label),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(birthDate, accepted) }) {
                Text("Devam et")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Vazgeç")
            }
        }
    )
}
