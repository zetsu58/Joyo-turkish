package com.example.ui

import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import com.example.domain.model.UserProfile
import com.example.ui.screens.ProfileSetupScreen
import com.example.ui.state.AccountUiState
import com.example.ui.theme.KarsimaTheme

class ProfileSetupScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun newProfileShowsJoyoIntroductionAndRequiredProfileFields() {
        composeRule.setContent {
            KarsimaTheme {
                ProfileSetupScreen(
                    currentProfile = UserProfile(id = "test-user", email = "test@example.com"),
                    uiState = AccountUiState(),
                    isEditingExisting = false,
                    onBack = null,
                    onImportAvatar = { _, _ -> },
                    onRequestPhoneCode = { _ -> },
                    onConfirmPhoneCode = { _, _ -> },
                    onSaveProfile = { _, _, _, _, _, _, _, _ -> }
                )
            }
        }

        composeRule.onNodeWithTag("joyo_profile_intro").assertExists()
        composeRule.onNodeWithText("JOYO • PROFİLİN").assertExists()
        composeRule.onNodeWithText("Topluluğa kendini tanıtarak başla.").assertExists()
        composeRule.onNodeWithTag("profile_username_input").assertExists()
        composeRule.onNodeWithTag("profile_bio_input").assertExists()
        composeRule.onNodeWithTag("profile_save_button").assertExists()
    }

    @Test
    fun editingProfileUsesUpdateCopy() {
        composeRule.setContent {
            KarsimaTheme {
                ProfileSetupScreen(
                    currentProfile = UserProfile(id = "test-user", email = "test@example.com"),
                    uiState = AccountUiState(),
                    isEditingExisting = true,
                    onBack = {},
                    onImportAvatar = { _, _ -> },
                    onRequestPhoneCode = { _ -> },
                    onConfirmPhoneCode = { _, _ -> },
                    onSaveProfile = { _, _, _, _, _, _, _, _ -> }
                )
            }
        }

        composeRule.onNodeWithText("Profili düzenle").assertExists()
        composeRule.onNodeWithText("Profilini güncelle, kendini yansıt.").assertExists()
    }
}
