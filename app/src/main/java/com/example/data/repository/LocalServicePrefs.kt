package com.example.data.repository

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.aetheronDataStore by preferencesDataStore(name = "aetheron_service_prefs")

data class ServiceRuntimePrefs(
    val wakePhraseEnabled: Boolean = false,
    val floatingBubbleEnabled: Boolean = true,
    val languageCode: String = "en-IN",
    val selectedVoiceId: String = "sovereign_sapphire",
)

class LocalServicePrefs(private val context: Context) {
    private val appContext = context.applicationContext

    private object Keys {
        val WAKE_PHRASE = booleanPreferencesKey("wake_phrase_enabled")
        val FLOATING_BUBBLE = booleanPreferencesKey("floating_bubble_enabled")
        val LANGUAGE_CODE = stringPreferencesKey("language_code")
        val VOICE_ID = stringPreferencesKey("selected_voice_id")
    }

    val prefsFlow: Flow<ServiceRuntimePrefs> = appContext.aetheronDataStore.data.map { prefs ->
        ServiceRuntimePrefs(
            wakePhraseEnabled = prefs[Keys.WAKE_PHRASE] ?: false,
            floatingBubbleEnabled = prefs[Keys.FLOATING_BUBBLE] ?: true,
            languageCode = prefs[Keys.LANGUAGE_CODE] ?: "en-IN",
            selectedVoiceId = prefs[Keys.VOICE_ID] ?: "sovereign_sapphire",
        )
    }

    suspend fun update(
        wakePhraseEnabled: Boolean,
        floatingBubbleEnabled: Boolean,
        languageCode: String,
        selectedVoiceId: String,
    ) {
        appContext.aetheronDataStore.edit { prefs ->
            prefs[Keys.WAKE_PHRASE] = wakePhraseEnabled
            prefs[Keys.FLOATING_BUBBLE] = floatingBubbleEnabled
            prefs[Keys.LANGUAGE_CODE] = languageCode
            prefs[Keys.VOICE_ID] = selectedVoiceId
        }
    }
}
