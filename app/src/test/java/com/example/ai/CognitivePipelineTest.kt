package com.example.ai

import android.app.Application
import com.example.data.AgentMemory
import com.example.data.AgentSkill
import com.example.data.MemoryCategory
import com.example.data.SkillCategory
import com.example.swarm.SwarmRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class CognitivePipelineTest {

  @Test
  fun analyzeRunsAllEightStagesAndDetectsMissingBusinessInfo() {
    val memories =
      listOf(
        AgentMemory(
          id = "m1",
          title = "Free Forever Strategy",
          content = "Never add subscription plans to my app",
          category = MemoryCategory.PROJECT.name,
          active = true,
        )
      )
    val trace =
      CognitivePipeline.analyze(
        input = "Help me build a company with no subscription",
        memories = memories,
        config = BrainConfig(intelligenceLevel = IntelligenceLevel.LEVEL_3, memoryDepth = MemoryDepth.FULL_KNOWLEDGE),
      )

    assertEquals(8, trace.stages.size)
    assertEquals(AdaptiveMode.PROFESSIONAL, trace.adaptiveMode)
    assertTrue(trace.missingInfo.isNotEmpty())
    assertTrue(trace.recalledMemoryTitles.any { it.contains("Free Forever") })
    assertTrue(trace.recommendedSpecialists.isNotEmpty())
    assertTrue(trace.toPromptAddendum().contains("Detected Intent"))
  }

  @Test
  fun analyzeRespectsSessionOnlyMemoryAndIntelligenceLevels() {
    val memories =
      listOf(
        AgentMemory(id = "m1", title = "Coffee Preference", content = "Prefers dark roast coffee", category = MemoryCategory.PREFERENCE.name, active = true)
      )
    val skill =
      AgentSkill(
        id = "s1",
        name = "Debug Kotlin",
        command = "/debug",
        category = SkillCategory.CODING.name,
        description = "Diagnose Kotlin errors and stacktraces",
        instructions = "Find root cause and fix cleanly.",
        enabled = true,
      )

    val l1 =
      CognitivePipeline.analyze(
        input = "Debug Kotlin coffee app error",
        memories = memories,
        enabledSkills = listOf(skill),
        config = BrainConfig(intelligenceLevel = IntelligenceLevel.LEVEL_1, memoryDepth = MemoryDepth.SESSION),
      )
    assertTrue(l1.recalledMemoryTitles.isEmpty())
    assertTrue(l1.recommendedSpecialists.isEmpty())
    assertEquals(null, l1.recommendedSkillCommand)

    val l3 =
      CognitivePipeline.analyze(
        input = "Debug Kotlin stacktrace error",
        memories = memories,
        enabledSkills = listOf(skill),
        config = BrainConfig(intelligenceLevel = IntelligenceLevel.LEVEL_3, memoryDepth = MemoryDepth.FULL_KNOWLEDGE),
      )
    assertEquals("/debug", l3.recommendedSkillCommand)
    assertTrue(SwarmRole.TECHNICAL in l3.recommendedSpecialists)
  }

  @Test
  fun personalityWeightsAndMemoryExportWorkCleanly() {
    val defaultWeights = PersonalityWeights()
    val summary = defaultWeights.normalizedSummary()
    assertTrue(summary.contains("Merlin 35%"))
    assertTrue(summary.contains("Technologist 30%"))
    assertTrue(summary.contains("Satella 25%"))
    assertTrue(summary.contains("Wit 10%"))

    val json =
      CognitivePipeline.exportMemoriesJson(
        listOf(AgentMemory(id = "1", title = "Role", content = "Builder", category = MemoryCategory.FACT.name))
      )
    assertTrue(json.contains("\"count\": 1"))
    assertTrue(json.contains("Builder"))
    assertNotNull(json)
  }
}
