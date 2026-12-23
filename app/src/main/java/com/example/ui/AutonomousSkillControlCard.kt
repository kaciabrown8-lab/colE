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
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.SkillAutonomyStore
import com.example.ui.theme.AuraCyanBright
import com.example.ui.theme.AuraGlassBorder
import com.example.ui.theme.LocalIsDarkTheme

/**
 * Interactive control panel for Cole's full automated skill management:
 * master switch, auto-select / auto-create / auto-manage toggles, Auto-Optimize trigger,
 * live audit log, and one-tap Undo for the last automated edit/disable/delete.
 */
@Composable
fun AutonomousSkillControlCard(
  isRunning: Boolean,
  onAutoOptimize: () -> Unit,
  onUndo: () -> Unit,
) {
  val context = LocalContext.current
  val config by SkillAutonomyStore.config.collectAsStateWithLifecycle()
  val logs by SkillAutonomyStore.logs.collectAsStateWithLifecycle()
  val undoSnap by SkillAutonomyStore.undoSnapshot.collectAsStateWithLifecycle()
  val isDark = LocalIsDarkTheme.current

  val cardColor = if (isDark) Color(0xB8111738) else MaterialTheme.colorScheme.surfaceContainerLow
  val innerColor = if (isDark) Color(0x990B0F29) else MaterialTheme.colorScheme.surface
  val border = BorderStroke(1.dp, if (isDark) AuraGlassBorder else MaterialTheme.colorScheme.outlineVariant)
  val accent = if (isDark) AuraCyanBright else MaterialTheme.colorScheme.primary

  Surface(
    modifier = Modifier.fillMaxWidth().testTag("autonomous_skill_card"),
    shape = RoundedCornerShape(20.dp),
    color = cardColor,
    border = border,
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
            Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
          }
          Column {
            Text("Autonomous Skill Control", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
              text =
                if (config.enabled) "Cole automatically picks, creates & optimizes skills"
                else "Manual mode — Cole waits for explicit /commands",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        Switch(
          checked = config.enabled,
          onCheckedChange = { enabled ->
            SkillAutonomyStore.saveConfig(context, config.copy(enabled = enabled))
          },
          modifier = Modifier.testTag("skill_autonomy_master_switch"),
        )
      }

      if (config.enabled) {
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FilterChip(
            selected = config.autoSelect,
            onClick = { SkillAutonomyStore.saveConfig(context, config.copy(autoSelect = !config.autoSelect)) },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("skill_autonomy_select_chip"),
            label = { Text("Auto-Select") },
          )
          FilterChip(
            selected = config.autoCreate,
            onClick = { SkillAutonomyStore.saveConfig(context, config.copy(autoCreate = !config.autoCreate)) },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("skill_autonomy_create_chip"),
            label = { Text("Auto-Create") },
          )
          FilterChip(
            selected = config.autoManage,
            onClick = { SkillAutonomyStore.saveConfig(context, config.copy(autoManage = !config.autoManage)) },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("skill_autonomy_manage_chip"),
            label = { Text("Auto-Manage") },
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Button(
            onClick = onAutoOptimize,
            enabled = config.autoManage && !isRunning,
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("auto_optimize_skills_button"),
          ) {
            if (isRunning) {
              CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Optimizing…")
            } else {
              Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Auto-Optimize Library")
            }
          }

          if (undoSnap != null) {
            OutlinedButton(
              onClick = onUndo,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("skill_autonomy_undo_button"),
            ) {
              Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Undo")
            }
          }
        }
      }

      if (logs.isNotEmpty()) {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(14.dp),
          color = innerColor,
          border = border,
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text("Recent AI Actions", style = MaterialTheme.typography.labelLarge)
              TextButton(
                onClick = { SkillAutonomyStore.clearLogs(context) },
                modifier = Modifier.minimumInteractiveComponentSize(),
              ) {
                Text("Clear")
              }
            }
            logs.take(4).forEach { entry ->
              Text(
                text = "• ${entry.kind.label} ${entry.command} — ${entry.reason}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }
    }
  }
}
