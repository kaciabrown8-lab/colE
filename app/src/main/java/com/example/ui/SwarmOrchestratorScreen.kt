package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ai.ModelOption
import com.example.core.AttachedDocument
import com.example.core.DocumentUploadHelper
import com.example.data.AgentMemory
import com.example.swarm.ConsensusStrategy
import com.example.swarm.DoctorCheckItem
import com.example.swarm.DoctorFixAction
import com.example.swarm.DoctorStatus
import com.example.swarm.MemoryScope
import com.example.swarm.SemanticMemoryMatcher
import com.example.swarm.SwarmDoctor
import com.example.swarm.SwarmOrchestrator
import com.example.swarm.SwarmPattern
import com.example.swarm.SwarmPatternStore
import com.example.swarm.SwarmRole
import com.example.swarm.SwarmRun
import com.example.swarm.SwarmTopology
import com.example.ui.theme.AuraCyanBright
import com.example.ui.theme.AuraGlassBorder
import com.example.ui.theme.LocalIsDarkTheme
import java.util.UUID
import kotlinx.coroutines.launch

@Composable
fun SwarmOrchestratorScreen(
  memories: List<AgentMemory>,
  isOnline: Boolean,
  effectiveModelOption: ModelOption,
  voiceCount: Int,
  pendingApprovalCount: Int,
  onWarmUpVoices: () -> Unit,
  onNotify: (String) -> Unit,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val scope = rememberCoroutineScope()
  val isDark = LocalIsDarkTheme.current

  val cardColor = if (isDark) Color(0xB8111738) else MaterialTheme.colorScheme.surfaceContainerLow
  val innerColor = if (isDark) Color(0x990B0F29) else MaterialTheme.colorScheme.surface
  val cardBorder = BorderStroke(1.dp, if (isDark) AuraGlassBorder else MaterialTheme.colorScheme.outlineVariant)
  val accentColor = if (isDark) AuraCyanBright else MaterialTheme.colorScheme.primary

  var taskInput by remember { mutableStateOf("") }
  var selectedTopology by remember { mutableStateOf(SwarmTopology.HIERARCHICAL) }
  var selectedConsensus by remember { mutableStateOf(ConsensusStrategy.QUORUM) }
  var selectedMemoryScope by remember { mutableStateOf(MemoryScope.ALL) }
  var manualSpecialists by remember { mutableStateOf<Set<SwarmRole>>(emptySet()) }
  var attachedDocument by remember { mutableStateOf<AttachedDocument?>(null) }

  var isRunning by remember { mutableStateOf(false) }
  var stageText by remember { mutableStateOf<String?>(null) }
  var latestRun by remember { mutableStateOf<SwarmRun?>(null) }

  var patterns by remember { mutableStateOf(SwarmPatternStore.loadPatterns(context)) }
  var patternQuery by remember { mutableStateOf("") }
  var doctorRefreshTick by remember { mutableIntStateOf(0) }

  val docPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        scope.launch {
          val doc = DocumentUploadHelper.readTextDocument(context, uri)
          if (doc != null) {
            attachedDocument = doc
            onNotify("Attached ${doc.name} (${doc.charCount} chars)")
          } else {
            onNotify("Could not read that file. Pick a text, markdown, JSON, CSV, or code file.")
          }
        }
      }
    }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        doctorRefreshTick += 1
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  val doctorChecks =
    remember(doctorRefreshTick, isOnline, effectiveModelOption, voiceCount, memories.size, patterns.size, pendingApprovalCount) {
      SwarmDoctor.runDiagnostics(
        context = context,
        isOnline = isOnline,
        modelOption = effectiveModelOption,
        voiceCount = voiceCount,
        memoryCount = memories.count { it.active },
        patternCount = patterns.size,
        pendingApprovalCount = pendingApprovalCount,
      )
    }

  val visiblePatterns =
    remember(patternQuery, patterns) {
      val trimmed = patternQuery.trim()
      if (trimmed.isBlank()) {
        patterns
      } else {
        val matches = SemanticMemoryMatcher.search(trimmed, emptyList(), patterns, limit = 20)
        val matchedIds = matches.map { it.id.removePrefix("pat_") }.toSet()
        patterns.filter { it.id in matchedIds }
      }
    }

  val handleDoctorFix: (DoctorFixAction) -> Unit = { action ->
    when (action) {
      DoctorFixAction.OPEN_APP_SETTINGS -> {
        runCatching {
          context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
              data = Uri.fromParts("package", context.packageName, null)
              addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
          )
        }
      }
      DoctorFixAction.OPEN_OVERLAY_SETTINGS -> {
        runCatching {
          context.startActivity(
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
              data = Uri.parse("package:${context.packageName}")
              addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
          )
        }
      }
      DoctorFixAction.REBUILD_MEMORY_INDEX -> {
        SwarmPatternStore.rebuildIndex(context)
        patterns = SwarmPatternStore.loadPatterns(context)
        doctorRefreshTick += 1
        onNotify("Memory & pattern index rebuilt")
      }
      DoctorFixAction.WARM_UP_VOICES -> {
        onWarmUpVoices()
        doctorRefreshTick += 1
        onNotify("Refreshing installed voices…")
      }
      DoctorFixAction.NONE -> Unit
    }
  }

  val runSwarmNow: () -> Unit = {
    val cleanTask = taskInput.trim()
    if (cleanTask.isBlank()) {
      onNotify("Enter an objective for the orchestrator first.")
    } else if (!isRunning) {
      isRunning = true
      stageText = "Selecting specialist agents…"
      scope.launch {
        val result =
          SwarmOrchestrator.runSwarm(
            task = cleanTask,
            topology = selectedTopology,
            consensus = selectedConsensus,
            memories = memories,
            patterns = patterns,
            isOnline = isOnline,
            preferredModel = effectiveModelOption,
            memoryScope = selectedMemoryScope,
            documentName = attachedDocument?.name,
            documentContent = attachedDocument?.content,
            manualSpecialists = manualSpecialists,
            onStageChanged = { stage -> stageText = stage },
          )
        latestRun = result
        isRunning = false
        stageText = null
      }
    }
  }

  Box(
    modifier = Modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 760.dp).fillMaxSize(),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // 1. Central 8-Agent Orchestrator Card
      item {
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("swarm_orchestrator_card"),
          shape = RoundedCornerShape(20.dp),
          color = cardColor,
          border = cardBorder,
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              Box(
                modifier = Modifier.size(38.dp).clip(CircleShape).background(accentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
              ) {
                Icon(Icons.Rounded.Hub, contentDescription = null, tint = accentColor, modifier = Modifier.size(20.dp))
              }
              Column(modifier = Modifier.weight(1f)) {
                Text("Central Orchestrator", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                  text =
                    if (isOnline) "8 specialist agents • unified Cole voice (${effectiveModelOption.shortLabel})"
                    else "Offline 8-agent orchestration ready",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }

            OutlinedTextField(
              value = taskInput,
              onValueChange = { taskInput = it },
              modifier = Modifier.fillMaxWidth().testTag("swarm_task_input"),
              label = { Text("Complex objective or question") },
              placeholder = { Text("e.g., Review my architecture notes and plan the launch") },
              minLines = 2,
              maxLines = 4,
            )

            // Zero-permission SAF Document Upload
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedButton(
                onClick = { docPickerLauncher.launch(DocumentUploadHelper.SUPPORTED_MIME_TYPES) },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("swarm_attach_document_button"),
              ) {
                Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (attachedDocument == null) "Attach File" else "Change File")
              }
              val doc = attachedDocument
              if (doc != null) {
                Surface(
                  modifier = Modifier.weight(1f),
                  shape = RoundedCornerShape(12.dp),
                  color = accentColor.copy(alpha = 0.12f),
                ) {
                  Row(
                    modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Icon(Icons.Rounded.Description, contentDescription = null, tint = accentColor, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                      text = "${doc.name} (${doc.charCount}c)",
                      style = MaterialTheme.typography.labelSmall,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { attachedDocument = null }) {
                      Icon(Icons.Rounded.Close, contentDescription = "Remove attached document", modifier = Modifier.size(16.dp))
                    }
                  }
                }
              }
            }

            Text("Memory Scope", style = MaterialTheme.typography.labelLarge)
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              MemoryScope.entries.forEach { scopeItem ->
                FilterChip(
                  selected = selectedMemoryScope == scopeItem,
                  onClick = { selectedMemoryScope = scopeItem },
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("swarm_scope_${scopeItem.name.lowercase()}"),
                  label = { Text(scopeItem.label) },
                )
              }
            }

            Text("Specialist Agents (${if (manualSpecialists.isEmpty()) "Auto-select" else "${manualSpecialists.size} pinned"})", style = MaterialTheme.typography.labelLarge)
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              FilterChip(
                selected = manualSpecialists.isEmpty(),
                onClick = { manualSpecialists = emptySet() },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("swarm_role_auto"),
                label = { Text("Auto") },
              )
              SwarmRole.entries.forEach { role ->
                val pinned = role in manualSpecialists
                FilterChip(
                  selected = pinned,
                  onClick = {
                    manualSpecialists =
                      if (pinned) manualSpecialists - role else manualSpecialists + role
                  },
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("swarm_role_${role.name.lowercase()}"),
                  label = { Text(role.shortTag) },
                )
              }
            }

            Text("Topology", style = MaterialTheme.typography.labelLarge)
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              SwarmTopology.entries.forEach { topology ->
                FilterChip(
                  selected = selectedTopology == topology,
                  onClick = { selectedTopology = topology },
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("swarm_topology_${topology.name.lowercase()}"),
                  label = { Text(topology.label) },
                )
              }
            }

            Text("Consensus Strategy", style = MaterialTheme.typography.labelLarge)
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              ConsensusStrategy.entries.forEach { strategy ->
                FilterChip(
                  selected = selectedConsensus == strategy,
                  onClick = { selectedConsensus = strategy },
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("swarm_consensus_${strategy.name.lowercase()}"),
                  label = { Text(strategy.label) },
                )
              }
            }

            Button(
              onClick = runSwarmNow,
              enabled = !isRunning,
              modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("swarm_launch_button"),
            ) {
              if (isRunning) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                Spacer(modifier = Modifier.width(8.dp))
                Text(stageText ?: "Orchestrating…")
              } else {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Run Orchestrator")
              }
            }
          }
        }
      }

      // 2. Unified Verdict + Specialist Activity Trace
      val run = latestRun
      if (run != null) {
        item {
          Surface(
            modifier = Modifier.fillMaxWidth().testTag("swarm_result_card"),
            shape = RoundedCornerShape(20.dp),
            color = cardColor,
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
          ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "Unified Verdict (${run.consensus.label})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                  )
                  Text(
                    text =
                      "${run.topology.label} • ${run.memoryScope.label} • ${run.workers.size} agents • ${run.totalLatencyMs} ms" +
                        if (run.documentName != null) " • ${run.documentName}" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                IconButton(
                  onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Orchestrator Verdict", run.synthesis))
                    onNotify("Unified verdict copied")
                  },
                  modifier = Modifier.testTag("swarm_copy_button"),
                ) {
                  Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy verdict")
                }
              }

              Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = innerColor,
                border = cardBorder,
              ) {
                Text(
                  text = run.synthesis,
                  style = MaterialTheme.typography.bodyMedium,
                  modifier = Modifier.padding(12.dp),
                )
              }

              if (run.matchedMemories.isNotEmpty()) {
                Text(
                  text = "Semantic Recall (${run.matchedMemories.size})",
                  style = MaterialTheme.typography.labelMedium,
                  color = accentColor,
                )
                Row(
                  modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  run.matchedMemories.forEach { hit ->
                    Surface(
                      shape = RoundedCornerShape(10.dp),
                      color = accentColor.copy(alpha = 0.12f),
                    ) {
                      Text(
                        text = "${hit.source}: ${hit.title} (${(hit.score * 100).toInt()}%)",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                      )
                    }
                  }
                }
              }

              OutlinedButton(
                onClick = {
                  val pattern =
                    SwarmPattern(
                      id = UUID.randomUUID().toString(),
                      title = run.task.take(48),
                      taskTemplate = run.task,
                      topology = run.topology,
                      consensus = run.consensus,
                      summary = run.synthesis.take(280),
                    )
                  patterns = SwarmPatternStore.addOrUpdate(context, pattern)
                  onNotify("Saved as reusable pattern")
                },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("swarm_save_pattern_button"),
              ) {
                Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Save as Learned Pattern")
              }
            }
          }
        }

        items(run.workers, key = { "${run.id}_${it.role.name}" }) { worker ->
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = innerColor,
            border = cardBorder,
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = worker.role.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = roleColor(worker.role, isDark),
                  )
                  Text(
                    text = worker.role.focus,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Text(
                  text = "${worker.latencyMs} ms",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Text(text = worker.output, style = MaterialTheme.typography.bodySmall)
            }
          }
        }
      }

      // 3. Learned Patterns & Semantic Recall Cache
      item {
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("swarm_patterns_card"),
          shape = RoundedCornerShape(20.dp),
          color = cardColor,
          border = cardBorder,
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Learned Patterns (${patterns.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
              text = "Saved orchestration runs indexed locally for semantic reuse.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
              value = patternQuery,
              onValueChange = { patternQuery = it },
              modifier = Modifier.fillMaxWidth().testTag("swarm_pattern_search"),
              leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
              placeholder = { Text("Search saved patterns…") },
              singleLine = true,
            )

            if (visiblePatterns.isEmpty()) {
              Text(
                text = if (patterns.isEmpty()) "No saved patterns yet. Run the orchestrator and save a result." else "No patterns match \"$patternQuery\".",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            } else {
              visiblePatterns.forEach { pattern ->
                Surface(
                  modifier = Modifier.fillMaxWidth(),
                  shape = RoundedCornerShape(14.dp),
                  color = innerColor,
                  border = cardBorder,
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                      Text(
                        text = pattern.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      Text(
                        text = "${pattern.topology.label} • ${pattern.consensus.label} • Used ${pattern.reuseCount}x",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                      Text(
                        text = pattern.summary,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                    TextButton(
                      onClick = {
                        taskInput = pattern.taskTemplate
                        selectedTopology = pattern.topology
                        selectedConsensus = pattern.consensus
                        patterns = SwarmPatternStore.incrementReuse(context, pattern.id)
                        onNotify("Loaded pattern into orchestrator")
                      },
                      modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                      Text("Use")
                    }
                    IconButton(
                      onClick = {
                        patterns = SwarmPatternStore.removePattern(context, pattern.id)
                      },
                    ) {
                      Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete pattern")
                    }
                  }
                }
              }
            }
          }
        }
      }

      // 4. System Doctor
      item {
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("swarm_doctor_card"),
          shape = RoundedCornerShape(20.dp),
          color = cardColor,
          border = cardBorder,
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.HealthAndSafety, contentDescription = null, tint = accentColor)
                Text("System Doctor", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
              }
              OutlinedButton(
                onClick = {
                  doctorRefreshTick += 1
                  onNotify("Diagnostics refreshed")
                },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("doctor_refresh_button"),
              ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Run Check")
              }
            }

            doctorChecks.forEach { check ->
              DoctorCheckRow(
                item = check,
                innerColor = innerColor,
                border = cardBorder,
                onFix = { handleDoctorFix(check.fixAction) },
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun DoctorCheckRow(
  item: DoctorCheckItem,
  innerColor: Color,
  border: BorderStroke,
  onFix: () -> Unit,
) {
  val statusIcon =
    when (item.status) {
      DoctorStatus.OK -> Icons.Rounded.CheckCircle
      DoctorStatus.WARN -> Icons.Rounded.WarningAmber
      DoctorStatus.FIX_NEEDED -> Icons.Rounded.ErrorOutline
    }
  val statusTint =
    when (item.status) {
      DoctorStatus.OK -> Color(0xFF22C55E)
      DoctorStatus.WARN -> Color(0xFFF59E0B)
      DoctorStatus.FIX_NEEDED -> MaterialTheme.colorScheme.error
    }

  Surface(
    modifier = Modifier.fillMaxWidth().testTag("doctor_check_${item.id}"),
    shape = RoundedCornerShape(14.dp),
    color = innerColor,
    border = border,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(statusIcon, contentDescription = item.status.name, tint = statusTint, modifier = Modifier.size(20.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(text = item.title, style = MaterialTheme.typography.titleSmall)
        Text(
          text = item.detail,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      if (item.fixLabel != null && item.fixAction != DoctorFixAction.NONE) {
        TextButton(
          onClick = onFix,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("doctor_fix_${item.id}"),
        ) {
          Text(item.fixLabel)
        }
      }
    }
  }
}

@Composable
private fun roleColor(role: SwarmRole, isDark: Boolean): Color =
  when (role) {
    SwarmRole.REASONING -> if (isDark) Color(0xFF60A5FA) else Color(0xFF2563EB)
    SwarmRole.RESEARCH -> if (isDark) Color(0xFF22D3EE) else Color(0xFF0891B2)
    SwarmRole.MEMORY -> if (isDark) Color(0xFFC084FC) else Color(0xFF9333EA)
    SwarmRole.CREATIVE -> if (isDark) Color(0xFFF472B6) else Color(0xFFDB2777)
    SwarmRole.TECHNICAL -> if (isDark) Color(0xFF34D399) else Color(0xFF059669)
    SwarmRole.VOICE -> if (isDark) Color(0xFFA78BFA) else Color(0xFF7C3AED)
    SwarmRole.PLANNING -> if (isDark) Color(0xFF818CF8) else Color(0xFF4F46E5)
    SwarmRole.SAFETY -> if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
  }
