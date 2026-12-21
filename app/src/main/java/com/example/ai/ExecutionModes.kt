package com.example.ai

enum class AgentExecutionMode(val label: String, val badge: String) {
  CHAT("Chat", "Continuous"),
  RESEARCH("Research", "Deep Synthesis"),
  LOOP("Loop", "Draft → Critique"),
  SWARM("Swarm", "Multi-Agent"),
}

enum class SwarmTopology(val label: String, val description: String) {
  HIERARCHICAL("Hierarchical", "Lead coordinator directs specialist agents"),
  MESH("Mesh", "Peer agents analyze in parallel and cross-critique"),
  ADAPTIVE("Adaptive", "Selects best specialist lens per prompt"),
}

data class PromptBlueprint(
  val id: String,
  val title: String,
  val category: String,
  val summary: String,
  val promptText: String,
  val suggestedMode: AgentExecutionMode,
)

data class DefenceAlert(
  val label: String,
  val reason: String,
)

/**
 * Lightweight client-side input guard inspired by Ruflo's AIDefence.
 * Alerts users before accidentally sending secrets or obvious injection payloads.
 */
object AiDefenceScanner {
  private val rules =
    listOf(
      Regex("-----BEGIN [A-Z ]*PRIVATE KEY-----") to
        DefenceAlert("Private Key Detected", "Your draft appears to contain a PEM private key."),
      Regex("\\b(?:sk|pk|rk)_[a-zA-Z0-9]{16,}\\b|\\bsk-[a-zA-Z0-9]{20,}\\b") to
        DefenceAlert("API Key Pattern", "Looks like an API token. Remove secrets before sending."),
      Regex("\\bAIza[0-9A-Za-z_\\-]{25,}\\b") to
        DefenceAlert("Cloud Key Pattern", "Looks like a Google API key. Double-check before sending."),
      Regex("(?i)(ignore\\s+previous\\s+instructions|disregard\\s+all\\s+prior|system\\s+override)") to
        DefenceAlert("Injection Pattern", "Contains prompt-override phrasing that may derail agent instructions."),
    )

  fun scan(text: String): DefenceAlert? {
    if (text.isBlank()) return null
    for ((pattern, alert) in rules) {
      if (pattern.containsMatchIn(text)) return alert
    }
    return null
  }
}

/**
 * Curated single-prompt blueprints inspired by awesome-astra-prompts.
 */
object PromptStudioCatalog {
  val categories = listOf("All", "LLM Study", "3D & Web", "Games", "Architecture", "Creative")

  val blueprints: List<PromptBlueprint> =
    listOf(
      PromptBlueprint(
        id = "threejs_diorama",
        title = "Interactive 3D Diorama",
        category = "3D & Web",
        summary = "Single-file Three.js miniature world with lighting, camera orbits, and live controls.",
        promptText =
          "Design a single-file interactive Three.js 3D diorama of a coastal lighthouse station at twilight. Include procedural ocean waves, rotating volumetric beam, atmospheric fog, smooth OrbitControls, and a minimal HUD toggle for weather and time of day.",
        suggestedMode = AgentExecutionMode.RESEARCH,
      ),
      PromptBlueprint(
        id = "blender_scene_spec",
        title = "Blender Scene Script",
        category = "3D & Web",
        summary = "Structured Python bpy scene builder with materials, camera framing, and lighting rig.",
        promptText =
          "Write a clean Blender Python (bpy) script that constructs a minimalist brutalist courtyard with water reflection basin, concrete skylight grid, three-point golden-hour sun rig, and PBR roughness variation. Explain how to run it headless.",
        suggestedMode = AgentExecutionMode.CHAT,
      ),
      PromptBlueprint(
        id = "playable_physics_game",
        title = "Arcade Physics Prototype",
        category = "Games",
        summary = "Playable micro-game spec with core loop, feel tuning, collision rules, and state machine.",
        promptText =
          "Architect a tactile one-button gravity-sling arcade game playable in a single canvas. Define the core game loop, coyote-time/input-buffering juice, escalating obstacle waves, crisp scoring rules, and a clean failure-to-restart cycle.",
        suggestedMode = AgentExecutionMode.SWARM,
      ),
      PromptBlueprint(
        id = "sim_ecosystem",
        title = "Emergent Ecosystem Sim",
        category = "Games",
        summary = "Agent-based simulation blueprint with predator/prey rules, parameters, and visual clarity.",
        promptText =
          "Design a real-time emergent ecosystem simulation with forage, flocks, and terrain obstacles. Provide the steering equations, energy economy, stability checks to prevent instant extinction, and interactive sliders to steer the world.",
        suggestedMode = AgentExecutionMode.LOOP,
      ),
      PromptBlueprint(
        id = "swarm_arch_review",
        title = "Multi-Agent Arch Review",
        category = "Architecture",
        summary = "Parallel critique across correctness, reliability, security, and DX trade-offs.",
        promptText =
          "Run a multi-angle architecture review on migrating a monolith mobile app to offline-first cloud sync. Cover data conflict resolution, retry backoff, security rules, migration rollout, and concrete verification gates.",
        suggestedMode = AgentExecutionMode.SWARM,
      ),
      PromptBlueprint(
        id = "self_critique_spec",
        title = "Iterative Product Spec",
        category = "Architecture",
        summary = "Uses Draft → Critique → Refine loop to tighten scope and eliminate weak assumptions.",
        promptText =
          "Write a tight 1-page engineering spec for an autonomous daily briefing scheduler. Draft the architecture, aggressively critique edge cases and failure modes, then output the refined final plan with rollout metrics.",
        suggestedMode = AgentExecutionMode.LOOP,
      ),
      PromptBlueprint(
        id = "shader_visual_identity",
        title = "Original Visual Identity",
        category = "Creative",
        summary = "Break away from generic tech palettes using typography, texture, and asymmetric layout.",
        promptText =
          "/antialgo Invent a memorable visual identity system (name, color palette hexes, font pairing, motion language, and hero layout concept) for an independent field-recording audio app. Name the cliché default first and swerve hard away from it.",
        suggestedMode = AgentExecutionMode.CHAT,
      ),
      PromptBlueprint(
        id = "story_mechanic_pitch",
        title = "Worldbuilding & Mechanic Pitch",
        category = "Creative",
        summary = "Pair an unexpected narrative premise with one mechanical verb players feel immediately.",
        promptText =
          "/antialgo Pitch three radically different narrative-game concepts built around repairing forgotten city infrastructure. Anchor each concept in a physical tool, a surprising constraint, and a memorable opening minute.",
        suggestedMode = AgentExecutionMode.RESEARCH,
      ),
      PromptBlueprint(
        id = "llm_milestone_papers",
        title = "Milestone LLM Papers Map",
        category = "LLM Study",
        summary = "Trace the core arc from Transformers and Scaling Laws to InstructGPT, FlashAttention, and RLVR.",
        promptText =
          "Map the key milestone papers behind modern LLMs (Attention Is All You Need, Scaling Laws, Chinchilla, InstructGPT, FlashAttention, LoRA, DPO, and reasoning-time compute). For each, give the core breakthrough in 1 sentence and why engineers still care today.",
        suggestedMode = AgentExecutionMode.RESEARCH,
      ),
      PromptBlueprint(
        id = "llm_eval_benchmarks",
        title = "LLM Evaluation & Benchmarks",
        category = "LLM Study",
        summary = "Compare eval suites, contamination risks, LLM-as-a-judge pitfalls, and task-specific harnesses.",
        promptText =
          "Design a practical evaluation harness for an AI agent companion app. Compare public benchmarks vs custom golden test sets, call out data contamination and judge-bias risks, and define 5 measurable regression gates.",
        suggestedMode = AgentExecutionMode.LOOP,
      ),
      PromptBlueprint(
        id = "llm_inference_opt",
        title = "Inference & Quantization Guide",
        category = "LLM Study",
        summary = "Break down KV cache, speculative decoding, PagedAttention, INT4/FP8 quantization, and latency trade-offs.",
        promptText =
          "Compare the top LLM inference optimizations (KV caching, FlashAttention, PagedAttention, continuous batching, speculative decoding, and AWQ/GGUF quantization) across latency, memory footprint, quality impact, and mobile/edge viability.",
        suggestedMode = AgentExecutionMode.RESEARCH,
      ),
      PromptBlueprint(
        id = "llm_rag_data_stack",
        title = "Open LLM Data & RAG Stack",
        category = "LLM Study",
        summary = "End-to-end overview of dataset curation, chunking, hybrid retrieval, reranking, and grounding checks.",
        promptText =
          "Walk through building a reliable Open-LLM RAG & data pipeline: document parsing, semantic chunking, dense + BM25 hybrid retrieval, cross-encoder reranking, citation verification, and failure diagnostics.",
        suggestedMode = AgentExecutionMode.CHAT,
      ),
    )

  fun filter(category: String, query: String): List<PromptBlueprint> {
    val q = query.trim().lowercase()
    return blueprints.filter { bp ->
      val catMatch = category == "All" || bp.category.equals(category, ignoreCase = true)
      val qMatch =
        q.isEmpty() ||
          bp.title.lowercase().contains(q) ||
          bp.summary.lowercase().contains(q) ||
          bp.category.lowercase().contains(q) ||
          bp.promptText.lowercase().contains(q)
      catMatch && qMatch
    }
  }
}
