package com.example.audio

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class VoicePrintEngineTest {

  private fun synthVoice(fundamentalHz: Double, harmonic2: Double = 0.5, harmonic3: Double = 0.25, durationSec: Double = 0.5): ShortArray {
    val total = (VOICEPRINT_SAMPLE_RATE * durationSec).toInt()
    return ShortArray(total) { i ->
      val t = i.toDouble() / VOICEPRINT_SAMPLE_RATE
      val signal =
        sin(2.0 * PI * fundamentalHz * t) +
          harmonic2 * sin(2.0 * PI * (fundamentalHz * 2.0) * t) +
          harmonic3 * sin(2.0 * PI * (fundamentalHz * 3.0) * t)
      (signal * 7500.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }
  }

  @Test
  fun extractsDistinctPitchAndMatchesSameVoiceStrongly() {
    val sampleA1 = VoicePrintEngine.extractFeatures(synthVoice(140.0, harmonic2 = 0.6, harmonic3 = 0.2))
    val sampleA2 = VoicePrintEngine.extractFeatures(synthVoice(145.0, harmonic2 = 0.58, harmonic3 = 0.22))
    val sampleOther = VoicePrintEngine.extractFeatures(synthVoice(285.0, harmonic2 = 0.2, harmonic3 = 0.8))

    assertTrue("Expected ~140 Hz pitch, got ${sampleA1.pitchHz}", sampleA1.pitchHz in 125f..155f)
    assertTrue("Expected ~285 Hz pitch, got ${sampleOther.pitchHz}", sampleOther.pitchHz in 260f..310f)

    val profile = VoicePrintEngine.buildProfile("Alex", listOf(sampleA1, sampleA2))
    assertEquals("Alex", profile.ownerName)
    assertEquals(2, profile.sampleCount)
    assertEquals("Mid-Low / Grounded", profile.timbreLabel)

    val sameVoiceResult = VoicePrintEngine.compare(profile, sampleA2, thresholdPercent = 72)
    assertTrue("Same voice should match strongly: ${sameVoiceResult.similarityPercent}%", sameVoiceResult.isMatch)
    assertTrue("Expected >= 85%, got ${sameVoiceResult.similarityPercent}%", sameVoiceResult.similarityPercent >= 85)

    val otherVoiceResult = VoicePrintEngine.compare(profile, sampleOther, thresholdPercent = 72)
    assertFalse("Different voice should not match: ${otherVoiceResult.similarityPercent}%", otherVoiceResult.isMatch)
    assertTrue(
      "Same voice (${sameVoiceResult.similarityPercent}%) must score above different voice (${otherVoiceResult.similarityPercent}%)",
      sameVoiceResult.similarityPercent > otherVoiceResult.similarityPercent + 20,
    )
  }

  @Test
  fun silentBufferReportsNoVoicedFrames() {
    val silence = ShortArray(VOICEPRINT_SAMPLE_RATE / 2)
    val features = VoicePrintEngine.extractFeatures(silence)
    assertEquals(0, features.voicedFrameCount)
    assertEquals(0f, features.pitchHz, 0.01f)
  }

  @Test
  fun voicePrintStorePersistsAndClearsProfile() {
    val ctx = ApplicationProvider.getApplicationContext<Context>()
    VoicePrintStore.clearProfile(ctx)
    assertNull(VoicePrintStore.loadProfile(ctx))

    val sample = VoicePrintEngine.extractFeatures(synthVoice(210.0))
    val profile = VoicePrintEngine.buildProfile("Kacia", listOf(sample), nowMs = 1_700_000_000_000L)
    VoicePrintStore.saveProfile(ctx, profile)
    VoicePrintStore.setVoiceGateEnabled(ctx, true)
    VoicePrintStore.setMatchThreshold(ctx, 80)

    val loaded = VoicePrintStore.loadProfile(ctx)
    assertNotNull(loaded)
    assertEquals("Kacia", loaded?.ownerName)
    assertEquals(profile.pitchHz, loaded!!.pitchHz, 0.5f)
    assertEquals(12, loaded.spectralEnvelope.size)
    assertTrue(VoicePrintStore.isVoiceGateEnabled(ctx))
    assertEquals(80, VoicePrintStore.getMatchThreshold(ctx))

    VoicePrintStore.clearProfile(ctx)
    assertNull(VoicePrintStore.loadProfile(ctx))
    assertFalse(VoicePrintStore.isVoiceGateEnabled(ctx))
  }
}
