package com.example.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.accessibility.JarvisAccessibilityService
import com.example.ui.components.JarvisOrb
import com.example.ui.components.RawErrorLogSheet
import com.example.ui.components.SettingsSheet
import com.example.ui.components.TranscriptChatSection
import com.example.ui.theme.AmberPulse
import com.example.ui.theme.ArcBlue
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonStop
import com.example.ui.theme.IceWhite
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.MistGray
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.VoidBlack
import com.example.viewmodel.ConnectionState
import com.example.viewmodel.JarvisUiState
import com.example.viewmodel.JarvisViewModel
import org.json.JSONObject

@Composable
fun JarvisScreen(
  onToolCall: suspend (String, JSONObject) -> String = { name, _ -> "unhandled tool: $name" },
  viewModel: JarvisViewModel = viewModel(),
) {
  LaunchedEffect(onToolCall) {
    viewModel.setToolCallHandler(onToolCall)
  }
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  var permissionError by remember { mutableStateOf<String?>(null) }
  var isAccessibilityEnabled by remember {
    mutableStateOf(JarvisAccessibilityService.isEnabled(context))
  }

  DisposableEffect(lifecycleOwner, context) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        isAccessibilityEnabled = JarvisAccessibilityService.isEnabled(context)
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

  val contactsPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { _ -> }

  LaunchedEffect(context) {
    val permPrefs = context.getSharedPreferences("jarvis_perm_prefs", Context.MODE_PRIVATE)
    val alreadyPrompted = permPrefs.getBoolean("contacts_permission_requested", false)
    val hasContactsPermission = ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.READ_CONTACTS,
    ) == PackageManager.PERMISSION_GRANTED
    if (!hasContactsPermission && !alreadyPrompted) {
      permPrefs.edit().putBoolean("contacts_permission_requested", true).apply()
      contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
    }
  }

  val micPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { granted ->
    if (granted) {
      permissionError = null
      viewModel.startSession()
    } else {
      permissionError = context.getString(R.string.mic_permission_denied)
    }
  }

  val onStartOrStopClick = {
    if (uiState.isSessionActive) {
      viewModel.stopSession()
    } else {
      val hasMicPermission = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.RECORD_AUDIO,
      ) == PackageManager.PERMISSION_GRANTED
      if (hasMicPermission) {
        permissionError = null
        viewModel.startSession()
      } else {
        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
      }
    }
  }

  Scaffold(
    containerColor = VoidBlack,
    contentWindowInsets = WindowInsets.safeDrawing,
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.radialGradient(
            colors = listOf(
              ArcBlue.copy(alpha = 0.14f),
              ObsidianSurface.copy(alpha = 0.65f),
              VoidBlack,
            ),
          ),
        )
        .padding(innerPadding)
        .imePadding(),
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(horizontal = 16.dp, vertical = 10.dp),
      ) {
        JarvisTopHud(
          uiState = uiState,
          onOpenRawLogs = { viewModel.openRawLogs() },
          onOpenSettings = { viewModel.openSettings() },
          onClearChat = { viewModel.clearTranscript() },
        )

        val bannerMessage = permissionError ?: uiState.errorMessage
        AnimatedVisibility(visible = !bannerMessage.isNullOrBlank()) {
          ErrorBanner(
            message = bannerMessage.orEmpty(),
            rawDetail = if (uiState.settings.showRawErrors) uiState.rawErrorDetail else null,
            onOpenRawLogs = { viewModel.openRawLogs() },
            onOpenSettings = { viewModel.openSettings() },
            onDismiss = {
              permissionError = null
              viewModel.dismissError()
            },
          )
        }

        Spacer(modifier = Modifier.height(10.dp))

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
          val isWideLayout = maxWidth >= 700.dp

          if (isWideLayout) {
            Row(
              modifier = Modifier.fillMaxSize(),
              horizontalArrangement = Arrangement.spacedBy(20.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(
                modifier = Modifier
                  .weight(0.46f)
                  .fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
              ) {
                JarvisOrb(
                  connectionState = uiState.connectionState,
                  audioLevel = uiState.activeAudioLevel,
                  onClick = onStartOrStopClick,
                )
                Spacer(modifier = Modifier.height(20.dp))
                ControlDeck(
                  uiState = uiState,
                  onStartOrStop = onStartOrStopClick,
                  onToggleMute = { viewModel.toggleMute() },
                  onToggleSpeaker = { viewModel.toggleSpeaker() },
                )
              }

              TranscriptChatSection(
                messages = uiState.messages,
                isSessionActive = uiState.isSessionActive,
                hasApiKey = uiState.settings.apiKey.isNotBlank(),
                onSendText = { viewModel.sendTextPrompt(it) },
                modifier = Modifier
                  .weight(0.54f)
                  .fillMaxHeight(),
              )
            }
          } else {
            Column(
              modifier = Modifier.fillMaxSize(),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Box(
                modifier = Modifier
                  .weight(0.46f)
                  .fillMaxWidth(),
                contentAlignment = Alignment.Center,
              ) {
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.Center,
                ) {
                  JarvisOrb(
                    connectionState = uiState.connectionState,
                    audioLevel = uiState.activeAudioLevel,
                    onClick = onStartOrStopClick,
                    modifier = Modifier.weight(1f, fill = false),
                  )
                  Spacer(modifier = Modifier.height(12.dp))
                  ControlDeck(
                    uiState = uiState,
                    onStartOrStop = onStartOrStopClick,
                    onToggleMute = { viewModel.toggleMute() },
                    onToggleSpeaker = { viewModel.toggleSpeaker() },
                  )
                }
              }

              Spacer(modifier = Modifier.height(12.dp))

              TranscriptChatSection(
                messages = uiState.messages,
                isSessionActive = uiState.isSessionActive,
                hasApiKey = uiState.settings.apiKey.isNotBlank(),
                onSendText = { viewModel.sendTextPrompt(it) },
                modifier = Modifier
                  .weight(0.54f)
                  .fillMaxWidth(),
              )
            }
          }
        }
      }
    }
  }

  if (uiState.isSettingsOpen) {
    SettingsSheet(
      currentSettings = uiState.settings,
      noticeMessage = uiState.settingsNotice,
      isProbingModels = uiState.isProbingModels,
      discoveredLiveModels = uiState.discoveredLiveModels,
      modelProbeRawOutput = uiState.modelProbeRawOutput,
      isAccessibilityEnabled = isAccessibilityEnabled,
      onOpenAccessibilitySettings = {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
      },
      onProbeModels = { key, ver -> viewModel.probeAvailableModels(key, ver) },
      onDismiss = { viewModel.closeSettings() },
      onSave = { apiKey, voice, model, apiVersion, prompt, showRawErrors, echoGuardEnabled, vadSensitivity, vadSilenceMs, vadInterrupt ->
        viewModel.saveSettings(
          apiKey,
          voice,
          model,
          apiVersion,
          prompt,
          showRawErrors,
          echoGuardEnabled,
          vadSensitivity,
          vadSilenceMs,
          vadInterrupt,
        )
      },
    )
  }

  if (uiState.isRawLogsOpen) {
    RawErrorLogSheet(
      connectionState = uiState.connectionState,
      modelId = uiState.settings.modelId,
      apiVersion = uiState.settings.apiVersion,
      rawErrorDetail = uiState.rawErrorDetail,
      debugLogs = uiState.debugLogs,
      onClearLogs = { viewModel.clearDebugLogs() },
      onDismiss = { viewModel.closeRawLogs() },
    )
  }
}

@Composable
private fun JarvisTopHud(
  uiState: JarvisUiState,
  onOpenRawLogs: () -> Unit,
  onOpenSettings: () -> Unit,
  onClearChat: () -> Unit,
) {
  val shortModel = uiState.settings.modelId.substringAfterLast("/")
  val statusColor = when (uiState.connectionState) {
    ConnectionState.IDLE -> MistGray
    ConnectionState.CONNECTING -> AmberPulse
    ConnectionState.LISTENING -> LiveEmerald
    ConnectionState.SPEAKING -> ArcCyan
    ConnectionState.MUTED -> AmberPulse
    ConnectionState.ERROR -> CrimsonStop
  }

  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
          modifier = Modifier
            .size(9.dp)
            .clip(CircleShape)
            .background(statusColor),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = stringResource(R.string.hud_title),
          style = MaterialTheme.typography.headlineSmall,
          color = IceWhite,
        )
      }
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = "$shortModel · ${uiState.settings.voiceName} · ${uiState.settings.apiVersion}",
        style = MaterialTheme.typography.labelSmall,
        color = MistGray,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (uiState.messages.isNotEmpty()) {
        IconButton(
          onClick = onClearChat,
          colors = IconButtonDefaults.iconButtonColors(
            containerColor = ObsidianCard,
            contentColor = MistGray,
          ),
          modifier = Modifier
            .size(48.dp)
            .testTag("clear_chat_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.DeleteSweep,
            contentDescription = stringResource(R.string.clear_transcript_cd),
          )
        }
      }

      Box {
        IconButton(
          onClick = onOpenRawLogs,
          colors = IconButtonDefaults.iconButtonColors(
            containerColor = ObsidianCard,
            contentColor = if (uiState.rawErrorDetail != null) CrimsonStop else MistGray,
          ),
          modifier = Modifier
            .size(48.dp)
            .testTag("raw_logs_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Terminal,
            contentDescription = stringResource(R.string.open_raw_logs_cd),
          )
        }
        if (uiState.rawErrorDetail != null) {
          Box(
            modifier = Modifier
              .align(Alignment.TopEnd)
              .padding(6.dp)
              .size(10.dp)
              .clip(CircleShape)
              .background(CrimsonStop),
          )
        }
      }

      Box {
        IconButton(
          onClick = onOpenSettings,
          colors = IconButtonDefaults.iconButtonColors(
            containerColor = ObsidianCard,
            contentColor = ArcCyan,
          ),
          modifier = Modifier
            .size(48.dp)
            .testTag("settings_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Settings,
            contentDescription = stringResource(R.string.open_settings_cd),
          )
        }
        if (uiState.settings.apiKey.isBlank()) {
          Box(
            modifier = Modifier
              .align(Alignment.TopEnd)
              .padding(6.dp)
              .size(10.dp)
              .clip(CircleShape)
              .background(AmberPulse),
          )
        }
      }
    }
  }
}

@Composable
private fun ControlDeck(
  uiState: JarvisUiState,
  onStartOrStop: () -> Unit,
  onToggleMute: () -> Unit,
  onToggleSpeaker: () -> Unit,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    AnimatedVisibility(visible = uiState.isSessionActive) {
      IconButton(
        onClick = onToggleMute,
        colors = IconButtonDefaults.iconButtonColors(
          containerColor = if (uiState.isMuted) CrimsonContainer else ObsidianCard,
          contentColor = if (uiState.isMuted) CrimsonStop else IceWhite,
        ),
        modifier = Modifier
          .size(48.dp)
          .testTag("mute_button"),
      ) {
        Icon(
          imageVector = if (uiState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
          contentDescription = if (uiState.isMuted) {
            stringResource(R.string.unmute_mic_cd)
          } else {
            stringResource(R.string.mute_mic_cd)
          },
        )
      }
    }

    Button(
      onClick = onStartOrStop,
      shape = CircleShape,
      colors = ButtonDefaults.buttonColors(
        containerColor = if (uiState.isSessionActive) CrimsonStop else ArcCyan,
        contentColor = if (uiState.isSessionActive) IceWhite else VoidBlack,
      ),
      contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
      modifier = Modifier
        .height(50.dp)
        .testTag("start_stop_button"),
    ) {
      Icon(
        imageVector = if (uiState.isSessionActive) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
        contentDescription = null,
      )
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text = if (uiState.isSessionActive) {
          stringResource(R.string.action_stop_session)
        } else {
          stringResource(R.string.action_start_session)
        },
        style = MaterialTheme.typography.titleMedium,
      )
    }

    AnimatedVisibility(visible = uiState.isSessionActive) {
      IconButton(
        onClick = onToggleSpeaker,
        colors = IconButtonDefaults.iconButtonColors(
          containerColor = if (uiState.isSpeakerOn) ObsidianElevated else ObsidianCard,
          contentColor = if (uiState.isSpeakerOn) ArcCyan else MistGray,
        ),
        modifier = Modifier
          .size(48.dp)
          .testTag("speaker_button"),
      ) {
        Icon(
          imageVector = if (uiState.isSpeakerOn) {
            Icons.AutoMirrored.Rounded.VolumeUp
          } else {
            Icons.Rounded.Hearing
          },
          contentDescription = stringResource(R.string.toggle_speaker_cd),
        )
      }
    }
  }
}

@Composable
private fun ErrorBanner(
  message: String,
  rawDetail: String?,
  onOpenRawLogs: () -> Unit,
  onOpenSettings: () -> Unit,
  onDismiss: () -> Unit,
) {
  Spacer(modifier = Modifier.height(8.dp))
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = CrimsonContainer.copy(alpha = 0.92f),
    border = BorderStroke(1.dp, CrimsonStop.copy(alpha = 0.7f)),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("error_banner"),
  ) {
    Column(modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 6.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
          text = message,
          style = MaterialTheme.typography.bodyMedium,
          color = IceWhite,
          modifier = Modifier.weight(1f),
        )
        IconButton(
          onClick = onDismiss,
          modifier = Modifier.size(48.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = stringResource(R.string.dismiss_error_cd),
            tint = IceWhite,
          )
        }
      }

      if (!rawDetail.isNullOrBlank()) {
        SelectionContainer {
          Text(
            text = rawDetail,
            style = MaterialTheme.typography.labelSmall,
            color = IceWhite.copy(alpha = 0.85f),
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
              .padding(end = 8.dp, bottom = 4.dp)
              .testTag("error_banner_raw_detail"),
          )
        }
      }

      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        TextButton(onClick = onOpenRawLogs) {
          Text(
            text = stringResource(R.string.action_view_raw_logs),
            style = MaterialTheme.typography.labelMedium,
            color = ArcCyan,
          )
        }
        TextButton(onClick = onOpenSettings) {
          Text(
            text = stringResource(R.string.action_open_settings),
            style = MaterialTheme.typography.labelMedium,
            color = AmberPulse,
          )
        }
      }
    }
  }
}
