package com.example.ui

import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.ComposeTestRule
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import com.example.ui.screens.WelcomeScreen
import com.example.ui.theme.KarsimaTheme

class WelcomeScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun startButtonIsVisibleAndInvokesCallback() {
        var startRequested = false

        composeRule.setContent {
            KarsimaTheme {
                WelcomeScreen(onStartClick = { startRequested = true })
            }
        }

        composeRule.onNodeWithTag("welcome_start_button")
            .assertExists()
            .assertHasClickAction()
            .performClick()

        composeRule.runOnIdle {
            assertTrue("Start callback should be invoked", startRequested)
        }
    }
}
