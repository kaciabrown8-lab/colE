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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import com.example.ai.AdaptiveMode
import com.example.ai.BrainPreferences
import com.example.ai.ProactivityLevel
import com.example.ai.VoicePersona
import com.example.ui.theme.AuraCyanBright
import com.example.ui.theme.AuraGlassBorder
import com.example.ui.theme.LocalIsDarkTheme

/**
 * Interactive Settings card exposing Cole's Adaptive AI Brain:
 * 8 behavioral modes (or Auto-detect), Warm Female / Calm Male voice persona,
 * proactivity level, playful wit toggle, and declined-suggestion reset.
 */
@Composable
fun AdaptiveBrainCard(
  onVoicePersonaSelected: (VoicePersona) -> Unit = {},
) {
  val context = LocalContext.current
  val config by BrainPreferences.state.collectAsStateWithLifecycle()
  val isDark = LocalIsDarkTheme.current
  val cardColor = if (isDark) Color(0xB8111738) else MaterialTheme.colorScheme.surfaceContainerLow
  val border = BorderStroke(1.dp, if (isDark) AuraGlassBorder else MaterialTheme.colorScheme.outlineVariant)
  val accent = if (isDark) AuraCyanBright else MaterialTheme.colorScheme.primary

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
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          Box(
            modifier = Modifier.size(36.dp).clip(CircleShape).background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(Icons.Rounded.Psychology, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
          }
          Column {
            Text("Adaptive AI Brain", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
              text = config.pinnedMode?.subtitle ?: "Auto-adapts tone & planning across 8 modes",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
      Text(
        text = config.voicePersona.subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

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

      if (config.dismissedSuggestionKeys.isNotEmpty()) {
        OutlinedButton(
          onClick = { BrainPreferences.resetDismissedSuggestions(context) },
          modifier = Modifier.minimumInteractiveComponentSize().testTag("brain_reset_dismissed_button"),
        ) {
          Text("Reset ${config.dismissedSuggestionKeys.size} dismissed suggestion(s)")
        }
      }
    }
  }
}
