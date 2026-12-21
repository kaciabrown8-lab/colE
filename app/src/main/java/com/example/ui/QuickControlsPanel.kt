package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AuraAmberGlow
import com.example.ui.theme.AuraCyanBright
import com.example.ui.theme.AuraElectricBlue
import com.example.ui.theme.AuraGlassBorder
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.AuraPinkGlow
import com.example.ui.theme.AuraSoftViolet

enum class QuickControlAction(
  val label: String,
  val icon: ImageVector,
  val tint: Color,
  val tag: String,
) {
  SMART_HOME("Control Smart Home", Icons.Rounded.Lightbulb, AuraAmberGlow, "qc_smart_home"),
  SEARCH_WEB("Search the Web", Icons.Rounded.Search, AuraCyanBright, "qc_search_web"),
  PLAY_MUSIC("Play Music", Icons.Rounded.MusicNote, AuraPinkGlow, "qc_play_music"),
  PAUSE_MUSIC("Pause Music", Icons.Rounded.Pause, AuraSoftViolet, "qc_pause_music"),
  SET_VOLUME("Set Volume", Icons.AutoMirrored.Rounded.VolumeUp, Color(0xFF93C5FD), "qc_volume"),
  CREATE_REMINDER("Create Reminder", Icons.Rounded.Event, Color(0xFF818CF8), "qc_reminder"),
  SET_ALARM("Set Alarm", Icons.Rounded.Alarm, Color(0xFF60A5FA), "qc_alarm"),
  OPEN_NOTES_LISTS("Notes & Lists", Icons.AutoMirrored.Rounded.FormatListBulleted, AuraElectricBlue, "qc_notes_lists"),
}

/**
 * Glassmorphic Quick Controls panel matching the Aura layout.
 * Renders as a vertical glass rail on tablets/landscape, and a compact 2-column grid on phones.
 */
@Composable
fun QuickControlsPanel(
  compactGrid: Boolean,
  onTrigger: (QuickControlAction) -> Unit,
  modifier: Modifier = Modifier,
) {
  val isDark = LocalIsDarkTheme.current
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(24.dp),
    color = if (isDark) Color(0xB30B0F29) else MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, if (isDark) AuraGlassBorder else MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = "Quick Controls",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
      )

      if (compactGrid) {
        val rows = QuickControlAction.entries.chunked(2)
        rows.forEach { pair ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            pair.forEach { action ->
              QuickControlRowTile(
                action = action,
                compact = true,
                onClick = { onTrigger(action) },
                modifier = Modifier.weight(1f),
              )
            }
            if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
          }
        }
      } else {
        QuickControlAction.entries.forEach { action ->
          QuickControlRowTile(
            action = action,
            compact = false,
            onClick = { onTrigger(action) },
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }
    }
  }
}

@Composable
private fun QuickControlRowTile(
  action: QuickControlAction,
  compact: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val isDark = LocalIsDarkTheme.current
  Surface(
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .height(if (compact) 54.dp else 52.dp)
        .clip(RoundedCornerShape(14.dp))
        .clickable { onClick() }
        .testTag(action.tag),
    shape = RoundedCornerShape(14.dp),
    color = if (isDark) Color(0xB8141A3F) else MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, if (isDark) AuraGlassBorder.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = if (compact) 10.dp else 14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier =
          Modifier.size(30.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(action.tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = action.icon,
          contentDescription = null,
          tint = action.tint,
          modifier = Modifier.size(18.dp),
        )
      }
      Spacer(modifier = Modifier.width(10.dp))
      Text(
        text = action.label,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = if (compact) 2 else 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
