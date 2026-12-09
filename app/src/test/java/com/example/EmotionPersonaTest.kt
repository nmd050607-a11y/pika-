package com.example

import com.example.data.EmotionPersonaHelper
import com.example.data.EmotionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmotionPersonaTest {

  @Test
  fun `normalize sanitizes emotion fields and defaults invalid intensity`() {
    val state = EmotionState.normalize(
      userFeeling = " Stressed ",
      assistantEmotion = "Calm-Supportive",
      emojiIntensity = "UNKNOWN",
    )
    assertEquals("stressed", state.userFeeling)
    assertEquals("calm_supportive", state.assistantEmotion)
    assertEquals("subtle", state.emojiIntensity)
  }

  @Test
  fun `subtle intensity adds fitting emoji when reply has none`() {
    val state = EmotionState(
      userFeeling = "sad",
      assistantEmotion = "empathetic",
      emojiIntensity = "subtle",
    )
    val formatted = EmotionPersonaHelper.formatMessageWithEmotion(
      rawText = "Main samajh raha hoon, sab theek ho jayega.",
      emotionState = state,
      messageId = "msg-1",
      isStreaming = false,
    )
    assertTrue(formatted.startsWith("Main samajh raha hoon, sab theek ho jayega."))
    assertTrue(formatted.length > "Main samajh raha hoon, sab theek ho jayega.".length)
  }

  @Test
  fun `none intensity strips mood emojis and adds none`() {
    val state = EmotionState(
      userFeeling = "happy",
      assistantEmotion = "cheerful",
      emojiIntensity = "none",
    )
    val formatted = EmotionPersonaHelper.formatMessageWithEmotion(
      rawText = "Great job today! 😊",
      emotionState = state,
      messageId = "msg-2",
      isStreaming = false,
    )
    assertEquals("Great job today!", formatted)
    assertFalse(formatted.contains("😊"))
  }

  @Test
  fun `expressive intensity places up to two natural emojis across multi sentence reply`() {
    val state = EmotionState(
      userFeeling = "excited",
      assistantEmotion = "enthusiastic",
      emojiIntensity = "expressive",
    )
    val formatted = EmotionPersonaHelper.formatMessageWithEmotion(
      rawText = "Kya baat hai! Ye sun kar bahut achha laga.",
      emotionState = state,
      messageId = "msg-3",
      isStreaming = false,
    )
    assertTrue(formatted.contains("!"))
    assertTrue(formatted.length > "Kya baat hai! Ye sun kar bahut achha laga.".length + 2)
  }
}
