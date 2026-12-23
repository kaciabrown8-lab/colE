package com.example.swarm

import android.app.Application
import com.example.ai.ModelOption
import com.example.data.AgentMemory
import com.example.data.MemoryCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class SwarmOrchestratorTest {

  @Test
  fun semanticMatcherScopesPersonalVsProjectMemories() {
    val memories =
      listOf(
        AgentMemory(
          id = "1",
          title = "Launch Checklist",
          content = "Verify release build and pricing free forever",
          category = MemoryCategory.PROJECT.name,
          active = true,
        ),
        AgentMemory(
          id = "2",
          title = "Personal Launch Note",
          content = "Celebrate launch with coffee",
          category = MemoryCategory.PREFERENCE.name,
          active = true,
        ),
        AgentMemory(
          id = "3",
          title = "Old Launch Draft",
          content = "Launch checklist archived",
          category = MemoryCategory.PROJECT.name,
          active = false,
        ),
      )

    val projectHits = SemanticMemoryMatcher.search("launch", memories, emptyList(), scope = MemoryScope.PROJECT)
    assertTrue(projectHits.any { it.id == "mem_1" })
    assertTrue(projectHits.none { it.id == "mem_2" })
    assertTrue(projectHits.none { it.id == "mem_3" })

    val personalHits = SemanticMemoryMatcher.search("launch", memories, emptyList(), scope = MemoryScope.PERSONAL)
    assertTrue(personalHits.any { it.id == "mem_2" })
    assertTrue(personalHits.none { it.id == "mem_1" })
  }

  @Test
  fun orchestratorSelectsRelevantSpecialistsAndGroundsDocuments() {
    val techSelected =
      SwarmOrchestrator.selectSpecialists(
        task = "Debug Kotlin API security permissions and build a plan",
        topology = SwarmTopology.HYBRID,
        hasDocument = true,
      )
    assertTrue(SwarmRole.REASONING in techSelected)
    assertTrue(SwarmRole.TECHNICAL in techSelected)
    assertTrue(SwarmRole.MEMORY in techSelected)
    assertTrue(SwarmRole.SAFETY in techSelected)

    val manual = setOf(SwarmRole.CREATIVE, SwarmRole.VOICE)
    val pinned =
      SwarmOrchestrator.selectSpecialists(
        task = "Anything",
        topology = SwarmTopology.MESH,
        manualSelection = manual,
      )
    assertEquals(listOf(SwarmRole.CREATIVE, SwarmRole.VOICE), pinned)

    val offline =
      SwarmOrchestrator.buildOfflineSwarm(
        task = "Review architecture and ship release",
        topology = SwarmTopology.HIERARCHICAL,
        consensus = ConsensusStrategy.GOSSIP,
        matched = emptyList(),
        memoryScope = MemoryScope.PROJECT,
        documentName = "arch.md",
        documentContent = "Modular Kotlin orchestrator design with 8 specialist agents.",
      )
    assertEquals("arch.md", offline.documentName)
    assertTrue(offline.synthesis.contains("arch.md"))
    assertTrue(offline.workers.any { it.role == SwarmRole.TECHNICAL })
  }

  @Test
  fun patternStorePersistsReusesAndRebuildsIndex() {
    val ctx = RuntimeEnvironment.getApplication()
    val p =
      SwarmPattern(
        id = "pat_demo",
        title = "Home Morning Brief",
        taskTemplate = "Check calendar and smart home",
        topology = SwarmTopology.HIERARCHICAL,
        consensus = ConsensusStrategy.RAFT,
        summary = "Summarize schedule, weather, and top 3 tasks.",
      )

    SwarmPatternStore.savePatterns(ctx, emptyList())
    SwarmPatternStore.addOrUpdate(ctx, p)
    val loaded = SwarmPatternStore.loadPatterns(ctx)
    assertEquals(1, loaded.size)
    assertEquals(SwarmTopology.HIERARCHICAL, loaded.first().topology)
    assertEquals(ConsensusStrategy.RAFT, loaded.first().consensus)

    val incremented = SwarmPatternStore.incrementReuse(ctx, "pat_demo")
    assertEquals(1, incremented.first().reuseCount)

    val rebuiltAt = SwarmPatternStore.rebuildIndex(ctx)
    assertTrue(rebuiltAt > 0L)

    val afterRemove = SwarmPatternStore.removePattern(ctx, "pat_demo")
    assertTrue(afterRemove.isEmpty())
  }

  @Test
  fun swarmDoctorReportsAllCoreChecks() {
    val ctx = RuntimeEnvironment.getApplication()
    val checks =
      SwarmDoctor.runDiagnostics(
        context = ctx,
        isOnline = false,
        modelOption = ModelOption.OFFLINE_LOCAL,
        voiceCount = 3,
        memoryCount = 4,
        patternCount = 2,
        pendingApprovalCount = 1,
      )
    assertEquals(6, checks.size)
    assertEquals(DoctorStatus.OK, checks.first { it.id == "ai_router" }.status)
    assertEquals(DoctorStatus.OK, checks.first { it.id == "voice_engine" }.status)
    assertEquals(DoctorFixAction.REBUILD_MEMORY_INDEX, checks.first { it.id == "memory_index" }.fixAction)
  }
}
