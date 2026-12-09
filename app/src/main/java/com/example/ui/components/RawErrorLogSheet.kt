package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonStop
import com.example.ui.theme.IceWhite
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.MistGray
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.VoidBlack
import com.example.viewmodel.ConnectionState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RawErrorLogSheet(
  connectionState: ConnectionState,
  modelId: String,
  apiVersion: String,
  rawErrorDetail: String?,
  debugLogs: List<String>,
  onClearLogs: () -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  @Suppress("DEPRECATION")
  val clipboardManager = LocalClipboardManager.current
  var copied by remember { mutableStateOf(false) }

  val fullDump = remember(connectionState, modelId, apiVersion, rawErrorDetail, debugLogs) {
    buildString {
      appendLine("State: $connectionState | Version: $apiVersion | Model: $modelId")
      if (!rawErrorDetail.isNullOrBlank()) {
        appendLine("--- RAW ERROR ---")
        appendLine(rawErrorDetail)
      }
      appendLine("--- CONNECTION TRACE (${debugLogs.size}) ---")
      debugLogs.forEach { appendLine(it) }
    }.trim()
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = ObsidianSurface,
    contentColor = IceWhite,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .navigationBarsPadding()
        .padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.Terminal,
            contentDescription = null,
            tint = ArcCyan,
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = stringResource(R.string.raw_logs_title),
            style = MaterialTheme.typography.headlineSmall,
            color = IceWhite,
          )
        }
        Text(
          text = "$apiVersion · ${connectionState.name}",
          style = MaterialTheme.typography.labelSmall,
          color = MistGray,
        )
      }

      if (!rawErrorDetail.isNullOrBlank()) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = CrimsonContainer.copy(alpha = 0.85f),
          border = BorderStroke(1.dp, CrimsonStop.copy(alpha = 0.65f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          SelectionContainer {
            Text(
              text = rawErrorDetail,
              style = MaterialTheme.typography.labelSmall,
              color = IceWhite,
              modifier = Modifier
                .padding(12.dp)
                .testTag("raw_error_text"),
            )
          }
        }
      }

      Surface(
        shape = RoundedCornerShape(14.dp),
        color = ObsidianCard,
        border = BorderStroke(1.dp, SlateBorder),
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 180.dp, max = 340.dp),
      ) {
        if (debugLogs.isEmpty()) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Text(
              text = stringResource(R.string.raw_logs_empty),
              style = MaterialTheme.typography.bodyMedium,
              color = MistGray,
            )
          }
        } else {
          SelectionContainer {
            LazyColumn(
              modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              items(debugLogs) { line ->
                val lineColor = when {
                  line.contains("Error", ignoreCase = true) ||
                    line.contains("onFailure") ||
                    line.contains("TIMEOUT") -> CrimsonStop
                  line.contains("setupComplete") -> LiveEmerald
                  else -> IceWhite.copy(alpha = 0.88f)
                }
                Text(
                  text = line,
                  style = MaterialTheme.typography.labelSmall,
                  color = lineColor,
                )
              }
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = onClearLogs,
          border = BorderStroke(1.dp, SlateBorder),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .weight(1f)
            .height(48.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.DeleteOutline,
            contentDescription = null,
            tint = MistGray,
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(text = stringResource(R.string.action_clear), color = MistGray)
        }

        Button(
          onClick = {
            clipboardManager.setText(AnnotatedString(fullDump))
            copied = true
          },
          colors = ButtonDefaults.buttonColors(
            containerColor = ArcCyan,
            contentColor = VoidBlack,
          ),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .weight(1.3f)
            .height(48.dp)
            .testTag("copy_logs_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.ContentCopy,
            contentDescription = null,
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = if (copied) {
              stringResource(R.string.action_copied)
            } else {
              stringResource(R.string.action_copy_logs)
            },
            style = MaterialTheme.typography.titleMedium,
          )
        }
      }
    }
  }
}
