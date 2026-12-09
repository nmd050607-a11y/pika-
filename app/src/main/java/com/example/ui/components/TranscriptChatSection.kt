package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.ArcBlue
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.ArcCyanSoft
import com.example.ui.theme.CyanBorder
import com.example.ui.theme.IceWhite
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.MistGray
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.SlateBorder
import com.example.viewmodel.SpeakerRole
import com.example.viewmodel.TranscriptMessage

@Composable
fun TranscriptChatSection(
  messages: List<TranscriptMessage>,
  isSessionActive: Boolean,
  hasApiKey: Boolean,
  onSendText: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val listState = rememberLazyListState()
  var draftText by rememberSaveable { mutableStateOf("") }

  LaunchedEffect(messages.size, messages.lastOrNull()?.text) {
    if (messages.isNotEmpty()) {
      listState.animateScrollToItem(messages.lastIndex)
    }
  }

  Surface(
    modifier = modifier.fillMaxSize(),
    shape = RoundedCornerShape(24.dp),
    color = ObsidianSurface.copy(alpha = 0.92f),
    border = BorderStroke(1.dp, SlateBorder),
    tonalElevation = 2.dp,
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      // Section header
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.GraphicEq,
            contentDescription = null,
            tint = ArcCyan,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = stringResource(R.string.live_transcript_header),
            style = MaterialTheme.typography.labelMedium,
            color = IceWhite,
          )
        }

        val hasStreaming = messages.any { it.isStreaming }
        Surface(
          shape = CircleShape,
          color = if (hasStreaming || isSessionActive) {
            LiveEmerald.copy(alpha = 0.14f)
          } else {
            ObsidianElevated
          },
          border = BorderStroke(
            width = 1.dp,
            color = if (hasStreaming || isSessionActive) LiveEmerald.copy(alpha = 0.5f) else SlateBorder,
          ),
        ) {
          Text(
            text = when {
              hasStreaming -> stringResource(R.string.badge_streaming)
              isSessionActive -> stringResource(R.string.badge_live)
              else -> stringResource(R.string.badge_ready)
            },
            style = MaterialTheme.typography.labelSmall,
            color = if (hasStreaming || isSessionActive) LiveEmerald else MistGray,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }

      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(1.dp)
          .background(SlateBorder),
      )

      if (messages.isEmpty()) {
        Box(
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .padding(24.dp),
          contentAlignment = Alignment.Center,
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.AutoAwesome,
              contentDescription = null,
              tint = ArcCyan.copy(alpha = 0.7f),
              modifier = Modifier.size(32.dp),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
              text = if (hasApiKey) {
                stringResource(R.string.empty_transcript_ready)
              } else {
                stringResource(R.string.empty_transcript_need_key)
              },
              style = MaterialTheme.typography.bodyMedium,
              color = MistGray,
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
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(items = messages, key = { it.id }) { msg ->
            TranscriptBubble(message = msg)
          }
        }
      }

      AnimatedVisibility(visible = isSessionActive) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedTextField(
            value = draftText,
            onValueChange = { draftText = it },
            placeholder = {
              Text(
                text = stringResource(R.string.chat_input_placeholder),
                style = MaterialTheme.typography.bodyMedium,
                color = MistGray,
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
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
              focusedBorderColor = ArcCyan,
              unfocusedBorderColor = SlateBorder,
              focusedTextColor = IceWhite,
              unfocusedTextColor = IceWhite,
              focusedContainerColor = ObsidianCard,
              unfocusedContainerColor = ObsidianCard,
            ),
            modifier = Modifier
              .weight(1f)
              .testTag("chat_text_input"),
          )
          Spacer(modifier = Modifier.width(8.dp))
          IconButton(
            onClick = {
              if (draftText.isNotBlank()) {
                onSendText(draftText)
                draftText = ""
              }
            },
            enabled = draftText.isNotBlank(),
            colors = IconButtonDefaults.iconButtonColors(
              containerColor = ArcCyan,
              contentColor = Color(0xFF04070E),
              disabledContainerColor = ObsidianElevated,
              disabledContentColor = MistGray,
            ),
            modifier = Modifier
              .size(48.dp)
              .testTag("send_text_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.Send,
              contentDescription = stringResource(R.string.send_message_cd),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun TranscriptBubble(message: TranscriptMessage) {
  val isUser = message.role == SpeakerRole.USER
  val alignment = if (isUser) Alignment.End else Alignment.Start
  val bubbleColor = if (isUser) {
    ArcBlue.copy(alpha = 0.22f)
  } else {
    ObsidianCard
  }
  val borderColor = if (isUser) {
    CyanBorder
  } else {
    SlateBorder
  }

  Column(
    modifier = Modifier.fillMaxWidth(),
    horizontalAlignment = alignment,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
    ) {
      Text(
        text = if (isUser) stringResource(R.string.speaker_you) else stringResource(R.string.speaker_jarvis),
        style = MaterialTheme.typography.labelSmall,
        color = if (isUser) ArcCyanSoft else LiveEmerald,
      )
      if (message.isStreaming) {
        StreamingPulseDot(color = if (isUser) ArcCyanSoft else LiveEmerald)
      }
    }

    Surface(
      shape = RoundedCornerShape(
        topStart = if (isUser) 18.dp else 6.dp,
        topEnd = if (isUser) 6.dp else 18.dp,
        bottomStart = 18.dp,
        bottomEnd = 18.dp,
      ),
      color = bubbleColor,
      border = BorderStroke(1.dp, borderColor),
      modifier = Modifier.widthIn(max = 320.dp),
    ) {
      Text(
        text = message.text,
        style = MaterialTheme.typography.bodyLarge,
        color = IceWhite,
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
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
      .size(6.dp)
      .clip(CircleShape)
      .alpha(alpha)
      .background(color),
  )
}
