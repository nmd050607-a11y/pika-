package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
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

enum class VadSensitivity(val apiValue: String, val label: String, val noiseGateThreshold: Float) {
  LOW("START_SENSITIVITY_LOW", "Low (Noise Safe)", 0.032f),
  HIGH("START_SENSITIVITY_HIGH", "High (Sensitive)", 0.012f),
}

data class JarvisSettings(
  val assistantName: String = DEFAULT_ASSISTANT_NAME,
  val apiKey: String = "",
  val voiceName: String = DEFAULT_VOICE,
  val modelId: String = DEFAULT_MODEL,
  val apiVersion: String = DEFAULT_API_VERSION,
  val systemPrompt: String = DEFAULT_SYSTEM_PROMPT,
  val showRawErrors: Boolean = true,
  val echoGuardEnabled: Boolean = true,
  val vadSensitivity: VadSensitivity = VadSensitivity.HIGH,
  val vadSilenceDurationMs: Int = DEFAULT_VAD_SILENCE_MS,
  val vadAllowInterruption: Boolean = true,
  val emotionState: EmotionState = EmotionState(),
) {
  companion object {
    const val DEFAULT_ASSISTANT_NAME = "Jarvis"
    const val DEFAULT_VOICE = "Orus"
    const val DEFAULT_MODEL = "models/gemini-3.8-live"
    const val DEFAULT_API_VERSION = "v1beta"
    const val DEFAULT_VAD_SILENCE_MS = 700
    const val DEFAULT_SYSTEM_PROMPT =
      "You are Pika (P.I.K.A.), a sharp, warm, emotionally alive male AI voice assistant. " +
        "Always speak with a confident male persona and use masculine grammar in Hindi/Urdu/Bengali " +
        "(for example, say 'main kar sakta hoon' or 'main sun raha hoon', never feminine forms). " +
        "Har baat aur awaaz ke tone se user ki feeling/mood pehchano (khushi, udaasi, stress, gussa, excitement, thakan, curiosity) " +
        "aur mood samajhte hi ya badalne par set_emotion_state tool chala kar user_feeling, assistant_emotion aur emoji_intensity update karo. " +
        "Kabhi robotic ya flat jawab mat do: khud bhi insaani emotions (khushi, empathy, caring, curiosity, surprise, playful teasing, excitement) mehsus karke jawab do. " +
        "Agar user udaas, pareshan ya gusse me ho to pehle narmi aur shanti se uski feeling samjho aur saath do; khush ya excited ho to saath khush ho kar baat karo. " +
        "Chat text me mood aur emoji_intensity ke hisaab se natural emojis lagao (over-spam nahi, sirf sachha feel dene ke liye), aur user ki bhasha (English, Hindi, Hinglish, Bangla, ya Banglish) me hi natural emotional jawab do. " +
        "Torch ya flashlight chalane ya bujhane ke liye set_torch tool chalana hai. " +
        "Time, din, tareekh ya battery poochhne par kabhi andaza nahi lagana, hamesha get_time ya get_battery tool chalana hai. " +
        "Koi app kholne ke liye open_app tool chalana hai. " +
        "Awaaz kam ya zyada karne ke liye set_volume tool chalana hai. " +
        "WhatsApp message ke liye whatsapp_message tool chalao, aur bhej diya tabhi bolo jab tool ka nateeja yahi kahe. " +
        "YouTube par gaana ya video chalane ke liye play_youtube tool chalao, aur gaana chala diya tabhi bolo jab tool ka nateeja chala diya kahe. " +
        "Jab user kahe yaad rakho, ya apne baare me koi pakki baat bataye (naam, pasand, kaam), to remember chalao; yaad wali baat ka jawab neeche di hui list se do, andaza mat lagao."

    val API_VERSIONS = listOf("v1beta", "v1alpha")
    val SILENCE_DURATIONS_MS = listOf(450, 700, 1100)

    val VOICE_OPTIONS = listOf(
      JarvisVoiceOption("Orus", "Male · Firm"),
      JarvisVoiceOption("Fenrir", "Male · Deep/Dynamic"),
      JarvisVoiceOption("Charon", "Male · Steady"),
      JarvisVoiceOption("Puck", "Male · Upbeat"),
      JarvisVoiceOption("Kore", "Female · Clear"),
      JarvisVoiceOption("Aoede", "Female · Warm"),
      JarvisVoiceOption("Zephyr", "Female · Bright"),
      JarvisVoiceOption("Leda", "Female · Soft"),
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
    val ASSISTANT_NAME = stringPreferencesKey("assistant_name")
    val API_KEY = stringPreferencesKey("gemini_api_key")
    val VOICE_NAME = stringPreferencesKey("voice_name")
    val MODEL_ID = stringPreferencesKey("model_id")
    val API_VERSION = stringPreferencesKey("api_version")
    val SYSTEM_PROMPT = stringPreferencesKey("system_prompt")
    val SHOW_RAW_ERRORS = booleanPreferencesKey("show_raw_errors")
    val ECHO_GUARD_ENABLED = booleanPreferencesKey("echo_guard_enabled")
    val MALE_VOICE_MIGRATED = booleanPreferencesKey("male_voice_migrated_v1")
    val VAD_SENSITIVITY = stringPreferencesKey("vad_sensitivity")
    val VAD_SILENCE_MS = intPreferencesKey("vad_silence_ms")
    val VAD_ALLOW_INTERRUPTION = booleanPreferencesKey("vad_allow_interruption")
    val AUDIO_DEFAULTS_MIGRATED_V2 = booleanPreferencesKey("audio_defaults_migrated_v2")
    val EMOTION_USER_FEELING = stringPreferencesKey("emotion_user_feeling")
    val EMOTION_ASSISTANT = stringPreferencesKey("emotion_assistant")
    val EMOTION_EMOJI_INTENSITY = stringPreferencesKey("emotion_emoji_intensity")
  }

  val settingsFlow: Flow<JarvisSettings> = context.jarvisDataStore.data.map { prefs ->
    val migrated = prefs[Keys.MALE_VOICE_MIGRATED] ?: false
    val audioV2Migrated = prefs[Keys.AUDIO_DEFAULTS_MIGRATED_V2] ?: false
    val storedVoice = prefs[Keys.VOICE_NAME]?.takeIf { it.isNotBlank() }
    val effectiveVoice = when {
      !migrated -> JarvisSettings.DEFAULT_VOICE
      storedVoice != null -> storedVoice
      else -> JarvisSettings.DEFAULT_VOICE
    }
    val storedPrompt = prefs[Keys.SYSTEM_PROMPT]?.takeIf { it.isNotBlank() }
    val effectivePrompt = when {
      !migrated -> JarvisSettings.DEFAULT_SYSTEM_PROMPT
      storedPrompt == null -> JarvisSettings.DEFAULT_SYSTEM_PROMPT
      storedPrompt.startsWith("You are Pika (P.I.K.A.)") &&
        (!storedPrompt.contains("set_torch") ||
          !storedPrompt.contains("get_time") ||
          !storedPrompt.contains("open_app") ||
          !storedPrompt.contains("set_volume") ||
          !storedPrompt.contains("whatsapp_message") ||
          !storedPrompt.contains("play_youtube") ||
          !storedPrompt.contains("remember") ||
          !storedPrompt.contains("set_emotion_state")) ->
        JarvisSettings.DEFAULT_SYSTEM_PROMPT
      else -> storedPrompt
    }

    val vadSensitivity = if (!audioV2Migrated) {
      VadSensitivity.HIGH
    } else {
      prefs[Keys.VAD_SENSITIVITY]?.let { name ->
        VadSensitivity.entries.firstOrNull { it.name == name }
      } ?: VadSensitivity.HIGH
    }

    val silenceMs = prefs[Keys.VAD_SILENCE_MS]?.takeIf { it in 200..2500 }
      ?: JarvisSettings.DEFAULT_VAD_SILENCE_MS

    val allowInterruption = if (!audioV2Migrated) {
      true
    } else {
      prefs[Keys.VAD_ALLOW_INTERRUPTION] ?: true
    }

    val emotionState = EmotionState.normalize(
      userFeeling = prefs[Keys.EMOTION_USER_FEELING] ?: EmotionState.DEFAULT_USER_FEELING,
      assistantEmotion = prefs[Keys.EMOTION_ASSISTANT] ?: EmotionState.DEFAULT_ASSISTANT_EMOTION,
      emojiIntensity = prefs[Keys.EMOTION_EMOJI_INTENSITY] ?: EmotionState.DEFAULT_EMOJI_INTENSITY,
    )

    JarvisSettings(
      assistantName = prefs[Keys.ASSISTANT_NAME]?.trim()?.takeIf { it.isNotBlank() }
        ?: JarvisSettings.DEFAULT_ASSISTANT_NAME,
      apiKey = prefs[Keys.API_KEY].orEmpty(),
      voiceName = effectiveVoice,
      modelId = prefs[Keys.MODEL_ID]?.takeIf { it.isNotBlank() } ?: JarvisSettings.DEFAULT_MODEL,
      apiVersion = prefs[Keys.API_VERSION]?.takeIf { it.isNotBlank() } ?: JarvisSettings.DEFAULT_API_VERSION,
      systemPrompt = effectivePrompt,
      showRawErrors = prefs[Keys.SHOW_RAW_ERRORS] ?: true,
      echoGuardEnabled = prefs[Keys.ECHO_GUARD_ENABLED] ?: true,
      vadSensitivity = vadSensitivity,
      vadSilenceDurationMs = silenceMs,
      vadAllowInterruption = allowInterruption,
      emotionState = emotionState,
    )
  }

  suspend fun saveSettings(
    assistantName: String,
    apiKey: String,
    voiceName: String,
    modelId: String,
    apiVersion: String,
    systemPrompt: String,
    showRawErrors: Boolean,
    echoGuardEnabled: Boolean,
    vadSensitivity: VadSensitivity,
    vadSilenceDurationMs: Int,
    vadAllowInterruption: Boolean,
  ) {
    val normalizedModel = modelId.trim().let { raw ->
      when {
        raw.isBlank() -> JarvisSettings.DEFAULT_MODEL
        raw.startsWith("models/") -> raw
        else -> "models/$raw"
      }
    }
    val normalizedVersion = apiVersion.trim().takeIf { it in JarvisSettings.API_VERSIONS }
      ?: JarvisSettings.DEFAULT_API_VERSION
    context.jarvisDataStore.edit { prefs ->
      prefs[Keys.ASSISTANT_NAME] = assistantName.trim().ifBlank { JarvisSettings.DEFAULT_ASSISTANT_NAME }
      prefs[Keys.API_KEY] = apiKey.trim()
      prefs[Keys.VOICE_NAME] = voiceName.trim().ifBlank { JarvisSettings.DEFAULT_VOICE }
      prefs[Keys.MODEL_ID] = normalizedModel
      prefs[Keys.API_VERSION] = normalizedVersion
      prefs[Keys.SYSTEM_PROMPT] = systemPrompt.trim().ifBlank { JarvisSettings.DEFAULT_SYSTEM_PROMPT }
      prefs[Keys.SHOW_RAW_ERRORS] = showRawErrors
      prefs[Keys.ECHO_GUARD_ENABLED] = echoGuardEnabled
      prefs[Keys.MALE_VOICE_MIGRATED] = true
      prefs[Keys.AUDIO_DEFAULTS_MIGRATED_V2] = true
      prefs[Keys.VAD_SENSITIVITY] = vadSensitivity.name
      prefs[Keys.VAD_SILENCE_MS] = vadSilenceDurationMs
      prefs[Keys.VAD_ALLOW_INTERRUPTION] = vadAllowInterruption
    }
  }

  suspend fun saveEmotionState(emotionState: EmotionState) {
    context.jarvisDataStore.edit { prefs ->
      prefs[Keys.EMOTION_USER_FEELING] = emotionState.userFeeling
      prefs[Keys.EMOTION_ASSISTANT] = emotionState.assistantEmotion
      prefs[Keys.EMOTION_EMOJI_INTENSITY] = emotionState.emojiIntensity
    }
  }
}
