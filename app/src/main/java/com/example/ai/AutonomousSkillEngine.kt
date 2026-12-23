package com.example.ai

import android.content.Context
import com.example.data.AgentSkill
import com.example.data.SkillCategory
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

enum class SkillActionKind(val label: String) {
  CREATED("Created"),
  SELECTED("Auto-Selected"),
  UPDATED("Updated"),
  ENABLED("Enabled"),
  DISABLED("Disabled"),
  DELETED("Deleted"),
}

data class SkillAutonomyConfig(
  val enabled: Boolean = true,
  val autoSelect: Boolean = true,
  val autoCreate: Boolean = true,
  val autoManage: Boolean = true,
)

data class SkillActionLogEntry(
  val id: String,
  val kind: SkillActionKind,
  val command: String,
  val reason: String,
  val timestampMs: Long = System.currentTimeMillis(),
)

data class SkillUndoSnapshot(
  val originalSkill: AgentSkill,
  val actionKind: SkillActionKind,
)

sealed interface AutonomousSkillMutation {
  data class Create(
    val name: String,
    val command: String,
    val category: SkillCategory,
    val description: String,
    val instructions: String,
    val reason: String,
  ) : AutonomousSkillMutation

  data class Update(
    val skillId: String,
    val name: String,
    val command: String,
    val category: SkillCategory,
    val description: String,
    val instructions: String,
    val enabled: Boolean,
    val reason: String,
  ) : AutonomousSkillMutation

  data class Toggle(
    val skill: AgentSkill,
    val targetEnabled: Boolean,
    val reason: String,
  ) : AutonomousSkillMutation

  data class Delete(
    val skill: AgentSkill,
    val reason: String,
  ) : AutonomousSkillMutation
}

/**
 * Persistent settings + audit log + undo snapshot for Cole's autonomous skill control.
 */
object SkillAutonomyStore {
  private const val PREFS = "cole_skill_autonomy_prefs"
  private const val KEY_ENABLED = "enabled"
  private const val KEY_AUTO_SELECT = "auto_select"
  private const val KEY_AUTO_CREATE = "auto_create"
  private const val KEY_AUTO_MANAGE = "auto_manage"
  private const val KEY_LOG = "action_log_json"
  private const val MAX_LOG = 25

  private val _config = MutableStateFlow(SkillAutonomyConfig())
  val config: StateFlow<SkillAutonomyConfig> = _config.asStateFlow()

  private val _logs = MutableStateFlow<List<SkillActionLogEntry>>(emptyList())
  val logs: StateFlow<List<SkillActionLogEntry>> = _logs.asStateFlow()

  private val _undoSnapshot = MutableStateFlow<SkillUndoSnapshot?>(null)
  val undoSnapshot: StateFlow<SkillUndoSnapshot?> = _undoSnapshot.asStateFlow()

  fun load(context: Context): SkillAutonomyConfig {
    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    val cfg =
      SkillAutonomyConfig(
        enabled = prefs.getBoolean(KEY_ENABLED, true),
        autoSelect = prefs.getBoolean(KEY_AUTO_SELECT, true),
        autoCreate = prefs.getBoolean(KEY_AUTO_CREATE, true),
        autoManage = prefs.getBoolean(KEY_AUTO_MANAGE, true),
      )
    _config.value = cfg
    _logs.value = parseLogs(prefs.getString(KEY_LOG, null))
    return cfg
  }

  fun saveConfig(context: Context, cfg: SkillAutonomyConfig) {
    context
      .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
      .edit()
      .putBoolean(KEY_ENABLED, cfg.enabled)
      .putBoolean(KEY_AUTO_SELECT, cfg.autoSelect)
      .putBoolean(KEY_AUTO_CREATE, cfg.autoCreate)
      .putBoolean(KEY_AUTO_MANAGE, cfg.autoManage)
      .apply()
    _config.value = cfg
  }

  fun recordAction(
    context: Context?,
    kind: SkillActionKind,
    command: String,
    reason: String,
    undo: SkillUndoSnapshot? = null,
  ) {
    val entry =
      SkillActionLogEntry(
        id = "sklog_${System.currentTimeMillis()}_${(0..999).random()}",
        kind = kind,
        command = command.ifBlank { "/skill" },
        reason = reason.take(140),
      )
    val next = (listOf(entry) + _logs.value).take(MAX_LOG)
    _logs.value = next
    if (undo != null) {
      _undoSnapshot.value = undo
    }
    if (context != null) {
      context
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_LOG, serializeLogs(next))
        .apply()
    }
  }

  fun clearUndo() {
    _undoSnapshot.value = null
  }

  fun clearLogs(context: Context) {
    _logs.value = emptyList()
    _undoSnapshot.value = null
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_LOG).apply()
  }

  private fun serializeLogs(entries: List<SkillActionLogEntry>): String {
    val arr = JSONArray()
    entries.forEach { e ->
      arr.put(
        JSONObject()
          .put("id", e.id)
          .put("kind", e.kind.name)
          .put("command", e.command)
          .put("reason", e.reason)
          .put("timestampMs", e.timestampMs)
      )
    }
    return arr.toString()
  }

  private fun parseLogs(raw: String?): List<SkillActionLogEntry> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.optJSONObject(i) ?: continue
          val kind =
            SkillActionKind.entries.firstOrNull { it.name == o.optString("kind") }
              ?: SkillActionKind.SELECTED
          add(
            SkillActionLogEntry(
              id = o.optString("id", "log_$i"),
              kind = kind,
              command = o.optString("command", "/skill"),
              reason = o.optString("reason", ""),
              timestampMs = o.optLong("timestampMs", 0L),
            )
          )
        }
      }
    }.getOrDefault(emptyList())
  }
}

/**
 * Gives Cole real automated control over the full skill lifecycle:
 * - auto-selecting the best matching skill on regular prompts (no /command required)
 * - auto-creating reusable skills from repeatable workflow phrasing
 * - auto-auditing, improving, enabling/disabling, and deduplicating the skill library
 */
object AutonomousSkillEngine {
  private const val MODEL_NAME = "gemini-3.5-flash-lite"
  private const val TIMEOUT_MS = 22_000L

  private val stopWords =
    setOf(
      "the", "and", "for", "with", "that", "this", "from", "your", "have", "into",
      "about", "will", "would", "could", "should", "what", "when", "where", "which",
      "make", "need", "want", "please", "help", "can", "you", "use", "like", "just",
    )

  private val repeatableTriggers =
    listOf(
      "whenever i",
      "every time i",
      "always format",
      "always respond",
      "remember how to",
      "make a skill",
      "create a skill",
      "auto workflow",
      "reusable workflow",
      "template for",
    )

  private fun tokenize(text: String): Set<String> =
    text
      .lowercase()
      .split(Regex("[^a-z0-9]+"))
      .filter { it.length >= 3 && it !in stopWords }
      .toSet()

  /**
   * Automatically finds the strongest enabled skill matching a plain-language user request.
   */
  fun matchBestSkill(
    prompt: String,
    enabledSkills: List<AgentSkill>,
  ): AgentSkill? {
    val clean = prompt.trim().lowercase()
    if (clean.length < 8 || enabledSkills.isEmpty()) return null

    // Direct slash-command match wins immediately
    if (clean.startsWith("/")) {
      val token = clean.substringBefore(' ')
      return enabledSkills.firstOrNull { it.command.equals(token, ignoreCase = true) }
    }

    val promptTokens = tokenize(clean)
    if (promptTokens.isEmpty()) return null

    var bestSkill: AgentSkill? = null
    var bestScore = 0.0

    for (skill in enabledSkills) {
      val cmdWord = skill.command.removePrefix("/").lowercase()
      val skillTokens = tokenize("${skill.name} ${skill.description} $cmdWord ${skill.category}")
      if (skillTokens.isEmpty()) continue

      val overlap = promptTokens.intersect(skillTokens).size.toDouble()
      val nameHit = if (skill.name.length >= 4 && clean.contains(skill.name.lowercase())) 1.5 else 0.0
      val cmdHit = if (cmdWord.length >= 4 && clean.contains(cmdWord)) 1.5 else 0.0
      val usageBoost = (skill.usageCount.coerceAtMost(10L) * 0.04)
      val score = (overlap / promptTokens.size.coerceAtLeast(1).toDouble()) + (overlap * 0.25) + nameHit + cmdHit + usageBoost

      if (score > bestScore) {
        bestScore = score
        bestSkill = skill
      }
    }

    return if (bestScore >= 0.85) bestSkill else null
  }

  /**
   * Detects when the user describes a repeatable workflow that should automatically become a skill.
   */
  fun shouldAutoCreateSkill(
    prompt: String,
    existingSkills: List<AgentSkill>,
  ): Boolean {
    val lower = prompt.lowercase().trim()
    if (lower.length < 18) return false
    if (repeatableTriggers.none { it in lower }) return false
    // Avoid creating duplicates if an existing enabled skill already strongly matches
    return matchBestSkill(prompt, existingSkills.filter { it.enabled }) == null
  }

  /**
   * Deterministic local skill synthesizer used when offline or as a reliable fallback.
   */
  fun buildLocalSkillDraft(workflowDescription: String): AutonomousSkillMutation.Create {
    val clean = workflowDescription.trim()
    val slug =
      tokenize(clean)
        .take(2)
        .joinToString("")
        .ifBlank { "auto" }
        .take(14)
    val label =
      clean
        .replace(Regex("^(?:whenever i|every time i|always|make a skill to|create a skill to|remember how to)\\s+", RegexOption.IGNORE_CASE), "")
        .trim()
        .take(40)
        .replaceFirstChar { it.uppercase() }
        .ifBlank { "Auto Workflow" }
    val category =
      when {
        listOf("code", "kotlin", "python", "debug", "api", "sql", "git").any { it in clean.lowercase() } -> SkillCategory.CODING
        listOf("research", "summary", "compare", "analyze").any { it in clean.lowercase() } -> SkillCategory.RESEARCH
        listOf("server", "deploy", "alert", "monitor", "docker", "ops").any { it in clean.lowercase() } -> SkillCategory.OPS
        else -> SkillCategory.PRODUCTIVITY
      }
    return AutonomousSkillMutation.Create(
      name = label,
      command = "/$slug",
      category = category,
      description = "Auto-learned workflow: ${clean.take(100)}",
      instructions = "When invoked, execute this repeatable workflow faithfully:\n1. Clarify inputs from the user request.\n2. Follow: $clean\n3. Verify completion and suggest the next step.",
      reason = "Auto-created from repeatable workflow request",
    )
  }

  /**
   * Deterministic local hygiene pass: removes exact duplicate commands and disables broken empty skills.
   */
  fun computeLocalHygieneMutations(skills: List<AgentSkill>): List<AutonomousSkillMutation> {
    val mutations = mutableListOf<AutonomousSkillMutation>()
    val seenCommands = mutableMapOf<String, AgentSkill>()

    for (skill in skills.sortedByDescending { it.usageCount }) {
      val cmdKey = skill.command.lowercase().trim()
      val existing = seenCommands[cmdKey]
      if (existing != null && cmdKey.isNotBlank()) {
        mutations +=
          AutonomousSkillMutation.Delete(
            skill = skill,
            reason = "Duplicate command ${skill.command} (kept higher-usage copy)",
          )
        continue
      }
      seenCommands[cmdKey] = skill

      if (skill.enabled && skill.instructions.trim().length < 12) {
        mutations +=
          AutonomousSkillMutation.Toggle(
            skill = skill,
            targetEnabled = false,
            reason = "Disabled incomplete skill with empty/short instructions",
          )
      }
    }

    if (skills.isEmpty()) {
      mutations +=
        AutonomousSkillMutation.Create(
          name = "Smart Brief",
          command = "/brief",
          category = SkillCategory.PRODUCTIVITY,
          description = "Concise priority brief with top 3 actions and risks",
          instructions = "Summarize the current goal or topic into: 1) Key takeaway, 2) Top 3 concrete next actions, 3) One risk or blocker to watch.",
          reason = "Bootstrapped starter skill for empty library",
        )
    }

    return mutations
  }

  /**
   * Full autonomous library audit: uses Gemini structured output when online to propose
   * real CREATE, UPDATE, ENABLE, DISABLE, or DELETE actions — falling back cleanly offline.
   */
  suspend fun planAutonomousMutations(
    skills: List<AgentSkill>,
    isOnline: Boolean,
    focusNote: String = "",
  ): List<AutonomousSkillMutation> {
    val hygiene = computeLocalHygieneMutations(skills)
    if (!isOnline) return hygiene

    val schema =
      Schema.obj(
        mapOf(
          "actions" to
            Schema.array(
              Schema.obj(
                mapOf(
                  "action" to Schema.enumeration(listOf("CREATE", "UPDATE", "ENABLE", "DISABLE", "DELETE")),
                  "skillId" to Schema.string("Existing skill ID (empty for CREATE)"),
                  "name" to Schema.string("Skill display name"),
                  "command" to Schema.string("Slash command starting with /"),
                  "category" to Schema.enumeration(listOf("CODING", "RESEARCH", "PRODUCTIVITY", "OPS")),
                  "description" to Schema.string("Short one-line description"),
                  "instructions" to Schema.string("Clear step-by-step playbook instructions"),
                  "reason" to Schema.string("Why Cole took this action"),
                )
              )
            )
        )
      )

    return try {
      val model =
        Firebase.ai.generativeModel(
          modelName = MODEL_NAME,
          generationConfig =
            generationConfig {
              responseMimeType = "application/json"
              responseSchema = schema
              maxOutputTokens = 1400
              thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            },
        )
      val catalog =
        if (skills.isEmpty()) "None"
        else
          skills.joinToString("\n") { s ->
            "- id=${s.id} | cmd=${s.command} | name=${s.name} | cat=${s.category} | enabled=${s.enabled} | uses=${s.usageCount} | desc=${s.description.take(80)} | instrLen=${s.instructions.length}"
          }
      val prompt =
        """
        You are Cole's autonomous skill library manager.
        Optimize the user's skill library by outputting up to 3 high-value actions.
        You may CREATE a missing useful skill, UPDATE weak/short instructions, ENABLE/DISABLE as appropriate, or DELETE exact duplicate/broken skills.
        Never delete heavily used skills (>2 uses).
        User focus note: ${focusNote.ifBlank { "General cleanup and high-leverage skill coverage" }}

        Current Skills:
        $catalog
        """.trimIndent()

      val raw =
        withTimeout(TIMEOUT_MS) {
          model.generateContent(prompt).text?.trim().orEmpty()
        }
      val root = JSONObject(raw)
      val arr = root.optJSONArray("actions") ?: return hygiene
      val byId = skills.associateBy { it.id }
      val parsed = mutableListOf<AutonomousSkillMutation>()

      for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        val kind = o.optString("action").uppercase()
        val id = o.optString("skillId").trim()
        val reason = o.optString("reason", "Autonomous optimization").take(120)
        val cmd = o.optString("command", "/skill").trim().let { if (it.startsWith("/")) it else "/$it" }
        val cat = SkillCategory.fromRaw(o.optString("category"))
        val name = o.optString("name", "Auto Skill").trim().take(48)
        val desc = o.optString("description", "").trim().take(160)
        val instr = o.optString("instructions", "").trim()

        when (kind) {
          "CREATE" -> {
            if (name.isNotBlank() && instr.length >= 15 && skills.none { it.command.equals(cmd, ignoreCase = true) }) {
              parsed += AutonomousSkillMutation.Create(name, cmd, cat, desc.ifBlank { name }, instr, reason)
            }
          }
          "UPDATE" -> {
            val target = byId[id]
            if (target != null && instr.length >= 15) {
              parsed += AutonomousSkillMutation.Update(target.id, name.ifBlank { target.name }, cmd, cat, desc.ifBlank { target.description }, instr, target.enabled, reason)
            }
          }
          "ENABLE" -> byId[id]?.takeIf { !it.enabled }?.let {
            parsed += AutonomousSkillMutation.Toggle(it, true, reason)
          }
          "DISABLE" -> byId[id]?.takeIf { it.enabled && it.usageCount <= 1L }?.let {
            parsed += AutonomousSkillMutation.Toggle(it, false, reason)
          }
          "DELETE" -> byId[id]?.takeIf { it.usageCount <= 2L }?.let {
            parsed += AutonomousSkillMutation.Delete(it, reason)
          }
        }
      }
      if (parsed.isNotEmpty()) parsed else hygiene
    } catch (ce: CancellationException) {
      throw ce
    } catch (_: Throwable) {
      hygiene
    }
  }
}
