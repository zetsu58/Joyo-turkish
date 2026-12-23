package com.example.ui

import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.example.domain.model.UserProfile
import com.example.ui.screens.BlockedUsersScreen
import com.example.ui.theme.KarsimaTheme
import org.junit.Rule
import org.junit.Test

class BlockedUsersActorReferenceTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun unblockActionPassesActorReferenceWhenAvailable() {
        var received = ""
        composeRule.setContent {
            KarsimaTheme {
                BlockedUsersScreen(
                    blockedUsers = listOf(
                        UserProfile(
                            id = "legacy-user-id",
                            email = "",
                            username = "Gizli Kişi",
                            city = "",
                            country = "",
                            actorRef = "v1.encrypted-viewer-bound-reference"
                        )
                    ),
                    onUnblock = { received = it },
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("unblock_user_Gizli Kişi").assertExists().performClick()
        composeRule.runOnIdle {
            assert(received == "v1.encrypted-viewer-bound-reference")
        }
    }

    @Test
    fun legacyCachedBlockedUserFallsBackToExistingIdentifier() {
        var received = ""
        composeRule.setContent {
            KarsimaTheme {
                BlockedUsersScreen(
                    blockedUsers = listOf(
                        UserProfile(
                            id = "legacy-user-id",
                            email = "",
                            username = "Eski kayıt",
                            city = "",
                            country = ""
                        )
                    ),
                    onUnblock = { received = it },
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("unblock_user_Eski kayıt").assertExists().performClick()
        composeRule.runOnIdle {
            assert(received == "legacy-user-id")
        }
    }
}
