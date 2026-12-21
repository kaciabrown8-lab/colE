package com.example.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput

/**
 * Ultron-inspired Page Object abstractions over Compose semantics testTags.
 * Keeps UI test scenarios readable, stateless, and decoupled from node selectors.
 */
class ConsolePage(private val rule: ComposeContentTestRule) {
  val briefingCard get() = rule.onNodeWithTag("proactive_briefing_card")
  val thumbsUpButton get() = rule.onNodeWithTag("briefing_thumbs_up")
  val thumbsDownButton get() = rule.onNodeWithTag("briefing_thumbs_down")
  val readBriefingButton get() = rule.onNodeWithTag("briefing_read_aloud")
  val readerBar get() = rule.onNodeWithTag("voice_reader_bar")
  val readerPlayPauseButton get() = rule.onNodeWithTag("reader_play_pause_button")
  val readerSpeedButton get() = rule.onNodeWithTag("reader_speed_button")
  val readerCloseButton get() = rule.onNodeWithTag("reader_close_button")
  val promptInput get() = rule.onNodeWithTag("prompt_input")

  fun assertBriefingVisible(): ConsolePage = apply {
    briefingCard.assertIsDisplayed()
  }

  fun markBriefingHelpful(): ConsolePage = apply {
    thumbsUpButton.performClick()
  }

  fun markBriefingNotHelpful(): ConsolePage = apply {
    thumbsDownButton.performClick()
  }

  fun tapReadBriefingAloud(): ConsolePage = apply {
    readBriefingButton.performClick()
  }

  fun assertReaderBarVisible(): ConsolePage = apply {
    readerBar.assertIsDisplayed()
  }

  fun cycleReaderSpeed(): ConsolePage = apply {
    readerSpeedButton.performClick()
  }

  fun closeReader(): ConsolePage = apply {
    readerCloseButton.performClick()
  }

  fun assertPromptContains(expected: String): ConsolePage = apply {
    promptInput.assertTextContains(expected, substring = true)
  }
}

class AgentsPage(private val rule: ComposeContentTestRule) {
  val precisionLabel get() = rule.onNodeWithTag("proactive_precision_label")
  val sceneInput get() = rule.onNodeWithTag("proactive_scene_input")
  val runNowButton get() = rule.onNodeWithTag("run_proactive_now_button")
  val accessReaderSwitch get() = rule.onNodeWithTag("access_reader_mode_switch")

  private fun scrollToTag(tag: String) {
    rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag(tag))
  }

  fun assertPrecisionText(substring: String): AgentsPage = apply {
    scrollToTag("proactive_precision_label")
    precisionLabel.assertTextContains(substring, substring = true)
  }

  fun enterSceneNote(note: String): AgentsPage = apply {
    scrollToTag("proactive_scene_input")
    sceneInput.performScrollTo().performTextInput(note)
  }

  fun triggerCheckIn(): AgentsPage = apply {
    scrollToTag("run_proactive_now_button")
    runNowButton.performScrollTo().performClick()
  }

  fun toggleAccessReaderMode(): AgentsPage = apply {
    scrollToTag("access_reader_mode_switch")
    accessReaderSwitch.performScrollTo().performClick()
  }
}
