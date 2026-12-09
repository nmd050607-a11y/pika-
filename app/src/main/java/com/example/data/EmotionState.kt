package com.example.data

import java.util.Locale
import kotlin.math.abs

data class EmotionState(
  val userFeeling: String = DEFAULT_USER_FEELING,
  val assistantEmotion: String = DEFAULT_ASSISTANT_EMOTION,
  val emojiIntensity: String = DEFAULT_EMOJI_INTENSITY,
  val updatedAtMs: Long = 0L,
) {
  companion object {
    const val DEFAULT_USER_FEELING = "neutral"
    const val DEFAULT_ASSISTANT_EMOTION = "warm_caring"
    const val DEFAULT_EMOJI_INTENSITY = "subtle"

    val USER_FEELINGS = setOf(
      "happy", "sad", "stressed", "angry", "excited", "tired", "curious", "neutral",
    )

    val ASSISTANT_EMOTIONS = setOf(
      "empathetic", "cheerful", "calm_supportive", "playful",
      "serious_helpful", "enthusiastic", "warm_caring",
    )

    val EMOJI_INTENSITIES = setOf("none", "subtle", "expressive")

    fun normalize(
      userFeeling: String,
      assistantEmotion: String,
      emojiIntensity: String,
      updatedAtMs: Long = System.currentTimeMillis(),
    ): EmotionState {
      val cleanFeeling = userFeeling.trim().lowercase(Locale.ROOT)
        .ifBlank { DEFAULT_USER_FEELING }
      val cleanEmotion = assistantEmotion.trim().lowercase(Locale.ROOT)
        .replace(' ', '_')
        .replace('-', '_')
        .ifBlank { DEFAULT_ASSISTANT_EMOTION }
      val cleanIntensity = emojiIntensity.trim().lowercase(Locale.ROOT)
        .takeIf { it in EMOJI_INTENSITIES }
        ?: DEFAULT_EMOJI_INTENSITY
      return EmotionState(
        userFeeling = cleanFeeling,
        assistantEmotion = cleanEmotion,
        emojiIntensity = cleanIntensity,
        updatedAtMs = updatedAtMs,
      )
    }
  }
}

data class AudioToneProfile(
  val speed: Float,
  val pitch: Float,
)

object EmotionPersonaHelper {

  fun audioToneFor(assistantEmotion: String): AudioToneProfile {
    return when (assistantEmotion.lowercase(Locale.ROOT)) {
      "empathetic", "calm_supportive", "warm_caring" -> AudioToneProfile(speed = 0.96f, pitch = 0.98f)
      "cheerful", "enthusiastic", "playful" -> AudioToneProfile(speed = 1.04f, pitch = 1.03f)
      "serious_helpful" -> AudioToneProfile(speed = 0.99f, pitch = 0.99f)
      else -> AudioToneProfile(speed = 1.0f, pitch = 1.0f)
    }
  }

  fun badgeText(emotionState: EmotionState): String {
    val label = when (emotionState.assistantEmotion.lowercase(Locale.ROOT)) {
      "empathetic" -> "Empathetic"
      "cheerful" -> "Cheerful"
      "calm_supportive" -> "Calm & Caring"
      "playful" -> "Playful"
      "serious_helpful" -> "Focused"
      "enthusiastic" -> "Excited"
      "warm_caring" -> "Warm"
      else -> emotionState.assistantEmotion.replace('_', ' ')
        .replaceFirstChar { it.titlecase(Locale.ROOT) }
    }
    val icon = if (emotionState.emojiIntensity == "none") "" else " ${primaryEmoji(emotionState)}"
    return "$label$icon"
  }

  fun primaryEmoji(emotionState: EmotionState): String {
    val emotion = emotionState.assistantEmotion.lowercase(Locale.ROOT)
    val feeling = emotionState.userFeeling.lowercase(Locale.ROOT)
    return when {
      emotion == "empathetic" || feeling == "sad" -> "💙"
      emotion == "calm_supportive" || feeling == "stressed" || feeling == "angry" -> "🫂"
      emotion == "cheerful" || feeling == "happy" -> "😊"
      emotion == "enthusiastic" || feeling == "excited" -> "✨"
      emotion == "playful" -> "😄"
      feeling == "curious" -> "🤔"
      feeling == "tired" -> "☕"
      emotion == "warm_caring" -> "🤍"
      else -> "✨"
    }
  }

  /**
   * Formats assistant chat bubble text with natural, non-spammy emojis
   * according to [EmotionState.emojiIntensity] (`none`, `subtle`, `expressive`).
   */
  fun formatMessageWithEmotion(
    rawText: String,
    emotionState: EmotionState,
    messageId: String,
    isStreaming: Boolean,
  ): String {
    val trimmed = rawText.trim()
    if (trimmed.isEmpty() || isStreaming) return rawText

    val intensity = emotionState.emojiIntensity.lowercase(Locale.ROOT)
    if (intensity == "none") {
      return stripCommonMoodEmojis(trimmed)
    }

    val existingEmojiCount = countEmojis(trimmed)
    val targetTotal = if (intensity == "expressive") 2 else 1
    if (existingEmojiCount >= targetTotal) {
      return rawText
    }

    val wordCount = trimmed.split(Regex("\\s+")).count { it.isNotBlank() }
    if (wordCount <= 1) {
      return rawText
    }

    val seed = abs(messageId.hashCode())
    val (leadEmoji, trailEmoji) = pickFittingEmojis(trimmed, emotionState, seed)

    val sentences = splitSentencesPreservingEnds(trimmed)
    if (intensity == "expressive" && sentences.size >= 2 && existingEmojiCount == 0) {
      val midIndex = (sentences.size / 2) - 1
      val rebuilt = buildString {
        sentences.forEachIndexed { idx, s ->
          append(s)
          if (idx == midIndex && !containsEmoji(s)) {
            append(' ')
            append(leadEmoji)
          }
          if (idx < sentences.lastIndex) {
            append(' ')
          }
        }
        if (!containsEmoji(sentences.last())) {
          append(' ')
          append(trailEmoji)
        }
      }
      return rebuilt.trim()
    }

    // Subtle (or short expressive reply): append 1 fitting emoji at the end if none at tail
    val suffixEmoji = if (existingEmojiCount == 0) trailEmoji else leadEmoji
    return "$trimmed $suffixEmoji"
  }

  private fun pickFittingEmojis(
    text: String,
    emotionState: EmotionState,
    seed: Int,
  ): Pair<String, String> {
    val lower = text.lowercase(Locale.ROOT)
    val isQuestion = text.contains("?")
    val caringCues = lower.contains("sorry") || lower.contains("udaas") ||
      lower.contains("pareshan") || lower.contains("mon kharap") ||
      lower.contains("chinta") || lower.contains("take care") ||
      lower.contains("saath") || lower.contains("samajh") ||
      lower.contains("kosto") || lower.contains("bhalo")
    val happyCues = lower.contains("awesome") || lower.contains("great") ||
      lower.contains("badiya") || lower.contains("shabash") ||
      lower.contains("darun") || lower.contains("bhalo") ||
      lower.contains("congrats") || lower.contains("khush") ||
      lower.contains("happy")
    val playfulCues = lower.contains("haha") || lower.contains("hehe") ||
      lower.contains("maza") || lower.contains("mojar") ||
      lower.contains("arre") || lower.contains("wah")

    val pool: List<String> = when {
      emotionState.assistantEmotion == "empathetic" ||
        emotionState.userFeeling == "sad" ||
        caringCues -> listOf("💙", "🫂", "🤍")
      emotionState.assistantEmotion == "calm_supportive" ||
        emotionState.userFeeling == "stressed" ||
        emotionState.userFeeling == "angry" ||
        emotionState.userFeeling == "tired" -> listOf("🌿", "🫂", "💙")
      emotionState.assistantEmotion == "playful" || playfulCues -> listOf("😄", "😉", "✨")
      emotionState.userFeeling == "curious" || isQuestion -> listOf("🤔", "👀", "✨")
      emotionState.assistantEmotion == "cheerful" ||
        emotionState.assistantEmotion == "enthusiastic" ||
        emotionState.userFeeling == "happy" ||
        emotionState.userFeeling == "excited" ||
        happyCues -> listOf("😊", "✨", "🎉")
      emotionState.assistantEmotion == "serious_helpful" -> listOf("👍", "✨", "💡")
      else -> listOf("✨", "😊", "💙")
    }

    val first = pool[seed % pool.size]
    val second = pool[(seed + 1) % pool.size]
    return first to second
  }

  private fun splitSentencesPreservingEnds(text: String): List<String> {
    val parts = text.split(Regex("(?<=[.!?।])\\s+"))
      .map { it.trim() }
      .filter { it.isNotEmpty() }
    return if (parts.isEmpty()) listOf(text) else parts
  }

  private fun containsEmoji(text: String): Boolean = countEmojis(text) > 0

  private fun countEmojis(text: String): Int {
    var count = 0
    var i = 0
    while (i < text.length) {
      val cp = text.codePointAt(i)
      val charCount = Character.charCount(cp)
      if (isEmojiCodePoint(cp)) {
        count++
      }
      i += charCount
    }
    return count
  }

  private fun stripCommonMoodEmojis(text: String): String {
    val sb = StringBuilder(text.length)
    var i = 0
    while (i < text.length) {
      val cp = text.codePointAt(i)
      val charCount = Character.charCount(cp)
      if (!isEmojiCodePoint(cp) && cp != 0xFE0F) {
        sb.appendCodePoint(cp)
      }
      i += charCount
    }
    return sb.toString().replace(Regex(" {2,}"), " ").trim()
  }

  private fun isEmojiCodePoint(cp: Int): Boolean {
    return cp in 0x1F300..0x1FAFF ||
      cp in 0x2600..0x27BF
  }
}
