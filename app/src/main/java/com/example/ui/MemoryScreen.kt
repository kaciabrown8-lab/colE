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
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.example.data.AgentMemory
import com.example.data.MemoryCategory
import com.example.viewmodel.DataState

@Composable
fun MemoryScreen(
  memoriesState: DataState<List<AgentMemory>>,
  onSaveMemory: (String?, String, String, MemoryCategory, Boolean) -> Unit,
  onToggleMemoryActive: (AgentMemory) -> Unit,
  onDeleteMemory: (String) -> Unit,
) {
  var selectedCategory by remember { mutableStateOf<MemoryCategory?>(null) }
  var editingMemory by remember { mutableStateOf<AgentMemory?>(null) }
  var showEditor by remember { mutableStateOf(false) }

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
          Text("Persistent Memory", style = MaterialTheme.typography.headlineSmall)
          Text(
            text = "Active memories are injected into your agent's reasoning context across sessions.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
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
            MemoryCategory.entries.forEach { cat ->
              FilterChip(
                selected = selectedCategory == cat,
                onClick = { selectedCategory = cat },
                label = { Text(cat.label) },
              )
            }
          }
        }
      }

      when (memoriesState) {
        is DataState.Loading -> {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
          }
        }
        is DataState.Error -> {
          Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
              text = memoriesState.message,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.error,
            )
          }
        }
        is DataState.Success -> {
          val filtered =
            remember(memoriesState.data, selectedCategory) {
              if (selectedCategory == null) memoriesState.data
              else memoriesState.data.filter { it.category == selectedCategory?.name }
            }

          if (filtered.isEmpty()) {
            Column(
              modifier = Modifier.fillMaxSize().padding(32.dp),
              verticalArrangement = Arrangement.Center,
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Icon(
                imageVector = Icons.Rounded.Memory,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(56.dp),
              )
              Spacer(modifier = Modifier.height(14.dp))
              Text("No memory snippets", style = MaterialTheme.typography.titleLarge)
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = "Save preferences, tech stack details, or ongoing project rules so your agent remembers them automatically.",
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
              items(filtered, key = { it.id }) { mem ->
                MemoryCard(
                  memory = mem,
                  onToggleActive = { onToggleMemoryActive(mem) },
                  onEdit = {
                    editingMemory = mem
                    showEditor = true
                  },
                  onDelete = { onDeleteMemory(mem.id) },
                )
              }
            }
          }
        }
      }
    }

    ExtendedFloatingActionButton(
      onClick = {
        editingMemory = null
        showEditor = true
      },
      modifier =
        Modifier.align(Alignment.BottomEnd)
          .padding(20.dp)
          .testTag("add_memory_button"),
      containerColor = MaterialTheme.colorScheme.primary,
      contentColor = MaterialTheme.colorScheme.onPrimary,
      icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
      text = { Text("Add Memory") },
    )
  }

  if (showEditor) {
    val existing = editingMemory
    var title by remember(existing) { mutableStateOf(existing?.title.orEmpty()) }
    var content by remember(existing) { mutableStateOf(existing?.content.orEmpty()) }
    var category by remember(existing) {
      mutableStateOf(MemoryCategory.fromRaw(existing?.category))
    }
    var active by remember(existing) { mutableStateOf(existing?.active ?: true) }

    AlertDialog(
      onDismissRequest = { showEditor = false },
      title = { Text(if (existing == null) "New Memory Snippet" else "Edit Memory Snippet") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Label") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("memory_title_input"),
          )
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            MemoryCategory.entries.forEach { cat ->
              FilterChip(
                selected = category == cat,
                onClick = { category = cat },
                label = { Text(cat.label) },
              )
            }
          }
          OutlinedTextField(
            value = content,
            onValueChange = { content = it },
            label = { Text("Context / Fact") },
            minLines = 3,
            maxLines = 5,
            modifier = Modifier.fillMaxWidth().testTag("memory_content_input"),
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text("Inject into agent prompts", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = active, onCheckedChange = { active = it })
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (title.isNotBlank() && content.isNotBlank()) {
              onSaveMemory(existing?.id, title, content, category, active)
              showEditor = false
            }
          },
          enabled = title.isNotBlank() && content.isNotBlank(),
          modifier = Modifier.testTag("save_memory_button"),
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
private fun MemoryCard(
  memory: AgentMemory,
  onToggleActive: () -> Unit,
  onEdit: () -> Unit,
  onDelete: () -> Unit,
) {
  val category = MemoryCategory.fromRaw(memory.category)
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surfaceContainer,
    border =
      BorderStroke(
        1.dp,
        if (memory.active) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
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
          color = MaterialTheme.colorScheme.secondaryContainer,
        ) {
          Text(
            text = category.name,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = if (memory.active) "ACTIVE" else "PAUSED",
            style = MaterialTheme.typography.labelSmall,
            color =
              if (memory.active) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.width(8.dp))
          Switch(checked = memory.active, onCheckedChange = { onToggleActive() })
        }
      }

      Spacer(modifier = Modifier.height(6.dp))
      Text(text = memory.title, style = MaterialTheme.typography.titleMedium)
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = memory.content,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Spacer(modifier = Modifier.height(8.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
      ) {
        IconButton(
          onClick = onEdit,
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Icon(
            imageVector = Icons.Rounded.Edit,
            contentDescription = "Edit memory",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        IconButton(
          onClick = onDelete,
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Icon(
            imageVector = Icons.Rounded.DeleteOutline,
            contentDescription = "Delete memory",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}
