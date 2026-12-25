package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.localization.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "voice_med_prefs")

data class UserSettings(
    val language: AppLanguage = AppLanguage.ENGLISH,
    val largeTextMode: Boolean = false,
    val speakMedicineDetailsAfterVoice: Boolean = true
)

class UserPreferences(private val context: Context) {
    private object Keys {
        val LANGUAGE_CODE = stringPreferencesKey("language_code")
        val LARGE_TEXT_MODE = booleanPreferencesKey("large_text_mode")
        val SPEAK_AFTER_VOICE = booleanPreferencesKey("speak_after_voice")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            language = AppLanguage.fromCode(prefs[Keys.LANGUAGE_CODE]),
            largeTextMode = prefs[Keys.LARGE_TEXT_MODE] ?: false,
            speakMedicineDetailsAfterVoice = prefs[Keys.SPEAK_AFTER_VOICE] ?: true
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LANGUAGE_CODE] = language.code
        }
    }

    suspend fun setLargeTextMode(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LARGE_TEXT_MODE] = enabled
        }
    }

    suspend fun setSpeakAfterVoice(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SPEAK_AFTER_VOICE] = enabled
        }
    }
}
