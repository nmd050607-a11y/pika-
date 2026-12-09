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
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.math.sqrt

private const val TAG = "JarvisAudioEngine"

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
  var isSpeakerOn: Boolean = true
    private set

  fun startSession(
    speakerOn: Boolean,
    onAudioCaptured: (ByteArray) -> Unit,
    onInputLevel: (Float) -> Unit,
    onOutputLevel: (Float) -> Unit,
    onPlaybackActiveChanged: (Boolean) -> Unit,
    onError: (String) -> Unit,
  ) {
    stopSession()
    isSpeakerOn = speakerOn
    configureAudioRouting(speakerOn)
    startPlayback(onOutputLevel, onPlaybackActiveChanged)
    startCapture(onAudioCaptured, onInputLevel, onError)
  }

  fun setSpeakerphone(enabled: Boolean) {
    isSpeakerOn = enabled
    applySpeakerRouting(enabled)
  }

  fun enqueuePlayback(pcm24kBytes: ByteArray) {
    if (pcm24kBytes.isEmpty()) return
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
  }

  fun stopSession() {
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
  ) {
    val sampleRate = 16_000
    val channelConfig = AudioFormat.CHANNEL_IN_MONO
    val audioFormat = AudioFormat.ENCODING_PCM_16BIT
    val minBuffer = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
    if (minBuffer <= 0) {
      onError("Microphone initialization failed on this device.")
      return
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
      return
    }

    if (recorder.state != AudioRecord.STATE_INITIALIZED) {
      recorder.release()
      onError("Microphone could not be initialized.")
      return
    }

    audioRecord = recorder
    attachAudioEffects(recorder.audioSessionId)

    try {
      recorder.startRecording()
    } catch (e: Exception) {
      Log.e(TAG, "startRecording failed", e)
      onError(e.localizedMessage ?: "Unable to start recording.")
      return
    }

    captureJob = scope.launch {
      val buffer = ByteArray(chunkSizeBytes)
      while (isActive) {
        val read = recorder.read(buffer, 0, buffer.size)
        if (read > 0) {
          if (isMuted) {
            onInputLevel(0f)
          } else {
            val chunk = buffer.copyOf(read)
            onInputLevel(computeNormalizedRms(chunk, read))
            onAudioCaptured(chunk)
          }
        } else if (read < 0) {
          Log.w(TAG, "AudioRecord read error code: $read")
          break
        }
      }
      onInputLevel(0f)
    }
  }

  private fun startPlayback(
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
          .build()
      )
      .setAudioFormat(
        AudioFormat.Builder()
          .setSampleRate(sampleRate)
          .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
          .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
          .build()
      )
      .setBufferSizeInBytes(minBuffer * 2)
      .setTransferMode(AudioTrack.MODE_STREAM)
      .build()

    audioTrack = track
    track.play()

    playbackJob = scope.launch {
      var active = false
      for (chunk in playbackChannel) {
        if (!isActive) break
        if (!active) {
          active = true
          onPlaybackActiveChanged(true)
        }
        onOutputLevel(computeNormalizedRms(chunk, chunk.size))
        var offset = 0
        while (offset < chunk.size && isActive) {
          val written = track.write(chunk, offset, chunk.size - offset)
          if (written <= 0) break
          offset += written
        }
        if (playbackChannel.isEmpty) {
          active = false
          onOutputLevel(0f)
          onPlaybackActiveChanged(false)
        }
      }
      onOutputLevel(0f)
      onPlaybackActiveChanged(false)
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
      audioManager.mode = previousAudioMode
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
