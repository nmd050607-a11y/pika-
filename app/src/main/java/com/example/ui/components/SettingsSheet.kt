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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import com.example.data.VadSensitivity
import com.example.ui.theme.AmberPulse
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.IceWhite
import com.example.ui.theme.LiveEmerald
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
  isProbingModels: Boolean,
  discoveredLiveModels: List<String>,
  modelProbeRawOutput: String?,
  isAccessibilityEnabled: Boolean,
  onOpenAccessibilitySettings: () -> Unit,
  onProbeModels: (apiKey: String, apiVersion: String) -> Unit,
  onDismiss: () -> Unit,
  onSave: (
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
  ) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  var apiKey by remember(currentSettings.apiKey) { mutableStateOf(currentSettings.apiKey) }
  var voiceName by remember(currentSettings.voiceName) { mutableStateOf(currentSettings.voiceName) }
  var modelId by remember(currentSettings.modelId) { mutableStateOf(currentSettings.modelId) }
  var apiVersion by remember(currentSettings.apiVersion) {
    mutableStateOf(currentSettings.apiVersion)
  }
  var systemPrompt by remember(currentSettings.systemPrompt) {
    mutableStateOf(currentSettings.systemPrompt)
  }
  var showRawErrors by remember(currentSettings.showRawErrors) {
    mutableStateOf(currentSettings.showRawErrors)
  }
  var echoGuardEnabled by remember(currentSettings.echoGuardEnabled) {
    mutableStateOf(currentSettings.echoGuardEnabled)
  }
  var vadSensitivity by remember(currentSettings.vadSensitivity) {
    mutableStateOf(currentSettings.vadSensitivity)
  }
  var vadSilenceDurationMs by remember(currentSettings.vadSilenceDurationMs) {
    mutableStateOf(currentSettings.vadSilenceDurationMs)
  }
  var vadAllowInterruption by remember(currentSettings.vadAllowInterruption) {
    mutableStateOf(currentSettings.vadAllowInterruption)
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

      // 2. API Version & Live Model Probe
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = stringResource(R.string.settings_api_version_label),
          style = MaterialTheme.typography.labelMedium,
          color = ArcCyan,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          JarvisSettings.API_VERSIONS.forEach { ver ->
            val selected = apiVersion == ver
            FilterChip(
              selected = selected,
              onClick = { apiVersion = ver },
              label = {
                Text(
                  text = ver,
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
              modifier = Modifier.testTag("api_version_chip_$ver"),
            )
          }

          Spacer(modifier = Modifier.weight(1f))

          OutlinedButton(
            onClick = { onProbeModels(apiKey, apiVersion) },
            enabled = !isProbingModels && apiKey.isNotBlank(),
            border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.6f)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.testTag("test_models_button"),
          ) {
            if (isProbingModels) {
              CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = ArcCyan,
              )
            } else {
              Icon(
                imageVector = Icons.Rounded.NetworkCheck,
                contentDescription = null,
                tint = ArcCyan,
                modifier = Modifier.size(18.dp),
              )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = stringResource(R.string.action_check_live_models),
              style = MaterialTheme.typography.labelMedium,
              color = ArcCyan,
            )
          }
        }

        if (discoveredLiveModels.isNotEmpty()) {
          Text(
            text = stringResource(R.string.settings_discovered_models_hint),
            style = MaterialTheme.typography.labelSmall,
            color = LiveEmerald,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            discoveredLiveModels.forEach { discovered ->
              val selected = modelId == discovered
              FilterChip(
                selected = selected,
                onClick = { modelId = discovered },
                label = {
                  Text(
                    text = discovered.substringAfterLast("/"),
                    style = MaterialTheme.typography.labelSmall,
                  )
                },
                colors = FilterChipDefaults.filterChipColors(
                  containerColor = ObsidianCard,
                  labelColor = LiveEmerald,
                  selectedContainerColor = LiveEmerald.copy(alpha = 0.2f),
                  selectedLabelColor = LiveEmerald,
                ),
                border = FilterChipDefaults.filterChipBorder(
                  enabled = true,
                  selected = selected,
                  borderColor = LiveEmerald.copy(alpha = 0.4f),
                  selectedBorderColor = LiveEmerald,
                ),
              )
            }
          }
        }

        if (!modelProbeRawOutput.isNullOrBlank()) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = ObsidianCard,
            border = BorderStroke(1.dp, SlateBorder),
            modifier = Modifier.fillMaxWidth(),
          ) {
            SelectionContainer {
              Text(
                text = modelProbeRawOutput,
                style = MaterialTheme.typography.labelSmall,
                color = MistGray,
                modifier = Modifier.padding(10.dp),
              )
            }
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

      // 4. Voice Selector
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

      // 5. VAD (Voice Activity Detection) Setup
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = stringResource(R.string.settings_vad_label),
          style = MaterialTheme.typography.labelMedium,
          color = ArcCyan,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          VadSensitivity.entries.forEach { option ->
            val selected = vadSensitivity == option
            FilterChip(
              selected = selected,
              onClick = { vadSensitivity = option },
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
              modifier = Modifier.testTag("vad_sensitivity_${option.name.lowercase()}"),
            )
          }
        }
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = stringResource(R.string.settings_vad_silence_label),
            style = MaterialTheme.typography.labelSmall,
            color = MistGray,
          )
          JarvisSettings.SILENCE_DURATIONS_MS.forEach { ms ->
            val selected = vadSilenceDurationMs == ms
            FilterChip(
              selected = selected,
              onClick = { vadSilenceDurationMs = ms },
              label = {
                Text(
                  text = "${ms}ms",
                  style = MaterialTheme.typography.labelSmall,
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
            )
          }
        }
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = ObsidianCard,
          border = BorderStroke(1.dp, SlateBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(R.string.settings_vad_interrupt_label),
                style = MaterialTheme.typography.titleMedium,
                color = IceWhite,
              )
              Text(
                text = stringResource(R.string.settings_vad_interrupt_helper),
                style = MaterialTheme.typography.labelSmall,
                color = MistGray,
              )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Switch(
              checked = vadAllowInterruption,
              onCheckedChange = { vadAllowInterruption = it },
              colors = SwitchDefaults.colors(
                checkedThumbColor = VoidBlack,
                checkedTrackColor = ArcCyan,
                uncheckedThumbColor = MistGray,
                uncheckedTrackColor = ObsidianElevated,
              ),
              modifier = Modifier.testTag("vad_interrupt_toggle"),
            )
          }
        }
      }

      // 6. Echo Guard Toggle
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = ObsidianCard,
        border = BorderStroke(1.dp, SlateBorder),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(R.string.settings_echo_guard_label),
              style = MaterialTheme.typography.titleMedium,
              color = IceWhite,
            )
            Text(
              text = stringResource(R.string.settings_echo_guard_helper),
              style = MaterialTheme.typography.labelSmall,
              color = MistGray,
            )
          }
          Spacer(modifier = Modifier.width(12.dp))
          Switch(
            checked = echoGuardEnabled,
            onCheckedChange = { echoGuardEnabled = it },
            colors = SwitchDefaults.colors(
              checkedThumbColor = VoidBlack,
              checkedTrackColor = ArcCyan,
              uncheckedThumbColor = MistGray,
              uncheckedTrackColor = ObsidianElevated,
            ),
            modifier = Modifier.testTag("echo_guard_toggle"),
          )
        }
      }

      // 6. Show Raw Errors Toggle
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = ObsidianCard,
        border = BorderStroke(1.dp, SlateBorder),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(R.string.settings_raw_error_label),
              style = MaterialTheme.typography.titleMedium,
              color = IceWhite,
            )
            Text(
              text = stringResource(R.string.settings_raw_error_helper),
              style = MaterialTheme.typography.labelSmall,
              color = MistGray,
            )
          }
          Spacer(modifier = Modifier.width(12.dp))
          Switch(
            checked = showRawErrors,
            onCheckedChange = { showRawErrors = it },
            colors = SwitchDefaults.colors(
              checkedThumbColor = VoidBlack,
              checkedTrackColor = ArcCyan,
              uncheckedThumbColor = MistGray,
              uncheckedTrackColor = ObsidianElevated,
            ),
            modifier = Modifier.testTag("raw_error_toggle"),
          )
        }
      }

      // 6b. WhatsApp Auto-Send Accessibility Shortcut
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = ObsidianCard,
        border = BorderStroke(
          1.dp,
          if (isAccessibilityEnabled) LiveEmerald.copy(alpha = 0.45f) else SlateBorder,
        ),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Rounded.AccessibilityNew,
              contentDescription = null,
              tint = if (isAccessibilityEnabled) LiveEmerald else ArcCyan,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(R.string.settings_accessibility_label),
                style = MaterialTheme.typography.labelMedium,
                color = if (isAccessibilityEnabled) LiveEmerald else ArcCyan,
              )
              Text(
                text = stringResource(
                  if (isAccessibilityEnabled) {
                    R.string.settings_accessibility_enabled
                  } else {
                    R.string.settings_accessibility_disabled
                  },
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MistGray,
              )
            }
          }
          OutlinedButton(
            onClick = onOpenAccessibilitySettings,
            border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.7f)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("accessibility_settings_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.AccessibilityNew,
              contentDescription = null,
              tint = ArcCyan,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = stringResource(R.string.settings_accessibility_button),
              style = MaterialTheme.typography.labelLarge,
              color = ArcCyan,
            )
          }
        }
      }

      // 7. Pika Persona Instruction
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
          onClick = {
            onSave(
              apiKey,
              voiceName,
              modelId,
              apiVersion,
              systemPrompt,
              showRawErrors,
              echoGuardEnabled,
              vadSensitivity,
              vadSilenceDurationMs,
              vadAllowInterruption,
            )
          },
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
