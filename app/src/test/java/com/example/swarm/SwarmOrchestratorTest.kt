package com.example.swarm

import android.app.Application
import com.example.ai.ModelOption
import com.example.data.AgentMemory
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
  fun semanticMatcherRanksRelevantMemoriesAndIgnoresInactiveOnes() {
    val memories =
      listOf(
        AgentMemory(id = "1", title = "Launch Checklist", content = "Verify marketing page, pricing free forever, release build", active = true),
        AgentMemory(id = "2", title = "Grocery Run", content = "Buy apples, oats, and coffee beans", active = true),
        AgentMemory(id = "3", title = "Old Launch Draft", content = "Launch checklist archived", active = false),
      )
    val patterns =
      listOf(
        SwarmPattern(
          id = "p1",
          title = "Weekend Release Swarm",
          taskTemplate = "Plan release checklist",
          topology = SwarmTopology.HYBRID,
          consensus = ConsensusStrategy.GOSSIP,
          summary = "Audit release checklist, test offline mode, and ship build.",
        )
      )

    val hits = SemanticMemoryMatcher.search("release launch checklist", memories, patterns)
    assertTrue(hits.isNotEmpty())
    assertTrue(hits.none { it.id == "mem_3" })
    assertTrue(hits.any { it.id == "mem_1" })
    assertTrue(hits.any { it.id == "pat_p1" })
    assertTrue(hits.first().score >= hits.last().score)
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
  fun offlineSwarmGeneratesRolesAndConsensusForAllTopologies() {
    val match =
      SemanticMatch(
        id = "mem_1",
        title = "Backup Strategy",
        snippet = "Export local notes before updates",
        source = "Memory",
        score = 0.72,
      )

    val hierarchical =
      SwarmOrchestrator.buildOfflineSwarm(
        task = "Audit backups and update schedule",
        topology = SwarmTopology.HIERARCHICAL,
        consensus = ConsensusStrategy.QUORUM,
        matched = listOf(match),
      )
    assertEquals(4, hierarchical.workers.size)
    assertEquals(SwarmRole.COORDINATOR, hierarchical.workers.first().role)
    assertTrue(hierarchical.synthesis.contains("Quorum"))
    assertTrue(hierarchical.synthesis.contains("Backup Strategy"))

    val mesh =
      SwarmOrchestrator.buildOfflineSwarm(
        task = "Research options and compare plans",
        topology = SwarmTopology.MESH,
        consensus = ConsensusStrategy.CRDT,
        matched = emptyList(),
      )
    assertTrue(mesh.workers.any { it.role == SwarmRole.RESEARCHER })
    assertTrue(mesh.synthesis.contains("CRDT"))

    val hybrid =
      SwarmOrchestrator.buildOfflineSwarm(
        task = "Prepare pitch deck, test voice, and verify offline",
        topology = SwarmTopology.HYBRID,
        consensus = ConsensusStrategy.GOSSIP,
        matched = emptyList(),
      )
    assertEquals(5, hybrid.workers.size)
    assertTrue(hybrid.synthesis.contains("Gossip"))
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
