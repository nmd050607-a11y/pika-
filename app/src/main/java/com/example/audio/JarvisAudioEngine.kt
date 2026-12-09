package com.example.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.math.sqrt

private const val TAG = "JarvisAudioEngine"
private const val ECHO_TAIL_COOLDOWN_MS = 300L
private const val PLAYBACK_BARGE_IN_THRESHOLD = 0.24f

class JarvisAudioEngine(context: Context) {

  private val appContext = context.applicationContext
  private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private var audioRecord: AudioRecord? = null
  private var echoCanceler: AcousticEchoCanceler? = null
  private var noiseSuppressor: NoiseSuppressor? = null
  private var captureJob: Job? = null

  private var audioTrack: AudioTrack? = null
  private var playbackJob: Job? = null
  private val playbackChannel = Channel<ByteArray>(capacity = Channel.UNLIMITED)

  private var previousAudioMode: Int = AudioManager.MODE_NORMAL
  private var audioRoutingConfigured = false

  @Volatile
  var isMuted: Boolean = false

  @Volatile
  var echoGuardEnabled: Boolean = true

  @Volatile
  var vadNoiseGateThreshold: Float = 0.032f

  @Volatile
  var isSpeakerOn: Boolean = true
    private set

  @Volatile
  private var isPlaybackOrTailActive: Boolean = false

  @Volatile
  private var lastAudioChunkReceivedMs: Long = 0L

  fun startSession(
    speakerOn: Boolean,
    echoGuard: Boolean,
    vadNoiseThreshold: Float,
    onAudioCaptured: (ByteArray) -> Unit,
    onInputLevel: (Float) -> Unit,
    onOutputLevel: (Float) -> Unit,
    onPlaybackActiveChanged: (Boolean) -> Unit,
    onError: (String) -> Unit,
  ) {
    stopSession()
    isSpeakerOn = speakerOn
    echoGuardEnabled = echoGuard
    vadNoiseGateThreshold = vadNoiseThreshold
    isPlaybackOrTailActive = false
    lastAudioChunkReceivedMs = 0L

    configureAudioRouting(speakerOn)
    val recordSessionId = startCapture(onAudioCaptured, onInputLevel, onError)
    if (recordSessionId != null) {
      startPlayback(recordSessionId, onOutputLevel, onPlaybackActiveChanged)
    }
  }

  fun setSpeakerphone(enabled: Boolean) {
    isSpeakerOn = enabled
    applySpeakerRouting(enabled)
  }

  fun enqueuePlayback(pcm24kBytes: ByteArray) {
    if (pcm24kBytes.isEmpty()) return
    lastAudioChunkReceivedMs = SystemClock.elapsedRealtime()
    isPlaybackOrTailActive = true
    playbackChannel.trySend(pcm24kBytes)
  }

  fun clearPlaybackBuffer() {
    while (playbackChannel.tryReceive().isSuccess) {
      // Drain queued frames on barge-in interruption
    }
    try {
      audioTrack?.let { track ->
        if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
          track.pause()
          track.flush()
          track.play()
        }
      }
    } catch (e: Exception) {
      Log.w(TAG, "Failed to flush AudioTrack", e)
    }
    isPlaybackOrTailActive = false
  }

  fun stopSession() {
    isPlaybackOrTailActive = false
    captureJob?.cancel()
    captureJob = null

    try {
      echoCanceler?.release()
    } catch (_: Exception) {
    }
    echoCanceler = null

    try {
      noiseSuppressor?.release()
    } catch (_: Exception) {
    }
    noiseSuppressor = null

    try {
      audioRecord?.let { rec ->
        if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
          rec.stop()
        }
        rec.release()
      }
    } catch (e: Exception) {
      Log.w(TAG, "Error releasing AudioRecord", e)
    }
    audioRecord = null

    playbackJob?.cancel()
    playbackJob = null
    while (playbackChannel.tryReceive().isSuccess) {
      // Clear pending audio
    }

    try {
      audioTrack?.let { track ->
        if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
          track.pause()
          track.flush()
        }
        track.release()
      }
    } catch (e: Exception) {
      Log.w(TAG, "Error releasing AudioTrack", e)
    }
    audioTrack = null

    restoreAudioRouting()
  }

  @SuppressLint("MissingPermission")
  private fun startCapture(
    onAudioCaptured: (ByteArray) -> Unit,
    onInputLevel: (Float) -> Unit,
    onError: (String) -> Unit,
  ): Int? {
    val sampleRate = 16_000
    val channelConfig = AudioFormat.CHANNEL_IN_MONO
    val audioFormat = AudioFormat.ENCODING_PCM_16BIT
    val minBuffer = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
    if (minBuffer <= 0) {
      onError("Microphone initialization failed on this device.")
      return null
    }
    val bufferSize = maxOf(minBuffer * 2, 4096)
    val chunkSizeBytes = 1280 // 40ms @ 16kHz 16-bit mono

    val recorder = try {
      AudioRecord(
        MediaRecorder.AudioSource.VOICE_COMMUNICATION,
        sampleRate,
        channelConfig,
        audioFormat,
        bufferSize,
      )
    } catch (e: Exception) {
      Log.e(TAG, "AudioRecord creation failed", e)
      onError(e.localizedMessage ?: "Unable to access microphone.")
      return null
    }

    if (recorder.state != AudioRecord.STATE_INITIALIZED) {
      recorder.release()
      onError("Microphone could not be initialized.")
      return null
    }

    audioRecord = recorder
    val sessionId = recorder.audioSessionId
    attachAudioEffects(sessionId)

    try {
      recorder.startRecording()
    } catch (e: Exception) {
      Log.e(TAG, "startRecording failed", e)
      onError(e.localizedMessage ?: "Unable to start recording.")
      return null
    }

    captureJob = scope.launch {
      val buffer = ByteArray(chunkSizeBytes)
      val silenceBytes = ByteArray(chunkSizeBytes)
      var lastVoiceDetectedMs = 0L
      val speechHangoverMs = 400L
      val silenceTailMs = 1500L

      while (isActive) {
        val read = recorder.read(buffer, 0, buffer.size)
        if (read > 0) {
          val gateForEcho = echoGuardEnabled &&
            isPlaybackOrTailActive &&
            !isHeadsetConnected()

          if (isMuted) {
            lastVoiceDetectedMs = 0L
            onInputLevel(0f)
          } else {
            val rms = computeNormalizedRms(buffer, read)
            val now = SystemClock.elapsedRealtime()
            val zeroFrame = if (read == silenceBytes.size) silenceBytes else ByteArray(read)

            if (gateForEcho) {
              if (rms >= PLAYBACK_BARGE_IN_THRESHOLD) {
                lastVoiceDetectedMs = now
                onInputLevel(rms)
                onAudioCaptured(buffer.copyOf(read))
              } else {
                lastVoiceDetectedMs = 0L
                onInputLevel(0f)
                onAudioCaptured(zeroFrame)
              }
            } else {
              if (rms >= vadNoiseGateThreshold) {
                lastVoiceDetectedMs = now
              }
              val sinceSpeech = now - lastVoiceDetectedMs
              when {
                lastVoiceDetectedMs > 0L && sinceSpeech <= speechHangoverMs -> {
                  onInputLevel(rms)
                  onAudioCaptured(buffer.copyOf(read))
                }
                lastVoiceDetectedMs > 0L && sinceSpeech <= speechHangoverMs + silenceTailMs -> {
                  // Send clean zeroed silence frames so server VAD detects end-of-turn cleanly
                  onInputLevel(0f)
                  onAudioCaptured(zeroFrame)
                }
                else -> {
                  onInputLevel(0f)
                }
              }
            }
          }
        } else if (read < 0) {
          Log.w(TAG, "AudioRecord read error code: $read")
          break
        }
      }
      onInputLevel(0f)
    }

    return sessionId
  }

  private fun startPlayback(
    sharedSessionId: Int,
    onOutputLevel: (Float) -> Unit,
    onPlaybackActiveChanged: (Boolean) -> Unit,
  ) {
    val sampleRate = 24_000
    val minBuffer = AudioTrack.getMinBufferSize(
      sampleRate,
      AudioFormat.CHANNEL_OUT_MONO,
      AudioFormat.ENCODING_PCM_16BIT,
    ).coerceAtLeast(4800)

    val track = AudioTrack.Builder()
      .setAudioAttributes(
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
          .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
          .build(),
      )
      .setAudioFormat(
        AudioFormat.Builder()
          .setSampleRate(sampleRate)
          .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
          .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
          .build(),
      )
      .setBufferSizeInBytes(minBuffer * 2)
      .setTransferMode(AudioTrack.MODE_STREAM)
      .setSessionId(sharedSessionId)
      .build()

    audioTrack = track
    track.play()

    playbackJob = scope.launch {
      var active = false
      var totalFramesWritten = 0L

      for (chunk in playbackChannel) {
        if (!isActive) break
        if (!active) {
          active = true
          isPlaybackOrTailActive = true
          onPlaybackActiveChanged(true)
        }
        onOutputLevel(computeNormalizedRms(chunk, chunk.size))
        var offset = 0
        while (offset < chunk.size && isActive) {
          val written = track.write(chunk, offset, chunk.size - offset)
          if (written <= 0) break
          offset += written
        }
        totalFramesWritten += (offset / 2).toLong()

        // Wait until AudioTrack buffer drains + echo tail cooldown whenever queue empties
        while (isActive && playbackChannel.isEmpty) {
          val playedFrames = track.playbackHeadPosition.toLong() and 0xFFFFFFFFL
          val hwDrained = playedFrames >= totalFramesWritten
          val elapsedSinceChunk = SystemClock.elapsedRealtime() - lastAudioChunkReceivedMs
          if (hwDrained && elapsedSinceChunk >= ECHO_TAIL_COOLDOWN_MS) {
            break
          }
          if (elapsedSinceChunk >= ECHO_TAIL_COOLDOWN_MS + 700L) {
            // Safety cap if playbackHeadPosition lags on a vendor HAL
            break
          }
          delay(35)
          if (!playbackChannel.isEmpty) break
        }

        if (playbackChannel.isEmpty && isActive) {
          active = false
          isPlaybackOrTailActive = false
          onOutputLevel(0f)
          onPlaybackActiveChanged(false)
        }
      }
      isPlaybackOrTailActive = false
      onOutputLevel(0f)
      onPlaybackActiveChanged(false)
    }
  }

  private fun isHeadsetConnected(): Boolean {
    return try {
      audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { device ->
        device.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
          device.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
          device.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
          device.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
          device.type == AudioDeviceInfo.TYPE_USB_HEADSET
      }
    } catch (_: Exception) {
      false
    }
  }

  private fun attachAudioEffects(sessionId: Int) {
    try {
      if (AcousticEchoCanceler.isAvailable()) {
        echoCanceler = AcousticEchoCanceler.create(sessionId)?.apply { enabled = true }
      }
      if (NoiseSuppressor.isAvailable()) {
        noiseSuppressor = NoiseSuppressor.create(sessionId)?.apply { enabled = true }
      }
      if (AutomaticGainControl.isAvailable()) {
        AutomaticGainControl.create(sessionId)?.apply {
          enabled = false
          release()
        }
      }
    } catch (e: Exception) {
      Log.w(TAG, "AudioEffect setup skipped", e)
    }
  }

  private fun configureAudioRouting(speakerOn: Boolean) {
    try {
      previousAudioMode = audioManager.mode
      audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
      audioRoutingConfigured = true
      applySpeakerRouting(speakerOn)
    } catch (e: Exception) {
      Log.w(TAG, "AudioManager routing failed", e)
    }
  }

  @Suppress("DEPRECATION")
  private fun applySpeakerRouting(speakerOn: Boolean) {
    try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (speakerOn) {
          val speakerDevice = audioManager.availableCommunicationDevices
            .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
          if (speakerDevice != null) {
            audioManager.setCommunicationDevice(speakerDevice)
          }
        } else {
          val earpiece = audioManager.availableCommunicationDevices
            .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
          if (earpiece != null) {
            audioManager.setCommunicationDevice(earpiece)
          } else {
            audioManager.clearCommunicationDevice()
          }
        }
      } else {
        audioManager.isSpeakerphoneOn = speakerOn
      }
    } catch (e: Exception) {
      Log.w(TAG, "applySpeakerRouting failed", e)
    }
  }

  @Suppress("DEPRECATION")
  private fun restoreAudioRouting() {
    if (!audioRoutingConfigured) return
    try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        audioManager.clearCommunicationDevice()
      } else {
        audioManager.isSpeakerphoneOn = false
      }
      audioManager.mode = AudioManager.MODE_NORMAL
    } catch (e: Exception) {
      Log.w(TAG, "restoreAudioRouting failed", e)
    } finally {
      audioRoutingConfigured = false
    }
  }

  private fun computeNormalizedRms(pcm16Bytes: ByteArray, length: Int): Float {
    val sampleCount = length / 2
    if (sampleCount <= 0) return 0f
    var sumSquares = 0.0
    var i = 0
    while (i + 1 < length) {
      val lo = pcm16Bytes[i].toInt() and 0xFF
      val hi = pcm16Bytes[i + 1].toInt()
      val sample = (hi shl 8) or lo
      val norm = sample / 32768.0
      sumSquares += norm * norm
      i += 2
    }
    val rms = sqrt(sumSquares / sampleCount).toFloat()
    return min(1f, rms * 4.5f)
  }
}
