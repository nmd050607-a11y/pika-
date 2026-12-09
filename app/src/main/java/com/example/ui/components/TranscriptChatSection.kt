package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.EmotionPersonaHelper
import com.example.data.EmotionState
import com.example.ui.theme.Theme
import com.example.viewmodel.SpeakerRole
import com.example.viewmodel.ToolCallStatus
import com.example.viewmodel.TranscriptMessage

@Composable
fun TranscriptChatSection(
  messages: List<TranscriptMessage>,
  assistantName: String,
  emotionState: EmotionState,
  isSessionActive: Boolean,
  hasApiKey: Boolean,
  onSendText: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val listState = rememberLazyListState()
  var draftText by rememberSaveable { mutableStateOf("") }

  LaunchedEffect(messages.size, messages.lastOrNull()?.text, messages.lastOrNull()?.toolStatus) {
    if (messages.isNotEmpty()) {
      listState.animateScrollToItem(messages.lastIndex)
    }
  }

  Column(modifier = modifier.fillMaxSize()) {
    if (messages.isEmpty()) {
      Box(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
          modifier = Modifier
            .widthIn(max = 320.dp)
            .claySurface(
              color = Theme.clayWhite,
              cornerRadius = Theme.clayCorner,
              depth = Theme.clayDepthDefault,
            )
            .padding(horizontal = 22.dp, vertical = 18.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = Theme.orbBlue,
            modifier = Modifier.size(28.dp),
          )
          Spacer(modifier = Modifier.height(10.dp))
          Text(
            text = if (hasApiKey) {
              stringResource(R.string.empty_transcript_ready)
            } else {
              stringResource(R.string.empty_transcript_need_key)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = Theme.clayTextSecondary,
            textAlign = TextAlign.Center,
          )
        }
      }
    } else {
      LazyColumn(
        state = listState,
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .testTag("transcript_list"),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        items(items = messages, key = { it.id }) { msg ->
          if (msg.toolName != null) {
            ToolStatusChip(
              message = msg,
              emotionState = emotionState,
            )
          } else {
            ClayTranscriptBubble(
              message = msg,
              assistantName = assistantName,
              emotionState = emotionState,
            )
          }
        }
      }
    }

    AnimatedVisibility(visible = isSessionActive) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier = Modifier
            .weight(1f)
            .claySurface(
              color = Theme.clayWhite,
              cornerRadius = Theme.clayCorner,
              depth = Theme.clayDepthPressed,
              pressed = true,
            ),
        ) {
          OutlinedTextField(
            value = draftText,
            onValueChange = { draftText = it },
            placeholder = {
              Text(
                text = stringResource(R.string.chat_input_placeholder),
                style = MaterialTheme.typography.bodyMedium,
                color = Theme.clayTextSecondary.copy(alpha = 0.75f),
              )
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(
              onSend = {
                if (draftText.isNotBlank()) {
                  onSendText(draftText)
                  draftText = ""
                }
              },
            ),
            shape = RoundedCornerShape(Theme.clayCorner),
            colors = OutlinedTextFieldDefaults.colors(
              focusedBorderColor = Color.Transparent,
              unfocusedBorderColor = Color.Transparent,
              focusedTextColor = Theme.clayTextPrimary,
              unfocusedTextColor = Theme.clayTextPrimary,
              focusedContainerColor = Color.Transparent,
              unfocusedContainerColor = Color.Transparent,
              cursorColor = Theme.orbBlue,
            ),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("chat_text_input"),
          )
        }
        Spacer(modifier = Modifier.width(10.dp))
        val sendEnabled = draftText.isNotBlank()
        IconButton(
          onClick = {
            if (draftText.isNotBlank()) {
              onSendText(draftText)
              draftText = ""
            }
          },
          enabled = sendEnabled,
          modifier = Modifier
            .size(48.dp)
            .claySurface(
              color = if (sendEnabled) Theme.orbBlue else Theme.clayElevated,
              isCircle = true,
              depth = Theme.clayDepthDefault,
            )
            .testTag("send_text_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.Send,
            contentDescription = stringResource(R.string.send_message_cd),
            tint = if (sendEnabled) Color.White else Theme.clayTextSecondary,
          )
        }
      }
    }
  }
}

@Composable
private fun ClayTranscriptBubble(
  message: TranscriptMessage,
  assistantName: String,
  emotionState: EmotionState,
) {
  var visible by remember(message.id) { mutableStateOf(false) }
  LaunchedEffect(message.id) { visible = true }
  val fadeAlpha by animateFloatAsState(
    targetValue = if (visible) 1f else 0f,
    animationSpec = tween(durationMillis = 240),
    label = "bubble_fade",
  )

  val isUser = message.role == SpeakerRole.USER
  val alignment = if (isUser) Alignment.End else Alignment.Start
  val bubbleColor = if (isUser) Theme.clayUserBubble else Theme.clayWhite
  val speakerLabel = if (isUser) {
    stringResource(R.string.speaker_you)
  } else {
    assistantName.ifBlank { "Jarvis" }.uppercase()
  }

  val displayText = remember(message.id, message.text, message.isStreaming, isUser, emotionState) {
    if (isUser) {
      message.text
    } else {
      EmotionPersonaHelper.formatMessageWithEmotion(
        rawText = message.text,
        emotionState = emotionState,
        messageId = message.id,
        isStreaming = message.isStreaming,
      )
    }
  }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .alpha(fadeAlpha)
      .padding(horizontal = 4.dp),
    horizontalAlignment = alignment,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
    ) {
      Text(
        text = speakerLabel,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = if (isUser) Theme.orbBlue else Theme.clayTextSecondary,
      )
      if (message.isStreaming) {
        StreamingPulseDot(color = if (isUser) Theme.orbBlue else Theme.orbCyan)
      }
    }

    Box(
      modifier = Modifier
        .widthIn(max = 310.dp)
        .claySurface(
          color = bubbleColor,
          cornerRadius = Theme.clayCorner,
          depth = Theme.clayDepthDefault,
        )
        .padding(horizontal = 18.dp, vertical = 12.dp),
    ) {
      Text(
        text = displayText,
        style = MaterialTheme.typography.bodyLarge,
        color = Theme.clayTextPrimary,
      )
    }
  }
}

@Composable
private fun ToolStatusChip(
  message: TranscriptMessage,
  emotionState: EmotionState,
) {
  var visible by remember(message.id) { mutableStateOf(false) }
  LaunchedEffect(message.id) { visible = true }
  val fadeAlpha by animateFloatAsState(
    targetValue = if (visible) 1f else 0f,
    animationSpec = tween(durationMillis = 220),
    label = "chip_fade",
  )

  val status = message.toolStatus ?: ToolCallStatus.SUCCESS
  val isEmotionChip = message.toolName == "set_emotion_state" && status == ToolCallStatus.SUCCESS
  val chipBg = when {
    isEmotionChip -> Theme.clayElevated
    status == ToolCallStatus.RUNNING -> Theme.chipRunningBg
    status == ToolCallStatus.SUCCESS -> Theme.chipSuccessBg
    else -> Theme.chipFailedBg
  }
  val chipInk = when {
    isEmotionChip -> Theme.clayTextSecondary
    status == ToolCallStatus.RUNNING -> Theme.chipRunningInk
    status == ToolCallStatus.SUCCESS -> Theme.chipSuccessInk
    else -> Theme.chipFailedInk
  }

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .alpha(fadeAlpha)
      .padding(horizontal = 6.dp, vertical = 2.dp),
    contentAlignment = Alignment.CenterStart,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier
        .widthIn(max = 320.dp)
        .claySurface(
          color = chipBg,
          cornerRadius = Theme.clayChipCorner,
          depth = 6.dp,
        )
        .padding(horizontal = 14.dp, vertical = 9.dp)
        .testTag("tool_chip_${message.toolName}"),
    ) {
      when {
        status == ToolCallStatus.RUNNING -> {
          CircularProgressIndicator(
            modifier = Modifier.size(15.dp),
            strokeWidth = 2.dp,
            color = chipInk,
          )
        }
        isEmotionChip -> {
          Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = Theme.orbBlue,
            modifier = Modifier.size(16.dp),
          )
        }
        status == ToolCallStatus.SUCCESS -> {
          Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = chipInk,
            modifier = Modifier.size(16.dp),
          )
        }
        else -> {
          Icon(
            imageVector = Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = chipInk,
            modifier = Modifier.size(16.dp),
          )
        }
      }

      val labelText = if (isEmotionChip) {
        "${EmotionPersonaHelper.badgeText(emotionState)} · ${message.text}"
      } else {
        "${message.toolName}: ${message.text}"
      }
      Text(
        text = labelText,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
        color = chipInk,
      )
    }
  }
}

@Composable
private fun StreamingPulseDot(color: Color) {
  val infiniteTransition = rememberInfiniteTransition(label = "streaming_dot")
  val alpha by infiniteTransition.animateFloat(
    initialValue = 0.25f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 550),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "dot_alpha",
  )
  Box(
    modifier = Modifier
      .size(7.dp)
      .clip(CircleShape)
      .alpha(alpha)
      .background(color),
  )
}
