package com.example.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.domain.model.FriendItem
import com.example.domain.model.FriendshipStatus
import com.example.domain.model.UserProfile
import com.example.ui.screens.FriendsTab
import com.example.ui.theme.KarsimaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class FriendsTabActorReferenceTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun incomingFriend() = FriendItem(
        friendshipId = "v1.viewer-bound-opaque-token",
        peer = UserProfile(
            id = "legacy-id-kept-in-memory",
            email = "",
            username = "Gizli Kişi",
            actorRef = "v1.viewer-bound-opaque-token"
        ),
        status = FriendshipStatus.PENDING_INCOMING,
        isOnlineVisible = false
    )

    @Test
    fun acceptRequestPassesActorReferenceToCallback() {
        var receivedId = ""
        var accepted = false
        composeRule.setContent {
            KarsimaTheme {
                FriendsTab(
                    friends = listOf(incomingFriend()),
                    onRespondRequest = { id, accept -> receivedId = id; accepted = accept },
                    onStartChat = {},
                    onCallFriend = {}
                )
            }
        }

        composeRule.onNodeWithTag("accept_friend_Gizli Kişi").performClick()
        composeRule.runOnIdle {
            assertEquals("v1.viewer-bound-opaque-token", receivedId)
            assertEquals(true, accepted)
        }
    }

    @Test
    fun declineRequestPassesActorReferenceToCallback() {
        var receivedId = ""
        var accepted = true
        composeRule.setContent {
            KarsimaTheme {
                FriendsTab(
                    friends = listOf(incomingFriend()),
                    onRespondRequest = { id, accept -> receivedId = id; accepted = accept },
                    onStartChat = {},
                    onCallFriend = {}
                )
            }
        }

        composeRule.onNodeWithTag("decline_friend_Gizli Kişi").performClick()
        composeRule.runOnIdle {
            assertEquals("v1.viewer-bound-opaque-token", receivedId)
            assertEquals(false, accepted)
        }
    }
}
