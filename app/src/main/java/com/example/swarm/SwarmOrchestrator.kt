package com.example.swarm

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.ai.ModelOption
import com.example.ai.ModelRouter
import com.example.data.AgentMemory
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeout

/**
 * Central 8-Agent Orchestrator and live System Doctor.
 * Invokes only the relevant specialist agents, grounds them in scoped memory + uploaded documents,
 * and synthesizes one unified, consistent Cole response (never competing personalities).
 */
object SwarmOrchestrator {
  private const val PRIMARY_MODEL = "gemini-4-hydrogen"
  private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
  private const val WORKER_TIMEOUT_MS = 22_000L

  /**
   * Automatically selects the best 3–5 specialist agents for a task when the user hasn't pinned specific roles.
   */
  fun selectSpecialists(
    task: String,
    topology: SwarmTopology,
    hasDocument: Boolean = false,
    manualSelection: Set<SwarmRole> = emptySet(),
  ): List<SwarmRole> {
    if (manualSelection.isNotEmpty()) {
      return SwarmRole.entries.filter { it in manualSelection }
    }
    val lower = task.lowercase()
    val chosen = LinkedHashSet<SwarmRole>()

    // Always ground complex work with Reasoning + Planning
    chosen += SwarmRole.REASONING

    if (
      listOf("code", "kotlin", "python", "api", "bug", "error", "debug", "app", "architecture", "sql", "build").any { it in lower } ||
      hasDocument
    ) {
      chosen += SwarmRole.TECHNICAL
    }
    if (listOf("idea", "brand", "write", "script", "design", "story", "creative", "campaign", "slogan").any { it in lower }) {
      chosen += SwarmRole.CREATIVE
    }
    if (listOf("research", "compare", "fact", "source", "study", "market", "learn", "explain").any { it in lower }) {
      chosen += SwarmRole.RESEARCH
    }
    if (listOf("voice", "speak", "talk", "audio", "podcast", "read aloud", "script").any { it in lower }) {
      chosen += SwarmRole.VOICE
    }
    if (listOf("plan", "launch", "schedule", "goal", "checklist", "roadmap", "task", "week", "project").any { it in lower }) {
      chosen += SwarmRole.PLANNING
    }
    if (listOf("remember", "memory", "history", "previous", "note", "context").any { it in lower } || hasDocument) {
      chosen += SwarmRole.MEMORY
    }
    if (listOf("permission", "privacy", "security", "safe", "risk", "auth", "delete", "send", "share", "deploy").any { it in lower }) {
      chosen += SwarmRole.SAFETY
    }

    // Ensure rich balanced orchestration (at least 3 specialists, max 5 for speed/clarity)
    if (SwarmRole.PLANNING !in chosen) chosen += SwarmRole.PLANNING
    if (SwarmRole.SAFETY !in chosen && chosen.size < 4) chosen += SwarmRole.SAFETY
    if (SwarmRole.MEMORY !in chosen && chosen.size < 4) chosen += SwarmRole.MEMORY

    val maxCount = if (topology == SwarmTopology.HYBRID) 5 else 4
    return chosen.take(maxCount)
  }

  suspend fun runSwarm(
    task: String,
    topology: SwarmTopology,
    consensus: ConsensusStrategy,
    memories: List<AgentMemory>,
    patterns: List<SwarmPattern>,
    isOnline: Boolean,
    preferredModel: ModelOption,
    memoryScope: MemoryScope = MemoryScope.ALL,
    documentName: String? = null,
    documentContent: String? = null,
    manualSpecialists: Set<SwarmRole> = emptySet(),
    onStageChanged: (String) -> Unit = {},
  ): SwarmRun {
    val startMs = System.currentTimeMillis()
    val cleanTask = task.trim()
    val hasDoc = !documentContent.isNullOrBlank()
    val specialists = selectSpecialists(cleanTask, topology, hasDoc, manualSpecialists)
    val matched = SemanticMemoryMatcher.search(cleanTask, memories, patterns, scope = memoryScope, limit = 5)

    val contextBlock =
      buildString {
        if (matched.isEmpty()) {
          appendLine("No closely matching ${memoryScope.label.lowercase()} memories or saved patterns.")
        } else {
          appendLine("Scoped Memory Matches (${memoryScope.label}):")
          matched.forEach { hit ->
            appendLine("- [${hit.source} ${(hit.score * 100).toInt()}%] ${hit.title}: ${hit.snippet}")
          }
        }
        if (hasDoc) {
          appendLine()
          appendLine("Attached Document (${documentName ?: "document.txt"}):")
          appendLine(documentContent!!.take(6_000))
        }
      }.trim()

    val decision =
      ModelRouter.resolve(
        preferredOption = preferredModel,
        isOnline = isOnline,
        prompt = cleanTask,
      )

    if (decision.isOffline) {
      onStageChanged("Running offline ${specialists.size}-agent orchestration…")
      return buildOfflineSwarm(
        task = cleanTask,
        topology = topology,
        consensus = consensus,
        matched = matched,
        startMs = startMs,
        memoryScope = memoryScope,
        documentName = documentName,
        documentContent = documentContent,
        specialists = specialists,
      )
    }

    val modelName =
      if (decision.option == ModelOption.FLASH_LITE) FALLBACK_MODEL else PRIMARY_MODEL

    return try {
      val workers =
        when (topology) {
          SwarmTopology.HIERARCHICAL -> {
            val leadRole = specialists.first()
            val rest = specialists.drop(1)
            onStageChanged("${leadRole.title} framing brief…")
            val lead = executeWorker(leadRole, cleanTask, contextBlock, modelName, "")
            if (rest.isNotEmpty()) {
              onStageChanged("Running ${rest.size} specialist agent(s)…")
            }
            val subWorkers =
              coroutineScope {
                rest.map { role ->
                  async {
                    executeWorker(role, cleanTask, contextBlock, modelName, "Orchestrator brief:\n${lead.output}")
                  }
                }.awaitAll()
              }
            listOf(lead) + subWorkers
          }
          SwarmTopology.MESH -> {
            onStageChanged("${specialists.size} specialist agents working in parallel…")
            coroutineScope {
              specialists.map { role ->
                async { executeWorker(role, cleanTask, contextBlock, modelName, "") }
              }.awaitAll()
            }
          }
          SwarmTopology.HYBRID -> {
            val leadRole = SwarmRole.REASONING
            val peers = specialists.filterNot { it == leadRole }.ifEmpty { listOf(SwarmRole.PLANNING) }
            onStageChanged("Reasoning Agent setting guardrails…")
            val lead = executeWorker(leadRole, cleanTask, contextBlock, modelName, "")
            onStageChanged("Running ${peers.size} parallel peer specialists…")
            val peerResults =
              coroutineScope {
                peers.map { role ->
                  async {
                    executeWorker(role, cleanTask, contextBlock, modelName, "Orchestrator guardrails:\n${lead.output}")
                  }
                }.awaitAll()
              }
            listOf(lead) + peerResults
          }
        }

      onStageChanged("Synthesizing unified Cole voice (${consensus.label})…")
      val synthesis = synthesizeConsensus(cleanTask, topology, consensus, workers, modelName)
      SwarmRun(
        id = UUID.randomUUID().toString(),
        task = cleanTask,
        topology = topology,
        consensus = consensus,
        memoryScope = memoryScope,
        documentName = documentName,
        workers = workers,
        synthesis = synthesis,
        matchedMemories = matched,
        usedOnlineModel = true,
        modelLabel = modelName,
        totalLatencyMs = System.currentTimeMillis() - startMs,
      )
    } catch (ce: CancellationException) {
      throw ce
    } catch (_: Throwable) {
      onStageChanged("Cloud unavailable — completed offline")
      buildOfflineSwarm(
        task = cleanTask,
        topology = topology,
        consensus = consensus,
        matched = matched,
        startMs = startMs,
        memoryScope = memoryScope,
        documentName = documentName,
        documentContent = documentContent,
        specialists = specialists,
      )
    }
  }

  private suspend fun executeWorker(
    role: SwarmRole,
    task: String,
    contextBlock: String,
    modelName: String,
    sharedBrief: String,
  ): SwarmWorkerResult {
    val t0 = System.currentTimeMillis()
    val roleInstruction =
      when (role) {
        SwarmRole.REASONING -> "You are the Reasoning Agent. Analyze core structure, trade-offs, and key conclusions. Keep it under 80 words."
        SwarmRole.RESEARCH -> "You are the Research Agent. Highlight essential facts, unknowns, and questions to verify. Keep it under 80 words."
        SwarmRole.MEMORY -> "You are the Memory Agent. Ground the request in the recalled personal/project context and attached document. Keep it under 75 words."
        SwarmRole.CREATIVE -> "You are the Creative Agent. Offer 2–3 fresh angles, framing ideas, or expressive touches. Keep it under 80 words."
        SwarmRole.TECHNICAL -> "You are the Technical Agent. Give crisp engineering/tooling recommendations, structure, and implementation checks. Keep it under 85 words."
        SwarmRole.VOICE -> "You are the Voice Agent. Suggest how to phrase or pace the spoken delivery clearly and naturally. Keep it under 70 words."
        SwarmRole.PLANNING -> "You are the Planning Agent. Output an ordered 3-step roadmap with concrete milestones. Keep it under 85 words."
        SwarmRole.SAFETY -> "You are the Safety Agent. Flag permissions, privacy checks, blind spots, and required user approvals. Keep it under 75 words."
      }
    val prompt =
      buildString {
        appendLine(roleInstruction)
        appendLine("Objective: $task")
        appendLine("Context:\n$contextBlock")
        if (sharedBrief.isNotBlank()) appendLine(sharedBrief)
        appendLine("Plain text bullets only. Remember: your output feeds a single unified assistant voice.")
      }
    val model =
      Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig =
          generationConfig {
            maxOutputTokens = 320
            thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
          },
      )
    val text =
      withTimeout(WORKER_TIMEOUT_MS) {
        model.generateContent(prompt).text?.trim().orEmpty()
      }.ifBlank { "No output returned for ${role.title}." }

    return SwarmWorkerResult(
      role = role,
      output = text,
      latencyMs = System.currentTimeMillis() - t0,
      usedOnlineModel = true,
    )
  }

  private suspend fun synthesizeConsensus(
    task: String,
    topology: SwarmTopology,
    consensus: ConsensusStrategy,
    workers: List<SwarmWorkerResult>,
    modelName: String,
  ): String {
    val strategyRule =
      when (consensus) {
        ConsensusStrategy.QUORUM -> "Keep ideas supported by the majority of agents and drop outliers."
        ConsensusStrategy.RAFT -> "Prioritize the lead Orchestrator direction and align every detail to it."
        ConsensusStrategy.CRDT -> "Merge every non-conflicting actionable point cleanly without losing coverage."
        ConsensusStrategy.GOSSIP -> "Refine the plan by explicitly addressing the Safety Agent's safeguards and Planning milestones."
      }
    val transcript = workers.joinToString("\n\n") { "### ${it.role.title}\n${it.output}" }
    val prompt =
      """
      You are Cole (personality blend: Satella warmth + Merlin strategic wisdom + Technologist precision).
      Synthesize the specialist outputs below into ONE unified, consistent response — never sounding like competing agents.
      Topology: ${topology.label} | Consensus: ${consensus.label}
      Rule: $strategyRule
      Objective: $task

      Specialist Inputs:
      $transcript

      Output a crisp final answer (under 150 words) with:
      1. Unified recommendation (1–2 sentences)
      2. 3–4 concrete next actions
      """.trimIndent()

    val model =
      Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig =
          generationConfig {
            maxOutputTokens = 440
            thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
          },
      )
    return withTimeout(WORKER_TIMEOUT_MS) {
      model.generateContent(prompt).text?.trim().orEmpty()
    }.ifBlank { workers.joinToString("\n") { "• ${it.role.title}: ${it.output.lineSequence().firstOrNull().orEmpty()}" } }
  }

  /**
   * Deterministic offline multi-agent orchestrator working with zero internet connection.
   */
  fun buildOfflineSwarm(
    task: String,
    topology: SwarmTopology,
    consensus: ConsensusStrategy,
    matched: List<SemanticMatch>,
    startMs: Long = System.currentTimeMillis(),
    memoryScope: MemoryScope = MemoryScope.ALL,
    documentName: String? = null,
    documentContent: String? = null,
    specialists: List<SwarmRole> = selectSpecialists(task, topology, !documentContent.isNullOrBlank()),
  ): SwarmRun {
    val clauses =
      task
        .split(Regex("[,;]|\\band\\b|\\bthen\\b", RegexOption.IGNORE_CASE))
        .map { it.trim() }
        .filter { it.length >= 3 }
        .ifEmpty { listOf(task) }

    val recallLine =
      if (matched.isEmpty()) "No ${memoryScope.label.lowercase()} memories matched yet."
      else "Matched ${matched.size} item(s): ${matched.joinToString(", ") { it.title }}."

    val docHint =
      if (!documentContent.isNullOrBlank()) {
        val preview = documentContent.lineSequence().firstOrNull { it.isNotBlank() }?.take(90).orEmpty()
        " Document \"${documentName ?: "file"}\" loaded (${documentContent.length} chars): \"$preview…\""
      } else {
        ""
      }

    val workers =
      specialists.map { role ->
        val body =
          when (role) {
            SwarmRole.REASONING ->
              "Scoped ${clauses.size} core workstream(s): ${clauses.take(3).joinToString(" • ")}."
            SwarmRole.RESEARCH ->
              "Identify unknown constraints before executing \"${clauses.first()}\".$docHint"
            SwarmRole.MEMORY ->
              recallLine + docHint
            SwarmRole.CREATIVE ->
              "Frame \"${clauses.first()}\" simply, test 2 quick variations, and keep the clearest approach."
            SwarmRole.TECHNICAL ->
              if (!documentContent.isNullOrBlank()) "Review \"${documentName ?: "file"}\" structure, dependencies, and edge cases."
              else "Keep the technical path modular and verify offline/online behavior."
            SwarmRole.VOICE ->
              "Keep spoken reply to 1–2 short sentences with clear next step."
            SwarmRole.PLANNING ->
              clauses.take(3).mapIndexed { i, c -> "${i + 1}. $c" }.joinToString("\n")
            SwarmRole.SAFETY ->
              "Confirm user permission before external sends, purchases, or destructive device actions."
          }
        SwarmWorkerResult(role = role, output = body, latencyMs = 2L, usedOnlineModel = false)
      }

    val synthesis =
      buildString {
        appendLine("Offline ${consensus.label} plan (${specialists.size} specialist agents):")
        clauses.take(3).forEachIndexed { idx, clause ->
          appendLine("${idx + 1}. $clause")
        }
        if (!documentName.isNullOrBlank()) {
          appendLine("Grounded in attached file: $documentName.")
        }
        if (matched.isNotEmpty()) {
          append("Reused context: ${matched.first().title}.")
        } else {
          append("Tip: Reconnect anytime for full cloud multi-agent synthesis.")
        }
      }.trim()

    return SwarmRun(
      id = UUID.randomUUID().toString(),
      task = task,
      topology = topology,
      consensus = consensus,
      memoryScope = memoryScope,
      documentName = documentName,
      workers = workers,
      synthesis = synthesis,
      matchedMemories = matched,
      usedOnlineModel = false,
      modelLabel = "offline-local",
      totalLatencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
    )
  }
}

/**
 * Live diagnostic utility inspired by `ruflo doctor`.
 */
object SwarmDoctor {
  fun runDiagnostics(
    context: Context,
    isOnline: Boolean,
    modelOption: ModelOption,
    voiceCount: Int,
    memoryCount: Int,
    patternCount: Int,
    pendingApprovalCount: Int,
  ): List<DoctorCheckItem> {
    val micGranted =
      ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    val notificationsGranted =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      } else {
        true
      }
    val overlayGranted = Settings.canDrawOverlays(context)

    val aiDetail =
      when {
        modelOption == ModelOption.OFFLINE_LOCAL -> "Pinned to Offline Engine (zero network required)"
        isOnline -> "Online • Routing via ${modelOption.label}"
        else -> "No internet • Auto-switched to Offline Engine"
      }

    return listOf(
      DoctorCheckItem(
        id = "ai_router",
        title = "AI Model Router",
        detail = aiDetail,
        status = if (isOnline || modelOption == ModelOption.OFFLINE_LOCAL) DoctorStatus.OK else DoctorStatus.WARN,
      ),
      DoctorCheckItem(
        id = "voice_engine",
        title = "Voice Synthesis Engine",
        detail = if (voiceCount > 0) "$voiceCount device voice(s) indexed and ready" else "No voices loaded yet — tap Refresh",
        status = if (voiceCount > 0) DoctorStatus.OK else DoctorStatus.WARN,
        fixLabel = if (voiceCount == 0) "Refresh" else null,
        fixAction = if (voiceCount == 0) DoctorFixAction.WARM_UP_VOICES else DoctorFixAction.NONE,
      ),
      DoctorCheckItem(
        id = "mic_permission",
        title = "Microphone Access",
        detail = if (micGranted) "Granted for live voice & Hey Cole" else "Needed for voice commands & background listener",
        status = if (micGranted) DoctorStatus.OK else DoctorStatus.FIX_NEEDED,
        fixLabel = if (!micGranted) "Grant" else null,
        fixAction = if (!micGranted) DoctorFixAction.OPEN_APP_SETTINGS else DoctorFixAction.NONE,
      ),
      DoctorCheckItem(
        id = "notif_permission",
        title = "Notifications & Approvals",
        detail =
          if (notificationsGranted) {
            if (pendingApprovalCount > 0) "Enabled • $pendingApprovalCount pending approval(s)" else "Enabled • Ready for background alerts"
          } else {
            "Disabled — enable to receive proactive nudges & approvals"
          },
        status = if (notificationsGranted) DoctorStatus.OK else DoctorStatus.WARN,
        fixLabel = if (!notificationsGranted) "Enable" else null,
        fixAction = if (!notificationsGranted) DoctorFixAction.OPEN_APP_SETTINGS else DoctorFixAction.NONE,
      ),
      DoctorCheckItem(
        id = "overlay_avatar",
        title = "Home-Screen Avatar Overlay",
        detail = if (overlayGranted) "Permitted to show Cole on home screen" else "Optional — allow display over other apps",
        status = if (overlayGranted) DoctorStatus.OK else DoctorStatus.WARN,
        fixLabel = if (!overlayGranted) "Allow" else null,
        fixAction = if (!overlayGranted) DoctorFixAction.OPEN_OVERLAY_SETTINGS else DoctorFixAction.NONE,
      ),
      DoctorCheckItem(
        id = "memory_index",
        title = "Memory & Pattern Index",
        detail = "$memoryCount memory item(s) • $patternCount learned swarm pattern(s)",
        status = DoctorStatus.OK,
        fixLabel = "Rebuild",
        fixAction = DoctorFixAction.REBUILD_MEMORY_INDEX,
      ),
    )
  }
}
