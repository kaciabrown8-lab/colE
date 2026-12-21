package com.example.data

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

const val LOCAL_USER_ID = "local_device"

class AgentRepository(
  private val db: FirebaseFirestore? = null,
  private val auth: FirebaseAuth = Firebase.auth,
  val localStore: LocalWorkspaceStore? = null,
) {
  constructor(context: Context) : this(
    db = FirebaseFirestore.getInstance(
      context.applicationContext.getString(R.string.firestore_database_id)
    )
  )

  private fun requireDb(): FirebaseFirestore =
    db ?: throw IllegalStateException("Firestore unavailable in local-only mode.")

  private fun requireUserId(): String {
    if (localStore != null) return LOCAL_USER_ID
    return auth.currentUser?.uid
      ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
  }

  private fun <T> Flow<T>.logFirestoreErrors(uid: String, operation: OperationType, path: String): Flow<T> =
    catch { error ->
      val firestoreError =
        generateSequence(error) { it.cause }
          .filterIsInstance<FirebaseFirestoreException>()
          .firstOrNull()
      if (firestoreError == null && error is CancellationException) throw error
      val toLog = firestoreError ?: (error as? Exception)
      if (toLog != null && auth.currentUser?.uid == uid) {
        handleFirestoreError(toLog, operation, path)
      }
      throw error
    }

  suspend fun ensureStarterDataIfNeeded(userId: String): Result<Unit> {
    localStore?.let { store ->
      store.ensureStarterData(userId)
      return Result.success(Unit)
    }
    val agentsPath = "users/$userId/agents"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "Signed-in user mismatch." }

      val userDoc = requireDb().collection("users").document(uid)
      val agentsColl = userDoc.collection("agents")
      val skillsColl = userDoc.collection("skills")
      val memoriesColl = userDoc.collection("memories")

      val needAgents = agentsColl.limit(1).get().await().isEmpty
      val needSkills = skillsColl.limit(1).get().await().isEmpty
      val needMemories = memoriesColl.limit(1).get().await().isEmpty

      if (needAgents || needSkills || needMemories) {
        val batch = requireDb().batch()
        if (needAgents) {
          val starters =
            listOf(
              mapOf(
                "id" to "hermes_core",
                "name" to "Cole",
                "role" to "Personal Voice AI Companion",
                "systemPrompt" to
                  "You are Cole, a warm, proactive personal AI voice companion. Handle natural free-flowing speech, mid-sentence changes of mind, multi-part requests, and follow-ups smoothly.",
                "accent" to AgentAccent.CYAN.name,
                "pinned" to true,
              ),
              mapOf(
                "id" to "systems_architect",
                "name" to "Systems Architect",
                "role" to "Code, CLI & Debugging Specialist",
                "systemPrompt" to
                  "You are a senior systems and software architect. Diagnose errors methodically, explain root causes clearly, provide production-ready code or shell commands, and warn about subtle edge cases.",
                "accent" to AgentAccent.AMBER.name,
                "pinned" to false,
              ),
              mapOf(
                "id" to "research_brief",
                "name" to "Research Brief",
                "role" to "Synthesis, Strategy & Planning",
                "systemPrompt" to
                  "You are a focused research and strategy analyst. Synthesize messy ideas into crisp executive briefs, compare trade-offs objectively, and surface concrete risks and recommendations.",
                "accent" to AgentAccent.VIOLET.name,
                "pinned" to false,
              ),
            )
          starters.forEach { starter ->
            val docRef = agentsColl.document(starter["id"] as String)
            batch.set(
              docRef,
              mapOf(
                "userId" to uid,
                "name" to starter["name"]!!,
                "role" to starter["role"]!!,
                "systemPrompt" to starter["systemPrompt"]!!,
                "accent" to starter["accent"]!!,
                "pinned" to starter["pinned"]!!,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
              ),
            )
          }
        }

        if (needMemories) {
          batch.set(
            memoriesColl.document("starter_workspace"),
            mapOf(
              "userId" to uid,
              "title" to "Response Style",
              "content" to
                "Prefer concise bullet summaries first, followed by concrete commands or next steps.",
              "category" to MemoryCategory.PREFERENCE.name,
              "active" to true,
              "createdAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp(),
            ),
          )
        }

        if (needSkills) {
          val starterSkills =
            listOf(
              mapOf(
                "id" to "skill_brief",
                "name" to "Executive Briefing",
                "command" to "/brief",
                "category" to SkillCategory.PRODUCTIVITY.name,
                "description" to "Synthesize priorities, blockers, and the next 3 concrete actions.",
                "instructions" to
                  "Produce a structured briefing with: 1) Key Situation Summary, 2) Top 3 Priorities ranked by impact, 3) Potential Blockers, and 4) Immediate Next Action to execute right now.",
              ),
              mapOf(
                "id" to "skill_triage",
                "name" to "Root-Cause Triage",
                "command" to "/triage",
                "category" to SkillCategory.CODING.name,
                "description" to "Isolate bugs, rank likely root causes, and list verification checks.",
                "instructions" to
                  "Analyze the problem methodically: 1) Restate observed symptom vs expected behavior, 2) Rank top 3 probable root causes from most to least likely, 3) Provide diagnostic checks/commands, 4) Propose the safest minimal fix.",
              ),
              mapOf(
                "id" to "skill_cmd",
                "name" to "Safe CLI Builder",
                "command" to "/cmd",
                "category" to SkillCategory.OPS.name,
                "description" to "Generate copy-ready shell commands with flag explanations and safety checks.",
                "instructions" to
                  "Provide exact, copy-ready CLI commands in fenced blocks. Explain each critical flag briefly, call out any destructive or irreversible side effects first, and include a dry-run or verification command when applicable.",
              ),
              mapOf(
                "id" to "skill_decide",
                "name" to "Trade-off Matrix",
                "command" to "/decide",
                "category" to SkillCategory.RESEARCH.name,
                "description" to "Compare competing options across effort, risk, speed, and longevity.",
                "instructions" to
                  "Compare the viable options across Engineering Effort, Maintenance Risk, Speed to Ship, and Flexibility. Highlight key assumptions and end with a single decisive recommendation.",
              ),
              mapOf(
                "id" to "skill_plan",
                "name" to "Milestone Decomposer",
                "command" to "/plan",
                "category" to SkillCategory.PRODUCTIVITY.name,
                "description" to "Turn an open goal into ordered phases with verifiable deliverables.",
                "instructions" to
                  "Decompose the objective into sequential milestones. For each step, include a concrete deliverable and how to verify completion.",
              ),
              mapOf(
                "id" to "skill_antialgo",
                "name" to "Anti-Algorithm Divergence",
                "command" to "/antialgo",
                "category" to SkillCategory.RESEARCH.name,
                "description" to "Expose the cliché default first, then swerve into a project-anchored original angle.",
                "instructions" to
                  "1) Explicitly name the single most predictable, average default first ('Default here: ...'). 2) Deliberately diverge away from it using the active creative seed and user constraints. 3) Reject generic outputs that could fit any project. 4) Never inject drift into exact bug fixes, commands, or locked user choices.",
              ),
            )
          starterSkills.forEach { skill ->
            val docRef = skillsColl.document(skill["id"] as String)
            batch.set(
              docRef,
              mapOf(
                "userId" to uid,
                "name" to skill["name"]!!,
                "command" to skill["command"]!!,
                "category" to skill["category"]!!,
                "description" to skill["description"]!!,
                "instructions" to skill["instructions"]!!,
                "enabled" to true,
                "usageCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
              ),
            )
          }
        }

        batch.commit().await()
      }

      if (!needSkills) {
        val antiAlgoDoc = skillsColl.document("skill_antialgo").get().await()
        if (!antiAlgoDoc.exists()) {
          skillsColl.document("skill_antialgo")
            .set(
              mapOf(
                "userId" to uid,
                "name" to "Anti-Algorithm Divergence",
                "command" to "/antialgo",
                "category" to SkillCategory.RESEARCH.name,
                "description" to "Expose the cliché default first, then swerve into a project-anchored original angle.",
                "instructions" to
                  "1) Explicitly name the single most predictable, average default first ('Default here: ...'). 2) Deliberately diverge away from it using the active creative seed and user constraints. 3) Reject generic outputs that could fit any project. 4) Never inject drift into exact bug fixes, commands, or locked user choices.",
                "enabled" to true,
                "usageCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
              )
            )
            .await()
        }
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, agentsPath)
      Result.failure(e)
    }
  }

  fun observeAgents(userId: String): Flow<List<AgentProfile>> =
    localStore?.observeAgents()
      ?: flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/agents"
        emitAll(
          requireDb().collection("users")
            .document(uid)
            .collection("agents")
            .snapshots()
            .map { snapshot ->
              snapshot
                .toObjects(AgentProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedWith(
                  compareByDescending<AgentProfile> { it.pinned }
                    .thenBy { it.createdAt ?: Timestamp(0, 0) }
                )
            }
            .logFirestoreErrors(uid, OperationType.LIST, path)
        )
      }

  fun observeSessions(userId: String): Flow<List<AgentSession>> =
    localStore?.observeSessions()
      ?: flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/sessions"
        emitAll(
          requireDb().collection("users")
            .document(uid)
            .collection("sessions")
            .snapshots()
            .map { snapshot ->
              snapshot
                .toObjects(AgentSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
            }
            .logFirestoreErrors(uid, OperationType.LIST, path)
        )
      }

  fun observeMessages(userId: String, sessionId: String): Flow<List<AgentMessage>> =
    localStore?.observeMessages(sessionId)
      ?: flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        require(sessionId.isNotBlank()) { "Session ID must not be blank." }
        val path = "users/$uid/sessions/$sessionId/messages"
        emitAll(
          requireDb().collection("users")
            .document(uid)
            .collection("sessions")
            .document(sessionId)
            .collection("messages")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .snapshots()
            .map { snapshot ->
              snapshot.toObjects(
                AgentMessage::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
              )
            }
            .logFirestoreErrors(uid, OperationType.LIST, path)
        )
      }

  fun observeMissions(userId: String): Flow<List<AgentMission>> =
    localStore?.observeMissions()
      ?: flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/missions"
        emitAll(
          requireDb().collection("users")
            .document(uid)
            .collection("missions")
            .snapshots()
            .map { snapshot ->
              snapshot
                .toObjects(AgentMission::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedWith(
                  compareBy<AgentMission> { it.done }
                    .thenByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                )
            }
            .logFirestoreErrors(uid, OperationType.LIST, path)
        )
      }

  fun observeMemories(userId: String): Flow<List<AgentMemory>> =
    localStore?.observeMemories()
      ?: flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/memories"
        emitAll(
          requireDb().collection("users")
            .document(uid)
            .collection("memories")
            .snapshots()
            .map { snapshot ->
              snapshot
                .toObjects(AgentMemory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedWith(
                  compareByDescending<AgentMemory> { it.active }
                    .thenByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                )
            }
            .logFirestoreErrors(uid, OperationType.LIST, path)
        )
      }

  fun observeSkills(userId: String): Flow<List<AgentSkill>> =
    localStore?.observeSkills()
      ?: flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/skills"
        emitAll(
          requireDb().collection("users")
            .document(uid)
            .collection("skills")
            .snapshots()
            .map { snapshot ->
              snapshot
                .toObjects(AgentSkill::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedWith(
                  compareByDescending<AgentSkill> { it.enabled }
                    .thenByDescending { it.usageCount }
                    .thenBy { it.name }
                )
            }
            .logFirestoreErrors(uid, OperationType.LIST, path)
        )
      }

  fun observeBriefings(userId: String): Flow<List<ProactiveBriefing>> =
    localStore?.observeBriefings()
      ?: flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/briefings"
        emitAll(
          requireDb().collection("users")
            .document(uid)
            .collection("briefings")
            .snapshots()
            .map { snapshot ->
              snapshot
                .toObjects(
                  ProactiveBriefing::class.java,
                  DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
                .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
            }
            .logFirestoreErrors(uid, OperationType.LIST, path)
        )
      }

  suspend fun createAgent(
    name: String,
    role: String,
    systemPrompt: String,
    accent: AgentAccent,
    pinned: Boolean,
  ): Result<String> {
    localStore?.let { return Result.success(it.createAgent(LOCAL_USER_ID, name, role, systemPrompt, accent, pinned)) }
    var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/agents"
    return try {
      val uid = requireUserId()
      val cleanName = name.trim().take(60)
      val cleanRole = role.trim().take(100)
      val cleanPrompt = systemPrompt.trim().take(2000)
      require(cleanName.isNotEmpty()) { "Agent name cannot be empty." }
      require(cleanRole.isNotEmpty()) { "Agent role cannot be empty." }
      require(cleanPrompt.isNotEmpty()) { "System directive cannot be empty." }

      val docRef = requireDb().collection("users").document(uid).collection("agents").document()
      path = docRef.path
      docRef
        .set(
          mapOf(
            "userId" to uid,
            "name" to cleanName,
            "role" to cleanRole,
            "systemPrompt" to cleanPrompt,
            "accent" to accent.name,
            "pinned" to pinned,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(docRef.id)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun updateAgent(
    agentId: String,
    name: String,
    role: String,
    systemPrompt: String,
    accent: AgentAccent,
    pinned: Boolean,
  ): Result<Unit> {
    localStore?.let { it.updateAgent(agentId, name, role, systemPrompt, accent, pinned); return Result.success(Unit) }
    var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/agents/$agentId"
    return try {
      val uid = requireUserId()
      require(agentId.isNotBlank()) { "Agent ID required." }
      val cleanName = name.trim().take(60)
      val cleanRole = role.trim().take(100)
      val cleanPrompt = systemPrompt.trim().take(2000)
      require(cleanName.isNotEmpty()) { "Agent name cannot be empty." }
      require(cleanRole.isNotEmpty()) { "Agent role cannot be empty." }
      require(cleanPrompt.isNotEmpty()) { "System directive cannot be empty." }

      val docRef = requireDb().collection("users").document(uid).collection("agents").document(agentId)
      path = docRef.path
      docRef
        .update(
          mapOf(
            "name" to cleanName,
            "role" to cleanRole,
            "systemPrompt" to cleanPrompt,
            "accent" to accent.name,
            "pinned" to pinned,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteAgent(agentId: String): Result<Unit> {
    localStore?.let { it.deleteAgent(agentId); return Result.success(Unit) }
    var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/agents/$agentId"
    return try {
      val uid = requireUserId()
      require(agentId.isNotBlank()) { "Agent ID required." }
      val docRef = requireDb().collection("users").document(uid).collection("agents").document(agentId)
      path = docRef.path
      docRef.delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  suspend fun createSession(title: String, agent: AgentProfile): Result<String> {
    localStore?.let { return Result.success(it.createSession(LOCAL_USER_ID, title, agent)) }
    var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/sessions"
    return try {
      val uid = requireUserId()
      val cleanTitle = title.trim().ifEmpty { "New Agent Session" }.take(120)
      val cleanAgentId = agent.id.ifBlank { "hermes_core" }.take(128)
      val cleanAgentName = agent.name.ifBlank { "Cole" }.take(60)
      val docRef = requireDb().collection("users").document(uid).collection("sessions").document()
      path = docRef.path
      docRef
        .set(
          mapOf(
            "userId" to uid,
            "title" to cleanTitle,
            "agentId" to cleanAgentId,
            "agentName" to cleanAgentName,
            "lastPreview" to "Ready for directive",
            "messageCount" to 0L,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(docRef.id)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun updateSessionAgent(sessionId: String, agent: AgentProfile): Result<Unit> {
    localStore?.let { it.updateSessionAgent(sessionId, agent); return Result.success(Unit) }
    var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/sessions/$sessionId"
    return try {
      val uid = requireUserId()
      require(sessionId.isNotBlank()) { "Session ID required." }
      val docRef = requireDb().collection("users").document(uid).collection("sessions").document(sessionId)
      path = docRef.path
      docRef
        .update(
          mapOf(
            "agentId" to agent.id.ifBlank { "hermes_core" }.take(128),
            "agentName" to agent.name.ifBlank { "Cole" }.take(60),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteSession(sessionId: String): Result<Unit> {
    localStore?.let { it.deleteSession(sessionId); return Result.success(Unit) }
    var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/sessions/$sessionId"
    return try {
      val uid = requireUserId()
      require(sessionId.isNotBlank()) { "Session ID required." }
      val sessionRef = requireDb().collection("users").document(uid).collection("sessions").document(sessionId)
      path = sessionRef.path
      val msgs = sessionRef.collection("messages").get().await()
      val batch = requireDb().batch()
      msgs.documents.forEach { batch.delete(it.reference) }
      batch.delete(sessionRef)
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  suspend fun appendMessageAndUpdateSession(
    sessionId: String,
    role: String,
    content: String,
    hasAttachment: Boolean,
    modelUsed: String? = null,
    newSessionTitleIfFirst: String? = null,
  ): Result<Unit> {
    localStore?.let {
      it.appendMessage(LOCAL_USER_ID, sessionId, role, content, hasAttachment, modelUsed, newSessionTitleIfFirst)
      return Result.success(Unit)
    }
    var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/sessions/$sessionId/messages"
    return try {
      val uid = requireUserId()
      require(sessionId.isNotBlank()) { "Session ID required." }
      val cleanContent = content.trim().take(20000)
      require(cleanContent.isNotEmpty()) { "Message content cannot be empty." }
      require(role == "USER" || role == "AGENT") { "Invalid role." }

      val sessionRef = requireDb().collection("users").document(uid).collection("sessions").document(sessionId)
      val msgRef = sessionRef.collection("messages").document()
      path = msgRef.path

      val msgPayload =
        mapOf(
          "userId" to uid,
          "role" to role,
          "content" to cleanContent,
          "hasAttachment" to hasAttachment,
          "modelUsed" to modelUsed?.trim()?.take(64)?.takeIf { it.isNotEmpty() },
          "createdAt" to FieldValue.serverTimestamp(),
        ).filterValues { it != null }

      val sessionUpdates =
        mutableMapOf<String, Any>(
          "lastPreview" to cleanContent.replace('\n', ' ').take(300),
          "messageCount" to FieldValue.increment(1L),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      if (!newSessionTitleIfFirst.isNullOrBlank()) {
        sessionUpdates["title"] = newSessionTitleIfFirst.trim().take(120)
      }

      val batch = requireDb().batch()
      batch.set(msgRef, msgPayload)
      batch.update(sessionRef, sessionUpdates)
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun createMission(
    title: String,
    summary: String,
    priority: MissionPriority,
    steps: List<String>,
  ): Result<String> {
    localStore?.let { return Result.success(it.createMission(LOCAL_USER_ID, title, summary, priority, steps)) }
    var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/missions"
    return try {
      val uid = requireUserId()
      val cleanTitle = title.trim().take(120)
      require(cleanTitle.isNotEmpty()) { "Mission title cannot be empty." }
      val cleanSummary = summary.trim().take(500)
      val cleanSteps = steps.map { it.trim().take(240) }.filter { it.isNotEmpty() }.take(20)

      val docRef = requireDb().collection("users").document(uid).collection("missions").document()
      path = docRef.path
      docRef
        .set(
          mapOf(
            "userId" to uid,
            "title" to cleanTitle,
            "summary" to cleanSummary,
            "priority" to priority.name,
            "done" to false,
            "steps" to cleanSteps,
            "completedStepIndices" to emptyList<Long>(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(docRef.id)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun updateMissionProgress(
    missionId: String,
    completedStepIndices: List<Long>,
    done: Boolean,
  ): Result<Unit> {
    localStore?.let { it.updateMissionProgress(missionId, completedStepIndices, done); return Result.success(Unit) }
    var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/missions/$missionId"
    return try {
      val uid = requireUserId()
      require(missionId.isNotBlank()) { "Mission ID required." }
      val cleanIndices = completedStepIndices.distinct().sorted().take(20)
      val docRef = requireDb().collection("users").document(uid).collection("missions").document(missionId)
      path = docRef.path
      docRef
        .update(
          mapOf(
            "completedStepIndices" to cleanIndices,
            "done" to done,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteMission(missionId: String): Result<Unit> {
    localStore?.let { it.deleteMission(missionId); return Result.success(Unit) }
    var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/missions/$missionId"
    return try {
      val uid = requireUserId()
      require(missionId.isNotBlank()) { "Mission ID required." }
      val docRef = requireDb().collection("users").document(uid).collection("missions").document(missionId)
      path = docRef.path
      docRef.delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  suspend fun createMemory(
    title: String,
    content: String,
    category: MemoryCategory,
    active: Boolean = true,
  ): Result<String> {
    localStore?.let { return Result.success(it.createMemory(LOCAL_USER_ID, title, content, category, active)) }
    var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/memories"
    return try {
      val uid = requireUserId()
      val cleanTitle = title.trim().take(100)
      val cleanContent = content.trim().take(1500)
      require(cleanTitle.isNotEmpty()) { "Memory title cannot be empty." }
      require(cleanContent.isNotEmpty()) { "Memory content cannot be empty." }

      val docRef = requireDb().collection("users").document(uid).collection("memories").document()
      path = docRef.path
      docRef
        .set(
          mapOf(
            "userId" to uid,
            "title" to cleanTitle,
            "content" to cleanContent,
            "category" to category.name,
            "active" to active,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(docRef.id)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun updateMemory(
    memoryId: String,
    title: String,
    content: String,
    category: MemoryCategory,
    active: Boolean,
  ): Result<Unit> {
    localStore?.let { it.updateMemory(memoryId, title, content, category, active); return Result.success(Unit) }
    var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/memories/$memoryId"
    return try {
      val uid = requireUserId()
      require(memoryId.isNotBlank()) { "Memory ID required." }
      val cleanTitle = title.trim().take(100)
      val cleanContent = content.trim().take(1500)
      require(cleanTitle.isNotEmpty()) { "Memory title cannot be empty." }
      require(cleanContent.isNotEmpty()) { "Memory content cannot be empty." }

      val docRef = requireDb().collection("users").document(uid).collection("memories").document(memoryId)
      path = docRef.path
      docRef
        .update(
          mapOf(
            "title" to cleanTitle,
            "content" to cleanContent,
            "category" to category.name,
            "active" to active,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun toggleMemoryActive(memoryId: String, active: Boolean): Result<Unit> {
    localStore?.let { it.toggleMemoryActive(memoryId, active); return Result.success(Unit) }
    var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/memories/$memoryId"
    return try {
      val uid = requireUserId()
      require(memoryId.isNotBlank()) { "Memory ID required." }
      val docRef = requireDb().collection("users").document(uid).collection("memories").document(memoryId)
      path = docRef.path
      docRef
        .update(
          mapOf(
            "active" to active,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteMemory(memoryId: String): Result<Unit> {
    localStore?.let { it.deleteMemory(memoryId); return Result.success(Unit) }
    var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/memories/$memoryId"
    return try {
      val uid = requireUserId()
      require(memoryId.isNotBlank()) { "Memory ID required." }
      val docRef = requireDb().collection("users").document(uid).collection("memories").document(memoryId)
      path = docRef.path
      docRef.delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  private fun normalizeCommand(raw: String): String {
    val body =
      raw.trim()
        .lowercase()
        .removePrefix("/")
        .replace(Regex("[^a-z0-9_\\-]"), "_")
        .trim('_')
        .take(30)
    return "/${body.ifEmpty { "skill" }}"
  }

  suspend fun createSkill(
    name: String,
    command: String,
    category: SkillCategory,
    description: String,
    instructions: String,
    enabled: Boolean = true,
  ): Result<String> {
    localStore?.let { return Result.success(it.createSkill(LOCAL_USER_ID, name, normalizeCommand(command), category, description, instructions, enabled)) }
    var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/skills"
    return try {
      val uid = requireUserId()
      val cleanName = name.trim().take(60)
      val cleanCmd = normalizeCommand(command)
      val cleanDesc = description.trim().take(200)
      val cleanInst = instructions.trim().take(2000)
      require(cleanName.isNotEmpty()) { "Skill name cannot be empty." }
      require(cleanDesc.isNotEmpty()) { "Skill description cannot be empty." }
      require(cleanInst.isNotEmpty()) { "Skill instructions cannot be empty." }

      val docRef = requireDb().collection("users").document(uid).collection("skills").document()
      path = docRef.path
      docRef
        .set(
          mapOf(
            "userId" to uid,
            "name" to cleanName,
            "command" to cleanCmd,
            "category" to category.name,
            "description" to cleanDesc,
            "instructions" to cleanInst,
            "enabled" to enabled,
            "usageCount" to 0L,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(docRef.id)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun updateSkill(
    skillId: String,
    name: String,
    command: String,
    category: SkillCategory,
    description: String,
    instructions: String,
    enabled: Boolean,
  ): Result<Unit> {
    localStore?.let { it.updateSkill(skillId, name, normalizeCommand(command), category, description, instructions, enabled); return Result.success(Unit) }
    var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/skills/$skillId"
    return try {
      val uid = requireUserId()
      require(skillId.isNotBlank()) { "Skill ID required." }
      val cleanName = name.trim().take(60)
      val cleanCmd = normalizeCommand(command)
      val cleanDesc = description.trim().take(200)
      val cleanInst = instructions.trim().take(2000)
      require(cleanName.isNotEmpty()) { "Skill name cannot be empty." }
      require(cleanDesc.isNotEmpty()) { "Skill description cannot be empty." }
      require(cleanInst.isNotEmpty()) { "Skill instructions cannot be empty." }

      val docRef = requireDb().collection("users").document(uid).collection("skills").document(skillId)
      path = docRef.path
      docRef
        .update(
          mapOf(
            "name" to cleanName,
            "command" to cleanCmd,
            "category" to category.name,
            "description" to cleanDesc,
            "instructions" to cleanInst,
            "enabled" to enabled,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun toggleSkillEnabled(skillId: String, enabled: Boolean): Result<Unit> {
    localStore?.let { it.toggleSkillEnabled(skillId, enabled); return Result.success(Unit) }
    var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/skills/$skillId"
    return try {
      val uid = requireUserId()
      require(skillId.isNotBlank()) { "Skill ID required." }
      val docRef = requireDb().collection("users").document(uid).collection("skills").document(skillId)
      path = docRef.path
      docRef
        .update(
          mapOf(
            "enabled" to enabled,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun incrementSkillUsage(skillId: String): Result<Unit> {
    localStore?.let { it.incrementSkillUsage(skillId); return Result.success(Unit) }
    var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/skills/$skillId"
    return try {
      val uid = requireUserId()
      require(skillId.isNotBlank()) { "Skill ID required." }
      val docRef = requireDb().collection("users").document(uid).collection("skills").document(skillId)
      path = docRef.path
      docRef
        .update(
          mapOf(
            "usageCount" to FieldValue.increment(1L),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteSkill(skillId: String): Result<Unit> {
    localStore?.let { it.deleteSkill(skillId); return Result.success(Unit) }
    var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/skills/$skillId"
    return try {
      val uid = requireUserId()
      require(skillId.isNotBlank()) { "Skill ID required." }
      val docRef = requireDb().collection("users").document(uid).collection("skills").document(skillId)
      path = docRef.path
      docRef.delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  suspend fun saveProactiveBriefing(
    headline: String,
    callout: String,
    suggestedPrompt: String,
    urgency: BriefingUrgency,
    sceneDomain: BriefingDomain = BriefingDomain.DAILY,
    confidence: Long = 75L,
  ): Result<String> {
    localStore?.let {
      return Result.success(it.saveBriefing(LOCAL_USER_ID, headline, callout, suggestedPrompt, urgency, sceneDomain, confidence))
    }
    var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/briefings"
    return try {
      val uid = requireUserId()
      val cleanHeadline = headline.trim().take(120)
      val cleanCallout = callout.trim().take(500)
      val cleanPrompt = suggestedPrompt.trim().take(300)
      val clampedConfidence = confidence.coerceIn(0L, 100L)
      require(cleanHeadline.isNotEmpty()) { "Briefing headline cannot be empty." }
      require(cleanCallout.isNotEmpty()) { "Briefing callout cannot be empty." }
      require(cleanPrompt.isNotEmpty()) { "Suggested prompt cannot be empty." }

      val docRef = requireDb().collection("users").document(uid).collection("briefings").document()
      path = docRef.path
      docRef
        .set(
          mapOf(
            "userId" to uid,
            "headline" to cleanHeadline,
            "callout" to cleanCallout,
            "suggestedPrompt" to cleanPrompt,
            "urgency" to urgency.name,
            "sceneDomain" to sceneDomain.name,
            "confidence" to clampedConfidence,
            "feedback" to BriefingFeedback.NONE.name,
            "dismissed" to false,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(docRef.id)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun submitBriefingFeedback(
    briefingId: String,
    feedback: BriefingFeedback,
    dismiss: Boolean,
  ): Result<Unit> {
    localStore?.let { it.updateBriefingFeedback(briefingId, feedback, dismiss); return Result.success(Unit) }
    var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/briefings/$briefingId"
    return try {
      val uid = requireUserId()
      require(briefingId.isNotBlank()) { "Briefing ID required." }
      val docRef = requireDb().collection("users").document(uid).collection("briefings").document(briefingId)
      path = docRef.path
      docRef
        .update(
          mapOf(
            "feedback" to feedback.name,
            "dismissed" to dismiss,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun dismissBriefing(briefingId: String): Result<Unit> {
    localStore?.let { it.dismissBriefing(briefingId); return Result.success(Unit) }
    var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/briefings/$briefingId"
    return try {
      val uid = requireUserId()
      require(briefingId.isNotBlank()) { "Briefing ID required." }
      val docRef = requireDb().collection("users").document(uid).collection("briefings").document(briefingId)
      path = docRef.path
      docRef
        .update(
          mapOf(
            "dismissed" to true,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }
}
