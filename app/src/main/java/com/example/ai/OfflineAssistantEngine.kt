package com.example.ai

import com.example.actions.PlannedAction
import com.example.actions.PlannedActionType
import com.example.data.AgentMemory
import com.example.data.AgentMission
import com.example.data.UserList
import com.example.data.UserNote
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Honest on-device offline assistant engine that runs with zero internet connection.
 * Handles device intents (alarms, timers, reminders, smart home handoff), local notes/lists,
 * goals, saved memories, time/date, and simple math — never fabricating cloud knowledge.
 */
object OfflineAssistantEngine {
  const val MODEL_ID = "offline-local"

  fun handleTurn(
    utterance: String,
    notes: List<UserNote>,
    lists: List<UserList>,
    memories: List<AgentMemory>,
    openGoals: List<AgentMission>,
    fallbackReason: String = "Working offline",
  ): ConversationalTurnPlan {
    val raw = utterance.trim()
    val lower = raw.lowercase()

    // 1. Compound or single Alarm
    val alarmMatch = Regex("(?:alarm|wake me).*?(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?").find(lower)
    val actions = mutableListOf<PlannedAction>()
    val spokenParts = mutableListOf<String>()

    if (alarmMatch != null) {
      var h = alarmMatch.groupValues[1].toIntOrNull() ?: 7
      val m = alarmMatch.groupValues[2].toIntOrNull() ?: 0
      val ampm = alarmMatch.groupValues[3]
      if (ampm == "pm" && h < 12) h += 12
      if (ampm == "am" && h == 12) h = 0
      actions += PlannedAction(type = PlannedActionType.SET_ALARM, title = "Alarm", hour = h.coerceIn(0, 23), minute = m.coerceIn(0, 59))
      spokenParts += String.format(Locale.US, "Opened Clock for a %02d:%02d alarm.", h.coerceIn(0, 23), m.coerceIn(0, 59))
    }

    // 2. Timer
    val timerMatch = Regex("timer.*?(?:for\\s+)?(\\d+)\\s*(second|sec|s|minute|min|m|hour|hr|h)").find(lower)
    if (timerMatch != null) {
      val amount = timerMatch.groupValues[1].toIntOrNull() ?: 5
      val unit = timerMatch.groupValues[2]
      val seconds =
        when {
          unit.startsWith("h") -> amount * 3600
          unit.startsWith("m") -> amount * 60
          else -> amount
        }
      actions += PlannedAction(type = PlannedActionType.SET_TIMER, title = "Timer", durationSeconds = seconds)
      spokenParts += "Opened Clock to start your timer."
    }

    // 3. Calendar / Reminder
    if (lower.startsWith("remind me") || lower.contains("add calendar") || lower.contains("schedule ")) {
      val title =
        raw.replace(Regex("^(?:remind me to|remind me|add calendar event|schedule)\\s+", RegexOption.IGNORE_CASE), "")
          .trim()
          .ifEmpty { "Reminder" }
      actions += PlannedAction(type = PlannedActionType.ADD_CALENDAR_EVENT, title = title, startOffsetMinutes = 60)
      spokenParts += "Opened Calendar to save \"$title\"."
    }

    // 4. Smart home handoff
    if (listOf("light", "lamp", "thermostat", "heat", "ac ", "fan", "jazz", "tv").any { it in lower }) {
      actions += PlannedAction(type = PlannedActionType.SMART_HOME_HANDOFF, title = raw.take(50), deviceHint = raw.take(40))
      spokenParts += "Queued that smart home request for the Google Home app."
    }

    // 5. Camera check
    if (listOf("camera", "package", "driveway", "front door").any { it in lower }) {
      actions += PlannedAction(type = PlannedActionType.CAMERA_CHECK, title = "Camera check", deviceHint = "Camera")
      spokenParts += "To check a camera while offline, open Google Home or attach a snapshot once back online."
    }

    // 6. Add item to list
    val addListMatch = Regex("add\\s+(.+?)\\s+to\\s+(?:my\\s+)?(.+?)(?:\\s+list)?$", RegexOption.IGNORE_CASE).find(raw)
    if (addListMatch != null) {
      val rawItems = addListMatch.groupValues[1]
      val listName = addListMatch.groupValues[2].trim().ifEmpty { "My List" }
      val items =
        rawItems
          .split(Regex(",|\\band\\b", RegexOption.IGNORE_CASE))
          .map { it.trim() }
          .filter { it.isNotEmpty() }
      if (items.isNotEmpty()) {
        actions += PlannedAction(type = PlannedActionType.ADD_LIST_ITEM, title = "Add to $listName", listName = listName, items = items)
        spokenParts += "Added ${items.joinToString(", ")} to $listName."
      }
    }

    // 7. Check off list item
    val checkMatch = Regex("(?:check off|mark done|cross off)\\s+(.+?)(?:\\s+from\\s+(.+))?$", RegexOption.IGNORE_CASE).find(raw)
    if (checkMatch != null) {
      val item = checkMatch.groupValues[1].trim()
      val listName = checkMatch.groupValues[2].trim()
      actions += PlannedAction(type = PlannedActionType.CHECK_LIST_ITEM, title = item, listName = listName, items = listOf(item))
      spokenParts += "Checked off $item."
    }

    // 8. Save note
    val noteMatch = Regex("^(?:note:?|take a note:?|save note:?)\\s+(.+)$", RegexOption.IGNORE_CASE).find(raw)
    if (noteMatch != null) {
      val body = noteMatch.groupValues[1].trim()
      actions += PlannedAction(type = PlannedActionType.CREATE_NOTE, title = body.take(28), body = body)
      spokenParts += "Saved that note locally on your device."
    }

    // 9. Create goal
    val goalMatch = Regex("^(?:new goal|add goal|goal):?\\s+(.+)$", RegexOption.IGNORE_CASE).find(raw)
    if (goalMatch != null) {
      val title = goalMatch.groupValues[1].trim()
      actions += PlannedAction(type = PlannedActionType.CREATE_GOAL, title = title, body = title)
      spokenParts += "Added \"$title\" to your local Goals."
    }

    if (actions.isNotEmpty()) {
      return ConversationalTurnPlan(
        spokenReply = spokenParts.joinToString(" ") + " (Offline Mode)",
        actions = actions,
        modelUsed = MODEL_ID,
      )
    }

    // 10. Read back Time / Date
    if (lower.contains("what time") || lower == "time" || lower.contains("current time")) {
      val timeStr = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
      return ConversationalTurnPlan("It's $timeStr right now. ($fallbackReason)", emptyList(), MODEL_ID)
    }
    if (lower.contains("what day") || lower.contains("today's date") || lower == "date") {
      val dateStr = SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.getDefault()).format(Date())
      return ConversationalTurnPlan("Today is $dateStr. ($fallbackReason)", emptyList(), MODEL_ID)
    }

    // 11. Basic local arithmetic (e.g., "24 * 6", "100 - 37", "15 + 29")
    val mathMatch = Regex("^\\s*(?:what(?:'s| is)\\s+)?(-?\\d+(?:\\.\\d+)?)\\s*([+\\-*/x×÷])\\s*(-?\\d+(?:\\.\\d+)?)\\s*\\??\\s*$", RegexOption.IGNORE_CASE).find(raw)
    if (mathMatch != null) {
      val a = mathMatch.groupValues[1].toDoubleOrNull()
      val op = mathMatch.groupValues[2].lowercase()
      val b = mathMatch.groupValues[3].toDoubleOrNull()
      if (a != null && b != null) {
        val result =
          when (op) {
            "+" -> a + b
            "-" -> a - b
            "*", "x", "×" -> a * b
            "/", "÷" -> if (b != 0.0) a / b else null
            else -> null
          }
        if (result != null) {
          val clean = if (result % 1.0 == 0.0) result.toLong().toString() else String.format(Locale.US, "%.4f", result).trimEnd('0').trimEnd('.')
          return ConversationalTurnPlan("$a $op $b = $clean. ($fallbackReason)", emptyList(), MODEL_ID)
        }
      }
    }

    // 12. Read back local workspace data (notes, lists, goals, memories)
    if (lower.contains("my list") || lower.contains("show list") || lower.contains("grocer")) {
      if (lists.isEmpty()) return ConversationalTurnPlan("You don't have any saved lists yet. Try saying \"Add milk to groceries\".", emptyList(), MODEL_ID)
      val summary = lists.take(3).joinToString("\n") { l ->
        val openItems = l.items.filter { !it.checked }.joinToString(", ") { it.text }.ifEmpty { "all done" }
        "• ${l.name}: $openItems"
      }
      return ConversationalTurnPlan("Here are your local lists:\n$summary", emptyList(), MODEL_ID)
    }

    if (lower.contains("my note") || lower.contains("show note")) {
      if (notes.isEmpty()) return ConversationalTurnPlan("No saved notes yet. Say \"Note: buy coffee beans\" anytime.", emptyList(), MODEL_ID)
      val summary = notes.take(4).joinToString("\n") { "• ${it.title}: ${it.body.take(80)}" }
      return ConversationalTurnPlan("Here are your saved notes:\n$summary", emptyList(), MODEL_ID)
    }

    if (lower.contains("my goal") || lower.contains("open goal")) {
      val active = openGoals.filter { !it.done }
      if (active.isEmpty()) return ConversationalTurnPlan("No open goals right now. Say \"New goal: ...\" to add one offline.", emptyList(), MODEL_ID)
      val summary = active.take(5).joinToString("\n") { "• ${it.title}" }
      return ConversationalTurnPlan("Your open goals:\n$summary", emptyList(), MODEL_ID)
    }

    if (lower.contains("memor") || lower.contains("what do you remember")) {
      val active = memories.filter { it.active }
      if (active.isEmpty()) return ConversationalTurnPlan("No active memories stored yet.", emptyList(), MODEL_ID)
      val summary = active.take(5).joinToString("\n") { "• ${it.title}: ${it.content}" }
      return ConversationalTurnPlan("Saved on-device memories:\n$summary", emptyList(), MODEL_ID)
    }

    if (lower.contains("who are you") || lower.contains("introduce yourself") || lower.contains("what can you do")) {
      return ConversationalTurnPlan(
        spokenReply = AdaptiveBrain.buildIntroduction("Cole"),
        actions = emptyList(),
        modelUsed = MODEL_ID,
      )
    }

    return ConversationalTurnPlan(
      spokenReply =
        "I'm in Offline Mode ($fallbackReason), so I can't reach cloud Gemini for open-ended answers right now. I can still set alarms/timers, create reminders, save notes & lists, control your phone, check your goals and memories, tell the time, and do quick math—and I'll switch back to cloud AI automatically once you're online.",
      actions = emptyList(),
      modelUsed = MODEL_ID,
    )
  }
}
