package com.example.ui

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.CreativeMoveEntry
import com.example.ai.CreativeSeed
import com.example.ai.SkillAutonomyStore
import com.example.data.AgentSkill
import com.example.data.SkillCategory
import com.example.viewmodel.DataState

@Composable
fun SkillsScreen(
  skillsState: DataState<List<AgentSkill>>,
  isGeneratingPlan: Boolean,
  activeCreativeSeed: CreativeSeed? = null,
  creativeMoves: List<CreativeMoveEntry> = emptyList(),
  onShuffleSeed: () -> Unit = {},
  onClearCreativeMoves: () -> Unit = {},
  onGenerateAiSkill: (String) -> Unit,
  onSaveSkill: (String?, String, String, SkillCategory, String, String, Boolean) -> Unit,
  onToggleSkillEnabled: (AgentSkill) -> Unit,
  onRunSkillInConsole: (AgentSkill) -> Unit,
  onDeleteSkill: (String) -> Unit,
  onAutoOptimizeSkills: () -> Unit = {},
  onUndoSkillAction: () -> Unit = {},
) {
  var selectedCategory by remember { mutableStateOf<SkillCategory?>(null) }
  var editingSkill by remember { mutableStateOf<AgentSkill?>(null) }
  var showManualEditor by remember { mutableStateOf(false) }
  var showAiGenerator by remember { mutableStateOf(false) }

  Box(
    modifier = Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Transparent),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(modifier = Modifier.widthIn(max = 720.dp).fillMaxSize()) {
      Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Hermes Skills", style = MaterialTheme.typography.headlineSmall)
              Text(
                text = "Permanent capabilities learned with /learn & stored for reuse",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            OutlinedButton(
              onClick = {
                editingSkill = null
                showManualEditor = true
              },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("add_skill_button"),
            ) {
              Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Manual")
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilterChip(
              selected = selectedCategory == null,
              onClick = { selectedCategory = null },
              label = { Text("All") },
            )
            SkillCategory.entries.forEach { cat ->
              FilterChip(
                selected = selectedCategory == cat,
                onClick = { selectedCategory = cat },
                label = { Text(cat.label) },
              )
            }
          }
        }
      }

      when (skillsState) {
        is DataState.Loading -> {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
          }
        }
        is DataState.Error -> {
          Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
              text = skillsState.message,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.error,
            )
          }
        }
        is DataState.Success -> {
          val filtered =
            remember(skillsState.data, selectedCategory) {
              if (selectedCategory == null) skillsState.data
              else skillsState.data.filter { it.category == selectedCategory?.name }
            }

          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            item(key = "autonomous_skill_control") {
              AutonomousSkillControlCard(
                isRunning = isGeneratingPlan,
                onAutoOptimize = onAutoOptimizeSkills,
                onUndo = onUndoSkillAction,
              )
            }
            if (filtered.isEmpty()) {
              item(key = "empty_skills_hint") {
                Column(
                  modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp, horizontal = 16.dp),
                  verticalArrangement = Arrangement.Center,
                  horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(48.dp),
                  )
                  Spacer(modifier = Modifier.height(10.dp))
                  Text("No skills in this category", style = MaterialTheme.typography.titleMedium)
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(
                    text = "Tap Auto-Optimize above to let Cole bootstrap skills automatically, or tap AI Skill below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            } else {
              if (activeCreativeSeed != null) {
                item(key = "antialgo_panel") {
                  AntiAlgorithmCard(
                    seed = activeCreativeSeed,
                    moves = creativeMoves,
                    onShuffle = onShuffleSeed,
                    onClearHistory = onClearCreativeMoves,
                  )
                }
              }
              items(filtered, key = { it.id }) { skill ->
                SkillCard(
                  skill = skill,
                  onToggleEnabled = { onToggleSkillEnabled(skill) },
                  onRunInConsole = { onRunSkillInConsole(skill) },
                  onEdit = {
                    editingSkill = skill
                    showManualEditor = true
                  },
                  onDelete = { onDeleteSkill(skill.id) },
                )
              }
            }
          }
        }
      }
    }

    ExtendedFloatingActionButton(
      onClick = { if (!isGeneratingPlan) showAiGenerator = true },
      modifier =
        Modifier.align(Alignment.BottomEnd)
          .padding(20.dp)
          .testTag("ai_generate_skill_button"),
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
      text = { Text(if (isGeneratingPlan) "Crafting…" else "AI Skill") },
    )
  }

  if (showAiGenerator) {
    var workflowDesc by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showAiGenerator = false },
      title = { Text("Synthesize Hermes Skill") },
      text = {
        Column {
          Text(
            text = "Describe a repeatable workflow and Gemini will create a slash command and procedural playbook.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(12.dp))
          OutlinedTextField(
            value = workflowDesc,
            onValueChange = { workflowDesc = it },
            label = { Text("Workflow description") },
            placeholder = { Text("e.g. Review pull request diffs for security and performance risks") },
            minLines = 3,
            maxLines = 5,
            modifier = Modifier.fillMaxWidth().testTag("ai_skill_desc_input"),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (workflowDesc.isNotBlank()) {
              onGenerateAiSkill(workflowDesc)
              showAiGenerator = false
            }
          },
          enabled = workflowDesc.isNotBlank(),
        ) {
          Text("Create Skill")
        }
      },
      dismissButton = {
        TextButton(onClick = { showAiGenerator = false }) { Text("Cancel") }
      },
    )
  }

  if (showManualEditor) {
    val existing = editingSkill
    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var command by remember(existing) { mutableStateOf(existing?.command ?: "/") }
    var description by remember(existing) { mutableStateOf(existing?.description.orEmpty()) }
    var instructions by remember(existing) { mutableStateOf(existing?.instructions.orEmpty()) }
    var category by remember(existing) { mutableStateOf(SkillCategory.fromRaw(existing?.category)) }
    var enabled by remember(existing) { mutableStateOf(existing?.enabled ?: true) }

    AlertDialog(
      onDismissRequest = { showManualEditor = false },
      title = { Text(if (existing == null) "New Agent Skill" else "Edit Agent Skill") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Skill Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("skill_name_input"),
          )
          OutlinedTextField(
            value = command,
            onValueChange = { command = it },
            label = { Text("Slash Command (e.g. /audit)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("skill_command_input"),
          )
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            SkillCategory.entries.forEach { cat ->
              FilterChip(
                selected = category == cat,
                onClick = { category = cat },
                label = { Text(cat.label) },
              )
            }
          }
          OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text("Short Summary") },
            maxLines = 2,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = instructions,
            onValueChange = { instructions = it },
            label = { Text("Procedural Instructions") },
            minLines = 3,
            maxLines = 5,
            modifier = Modifier.fillMaxWidth(),
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text("Enabled in toolkit", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = enabled, onCheckedChange = { enabled = it })
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (name.isNotBlank() && description.isNotBlank() && instructions.isNotBlank()) {
              onSaveSkill(existing?.id, name, command, category, description, instructions, enabled)
              showManualEditor = false
            }
          },
          enabled = name.isNotBlank() && description.isNotBlank() && instructions.isNotBlank(),
          modifier = Modifier.testTag("save_skill_button"),
        ) {
          Text("Save")
        }
      },
      dismissButton = {
        TextButton(onClick = { showManualEditor = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
private fun SkillCard(
  skill: AgentSkill,
  onToggleEnabled: () -> Unit,
  onRunInConsole: () -> Unit,
  onEdit: () -> Unit,
  onDelete: () -> Unit,
) {
  val category = SkillCategory.fromRaw(skill.category)
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surfaceContainer,
    border =
      BorderStroke(
        1.dp,
        if (skill.enabled) MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
        else MaterialTheme.colorScheme.outlineVariant,
      ),
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
          ) {
            Text(
              text = skill.command,
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
          ) {
            Text(
              text = category.name,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        }

        Switch(checked = skill.enabled, onCheckedChange = { onToggleEnabled() })
      }

      Spacer(modifier = Modifier.height(8.dp))
      Text(text = skill.name, style = MaterialTheme.typography.titleMedium)
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = skill.description,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = skill.instructions,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
      )

      Spacer(modifier = Modifier.height(10.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          OutlinedButton(
            onClick = onRunInConsole,
            enabled = skill.enabled,
          ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Invoke")
          }
          Spacer(modifier = Modifier.width(10.dp))
          Text(
            text = "${skill.usageCount} runs",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Row {
          IconButton(
            onClick = onEdit,
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(
              imageVector = Icons.Rounded.Edit,
              contentDescription = "Edit skill",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          IconButton(
            onClick = onDelete,
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(
              imageVector = Icons.Rounded.DeleteOutline,
              contentDescription = "Delete skill",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun AntiAlgorithmCard(
  seed: CreativeSeed,
  moves: List<CreativeMoveEntry>,
  onShuffle: () -> Unit,
  onClearHistory: () -> Unit,
) {
  Surface(
    modifier = Modifier.fillMaxWidth().testTag("skills_antialgo_card"),
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Anti-Algorithm Seed • ${seed.id.uppercase()}",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
          )
          Text(
            text = "${seed.register} • ${seed.structure}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f),
          )
        }
        OutlinedButton(onClick = onShuffle, modifier = Modifier.testTag("skills_shuffle_seed_button")) {
          Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Roll")
        }
      }
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = "Aesthetic: ${seed.aesthetic}  •  Constraint: ${seed.constraint}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (moves.isNotEmpty()) {
        Spacer(modifier = Modifier.height(8.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "${moves.size} recent moves avoided",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          TextButton(onClick = onClearHistory) {
            Text("Clear Log", style = MaterialTheme.typography.labelSmall)
          }
        }
      }
    }
  }
}
