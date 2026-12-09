package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.accessibility.JarvisAccessibilityService
import com.example.data.EmotionPersonaHelper
import com.example.ui.components.JarvisOrb
import com.example.ui.components.RawErrorLogSheet
import com.example.ui.components.SettingsSheet
import com.example.ui.components.TranscriptChatSection
import com.example.ui.components.claySurface
import com.example.ui.theme.Theme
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
  val view = LocalView.current
  val lifecycleOwner = LocalLifecycleOwner.current
  var permissionError by remember { mutableStateOf<String?>(null) }
  var isAccessibilityEnabled by remember {
    mutableStateOf(JarvisAccessibilityService.isEnabled(context))
  }

  // Light system bar icons on the pastel Clay main screen; light icons on dark Settings/Logs.
  val useLightSystemBars = !uiState.isSettingsOpen && !uiState.isRawLogsOpen
  if (!view.isInEditMode) {
    SideEffect {
      val window = (view.context as? Activity)?.window ?: return@SideEffect
      val controller = WindowCompat.getInsetsController(window, view)
      controller.isAppearanceLightStatusBars = useLightSystemBars
      controller.isAppearanceLightNavigationBars = useLightSystemBars
    }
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

  // Main 3D Clay Morphism Screen
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          colors = listOf(Theme.clayBgTop, Theme.clayBgBottom),
        ),
      ),
  ) {
    // Soft blurry pastel blobs for gentle 3D clay atmospheric depth
    ClayAmbientBackdrop(modifier = Modifier.fillMaxSize())

    Scaffold(
      containerColor = Color.Transparent,
      contentWindowInsets = WindowInsets.safeDrawing,
    ) { innerPadding ->
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding)
          .imePadding()
          .padding(horizontal = 18.dp, vertical = 10.dp),
      ) {
        ClayTopHeader(
          uiState = uiState,
          onOpenSettings = { viewModel.openSettings() },
        )

        val bannerMessage = permissionError ?: uiState.errorMessage
        AnimatedVisibility(visible = !bannerMessage.isNullOrBlank()) {
          ClayErrorBanner(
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

        Spacer(modifier = Modifier.height(6.dp))

        BoxWithConstraints(
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth(),
        ) {
          val availableWidth = maxWidth
          val isWideLayout = availableWidth >= 700.dp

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
                verticalArrangement = Arrangement.SpaceBetween,
              ) {
                Box(
                  modifier = Modifier.weight(1f),
                  contentAlignment = Alignment.Center,
                ) {
                  val orbSize = (availableWidth * 0.28f).coerceIn(176.dp, 250.dp)
                  JarvisOrb(
                    connectionState = uiState.connectionState,
                    audioLevel = uiState.activeAudioLevel,
                    isThinking = uiState.isThinking,
                    emotionState = uiState.settings.emotionState,
                    onClick = onStartOrStopClick,
                    modifier = Modifier.size(orbSize),
                  )
                }
                ClayBottomBar(
                  uiState = uiState,
                  onToggleMute = { viewModel.toggleMute() },
                  onStartOrStop = onStartOrStopClick,
                  onClearChat = { viewModel.clearTranscript() },
                )
              }

              TranscriptChatSection(
                messages = uiState.messages,
                assistantName = uiState.settings.assistantName,
                emotionState = uiState.settings.emotionState,
                isSessionActive = uiState.isSessionActive,
                hasApiKey = uiState.settings.apiKey.isNotBlank(),
                onSendText = { viewModel.sendTextPrompt(it) },
                modifier = Modifier
                  .weight(0.54f)
                  .fillMaxHeight(),
              )
            }
          } else {
            val orbSize = (maxWidth * Theme.orbWidthFraction).coerceIn(170.dp, 240.dp)
            Column(
              modifier = Modifier.fillMaxSize(),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(vertical = 2.dp),
                contentAlignment = Alignment.Center,
              ) {
                JarvisOrb(
                  connectionState = uiState.connectionState,
                  audioLevel = uiState.activeAudioLevel,
                  isThinking = uiState.isThinking,
                  emotionState = uiState.settings.emotionState,
                  onClick = onStartOrStopClick,
                  modifier = Modifier.size(orbSize),
                )
              }

              TranscriptChatSection(
                messages = uiState.messages,
                assistantName = uiState.settings.assistantName,
                emotionState = uiState.settings.emotionState,
                isSessionActive = uiState.isSessionActive,
                hasApiKey = uiState.settings.apiKey.isNotBlank(),
                onSendText = { viewModel.sendTextPrompt(it) },
                modifier = Modifier
                  .weight(1f)
                  .fillMaxWidth(),
              )

              Spacer(modifier = Modifier.height(10.dp))

              ClayBottomBar(
                uiState = uiState,
                onToggleMute = { viewModel.toggleMute() },
                onStartOrStop = onStartOrStopClick,
                onClearChat = { viewModel.clearTranscript() },
              )
            }
          }
        }
      }
    }
  }

  // Full-screen HUD Dark Settings Screen
  if (uiState.isSettingsOpen) {
    SettingsSheet(
      currentSettings = uiState.settings,
      noticeMessage = uiState.settingsNotice,
      isProbingModels = uiState.isProbingModels,
      discoveredLiveModels = uiState.discoveredLiveModels,
      modelProbeRawOutput = uiState.modelProbeRawOutput,
      isAccessibilityEnabled = isAccessibilityEnabled,
      hasRawError = uiState.rawErrorDetail != null,
      onOpenAccessibilitySettings = {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
      },
      onOpenLogs = { viewModel.openRawLogs() },
      memories = uiState.memories,
      onDeleteMemory = { entry -> viewModel.deleteMemory(entry) },
      onProbeModels = { key, ver -> viewModel.probeAvailableModels(key, ver) },
      onDismiss = { viewModel.closeSettings() },
      onSave = { name, apiKey, voice, model, apiVersion, prompt, showRawErrors, echoGuardEnabled, vadSensitivity, vadSilenceMs, vadInterrupt ->
        viewModel.saveSettings(
          assistantName = name,
          apiKey = apiKey,
          voiceName = voice,
          modelId = model,
          apiVersion = apiVersion,
          systemPrompt = prompt,
          showRawErrors = showRawErrors,
          echoGuardEnabled = echoGuardEnabled,
          vadSensitivity = vadSensitivity,
          vadSilenceDurationMs = vadSilenceMs,
          vadAllowInterruption = vadInterrupt,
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
private fun ClayAmbientBackdrop(modifier: Modifier = Modifier) {
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height

    // Top-right soft pink glow
    drawCircle(
      brush = Brush.radialGradient(
        colors = listOf(
          Theme.clayBlobPink.copy(alpha = 0.55f),
          Theme.clayBlobPink.copy(alpha = 0.18f),
          Color.Transparent,
        ),
        center = Offset(w * 0.88f, h * 0.14f),
        radius = w * 0.52f,
      ),
      radius = w * 0.52f,
      center = Offset(w * 0.88f, h * 0.14f),
    )

    // Mid-left soft sky blue glow
    drawCircle(
      brush = Brush.radialGradient(
        colors = listOf(
          Theme.clayBlobBlue.copy(alpha = 0.52f),
          Theme.clayBlobBlue.copy(alpha = 0.16f),
          Color.Transparent,
        ),
        center = Offset(w * 0.12f, h * 0.44f),
        radius = w * 0.58f,
      ),
      radius = w * 0.58f,
      center = Offset(w * 0.12f, h * 0.44f),
    )

    // Bottom-right soft lavender purple glow
    drawCircle(
      brush = Brush.radialGradient(
        colors = listOf(
          Theme.clayBlobPurple.copy(alpha = 0.50f),
          Theme.clayBlobPurple.copy(alpha = 0.16f),
          Color.Transparent,
        ),
        center = Offset(w * 0.82f, h * 0.84f),
        radius = w * 0.56f,
      ),
      radius = w * 0.56f,
      center = Offset(w * 0.82f, h * 0.84f),
    )
  }
}

@Composable
private fun ClayTopHeader(
  uiState: JarvisUiState,
  onOpenSettings: () -> Unit,
) {
  val statusText = when {
    uiState.connectionState == ConnectionState.CONNECTING -> stringResource(R.string.status_connecting)
    uiState.connectionState == ConnectionState.SPEAKING -> stringResource(R.string.status_speaking)
    uiState.connectionState == ConnectionState.LISTENING && uiState.isThinking ->
      stringResource(R.string.status_thinking)
    uiState.connectionState == ConnectionState.LISTENING -> stringResource(R.string.status_listening)
    uiState.connectionState == ConnectionState.MUTED -> stringResource(R.string.status_muted)
    else -> stringResource(R.string.status_offline)
  }

  val statusDotColor = when {
    uiState.connectionState == ConnectionState.CONNECTING -> Theme.orbThinkBottom
    uiState.connectionState == ConnectionState.SPEAKING -> Theme.orbBlue
    uiState.connectionState == ConnectionState.LISTENING && uiState.isThinking -> Theme.orbThinkTop
    uiState.connectionState == ConnectionState.LISTENING -> Theme.orbListenTop
    uiState.connectionState == ConnectionState.MUTED -> Theme.hudAmber
    uiState.connectionState == ConnectionState.ERROR -> Theme.orbErrorBottom
    else -> Theme.clayTextSecondary.copy(alpha = 0.55f)
  }

  val headerTitle = uiState.settings.assistantName
    .ifBlank { "Jarvis" }
    .uppercase()

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = headerTitle,
        style = MaterialTheme.typography.headlineSmall.copy(
          letterSpacing = 4.sp,
          fontWeight = FontWeight.Bold,
        ),
        color = Theme.clayTextPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(modifier = Modifier.height(3.dp))
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
          modifier = Modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(statusDotColor),
        )
        Spacer(modifier = Modifier.width(7.dp))
        Text(
          text = statusText,
          style = MaterialTheme.typography.labelMedium,
          color = Theme.clayTextSecondary,
          modifier = Modifier.testTag("status_line_text"),
        )
        if (uiState.isSessionActive || uiState.settings.emotionState.updatedAtMs > 0L) {
          Spacer(modifier = Modifier.width(8.dp))
          Box(
            modifier = Modifier
              .claySurface(
                color = Theme.clayElevated,
                cornerRadius = 12.dp,
                depth = 4.dp,
              )
              .padding(horizontal = 8.dp, vertical = 2.dp),
          ) {
            Text(
              text = EmotionPersonaHelper.badgeText(uiState.settings.emotionState),
              style = MaterialTheme.typography.labelSmall,
              color = Theme.clayTextPrimary,
              modifier = Modifier.testTag("emotion_badge_text"),
            )
          }
        }
      }
    }

    Box {
      ClayRoundButton(
        size = Theme.headerButtonSize,
        color = Theme.clayWhite,
        icon = Icons.Rounded.Settings,
        iconTint = Theme.clayTextPrimary,
        contentDescription = stringResource(R.string.open_settings_cd),
        onClick = onOpenSettings,
        modifier = Modifier.testTag("settings_button"),
      )
      if (uiState.settings.apiKey.isBlank()) {
        Box(
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(2.dp)
            .size(11.dp)
            .clip(CircleShape)
            .background(Theme.hudAmber),
        )
      }
    }
  }
}

@Composable
private fun ClayBottomBar(
  uiState: JarvisUiState,
  onToggleMute: () -> Unit,
  onStartOrStop: () -> Unit,
  onClearChat: () -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(bottom = 6.dp),
    horizontalArrangement = Arrangement.SpaceEvenly,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    // Left: Mute toggle
    ClayRoundButton(
      size = Theme.dockSmallButtonSize,
      color = if (uiState.isMuted) Theme.chipFailedBg else Theme.clayWhite,
      icon = if (uiState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
      iconTint = if (uiState.isMuted) Theme.chipFailedInk else Theme.clayTextPrimary,
      contentDescription = if (uiState.isMuted) {
        stringResource(R.string.unmute_mic_cd)
      } else {
        stringResource(R.string.mute_mic_cd)
      },
      onClick = onToggleMute,
      modifier = Modifier.testTag("mute_button"),
    )

    // Center: Largest Start / Stop button with subtle cyan glow when active
    Box(contentAlignment = Alignment.Center) {
      if (uiState.isSessionActive) {
        Canvas(modifier = Modifier.size(Theme.dockPrimaryButtonSize + 24.dp)) {
          drawCircle(
            brush = Brush.radialGradient(
              colors = listOf(
                Theme.orbCyan.copy(alpha = 0.48f),
                Theme.orbBlue.copy(alpha = 0.16f),
                Color.Transparent,
              ),
            ),
          )
        }
      }

      ClayRoundButton(
        size = Theme.dockPrimaryButtonSize,
        color = if (uiState.isSessionActive) Theme.orbBlue else Theme.orbCyan,
        icon = if (uiState.isSessionActive) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
        iconTint = Color.White,
        iconSize = 32.dp,
        contentDescription = if (uiState.isSessionActive) {
          stringResource(R.string.action_stop_session)
        } else {
          stringResource(R.string.action_start_session)
        },
        onClick = onStartOrStop,
        modifier = Modifier.testTag("start_stop_button"),
      )
    }

    // Right: Clear Chat button
    ClayRoundButton(
      size = Theme.dockSmallButtonSize,
      color = Theme.clayWhite,
      icon = Icons.Rounded.DeleteSweep,
      iconTint = Theme.clayTextPrimary,
      contentDescription = stringResource(R.string.clear_transcript_cd),
      onClick = onClearChat,
      modifier = Modifier.testTag("clear_chat_button"),
    )
  }
}

@Composable
private fun ClayRoundButton(
  size: Dp,
  color: Color,
  icon: ImageVector,
  iconTint: Color,
  contentDescription: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  iconSize: Dp = 24.dp,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (isPressed) 0.92f else 1f,
    animationSpec = spring(dampingRatio = 0.55f, stiffness = 500f),
    label = "clay_button_press",
  )

  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier
      .size(size)
      .graphicsLayer {
        scaleX = scale
        scaleY = scale
      }
      .claySurface(
        color = color,
        isCircle = true,
        depth = if (isPressed) Theme.clayDepthPressed else Theme.clayDepthDefault,
        pressed = isPressed,
      )
      .clip(CircleShape)
      .clickable(
        interactionSource = interactionSource,
        indication = null,
        role = Role.Button,
        onClick = onClick,
      )
      .semantics {
        this.contentDescription = contentDescription
      },
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = iconTint,
      modifier = Modifier.size(iconSize),
    )
  }
}

@Composable
private fun ClayErrorBanner(
  message: String,
  rawDetail: String?,
  onOpenRawLogs: () -> Unit,
  onOpenSettings: () -> Unit,
  onDismiss: () -> Unit,
) {
  Spacer(modifier = Modifier.height(8.dp))
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .claySurface(
        color = Theme.chipFailedBg,
        cornerRadius = Theme.clayCorner,
        depth = 8.dp,
      )
      .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 6.dp)
      .testTag("error_banner"),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = Theme.chipFailedInk,
        modifier = Modifier.weight(1f),
      )
      IconButton(
        onClick = onDismiss,
        modifier = Modifier.size(48.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.Close,
          contentDescription = stringResource(R.string.dismiss_error_cd),
          tint = Theme.chipFailedInk,
        )
      }
    }

    if (!rawDetail.isNullOrBlank()) {
      SelectionContainer {
        Text(
          text = rawDetail,
          style = MaterialTheme.typography.labelSmall,
          color = Theme.chipFailedInk.copy(alpha = 0.85f),
          maxLines = 4,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier
            .padding(end = 8.dp, bottom = 4.dp)
            .testTag("error_banner_raw_detail"),
        )
      }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      TextButton(onClick = onOpenRawLogs) {
        Text(
          text = stringResource(R.string.action_view_raw_logs),
          style = MaterialTheme.typography.labelMedium,
          color = Theme.orbBlue,
        )
      }
      TextButton(onClick = onOpenSettings) {
        Text(
          text = stringResource(R.string.action_open_settings),
          style = MaterialTheme.typography.labelMedium,
          color = Theme.chipFailedInk,
        )
      }
    }
  }
}
