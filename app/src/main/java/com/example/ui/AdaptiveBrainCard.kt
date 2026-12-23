package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.actions.DeviceController
import com.example.ai.AdaptiveMode
import com.example.ai.BrainPreferences
import com.example.ai.CognitivePipeline
import com.example.ai.CognitiveTrace
import com.example.ai.IntelligenceLevel
import com.example.ai.MemoryDepth
import com.example.ai.ProactivityLevel
import com.example.ai.VoicePersona
import com.example.data.AgentMemory
import com.example.ui.theme.AuraCyanBright
import com.example.ui.theme.AuraGlassBorder
import com.example.ui.theme.LocalIsDarkTheme
import kotlin.math.roundToInt

/**
 * Interactive Settings card for Cole's self-understanding AI Brain:
 * Intelligence Level (L1/L2/L3), Memory Depth, 35/30/25/10 personality blend sliders,
 * 8 behavioral modes, Warm Female / Calm Male voice personas, live 8-stage understanding inspector,
 * and JSON memory export.
 */
@Composable
fun AdaptiveBrainCard(
  memories: List<AgentMemory> = emptyList(),
  onVoicePersonaSelected: (VoicePersona) -> Unit = {},
) {
  val context = LocalContext.current
  val config by BrainPreferences.state.collectAsStateWithLifecycle()
  val isDark = LocalIsDarkTheme.current
  val cardColor = if (isDark) Color(0xB8111738) else MaterialTheme.colorScheme.surfaceContainerLow
  val innerColor = if (isDark) Color(0x990B0F29) else MaterialTheme.colorScheme.surface
  val border = BorderStroke(1.dp, if (isDark) AuraGlassBorder else MaterialTheme.colorScheme.outlineVariant)
  val accent = if (isDark) AuraCyanBright else MaterialTheme.colorScheme.primary

  var testPrompt by remember { mutableStateOf("Help me build a company") }
  var previewTrace by remember { mutableStateOf<CognitiveTrace?>(null) }

  Surface(
    modifier = Modifier.fillMaxWidth().testTag("adaptive_brain_card"),
    shape = RoundedCornerShape(20.dp),
    color = cardColor,
    border = border,
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Box(
            modifier = Modifier.size(36.dp).clip(CircleShape).background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(Icons.Rounded.Psychology, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
          }
          Column {
            Text("Adaptive AI Brain", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
              text = config.weights.normalizedSummary(),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      Text("Intelligence Level", style = MaterialTheme.typography.labelLarge)
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        IntelligenceLevel.entries.forEach { level ->
          FilterChip(
            selected = config.intelligenceLevel == level,
            onClick = { BrainPreferences.save(context, config.copy(intelligenceLevel = level)) },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("brain_level_${level.name.lowercase()}"),
            label = { Text(level.label) },
          )
        }
      }

      Text("Memory Depth", style = MaterialTheme.typography.labelLarge)
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        MemoryDepth.entries.forEach { depth ->
          FilterChip(
            selected = config.memoryDepth == depth,
            onClick = { BrainPreferences.save(context, config.copy(memoryDepth = depth)) },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("brain_memory_${depth.name.lowercase()}"),
            label = { Text(depth.label) },
          )
        }
      }

      // Personality Blend Weights (default 35 / 30 / 25 / 10)
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = innerColor,
        border = border,
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text("Personality Blend Weights", style = MaterialTheme.typography.labelLarge)
          WeightSliderRow("Merlin Wisdom", config.weights.merlinWisdom) { v ->
            BrainPreferences.save(context, config.copy(weights = config.weights.copy(merlinWisdom = v)))
          }
          WeightSliderRow("Technologist Innovation", config.weights.technologistInnovation) { v ->
            BrainPreferences.save(context, config.copy(weights = config.weights.copy(technologistInnovation = v)))
          }
          WeightSliderRow("Satella Emotional Depth", config.weights.satellaDepth) { v ->
            BrainPreferences.save(context, config.copy(weights = config.weights.copy(satellaDepth = v)))
          }
          WeightSliderRow("Playful Wit", config.weights.playfulWit) { v ->
            BrainPreferences.save(context, config.copy(weights = config.weights.copy(playfulWit = v)))
          }
        }
      }

      Text("Behavior Mode", style = MaterialTheme.typography.labelLarge)
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilterChip(
          selected = config.pinnedMode == null,
          onClick = { BrainPreferences.save(context, config.copy(pinnedMode = null)) },
          modifier = Modifier.minimumInteractiveComponentSize().testTag("brain_mode_auto"),
          label = { Text("Auto") },
        )
        AdaptiveMode.entries.forEach { mode ->
          FilterChip(
            selected = config.pinnedMode == mode,
            onClick = { BrainPreferences.save(context, config.copy(pinnedMode = mode)) },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("brain_mode_${mode.name.lowercase()}"),
            label = { Text(mode.label) },
          )
        }
      }

      Text("Voice Personality", style = MaterialTheme.typography.labelLarge)
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        VoicePersona.entries.forEach { persona ->
          FilterChip(
            selected = config.voicePersona == persona,
            onClick = {
              BrainPreferences.save(context, config.copy(voicePersona = persona))
              onVoicePersonaSelected(persona)
            },
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("brain_voice_${persona.name.lowercase()}"),
            leadingIcon = { Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(16.dp)) },
            label = { Text(persona.label) },
          )
        }
      }

      Text("Proactivity", style = MaterialTheme.typography.labelLarge)
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        ProactivityLevel.entries.forEach { level ->
          FilterChip(
            selected = config.proactivityLevel == level,
            onClick = { BrainPreferences.save(context, config.copy(proactivityLevel = level)) },
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("brain_proactivity_${level.name.lowercase()}"),
            label = { Text(level.label) },
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Playful & Witty", style = MaterialTheme.typography.titleSmall)
          Text(
            text = "Light warmth & clever remarks (auto-paused in serious modes)",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
          checked = config.humorEnabled,
          onCheckedChange = { enabled ->
            BrainPreferences.save(context, config.copy(humorEnabled = enabled))
          },
          modifier = Modifier.testTag("brain_humor_switch"),
        )
      }

      // Live 8-Stage Brain Understanding Inspector
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = innerColor,
        border = border,
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("8-Stage Self-Understanding Test", style = MaterialTheme.typography.labelLarge)
          OutlinedTextField(
            value = testPrompt,
            onValueChange = { testPrompt = it },
            modifier = Modifier.fillMaxWidth().testTag("brain_test_input"),
            label = { Text("Try any request") },
            singleLine = true,
          )
          Button(
            onClick = {
              previewTrace =
                CognitivePipeline.analyze(
                  input = testPrompt,
                  memories = memories,
                  config = config,
                )
            },
            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("brain_analyze_button"),
          ) {
            Text("Analyze Understanding")
          }

          val trace = previewTrace
          if (trace != null) {
            Text(
              text = "${trace.detectedIntent} (${trace.confidencePercent}% confidence)",
              style = MaterialTheme.typography.titleSmall,
              color = accent,
            )
            trace.stages.forEach { stage ->
              Text(
                text = "${stage.index}. ${stage.systemName}: ${stage.detail}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
          onClick = {
            val json = CognitivePipeline.exportMemoriesJson(memories)
            DeviceController.shareText(context, json)
          },
          modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("brain_export_memories_button"),
        ) {
          Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Export Memories")
        }
        if (config.dismissedSuggestionKeys.isNotEmpty()) {
          OutlinedButton(
            onClick = { BrainPreferences.resetDismissedSuggestions(context) },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("brain_reset_dismissed_button"),
          ) {
            Text("Reset (${config.dismissedSuggestionKeys.size})")
          }
        }
      }
    }
  }
}

@Composable
private fun WeightSliderRow(
  label: String,
  value: Int,
  onChange: (Int) -> Unit,
) {
  Column {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(label, style = MaterialTheme.typography.bodySmall)
      Text("$value%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Slider(
      value = value.toFloat(),
      onValueChange = { onChange(it.roundToInt()) },
      valueRange = 0f..100f,
      modifier = Modifier.fillMaxWidth(),
    )
  }
}
