package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.InstalledVoiceInfo
import com.example.audio.ReaderState
import com.example.audio.SelfHostedTtsClient
import com.example.audio.SelfHostedTtsConfig
import com.example.audio.SelfHostedTtsResult
import com.example.audio.TtsBackendMode
import com.example.audio.TtsServerPreset
import com.example.audio.VoiceProfile
import com.example.audio.VoiceScriptParser
import com.example.ui.theme.AuraCyanBright
import com.example.ui.theme.AuraGlassBorder
import com.example.ui.theme.LocalIsDarkTheme
import java.util.Locale
import kotlinx.coroutines.launch

private const val DEFAULT_SCRIPT_SAMPLE =
  "Cole: Good morning! Here is your quick Voice Studio check. [pause:600]\n" +
    "Alex: Nice, can we adjust speed and speaker voices separately? [pause:450]\n" +
    "Cole: Yes—each speaker maps to its own profile, and pause tags add real silence."

@Composable
fun VoiceStudioScreen(
  profiles: List<VoiceProfile>,
  defaultProfileId: String,
  installedVoices: List<InstalledVoiceInfo>,
  serverConfig: SelfHostedTtsConfig,
  readerState: ReaderState,
  onWarmUpVoices: () -> Unit,
  onSelectDefaultProfile: (String) -> Unit,
  onSaveProfile: (VoiceProfile) -> Unit,
  onDeleteProfile: (String) -> Unit,
  onPreviewProfile: (VoiceProfile) -> Unit,
  onPlayScript: (String, Map<String, String>) -> Unit,
  onStopPlayback: () -> Unit,
  onExportWav: (String, String, VoiceProfile, (Result<String>) -> Unit) -> Unit,
  onSaveServerConfig: (SelfHostedTtsConfig) -> Unit,
  aiVoiceVolume: Float = 0.85f,
  isAiVoiceMuted: Boolean = false,
  onVolumeChange: (Float) -> Unit = {},
  onToggleMute: () -> Unit = {},
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  LaunchedEffect(Unit) { onWarmUpVoices() }

  var editingProfile by remember { mutableStateOf<VoiceProfile?>(null) }
  var showProfileEditor by remember { mutableStateOf(false) }

  var scriptText by remember { mutableStateOf(DEFAULT_SCRIPT_SAMPLE) }
  val detectedSpeakers = remember(scriptText) { VoiceScriptParser.extractSpeakers(scriptText) }
  val speakerMappings = remember { mutableStateMapOf<String, String>() }
  var exportStatus by remember { mutableStateOf<String?>(null) }
  var isExporting by remember { mutableStateOf(false) }

  var draftUrl by remember(serverConfig.serverUrl) { mutableStateOf(serverConfig.serverUrl) }
  var draftPreset by remember(serverConfig.preset) { mutableStateOf(serverConfig.preset) }
  var draftMode by remember(serverConfig.backendMode) { mutableStateOf(serverConfig.backendMode) }
  var draftSpeaker by remember(serverConfig.speakerId) { mutableStateOf(serverConfig.speakerId) }
  var draftLang by remember(serverConfig.languageCode) { mutableStateOf(serverConfig.languageCode) }
  var draftModel by remember(serverConfig.modelName) { mutableStateOf(serverConfig.modelName) }
  var draftApiKey by remember(serverConfig.apiKey) { mutableStateOf(serverConfig.apiKey) }
  var serverStatus by remember { mutableStateOf<String?>(null) }
  var isTestingServer by remember { mutableStateOf(false) }

  val activeDefault =
    remember(profiles, defaultProfileId) {
      profiles.firstOrNull { it.id == defaultProfileId } ?: profiles.first()
    }

  val isDark = LocalIsDarkTheme.current
  val cardColor = if (isDark) Color(0xB8111738) else MaterialTheme.colorScheme.surfaceContainerLow
  val cardBorder = if (isDark) AuraGlassBorder else MaterialTheme.colorScheme.outlineVariant

  Box(
    modifier = Modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 760.dp).fillMaxSize().testTag("voice_studio_list"),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // 0. AI Voice Volume Card
      item {
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("ai_voice_volume_card"),
          shape = RoundedCornerShape(20.dp),
          color = cardColor,
          border = BorderStroke(1.dp, cardBorder),
        ) {
          val volIcon =
            when {
              isAiVoiceMuted || aiVoiceVolume <= 0.001f -> Icons.AutoMirrored.Rounded.VolumeOff
              aiVoiceVolume < 0.5f -> Icons.AutoMirrored.Rounded.VolumeDown
              else -> Icons.AutoMirrored.Rounded.VolumeUp
            }
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  imageVector = volIcon,
                  contentDescription = null,
                  tint = AuraCyanBright,
                  modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("AI Voice Volume", style = MaterialTheme.typography.titleMedium)
              }
              AuraStatusPill(
                text = if (isAiVoiceMuted) "Muted" else "${(aiVoiceVolume * 100).toInt()}%",
                isActive = !isAiVoiceMuted && aiVoiceVolume > 0f,
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              IconButton(
                onClick = onToggleMute,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("voice_studio_mute_button"),
              ) {
                Icon(
                  imageVector = volIcon,
                  contentDescription = if (isAiVoiceMuted) "Unmute AI voice" else "Mute AI voice",
                  tint = AuraCyanBright,
                )
              }
              Slider(
                value = if (isAiVoiceMuted) 0f else aiVoiceVolume.coerceIn(0f, 1f),
                onValueChange = onVolumeChange,
                valueRange = 0f..1f,
                modifier = Modifier.weight(1f).testTag("voice_studio_volume_slider"),
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              listOf("Mute" to 0f, "Low (35%)" to 0.35f, "Medium (70%)" to 0.70f, "High (100%)" to 1f).forEach { (label, level) ->
                val selected =
                  if (level == 0f) isAiVoiceMuted
                  else !isAiVoiceMuted && kotlin.math.abs(aiVoiceVolume - level) < 0.06f
                FilterChip(
                  selected = selected,
                  onClick = { onVolumeChange(level) },
                  label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                )
              }
              OutlinedButton(
                onClick = { onPreviewProfile(activeDefault) },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("test_volume_button"),
              ) {
                Text("Test")
              }
            }
          }
        }
      }

      // 1. Voice Profiles & Design Card
      item {
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("voice_profiles_card"),
          shape = RoundedCornerShape(20.dp),
          color = cardColor,
          border = BorderStroke(1.dp, cardBorder),
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                  imageVector = Icons.Rounded.RecordVoiceOver,
                  contentDescription = null,
                  tint = AuraCyanBright,
                  modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Voice Profiles", style = MaterialTheme.typography.titleMedium)
              }
              OutlinedButton(
                onClick = {
                  editingProfile = null
                  showProfileEditor = true
                },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("new_voice_profile_button"),
              ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("New")
              }
            }

            Text(
              text = "Local-first voice design using ${installedVoices.size.takeIf { it > 0 } ?: "your"} installed device voices—free forever, zero subscription.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            profiles.forEach { profile ->
              val isDefault = profile.id == activeDefault.id
              Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color =
                  if (isDefault) MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.35f else 0.7f)
                  else if (isDark) Color(0x660A0F29) else MaterialTheme.colorScheme.surface,
                border =
                  BorderStroke(
                    1.dp,
                    if (isDefault) MaterialTheme.colorScheme.primary else cardBorder.copy(alpha = 0.7f),
                  ),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = profile.name,
                      style = MaterialTheme.typography.titleSmall,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text =
                        "${profile.styleTag} • ${profile.localeTag} • " +
                          String.format(Locale.US, "%.2fx", profile.speechRate) +
                          " • pitch " +
                          String.format(Locale.US, "%.2f", profile.pitch),
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                      onClick = { onPreviewProfile(profile) },
                      modifier = Modifier.minimumInteractiveComponentSize().testTag("preview_voice_${profile.id}"),
                    ) {
                      Icon(
                        Icons.Rounded.PlayArrow,
                        contentDescription = "Preview ${profile.name}",
                        tint = AuraCyanBright,
                      )
                    }
                    IconButton(
                      onClick = { onSelectDefaultProfile(profile.id) },
                      modifier = Modifier.minimumInteractiveComponentSize().testTag("select_voice_${profile.id}"),
                    ) {
                      Icon(
                        Icons.Rounded.Check,
                        contentDescription = if (isDefault) "Active default" else "Use as default",
                        tint = if (isDefault) AuraCyanBright else MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                    IconButton(
                      onClick = {
                        editingProfile = profile
                        showProfileEditor = true
                      },
                      modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                      Icon(
                        Icons.Rounded.Edit,
                        contentDescription = "Edit ${profile.name}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                    if (profiles.size > 1) {
                      IconButton(
                        onClick = { onDeleteProfile(profile.id) },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                      ) {
                        Icon(
                          Icons.Rounded.DeleteOutline,
                          contentDescription = "Delete ${profile.name}",
                          tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }

      // 2. Multi-Speaker Script Studio (VibeVoice-style)
      item {
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("script_studio_card"),
          shape = RoundedCornerShape(20.dp),
          color = cardColor,
          border = BorderStroke(1.dp, cardBorder),
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  imageVector = Icons.Rounded.GraphicEq,
                  contentDescription = null,
                  tint = AuraCyanBright,
                  modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Multi-Speaker Script Studio", style = MaterialTheme.typography.titleMedium)
              }
              if (readerState.isActive) {
                AuraStatusPill(
                  text = if (readerState.activeSpeaker.isNotBlank()) readerState.activeSpeaker else readerState.progressLabel,
                  isActive = readerState.isPlaying,
                )
              }
            }

            Text(
              text = "Write up to 4 speakers (Name: line) and insert [pause] or [pause:800] tags for timed silences.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
              value = scriptText,
              onValueChange = { scriptText = it },
              label = { Text("Dialogue Script") },
              minLines = 4,
              maxLines = 8,
              modifier = Modifier.fillMaxWidth().testTag("voice_script_input"),
            )

            if (detectedSpeakers.isNotEmpty()) {
              Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                  text = "Speaker Voices (${detectedSpeakers.size}/${VoiceScriptParser.MAX_SPEAKERS})",
                  style = MaterialTheme.typography.labelMedium,
                  color = AuraCyanBright,
                )
                detectedSpeakers.forEachIndexed { idx, speaker ->
                  val mappedId = speakerMappings[speaker] ?: profiles.getOrElse(idx % profiles.size) { activeDefault }.id
                  val assigned = profiles.firstOrNull { it.id == mappedId } ?: activeDefault
                  Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Text(
                      text = "$speaker:",
                      style = MaterialTheme.typography.labelSmall,
                      color = Color.White,
                      modifier = Modifier.padding(end = 4.dp),
                    )
                    profiles.forEach { p ->
                      FilterChip(
                        selected = assigned.id == p.id,
                        onClick = { speakerMappings[speaker] = p.id },
                        label = { Text(p.name, style = MaterialTheme.typography.labelSmall) },
                      )
                    }
                  }
                }
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Button(
                onClick = {
                  val resolvedMap =
                    detectedSpeakers.mapIndexed { idx, sp ->
                      sp to (speakerMappings[sp] ?: profiles.getOrElse(idx % profiles.size) { activeDefault }.id)
                    }.toMap()
                  onPlayScript(scriptText, resolvedMap)
                },
                enabled = scriptText.isNotBlank(),
                modifier = Modifier.minimumInteractiveComponentSize().testTag("play_script_button"),
              ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Play Script")
              }
              OutlinedButton(
                onClick = onStopPlayback,
                enabled = readerState.isActive,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("stop_script_button"),
              ) {
                Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Stop")
              }
              OutlinedButton(
                onClick = {
                  isExporting = true
                  exportStatus = "Synthesizing WAV…"
                  onExportWav("cole_script", scriptText, activeDefault) { res ->
                    isExporting = false
                    exportStatus = res.getOrElse { it.localizedMessage ?: "Export failed." }
                  }
                },
                enabled = scriptText.isNotBlank() && !isExporting,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("export_wav_button"),
              ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (isExporting) "Saving…" else "Export WAV")
              }
            }

            if (!readerState.errorMessage.isNullOrBlank()) {
              Text(
                text = readerState.errorMessage.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
              )
            }
            if (!exportStatus.isNullOrBlank()) {
              Text(
                text = exportStatus.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = AuraCyanBright,
              )
            }
          }
        }
      }

      // 3. Self-Hosted Neural TTS Engine (Coqui XTTS-v2 / VibeVoice / VoiceStudio)
      item {
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("self_hosted_tts_card"),
          shape = RoundedCornerShape(20.dp),
          color = cardColor,
          border = BorderStroke(1.dp, cardBorder),
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                  imageVector = Icons.Rounded.CloudQueue,
                  contentDescription = null,
                  tint = AuraCyanBright,
                  modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Self-Hosted Neural TTS", style = MaterialTheme.typography.titleMedium)
              }
              AuraStatusPill(
                text =
                  when (draftMode) {
                    TtsBackendMode.DEVICE_ONLY -> "Device"
                    TtsBackendMode.AUTO_PREFER_SERVER -> "Auto"
                    TtsBackendMode.SERVER_ONLY -> "Server"
                  },
                isActive = draftMode != TtsBackendMode.DEVICE_ONLY,
              )
            }

            Text(
              text =
                "Neural zero-shot voice cloning (Coqui XTTS-v2, VibeVoice, VoiceStudio/OmniVoice) runs on your desktop/GPU server. Connect your own endpoint below—otherwise Cole uses fast on-device voices automatically.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              TtsBackendMode.entries.forEach { mode ->
                FilterChip(
                  selected = draftMode == mode,
                  onClick = { draftMode = mode },
                  modifier = Modifier.testTag("tts_mode_${mode.name.lowercase()}"),
                  label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                )
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              TtsServerPreset.entries.forEach { preset ->
                FilterChip(
                  selected = draftPreset == preset,
                  onClick = { draftPreset = preset },
                  label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) },
                )
              }
            }

            Text(
              text = draftPreset.hint,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
              value = draftUrl,
              onValueChange = { draftUrl = it },
              label = { Text("Server Base URL (HTTPS recommended)") },
              placeholder = { Text("https://tts.yourdomain.com") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("tts_server_url_input"),
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedTextField(
                value = draftSpeaker,
                onValueChange = { draftSpeaker = it },
                label = { Text("Speaker / Ref ID") },
                singleLine = true,
                modifier = Modifier.weight(1f),
              )
              OutlinedTextField(
                value = draftLang,
                onValueChange = { draftLang = it },
                label = { Text("Language") },
                placeholder = { Text("en") },
                singleLine = true,
                modifier = Modifier.width(104.dp),
              )
            }

            if (draftPreset == TtsServerPreset.OPENAI_COMPAT) {
              OutlinedTextField(
                value = draftModel,
                onValueChange = { draftModel = it },
                label = { Text("Model ID") },
                placeholder = { Text("tts-1 or vibevoice") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
              )
            }

            OutlinedTextField(
              value = draftApiKey,
              onValueChange = { draftApiKey = it },
              label = { Text("Optional Bearer API Key") },
              singleLine = true,
              visualTransformation = PasswordVisualTransformation(),
              modifier = Modifier.fillMaxWidth(),
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Button(
                onClick = {
                  val validationErr =
                    if (draftMode != TtsBackendMode.DEVICE_ONLY && draftUrl.isNotBlank())
                      SelfHostedTtsClient.validateServerUrl(draftUrl)
                    else null
                  if (validationErr != null) {
                    serverStatus = validationErr
                    return@Button
                  }
                  val updated =
                    SelfHostedTtsConfig(
                      serverUrl = draftUrl.trim(),
                      preset = draftPreset,
                      speakerId = draftSpeaker.trim().ifBlank { "default" },
                      languageCode = draftLang.trim().ifBlank { "en" },
                      modelName = draftModel.trim().ifBlank { "tts-1" },
                      apiKey = draftApiKey.trim(),
                      backendMode = draftMode,
                    )
                  onSaveServerConfig(updated)
                  serverStatus = "Saved Voice Engine settings (${draftMode.label})."
                },
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("save_tts_server_button"),
              ) {
                Text("Save")
              }
              OutlinedButton(
                onClick = {
                  val testCfg =
                    SelfHostedTtsConfig(
                      serverUrl = draftUrl.trim(),
                      preset = draftPreset,
                      speakerId = draftSpeaker.trim().ifBlank { "default" },
                      languageCode = draftLang.trim().ifBlank { "en" },
                      modelName = draftModel.trim().ifBlank { "tts-1" },
                      apiKey = draftApiKey.trim(),
                      backendMode = TtsBackendMode.SERVER_ONLY,
                    )
                  isTestingServer = true
                  serverStatus = "Contacting TTS server…"
                  scope.launch {
                    val result =
                      SelfHostedTtsClient.synthesizeToFile(
                        context = context,
                        config = testCfg,
                        text = "Voice Studio connection test successful.",
                      )
                    isTestingServer = false
                    serverStatus =
                      when (result) {
                        is SelfHostedTtsResult.Success ->
                          "Connected! Received ${result.audioFile.length() / 1024} KB (${result.mimeHint})."
                        is SelfHostedTtsResult.Failure -> "Connection failed: ${result.message}"
                      }
                  }
                },
                enabled = draftUrl.isNotBlank() && !isTestingServer,
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("test_tts_server_button"),
              ) {
                Text(if (isTestingServer) "Testing…" else "Test Server")
              }
            }

            if (!serverStatus.isNullOrBlank()) {
              Text(
                text = serverStatus.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = AuraCyanBright,
              )
            }
          }
        }
      }
    }
  }

  if (showProfileEditor) {
    val existing = editingProfile
    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var styleTag by remember(existing) { mutableStateOf(existing?.styleTag ?: "Custom") }
    var selectedVoiceName by remember(existing) { mutableStateOf(existing?.voiceName.orEmpty()) }
    var selectedLocale by remember(existing) { mutableStateOf(existing?.localeTag ?: "en-US") }
    var rate by remember(existing) { mutableFloatStateOf(existing?.speechRate ?: 1.0f) }
    var pitch by remember(existing) { mutableFloatStateOf(existing?.pitch ?: 1.0f) }
    var offlineOnlyVoices by remember { mutableStateOf(true) }

    val filteredVoices =
      remember(installedVoices, offlineOnlyVoices) {
        val base = if (offlineOnlyVoices) installedVoices.filter { !it.requiresNetwork } else installedVoices
        base.take(24)
      }

    AlertDialog(
      onDismissRequest = { showProfileEditor = false },
      title = { Text(if (existing == null) "Create Voice Profile" else "Edit Voice Profile") },
      text = {
        Column(
          modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Profile Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("voice_profile_name_input"),
          )
          OutlinedTextField(
            value = styleTag,
            onValueChange = { styleTag = it },
            label = { Text("Style / Tone Label") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Column {
            Text(
              text = "Speed: ${String.format(Locale.US, "%.2fx", rate)}",
              style = MaterialTheme.typography.labelMedium,
            )
            Slider(
              value = rate,
              onValueChange = { rate = it },
              valueRange = 0.6f..1.8f,
            )
          }
          Column {
            Text(
              text = "Pitch: ${String.format(Locale.US, "%.2f", pitch)}",
              style = MaterialTheme.typography.labelMedium,
            )
            Slider(
              value = pitch,
              onValueChange = { pitch = it },
              valueRange = 0.6f..1.6f,
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
              selected = offlineOnlyVoices,
              onClick = { offlineOnlyVoices = true },
              label = { Text("Offline Voices", style = MaterialTheme.typography.labelSmall) },
            )
            FilterChip(
              selected = !offlineOnlyVoices,
              onClick = { offlineOnlyVoices = false },
              label = { Text("All Voices", style = MaterialTheme.typography.labelSmall) },
            )
          }
          if (filteredVoices.isNotEmpty()) {
            Text("Device Voice", style = MaterialTheme.typography.labelMedium)
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              FilterChip(
                selected = selectedVoiceName.isBlank(),
                onClick = { selectedVoiceName = "" },
                label = { Text("System Default", style = MaterialTheme.typography.labelSmall) },
              )
              filteredVoices.forEach { v ->
                FilterChip(
                  selected = selectedVoiceName == v.name,
                  onClick = {
                    selectedVoiceName = v.name
                    selectedLocale = v.localeTag
                  },
                  label = {
                    Text(
                      text = v.displayName.take(26),
                      style = MaterialTheme.typography.labelSmall,
                      maxLines = 1,
                    )
                  },
                )
              }
            }
          }
        }
      },
      confirmButton = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          TextButton(
            onClick = {
              val preview =
                VoiceProfile(
                  id = existing?.id ?: "preview_temp",
                  name = name.ifBlank { "Preview" },
                  voiceName = selectedVoiceName,
                  localeTag = selectedLocale,
                  speechRate = rate,
                  pitch = pitch,
                  styleTag = styleTag.ifBlank { "Custom" },
                )
              onPreviewProfile(preview)
            }
          ) {
            Text("Test")
          }
          Button(
            onClick = {
              val saved =
                if (existing != null) {
                  existing.copy(
                    name = name.trim(),
                    voiceName = selectedVoiceName,
                    localeTag = selectedLocale,
                    speechRate = rate,
                    pitch = pitch,
                    styleTag = styleTag.trim().ifBlank { "Custom" },
                  )
                } else {
                  VoiceProfile(
                    name = name.trim(),
                    voiceName = selectedVoiceName,
                    localeTag = selectedLocale,
                    speechRate = rate,
                    pitch = pitch,
                    styleTag = styleTag.trim().ifBlank { "Custom" },
                  )
                }
              onSaveProfile(saved)
              showProfileEditor = false
            },
            enabled = name.isNotBlank(),
            modifier = Modifier.testTag("save_voice_profile_button"),
          ) {
            Text("Save")
          }
        }
      },
      dismissButton = {
        TextButton(onClick = { showProfileEditor = false }) { Text("Cancel") }
      },
    )
  }
}
