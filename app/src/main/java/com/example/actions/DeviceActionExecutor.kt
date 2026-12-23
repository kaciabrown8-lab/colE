package com.example.actions

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.view.KeyEvent
import java.util.Calendar

private const val GOOGLE_HOME_PACKAGE = "com.google.android.apps.chromecast.app"

enum class PlannedActionType {
  SET_ALARM,
  SET_TIMER,
  ADD_CALENDAR_EVENT,
  CREATE_NOTE,
  UPDATE_NOTE,
  ADD_LIST_ITEM,
  CHECK_LIST_ITEM,
  CREATE_GOAL,
  SMART_HOME_HANDOFF,
  CAMERA_CHECK,
}

data class PlannedAction(
  val type: PlannedActionType,
  val title: String = "",
  val body: String = "",
  val listName: String = "",
  val items: List<String> = emptyList(),
  val hour: Int = -1,
  val minute: Int = 0,
  val durationSeconds: Int = 0,
  val startOffsetMinutes: Int = 60,
  val deviceHint: String = "",
)

data class ExecutedActionResult(
  val label: String,
  val detail: String,
  val succeeded: Boolean,
  val canOpenGoogleHome: Boolean = false,
  val needsPhotoAttach: Boolean = false,
)

object WakePhraseDetector {
  private fun normalize(transcript: String): String =
    transcript
      .lowercase()
      .replace(Regex("[^a-z0-9\\s']"), " ")
      .replace(Regex("\\s+"), " ")
      .trim()

  private fun buildCandidates(agentName: String): Set<String> = buildSet {
    add("cole")
    add("coal") // common STT homophone for Cole
    add("relay")
    add("hermes")
    val fullName = agentName.lowercase().trim()
    if (fullName.isNotEmpty()) {
      add(fullName)
      fullName.split(" ").firstOrNull()?.takeIf { it.length >= 3 }?.let { add(it) }
    }
  }

  /**
   * Matches background wake words such as "Hey Cole", "Hi Cole", "OK Cole".
   */
  fun matchesWakeWord(transcript: String, agentName: String = "Cole"): Boolean {
    val clean = normalize(transcript)
    if (clean.isEmpty()) return false
    val candidates = buildCandidates(agentName)
    return candidates.any { name ->
      clean.contains("hey $name") ||
        clean.contains("hi $name") ||
        clean.contains("ok $name") ||
        clean.contains("okay $name")
    }
  }

  /**
   * Matches phrases like "Hey Cole, let's chat" or "Hey Relay, let's talk"
   * while ignoring normal sentences.
   */
  fun matchesLiveTrigger(transcript: String, agentName: String): Boolean {
    val clean = normalize(transcript)
    if (clean.isEmpty()) return false

    val triggerEndings = listOf("let's chat", "lets chat", "let us chat", "let's talk", "lets talk", "live chat")
    val hasEnding = triggerEndings.any { clean.contains(it) }
    if (!hasEnding) return false

    return matchesWakeWord(clean, agentName)
  }

  /**
   * Strips leading wake phrase ("Hey Cole", "Hi Cole", "OK Cole", or direct "Cole,")
   * and returns the spoken command remainder, if any.
   */
  fun stripWakePrefix(transcript: String, agentName: String = "Cole"): String {
    val candidates = buildCandidates(agentName).sortedByDescending { it.length }
    val escaped = candidates.joinToString("|") { Regex.escape(it) }
    val greetingWake = Regex("^.*?(?:hey|hi|ok|okay)\\s+(?:$escaped)\\b[,.:;!?\\s]*", RegexOption.IGNORE_CASE)
    val strippedGreeting = transcript.replace(greetingWake, "").trim()
    if (strippedGreeting != transcript.trim()) {
      return strippedGreeting
    }
    val directWake = Regex("^(?:$escaped)\\b[,.:;!?\\s]+", RegexOption.IGNORE_CASE)
    return transcript.replace(directWake, "").trim()
  }

  /**
   * Matches spoken phrases that return Cole to passive wake-word standby without touching buttons.
   */
  fun matchesStandbyCommand(transcript: String): Boolean {
    val clean = normalize(transcript)
    if (clean.isEmpty()) return false
    val standbyPhrases = listOf(
      "stop listening",
      "go to sleep",
      "stand by",
      "standby",
      "pause listening",
      "never mind",
      "nevermind",
      "that's all",
      "thats all",
      "you can stop",
      "dismiss",
      "bye cole",
      "goodbye cole",
      "sleep mode",
    )
    return standbyPhrases.any { clean == it || clean.contains(it) }
  }

  /**
   * Matches short spoken confirmations for pending hands-free background approvals.
   */
  fun matchesConfirmCommand(transcript: String): Boolean {
    val clean = normalize(transcript)
    if (clean.isEmpty()) return false
    val exact = setOf("yes", "yeah", "yep", "sure", "ok", "okay", "approve", "approved", "confirm", "do it", "go ahead", "run it", "yes please", "allow")
    if (clean in exact) return true
    return clean.startsWith("yes ") || clean.startsWith("approve ") || clean.startsWith("go ahead") || clean.startsWith("confirm ")
  }

  /**
   * Matches short spoken denials for pending hands-free background approvals.
   */
  fun matchesDenyCommand(transcript: String): Boolean {
    val clean = normalize(transcript)
    if (clean.isEmpty()) return false
    val exact = setOf("no", "nope", "deny", "denied", "cancel", "stop", "don't", "dont", "reject", "no thanks", "skip")
    if (clean in exact) return true
    return clean.startsWith("no ") || clean.startsWith("deny ") || clean.startsWith("cancel ") || clean.startsWith("don't ")
  }
}

object DeviceActionExecutor {
  fun launchAlarm(context: Context, hour: Int, minute: Int, label: String): ExecutedActionResult {
    val safeHour = hour.coerceIn(0, 23)
    val safeMinute = minute.coerceIn(0, 59)
    val formatted = String.format("%02d:%02d", safeHour, safeMinute)
    return runCatching {
      val intent =
        Intent(AlarmClock.ACTION_SET_ALARM).apply {
          putExtra(AlarmClock.EXTRA_HOUR, safeHour)
          putExtra(AlarmClock.EXTRA_MINUTES, safeMinute)
          if (label.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, label.take(60))
          putExtra(AlarmClock.EXTRA_SKIP_UI, false)
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      if (intent.resolveActivity(context.packageManager) != null) {
        context.startActivity(intent)
        ExecutedActionResult(
          label = "Alarm • $formatted",
          detail = if (label.isNotBlank()) "Opened Clock for \"$label\"" else "Opened Clock to confirm alarm",
          succeeded = true,
        )
      } else {
        ExecutedActionResult(
          label = "Alarm • $formatted",
          detail = "No Clock app found on this device to confirm $formatted",
          succeeded = false,
        )
      }
    }.getOrElse {
      ExecutedActionResult("Alarm • $formatted", "Could not open Clock app", false)
    }
  }

  fun launchTimer(context: Context, durationSeconds: Int, label: String): ExecutedActionResult {
    val safeSeconds = durationSeconds.coerceAtLeast(1)
    val mins = safeSeconds / 60
    val secs = safeSeconds % 60
    val readable = if (mins > 0 && secs > 0) "${mins}m ${secs}s" else if (mins > 0) "${mins} min" else "${secs}s"
    return runCatching {
      val intent =
        Intent(AlarmClock.ACTION_SET_TIMER).apply {
          putExtra(AlarmClock.EXTRA_LENGTH, safeSeconds)
          if (label.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, label.take(60))
          putExtra(AlarmClock.EXTRA_SKIP_UI, false)
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      if (intent.resolveActivity(context.packageManager) != null) {
        context.startActivity(intent)
        ExecutedActionResult(
          label = "Timer • $readable",
          detail = if (label.isNotBlank()) "Opened Clock for \"$label\"" else "Opened Clock to start timer",
          succeeded = true,
        )
      } else {
        ExecutedActionResult(
          label = "Timer • $readable",
          detail = "No Clock app found on this device to start $readable timer",
          succeeded = false,
        )
      }
    }.getOrElse {
      ExecutedActionResult("Timer • $readable", "Could not open Clock app", false)
    }
  }

  fun launchCalendarEvent(
    context: Context,
    title: String,
    description: String,
    startOffsetMinutes: Int,
  ): ExecutedActionResult {
    val cleanTitle = title.ifBlank { "Reminder" }.take(80)
    val startCal = Calendar.getInstance().apply { add(Calendar.MINUTE, startOffsetMinutes.coerceAtLeast(5)) }
    val endCal = (startCal.clone() as Calendar).apply { add(Calendar.MINUTE, 30) }
    return runCatching {
      val intent =
        Intent(Intent.ACTION_INSERT).apply {
          data = CalendarContract.Events.CONTENT_URI
          putExtra(CalendarContract.Events.TITLE, cleanTitle)
          if (description.isNotBlank()) putExtra(CalendarContract.Events.DESCRIPTION, description.take(400))
          putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startCal.timeInMillis)
          putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endCal.timeInMillis)
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      if (intent.resolveActivity(context.packageManager) != null) {
        context.startActivity(intent)
        ExecutedActionResult(
          label = "Calendar • $cleanTitle",
          detail = "Opened Calendar to save event",
          succeeded = true,
        )
      } else {
        ExecutedActionResult(
          label = "Calendar • $cleanTitle",
          detail = "No Calendar app available on this device",
          succeeded = false,
        )
      }
    }.getOrElse {
      ExecutedActionResult("Calendar • $cleanTitle", "Could not open Calendar app", false)
    }
  }

  fun openGoogleHomeApp(context: Context): Boolean {
    return runCatching {
      val launch = context.packageManager.getLaunchIntentForPackage(GOOGLE_HOME_PACKAGE)
      if (launch != null) {
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launch)
        true
      } else {
        false
      }
    }.getOrDefault(false)
  }

  fun isGoogleHomeInstalled(context: Context): Boolean =
    runCatching { context.packageManager.getLaunchIntentForPackage(GOOGLE_HOME_PACKAGE) != null }.getOrDefault(false)

  fun searchWeb(context: Context, query: String): ExecutedActionResult {
    val cleanQuery = query.trim()
    return runCatching {
      val searchIntent =
        Intent(Intent.ACTION_WEB_SEARCH).apply {
          putExtra(SearchManager.QUERY, cleanQuery.ifEmpty { "today weather" })
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      if (searchIntent.resolveActivity(context.packageManager) != null) {
        context.startActivity(searchIntent)
        ExecutedActionResult("Web Search", "Opened search for \"${cleanQuery.ifEmpty { "today weather" }}\"", true)
      } else {
        val url = "https://www.google.com/search?q=" + Uri.encode(cleanQuery.ifEmpty { "today weather" })
        val browser = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        context.startActivity(browser)
        ExecutedActionResult("Web Search", "Opened browser search", true)
      }
    }.getOrElse {
      ExecutedActionResult("Web Search", "Could not open a browser or search app", false)
    }
  }

  fun playMusic(context: Context): ExecutedActionResult {
    return runCatching {
      val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
      audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY))
      audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY))
      val musicIntent =
        Intent(Intent.ACTION_MAIN).apply {
          addCategory(Intent.CATEGORY_APP_MUSIC)
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      if (musicIntent.resolveActivity(context.packageManager) != null) {
        context.startActivity(musicIntent)
      }
      ExecutedActionResult("Play Music", "Sent play signal to media player", true)
    }.getOrElse {
      ExecutedActionResult("Play Music", "No active media player responded", false)
    }
  }

  fun pauseMusic(context: Context): ExecutedActionResult {
    return runCatching {
      val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
      audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE))
      audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE))
      ExecutedActionResult("Pause Music", "Sent pause signal to active media", true)
    }.getOrElse {
      ExecutedActionResult("Pause Music", "Could not pause media playback", false)
    }
  }

  fun openVolumePanel(context: Context): ExecutedActionResult {
    return runCatching {
      val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
      audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI)
      ExecutedActionResult("Volume", "Opened device volume controls", true)
    }.getOrElse {
      ExecutedActionResult("Volume", "Could not display system volume panel", false)
    }
  }
}
