package com.example.data

import android.content.Context
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private const val LOCAL_PREFS = "relay_local_workspace_v1"
private const val KEY_AGENTS = "agents"
private const val KEY_SESSIONS = "sessions"
private const val KEY_MESSAGES = "messages"
private const val KEY_MISSIONS = "missions"
private const val KEY_MEMORIES = "memories"
private const val KEY_SKILLS = "skills"
private const val KEY_BRIEFINGS = "briefings"
private const val KEY_NOTES = "notes"
private const val KEY_LISTS = "lists"

@Keep
data class UserNote(
  val id: String = UUID.randomUUID().toString(),
  val title: String = "",
  val body: String = "",
  val updatedAtMs: Long = System.currentTimeMillis(),
)

@Keep
data class UserListItem(
  val id: String = UUID.randomUUID().toString(),
  val text: String = "",
  val checked: Boolean = false,
)

@Keep
data class UserList(
  val id: String = UUID.randomUUID().toString(),
  val name: String = "",
  val items: List<UserListItem> = emptyList(),
  val updatedAtMs: Long = System.currentTimeMillis(),
)

/**
 * Persistent on-device workspace so Relay Agent works immediately with zero sign-up.
 * Users can optionally sign in with Google later to sync via Firestore.
 */
class LocalWorkspaceStore(private val context: Context) {
  private val prefs by lazy {
    context.applicationContext.getSharedPreferences(LOCAL_PREFS, Context.MODE_PRIVATE)
  }

  private val _agents = MutableStateFlow<List<AgentProfile>>(emptyList())
  private val _sessions = MutableStateFlow<List<AgentSession>>(emptyList())
  private val _messagesBySession = MutableStateFlow<Map<String, List<AgentMessage>>>(emptyMap())
  private val _missions = MutableStateFlow<List<AgentMission>>(emptyList())
  private val _memories = MutableStateFlow<List<AgentMemory>>(emptyList())
  private val _skills = MutableStateFlow<List<AgentSkill>>(emptyList())
  private val _briefings = MutableStateFlow<List<ProactiveBriefing>>(emptyList())
  private val _notes = MutableStateFlow<List<UserNote>>(emptyList())
  private val _lists = MutableStateFlow<List<UserList>>(emptyList())

  val notesFlow: Flow<List<UserNote>> = _notes.asStateFlow()
  val listsFlow: Flow<List<UserList>> = _lists.asStateFlow()

  init {
    loadAll()
  }

  private fun nowTs() = Timestamp.now()

  private fun loadAll() {
    _agents.value =
      readAgents().map { agent ->
        if (agent.id == "hermes_core" && (agent.name == "Relay" || agent.name == "Hermes Core")) {
          agent.copy(
            name = "Cole",
            systemPrompt =
              "You are Cole, a warm, natural, proactive personal AI helper. Speak like a helpful friend—handle casual free-flowing speech, mid-sentence changes of mind, multi-part requests, and follow-ups without asking users to repeat context.",
          )
        } else agent
      }
    if (_agents.value.isNotEmpty()) {
      saveAgents(_agents.value)
    }
    _sessions.value = readSessions()
    _messagesBySession.value = readMessagesMap()
    _missions.value = readMissions()
    _memories.value = readMemories()
    _skills.value = readSkills()
    _briefings.value = readBriefings()
    _notes.value = readNotes()
    _lists.value = readLists()
  }

  fun ensureStarterData(userId: String) {
    if (_agents.value.isEmpty()) {
      val starters =
        listOf(
          AgentProfile(
            id = "hermes_core",
            userId = userId,
            name = "Cole",
            role = "Personal Proactive Companion",
            systemPrompt =
              "You are Cole, a warm, natural, proactive personal AI helper. Speak like a helpful friend—handle casual free-flowing speech, mid-sentence changes of mind, multi-part requests, and follow-ups without asking users to repeat context.",
            accent = AgentAccent.CYAN.name,
            pinned = true,
            createdAt = nowTs(),
            updatedAt = nowTs(),
          ),
          AgentProfile(
            id = "systems_architect",
            userId = userId,
            name = "Architect",
            role = "Code, CLI & Debugging Specialist",
            systemPrompt =
              "You are a senior systems and software architect. Diagnose errors methodically, explain root causes clearly, provide production-ready code or shell commands, and call out edge cases.",
            accent = AgentAccent.AMBER.name,
            pinned = false,
            createdAt = nowTs(),
            updatedAt = nowTs(),
          ),
          AgentProfile(
            id = "research_brief",
            userId = userId,
            name = "Researcher",
            role = "Synthesis, Strategy & Learning",
            systemPrompt =
              "You are a focused research and learning coach. Break down complex topics naturally, compare trade-offs objectively, and guide step-by-step understanding.",
            accent = AgentAccent.VIOLET.name,
            pinned = false,
            createdAt = nowTs(),
            updatedAt = nowTs(),
          ),
        )
      _agents.value = starters
      saveAgents(starters)
    }

    if (_memories.value.isEmpty()) {
      val mems =
        listOf(
          AgentMemory(
            id = "starter_style",
            userId = userId,
            title = "Conversational Style",
            content = "Keep responses natural, warm, concise, and easy to listen to aloud.",
            category = MemoryCategory.PREFERENCE.name,
            active = true,
            createdAt = nowTs(),
            updatedAt = nowTs(),
          )
        )
      _memories.value = mems
      saveMemories(mems)
    }

    if (_skills.value.isEmpty()) {
      val starterSkills =
        listOf(
          AgentSkill(
            id = "skill_brief",
            userId = userId,
            name = "Morning Brief",
            command = "/brief",
            category = SkillCategory.PRODUCTIVITY.name,
            description = "Morning overview of priorities, open goals, lists, and next actions.",
            instructions = "Give a friendly morning brief covering top 3 priorities, open goals, list items, and one effortless quick win.",
            enabled = true,
          ),
          AgentSkill(
            id = "skill_triage",
            userId = userId,
            name = "Root-Cause Triage",
            command = "/triage",
            category = SkillCategory.CODING.name,
            description = "Isolate bugs, rank likely root causes, and list verification checks.",
            instructions = "Restate symptom vs expected behavior, rank top 3 causes, suggest checks, and propose the safest fix.",
            enabled = true,
          ),
          AgentSkill(
            id = "skill_plan",
            userId = userId,
            name = "Milestone Decomposer",
            command = "/plan",
            category = SkillCategory.PRODUCTIVITY.name,
            description = "Turn an open goal into ordered phases with verifiable deliverables.",
            instructions = "Decompose the objective into sequential milestones with clear deliverables and verification steps.",
            enabled = true,
          ),
          AgentSkill(
            id = "skill_antialgo",
            userId = userId,
            name = "Anti-Algorithm Divergence",
            command = "/antialgo",
            category = SkillCategory.RESEARCH.name,
            description = "Expose the cliché default first, then swerve into a fresh original angle.",
            instructions = "1) Name the predictable default first ('Default here: ...'). 2) Deliberately diverge using the active creative seed and constraints.",
            enabled = true,
          ),
        )
      _skills.value = starterSkills
      saveSkills(starterSkills)
    }
  }

  // --- Reactive Observers ---
  fun observeAgents(): Flow<List<AgentProfile>> = _agents.asStateFlow()
  fun observeSessions(): Flow<List<AgentSession>> = _sessions.asStateFlow()
  fun observeMessages(sessionId: String): Flow<List<AgentMessage>> =
    _messagesBySession.map { it[sessionId].orEmpty() }
  fun observeMissions(): Flow<List<AgentMission>> = _missions.asStateFlow()
  fun observeMemories(): Flow<List<AgentMemory>> = _memories.asStateFlow()
  fun observeSkills(): Flow<List<AgentSkill>> = _skills.asStateFlow()
  fun observeBriefings(): Flow<List<ProactiveBriefing>> = _briefings.asStateFlow()

  // --- Agents ---
  fun createAgent(userId: String, name: String, role: String, systemPrompt: String, accent: AgentAccent, pinned: Boolean): String {
    val id = "agent_${UUID.randomUUID().toString().take(8)}"
    val next =
      _agents.value +
        AgentProfile(id, userId, name.trim(), role.trim(), systemPrompt.trim(), accent.name, pinned, nowTs(), nowTs())
    _agents.value = next.sortedByDescending { it.pinned }
    saveAgents(_agents.value)
    return id
  }

  fun updateAgent(id: String, name: String, role: String, systemPrompt: String, accent: AgentAccent, pinned: Boolean) {
    val next =
      _agents.value.map {
        if (it.id == id) it.copy(name = name.trim(), role = role.trim(), systemPrompt = systemPrompt.trim(), accent = accent.name, pinned = pinned, updatedAt = nowTs())
        else it
      }.sortedByDescending { it.pinned }
    _agents.value = next
    saveAgents(next)
  }

  fun deleteAgent(id: String) {
    val next = _agents.value.filterNot { it.id == id }
    _agents.value = next
    saveAgents(next)
  }

  // --- Sessions & Messages ---
  fun createSession(userId: String, title: String, agent: AgentProfile): String {
    val id = "sess_${UUID.randomUUID().toString().take(10)}"
    val sess =
      AgentSession(
        id = id,
        userId = userId,
        title = title.trim().ifEmpty { "Chat with ${agent.name}" }.take(120),
        agentId = agent.id,
        agentName = agent.name,
        lastPreview = "Ready to chat",
        messageCount = 0L,
        createdAt = nowTs(),
        updatedAt = nowTs(),
      )
    val next = listOf(sess) + _sessions.value
    _sessions.value = next
    saveSessions(next)
    return id
  }

  fun updateSessionAgent(sessionId: String, agent: AgentProfile) {
    val next =
      _sessions.value.map {
        if (it.id == sessionId) it.copy(agentId = agent.id, agentName = agent.name, updatedAt = nowTs())
        else it
      }
    _sessions.value = next
    saveSessions(next)
  }

  fun deleteSession(sessionId: String) {
    val nextSessions = _sessions.value.filterNot { it.id == sessionId }
    _sessions.value = nextSessions
    saveSessions(nextSessions)
    val nextMap = _messagesBySession.value - sessionId
    _messagesBySession.value = nextMap
    saveMessagesMap(nextMap)
  }

  fun appendMessage(
    userId: String,
    sessionId: String,
    role: String,
    content: String,
    hasAttachment: Boolean,
    modelUsed: String?,
    newTitleIfFirst: String?,
  ) {
    val msg =
      AgentMessage(
        id = "msg_${UUID.randomUUID().toString().take(10)}",
        userId = userId,
        role = role,
        content = content.trim().take(20000),
        hasAttachment = hasAttachment,
        modelUsed = modelUsed,
        createdAt = nowTs(),
      )
    val currentList = _messagesBySession.value[sessionId].orEmpty()
    val updatedMap = _messagesBySession.value.toMutableMap()
    updatedMap[sessionId] = currentList + msg
    _messagesBySession.value = updatedMap
    saveMessagesMap(updatedMap)

    val nextSessions =
      _sessions.value.map { sess ->
        if (sess.id == sessionId) {
          sess.copy(
            title = if (!newTitleIfFirst.isNullOrBlank()) newTitleIfFirst.trim().take(120) else sess.title,
            lastPreview = content.replace('\n', ' ').take(300),
            messageCount = sess.messageCount + 1L,
            updatedAt = nowTs(),
          )
        } else {
          sess
        }
      }.sortedByDescending { it.updatedAt?.seconds ?: 0L }
    _sessions.value = nextSessions
    saveSessions(nextSessions)
  }

  // --- Missions / Goals ---
  fun createMission(userId: String, title: String, summary: String, priority: MissionPriority, steps: List<String>): String {
    val id = "goal_${UUID.randomUUID().toString().take(8)}"
    val mission =
      AgentMission(
        id = id,
        userId = userId,
        title = title.trim().take(120),
        summary = summary.trim().take(500),
        priority = priority.name,
        done = false,
        steps = steps.map { it.trim().take(240) }.filter { it.isNotEmpty() }.take(20),
        completedStepIndices = emptyList(),
        createdAt = nowTs(),
        updatedAt = nowTs(),
      )
    val next = listOf(mission) + _missions.value
    _missions.value = next.sortedBy { it.done }
    saveMissions(_missions.value)
    return id
  }

  fun updateMissionProgress(missionId: String, completedStepIndices: List<Long>, done: Boolean) {
    val next =
      _missions.value.map {
        if (it.id == missionId) it.copy(completedStepIndices = completedStepIndices.distinct().sorted(), done = done, updatedAt = nowTs())
        else it
      }.sortedBy { it.done }
    _missions.value = next
    saveMissions(next)
  }

  fun deleteMission(missionId: String) {
    val next = _missions.value.filterNot { it.id == missionId }
    _missions.value = next
    saveMissions(next)
  }

  // --- Memories ---
  fun createMemory(userId: String, title: String, content: String, category: MemoryCategory, active: Boolean): String {
    val id = "mem_${UUID.randomUUID().toString().take(8)}"
    val mem = AgentMemory(id, userId, title.trim(), content.trim(), category.name, active, nowTs(), nowTs())
    val next = listOf(mem) + _memories.value
    _memories.value = next.sortedByDescending { it.active }
    saveMemories(_memories.value)
    return id
  }

  fun updateMemory(id: String, title: String, content: String, category: MemoryCategory, active: Boolean) {
    val next =
      _memories.value.map {
        if (it.id == id) it.copy(title = title.trim(), content = content.trim(), category = category.name, active = active, updatedAt = nowTs())
        else it
      }.sortedByDescending { it.active }
    _memories.value = next
    saveMemories(next)
  }

  fun toggleMemoryActive(id: String, active: Boolean) {
    val next =
      _memories.value.map {
        if (it.id == id) it.copy(active = active, updatedAt = nowTs()) else it
      }.sortedByDescending { it.active }
    _memories.value = next
    saveMemories(next)
  }

  fun deleteMemory(id: String) {
    val next = _memories.value.filterNot { it.id == id }
    _memories.value = next
    saveMemories(next)
  }

  // --- Skills ---
  fun createSkill(userId: String, name: String, command: String, category: SkillCategory, description: String, instructions: String, enabled: Boolean): String {
    val id = "skill_${UUID.randomUUID().toString().take(8)}"
    val skill =
      AgentSkill(id, userId, name.trim(), command, category.name, description.trim(), instructions.trim(), enabled, 0L, nowTs(), nowTs())
    val next = listOf(skill) + _skills.value
    _skills.value = next.sortedByDescending { it.enabled }
    saveSkills(_skills.value)
    return id
  }

  fun updateSkill(id: String, name: String, command: String, category: SkillCategory, description: String, instructions: String, enabled: Boolean) {
    val next =
      _skills.value.map {
        if (it.id == id) it.copy(name = name.trim(), command = command, category = category.name, description = description.trim(), instructions = instructions.trim(), enabled = enabled, updatedAt = nowTs())
        else it
      }.sortedByDescending { it.enabled }
    _skills.value = next
    saveSkills(next)
  }

  fun toggleSkillEnabled(id: String, enabled: Boolean) {
    val next =
      _skills.value.map {
        if (it.id == id) it.copy(enabled = enabled, updatedAt = nowTs()) else it
      }.sortedByDescending { it.enabled }
    _skills.value = next
    saveSkills(next)
  }

  fun incrementSkillUsage(id: String) {
    val next =
      _skills.value.map {
        if (it.id == id) it.copy(usageCount = it.usageCount + 1L, updatedAt = nowTs()) else it
      }
    _skills.value = next
    saveSkills(next)
  }

  fun deleteSkill(id: String) {
    val next = _skills.value.filterNot { it.id == id }
    _skills.value = next
    saveSkills(next)
  }

  // --- Briefings ---
  fun saveBriefing(
    userId: String,
    headline: String,
    callout: String,
    suggestedPrompt: String,
    urgency: BriefingUrgency,
    sceneDomain: BriefingDomain,
    confidence: Long,
  ): String {
    val id = "brief_${UUID.randomUUID().toString().take(8)}"
    val briefing =
      ProactiveBriefing(
        id = id,
        userId = userId,
        headline = headline.trim(),
        callout = callout.trim(),
        suggestedPrompt = suggestedPrompt.trim(),
        urgency = urgency.name,
        sceneDomain = sceneDomain.name,
        confidence = confidence.coerceIn(0L, 100L),
        feedback = BriefingFeedback.NONE.name,
        dismissed = false,
        createdAt = nowTs(),
        updatedAt = nowTs(),
      )
    val next = listOf(briefing) + _briefings.value.take(19)
    _briefings.value = next
    saveBriefings(next)
    return id
  }

  fun updateBriefingFeedback(id: String, feedback: BriefingFeedback, dismissed: Boolean) {
    val next =
      _briefings.value.map {
        if (it.id == id) it.copy(feedback = feedback.name, dismissed = dismissed, updatedAt = nowTs())
        else it
      }
    _briefings.value = next
    saveBriefings(next)
  }

  fun dismissBriefing(id: String) {
    val next =
      _briefings.value.map {
        if (it.id == id) it.copy(dismissed = true, updatedAt = nowTs()) else it
      }
    _briefings.value = next
    saveBriefings(next)
  }

  // --- Notes & Lists (always local-ready, accessible via voice, text, or UI) ---
  fun getNotesSnapshot(): List<UserNote> = _notes.value
  fun getListsSnapshot(): List<UserList> = _lists.value

  fun upsertNote(id: String?, title: String, body: String): UserNote {
    val cleanTitle = title.trim().ifEmpty { "Note" }.take(100)
    val cleanBody = body.trim().take(4000)
    val existing = if (id != null) _notes.value.firstOrNull { it.id == id } else _notes.value.firstOrNull { it.title.equals(cleanTitle, ignoreCase = true) }
    val saved =
      if (existing != null) existing.copy(title = cleanTitle, body = cleanBody, updatedAtMs = System.currentTimeMillis())
      else UserNote(title = cleanTitle, body = cleanBody)
    val next = listOf(saved) + _notes.value.filterNot { it.id == saved.id }
    _notes.value = next
    saveNotes(next)
    return saved
  }

  fun deleteNote(id: String) {
    val next = _notes.value.filterNot { it.id == id }
    _notes.value = next
    saveNotes(next)
  }

  fun addItemsToList(listName: String, itemTexts: List<String>): UserList {
    val cleanName = listName.trim().ifEmpty { "My List" }.take(60)
    val existing = _lists.value.firstOrNull { it.name.equals(cleanName, ignoreCase = true) }
    val newItems =
      itemTexts
        .map { it.trim().take(160) }
        .filter { it.isNotEmpty() }
        .map { UserListItem(text = it, checked = false) }
    val saved =
      if (existing != null) {
        val existingTexts = existing.items.map { it.text.lowercase() }.toSet()
        val deduped = newItems.filterNot { it.text.lowercase() in existingTexts }
        existing.copy(items = existing.items + deduped, updatedAtMs = System.currentTimeMillis())
      } else {
        UserList(name = cleanName, items = newItems)
      }
    val next = listOf(saved) + _lists.value.filterNot { it.id == saved.id }
    _lists.value = next
    saveLists(next)
    return saved
  }

  fun toggleListItem(listId: String, itemId: String) {
    val next =
      _lists.value.map { list ->
        if (list.id == listId) {
          list.copy(
            items = list.items.map { item -> if (item.id == itemId) item.copy(checked = !item.checked) else item },
            updatedAtMs = System.currentTimeMillis(),
          )
        } else list
      }
    _lists.value = next
    saveLists(next)
  }

  fun removeListItem(listId: String, itemId: String) {
    val next =
      _lists.value.map { list ->
        if (list.id == listId) {
          list.copy(items = list.items.filterNot { it.id == itemId }, updatedAtMs = System.currentTimeMillis())
        } else list
      }
    _lists.value = next
    saveLists(next)
  }

  fun deleteList(listId: String) {
    val next = _lists.value.filterNot { it.id == listId }
    _lists.value = next
    saveLists(next)
  }

  fun checkListItemByName(listName: String, itemQuery: String, checked: Boolean = true): Boolean {
    var matched = false
    val next =
      _lists.value.map { list ->
        if (listName.isBlank() || list.name.equals(listName, ignoreCase = true) || list.name.contains(listName, ignoreCase = true)) {
          val updatedItems =
            list.items.map { item ->
              if (item.text.contains(itemQuery, ignoreCase = true)) {
                matched = true
                item.copy(checked = checked)
              } else item
            }
          list.copy(items = updatedItems, updatedAtMs = System.currentTimeMillis())
        } else list
      }
    if (matched) {
      _lists.value = next
      saveLists(next)
    }
    return matched
  }

  // --- JSON Serialization ---
  private fun saveAgents(list: List<AgentProfile>) {
    val arr = JSONArray()
    list.forEach {
      arr.put(JSONObject().apply {
        put("id", it.id); put("userId", it.userId); put("name", it.name); put("role", it.role)
        put("systemPrompt", it.systemPrompt); put("accent", it.accent); put("pinned", it.pinned)
      })
    }
    prefs.edit().putString(KEY_AGENTS, arr.toString()).apply()
  }

  private fun readAgents(): List<AgentProfile> = runCatching {
    val arr = JSONArray(prefs.getString(KEY_AGENTS, "[]"))
    (0 until arr.length()).map { i ->
      val o = arr.getJSONObject(i)
      AgentProfile(
        id = o.optString("id"), userId = o.optString("userId"), name = o.optString("name"),
        role = o.optString("role"), systemPrompt = o.optString("systemPrompt"),
        accent = o.optString("accent", AgentAccent.CYAN.name), pinned = o.optBoolean("pinned"),
      )
    }
  }.getOrDefault(emptyList())

  private fun saveSessions(list: List<AgentSession>) {
    val arr = JSONArray()
    list.forEach {
      arr.put(JSONObject().apply {
        put("id", it.id); put("userId", it.userId); put("title", it.title); put("agentId", it.agentId)
        put("agentName", it.agentName); put("lastPreview", it.lastPreview); put("messageCount", it.messageCount)
        put("updatedSec", it.updatedAt?.seconds ?: (System.currentTimeMillis() / 1000L))
      })
    }
    prefs.edit().putString(KEY_SESSIONS, arr.toString()).apply()
  }

  private fun readSessions(): List<AgentSession> = runCatching {
    val arr = JSONArray(prefs.getString(KEY_SESSIONS, "[]"))
    (0 until arr.length()).map { i ->
      val o = arr.getJSONObject(i)
      AgentSession(
        id = o.optString("id"), userId = o.optString("userId"), title = o.optString("title"),
        agentId = o.optString("agentId"), agentName = o.optString("agentName"),
        lastPreview = o.optString("lastPreview"), messageCount = o.optLong("messageCount"),
        updatedAt = Timestamp(o.optLong("updatedSec", 0L), 0),
      )
    }
  }.getOrDefault(emptyList())

  private fun saveMessagesMap(map: Map<String, List<AgentMessage>>) {
    val root = JSONObject()
    map.forEach { (sessId, msgs) ->
      val arr = JSONArray()
      msgs.takeLast(80).forEach { m ->
        arr.put(JSONObject().apply {
          put("id", m.id); put("userId", m.userId); put("role", m.role)
          put("content", m.content); put("hasAttachment", m.hasAttachment)
          if (m.modelUsed != null) put("modelUsed", m.modelUsed)
        })
      }
      root.put(sessId, arr)
    }
    prefs.edit().putString(KEY_MESSAGES, root.toString()).apply()
  }

  private fun readMessagesMap(): Map<String, List<AgentMessage>> = runCatching {
    val root = JSONObject(prefs.getString(KEY_MESSAGES, "{}"))
    val map = mutableMapOf<String, List<AgentMessage>>()
    val keys = root.keys()
    while (keys.hasNext()) {
      val k = keys.next()
      val arr = root.getJSONArray(k)
      map[k] = (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        AgentMessage(
          id = o.optString("id"), userId = o.optString("userId"), role = o.optString("role", "USER"),
          content = o.optString("content"), hasAttachment = o.optBoolean("hasAttachment"),
          modelUsed = o.optString("modelUsed").takeIf { it.isNotBlank() },
        )
      }
    }
    map
  }.getOrDefault(emptyMap())

  private fun saveMissions(list: List<AgentMission>) {
    val arr = JSONArray()
    list.forEach {
      arr.put(JSONObject().apply {
        put("id", it.id); put("userId", it.userId); put("title", it.title); put("summary", it.summary)
        put("priority", it.priority); put("done", it.done)
        put("steps", JSONArray(it.steps))
        put("completedStepIndices", JSONArray(it.completedStepIndices))
      })
    }
    prefs.edit().putString(KEY_MISSIONS, arr.toString()).apply()
  }

  private fun readMissions(): List<AgentMission> = runCatching {
    val arr = JSONArray(prefs.getString(KEY_MISSIONS, "[]"))
    (0 until arr.length()).map { i ->
      val o = arr.getJSONObject(i)
      val stepsArr = o.optJSONArray("steps") ?: JSONArray()
      val doneArr = o.optJSONArray("completedStepIndices") ?: JSONArray()
      AgentMission(
        id = o.optString("id"), userId = o.optString("userId"), title = o.optString("title"),
        summary = o.optString("summary"), priority = o.optString("priority", MissionPriority.MEDIUM.name),
        done = o.optBoolean("done"),
        steps = (0 until stepsArr.length()).map { stepsArr.getString(it) },
        completedStepIndices = (0 until doneArr.length()).map { doneArr.getLong(it) },
      )
    }
  }.getOrDefault(emptyList())

  private fun saveMemories(list: List<AgentMemory>) {
    val arr = JSONArray()
    list.forEach {
      arr.put(JSONObject().apply {
        put("id", it.id); put("userId", it.userId); put("title", it.title)
        put("content", it.content); put("category", it.category); put("active", it.active)
      })
    }
    prefs.edit().putString(KEY_MEMORIES, arr.toString()).apply()
  }

  private fun readMemories(): List<AgentMemory> = runCatching {
    val arr = JSONArray(prefs.getString(KEY_MEMORIES, "[]"))
    (0 until arr.length()).map { i ->
      val o = arr.getJSONObject(i)
      AgentMemory(
        id = o.optString("id"), userId = o.optString("userId"), title = o.optString("title"),
        content = o.optString("content"), category = o.optString("category", MemoryCategory.PROJECT.name),
        active = o.optBoolean("active", true),
      )
    }
  }.getOrDefault(emptyList())

  private fun saveSkills(list: List<AgentSkill>) {
    val arr = JSONArray()
    list.forEach {
      arr.put(JSONObject().apply {
        put("id", it.id); put("userId", it.userId); put("name", it.name); put("command", it.command)
        put("category", it.category); put("description", it.description); put("instructions", it.instructions)
        put("enabled", it.enabled); put("usageCount", it.usageCount)
      })
    }
    prefs.edit().putString(KEY_SKILLS, arr.toString()).apply()
  }

  private fun readSkills(): List<AgentSkill> = runCatching {
    val arr = JSONArray(prefs.getString(KEY_SKILLS, "[]"))
    (0 until arr.length()).map { i ->
      val o = arr.getJSONObject(i)
      AgentSkill(
        id = o.optString("id"), userId = o.optString("userId"), name = o.optString("name"),
        command = o.optString("command"), category = o.optString("category", SkillCategory.PRODUCTIVITY.name),
        description = o.optString("description"), instructions = o.optString("instructions"),
        enabled = o.optBoolean("enabled", true), usageCount = o.optLong("usageCount", 0L),
      )
    }
  }.getOrDefault(emptyList())

  private fun saveBriefings(list: List<ProactiveBriefing>) {
    val arr = JSONArray()
    list.forEach {
      arr.put(JSONObject().apply {
        put("id", it.id); put("userId", it.userId); put("headline", it.headline)
        put("callout", it.callout); put("suggestedPrompt", it.suggestedPrompt)
        put("urgency", it.urgency); put("sceneDomain", it.sceneDomain)
        put("confidence", it.confidence); put("feedback", it.feedback); put("dismissed", it.dismissed)
        put("updatedSec", it.updatedAt?.seconds ?: (System.currentTimeMillis() / 1000L))
      })
    }
    prefs.edit().putString(KEY_BRIEFINGS, arr.toString()).apply()
  }

  private fun readBriefings(): List<ProactiveBriefing> = runCatching {
    val arr = JSONArray(prefs.getString(KEY_BRIEFINGS, "[]"))
    (0 until arr.length()).map { i ->
      val o = arr.getJSONObject(i)
      ProactiveBriefing(
        id = o.optString("id"), userId = o.optString("userId"), headline = o.optString("headline"),
        callout = o.optString("callout"), suggestedPrompt = o.optString("suggestedPrompt"),
        urgency = o.optString("urgency", BriefingUrgency.READY.name),
        sceneDomain = o.optString("sceneDomain", BriefingDomain.DAILY.name),
        confidence = o.optLong("confidence", 75L),
        feedback = o.optString("feedback", BriefingFeedback.NONE.name),
        dismissed = o.optBoolean("dismissed"),
        updatedAt = Timestamp(o.optLong("updatedSec", 0L), 0),
      )
    }
  }.getOrDefault(emptyList())

  private fun saveNotes(list: List<UserNote>) {
    val arr = JSONArray()
    list.forEach {
      arr.put(JSONObject().apply {
        put("id", it.id); put("title", it.title); put("body", it.body); put("updatedAtMs", it.updatedAtMs)
      })
    }
    prefs.edit().putString(KEY_NOTES, arr.toString()).apply()
  }

  private fun readNotes(): List<UserNote> = runCatching {
    val arr = JSONArray(prefs.getString(KEY_NOTES, "[]"))
    (0 until arr.length()).map { i ->
      val o = arr.getJSONObject(i)
      UserNote(
        id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
        title = o.optString("title"), body = o.optString("body"),
        updatedAtMs = o.optLong("updatedAtMs", System.currentTimeMillis()),
      )
    }
  }.getOrDefault(emptyList())

  private fun saveLists(list: List<UserList>) {
    val arr = JSONArray()
    list.forEach { l ->
      val itemsArr = JSONArray()
      l.items.forEach { item ->
        itemsArr.put(JSONObject().apply {
          put("id", item.id); put("text", item.text); put("checked", item.checked)
        })
      }
      arr.put(JSONObject().apply {
        put("id", l.id); put("name", l.name); put("items", itemsArr); put("updatedAtMs", l.updatedAtMs)
      })
    }
    prefs.edit().putString(KEY_LISTS, arr.toString()).apply()
  }

  private fun readLists(): List<UserList> = runCatching {
    val arr = JSONArray(prefs.getString(KEY_LISTS, "[]"))
    (0 until arr.length()).map { i ->
      val o = arr.getJSONObject(i)
      val itemsArr = o.optJSONArray("items") ?: JSONArray()
      UserList(
        id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
        name = o.optString("name"),
        items = (0 until itemsArr.length()).map { j ->
          val io = itemsArr.getJSONObject(j)
          UserListItem(
            id = io.optString("id").ifBlank { UUID.randomUUID().toString() },
            text = io.optString("text"), checked = io.optBoolean("checked"),
          )
        },
        updatedAtMs = o.optLong("updatedAtMs", System.currentTimeMillis()),
      )
    }
  }.getOrDefault(emptyList())
}
