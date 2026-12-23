package com.example.swarm

import android.content.Context
import com.example.data.AgentMemory
import com.example.data.MemoryCategory
import kotlin.math.sqrt
import org.json.JSONArray
import org.json.JSONObject

/**
 * Multi-agent coordination topologies modeled after Ruflo + unified Orchestrator architecture.
 */
enum class SwarmTopology(
  val label: String,
  val subtitle: String,
) {
  HIERARCHICAL(
    label = "Hierarchical",
    subtitle = "Central orchestrator delegates to specialists in stages",
  ),
  MESH(
    label = "Mesh",
    subtitle = "Specialist agents run in parallel and cross-check",
  ),
  HYBRID(
    label = "Hybrid",
    subtitle = "Orchestrator frames guardrails for parallel specialists",
  ),
}

/**
 * Consensus strategy used to reconcile outputs from specialist agents into one consistent voice.
 */
enum class ConsensusStrategy(
  val label: String,
  val subtitle: String,
) {
  QUORUM(
    label = "Quorum",
    subtitle = "Majority-aligned conclusions win",
  ),
  RAFT(
    label = "Raft",
    subtitle = "Orchestrator leads and aligns all specialists",
  ),
  CRDT(
    label = "CRDT",
    subtitle = "Conflict-free merge keeping every valid point",
  ),
  GOSSIP(
    label = "Gossip",
    subtitle = "Iterative critique refines the unified plan",
  ),
}

/**
 * Separates personal context vs. project knowledge for grounded semantic recall.
 */
enum class MemoryScope(val label: String) {
  ALL("All Memory"),
  PERSONAL("Personal"),
  PROJECT("Project"),
}

/**
 * The 8 dedicated specialist agents coordinated by the central Orchestrator.
 * They collaborate behind the scenes and synthesize into one consistent Cole response.
 */
enum class SwarmRole(
  val title: String,
  val shortTag: String,
  val focus: String,
) {
  REASONING("Reasoning Agent", "Logic", "Analysis and problem-solving"),
  RESEARCH("Research Agent", "Info", "Knowledge and key facts"),
  MEMORY("Memory Agent", "Recall", "Personal and project context"),
  CREATIVE("Creative Agent", "Ideas", "Ideas and content creation"),
  TECHNICAL("Technical Agent", "Code", "Programming and engineering"),
  VOICE("Voice Agent", "Speech", "Natural speech & clarity"),
  PLANNING("Planning Agent", "Plan", "Goals and task management"),
  SAFETY("Safety Agent", "Guard", "Permissions and safeguards"),
}

data class SwarmWorkerResult(
  val role: SwarmRole,
  val output: String,
  val latencyMs: Long,
  val usedOnlineModel: Boolean,
)

data class SemanticMatch(
  val id: String,
  val title: String,
  val snippet: String,
  val source: String,
  val score: Double,
)

data class SwarmRun(
  val id: String,
  val task: String,
  val topology: SwarmTopology,
  val consensus: ConsensusStrategy,
  val memoryScope: MemoryScope,
  val documentName: String?,
  val workers: List<SwarmWorkerResult>,
  val synthesis: String,
  val matchedMemories: List<SemanticMatch>,
  val usedOnlineModel: Boolean,
  val modelLabel: String,
  val totalLatencyMs: Long,
  val timestampMs: Long = System.currentTimeMillis(),
)

data class SwarmPattern(
  val id: String,
  val title: String,
  val taskTemplate: String,
  val topology: SwarmTopology,
  val consensus: ConsensusStrategy,
  val summary: String,
  val savedAtMs: Long = System.currentTimeMillis(),
  val reuseCount: Int = 0,
)

enum class DoctorStatus {
  OK,
  WARN,
  FIX_NEEDED,
}

enum class DoctorFixAction {
  NONE,
  OPEN_APP_SETTINGS,
  OPEN_OVERLAY_SETTINGS,
  REBUILD_MEMORY_INDEX,
  WARM_UP_VOICES,
}

data class DoctorCheckItem(
  val id: String,
  val title: String,
  val detail: String,
  val status: DoctorStatus,
  val fixLabel: String? = null,
  val fixAction: DoctorFixAction = DoctorFixAction.NONE,
)

/**
 * Lightweight on-device semantic similarity matcher using normalized token cosine overlap.
 * Supports Personal vs. Project memory scoping and works fully offline.
 */
object SemanticMemoryMatcher {
  private val stopWords =
    setOf(
      "the", "and", "for", "with", "that", "this", "from", "your", "have", "into",
      "about", "will", "would", "could", "should", "what", "when", "where", "which",
      "their", "there", "then", "than", "just", "like", "make", "need", "want",
      "are", "was", "were", "been", "being", "can", "may", "not", "but", "you",
    )

  fun tokenize(text: String): List<String> =
    text
      .lowercase()
      .split(Regex("[^a-z0-9]+"))
      .filter { it.length >= 3 && it !in stopWords }

  fun cosineScore(queryTokens: List<String>, docTokens: List<String>): Double {
    if (queryTokens.isEmpty() || docTokens.isEmpty()) return 0.0
    val qCounts = queryTokens.groupingBy { it }.eachCount()
    val dCounts = docTokens.groupingBy { it }.eachCount()
    var dot = 0.0
    for ((term, qFreq) in qCounts) {
      val dFreq = dCounts[term] ?: continue
      dot += qFreq * dFreq
    }
    if (dot == 0.0) return 0.0
    val qMag = sqrt(qCounts.values.sumOf { (it * it).toDouble() })
    val dMag = sqrt(dCounts.values.sumOf { (it * it).toDouble() })
    return (dot / (qMag * dMag)).coerceIn(0.0, 1.0)
  }

  fun filterByScope(memories: List<AgentMemory>, scope: MemoryScope): List<AgentMemory> =
    when (scope) {
      MemoryScope.ALL -> memories
      MemoryScope.PERSONAL ->
        memories.filter {
          it.category == MemoryCategory.PREFERENCE.name || it.category == MemoryCategory.FACT.name
        }
      MemoryScope.PROJECT ->
        memories.filter {
          it.category == MemoryCategory.PROJECT.name || it.category == MemoryCategory.WORKFLOW.name
        }
    }

  fun search(
    query: String,
    memories: List<AgentMemory>,
    patterns: List<SwarmPattern>,
    scope: MemoryScope = MemoryScope.ALL,
    limit: Int = 5,
  ): List<SemanticMatch> {
    val qTokens = tokenize(query)
    if (qTokens.isEmpty()) return emptyList()

    val scopedMemories = filterByScope(memories.filter { it.active }, scope)

    val memMatches =
      scopedMemories.mapNotNull { mem ->
        val docTokens = tokenize("${mem.title} ${mem.content} ${mem.category}")
        val score = cosineScore(qTokens, docTokens)
        if (score > 0.05) {
          val bucket =
            if (mem.category == MemoryCategory.PROJECT.name || mem.category == MemoryCategory.WORKFLOW.name) "Project"
            else "Personal"
          SemanticMatch(
            id = "mem_${mem.id}",
            title = mem.title.ifBlank { "Memory" },
            snippet = mem.content.take(140),
            source = bucket,
            score = score,
          )
        } else {
          null
        }
      }

    val patternMatches =
      patterns.mapNotNull { pattern ->
        val docTokens = tokenize("${pattern.title} ${pattern.taskTemplate} ${pattern.summary}")
        val score = cosineScore(qTokens, docTokens)
        if (score > 0.05) {
          SemanticMatch(
            id = "pat_${pattern.id}",
            title = pattern.title,
            snippet = pattern.summary.take(140),
            source = "Pattern",
            score = score,
          )
        } else {
          null
        }
      }

    return (memMatches + patternMatches)
      .sortedByDescending { it.score }
      .take(limit)
  }
}

/**
 * Local persistent store for self-learned swarm trajectories (pattern cache).
 */
object SwarmPatternStore {
  private const val PREFS_NAME = "cole_swarm_store"
  private const val KEY_PATTERNS = "learned_patterns_json"
  private const val KEY_LAST_REBUILT = "last_index_rebuild_ms"
  private const val MAX_PATTERNS = 40

  fun loadPatterns(context: Context): List<SwarmPattern> {
    val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_PATTERNS, null)
    return parseJson(raw)
  }

  fun savePatterns(context: Context, patterns: List<SwarmPattern>) {
    val trimmed = patterns.take(MAX_PATTERNS)
    val json = serializeJson(trimmed)
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_PATTERNS, json)
      .apply()
  }

  fun addOrUpdate(context: Context, pattern: SwarmPattern): List<SwarmPattern> {
    val existing = loadPatterns(context)
    val next = listOf(pattern) + existing.filterNot { it.id == pattern.id }
    savePatterns(context, next)
    return next.take(MAX_PATTERNS)
  }

  fun removePattern(context: Context, patternId: String): List<SwarmPattern> {
    val next = loadPatterns(context).filterNot { it.id == patternId }
    savePatterns(context, next)
    return next
  }

  fun incrementReuse(context: Context, patternId: String): List<SwarmPattern> {
    val next =
      loadPatterns(context).map { item ->
        if (item.id == patternId) item.copy(reuseCount = item.reuseCount + 1) else item
      }
    savePatterns(context, next)
    return next
  }

  fun rebuildIndex(context: Context): Long {
    val cleaned =
      loadPatterns(context)
        .filter { it.title.isNotBlank() && it.summary.isNotBlank() }
        .distinctBy { it.id }
    savePatterns(context, cleaned)
    val now = System.currentTimeMillis()
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putLong(KEY_LAST_REBUILT, now)
      .apply()
    return now
  }

  fun serializeJson(patterns: List<SwarmPattern>): String {
    val array = JSONArray()
    patterns.forEach { p ->
      val obj =
        JSONObject()
          .put("id", p.id)
          .put("title", p.title)
          .put("taskTemplate", p.taskTemplate)
          .put("topology", p.topology.name)
          .put("consensus", p.consensus.name)
          .put("summary", p.summary)
          .put("savedAtMs", p.savedAtMs)
          .put("reuseCount", p.reuseCount)
      array.put(obj)
    }
    return array.toString()
  }

  fun parseJson(raw: String?): List<SwarmPattern> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
      val array = JSONArray(raw)
      buildList {
        for (i in 0 until array.length()) {
          val obj = array.optJSONObject(i) ?: continue
          val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
          val topology =
            SwarmTopology.entries.firstOrNull { it.name == obj.optString("topology") }
              ?: SwarmTopology.HIERARCHICAL
          val consensus =
            ConsensusStrategy.entries.firstOrNull { it.name == obj.optString("consensus") }
              ?: ConsensusStrategy.QUORUM
          add(
            SwarmPattern(
              id = id,
              title = obj.optString("title", "Saved Pattern"),
              taskTemplate = obj.optString("taskTemplate", ""),
              topology = topology,
              consensus = consensus,
              summary = obj.optString("summary", ""),
              savedAtMs = obj.optLong("savedAtMs", 0L),
              reuseCount = obj.optInt("reuseCount", 0),
            )
          )
        }
      }
    }.getOrDefault(emptyList())
  }
}
