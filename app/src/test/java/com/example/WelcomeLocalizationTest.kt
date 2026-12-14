package com.example

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WelcomeLocalizationTest {

    @Test
    fun `welcome critical copy exists and is translated in every shipped locale`() {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val locales = listOf("tr", "en", "de", "it", "ru", "hi", "az")
        val requiredIds = listOf(
            R.string.welcome_tagline,
            R.string.welcome_subtitle,
            R.string.welcome_safety_note,
            R.string.welcome_logo_description,
            R.string.welcome_hero_description
        )

        fun localizedContext(languageTag: String): Context {
            val configuration = Configuration(base.resources.configuration).apply {
                setLocales(LocaleList.forLanguageTags(languageTag))
            }
            return base.createConfigurationContext(configuration)
        }

        val turkish = localizedContext("tr")
        locales.forEach { languageTag ->
            val localized = localizedContext(languageTag)
            requiredIds.forEach { id ->
                val value = localized.getString(id)
                assertFalse("$languageTag has a blank resource for $id", value.isBlank())
                if (languageTag != "tr") {
                    assertNotEquals(
                        "$languageTag unexpectedly falls back to Turkish for $id",
                        turkish.getString(id),
                        value
                    )
                }
            }
        }
    }

    @Test
    fun `welcome copy does not promise unavailable biometric verification`() {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val locales = listOf("tr", "en", "de", "it", "ru", "hi", "az")
        val misleadingTerms = listOf(
            "biometr", "biometric", "biometrisch", "biometrica",
            "биометр", "बायोमेट्र", "biometrik", "voiceprint", "sesli biyometr"
        )

        locales.forEach { languageTag ->
            val configuration = Configuration(base.resources.configuration).apply {
                setLocales(LocaleList.forLanguageTags(languageTag))
            }
            val localized = base.createConfigurationContext(configuration)
            val copy = listOf(
                localized.getString(R.string.welcome_subtitle),
                localized.getString(R.string.permission_rationale_single)
            ).joinToString(" ").lowercase()
            misleadingTerms.forEach { term ->
                assertFalse(
                    "$languageTag welcome copy contains an unavailable verification claim: $term",
                    copy.contains(term)
                )
            }
        }
    }
}
