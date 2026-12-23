package com.example.ai

import com.example.actions.DeviceController
import com.example.data.AgentMemory
import com.example.data.AgentMission
import com.example.data.AgentSkill
import com.example.data.MemoryCategory
import com.example.swarm.SemanticMemoryMatcher
import com.example.swarm.SwarmOrchestrator
import com.example.swarm.SwarmRole
import com.example.swarm.SwarmTopology
import org.json.JSONArray
import org.json.JSONObject

/**
 * Architectural power tier chosen for Cole's AI Brain.
 */
enum class IntelligenceLevel(
  val label: String,
  val subtitle: String,
) {
  LEVEL_1("Level 1 • Chat", "Focused conversational assistant"),
  LEVEL_2("Level 2 • Auto", "Autonomous planning, skills & tools"),
  LEVEL_3("Level 3 • Multi-Agent", "Full 8-agent intelligence & self-understanding"),
}

enum class MemoryDepth(
  val label: String,
  val subtitle: String,
) {
  SESSION("Session Only", "Current conversation only"),
  LONG_TERM("Long-Term", "Preferences & personal continuity"),
  FULL_KNOWLEDGE("Personal + Project", "Full personal & project memory with user controls"),
}

/**
 * Creative blend weights driving Cole's unified voice (auto-normalized to 100%).
 */
data class PersonalityWeights(
  val merlinWisdom: Int = 35,
  val technologistInnovation: Int = 30,
  val satellaDepth: Int = 25,
  val playfulWit: Int = 10,
) {
  fun normalizedSummary(): String {
    val total = (merlinWisdom + technologistInnovation + satellaDepth + playfulWit).coerceAtLeast(1)
    val m = (merlinWisdom * 100) / total
    val t = (technologistInnovation * 100) / total
    val s = (satellaDepth * 100) / total
    val w = (100 - m - t - s).coerceAtLeast(0)
    return "Merlin $m% • Technologist $t% • Satella $s% • Wit $w%"
  }
}

data class BrainStageTrace(
  val index: Int,
  val systemName: String,
  val detail: String,
  val active: Boolean = true,
)

/**
 * Structured output of the 8-stage self-understanding cycle executed on user requests.
 */
data class CognitiveTrace(
  val rawInput: String,
  val detectedIntent: String,
  val deeperOutcome: String,
  val adaptiveMode: AdaptiveMode,
  val missingInfo: List<String>,
  val assumptions: List<String>,
  val recalledMemoryTitles: List<String>,
  val recommendedSkillCommand: String?,
  val recommendedToolLabel: String?,
  val recommendedSpecialists: List<SwarmRole>,
  val confidencePercent: Int,
  val stages: List<BrainStageTrace>,
  val timestampMs: Long = System.currentTimeMillis(),
) {
  /**
   * Formats this cognitive understanding into a crisp prompt addendum for Gemini.
   */
  fun toPromptAddendum(): String =
    buildString {
      appendLine("Self-Understanding Trace (8-Stage Brain Cycle):")
      appendLine("- Detected Intent: $detectedIntent")
      appendLine("- Likely Deeper Outcome: $deeperOutcome")
      appendLine("- Mode: ${adaptiveMode.label} | Confidence: $confidencePercent%")
      if (recalledMemoryTitles.isNotEmpty()) {
        appendLine("- Relevant Authorized Memory: ${recalledMemoryTitles.joinToString(", ")}")
      }
      if (recommendedSkillCommand != null) {
        appendLine("- Auto-Matched Skill: $recommendedSkillCommand")
      }
      if (recommendedToolLabel != null) {
        appendLine("- Detected Tool / Device Action: $recommendedToolLabel")
      }
      if (recommendedSpecialists.isNotEmpty()) {
        appendLine("- Active Specialist Lenses: ${recommendedSpecialists.joinToString(", ") { it.title }}")
      }
      if (missingInfo.isNotEmpty()) {
        appendLine("- Missing Details Worth Clarifying (ask concisely if needed): ${missingInfo.joinToString("; ")}")
      }
      if (assumptions.isNotEmpty()) {
        appendLine("- Working Assumptions: ${assumptions.joinToString("; ")}")
      }
    }.trim()
}

/**
 * Local, zero-latency cognitive understanding engine implementing the 8 interconnected brain systems.
 */
object CognitivePipeline {

  fun analyze(
    input: String,
    memories: List<AgentMemory> = emptyList(),
    openGoals: List<AgentMission> = emptyList(),
    enabledSkills: List<AgentSkill> = emptyList(),
    hasImage: Boolean = false,
    hasDocument: Boolean = false,
    isVoiceInput: Boolean = false,
    config: BrainConfig = BrainPreferences.state.value,
  ): CognitiveTrace {
    val clean = input.trim()
    val lower = clean.lowercase()

    // 1. Input recognition
    val modalities =
      buildList {
        add(if (isVoiceInput) "Voice" else "Text")
        if (hasImage) add("Image")
        if (hasDocument) add("Document")
      }.joinToString(" + ")

    // 2. Adaptive mode + deeper intent classification
    val mode = AdaptiveBrain.detectMode(clean, pinnedMode = config.pinnedMode)
    val intent = classifyIntent(lower, hasImage, hasDocument)
    val deeperOutcome = inferDeeperOutcome(lower, mode, openGoals)

    // 3. Memory retrieval respecting configured MemoryDepth
    val allowedMemories =
      when (config.memoryDepth) {
        MemoryDepth.SESSION -> emptyList()
        MemoryDepth.LONG_TERM ->
          memories.filter {
            it.active && (it.category == MemoryCategory.PREFERENCE.name || it.category == MemoryCategory.FACT.name)
          }
        MemoryDepth.FULL_KNOWLEDGE -> memories.filter { it.active }
      }
    val memHits =
      if (clean.isBlank() || allowedMemories.isEmpty()) emptyList()
      else SemanticMemoryMatcher.search(clean, allowedMemories, emptyList(), limit = 4)
    val recalledTitles = memHits.map { "${it.source}: ${it.title}" }

    // 4. Reasoning — missing info & working assumptions
    val missingInfo = detectMissingInfo(lower, mode)
    val assumptions = inferAssumptions(lower, config, hasImage, hasDocument)

    // 5. Autonomous skill & tool routing
    val matchedSkill =
      if (config.intelligenceLevel != IntelligenceLevel.LEVEL_1) {
        AutonomousSkillEngine.matchBestSkill(clean, enabledSkills)
      } else {
        null
      }
    val parsedDeviceCmd = DeviceController.parseDeviceCommand(clean)
    val toolLabel =
      when {
        parsedDeviceCmd != null -> parsedDeviceCmd::class.simpleName
        lower.contains("alarm") -> "AlarmClock"
        lower.contains("timer") -> "Timer"
        lower.contains("calendar") || lower.contains("schedule") || lower.contains("remind") -> "Calendar"
        listOf("light", "thermostat", "nest", "package", "driveway").any { it in lower } -> "GoogleHomeHandoff"
        hasDocument -> "DocumentReader"
        hasImage -> "VisionAnalysis"
        else -> null
      }

    // 6. Multi-agent specialist routing (Level 3 activates full 8-agent routing)
    val specialists =
      when (config.intelligenceLevel) {
        IntelligenceLevel.LEVEL_1 -> emptyList()
        IntelligenceLevel.LEVEL_2 -> listOf(SwarmRole.REASONING, SwarmRole.PLANNING)
        IntelligenceLevel.LEVEL_3 ->
          SwarmOrchestrator.selectSpecialists(
            task = clean,
            topology = SwarmTopology.HYBRID,
            hasDocument = hasDocument,
          )
      }

    // 7. Honest understanding confidence score
    val confidence =
      computeConfidence(
        clean = clean,
        memHitsCount = memHits.size,
        hasSkill = matchedSkill != null,
        hasTool = toolLabel != null,
        missingCount = missingInfo.size,
      )

    val stages =
      listOf(
        BrainStageTrace(1, "Input Recognition", "Modality: $modalities (${clean.length} chars)"),
        BrainStageTrace(2, "Intent & Context", "$intent — Aim: $deeperOutcome"),
        BrainStageTrace(
          3,
          "Memory Engine",
          if (config.memoryDepth == MemoryDepth.SESSION) "Session-only mode (long-term recall off)"
          else if (recalledTitles.isEmpty()) "Checked ${allowedMemories.size} item(s); no direct overlap"
          else "Recalled: ${recalledTitles.joinToString(", ")}",
          active = config.memoryDepth != MemoryDepth.SESSION,
        ),
        BrainStageTrace(
          4,
          "Reasoning Engine",
          if (missingInfo.isEmpty()) "Objective is clear; ${assumptions.size} assumption(s) noted"
          else "Flagged ${missingInfo.size} missing detail(s) to clarify",
        ),
        BrainStageTrace(
          5,
          "Personality Engine",
          "Mode: ${mode.label} • ${config.weights.normalizedSummary()}",
        ),
        BrainStageTrace(
          6,
          "Knowledge & Skills",
          matchedSkill?.let { "Auto-matched ${it.command}" }
            ?: if (specialists.isNotEmpty()) "${specialists.size} specialist lens(es) ready"
            else "Direct reasoning",
        ),
        BrainStageTrace(
          7,
          "Execution & Safety",
          toolLabel?.let { "Tool ready: $it (permission-checked)" } ?: "No external tool needed",
          active = toolLabel != null,
        ),
        BrainStageTrace(
          8,
          "Self-Update & Voice",
          "Confidence $confidence% • Voice: ${config.voicePersona.label}",
        ),
      )

    return CognitiveTrace(
      rawInput = clean,
      detectedIntent = intent,
      deeperOutcome = deeperOutcome,
      adaptiveMode = mode,
      missingInfo = missingInfo,
      assumptions = assumptions,
      recalledMemoryTitles = recalledTitles,
      recommendedSkillCommand = matchedSkill?.command,
      recommendedToolLabel = toolLabel,
      recommendedSpecialists = specialists,
      confidencePercent = confidence,
      stages = stages,
    )
  }

  private fun classifyIntent(lower: String, hasImage: Boolean, hasDocument: Boolean): String =
    when {
      hasDocument -> "Analyze & synthesize attached document"
      hasImage -> "Inspect & explain attached image"
      DeviceController.parseDeviceCommand(lower) != null -> "Control or inspect Android device"
      listOf("alarm", "timer", "remind", "schedule", "calendar").any { it in lower } -> "Schedule or time-manage task"
      listOf("build", "create", "launch", "start a business", "company", "project").any { it in lower } -> "Plan & execute a multi-step build"
      listOf("debug", "error", "code", "kotlin", "python", "api", "fix").any { it in lower } -> "Diagnose & solve a technical problem"
      listOf("explain", "teach", "how does", "what is", "learn").any { it in lower } -> "Understand a concept clearly"
      listOf("brainstorm", "idea", "story", "write", "design").any { it in lower } -> "Generate creative concepts or drafts"
      listOf("compare", "analyze", "research", "should i", "vs").any { it in lower } -> "Evaluate options & make a decision"
      listOf("stressed", "overwhelmed", "anxious", "rough day").any { it in lower } -> "Receive calm support & perspective"
      else -> "Conversational guidance & assistance"
    }

  private fun inferDeeperOutcome(
    lower: String,
    mode: AdaptiveMode,
    openGoals: List<AgentMission>,
  ): String {
    val matchingGoal =
      openGoals.firstOrNull { g ->
        !g.done && g.title.lowercase().split(" ").any { w -> w.length >= 4 && w in lower }
      }
    if (matchingGoal != null) {
      return "Advance open goal: \"${matchingGoal.title}\""
    }
    return when (mode) {
      AdaptiveMode.PROFESSIONAL -> "Move from idea to a viable strategy and first milestone"
      AdaptiveMode.ANALYTICAL -> "Make an accurate, evidence-backed decision"
      AdaptiveMode.CREATIVE -> "Shape an original concept worth acting on"
      AdaptiveMode.EDUCATIONAL -> "Build lasting mental clarity, not just a memorized answer"
      AdaptiveMode.SUPPORTIVE -> "Restore clarity and reduce overwhelm gently"
      AdaptiveMode.EXECUTION -> "Finish the requested action accurately with minimal friction"
      AdaptiveMode.EMERGENCY -> "Ensure immediate safety with clear, calm steps"
      AdaptiveMode.CASUAL -> "Keep momentum with a helpful, natural exchange"
    }
  }

  private fun detectMissingInfo(lower: String, mode: AdaptiveMode): List<String> =
    buildList {
      if ((lower.contains("business") || lower.contains("company") || lower.contains("startup")) &&
        listOf("budget", "customer", "market", "industry", "product").none { it in lower }
      ) {
        add("Target audience / industry and rough startup budget")
      }
      if ((lower.contains("trip") || lower.contains("travel") || lower.contains("vacation")) &&
        listOf("date", "budget", "day", "week", "from").none { it in lower }
      ) {
        add("Travel dates, budget, and departure city")
      }
      if ((lower.contains("alarm") || lower.contains("remind") || lower.contains("schedule")) &&
        !Regex("\\d").containsMatchIn(lower) &&
        listOf("tomorrow", "tonight", "morning", "evening", "noon").none { it in lower }
      ) {
        add("Exact date or time")
      }
      if (mode == AdaptiveMode.ANALYTICAL && lower.length < 25) {
        add("Constraints or success criteria")
      }
    }

  private fun inferAssumptions(
    lower: String,
    config: BrainConfig,
    hasImage: Boolean,
    hasDocument: Boolean,
  ): List<String> =
    buildList {
      add("Operating in ${config.intelligenceLevel.label}")
      if (config.memoryDepth == MemoryDepth.FULL_KNOWLEDGE) {
        add("Grounded in authorized personal + project memories")
      }
      if (hasImage) add("Inspecting visual context directly")
      if (hasDocument) add("Grounding reply in attached file excerpt")
      if (lower.contains("free") || lower.contains("no subscription")) {
        add("Respecting free, no-subscription constraint")
      }
    }

  private fun computeConfidence(
    clean: String,
    memHitsCount: Int,
    hasSkill: Boolean,
    hasTool: Boolean,
    missingCount: Int,
  ): Int {
    if (clean.isEmpty()) return 0
    var score = 62
    if (clean.length >= 20) score += 10
    if (memHitsCount > 0) score += (memHitsCount * 5).coerceAtMost(15)
    if (hasSkill) score += 8
    if (hasTool) score += 8
    score -= (missingCount * 10)
    return score.coerceIn(25, 98)
  }

  /**
   * Exports authorized user memories as clean JSON for portability & user control.
   */
  fun exportMemoriesJson(memories: List<AgentMemory>): String {
    val array = JSONArray()
    memories.forEach { m ->
      array.put(
        JSONObject()
          .put("id", m.id)
          .put("title", m.title)
          .put("content", m.content)
          .put("category", m.category)
          .put("active", m.active)
      )
    }
    return JSONObject()
      .put("exportedBy", "Cole Adaptive Brain")
      .put("count", memories.size)
      .put("memories", array)
      .toString(2)
  }
}
