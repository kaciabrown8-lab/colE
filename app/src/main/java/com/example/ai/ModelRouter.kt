package com.example.ai

enum class ModelOption(
  val label: String,
  val shortLabel: String,
  val modelId: String,
  val description: String,
) {
  AUTO(
    label = "Auto (Online / Offline)",
    shortLabel = "Auto",
    modelId = "auto",
    description = "Automatically switches between Hydrogen, Flash-Lite, and Offline Engine.",
  ),
  HYDROGEN(
    label = "Hydrogen (Deep)",
    shortLabel = "Hydrogen",
    modelId = "gemini-4-hydrogen",
    description = "Best for coding, planning, vision analysis, and complex reasoning.",
  ),
  FLASH_LITE(
    label = "Flash-Lite (Fast)",
    shortLabel = "Flash",
    modelId = "gemini-3.5-flash-lite",
    description = "Ultra-fast responses for casual chat and live voice turns.",
  ),
  OFFLINE_LOCAL(
    label = "Offline (On-Device)",
    shortLabel = "Offline",
    modelId = "offline-local",
    description = "Zero internet needed for alarms, timers, notes, lists, goals & local lookup.",
  );

  companion object {
    fun fromRaw(raw: String?): ModelOption =
      entries.firstOrNull { it.name == raw || it.modelId == raw } ?: AUTO
  }
}

data class ResolvedModelDecision(
  val option: ModelOption,
  val isOffline: Boolean,
  val reason: String,
)

object ModelRouter {
  private val DEEP_WORK_KEYWORDS =
    listOf(
      "code", "kotlin", "python", "debug", "error", "stacktrace", "architecture",
      "compare", "analyze", "plan", "strategy", "research", "design", "refactor",
      "explain in detail", "step by step", "summarize", "write a", "audit",
    )

  /**
   * Resolves which model should handle the current request based on live connectivity,
   * user/agent preference, execution mode, attachment, and prompt complexity.
   */
  fun resolve(
    preferredOption: ModelOption,
    isOnline: Boolean,
    executionMode: AgentExecutionMode = AgentExecutionMode.CHAT,
    hasImage: Boolean = false,
    isLiveVoice: Boolean = false,
    prompt: String = "",
  ): ResolvedModelDecision {
    if (preferredOption == ModelOption.OFFLINE_LOCAL) {
      return ResolvedModelDecision(
        option = ModelOption.OFFLINE_LOCAL,
        isOffline = true,
        reason = "Offline mode selected",
      )
    }
    if (!isOnline) {
      return ResolvedModelDecision(
        option = ModelOption.OFFLINE_LOCAL,
        isOffline = true,
        reason = "No internet — switched automatically to Offline Engine",
      )
    }
    if (preferredOption == ModelOption.HYDROGEN) {
      return ResolvedModelDecision(
        option = ModelOption.HYDROGEN,
        isOffline = false,
        reason = "Agent/user selected Hydrogen",
      )
    }
    if (preferredOption == ModelOption.FLASH_LITE) {
      return ResolvedModelDecision(
        option = ModelOption.FLASH_LITE,
        isOffline = false,
        reason = "Agent/user selected Flash-Lite",
      )
    }

    // AUTO routing: choose Hydrogen for complex/vision/research/swarm work, Flash-Lite for snappy turns
    val lower = prompt.lowercase()
    val looksComplex =
      hasImage ||
        executionMode != AgentExecutionMode.CHAT ||
        prompt.length > 160 ||
        DEEP_WORK_KEYWORDS.any { it in lower }

    return if (looksComplex && !isLiveVoice) {
      ResolvedModelDecision(
        option = ModelOption.HYDROGEN,
        isOffline = false,
        reason = "Auto • complex task routed to Hydrogen",
      )
    } else if (hasImage) {
      ResolvedModelDecision(
        option = ModelOption.HYDROGEN,
        isOffline = false,
        reason = "Auto • image routed to Hydrogen",
      )
    } else {
      ResolvedModelDecision(
        option = ModelOption.FLASH_LITE,
        isOffline = false,
        reason = "Auto • fast chat routed to Flash-Lite",
      )
    }
  }
}
