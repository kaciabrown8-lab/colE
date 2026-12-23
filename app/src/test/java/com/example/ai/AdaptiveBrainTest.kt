package com.example.ai

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class AdaptiveBrainTest {

  @Test
  fun detectModeCoversAllEightBehavioralModes() {
    assertEquals(AdaptiveMode.EMERGENCY, AdaptiveBrain.detectMode("There is smoke in the kitchen help right now"))
    assertEquals(AdaptiveMode.SUPPORTIVE, AdaptiveBrain.detectMode("I'm feeling really overwhelmed and stressed today"))
    assertEquals(AdaptiveMode.EDUCATIONAL, AdaptiveBrain.detectMode("Explain how quantum tunneling works for beginners"))
    assertEquals(AdaptiveMode.CREATIVE, AdaptiveBrain.detectMode("Let's brainstorm creative brand name ideas for a bakery"))
    assertEquals(AdaptiveMode.ANALYTICAL, AdaptiveBrain.detectMode("Debug this Kotlin stacktrace and compare trade-offs"))
    assertEquals(AdaptiveMode.PROFESSIONAL, AdaptiveBrain.detectMode("I want to start a business and draft a launch strategy"))
    assertEquals(AdaptiveMode.EXECUTION, AdaptiveBrain.detectMode("Set alarm for 7am and organize my checklist"))
    assertEquals(AdaptiveMode.CASUAL, AdaptiveBrain.detectMode("Hey, what's up?"))

    // Pinned mode overrides detection
    assertEquals(
      AdaptiveMode.ANALYTICAL,
      AdaptiveBrain.detectMode("Hey, what's up?", pinnedMode = AdaptiveMode.ANALYTICAL),
    )
  }

  @Test
  fun masterPromptEnforcesBoundariesAndPausesHumorInSeriousModes() {
    val cfg =
      BrainConfig(
        voicePersona = VoicePersona.CALM_MALE,
        proactivityLevel = ProactivityLevel.HIGH,
        humorEnabled = true,
      )
    val supportivePrompt =
      AdaptiveBrain.buildPersonalityBlock(
        agentName = "Cole",
        activeMode = AdaptiveMode.SUPPORTIVE,
        config = cfg,
        isLiveVoice = true,
      )
    assertTrue(supportivePrompt.contains("You are Cole"))
    assertTrue(supportivePrompt.contains("Satella"))
    assertTrue(supportivePrompt.contains("Merlin"))
    assertTrue(supportivePrompt.contains("Technologist"))
    assertTrue(supportivePrompt.contains("ONE consistent Cole voice"))
    assertTrue(supportivePrompt.contains("SUPPORTIVE"))
    assertTrue(supportivePrompt.contains("Humor: OFF"))
    assertTrue(supportivePrompt.contains("Calm Male"))
    assertTrue(supportivePrompt.contains("Never pretend an unverified action succeeded"))
  }

  @Test
  fun proactiveSuggestionRespectsLevelAndDismissedKeys() {
    val highCfg = BrainConfig(proactivityLevel = ProactivityLevel.HIGH)
    val suggestion =
      AdaptiveBrain.suggestNextStep(
        utterance = "I want to start a small coffee business",
        activeMode = AdaptiveMode.PROFESSIONAL,
        config = highCfg,
      )
    assertNotNull(suggestion)
    assertEquals("pro_roadmap", suggestion!!.key)

    val dismissedCfg = highCfg.copy(dismissedSuggestionKeys = setOf("pro_roadmap"))
    assertNull(
      AdaptiveBrain.suggestNextStep(
        utterance = "I want to start a small coffee business",
        activeMode = AdaptiveMode.PROFESSIONAL,
        config = dismissedCfg,
      )
    )

    val lowCfg = BrainConfig(proactivityLevel = ProactivityLevel.LOW)
    assertNull(
      AdaptiveBrain.suggestNextStep(
        utterance = "I want to start a small coffee business",
        activeMode = AdaptiveMode.PROFESSIONAL,
        config = lowCfg,
      )
    )
  }

  @Test
  fun brainPreferencesPersistAndResetDismissedSuggestions() {
    val ctx = RuntimeEnvironment.getApplication()
    val custom =
      BrainConfig(
        pinnedMode = AdaptiveMode.CREATIVE,
        voicePersona = VoicePersona.CALM_MALE,
        proactivityLevel = ProactivityLevel.BALANCED,
        humorEnabled = false,
      )
    BrainPreferences.save(ctx, custom)
    val reloaded = BrainPreferences.load(ctx)
    assertEquals(AdaptiveMode.CREATIVE, reloaded.pinnedMode)
    assertEquals(VoicePersona.CALM_MALE, reloaded.voicePersona)
    assertEquals(ProactivityLevel.BALANCED, reloaded.proactivityLevel)
    assertEquals(false, reloaded.humorEnabled)

    val afterDismiss = BrainPreferences.dismissSuggestion(ctx, "pro_roadmap")
    assertTrue("pro_roadmap" in afterDismiss.dismissedSuggestionKeys)

    val afterReset = BrainPreferences.resetDismissedSuggestions(ctx)
    assertTrue(afterReset.dismissedSuggestionKeys.isEmpty())
  }
}
