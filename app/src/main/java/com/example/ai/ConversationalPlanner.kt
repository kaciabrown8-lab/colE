package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.actions.PlannedAction
import com.example.actions.PlannedActionType
import com.example.data.AgentMemory
import com.example.data.AgentMessage
import com.example.data.AgentMission
import com.example.data.AgentProfile
import com.example.data.UserList
import com.example.data.UserNote
import com.example.proactive.ResponseCalibration
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val PLANNER_TAG = "ConversationalPlanner"
private const val PLANNER_PRIMARY = "gemini-4-hydrogen"
private const val PLANNER_FALLBACK = "gemini-3.5-flash-lite"
private const val PLANNER_PRIMARY_MS = 22_000L
private const val PLANNER_FALLBACK_MS = 32_000L

data class ConversationalTurnPlan(
  val spokenReply: String,
  val actions: List<PlannedAction>,
  val modelUsed: String = PLANNER_PRIMARY,
)

class ConversationalPlanner {
  private val actionItemSchema =
    Schema.obj(
      properties =
        mapOf(
          "type" to
            Schema.enumeration(
              values = PlannedActionType.entries.map { it.name },
              description = "Action identifier",
            ),
          "title" to Schema.string(description = "Short label for the action"),
          "body" to Schema.string(description = "Note body, event detail, or room summary"),
          "listName" to Schema.string(description = "Name of target list"),
          "items" to Schema.array(items = Schema.string(), description = "Checklist item strings"),
          "hour" to Schema.integer(description = "Hour 0-23 for alarm"),
          "minute" to Schema.integer(description = "Minute 0-59 for alarm"),
          "durationSeconds" to Schema.integer(description = "Timer duration in seconds"),
          "startOffsetMinutes" to Schema.integer(description = "Minutes until calendar event"),
          "deviceHint" to Schema.string(description = "Device or room label"),
        ),
      optionalProperties =
        listOf(
          "body",
          "listName",
          "items",
          "hour",
          "minute",
          "durationSeconds",
          "startOffsetMinutes",
          "deviceHint",
        ),
    )

  private val turnSchema =
    Schema.obj(
      properties =
        mapOf(
          "reply" to Schema.string(description = "Natural conversational answer suitable for audio playback"),
          "actions" to Schema.array(items = actionItemSchema, description = "Final intended actions after any corrections"),
        )
    )

  private fun cfg(level: ThinkingLevel) =
    generationConfig {
      responseMimeType = "application/json"
      responseSchema = turnSchema
      maxOutputTokens = 4096
      thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

  private val primary by lazy {
    Firebase.ai.generativeModel(modelName = PLANNER_PRIMARY, generationConfig = cfg(ThinkingLevel.LOW))
  }

  private val fallback by lazy {
    Firebase.ai.generativeModel(modelName = PLANNER_FALLBACK, generationConfig = cfg(ThinkingLevel.MINIMAL))
  }

  private fun isTransient(err: Exception): Boolean {
    if (err is RequestTimeoutException || err is QuotaExceededException) return true
    if (err is ServerException) {
      val msg = err.message.orEmpty().lowercase()
      if ("app check" in msg || Regex("\\b(?:400|401|403)\\b").containsMatchIn(msg)) return false
      return Regex("\\b(?:429|503|504)\\b").containsMatchIn(msg) ||
        listOf("unavailable", "overloaded", "quota", "rate limit", "deadline exceeded").any { it in msg }
    }
    return false
  }

  suspend fun planTurn(
    agent: AgentProfile,
    userUtterance: String,
    attachedImage: Bitmap?,
    history: List<AgentMessage>,
    memories: List<AgentMemory>,
    notes: List<UserNote>,
    lists: List<UserList>,
    openGoals: List<AgentMission>,
    responseCalibration: ResponseCalibration,
    isLiveVoice: Boolean,
    preferredModel: ModelOption = ModelOption.FLASH_LITE,
  ): ConversationalTurnPlan {
    val ctxHistory =
      history.takeLast(12).joinToString("\n") { "${it.role}: ${it.content.take(320)}" }.ifBlank { "None" }
    val ctxMem =
      memories.filter { it.active }.take(6).joinToString("\n") { "- ${it.title}: ${it.content}" }.ifBlank { "None" }
    val ctxNotes =
      notes.take(6).joinToString("\n") { "- ${it.title}: ${it.body.take(120)}" }.ifBlank { "None" }
    val ctxLists =
      lists.take(6).joinToString("\n") { l ->
        val entries = l.items.take(8).joinToString(", ") { (if (it.checked) "[x] " else "[ ] ") + it.text }
        "- ${l.name}: $entries"
      }.ifBlank { "None" }
    val ctxGoals =
      openGoals.filter { !it.done }.take(4).joinToString("\n") { "- ${it.title}" }.ifBlank { "None" }
    val toneNotes = responseCalibration.toDirectiveLines().joinToString("\n") { "- $it" }

    val brainConfig = BrainPreferences.state.value
    val activeMode =
      AdaptiveBrain.detectMode(
        utterance = userUtterance,
        pinnedMode = brainConfig.pinnedMode,
      )
    val brainBlock =
      AdaptiveBrain.buildPersonalityBlock(
        agentName = agent.name,
        activeMode = activeMode,
        config = brainConfig,
        isLiveVoice = isLiveVoice,
      )

    val cognitiveTrace =
      CognitivePipeline.analyze(
        input = userUtterance,
        memories = memories,
        openGoals = openGoals,
        hasImage = attachedImage != null,
        hasDocument = userUtterance.contains("[Attached File:"),
        isVoiceInput = isLiveVoice,
        config = brainConfig,
      )

    val instructions =
      buildString {
        appendLine(brainBlock)
        appendLine()
        appendLine(cognitiveTrace.toPromptAddendum())
        appendLine()
        appendLine("Persona: ${agent.name} (${agent.role})")
        if (isLiveVoice) {
          appendLine("Channel: Live voice dialogue. Keep answers brief (1-3 natural sentences) unless deep detail is requested.")
        }
        appendLine("Rules:")
        appendLine("1. Parse compound requests into separate action items.")
        appendLine("2. Honor self-corrections in the same sentence and only output the final intended action.")
        appendLine("3. Use prior messages, saved notes, and lists to resolve follow-up references.")
        appendLine("4. Physical home hardware control is NOT directly bridged; emit SMART_HOME_HANDOFF and inform the user it is queued for Google Home handoff.")
        appendLine("5. For camera checks: inspect attachedImage if provided; otherwise emit CAMERA_CHECK and ask the user to attach a frame or open Google Home.")
        appendLine("6. Emit SET_ALARM, SET_TIMER, or ADD_CALENDAR_EVENT for scheduling requests.")
        appendLine("7. Emit CREATE_NOTE, UPDATE_NOTE, ADD_LIST_ITEM, or CHECK_LIST_ITEM for notes and lists.")
        appendLine("8. Emit CREATE_GOAL when the user delegates a multi-step objective.")
        if (toneNotes.isNotBlank()) {
          appendLine("Calibration:\n$toneNotes")
        }
        appendLine("\nMemories:\n$ctxMem\n\nNotes:\n$ctxNotes\n\nLists:\n$ctxLists\n\nGoals:\n$ctxGoals\n\nRecent Turns:\n$ctxHistory\n\nUser Input:\n$userUtterance")
      }

    val payload =
      content("user") {
        if (attachedImage != null) image(attachedImage)
        text(instructions)
      }

    val useFlashFirst = preferredModel == ModelOption.FLASH_LITE
    val firstModel = if (useFlashFirst) fallback else primary
    val firstName = if (useFlashFirst) PLANNER_FALLBACK else PLANNER_PRIMARY
    val secondModel = if (useFlashFirst) primary else fallback
    val secondName = if (useFlashFirst) PLANNER_PRIMARY else PLANNER_FALLBACK

    val (raw, usedModel) =
      try {
        val out =
          withTimeout(PLANNER_PRIMARY_MS) {
            val sb = StringBuilder()
            firstModel.generateContentStream(payload).collect { sb.append(it.text.orEmpty()) }
            sb.toString()
          }
        out to firstName
      } catch (e: TimeoutCancellationException) {
        currentCoroutineContext().ensureActive()
        Log.w(PLANNER_TAG, "Primary $firstName timed out; trying $secondName", e)
        val out =
          withTimeout(PLANNER_FALLBACK_MS) {
            val sb = StringBuilder()
            secondModel.generateContentStream(payload).collect { sb.append(it.text.orEmpty()) }
            sb.toString()
          }
        out to secondName
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        if (!isTransient(e)) throw e
        Log.w(PLANNER_TAG, "Primary $firstName transient failure; trying $secondName", e)
        val out =
          withTimeout(PLANNER_FALLBACK_MS) {
            val sb = StringBuilder()
            secondModel.generateContentStream(payload).collect { sb.append(it.text.orEmpty()) }
            sb.toString()
          }
        out to secondName
      }

    return parseJsonPlan(raw, usedModel)
  }

  companion object {
    fun parseJsonPlan(rawJson: String, modelUsed: String = PLANNER_PRIMARY): ConversationalTurnPlan {
      if (rawJson.isBlank()) {
        return ConversationalTurnPlan("I didn't receive a reply—try asking again.", emptyList(), modelUsed)
      }
      val root = JSONObject(rawJson)
      val reply = root.optString("reply", "").trim().ifEmpty { "Ready whenever you are." }
      val arr = root.optJSONArray("actions") ?: JSONArray()
      val actions =
        (0 until arr.length()).mapNotNull { i ->
          val o = arr.optJSONObject(i) ?: return@mapNotNull null
          val typeName = o.optString("type").trim().uppercase()
          val type = PlannedActionType.entries.firstOrNull { it.name == typeName } ?: return@mapNotNull null
          val itemsArr = o.optJSONArray("items") ?: JSONArray()
          val items =
            (0 until itemsArr.length()).mapNotNull { j -> itemsArr.optString(j).takeIf { it.isNotBlank() } }
          PlannedAction(
            type = type,
            title = o.optString("title").trim(),
            body = o.optString("body").trim(),
            listName = o.optString("listName").trim(),
            items = items,
            hour = o.optInt("hour", -1),
            minute = o.optInt("minute", 0),
            durationSeconds = o.optInt("durationSeconds", 0),
            startOffsetMinutes = o.optInt("startOffsetMinutes", 60),
            deviceHint = o.optString("deviceHint").trim(),
          )
        }
      return ConversationalTurnPlan(reply, actions, modelUsed)
    }
  }
}
