package com.example.live

import android.net.Uri
import android.util.Base64
import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private const val TAG = "GeminiLiveClient"

sealed interface LiveEvent {
  data object SetupComplete : LiveEvent
  data class AudioChunk(val pcmBytes: ByteArray) : LiveEvent
  data class UserTranscript(val text: String, val isFinished: Boolean) : LiveEvent
  data class ModelTranscript(val text: String, val isFinished: Boolean) : LiveEvent
  data object Interrupted : LiveEvent
  data object TurnComplete : LiveEvent
  data class Closed(val reason: String) : LiveEvent
  data class Error(val message: String) : LiveEvent
}

class GeminiLiveClient(
  private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(0, TimeUnit.MILLISECONDS)
    .pingInterval(20, TimeUnit.SECONDS)
    .build(),
) {

  private var webSocket: WebSocket? = null

  @Volatile
  private var setupAcknowledged = false

  fun connect(
    apiKey: String,
    modelId: String,
    voiceName: String,
    systemPrompt: String,
    onEvent: (LiveEvent) -> Unit,
  ) {
    disconnect()
    setupAcknowledged = false

    val cleanKey = apiKey.trim()
    if (cleanKey.isEmpty()) {
      onEvent(LiveEvent.Error("Gemini API key is empty. Add it in Settings."))
      return
    }

    val normalizedModel = modelId.trim().let {
      if (it.startsWith("models/")) it else "models/$it"
    }

    val wsUrl =
      "wss://generativelanguage.googleapis.com/ws/" +
        "google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent" +
        "?key=${Uri.encode(cleanKey)}"

    val request = Request.Builder().url(wsUrl).build()

    webSocket = okHttpClient.newWebSocket(
      request,
      object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
          val setupPayload = buildSetupPayload(
            model = normalizedModel,
            voiceName = voiceName,
            systemPrompt = systemPrompt,
          )
          val sent = webSocket.send(setupPayload)
          if (!sent) {
            onEvent(LiveEvent.Error("Failed to send Gemini Live setup payload."))
          }
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
          handleServerJson(text, onEvent)
        }

        override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
          handleServerJson(bytes.utf8(), onEvent)
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
          webSocket.close(1000, null)
          val msg = reason.takeIf { it.isNotBlank() } ?: "Session closed ($code)"
          if (code != 1000 && !setupAcknowledged) {
            onEvent(LiveEvent.Error(msg))
          } else {
            onEvent(LiveEvent.Closed(msg))
          }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
          val httpDetail = response?.let { " (HTTP ${it.code})" }.orEmpty()
          val msg = (t.localizedMessage ?: "WebSocket connection failed") + httpDetail
          Log.e(TAG, "WebSocket failure: $msg", t)
          onEvent(LiveEvent.Error(msg))
        }
      },
    )
  }

  fun sendAudioChunk(pcm16kBytes: ByteArray) {
    if (!setupAcknowledged || pcm16kBytes.isEmpty()) return
    val base64 = Base64.encodeToString(pcm16kBytes, Base64.NO_WRAP)
    val chunk = JSONObject().apply {
      put("mimeType", "audio/pcm;rate=16000")
      put("data", base64)
    }
    val payload = JSONObject().apply {
      put(
        "realtimeInput",
        JSONObject().apply {
          put("mediaChunks", JSONArray().put(chunk))
        },
      )
    }
    webSocket?.send(payload.toString())
  }

  fun sendTextMessage(text: String) {
    val trimmed = text.trim()
    if (!setupAcknowledged || trimmed.isEmpty()) return
    val turn = JSONObject().apply {
      put("role", "user")
      put(
        "parts",
        JSONArray().put(
          JSONObject().apply {
            put("text", trimmed)
          },
        ),
      )
    }
    val payload = JSONObject().apply {
      put(
        "clientContent",
        JSONObject().apply {
          put("turns", JSONArray().put(turn))
          put("turnComplete", true)
        },
      )
    }
    webSocket?.send(payload.toString())
  }

  fun disconnect() {
    setupAcknowledged = false
    try {
      webSocket?.close(1000, "Stopped by user")
    } catch (_: Exception) {
    }
    webSocket = null
  }

  private fun buildSetupPayload(
    model: String,
    voiceName: String,
    systemPrompt: String,
  ): String {
    val prebuiltVoice = JSONObject().apply {
      put("voiceName", voiceName)
    }
    val speechConfig = JSONObject().apply {
      put(
        "voiceConfig",
        JSONObject().apply {
          put("prebuiltVoiceConfig", prebuiltVoice)
        },
      )
    }
    val generationConfig = JSONObject().apply {
      put("responseModalities", JSONArray().put("AUDIO"))
      put("speechConfig", speechConfig)
    }
    val setup = JSONObject().apply {
      put("model", model)
      put("generationConfig", generationConfig)
      put("inputAudioTranscription", JSONObject())
      put("outputAudioTranscription", JSONObject())
      if (systemPrompt.isNotBlank()) {
        put(
          "systemInstruction",
          JSONObject().apply {
            put(
              "parts",
              JSONArray().put(
                JSONObject().apply {
                  put("text", systemPrompt)
                },
              ),
            )
          },
        )
      }
    }
    return JSONObject().apply {
      put("setup", setup)
    }.toString()
  }

  private fun handleServerJson(rawJson: String, onEvent: (LiveEvent) -> Unit) {
    try {
      val root = JSONObject(rawJson)

      root.optJSONObject("error")?.let { errorObj ->
        val message = errorObj.optString("message").ifBlank { "Gemini Live API error" }
        onEvent(LiveEvent.Error(message))
        return
      }

      if (root.has("setupComplete")) {
        setupAcknowledged = true
        onEvent(LiveEvent.SetupComplete)
      }

      val serverContent = root.optJSONObject("serverContent")

      if (serverContent != null) {
        if (serverContent.optBoolean("interrupted", false)) {
          onEvent(LiveEvent.Interrupted)
        }

        val inputTx = serverContent.optJSONObject("inputTranscription")
          ?: root.optJSONObject("inputTranscription")
        if (inputTx != null) {
          val text = inputTx.optString("text")
          val finished = inputTx.optBoolean("finished", false)
          if (text.isNotEmpty() || finished) {
            onEvent(LiveEvent.UserTranscript(text, finished))
          }
        }

        val outputTx = serverContent.optJSONObject("outputTranscription")
          ?: root.optJSONObject("outputTranscription")
        if (outputTx != null) {
          val text = outputTx.optString("text")
          val finished = outputTx.optBoolean("finished", false)
          if (text.isNotEmpty() || finished) {
            onEvent(LiveEvent.ModelTranscript(text, finished))
          }
        }

        val modelTurn = serverContent.optJSONObject("modelTurn")
        val parts = modelTurn?.optJSONArray("parts")
        if (parts != null) {
          for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            val inlineData = part.optJSONObject("inlineData")
            if (inlineData != null) {
              val mimeType = inlineData.optString("mimeType")
              val data = inlineData.optString("data")
              if (mimeType.startsWith("audio/pcm") && data.isNotEmpty()) {
                val decoded = Base64.decode(data, Base64.DEFAULT)
                onEvent(LiveEvent.AudioChunk(decoded))
              }
            } else if (part.has("text") && !part.optBoolean("thought", false)) {
              // Fallback only if outputTranscription wasn't emitted
              val fallbackText = part.optString("text")
              if (fallbackText.isNotEmpty() && outputTx == null) {
                onEvent(LiveEvent.ModelTranscript(fallbackText, isFinished = false))
              }
            }
          }
        }

        if (serverContent.optBoolean("turnComplete", false)) {
          onEvent(LiveEvent.TurnComplete)
        }
      } else {
        root.optJSONObject("inputTranscription")?.let { tx ->
          val text = tx.optString("text")
          val finished = tx.optBoolean("finished", false)
          if (text.isNotEmpty() || finished) {
            onEvent(LiveEvent.UserTranscript(text, finished))
          }
        }
        root.optJSONObject("outputTranscription")?.let { tx ->
          val text = tx.optString("text")
          val finished = tx.optBoolean("finished", false)
          if (text.isNotEmpty() || finished) {
            onEvent(LiveEvent.ModelTranscript(text, finished))
          }
        }
      }
    } catch (e: Exception) {
      Log.e(TAG, "Failed to parse Live API message", e)
    }
  }
}
