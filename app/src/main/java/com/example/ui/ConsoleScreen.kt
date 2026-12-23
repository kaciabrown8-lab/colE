package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAddCheck
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.actions.ExecutedActionResult
import com.example.ai.AgentExecutionMode
import com.example.ai.AiDefenceScanner
import com.example.ai.CreativeSeed
import com.example.ai.ModelOption
import com.example.ai.SwarmTopology
import com.example.audio.ReaderState
import com.example.data.AgentAccent
import com.example.data.AgentMemory
import com.example.data.AgentMessage
import com.example.data.AgentProfile
import com.example.data.AgentSession
import com.example.data.AgentSkill
import com.example.data.BriefingDomain
import com.example.data.BriefingFeedback
import com.example.data.BriefingUrgency
import com.example.data.ProactiveBriefing
import androidx.compose.foundation.verticalScroll
import com.example.ui.theme.AuraGlassBorder
import com.example.ui.theme.AuraGlassFill
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.AccentViolet
import com.example.viewmodel.ActiveGoalExecution
import com.example.viewmodel.DataState
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ConsoleScreen(
  agents: List<AgentProfile>,
  sessions: List<AgentSession>,
  messagesState: DataState<List<AgentMessage>>,
  activeMemories: List<AgentMemory>,
  enabledSkills: List<AgentSkill>,
  latestBriefing: ProactiveBriefing?,
  selectedAgentId: String?,
  selectedSessionId: String?,
  activeSkillId: String?,
  executionMode: AgentExecutionMode = AgentExecutionMode.CHAT,
  swarmTopology: SwarmTopology = SwarmTopology.HIERARCHICAL,
  ephemeralMode: Boolean = false,
  onSelectExecutionMode: (AgentExecutionMode) -> Unit = {},
  onSelectSwarmTopology: (SwarmTopology) -> Unit = {},
  onToggleEphemeralMode: (Boolean) -> Unit = {},
  streamingReply: String?,
  isSending: Boolean,
  isGeneratingPlan: Boolean,
  isGeneratingBriefing: Boolean,
  aiError: String?,
  readerState: ReaderState = ReaderState(),
  accessReaderMode: Boolean = false,
  sharedIncomingText: String? = null,
  onConsumeSharedText: () -> Unit = {},
  onReadText: (String, String) -> Unit = { _, _ -> },
  onToggleReaderPlayPause: () -> Unit = {},
  onReaderPrevious: () -> Unit = {},
  onReaderNext: () -> Unit = {},
  onReaderRepeat: () -> Unit = {},
  onReaderCycleSpeed: () -> Unit = {},
  onReaderClose: () -> Unit = {},
  onReaderVolumeChange: (Float) -> Unit = {},
  onReaderToggleMute: () -> Unit = {},
  onDismissError: () -> Unit,
  onSelectAgent: (AgentProfile) -> Unit,
  onSelectSession: (AgentSession) -> Unit,
  onNewSession: (AgentProfile) -> Unit,
  onDeleteSession: (String) -> Unit,
  onSelectSkill: (String?) -> Unit,
  onRefreshBriefing: () -> Unit,
  onBriefingFeedback: (String, BriefingFeedback, Boolean) -> Unit = { _, _, _ -> },
  onDismissBriefing: (String) -> Unit,
  activeCreativeSeed: CreativeSeed? = null,
  activeGoal: ActiveGoalExecution? = null,
  onShuffleCreativeSeed: () -> Unit = {},
  onContinueGoal: (ActiveGoalExecution) -> Unit = {},
  onStopGoal: () -> Unit = {},
  onDismissGoalBanner: () -> Unit = {},
  onSendPrompt: (String, Bitmap?, AgentProfile, List<AgentMemory>, List<AgentSkill>, AgentSkill?, List<AgentMessage>) -> Unit,
  onMakeMissionFromText: (String) -> Unit,
  onExtractMemoryFromText: (String) -> Unit,
  onLearnSkillFromText: (String) -> Unit = {},
  lastExecutedActions: List<ExecutedActionResult> = emptyList(),
  notesCount: Int = 0,
  listsCount: Int = 0,
  onOpenLiveVoice: () -> Unit = {},
  onOpenNotesLists: () -> Unit = {},
  onOpenGoogleHome: () -> Unit = {},
  onClearExecutedActions: () -> Unit = {},
  showInlineQuickControls: Boolean = true,
  isVoiceActive: Boolean = false,
  isHandsFreeStandby: Boolean = false,
  wakeWord: String = "Cole",
  onQuickControl: (QuickControlAction) -> Unit = {},
  isOnline: Boolean = true,
  selectedModelOption: ModelOption = ModelOption.AUTO,
  onSelectModelOption: (ModelOption) -> Unit = {},
) {
  val context = LocalContext.current
  val clipboardManager = LocalClipboardManager.current
  val scope = rememberCoroutineScope()
  val listState = rememberLazyListState()

  var promptInput by remember { mutableStateOf("") }
  var attachedBitmap by remember { mutableStateOf<Bitmap?>(null) }
  var attachedDocument by remember { mutableStateOf<com.example.core.AttachedDocument?>(null) }
  var showSessionsSheet by remember { mutableStateOf(false) }
  var showAgentSheet by remember { mutableStateOf(false) }
  var showSkillsSheet by remember { mutableStateOf(false) }
  var showPromptStudio by remember { mutableStateOf(false) }
  var showModelSheet by remember { mutableStateOf(false) }

  val defenceAlert = remember(promptInput) { AiDefenceScanner.scan(promptInput) }

  LaunchedEffect(sharedIncomingText) {
    if (!sharedIncomingText.isNullOrBlank()) {
      promptInput = sharedIncomingText
      onConsumeSharedText()
    }
  }

  val activeAgent =
    remember(agents, selectedAgentId) {
      agents.firstOrNull { it.id == selectedAgentId }
        ?: agents.firstOrNull { it.pinned }
        ?: agents.firstOrNull()
        ?: AgentProfile(
          id = "hermes_core",
          name = "Cole",
          role = "Personal Voice AI Companion",
          systemPrompt =
            "You are Cole, a warm, proactive personal AI voice companion.",
          accent = AgentAccent.CYAN.name,
          pinned = true,
        )
    }

  val activeSkill =
    remember(enabledSkills, activeSkillId) {
      enabledSkills.firstOrNull { it.id == activeSkillId }
    }

  val builtInCommands =
    remember(promptInput) {
      val trimmed = promptInput.trimStart().lowercase()
      if (trimmed.startsWith("/") && !trimmed.contains(' ')) {
        buildList {
          if ("/goal".startsWith(trimmed)) add("/goal" to "Set persistent autonomous goal")
          if ("/learn".startsWith(trimmed)) add("/learn" to "Learn permanent reusable skill")
        }
      } else {
        emptyList()
      }
    }

  val slashMatches =
    remember(promptInput, enabledSkills) {
      val trimmed = promptInput.trimStart()
      if (trimmed.startsWith("/") && !trimmed.contains(' ')) {
        enabledSkills.filter { it.command.startsWith(trimmed.lowercase()) }.take(4)
      } else {
        emptyList()
      }
    }

  val currentMessages =
    when (messagesState) {
      is DataState.Success -> messagesState.data
      else -> emptyList()
    }

  val photoPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        scope.launch {
          attachedBitmap = decodeScaledBitmap(context, uri)
        }
      }
    }

  val documentPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        scope.launch {
          attachedDocument = com.example.core.DocumentUploadHelper.readTextDocument(context, uri)
        }
      }
    }

  LaunchedEffect(currentMessages.size, streamingReply) {
    val totalCount = currentMessages.size + if (streamingReply != null || isSending) 1 else 0
    if (totalCount > 0) {
      listState.animateScrollToItem(totalCount - 1)
    }
  }

  Column(
    modifier = Modifier.fillMaxSize().background(Color.Transparent),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    // Aura Glass Top Bar
    Surface(
      modifier = Modifier.fillMaxWidth(),
      color = Color(0x9E070A20),
      border = BorderStroke(1.dp, AuraGlassBorder.copy(alpha = 0.55f)),
    ) {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          modifier =
            Modifier.weight(1f)
              .clip(RoundedCornerShape(14.dp))
              .clickable { showAgentSheet = true }
              .padding(vertical = 4.dp, horizontal = 4.dp)
              .testTag("agent_selector_button"),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          AuraWaveLogo(size = 30.dp)
          Spacer(modifier = Modifier.width(10.dp))
          Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(
                text = activeAgent.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Spacer(modifier = Modifier.width(4.dp))
              Icon(
                imageVector = Icons.Rounded.SwapHoriz,
                contentDescription = "Switch agent persona",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp),
              )
            }
            Text(
              text = "Your Voice AI Assistant",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          AuraStatusPill(
            text =
              when {
                isSending -> "Thinking…"
                readerState.isActive && readerState.isPlaying -> "Speaking…"
                isHandsFreeStandby && isVoiceActive -> "Say \"Hey $wakeWord\""
                isVoiceActive -> "Listening…"
                else -> "Ready"
              },
            isActive = isVoiceActive || isSending || (readerState.isActive && readerState.isPlaying),
            onClick = onOpenLiveVoice,
          )
          IconButton(
            onClick = onRefreshBriefing,
            enabled = !isGeneratingBriefing,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("proactive_checkin_button"),
          ) {
            if (isGeneratingBriefing) {
              CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.secondary,
              )
            } else {
              Icon(
                imageVector = Icons.Rounded.NotificationsActive,
                contentDescription = "Run proactive agent check-in",
                tint = MaterialTheme.colorScheme.secondary,
              )
            }
          }
          IconButton(
            onClick = onOpenNotesLists,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("open_notes_lists_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.EditNote,
              contentDescription = "Open notes and lists ($notesCount notes, $listsCount lists)",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          IconButton(
            onClick = { showSessionsSheet = true },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("sessions_history_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.History,
              contentDescription = "Session history",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          FilledIconButton(
            onClick = { onNewSession(activeAgent) },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("new_session_button"),
            colors =
              IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
              ),
          ) {
            Icon(
              imageVector = Icons.Rounded.Add,
              contentDescription = "New conversation session",
            )
          }
        }
      }
    }

    if (latestBriefing != null && !latestBriefing.dismissed) {
      ProactiveBriefingBanner(
        briefing = latestBriefing,
        isRefreshing = isGeneratingBriefing,
        onActNow = {
          onSendPrompt(
            latestBriefing.suggestedPrompt,
            attachedBitmap,
            activeAgent,
            activeMemories,
            enabledSkills,
            null,
            currentMessages,
          )
          onBriefingFeedback(latestBriefing.id, BriefingFeedback.ACCEPTED, true)
        },
        onReadAloud = {
          onReadText("Proactive Check-In", "${latestBriefing.headline}. ${latestBriefing.callout}")
        },
        onThumbsUp = {
          onBriefingFeedback(latestBriefing.id, BriefingFeedback.ACCEPTED, false)
        },
        onThumbsDown = {
          onBriefingFeedback(latestBriefing.id, BriefingFeedback.REJECTED, true)
        },
        onRefresh = onRefreshBriefing,
        onDismiss = { onDismissBriefing(latestBriefing.id) },
      )
    }

    VoiceReaderBar(
      state = readerState,
      accessReaderMode = accessReaderMode,
      onTogglePlayPause = onToggleReaderPlayPause,
      onPrevious = onReaderPrevious,
      onNext = onReaderNext,
      onRepeat = onReaderRepeat,
      onCycleSpeed = onReaderCycleSpeed,
      onClose = onReaderClose,
      onVolumeChange = onReaderVolumeChange,
      onToggleMute = onReaderToggleMute,
    )

    if (activeGoal != null) {
      ActiveGoalBanner(
        goal = activeGoal,
        onContinue = { onContinueGoal(activeGoal) },
        onStop = onStopGoal,
        onDismiss = onDismissGoalBanner,
      )
    }

    if (lastExecutedActions.isNotEmpty()) {
      ExecutedActionsBanner(
        actions = lastExecutedActions,
        onOpenGoogleHome = onOpenGoogleHome,
        onDismiss = onClearExecutedActions,
      )
    }

    if (!aiError.isNullOrBlank()) {
      Surface(
        modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.errorContainer,
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = aiError,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.weight(1f),
          )
          TextButton(onClick = onDismissError) {
            Text("Dismiss", color = MaterialTheme.colorScheme.onErrorContainer)
          }
        }
      }
    }

    // Message Stream
    Box(modifier = Modifier.weight(1f).widthIn(max = 720.dp).fillMaxWidth()) {
      if (currentMessages.isEmpty() && !isSending && streamingReply == null) {
        EmptyConsoleHero(
          agent = activeAgent,
          activeMemoryCount = activeMemories.size,
          enabledSkills = enabledSkills,
          showInlineQuickControls = showInlineQuickControls,
          isVoiceActive = isVoiceActive,
          isHandsFreeStandby = isHandsFreeStandby,
          wakeWord = wakeWord,
          onOpenLiveVoice = onOpenLiveVoice,
          onQuickControl = onQuickControl,
          onInvokeSkill = { skill ->
            onSelectSkill(skill.id)
            promptInput = "${skill.command} "
          },
          onPrefillCommand = { prefix -> promptInput = "$prefix " },
          onStarterPrompt = { starter ->
            onSendPrompt(
              starter,
              attachedBitmap,
              activeAgent,
              activeMemories,
              enabledSkills,
              activeSkill,
              currentMessages,
            )
          },
        )
      } else {
        LazyColumn(
          state = listState,
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          items(currentMessages, key = { it.id.ifBlank { it.hashCode().toString() } }) { message ->
            MessageCard(
              message = message,
              agentName = activeAgent.name,
              isGeneratingPlan = isGeneratingPlan,
              accessReaderMode = accessReaderMode,
              onReadAloud = { onReadText(activeAgent.name, message.content) },
              onCopy = { clipboardManager.setText(AnnotatedString(message.content)) },
              onMakeMission = { onMakeMissionFromText(message.content) },
              onExtractMemory = { onExtractMemoryFromText(message.content) },
              onLearnSkill = { onLearnSkillFromText(message.content) },
            )
          }
          if (isSending) {
            item(key = "streaming_turn") {
              StreamingTurnCard(
                agentName = activeAgent.name,
                partialText = streamingReply,
              )
            }
          }
        }
      }
    }

    // Glass Composer Bar
    Surface(
      modifier = Modifier.fillMaxWidth(),
      color = Color(0xBA090D26),
      border = BorderStroke(1.dp, AuraGlassBorder.copy(alpha = 0.7f)),
    ) {
      Column(
        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(12.dp),
      ) {
        // Execution Mode + Privacy Chips (PyGPT modes / Ruflo Swarm / Local-first Draft)
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .horizontalScroll(rememberScrollState())
              .padding(bottom = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          AssistChip(
            onClick = { showModelSheet = true },
            modifier = Modifier.testTag("model_switcher_chip"),
            label = {
              val statusPrefix = if (!isOnline || selectedModelOption == ModelOption.OFFLINE_LOCAL) "Offline" else selectedModelOption.shortLabel
              Text(statusPrefix, style = MaterialTheme.typography.labelSmall)
            },
            leadingIcon = {
              Box(
                modifier =
                  Modifier.size(8.dp)
                    .clip(CircleShape)
                    .background(
                      if (!isOnline || selectedModelOption == ModelOption.OFFLINE_LOCAL) com.example.ui.theme.AuraAmberGlow
                      else com.example.ui.theme.AuraEmeraldLive
                    )
              )
            },
          )
          AgentExecutionMode.entries.forEach { mode ->
            FilterChip(
              selected = executionMode == mode,
              onClick = { onSelectExecutionMode(mode) },
              modifier = Modifier.testTag("mode_chip_${mode.name.lowercase()}"),
              label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
              leadingIcon =
                if (mode == AgentExecutionMode.SWARM) {
                  {
                    Icon(
                      imageVector = Icons.Rounded.Hub,
                      contentDescription = null,
                      modifier = Modifier.size(15.dp),
                    )
                  }
                } else {
                  null
                },
            )
          }
          FilterChip(
            selected = ephemeralMode,
            onClick = { onToggleEphemeralMode(!ephemeralMode) },
            modifier = Modifier.testTag("ephemeral_mode_chip"),
            label = { Text("Local Draft", style = MaterialTheme.typography.labelSmall) },
            leadingIcon = {
              Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
              )
            },
          )
          AssistChip(
            onClick = { showPromptStudio = true },
            modifier = Modifier.testTag("open_prompt_studio_button"),
            label = { Text("Blueprints", style = MaterialTheme.typography.labelSmall) },
            leadingIcon = {
              Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(15.dp),
              )
            },
          )
        }

        if (executionMode == AgentExecutionMode.SWARM) {
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(bottom = 8.dp)
                .testTag("swarm_topology_row"),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Topology:",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SwarmTopology.entries.forEach { topo ->
              FilterChip(
                selected = swarmTopology == topo,
                onClick = { onSelectSwarmTopology(topo) },
                label = { Text(topo.label, style = MaterialTheme.typography.labelSmall) },
              )
            }
          }
        }

        if (defenceAlert != null) {
          Surface(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).testTag("aidefence_alert_banner"),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "AIDefence: ${defenceAlert.label}",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                  text = defenceAlert.reason,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                )
              }
            }
          }
        }

        if ((builtInCommands.isNotEmpty() || slashMatches.isNotEmpty()) && activeSkill == null) {
          FlowRow(
            modifier = Modifier.padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            builtInCommands.forEach { (cmd, label) ->
              AssistChip(
                onClick = { promptInput = "$cmd " },
                modifier = Modifier.testTag("slash_chip_${cmd.removePrefix("/")}"),
                label = { Text("$cmd • $label", style = MaterialTheme.typography.labelSmall) },
                leadingIcon = {
                  Icon(
                    imageVector = if (cmd == "/goal") Icons.Rounded.Flag else Icons.Rounded.School,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp),
                  )
                },
              )
            }
            slashMatches.forEach { skill ->
              AssistChip(
                onClick = {
                  onSelectSkill(skill.id)
                  promptInput = "${skill.command} "
                },
                label = { Text("${skill.command} • ${skill.name}", style = MaterialTheme.typography.labelSmall) },
                leadingIcon = {
                  Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(15.dp),
                  )
                },
              )
            }
          }
        }

        if (activeSkill != null) {
          FlowRow(
            modifier = Modifier.padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.Center,
          ) {
            InputChip(
              selected = true,
              onClick = { onSelectSkill(null) },
              label = { Text("Skill ${activeSkill.command} • ${activeSkill.name}") },
              leadingIcon = {
                Icon(
                  imageVector = Icons.Rounded.Bolt,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
              },
              trailingIcon = {
                Icon(
                  imageVector = Icons.Rounded.Close,
                  contentDescription = "Clear selected skill",
                  modifier = Modifier.size(16.dp),
                )
              },
            )
          }
        }

        val showSeedRow =
          activeCreativeSeed != null &&
            (activeSkill?.command.equals("/antialgo", ignoreCase = true) ||
              promptInput.trimStart().startsWith("/antialgo", ignoreCase = true))
        if (showSeedRow && activeCreativeSeed != null) {
          Surface(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).testTag("antialgo_seed_banner"),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "SEED ${activeCreativeSeed.id.uppercase()} • ${activeCreativeSeed.shortLabel}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onTertiaryContainer,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = activeCreativeSeed.constraint,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              IconButton(
                onClick = onShuffleCreativeSeed,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("shuffle_seed_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Shuffle,
                  contentDescription = "Shuffle Anti-Algorithm creative seed",
                  tint = MaterialTheme.colorScheme.onTertiaryContainer,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
        }

        if (attachedBitmap != null) {
          Row(
            modifier = Modifier.padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(modifier = Modifier.size(64.dp)) {
              Image(
                bitmap = attachedBitmap!!.asImageBitmap(),
                contentDescription = "Attached image preview",
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)),
                contentScale = ContentScale.Crop,
              )
              Surface(
                modifier =
                  Modifier.align(Alignment.TopEnd)
                    .size(24.dp)
                    .clickable { attachedBitmap = null },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Remove attached image",
                    modifier = Modifier.size(14.dp),
                  )
                }
              }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text = "Image attached for vision inspection",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }

        val currentDoc = attachedDocument
        if (currentDoc != null) {
          Surface(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
          ) {
            Row(
              modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(Icons.Rounded.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "${currentDoc.name} (${currentDoc.charCount} chars)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
              )
              IconButton(onClick = { attachedDocument = null }) {
                Icon(Icons.Rounded.Close, contentDescription = "Remove attached document", modifier = Modifier.size(16.dp))
              }
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.Bottom,
        ) {
          IconButton(
            onClick = { showSkillsSheet = true },
            enabled = !isSending,
            modifier =
              Modifier.minimumInteractiveComponentSize()
                .testTag("skills_palette_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Bolt,
              contentDescription = stringResource(id = R.string.skills_palette_desc),
              tint =
                if (activeSkill != null) MaterialTheme.colorScheme.secondary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          IconButton(
            onClick = {
              photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
              )
            },
            enabled = !isSending,
            modifier =
              Modifier.minimumInteractiveComponentSize()
                .testTag("attach_image_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Image,
              contentDescription = stringResource(id = R.string.attach_image_desc),
              tint =
                if (attachedBitmap != null) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          IconButton(
            onClick = {
              documentPickerLauncher.launch(com.example.core.DocumentUploadHelper.SUPPORTED_MIME_TYPES)
            },
            enabled = !isSending,
            modifier =
              Modifier.minimumInteractiveComponentSize()
                .testTag("attach_document_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.AttachFile,
              contentDescription = "Attach document",
              tint =
                if (attachedDocument != null) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          IconButton(
            onClick = onOpenLiveVoice,
            enabled = !isSending,
            modifier =
              Modifier.minimumInteractiveComponentSize()
                .testTag("open_live_voice_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Mic,
              contentDescription = "Start Live voice conversation",
              tint = MaterialTheme.colorScheme.primary,
            )
          }

          OutlinedTextField(
            value = promptInput,
            onValueChange = { promptInput = it },
            modifier = Modifier.weight(1f).testTag("prompt_input"),
            placeholder = {
              Text(
                text = stringResource(id = R.string.console_prompt_hint),
                style = MaterialTheme.typography.bodyMedium,
              )
            },
            maxLines = 4,
            shape = RoundedCornerShape(16.dp),
            colors =
              OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
              ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions =
              KeyboardActions(
                onSend = {
                  val textToSend = promptInput
                  val docToSend = attachedDocument
                  if ((textToSend.isNotBlank() || docToSend != null) && !isSending) {
                    val img = attachedBitmap
                    val combined =
                      if (docToSend != null) {
                        val header = textToSend.ifBlank { "Analyze this attached document:" }
                        "$header\n\n[Attached File: ${docToSend.name}]\n${docToSend.content}"
                      } else textToSend
                    promptInput = ""
                    attachedBitmap = null
                    attachedDocument = null
                    onSendPrompt(
                      combined,
                      img,
                      activeAgent,
                      activeMemories,
                      enabledSkills,
                      activeSkill,
                      currentMessages,
                    )
                  }
                }
              ),
          )

          Spacer(modifier = Modifier.width(8.dp))

          FilledIconButton(
            onClick = {
              val textToSend = promptInput
              val docToSend = attachedDocument
              if ((textToSend.isNotBlank() || docToSend != null) && !isSending) {
                val img = attachedBitmap
                val combined =
                  if (docToSend != null) {
                    val header = textToSend.ifBlank { "Analyze this attached document:" }
                    "$header\n\n[Attached File: ${docToSend.name}]\n${docToSend.content}"
                  } else textToSend
                promptInput = ""
                attachedBitmap = null
                attachedDocument = null
                onSendPrompt(
                  combined,
                  img,
                  activeAgent,
                  activeMemories,
                  enabledSkills,
                  activeSkill,
                  currentMessages,
                )
              }
            },
            enabled = promptInput.isNotBlank() && !isSending,
            modifier =
              Modifier.minimumInteractiveComponentSize()
                .size(48.dp)
                .testTag("send_prompt_button"),
            colors =
              IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
              ),
          ) {
            if (isSending) {
              CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = MaterialTheme.colorScheme.onPrimary,
                strokeWidth = 2.dp,
              )
            } else {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.Send,
                contentDescription = stringResource(id = R.string.send_prompt_desc),
              )
            }
          }
        }
      }
    }
  }

  if (showPromptStudio) {
    PromptStudioSheet(
      onDismiss = { showPromptStudio = false },
      onSelectBlueprint = { bp ->
        promptInput = bp.promptText
        onSelectExecutionMode(bp.suggestedMode)
      },
    )
  }

  if (showSkillsSheet) {
    ModalBottomSheet(onDismissRequest = { showSkillsSheet = false }) {
      Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Text("Invoke Hermes Skill", style = MaterialTheme.typography.titleLarge)
        Text(
          text = "Select a skill playbook to attach to your next directive.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(10.dp))
        if (enabledSkills.isEmpty()) {
          Text(
            text = "No enabled skills. Enable or create skills in the Skills tab.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 20.dp),
          )
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxWidth().height(320.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(enabledSkills, key = { it.id }) { skill ->
              val selected = skill.id == activeSkillId
              Surface(
                modifier =
                  Modifier.fillMaxWidth().clickable {
                    onSelectSkill(skill.id)
                    if (promptInput.isBlank()) {
                      promptInput = "${skill.command} "
                    }
                    showSkillsSheet = false
                  },
                shape = RoundedCornerShape(14.dp),
                color =
                  if (selected) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                  else MaterialTheme.colorScheme.surfaceContainer,
                border =
                  BorderStroke(
                    1.dp,
                    if (selected) MaterialTheme.colorScheme.secondary
                    else MaterialTheme.colorScheme.outlineVariant,
                  ),
              ) {
                Row(
                  modifier = Modifier.padding(14.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                  ) {
                    Text(
                      text = skill.command,
                      style = MaterialTheme.typography.labelMedium,
                      color = MaterialTheme.colorScheme.onSecondaryContainer,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                  }
                  Spacer(modifier = Modifier.width(12.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(text = skill.name, style = MaterialTheme.typography.titleSmall)
                    Text(
                      text = skill.description,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }
          }
        }
        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }

  if (showSessionsSheet) {
    ModalBottomSheet(onDismissRequest = { showSessionsSheet = false }) {
      Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("Conversation Sessions", style = MaterialTheme.typography.titleLarge)
          TextButton(
            onClick = {
              showSessionsSheet = false
              onNewSession(activeAgent)
            }
          ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("New Session")
          }
        }
        Spacer(modifier = Modifier.height(8.dp))
        if (sessions.isEmpty()) {
          Text(
            text = "No saved sessions yet. Send a message to start your first session.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 24.dp),
          )
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxWidth().height(340.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(sessions, key = { it.id }) { session ->
              val isSelected = session.id == selectedSessionId
              Surface(
                modifier =
                  Modifier.fillMaxWidth().clickable {
                    onSelectSession(session)
                    showSessionsSheet = false
                  },
                shape = RoundedCornerShape(14.dp),
                color =
                  if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                  else MaterialTheme.colorScheme.surfaceContainer,
                border =
                  BorderStroke(
                    1.dp,
                    if (isSelected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant,
                  ),
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = session.title,
                      style = MaterialTheme.typography.titleSmall,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = "${session.agentName} • ${session.messageCount} turns",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.primary,
                    )
                    if (session.lastPreview.isNotBlank()) {
                      Text(
                        text = session.lastPreview,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                  }
                  IconButton(
                    onClick = { onDeleteSession(session.id) },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.DeleteOutline,
                      contentDescription = "Delete session",
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }
          }
        }
        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }

  if (showAgentSheet) {
    ModalBottomSheet(onDismissRequest = { showAgentSheet = false }) {
      Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Text("Select Agent Persona", style = MaterialTheme.typography.titleLarge)
        Spacer(modifier = Modifier.height(10.dp))
        LazyColumn(
          modifier = Modifier.fillMaxWidth().height(320.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(agents, key = { it.id }) { agent ->
            val selected = agent.id == activeAgent.id
            Surface(
              modifier =
                Modifier.fillMaxWidth().clickable {
                  onSelectAgent(agent)
                  showAgentSheet = false
                },
              shape = RoundedCornerShape(14.dp),
              color =
                if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                else MaterialTheme.colorScheme.surfaceContainer,
              border =
                BorderStroke(
                  1.dp,
                  if (selected) MaterialTheme.colorScheme.primary
                  else MaterialTheme.colorScheme.outlineVariant,
                ),
            ) {
              Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Box(
                  modifier =
                    Modifier.size(12.dp)
                      .clip(CircleShape)
                      .background(accentColorFor(AgentAccent.fromRaw(agent.accent)))
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(text = agent.name, style = MaterialTheme.typography.titleSmall)
                  Text(
                    text = agent.role,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                if (selected) {
                  Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Active agent",
                    tint = MaterialTheme.colorScheme.primary,
                  )
                }
              }
            }
          }
        }
        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }

  if (showModelSheet) {
    ModalBottomSheet(onDismissRequest = { showModelSheet = false }) {
      Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Text("Model & Offline Switching", style = MaterialTheme.typography.titleLarge)
        Text(
          text =
            if (isOnline) "Online • Cole can use cloud Gemini or switch offline anytime."
            else "Offline detected • Automatically using on-device engine.",
          style = MaterialTheme.typography.bodySmall,
          color = if (isOnline) com.example.ui.theme.AuraEmeraldLive else com.example.ui.theme.AuraAmberGlow,
        )
        Spacer(modifier = Modifier.height(12.dp))
        ModelOption.entries.forEach { option ->
          val selected = option == selectedModelOption
          Surface(
            modifier =
              Modifier.fillMaxWidth()
                .padding(vertical = 4.dp)
                .clickable {
                  onSelectModelOption(option)
                  showModelSheet = false
                }
                .testTag("select_model_${option.name.lowercase()}"),
            shape = RoundedCornerShape(14.dp),
            color =
              if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
              else MaterialTheme.colorScheme.surfaceContainer,
            border =
              BorderStroke(
                1.dp,
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outlineVariant,
              ),
          ) {
            Row(
              modifier = Modifier.padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(option.label, style = MaterialTheme.typography.titleSmall)
                Text(
                  text = option.description,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              if (selected) {
                Icon(
                  imageVector = Icons.Rounded.CheckCircle,
                  contentDescription = "Selected model",
                  tint = MaterialTheme.colorScheme.primary,
                )
              }
            }
          }
        }
        Spacer(modifier = Modifier.height(20.dp))
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProactiveBriefingBanner(
  briefing: ProactiveBriefing,
  isRefreshing: Boolean,
  onActNow: () -> Unit,
  onReadAloud: () -> Unit,
  onThumbsUp: () -> Unit,
  onThumbsDown: () -> Unit,
  onRefresh: () -> Unit,
  onDismiss: () -> Unit,
) {
  val urgency = BriefingUrgency.fromRaw(briefing.urgency)
  val domain = BriefingDomain.fromRaw(briefing.sceneDomain)
  val feedback = BriefingFeedback.fromRaw(briefing.feedback)
  val accentColor =
    when (urgency) {
      BriefingUrgency.ALERT -> MaterialTheme.colorScheme.error
      BriefingUrgency.FOCUS -> MaterialTheme.colorScheme.secondary
      BriefingUrgency.READY -> MaterialTheme.colorScheme.primary
    }

  Surface(
    modifier =
      Modifier.widthIn(max = 720.dp)
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 8.dp)
        .testTag("proactive_briefing_card"),
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surfaceContainer,
    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.5f)),
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = Icons.Rounded.NotificationsActive,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "${domain.name} • ${urgency.name} • ${briefing.confidence}%",
            style = MaterialTheme.typography.labelSmall,
            color = accentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = onRefresh,
            enabled = !isRefreshing,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("refresh_briefing_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Refresh,
              contentDescription = "Refresh proactive briefing",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(18.dp),
            )
          }
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("dismiss_briefing_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = "Dismiss proactive briefing",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }

      Text(text = briefing.headline, style = MaterialTheme.typography.titleMedium)
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = briefing.callout,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.height(10.dp))
      FilledTonalButton(
        onClick = onActNow,
        modifier = Modifier.testTag("act_on_briefing_button"),
      ) {
        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = briefing.suggestedPrompt,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Spacer(modifier = Modifier.height(4.dp))
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.Center,
      ) {
        IconButton(
          onClick = onThumbsUp,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("briefing_thumbs_up"),
        ) {
          Icon(
            imageVector = Icons.Rounded.ThumbUp,
            contentDescription = "Mark proactive suggestion helpful",
            tint =
              if (feedback == BriefingFeedback.ACCEPTED) AccentEmerald
              else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
          )
        }
        IconButton(
          onClick = onThumbsDown,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("briefing_thumbs_down"),
        ) {
          Icon(
            imageVector = Icons.Rounded.ThumbDown,
            contentDescription = "Mark proactive suggestion not helpful",
            tint =
              if (feedback == BriefingFeedback.REJECTED) MaterialTheme.colorScheme.error
              else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
          )
        }
        IconButton(
          onClick = onReadAloud,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("briefing_read_aloud"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
            contentDescription = "Read proactive briefing aloud",
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun ActiveGoalBanner(
  goal: ActiveGoalExecution,
  onContinue: () -> Unit,
  onStop: () -> Unit,
  onDismiss: () -> Unit,
) {
  val total = goal.steps.size.coerceAtLeast(1)
  val doneCount = goal.completedIndices.count { it in 0 until total }
  val progress = if (goal.done) 1f else doneCount.toFloat() / total.toFloat()

  Surface(
    modifier =
      Modifier.widthIn(max = 720.dp)
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 6.dp)
        .testTag("active_goal_banner"),
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
  ) {
    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
          Icon(
            imageVector = Icons.Rounded.Flag,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "GOAL • ${goal.title}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          if (goal.isRunning) {
            TextButton(onClick = onStop, modifier = Modifier.testTag("stop_goal_button")) {
              Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(15.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Stop", style = MaterialTheme.typography.labelSmall)
            }
          } else if (!goal.done) {
            TextButton(onClick = onContinue, modifier = Modifier.testTag("continue_goal_button")) {
              Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Continue", style = MaterialTheme.typography.labelSmall)
            }
          }
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("dismiss_goal_banner_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = "Dismiss active goal banner",
              modifier = Modifier.size(16.dp),
            )
          }
        }
      }
      LinearProgressIndicator(
        progress = { progress },
        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
        color = MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = "${doneCount}/$total steps • ${goal.statusLabel}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmptyConsoleHero(
  agent: AgentProfile,
  activeMemoryCount: Int,
  enabledSkills: List<AgentSkill>,
  showInlineQuickControls: Boolean,
  isVoiceActive: Boolean,
  isHandsFreeStandby: Boolean = false,
  wakeWord: String = "Cole",
  onOpenLiveVoice: () -> Unit,
  onQuickControl: (QuickControlAction) -> Unit,
  onInvokeSkill: (AgentSkill) -> Unit,
  onPrefillCommand: (String) -> Unit,
  onStarterPrompt: (String) -> Unit,
) {
  Column(
    modifier =
      Modifier.fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 18.dp, vertical = 14.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Floating glass example pills echoing the Aura mockup
    AuraUserUtterancePill(
      text = "Turn off the lights and play jazz",
      modifier = Modifier.clickable { onStarterPrompt("Turn off the lights and play jazz") },
    )
    AuraAssistantReplyPill(
      text = "I'm ready—talk naturally, change your mind mid-sentence, or chain requests.",
      showCheck = true,
    )

    Spacer(modifier = Modifier.height(6.dp))

    AuraVoiceOrb(
      isListening = isVoiceActive,
      isSpeaking = false,
      isThinking = false,
      orbSize = if (showInlineQuickControls) 114.dp else 136.dp,
      showWaveforms = true,
      onClick = onOpenLiveVoice,
    )

    val greeting =
      remember {
        when (java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)) {
          in 5..11 -> "Good morning"
          in 12..17 -> "Good afternoon"
          else -> "Good evening"
        }
      }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Text(
        text =
          when {
            isHandsFreeStandby && isVoiceActive -> "Hands-free • Say \"Hey $wakeWord\""
            isVoiceActive -> "Listening…"
            else -> "$greeting • I'm ${agent.name}"
          },
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text =
          if (isHandsFreeStandby && isVoiceActive) "No buttons needed — just speak naturally!"
          else "Speak naturally, I'm here to help!",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    AuraGradientPillButton(
      label = if (isVoiceActive && !isHandsFreeStandby) "Stop" else "Talk to ${agent.name}",
      isStopStyle = isVoiceActive && !isHandsFreeStandby,
      onClick = onOpenLiveVoice,
      modifier = Modifier.testTag("hero_live_voice_pill"),
    )

    // Quick slash & skill chips
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
      verticalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.padding(top = 4.dp),
    ) {
      AssistChip(
        onClick = { onPrefillCommand("/goal") },
        modifier = Modifier.testTag("hero_goal_chip"),
        label = { Text("/goal Objective", style = MaterialTheme.typography.labelSmall) },
        leadingIcon = {
          Icon(Icons.Rounded.Flag, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
        },
      )
      AssistChip(
        onClick = { onPrefillCommand("/learn") },
        modifier = Modifier.testTag("hero_learn_chip"),
        label = { Text("/learn Skill", style = MaterialTheme.typography.labelSmall) },
        leadingIcon = {
          Icon(Icons.Rounded.School, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.secondary)
        },
      )
      enabledSkills.take(2).forEach { skill ->
        AssistChip(
          onClick = { onInvokeSkill(skill) },
          label = { Text(skill.command, style = MaterialTheme.typography.labelSmall) },
          leadingIcon = {
            Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.secondary)
          },
        )
      }
    }

    if (showInlineQuickControls) {
      Spacer(modifier = Modifier.height(4.dp))
      QuickControlsPanel(
        compactGrid = true,
        onTrigger = onQuickControl,
        modifier = Modifier.fillMaxWidth(),
      )
    }

    Text(
      text = "Free forever • No subscription • $activeMemoryCount local memories ready",
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(6.dp))
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MessageCard(
  message: AgentMessage,
  agentName: String,
  isGeneratingPlan: Boolean,
  accessReaderMode: Boolean,
  onReadAloud: () -> Unit,
  onCopy: () -> Unit,
  onMakeMission: () -> Unit,
  onExtractMemory: () -> Unit,
  onLearnSkill: () -> Unit = {},
) {
  val isUser = message.role == "USER"
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
  ) {
    Surface(
      modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(if (isUser) 0.86f else 0.96f),
      shape =
        RoundedCornerShape(
          topStart = 18.dp,
          topEnd = 18.dp,
          bottomStart = if (isUser) 18.dp else 6.dp,
          bottomEnd = if (isUser) 6.dp else 18.dp,
        ),
      color =
        if (isUser) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainer,
      border =
        BorderStroke(
          1.dp,
          if (isUser) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
          else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
      Column(modifier = Modifier.padding(14.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            if (!isUser) {
              Icon(
                imageVector = Icons.Rounded.SmartToy,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(15.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
              text = if (isUser) "YOU" else agentName.uppercase(),
              style = MaterialTheme.typography.labelSmall,
              color =
                if (isUser) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.primary,
            )
            if (message.hasAttachment) {
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "[IMAGE]",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
              )
            }
          }
          if (!message.modelUsed.isNullOrBlank()) {
            Text(
              text = message.modelUsed,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = message.content,
          style =
            if (accessReaderMode) {
              MaterialTheme.typography.bodyLarge.copy(fontSize = 19.sp, lineHeight = 28.sp)
            } else {
              MaterialTheme.typography.bodyLarge
            },
          color =
            if (isUser) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurface,
        )

        if (!isUser) {
          Spacer(modifier = Modifier.height(10.dp))
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          Spacer(modifier = Modifier.height(4.dp))
          FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.Center,
          ) {
            TextButton(
              onClick = onReadAloud,
              modifier = Modifier.testTag("read_message_button"),
            ) {
              Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(15.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Read", style = MaterialTheme.typography.labelSmall)
            }
            TextButton(onClick = onCopy, enabled = !isGeneratingPlan) {
              Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Copy", style = MaterialTheme.typography.labelSmall)
            }
            TextButton(onClick = onMakeMission, enabled = !isGeneratingPlan) {
              Icon(
                Icons.AutoMirrored.Rounded.PlaylistAddCheck,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text("Mission", style = MaterialTheme.typography.labelSmall)
            }
            TextButton(onClick = onExtractMemory, enabled = !isGeneratingPlan) {
              Icon(
                Icons.Rounded.BookmarkAdd,
                contentDescription = null,
                modifier = Modifier.size(15.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text("Memory", style = MaterialTheme.typography.labelSmall)
            }
            TextButton(onClick = onLearnSkill, enabled = !isGeneratingPlan) {
              Icon(
                Icons.Rounded.School,
                contentDescription = null,
                modifier = Modifier.size(15.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text("Learn", style = MaterialTheme.typography.labelSmall)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun StreamingTurnCard(agentName: String, partialText: String?) {
  Surface(
    modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(0.96f),
    shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 6.dp),
    color = MaterialTheme.colorScheme.surfaceContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(
          modifier = Modifier.size(14.dp),
          strokeWidth = 2.dp,
          color = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = if (partialText == null) "${agentName.uppercase()} THINKING…" else "${agentName.uppercase()} STREAMING",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
        )
      }
      if (!partialText.isNullOrBlank()) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text = partialText,
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
    }
  }
}

fun accentColorFor(accent: AgentAccent): Color =
  when (accent) {
    AgentAccent.CYAN -> Color(0xFF2DD4BF)
    AgentAccent.AMBER -> Color(0xFFF59E0B)
    AgentAccent.EMERALD -> AccentEmerald
    AgentAccent.VIOLET -> AccentViolet
  }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExecutedActionsBanner(
  actions: List<ExecutedActionResult>,
  onOpenGoogleHome: () -> Unit,
  onDismiss: () -> Unit,
) {
  val hasGoogleHomeHandoff = actions.any { it.canOpenGoogleHome }
  Surface(
    modifier =
      Modifier.widthIn(max = 680.dp)
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 6.dp)
        .testTag("executed_actions_banner"),
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.38f)),
  ) {
    Column(modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = if (actions.size == 1) "Action Ready" else "${actions.size} Actions Executed",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSecondaryContainer,
          modifier = Modifier.weight(1f),
        )
        if (hasGoogleHomeHandoff) {
          FilledTonalButton(
            onClick = onOpenGoogleHome,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
            modifier = Modifier.testTag("open_google_home_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Home,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Google Home", style = MaterialTheme.typography.labelSmall)
          }
        }
        IconButton(
          onClick = onDismiss,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("dismiss_actions_banner_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = "Dismiss action summary",
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(18.dp),
          )
        }
      }
      Spacer(modifier = Modifier.height(6.dp))
      FlowRow(
        modifier = Modifier.padding(end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        actions.forEach { action ->
          Surface(
            shape = RoundedCornerShape(10.dp),
            color =
              if (action.succeeded) MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
              else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
          ) {
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
              Text(
                text = action.label,
                style = MaterialTheme.typography.labelSmall,
                color =
                  if (action.succeeded) MaterialTheme.colorScheme.onSurface
                  else MaterialTheme.colorScheme.onErrorContainer,
              )
              if (action.detail.isNotBlank()) {
                Text(
                  text = action.detail,
                  style = MaterialTheme.typography.bodySmall,
                  color =
                    if (action.succeeded) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onErrorContainer,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }
    }
  }
}

private suspend fun decodeScaledBitmap(context: Context, uri: Uri): Bitmap? =
  withContext(Dispatchers.IO) {
    try {
      val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, boundsOpts)
      }
      val maxDim = max(boundsOpts.outWidth, boundsOpts.outHeight)
      var sampleSize = 1
      while (maxDim / sampleSize > 1280) {
        sampleSize *= 2
      }
      val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
      context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, decodeOpts)
      }
    } catch (_: Exception) {
      null
    }
  }
