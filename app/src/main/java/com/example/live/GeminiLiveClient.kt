package com.example.live

import android.net.Uri
import android.util.Base64
import android.util.Log
import com.example.data.VadSensitivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
private const val HANDSHAKE_TIMEOUT_MS = 15_000L

sealed interface LiveEvent {
  data class DebugLog(val line: String) : LiveEvent
  data object SetupComplete : LiveEvent
  data class AudioChunk(val pcmBytes: ByteArray) : LiveEvent
  data class UserTranscript(val text: String, val isFinished: Boolean) : LiveEvent
  data class ModelTranscript(val text: String, val isFinished: Boolean) : LiveEvent
  data class ToolCalls(val calls: List<LiveToolCall>) : LiveEvent
  data object Interrupted : LiveEvent
  data object TurnComplete : LiveEvent
  data class Closed(val reason: String) : LiveEvent
  data class Error(val message: String, val rawDetail: String) : LiveEvent
}

data class LiveToolCall(
  val id: String,
  val name: String,
  val args: JSONObject,
)

data class ModelProbeResult(
  val success: Boolean,
  val liveModels: List<String>,
  val allGeminiModels: List<String>,
  val rawSummary: String,
)

class GeminiLiveClient(
  private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(0, TimeUnit.MILLISECONDS)
    .pingInterval(20, TimeUnit.SECONDS)
    .build(),
) {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var webSocket: WebSocket? = null
  private var handshakeTimeoutJob: Job? = null

  @Volatile
  private var setupAcknowledged = false

  @Volatile
  private var userDisconnected = false

  @Volatile
  private var activeSessionId = 0L

  fun connect(
    apiKey: String,
    modelId: String,
    apiVersion: String,
    voiceName: String,
    systemPrompt: String,
    vadSensitivity: VadSensitivity,
    vadSilenceDurationMs: Int,
    vadAllowInterruption: Boolean,
    onEvent: (LiveEvent) -> Unit,
  ) {
    disconnect()
    setupAcknowledged = false
    userDisconnected = false
    onEventDebugSafe = { msg -> onEvent(LiveEvent.DebugLog(msg)) }
    val sessionId = ++activeSessionId

    val cleanKey = apiKey.trim()
    if (cleanKey.isEmpty()) {
      onEvent(
        LiveEvent.Error(
          message = "Gemini API key is empty. Add it in Settings.",
          rawDetail = "ValidationError: API key is blank.",
        ),
      )
      return
    }

    val cleanVersion = apiVersion.trim().ifBlank { "v1beta" }
    val normalizedModel = modelId.trim().let {
      if (it.startsWith("models/")) it else "models/$it"
    }

    val wsUrl =
      "wss://generativelanguage.googleapis.com/ws/" +
        "google.ai.generativelanguage.$cleanVersion.GenerativeService.BidiGenerateContent" +
        "?key=${Uri.encode(cleanKey)}"

    val redactedUrl =
      "wss://generativelanguage.googleapis.com/ws/" +
        "google.ai.generativelanguage.$cleanVersion.GenerativeService.BidiGenerateContent" +
        "?key=${redactKey(cleanKey)}"

    onEvent(LiveEvent.DebugLog("Connecting ($cleanVersion) model=$normalizedModel voice=$voiceName"))
    onEvent(LiveEvent.DebugLog("URL: $redactedUrl"))

    handshakeTimeoutJob = scope.launch {
      delay(HANDSHAKE_TIMEOUT_MS)
      if (!setupAcknowledged && !userDisconnected && sessionId == activeSessionId) {
        val raw = "HandshakeTimeoutException: Timed out after ${HANDSHAKE_TIMEOUT_MS}ms waiting for " +
          "setupComplete from $cleanVersion ($normalizedModel)."
        onEvent(LiveEvent.DebugLog("TIMEOUT: $raw"))
        disconnectInternal()
        onEvent(
          LiveEvent.Error(
            message = "Connection timed out after 15s waiting for Gemini Live setupComplete.",
            rawDetail = raw,
          ),
        )
      }
    }

    val request = Request.Builder().url(wsUrl).build()

    webSocket = okHttpClient.newWebSocket(
      request,
      object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
          if (sessionId != activeSessionId) return
          onEvent(LiveEvent.DebugLog("onOpen: HTTP ${response.code} ${response.message}"))
          val setupPayload = buildSetupPayload(
            model = normalizedModel,
            voiceName = voiceName,
            systemPrompt = systemPrompt,
            vadSensitivity = vadSensitivity,
            vadSilenceDurationMs = vadSilenceDurationMs,
            vadAllowInterruption = vadAllowInterruption,
          )
          onEvent(LiveEvent.DebugLog("Sending setup JSON: $setupPayload"))
          val sent = webSocket.send(setupPayload)
          if (!sent) {
            cancelHandshakeTimeout()
            val raw = "WebSocketSendError: webSocket.send(setupPayload) returned false."
            onEvent(LiveEvent.DebugLog(raw))
            onEvent(
              LiveEvent.Error(
                message = "Failed to send Gemini Live setup payload.",
                rawDetail = raw,
              ),
            )
          }
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
          if (sessionId != activeSessionId) return
          handleServerJson(text, onEvent)
        }

        override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
          if (sessionId != activeSessionId) return
          handleServerJson(bytes.utf8(), onEvent)
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
          if (sessionId != activeSessionId) return
          cancelHandshakeTimeout()
          val raw = "onClosing: code=$code, reason='${reason.ifBlank { "<empty>" }}', " +
            "setupAcknowledged=$setupAcknowledged"
          onEvent(LiveEvent.DebugLog(raw))
          webSocket.close(1000, null)

          if (userDisconnected) {
            onEvent(LiveEvent.Closed("Stopped by user"))
          } else if (!setupAcknowledged || code != 1000) {
            val friendly = reason.takeIf { it.isNotBlank() }
              ?: "WebSocket closed by server (code=$code)"
            onEvent(LiveEvent.Error(message = friendly, rawDetail = raw))
          } else {
            onEvent(LiveEvent.Closed(reason.ifBlank { "Session closed ($code)" }))
          }
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
          if (sessionId != activeSessionId) return
          cancelHandshakeTimeout()
          val raw = "onClosed: code=$code, reason='${reason.ifBlank { "<empty>" }}', " +
            "setupAcknowledged=$setupAcknowledged"
          onEvent(LiveEvent.DebugLog(raw))
          if (!userDisconnected && !setupAcknowledged) {
            val friendly = reason.takeIf { it.isNotBlank() }
              ?: "WebSocket closed before setup completed (code=$code)"
            onEvent(LiveEvent.Error(message = friendly, rawDetail = raw))
          }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
          if (sessionId != activeSessionId) return
          cancelHandshakeTimeout()
          val bodyText = try {
            response?.body?.string()?.take(1200)
          } catch (e: Exception) {
            "<unreadable body: ${e.message}>"
          }
          val httpDetail = response?.let { "HTTP ${it.code} ${it.message}" } ?: "No HTTP response"
          val raw = buildString {
            append("onFailure: ${t.javaClass.name}: ${t.message ?: t.toString()}")
            append(" | $httpDetail")
            if (!bodyText.isNullOrBlank()) {
              append("\nResponse Body: $bodyText")
            }
          }
          Log.e(TAG, raw, t)
          onEvent(LiveEvent.DebugLog(raw))
          if (!userDisconnected) {
            val friendly = buildString {
              append(t.localizedMessage ?: t.javaClass.simpleName)
              response?.let { append(" (HTTP ${it.code})") }
            }
            onEvent(LiveEvent.Error(message = friendly, rawDetail = raw))
          }
        }
      },
    )
  }

  suspend fun probeAvailableLiveModels(
    apiKey: String,
    apiVersion: String,
  ): ModelProbeResult = withContext(Dispatchers.IO) {
    val cleanKey = apiKey.trim()
    if (cleanKey.isEmpty()) {
      return@withContext ModelProbeResult(
        success = false,
        liveModels = emptyList(),
        allGeminiModels = emptyList(),
        rawSummary = "Error: API key is empty.",
      )
    }

    val cleanVersion = apiVersion.trim().ifBlank { "v1beta" }
    val url = "https://generativelanguage.googleapis.com/$cleanVersion/models?pageSize=100&key=${Uri.encode(cleanKey)}"
    val request = Request.Builder().url(url).get().build()

    try {
      okHttpClient.newCall(request).execute().use { response ->
        val body = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
          return@withContext ModelProbeResult(
            success = false,
            liveModels = emptyList(),
            allGeminiModels = emptyList(),
            rawSummary = "HTTP ${response.code} ${response.message}\n$body",
          )
        }

        val json = JSONObject(body)
        val modelsArray = json.optJSONArray("models") ?: JSONArray()
        val liveModels = mutableListOf<String>()
        val allGemini = mutableListOf<String>()

        for (i in 0 until modelsArray.length()) {
          val obj = modelsArray.optJSONObject(i) ?: continue
          val name = obj.optString("name")
          val methods = obj.optJSONArray("supportedGenerationMethods")
          var supportsBidi = false
          if (methods != null) {
            for (m in 0 until methods.length()) {
              if (methods.optString(m).equals("bidiGenerateContent", ignoreCase = true)) {
                supportsBidi = true
                break
              }
            }
          }
          if (supportsBidi) {
            liveModels.add(name)
          }
          if (name.contains("gemini", ignoreCase = true) &&
            (name.contains("live", ignoreCase = true) || name.contains("audio", ignoreCase = true))
          ) {
            allGemini.add(name)
          }
        }

        val summary = buildString {
          appendLine("HTTP ${response.code} OK ($cleanVersion)")
          appendLine("Total models returned: ${modelsArray.length()}")
          appendLine("bidiGenerateContent models (${liveModels.size}):")
          if (liveModels.isEmpty()) {
            appendLine("  (none reported under supportedGenerationMethods)")
          } else {
            liveModels.forEach { appendLine("  • $it") }
          }
        }.trim()

        ModelProbeResult(
          success = true,
          liveModels = liveModels,
          allGeminiModels = allGemini,
          rawSummary = summary,
        )
      }
    } catch (e: Exception) {
      ModelProbeResult(
        success = false,
        liveModels = emptyList(),
        allGeminiModels = emptyList(),
        rawSummary = "${e.javaClass.name}: ${e.message ?: e.toString()}",
      )
    }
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

  fun sendToolResponse(id: String, name: String, result: String) {
    if (!setupAcknowledged) return
    val functionResponse = JSONObject().apply {
      put("id", id)
      put("name", name)
      put(
        "response",
        JSONObject().apply {
          put("result", result)
        },
      )
    }
    val payload = JSONObject().apply {
      put(
        "toolResponse",
        JSONObject().apply {
          put("functionResponses", JSONArray().put(functionResponse))
        },
      )
    }
    onEventDebugSafe?.invoke("Sending toolResponse: $payload")
    webSocket?.send(payload.toString())
  }

  private var onEventDebugSafe: ((String) -> Unit)? = null

  fun disconnect() {
    userDisconnected = true
    activeSessionId++
    disconnectInternal()
  }

  private fun disconnectInternal() {
    cancelHandshakeTimeout()
    setupAcknowledged = false
    try {
      webSocket?.close(1000, "Stopped by user")
    } catch (_: Exception) {
    }
    webSocket = null
  }

  private fun cancelHandshakeTimeout() {
    handshakeTimeoutJob?.cancel()
    handshakeTimeoutJob = null
  }

  private fun redactKey(key: String): String {
    if (key.length <= 10) return "****"
    return "${key.take(6)}...${key.takeLast(4)}"
  }

  private fun buildSetupPayload(
    model: String,
    voiceName: String,
    systemPrompt: String,
    vadSensitivity: VadSensitivity,
    vadSilenceDurationMs: Int,
    vadAllowInterruption: Boolean,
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
    val automaticActivityDetection = JSONObject().apply {
      put("disabled", false)
      put("startOfSpeechSensitivity", vadSensitivity.apiValue)
      put("endOfSpeechSensitivity", "END_SENSITIVITY_HIGH")
      put("prefixPaddingMs", 120)
      put("silenceDurationMs", vadSilenceDurationMs)
    }
    val realtimeInputConfig = JSONObject().apply {
      put("automaticActivityDetection", automaticActivityDetection)
      put(
        "activityHandling",
        if (vadAllowInterruption) "START_OF_ACTIVITY_INTERRUPTS" else "NO_INTERRUPTION",
      )
    }
    val setup = JSONObject().apply {
      put("model", model)
      put("generationConfig", generationConfig)
      put("realtimeInputConfig", realtimeInputConfig)
      put("tools", buildTools())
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

  private fun buildTools(): JSONArray {
    val setTorchParams = JSONObject().apply {
      put("type", "OBJECT")
      put(
        "properties",
        JSONObject().apply {
          put(
            "on",
            JSONObject().apply {
              put("type", "BOOLEAN")
              put("description", "true = jalao (turn torch on), false = bujhao (turn torch off)")
            },
          )
        },
      )
      put("required", JSONArray().put("on"))
    }
    val setTorchDeclaration = JSONObject().apply {
      put("name", "set_torch")
      put(
        "description",
        "Jab user torch, light ya flashlight jalane ya bujhane ko bole tab ye chalana hai.",
      )
      put("parameters", setTorchParams)
    }
    val getTimeDeclaration = JSONObject().apply {
      put("name", "get_time")
      put(
        "description",
        "Jab user abhi ka time, waqt, samay, din ya tareekh (time, day, date) poochhe tab ye chalana hai. Isme koi parameter nahi hai.",
      )
      put(
        "parameters",
        JSONObject().apply {
          put("type", "OBJECT")
          put("properties", JSONObject())
        },
      )
    }
    val getBatteryDeclaration = JSONObject().apply {
      put("name", "get_battery")
      put(
        "description",
        "Jab user phone ki battery percentage ya charging status (battery kitni hai ya charge pe hai ya nahi) poochhe tab ye chalana hai. Isme koi parameter nahi hai.",
      )
      put(
        "parameters",
        JSONObject().apply {
          put("type", "OBJECT")
          put("properties", JSONObject())
        },
      )
    }
    val openAppParams = JSONObject().apply {
      put("type", "OBJECT")
      put(
        "properties",
        JSONObject().apply {
          put(
            "name",
            JSONObject().apply {
              put("type", "STRING")
              put("description", "App ka naam jaise user ne bola (for example: WhatsApp, Camera, Chrome)")
            },
          )
        },
      )
      put("required", JSONArray().put("name"))
    }
    val openAppDeclaration = JSONObject().apply {
      put("name", "open_app")
      put(
        "description",
        "Jab user phone me koi app kholne ko bole (jaise WhatsApp, Camera, Chrome, YouTube, Settings) tab ye chalana hai.",
      )
      put("parameters", openAppParams)
    }
    val setVolumeParams = JSONObject().apply {
      put("type", "OBJECT")
      put(
        "properties",
        JSONObject().apply {
          put(
            "percent",
            JSONObject().apply {
              put("type", "INTEGER")
              put("description", "Media volume percentage 0 se 100 ke beech (0 = mute, 100 = full)")
            },
          )
        },
      )
      put("required", JSONArray().put("percent"))
    }
    val setVolumeDeclaration = JSONObject().apply {
      put("name", "set_volume")
      put(
        "description",
        "Jab user phone ki awaaz (media volume) kam, zyada, mute ya kisi percent par set karne ko bole tab ye chalana hai.",
      )
      put("parameters", setVolumeParams)
    }
    val whatsappParams = JSONObject().apply {
      put("type", "OBJECT")
      put(
        "properties",
        JSONObject().apply {
          put(
            "name",
            JSONObject().apply {
              put("type", "STRING")
              put("description", "Contact ka naam jisko WhatsApp message bhejna hai jaise user ne bola")
            },
          )
          put(
            "message",
            JSONObject().apply {
              put("type", "STRING")
              put("description", "WhatsApp par bhejne wala poora message text")
            },
          )
        },
      )
      put("required", JSONArray().put("name").put("message"))
    }
    val whatsappDeclaration = JSONObject().apply {
      put("name", "whatsapp_message")
      put(
        "description",
        "Jab user kisi contact ko WhatsApp par message bhejne ko bole tab ye chalana hai. Jarvis contact dhoondh kar WhatsApp me message khud bhejta hai.",
      )
      put("parameters", whatsappParams)
    }
    val playYoutubeParams = JSONObject().apply {
      put("type", "OBJECT")
      put(
        "properties",
        JSONObject().apply {
          put(
            "query",
            JSONObject().apply {
              put("type", "STRING")
              put("description", "YouTube par search aur play karne wale gaane ya video ka naam")
            },
          )
        },
      )
      put("required", JSONArray().put("query"))
    }
    val playYoutubeDeclaration = JSONObject().apply {
      put("name", "play_youtube")
      put(
        "description",
        "Jab user YouTube par koi gaana, music ya video chalane ko bole tab ye chalana hai.",
      )
      put("parameters", playYoutubeParams)
    }
    val rememberParams = JSONObject().apply {
      put("type", "OBJECT")
      put(
        "properties",
        JSONObject().apply {
          put(
            "fact",
            JSONObject().apply {
              put("type", "STRING")
              put("description", "Yaad rakhne wali ek poori line jaise 'User ka naam Hunter hai'")
            },
          )
        },
      )
      put("required", JSONArray().put("fact"))
    }
    val rememberDeclaration = JSONObject().apply {
      put("name", "remember")
      put(
        "description",
        "Jab user kahe kuch yaad rakho ya apne baare me koi pakki baat bataye (naam, pasand, kaam) tab ye chalana hai.",
      )
      put("parameters", rememberParams)
    }
    val forgetParams = JSONObject().apply {
      put("type", "OBJECT")
      put(
        "properties",
        JSONObject().apply {
          put(
            "about",
            JSONObject().apply {
              put("type", "STRING")
              put("description", "Jis baat ya topic ko bhoolna/hatana hai")
            },
          )
        },
      )
      put("required", JSONArray().put("about"))
    }
    val forgetDeclaration = JSONObject().apply {
      put("name", "forget")
      put(
        "description",
        "Jab user kisi yaad ki hui baat ko bhoolne ya hatane ko bole tab ye chalana hai.",
      )
      put("parameters", forgetParams)
    }
    val listMemoriesDeclaration = JSONObject().apply {
      put("name", "list_memories")
      put(
        "description",
        "Jab user poochhe ki tumhe uske baare me kya-kya yaad hai tab ye chalana hai. Isme koi parameter nahi hai.",
      )
      put(
        "parameters",
        JSONObject().apply {
          put("type", "OBJECT")
          put("properties", JSONObject())
        },
      )
    }
    val setEmotionParams = JSONObject().apply {
      put("type", "OBJECT")
      put(
        "properties",
        JSONObject().apply {
          put(
            "user_feeling",
            JSONObject().apply {
              put("type", "STRING")
              put(
                "description",
                "User ki abhi ki feeling: 'happy', 'sad', 'stressed', 'angry', 'excited', 'tired', 'curious', ya 'neutral'",
              )
            },
          )
          put(
            "assistant_emotion",
            JSONObject().apply {
              put("type", "STRING")
              put(
                "description",
                "Jarvis ka abhi ka respond karne wala emotion: 'empathetic', 'cheerful', 'calm_supportive', 'playful', 'serious_helpful', 'enthusiastic', ya 'warm_caring'",
              )
            },
          )
          put(
            "emoji_intensity",
            JSONObject().apply {
              put("type", "STRING")
              put(
                "description",
                "Chat me emojis ki matra: 'none', 'subtle' (default), ya 'expressive'",
              )
            },
          )
        },
      )
      put("required", JSONArray().put("user_feeling").put("assistant_emotion"))
    }
    val setEmotionDeclaration = JSONObject().apply {
      put("name", "set_emotion_state")
      put(
        "description",
        "Jab user ki awaaz ya baat se uska mood/feeling samajh aaye ya conversation ka tone badle, tab ye tool chala kar user ki feeling aur apna matching response emotion set karo.",
      )
      put("parameters", setEmotionParams)
    }
    val declarations = JSONArray()
      .put(setTorchDeclaration)
      .put(getTimeDeclaration)
      .put(getBatteryDeclaration)
      .put(openAppDeclaration)
      .put(setVolumeDeclaration)
      .put(whatsappDeclaration)
      .put(playYoutubeDeclaration)
      .put(rememberDeclaration)
      .put(forgetDeclaration)
      .put(listMemoriesDeclaration)
      .put(setEmotionDeclaration)
    return JSONArray().put(
      JSONObject().apply {
        put("functionDeclarations", declarations)
      },
    )
  }

  private fun handleServerJson(rawJson: String, onEvent: (LiveEvent) -> Unit) {
    try {
      val root = JSONObject(rawJson)

      if (!rawJson.contains("\"inlineData\"")) {
        onEvent(LiveEvent.DebugLog("Server msg: ${rawJson.take(500)}"))
      }

      root.optJSONObject("error")?.let { errorObj ->
        val code = errorObj.optInt("code", -1)
        val status = errorObj.optString("status")
        val message = errorObj.optString("message").ifBlank { "Gemini Live API error" }
        val rawDetail = "ServerError(code=$code, status=$status): $rawJson"
        cancelHandshakeTimeout()
        onEvent(LiveEvent.DebugLog(rawDetail))
        onEvent(LiveEvent.Error(message = message, rawDetail = rawDetail))
        return
      }

      if (root.has("setupComplete")) {
        setupAcknowledged = true
        cancelHandshakeTimeout()
        onEvent(LiveEvent.DebugLog("setupComplete received! Audio streaming active."))
        onEvent(LiveEvent.SetupComplete)
      }

      root.optJSONObject("toolCall")?.let { toolCallObj ->
        val functionCalls = toolCallObj.optJSONArray("functionCalls")
        if (functionCalls != null && functionCalls.length() > 0) {
          val parsedCalls = buildList {
            for (i in 0 until functionCalls.length()) {
              val fn = functionCalls.optJSONObject(i) ?: continue
              val id = fn.optString("id")
              val name = fn.optString("name")
              val args = fn.optJSONObject("args") ?: JSONObject()
              if (name.isNotBlank()) {
                add(LiveToolCall(id = id, name = name, args = args))
              }
            }
          }
          if (parsedCalls.isNotEmpty()) {
            onEvent(LiveEvent.ToolCalls(parsedCalls))
          }
        }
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
      val raw = "JsonParseError: ${e.message} | payload=${rawJson.take(400)}"
      Log.e(TAG, raw, e)
      onEvent(LiveEvent.DebugLog(raw))
    }
  }
}
