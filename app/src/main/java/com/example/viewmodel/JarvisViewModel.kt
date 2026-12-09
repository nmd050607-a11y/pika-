package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.JarvisAudioEngine
import com.example.data.JarvisSettings
import com.example.data.SettingsRepository
import com.example.data.VadSensitivity
import com.example.live.GeminiLiveClient
import com.example.live.LiveEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class ConnectionState {
  IDLE,
  CONNECTING,
  LISTENING,
  SPEAKING,
  MUTED,
  ERROR,
}

enum class SpeakerRole {
  USER,
  JARVIS,
}

data class TranscriptMessage(
  val id: String = UUID.randomUUID().toString(),
  val role: SpeakerRole,
  val text: String,
  val isStreaming: Boolean = true,
  val timestampMs: Long = System.currentTimeMillis(),
)

data class JarvisUiState(
  val connectionState: ConnectionState = ConnectionState.IDLE,
  val messages: List<TranscriptMessage> = emptyList(),
  val userAudioLevel: Float = 0f,
  val modelAudioLevel: Float = 0f,
  val isMuted: Boolean = false,
  val isSpeakerOn: Boolean = true,
  val settings: JarvisSettings = JarvisSettings(),
  val isSettingsOpen: Boolean = false,
  val isRawLogsOpen: Boolean = false,
  val settingsNotice: String? = null,
  val errorMessage: String? = null,
  val rawErrorDetail: String? = null,
  val debugLogs: List<String> = emptyList(),
  val isProbingModels: Boolean = false,
  val discoveredLiveModels: List<String> = emptyList(),
  val modelProbeRawOutput: String? = null,
) {
  val isSessionActive: Boolean
    get() = connectionState == ConnectionState.CONNECTING ||
      connectionState == ConnectionState.LISTENING ||
      connectionState == ConnectionState.SPEAKING ||
      connectionState == ConnectionState.MUTED

  val activeAudioLevel: Float
    get() = when (connectionState) {
      ConnectionState.SPEAKING -> modelAudioLevel.coerceAtLeast(0.18f)
      ConnectionState.LISTENING -> userAudioLevel
      ConnectionState.CONNECTING -> 0.25f
      else -> 0f
    }
}

class JarvisViewModel(application: Application) : AndroidViewModel(application) {

  private val settingsRepository = SettingsRepository(application)
  private val liveClient = GeminiLiveClient()
  private val audioEngine = JarvisAudioEngine(application)
  private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

  private val _uiState = MutableStateFlow(JarvisUiState())
  val uiState: StateFlow<JarvisUiState> = _uiState.asStateFlow()

  private var activeUserMessageId: String? = null
  private var activeModelMessageId: String? = null
  private var isAudioPlaying = false
  private var toolCallHandler: (suspend (String, JSONObject) -> String)? = null

  fun setToolCallHandler(handler: suspend (String, JSONObject) -> String) {
    toolCallHandler = handler
  }

  init {
    viewModelScope.launch {
      settingsRepository.settingsFlow.collect { savedSettings ->
        _uiState.update { it.copy(settings = savedSettings) }
      }
    }
  }

  fun openSettings(notice: String? = null) {
    _uiState.update { it.copy(isSettingsOpen = true, settingsNotice = notice) }
  }

  fun closeSettings() {
    _uiState.update { it.copy(isSettingsOpen = false, settingsNotice = null) }
  }

  fun openRawLogs() {
    _uiState.update { it.copy(isRawLogsOpen = true) }
  }

  fun closeRawLogs() {
    _uiState.update { it.copy(isRawLogsOpen = false) }
  }

  fun clearDebugLogs() {
    _uiState.update { it.copy(debugLogs = emptyList(), rawErrorDetail = null) }
  }

  fun saveSettings(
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
    viewModelScope.launch {
      settingsRepository.saveSettings(
        apiKey = apiKey,
        voiceName = voiceName,
        modelId = modelId,
        apiVersion = apiVersion,
        systemPrompt = systemPrompt,
        showRawErrors = showRawErrors,
        echoGuardEnabled = echoGuardEnabled,
        vadSensitivity = vadSensitivity,
        vadSilenceDurationMs = vadSilenceDurationMs,
        vadAllowInterruption = vadAllowInterruption,
      )
      _uiState.update {
        it.copy(
          isSettingsOpen = false,
          settingsNotice = null,
          errorMessage = null,
        )
      }
    }
  }

  fun probeAvailableModels(apiKey: String, apiVersion: String) {
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isProbingModels = true,
          modelProbeRawOutput = "Checking $apiVersion/models...",
        )
      }
      val result = liveClient.probeAvailableLiveModels(apiKey, apiVersion)
      val models = if (result.liveModels.isNotEmpty()) {
        result.liveModels
      } else {
        result.allGeminiModels
      }
      appendLog("Model probe ($apiVersion): ${result.rawSummary}")
      _uiState.update {
        it.copy(
          isProbingModels = false,
          discoveredLiveModels = models,
          modelProbeRawOutput = result.rawSummary,
        )
      }
    }
  }

  fun startSession() {
    val current = _uiState.value
    if (current.isSessionActive) return

    if (current.settings.apiKey.isBlank()) {
      openSettings("Enter your Gemini API key to activate Pika.")
      return
    }

    activeUserMessageId = null
    activeModelMessageId = null
    isAudioPlaying = false
    audioEngine.isMuted = false

    appendLog("Starting live session...")
    _uiState.update {
      it.copy(
        connectionState = ConnectionState.CONNECTING,
        isMuted = false,
        userAudioLevel = 0f,
        modelAudioLevel = 0f,
        errorMessage = null,
        rawErrorDetail = null,
      )
    }

    liveClient.connect(
      apiKey = current.settings.apiKey,
      modelId = current.settings.modelId,
      apiVersion = current.settings.apiVersion,
      voiceName = current.settings.voiceName,
      systemPrompt = current.settings.systemPrompt,
      vadSensitivity = current.settings.vadSensitivity,
      vadSilenceDurationMs = current.settings.vadSilenceDurationMs,
      vadAllowInterruption = current.settings.vadAllowInterruption,
      onEvent = { event ->
        viewModelScope.launch {
          handleLiveEvent(event)
        }
      },
    )
  }

  fun stopSession() {
    appendLog("Session stopped by user.")
    liveClient.disconnect()
    audioEngine.stopSession()
    isAudioPlaying = false
    finalizeAllStreamingMessages()
    _uiState.update {
      it.copy(
        connectionState = ConnectionState.IDLE,
        userAudioLevel = 0f,
        modelAudioLevel = 0f,
        isMuted = false,
      )
    }
  }

  fun toggleMute() {
    val nextMuted = !_uiState.value.isMuted
    audioEngine.isMuted = nextMuted
    _uiState.update { state ->
      val nextConnection = when {
        !state.isSessionActive -> state.connectionState
        nextMuted && state.connectionState != ConnectionState.SPEAKING -> ConnectionState.MUTED
        !nextMuted && state.connectionState == ConnectionState.MUTED -> ConnectionState.LISTENING
        else -> state.connectionState
      }
      state.copy(
        isMuted = nextMuted,
        userAudioLevel = if (nextMuted) 0f else state.userAudioLevel,
        connectionState = nextConnection,
      )
    }
  }

  fun toggleSpeaker() {
    val nextSpeaker = !_uiState.value.isSpeakerOn
    audioEngine.setSpeakerphone(nextSpeaker)
    _uiState.update { it.copy(isSpeakerOn = nextSpeaker) }
  }

  fun sendTextPrompt(text: String) {
    val trimmed = text.trim()
    if (trimmed.isEmpty() || !_uiState.value.isSessionActive) return

    finalizeUserTurn()
    finalizeModelTurn()

    val msg = TranscriptMessage(
      role = SpeakerRole.USER,
      text = trimmed,
      isStreaming = false,
    )
    _uiState.update { it.copy(messages = it.messages + msg) }
    liveClient.sendTextMessage(trimmed)
  }

  fun clearTranscript() {
    activeUserMessageId = null
    activeModelMessageId = null
    _uiState.update { it.copy(messages = emptyList()) }
  }

  fun dismissError() {
    _uiState.update { state ->
      state.copy(
        errorMessage = null,
        connectionState = if (state.connectionState == ConnectionState.ERROR) {
          ConnectionState.IDLE
        } else {
          state.connectionState
        },
      )
    }
  }

  private suspend fun handleLiveEvent(event: LiveEvent) {
    when (event) {
      is LiveEvent.DebugLog -> {
        appendLog(event.line)
      }

      is LiveEvent.SetupComplete -> {
        _uiState.update {
          it.copy(
            connectionState = if (it.isMuted) ConnectionState.MUTED else ConnectionState.LISTENING,
            errorMessage = null,
          )
        }
        audioEngine.startSession(
          speakerOn = _uiState.value.isSpeakerOn,
          echoGuard = _uiState.value.settings.echoGuardEnabled,
          vadNoiseThreshold = _uiState.value.settings.vadSensitivity.noiseGateThreshold,
          onAudioCaptured = { pcm16k -> liveClient.sendAudioChunk(pcm16k) },
          onInputLevel = { level ->
            _uiState.update { it.copy(userAudioLevel = level) }
          },
          onOutputLevel = { level ->
            _uiState.update { it.copy(modelAudioLevel = level) }
          },
          onPlaybackActiveChanged = { playing ->
            isAudioPlaying = playing
            updateConnectionStateAfterAudio(playing)
          },
          onError = { err ->
            viewModelScope.launch {
              stopWithError(err, "AudioEngineError: $err")
            }
          },
        )
      }

      is LiveEvent.AudioChunk -> {
        audioEngine.enqueuePlayback(event.pcmBytes)
        if (_uiState.value.connectionState != ConnectionState.SPEAKING) {
          _uiState.update { it.copy(connectionState = ConnectionState.SPEAKING) }
        }
      }

      is LiveEvent.UserTranscript -> {
        finalizeModelTurn()
        appendOrUpdateTranscript(
          role = SpeakerRole.USER,
          delta = event.text,
          isFinished = event.isFinished,
        )
      }

      is LiveEvent.ModelTranscript -> {
        finalizeUserTurn()
        appendOrUpdateTranscript(
          role = SpeakerRole.JARVIS,
          delta = event.text,
          isFinished = event.isFinished,
        )
      }

      is LiveEvent.ToolCalls -> {
        event.calls.forEach { call ->
          val result = try {
            toolCallHandler?.invoke(call.name, call.args) ?: "tool handler unavailable"
          } catch (e: Exception) {
            "tool failed: ${e.localizedMessage ?: e.javaClass.simpleName}"
          }
          appendLog("ToolCall ${call.name}(${call.args}) -> $result")
          liveClient.sendToolResponse(id = call.id, name = call.name, result = result)
          val chatLine = TranscriptMessage(
            role = SpeakerRole.JARVIS,
            text = "⚡ $result",
            isStreaming = false,
          )
          _uiState.update { it.copy(messages = it.messages + chatLine) }
        }
      }

      is LiveEvent.Interrupted -> {
        audioEngine.clearPlaybackBuffer()
        isAudioPlaying = false
        finalizeModelTurn()
        _uiState.update { state ->
          state.copy(
            modelAudioLevel = 0f,
            connectionState = if (state.isMuted) ConnectionState.MUTED else ConnectionState.LISTENING,
          )
        }
      }

      is LiveEvent.TurnComplete -> {
        finalizeUserTurn()
        finalizeModelTurn()
        if (!isAudioPlaying) {
          _uiState.update { state ->
            if (state.isSessionActive) {
              state.copy(
                connectionState = if (state.isMuted) ConnectionState.MUTED else ConnectionState.LISTENING,
              )
            } else {
              state
            }
          }
        }
      }

      is LiveEvent.Closed -> {
        audioEngine.stopSession()
        isAudioPlaying = false
        finalizeAllStreamingMessages()
        _uiState.update { state ->
          if (state.connectionState != ConnectionState.ERROR) {
            state.copy(
              connectionState = ConnectionState.IDLE,
              userAudioLevel = 0f,
              modelAudioLevel = 0f,
            )
          } else {
            state
          }
        }
      }

      is LiveEvent.Error -> {
        stopWithError(event.message, event.rawDetail)
      }
    }
  }

  private fun appendLog(line: String) {
    val stamp = timeFormat.format(Date())
    val formatted = "[$stamp] $line"
    _uiState.update { state ->
      val updated = (state.debugLogs + formatted).takeLast(100)
      state.copy(debugLogs = updated)
    }
  }

  private fun updateConnectionStateAfterAudio(playing: Boolean) {
    _uiState.update { state ->
      if (!state.isSessionActive) return@update state
      val next = when {
        playing -> ConnectionState.SPEAKING
        state.isMuted -> ConnectionState.MUTED
        else -> ConnectionState.LISTENING
      }
      state.copy(connectionState = next)
    }
  }

  private fun stopWithError(message: String, rawDetail: String) {
    liveClient.disconnect()
    audioEngine.stopSession()
    isAudioPlaying = false
    finalizeAllStreamingMessages()
    _uiState.update {
      it.copy(
        connectionState = ConnectionState.ERROR,
        userAudioLevel = 0f,
        modelAudioLevel = 0f,
        errorMessage = message,
        rawErrorDetail = rawDetail,
      )
    }
  }

  private fun appendOrUpdateTranscript(
    role: SpeakerRole,
    delta: String,
    isFinished: Boolean,
  ) {
    _uiState.update { state ->
      val activeId = if (role == SpeakerRole.USER) activeUserMessageId else activeModelMessageId
      val list = state.messages.toMutableList()
      val idx = activeId?.let { id -> list.indexOfFirst { it.id == id } } ?: -1

      if (idx >= 0) {
        val existing = list[idx]
        val updatedText = mergeTranscriptChunk(existing.text, delta)
        list[idx] = existing.copy(
          text = updatedText,
          isStreaming = !isFinished,
        )
        if (isFinished) {
          if (role == SpeakerRole.USER) activeUserMessageId = null else activeModelMessageId = null
        }
      } else if (delta.isNotBlank()) {
        val newId = UUID.randomUUID().toString()
        val msg = TranscriptMessage(
          id = newId,
          role = role,
          text = delta.trimStart(),
          isStreaming = !isFinished,
        )
        list.add(msg)
        if (!isFinished) {
          if (role == SpeakerRole.USER) activeUserMessageId = newId else activeModelMessageId = newId
        }
      }

      state.copy(messages = list)
    }
  }

  private fun mergeTranscriptChunk(existing: String, incoming: String): String {
    if (incoming.isEmpty()) return existing
    if (existing.isEmpty()) return incoming.trimStart()
    if (incoming.startsWith(existing) && incoming.length > existing.length) {
      return incoming
    }
    return existing + incoming
  }

  private fun finalizeUserTurn() {
    val id = activeUserMessageId ?: return
    activeUserMessageId = null
    markMessageDone(id)
  }

  private fun finalizeModelTurn() {
    val id = activeModelMessageId ?: return
    activeModelMessageId = null
    markMessageDone(id)
  }

  private fun finalizeAllStreamingMessages() {
    activeUserMessageId = null
    activeModelMessageId = null
    _uiState.update { state ->
      state.copy(
        messages = state.messages.map { msg ->
          if (msg.isStreaming) msg.copy(isStreaming = false) else msg
        },
      )
    }
  }

  private fun markMessageDone(messageId: String) {
    _uiState.update { state ->
      state.copy(
        messages = state.messages.map { msg ->
          if (msg.id == messageId) msg.copy(isStreaming = false) else msg
        },
      )
    }
  }

  override fun onCleared() {
    super.onCleared()
    liveClient.disconnect()
    audioEngine.stopSession()
  }
}
