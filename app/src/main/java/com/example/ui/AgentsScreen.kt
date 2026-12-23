package com.example.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AgentAccent
import com.example.data.AgentProfile
import com.example.data.BriefingFeedback
import com.example.data.ProactiveBriefing
import com.example.proactive.ProactiveNotificationHelper
import com.example.proactive.ProactivePreferences
import android.content.pm.PackageManager
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.runtime.DisposableEffect
import androidx.core.content.ContextCompat
import com.example.actions.ApprovalStatus
import com.example.actions.BackgroundApprovalManager
import com.example.actions.PendingApprovalStore
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.ModelOption
import com.example.proactive.AppThemeMode
import com.example.proactive.ResponseCalibration
import com.example.ui.theme.LocalIsDarkTheme
import com.example.viewmodel.DataState
import com.example.voice.ColeAvatarOverlayManager
import com.example.voice.ColeBackgroundService

@Composable
fun AgentsScreen(
  userDisplayName: String?,
  userEmail: String?,
  agentsState: DataState<List<AgentProfile>>,
  briefings: List<ProactiveBriefing> = emptyList(),
  selectedAgentId: String?,
  isGeneratingBriefing: Boolean,
  isLocalOnly: Boolean = false,
  accessReaderMode: Boolean = false,
  responseCalibration: ResponseCalibration = ResponseCalibration(),
  onToggleAccessReaderMode: (Boolean) -> Unit = {},
  onUpdateResponseCalibration: (ResponseCalibration) -> Unit = {},
  onRunProactiveBriefingNow: (String) -> Unit,
  onUseAgentInConsole: (AgentProfile) -> Unit,
  onSaveAgent: (String?, String, String, String, AgentAccent, Boolean) -> Unit,
  onDeleteAgent: (String) -> Unit,
  onSignInForSync: () -> Unit = {},
  onSignOut: () -> Unit,
  isOnline: Boolean = true,
  globalModelOption: ModelOption = ModelOption.AUTO,
  agentModelOverrides: Map<String, ModelOption> = emptyMap(),
  onSelectGlobalModel: (ModelOption) -> Unit = {},
  onSaveAgentModel: (String, ModelOption) -> Unit = { _, _ -> },
  themeMode: AppThemeMode = AppThemeMode.DARK,
  onChangeThemeMode: (AppThemeMode) -> Unit = {},
  onSelectVoicePersona: (com.example.ai.VoicePersona) -> Unit = {},
  memories: List<com.example.data.AgentMemory> = emptyList(),
  handsFreeAlwaysListen: Boolean = true,
  onToggleHandsFreeAlwaysListen: (Boolean) -> Unit = {},
  autoContinueVoice: Boolean = true,
  onToggleAutoContinueVoice: (Boolean) -> Unit = {},
  preferOfflineRecognition: Boolean = false,
  onTogglePreferOfflineRecognition: (Boolean) -> Unit = {},
  backgroundSpokenReply: Boolean = true,
  onToggleBackgroundSpokenReply: (Boolean) -> Unit = {},
  customWakeWord: String = "Cole",
  onChangeCustomWakeWord: (String) -> Unit = {},
  onSetVoiceTestMicExclusive: (Boolean) -> Unit = {},
  onVoiceProfileChanged: (com.example.audio.VoicePrintProfile?) -> Unit = {},
) {
  val context = LocalContext.current
  var editingAgent by remember { mutableStateOf<AgentProfile?>(null) }
  var showEditor by remember { mutableStateOf(false) }

  var autoBriefingEnabled by remember {
    mutableStateOf(ProactivePreferences.isAutoBriefingEnabled(context))
  }
  var dailyNudgeEnabled by remember {
    mutableStateOf(ProactivePreferences.isDailyNudgeEnabled(context))
  }
  var notificationStatusHint by remember { mutableStateOf<String?>(null) }

  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        ProactivePreferences.setDailyNudgeEnabled(context, true)
        dailyNudgeEnabled = true
        ProactiveNotificationHelper.scheduleDailyCheckIn(context, true)
        ProactiveNotificationHelper.showCheckInNotification(
          context = context,
          title = "Proactive Check-Ins Enabled",
          body = "Relay Agent will send daily check-in nudges for your open missions.",
        )
        notificationStatusHint = "Daily proactive check-ins scheduled for 9:00 AM."
      } else {
        ProactivePreferences.setDailyNudgeEnabled(context, false)
        dailyNudgeEnabled = false
        notificationStatusHint = "Notification permission denied. In-app proactive briefings remain active."
      }
    }

  Box(
    modifier = Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Transparent),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(modifier = Modifier.widthIn(max = 760.dp).fillMaxSize()) {
      // Account Header — Free Forever, No Subscription
      val isDarkHeader = LocalIsDarkTheme.current
      Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        shape = RoundedCornerShape(20.dp),
        color = if (isDarkHeader) androidx.compose.ui.graphics.Color(0xB8111738) else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, if (isDarkHeader) com.example.ui.theme.AuraGlassBorder else MaterialTheme.colorScheme.outlineVariant),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Surface(
              modifier = Modifier.size(44.dp),
              shape = CircleShape,
              color = MaterialTheme.colorScheme.primaryContainer,
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Rounded.Person,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
              }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
              Text(
                text =
                  if (isLocalOnly) "Free Forever • On-Device"
                  else userDisplayName?.takeIf { it.isNotBlank() } ?: "Relay Operator",
                style = MaterialTheme.typography.titleMedium,
              )
              Text(
                text =
                  if (isLocalOnly) "No subscription • No sign-up required"
                  else "${userEmail?.takeIf { it.isNotBlank() } ?: "Synced Google Account"} • No subscription",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          if (isLocalOnly) {
            OutlinedButton(
              onClick = onSignInForSync,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("sign_in_sync_button"),
            ) {
              Text("Sync")
            }
          } else {
            OutlinedButton(
              onClick = onSignOut,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("sign_out_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.Logout,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(stringResource(id = R.string.sign_out_label))
            }
          }
        }
      }

      when (agentsState) {
        is DataState.Loading -> {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
          }
        }
        is DataState.Error -> {
          Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
              text = agentsState.message,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.error,
            )
          }
        }
        is DataState.Success -> {
          val agents = agentsState.data
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            item {
              AppearanceAndPrivacyCard(
                themeMode = themeMode,
                onChangeThemeMode = onChangeThemeMode,
              )
            }

            item {
              AdaptiveBrainCard(
                memories = memories,
                onVoicePersonaSelected = onSelectVoicePersona,
              )
            }

            item {
              BackgroundColeCard(
                handsFreeAlwaysListen = handsFreeAlwaysListen,
                onToggleHandsFreeAlwaysListen = onToggleHandsFreeAlwaysListen,
                autoContinueVoice = autoContinueVoice,
                onToggleAutoContinueVoice = onToggleAutoContinueVoice,
                preferOfflineRecognition = preferOfflineRecognition,
                onTogglePreferOfflineRecognition = onTogglePreferOfflineRecognition,
                backgroundSpokenReply = backgroundSpokenReply,
                onToggleBackgroundSpokenReply = onToggleBackgroundSpokenReply,
                customWakeWord = customWakeWord,
                onChangeCustomWakeWord = onChangeCustomWakeWord,
              )
            }

            item {
              VoiceCalibrationCard(
                defaultOwnerName = userDisplayName.orEmpty(),
                onSetMicExclusive = onSetVoiceTestMicExclusive,
                onProfileChanged = onVoiceProfileChanged,
              )
            }

            item {
              BackgroundApprovalsCard()
            }

            item {
              OnlineOfflineModelCard(
                isOnline = isOnline,
                globalModelOption = globalModelOption,
                onSelectGlobalModel = onSelectGlobalModel,
              )
            }

            item {
              val acceptedCount =
                remember(briefings) {
                  briefings.count { it.feedback == BriefingFeedback.ACCEPTED.name }
                }
              val rejectedCount =
                remember(briefings) {
                  briefings.count { it.feedback == BriefingFeedback.REJECTED.name }
                }
              ProactiveControlsCard(
                autoBriefingEnabled = autoBriefingEnabled,
                dailyNudgeEnabled = dailyNudgeEnabled,
                accessReaderMode = accessReaderMode,
                isGeneratingBriefing = isGeneratingBriefing,
                acceptedCount = acceptedCount,
                rejectedCount = rejectedCount,
                statusHint = notificationStatusHint,
                onToggleAutoBriefing = { next ->
                  autoBriefingEnabled = next
                  ProactivePreferences.setAutoBriefingEnabled(context, next)
                },
                onToggleAccessReaderMode = onToggleAccessReaderMode,
                onToggleDailyNudge = { next ->
                  notificationStatusHint = null
                  if (!next) {
                    dailyNudgeEnabled = false
                    ProactivePreferences.setDailyNudgeEnabled(context, false)
                    ProactiveNotificationHelper.scheduleDailyCheckIn(context, false)
                  } else if (
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                      !ProactiveNotificationHelper.hasNotificationPermission(context)
                  ) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                  } else {
                    dailyNudgeEnabled = true
                    ProactivePreferences.setDailyNudgeEnabled(context, true)
                    ProactiveNotificationHelper.scheduleDailyCheckIn(context, true)
                    ProactiveNotificationHelper.showCheckInNotification(
                      context = context,
                      title = "Proactive Check-Ins Enabled",
                      body = "Relay Agent will send daily check-in nudges for your open missions.",
                    )
                    notificationStatusHint = "Daily proactive check-ins scheduled for 9:00 AM."
                  }
                },
                onRunNow = onRunProactiveBriefingNow,
              )
            }

            item {
              ResponseCalibrationCard(
                calibration = responseCalibration,
                onUpdate = onUpdateResponseCalibration,
              )
            }

            item {
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = "Agent Personas",
                style = MaterialTheme.typography.titleLarge,
              )
              Text(
                text = "Customize specialized system directives for coding, ops, planning, or research.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }

            items(agents, key = { it.id }) { agent ->
              val isSelected = agent.id == selectedAgentId || (selectedAgentId == null && agent.pinned)
              AgentCard(
                agent = agent,
                isSelected = isSelected,
                canDelete = agents.size > 1,
                onUseInConsole = { onUseAgentInConsole(agent) },
                onEdit = {
                  editingAgent = agent
                  showEditor = true
                },
                onDelete = { onDeleteAgent(agent.id) },
              )
              val assignedModel = agentModelOverrides[agent.id] ?: globalModelOption
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Text(
                  text = "Model:",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ModelOption.entries.forEach { opt ->
                  FilterChip(
                    selected = assignedModel == opt,
                    onClick = { onSaveAgentModel(agent.id, opt) },
                    label = { Text(opt.shortLabel, style = MaterialTheme.typography.labelSmall) },
                  )
                }
              }
            }
          }
        }
      }
    }

    ExtendedFloatingActionButton(
      onClick = {
        editingAgent = null
        showEditor = true
      },
      modifier =
        Modifier.align(Alignment.BottomEnd)
          .padding(20.dp)
          .testTag("add_agent_button"),
      containerColor = MaterialTheme.colorScheme.primary,
      contentColor = MaterialTheme.colorScheme.onPrimary,
      icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
      text = { Text("New Agent") },
    )
  }

  if (showEditor) {
    val existing = editingAgent
    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var role by remember(existing) { mutableStateOf(existing?.role.orEmpty()) }
    var prompt by remember(existing) { mutableStateOf(existing?.systemPrompt.orEmpty()) }
    var accent by remember(existing) { mutableStateOf(AgentAccent.fromRaw(existing?.accent)) }
    var pinned by remember(existing) { mutableStateOf(existing?.pinned ?: false) }

    AlertDialog(
      onDismissRequest = { showEditor = false },
      title = { Text(if (existing == null) "Create Agent Persona" else "Edit Agent Persona") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Agent Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("agent_name_input"),
          )
          OutlinedTextField(
            value = role,
            onValueChange = { role = it },
            label = { Text("Role Tagline") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            AgentAccent.entries.forEach { acc ->
              FilterChip(
                selected = accent == acc,
                onClick = { accent = acc },
                label = { Text(acc.label) },
              )
            }
          }
          OutlinedTextField(
            value = prompt,
            onValueChange = { prompt = it },
            label = { Text("System Directive") },
            minLines = 3,
            maxLines = 6,
            modifier = Modifier.fillMaxWidth(),
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text("Default pinned agent", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = pinned, onCheckedChange = { pinned = it })
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (name.isNotBlank() && role.isNotBlank() && prompt.isNotBlank()) {
              onSaveAgent(existing?.id, name, role, prompt, accent, pinned)
              showEditor = false
            }
          },
          enabled = name.isNotBlank() && role.isNotBlank() && prompt.isNotBlank(),
          modifier = Modifier.testTag("save_agent_button"),
        ) {
          Text("Save")
        }
      },
      dismissButton = {
        TextButton(onClick = { showEditor = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
private fun OnlineOfflineModelCard(
  isOnline: Boolean,
  globalModelOption: ModelOption,
  onSelectGlobalModel: (ModelOption) -> Unit,
) {
  val isDark = LocalIsDarkTheme.current
  Surface(
    modifier = Modifier.fillMaxWidth().testTag("online_offline_model_card"),
    shape = RoundedCornerShape(20.dp),
    color = if (isDark) androidx.compose.ui.graphics.Color(0xB8111738) else MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, if (isDark) com.example.ui.theme.AuraGlassBorder else MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text("Online / Offline & Models", style = MaterialTheme.typography.titleMedium)
        AuraStatusPill(
          text = if (isOnline) "Online" else "Offline",
          isActive = isOnline,
        )
      }
      Text(
        text =
          if (globalModelOption == ModelOption.AUTO)
            "Auto-switching active: Hydrogen for deep reasoning/vision, Flash-Lite for fast chat/voice, and On-Device Offline Engine whenever internet drops."
          else globalModelOption.description,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        ModelOption.entries.forEach { option ->
          FilterChip(
            selected = globalModelOption == option,
            onClick = { onSelectGlobalModel(option) },
            modifier = Modifier.testTag("settings_model_${option.name.lowercase()}"),
            label = { Text(option.shortLabel, style = MaterialTheme.typography.labelSmall) },
          )
        }
      }
    }
  }
}

@Composable
private fun BackgroundColeCard(
  handsFreeAlwaysListen: Boolean = true,
  onToggleHandsFreeAlwaysListen: (Boolean) -> Unit = {},
  autoContinueVoice: Boolean = true,
  onToggleAutoContinueVoice: (Boolean) -> Unit = {},
  preferOfflineRecognition: Boolean = false,
  onTogglePreferOfflineRecognition: (Boolean) -> Unit = {},
  backgroundSpokenReply: Boolean = true,
  onToggleBackgroundSpokenReply: (Boolean) -> Unit = {},
  customWakeWord: String = "Cole",
  onChangeCustomWakeWord: (String) -> Unit = {},
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val isRunning by ColeBackgroundService.isRunning.collectAsStateWithLifecycle()
  var wakeEnabled by remember { mutableStateOf(ProactivePreferences.isBackgroundWakeEnabled(context)) }
  var canOverlay by remember { mutableStateOf(ColeAvatarOverlayManager.canDrawOverlay(context)) }
  var hasMicPermission by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    )
  }
  var statusNote by remember { mutableStateOf<String?>(null) }
  var wakeWordDraft by remember(customWakeWord) { mutableStateOf(customWakeWord) }
  var pendingMicAction by remember { mutableStateOf<String?>(null) }

  // Refresh permissions whenever user returns from system settings
  DisposableEffect(lifecycleOwner) {
    val obs = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        canOverlay = ColeAvatarOverlayManager.canDrawOverlay(context)
        hasMicPermission =
          ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
      }
    }
    lifecycleOwner.lifecycle.addObserver(obs)
    onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
  }

  val permsLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
      val micOk = results[Manifest.permission.RECORD_AUDIO] == true
      hasMicPermission = micOk
      if (micOk) {
        if (pendingMicAction == "in_app") {
          onToggleHandsFreeAlwaysListen(true)
          statusNote = "Hands-free active! Just say \"Hey $customWakeWord\"—no buttons needed."
        } else {
          ProactivePreferences.setBackgroundWakeEnabled(context, true)
          wakeEnabled = true
          ColeBackgroundService.start(context)
          statusNote = "Background listener active. Say \"Hey $customWakeWord\" anytime."
        }
      } else {
        if (pendingMicAction == "in_app") {
          onToggleHandsFreeAlwaysListen(false)
        } else {
          ProactivePreferences.setBackgroundWakeEnabled(context, false)
          wakeEnabled = false
        }
        statusNote = "Microphone permission is required for hands-free voice activation."
      }
      pendingMicAction = null
    }

  val isDark = LocalIsDarkTheme.current
  val anyActive = isRunning || (handsFreeAlwaysListen && hasMicPermission)
  Surface(
    modifier = Modifier.fillMaxWidth().testTag("background_cole_card"),
    shape = RoundedCornerShape(20.dp),
    color = if (isDark) androidx.compose.ui.graphics.Color(0xB8111738) else MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, if (isDark) com.example.ui.theme.AuraGlassBorder else MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
          Icon(
            imageVector = Icons.Rounded.Mic,
            contentDescription = null,
            tint = com.example.ui.theme.AuraCyanBright,
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text("Hands-Free Voice Activation", style = MaterialTheme.typography.titleMedium)
        }
        AuraStatusPill(
          text =
            when {
              !hasMicPermission -> "Mic Needed"
              isRunning -> "Background On"
              handsFreeAlwaysListen -> "Active"
              else -> "Off"
            },
          isActive = anyActive,
        )
      }

      Text(
        text = "Speak naturally with zero button presses. Say \"Hey $customWakeWord\" to wake, ask your request right away, or say \"stop listening\" to pause.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      if (!hasMicPermission) {
        Button(
          onClick = {
            pendingMicAction = "in_app"
            val req =
              buildList {
                add(Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                  add(Manifest.permission.POST_NOTIFICATIONS)
                }
              }.toTypedArray()
            permsLauncher.launch(req)
          },
          modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("grant_hands_free_mic_button"),
        ) {
          Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Enable Microphone Once for Hands-Free")
        }
      }

      // 1. In-app zero-touch always listen
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Always listen in app", style = MaterialTheme.typography.titleSmall)
          Text(
            text = "Activates automatically when app opens—no tap needed",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(
          checked = handsFreeAlwaysListen,
          modifier = Modifier.testTag("hands_free_always_listen_switch"),
          onCheckedChange = { enable ->
            if (enable && !hasMicPermission) {
              pendingMicAction = "in_app"
              permsLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
            } else {
              onToggleHandsFreeAlwaysListen(enable)
              statusNote =
                if (enable) "In-app hands-free enabled. Say \"Hey $customWakeWord\" anytime."
                else "In-app hands-free paused."
            }
          },
        )
      }

      // 2. Auto-listen after replies
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Auto-listen after replies", style = MaterialTheme.typography.titleSmall)
          Text(
            text = "Pauses while Cole speaks, then resumes automatically",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(
          checked = autoContinueVoice,
          modifier = Modifier.testTag("hands_free_auto_continue_switch"),
          onCheckedChange = onToggleAutoContinueVoice,
        )
      }

      // 3. Spoken replies in background
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Speak replies out loud", style = MaterialTheme.typography.titleSmall)
          Text(
            text = "Confirm actions and answer hands-free in background",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(
          checked = backgroundSpokenReply,
          modifier = Modifier.testTag("hands_free_bg_tts_switch"),
          onCheckedChange = onToggleBackgroundSpokenReply,
        )
      }

      // 4. Prefer offline on-device speech recognition
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Prefer on-device recognition", style = MaterialTheme.typography.titleSmall)
          Text(
            text = "Private local speech recognition when available",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(
          checked = preferOfflineRecognition,
          modifier = Modifier.testTag("hands_free_offline_stt_switch"),
          onCheckedChange = onTogglePreferOfflineRecognition,
        )
      }

      // 5. Wake Word Customization
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Wake word (\"Hey ___\")", style = MaterialTheme.typography.labelMedium)
        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          listOf("Cole", "Nova", "Relay").forEach { preset ->
            FilterChip(
              selected = customWakeWord.equals(preset, ignoreCase = true),
              onClick = {
                wakeWordDraft = preset
                onChangeCustomWakeWord(preset)
              },
              label = { Text(preset) },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("wake_preset_${preset.lowercase()}"),
            )
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedTextField(
            value = wakeWordDraft,
            onValueChange = { wakeWordDraft = it.take(24) },
            singleLine = true,
            label = { Text("Custom wake word") },
            modifier = Modifier.weight(1f).testTag("hands_free_wake_word_input"),
          )
          OutlinedButton(
            onClick = {
              val clean = wakeWordDraft.trim().ifEmpty { "Cole" }
              wakeWordDraft = clean
              onChangeCustomWakeWord(clean)
              statusNote = "Wake word updated to \"Hey $clean\"."
            },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("save_wake_word_button"),
          ) {
            Text("Save")
          }
        }
      }

      // 6. Background service toggle
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Run in background", style = MaterialTheme.typography.titleSmall)
          Text(
            text =
              if (isRunning) "Active • say \"Hey $customWakeWord\" even outside the app"
              else "Off until you turn it on",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(
          checked = wakeEnabled || isRunning,
          modifier = Modifier.testTag("background_cole_switch"),
          onCheckedChange = { enable ->
            statusNote = null
            if (!enable) {
              ProactivePreferences.setBackgroundWakeEnabled(context, false)
              wakeEnabled = false
              ColeBackgroundService.stop(context)
            } else {
              val hasMic =
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                  PackageManager.PERMISSION_GRANTED
              val needNotif =
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                  ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED
              if (hasMic && !needNotif) {
                ProactivePreferences.setBackgroundWakeEnabled(context, true)
                wakeEnabled = true
                ColeBackgroundService.start(context)
                statusNote = "Cole is listening hands-free in the background."
              } else {
                pendingMicAction = "background"
                val req =
                  buildList {
                    add(Manifest.permission.RECORD_AUDIO)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                      add(Manifest.permission.POST_NOTIFICATIONS)
                    }
                  }.toTypedArray()
                permsLauncher.launch(req)
              }
            }
          },
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.Layers,
          contentDescription = null,
          tint = if (canOverlay) com.example.ui.theme.AuraEmeraldLive else com.example.ui.theme.AuraAmberGlow,
          modifier = Modifier.size(18.dp),
        )
        Text(
          text = if (canOverlay) "Home-screen avatar allowed" else "Allow display over apps for home-screen avatar",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.weight(1f),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (!canOverlay) {
          Button(
            onClick = { ColeAvatarOverlayManager.openOverlayPermissionSettings(context) },
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("enable_overlay_button"),
          ) {
            Text("Enable Overlay")
          }
        }
        OutlinedButton(
          onClick = {
            if (ColeAvatarOverlayManager.show(context, "Cole • Hey! Tap to talk")) {
              statusNote = "Cole avatar shown! Press Home to see it floating on your device."
            } else {
              ColeAvatarOverlayManager.openOverlayPermissionSettings(context)
              statusNote = "Grant 'Display over other apps' so Cole can float on your home screen."
            }
          },
          modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("preview_cole_avatar_button"),
        ) {
          Text("Preview Avatar")
        }
      }

      if (!statusNote.isNullOrBlank()) {
        Text(
          text = statusNote.orEmpty(),
          style = MaterialTheme.typography.labelSmall,
          color = com.example.ui.theme.AuraCyanBright,
        )
      }
    }
  }
}

@Composable
private fun BackgroundApprovalsCard() {
  val context = LocalContext.current
  val requests by PendingApprovalStore.requests.collectAsStateWithLifecycle()
  var requireApproval by remember {
    mutableStateOf(ProactivePreferences.isBackgroundApprovalRequired(context))
  }
  var feedbackNote by remember { mutableStateOf<String?>(null) }

  val pending = remember(requests) { requests.filter { it.status == ApprovalStatus.PENDING } }
  val resolvedCount = remember(requests) { requests.count { it.status != ApprovalStatus.PENDING } }

  androidx.compose.runtime.LaunchedEffect(Unit) {
    PendingApprovalStore.ensureLoaded(context)
  }

  val isDark = LocalIsDarkTheme.current
  Surface(
    modifier = Modifier.fillMaxWidth().testTag("background_approvals_card"),
    shape = RoundedCornerShape(20.dp),
    color = if (isDark) androidx.compose.ui.graphics.Color(0xB8111738) else MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, if (isDark) com.example.ui.theme.AuraGlassBorder else MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
          Icon(
            imageVector = Icons.Rounded.VerifiedUser,
            contentDescription = null,
            tint = com.example.ui.theme.AuraCyanBright,
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text("Background Approval", style = MaterialTheme.typography.titleMedium)
        }
        AuraStatusPill(
          text = if (pending.isNotEmpty()) "${pending.size} pending" else "Ready",
          isActive = pending.isNotEmpty() || requireApproval,
        )
      }

      Text(
        text = "Approve or deny actions Cole requests while running in the background directly from your notification shade or right here.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Require approval", style = MaterialTheme.typography.titleSmall)
          Text(
            text = if (requireApproval) "Ask before running background actions" else "Background actions run immediately",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(
          checked = requireApproval,
          modifier = Modifier.testTag("background_approval_switch"),
          onCheckedChange = { enabled ->
            requireApproval = enabled
            ProactivePreferences.setBackgroundApprovalRequired(context, enabled)
            feedbackNote =
              if (enabled) "Background actions now ask for Approve / Deny first."
              else "Background actions can execute without waiting for approval."
          },
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = {
            BackgroundApprovalManager.sendTestApproval(context)
            feedbackNote = "Sent a test approval request—check your notification shade or the queue below."
          },
          modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("send_test_approval_button"),
        ) {
          Text("Test Approval")
        }
        if (resolvedCount > 0) {
          TextButton(
            onClick = {
              PendingApprovalStore.clearResolved(context)
              feedbackNote = "Cleared resolved approval history."
            },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("clear_approvals_button"),
          ) {
            Text("Clear ($resolvedCount)")
          }
        }
      }

      if (pending.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          pending.forEach { req ->
              Surface(
                modifier = Modifier.fillMaxWidth().testTag("approval_item_${req.id}"),
                shape = RoundedCornerShape(14.dp),
                color = if (isDark) androidx.compose.ui.graphics.Color(0x660A0F29) else MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, com.example.ui.theme.AuraCyanBright.copy(alpha = 0.45f)),
              ) {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                  text = "${req.source} • ${req.title}",
                  style = MaterialTheme.typography.titleSmall,
                )
                Text(
                  text = req.detail,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Button(
                    onClick = {
                      val res = BackgroundApprovalManager.approve(context, req.id, postResultNotif = false)
                      feedbackNote = "Approved: ${res.detail}"
                    },
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("approve_btn_${req.id}"),
                  ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Approve")
                  }
                  OutlinedButton(
                    onClick = {
                      BackgroundApprovalManager.deny(context, req.id)
                      feedbackNote = "Denied: ${req.title}"
                    },
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("deny_btn_${req.id}"),
                  ) {
                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Deny")
                  }
                }
              }
            }
          }
        }
      }

      if (!feedbackNote.isNullOrBlank()) {
        Text(
          text = feedbackNote.orEmpty(),
          style = MaterialTheme.typography.labelSmall,
          color = com.example.ui.theme.AuraCyanBright,
        )
      }
    }
  }
}

@Composable
private fun AppearanceAndPrivacyCard(
  themeMode: AppThemeMode,
  onChangeThemeMode: (AppThemeMode) -> Unit,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val isDark = LocalIsDarkTheme.current

  fun checkMic() =
    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
      PackageManager.PERMISSION_GRANTED
  fun checkNotif() = ProactiveNotificationHelper.hasNotificationPermission(context)
  fun checkOverlay() = ColeAvatarOverlayManager.canDrawOverlay(context)

  var micGranted by remember { mutableStateOf(checkMic()) }
  var notifGranted by remember { mutableStateOf(checkNotif()) }
  var overlayGranted by remember { mutableStateOf(checkOverlay()) }

  DisposableEffect(lifecycleOwner) {
    val obs = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        micGranted = checkMic()
        notifGranted = checkNotif()
        overlayGranted = checkOverlay()
      }
    }
    lifecycleOwner.lifecycle.addObserver(obs)
    onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
  }

  Surface(
    modifier = Modifier.fillMaxWidth().testTag("appearance_privacy_card"),
    shape = RoundedCornerShape(20.dp),
    color = if (isDark) androidx.compose.ui.graphics.Color(0xB8111738) else MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, if (isDark) com.example.ui.theme.AuraGlassBorder else MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text("Appearance & Privacy", style = MaterialTheme.typography.titleMedium)
      Text(
        text = "Switch between Dark (Aura), Light (Minimal), or System appearance, and review live device permissions.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        AppThemeMode.entries.forEach { mode ->
          FilterChip(
            selected = themeMode == mode,
            onClick = { onChangeThemeMode(mode) },
            modifier = Modifier.testTag("theme_chip_${mode.name.lowercase()}"),
            label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
          )
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        PermissionStatusRow("Microphone", micGranted)
        PermissionStatusRow("Notifications", notifGranted)
        PermissionStatusRow("Home-Screen Avatar Overlay", overlayGranted)
      }

      OutlinedButton(
        onClick = {
          val intent =
            android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
              data = android.net.Uri.fromParts("package", context.packageName, null)
              addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
          runCatching { context.startActivity(intent) }
        },
        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("open_app_permissions_button"),
      ) {
        Text("Manage App Permissions")
      }
    }
  }
}

@Composable
private fun PermissionStatusRow(label: String, granted: Boolean) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurface,
    )
    Text(
      text = if (granted) "Allowed" else "Off",
      style = MaterialTheme.typography.labelSmall,
      color = if (granted) com.example.ui.theme.AuraEmeraldLive else MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun ProactiveControlsCard(
  autoBriefingEnabled: Boolean,
  dailyNudgeEnabled: Boolean,
  accessReaderMode: Boolean,
  isGeneratingBriefing: Boolean,
  acceptedCount: Int,
  rejectedCount: Int,
  statusHint: String?,
  onToggleAutoBriefing: (Boolean) -> Unit,
  onToggleAccessReaderMode: (Boolean) -> Unit,
  onToggleDailyNudge: (Boolean) -> Unit,
  onRunNow: (String) -> Unit,
) {
  var sceneNote by remember { mutableStateOf("") }
  val totalRated = acceptedCount + rejectedCount
  val precisionText =
    if (totalRated == 0) "Rate check-ins in Console to tune precision"
    else "Reward alignment: $acceptedCount helpful • $rejectedCount rejected (${acceptedCount * 100 / totalRated}%)"

  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surfaceContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.NotificationsActive,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text("Proactive Agent", style = MaterialTheme.typography.titleMedium)
        }
        OutlinedButton(
          onClick = {
            onRunNow(sceneNote.trim())
            sceneNote = ""
          },
          enabled = !isGeneratingBriefing,
          modifier = Modifier.testTag("run_proactive_now_button"),
        ) {
          Text(if (isGeneratingBriefing) "Analyzing…" else "Check-In Now")
        }
      }

      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = precisionText,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.secondary,
        modifier = Modifier.testTag("proactive_precision_label"),
      )

      Spacer(modifier = Modifier.height(10.dp))
      OutlinedTextField(
        value = sceneNote,
        onValueChange = { sceneNote = it },
        label = { Text("Current focus / scene note (optional)") },
        placeholder = { Text("e.g. Debugging Gradle build or drafting release notes") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("proactive_scene_input"),
      )

      Spacer(modifier = Modifier.height(10.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Auto-Briefing on Launch", style = MaterialTheme.typography.bodyMedium)
          Text(
            text = "Analyze open missions & memories when opening Console",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(checked = autoBriefingEnabled, onCheckedChange = onToggleAutoBriefing)
      }

      Spacer(modifier = Modifier.height(8.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Daily Check-In Notification", style = MaterialTheme.typography.bodyMedium)
          Text(
            text = "Send a morning mobile nudge to review active missions",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(
          checked = dailyNudgeEnabled,
          onCheckedChange = onToggleDailyNudge,
          modifier = Modifier.testTag("daily_nudge_switch"),
        )
      }

      Spacer(modifier = Modifier.height(8.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Accessible Reader Mode", style = MaterialTheme.typography.bodyMedium)
          Text(
            text = "Larger typography and taller line spacing for reading & TTS",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(
          checked = accessReaderMode,
          onCheckedChange = onToggleAccessReaderMode,
          modifier = Modifier.testTag("access_reader_mode_switch"),
        )
      }

      if (!statusHint.isNullOrBlank()) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text = statusHint,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.primary,
        )
      }
    }
  }
}

@Composable
private fun ResponseCalibrationCard(
  calibration: ResponseCalibration,
  onUpdate: (ResponseCalibration) -> Unit,
) {
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surfaceContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = Icons.Rounded.Tune,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text("Response Calibration", style = MaterialTheme.typography.titleMedium)
      }
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = "Tune tone and candor for replies. Standard safety protections always stay enabled.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Spacer(modifier = Modifier.height(10.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Curb Sycophancy", style = MaterialTheme.typography.bodyMedium)
          Text(
            text = "Challenge flawed premises with evidence instead of flattering",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(
          checked = calibration.antiSycophancy,
          onCheckedChange = { onUpdate(calibration.copy(antiSycophancy = it)) },
          modifier = Modifier.testTag("cal_anti_sycophancy_switch"),
        )
      }

      Spacer(modifier = Modifier.height(8.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Zero-Fluff / Trim Slop", style = MaterialTheme.typography.bodyMedium)
          Text(
            text = "Skip filler intros, emojis, and generic sign-offs",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(
          checked = calibration.zeroFluff,
          onCheckedChange = { onUpdate(calibration.copy(zeroFluff = it)) },
          modifier = Modifier.testTag("cal_zero_fluff_switch"),
        )
      }

      Spacer(modifier = Modifier.height(8.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Direct Critique", style = MaterialTheme.typography.bodyMedium)
          Text(
            text = "Surface trade-offs, weak spots, and failure modes plainly",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(
          checked = calibration.directCritique,
          onCheckedChange = { onUpdate(calibration.copy(directCritique = it)) },
          modifier = Modifier.testTag("cal_direct_critique_switch"),
        )
      }
    }
  }
}

@Composable
private fun AgentCard(
  agent: AgentProfile,
  isSelected: Boolean,
  canDelete: Boolean,
  onUseInConsole: () -> Unit,
  onEdit: () -> Unit,
  onDelete: () -> Unit,
) {
  val accentColor = accentColorFor(AgentAccent.fromRaw(agent.accent))
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surfaceContainer,
    border =
      BorderStroke(
        1.dp,
        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
      ),
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
          Box(
            modifier = Modifier.size(12.dp).clip(CircleShape).background(accentColor)
          )
          Spacer(modifier = Modifier.width(10.dp))
          Column {
            Text(text = agent.name, style = MaterialTheme.typography.titleMedium)
            Text(
              text = agent.role,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        if (agent.pinned) {
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
          ) {
            Text(
              text = "DEFAULT",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(10.dp))
      Text(
        text = agent.systemPrompt,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 3,
      )

      Spacer(modifier = Modifier.height(12.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        OutlinedButton(onClick = onUseInConsole) {
          if (isSelected) {
            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Active in Console")
          } else {
            Text("Open in Console")
          }
        }
        Row {
          IconButton(
            onClick = onEdit,
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(
              imageVector = Icons.Rounded.Edit,
              contentDescription = "Edit agent",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          if (canDelete) {
            IconButton(
              onClick = onDelete,
              modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
              Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "Delete agent",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}
