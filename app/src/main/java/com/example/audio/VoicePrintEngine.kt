package com.example.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private const val VOICEPRINT_PREFS = "relay_voiceprint_prefs"
private const val KEY_PROFILE_JSON = "voiceprint_profile_json"
private const val KEY_VOICE_GATE_ENABLED = "voiceprint_gate_enabled"
private const val KEY_MATCH_THRESHOLD = "voiceprint_match_threshold"

const val VOICEPRINT_SAMPLE_RATE = 16_000
private const val FRAME_SIZE = 512
private const val BAND_COUNT = 12

// Logarithmic center frequencies spanning core human speech formants (140 Hz - 4.2 kHz)
private val SPECTRAL_BAND_FREQS =
  doubleArrayOf(
    140.0, 210.0, 300.0, 420.0, 580.0, 800.0,
    1100.0, 1480.0, 1950.0, 2550.0, 3300.0, 4200.0,
  )

data class VoicePrintFeatures(
  val pitchHz: Float,
  val spectralEnvelope: List<Float>, // L2-normalized 12-band log energy
  val zeroCrossingRate: Float,
  val voicedRatio: Float,
  val rmsEnergy: Float,
  val voicedFrameCount: Int,
)

data class VoicePrintProfile(
  val ownerName: String,
  val sampleCount: Int,
  val pitchHz: Float,
  val pitchMinHz: Float,
  val pitchMaxHz: Float,
  val spectralEnvelope: List<Float>,
  val zeroCrossingRate: Float,
  val voicedRatio: Float,
  val updatedAtMs: Long,
) {
  val timbreLabel: String
    get() =
      when {
        pitchHz <= 0f -> "Balanced"
        pitchHz < 135f -> "Deep / Warm"
        pitchHz < 175f -> "Mid-Low / Grounded"
        pitchHz < 225f -> "Mid / Clear"
        else -> "Bright / Light"
      }

  val cadenceLabel: String
    get() =
      when {
        voicedRatio < 0.32f -> "Measured"
        voicedRatio < 0.56f -> "Natural"
        else -> "Expressive / Flowing"
      }
}

data class VoiceMatchResult(
  val similarityPercent: Int,
  val pitchDeltaHz: Float,
  val spectralScore: Float,
  val isMatch: Boolean,
  val measuredPitchHz: Float,
  val summary: String,
)

data class VoiceRecordingOutcome(
  val features: VoicePrintFeatures?,
  val errorMessage: String? = null,
)

data class CalibrationPrompt(
  val id: Int,
  val title: String,
  val phrase: String,
  val hint: String,
)

/**
 * Real on-device acoustic voiceprint analyzer and matcher using AudioRecord PCM frames.
 * Extracts fundamental pitch (autocorrelation), 12-band formant spectral envelope (Goertzel DFT),
 * zero-crossing rate, and voiced cadence completely locally on the device.
 */
object VoicePrintEngine {
  val calibrationPrompts: List<CalibrationPrompt> =
    listOf(
      CalibrationPrompt(
        id = 1,
        title = "Wake Phrase",
        phrase = "Hey Cole, I'm ready to get started today.",
        hint = "Say it in your normal speaking voice from arm's length.",
      ),
      CalibrationPrompt(
        id = 2,
        title = "Natural Command",
        phrase = "Set a reminder for tomorrow morning and turn on the lights.",
        hint = "Speak at your everyday pace so Cole learns your cadence.",
      ),
      CalibrationPrompt(
        id = 3,
        title = "Conversation Sample",
        phrase = "Give me a quick summary of my goals and what's next.",
        hint = "Final check to lock in your personal tone and pitch range.",
      ),
    )

  /**
   * Captures real microphone PCM audio for [durationMs], reports normalized live RMS level (0..1),
   * and returns the extracted acoustic features. Requires RECORD_AUDIO permission.
   */
  @SuppressLint("MissingPermission")
  suspend fun recordAndExtract(
    durationMs: Long = 3_200L,
    sampleRate: Int = VOICEPRINT_SAMPLE_RATE,
    onRmsLevel: (Float) -> Unit = {},
    onProgress: (Float) -> Unit = {},
  ): VoiceRecordingOutcome =
    withContext(Dispatchers.IO) {
      val minBuf =
        AudioRecord.getMinBufferSize(
          sampleRate,
          AudioFormat.CHANNEL_IN_MONO,
          AudioFormat.ENCODING_PCM_16BIT,
        )
      if (minBuf <= 0) {
        return@withContext VoiceRecordingOutcome(
          features = null,
          errorMessage = "Audio recording is not supported on this device.",
        )
      }

      val bufferSize = maxOf(minBuf * 2, sampleRate)
      val recorder =
        runCatching {
          AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize,
          )
        }.getOrNull()

      if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
        runCatching { recorder?.release() }
        return@withContext VoiceRecordingOutcome(
          features = null,
          errorMessage = "Could not open the microphone. Close other mic apps and try again.",
        )
      }

      val totalTargetSamples = ((sampleRate * durationMs) / 1000L).toInt().coerceAtLeast(FRAME_SIZE * 4)
      val captured = ShortArray(totalTargetSamples)
      var offset = 0
      val chunk = ShortArray(FRAME_SIZE)

      try {
        recorder.startRecording()
        val deadlineMs = System.currentTimeMillis() + durationMs + 1_200L
        while (offset < totalTargetSamples && System.currentTimeMillis() < deadlineMs) {
          val read = recorder.read(chunk, 0, minOf(chunk.size, totalTargetSamples - offset))
          if (read > 0) {
            System.arraycopy(chunk, 0, captured, offset, read)
            offset += read

            var sumSq = 0.0
            for (i in 0 until read) {
              val v = chunk[i] / 32768.0
              sumSq += v * v
            }
            val rms = sqrt(sumSq / read).toFloat()
            val normLevel = (rms * 6.5f).coerceIn(0f, 1f)
            withContext(Dispatchers.Main) {
              onRmsLevel(normLevel)
              onProgress((offset.toFloat() / totalTargetSamples.toFloat()).coerceIn(0f, 1f))
            }
          }
        }
      } catch (e: Exception) {
        return@withContext VoiceRecordingOutcome(
          features = null,
          errorMessage = e.localizedMessage ?: "Microphone capture failed.",
        )
      } finally {
        runCatching {
          recorder.stop()
          recorder.release()
        }
        withContext(Dispatchers.Main) { onRmsLevel(0f) }
      }

      if (offset < FRAME_SIZE * 2) {
        return@withContext VoiceRecordingOutcome(
          features = null,
          errorMessage = "Not enough audio captured. Please speak closer to the mic.",
        )
      }

      val trimmed = captured.copyOf(offset)
      val features = extractFeatures(trimmed, sampleRate)
      if (features.voicedFrameCount < 3) {
        return@withContext VoiceRecordingOutcome(
          features = null,
          errorMessage = "No clear voice detected. Speak a bit louder and try again.",
        )
      }
      VoiceRecordingOutcome(features = features)
    }

  /**
   * Pure Kotlin DSP extraction from raw 16-bit mono PCM samples.
   * Safe for unit testing with deterministic waveforms on JVM.
   */
  fun extractFeatures(samples: ShortArray, sampleRate: Int = VOICEPRINT_SAMPLE_RATE): VoicePrintFeatures {
    if (samples.size < FRAME_SIZE) {
      return VoicePrintFeatures(
        pitchHz = 0f,
        spectralEnvelope = List(BAND_COUNT) { 0f },
        zeroCrossingRate = 0f,
        voicedRatio = 0f,
        rmsEnergy = 0f,
        voicedFrameCount = 0,
      )
    }

    val hop = FRAME_SIZE / 2
    val pitches = mutableListOf<Double>()
    val bandSums = DoubleArray(BAND_COUNT)
    var totalFrames = 0
    var voicedFrames = 0
    var zcrSum = 0.0
    var rmsSum = 0.0

    val frame = DoubleArray(FRAME_SIZE)
    val window = DoubleArray(FRAME_SIZE) { i ->
      0.5 - 0.5 * cos(2.0 * PI * i / (FRAME_SIZE - 1))
    }

    var start = 0
    while (start + FRAME_SIZE <= samples.size) {
      totalFrames++
      var sumSq = 0.0
      var crossings = 0
      var prev = samples[start].toDouble()
      for (i in 0 until FRAME_SIZE) {
        val raw = samples[start + i].toDouble() / 32768.0
        frame[i] = raw * window[i]
        sumSq += raw * raw
        if (i > 0 && ((prev >= 0 && raw < 0) || (prev < 0 && raw >= 0))) {
          crossings++
        }
        prev = raw
      }
      val frameRms = sqrt(sumSq / FRAME_SIZE)
      rmsSum += frameRms

      // Energy gate to separate voiced speech from silence/background hum
      if (frameRms > 0.015) {
        voicedFrames++
        zcrSum += crossings.toDouble() / FRAME_SIZE

        val pitch = estimatePitchAutocorrelation(frame, sampleRate)
        if (pitch in 70.0..420.0) {
          pitches.add(pitch)
        }

        for (b in 0 until BAND_COUNT) {
          val energy = goertzelPower(frame, SPECTRAL_BAND_FREQS[b], sampleRate)
          bandSums[b] += ln(1.0 + energy * 120.0)
        }
      }
      start += hop
    }

    val avgBands =
      if (voicedFrames > 0) {
        DoubleArray(BAND_COUNT) { b -> bandSums[b] / voicedFrames }
      } else {
        DoubleArray(BAND_COUNT)
      }
    val normEnvelope = l2Normalize(avgBands).map { it.toFloat() }
    val medianPitch =
      if (pitches.isNotEmpty()) {
        pitches.sorted()[pitches.size / 2].toFloat()
      } else {
        0f
      }
    val avgZcr = if (voicedFrames > 0) (zcrSum / voicedFrames).toFloat() else 0f
    val voicedRatio = if (totalFrames > 0) (voicedFrames.toFloat() / totalFrames.toFloat()) else 0f
    val avgRms = if (totalFrames > 0) (rmsSum / totalFrames).toFloat() else 0f

    return VoicePrintFeatures(
      pitchHz = medianPitch,
      spectralEnvelope = normEnvelope,
      zeroCrossingRate = avgZcr,
      voicedRatio = voicedRatio,
      rmsEnergy = avgRms,
      voicedFrameCount = voicedFrames,
    )
  }

  /**
   * Builds a personalized [VoicePrintProfile] by averaging all enrolled sample vectors.
   */
  fun buildProfile(
    ownerName: String,
    samples: List<VoicePrintFeatures>,
    nowMs: Long = System.currentTimeMillis(),
  ): VoicePrintProfile {
    require(samples.isNotEmpty()) { "At least one voice sample is required." }
    val validPitches = samples.map { it.pitchHz }.filter { it > 0f }
    val avgPitch = if (validPitches.isNotEmpty()) validPitches.average().toFloat() else 0f
    val minPitch = validPitches.minOrNull() ?: 0f
    val maxPitch = validPitches.maxOrNull() ?: 0f

    val sumBands = DoubleArray(BAND_COUNT)
    samples.forEach { sample ->
      for (b in 0 until BAND_COUNT) {
        sumBands[b] += sample.spectralEnvelope.getOrElse(b) { 0f }.toDouble()
      }
    }
    val mergedEnvelope = l2Normalize(sumBands).map { it.toFloat() }

    return VoicePrintProfile(
      ownerName = ownerName.trim().ifEmpty { "You" }.take(28),
      sampleCount = samples.size,
      pitchHz = avgPitch,
      pitchMinHz = minPitch,
      pitchMaxHz = maxPitch,
      spectralEnvelope = mergedEnvelope,
      zeroCrossingRate = samples.map { it.zeroCrossingRate }.average().toFloat(),
      voicedRatio = samples.map { it.voicedRatio }.average().toFloat(),
      updatedAtMs = nowMs,
    )
  }

  /**
   * Compares a live voice test sample against the enrolled [profile] and returns
   * a calibrated 0..100 match score combining spectral cosine similarity, pitch closeness,
   * and consonant zero-crossing ratio.
   */
  fun compare(
    profile: VoicePrintProfile,
    sample: VoicePrintFeatures,
    thresholdPercent: Int = 72,
  ): VoiceMatchResult {
    val spectralCos = cosineSimilarity(profile.spectralEnvelope, sample.spectralEnvelope).coerceIn(0f, 1f)
    val pitchDelta =
      if (profile.pitchHz > 0f && sample.pitchHz > 0f) abs(profile.pitchHz - sample.pitchHz) else 0f
    val pitchScore =
      if (profile.pitchHz > 0f && sample.pitchHz > 0f) {
        // 0 Hz diff -> 1.0, 60 Hz diff -> 0.5, >= 120 Hz diff -> 0.0
        (1f - (pitchDelta / 120f)).coerceIn(0f, 1f)
      } else {
        0.5f
      }
    val zcrDelta = abs(profile.zeroCrossingRate - sample.zeroCrossingRate)
    val zcrScore = (1f - (zcrDelta / 0.14f)).coerceIn(0f, 1f)

    // Weighted speaker verification score emphasizing vocal tract spectrum + pitch
    val combined = (spectralCos * 0.58f + pitchScore * 0.30f + zcrScore * 0.12f).coerceIn(0f, 1f)
    val percent = (combined * 100f).toInt().coerceIn(0, 100)
    val isMatch = percent >= thresholdPercent
    val summary =
      when {
        percent >= 85 -> "Strong match! Recognized as ${profile.ownerName}."
        isMatch -> "Recognized as ${profile.ownerName} ($percent% match)."
        percent >= 55 -> "Close, but slightly off ($percent%). Try speaking at your normal pace or re-enrolling."
        else -> "Different voice detected ($percent% match)."
      }

    return VoiceMatchResult(
      similarityPercent = percent,
      pitchDeltaHz = pitchDelta,
      spectralScore = spectralCos,
      isMatch = isMatch,
      measuredPitchHz = sample.pitchHz,
      summary = summary,
    )
  }

  private fun estimatePitchAutocorrelation(frame: DoubleArray, sampleRate: Int): Double {
    val minLag = (sampleRate / 420.0).toInt().coerceAtLeast(1)
    val maxLag = (sampleRate / 70.0).toInt().coerceAtMost(frame.size - 2)
    var bestLag = -1
    var bestCorr = 0.0
    var zeroLag = 0.0
    for (i in frame.indices) {
      zeroLag += frame[i] * frame[i]
    }
    if (zeroLag <= 1e-6) return 0.0

    for (lag in minLag..maxLag) {
      var corr = 0.0
      val limit = frame.size - lag
      for (i in 0 until limit) {
        corr += frame[i] * frame[i + lag]
      }
      val normalized = corr / zeroLag
      if (normalized > bestCorr) {
        bestCorr = normalized
        bestLag = lag
      }
    }
    // Require clear periodicity so unvoiced noise/fricatives don't corrupt pitch
    return if (bestLag > 0 && bestCorr >= 0.30) {
      sampleRate.toDouble() / bestLag.toDouble()
    } else {
      0.0
    }
  }

  private fun goertzelPower(frame: DoubleArray, targetFreqHz: Double, sampleRate: Int): Double {
    val n = frame.size
    val k = (0.5 + (n * targetFreqHz) / sampleRate).toInt()
    val omega = (2.0 * PI * k) / n
    val coeff = 2.0 * cos(omega)
    var q0 = 0.0
    var q1 = 0.0
    var q2 = 0.0
    for (sample in frame) {
      q0 = coeff * q1 - q2 + sample
      q2 = q1
      q1 = q0
    }
    return (q1 * q1 + q2 * q2 - q1 * q2 * coeff) / (n * n)
  }

  private fun l2Normalize(values: DoubleArray): DoubleArray {
    var sumSq = 0.0
    for (v in values) sumSq += v * v
    val mag = sqrt(sumSq)
    if (mag <= 1e-9) return DoubleArray(values.size)
    return DoubleArray(values.size) { i -> values[i] / mag }
  }

  private fun cosineSimilarity(a: List<Float>, b: List<Float>): Float {
    val len = minOf(a.size, b.size)
    if (len == 0) return 0f
    var dot = 0.0
    var magA = 0.0
    var magB = 0.0
    for (i in 0 until len) {
      val av = a[i].toDouble()
      val bv = b[i].toDouble()
      dot += av * bv
      magA += av * av
      magB += bv * bv
    }
    val denom = sqrt(magA) * sqrt(magB)
    return if (denom <= 1e-9) 0f else (dot / denom).toFloat()
  }

  fun toJson(profile: VoicePrintProfile): String =
    JSONObject()
      .put("ownerName", profile.ownerName)
      .put("sampleCount", profile.sampleCount)
      .put("pitchHz", profile.pitchHz.toDouble())
      .put("pitchMinHz", profile.pitchMinHz.toDouble())
      .put("pitchMaxHz", profile.pitchMaxHz.toDouble())
      .put("zeroCrossingRate", profile.zeroCrossingRate.toDouble())
      .put("voicedRatio", profile.voicedRatio.toDouble())
      .put("updatedAtMs", profile.updatedAtMs)
      .put("spectralEnvelope", JSONArray().apply { profile.spectralEnvelope.forEach { put(it.toDouble()) } })
      .toString()

  fun fromJson(raw: String?): VoicePrintProfile? {
    if (raw.isNullOrBlank()) return null
    return runCatching {
      val obj = JSONObject(raw)
      val arr = obj.optJSONArray("spectralEnvelope") ?: return null
      val env = List(arr.length()) { idx -> arr.optDouble(idx, 0.0).toFloat() }
      VoicePrintProfile(
        ownerName = obj.optString("ownerName", "You").ifBlank { "You" },
        sampleCount = obj.optInt("sampleCount", 0),
        pitchHz = obj.optDouble("pitchHz", 0.0).toFloat(),
        pitchMinHz = obj.optDouble("pitchMinHz", 0.0).toFloat(),
        pitchMaxHz = obj.optDouble("pitchMaxHz", 0.0).toFloat(),
        spectralEnvelope = env,
        zeroCrossingRate = obj.optDouble("zeroCrossingRate", 0.0).toFloat(),
        voicedRatio = obj.optDouble("voicedRatio", 0.0).toFloat(),
        updatedAtMs = obj.optLong("updatedAtMs", 0L),
      )
    }.getOrNull()
  }
}

object VoicePrintStore {
  fun loadProfile(context: Context): VoicePrintProfile? {
    val raw =
      context
        .getSharedPreferences(VOICEPRINT_PREFS, Context.MODE_PRIVATE)
        .getString(KEY_PROFILE_JSON, null)
    return VoicePrintEngine.fromJson(raw)
  }

  fun saveProfile(context: Context, profile: VoicePrintProfile) {
    context
      .getSharedPreferences(VOICEPRINT_PREFS, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_PROFILE_JSON, VoicePrintEngine.toJson(profile))
      .apply()
  }

  fun clearProfile(context: Context) {
    context
      .getSharedPreferences(VOICEPRINT_PREFS, Context.MODE_PRIVATE)
      .edit()
      .remove(KEY_PROFILE_JSON)
      .putBoolean(KEY_VOICE_GATE_ENABLED, false)
      .apply()
  }

  fun isVoiceGateEnabled(context: Context): Boolean =
    context
      .getSharedPreferences(VOICEPRINT_PREFS, Context.MODE_PRIVATE)
      .getBoolean(KEY_VOICE_GATE_ENABLED, false)

  fun setVoiceGateEnabled(context: Context, enabled: Boolean) {
    context
      .getSharedPreferences(VOICEPRINT_PREFS, Context.MODE_PRIVATE)
      .edit()
      .putBoolean(KEY_VOICE_GATE_ENABLED, enabled)
      .apply()
  }

  fun getMatchThreshold(context: Context): Int =
    context
      .getSharedPreferences(VOICEPRINT_PREFS, Context.MODE_PRIVATE)
      .getInt(KEY_MATCH_THRESHOLD, 72)
      .coerceIn(50, 92)

  fun setMatchThreshold(context: Context, percent: Int) {
    context
      .getSharedPreferences(VOICEPRINT_PREFS, Context.MODE_PRIVATE)
      .edit()
      .putInt(KEY_MATCH_THRESHOLD, percent.coerceIn(50, 92))
      .apply()
  }
}
