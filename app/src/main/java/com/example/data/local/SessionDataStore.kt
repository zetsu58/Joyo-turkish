package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AppThemeMode
import com.example.domain.model.CallMode
import com.example.domain.model.GenderFilter
import com.example.domain.model.MatchFilter
import com.example.domain.model.SessionTokens
import com.example.domain.model.UserSettingsPreferences
import com.example.domain.model.VoiceVibe
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.sessionDataStore: DataStore<Preferences> by preferencesDataStore(name = "karsima_session")

data class StoredSessionState(
    val userId: String? = null,
    val accessToken: String? = null,
    val refreshToken: String? = null,
    val accessExpiresAtMillis: Long = 0L,
    val deviceId: String = "",
    val onboardingCompleted: Boolean = false
)

class SessionDataStore(private val context: Context) {

    val sessionFlow: Flow<StoredSessionState> = context.sessionDataStore.data.map { prefs ->
        StoredSessionState(
            userId = prefs[KEY_USER_ID],
            accessToken = prefs[KEY_ACCESS_TOKEN],
            refreshToken = prefs[KEY_REFRESH_TOKEN],
            accessExpiresAtMillis = prefs[KEY_ACCESS_EXPIRES_AT] ?: 0L,
            deviceId = prefs[KEY_DEVICE_ID] ?: "",
            onboardingCompleted = prefs[KEY_ONBOARDING_COMPLETED] ?: false
        )
    }

    val settingsFlow: Flow<UserSettingsPreferences> = context.sessionDataStore.data.map { prefs ->
        UserSettingsPreferences(
            defaultFilter = MatchFilter(
                mode = CallMode.AUDIO,
                vibe = VoiceVibe.entries.firstOrNull { it.name == prefs[KEY_FILTER_VIBE] } ?: VoiceVibe.SERBEST,
                genderFilter = GenderFilter.entries.firstOrNull { it.name == prefs[KEY_FILTER_GENDER] } ?: GenderFilter.ALL,
                country = prefs[KEY_FILTER_COUNTRY] ?: "Hepsi",
                city = prefs[KEY_FILTER_CITY] ?: "Hepsi",
                minAge = prefs[KEY_FILTER_MIN_AGE] ?: 18,
                maxAge = prefs[KEY_FILTER_MAX_AGE] ?: 45
            ),
            hideOnlineStatus = prefs[KEY_HIDE_ONLINE] ?: false,
            notificationsFriendRequests = prefs[KEY_NOTIF_FRIEND_REQ] ?: true,
            notificationsMessages = prefs[KEY_NOTIF_MESSAGES] ?: true,
            notificationsFriendOnline = prefs[KEY_NOTIF_FRIEND_ONLINE] ?: false,
            blockScreenshotsInCall = prefs[KEY_BLOCK_SCREENSHOTS] ?: true,
            autoSafetyModerationEnabled = prefs[KEY_AUTO_SAFETY] ?: true,
            biometricAppLockEnabled = prefs[KEY_BIOMETRIC_LOCK] ?: false,
            voiceNoiseSuppressionEnabled = prefs[KEY_NOISE_SUPPRESSION] ?: true,
            themeMode = AppThemeMode.fromNameOrDefault(prefs[KEY_THEME_MODE]),
            languageCode = prefs[KEY_LANGUAGE_CODE] ?: "tr",
            soundEffectsEnabled = prefs[KEY_SOUND_EFFECTS] ?: true
        )
    }

    suspend fun getOrCreateDeviceId(): String {
        val existing = context.sessionDataStore.data.first()[KEY_DEVICE_ID]
        if (!existing.isNullOrBlank()) return existing
        val created = "android_${UUID.randomUUID()}"
        context.sessionDataStore.edit { prefs ->
            prefs[KEY_DEVICE_ID] = created
        }
        return created
    }

    suspend fun saveSession(tokens: SessionTokens) {
        context.sessionDataStore.edit { prefs ->
            prefs[KEY_USER_ID] = tokens.userId
            prefs[KEY_ACCESS_TOKEN] = tokens.accessToken
            prefs[KEY_REFRESH_TOKEN] = tokens.refreshToken
            prefs[KEY_ACCESS_EXPIRES_AT] = tokens.accessExpiresAtMillis
            prefs[KEY_DEVICE_ID] = tokens.deviceId
            prefs[KEY_ONBOARDING_COMPLETED] = true
        }
    }

    suspend fun markOnboardingCompleted() {
        context.sessionDataStore.edit { prefs ->
            prefs[KEY_ONBOARDING_COMPLETED] = true
        }
    }

    suspend fun saveSettings(settings: UserSettingsPreferences) {
        context.sessionDataStore.edit { prefs ->
            prefs[KEY_FILTER_MODE] = CallMode.AUDIO.name
            prefs[KEY_FILTER_VIBE] = settings.defaultFilter.vibe.name
            prefs[KEY_FILTER_GENDER] = settings.defaultFilter.genderFilter.name
            prefs[KEY_FILTER_COUNTRY] = settings.defaultFilter.country
            prefs[KEY_FILTER_CITY] = settings.defaultFilter.city
            prefs[KEY_FILTER_MIN_AGE] = settings.defaultFilter.minAge
            prefs[KEY_FILTER_MAX_AGE] = settings.defaultFilter.maxAge
            prefs[KEY_HIDE_ONLINE] = settings.hideOnlineStatus
            prefs[KEY_NOTIF_FRIEND_REQ] = settings.notificationsFriendRequests
            prefs[KEY_NOTIF_MESSAGES] = settings.notificationsMessages
            prefs[KEY_NOTIF_FRIEND_ONLINE] = settings.notificationsFriendOnline
            prefs[KEY_BLOCK_SCREENSHOTS] = settings.blockScreenshotsInCall
            prefs[KEY_AUTO_SAFETY] = settings.autoSafetyModerationEnabled
            prefs[KEY_BIOMETRIC_LOCK] = settings.biometricAppLockEnabled
            prefs[KEY_NOISE_SUPPRESSION] = settings.voiceNoiseSuppressionEnabled
            prefs[KEY_THEME_MODE] = settings.themeMode.name
            prefs[KEY_LANGUAGE_CODE] = settings.languageCode
            prefs[KEY_SOUND_EFFECTS] = settings.soundEffectsEnabled
        }
    }

    suspend fun clearSession() {
        context.sessionDataStore.edit { prefs ->
            prefs.remove(KEY_USER_ID)
            prefs.remove(KEY_ACCESS_TOKEN)
            prefs.remove(KEY_REFRESH_TOKEN)
            prefs.remove(KEY_ACCESS_EXPIRES_AT)
        }
    }

    private companion object {
        val KEY_USER_ID = stringPreferencesKey("current_user_id")
        val KEY_ACCESS_TOKEN = stringPreferencesKey("access_token")
        val KEY_REFRESH_TOKEN = stringPreferencesKey("refresh_token")
        val KEY_ACCESS_EXPIRES_AT = longPreferencesKey("access_expires_at")
        val KEY_DEVICE_ID = stringPreferencesKey("device_id")
        val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")

        val KEY_FILTER_MODE = stringPreferencesKey("filter_mode")
        val KEY_FILTER_VIBE = stringPreferencesKey("filter_vibe")
        val KEY_FILTER_GENDER = stringPreferencesKey("filter_gender")
        val KEY_FILTER_COUNTRY = stringPreferencesKey("filter_country")
        val KEY_FILTER_CITY = stringPreferencesKey("filter_city")
        val KEY_FILTER_MIN_AGE = intPreferencesKey("filter_min_age")
        val KEY_FILTER_MAX_AGE = intPreferencesKey("filter_max_age")
        val KEY_HIDE_ONLINE = booleanPreferencesKey("hide_online")
        val KEY_NOTIF_FRIEND_REQ = booleanPreferencesKey("notif_friend_req")
        val KEY_NOTIF_MESSAGES = booleanPreferencesKey("notif_messages")
        val KEY_NOTIF_FRIEND_ONLINE = booleanPreferencesKey("notif_friend_online")
        val KEY_BLOCK_SCREENSHOTS = booleanPreferencesKey("block_screenshots")
        val KEY_AUTO_SAFETY = booleanPreferencesKey("auto_safety")
        val KEY_BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock")
        val KEY_NOISE_SUPPRESSION = booleanPreferencesKey("voice_noise_suppression")
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_LANGUAGE_CODE = stringPreferencesKey("language_code")
        val KEY_SOUND_EFFECTS = booleanPreferencesKey("sound_effects")
    }
}
