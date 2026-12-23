package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.audio.VoiceMatchResult
import com.example.audio.VoicePrintEngine
import com.example.audio.VoicePrintFeatures
import com.example.audio.VoicePrintProfile
import com.example.audio.VoicePrintStore
import com.example.ui.theme.AuraCyanBright
import com.example.ui.theme.AuraEmeraldLive
import com.example.ui.theme.AuraGlassBorder
import com.example.ui.theme.AuraViolet
import com.example.ui.theme.LocalIsDarkTheme
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private enum class MicActionMode { ENROLL, VERIFY }

@Composable
fun VoiceCalibrationCard(
  defaultOwnerName: String = "",
  onSetMicExclusive: (Boolean) -> Unit = {},
  onProfileChanged: (VoicePrintProfile?) -> Unit = {},
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val isDark = LocalIsDarkTheme.current

  var savedProfile by remember { mutableStateOf(VoicePrintStore.loadProfile(context)) }
  var voiceGateEnabled by remember { mutableStateOf(VoicePrintStore.isVoiceGateEnabled(context)) }
  var matchThreshold by remember { mutableIntStateOf(VoicePrintStore.getMatchThreshold(context)) }
  var ownerNameDraft by remember(savedProfile?.ownerName, defaultOwnerName) {
    mutableStateOf(
      savedProfile?.ownerName?.takeIf { it.isNotBlank() }
        ?: defaultOwnerName.takeIf { it.isNotBlank() && it != "Local Mode" }
        ?: ""
    )
  }

  val prompts = VoicePrintEngine.calibrationPrompts
  var enrollingActive by remember { mutableStateOf(false) }
  var currentStepIndex by remember { mutableIntStateOf(0) }
  val capturedSamples = remember { mutableStateListOf<VoicePrintFeatures>() }

  var isRecording by remember { mutableStateOf(false) }
  var recordingMode by remember { mutableStateOf(MicActionMode.ENROLL) }
  var liveRms by remember { mutableFloatStateOf(0f) }
  var captureProgress by remember { mutableFloatStateOf(0f) }
  var statusMessage by remember { mutableStateOf<String?>(null) }
  var errorMessage by remember { mutableStateOf<String?>(null) }
  var lastMatchResult by remember { mutableStateOf<VoiceMatchResult?>(null) }
  var pendingPermissionMode by remember { mutableStateOf<MicActionMode?>(null) }

  val animatedRms by animateFloatAsState(targetValue = liveRms, label = "voice_test_rms")

  // Ensure hands-free listener resumes if user leaves Settings mid-enrollment
  DisposableEffect(Unit) {
    onDispose {
      if (isRecording || enrollingActive) {
        onSetMicExclusive(false)
      }
    }
  }

  fun startEnrollmentStep() {
    if (isRecording) return
    errorMessage = null
    statusMessage = "Listening for prompt ${currentStepIndex + 1} of ${prompts.size}…"
    recordingMode = MicActionMode.ENROLL
    isRecording = true
    captureProgress = 0f
    liveRms = 0f
    onSetMicExclusive(true)

    scope.launch {
      val outcome =
        VoicePrintEngine.recordAndExtract(
          durationMs = 3_200L,
          onRmsLevel = { liveRms = it },
          onProgress = { captureProgress = it },
        )
      isRecording = false
      captureProgress = 0f
      liveRms = 0f

      val features = outcome.features
      if (features == null) {
        errorMessage = outcome.errorMessage ?: "Could not hear a clear voice sample."
        statusMessage = null
        onSetMicExclusive(false)
        return@launch
      }

      if (capturedSamples.size > currentStepIndex) {
        capturedSamples[currentStepIndex] = features
      } else {
        capturedSamples.add(features)
      }

      val pitchNote = if (features.pitchHz > 0f) "${features.pitchHz.roundToInt()} Hz" else "captured"
      if (currentStepIndex + 1 < prompts.size) {
        currentStepIndex += 1
        statusMessage = "Sample saved ($pitchNote). Now read prompt ${currentStepIndex + 1}."
      } else {
        val profile =
          VoicePrintEngine.buildProfile(
            ownerName = ownerNameDraft.ifBlank { "You" },
            samples = capturedSamples.toList(),
          )
        VoicePrintStore.saveProfile(context, profile)
        savedProfile = profile
        onProfileChanged(profile)
        enrollingActive = false
        capturedSamples.clear()
        currentStepIndex = 0
        lastMatchResult = null
        statusMessage =
          "Voice test complete! Cole is now calibrated to ${profile.ownerName}'s voice (${profile.timbreLabel})."
        onSetMicExclusive(false)
      }
    }
  }

  fun startVerifyTest() {
    val profile = savedProfile ?: return
    if (isRecording) return
    errorMessage = null
    lastMatchResult = null
    statusMessage = "Speak any short sentence so Cole can check your voice…"
    recordingMode = MicActionMode.VERIFY
    isRecording = true
    captureProgress = 0f
    liveRms = 0f
    onSetMicExclusive(true)

    scope.launch {
      val outcome =
        VoicePrintEngine.recordAndExtract(
          durationMs = 3_000L,
          onRmsLevel = { liveRms = it },
          onProgress = { captureProgress = it },
        )
      isRecording = false
      captureProgress = 0f
      liveRms = 0f
      onSetMicExclusive(false)

      val features = outcome.features
      if (features == null) {
        errorMessage = outcome.errorMessage ?: "No clear speech detected."
        statusMessage = null
        return@launch
      }

      val match = VoicePrintEngine.compare(profile, features, thresholdPercent = matchThreshold)
      lastMatchResult = match
      statusMessage = match.summary
    }
  }

  val micPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      val mode = pendingPermissionMode
      pendingPermissionMode = null
      if (!granted) {
        errorMessage = "Microphone permission is needed to run the voice test."
        return@rememberLauncherForActivityResult
      }
      if (mode == MicActionMode.ENROLL) {
        enrollingActive = true
        startEnrollmentStep()
      } else if (mode == MicActionMode.VERIFY) {
        startVerifyTest()
      }
    }

  fun ensureMicAndRun(mode: MicActionMode) {
    val granted =
      ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    if (granted) {
      if (mode == MicActionMode.ENROLL) {
        enrollingActive = true
        startEnrollmentStep()
      } else {
        startVerifyTest()
      }
    } else {
      pendingPermissionMode = mode
      micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }
  }

  Surface(
    modifier = Modifier.fillMaxWidth().testTag("voice_calibration_card"),
    shape = RoundedCornerShape(20.dp),
    color = if (isDark) Color(0xB8111738) else MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, if (isDark) AuraGlassBorder else MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      // Header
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
          Text("Voice Test & Calibration", style = MaterialTheme.typography.titleMedium)
        }
        AuraStatusPill(
          text =
            when {
              isRecording -> "Recording…"
              savedProfile != null -> "Calibrated"
              else -> "Untrained"
            },
          isActive = isRecording || savedProfile != null,
        )
      }

      Text(
        text = "Run a quick 3-phrase voice test so Cole learns your pitch, tone, and cadence locally on this device. No audio leaves your phone.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      // Name input for personalized recognition
      OutlinedTextField(
        value = ownerNameDraft,
        onValueChange = { ownerNameDraft = it.take(28) },
        singleLine = true,
        label = { Text("Your name (for voice profile)") },
        placeholder = { Text("e.g., Alex") },
        modifier = Modifier.fillMaxWidth().testTag("voice_profile_name_input"),
      )

      // Enrolled profile summary + compact 12-band acoustic fingerprint chart
      val profile = savedProfile
      if (profile != null && !enrollingActive) {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(14.dp),
          color = if (isDark) Color(0x800D1533) else MaterialTheme.colorScheme.surfaceContainer,
          border = BorderStroke(1.dp, if (isDark) AuraGlassBorder else MaterialTheme.colorScheme.outlineVariant),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  imageVector = Icons.Rounded.VerifiedUser,
                  contentDescription = null,
                  tint = AuraEmeraldLive,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = "${profile.ownerName}'s Voice Profile",
                  style = MaterialTheme.typography.titleSmall,
                )
              }
              Text(
                text = "${profile.sampleCount} samples",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              ProfileMetricChip(label = "Tone", value = profile.timbreLabel, modifier = Modifier.weight(1f))
              ProfileMetricChip(
                label = "Pitch",
                value = if (profile.pitchHz > 0f) "${profile.pitchHz.roundToInt()} Hz" else "Auto",
                modifier = Modifier.weight(1f),
              )
              ProfileMetricChip(label = "Cadence", value = profile.cadenceLabel, modifier = Modifier.weight(1f))
            }

            // 12-band formant spectral fingerprint visualization
            SpectralFingerprintBar(
              envelope = profile.spectralEnvelope,
              modifier = Modifier.fillMaxWidth().height(34.dp),
            )
          }
        }
      }

      // Guided 3-step recording panel
      if (enrollingActive || profile == null) {
        val activePrompt = prompts[currentStepIndex.coerceIn(0, prompts.lastIndex)]
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(14.dp),
          color = if (isDark) Color(0x88151F48) else MaterialTheme.colorScheme.surfaceContainer,
          border = BorderStroke(1.dp, if (isDark) AuraCyanBright.copy(alpha = 0.45f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Step ${currentStepIndex + 1} of ${prompts.size} • ${activePrompt.title}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
              )
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                prompts.forEachIndexed { idx, _ ->
                  Box(
                    modifier =
                      Modifier.size(8.dp)
                        .clip(CircleShape)
                        .background(
                          when {
                            idx < capturedSamples.size -> AuraEmeraldLive
                            idx == currentStepIndex -> AuraCyanBright
                            else -> MaterialTheme.colorScheme.outlineVariant
                          }
                        )
                  )
                }
              }
            }

            Text(
              text = "\"${activePrompt.phrase}\"",
              style = MaterialTheme.typography.titleSmall.copy(fontStyle = FontStyle.Italic),
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = activePrompt.hint,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (isRecording && recordingMode == MicActionMode.ENROLL) {
              LiveMicLevelMeter(level = animatedRms, progress = captureProgress)
            }
          }
        }
      }

      // Verify recording meter
      if (isRecording && recordingMode == MicActionMode.VERIFY) {
        LiveMicLevelMeter(level = animatedRms, progress = captureProgress)
      }

      // Last Voice Match verification card
      val match = lastMatchResult
      if (match != null) {
        val badgeColor = if (match.isMatch) AuraEmeraldLive else MaterialTheme.colorScheme.error
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("voice_match_result_card"),
          shape = RoundedCornerShape(14.dp),
          color = badgeColor.copy(alpha = 0.14f),
          border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.55f)),
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = if (match.isMatch) Icons.Rounded.CheckCircle else Icons.Rounded.GraphicEq,
              contentDescription = null,
              tint = badgeColor,
              modifier = Modifier.size(24.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "${match.similarityPercent}% Match",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = badgeColor,
              )
              Text(
                text = match.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
              if (match.measuredPitchHz > 0f) {
                Text(
                  text = "Measured pitch: ${match.measuredPitchHz.roundToInt()} Hz (Δ ${match.pitchDeltaHz.roundToInt()} Hz)",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }

      // Status / Error feedback
      if (!statusMessage.isNullOrBlank()) {
        Text(
          text = statusMessage.orEmpty(),
          style = MaterialTheme.typography.labelSmall,
          color = AuraCyanBright,
          modifier = Modifier.testTag("voice_calibration_status"),
        )
      }
      if (!errorMessage.isNullOrBlank()) {
        Text(
          text = errorMessage.orEmpty(),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.error,
          modifier = Modifier.testTag("voice_calibration_error"),
        )
      }

      // Action buttons
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (enrollingActive || profile == null) {
          Button(
            onClick = { ensureMicAndRun(MicActionMode.ENROLL) },
            enabled = !isRecording,
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("voice_test_record_button"),
          ) {
            Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              if (isRecording) "Listening…"
              else "Record (${currentStepIndex + 1}/${prompts.size})"
            )
          }
          if (enrollingActive && !isRecording) {
            OutlinedButton(
              onClick = {
                enrollingActive = false
                capturedSamples.clear()
                currentStepIndex = 0
                statusMessage = null
                errorMessage = null
                onSetMicExclusive(false)
              },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("voice_test_cancel_button"),
            ) {
              Text("Cancel")
            }
          }
        } else {
          Button(
            onClick = { ensureMicAndRun(MicActionMode.VERIFY) },
            enabled = !isRecording,
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("voice_test_verify_button"),
          ) {
            Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (isRecording) "Checking…" else "Test My Voice")
          }
          OutlinedButton(
            onClick = {
              capturedSamples.clear()
              currentStepIndex = 0
              enrollingActive = true
              lastMatchResult = null
              errorMessage = null
              statusMessage = "Read prompt 1 to recalibrate your voice."
            },
            enabled = !isRecording,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("voice_test_reenroll_button"),
          ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Re-test")
          }
        }
      }

      // Optional Speaker Match sensitivity + gate controls when calibrated
      if (profile != null) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Prioritize my voice", style = MaterialTheme.typography.titleSmall)
            Text(
              text = "Tune recognition confidence for ${profile.ownerName}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Switch(
            checked = voiceGateEnabled,
            modifier = Modifier.testTag("voice_match_gate_switch"),
            onCheckedChange = { enabled ->
              voiceGateEnabled = enabled
              VoicePrintStore.setVoiceGateEnabled(context, enabled)
            },
          )
        }

        Column {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text("Match threshold", style = MaterialTheme.typography.labelSmall)
            Text(
              text = "$matchThreshold%",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
            )
          }
          Slider(
            value = matchThreshold.toFloat(),
            onValueChange = {
              matchThreshold = it.roundToInt()
              VoicePrintStore.setMatchThreshold(context, matchThreshold)
            },
            valueRange = 50f..92f,
            modifier = Modifier.testTag("voice_match_threshold_slider"),
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
        ) {
          TextButton(
            onClick = {
              VoicePrintStore.clearProfile(context)
              savedProfile = null
              voiceGateEnabled = false
              lastMatchResult = null
              capturedSamples.clear()
              currentStepIndex = 0
              enrollingActive = false
              statusMessage = "Voice profile cleared."
              onProfileChanged(null)
            },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("voice_profile_reset_button"),
          ) {
            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Clear Voice Profile")
          }
        }
      }
    }
  }
}

@Composable
private fun ProfileMetricChip(
  label: String,
  value: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(10.dp),
    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f),
  ) {
    Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = value,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun LiveMicLevelMeter(
  level: Float,
  progress: Float,
) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.GraphicEq,
        contentDescription = "Microphone input level",
        tint = AuraCyanBright,
        modifier = Modifier.size(18.dp),
      )
      LinearProgressIndicator(
        progress = { level.coerceIn(0.04f, 1f) },
        modifier = Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(999.dp)),
        color = AuraCyanBright,
      )
      Text(
        text = "${(level * 100).roundToInt()}%",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    LinearProgressIndicator(
      progress = { progress.coerceIn(0f, 1f) },
      modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(999.dp)),
      color = AuraViolet,
    )
  }
}

@Composable
private fun SpectralFingerprintBar(
  envelope: List<Float>,
  modifier: Modifier = Modifier,
) {
  val peak = remember(envelope) { (envelope.maxOrNull() ?: 1f).coerceAtLeast(0.01f) }
  Canvas(modifier = modifier) {
    if (envelope.isEmpty()) return@Canvas
    val barCount = envelope.size
    val gap = 6.dp.toPx()
    val totalGap = gap * (barCount - 1)
    val barWidth = ((size.width - totalGap) / barCount).coerceAtLeast(2f)
    val brush = Brush.verticalGradient(listOf(AuraCyanBright, AuraViolet))
    for (i in 0 until barCount) {
      val norm = (envelope[i] / peak).coerceIn(0.12f, 1f)
      val barH = size.height * norm
      val x = i * (barWidth + gap)
      val y = size.height - barH
      drawRoundRect(
        brush = brush,
        topLeft = Offset(x, y),
        size = Size(barWidth, barH),
        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
      )
    }
  }
}
