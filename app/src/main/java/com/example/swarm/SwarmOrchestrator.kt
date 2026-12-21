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
 * Multi-agent swarm runner and diagnostic doctor inspired by ruvnet/ruflo.
 * Uses Firebase AI Logic when online and cleanly degrades to local multi-role synthesis offline.
 */
object SwarmOrchestrator {
  private const val PRIMARY_MODEL = "gemini-4-hydrogen"
  private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
  private const val WORKER_TIMEOUT_MS = 22_000L

  suspend fun runSwarm(
    task: String,
    topology: SwarmTopology,
    consensus: ConsensusStrategy,
    memories: List<AgentMemory>,
    patterns: List<SwarmPattern>,
    isOnline: Boolean,
    preferredModel: ModelOption,
    onStageChanged: (String) -> Unit = {},
  ): SwarmRun {
    val startMs = System.currentTimeMillis()
    val cleanTask = task.trim()
    val matched = SemanticMemoryMatcher.search(cleanTask, memories, patterns, limit = 5)
    val contextBlock =
      if (matched.isEmpty()) {
        "No closely matching local memories or saved patterns."
      } else {
        matched.joinToString("\n") { "- [${it.source} ${(it.score * 100).toInt()}%] ${it.title}: ${it.snippet}" }
      }

    val decision =
      ModelRouter.resolve(
        preferredOption = preferredModel,
        isOnline = isOnline,
        prompt = cleanTask,
      )

    if (decision.isOffline) {
      onStageChanged("Running offline multi-role swarm…")
      return buildOfflineSwarm(cleanTask, topology, consensus, matched, startMs)
    }

    val modelName =
      if (decision.option == ModelOption.FLASH_LITE) FALLBACK_MODEL else PRIMARY_MODEL

    return try {
      val workers =
        when (topology) {
          SwarmTopology.HIERARCHICAL -> {
            onStageChanged("Coordinator decomposing task…")
            val lead = executeWorker(SwarmRole.COORDINATOR, cleanTask, contextBlock, modelName, "")
            onStageChanged("Planner, Executor & Critic working…")
            val specialists =
              coroutineScope {
                listOf(SwarmRole.PLANNER, SwarmRole.EXECUTOR, SwarmRole.CRITIC)
                  .map { role ->
                    async {
                      executeWorker(role, cleanTask, contextBlock, modelName, "Lead brief:\n${lead.output}")
                    }
                  }
                  .awaitAll()
              }
            listOf(lead) + specialists
          }
          SwarmTopology.MESH -> {
            onStageChanged("Peer agents collaborating in parallel…")
            coroutineScope {
              listOf(SwarmRole.PLANNER, SwarmRole.RESEARCHER, SwarmRole.EXECUTOR, SwarmRole.CRITIC)
                .map { role ->
                  async { executeWorker(role, cleanTask, contextBlock, modelName, "") }
                }
                .awaitAll()
            }
          }
          SwarmTopology.HYBRID -> {
            onStageChanged("Lead setting guardrails for hybrid mesh…")
            val lead = executeWorker(SwarmRole.COORDINATOR, cleanTask, contextBlock, modelName, "")
            onStageChanged("Parallel peer mesh running…")
            val peers =
              coroutineScope {
                listOf(SwarmRole.PLANNER, SwarmRole.RESEARCHER, SwarmRole.EXECUTOR, SwarmRole.CRITIC)
                  .map { role ->
                    async {
                      executeWorker(role, cleanTask, contextBlock, modelName, "Coordinator guardrails:\n${lead.output}")
                    }
                  }
                  .awaitAll()
              }
            listOf(lead) + peers
          }
        }

      onStageChanged("Applying ${consensus.label} consensus…")
      val synthesis = synthesizeConsensus(cleanTask, topology, consensus, workers, modelName)
      SwarmRun(
        id = UUID.randomUUID().toString(),
        task = cleanTask,
        topology = topology,
        consensus = consensus,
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
      onStageChanged("Cloud unavailable — completed via offline swarm")
      buildOfflineSwarm(cleanTask, topology, consensus, matched, startMs)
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
        SwarmRole.COORDINATOR -> "You are the Swarm Lead. Break the objective into 3 clear priorities and flag key risks. Keep it under 80 words."
        SwarmRole.PLANNER -> "You are the Planner. Give an ordered 3-step execution roadmap with concrete milestones. Keep it under 85 words."
        SwarmRole.RESEARCHER -> "You are the Researcher. Highlight useful facts, constraints, assumptions, and relevant recalled memory items. Keep it under 85 words."
        SwarmRole.EXECUTOR -> "You are the Executor. Describe the immediate first concrete actions to perform right now. Keep it under 85 words."
        SwarmRole.CRITIC -> "You are the Critic. Identify blind spots, edge cases, and one high-leverage safeguard. Keep it under 80 words."
      }
    val prompt =
      buildString {
        appendLine(roleInstruction)
        appendLine("Objective: $task")
        appendLine("Recalled local context:\n$contextBlock")
        if (sharedBrief.isNotBlank()) {
          appendLine(sharedBrief)
        }
        appendLine("Be concise and practical. Plain text bullets only.")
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
        ConsensusStrategy.RAFT -> "Prioritize the Coordinator/Lead direction and align all details to it."
        ConsensusStrategy.CRDT -> "Merge every non-conflicting actionable point cleanly without losing coverage."
        ConsensusStrategy.GOSSIP -> "Refine the plan by explicitly addressing the Critic's risks and Executor's constraints."
      }
    val transcript = workers.joinToString("\n\n") { "### ${it.role.title}\n${it.output}" }
    val prompt =
      """
      Synthesize a final unified answer for the user's objective using the ${topology.label} swarm and ${consensus.label} consensus.
      Rule: $strategyRule
      Objective: $task

      Agent Outputs:
      $transcript

      Output a crisp final action plan (under 140 words) with:
      1. Consensus verdict (1 sentence)
      2. 3–4 concrete next actions
      """.trimIndent()

    val model =
      Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig =
          generationConfig {
            maxOutputTokens = 420
            thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
          },
      )
    return withTimeout(WORKER_TIMEOUT_MS) {
      model.generateContent(prompt).text?.trim().orEmpty()
    }.ifBlank { workers.joinToString("\n") { "• ${it.role.title}: ${it.output.lineSequence().firstOrNull().orEmpty()}" } }
  }

  /**
   * Deterministic offline swarm runner so the user can always decompose goals & recall local patterns without internet.
   */
  fun buildOfflineSwarm(
    task: String,
    topology: SwarmTopology,
    consensus: ConsensusStrategy,
    matched: List<SemanticMatch>,
    startMs: Long = System.currentTimeMillis(),
  ): SwarmRun {
    val clauses =
      task
        .split(Regex("[,;]|\\band\\b|\\bthen\\b", RegexOption.IGNORE_CASE))
        .map { it.trim() }
        .filter { it.length >= 3 }
        .ifEmpty { listOf(task) }

    val recallLine =
      if (matched.isEmpty()) "No local memory matched yet — run online or save a pattern after finishing."
      else "Matched ${matched.size} item(s): ${matched.joinToString(", ") { it.title }}."

    val roles =
      when (topology) {
        SwarmTopology.HIERARCHICAL ->
          listOf(SwarmRole.COORDINATOR, SwarmRole.PLANNER, SwarmRole.EXECUTOR, SwarmRole.CRITIC)
        SwarmTopology.MESH ->
          listOf(SwarmRole.PLANNER, SwarmRole.RESEARCHER, SwarmRole.EXECUTOR, SwarmRole.CRITIC)
        SwarmTopology.HYBRID ->
          listOf(SwarmRole.COORDINATOR, SwarmRole.PLANNER, SwarmRole.RESEARCHER, SwarmRole.EXECUTOR, SwarmRole.CRITIC)
      }

    val workers =
      roles.map { role ->
        val body =
          when (role) {
            SwarmRole.COORDINATOR ->
              "Lead scoped ${clauses.size} workstream(s) under ${topology.label}: ${clauses.take(3).joinToString(" • ")}."
            SwarmRole.PLANNER ->
              clauses.take(3).mapIndexed { i, c -> "${i + 1}. $c" }.joinToString("\n")
            SwarmRole.RESEARCHER ->
              recallLine
            SwarmRole.EXECUTOR ->
              "Start immediately with: \"${clauses.first()}\". Log progress as a goal or reminder in Cole."
            SwarmRole.CRITIC ->
              "Check dependencies, permissions, and offline limits before finalizing \"${clauses.last()}\"."
          }
        SwarmWorkerResult(role = role, output = body, latencyMs = 2L, usedOnlineModel = false)
      }

    val synthesis =
      buildString {
        appendLine("Offline ${consensus.label} verdict for ${topology.label} swarm:")
        clauses.take(3).forEachIndexed { idx, clause ->
          appendLine("${idx + 1}. Complete: $clause")
        }
        if (matched.isNotEmpty()) {
          append("Reused context: ${matched.first().title}.")
        } else {
          append("Tip: Reconnect anytime for full cloud multi-agent reasoning.")
        }
      }.trim()

    return SwarmRun(
      id = UUID.randomUUID().toString(),
      task = task,
      topology = topology,
      consensus = consensus,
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
