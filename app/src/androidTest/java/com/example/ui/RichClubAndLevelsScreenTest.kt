package com.example.ui

import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test
import com.example.domain.model.UserEconomyProgress
import com.example.ui.screens.RichClubAndLevelsScreen
import com.example.ui.theme.KarsimaTheme

class RichClubAndLevelsScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun r3AccountShowsPermanentRenameEntitlementAndR4FeatureAsNextUnlock() {
        composeRule.setContent {
            KarsimaTheme {
                RichClubAndLevelsScreen(
                    economy = UserEconomyProgress(userId = "test-user", wealthXp = 700L),
                    bannerMessage = null,
                    bannerIsError = false,
                    onToggleInvisibleEntry = {},
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("permanent_username_change_unlocked").assertExists()
        composeRule.onNodeWithTag("rich_club_tier_3").performScrollTo().assertExists()
        composeRule.onNodeWithTag("rich_club_tier_4").performScrollTo().assertExists()
        composeRule.onNodeWithTag("rich_club_feature_4_0").assertExists()
    }
}
