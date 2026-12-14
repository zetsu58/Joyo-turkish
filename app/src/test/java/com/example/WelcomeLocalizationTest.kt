package com.example

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WelcomeLocalizationTest {

    @Test
    fun `welcome critical copy exists in every shipped locale`() {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val locales = listOf("tr", "en", "de", "it", "ru", "hi", "az")
        val requiredIds = listOf(
            R.string.welcome_tagline,
            R.string.welcome_subtitle,
            R.string.welcome_safety_note,
            R.string.welcome_logo_description,
            R.string.welcome_hero_description
        )

        locales.forEach { languageTag ->
            val configuration = Configuration(base.resources.configuration).apply {
                setLocales(LocaleList.forLanguageTags(languageTag))
            }
            val localized = base.createConfigurationContext(configuration)
            requiredIds.forEach { id ->
                val value = localized.getString(id)
                assertFalse("$languageTag has a blank resource for $id", value.isBlank())
            }
        }

        val turkish = Configuration(base.resources.configuration).apply {
            setLocales(LocaleList.forLanguageTags("tr"))
        }
        val english = Configuration(base.resources.configuration).apply {
            setLocales(LocaleList.forLanguageTags("en"))
        }
        val trContext = base.createConfigurationContext(turkish)
        val enContext = base.createConfigurationContext(english)
        assertTrue(
            "English welcome copy must not silently fall back to Turkish",
            trContext.getString(R.string.welcome_tagline) != enContext.getString(R.string.welcome_tagline)
        )
    }
}