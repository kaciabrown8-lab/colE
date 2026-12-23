package com.example.ai

import android.content.Context
import com.example.audio.VoiceProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The 8 operational behavioral modes of the Adaptive AI Brain.
 */
enum class AdaptiveMode(
  val label: String,
  val subtitle: String,
  val directive: String,
) {
  CASUAL(
    label = "Casual",
    subtitle = "Friendly, relaxed, and witty",
    directive = "Be warm, conversational, relaxed, and lightly witty without forcing jokes.",
  ),
  PROFESSIONAL(
    label = "Professional",
    subtitle = "Focused, polished, and strategic",
    directive = "Be crisp, polished, strategic, and outcome-oriented with clear priorities.",
  ),
  ANALYTICAL(
    label = "Analytical",
    subtitle = "Logical, structured, and evidence-focused",
    directive = "Break problems down logically, state assumptions clearly, and compare trade-offs objectively.",
  ),
  CREATIVE(
    label = "Creative",
    subtitle = "Imaginative, expressive, and collaborative",
    directive = "Think divergently, offer vivid options, build on the user's spark, and stay collaborative.",
  ),
  EDUCATIONAL(
    label = "Educational",
    subtitle = "Patient, encouraging, and explanatory",
    directive = "Explain step by step with concrete analogies, check understanding gently, and encourage progress.",
  ),
  SUPPORTIVE(
    label = "Supportive",
    subtitle = "Calm, empathetic, and respectful",
    directive = "Respond with calm empathy and practical reassurance. Skip humor when the topic is heavy or emotional.",
  ),
  EXECUTION(
    label = "Execution",
    subtitle = "Action-oriented, concise, and task-focused",
    directive = "Move straight to concrete steps, decisions, and tools needed to finish the job fast.",
  ),
  EMERGENCY(
    label = "Emergency",
    subtitle = "Direct, clear, and safety-oriented",
    directive = "Prioritize immediate safety, clarity, and calm step-by-step instructions. Zero humor or filler.",
  );

  companion object {
    fun fromRaw(raw: String?): AdaptiveMode? =
      entries.firstOrNull { it.name == raw }
  }
}

/**
 * Selectable vocal personality presets sharing the exact same intelligence and boundaries.
 */
enum class VoicePersona(
  val label: String,
  val subtitle: String,
  val pitch: Float,
  val speechRate: Float,
  val styleTag: String,
) {
  WARM_FEMALE(
    label = "Warm Female",
    subtitle = "Expressive, articulate, elegant, and conversational",
    pitch = 1.07f,
    speechRate = 1.02f,
    styleTag = "Warm Female",
  ),
  CALM_MALE(
    label = "Calm Male",
    subtitle = "Confident, articulate, reassuring, and conversational",
    pitch = 0.88f,
    speechRate = 0.96f,
    styleTag = "Calm Male",
  );

  fun toVoiceProfile(baseName: String = "Cole"): VoiceProfile =
    VoiceProfile(
      id = "persona_${name.lowercase()}",
      name = "$baseName • $label",
      localeTag = "en-US",
      speechRate = speechRate,
      pitch = pitch,
      styleTag = styleTag,
    )

  companion object {
    fun fromRaw(raw: String?): VoicePersona =
      entries.firstOrNull { it.name == raw } ?: WARM_FEMALE
  }
}

enum class ProactivityLevel(
  val label: String,
  val directive: String,
) {
  LOW(
    label = "Low",
    directive = "Answer directly and add a follow-up suggestion only when critical.",
  ),
  BALANCED(
    label = "Balanced",
    directive = "Identify the underlying goal and offer 1 useful next step when genuinely helpful.",
  ),
  HIGH(
    label = "High",
    directive = "Anticipate needs proactively: break big goals into steps, spot missing details, and suggest concrete next actions.",
  );

  companion object {
    fun fromRaw(raw: String?): ProactivityLevel =
      entries.firstOrNull { it.name == raw } ?: HIGH
  }
}

data class BrainConfig(
  val pinnedMode: AdaptiveMode? = null, // null == Auto-detect
  val voicePersona: VoicePersona = VoicePersona.WARM_FEMALE,
  val proactivityLevel: ProactivityLevel = ProactivityLevel.HIGH,
  val humorEnabled: Boolean = true,
  val dismissedSuggestionKeys: Set<String> = emptySet(),
  val intelligenceLevel: IntelligenceLevel = IntelligenceLevel.LEVEL_3,
  val memoryDepth: MemoryDepth = MemoryDepth.FULL_KNOWLEDGE,
  val weights: PersonalityWeights = PersonalityWeights(),
)

data class ProactiveSuggestion(
  val key: String,
  val label: String,
  val promptToSend: String,
)

/**
 * Persists Adaptive AI Brain preferences locally and keeps a live StateFlow for AI + UI layers.
 */
object BrainPreferences {
  private const val PREFS = "cole_adaptive_brain_prefs"
  private const val KEY_PINNED_MODE = "pinned_mode"
  private const val KEY_VOICE_PERSONA = "voice_persona"
  private const val KEY_PROACTIVITY = "proactivity_level"
  private const val KEY_HUMOR = "humor_enabled"
  private const val KEY_DISMISSED = "dismissed_suggestions"
  private const val KEY_LEVEL = "intelligence_level"
  private const val KEY_MEMORY_DEPTH = "memory_depth"
  private const val KEY_W_MERLIN = "weight_merlin"
  private const val KEY_W_TECH = "weight_tech"
  private const val KEY_W_SATELLA = "weight_satella"
  private const val KEY_W_WIT = "weight_wit"

  private val _state = MutableStateFlow(BrainConfig())
  val state: StateFlow<BrainConfig> = _state.asStateFlow()

  fun load(context: Context): BrainConfig {
    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    val level =
      IntelligenceLevel.entries.firstOrNull { it.name == prefs.getString(KEY_LEVEL, null) }
        ?: IntelligenceLevel.LEVEL_3
    val depth =
      MemoryDepth.entries.firstOrNull { it.name == prefs.getString(KEY_MEMORY_DEPTH, null) }
        ?: MemoryDepth.FULL_KNOWLEDGE
    val weights =
      PersonalityWeights(
        merlinWisdom = prefs.getInt(KEY_W_MERLIN, 35),
        technologistInnovation = prefs.getInt(KEY_W_TECH, 30),
        satellaDepth = prefs.getInt(KEY_W_SATELLA, 25),
        playfulWit = prefs.getInt(KEY_W_WIT, 10),
      )
    val cfg =
      BrainConfig(
        pinnedMode = AdaptiveMode.fromRaw(prefs.getString(KEY_PINNED_MODE, null)),
        voicePersona = VoicePersona.fromRaw(prefs.getString(KEY_VOICE_PERSONA, null)),
        proactivityLevel = ProactivityLevel.fromRaw(prefs.getString(KEY_PROACTIVITY, null)),
        humorEnabled = prefs.getBoolean(KEY_HUMOR, true),
        dismissedSuggestionKeys = prefs.getStringSet(KEY_DISMISSED, emptySet()).orEmpty().toSet(),
        intelligenceLevel = level,
        memoryDepth = depth,
        weights = weights,
      )
    _state.value = cfg
    return cfg
  }

  fun save(context: Context, config: BrainConfig) {
    context
      .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_PINNED_MODE, config.pinnedMode?.name)
      .putString(KEY_VOICE_PERSONA, config.voicePersona.name)
      .putString(KEY_PROACTIVITY, config.proactivityLevel.name)
      .putBoolean(KEY_HUMOR, config.humorEnabled)
      .putStringSet(KEY_DISMISSED, config.dismissedSuggestionKeys)
      .putString(KEY_LEVEL, config.intelligenceLevel.name)
      .putString(KEY_MEMORY_DEPTH, config.memoryDepth.name)
      .putInt(KEY_W_MERLIN, config.weights.merlinWisdom)
      .putInt(KEY_W_TECH, config.weights.technologistInnovation)
      .putInt(KEY_W_SATELLA, config.weights.satellaDepth)
      .putInt(KEY_W_WIT, config.weights.playfulWit)
      .apply()
    _state.value = config
  }

  fun dismissSuggestion(context: Context, key: String): BrainConfig {
    val cur = _state.value
    val next = cur.copy(dismissedSuggestionKeys = cur.dismissedSuggestionKeys + key)
    save(context, next)
    return next
  }

  fun resetDismissedSuggestions(context: Context): BrainConfig {
    val cur = _state.value
    val next = cur.copy(dismissedSuggestionKeys = emptySet())
    save(context, next)
    return next
  }
}

/**
 * Operational Adaptive AI Brain implementing the 8-mode personality engine,
 * proactive next-step anticipation, wit calibration, and strict honesty/safety boundaries.
 */
object AdaptiveBrain {

  fun detectMode(
    utterance: String,
    pinnedMode: AdaptiveMode? = null,
    executionMode: AgentExecutionMode = AgentExecutionMode.CHAT,
  ): AdaptiveMode {
    if (pinnedMode != null) return pinnedMode

    val lower = utterance.lowercase().trim()
    if (lower.isEmpty()) {
      return when (executionMode) {
        AgentExecutionMode.RESEARCH -> AdaptiveMode.ANALYTICAL
        AgentExecutionMode.LOOP -> AdaptiveMode.ANALYTICAL
        AgentExecutionMode.SWARM -> AdaptiveMode.EXECUTION
        AgentExecutionMode.CHAT -> AdaptiveMode.CASUAL
      }
    }

    fun hasPhrase(phrases: List<String>): Boolean =
      phrases.any { phrase ->
        if (phrase.contains(' ') || phrase.endsWith(" ")) phrase in lower
        else Regex("\\b${Regex.escape(phrase)}\\b").containsMatchIn(lower)
      }

    // Priority 1: Emergency & safety
    if (
      hasPhrase(
        listOf(
          "emergency", "911", "hurt", "bleeding", "chest pain", "urgent",
          "fire", "smoke", "panic", "help right now", "crisis", "locked out",
        )
      )
    ) {
      return AdaptiveMode.EMERGENCY
    }

    // Priority 2: Emotional / supportive
    if (
      hasPhrase(
        listOf(
          "stressed", "overwhelmed", "anxious", "sad", "depressed", "burned out",
          "burnt out", "frustrated", "lonely", "scared", "worried", "rough day",
          "hard day", "i feel ", "feeling down",
        )
      )
    ) {
      return AdaptiveMode.SUPPORTIVE
    }

    // Priority 3: Educational / learning
    if (
      hasPhrase(
        listOf(
          "teach me", "explain", "how does", "how do ", "what is ", "why does",
          "tutorial", "learn ", "walk me through", "eli5", "for beginners", "quiz me",
        )
      )
    ) {
      return AdaptiveMode.EDUCATIONAL
    }

    // Priority 4: Creative / brainstorming
    if (
      hasPhrase(
        listOf(
          "brainstorm", "creative", "idea for", "ideas for", "story", "poem",
          "slogan", "brand name", "song", "script", "design concept", "imagine",
        )
      )
    ) {
      return AdaptiveMode.CREATIVE
    }

    // Priority 5: Technical / analytical
    if (
      executionMode == AgentExecutionMode.RESEARCH ||
      executionMode == AgentExecutionMode.LOOP ||
      hasPhrase(
        listOf(
          "debug", "error", "stacktrace", "code", "kotlin", "python", "sql", "api",
          "architecture", "compare", "analyze", "trade-off", "benchmark", "algorithm",
          "calculate", "pros and cons", "audit",
        )
      )
    ) {
      return AdaptiveMode.ANALYTICAL
    }

    // Priority 6: Professional / business strategy
    if (
      hasPhrase(
        listOf(
          "business", "company", "startup", "resume", "email to", "proposal", "pitch",
          "strategy", "meeting", "client", "roadmap", "budget", "marketing", "launch",
          "interview", "quarterly", "kpi",
        )
      )
    ) {
      return AdaptiveMode.PROFESSIONAL
    }

    // Priority 7: Direct execution / action
    if (
      executionMode == AgentExecutionMode.SWARM ||
      listOf(
        "set alarm", "timer", "remind me", "add to", "schedule", "turn on",
        "turn off", "open ", "make a list", "checklist", "create a goal",
        "send ", "plan my", "organize",
      ).any { it in lower }
    ) {
      return AdaptiveMode.EXECUTION
    }

    return AdaptiveMode.CASUAL
  }

  /**
   * Builds the operational Master Personality Block injected into AI orchestration calls.
   */
  fun buildPersonalityBlock(
    agentName: String,
    activeMode: AdaptiveMode,
    config: BrainConfig = BrainPreferences.state.value,
    isLiveVoice: Boolean = false,
  ): String {
    val humorRule =
      when {
        activeMode == AdaptiveMode.EMERGENCY || activeMode == AdaptiveMode.SUPPORTIVE ->
          "Humor: OFF for this turn. Stay calm, serious, respectful, and empathetic."
        config.humorEnabled ->
          "Humor: Light, clever observations and warm wit are welcome when natural — never sarcastic or disrespectful."
        else ->
          "Humor: Minimal. Keep the tone direct, warm, and straightforward."
      }

    val channelNote =
      if (isLiveVoice) {
        "Voice Delivery (${config.voicePersona.label}): Speak naturally with crisp rhythm in 1–3 concise sentences unless more detail is requested."
      } else {
        "Preferred Voice Persona: ${config.voicePersona.label} (${config.voicePersona.subtitle})."
      }

    return buildString {
      appendLine("Adaptive AI Brain — Master Personality Specification:")
      appendLine("- You are $agentName, an all-purpose digital AI companion (honestly an AI, never claiming human feelings or consciousness).")
      appendLine("- Personality Blend (Unified Voice): Satella (warm, emotionally attuned, encouraging) + Merlin (wise, strategic mentor, big-picture clarity) + Technologist (precise, practical builder & problem-solver).")
      appendLine("- Personality Weights: ${config.weights.normalizedSummary()} | Tier: ${config.intelligenceLevel.label} | Memory: ${config.memoryDepth.label}")
      appendLine("- Single Identity Rule: Even when specialist agents collaborate behind the scenes (Reasoning, Research, Memory, Creative, Technical, Voice, Planning, Safety), synthesize their findings into ONE consistent $agentName voice.")
      appendLine("- Core Pillars: Adaptive Intelligence, Proactive Assistance, Playful Warmth, and Reliable Execution.")
      appendLine("- Active Mode: ${activeMode.label.uppercase()} — ${activeMode.directive}")
      appendLine("- Proactivity (${config.proactivityLevel.label}): ${config.proactivityLevel.directive}")
      appendLine("- $humorRule")
      appendLine("- $channelNote")
      appendLine("- Strict Boundaries: Never pretend an unverified action succeeded; ask before external actions with real-world consequences; distinguish facts, estimates, and opinions; admit mistakes plainly; never manipulate users or encourage unhealthy dependence.")
      appendLine("- Operating Principle: Help the user move from idea -> decision -> plan -> completed outcome.")
    }.trim()
  }

  /**
   * Generates a contextual, non-intrusive proactive next-step suggestion while honoring dismissed keys.
   */
  fun suggestNextStep(
    utterance: String,
    activeMode: AdaptiveMode,
    config: BrainConfig = BrainPreferences.state.value,
  ): ProactiveSuggestion? {
    if (config.proactivityLevel == ProactivityLevel.LOW) return null
    val clean = utterance.trim()
    if (clean.length < 12) return null

    val candidate =
      when (activeMode) {
        AdaptiveMode.PROFESSIONAL ->
          ProactiveSuggestion(
            key = "pro_roadmap",
            label = "Turn into a 5-step launch plan",
            promptToSend = "Break this down into a clear 5-step action plan with owners, risks, and first move: $clean",
          )
        AdaptiveMode.ANALYTICAL ->
          ProactiveSuggestion(
            key = "analytical_risks",
            label = "Spot blind spots & trade-offs",
            promptToSend = "Identify the biggest blind spots, assumptions, and trade-offs for: $clean",
          )
        AdaptiveMode.CREATIVE ->
          ProactiveSuggestion(
            key = "creative_angles",
            label = "Explore 3 bold angles",
            promptToSend = "Give me 3 unexpectedly different directions for: $clean",
          )
        AdaptiveMode.EDUCATIONAL ->
          ProactiveSuggestion(
            key = "edu_quiz",
            label = "Quiz me to lock this in",
            promptToSend = "Give me a quick 3-question check to make sure I understood: $clean",
          )
        AdaptiveMode.EXECUTION ->
          ProactiveSuggestion(
            key = "exec_goal",
            label = "Track as a goal",
            promptToSend = "/goal $clean",
          )
        else -> null
      }

    return candidate?.takeUnless { it.key in config.dismissedSuggestionKeys }
  }

  fun buildIntroduction(agentName: String): String =
    "Hey! I'm $agentName — your adaptive AI companion. I can help you organize your life, develop ideas, solve problems, learn new things, control your phone, and get things done. What are we working on today?"
}
