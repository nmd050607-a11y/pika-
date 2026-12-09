package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.JarvisSettings
import com.example.ui.theme.AmberPulse
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.IceWhite
import com.example.ui.theme.MistGray
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.VoidBlack

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsSheet(
  currentSettings: JarvisSettings,
  noticeMessage: String?,
  onDismiss: () -> Unit,
  onSave: (apiKey: String, voiceName: String, modelId: String, systemPrompt: String) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  var apiKey by remember(currentSettings.apiKey) { mutableStateOf(currentSettings.apiKey) }
  var voiceName by remember(currentSettings.voiceName) { mutableStateOf(currentSettings.voiceName) }
  var modelId by remember(currentSettings.modelId) { mutableStateOf(currentSettings.modelId) }
  var systemPrompt by remember(currentSettings.systemPrompt) {
    mutableStateOf(currentSettings.systemPrompt)
  }
  var showApiKey by remember { mutableStateOf(false) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = ObsidianSurface,
    contentColor = IceWhite,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp)
        .navigationBarsPadding()
        .padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Text(
        text = stringResource(R.string.settings_title),
        style = MaterialTheme.typography.headlineSmall,
        color = IceWhite,
      )

      if (!noticeMessage.isNullOrBlank()) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = AmberPulse.copy(alpha = 0.14f),
          border = BorderStroke(1.dp, AmberPulse.copy(alpha = 0.55f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = noticeMessage,
            style = MaterialTheme.typography.bodyMedium,
            color = AmberPulse,
            modifier = Modifier.padding(12.dp),
          )
        }
      }

      // 1. Gemini API Key
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = stringResource(R.string.settings_api_key_label),
          style = MaterialTheme.typography.labelMedium,
          color = ArcCyan,
        )
        OutlinedTextField(
          value = apiKey,
          onValueChange = { apiKey = it },
          placeholder = {
            Text(
              text = stringResource(R.string.settings_api_key_hint),
              color = MistGray,
            )
          },
          leadingIcon = {
            Icon(
              imageVector = Icons.Rounded.Key,
              contentDescription = null,
              tint = ArcCyan,
            )
          },
          trailingIcon = {
            IconButton(
              onClick = { showApiKey = !showApiKey },
              modifier = Modifier.testTag("toggle_api_key_visibility"),
            ) {
              Icon(
                imageVector = if (showApiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                contentDescription = if (showApiKey) "Hide API key" else "Show API key",
                tint = MistGray,
              )
            }
          },
          visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = ArcCyan,
            unfocusedBorderColor = SlateBorder,
            focusedTextColor = IceWhite,
            unfocusedTextColor = IceWhite,
            focusedContainerColor = ObsidianCard,
            unfocusedContainerColor = ObsidianCard,
          ),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("api_key_input"),
        )
        Text(
          text = stringResource(R.string.settings_api_key_helper),
          style = MaterialTheme.typography.labelSmall,
          color = MistGray,
        )
      }

      // 2. Voice Selector
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.RecordVoiceOver,
            contentDescription = null,
            tint = ArcCyan,
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = stringResource(R.string.settings_voice_label),
            style = MaterialTheme.typography.labelMedium,
            color = ArcCyan,
          )
        }
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          JarvisSettings.VOICE_OPTIONS.forEach { option ->
            val selected = voiceName.equals(option.name, ignoreCase = true)
            FilterChip(
              selected = selected,
              onClick = { voiceName = option.name },
              label = {
                Text(
                  text = "${option.name} · ${option.styleTag}",
                  style = MaterialTheme.typography.bodyMedium,
                )
              },
              colors = FilterChipDefaults.filterChipColors(
                containerColor = ObsidianCard,
                labelColor = MistGray,
                selectedContainerColor = ArcCyan.copy(alpha = 0.2f),
                selectedLabelColor = ArcCyan,
              ),
              border = FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = selected,
                borderColor = SlateBorder,
                selectedBorderColor = ArcCyan,
              ),
              modifier = Modifier.testTag("voice_chip_${option.name.lowercase()}"),
            )
          }
        }
      }

      // 3. Gemini Live Model ID
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = stringResource(R.string.settings_model_label),
          style = MaterialTheme.typography.labelMedium,
          color = ArcCyan,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          JarvisSettings.MODEL_OPTIONS.forEach { option ->
            val selected = modelId == option.id
            FilterChip(
              selected = selected,
              onClick = { modelId = option.id },
              label = {
                Text(
                  text = option.label,
                  style = MaterialTheme.typography.labelMedium,
                )
              },
              colors = FilterChipDefaults.filterChipColors(
                containerColor = ObsidianCard,
                labelColor = MistGray,
                selectedContainerColor = ArcCyan.copy(alpha = 0.2f),
                selectedLabelColor = ArcCyan,
              ),
              border = FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = selected,
                borderColor = SlateBorder,
                selectedBorderColor = ArcCyan,
              ),
              modifier = Modifier.testTag("model_chip_${option.id.substringAfterLast("/")}"),
            )
          }
        }
        OutlinedTextField(
          value = modelId,
          onValueChange = { modelId = it },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = ArcCyan,
            unfocusedBorderColor = SlateBorder,
            focusedTextColor = IceWhite,
            unfocusedTextColor = IceWhite,
            focusedContainerColor = ObsidianCard,
            unfocusedContainerColor = ObsidianCard,
          ),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("model_id_input"),
        )
      }

      // 4. Jarvis Persona Instruction
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = stringResource(R.string.settings_persona_label),
            style = MaterialTheme.typography.labelMedium,
            color = ArcCyan,
          )
          TextButton(
            onClick = { systemPrompt = JarvisSettings.DEFAULT_SYSTEM_PROMPT },
          ) {
            Icon(
              imageVector = Icons.Rounded.Refresh,
              contentDescription = null,
              tint = MistGray,
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = stringResource(R.string.settings_reset_persona),
              style = MaterialTheme.typography.labelSmall,
              color = MistGray,
            )
          }
        }
        OutlinedTextField(
          value = systemPrompt,
          onValueChange = { systemPrompt = it },
          minLines = 3,
          maxLines = 5,
          shape = RoundedCornerShape(14.dp),
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = ArcCyan,
            unfocusedBorderColor = SlateBorder,
            focusedTextColor = IceWhite,
            unfocusedTextColor = IceWhite,
            focusedContainerColor = ObsidianCard,
            unfocusedContainerColor = ObsidianCard,
          ),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("system_prompt_input"),
        )
      }

      Spacer(modifier = Modifier.height(4.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        OutlinedButton(
          onClick = onDismiss,
          border = BorderStroke(1.dp, SlateBorder),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .weight(1f)
            .height(50.dp),
        ) {
          Text(text = stringResource(R.string.action_cancel), color = MistGray)
        }
        Button(
          onClick = { onSave(apiKey, voiceName, modelId, systemPrompt) },
          colors = ButtonDefaults.buttonColors(
            containerColor = ArcCyan,
            contentColor = VoidBlack,
            disabledContainerColor = ObsidianElevated,
          ),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .weight(1.4f)
            .height(50.dp)
            .testTag("save_settings_button"),
        ) {
          Text(
            text = stringResource(R.string.action_save),
            style = MaterialTheme.typography.titleMedium,
          )
        }
      }
    }
  }
}
