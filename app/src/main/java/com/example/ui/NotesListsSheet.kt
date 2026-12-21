package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.UserList
import com.example.data.UserNote

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesListsSheet(
  notes: List<UserNote>,
  lists: List<UserList>,
  onSaveNote: (id: String?, title: String, body: String) -> Unit,
  onDeleteNote: (String) -> Unit,
  onAddListItems: (listName: String, items: List<String>) -> Unit,
  onToggleListItem: (listId: String, itemId: String) -> Unit,
  onDeleteListItem: (listId: String, itemId: String) -> Unit,
  onDeleteList: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var showNotesTab by remember { mutableStateOf(true) }
  var editingNote by remember { mutableStateOf<UserNote?>(null) }
  var showNoteEditor by remember { mutableStateOf(false) }
  var showListEditor by remember { mutableStateOf(false) }

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Notes & Lists", style = MaterialTheme.typography.titleLarge)
        OutlinedButton(
          onClick = {
            if (showNotesTab) {
              editingNote = null
              showNoteEditor = true
            } else {
              showListEditor = true
            }
          },
          modifier = Modifier.testTag("notes_lists_add_button"),
        ) {
          Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text(if (showNotesTab) "Note" else "List")
        }
      }

      Spacer(modifier = Modifier.height(8.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
          selected = showNotesTab,
          onClick = { showNotesTab = true },
          label = { Text("Notes (${notes.size})") },
        )
        FilterChip(
          selected = !showNotesTab,
          onClick = { showNotesTab = false },
          label = { Text("Lists (${lists.size})") },
        )
      }

      Spacer(modifier = Modifier.height(10.dp))
      LazyColumn(
        modifier = Modifier.fillMaxWidth().height(340.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (showNotesTab) {
          if (notes.isEmpty()) {
            item {
              Text(
                text = "No notes yet. Tap + Note or say \"Make a note that...\"",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 24.dp),
              )
            }
          } else {
            items(notes, key = { it.id }) { note ->
              Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.Top,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(note.title, style = MaterialTheme.typography.titleSmall)
                    if (note.body.isNotBlank()) {
                      Spacer(modifier = Modifier.height(2.dp))
                      Text(
                        text = note.body,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                  }
                  IconButton(
                    onClick = {
                      editingNote = note
                      showNoteEditor = true
                    },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                  ) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit note", modifier = Modifier.size(18.dp))
                  }
                  IconButton(
                    onClick = { onDeleteNote(note.id) },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                  ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete note", modifier = Modifier.size(18.dp))
                  }
                }
              }
            }
          }
        } else {
          if (lists.isEmpty()) {
            item {
              Text(
                text = "No lists yet. Tap + List or say \"Add milk to my grocery list.\"",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 24.dp),
              )
            }
          } else {
            items(lists, key = { it.id }) { list ->
              Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              ) {
                Column(modifier = Modifier.padding(12.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(list.name, style = MaterialTheme.typography.titleSmall)
                    IconButton(
                      onClick = { onDeleteList(list.id) },
                      modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                      Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete list", modifier = Modifier.size(18.dp))
                    }
                  }
                  list.items.forEach { item ->
                    Row(
                      modifier =
                        Modifier.fillMaxWidth()
                          .clickable { onToggleListItem(list.id, item.id) }
                          .padding(vertical = 4.dp),
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Icon(
                        imageVector =
                          if (item.checked) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                        contentDescription = if (item.checked) "Checked" else "Unchecked",
                        tint =
                          if (item.checked) MaterialTheme.colorScheme.primary
                          else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                      )
                      Spacer(modifier = Modifier.width(8.dp))
                      Text(
                        text = item.text,
                        style = MaterialTheme.typography.bodyMedium,
                        textDecoration = if (item.checked) TextDecoration.LineThrough else TextDecoration.None,
                        modifier = Modifier.weight(1f),
                      )
                      IconButton(
                        onClick = { onDeleteListItem(list.id, item.id) },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                      ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove item", modifier = Modifier.size(16.dp))
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }
      Spacer(modifier = Modifier.height(14.dp))
    }
  }

  if (showNoteEditor) {
    val existing = editingNote
    var title by remember(existing) { mutableStateOf(existing?.title.orEmpty()) }
    var body by remember(existing) { mutableStateOf(existing?.body.orEmpty()) }
    AlertDialog(
      onDismissRequest = { showNoteEditor = false },
      title = { Text(if (existing == null) "New Note" else "Edit Note") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Title") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = body,
            onValueChange = { body = it },
            label = { Text("Details") },
            minLines = 3,
            maxLines = 6,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (title.isNotBlank() || body.isNotBlank()) {
              onSaveNote(existing?.id, title, body)
              showNoteEditor = false
            }
          },
          enabled = title.isNotBlank() || body.isNotBlank(),
        ) { Text("Save") }
      },
      dismissButton = { TextButton(onClick = { showNoteEditor = false }) { Text("Cancel") } },
    )
  }

  if (showListEditor) {
    var listName by remember { mutableStateOf("") }
    var itemsRaw by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showListEditor = false },
      title = { Text("Add to List") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = listName,
            onValueChange = { listName = it },
            label = { Text("List name (e.g. Groceries)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = itemsRaw,
            onValueChange = { itemsRaw = it },
            label = { Text("Items (one per line)") },
            minLines = 3,
            maxLines = 6,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val parsed = itemsRaw.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (listName.isNotBlank() && parsed.isNotEmpty()) {
              onAddListItems(listName, parsed)
              showListEditor = false
            }
          },
          enabled = listName.isNotBlank() && itemsRaw.isNotBlank(),
        ) { Text("Save") }
      },
      dismissButton = { TextButton(onClick = { showListEditor = false }) { Text("Cancel") } },
    )
  }
}
