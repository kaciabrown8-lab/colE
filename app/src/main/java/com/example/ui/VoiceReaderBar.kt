package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.ReaderState

@Composable
fun VoiceReaderBar(
  state: ReaderState,
  accessReaderMode: Boolean,
  onTogglePlayPause: () -> Unit,
  onPrevious: () -> Unit,
  onNext: () -> Unit,
  onRepeat: () -> Unit,
  onCycleSpeed: () -> Unit,
  onClose: () -> Unit,
  onVolumeChange: (Float) -> Unit = {},
  onToggleMute: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  AnimatedVisibility(visible = state.isActive) {
    Surface(
      modifier =
        modifier
          .widthIn(max = 720.dp)
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 6.dp)
          .testTag("voice_reader_bar"),
      shape = RoundedCornerShape(16.dp),
      color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
    ) {
      Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.secondary,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "${state.sourceLabel.ifBlank { "Voice Reader" }} • ${state.progressLabel}",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          TextButton(
            onClick = onCycleSpeed,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("reader_speed_button"),
          ) {
            Text(
              text = "${state.speed}x",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
          }
          IconButton(
            onClick = onClose,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("reader_close_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = "Stop and close reader",
              tint = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.size(18.dp),
            )
          }
        }

        if (state.currentParagraph.isNotBlank()) {
          Text(
            text = state.currentParagraph,
            style =
              if (accessReaderMode) {
                MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 26.sp)
              } else {
                MaterialTheme.typography.bodySmall
              },
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            maxLines = if (accessReaderMode) 4 else 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(vertical = 4.dp),
          )
        }

        if (!state.errorMessage.isNullOrBlank()) {
          Text(
            text = state.errorMessage,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.error,
          )
        }

        Spacer(modifier = Modifier.height(4.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.Center,
        ) {
          IconButton(
            onClick = onPrevious,
            enabled = state.currentIndex > 0,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("reader_prev_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.SkipPrevious,
              contentDescription = "Previous paragraph",
            )
          }
          IconButton(
            onClick = onRepeat,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("reader_repeat_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Replay,
              contentDescription = "Repeat current paragraph",
            )
          }
          FilledTonalIconButton(
            onClick = onTogglePlayPause,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("reader_play_pause_button"),
          ) {
            Icon(
              imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
              contentDescription = if (state.isPlaying) "Pause reading" else "Resume reading",
            )
          }
          IconButton(
            onClick = onNext,
            enabled = state.currentIndex + 1 < state.paragraphs.size,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("reader_next_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.SkipNext,
              contentDescription = "Next paragraph",
            )
          }
        }

        // AI Voice Volume Control
        val volIcon =
          when {
            state.isMuted || state.volume <= 0.001f -> Icons.AutoMirrored.Rounded.VolumeOff
            state.volume < 0.5f -> Icons.AutoMirrored.Rounded.VolumeDown
            else -> Icons.AutoMirrored.Rounded.VolumeUp
          }
        Row(
          modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          IconButton(
            onClick = onToggleMute,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("reader_mute_button"),
          ) {
            Icon(
              imageVector = volIcon,
              contentDescription = if (state.isMuted) "Unmute AI voice" else "Mute AI voice",
              tint = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.size(18.dp),
            )
          }
          Slider(
            value = state.effectiveVolume,
            onValueChange = onVolumeChange,
            valueRange = 0f..1f,
            modifier = Modifier.weight(1f).testTag("reader_volume_slider"),
          )
          Text(
            text = if (state.isMuted) "Muted" else "${(state.volume * 100).toInt()}%",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.width(42.dp),
          )
        }
      }
    }
  }
}
