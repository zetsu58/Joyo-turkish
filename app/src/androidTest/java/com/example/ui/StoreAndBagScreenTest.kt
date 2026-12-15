package com.example.ui

import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import com.example.domain.model.UserEconomyProgress
import com.example.domain.model.WalletSummary
import com.example.ui.screens.StoreAndBagScreen
import com.example.ui.theme.KarsimaTheme

class StoreAndBagScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun storeTabsSwitchBetweenGoldPointsAndInventory() {
        composeRule.setContent {
            KarsimaTheme {
                StoreAndBagScreen(
                    wallet = WalletSummary(
                        userId = "test-user",
                        coinBalance = 500L,
                        diamondBalance = 0L,
                        isVip = false,
                        vipExpiresAtMillis = null
                    ),
                    economy = UserEconomyProgress(userId = "test-user", gamePoints = 500L),
                    inventory = emptyList(),
                    bannerMessage = null,
                    bannerIsError = false,
                    onPurchaseItem = {},
                    onEquipItem = {},
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("store_tab_altin").assertExists()
        composeRule.onNodeWithText("Kuzey Işıkları Çerçevesi").assertExists()

        composeRule.onNodeWithTag("store_tab_puan").performClick()
        composeRule.onNodeWithText("Puan Neon Çerçeve").assertExists()

        composeRule.onNodeWithTag("store_tab_cantam").performClick()
        composeRule.onNodeWithText("Çantan boş").assertExists()
    }
}
