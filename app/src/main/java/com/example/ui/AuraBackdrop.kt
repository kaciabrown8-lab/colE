package com.example.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AuraBrightBlue
import com.example.ui.theme.AuraCyan
import com.example.ui.theme.AuraCyanBright
import com.example.ui.theme.AuraElectricBlue
import com.example.ui.theme.AuraEmeraldLive
import com.example.ui.theme.AuraGlassBorder
import com.example.ui.theme.AuraGlassBorderBright
import com.example.ui.theme.AuraGlassFill
import com.example.ui.theme.AuraPinkGlow
import com.example.ui.theme.AuraViolet
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.ObsidianBackground
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Full-bleed midnight-navy atmosphere with subtle radial violet/cyan nebula glow
 * and flowing bottom silk light waves matching the Aura design language.
 */
@Composable
fun AuraAtmosphericBackground(
  modifier: Modifier = Modifier,
  showBottomWaves: Boolean = true,
  content: @Composable BoxScope.() -> Unit,
) {
  val infinite = rememberInfiniteTransition(label = "aura_bg_waves")
  val wavePhase by
    infinite.animateFloat(
      initialValue = 0f,
      targetValue = (2f * PI).toFloat(),
      animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart),
      label = "wave_phase",
    )

  val isDark = LocalIsDarkTheme.current
  val bgBase = if (isDark) ObsidianBackground else Color(0xFFFFFFFF)
  val bgGradient =
    if (isDark) listOf(Color(0xFF040512), Color(0xFF070A22), Color(0xFF050718))
    else listOf(Color(0xFFFFFFFF), Color(0xFFF9FAFB), Color(0xFFF3F4F6))
  val haloAlphaScale = if (isDark) 1f else 0.42f

  Box(modifier = modifier.fillMaxSize().background(bgBase)) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val w = size.width
      val h = size.height

      // Base vertical gradient
      drawRect(
        brush = Brush.verticalGradient(colors = bgGradient)
      )

      // Top-left violet nebula
      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(Color(0xFF9278EF).copy(alpha = 0.24f * haloAlphaScale), Color.Transparent),
            center = Offset(w * 0.08f, h * 0.14f),
            radius = w.coerceAtLeast(h) * 0.55f,
          ),
        center = Offset(w * 0.08f, h * 0.14f),
        radius = w.coerceAtLeast(h) * 0.55f,
      )

      // Center subtle halo behind voice stage
      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf((if (isDark) AuraElectricBlue else Color(0xFF9278EF)).copy(alpha = 0.14f * haloAlphaScale), Color.Transparent),
            center = Offset(w * 0.50f, h * 0.48f),
            radius = w.coerceAtLeast(h) * 0.44f,
          ),
        center = Offset(w * 0.50f, h * 0.48f),
        radius = w.coerceAtLeast(h) * 0.44f,
      )

      // Right cyan rim glow
      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(AuraCyan.copy(alpha = 0.12f * haloAlphaScale), Color.Transparent),
            center = Offset(w * 0.92f, h * 0.68f),
            radius = w.coerceAtLeast(h) * 0.42f,
          ),
        center = Offset(w * 0.92f, h * 0.68f),
        radius = w.coerceAtLeast(h) * 0.42f,
      )

      if (showBottomWaves) {
        val baseY = h * 0.87f
        val layers = listOf(
          Triple(0.32f, 34f, Brush.horizontalGradient(listOf(AuraViolet.copy(alpha = 0.0f), AuraElectricBlue.copy(alpha = 0.55f), AuraCyanBright.copy(alpha = 0.45f), Color.Transparent))),
          Triple(0.18f, 46f, Brush.horizontalGradient(listOf(Color.Transparent, AuraViolet.copy(alpha = 0.42f), AuraElectricBlue.copy(alpha = 0.5f), AuraCyan.copy(alpha = 0.0f)))),
          Triple(0.08f, 22f, Brush.horizontalGradient(listOf(AuraViolet.copy(alpha = 0.25f), AuraCyanBright.copy(alpha = 0.6f), AuraViolet.copy(alpha = 0.15f)))),
        )
        layers.forEachIndexed { idx, (shift, amp, brush) ->
          val path = Path()
          val steps = 48
          val phaseOffset = wavePhase + idx * 1.3f
          val yCenter = baseY + (idx - 1) * 18f
          path.moveTo(0f, h)
          for (i in 0..steps) {
            val t = i.toFloat() / steps
            val x = t * w
            val y = yCenter + sin(t * 2.4f * PI + phaseOffset).toFloat() * amp +
              sin(t * 4.5f * PI - phaseOffset * 0.6f).toFloat() * (amp * 0.35f)
            path.lineTo(x, y)
          }
          path.lineTo(w, h)
          path.close()
          drawPath(path = path, brush = brush, alpha = shift + 0.18f)

          // Crisp luminous wave crest stroke
          val crest = Path()
          for (i in 0..steps) {
            val t = i.toFloat() / steps
            val x = t * w
            val y = yCenter + sin(t * 2.4f * PI + phaseOffset).toFloat() * amp +
              sin(t * 4.5f * PI - phaseOffset * 0.6f).toFloat() * (amp * 0.35f)
            if (i == 0) crest.moveTo(x, y) else crest.lineTo(x, y)
          }
          drawPath(
            path = crest,
            brush = brush,
            style = Stroke(width = if (idx == 0) 2.2f else 1.4f, cap = StrokeCap.Round),
            alpha = 0.72f,
          )
        }
      }
    }
    content()
  }
}

/**
 * Glowing cyan-to-violet sine waveform emblem.
 */
@Composable
fun AuraWaveLogo(modifier: Modifier = Modifier, size: Dp = 36.dp) {
  Canvas(modifier = modifier.size(size)) {
    val w = this.size.width
    val h = this.size.height
    val mid = h / 2f
    val path =
      Path().apply {
        moveTo(w * 0.06f, mid)
        lineTo(w * 0.22f, mid)
        lineTo(w * 0.34f, h * 0.22f)
        lineTo(w * 0.48f, h * 0.80f)
        lineTo(w * 0.62f, h * 0.16f)
        lineTo(w * 0.75f, h * 0.66f)
        lineTo(w * 0.84f, mid)
        lineTo(w * 0.94f, mid)
      }
    val gradient =
      Brush.horizontalGradient(listOf(AuraCyanBright, AuraElectricBlue, AuraViolet))
    // Soft outer glow
    drawPath(
      path = path,
      brush = gradient,
      style = Stroke(width = w * 0.17f, cap = StrokeCap.Round, join = StrokeJoin.Round),
      alpha = 0.28f,
    )
    // Sharp inner waveform
    drawPath(
      path = path,
      brush = gradient,
      style = Stroke(width = w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
  }
}

@Composable
fun AuraStatusPill(
  text: String,
  isActive: Boolean = true,
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null,
) {
  val isDark = LocalIsDarkTheme.current
  val dotColor = if (isActive) AuraEmeraldLive else AuraCyanBright
  Surface(
    modifier =
      modifier.then(
        if (onClick != null) Modifier.minimumInteractiveComponentSize().clickable { onClick() }
        else Modifier
      ),
    shape = RoundedCornerShape(999.dp),
    color = if (isDark) Color(0xCC0D122C) else Color(0xFFF3F4F6),
    border = BorderStroke(1.dp, if (isDark) AuraGlassBorder else MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Box(
        modifier = Modifier.size(9.dp).clip(CircleShape).background(dotColor)
      )
      Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
      )
    }
  }
}

@Composable
fun AuraGlassCard(
  modifier: Modifier = Modifier,
  cornerRadius: Dp = 20.dp,
  highlighted: Boolean = false,
  content: @Composable BoxScope.() -> Unit,
) {
  val isDark = LocalIsDarkTheme.current
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(cornerRadius),
    color = if (isDark) AuraGlassFill else MaterialTheme.colorScheme.surfaceContainerLow,
    border =
      BorderStroke(
        1.dp,
        if (highlighted) MaterialTheme.colorScheme.primary
        else if (isDark) AuraGlassBorder else MaterialTheme.colorScheme.outlineVariant,
      ),
  ) {
    Box(content = content)
  }
}

@Composable
fun AuraUserUtterancePill(
  text: String,
  modifier: Modifier = Modifier,
) {
  val isDark = LocalIsDarkTheme.current
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(999.dp),
    color = if (isDark) Color(0xCC13193B) else Color(0xFFF3F4F6),
    border = BorderStroke(1.dp, if (isDark) AuraGlassBorder else MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.PersonOutline,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(18.dp),
      )
      Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun AuraAssistantReplyPill(
  text: String,
  showCheck: Boolean = true,
  modifier: Modifier = Modifier,
) {
  val isDark = LocalIsDarkTheme.current
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(999.dp),
    color = if (isDark) Color(0xD9151B42) else Color(0xFFFFFFFF),
    border = BorderStroke(1.dp, Brush.horizontalGradient(listOf(Color(0xFF9278EF), AuraElectricBlue, AuraCyan))),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier =
          Modifier.size(28.dp)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(AuraViolet, AuraElectricBlue))),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.AutoAwesome,
          contentDescription = null,
          tint = Color.White,
          modifier = Modifier.size(16.dp),
        )
      }
      Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f, fill = false),
      )
      if (showCheck) {
        Box(
          modifier =
            Modifier.size(24.dp)
              .clip(CircleShape)
              .background(Color(0x3322D3EE)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = AuraCyanBright,
            modifier = Modifier.size(16.dp),
          )
        }
      }
    }
  }
}

/**
 * Signature centerpiece glowing microphone orb flanked by symmetrical animated
 * violet (left) and cyan (right) equalizer waveform bars.
 */
@Composable
fun AuraVoiceOrb(
  isListening: Boolean,
  isSpeaking: Boolean,
  isThinking: Boolean,
  rmsLevel: Float = 0f,
  orbSize: Dp = 128.dp,
  showWaveforms: Boolean = true,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val infinite = rememberInfiniteTransition(label = "aura_orb_anim")
  val pulse by
    infinite.animateFloat(
      initialValue = 0.94f,
      targetValue = 1.07f,
      animationSpec = infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
      label = "orb_pulse",
    )
  val eqPhase by
    infinite.animateFloat(
      initialValue = 0f,
      targetValue = (2f * PI).toFloat(),
      animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
      label = "eq_phase",
    )

  val energy =
    when {
      isListening -> 0.55f + (rmsLevel.coerceIn(0f, 1f) * 0.45f)
      isSpeaking -> 0.78f
      isThinking -> 0.46f
      else -> 0.24f
    }

  Row(
    modifier = modifier,
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Center,
  ) {
    if (showWaveforms) {
      WaveformBars(
        isLeft = true,
        phase = eqPhase,
        energy = energy,
        modifier = Modifier.width(86.dp).height(orbSize * 0.76f),
      )
      Spacer(modifier = Modifier.width(12.dp))
    }

    Box(
      modifier =
        Modifier.size(orbSize + 36.dp)
          .clip(CircleShape)
          .clickable { onClick() }
          .testTag("aura_voice_orb_button"),
      contentAlignment = Alignment.Center,
    ) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val baseR = orbSize.toPx() / 2f

        // Ambient violet→cyan outer bloom
        drawCircle(
          brush =
            Brush.radialGradient(
              colors =
                listOf(
                  (if (isSpeaking) AuraCyanBright else AuraViolet).copy(alpha = 0.42f * pulse),
                  AuraElectricBlue.copy(alpha = 0.22f),
                  Color.Transparent,
                ),
              center = c,
              radius = baseR * 1.40f * pulse,
            ),
          radius = baseR * 1.40f * pulse,
          center = c,
        )

        // Glowing gradient ring
        val ringBrush =
          Brush.linearGradient(
            colors = listOf(AuraPinkGlow, AuraViolet, AuraElectricBlue, AuraCyanBright),
            start = Offset(c.x - baseR, c.y),
            end = Offset(c.x + baseR, c.y),
          )
        drawCircle(
          brush =
            Brush.radialGradient(
              colors = listOf(Color(0xFF4F46E5), Color(0xFF2563EB), Color(0xFF0E1B4D)),
              center = Offset(c.x - baseR * 0.22f, c.y - baseR * 0.22f),
              radius = baseR * 1.15f,
            ),
          radius = baseR * 0.90f,
          center = c,
        )
        drawCircle(
          brush = ringBrush,
          radius = baseR * 0.96f,
          center = c,
          style = Stroke(width = 7.dp.toPx()),
          alpha = 0.92f,
        )
        drawCircle(
          brush = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.72f), AuraCyanBright.copy(alpha = 0.45f))),
          radius = baseR * 0.91f,
          center = c,
          style = Stroke(width = 1.6.dp.toPx()),
        )
      }

      Icon(
        imageVector = Icons.Rounded.Mic,
        contentDescription = if (isListening) "Listening — tap to stop" else "Tap to speak",
        tint = Color.White,
        modifier = Modifier.size(orbSize * 0.40f),
      )
    }

    if (showWaveforms) {
      Spacer(modifier = Modifier.width(12.dp))
      WaveformBars(
        isLeft = false,
        phase = eqPhase,
        energy = energy,
        modifier = Modifier.width(86.dp).height(orbSize * 0.76f),
      )
    }
  }
}

@Composable
private fun WaveformBars(
  isLeft: Boolean,
  phase: Float,
  energy: Float,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier) {
    val count = 16
    val step = size.width / count
    val barW = (step * 0.46f).coerceAtLeast(2.dp.toPx())
    val midY = size.height / 2f

    for (i in 0 until count) {
      // Envelope peaks near the orb edge and tapers gracefully outward
      val norm = if (isLeft) (i + 1).toFloat() / count else (count - i).toFloat() / count
      val envelope = norm * norm * (1.2f - norm * 0.25f)
      val wave = abs(sin(phase * 1.4f + i * 0.62f + if (isLeft) 0f else 0.9f))
      val h = (size.height * (0.10f + 0.86f * envelope * (0.35f + 0.65f * wave) * energy))
        .coerceIn(4.dp.toPx(), size.height)

      val color =
        if (isLeft) {
          androidx.compose.ui.graphics.lerp(AuraViolet, AuraPinkGlow, norm * 0.55f)
        } else {
          androidx.compose.ui.graphics.lerp(AuraElectricBlue, AuraCyanBright, 1f - norm * 0.35f)
        }

      drawRoundRect(
        color = color.copy(alpha = 0.32f + 0.68f * norm),
        topLeft = Offset(i * step + (step - barW) / 2f, midY - h / 2f),
        size = Size(barW, h),
        cornerRadius = CornerRadius(barW / 2f, barW / 2f),
      )
    }
  }
}

@Composable
fun AuraGradientPillButton(
  label: String,
  isStopStyle: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier =
      modifier
        .clip(RoundedCornerShape(999.dp))
        .background(Color(0x331B255E))
        .padding(5.dp),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      modifier =
        Modifier.minimumInteractiveComponentSize()
          .height(48.dp)
          .clip(RoundedCornerShape(999.dp))
          .clickable { onClick() },
      shape = RoundedCornerShape(999.dp),
      color = Color.Transparent,
      border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
    ) {
      Row(
        modifier =
          Modifier.background(
            Brush.horizontalGradient(listOf(AuraViolet, AuraBrightBlue, AuraElectricBlue))
          ).padding(horizontal = 32.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = if (isStopStyle) Icons.Rounded.Stop else Icons.Rounded.Mic,
          contentDescription = null,
          tint = Color.White,
          modifier = Modifier.size(18.dp),
        )
        Text(
          text = label,
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
          color = Color.White,
        )
      }
    }
  }
}
