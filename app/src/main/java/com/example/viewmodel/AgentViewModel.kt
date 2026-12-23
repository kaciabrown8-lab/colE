package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.actions.DeviceActionExecutor
import com.example.actions.DeviceController
import com.example.actions.ExecutedActionResult
import com.example.actions.PlannedActionType
import com.example.ai.AgentAiService
import com.example.ai.AgentExecutionMode
import com.example.ai.AutonomousSkillEngine
import com.example.ai.AutonomousSkillMutation
import com.example.ai.CommandRouter
import com.example.ai.ConsoleCommand
import com.example.ai.ConversationalPlanner
import com.example.ai.SkillActionKind
import com.example.ai.SkillAutonomyStore
import com.example.ai.SkillUndoSnapshot
import com.example.ai.CreativeMoveEntry
import com.example.ai.CreativeSeed
import com.example.ai.ModelOption
import com.example.ai.ModelRouter
import com.example.ai.OfflineAssistantEngine
import com.example.ai.SwarmTopology
import com.example.data.AgentAccent
import com.example.data.AgentMemory
import com.example.data.AgentMessage
import com.example.data.AgentMission
import com.example.data.AgentProfile
import com.example.data.AgentRepository
import com.example.data.AgentSession
import com.example.data.AgentSkill
import com.example.data.BriefingFeedback
import com.example.data.LocalWorkspaceStore
import com.example.data.MemoryCategory
import com.example.data.MissionPriority
import com.example.data.ProactiveBriefing
import com.example.data.SkillCategory
import com.example.data.UserList
import com.example.data.UserNote
import com.example.proactive.ResponseCalibration
import com.google.firebase.firestore.FirebaseFirestoreException
import java.util.Calendar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "AgentViewModel"
private const val STOP_TIMEOUT_MILLIS = 5000L
private const val BRIEFING_STALE_SECONDS = 6 * 3600L
private const val MAX_AUTO_GOAL_TURNS = 3

data class ActiveGoalExecution(
  val goalId: String,
  val title: String,
  val summary: String,
  val steps: List<String>,
  val completedIndices: List<Long>,
  val currentStepIndex: Int,
  val isRunning: Boolean,
  val statusLabel: String,
  val done: Boolean = false,
)

sealed interface DataState<out T> {
  data object Loading : DataState<Nothing>

  data class Success<T>(val data: T) : DataState<T>

  data class Error(val message: String) : DataState<Nothing>
}

@OptIn(ExperimentalCoroutinesApi::class)
class AgentViewModel(
  private val repository: AgentRepository,
  private val aiService: AgentAiService,
  private val currentUserId: String,
  private val notesListsStore: LocalWorkspaceStore? = null,
  private val conversationalPlanner: ConversationalPlanner = ConversationalPlanner(),
) : ViewModel() {

  val notesState: StateFlow<List<UserNote>> =
    (notesListsStore?.notesFlow ?: flowOf(emptyList()))
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

  val listsState: StateFlow<List<UserList>> =
    (notesListsStore?.listsFlow ?: flowOf(emptyList()))
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

  private val _lastExecutedActions = MutableStateFlow<List<ExecutedActionResult>>(emptyList())
  val lastExecutedActions: StateFlow<List<ExecutedActionResult>> = _lastExecutedActions.asStateFlow()

  private val _lastVoiceReply = MutableStateFlow("")
  val lastVoiceReply: StateFlow<String> = _lastVoiceReply.asStateFlow()

  private val _lastVoiceTranscript = MutableStateFlow("")
  val lastVoiceTranscript: StateFlow<String> = _lastVoiceTranscript.asStateFlow()

  private val _isLiveTurnRunning = MutableStateFlow(false)
  val isLiveTurnRunning: StateFlow<Boolean> = _isLiveTurnRunning.asStateFlow()

  private fun <T> Flow<T>.toDataState(label: String): StateFlow<DataState<T>> =
    map<T, DataState<T>> { DataState.Success(it) }
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing $label", rootError)
        emit(DataState.Error(rootError.message ?: "Failed to load $label"))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = DataState.Loading,
      )

  val agentsState: StateFlow<DataState<List<AgentProfile>>> =
    repository.observeAgents(currentUserId).toDataState("agents")

  val sessionsState: StateFlow<DataState<List<AgentSession>>> =
    repository.observeSessions(currentUserId).toDataState("sessions")

  val missionsState: StateFlow<DataState<List<AgentMission>>> =
    repository.observeMissions(currentUserId).toDataState("missions")

  val memoriesState: StateFlow<DataState<List<AgentMemory>>> =
    repository.observeMemories(currentUserId).toDataState("memories")

  val skillsState: StateFlow<DataState<List<AgentSkill>>> =
    repository.observeSkills(currentUserId).toDataState("skills")

  val briefingsState: StateFlow<DataState<List<ProactiveBriefing>>> =
    repository.observeBriefings(currentUserId).toDataState("briefings")

  private val _selectedSessionId = MutableStateFlow<String?>(null)
  val selectedSessionId: StateFlow<String?> = _selectedSessionId.asStateFlow()

  private val _selectedAgentId = MutableStateFlow<String?>(null)
  val selectedAgentId: StateFlow<String?> = _selectedAgentId.asStateFlow()

  private val _activeSkillId = MutableStateFlow<String?>(null)
  val activeSkillId: StateFlow<String?> = _activeSkillId.asStateFlow()

  private val _executionMode = MutableStateFlow(AgentExecutionMode.CHAT)
  val executionMode: StateFlow<AgentExecutionMode> = _executionMode.asStateFlow()

  private val _swarmTopology = MutableStateFlow(SwarmTopology.HIERARCHICAL)
  val swarmTopology: StateFlow<SwarmTopology> = _swarmTopology.asStateFlow()

  private val _ephemeralMode = MutableStateFlow(false)
  val ephemeralMode: StateFlow<Boolean> = _ephemeralMode.asStateFlow()

  private val _ephemeralMessages = MutableStateFlow<List<AgentMessage>>(emptyList())
  val ephemeralMessages: StateFlow<List<AgentMessage>> = _ephemeralMessages.asStateFlow()

  val messagesState: StateFlow<DataState<List<AgentMessage>>> =
    _selectedSessionId
      .flatMapLatest { sessionId ->
        if (sessionId.isNullOrBlank()) {
          flowOf(emptyList())
        } else {
          repository.observeMessages(currentUserId, sessionId)
        }
      }
      .toDataState("messages")

  private val _streamingReply = MutableStateFlow<String?>(null)
  val streamingReply: StateFlow<String?> = _streamingReply.asStateFlow()

  private val _isSending = MutableStateFlow(false)
  val isSending: StateFlow<Boolean> = _isSending.asStateFlow()

  private val _isGeneratingPlan = MutableStateFlow(false)
  val isGeneratingPlan: StateFlow<Boolean> = _isGeneratingPlan.asStateFlow()

  private val _isGeneratingBriefing = MutableStateFlow(false)
  val isGeneratingBriefing: StateFlow<Boolean> = _isGeneratingBriefing.asStateFlow()

  private val _aiError = MutableStateFlow<String?>(null)
  val aiError: StateFlow<String?> = _aiError.asStateFlow()

  private val _statusNotice = MutableStateFlow<String?>(null)
  val statusNotice: StateFlow<String?> = _statusNotice.asStateFlow()

  private val _activeGoal = MutableStateFlow<ActiveGoalExecution?>(null)
  val activeGoal: StateFlow<ActiveGoalExecution?> = _activeGoal.asStateFlow()

  private var goalExecutionJob: Job? = null
  private var autoBriefingCheckedThisSession = false

  init {
    viewModelScope.launch {
      repository.ensureStarterDataIfNeeded(currentUserId).onFailure { error ->
        Log.w(TAG, "Starter data check failed", error)
      }
    }
  }

  fun clearAiError() {
    _aiError.value = null
  }

  fun clearStatusNotice() {
    _statusNotice.value = null
  }

  fun setActiveSkill(skillId: String?) {
    _activeSkillId.value = skillId
  }

  fun setExecutionMode(mode: AgentExecutionMode) {
    _executionMode.value = mode
  }

  fun setSwarmTopology(topology: SwarmTopology) {
    _swarmTopology.value = topology
  }

  fun setEphemeralMode(enabled: Boolean) {
    _ephemeralMode.value = enabled
    if (enabled) {
      _statusNotice.value = "Local Draft ON — turns stay in memory only"
    } else {
      _ephemeralMessages.value = emptyList()
      _statusNotice.value = "Cloud Sync ON — sessions save to Firestore"
    }
  }

  fun clearEphemeralMessages() {
    _ephemeralMessages.value = emptyList()
  }

  fun stopActiveGoalExecution() {
    goalExecutionJob?.cancel()
    goalExecutionJob = null
    _activeGoal.value = _activeGoal.value?.copy(isRunning = false, statusLabel = "Paused — tap Continue to resume")
    _streamingReply.value = null
    _isSending.value = false
    _statusNotice.value = "Autonomous goal execution paused"
  }

  fun dismissActiveGoalBanner() {
    if (_activeGoal.value?.isRunning == true) {
      stopActiveGoalExecution()
    }
    _activeGoal.value = null
  }

  fun clearLastActions() {
    _lastExecutedActions.value = emptyList()
  }

  fun saveNote(id: String?, title: String, body: String) {
    notesListsStore?.upsertNote(id, title, body)
    _statusNotice.value = "Note saved"
  }

  fun deleteNote(id: String) {
    notesListsStore?.deleteNote(id)
  }

  fun addItemsToList(listName: String, items: List<String>) {
    notesListsStore?.addItemsToList(listName, items)
    _statusNotice.value = "Updated $listName list"
  }

  fun toggleListItem(listId: String, itemId: String) {
    notesListsStore?.toggleListItem(listId, itemId)
  }

  fun removeListItem(listId: String, itemId: String) {
    notesListsStore?.removeListItem(listId, itemId)
  }

  fun deleteList(listId: String) {
    notesListsStore?.deleteList(listId)
  }

  fun runConversationalTurn(
    context: Context,
    utterance: String,
    attachedImage: Bitmap?,
    activeAgent: AgentProfile,
    activeMemories: List<AgentMemory>,
    currentHistory: List<AgentMessage>,
    openGoals: List<AgentMission>,
    responseCalibration: ResponseCalibration,
    isLiveVoice: Boolean,
    isOnline: Boolean = true,
    preferredModelOption: ModelOption = ModelOption.AUTO,
    onSpeakReply: ((String) -> Unit)? = null,
  ) {
    val cleanText = utterance.trim()
    if (cleanText.isEmpty() || _isSending.value) return

    viewModelScope.launch {
      _aiError.value = null
      _isSending.value = true
      if (isLiveVoice) {
        _isLiveTurnRunning.value = true
        _lastVoiceTranscript.value = cleanText
      }
      _streamingReply.value = "Understanding your request…"
      try {
        val sessionId =
          ensureSessionAndAppendUserMessage(
            displayPrompt = cleanText,
            activeAgent = activeAgent,
            currentHistory = currentHistory,
            hasAttachment = attachedImage != null,
          )
        val directDeviceResult =
          if (attachedImage == null) DeviceController.tryHandleNaturalDeviceCommand(context, cleanText)
          else null
        if (directDeviceResult != null) {
          _lastExecutedActions.value = listOf(directDeviceResult)
          val replyText = directDeviceResult.detail
          appendAgentMessage(
            sessionId,
            "$replyText\n\n• **${directDeviceResult.label}**",
            if (isLiveVoice) "device-local (live)" else "device-local",
          )
          if (isLiveVoice) {
            _lastVoiceReply.value = replyText
            onSpeakReply?.invoke(replyText)
          }
          return@launch
        }

        val decision =
          ModelRouter.resolve(
            preferredOption = preferredModelOption,
            isOnline = isOnline,
            executionMode = _executionMode.value,
            hasImage = attachedImage != null,
            isLiveVoice = isLiveVoice,
            prompt = cleanText,
          )
        val plan =
          if (decision.isOffline) {
            OfflineAssistantEngine.handleTurn(
              utterance = cleanText,
              notes = notesListsStore?.getNotesSnapshot().orEmpty(),
              lists = notesListsStore?.getListsSnapshot().orEmpty(),
              memories = activeMemories,
              openGoals = openGoals,
              fallbackReason = decision.reason,
            )
          } else {
            try {
              conversationalPlanner.planTurn(
                agent = activeAgent,
                userUtterance = cleanText,
                attachedImage = attachedImage,
                history = currentHistory,
                memories = activeMemories,
                notes = notesListsStore?.getNotesSnapshot().orEmpty(),
                lists = notesListsStore?.getListsSnapshot().orEmpty(),
                openGoals = openGoals,
                responseCalibration = responseCalibration,
                isLiveVoice = isLiveVoice,
                preferredModel = decision.option,
              )
            } catch (e: CancellationException) {
              throw e
            } catch (e: Exception) {
              Log.w(TAG, "Cloud conversational turn failed; auto-switching offline", e)
              OfflineAssistantEngine.handleTurn(
                utterance = cleanText,
                notes = notesListsStore?.getNotesSnapshot().orEmpty(),
                lists = notesListsStore?.getListsSnapshot().orEmpty(),
                memories = activeMemories,
                openGoals = openGoals,
                fallbackReason = "Cloud unreachable — auto-switched offline",
              )
            }
          }

        val results = mutableListOf<ExecutedActionResult>()
        plan.actions.forEach { action ->
          when (action.type) {
            PlannedActionType.SET_ALARM -> {
              if (action.hour in 0..23) {
                results += DeviceActionExecutor.launchAlarm(context, action.hour, action.minute, action.title)
              }
            }
            PlannedActionType.SET_TIMER -> {
              val secs = action.durationSeconds.takeIf { it > 0 } ?: 300
              results += DeviceActionExecutor.launchTimer(context, secs, action.title)
            }
            PlannedActionType.ADD_CALENDAR_EVENT -> {
              results +=
                DeviceActionExecutor.launchCalendarEvent(
                  context,
                  action.title,
                  action.body,
                  action.startOffsetMinutes,
                )
            }
            PlannedActionType.CREATE_NOTE, PlannedActionType.UPDATE_NOTE -> {
              val saved = notesListsStore?.upsertNote(null, action.title, action.body)
              if (saved != null) {
                results += ExecutedActionResult("Note saved • ${saved.title}", saved.body.take(80), true)
              }
            }
            PlannedActionType.ADD_LIST_ITEM -> {
              val targetItems = action.items.ifEmpty { listOf(action.title).filter { it.isNotBlank() } }
              if (targetItems.isNotEmpty()) {
                val saved = notesListsStore?.addItemsToList(action.listName.ifBlank { "My List" }, targetItems)
                if (saved != null) {
                  results +=
                    ExecutedActionResult(
                      "List • ${saved.name}",
                      "Added ${targetItems.joinToString(", ")}",
                      true,
                    )
                }
              }
            }
            PlannedActionType.CHECK_LIST_ITEM -> {
              val query = action.items.firstOrNull() ?: action.title
              val ok = notesListsStore?.checkListItemByName(action.listName, query, true) == true
              results +=
                ExecutedActionResult(
                  if (ok) "Checked off • $query" else "Item not found • $query",
                  if (ok) "Updated list" else "Open Notes & Lists to edit",
                  ok,
                )
            }
            PlannedActionType.CREATE_GOAL -> {
              val goalTitle = action.title.ifBlank { cleanText.take(60) }
              repository.createMission(
                title = goalTitle,
                summary = action.body.ifBlank { cleanText },
                priority = MissionPriority.MEDIUM,
                steps = action.items.ifEmpty { listOf("Outline plan", "Execute core step", "Review outcome") },
              )
              results += ExecutedActionResult("Goal added • $goalTitle", "Saved in Goals tab", true)
            }
            PlannedActionType.SMART_HOME_HANDOFF -> {
              val homeInstalled = DeviceActionExecutor.isGoogleHomeInstalled(context)
              val target = action.deviceHint.ifBlank { action.title }.ifBlank { "Smart home command" }
              results +=
                ExecutedActionResult(
                  label = "Google Home • $target",
                  detail =
                    if (homeInstalled) "Ready to run in Google Home app (no direct hardware bridge)"
                    else "Google Home app not installed — install to link Nest & lights",
                  succeeded = false,
                  canOpenGoogleHome = homeInstalled,
                )
            }
            PlannedActionType.CAMERA_CHECK -> {
              val homeInstalled = DeviceActionExecutor.isGoogleHomeInstalled(context)
              val target = action.deviceHint.ifBlank { "Camera check" }
              results +=
                ExecutedActionResult(
                  label = "Camera • $target",
                  detail = "Attach a snapshot for vision inspection or open Google Home cameras",
                  succeeded = false,
                  canOpenGoogleHome = homeInstalled,
                  needsPhotoAttach = true,
                )
            }
          }
        }

        _lastExecutedActions.value = results
        val summarySuffix =
          if (results.isEmpty()) ""
          else "\n\n" + results.joinToString("\n") { r -> "• **${r.label}** — ${r.detail}" }
        val finalText = plan.spokenReply + summarySuffix
        appendAgentMessage(sessionId, finalText, if (isLiveVoice) "${plan.modelUsed} (live)" else plan.modelUsed)
        if (isLiveVoice) {
          _lastVoiceReply.value = plan.spokenReply
          onSpeakReply?.invoke(plan.spokenReply)
        }
      } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Conversational turn timed out", e)
        _aiError.value = "Request timed out. Please try again."
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Conversational turn failed", e)
        _aiError.value = e.localizedMessage ?: "Could not process your request."
      } finally {
        _streamingReply.value = null
        _isSending.value = false
        _isLiveTurnRunning.value = false
      }
    }
  }

  fun selectSession(session: AgentSession) {
    _selectedSessionId.value = session.id
    _selectedAgentId.value = session.agentId
  }

  fun startNewSession(agent: AgentProfile) {
    viewModelScope.launch {
      _selectedAgentId.value = agent.id
      repository
        .createSession(title = "New ${agent.name} Session", agent = agent)
        .onSuccess { sessionId -> _selectedSessionId.value = sessionId }
        .onFailure { err ->
          _aiError.value = err.localizedMessage ?: "Could not create session."
        }
    }
  }

  fun selectAgent(agent: AgentProfile) {
    _selectedAgentId.value = agent.id
    val currentSessId = _selectedSessionId.value
    if (!currentSessId.isNullOrBlank()) {
      viewModelScope.launch { repository.updateSessionAgent(currentSessId, agent) }
    }
  }

  fun deleteSession(sessionId: String) {
    viewModelScope.launch {
      if (_selectedSessionId.value == sessionId) {
        _selectedSessionId.value = null
      }
      repository.deleteSession(sessionId).onFailure { err ->
        _aiError.value = err.localizedMessage ?: "Failed to delete session."
      }
    }
  }

  fun maybeRunAutoProactiveBriefing(
    autoEnabled: Boolean,
    missions: List<AgentMission>,
    memories: List<AgentMemory>,
    sessions: List<AgentSession>,
    skills: List<AgentSkill>,
    existingBriefings: List<ProactiveBriefing>,
  ) {
    if (!autoEnabled || autoBriefingCheckedThisSession || _isGeneratingBriefing.value) return
    val latest = existingBriefings.firstOrNull()
    val nowSeconds = System.currentTimeMillis() / 1000L
    val latestSeconds = latest?.updatedAt?.seconds ?: latest?.createdAt?.seconds ?: 0L
    val isMissingOrStale = latest == null || (nowSeconds - latestSeconds) > BRIEFING_STALE_SECONDS
    autoBriefingCheckedThisSession = true
    if (isMissingOrStale) {
      refreshProactiveBriefing(
        missions = missions,
        memories = memories,
        sessions = sessions,
        skills = skills,
        pastBriefings = existingBriefings,
        silentOnEmpty = true,
      )
    }
  }

  fun refreshProactiveBriefing(
    missions: List<AgentMission>,
    memories: List<AgentMemory>,
    sessions: List<AgentSession>,
    skills: List<AgentSkill>,
    pastBriefings: List<ProactiveBriefing> = emptyList(),
    environmentNote: String = "",
    silentOnEmpty: Boolean = false,
  ) {
    if (_isGeneratingBriefing.value) return
    viewModelScope.launch {
      _isGeneratingBriefing.value = true
      if (!silentOnEmpty) _aiError.value = null
      try {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val timeLabel =
          when {
            hour < 12 -> "Morning"
            hour < 17 -> "Afternoon"
            else -> "Evening"
          }
        val generated =
          aiService.generateProactiveBriefing(
            missions = missions,
            memories = memories,
            sessions = sessions,
            skills = skills,
            pastBriefings = pastBriefings,
            timeOfDayLabel = timeLabel,
            environmentNote = environmentNote,
          )
        repository
          .saveProactiveBriefing(
            headline = generated.headline,
            callout = generated.callout,
            suggestedPrompt = generated.suggestedPrompt,
            urgency = generated.urgency,
            sceneDomain = generated.sceneDomain,
            confidence = generated.confidence,
          )
          .getOrThrow()
        if (!silentOnEmpty) {
          _statusNotice.value = "Proactive check-in updated"
        }
      } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Proactive briefing timed out", e)
        if (!silentOnEmpty) _aiError.value = "Proactive check-in timed out."
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Proactive briefing failed", e)
        if (!silentOnEmpty) {
          _aiError.value = e.localizedMessage ?: "Failed to generate proactive briefing."
        }
      } finally {
        _isGeneratingBriefing.value = false
      }
    }
  }

  fun submitBriefingFeedback(
    briefingId: String,
    feedback: BriefingFeedback,
    dismiss: Boolean,
  ) {
    viewModelScope.launch {
      repository
        .submitBriefingFeedback(briefingId, feedback, dismiss)
        .onSuccess {
          val notice =
            when (feedback) {
              BriefingFeedback.ACCEPTED -> "Saved positive reward signal"
              BriefingFeedback.REJECTED -> "Feedback recorded — future check-ins tuned"
              BriefingFeedback.NONE -> "Briefing updated"
            }
          _statusNotice.value = notice
        }
        .onFailure { err ->
          _aiError.value = err.localizedMessage ?: "Failed to record feedback."
        }
    }
  }

  fun dismissBriefing(briefingId: String) {
    viewModelScope.launch {
      repository.dismissBriefing(briefingId).onFailure { err ->
        _aiError.value = err.localizedMessage ?: "Failed to dismiss briefing."
      }
    }
  }

  fun sendPrompt(
    promptText: String,
    attachedImage: Bitmap?,
    activeAgent: AgentProfile,
    allAgents: List<AgentProfile> = emptyList(),
    activeMemories: List<AgentMemory>,
    enabledSkills: List<AgentSkill>,
    selectedSkill: AgentSkill?,
    currentHistory: List<AgentMessage>,
    antiAlgorithmSeed: CreativeSeed? = null,
    recentCreativeMoves: List<CreativeMoveEntry> = emptyList(),
    responseCalibration: ResponseCalibration = ResponseCalibration(),
    isOnline: Boolean = true,
    preferredModelOption: ModelOption = ModelOption.AUTO,
    onAntiAlgoCompleted: ((CreativeSeed, String, String) -> Unit)? = null,
  ) {
    val cleanPrompt = promptText.trim()
    if (cleanPrompt.isEmpty() || _isSending.value) return

    when (val command = CommandRouter.parse(cleanPrompt)) {
      is ConsoleCommand.MissingArgument -> {
        _statusNotice.value = command.usageHint
        return
      }
      is ConsoleCommand.SetGoal -> {
        handleSetGoalCommand(
          rawCommandText = cleanPrompt,
          objective = command.objective,
          activeAgent = activeAgent,
          activeMemories = activeMemories,
          enabledSkills = enabledSkills,
          currentHistory = currentHistory,
          responseCalibration = responseCalibration,
        )
        return
      }
      is ConsoleCommand.LearnSkill -> {
        handleLearnSkillCommand(
          rawCommandText = cleanPrompt,
          specification = command.specification,
          activeAgent = activeAgent,
          currentHistory = currentHistory,
        )
        return
      }
      ConsoleCommand.RegularPrompt -> Unit
    }

    val autonomyCfg = SkillAutonomyStore.config.value
    val resolvedSkill =
      selectedSkill
        ?: if (cleanPrompt.startsWith("/")) {
          val cmdToken = cleanPrompt.substringBefore(' ').lowercase()
          enabledSkills.firstOrNull { it.command.lowercase() == cmdToken }
        } else if (autonomyCfg.enabled && autonomyCfg.autoSelect) {
          AutonomousSkillEngine.matchBestSkill(cleanPrompt, enabledSkills)?.also { matched ->
            SkillAutonomyStore.recordAction(
              context = null,
              kind = SkillActionKind.SELECTED,
              command = matched.command,
              reason = "Auto-matched for: \"${cleanPrompt.take(48)}\"",
            )
          }
        } else {
          null
        }

    // Auto-create a reusable skill in the background when the user defines a repeatable workflow
    if (autonomyCfg.enabled && autonomyCfg.autoCreate && AutonomousSkillEngine.shouldAutoCreateSkill(cleanPrompt, enabledSkills)) {
      viewModelScope.launch {
        try {
          val draft =
            if (isOnline) {
              runCatching {
                val g = aiService.generateSkillDefinition(cleanPrompt)
                AutonomousSkillMutation.Create(
                  name = g.name,
                  command = g.command,
                  category = g.category,
                  description = g.description,
                  instructions = g.instructions,
                  reason = "Auto-learned from your workflow prompt",
                )
              }.getOrElse { AutonomousSkillEngine.buildLocalSkillDraft(cleanPrompt) }
            } else {
              AutonomousSkillEngine.buildLocalSkillDraft(cleanPrompt)
            }
          repository
            .createSkill(draft.name, draft.command, draft.category, draft.description, draft.instructions, true)
            .onSuccess {
              SkillAutonomyStore.recordAction(null, SkillActionKind.CREATED, draft.command, draft.reason)
              _statusNotice.value = "Cole auto-learned skill ${draft.command}"
            }
        } catch (ce: CancellationException) {
          throw ce
        } catch (_: Throwable) {
          // Non-fatal background auto-creation
        }
      }
    }

    val isAntiAlgoTurn =
      antiAlgorithmSeed != null &&
        (resolvedSkill?.command.equals("/antialgo", ignoreCase = true) ||
          cleanPrompt.startsWith("/antialgo", ignoreCase = true))

    val activeMode = _executionMode.value
    val activeTopology = _swarmTopology.value
    val isEphemeral = _ephemeralMode.value

    viewModelScope.launch {
      _aiError.value = null
      _isSending.value = true
      _streamingReply.value = null

      try {
        val displayPrompt =
          if (resolvedSkill != null && !cleanPrompt.startsWith(resolvedSkill.command)) {
            "${resolvedSkill.command} $cleanPrompt"
          } else {
            cleanPrompt
          }

        var sessionId: String? = null
        if (isEphemeral) {
          val userMsg =
            AgentMessage(
              id = "local_u_${System.currentTimeMillis()}",
              userId = currentUserId,
              role = "USER",
              content = displayPrompt,
              hasAttachment = attachedImage != null,
            )
          _ephemeralMessages.value = _ephemeralMessages.value + userMsg
          if (resolvedSkill != null) {
            _activeSkillId.value = null
          }
        } else {
          sessionId = _selectedSessionId.value
          val isFirstTurn = currentHistory.isEmpty()
          if (sessionId.isNullOrBlank()) {
            val createdId =
              repository
                .createSession(title = cleanPrompt.take(56), agent = activeAgent)
                .getOrThrow()
            sessionId = createdId
            _selectedSessionId.value = createdId
          }

          val titleUpdate = if (isFirstTurn) displayPrompt.take(56) else null
          repository
            .appendMessageAndUpdateSession(
              sessionId = sessionId,
              role = "USER",
              content = displayPrompt,
              hasAttachment = attachedImage != null,
              modelUsed = null,
              newSessionTitleIfFirst = titleUpdate,
            )
            .getOrThrow()

          if (resolvedSkill != null) {
            repository.incrementSkillUsage(resolvedSkill.id)
            _activeSkillId.value = null
          }
        }

        val effectiveHistory = if (isEphemeral) _ephemeralMessages.value.dropLast(1) else currentHistory
        val modelDecision =
          ModelRouter.resolve(
            preferredOption = preferredModelOption,
            isOnline = isOnline,
            executionMode = activeMode,
            hasImage = attachedImage != null,
            isLiveVoice = false,
            prompt = cleanPrompt,
          )
        val (replyText, modelUsed) =
          if (modelDecision.isOffline) {
            val offlinePlan =
              OfflineAssistantEngine.handleTurn(
                utterance = cleanPrompt,
                notes = notesListsStore?.getNotesSnapshot().orEmpty(),
                lists = notesListsStore?.getListsSnapshot().orEmpty(),
                memories = activeMemories,
                openGoals = (missionsState.value as? DataState.Success)?.data.orEmpty(),
                fallbackReason = modelDecision.reason,
              )
            offlinePlan.spokenReply to OfflineAssistantEngine.MODEL_ID
          } else {
            try {
              if (activeMode == AgentExecutionMode.SWARM) {
                aiService.runSwarmOrchestration(
                  leadAgent = activeAgent,
                  allAgents = allAgents.ifEmpty { listOf(activeAgent) },
                  topology = activeTopology,
                  activeMemories = activeMemories,
                  enabledSkills = enabledSkills,
                  invokedSkill = resolvedSkill,
                  userPrompt = cleanPrompt,
                  attachedImage = attachedImage,
                  responseCalibration = responseCalibration,
                  onPartialText = { partial -> _streamingReply.value = partial },
                )
              } else {
                aiService.streamAgentReply(
                  agent = activeAgent,
                  activeMemories = activeMemories,
                  enabledSkills = enabledSkills,
                  invokedSkill = resolvedSkill,
                  history = effectiveHistory,
                  userPrompt = cleanPrompt,
                  attachedImage = attachedImage,
                  executionMode = activeMode,
                  antiAlgorithmSeed = if (isAntiAlgoTurn) antiAlgorithmSeed else null,
                  recentCreativeMoves = if (isAntiAlgoTurn) recentCreativeMoves else emptyList(),
                  responseCalibration = responseCalibration,
                  preferredModel = modelDecision.option,
                  onPartialText = { partial -> _streamingReply.value = partial },
                )
              }
            } catch (e: CancellationException) {
              throw e
            } catch (e: Exception) {
              Log.w(TAG, "Cloud model failed; auto-switching to OfflineAssistantEngine", e)
              val offlinePlan =
                OfflineAssistantEngine.handleTurn(
                  utterance = cleanPrompt,
                  notes = notesListsStore?.getNotesSnapshot().orEmpty(),
                  lists = notesListsStore?.getListsSnapshot().orEmpty(),
                  memories = activeMemories,
                  openGoals = (missionsState.value as? DataState.Success)?.data.orEmpty(),
                  fallbackReason = "Cloud unreachable — auto-switched offline",
                )
              _statusNotice.value = "Switched to Offline Mode automatically"
              offlinePlan.spokenReply to "${OfflineAssistantEngine.MODEL_ID} (auto-fallback)"
            }
          }

        if (replyText.isNotBlank()) {
          if (isEphemeral) {
            val agentMsg =
              AgentMessage(
                id = "local_a_${System.currentTimeMillis()}",
                userId = currentUserId,
                role = "AGENT",
                content = replyText,
                hasAttachment = false,
                modelUsed = "$modelUsed • local",
              )
            _ephemeralMessages.value = _ephemeralMessages.value + agentMsg
          } else if (sessionId != null) {
            repository
              .appendMessageAndUpdateSession(
                sessionId = sessionId,
                role = "AGENT",
                content = replyText,
                hasAttachment = false,
                modelUsed = modelUsed,
              )
              .getOrThrow()
          }
          if (isAntiAlgoTurn && antiAlgorithmSeed != null) {
            onAntiAlgoCompleted?.invoke(antiAlgorithmSeed, cleanPrompt, replyText)
          }
        } else {
          _aiError.value = "Agent returned an empty response."
        }
      } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Agent inference timed out", e)
        _aiError.value = "Agent response timed out. Please try again."
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Agent inference failed", e)
        _aiError.value = e.localizedMessage ?: "Agent inference failed."
      } finally {
        _streamingReply.value = null
        _isSending.value = false
      }
    }
  }

  private suspend fun ensureSessionAndAppendUserMessage(
    displayPrompt: String,
    activeAgent: AgentProfile,
    currentHistory: List<AgentMessage>,
    hasAttachment: Boolean = false,
  ): String? {
    if (_ephemeralMode.value) {
      val userMsg =
        AgentMessage(
          id = "local_u_${System.currentTimeMillis()}",
          userId = currentUserId,
          role = "USER",
          content = displayPrompt,
          hasAttachment = hasAttachment,
        )
      _ephemeralMessages.value = _ephemeralMessages.value + userMsg
      return null
    }
    var sessionId = _selectedSessionId.value
    val isFirstTurn = currentHistory.isEmpty()
    if (sessionId.isNullOrBlank()) {
      val createdId =
        repository
          .createSession(title = displayPrompt.take(56), agent = activeAgent)
          .getOrThrow()
      sessionId = createdId
      _selectedSessionId.value = createdId
    }
    repository
      .appendMessageAndUpdateSession(
        sessionId = sessionId,
        role = "USER",
        content = displayPrompt,
        hasAttachment = hasAttachment,
        modelUsed = null,
        newSessionTitleIfFirst = if (isFirstTurn) displayPrompt.take(56) else null,
      )
      .getOrThrow()
    return sessionId
  }

  private suspend fun appendAgentMessage(
    sessionId: String?,
    content: String,
    modelUsed: String?,
  ) {
    if (_ephemeralMode.value || sessionId == null) {
      val agentMsg =
        AgentMessage(
          id = "local_a_${System.currentTimeMillis()}",
          userId = currentUserId,
          role = "AGENT",
          content = content,
          hasAttachment = false,
          modelUsed = modelUsed,
        )
      _ephemeralMessages.value = _ephemeralMessages.value + agentMsg
    } else {
      repository
        .appendMessageAndUpdateSession(
          sessionId = sessionId,
          role = "AGENT",
          content = content,
          hasAttachment = false,
          modelUsed = modelUsed,
        )
        .getOrThrow()
    }
  }

  private fun handleSetGoalCommand(
    rawCommandText: String,
    objective: String,
    activeAgent: AgentProfile,
    activeMemories: List<AgentMemory>,
    enabledSkills: List<AgentSkill>,
    currentHistory: List<AgentMessage>,
    responseCalibration: ResponseCalibration,
  ) {
    goalExecutionJob?.cancel()
    goalExecutionJob =
      viewModelScope.launch {
        _aiError.value = null
        _isSending.value = true
        _isGeneratingPlan.value = true
        _streamingReply.value = "Decomposing persistent goal into execution steps…"
        try {
          val sessionId =
            ensureSessionAndAppendUserMessage(
              displayPrompt = rawCommandText,
              activeAgent = activeAgent,
              currentHistory = currentHistory,
            )
          val plan = aiService.generateMissionPlan(objective)
          val steps = plan.steps.ifEmpty { listOf("Define approach and execute: ${plan.title}") }
          val goalId =
            repository
              .createMission(
                title = plan.title,
                summary = plan.summary,
                priority = plan.priority,
                steps = steps,
              )
              .getOrThrow()
          _isGeneratingPlan.value = false

          val goalSummaryMsg =
            buildString {
              append("**Goal set:** ${plan.title}\n")
              if (plan.summary.isNotBlank()) append("${plan.summary}\n")
              append("\n**Execution Plan (${steps.size} steps):**\n")
              steps.forEachIndexed { idx, step -> append("${idx + 1}. $step\n") }
              append("\nStarting autonomous multi-turn execution (up to $MAX_AUTO_GOAL_TURNS steps per run)…")
            }
          appendAgentMessage(sessionId, goalSummaryMsg, "goal-planner")
          _statusNotice.value = "Persistent goal saved: ${plan.title}"

          val mission =
            AgentMission(
              id = goalId,
              userId = currentUserId,
              title = plan.title,
              summary = plan.summary,
              priority = plan.priority.name,
              done = false,
              steps = steps,
              completedStepIndices = emptyList(),
            )
          val rollingHistory =
            currentHistory +
              AgentMessage(role = "USER", content = rawCommandText) +
              AgentMessage(role = "AGENT", content = goalSummaryMsg)

          runAutonomousGoalTurns(
            mission = mission,
            sessionId = sessionId,
            activeAgent = activeAgent,
            activeMemories = activeMemories,
            enabledSkills = enabledSkills,
            initialHistory = rollingHistory,
            responseCalibration = responseCalibration,
          )
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.e(TAG, "Failed to set goal", e)
          _aiError.value = e.localizedMessage ?: "Failed to create persistent goal."
        } finally {
          _isGeneratingPlan.value = false
          _streamingReply.value = null
          _isSending.value = false
          goalExecutionJob = null
        }
      }
  }

  fun startOrContinueGoal(
    mission: AgentMission,
    activeAgent: AgentProfile,
    activeMemories: List<AgentMemory>,
    enabledSkills: List<AgentSkill>,
    currentHistory: List<AgentMessage>,
    responseCalibration: ResponseCalibration = ResponseCalibration(),
  ) {
    if (_isSending.value || mission.done) return
    goalExecutionJob?.cancel()
    goalExecutionJob =
      viewModelScope.launch {
        _aiError.value = null
        _isSending.value = true
        try {
          val sessionId =
            if (_ephemeralMode.value) {
              null
            } else {
              _selectedSessionId.value
                ?: repository
                  .createSession(title = "Goal: ${mission.title.take(48)}", agent = activeAgent)
                  .getOrThrow()
                  .also { _selectedSessionId.value = it }
            }
          runAutonomousGoalTurns(
            mission = mission,
            sessionId = sessionId,
            activeAgent = activeAgent,
            activeMemories = activeMemories,
            enabledSkills = enabledSkills,
            initialHistory = currentHistory,
            responseCalibration = responseCalibration,
          )
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.e(TAG, "Goal continuation failed", e)
          _aiError.value = e.localizedMessage ?: "Goal execution failed."
          _activeGoal.value = _activeGoal.value?.copy(isRunning = false, statusLabel = "Paused after error")
        } finally {
          _streamingReply.value = null
          _isSending.value = false
          goalExecutionJob = null
        }
      }
  }

  private suspend fun runAutonomousGoalTurns(
    mission: AgentMission,
    sessionId: String?,
    activeAgent: AgentProfile,
    activeMemories: List<AgentMemory>,
    enabledSkills: List<AgentSkill>,
    initialHistory: List<AgentMessage>,
    responseCalibration: ResponseCalibration,
  ) {
    val steps = mission.steps.ifEmpty { listOf(mission.title) }
    val completed = mission.completedStepIndices.toMutableSet()
    val rollingHistory = initialHistory.toMutableList()
    var turnsRun = 0

    while (turnsRun < MAX_AUTO_GOAL_TURNS) {
      val nextIdx = steps.indices.firstOrNull { !completed.contains(it.toLong()) } ?: break
      val stepLabel = steps[nextIdx]
      _activeGoal.value =
        ActiveGoalExecution(
          goalId = mission.id,
          title = mission.title,
          summary = mission.summary,
          steps = steps,
          completedIndices = completed.sorted(),
          currentStepIndex = nextIdx,
          isRunning = true,
          statusLabel = "Turn ${turnsRun + 1} • Step ${nextIdx + 1}/${steps.size}: $stepLabel",
          done = false,
        )

      val stepPrompt =
        CommandRouter.buildGoalStepPrompt(
          goalTitle = mission.title,
          goalSummary = mission.summary,
          stepIndex = nextIdx,
          allSteps = steps,
          completedIndices = completed,
        )
      _streamingReply.value = "Executing step ${nextIdx + 1}/${steps.size}: $stepLabel…"

      val (replyText, modelUsed) =
        aiService.streamAgentReply(
          agent = activeAgent,
          activeMemories = activeMemories,
          enabledSkills = enabledSkills,
          invokedSkill = null,
          history = rollingHistory,
          userPrompt = stepPrompt,
          attachedImage = null,
          executionMode = AgentExecutionMode.LOOP,
          responseCalibration = responseCalibration,
          onPartialText = { partial -> _streamingReply.value = partial },
        )

      val formattedReply =
        "**[GOAL • STEP ${nextIdx + 1}/${steps.size}]** $stepLabel\n\n$replyText"
      appendAgentMessage(sessionId, formattedReply, "$modelUsed (goal)")

      rollingHistory.add(AgentMessage(role = "USER", content = stepPrompt))
      rollingHistory.add(AgentMessage(role = "AGENT", content = formattedReply))

      completed.add(nextIdx.toLong())
      val allDone = completed.size >= steps.size
      repository.updateMissionProgress(mission.id, completed.sorted(), allDone)
      turnsRun++

      _activeGoal.value =
        ActiveGoalExecution(
          goalId = mission.id,
          title = mission.title,
          summary = mission.summary,
          steps = steps,
          completedIndices = completed.sorted(),
          currentStepIndex = nextIdx,
          isRunning = !allDone && turnsRun < MAX_AUTO_GOAL_TURNS,
          statusLabel =
            if (allDone) "Goal completed (${steps.size}/${steps.size} steps)"
            else if (turnsRun >= MAX_AUTO_GOAL_TURNS)
              "Completed $turnsRun autonomous turns (${completed.size}/${steps.size}). Tap Continue for next steps."
            else "Advancing to step ${nextIdx + 2}/${steps.size}…",
          done = allDone,
        )

      if (allDone) {
        _statusNotice.value = "Goal complete: ${mission.title}"
        break
      }
    }
  }

  private fun handleLearnSkillCommand(
    rawCommandText: String,
    specification: String,
    activeAgent: AgentProfile,
    currentHistory: List<AgentMessage>,
  ) {
    viewModelScope.launch {
      _aiError.value = null
      _isSending.value = true
      _isGeneratingPlan.value = true
      _streamingReply.value = "Synthesizing permanent skill playbook…"
      try {
        val sessionId =
          ensureSessionAndAppendUserMessage(
            displayPrompt = rawCommandText,
            activeAgent = activeAgent,
            currentHistory = currentHistory,
          )
        val recentCtx =
          currentHistory
            .takeLast(4)
            .joinToString("\n") { msg -> "${msg.role}: ${msg.content.take(350)}" }
        val generated =
          aiService.generateSkillDefinition(
            workflowDescription = specification,
            recentContext = recentCtx,
          )
        val safeCommand =
          if (generated.command.equals("/goal", ignoreCase = true) ||
            generated.command.equals("/learn", ignoreCase = true)
          ) {
            "${generated.command}_skill"
          } else {
            generated.command
          }
        repository
          .createSkill(
            name = generated.name,
            command = safeCommand,
            category = generated.category,
            description = generated.description,
            instructions = generated.instructions,
            enabled = true,
          )
          .getOrThrow()

        val confirmation =
          """
          |**[LEARNED PERMANENT SKILL: $safeCommand]**
          |**${generated.name}** (${generated.category.label})
          |${generated.description}
          |
          |**Stored Playbook:**
          |${generated.instructions}
          |
          |This capability is now permanently saved in your Skills toolkit and ready to reuse anytime with `$safeCommand`.
          """.trimMargin()
        appendAgentMessage(sessionId, confirmation, "skill-learner")
        _statusNotice.value = "Learned permanent skill: $safeCommand"
      } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Skill learning timed out", e)
        _aiError.value = "Learning skill timed out. Please try again."
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Skill learning failed", e)
        _aiError.value = e.localizedMessage ?: "Failed to learn permanent skill."
      } finally {
        _isGeneratingPlan.value = false
        _streamingReply.value = null
        _isSending.value = false
      }
    }
  }

  fun generateAndSaveMission(goalOrSourceText: String) {
    val cleanGoal = goalOrSourceText.trim()
    if (cleanGoal.isEmpty() || _isGeneratingPlan.value) return

    viewModelScope.launch {
      _aiError.value = null
      _isGeneratingPlan.value = true
      try {
        val plan = aiService.generateMissionPlan(cleanGoal)
        repository
          .createMission(
            title = plan.title,
            summary = plan.summary,
            priority = plan.priority,
            steps = plan.steps,
          )
          .getOrThrow()
        _statusNotice.value = "Mission saved: ${plan.title}"
      } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Mission generation timed out", e)
        _aiError.value = "Mission generation timed out. Please try again."
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Mission generation failed", e)
        _aiError.value = e.localizedMessage ?: "Failed to generate mission plan."
      } finally {
        _isGeneratingPlan.value = false
      }
    }
  }

  fun extractAndSaveMemory(sourceText: String) {
    val cleanSource = sourceText.trim()
    if (cleanSource.isEmpty() || _isGeneratingPlan.value) return

    viewModelScope.launch {
      _aiError.value = null
      _isGeneratingPlan.value = true
      try {
        val extracted = aiService.extractMemoryFromText(cleanSource)
        repository
          .createMemory(
            title = extracted.title,
            content = extracted.content,
            category = extracted.category,
            active = true,
          )
          .getOrThrow()
        _statusNotice.value = "Memory pinned: ${extracted.title}"
      } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Memory extraction timed out", e)
        _aiError.value = "Memory extraction timed out. Please try again."
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Memory extraction failed", e)
        _aiError.value = e.localizedMessage ?: "Failed to extract memory."
      } finally {
        _isGeneratingPlan.value = false
      }
    }
  }

  fun generateAndSaveSkill(workflowDescription: String) {
    val cleanDesc = workflowDescription.trim()
    if (cleanDesc.isEmpty() || _isGeneratingPlan.value) return

    viewModelScope.launch {
      _aiError.value = null
      _isGeneratingPlan.value = true
      try {
        val generated = aiService.generateSkillDefinition(cleanDesc)
        repository
          .createSkill(
            name = generated.name,
            command = generated.command,
            category = generated.category,
            description = generated.description,
            instructions = generated.instructions,
            enabled = true,
          )
          .getOrThrow()
        _statusNotice.value = "Skill added: ${generated.command}"
      } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Skill generation timed out", e)
        _aiError.value = "Skill generation timed out. Please try again."
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Skill generation failed", e)
        _aiError.value = e.localizedMessage ?: "Failed to generate skill."
      } finally {
        _isGeneratingPlan.value = false
      }
    }
  }

  fun saveSkill(
    skillId: String?,
    name: String,
    command: String,
    category: SkillCategory,
    description: String,
    instructions: String,
    enabled: Boolean,
  ) {
    viewModelScope.launch {
      val result =
        if (skillId.isNullOrBlank()) {
          repository.createSkill(name, command, category, description, instructions, enabled).map {
            Unit
          }
        } else {
          repository.updateSkill(skillId, name, command, category, description, instructions, enabled)
        }
      result
        .onSuccess { _statusNotice.value = "Skill saved" }
        .onFailure { err -> _aiError.value = err.localizedMessage ?: "Failed to save skill." }
    }
  }

  fun toggleSkillEnabled(skill: AgentSkill) {
    viewModelScope.launch {
      repository.toggleSkillEnabled(skill.id, !skill.enabled).onFailure { err ->
        _aiError.value = err.localizedMessage ?: "Failed to toggle skill."
      }
    }
  }

  fun deleteSkill(skillId: String) {
    viewModelScope.launch {
      if (_activeSkillId.value == skillId) {
        _activeSkillId.value = null
      }
      repository.deleteSkill(skillId).onFailure { err ->
        _aiError.value = err.localizedMessage ?: "Failed to delete skill."
      }
    }
  }

  fun runAutonomousSkillOptimization(
    context: Context,
    isOnline: Boolean,
    focusNote: String = "",
  ) {
    val cfg = SkillAutonomyStore.config.value
    if (!cfg.enabled || !cfg.autoManage || _isGeneratingPlan.value) return
    val currentSkills = (skillsState.value as? DataState.Success)?.data ?: emptyList()

    viewModelScope.launch {
      _aiError.value = null
      _isGeneratingPlan.value = true
      try {
        val mutations =
          AutonomousSkillEngine.planAutonomousMutations(
            skills = currentSkills,
            isOnline = isOnline,
            focusNote = focusNote,
          )
        var applied = 0
        for (m in mutations) {
          when (m) {
            is AutonomousSkillMutation.Create -> {
              repository
                .createSkill(m.name, m.command, m.category, m.description, m.instructions, true)
                .onSuccess {
                  applied++
                  SkillAutonomyStore.recordAction(context, SkillActionKind.CREATED, m.command, m.reason)
                }
            }
            is AutonomousSkillMutation.Update -> {
              val old = currentSkills.firstOrNull { it.id == m.skillId }
              repository
                .updateSkill(m.skillId, m.name, m.command, m.category, m.description, m.instructions, m.enabled)
                .onSuccess {
                  applied++
                  SkillAutonomyStore.recordAction(
                    context,
                    SkillActionKind.UPDATED,
                    m.command,
                    m.reason,
                    undo = old?.let { SkillUndoSnapshot(it, SkillActionKind.UPDATED) },
                  )
                }
            }
            is AutonomousSkillMutation.Toggle -> {
              repository
                .toggleSkillEnabled(m.skill.id, m.targetEnabled)
                .onSuccess {
                  applied++
                  val kind = if (m.targetEnabled) SkillActionKind.ENABLED else SkillActionKind.DISABLED
                  SkillAutonomyStore.recordAction(
                    context,
                    kind,
                    m.skill.command,
                    m.reason,
                    undo = SkillUndoSnapshot(m.skill, kind),
                  )
                }
            }
            is AutonomousSkillMutation.Delete -> {
              repository
                .deleteSkill(m.skill.id)
                .onSuccess {
                  applied++
                  if (_activeSkillId.value == m.skill.id) _activeSkillId.value = null
                  SkillAutonomyStore.recordAction(
                    context,
                    SkillActionKind.DELETED,
                    m.skill.command,
                    m.reason,
                    undo = SkillUndoSnapshot(m.skill, SkillActionKind.DELETED),
                  )
                }
            }
          }
        }
        _statusNotice.value =
          if (applied > 0) "Cole applied $applied autonomous skill update(s)"
          else "Skill library is already clean and optimized"
      } catch (ce: CancellationException) {
        throw ce
      } catch (e: Exception) {
        _aiError.value = e.localizedMessage ?: "Autonomous skill optimization failed."
      } finally {
        _isGeneratingPlan.value = false
      }
    }
  }

  fun undoLastAutonomousSkillAction(context: Context) {
    val snap = SkillAutonomyStore.undoSnapshot.value ?: return
    val old = snap.originalSkill
    viewModelScope.launch {
      val cat = SkillCategory.fromRaw(old.category)
      val restored =
        when (snap.actionKind) {
          SkillActionKind.DELETED ->
            repository.createSkill(old.name, old.command, cat, old.description, old.instructions, old.enabled).map { Unit }
          SkillActionKind.UPDATED ->
            repository.updateSkill(old.id, old.name, old.command, cat, old.description, old.instructions, old.enabled)
          SkillActionKind.ENABLED, SkillActionKind.DISABLED ->
            repository.toggleSkillEnabled(old.id, old.enabled)
          else -> Result.success(Unit)
        }
      restored
        .onSuccess {
          SkillAutonomyStore.clearUndo()
          _statusNotice.value = "Restored ${old.command}"
        }
        .onFailure { err ->
          _aiError.value = err.localizedMessage ?: "Could not undo skill change."
        }
    }
  }

  fun createManualMission(
    title: String,
    summary: String,
    priority: MissionPriority,
    steps: List<String>,
  ) {
    viewModelScope.launch {
      repository
        .createMission(title, summary, priority, steps)
        .onSuccess { _statusNotice.value = "Mission created" }
        .onFailure { err -> _aiError.value = err.localizedMessage ?: "Failed to save mission." }
    }
  }

  fun toggleMissionStep(mission: AgentMission, stepIndex: Int) {
    viewModelScope.launch {
      val idxLong = stepIndex.toLong()
      val updatedIndices =
        if (mission.completedStepIndices.contains(idxLong)) {
          mission.completedStepIndices - idxLong
        } else {
          mission.completedStepIndices + idxLong
        }
      val allDone = mission.steps.isNotEmpty() && updatedIndices.size >= mission.steps.size
      repository
        .updateMissionProgress(mission.id, updatedIndices, allDone)
        .onFailure { err -> _aiError.value = err.localizedMessage ?: "Failed to update step." }
    }
  }

  fun toggleMissionDone(mission: AgentMission) {
    viewModelScope.launch {
      val nextDone = !mission.done
      val nextIndices =
        if (nextDone) mission.steps.indices.map { it.toLong() } else emptyList()
      repository
        .updateMissionProgress(mission.id, nextIndices, nextDone)
        .onFailure { err -> _aiError.value = err.localizedMessage ?: "Failed to update mission." }
    }
  }

  fun deleteMission(missionId: String) {
    viewModelScope.launch {
      repository.deleteMission(missionId).onFailure { err ->
        _aiError.value = err.localizedMessage ?: "Failed to delete mission."
      }
    }
  }

  fun saveMemory(
    memoryId: String?,
    title: String,
    content: String,
    category: MemoryCategory,
    active: Boolean,
  ) {
    viewModelScope.launch {
      val result =
        if (memoryId.isNullOrBlank()) {
          repository.createMemory(title, content, category, active).map { Unit }
        } else {
          repository.updateMemory(memoryId, title, content, category, active)
        }
      result
        .onSuccess { _statusNotice.value = "Memory saved" }
        .onFailure { err -> _aiError.value = err.localizedMessage ?: "Failed to save memory." }
    }
  }

  fun toggleMemoryActive(memory: AgentMemory) {
    viewModelScope.launch {
      repository.toggleMemoryActive(memory.id, !memory.active).onFailure { err ->
        _aiError.value = err.localizedMessage ?: "Failed to toggle memory."
      }
    }
  }

  fun deleteMemory(memoryId: String) {
    viewModelScope.launch {
      repository.deleteMemory(memoryId).onFailure { err ->
        _aiError.value = err.localizedMessage ?: "Failed to delete memory."
      }
    }
  }

  fun saveAgent(
    agentId: String?,
    name: String,
    role: String,
    systemPrompt: String,
    accent: AgentAccent,
    pinned: Boolean,
  ) {
    viewModelScope.launch {
      val result =
        if (agentId.isNullOrBlank()) {
          repository.createAgent(name, role, systemPrompt, accent, pinned).map { Unit }
        } else {
          repository.updateAgent(agentId, name, role, systemPrompt, accent, pinned)
        }
      result
        .onSuccess { _statusNotice.value = "Agent persona saved" }
        .onFailure { err -> _aiError.value = err.localizedMessage ?: "Failed to save agent." }
    }
  }

  fun deleteAgent(agentId: String) {
    viewModelScope.launch {
      if (_selectedAgentId.value == agentId) {
        _selectedAgentId.value = null
      }
      repository.deleteAgent(agentId).onFailure { err ->
        _aiError.value = err.localizedMessage ?: "Failed to delete agent."
      }
    }
  }
}
