package com.example.ui

import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.data.remote.DiscoveryMatchDto
import com.example.data.remote.DiscoveryUserDto
import com.example.ui.screens.DiscoveryTab
import com.example.ui.theme.KarsimaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class DiscoveryTabTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun likeActionUsesViewerBoundActorReference() {
        var likedRef: String? = null
        composeRule.setContent {
            KarsimaTheme {
                DiscoveryTab(
                    users = listOf(DiscoveryUserDto("v1.sample-reference-123456", "Deniz", age = 25, city = "İstanbul")),
                    matches = emptyList(),
                    isLoading = false,
                    error = null,
                    matchedActorRef = null,
                    matchedName = null,
                    onRefresh = {},
                    onLike = { likedRef = it },
                    onPass = {},
                    onBlock = {},
                    onReport = { _, _ -> },
                    onDismissMatch = {},
                    onOpenChat = {}
                )
            }
        }

        composeRule.onNodeWithText("Deniz").assertExists()
        composeRule.onNodeWithTag("discovery_like").performClick()
        assertEquals("v1.sample-reference-123456", likedRef)
    }


    @Test
    fun emptyAndErrorStatesExposeRecoveryAction() {
        var refreshCount = 0
        composeRule.setContent {
            KarsimaTheme {
                DiscoveryTab(
                    users = emptyList(),
                    matches = emptyList(),
                    isLoading = false,
                    error = "Keşfet bağlantısı kurulamadı.",
                    matchedActorRef = null,
                    matchedName = null,
                    onRefresh = { refreshCount++ },
                    onLike = {},
                    onPass = {},
                    onBlock = {},
                    onReport = { _, _ -> },
                    onDismissMatch = {},
                    onOpenChat = {}
                )
            }
        }

        composeRule.onNodeWithText("Keşfet bağlantısı kurulamadı.").assertExists()
        composeRule.onNodeWithText("Tekrar dene").performClick()
        assertEquals(1, refreshCount)
    }

    @Test
    fun mutualMatchOffersExistingChatHandoff() {
        var openedRef: String? = null
        composeRule.setContent {
            KarsimaTheme {
                DiscoveryTab(
                    users = emptyList(),
                    matches = listOf(DiscoveryMatchDto("v1.match-reference-123456", "Ece", matchedAt = "2026-12-23T09:00:00Z")),
                    isLoading = false,
                    error = null,
                    matchedActorRef = "v1.match-reference-123456",
                    matchedName = "Ece",
                    onRefresh = {},
                    onLike = {},
                    onPass = {},
                    onBlock = {},
                    onReport = { _, _ -> },
                    onDismissMatch = {},
                    onOpenChat = { openedRef = it }
                )
            }
        }

        composeRule.onNodeWithText("Eşleşme gerçekleşti!").assertExists()
        composeRule.onNodeWithText("Sohbete geç").performClick()
        assertEquals("v1.match-reference-123456", openedRef)
    }
}
