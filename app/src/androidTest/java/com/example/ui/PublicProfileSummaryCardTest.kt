package com.example.ui

import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.example.data.remote.PublicProfileDto
import com.example.ui.components.PublicProfileSummaryCard
import com.example.ui.theme.KarsimaTheme
import org.junit.Rule
import org.junit.Test

class PublicProfileSummaryCardTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun anonymousProfileShowsMaskedNameAndDoesNotRenderHiddenAge() {
        composeRule.setContent {
            KarsimaTheme {
                PublicProfileSummaryCard(
                    PublicProfileDto(
                        displayName = "Gizli Kişi",
                        city = "İstanbul",
                        country = "TR",
                        bio = "Merhaba",
                        avatarAssetId = null,
                        age = null,
                        charmLevelVisible = false,
                        publisherBadgeVisible = false
                    )
                )
            }
        }

        composeRule.onNodeWithText("Gizli Kişi").assertExists()
        composeRule.onNodeWithText("İstanbul · TR").assertExists()
        composeRule.onNodeWithText("Merhaba").assertExists()
        composeRule.onNodeWithText("yaş").assertDoesNotExist()
    }

    @Test
    fun visibleAgeIsRenderedOnlyWhenProvidedByTheServer() {
        composeRule.setContent {
            KarsimaTheme {
                PublicProfileSummaryCard(
                    PublicProfileDto(
                        displayName = "JOYO üyesi",
                        city = "",
                        country = "",
                        bio = "",
                        avatarAssetId = null,
                        age = 24,
                        charmLevelVisible = true,
                        publisherBadgeVisible = true
                    )
                )
            }
        }

        composeRule.onNodeWithText("JOYO üyesi").assertExists()
        composeRule.onNodeWithText("24 yaş").assertExists()
    }
}
