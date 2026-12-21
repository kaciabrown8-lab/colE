package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAddCheck
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.AgentMission
import com.example.data.MissionPriority
import com.example.viewmodel.DataState

@Composable
fun MissionsScreen(
  missionsState: DataState<List<AgentMission>>,
  isGeneratingPlan: Boolean,
  onGenerateAiMission: (String) -> Unit,
  onCreateManualMission: (String, String, MissionPriority, List<String>) -> Unit,
  onToggleStep: (AgentMission, Int) -> Unit,
  onToggleDone: (AgentMission) -> Unit,
  onExecuteGoalInConsole: (AgentMission) -> Unit = {},
  onDeleteMission: (String) -> Unit,
) {
  var showAiDialog by remember { mutableStateOf(false) }
  var showManualDialog by remember { mutableStateOf(false) }

  Box(
    modifier = Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Transparent),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier = Modifier.widthIn(max = 720.dp).fillMaxSize(),
    ) {
      // Header bar
      Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Agent Goals", style = MaterialTheme.typography.headlineSmall)
            Text(
              text = "Persistent objectives set with /goal • autonomous multi-turn execution",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          OutlinedButton(
            onClick = { showManualDialog = true },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("add_mission_button"),
          ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Manual")
          }
        }
      }

      when (missionsState) {
        is DataState.Loading -> {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
          }
        }
        is DataState.Error -> {
          Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
              text = missionsState.message,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.error,
            )
          }
        }
        is DataState.Success -> {
          val missions = missionsState.data
          if (missions.isEmpty()) {
            Column(
              modifier = Modifier.fillMaxSize().padding(32.dp),
              verticalArrangement = Arrangement.Center,
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.PlaylistAddCheck,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(56.dp),
              )
              Spacer(modifier = Modifier.height(14.dp))
              Text("No missions yet", style = MaterialTheme.typography.titleLarge)
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = "Tap AI Plan below to have your agent decompose any goal into steps, or tap Make Mission on any chat reply.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          } else {
            LazyColumn(
              modifier = Modifier.fillMaxSize(),
              contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              items(missions, key = { it.id }) { mission ->
                MissionCard(
                  mission = mission,
                  onToggleStep = { idx -> onToggleStep(mission, idx) },
                  onToggleDone = { onToggleDone(mission) },
                  onExecuteGoal = { onExecuteGoalInConsole(mission) },
                  onDelete = { onDeleteMission(mission.id) },
                )
              }
            }
          }
        }
      }
    }

    ExtendedFloatingActionButton(
      onClick = { if (!isGeneratingPlan) showAiDialog = true },
      modifier =
        Modifier.align(Alignment.BottomEnd)
          .padding(20.dp)
          .testTag("ai_generate_mission_button"),
      containerColor = MaterialTheme.colorScheme.primary,
      contentColor = MaterialTheme.colorScheme.onPrimary,
      icon = {
        if (isGeneratingPlan) {
          CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            color = MaterialTheme.colorScheme.onPrimary,
            strokeWidth = 2.dp,
          )
        } else {
          Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
        }
      },
      text = { Text(if (isGeneratingPlan) "Planning…" else "AI Plan") },
    )
  }

  if (showAiDialog) {
    var goalText by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showAiDialog = false },
      title = { Text("Generate Mission with Agent") },
      text = {
        Column {
          Text(
            text = "Describe a goal or project and Gemini will break it down into concrete steps.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(12.dp))
          OutlinedTextField(
            value = goalText,
            onValueChange = { goalText = it },
            label = { Text("Objective or goal") },
            placeholder = { Text("e.g. Deploy a FastAPI backend with Docker and CI") },
            minLines = 3,
            maxLines = 5,
            modifier = Modifier.fillMaxWidth().testTag("ai_mission_goal_input"),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (goalText.isNotBlank()) {
              onGenerateAiMission(goalText)
              showAiDialog = false
            }
          },
          enabled = goalText.isNotBlank(),
          modifier = Modifier.testTag("confirm_ai_mission_button"),
        ) {
          Text("Generate")
        }
      },
      dismissButton = {
        TextButton(onClick = { showAiDialog = false }) { Text("Cancel") }
      },
    )
  }

  if (showManualDialog) {
    var title by remember { mutableStateOf("") }
    var summary by remember { mutableStateOf("") }
    var stepsRaw by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf(MissionPriority.MEDIUM) }

    AlertDialog(
      onDismissRequest = { showManualDialog = false },
      title = { Text("New Manual Mission") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Mission Title") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = summary,
            onValueChange = { summary = it },
            label = { Text("Objective Summary") },
            maxLines = 3,
            modifier = Modifier.fillMaxWidth(),
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MissionPriority.entries.forEach { p ->
              FilterChip(
                selected = priority == p,
                onClick = { priority = p },
                label = { Text(p.label) },
              )
            }
          }
          OutlinedTextField(
            value = stepsRaw,
            onValueChange = { stepsRaw = it },
            label = { Text("Steps (one per line)") },
            minLines = 3,
            maxLines = 5,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val steps =
              stepsRaw.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (title.isNotBlank()) {
              onCreateManualMission(title, summary, priority, steps)
              showManualDialog = false
            }
          },
          enabled = title.isNotBlank(),
        ) {
          Text("Save")
        }
      },
      dismissButton = {
        TextButton(onClick = { showManualDialog = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
private fun MissionCard(
  mission: AgentMission,
  onToggleStep: (Int) -> Unit,
  onToggleDone: () -> Unit,
  onExecuteGoal: () -> Unit,
  onDelete: () -> Unit,
) {
  val priority = MissionPriority.fromRaw(mission.priority)
  val totalSteps = mission.steps.size
  val completedCount =
    mission.completedStepIndices.count { it in 0 until totalSteps }
  val progress =
    if (totalSteps > 0) completedCount.toFloat() / totalSteps.toFloat()
    else if (mission.done) 1f else 0f

  val priorityColor =
    when (priority) {
      MissionPriority.HIGH -> MaterialTheme.colorScheme.secondary
      MissionPriority.MEDIUM -> MaterialTheme.colorScheme.primary
      MissionPriority.LOW -> MaterialTheme.colorScheme.onSurfaceVariant
    }

  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surfaceContainer,
    border =
      BorderStroke(
        1.dp,
        if (mission.done) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
        else MaterialTheme.colorScheme.outlineVariant,
      ),
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = priorityColor.copy(alpha = 0.16f),
        ) {
          Text(
            text = "${priority.name} PRIORITY",
            style = MaterialTheme.typography.labelSmall,
            color = priorityColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          if (!mission.done) {
            TextButton(onClick = onExecuteGoal) {
              Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(2.dp))
              Text("Execute", style = MaterialTheme.typography.labelSmall)
            }
          }
          TextButton(onClick = onToggleDone) {
            Text(
              text = if (mission.done) "Reopen" else "Done",
              style = MaterialTheme.typography.labelSmall,
            )
          }
          IconButton(
            onClick = onDelete,
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(
              imageVector = Icons.Rounded.DeleteOutline,
              contentDescription = "Delete goal",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = mission.title,
        style = MaterialTheme.typography.titleMedium,
        textDecoration = if (mission.done) TextDecoration.LineThrough else TextDecoration.None,
      )
      if (mission.summary.isNotBlank()) {
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = mission.summary,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Spacer(modifier = Modifier.height(12.dp))
      Row(verticalAlignment = Alignment.CenterVertically) {
        LinearProgressIndicator(
          progress = { progress },
          modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)),
          color = MaterialTheme.colorScheme.primary,
          trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
          text = if (totalSteps > 0) "$completedCount/$totalSteps" else if (mission.done) "DONE" else "OPEN",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      if (mission.steps.isNotEmpty()) {
        Spacer(modifier = Modifier.height(10.dp))
        mission.steps.forEachIndexed { index, step ->
          val checked = mission.completedStepIndices.contains(index.toLong())
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable { onToggleStep(index) }
                .padding(vertical = 8.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector =
                if (checked) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
              contentDescription = if (checked) "Step completed" else "Mark step completed",
              tint =
                if (checked) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text = step,
              style = MaterialTheme.typography.bodyMedium,
              color =
                if (checked) MaterialTheme.colorScheme.onSurfaceVariant
                else MaterialTheme.colorScheme.onSurface,
              textDecoration = if (checked) TextDecoration.LineThrough else TextDecoration.None,
            )
          }
        }
      }
    }
  }
}
