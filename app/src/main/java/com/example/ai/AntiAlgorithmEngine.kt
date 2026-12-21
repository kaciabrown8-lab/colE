package com.example.ai

import android.content.Context
import kotlin.random.Random
import org.json.JSONArray
import org.json.JSONObject

private const val PREFS_ANTIALGO = "relay_antialgorithm_prefs"
private const val KEY_MOVE_HISTORY = "recent_creative_moves"
private const val KEY_RECENT_SEEDS = "recent_seed_ids"
private const val MAX_MOVE_HISTORY = 8
private const val MAX_SEED_HISTORY = 6

data class CreativeSeed(
  val id: String,
  val register: String,
  val structure: String,
  val aesthetic: String,
  val constraint: String,
) {
  val shortLabel: String
    get() = "$register • $structure"

  fun toPromptBlock(): String =
    """
    |Rolled Creative Seed ($id):
    |- Register/Voice: $register
    |- Structural Angle: $structure
    |- Aesthetic Anchor: $aesthetic
    |- Creative Constraint: $constraint
    """.trimMargin()
}

data class CreativeMoveEntry(
  val timestampMs: Long,
  val seedId: String,
  val promptSummary: String,
  val moveNote: String,
)

/**
 * Native Kotlin port of the mankidev/antialgorithm seed.py and moves.py mechanics.
 * Rolls varied creative starting points and tracks recent moves so the agent avoids
 * repeating predictable defaults or recycling the same alternative trick.
 */
object AntiAlgorithmEngine {
  private val registers =
    listOf(
      "Field-journal candid",
      "Dry editorial wit",
      "Blueprint precision",
      "Oral storyteller",
      "Archival curator",
      "Tactile workshop",
      "Manifesto punch",
      "Late-night notebook",
    )

  private val structures =
    listOf(
      "Invert the chronology",
      "Lead with the friction",
      "Build from one artifact",
      "Two-column contrast",
      "Constraint-first spiral",
      "Glossary before pitch",
      "Annotated margin notes",
      "Start mid-scene",
    )

  private val aesthetics =
    listOf(
      "Newsprint & vermilion ink",
      "Sun-bleached maritime",
      "Machined brass & slate",
      "Riso two-tone overprint",
      "Botanical specimen card",
      "Transit-map geometry",
      "Brutalist concrete grid",
      "Hand-stamped kraft paper",
    )

  private val constraints =
    listOf(
      "Ban all three top industry buzzwords",
      "Anchor every idea in a physical object",
      "Cut the first instinct completely and use #2 or #3",
      "Make the headline work with zero adjectives",
      "Assume the audience has already seen the cliché version",
      "Keep rhythm asymmetrical — vary short and long beats",
      "Replace abstract nouns with concrete verbs",
      "Optimize for memorability over safe polish",
    )

  fun rollSeed(
    excludeIds: Set<String> = emptySet(),
    random: Random = Random.Default,
  ): CreativeSeed {
    repeat(12) {
      val rIdx = random.nextInt(registers.size)
      val sIdx = random.nextInt(structures.size)
      val aIdx = random.nextInt(aesthetics.size)
      val cIdx = random.nextInt(constraints.size)
      val id = "s$rIdx$sIdx$aIdx$cIdx"
      if (id !in excludeIds) {
        return CreativeSeed(
          id = id,
          register = registers[rIdx],
          structure = structures[sIdx],
          aesthetic = aesthetics[aIdx],
          constraint = constraints[cIdx],
        )
      }
    }
    return CreativeSeed(
      id = "s${random.nextInt(1000, 9999)}",
      register = registers.random(random),
      structure = structures.random(random),
      aesthetic = aesthetics.random(random),
      constraint = constraints.random(random),
    )
  }

  fun rollAndRememberSeed(context: Context): CreativeSeed {
    val prefs = context.getSharedPreferences(PREFS_ANTIALGO, Context.MODE_PRIVATE)
    val recentIds = loadStringList(prefs.getString(KEY_RECENT_SEEDS, null)).toMutableList()
    val seed = rollSeed(excludeIds = recentIds.toSet())
    recentIds.add(0, seed.id)
    val trimmed = recentIds.distinct().take(MAX_SEED_HISTORY)
    prefs.edit().putString(KEY_RECENT_SEEDS, JSONArray(trimmed).toString()).apply()
    return seed
  }

  fun loadMoveHistory(context: Context): List<CreativeMoveEntry> {
    val raw =
      context
        .getSharedPreferences(PREFS_ANTIALGO, Context.MODE_PRIVATE)
        .getString(KEY_MOVE_HISTORY, null)
        ?: return emptyList()
    return try {
      val arr = JSONArray(raw)
      (0 until arr.length()).mapNotNull { idx ->
        val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
        CreativeMoveEntry(
          timestampMs = obj.optLong("ts", 0L),
          seedId = obj.optString("seedId", ""),
          promptSummary = obj.optString("prompt", ""),
          moveNote = obj.optString("move", ""),
        )
      }
    } catch (_: Exception) {
      emptyList()
    }
  }

  fun recordMove(
    context: Context,
    seed: CreativeSeed,
    promptSummary: String,
    moveNote: String,
  ): List<CreativeMoveEntry> {
    val existing = loadMoveHistory(context).toMutableList()
    val cleanPrompt = promptSummary.trim().replace('\n', ' ').take(80)
    val cleanMove = moveNote.trim().replace('\n', ' ').take(140)
    if (cleanMove.isBlank()) return existing

    existing.add(
      0,
      CreativeMoveEntry(
        timestampMs = System.currentTimeMillis(),
        seedId = seed.id,
        promptSummary = cleanPrompt,
        moveNote = cleanMove,
      ),
    )
    val trimmed = existing.take(MAX_MOVE_HISTORY)
    val arr = JSONArray()
    trimmed.forEach { entry ->
      arr.put(
        JSONObject()
          .put("ts", entry.timestampMs)
          .put("seedId", entry.seedId)
          .put("prompt", entry.promptSummary)
          .put("move", entry.moveNote)
      )
    }
    context
      .getSharedPreferences(PREFS_ANTIALGO, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_MOVE_HISTORY, arr.toString())
      .apply()
    return trimmed
  }

  fun clearMoveHistory(context: Context) {
    context
      .getSharedPreferences(PREFS_ANTIALGO, Context.MODE_PRIVATE)
      .edit()
      .remove(KEY_MOVE_HISTORY)
      .remove(KEY_RECENT_SEEDS)
      .apply()
  }

  fun buildAntiAlgorithmBlock(
    seed: CreativeSeed,
    recentMoves: List<CreativeMoveEntry>,
  ): String {
    val movesSection =
      if (recentMoves.isEmpty()) {
        "No prior creative moves logged yet."
      } else {
        recentMoves.take(5).joinToString("\n") { move ->
          "- [${move.seedId}] ${move.moveNote} (from: ${move.promptSummary})"
        }
      }

    return """
      |[ANTIALGORITHM MODE — ACTIVE]
      |Core Rules:
      |1. NAME THE DEFAULT FIRST: Briefly state the single most predictable, cliché, or statistically average answer ("Default here: ...").
      |2. SWERVE WITH INTENT: Deliberately diverge away from that default and anchor your creative choices in the user's real constraints, audience, and active memories.
      |3. UNIQUENESS CHECK: Reject any output that could be swapped onto a generic project unchanged.
      |4. RESPECT DETERMINISTIC TASKS: Do NOT add creative drift to exact CLI commands, bug fixes, or choices the user explicitly locked.
      |
      |${seed.toPromptBlock()}
      |
      |Previously Used Creative Moves (DO NOT repeat these angles):
      |$movesSection
      """.trimMargin()
  }

  fun extractMoveNote(replyText: String, seed: CreativeSeed): String {
    val lines = replyText.lineSequence().map { it.trim() }.filter { it.isNotBlank() }.toList()
    val defaultLine =
      lines.firstOrNull { line ->
        line.contains("default", ignoreCase = true) || line.contains("cliché", ignoreCase = true)
      }
    return defaultLine?.take(120) ?: "${seed.register} / ${seed.structure}"
  }

  private fun loadStringList(raw: String?): List<String> {
    if (raw.isNullOrBlank()) return emptyList()
    return try {
      val arr = JSONArray(raw)
      (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
    } catch (_: Exception) {
      emptyList()
    }
  }
}
