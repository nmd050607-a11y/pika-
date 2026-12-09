package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.jarvisDataStore: DataStore<Preferences> by preferencesDataStore(name = "jarvis_settings")

data class JarvisVoiceOption(
  val name: String,
  val styleTag: String,
)

data class JarvisModelOption(
  val id: String,
  val label: String,
)

data class JarvisSettings(
  val apiKey: String = "",
  val voiceName: String = DEFAULT_VOICE,
  val modelId: String = DEFAULT_MODEL,
  val systemPrompt: String = DEFAULT_SYSTEM_PROMPT,
) {
  companion object {
    const val DEFAULT_VOICE = "Charon"
    const val DEFAULT_MODEL = "models/gemini-3.8-live"
    const val DEFAULT_SYSTEM_PROMPT =
      "You are Pika (P.I.K.A.), a sharp, composed, and highly capable AI voice assistant. " +
        "Respond concisely and naturally in the user's language (English, Bengali, Hindi, or Hinglish) " +
        "with clarity, precision, and subtle wit."

    val VOICE_OPTIONS = listOf(
      JarvisVoiceOption("Charon", "Analytical"),
      JarvisVoiceOption("Fenrir", "Dynamic"),
      JarvisVoiceOption("Puck", "Upbeat"),
      JarvisVoiceOption("Kore", "Clear"),
      JarvisVoiceOption("Aoede", "Warm"),
      JarvisVoiceOption("Orus", "Deep"),
      JarvisVoiceOption("Zephyr", "Bright"),
      JarvisVoiceOption("Leda", "Gentle"),
    )

    val MODEL_OPTIONS = listOf(
      JarvisModelOption("models/gemini-3.8-live", "Gemini 3.8 Live"),
      JarvisModelOption("models/gemini-3.1-flash-live-preview", "Gemini 3.1 Flash Live"),
      JarvisModelOption("models/gemini-2.5-flash-native-audio-preview-12-2025", "Gemini 2.5 Native Audio"),
    )
  }
}

class SettingsRepository(private val context: Context) {
  private object Keys {
    val API_KEY = stringPreferencesKey("gemini_api_key")
    val VOICE_NAME = stringPreferencesKey("voice_name")
    val MODEL_ID = stringPreferencesKey("model_id")
    val SYSTEM_PROMPT = stringPreferencesKey("system_prompt")
  }

  val settingsFlow: Flow<JarvisSettings> = context.jarvisDataStore.data.map { prefs ->
    JarvisSettings(
      apiKey = prefs[Keys.API_KEY].orEmpty(),
      voiceName = prefs[Keys.VOICE_NAME]?.takeIf { it.isNotBlank() } ?: JarvisSettings.DEFAULT_VOICE,
      modelId = prefs[Keys.MODEL_ID]?.takeIf { it.isNotBlank() } ?: JarvisSettings.DEFAULT_MODEL,
      systemPrompt = prefs[Keys.SYSTEM_PROMPT]?.takeIf { it.isNotBlank() }
        ?: JarvisSettings.DEFAULT_SYSTEM_PROMPT,
    )
  }

  suspend fun saveSettings(
    apiKey: String,
    voiceName: String,
    modelId: String,
    systemPrompt: String,
  ) {
    val normalizedModel = modelId.trim().let { raw ->
      when {
        raw.isBlank() -> JarvisSettings.DEFAULT_MODEL
        raw.startsWith("models/") -> raw
        else -> "models/$raw"
      }
    }
    context.jarvisDataStore.edit { prefs ->
      prefs[Keys.API_KEY] = apiKey.trim()
      prefs[Keys.VOICE_NAME] = voiceName.trim().ifBlank { JarvisSettings.DEFAULT_VOICE }
      prefs[Keys.MODEL_ID] = normalizedModel
      prefs[Keys.SYSTEM_PROMPT] = systemPrompt.trim().ifBlank { JarvisSettings.DEFAULT_SYSTEM_PROMPT }
    }
  }
}
