package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.JarvisSettings
import com.example.data.VadSensitivity
import com.example.memory.MemoryEntry
import com.example.ui.theme.Theme

/**
 * Masks all characters with '•' except the final 4 characters so the user
 * can identify which API key is saved without exposing the secret.
 */
private class Last4VisibleVisualTransformation : VisualTransformation {
  override fun filter(text: AnnotatedString): TransformedText {
    val raw = text.text
    val masked = if (raw.length <= 4) {
      "•".repeat(raw.length)
    } else {
      "•".repeat(raw.length - 4) + raw.takeLast(4)
    }
    return TransformedText(AnnotatedString(masked), OffsetMapping.Identity)
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsSheet(
  currentSettings: JarvisSettings,
  noticeMessage: String?,
  isProbingModels: Boolean,
  discoveredLiveModels: List<String>,
  modelProbeRawOutput: String?,
  isAccessibilityEnabled: Boolean,
  hasRawError: Boolean,
  onOpenAccessibilitySettings: () -> Unit,
  onOpenLogs: () -> Unit,
  memories: List<MemoryEntry>,
  onDeleteMemory: (MemoryEntry) -> Unit,
  onProbeModels: (apiKey: String, apiVersion: String) -> Unit,
  onDismiss: () -> Unit,
  onSave: (
    assistantName: String,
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
  BackHandler(onBack = onDismiss)

  var assistantName by remember(currentSettings.assistantName) {
    mutableStateOf(currentSettings.assistantName)
  }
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
  var showMemoriesList by remember { mutableStateOf(false) }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Theme.hudBg)
      .windowInsetsPadding(WindowInsets.safeDrawing)
      .imePadding(),
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      // Full-screen HUD top navigation bar
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = onDismiss,
          colors = IconButtonDefaults.iconButtonColors(
            containerColor = Theme.hudCard,
            contentColor = Theme.hudCyan,
          ),
          modifier = Modifier
            .size(48.dp)
            .testTag("settings_back_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = stringResource(R.string.back_button_cd),
          )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
          text = stringResource(R.string.settings_title),
          style = MaterialTheme.typography.headlineSmall.copy(letterSpacing = 2.sp),
          color = Theme.hudTextPrimary,
          modifier = Modifier.weight(1f),
        )
        Button(
          onClick = {
            onSave(
              assistantName,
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
            containerColor = Theme.hudCyan,
            contentColor = Theme.hudBg,
          ),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.height(44.dp),
        ) {
          Text(
            text = stringResource(R.string.action_save),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
          )
        }
      }

      Column(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        if (!noticeMessage.isNullOrBlank()) {
          Surface(
            shape = RoundedCornerShape(Theme.hudCardCorner),
            color = Theme.hudAmber.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, Theme.hudAmber.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = noticeMessage,
              style = MaterialTheme.typography.bodyMedium,
              color = Theme.hudAmber,
              modifier = Modifier.padding(14.dp),
            )
          }
        }

        // 1. Assistant Name Card
        HudSettingsCard {
          Text(
            text = stringResource(R.string.settings_assistant_name_label),
            style = MaterialTheme.typography.labelMedium,
            color = Theme.hudCyan,
          )
          OutlinedTextField(
            value = assistantName,
            onValueChange = { assistantName = it },
            placeholder = {
              Text(
                text = stringResource(R.string.settings_assistant_name_hint),
                color = Theme.hudTextSlate,
              )
            },
            leadingIcon = {
              Icon(
                imageVector = Icons.Rounded.Badge,
                contentDescription = null,
                tint = Theme.hudCyan,
              )
            },
            singleLine = true,
            shape = RoundedCornerShape(Theme.hudInputCorner),
            colors = hudFieldColors(),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("assistant_name_input"),
          )
          HelperLine(stringResource(R.string.settings_assistant_name_helper))
        }

        // 2. Gemini API Key Card (masked showing only last 4 chars when hidden)
        HudSettingsCard {
          Text(
            text = stringResource(R.string.settings_api_key_label),
            style = MaterialTheme.typography.labelMedium,
            color = Theme.hudCyan,
          )
          OutlinedTextField(
            value = apiKey,
            onValueChange = { apiKey = it },
            placeholder = {
              Text(
                text = stringResource(R.string.settings_api_key_hint),
                color = Theme.hudTextSlate,
              )
            },
            leadingIcon = {
              Icon(
                imageVector = Icons.Rounded.Key,
                contentDescription = null,
                tint = Theme.hudCyan,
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
                  tint = Theme.hudTextSlate,
                )
              }
            },
            visualTransformation = if (showApiKey) {
              VisualTransformation.None
            } else {
              Last4VisibleVisualTransformation()
            },
            singleLine = true,
            shape = RoundedCornerShape(Theme.hudInputCorner),
            colors = hudFieldColors(),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("api_key_input"),
          )
          HelperLine(stringResource(R.string.settings_api_key_helper))
        }

        // 3. Voice Selector Card
        HudSettingsCard {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Rounded.RecordVoiceOver,
              contentDescription = null,
              tint = Theme.hudCyan,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = stringResource(R.string.settings_voice_label),
              style = MaterialTheme.typography.labelMedium,
              color = Theme.hudCyan,
            )
          }
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            JarvisSettings.VOICE_OPTIONS.forEach { option ->
              val selected = voiceName.equals(option.name, ignoreCase = true)
              Surface(
                shape = RoundedCornerShape(Theme.hudChipCorner),
                color = if (selected) Theme.hudCyan.copy(alpha = 0.16f) else Theme.hudElevated,
                border = BorderStroke(
                  width = 1.dp,
                  color = if (selected) Theme.hudCyan else Theme.hudBorder,
                ),
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(Theme.hudChipCorner))
                  .clickable { voiceName = option.name }
                  .testTag("voice_chip_${option.name.lowercase()}"),
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                      text = option.name,
                      style = MaterialTheme.typography.titleSmall,
                      color = if (selected) Theme.hudCyan else Theme.hudTextPrimary,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                      text = option.styleTag,
                      style = MaterialTheme.typography.labelSmall,
                      color = Theme.hudTextSlate,
                    )
                  }
                  if (selected) {
                    Icon(
                      imageVector = Icons.Rounded.CheckCircle,
                      contentDescription = null,
                      tint = Theme.hudCyan,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                }
              }
            }
          }
          HelperLine(stringResource(R.string.settings_voice_helper))
        }

        // 4. API Version & Live Model Probe Card
        HudSettingsCard {
          Text(
            text = stringResource(R.string.settings_api_version_label),
            style = MaterialTheme.typography.labelMedium,
            color = Theme.hudCyan,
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
                colors = hudChipColors(),
                border = hudChipBorder(selected),
                modifier = Modifier.testTag("api_version_chip_$ver"),
              )
            }

            Spacer(modifier = Modifier.weight(1f))

            OutlinedButton(
              onClick = { onProbeModels(apiKey, apiVersion) },
              enabled = !isProbingModels && apiKey.isNotBlank(),
              border = BorderStroke(1.dp, Theme.hudBlue.copy(alpha = 0.7f)),
              shape = RoundedCornerShape(Theme.hudChipCorner),
              modifier = Modifier.testTag("test_models_button"),
            ) {
              if (isProbingModels) {
                CircularProgressIndicator(
                  modifier = Modifier.size(16.dp),
                  strokeWidth = 2.dp,
                  color = Theme.hudCyan,
                )
              } else {
                Icon(
                  imageVector = Icons.Rounded.NetworkCheck,
                  contentDescription = null,
                  tint = Theme.hudCyan,
                  modifier = Modifier.size(18.dp),
                )
              }
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = stringResource(R.string.action_check_live_models),
                style = MaterialTheme.typography.labelMedium,
                color = Theme.hudCyan,
              )
            }
          }

          if (discoveredLiveModels.isNotEmpty()) {
            Text(
              text = stringResource(R.string.settings_discovered_models_hint),
              style = MaterialTheme.typography.labelSmall,
              color = Theme.hudEmerald,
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
                    containerColor = Theme.hudElevated,
                    labelColor = Theme.hudEmerald,
                    selectedContainerColor = Theme.hudEmerald.copy(alpha = 0.2f),
                    selectedLabelColor = Theme.hudEmerald,
                  ),
                  border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = selected,
                    borderColor = Theme.hudEmerald.copy(alpha = 0.4f),
                    selectedBorderColor = Theme.hudEmerald,
                  ),
                )
              }
            }
          }

          if (!modelProbeRawOutput.isNullOrBlank()) {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = Theme.hudBg,
              border = BorderStroke(1.dp, Theme.hudBorder),
              modifier = Modifier.fillMaxWidth(),
            ) {
              SelectionContainer {
                Text(
                  text = modelProbeRawOutput,
                  style = MaterialTheme.typography.labelSmall,
                  color = Theme.hudTextSlate,
                  modifier = Modifier.padding(10.dp),
                )
              }
            }
          }
          HelperLine(stringResource(R.string.settings_api_version_helper))
        }

        // 5. Gemini Live Model Card
        HudSettingsCard {
          Text(
            text = stringResource(R.string.settings_model_label),
            style = MaterialTheme.typography.labelMedium,
            color = Theme.hudCyan,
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
                colors = hudChipColors(),
                border = hudChipBorder(selected),
                modifier = Modifier.testTag("model_chip_${option.id.substringAfterLast("/")}"),
              )
            }
          }
          OutlinedTextField(
            value = modelId,
            onValueChange = { modelId = it },
            singleLine = true,
            shape = RoundedCornerShape(Theme.hudInputCorner),
            colors = hudFieldColors(),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("model_id_input"),
          )
          HelperLine(stringResource(R.string.settings_model_helper))
        }

        // 6. VAD & Audio Card
        HudSettingsCard {
          Text(
            text = stringResource(R.string.settings_vad_label),
            style = MaterialTheme.typography.labelMedium,
            color = Theme.hudCyan,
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
                colors = hudChipColors(),
                border = hudChipBorder(selected),
                modifier = Modifier.testTag("vad_sensitivity_${option.name.lowercase()}"),
              )
            }
          }
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = stringResource(R.string.settings_vad_silence_label),
              style = MaterialTheme.typography.labelSmall,
              color = Theme.hudTextSlate,
              modifier = Modifier.align(Alignment.CenterVertically),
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
                colors = hudChipColors(),
                border = hudChipBorder(selected),
              )
            }
          }
          HelperLine(stringResource(R.string.settings_vad_helper))
        }

        // 7. Audio & Diagnostics Switches (each with 1-line helper)
        HudSwitchCard(
          title = stringResource(R.string.settings_vad_interrupt_label),
          helper = stringResource(R.string.settings_vad_interrupt_helper),
          checked = vadAllowInterruption,
          onCheckedChange = { vadAllowInterruption = it },
          testTagName = "vad_interrupt_toggle",
        )

        HudSwitchCard(
          title = stringResource(R.string.settings_echo_guard_label),
          helper = stringResource(R.string.settings_echo_guard_helper),
          checked = echoGuardEnabled,
          onCheckedChange = { echoGuardEnabled = it },
          testTagName = "echo_guard_toggle",
        )

        HudSwitchCard(
          title = stringResource(R.string.settings_raw_error_label),
          helper = stringResource(R.string.settings_raw_error_helper),
          checked = showRawErrors,
          onCheckedChange = { showRawErrors = it },
          testTagName = "raw_error_toggle",
        )

        // 8. Accessibility Card (shows ON/OFF state + button + 1-line helper)
        HudSettingsCard(
          borderColor = if (isAccessibilityEnabled) Theme.hudEmerald.copy(alpha = 0.55f) else Theme.hudBorder,
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Rounded.AccessibilityNew,
                contentDescription = null,
                tint = if (isAccessibilityEnabled) Theme.hudEmerald else Theme.hudCyan,
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = stringResource(R.string.settings_accessibility_label),
                style = MaterialTheme.typography.labelMedium,
                color = Theme.hudCyan,
              )
            }
            Surface(
              shape = CircleShape,
              color = if (isAccessibilityEnabled) {
                Theme.hudEmerald.copy(alpha = 0.16f)
              } else {
                Theme.hudError.copy(alpha = 0.16f)
              },
              border = BorderStroke(
                width = 1.dp,
                color = if (isAccessibilityEnabled) Theme.hudEmerald else Theme.hudError,
              ),
            ) {
              Text(
                text = if (isAccessibilityEnabled) "ON" else "OFF",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = if (isAccessibilityEnabled) Theme.hudEmerald else Theme.hudError,
                modifier = Modifier
                  .padding(horizontal = 10.dp, vertical = 4.dp)
                  .testTag("accessibility_status_badge"),
              )
            }
          }
          OutlinedButton(
            onClick = onOpenAccessibilitySettings,
            border = BorderStroke(1.dp, Theme.hudCyan.copy(alpha = 0.7f)),
            shape = RoundedCornerShape(Theme.hudChipCorner),
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("accessibility_settings_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.AccessibilityNew,
              contentDescription = null,
              tint = Theme.hudCyan,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = stringResource(R.string.settings_accessibility_button),
              style = MaterialTheme.typography.labelLarge,
              color = Theme.hudCyan,
            )
          }
          HelperLine(
            stringResource(
              if (isAccessibilityEnabled) {
                R.string.settings_accessibility_enabled
              } else {
                R.string.settings_accessibility_disabled
              },
            ),
          )
        }

        // 9. Yaadein (Memories) Card
        HudSettingsCard {
          Text(
            text = stringResource(R.string.settings_memories_label),
            style = MaterialTheme.typography.labelMedium,
            color = Theme.hudCyan,
          )
          OutlinedButton(
            onClick = { showMemoriesList = !showMemoriesList },
            border = BorderStroke(1.dp, Theme.hudBlue.copy(alpha = 0.75f)),
            shape = RoundedCornerShape(Theme.hudChipCorner),
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("yaadein_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Psychology,
              contentDescription = null,
              tint = Theme.hudCyan,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "${stringResource(R.string.settings_memories_button)} (${memories.size})",
              style = MaterialTheme.typography.labelLarge,
              color = Theme.hudCyan,
            )
          }

          if (showMemoriesList) {
            if (memories.isEmpty()) {
              Text(
                text = stringResource(R.string.settings_memories_empty),
                style = MaterialTheme.typography.labelSmall,
                color = Theme.hudTextSlate,
              )
            } else {
              Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                memories.forEachIndexed { index, entry ->
                  Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Theme.hudElevated,
                    border = BorderStroke(1.dp, Theme.hudBorder),
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Row(
                      modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = entry.text,
                          style = MaterialTheme.typography.bodyMedium,
                          color = Theme.hudTextPrimary,
                        )
                        if (entry.time.isNotBlank()) {
                          Text(
                            text = entry.time,
                            style = MaterialTheme.typography.labelSmall,
                            color = Theme.hudTextSlate,
                          )
                        }
                      }
                      IconButton(
                        onClick = { onDeleteMemory(entry) },
                        modifier = Modifier
                          .size(48.dp)
                          .testTag("delete_memory_button_$index"),
                      ) {
                        Icon(
                          imageVector = Icons.Rounded.DeleteOutline,
                          contentDescription = stringResource(R.string.delete_memory_cd),
                          tint = Theme.hudError,
                        )
                      }
                    }
                  }
                }
              }
            }
          }
          HelperLine(stringResource(R.string.settings_memories_helper))
        }

        // 10. Logs Card (opens RawErrorLogSheet)
        HudSettingsCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = stringResource(R.string.settings_logs_label),
              style = MaterialTheme.typography.labelMedium,
              color = Theme.hudCyan,
            )
            if (hasRawError) {
              Box(
                modifier = Modifier
                  .size(10.dp)
                  .clip(CircleShape)
                  .background(Theme.hudError),
              )
            }
          }
          OutlinedButton(
            onClick = onOpenLogs,
            border = BorderStroke(1.dp, Theme.hudBlue.copy(alpha = 0.75f)),
            shape = RoundedCornerShape(Theme.hudChipCorner),
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("raw_logs_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Terminal,
              contentDescription = null,
              tint = if (hasRawError) Theme.hudError else Theme.hudCyan,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = stringResource(R.string.settings_logs_button),
              style = MaterialTheme.typography.labelLarge,
              color = if (hasRawError) Theme.hudError else Theme.hudCyan,
            )
          }
          HelperLine(stringResource(R.string.settings_logs_helper))
        }

        // 11. System Prompt Card
        HudSettingsCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = stringResource(R.string.settings_persona_label),
              style = MaterialTheme.typography.labelMedium,
              color = Theme.hudCyan,
            )
            TextButton(
              onClick = { systemPrompt = JarvisSettings.DEFAULT_SYSTEM_PROMPT },
            ) {
              Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = null,
                tint = Theme.hudTextSlate,
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text(
                text = stringResource(R.string.settings_reset_persona),
                style = MaterialTheme.typography.labelSmall,
                color = Theme.hudTextSlate,
              )
            }
          }
          OutlinedTextField(
            value = systemPrompt,
            onValueChange = { systemPrompt = it },
            minLines = 3,
            maxLines = 5,
            shape = RoundedCornerShape(Theme.hudInputCorner),
            colors = hudFieldColors(),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("system_prompt_input"),
          )
          HelperLine(stringResource(R.string.settings_persona_helper))
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Bottom Cancel / Save buttons
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          OutlinedButton(
            onClick = onDismiss,
            border = BorderStroke(1.dp, Theme.hudBorder),
            shape = RoundedCornerShape(Theme.hudInputCorner),
            modifier = Modifier
              .weight(1f)
              .height(50.dp),
          ) {
            Text(text = stringResource(R.string.action_cancel), color = Theme.hudTextSlate)
          }
          Button(
            onClick = {
              onSave(
                assistantName,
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
              containerColor = Theme.hudCyan,
              contentColor = Theme.hudBg,
            ),
            shape = RoundedCornerShape(Theme.hudInputCorner),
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
}

@Composable
private fun HudSettingsCard(
  borderColor: androidx.compose.ui.graphics.Color = Theme.hudBorder,
  content: @Composable () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(Theme.hudCardCorner),
    color = Theme.hudCard,
    border = BorderStroke(1.dp, borderColor),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      content()
    }
  }
}

@Composable
private fun HudSwitchCard(
  title: String,
  helper: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  testTagName: String,
) {
  HudSettingsCard {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = Theme.hudTextPrimary,
        modifier = Modifier.weight(1f),
      )
      Spacer(modifier = Modifier.width(12.dp))
      Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = SwitchDefaults.colors(
          checkedThumbColor = Theme.hudBg,
          checkedTrackColor = Theme.hudCyan,
          uncheckedThumbColor = Theme.hudTextSlate,
          uncheckedTrackColor = Theme.hudElevated,
        ),
        modifier = Modifier.testTag(testTagName),
      )
    }
    HelperLine(helper)
  }
}

@Composable
private fun HelperLine(text: String) {
  Text(
    text = text,
    style = MaterialTheme.typography.labelSmall,
    color = Theme.hudTextSlate,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
  )
}

@Composable
private fun hudFieldColors() = OutlinedTextFieldDefaults.colors(
  focusedBorderColor = Theme.hudCyan,
  unfocusedBorderColor = Theme.hudBorder,
  focusedTextColor = Theme.hudTextPrimary,
  unfocusedTextColor = Theme.hudTextPrimary,
  focusedContainerColor = Theme.hudElevated,
  unfocusedContainerColor = Theme.hudElevated,
  cursorColor = Theme.hudCyan,
)

@Composable
private fun hudChipColors() = FilterChipDefaults.filterChipColors(
  containerColor = Theme.hudElevated,
  labelColor = Theme.hudTextSlate,
  selectedContainerColor = Theme.hudCyan.copy(alpha = 0.20f),
  selectedLabelColor = Theme.hudCyan,
)

@Composable
private fun hudChipBorder(selected: Boolean) = FilterChipDefaults.filterChipBorder(
  enabled = true,
  selected = selected,
  borderColor = Theme.hudBorder,
  selectedBorderColor = Theme.hudCyan,
)
