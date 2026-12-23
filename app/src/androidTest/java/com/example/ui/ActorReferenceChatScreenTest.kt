package com.example.ui

import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.example.data.remote.PublicProfileDto
import com.example.data.remote.SocialActorMessageDto
import com.example.ui.screens.ActorReferenceChatScreen
import com.example.ui.theme.KarsimaTheme
import org.junit.Rule
import org.junit.Test

class ActorReferenceChatScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun rendersActorConversationWithoutPeerUuidInput() {
        composeRule.setContent {
            KarsimaTheme {
                ActorReferenceChatScreen(
                    profile = PublicProfileDto(
                        displayName = "Gizli Kişi",
                        city = "",
                        country = "",
                        bio = "",
                        avatarAssetId = null,
                        age = null,
                        charmLevelVisible = false,
                        publisherBadgeVisible = false
                    ),
                    messages = listOf(
                        SocialActorMessageDto(
                            id = "message-1",
                            direction = "INCOMING",
                            body = "Merhaba",
                            createdAt = "2026-12-23T09:00:00.000Z"
                        )
                    ),
                    isLoading = false,
                    error = null,
                    onRefresh = {},
                    onSendMessage = { true },
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("joyo_actor_reference_chat_screen").assertExists()
        composeRule.onNodeWithText("Gizli Kişi").assertExists()
        composeRule.onNodeWithText("Merhaba").assertExists()
        composeRule.onNodeWithTag("actor_chat_input").assertExists()
        composeRule.onNodeWithTag("actor_chat_send").assertExists()
    }

    @Test
    fun expiredReferenceErrorIsVisibleAndRefreshIsAvailable() {
        composeRule.setContent {
            KarsimaTheme {
                ActorReferenceChatScreen(
                    profile = null,
                    messages = emptyList(),
                    isLoading = false,
                    error = "Sohbet referansının süresi dolmuş.",
                    onRefresh = {},
                    onSendMessage = { false },
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithText("Sohbet referansının süresi dolmuş.").assertExists()
        composeRule.onNodeWithText("Yenile").assertExists()
    }
}
