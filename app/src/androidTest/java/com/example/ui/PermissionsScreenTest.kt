package com.example.ui

import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import com.example.ui.screens.PermissionsScreen
import com.example.ui.theme.KarsimaTheme

class PermissionsScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun joyoPermissionIntroductionAndMicrophoneRationaleAreVisible() {
        composeRule.setContent {
            KarsimaTheme {
                PermissionsScreen(onContinue = {})
            }
        }

        composeRule.onNodeWithTag("joyo_permissions_intro").assertExists()
        composeRule.onNodeWithText("JOYO • SON HAZIRLIK").assertExists()
        composeRule.onNodeWithText("Sesini topluluğa aç.").assertExists()
        composeRule.onNodeWithText("Mikrofon ve sesli doğrulama izni").assertExists()
    }
}
