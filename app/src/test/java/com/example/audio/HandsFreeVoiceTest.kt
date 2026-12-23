package com.example.audio

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.actions.WakePhraseDetector
import com.example.proactive.ProactivePreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class HandsFreeVoiceTest {

  @Test
  fun stripWakePrefixExtractsCommandCleanly() {
    assertEquals(
      "set an alarm for 7 AM",
      WakePhraseDetector.stripWakePrefix("Hey Cole, set an alarm for 7 AM", "Cole"),
    )
    assertEquals(
      "turn on the flashlight",
      WakePhraseDetector.stripWakePrefix("OK coal turn on the flashlight", "Cole"),
    )
    assertEquals(
      "what's my battery",
      WakePhraseDetector.stripWakePrefix("Hey Nova, what's my battery", "Nova"),
    )
    assertEquals(
      "play jazz",
      WakePhraseDetector.stripWakePrefix("Cole, play jazz", "Cole"),
    )
    assertEquals(
      "",
      WakePhraseDetector.stripWakePrefix("Hey Cole", "Cole"),
    )
  }

  @Test
  fun standbyAndApprovalCommandsMatchAccurately() {
    assertTrue(WakePhraseDetector.matchesStandbyCommand("stop listening"))
    assertTrue(WakePhraseDetector.matchesStandbyCommand("Okay Cole go to sleep"))
    assertTrue(WakePhraseDetector.matchesStandbyCommand("never mind"))
    assertFalse(WakePhraseDetector.matchesStandbyCommand("set a timer for five minutes"))

    assertTrue(WakePhraseDetector.matchesConfirmCommand("yes"))
    assertTrue(WakePhraseDetector.matchesConfirmCommand("Go ahead and do it"))
    assertTrue(WakePhraseDetector.matchesConfirmCommand("approve"))
    assertFalse(WakePhraseDetector.matchesConfirmCommand("what is the weather"))

    assertTrue(WakePhraseDetector.matchesDenyCommand("no"))
    assertTrue(WakePhraseDetector.matchesDenyCommand("cancel that"))
    assertTrue(WakePhraseDetector.matchesDenyCommand("deny"))
    assertFalse(WakePhraseDetector.matchesDenyCommand("add milk to groceries"))
  }

  @Test
  fun handsFreePreferencesDefaultToZeroTouchAndPersistUpdates() {
    val ctx = ApplicationProvider.getApplicationContext<Context>()
    assertTrue(ProactivePreferences.isHandsFreeAlwaysListenEnabled(ctx))
    assertTrue(ProactivePreferences.isAutoContinueVoiceEnabled(ctx))
    assertTrue(ProactivePreferences.isBackgroundSpokenReplyEnabled(ctx))
    assertFalse(ProactivePreferences.isPreferOfflineRecognitionEnabled(ctx))
    assertEquals("Cole", ProactivePreferences.getCustomWakeWord(ctx))

    ProactivePreferences.setHandsFreeAlwaysListenEnabled(ctx, false)
    ProactivePreferences.setAutoContinueVoiceEnabled(ctx, false)
    ProactivePreferences.setBackgroundSpokenReplyEnabled(ctx, false)
    ProactivePreferences.setPreferOfflineRecognitionEnabled(ctx, true)
    ProactivePreferences.setCustomWakeWord(ctx, "Nova")

    assertFalse(ProactivePreferences.isHandsFreeAlwaysListenEnabled(ctx))
    assertFalse(ProactivePreferences.isAutoContinueVoiceEnabled(ctx))
    assertFalse(ProactivePreferences.isBackgroundSpokenReplyEnabled(ctx))
    assertTrue(ProactivePreferences.isPreferOfflineRecognitionEnabled(ctx))
    assertEquals("Nova", ProactivePreferences.getCustomWakeWord(ctx))
  }
}
