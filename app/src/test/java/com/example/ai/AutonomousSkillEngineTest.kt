package com.example.ai

import android.app.Application
import com.example.data.AgentSkill
import com.example.data.SkillCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class AutonomousSkillEngineTest {

  private val sampleSkills =
    listOf(
      AgentSkill(
        id = "s1",
        name = "Debug Kotlin",
        command = "/debug",
        category = SkillCategory.CODING.name,
        description = "Diagnose stacktraces, null safety, and coroutine errors",
        instructions = "Inspect the stacktrace, find root cause, and propose a minimal verified fix.",
        enabled = true,
        usageCount = 5,
      ),
      AgentSkill(
        id = "s2",
        name = "Weekly Brief",
        command = "/brief",
        category = SkillCategory.PRODUCTIVITY.name,
        description = "Summarize priorities, deadlines, and top 3 actions",
        instructions = "List top priorities, blockers, and next 3 concrete moves.",
        enabled = true,
        usageCount = 2,
      ),
    )

  @Test
  fun matchBestSkillAutoSelectsWithoutSlashCommand() {
    val matched = AutonomousSkillEngine.matchBestSkill("Help me debug this Kotlin stacktrace error", sampleSkills)
    assertNotNull(matched)
    assertEquals("/debug", matched!!.command)

    val directSlash = AutonomousSkillEngine.matchBestSkill("/brief my week", sampleSkills)
    assertEquals("/brief", directSlash!!.command)

    val unrelated = AutonomousSkillEngine.matchBestSkill("hi", sampleSkills)
    assertNull(unrelated)
  }

  @Test
  fun shouldAutoCreateDetectsRepeatableWorkflowsAndSkipsDuplicates() {
    assertTrue(
      AutonomousSkillEngine.shouldAutoCreateSkill(
        "Whenever I send meeting notes, format them as decisions and owners",
        sampleSkills,
      )
    )
    assertFalse(
      AutonomousSkillEngine.shouldAutoCreateSkill(
        "What time is it right now?",
        sampleSkills,
      )
    )
    // Already covered by /debug
    assertFalse(
      AutonomousSkillEngine.shouldAutoCreateSkill(
        "Whenever I debug Kotlin stacktrace errors use /debug",
        sampleSkills,
      )
    )
  }

  @Test
  fun localHygieneDeduplicatesAndDisablesBrokenSkillsAndBootstrapsEmptyLibrary() {
    val messy =
      listOf(
        AgentSkill(id = "a", name = "Brief", command = "/brief", instructions = "Full playbook instructions here", enabled = true, usageCount = 4),
        AgentSkill(id = "b", name = "Brief Dup", command = "/brief", instructions = "Duplicate lower usage copy", enabled = true, usageCount = 1),
        AgentSkill(id = "c", name = "Broken", command = "/broken", instructions = "short", enabled = true, usageCount = 0),
      )
    val muts = AutonomousSkillEngine.computeLocalHygieneMutations(messy)
    assertTrue(muts.any { it is AutonomousSkillMutation.Delete && it.skill.id == "b" })
    assertTrue(muts.any { it is AutonomousSkillMutation.Toggle && it.skill.id == "c" && !it.targetEnabled })

    val emptyMuts = AutonomousSkillEngine.computeLocalHygieneMutations(emptyList())
    assertTrue(emptyMuts.any { it is AutonomousSkillMutation.Create })
  }

  @Test
  fun autonomyStorePersistsConfigLogsAndUndoSnapshot() {
    val ctx = RuntimeEnvironment.getApplication()
    SkillAutonomyStore.clearLogs(ctx)
    val cfg = SkillAutonomyConfig(enabled = true, autoSelect = true, autoCreate = false, autoManage = true)
    SkillAutonomyStore.saveConfig(ctx, cfg)
    val loaded = SkillAutonomyStore.load(ctx)
    assertFalse(loaded.autoCreate)

    val undo = SkillUndoSnapshot(sampleSkills.first(), SkillActionKind.DELETED)
    SkillAutonomyStore.recordAction(ctx, SkillActionKind.DELETED, "/debug", "Test removal", undo = undo)
    assertEquals(1, SkillAutonomyStore.logs.value.size)
    assertNotNull(SkillAutonomyStore.undoSnapshot.value)
    SkillAutonomyStore.clearUndo()
    assertNull(SkillAutonomyStore.undoSnapshot.value)
  }
}
