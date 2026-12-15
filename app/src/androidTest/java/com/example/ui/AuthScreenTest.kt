package com.example.ui

import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import com.example.ui.screens.AuthScreen
import com.example.ui.state.AccountUiState
import com.example.ui.theme.KarsimaTheme

class AuthScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun registerPanelIsVisibleAndLoginTabUpdatesBrandCopy() {
        composeRule.setContent {
            KarsimaTheme {
                AuthScreen(
                    uiState = AccountUiState(),
                    onBackToWelcome = {},
                    onRegister = { _, _, _, _ -> },
                    onLogin = { _, _ -> },
                    onRequestPasswordReset = {},
                    onConfirmPasswordReset = { _, _, _ -> },
                    onClearPasswordReset = {},
                    onGoogleAccountReceived = {},
                    onCompleteGoogleRegistration = { _, _ -> },
                    onDismissPendingGoogle = {},
                    onAuthError = {}
                )
            }
        }

        composeRule.onNodeWithTag("joyo_auth_brand_panel").assertExists()
        composeRule.onNodeWithText("Yeni bir topluluğa katıl.").assertExists()

        composeRule.onNodeWithTag("auth_tab_login").performClick()
        composeRule.onNodeWithText("Seni yeniden görmek güzel.").assertExists()
    }

    @Test
    fun loginSubmitStartsDisabledUntilCredentialsAreEntered() {
        var loginCalled = false
        composeRule.setContent {
            KarsimaTheme {
                AuthScreen(
                    uiState = AccountUiState(),
                    onBackToWelcome = {},
                    onRegister = { _, _, _, _ -> },
                    onLogin = { _, _ -> loginCalled = true },
                    onRequestPasswordReset = {},
                    onConfirmPasswordReset = { _, _, _ -> },
                    onClearPasswordReset = {},
                    onGoogleAccountReceived = {},
                    onCompleteGoogleRegistration = { _, _ -> },
                    onDismissPendingGoogle = {},
                    onAuthError = {}
                )
            }
        }

        composeRule.onNodeWithTag("auth_tab_login").performClick()
        composeRule.onNodeWithTag("login_submit_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("auth_email_input").performTextInput("test@example.com")
        composeRule.onNodeWithTag("auth_password_input").performTextInput("Password123")
        composeRule.onNodeWithTag("login_submit_button").assertIsEnabled().performClick()
        composeRule.runOnIdle { assertTrue(loginCalled) }
    }
}
