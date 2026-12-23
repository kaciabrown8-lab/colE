package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.voice.ColeBackgroundService
import com.example.R
import com.example.actions.ApprovalStatus
import com.example.actions.BackgroundApprovalManager
import com.example.actions.DeviceActionExecutor
import com.example.actions.DeviceController
import com.example.actions.PendingApprovalStore
import com.example.actions.WakePhraseDetector
import com.example.ai.AgentAiService
import com.example.ai.AntiAlgorithmEngine
import com.example.ai.BrainPreferences
import com.example.ai.ModelOption
import com.example.ai.SkillAutonomyStore
import com.example.audio.LiveVoiceController
import com.example.audio.VoiceReaderController
import com.example.audio.VoiceStudioStore
import com.example.core.ConnectivityMonitor
import com.example.auth.onGoogleSignInClicked
import com.example.auth.signOut
import com.example.data.AgentMission
import com.example.data.AgentProfile
import com.example.data.AgentRepository
import com.example.data.LocalWorkspaceStore
import com.example.proactive.AppThemeMode
import com.example.proactive.ProactivePreferences
import com.example.ui.theme.AuraBrightBlue
import com.example.ui.theme.AuraCyanBright
import com.example.ui.theme.AuraElectricBlue
import com.example.ui.theme.AuraGlassBorder
import com.example.ui.theme.AuraViolet
import com.example.ui.theme.LocalIsDarkTheme
import com.example.viewmodel.AgentViewModel
import com.example.viewmodel.DataState
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

private enum class AuraTab(
  val labelRes: Int,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
) {
  HOME(R.string.tab_console, Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
  COMMANDS(R.string.tab_commands, Icons.Rounded.Bolt, Icons.Outlined.Bolt, "nav_commands"),
  HISTORY(R.string.tab_history, Icons.Rounded.History, Icons.Outlined.History, "nav_history"),
  SETTINGS(R.string.tab_settings, Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings"),
}

private enum class CommandsSubTab { SKILLS, GOALS, DEVICE }
private enum class SettingsSubTab { AGENTS, VOICE, SWARM, MEMORY }

@Composable
fun RelayAppShell(
  currentUserId: String,
  userDisplayName: String?,
  userEmail: String?,
  isLocalOnly: Boolean = false,
  sharedIncomingText: String? = null,
  onConsumeSharedText: () -> Unit = {},
  launchLiveVoice: Boolean = false,
  onConsumeLaunchLiveVoice: () -> Unit = {},
  themeMode: AppThemeMode = AppThemeMode.DARK,
  onChangeThemeMode: (AppThemeMode) -> Unit = {},
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }
  val voiceReader = remember(context) { VoiceReaderController(context) }
  val readerState by voiceReader.state.collectAsStateWithLifecycle()
  val localStore = remember(context) { LocalWorkspaceStore(context) }
  val connectivityMonitor = remember(context) { ConnectivityMonitor(context) }
  val isOnline by connectivityMonitor.isOnline.collectAsStateWithLifecycle()

  DisposableEffect(voiceReader) {
    onDispose { voiceReader.release() }
  }
  DisposableEffect(connectivityMonitor) {
    onDispose { connectivityMonitor.release() }
  }

  var globalModelOption by remember {
    mutableStateOf(ModelOption.fromRaw(ProactivePreferences.getGlobalModelOption(context)))
  }
  var agentModelOverrides by remember {
    mutableStateOf(
      ProactivePreferences.loadAllAgentModelOverrides(context).mapValues { ModelOption.fromRaw(it.value) }
    )
  }
  var voiceProfiles by remember { mutableStateOf(VoiceStudioStore.loadProfiles(context)) }
  var defaultVoiceProfileId by remember { mutableStateOf(VoiceStudioStore.getDefaultProfileId(context)) }
  var ttsServerConfig by remember { mutableStateOf(VoiceStudioStore.loadServerConfig(context)) }
  var aiVoiceVolume by remember { mutableStateOf(ProactivePreferences.getAiVoiceVolume(context)) }
  var isAiVoiceMuted by remember { mutableStateOf(ProactivePreferences.isAiVoiceMuted(context)) }
  var handsFreeAlwaysListen by remember {
    mutableStateOf(ProactivePreferences.isHandsFreeAlwaysListenEnabled(context))
  }
  var autoContinueVoice by remember {
    mutableStateOf(ProactivePreferences.isAutoContinueVoiceEnabled(context))
  }
  var preferOfflineRecognition by remember {
    mutableStateOf(ProactivePreferences.isPreferOfflineRecognitionEnabled(context))
  }
  var backgroundSpokenReply by remember {
    mutableStateOf(ProactivePreferences.isBackgroundSpokenReplyEnabled(context))
  }
  var customWakeWord by remember {
    mutableStateOf(ProactivePreferences.getCustomWakeWord(context))
  }
  var isAppInForeground by remember { mutableStateOf(true) }
  var awaitingWakeCommand by remember { mutableStateOf(false) }
  var isVoiceTestActive by remember { mutableStateOf(false) }
  val installedVoices by voiceReader.installedVoices.collectAsStateWithLifecycle()
  val allApprovalRequests by PendingApprovalStore.requests.collectAsStateWithLifecycle()
  val pendingApprovals = remember(allApprovalRequests) { allApprovalRequests.filter { it.status == ApprovalStatus.PENDING } }

  val handleAiVolumeChange: (Float) -> Unit = { next ->
    val clamped = next.coerceIn(0f, 1f)
    val muted = clamped <= 0.001f
    aiVoiceVolume = clamped
    isAiVoiceMuted = muted
    ProactivePreferences.setAiVoiceVolume(context, clamped)
    ProactivePreferences.setAiVoiceMuted(context, muted)
    voiceReader.setVoiceVolume(clamped)
  }
  val handleToggleAiMute: () -> Unit = {
    val nextMuted = !isAiVoiceMuted
    isAiVoiceMuted = nextMuted
    ProactivePreferences.setAiVoiceMuted(context, nextMuted)
    voiceReader.setVoiceMuted(nextMuted)
  }

  LaunchedEffect(Unit) {
    BrainPreferences.load(context)
    SkillAutonomyStore.load(context)
    PendingApprovalStore.ensureLoaded(context)
    voiceReader.setVoiceVolume(aiVoiceVolume)
    voiceReader.setVoiceMuted(isAiVoiceMuted)
  }

  LaunchedEffect(voiceProfiles, defaultVoiceProfileId, ttsServerConfig) {
    val activeProfile =
      voiceProfiles.firstOrNull { it.id == defaultVoiceProfileId } ?: voiceProfiles.first()
    voiceReader.setDefaultProfile(activeProfile)
    voiceReader.setServerConfig(ttsServerConfig)
  }

  var accessReaderMode by remember {
    mutableStateOf(ProactivePreferences.isAccessReaderModeEnabled(context))
  }
  var responseCalibration by remember {
    mutableStateOf(ProactivePreferences.loadResponseCalibration(context))
  }
  var capturedEnvironmentNote by remember { mutableStateOf("") }
  var activeCreativeSeed by remember {
    mutableStateOf(AntiAlgorithmEngine.rollAndRememberSeed(context))
  }
  var creativeMoves by remember {
    mutableStateOf(AntiAlgorithmEngine.loadMoveHistory(context))
  }
  var showLiveOverlay by remember { mutableStateOf(false) }
  var showNotesSheet by remember { mutableStateOf(false) }
  var commandsSubTab by remember { mutableStateOf(CommandsSubTab.SKILLS) }
  var settingsSubTab by remember { mutableStateOf(SettingsSubTab.AGENTS) }

  val viewModel: AgentViewModel =
    viewModel(
      key = currentUserId,
      factory =
        viewModelFactory {
          initializer {
            val app =
              checkNotNull(this[APPLICATION_KEY]) {
                "APPLICATION_KEY missing from CreationExtras"
              }
            val repository =
              if (isLocalOnly) {
                AgentRepository(db = null, localStore = localStore)
              } else {
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                AgentRepository(db = db)
              }
            AgentViewModel(
              repository = repository,
              aiService = AgentAiService(),
              currentUserId = currentUserId,
              notesListsStore = localStore,
            )
          }
        },
    )

  val agentsState by viewModel.agentsState.collectAsStateWithLifecycle()
  val sessionsState by viewModel.sessionsState.collectAsStateWithLifecycle()
  val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
  val missionsState by viewModel.missionsState.collectAsStateWithLifecycle()
  val memoriesState by viewModel.memoriesState.collectAsStateWithLifecycle()
  val skillsState by viewModel.skillsState.collectAsStateWithLifecycle()
  val briefingsState by viewModel.briefingsState.collectAsStateWithLifecycle()

  val selectedAgentId by viewModel.selectedAgentId.collectAsStateWithLifecycle()
  val selectedSessionId by viewModel.selectedSessionId.collectAsStateWithLifecycle()
  val activeSkillId by viewModel.activeSkillId.collectAsStateWithLifecycle()
  val executionMode by viewModel.executionMode.collectAsStateWithLifecycle()
  val swarmTopology by viewModel.swarmTopology.collectAsStateWithLifecycle()
  val ephemeralMode by viewModel.ephemeralMode.collectAsStateWithLifecycle()
  val ephemeralMessages by viewModel.ephemeralMessages.collectAsStateWithLifecycle()
  val streamingReply by viewModel.streamingReply.collectAsStateWithLifecycle()
  val isSending by viewModel.isSending.collectAsStateWithLifecycle()
  val isGeneratingPlan by viewModel.isGeneratingPlan.collectAsStateWithLifecycle()
  val isGeneratingBriefing by viewModel.isGeneratingBriefing.collectAsStateWithLifecycle()
  val aiError by viewModel.aiError.collectAsStateWithLifecycle()
  val statusNotice by viewModel.statusNotice.collectAsStateWithLifecycle()
  val activeGoal by viewModel.activeGoal.collectAsStateWithLifecycle()
  val notes by viewModel.notesState.collectAsStateWithLifecycle()
  val lists by viewModel.listsState.collectAsStateWithLifecycle()
  val lastExecutedActions by viewModel.lastExecutedActions.collectAsStateWithLifecycle()
  val lastVoiceReply by viewModel.lastVoiceReply.collectAsStateWithLifecycle()
  val lastVoiceTranscript by viewModel.lastVoiceTranscript.collectAsStateWithLifecycle()
  val isLiveTurnRunning by viewModel.isLiveTurnRunning.collectAsStateWithLifecycle()

  var currentTab by remember { mutableStateOf(AuraTab.HOME) }
  val snackbarHostState = remember { SnackbarHostState() }

  LaunchedEffect(statusNotice) {
    val msg = statusNotice
    if (!msg.isNullOrBlank()) {
      snackbarHostState.showSnackbar(msg)
      viewModel.clearStatusNotice()
    }
  }

  LaunchedEffect(sharedIncomingText) {
    if (!sharedIncomingText.isNullOrBlank()) {
      currentTab = AuraTab.HOME
      capturedEnvironmentNote = sharedIncomingText.take(600)
    }
  }

  if (currentTab != AuraTab.HOME) {
    BackHandler { currentTab = AuraTab.HOME }
  }

  val agents =
    when (val state = agentsState) {
      is DataState.Success -> state.data
      else -> emptyList()
    }
  val sessions =
    when (val state = sessionsState) {
      is DataState.Success -> state.data
      else -> emptyList()
    }
  val missions =
    when (val state = missionsState) {
      is DataState.Success -> state.data
      else -> emptyList()
    }
  val memories =
    when (val state = memoriesState) {
      is DataState.Success -> state.data
      else -> emptyList()
    }
  val activeMemories = remember(memories) { memories.filter { it.active } }
  val skills =
    when (val state = skillsState) {
      is DataState.Success -> state.data
      else -> emptyList()
    }
  val enabledSkills = remember(skills) { skills.filter { it.enabled } }
  val briefings =
    when (val state = briefingsState) {
      is DataState.Success -> state.data
      else -> emptyList()
    }

  val allLoaded =
    missionsState is DataState.Success &&
      memoriesState is DataState.Success &&
      sessionsState is DataState.Success &&
      skillsState is DataState.Success &&
      briefingsState is DataState.Success

  LaunchedEffect(allLoaded) {
    if (allLoaded) {
      viewModel.maybeRunAutoProactiveBriefing(
        autoEnabled = ProactivePreferences.isAutoBriefingEnabled(context),
        missions = missions,
        memories = memories,
        sessions = sessions,
        skills = skills,
        existingBriefings = briefings,
      )
    }
  }

  val activeAgentForVoice =
    remember(agents, selectedAgentId) {
      agents.firstOrNull { it.id == selectedAgentId }
        ?: agents.firstOrNull { it.pinned }
        ?: agents.firstOrNull()
        ?: AgentProfile(id = "hermes_core", name = "Cole", role = "Personal Companion")
    }

  val effectiveModelOption =
    remember(activeAgentForVoice.id, agentModelOverrides, globalModelOption) {
      agentModelOverrides[activeAgentForVoice.id] ?: globalModelOption
    }

  val latestAgentForVoice by rememberUpdatedState(activeAgentForVoice)
  val latestShowLiveOverlay by rememberUpdatedState(showLiveOverlay)
  val latestEphemeralMode by rememberUpdatedState(ephemeralMode)
  val latestEphemeralMessages by rememberUpdatedState(ephemeralMessages)
  val latestMessagesState by rememberUpdatedState(messagesState)
  val latestActiveMemories by rememberUpdatedState(activeMemories)
  val latestMissions by rememberUpdatedState(missions)
  val latestResponseCalibration by rememberUpdatedState(responseCalibration)
  val latestIsOnline by rememberUpdatedState(isOnline)
  val latestModelOption by rememberUpdatedState(effectiveModelOption)
  val latestCustomWakeWord by rememberUpdatedState(customWakeWord)
  val latestHandsFreeAlwaysListen by rememberUpdatedState(handsFreeAlwaysListen)
  val latestAutoContinueVoice by rememberUpdatedState(autoContinueVoice)
  val latestAwaitingWakeCommand by rememberUpdatedState(awaitingWakeCommand)

  val hasMicNow: () -> Boolean = {
    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
      PackageManager.PERMISSION_GRANTED
  }

  val liveVoiceController =
    remember(context) {
      LiveVoiceController(
        context = context,
        onFinalTranscript = { transcript ->
          val agent = latestAgentForVoice
          val wakeWord = latestCustomWakeWord
          val liveOpen = latestShowLiveOverlay
          val isStandbyMode = !liveOpen && latestHandsFreeAlwaysListen

          // Helper to run a full spoken conversational turn
          val dispatchTurn: (String, Boolean) -> Unit = { utterance, openLive ->
            if (openLive) showLiveOverlay = true
            awaitingWakeCommand = false
            val currentHist =
              if (latestEphemeralMode) latestEphemeralMessages
              else (latestMessagesState as? DataState.Success)?.data ?: emptyList()
            viewModel.runConversationalTurn(
              context = context,
              utterance = utterance,
              attachedImage = null,
              activeAgent = agent,
              activeMemories = latestActiveMemories,
              currentHistory = currentHist,
              openGoals = latestMissions,
              responseCalibration = latestResponseCalibration,
              isLiveVoice = openLive || liveOpen,
              isOnline = latestIsOnline,
              preferredModelOption = latestModelOption,
              onSpeakReply = { spoken ->
                if (openLive || latestShowLiveOverlay) {
                  voiceReader.readText(agent.name, spoken)
                }
              },
            )
          }

          if (isStandbyMode) {
            if (latestAwaitingWakeCommand) {
              if (WakePhraseDetector.matchesStandbyCommand(transcript)) {
                awaitingWakeCommand = false
                voiceReader.readText(agent.name, "Standing by.")
              } else {
                val cmd =
                  if (WakePhraseDetector.matchesWakeWord(transcript, wakeWord)) {
                    WakePhraseDetector.stripWakePrefix(transcript, wakeWord).ifBlank { transcript }
                  } else {
                    transcript
                  }
                dispatchTurn(cmd, true)
              }
            } else if (WakePhraseDetector.matchesWakeWord(transcript, wakeWord)) {
              val remainder = WakePhraseDetector.stripWakePrefix(transcript, wakeWord)
              if (remainder.length >= 2 && !WakePhraseDetector.matchesLiveTrigger(transcript, wakeWord)) {
                dispatchTurn(remainder, true)
              } else {
                showLiveOverlay = true
                awaitingWakeCommand = true
                voiceReader.readText(agent.name, "I'm listening.")
              }
            }
            // Ignore casual background chatter while in wake-word standby
            return@LiveVoiceController
          }

          // Active Live Voice hands-free conversation
          if (liveOpen && WakePhraseDetector.matchesStandbyCommand(transcript)) {
            awaitingWakeCommand = false
            voiceReader.readText(agent.name, "Standing by.")
            showLiveOverlay = false
            return@LiveVoiceController
          }

          val cleaned =
            if (WakePhraseDetector.matchesWakeWord(transcript, wakeWord)) {
              WakePhraseDetector.stripWakePrefix(transcript, wakeWord)
            } else {
              transcript
            }

          if (WakePhraseDetector.matchesLiveTrigger(transcript, wakeWord) || cleaned.isBlank()) {
            showLiveOverlay = true
            voiceReader.readText(agent.name, "I'm here. What's on your mind?")
          } else {
            dispatchTurn(cleaned, liveOpen)
          }
        },
        onPartialTranscript = { partial ->
          if (!latestShowLiveOverlay && latestHandsFreeAlwaysListen) {
            if (WakePhraseDetector.matchesWakeWord(partial, latestCustomWakeWord)) {
              awaitingWakeCommand = true
            }
          }
        },
      )
    }
  val liveVoiceState by liveVoiceController.state.collectAsStateWithLifecycle()

  // Sync offline preference with connectivity and user preference
  LaunchedEffect(preferOfflineRecognition, isOnline) {
    liveVoiceController.setPreferOffline(preferOfflineRecognition || !isOnline)
  }

  // Hand off microphone cleanly between background service and foreground app
  val lifecycleOwner = LocalLifecycleOwner.current
  DisposableEffect(lifecycleOwner, liveVoiceController) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> {
          isAppInForeground = true
          ColeBackgroundService.pauseForForeground(context)
          if (latestHandsFreeAlwaysListen && hasMicNow()) {
            liveVoiceController.setContinuousMode(true)
          }
        }
        Lifecycle.Event.ON_PAUSE -> {
          isAppInForeground = false
          liveVoiceController.setContinuousMode(false)
          if (ProactivePreferences.isBackgroundWakeEnabled(context)) {
            ColeBackgroundService.resumeAfterForeground(context)
          }
        }
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      liveVoiceController.release()
      if (ProactivePreferences.isBackgroundWakeEnabled(context)) {
        ColeBackgroundService.resumeAfterForeground(context)
      }
    }
  }

  // Auto-start hands-free listening as soon as permission is granted & toggle is ON (zero buttons!)
  LaunchedEffect(isAppInForeground, handsFreeAlwaysListen, showLiveOverlay, autoContinueVoice, isVoiceTestActive) {
    if (!isAppInForeground) return@LaunchedEffect
    if (isVoiceTestActive) {
      liveVoiceController.setContinuousMode(false)
      ColeBackgroundService.pauseForForeground(context)
      return@LaunchedEffect
    }
    val wantContinuous =
      (handsFreeAlwaysListen && hasMicNow()) || (showLiveOverlay && autoContinueVoice && hasMicNow())
    liveVoiceController.setContinuousMode(wantContinuous)
  }

  // Echo-free pause while Cole is speaking, thinking, or calibrating voice
  val isColeSpeaking = readerState.isActive && readerState.isPlaying
  LaunchedEffect(isColeSpeaking, isLiveTurnRunning, isVoiceTestActive) {
    if (isColeSpeaking || isLiveTurnRunning || isVoiceTestActive) {
      liveVoiceController.pauseForSpeech()
    } else {
      liveVoiceController.resumeAfterSpeech()
    }
  }

  val micPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        showLiveOverlay = true
        liveVoiceController.setContinuousMode(true)
      } else {
        scope.launch {
          snackbarHostState.showSnackbar("Microphone permission is needed for Live voice chat.")
        }
      }
    }

  val openLiveVoice: () -> Unit = {
    if (hasMicNow()) {
      showLiveOverlay = true
      liveVoiceController.setContinuousMode(autoContinueVoice || handsFreeAlwaysListen)
      liveVoiceController.startListening()
    } else {
      micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }
  }

  LaunchedEffect(launchLiveVoice) {
    if (launchLiveVoice) {
      currentTab = AuraTab.HOME
      openLiveVoice()
      onConsumeLaunchLiveVoice()
    }
  }

  val handleQuickControl: (QuickControlAction) -> Unit = { action ->
    val feedback =
      when (action) {
        QuickControlAction.SMART_HOME -> {
          if (DeviceActionExecutor.openGoogleHomeApp(context)) "Opened Google Home"
          else "Install Google Home app to control lights, Nest, and cameras."
        }
        QuickControlAction.SEARCH_WEB -> DeviceActionExecutor.searchWeb(context, "").detail
        QuickControlAction.PLAY_MUSIC -> DeviceActionExecutor.playMusic(context).detail
        QuickControlAction.PAUSE_MUSIC -> DeviceActionExecutor.pauseMusic(context).detail
        QuickControlAction.SET_VOLUME -> DeviceActionExecutor.openVolumePanel(context).detail
        QuickControlAction.CREATE_REMINDER ->
          DeviceActionExecutor.launchCalendarEvent(context, "Reminder", "", 60).detail
        QuickControlAction.SET_ALARM ->
          DeviceActionExecutor.launchAlarm(context, 7, 0, "Morning alarm").detail
        QuickControlAction.OPEN_NOTES_LISTS -> {
          showNotesSheet = true
          null
        }
      }
    if (feedback != null) {
      scope.launch { snackbarHostState.showSnackbar(feedback) }
    }
  }

  AuraAtmosphericBackground(showBottomWaves = currentTab == AuraTab.HOME) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
      val isWide = maxWidth >= 840.dp

      Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
          if (!isWide) {
            val isDarkNav = LocalIsDarkTheme.current
            Surface(
              color = if (isDarkNav) Color(0xD9070A20) else Color(0xF5FFFFFF),
              border = BorderStroke(1.dp, if (isDarkNav) AuraGlassBorder.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant),
            ) {
              NavigationBar(
                containerColor = Color.Transparent,
                tonalElevation = 0.dp,
              ) {
                AuraTab.entries.forEach { tab ->
                  val selected = currentTab == tab
                  NavigationBarItem(
                    selected = selected,
                    onClick = { currentTab = tab },
                    modifier = Modifier.testTag(tab.testTag),
                    colors =
                      NavigationBarItemDefaults.colors(
                        selectedIconColor = Color.White,
                        selectedTextColor = if (isDarkNav) AuraCyanBright else MaterialTheme.colorScheme.primary,
                        indicatorColor = if (isDarkNav) AuraElectricBlue.copy(alpha = 0.85f) else MaterialTheme.colorScheme.primary,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                      ),
                    icon = {
                      Icon(
                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                        contentDescription = stringResource(id = tab.labelRes),
                      )
                    },
                    label = { Text(stringResource(id = tab.labelRes)) },
                  )
                }
              }
            }
          }
        },
      ) { innerPadding ->
        Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
          // Left Glass Sidebar (wide screens / tablets / landscape)
          if (isWide) {
            AuraSidebar(
              agentName = activeAgentForVoice.name,
              currentTab = currentTab,
              userLabel =
                if (isLocalOnly) "Local • Free"
                else userDisplayName?.takeIf { it.isNotBlank() } ?: "Synced User",
              onSelectTab = { currentTab = it },
              onOpenSettings = { currentTab = AuraTab.SETTINGS },
            )
          }

          // Center Active Pane
          Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            when (currentTab) {
              AuraTab.HOME ->
                Column(modifier = Modifier.fillMaxSize()) {
                  val topPending = pendingApprovals.firstOrNull()
                  if (topPending != null) {
                    val isDarkBanner = LocalIsDarkTheme.current
                    Surface(
                      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).testTag("home_pending_approval_banner"),
                      shape = RoundedCornerShape(16.dp),
                      color = if (isDarkBanner) Color(0xD9111738) else MaterialTheme.colorScheme.surfaceContainerLow,
                      border = BorderStroke(1.dp, if (isDarkBanner) AuraCyanBright.copy(alpha = 0.65f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                    ) {
                      Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                      ) {
                        Icon(
                          imageVector = Icons.Rounded.VerifiedUser,
                          contentDescription = null,
                          tint = AuraCyanBright,
                          modifier = Modifier.size(20.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                          Text(
                            text = "${topPending.source}: ${topPending.title}" + if (pendingApprovals.size > 1) " (+${pendingApprovals.size - 1})" else "",
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                          )
                          Text(
                            text = topPending.detail,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                          )
                        }
                        Button(
                          onClick = {
                            val res = BackgroundApprovalManager.approve(context, topPending.id, postResultNotif = false)
                            scope.launch { snackbarHostState.showSnackbar("Approved: ${res.detail}") }
                          },
                          modifier = Modifier.minimumInteractiveComponentSize().testTag("home_approve_button"),
                        ) {
                          Icon(Icons.Rounded.Check, contentDescription = "Approve", modifier = Modifier.size(16.dp))
                        }
                        OutlinedButton(
                          onClick = {
                            BackgroundApprovalManager.deny(context, topPending.id)
                            scope.launch { snackbarHostState.showSnackbar("Denied: ${topPending.title}") }
                          },
                          modifier = Modifier.minimumInteractiveComponentSize().testTag("home_deny_button"),
                        ) {
                          Icon(Icons.Rounded.Close, contentDescription = "Deny", modifier = Modifier.size(16.dp))
                        }
                      }
                    }
                  }
                  Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    ConsoleScreen(
                  agents = agents,
                  sessions = sessions,
                  messagesState =
                    if (ephemeralMode) DataState.Success(ephemeralMessages) else messagesState,
                  activeMemories = activeMemories,
                  enabledSkills = enabledSkills,
                  latestBriefing = briefings.firstOrNull(),
                  selectedAgentId = selectedAgentId,
                  selectedSessionId = selectedSessionId,
                  activeSkillId = activeSkillId,
                  executionMode = executionMode,
                  swarmTopology = swarmTopology,
                  ephemeralMode = ephemeralMode,
                  onSelectExecutionMode = viewModel::setExecutionMode,
                  onSelectSwarmTopology = viewModel::setSwarmTopology,
                  onToggleEphemeralMode = viewModel::setEphemeralMode,
                  streamingReply = streamingReply,
                  isSending = isSending,
                  isGeneratingPlan = isGeneratingPlan,
                  isGeneratingBriefing = isGeneratingBriefing,
                  aiError = aiError,
                  readerState = readerState,
                  accessReaderMode = accessReaderMode,
                  sharedIncomingText = sharedIncomingText,
                  onConsumeSharedText = onConsumeSharedText,
                  onReadText = voiceReader::readText,
                  onToggleReaderPlayPause = voiceReader::togglePlayPause,
                  onReaderPrevious = voiceReader::previousParagraph,
                  onReaderNext = voiceReader::nextParagraph,
                  onReaderRepeat = voiceReader::repeatCurrent,
                  onReaderCycleSpeed = voiceReader::cycleSpeed,
                  onReaderClose = voiceReader::stopAndClose,
                  onReaderVolumeChange = handleAiVolumeChange,
                  onReaderToggleMute = handleToggleAiMute,
                  onDismissError = viewModel::clearAiError,
                  onSelectAgent = viewModel::selectAgent,
                  onSelectSession = viewModel::selectSession,
                  onNewSession = viewModel::startNewSession,
                  onDeleteSession = viewModel::deleteSession,
                  onSelectSkill = viewModel::setActiveSkill,
                  onRefreshBriefing = {
                    viewModel.refreshProactiveBriefing(
                      missions = missions,
                      memories = memories,
                      sessions = sessions,
                      skills = skills,
                      pastBriefings = briefings,
                      environmentNote = capturedEnvironmentNote,
                    )
                  },
                  onBriefingFeedback = { briefingId, feedback, dismiss ->
                    viewModel.submitBriefingFeedback(briefingId, feedback, dismiss)
                  },
                  onDismissBriefing = viewModel::dismissBriefing,
                  activeCreativeSeed = activeCreativeSeed,
                  activeGoal = activeGoal,
                  onShuffleCreativeSeed = {
                    activeCreativeSeed = AntiAlgorithmEngine.rollAndRememberSeed(context)
                  },
                  onContinueGoal = { goal ->
                    val matchedMission = missions.firstOrNull { it.id == goal.goalId }
                    val targetAgent = activeAgentForVoice
                    val history =
                      if (ephemeralMode) ephemeralMessages
                      else (messagesState as? DataState.Success)?.data ?: emptyList()
                    val missionToRun =
                      matchedMission
                        ?: AgentMission(
                          id = goal.goalId,
                          userId = currentUserId,
                          title = goal.title,
                          summary = goal.summary,
                          steps = goal.steps,
                          completedStepIndices = goal.completedIndices,
                          done = goal.done,
                        )
                    viewModel.startOrContinueGoal(
                      mission = missionToRun,
                      activeAgent = targetAgent,
                      activeMemories = activeMemories,
                      enabledSkills = enabledSkills,
                      currentHistory = history,
                      responseCalibration = responseCalibration,
                    )
                  },
                  onStopGoal = viewModel::stopActiveGoalExecution,
                  onDismissGoalBanner = viewModel::dismissActiveGoalBanner,
                  onSendPrompt = { prompt, img, agent, mems, sks, selSkill, hist ->
                    val deviceCmd =
                      if (img == null && selSkill == null) DeviceController.tryHandleNaturalDeviceCommand(context, prompt)
                      else null
                    if (deviceCmd != null) {
                      scope.launch { snackbarHostState.showSnackbar(deviceCmd.detail) }
                      return@ConsoleScreen
                    }
                    viewModel.sendPrompt(
                      promptText = prompt,
                      attachedImage = img,
                      activeAgent = agent,
                      allAgents = agents,
                      activeMemories = mems,
                      enabledSkills = sks,
                      selectedSkill = selSkill,
                      currentHistory = hist,
                      antiAlgorithmSeed = activeCreativeSeed,
                      recentCreativeMoves = creativeMoves,
                      responseCalibration = responseCalibration,
                      isOnline = isOnline,
                      preferredModelOption = effectiveModelOption,
                      onAntiAlgoCompleted = { usedSeed, usedPrompt, reply ->
                        val note = AntiAlgorithmEngine.extractMoveNote(reply, usedSeed)
                        creativeMoves =
                          AntiAlgorithmEngine.recordMove(context, usedSeed, usedPrompt, note)
                        activeCreativeSeed = AntiAlgorithmEngine.rollAndRememberSeed(context)
                      },
                    )
                  },
                  onMakeMissionFromText = viewModel::generateAndSaveMission,
                  onExtractMemoryFromText = viewModel::extractAndSaveMemory,
                  onLearnSkillFromText = viewModel::generateAndSaveSkill,
                  lastExecutedActions = lastExecutedActions,
                  notesCount = notes.size,
                  listsCount = lists.size,
                  onOpenLiveVoice = openLiveVoice,
                  onOpenNotesLists = { showNotesSheet = true },
                  onOpenGoogleHome = {
                    if (!DeviceActionExecutor.openGoogleHomeApp(context)) {
                      scope.launch {
                        snackbarHostState.showSnackbar("Install Google Home app to control lights, Nest, and cameras.")
                      }
                    }
                  },
                  onClearExecutedActions = viewModel::clearLastActions,
                  showInlineQuickControls = !isWide,
                  isVoiceActive = liveVoiceState.isListening,
                  isHandsFreeStandby = handsFreeAlwaysListen && !showLiveOverlay,
                  wakeWord = customWakeWord,
                  onQuickControl = handleQuickControl,
                  isOnline = isOnline,
                  selectedModelOption = effectiveModelOption,
                  onSelectModelOption = { next ->
                    globalModelOption = next
                    ProactivePreferences.setGlobalModelOption(context, next.name)
                    // Also update active agent's override so switching feels immediate
                    agentModelOverrides = agentModelOverrides + (activeAgentForVoice.id to next)
                    ProactivePreferences.setAgentModelOption(context, activeAgentForVoice.id, next.name)
                  },
                )
                  }
                }

              AuraTab.COMMANDS ->
                Column(modifier = Modifier.fillMaxSize()) {
                  Row(
                    modifier =
                      Modifier.fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    FilterChip(
                      selected = commandsSubTab == CommandsSubTab.SKILLS,
                      onClick = { commandsSubTab = CommandsSubTab.SKILLS },
                      modifier = Modifier.testTag("commands_tab_skills"),
                      label = { Text("Skills") },
                      leadingIcon = { Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(16.dp)) },
                      colors = auraFilterChipColors(),
                    )
                    FilterChip(
                      selected = commandsSubTab == CommandsSubTab.GOALS,
                      onClick = { commandsSubTab = CommandsSubTab.GOALS },
                      modifier = Modifier.testTag("commands_tab_goals"),
                      label = { Text("Goals") },
                      leadingIcon = { Icon(Icons.Rounded.Flag, contentDescription = null, modifier = Modifier.size(16.dp)) },
                      colors = auraFilterChipColors(),
                    )
                    FilterChip(
                      selected = commandsSubTab == CommandsSubTab.DEVICE,
                      onClick = { commandsSubTab = CommandsSubTab.DEVICE },
                      modifier = Modifier.testTag("commands_tab_device"),
                      label = { Text("Device") },
                      leadingIcon = { Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, modifier = Modifier.size(16.dp)) },
                      colors = auraFilterChipColors(),
                    )
                    FilterChip(
                      selected = false,
                      onClick = { showNotesSheet = true },
                      modifier = Modifier.testTag("commands_open_notes"),
                      label = { Text("Notes & Lists") },
                      leadingIcon = { Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(16.dp)) },
                      colors = auraFilterChipColors(),
                    )
                  }
                  Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (commandsSubTab) {
                      CommandsSubTab.SKILLS ->
                        SkillsScreen(
                          skillsState = skillsState,
                          isGeneratingPlan = isGeneratingPlan,
                          activeCreativeSeed = activeCreativeSeed,
                          creativeMoves = creativeMoves,
                          onShuffleSeed = {
                            activeCreativeSeed = AntiAlgorithmEngine.rollAndRememberSeed(context)
                          },
                          onClearCreativeMoves = {
                            AntiAlgorithmEngine.clearMoveHistory(context)
                            creativeMoves = emptyList()
                          },
                          onGenerateAiSkill = viewModel::generateAndSaveSkill,
                          onSaveSkill = viewModel::saveSkill,
                          onToggleSkillEnabled = viewModel::toggleSkillEnabled,
                          onRunSkillInConsole = { skill ->
                            viewModel.setActiveSkill(skill.id)
                            currentTab = AuraTab.HOME
                          },
                          onDeleteSkill = viewModel::deleteSkill,
                          onAutoOptimizeSkills = {
                            viewModel.runAutonomousSkillOptimization(context = context, isOnline = isOnline)
                          },
                          onUndoSkillAction = {
                            viewModel.undoLastAutonomousSkillAction(context = context)
                          },
                        )
                      CommandsSubTab.GOALS ->
                        MissionsScreen(
                          missionsState = missionsState,
                          isGeneratingPlan = isGeneratingPlan,
                          onGenerateAiMission = viewModel::generateAndSaveMission,
                          onCreateManualMission = viewModel::createManualMission,
                          onToggleStep = viewModel::toggleMissionStep,
                          onToggleDone = viewModel::toggleMissionDone,
                          onExecuteGoalInConsole = { mission ->
                            val history =
                              if (ephemeralMode) ephemeralMessages
                              else (messagesState as? DataState.Success)?.data ?: emptyList()
                            currentTab = AuraTab.HOME
                            viewModel.startOrContinueGoal(
                              mission = mission,
                              activeAgent = activeAgentForVoice,
                              activeMemories = activeMemories,
                              enabledSkills = enabledSkills,
                              currentHistory = history,
                              responseCalibration = responseCalibration,
                            )
                          },
                          onDeleteMission = viewModel::deleteMission,
                        )
                      CommandsSubTab.DEVICE ->
                        DeviceControlScreen(
                          onNotify = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                        )
                    }
                  }
                }

              AuraTab.HISTORY ->
                HistoryScreen(
                  sessions = sessions,
                  briefings = briefings,
                  selectedSessionId = selectedSessionId,
                  onResumeSession = { sess ->
                    viewModel.selectSession(sess)
                    currentTab = AuraTab.HOME
                  },
                  onNewSession = {
                    viewModel.startNewSession(activeAgentForVoice)
                    currentTab = AuraTab.HOME
                  },
                  onDeleteSession = viewModel::deleteSession,
                )

              AuraTab.SETTINGS ->
                Column(modifier = Modifier.fillMaxSize()) {
                  Row(
                    modifier =
                      Modifier.fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    FilterChip(
                      selected = settingsSubTab == SettingsSubTab.AGENTS,
                      onClick = { settingsSubTab = SettingsSubTab.AGENTS },
                      modifier = Modifier.testTag("settings_tab_agents"),
                      label = { Text("Agents & Prefs") },
                      leadingIcon = { Icon(Icons.Rounded.SmartToy, contentDescription = null, modifier = Modifier.size(16.dp)) },
                      colors = auraFilterChipColors(),
                    )
                    FilterChip(
                      selected = settingsSubTab == SettingsSubTab.VOICE,
                      onClick = { settingsSubTab = SettingsSubTab.VOICE },
                      modifier = Modifier.testTag("settings_tab_voice"),
                      label = { Text("Voice Studio") },
                      leadingIcon = { Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(16.dp)) },
                      colors = auraFilterChipColors(),
                    )
                    FilterChip(
                      selected = settingsSubTab == SettingsSubTab.SWARM,
                      onClick = { settingsSubTab = SettingsSubTab.SWARM },
                      modifier = Modifier.testTag("settings_tab_swarm"),
                      label = { Text("Swarm & Doctor") },
                      leadingIcon = { Icon(Icons.Rounded.Hub, contentDescription = null, modifier = Modifier.size(16.dp)) },
                      colors = auraFilterChipColors(),
                    )
                    FilterChip(
                      selected = settingsSubTab == SettingsSubTab.MEMORY,
                      onClick = { settingsSubTab = SettingsSubTab.MEMORY },
                      modifier = Modifier.testTag("settings_tab_memory"),
                      label = { Text("Memory") },
                      leadingIcon = { Icon(Icons.Rounded.Memory, contentDescription = null, modifier = Modifier.size(16.dp)) },
                      colors = auraFilterChipColors(),
                    )
                  }
                  Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (settingsSubTab) {
                      SettingsSubTab.AGENTS ->
                        AgentsScreen(
                          userDisplayName = userDisplayName,
                          userEmail = userEmail,
                          agentsState = agentsState,
                          briefings = briefings,
                          selectedAgentId = selectedAgentId,
                          isGeneratingBriefing = isGeneratingBriefing,
                          isLocalOnly = isLocalOnly,
                          accessReaderMode = accessReaderMode,
                          responseCalibration = responseCalibration,
                          onToggleAccessReaderMode = { enabled ->
                            accessReaderMode = enabled
                            ProactivePreferences.setAccessReaderModeEnabled(context, enabled)
                          },
                          onUpdateResponseCalibration = { next ->
                            responseCalibration = next
                            ProactivePreferences.saveResponseCalibration(context, next)
                          },
                          onRunProactiveBriefingNow = { sceneNote ->
                            capturedEnvironmentNote = sceneNote
                            viewModel.refreshProactiveBriefing(
                              missions = missions,
                              memories = memories,
                              sessions = sessions,
                              skills = skills,
                              pastBriefings = briefings,
                              environmentNote = sceneNote,
                            )
                            currentTab = AuraTab.HOME
                          },
                          onUseAgentInConsole = { agent ->
                            viewModel.selectAgent(agent)
                            currentTab = AuraTab.HOME
                          },
                          onSaveAgent = viewModel::saveAgent,
                          onDeleteAgent = viewModel::deleteAgent,
                          onSignInForSync = {
                            onGoogleSignInClicked(
                              context = context,
                              credentialManager = credentialManager,
                              scope = scope,
                              onAuthSuccess = {
                                scope.launch { snackbarHostState.showSnackbar("Signed in — cloud sync enabled.") }
                              },
                              onAuthError = { err ->
                                scope.launch { snackbarHostState.showSnackbar(err) }
                              },
                            )
                          },
                          onSignOut = { signOut(credentialManager = credentialManager, scope = scope) },
                          isOnline = isOnline,
                          globalModelOption = globalModelOption,
                          agentModelOverrides = agentModelOverrides,
                          onSelectGlobalModel = { next ->
                            globalModelOption = next
                            ProactivePreferences.setGlobalModelOption(context, next.name)
                          },
                          onSaveAgentModel = { agentId, model ->
                            agentModelOverrides = agentModelOverrides + (agentId to model)
                            ProactivePreferences.setAgentModelOption(context, agentId, model.name)
                            scope.launch { snackbarHostState.showSnackbar("Updated agent model to ${model.shortLabel}") }
                          },
                          themeMode = themeMode,
                          onChangeThemeMode = onChangeThemeMode,
                          onSelectVoicePersona = { persona ->
                            val profile = persona.toVoiceProfile(activeAgentForVoice.name)
                            voiceReader.setDefaultProfile(profile)
                            scope.launch {
                              snackbarHostState.showSnackbar("Voice personality set to ${persona.label}")
                            }
                          },
                          memories = activeMemories,
                          handsFreeAlwaysListen = handsFreeAlwaysListen,
                          onToggleHandsFreeAlwaysListen = { enabled ->
                            handsFreeAlwaysListen = enabled
                            ProactivePreferences.setHandsFreeAlwaysListenEnabled(context, enabled)
                          },
                          autoContinueVoice = autoContinueVoice,
                          onToggleAutoContinueVoice = { enabled ->
                            autoContinueVoice = enabled
                            ProactivePreferences.setAutoContinueVoiceEnabled(context, enabled)
                          },
                          preferOfflineRecognition = preferOfflineRecognition,
                          onTogglePreferOfflineRecognition = { enabled ->
                            preferOfflineRecognition = enabled
                            ProactivePreferences.setPreferOfflineRecognitionEnabled(context, enabled)
                          },
                          backgroundSpokenReply = backgroundSpokenReply,
                          onToggleBackgroundSpokenReply = { enabled ->
                            backgroundSpokenReply = enabled
                            ProactivePreferences.setBackgroundSpokenReplyEnabled(context, enabled)
                          },
                          customWakeWord = customWakeWord,
                          onChangeCustomWakeWord = { next ->
                            val clean = next.trim().ifEmpty { "Cole" }
                            customWakeWord = clean
                            ProactivePreferences.setCustomWakeWord(context, clean)
                          },
                          onSetVoiceTestMicExclusive = { active ->
                            isVoiceTestActive = active
                          },
                          onVoiceProfileChanged = { profile ->
                            if (profile != null) {
                              scope.launch {
                                snackbarHostState.showSnackbar("Voice calibrated for ${profile.ownerName} (${profile.timbreLabel})")
                              }
                            }
                          },
                        )
                      SettingsSubTab.VOICE ->
                        VoiceStudioScreen(
                          profiles = voiceProfiles,
                          defaultProfileId = defaultVoiceProfileId,
                          installedVoices = installedVoices,
                          serverConfig = ttsServerConfig,
                          readerState = readerState,
                          onWarmUpVoices = voiceReader::warmUpVoices,
                          onSelectDefaultProfile = { id ->
                            defaultVoiceProfileId = id
                            VoiceStudioStore.setDefaultProfileId(context, id)
                            val picked = voiceProfiles.firstOrNull { it.id == id }
                            if (picked != null) {
                              voiceReader.setDefaultProfile(picked)
                              scope.launch { snackbarHostState.showSnackbar("Default voice set to ${picked.name}") }
                            }
                          },
                          onSaveProfile = { saved ->
                            val updated =
                              if (voiceProfiles.any { it.id == saved.id }) {
                                voiceProfiles.map { if (it.id == saved.id) saved else it }
                              } else {
                                voiceProfiles + saved
                              }
                            voiceProfiles = updated
                            VoiceStudioStore.saveProfiles(context, updated)
                            if (saved.id == defaultVoiceProfileId) {
                              voiceReader.setDefaultProfile(saved)
                            }
                          },
                          onDeleteProfile = { id ->
                            if (voiceProfiles.size > 1) {
                              val updated = voiceProfiles.filterNot { it.id == id }
                              voiceProfiles = updated
                              VoiceStudioStore.saveProfiles(context, updated)
                              if (defaultVoiceProfileId == id) {
                                defaultVoiceProfileId = updated.first().id
                                VoiceStudioStore.setDefaultProfileId(context, defaultVoiceProfileId)
                              }
                            }
                          },
                          onPreviewProfile = { profile -> voiceReader.previewVoice(profile) },
                          onPlayScript = { script, map ->
                            val fallback =
                              voiceProfiles.firstOrNull { it.id == defaultVoiceProfileId }
                                ?: voiceProfiles.first()
                            voiceReader.playScript("Voice Studio", script, voiceProfiles, map, fallback)
                          },
                          onStopPlayback = voiceReader::stopAndClose,
                          onExportWav = { label, text, profile, cb ->
                            voiceReader.exportWav(label, text, profile, cb)
                          },
                          onSaveServerConfig = { cfg ->
                            ttsServerConfig = cfg
                            VoiceStudioStore.saveServerConfig(context, cfg)
                            voiceReader.setServerConfig(cfg)
                          },
                          aiVoiceVolume = aiVoiceVolume,
                          isAiVoiceMuted = isAiVoiceMuted,
                          onVolumeChange = handleAiVolumeChange,
                          onToggleMute = handleToggleAiMute,
                        )
                      SettingsSubTab.SWARM ->
                        SwarmOrchestratorScreen(
                          memories = activeMemories,
                          isOnline = isOnline,
                          effectiveModelOption = effectiveModelOption,
                          voiceCount = installedVoices.size,
                          pendingApprovalCount = pendingApprovals.size,
                          onWarmUpVoices = voiceReader::warmUpVoices,
                          onNotify = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                        )
                      SettingsSubTab.MEMORY ->
                        MemoryScreen(
                          memoriesState = memoriesState,
                          onSaveMemory = viewModel::saveMemory,
                          onToggleMemoryActive = viewModel::toggleMemoryActive,
                          onDeleteMemory = viewModel::deleteMemory,
                        )
                    }
                  }
                }
            }
          }

          // Right Glass Quick Controls Rail on wide screens (exact Aura mockup layout)
          if (isWide && currentTab == AuraTab.HOME) {
            QuickControlsPanel(
              compactGrid = false,
              onTrigger = handleQuickControl,
              modifier = Modifier.width(248.dp).padding(end = 16.dp, top = 16.dp, bottom = 16.dp),
            )
          }
        }
      }

      if (showLiveOverlay) {
        LiveVoiceOverlay(
          agentName = activeAgentForVoice.name,
          voiceState = liveVoiceState,
          aiVoiceVolume = aiVoiceVolume,
          isAiVoiceMuted = isAiVoiceMuted,
          onVolumeChange = handleAiVolumeChange,
          onToggleMute = handleToggleAiMute,
          isThinking = isLiveTurnRunning,
          isSpeaking = readerState.isActive && readerState.isPlaying,
          lastUserTranscript = lastVoiceTranscript,
          lastAgentReply = lastVoiceReply,
          recentActions = lastExecutedActions,
          autoContinue = autoContinueVoice || handsFreeAlwaysListen,
          onToggleMic = {
            if (liveVoiceState.isListening) liveVoiceController.stopListening()
            else {
              liveVoiceController.setContinuousMode(autoContinueVoice || handsFreeAlwaysListen)
              liveVoiceController.startListening()
            }
          },
          onInterruptAndListen = {
            voiceReader.stopAndClose()
            liveVoiceController.setContinuousMode(autoContinueVoice || handsFreeAlwaysListen)
            liveVoiceController.startListening()
          },
          onQuickPrompt = { sample ->
            val currentHist =
              if (ephemeralMode) ephemeralMessages
              else (messagesState as? DataState.Success)?.data ?: emptyList()
            viewModel.runConversationalTurn(
              context = context,
              utterance = sample,
              attachedImage = null,
              activeAgent = activeAgentForVoice,
              activeMemories = activeMemories,
              currentHistory = currentHist,
              openGoals = missions,
              responseCalibration = responseCalibration,
              isLiveVoice = true,
              isOnline = isOnline,
              preferredModelOption = effectiveModelOption,
              onSpeakReply = { spoken ->
                voiceReader.readText(activeAgentForVoice.name, spoken)
              },
            )
          },
          onClose = {
            voiceReader.stopAndClose()
            awaitingWakeCommand = false
            showLiveOverlay = false
            if (!handsFreeAlwaysListen) {
              liveVoiceController.stopListening()
            }
          },
        )
      }

      if (showNotesSheet) {
        NotesListsSheet(
          notes = notes,
          lists = lists,
          onSaveNote = viewModel::saveNote,
          onDeleteNote = viewModel::deleteNote,
          onAddListItems = viewModel::addItemsToList,
          onToggleListItem = viewModel::toggleListItem,
          onDeleteListItem = viewModel::removeListItem,
          onDeleteList = viewModel::deleteList,
          onDismiss = { showNotesSheet = false },
        )
      }
    }
  }
}

@Composable
private fun AuraSidebar(
  agentName: String,
  currentTab: AuraTab,
  userLabel: String,
  onSelectTab: (AuraTab) -> Unit,
  onOpenSettings: () -> Unit,
) {
  val isDarkSide = LocalIsDarkTheme.current
  Surface(
    modifier = Modifier.width(220.dp).fillMaxHeight(),
    color = if (isDarkSide) Color(0x8806081C) else MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, if (isDarkSide) AuraGlassBorder.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 20.dp),
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      Column {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
        ) {
          AuraWaveLogo(size = 38.dp)
          Spacer(modifier = Modifier.width(10.dp))
          Column {
            Text(
              text = agentName,
              style = MaterialTheme.typography.titleLarge,
              color = if (isDarkSide) Color.White else MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "Voice AI Assistant",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
            )
          }
        }

        Spacer(modifier = Modifier.height(28.dp))

        AuraTab.entries.forEach { tab ->
          val selected = currentTab == tab
          Surface(
            modifier =
              Modifier.fillMaxWidth()
                .padding(vertical = 4.dp)
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(16.dp))
                .clickable { onSelectTab(tab) }
                .testTag(tab.testTag),
            shape = RoundedCornerShape(16.dp),
            color = Color.Transparent,
          ) {
            Row(
              modifier =
                Modifier
                  .then(
                    if (selected) {
                      Modifier.background(
                        Brush.horizontalGradient(listOf(AuraViolet, AuraBrightBlue, AuraElectricBlue))
                      )
                    } else Modifier
                  )
                  .padding(horizontal = 14.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Icon(
                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                contentDescription = null,
                tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
              )
              Text(
                text = stringResource(id = tab.labelRes),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }

      // Free Forever / Local profile pill (explicitly no subscription plan)
      Surface(
        modifier =
          Modifier.fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onOpenSettings() },
        shape = RoundedCornerShape(16.dp),
        color = if (isDarkSide) Color(0xA610163A) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (isDarkSide) AuraGlassBorder.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant),
      ) {
        Row(
          modifier = Modifier.padding(10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Box(
            modifier =
              Modifier.size(34.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(AuraViolet, AuraElectricBlue))),
            contentAlignment = Alignment.Center,
          ) {
            Icon(Icons.Rounded.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = userLabel,
              style = MaterialTheme.typography.labelLarge,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "No subscription",
              style = MaterialTheme.typography.labelSmall,
              color = if (isDarkSide) AuraCyanBright else MaterialTheme.colorScheme.primary,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun auraFilterChipColors() =
  if (LocalIsDarkTheme.current) {
    FilterChipDefaults.filterChipColors(
      containerColor = Color(0x99101636),
      labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
      selectedContainerColor = AuraElectricBlue.copy(alpha = 0.34f),
      selectedLabelColor = Color.White,
      selectedLeadingIconColor = AuraCyanBright,
    )
  } else {
    FilterChipDefaults.filterChipColors(
      containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
      labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
      selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
      selectedLabelColor = MaterialTheme.colorScheme.primary,
      selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
    )
  }
