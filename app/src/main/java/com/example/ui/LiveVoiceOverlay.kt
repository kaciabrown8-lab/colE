package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.actions.ExecutedActionResult
import com.example.audio.LiveVoiceState
import com.example.ui.theme.AuraGlassBorder
import com.example.ui.theme.AuraGlassFill

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiveVoiceOverlay(
  agentName: String,
  voiceState: LiveVoiceState,
  isThinking: Boolean,
  isSpeaking: Boolean,
  lastUserTranscript: String,
  lastAgentReply: String,
  recentActions: List<ExecutedActionResult>,
  autoContinue: Boolean,
  onToggleMic: () -> Unit,
  onInterruptAndListen: () -> Unit,
  onQuickPrompt: (String) -> Unit,
  onClose: () -> Unit,
  aiVoiceVolume: Float = 0.85f,
  isAiVoiceMuted: Boolean = false,
  onVolumeChange: (Float) -> Unit = {},
  onToggleMute: () -> Unit = {},
) {
  val statusText =
    when {
      isSpeaking -> "Speaking…"
      isThinking -> "Thinking…"
      voiceState.isPausedForSpeech -> "Pausing…"
      voiceState.isListening -> "Listening…"
      else -> "Ready"
    }

  AuraAtmosphericBackground(
    modifier = Modifier.fillMaxSize().testTag("live_voice_overlay"),
    showBottomWaves = true,
  ) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      Column(
        modifier =
          Modifier.widthIn(max = 640.dp)
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
      ) {
        // Top Header with Aura Wave Logo + Status Pill
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            AuraWaveLogo(size = 34.dp)
            Column(modifier = Modifier.padding(start = 10.dp)) {
              Text(text = agentName, style = MaterialTheme.typography.titleLarge)
              Text(
                text = "Your Voice AI Assistant",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            AuraStatusPill(
              text = statusText,
              isActive = voiceState.isListening || isSpeaking,
            )
            Surface(
              shape = androidx.compose.foundation.shape.CircleShape,
              color = Color(0xCC0D122C),
              border = BorderStroke(1.dp, AuraGlassBorder),
            ) {
              IconButton(
                onClick = onClose,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("close_live_voice_button"),
              ) {
                Icon(Icons.Rounded.Close, contentDescription = "Close Live conversation")
              }
            }
          }
        }

        // Center Stage: Floating Glass Bubbles + Glowing Waveform Orb
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.fillMaxWidth(),
        ) {
          val topUserText =
            when {
              voiceState.partialTranscript.isNotBlank() -> voiceState.partialTranscript
              lastUserTranscript.isNotBlank() -> lastUserTranscript
              else -> ""
            }
          if (topUserText.isNotBlank()) {
            AuraUserUtterancePill(
              text = topUserText,
              modifier = Modifier.widthIn(max = 500.dp),
            )
            Spacer(modifier = Modifier.height(12.dp))
          }

          val replyText =
            when {
              !voiceState.errorMessage.isNullOrBlank() -> voiceState.errorMessage
              lastAgentReply.isNotBlank() -> lastAgentReply
              else -> "Speak naturally—I'm here to help!"
            }
          AuraAssistantReplyPill(
            text = replyText,
            showCheck = voiceState.errorMessage.isNullOrBlank() && lastAgentReply.isNotBlank(),
            modifier = Modifier.widthIn(max = 520.dp),
          )

          Spacer(modifier = Modifier.height(28.dp))

          AuraVoiceOrb(
            isListening = voiceState.isListening,
            isSpeaking = isSpeaking,
            isThinking = isThinking,
            rmsLevel = voiceState.rmsLevel,
            orbSize = 132.dp,
            showWaveforms = true,
            onClick = if (isSpeaking) onInterruptAndListen else onToggleMic,
          )

          Spacer(modifier = Modifier.height(16.dp))

          Text(
            text = statusText,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text =
              when {
                isSpeaking -> "Speak or tap Stop to interrupt"
                isThinking -> "Processing your request…"
                autoContinue -> "Hands-free active • Say \"stop listening\" to pause"
                else -> "Speak naturally, I'm here to help!"
              },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )

          if (recentActions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(14.dp))
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              recentActions.forEach { act ->
                Surface(
                  shape = RoundedCornerShape(999.dp),
                  color = AuraGlassFill,
                  border = BorderStroke(1.dp, AuraGlassBorder),
                ) {
                  Text(
                    text = act.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                  )
                }
              }
            }
          }
        }

        // Bottom AI Voice Volume + Sample Prompts + Stop/Talk Gradient Pill
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          val volIcon =
            when {
              isAiVoiceMuted || aiVoiceVolume <= 0.001f -> Icons.AutoMirrored.Rounded.VolumeOff
              aiVoiceVolume < 0.5f -> Icons.AutoMirrored.Rounded.VolumeDown
              else -> Icons.AutoMirrored.Rounded.VolumeUp
            }
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = Color(0x9912183A),
            border = BorderStroke(1.dp, AuraGlassBorder),
            modifier = Modifier.widthIn(max = 320.dp).fillMaxWidth().padding(bottom = 12.dp),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              IconButton(
                onClick = onToggleMute,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("live_voice_mute_button"),
              ) {
                Icon(
                  imageVector = volIcon,
                  contentDescription = if (isAiVoiceMuted) "Unmute AI voice" else "Mute AI voice",
                  modifier = Modifier.size(20.dp),
                )
              }
              Slider(
                value = if (isAiVoiceMuted) 0f else aiVoiceVolume.coerceIn(0f, 1f),
                onValueChange = onVolumeChange,
                valueRange = 0f..1f,
                modifier = Modifier.weight(1f).testTag("live_voice_volume_slider"),
              )
              Text(
                text = if (isAiVoiceMuted) "Muted" else "${(aiVoiceVolume * 100).toInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(44.dp).padding(end = 6.dp),
                textAlign = TextAlign.End,
              )
            }
          }

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(bottom = 18.dp),
          ) {
            listOf(
              "Turn off the lights and play jazz",
              "Set an alarm for 7 AM",
              "Give me my morning brief",
            ).forEach { sample ->
              AssistChip(
                onClick = { onQuickPrompt(sample) },
                label = { Text(sample, style = MaterialTheme.typography.labelSmall) },
                colors =
                  AssistChipDefaults.assistChipColors(
                    containerColor = Color(0x9912183A),
                    labelColor = MaterialTheme.colorScheme.onSurface,
                  ),
                border = BorderStroke(1.dp, AuraGlassBorder),
              )
            }
          }

          val showStop = voiceState.isListening || isSpeaking
          AuraGradientPillButton(
            label = if (showStop) "Stop" else "Start Listening",
            isStopStyle = showStop,
            onClick = if (isSpeaking) onInterruptAndListen else onToggleMic,
            modifier = Modifier.testTag("live_mic_button"),
          )

          Spacer(modifier = Modifier.height(10.dp))
          Text(
            text = if (autoContinue) "Zero-touch hands-free • Say \"Hey $agentName\" anytime" else "Tap to talk",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}
