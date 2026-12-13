package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.KarsimaDatabase
import com.example.data.local.SessionDataStore
import com.example.data.repository.LocalAccountRepository
import com.example.security.PasswordHasher
import com.example.ui.state.AccountViewModel
import com.example.ui.theme.KarsimaTheme
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class KarsimaFlowRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var database: KarsimaDatabase
    private lateinit var viewModel: AccountViewModel

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, KarsimaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repository = LocalAccountRepository(
            dao = database.accountDao(),
            sessionDataStore = SessionDataStore(context),
            passwordHasher = PasswordHasher(iterations = 500)
        )
        viewModel = AccountViewModel(repository)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `welcome to register enforces 18 plus age gate and advances to profile setup`() {
        composeRule.setContent {
            KarsimaTheme {
                KarsimaApp(viewModel = viewModel)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("welcome_start_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("auth_email_input").performTextInput("ayse@example.com")
        composeRule.onNodeWithTag("auth_password_input").performTextInput("Karsima123")
        composeRule.onNodeWithTag("register_birthdate_input").performTextInput("2012-01-01")
        composeRule.onNodeWithTag("register_kvkk_checkbox").performScrollTo().performClick()
        composeRule.onNodeWithTag("register_submit_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("auth_error_banner").assertIsDisplayed()
        composeRule.onNodeWithText("Joyo yalnızca 18 yaş ve üzeri kullanıcılar içindir.").assertIsDisplayed()

        // Replace birthdate with valid 18+ date
        viewModel.registerWithEmail(
            email = "ayse@example.com",
            password = "Karsima123",
            birthDateIso = "1998-05-14",
            kvkkAccepted = true
        )
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("email_verify_skip_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("profile_username_input").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_username_input").performTextInput("ayse_sohbet")
        composeRule.onNodeWithTag("profile_bio_input").performScrollTo().performTextInput("Kahve ve sinema sohbetleri.")
        composeRule.onNodeWithTag("interest_chip_Kahve").performScrollTo().performClick()
        composeRule.onNodeWithTag("profile_save_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("request_permissions_button").assertIsDisplayed()
        composeRule.onNodeWithTag("permissions_skip_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_match_button").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_profile").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("profile_summary_username").assertIsDisplayed()
    }
}
