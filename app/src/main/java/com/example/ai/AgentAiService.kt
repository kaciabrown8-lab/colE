package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.AgentMemory
import com.example.data.AgentMessage
import com.example.data.AgentMission
import com.example.data.AgentProfile
import com.example.data.AgentSession
import com.example.data.AgentSkill
import com.example.data.BriefingDomain
import com.example.data.BriefingFeedback
import com.example.data.BriefingUrgency
import com.example.data.MemoryCategory
import com.example.data.MissionPriority
import com.example.data.ProactiveBriefing
import com.example.data.SkillCategory
import com.example.proactive.ResponseCalibration
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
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
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AgentAiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES =
  listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
  )

data class GeneratedMissionPlan(
  val title: String,
  val summary: String,
  val priority: MissionPriority,
  val steps: List<String>,
)

data class ExtractedMemory(
  val title: String,
  val content: String,
  val category: MemoryCategory,
)

data class GeneratedSkillDefinition(
  val name: String,
  val command: String,
  val category: SkillCategory,
  val description: String,
  val instructions: String,
)

data class GeneratedProactiveBriefing(
  val headline: String,
  val callout: String,
  val suggestedPrompt: String,
  val urgency: BriefingUrgency,
  val sceneDomain: BriefingDomain,
  val confidence: Long,
)

class AgentAiService {
  private val missionPlanSchema =
    Schema.obj(
      properties =
        mapOf(
          "title" to Schema.string(description = "Concise mission title under 80 characters"),
          "summary" to Schema.string(description = "Clear 1-2 sentence objective summary"),
          "priority" to
            Schema.enumeration(
              values = listOf("HIGH", "MEDIUM", "LOW"),
              description = "Urgency and impact priority",
            ),
          "steps" to
            Schema.array(
              items = Schema.string(description = "Concrete, actionable step"),
              description = "3 to 7 sequential execution steps",
            ),
        )
    )

  private val memoryExtractionSchema =
    Schema.obj(
      properties =
        mapOf(
          "title" to Schema.string(description = "Short memory label under 50 characters"),
          "content" to
            Schema.string(
              description = "Self-contained factual context or preference to remember"
            ),
          "category" to
            Schema.enumeration(
              values = listOf("PREFERENCE", "PROJECT", "WORKFLOW", "FACT"),
              description = "Best matching memory category",
            ),
        )
    )

  private val skillDefinitionSchema =
    Schema.obj(
      properties =
        mapOf(
          "name" to Schema.string(description = "Clear skill name under 50 characters"),
          "command" to Schema.string(description = "Lowercase slash command starting with / like /audit"),
          "category" to
            Schema.enumeration(
              values = listOf("CODING", "RESEARCH", "PRODUCTIVITY", "OPS"),
              description = "Skill category",
            ),
          "description" to Schema.string(description = "One-sentence summary of what the skill does"),
          "instructions" to Schema.string(description = "Procedural step-by-step playbook for the agent"),
        )
    )

  private val proactiveBriefingSchema =
    Schema.obj(
      properties =
        mapOf(
          "headline" to Schema.string(description = "Punchy proactive briefing headline under 90 chars"),
          "callout" to Schema.string(description = "1-2 sentence context-aware observation or nudge"),
          "suggestedPrompt" to Schema.string(description = "Ready-to-run prompt the user can send with one tap"),
          "urgency" to
            Schema.enumeration(
              values = listOf("FOCUS", "READY", "ALERT"),
              description = "FOCUS for high-priority unfinished steps, ALERT for overdue/blocked items, READY for general momentum",
            ),
          "sceneDomain" to
            Schema.enumeration(
              values = listOf("CODING", "WRITING", "OPS", "DAILY"),
              description = "Primary context domain of this proactive intervention",
            ),
          "confidence" to
            Schema.integer(
              description = "Estimated reward score (0-100) representing how useful and well-timed this proactive suggestion is",
            ),
        )
    )

  private fun structuredConfig(schema: Schema, level: ThinkingLevel, maxTokens: Int = 4096) =
    generationConfig {
      responseMimeType = "application/json"
      responseSchema = schema
      maxOutputTokens = maxTokens
      thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

  private val primaryMissionModel by lazy {
    Firebase.ai.generativeModel(
      modelName = PRIMARY_MODEL,
      generationConfig = structuredConfig(missionPlanSchema, ThinkingLevel.LOW),
    )
  }

  private val fallbackMissionModel by lazy {
    Firebase.ai.generativeModel(
      modelName = FALLBACK_MODEL,
      generationConfig = structuredConfig(missionPlanSchema, ThinkingLevel.MINIMAL),
    )
  }

  private val primaryMemoryModel by lazy {
    Firebase.ai.generativeModel(
      modelName = PRIMARY_MODEL,
      generationConfig = structuredConfig(memoryExtractionSchema, ThinkingLevel.LOW, 2048),
    )
  }

  private val fallbackMemoryModel by lazy {
    Firebase.ai.generativeModel(
      modelName = FALLBACK_MODEL,
      generationConfig = structuredConfig(memoryExtractionSchema, ThinkingLevel.MINIMAL, 2048),
    )
  }

  private val primarySkillModel by lazy {
    Firebase.ai.generativeModel(
      modelName = PRIMARY_MODEL,
      generationConfig = structuredConfig(skillDefinitionSchema, ThinkingLevel.LOW, 3072),
    )
  }

  private val fallbackSkillModel by lazy {
    Firebase.ai.generativeModel(
      modelName = FALLBACK_MODEL,
      generationConfig = structuredConfig(skillDefinitionSchema, ThinkingLevel.MINIMAL, 3072),
    )
  }

  private val primaryBriefingModel by lazy {
    Firebase.ai.generativeModel(
      modelName = PRIMARY_MODEL,
      generationConfig = structuredConfig(proactiveBriefingSchema, ThinkingLevel.LOW, 2048),
    )
  }

  private val fallbackBriefingModel by lazy {
    Firebase.ai.generativeModel(
      modelName = FALLBACK_MODEL,
      generationConfig = structuredConfig(proactiveBriefingSchema, ThinkingLevel.MINIMAL, 2048),
    )
  }

  private fun buildSystemDirective(
    agent: AgentProfile,
    activeMemories: List<AgentMemory>,
    enabledSkills: List<AgentSkill>,
    executionMode: AgentExecutionMode = AgentExecutionMode.CHAT,
    responseCalibration: ResponseCalibration = ResponseCalibration(),
    latestUserPrompt: String = "",
  ): Content {
    val brainConfig = BrainPreferences.state.value
    val adaptiveMode =
      AdaptiveBrain.detectMode(
        utterance = latestUserPrompt,
        pinnedMode = brainConfig.pinnedMode,
        executionMode = executionMode,
      )
    val brainBlock =
      AdaptiveBrain.buildPersonalityBlock(
        agentName = agent.name,
        activeMode = adaptiveMode,
        config = brainConfig,
        isLiveVoice = false,
      )
    val memorySection =
      if (activeMemories.isEmpty()) {
        "No pinned user memories are currently active."
      } else {
        activeMemories.joinToString(separator = "\n") { mem ->
          "- [${mem.category}] ${mem.title}: ${mem.content}"
        }
      }
    val skillsSection =
      if (enabledSkills.isEmpty()) {
        "No specialized Hermes skills enabled."
      } else {
        enabledSkills.joinToString(separator = "\n") { skill ->
          "- ${skill.command} (${skill.name}): ${skill.description}"
        }
      }
    val modeDirective =
      when (executionMode) {
        AgentExecutionMode.CHAT ->
          "Execution Mode: CHAT — respond naturally, concisely, and directly."
        AgentExecutionMode.RESEARCH ->
          "Execution Mode: RESEARCH — structure your answer with Key Findings, Trade-Offs, Assumptions/Risks, and Verification Steps."
        AgentExecutionMode.LOOP ->
          "Execution Mode: LOOP & EVALUATE — explicitly structure your turn as: 1) Draft Plan/Answer, 2) Critical Self-Evaluation (weak spots & edge cases), 3) Refined Final Output."
        AgentExecutionMode.SWARM ->
          "Execution Mode: SWARM — act as a focused specialist contributor inside a coordinated multi-agent team."
      }

    val calibrationLines = responseCalibration.toDirectiveLines()
    val calibrationSection =
      if (calibrationLines.isEmpty()) {
        ""
      } else {
        "\n\nResponse Calibration:\n" + calibrationLines.joinToString("\n") { "- $it" }
      }

    val cognitiveBlock =
      if (latestUserPrompt.isNotBlank()) {
        "\n\n" +
          CognitivePipeline.analyze(
            input = latestUserPrompt,
            memories = activeMemories,
            enabledSkills = enabledSkills,
            hasImage = false,
            hasDocument = latestUserPrompt.contains("[Attached File:"),
            config = brainConfig,
          ).toPromptAddendum()
      } else {
        ""
      }

    val directiveText =
      """
      |$brainBlock$cognitiveBlock
      |
      |Agent Identity: ${agent.name} (${agent.role})
      |Core Directive:
      |${agent.systemPrompt}
      |
      |$modeDirective
      |
      |Active Persistent User Memory Context:
      |$memorySection
      |
      |Available Hermes Agent Skills Toolkit:
      |$skillsSection
      |
      |Behavior Guidelines:
      |- Respond as an intelligent, proactive, grounded AI companion.
      |- Keep responses well-structured, concise when possible, and immediately useful on mobile.
      |- When a skill playbook is invoked, follow its procedural instructions faithfully.
      |- When analyzing screenshots, code, or logs, highlight the key insight first and propose concrete next actions.$calibrationSection
      """.trimMargin()
    return content { text(directiveText) }
  }

  private fun createChatModel(
    modelName: String,
    level: ThinkingLevel,
    systemDirective: Content,
  ): GenerativeModel =
    Firebase.ai.generativeModel(
      modelName = modelName,
      generationConfig = generationConfig { thinkingConfig = thinkingConfig { thinkingLevel = level } },
      systemInstruction = systemDirective,
    )

  private fun isTransientAiFailure(e: Exception): Boolean {
    if (e is RequestTimeoutException || e is QuotaExceededException) {
      return true
    }
    if (e is ServerException) {
      val message = e.message.orEmpty().lowercase()
      if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
        return false
      }
      return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
        TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
    }
    return false
  }

  private suspend fun <T> runWithFallback(
    primary: GenerativeModel,
    fallback: GenerativeModel,
    primaryModelName: String = PRIMARY_MODEL,
    fallbackModelName: String = FALLBACK_MODEL,
    block: suspend (GenerativeModel, String) -> T,
  ): Pair<T, String> {
    try {
      val result = withTimeout(PRIMARY_TIMEOUT_MS) { block(primary, primaryModelName) }
      return result to primaryModelName
    } catch (e: TimeoutCancellationException) {
      currentCoroutineContext().ensureActive()
      Log.w(TAG, "Primary model $primaryModelName timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      if (!isTransientAiFailure(e)) {
        throw e
      }
      Log.w(TAG, "Primary model $primaryModelName hit transient failure; falling back", e)
    }
    val fallbackResult = withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback, fallbackModelName) }
    return fallbackResult to fallbackModelName
  }

  suspend fun streamAgentReply(
    agent: AgentProfile,
    activeMemories: List<AgentMemory>,
    enabledSkills: List<AgentSkill>,
    invokedSkill: AgentSkill?,
    history: List<AgentMessage>,
    userPrompt: String,
    attachedImage: Bitmap?,
    executionMode: AgentExecutionMode = AgentExecutionMode.CHAT,
    antiAlgorithmSeed: CreativeSeed? = null,
    recentCreativeMoves: List<CreativeMoveEntry> = emptyList(),
    responseCalibration: ResponseCalibration = ResponseCalibration(),
    preferredModel: ModelOption = ModelOption.HYDROGEN,
    onPartialText: (String) -> Unit,
  ): Pair<String, String> {
    val systemDirective =
      buildSystemDirective(
        agent = agent,
        activeMemories = activeMemories,
        enabledSkills = enabledSkills,
        executionMode = executionMode,
        responseCalibration = responseCalibration,
        latestUserPrompt = userPrompt,
      )
    val useFlashFirst = preferredModel == ModelOption.FLASH_LITE
    val firstName = if (useFlashFirst) FALLBACK_MODEL else PRIMARY_MODEL
    val firstLevel = if (useFlashFirst) ThinkingLevel.MINIMAL else ThinkingLevel.LOW
    val secondName = if (useFlashFirst) PRIMARY_MODEL else FALLBACK_MODEL
    val secondLevel = if (useFlashFirst) ThinkingLevel.LOW else ThinkingLevel.MINIMAL
    val primary = createChatModel(firstName, firstLevel, systemDirective)
    val fallback = createChatModel(secondName, secondLevel, systemDirective)

    val chatHistory =
      history
        .takeLast(16)
        .filter { it.content.isNotBlank() }
        .map { msg ->
          val role = if (msg.role == "AGENT") "model" else "user"
          content(role) { text(msg.content) }
        }

    val antiAlgoBlock =
      if (antiAlgorithmSeed != null) {
        "\n\n" + AntiAlgorithmEngine.buildAntiAlgorithmBlock(antiAlgorithmSeed, recentCreativeMoves)
      } else {
        ""
      }

    val effectivePrompt =
      if (invokedSkill != null) {
        """
        |[INVOKED HERMES SKILL: ${invokedSkill.command} — ${invokedSkill.name}]
        |Skill Playbook Instructions:
        |${invokedSkill.instructions}$antiAlgoBlock
        |
        |User Request:
        |$userPrompt
        """.trimMargin()
      } else if (antiAlgoBlock.isNotEmpty()) {
        "$antiAlgoBlock\n\nUser Request:\n$userPrompt".trimStart()
      } else {
        userPrompt
      }

    val turnContent =
      content("user") {
        if (attachedImage != null) {
          image(attachedImage)
        }
        text(effectivePrompt)
      }

    return runWithFallback(
      primary = primary,
      fallback = fallback,
      primaryModelName = firstName,
      fallbackModelName = secondName,
    ) { model, _ ->
      val chat = model.startChat(history = chatHistory)
      val buffer = StringBuilder()
      chat.sendMessageStream(turnContent).collect { chunk ->
        val delta = chunk.text
        if (!delta.isNullOrEmpty()) {
          buffer.append(delta)
          onPartialText(buffer.toString())
        }
      }
      buffer.toString()
    }
  }

  /**
   * Ruflo-inspired multi-agent Swarm orchestration using parallel specialist persona calls
   * followed by a lead synthesis turn.
   */
  suspend fun runSwarmOrchestration(
    leadAgent: AgentProfile,
    allAgents: List<AgentProfile>,
    topology: SwarmTopology,
    activeMemories: List<AgentMemory>,
    enabledSkills: List<AgentSkill>,
    invokedSkill: AgentSkill?,
    userPrompt: String,
    attachedImage: Bitmap?,
    responseCalibration: ResponseCalibration = ResponseCalibration(),
    onPartialText: (String) -> Unit,
  ): Pair<String, String> = coroutineScope {
    val specialists =
      buildList {
        add(leadAgent)
        allAgents.filter { it.id != leadAgent.id }.take(2).forEach { add(it) }
      }

    onPartialText("Swarm [${topology.label}] activating ${specialists.size} agents…\n")

    val skillPrefix =
      if (invokedSkill != null) {
        "Apply skill ${invokedSkill.command} (${invokedSkill.name}): ${invokedSkill.instructions}\n\n"
      } else {
        ""
      }

    val specialistReports =
      specialists.mapIndexed { idx, specialist ->
        async {
          val directive =
            buildSystemDirective(
              agent = specialist,
              activeMemories = activeMemories,
              enabledSkills = enabledSkills,
              executionMode = AgentExecutionMode.SWARM,
              responseCalibration = responseCalibration,
              latestUserPrompt = userPrompt,
            )
          val primary = createChatModel(PRIMARY_MODEL, ThinkingLevel.LOW, directive)
          val fallback = createChatModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, directive)
          val roleAngle =
            when (topology) {
              SwarmTopology.HIERARCHICAL ->
                if (idx == 0) "Lead Coordinator — frame objective, constraints, and sub-questions."
                else "Specialist — give crisp domain recommendations, risks, and exact steps."
              SwarmTopology.MESH ->
                "Peer Collaborator — give your independent take and note what other lenses might miss."
              SwarmTopology.ADAPTIVE ->
                "Adaptive Specialist — focus strictly on the single highest-leverage angle from your role."
            }
          val turnContent =
            content("user") {
              if (attachedImage != null && idx == 0) {
                image(attachedImage)
              }
              text(
                """
                |Topology: ${topology.label}
                |Your Swarm Assignment: $roleAngle
                |${skillPrefix}Request:
                |$userPrompt
                |
                |Keep your contribution concise (under 140 words) and actionable.
                """.trimMargin()
              )
            }
          val (text, model) =
            runWithFallback(primary, fallback) { m, _ ->
              val buf = StringBuilder()
              m.generateContentStream(turnContent).collect { chunk ->
                buf.append(chunk.text.orEmpty())
              }
              buf.toString().trim()
            }
          Triple(specialist.name, text, model)
        }
      }.awaitAll()

    val reportBlock =
      specialistReports.joinToString("\n\n") { (name, text, _) ->
        "### $name\n$text"
      }
    onPartialText("$reportBlock\n\nSynthesizing final Swarm directive…")

    val synthDirective =
      buildSystemDirective(
        agent = leadAgent,
        activeMemories = activeMemories,
        enabledSkills = enabledSkills,
        executionMode = AgentExecutionMode.RESEARCH,
        responseCalibration = responseCalibration,
        latestUserPrompt = userPrompt,
      )
    val synthPrimary = createChatModel(PRIMARY_MODEL, ThinkingLevel.LOW, synthDirective)
    val synthFallback = createChatModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, synthDirective)
    val synthPrompt =
      """
      |You are synthesizing a ${topology.label} multi-agent swarm response.
      |Merge the specialist contributions below into one crisp, decisive final action plan without filler.
      |Resolve any contradictions explicitly.
      |
      |Original Request:
      |$userPrompt
      |
      |Specialist Inputs:
      |$reportBlock
      """.trimMargin()

    val (synthesis, modelUsed) =
      runWithFallback(synthPrimary, synthFallback) { m, _ ->
        val buf = StringBuilder()
        m.generateContentStream(synthPrompt).collect { chunk ->
          val delta = chunk.text.orEmpty()
          if (delta.isNotEmpty()) {
            buf.append(delta)
            onPartialText("$reportBlock\n\n---\n### Swarm Synthesis\n$buf")
          }
        }
        buf.toString().trim()
      }

    val finalOutput =
      """
      |**[SWARM • ${topology.label.uppercase()} • ${specialists.size} AGENTS]**
      |
      |$synthesis
      |
      |---
      |${specialistReports.joinToString("\n\n") { (name, text, _) -> "**$name:** $text" }}
      """.trimMargin()

    finalOutput to "$modelUsed (swarm)"
  }

  suspend fun generateMissionPlan(goalOrSourceText: String): GeneratedMissionPlan {
    val prompt =
      """
      |Convert the following goal or agent response into a crisp, actionable mission plan with 3 to 7 concrete steps.
      |
      |Source:
      |$goalOrSourceText
      """.trimMargin()

    val (rawJson, _) =
      runWithFallback(primaryMissionModel, fallbackMissionModel) { model, _ ->
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
          buffer.append(chunk.text.orEmpty())
        }
        buffer.toString()
      }

    if (rawJson.isBlank()) {
      error("Model returned empty mission JSON.")
    }

    val json = JSONObject(rawJson)
    val title = json.getString("title").trim().take(120)
    val summary = json.optString("summary", "").trim().take(500)
    val priority = MissionPriority.fromRaw(json.optString("priority", "MEDIUM"))
    val stepsArr = json.getJSONArray("steps")
    val steps =
      (0 until stepsArr.length())
        .map { idx -> stepsArr.getString(idx).trim() }
        .filter { it.isNotEmpty() }
        .take(20)

    return GeneratedMissionPlan(
      title = title.ifEmpty { "Agent Mission" },
      summary = summary,
      priority = priority,
      steps = steps,
    )
  }

  suspend fun extractMemoryFromText(sourceText: String): ExtractedMemory {
    val prompt =
      """
      |Distill the most durable personal preference, project detail, workflow rule, or key fact from this text into a concise memory snippet for an AI agent.
      |
      |Text:
      |$sourceText
      """.trimMargin()

    val (rawJson, _) =
      runWithFallback(primaryMemoryModel, fallbackMemoryModel) { model, _ ->
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
          buffer.append(chunk.text.orEmpty())
        }
        buffer.toString()
      }

    if (rawJson.isBlank()) {
      error("Model returned empty memory JSON.")
    }

    val json = JSONObject(rawJson)
    return ExtractedMemory(
      title = json.getString("title").trim().take(100).ifEmpty { "Saved Context" },
      content = json.getString("content").trim().take(1500),
      category = MemoryCategory.fromRaw(json.optString("category", "FACT")),
    )
  }

  suspend fun generateSkillDefinition(
    workflowDescription: String,
    recentContext: String = "",
  ): GeneratedSkillDefinition {
    val contextBlock =
      if (recentContext.isNotBlank()) {
        "\n\nRecent Conversation Context (use if relevant):\n${recentContext.take(1500)}"
      } else {
        ""
      }
    val prompt =
      """
      |Create a permanent, reusable Hermes-style AI agent skill playbook from this learning request.
      |Keep the slash command short (e.g. /review, /standup, /refactor), avoid /goal and /learn, and make instructions crisp and procedural for long-term reuse.
      |
      |Workflow / Capability Request:
      |$workflowDescription$contextBlock
      """.trimMargin()

    val (rawJson, _) =
      runWithFallback(primarySkillModel, fallbackSkillModel) { model, _ ->
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
          buffer.append(chunk.text.orEmpty())
        }
        buffer.toString()
      }

    if (rawJson.isBlank()) {
      error("Model returned empty skill JSON.")
    }

    val json = JSONObject(rawJson)
    val rawCommand = json.optString("command", "/custom").trim().lowercase()
    val normalizedCommand =
      "/" +
        rawCommand
          .removePrefix("/")
          .replace(Regex("[^a-z0-9_\\-]"), "_")
          .trim('_')
          .ifEmpty { "custom" }
          .take(30)

    return GeneratedSkillDefinition(
      name = json.getString("name").trim().take(60).ifEmpty { "Custom Skill" },
      command = normalizedCommand,
      category = SkillCategory.fromRaw(json.optString("category", "PRODUCTIVITY")),
      description = json.getString("description").trim().take(200),
      instructions = json.getString("instructions").trim().take(2000),
    )
  }

  suspend fun generateProactiveBriefing(
    missions: List<AgentMission>,
    memories: List<AgentMemory>,
    sessions: List<AgentSession>,
    skills: List<AgentSkill>,
    pastBriefings: List<ProactiveBriefing>,
    timeOfDayLabel: String,
    environmentNote: String = "",
  ): GeneratedProactiveBriefing {
    val openMissions = missions.filter { !it.done }.take(6)
    val missionText =
      if (openMissions.isEmpty()) {
        "No open missions yet."
      } else {
        openMissions.joinToString("\n") { mission ->
          val total = mission.steps.size
          val doneCount = mission.completedStepIndices.count { it in 0 until total }
          val nextStep =
            mission.steps
              .withIndex()
              .firstOrNull { (idx, _) -> !mission.completedStepIndices.contains(idx.toLong()) }
              ?.value
          "- [${mission.priority}] ${mission.title} ($doneCount/$total steps done; next step: ${nextStep ?: "review"})"
        }
      }

    val memoryText =
      memories.filter { it.active }.take(6).joinToString("\n") { "- ${it.title}: ${it.content}" }
        .ifBlank { "No active memories." }

    val sessionText =
      sessions.take(4).joinToString("\n") { "- ${it.title} (${it.agentName}): ${it.lastPreview}" }
        .ifBlank { "No recent sessions." }

    val skillsText =
      skills.filter { it.enabled }.take(8).joinToString(", ") { it.command }.ifBlank { "/brief" }

    val acceptedExamples =
      pastBriefings
        .filter { it.feedback == BriefingFeedback.ACCEPTED.name }
        .take(3)
        .joinToString("\n") { "- [${it.sceneDomain}] ${it.headline} (user marked helpful)" }
        .ifBlank { "None yet." }

    val rejectedExamples =
      pastBriefings
        .filter { it.feedback == BriefingFeedback.REJECTED.name }
        .take(3)
        .joinToString("\n") { "- [${it.sceneDomain}] ${it.headline} (user rejected; avoid repeating)" }
        .ifBlank { "None yet." }

    val sceneSnippet =
      if (environmentNote.isNotBlank()) {
        "Recent Shared / Captured Environment Scene:\n${environmentNote.take(600)}\n\n"
      } else {
        ""
      }

    val prompt =
      """
      |You are the reward-aligned Proactive Agent engine for Relay Agent (inspired by the Environment -> Agent -> Reward loop).
      |Time context: $timeOfDayLabel.
      |Analyze the current environment scene, open missions, active memories, and past human reward feedback.
      |Favor intervention patterns the user accepted and strictly avoid styles or topics the user rejected.
      |Score your confidence (0-100) honestly based on relevance and timing.
      |If there are no open missions, suggest a useful check-in referencing an available skill ($skillsText).
      |
      |${sceneSnippet}Open Missions:
      |$missionText
      |
      |Active Memories:
      |$memoryText
      |
      |Recent Sessions:
      |$sessionText
      |
      |Past Accepted Proactive Suggestions (positive reward):
      |$acceptedExamples
      |
      |Past Rejected Proactive Suggestions (negative reward):
      |$rejectedExamples
      """.trimMargin()

    val (rawJson, _) =
      runWithFallback(primaryBriefingModel, fallbackBriefingModel) { model, _ ->
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
          buffer.append(chunk.text.orEmpty())
        }
        buffer.toString()
      }

    if (rawJson.isBlank()) {
      error("Model returned empty proactive briefing JSON.")
    }

    val json = JSONObject(rawJson)
    return GeneratedProactiveBriefing(
      headline = json.getString("headline").trim().take(120).ifEmpty { "Agent Check-In Ready" },
      callout = json.getString("callout").trim().take(500),
      suggestedPrompt = json.getString("suggestedPrompt").trim().take(300).ifEmpty { "/brief Review my next priorities" },
      urgency = BriefingUrgency.fromRaw(json.optString("urgency", "READY")),
      sceneDomain = BriefingDomain.fromRaw(json.optString("sceneDomain", "DAILY")),
      confidence = json.optLong("confidence", 75L).coerceIn(0L, 100L),
    )
  }
}
