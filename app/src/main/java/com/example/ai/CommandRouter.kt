package com.example.ai

/**
 * Parsed built-in Console command for persistent Goals (/goal) and learned Skills (/learn).
 */
sealed interface ConsoleCommand {
  data class SetGoal(val objective: String) : ConsoleCommand

  data class LearnSkill(val specification: String) : ConsoleCommand

  data class MissingArgument(val command: String, val usageHint: String) : ConsoleCommand

  data object RegularPrompt : ConsoleCommand
}

object CommandRouter {
  fun parse(rawInput: String): ConsoleCommand {
    val trimmed = rawInput.trim()
    if (!trimmed.startsWith("/")) return ConsoleCommand.RegularPrompt

    val lower = trimmed.lowercase()
    return when {
      lower == "/goal" ->
        ConsoleCommand.MissingArgument("/goal", "Usage: /goal <persistent objective>")
      lower.startsWith("/goal ") -> {
        val objective = trimmed.substring(5).trim()
        if (objective.isEmpty()) {
          ConsoleCommand.MissingArgument("/goal", "Usage: /goal <persistent objective>")
        } else {
          ConsoleCommand.SetGoal(objective)
        }
      }
      lower == "/learn" ->
        ConsoleCommand.MissingArgument("/learn", "Usage: /learn <capability or reusable workflow>")
      lower.startsWith("/learn ") -> {
        val spec = trimmed.substring(6).trim()
        if (spec.isEmpty()) {
          ConsoleCommand.MissingArgument("/learn", "Usage: /learn <capability or reusable workflow>")
        } else {
          ConsoleCommand.LearnSkill(spec)
        }
      }
      else -> ConsoleCommand.RegularPrompt
    }
  }

  /**
   * Formats a focused autonomous multi-turn execution prompt for a single goal step.
   */
  fun buildGoalStepPrompt(
    goalTitle: String,
    goalSummary: String,
    stepIndex: Int,
    allSteps: List<String>,
    completedIndices: Set<Long>,
  ): String {
    val total = allSteps.size
    val currentStep = allSteps.getOrElse(stepIndex) { goalTitle }
    val checklist =
      allSteps.mapIndexed { idx, step ->
        val marker =
          when {
            idx == stepIndex -> "[CURRENT]"
            completedIndices.contains(idx.toLong()) -> "[DONE]"
            else -> "[PENDING]"
          }
        "${idx + 1}. $marker $step"
      }.joinToString("\n")

    return """
      |[AUTONOMOUS GOAL EXECUTION — STEP ${stepIndex + 1} OF $total]
      |Persistent Goal: $goalTitle
      |${if (goalSummary.isNotBlank()) "Objective Summary: $goalSummary\n" else ""}Progress Checklist:
      |$checklist
      |
      |Execute ONLY Step ${stepIndex + 1}: "$currentStep".
      |Provide the concrete deliverable, decisions, or commands for this step, note how to verify completion, and keep it crisp so the next autonomous turn can build directly on it.
      """.trimMargin()
  }
}
