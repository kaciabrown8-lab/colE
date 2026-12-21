package com.example.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AgentSession
import com.example.data.ProactiveBriefing
import com.example.ui.theme.AuraCyanBright
import com.example.ui.theme.AuraGlassBorder
import com.example.ui.theme.AuraSoftViolet

@Composable
fun HistoryScreen(
  sessions: List<AgentSession>,
  briefings: List<ProactiveBriefing>,
  selectedSessionId: String?,
  onResumeSession: (AgentSession) -> Unit,
  onNewSession: () -> Unit,
  onDeleteSession: (String) -> Unit,
) {
  var searchQuery by remember { mutableStateOf("") }

  val filteredSessions =
    remember(sessions, searchQuery) {
      val q = searchQuery.trim().lowercase()
      if (q.isEmpty()) sessions
      else {
        sessions.filter {
          it.title.lowercase().contains(q) ||
            it.lastPreview.lowercase().contains(q) ||
            it.agentName.lowercase().contains(q)
        }
      }
    }

  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    Column(modifier = Modifier.widthIn(max = 760.dp).fillMaxSize().padding(horizontal = 16.dp)) {
      Spacer(modifier = Modifier.height(14.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("History", style = MaterialTheme.typography.headlineMedium)
          Text(
            text = "${sessions.size} conversations • saved on-device",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        FilledTonalButton(
          onClick = onNewSession,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("history_new_session_button"),
        ) {
          Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("New Chat")
        }
      }

      Spacer(modifier = Modifier.height(12.dp))
      OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        modifier = Modifier.fillMaxWidth().testTag("history_search_input"),
        placeholder = { Text("Search past conversations…") },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Color(0xB30D122E),
            unfocusedContainerColor = Color(0x880D122E),
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = AuraGlassBorder,
          ),
      )

      Spacer(modifier = Modifier.height(14.dp))

      if (filteredSessions.isEmpty() && briefings.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
              imageVector = Icons.Rounded.History,
              contentDescription = null,
              tint = AuraSoftViolet,
              modifier = Modifier.size(48.dp),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text("No conversations yet", style = MaterialTheme.typography.titleMedium)
            Text(
              text = "Start speaking or typing on Home to build your history.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(bottom = 96.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          if (filteredSessions.isNotEmpty()) {
            item {
              Text(
                text = "Conversations",
                style = MaterialTheme.typography.labelMedium,
                color = AuraCyanBright,
                modifier = Modifier.padding(start = 4.dp, bottom = 2.dp),
              )
            }
            items(filteredSessions, key = { it.id }) { session ->
              val active = session.id == selectedSessionId
              Surface(
                modifier =
                  Modifier.fillMaxWidth()
                    .clickable { onResumeSession(session) }
                    .testTag("history_session_${session.id}"),
                shape = RoundedCornerShape(18.dp),
                color = if (active) Color(0xCC182357) else Color(0xB30F1536),
                border =
                  BorderStroke(
                    1.dp,
                    if (active) MaterialTheme.colorScheme.primary else AuraGlassBorder,
                  ),
              ) {
                Row(
                  modifier = Modifier.padding(14.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Icon(
                    imageVector = Icons.Rounded.ChatBubbleOutline,
                    contentDescription = null,
                    tint = if (active) AuraCyanBright else AuraSoftViolet,
                    modifier = Modifier.size(22.dp),
                  )
                  Spacer(modifier = Modifier.width(12.dp))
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
                      color = AuraCyanBright,
                    )
                    if (session.lastPreview.isNotBlank()) {
                      Text(
                        text = session.lastPreview,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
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
                      contentDescription = "Delete conversation",
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }
          }

          if (briefings.isNotEmpty() && searchQuery.isBlank()) {
            item {
              Spacer(modifier = Modifier.height(8.dp))
              Text(
                text = "Recent Morning Briefs & Check-Ins",
                style = MaterialTheme.typography.labelMedium,
                color = AuraSoftViolet,
                modifier = Modifier.padding(start = 4.dp, bottom = 2.dp),
              )
            }
            items(briefings.take(6), key = { "brief_${it.id}" }) { b ->
              Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = Color(0x9E101638),
                border = BorderStroke(1.dp, AuraGlassBorder.copy(alpha = 0.65f)),
              ) {
                Row(
                  modifier = Modifier.padding(14.dp),
                  verticalAlignment = Alignment.Top,
                ) {
                  Icon(
                    imageVector = Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    tint = AuraSoftViolet,
                    modifier = Modifier.size(20.dp).padding(top = 2.dp),
                  )
                  Spacer(modifier = Modifier.width(12.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(b.headline, style = MaterialTheme.typography.titleSmall)
                    Text(
                      text = b.callout,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = AuraCyanBright.copy(alpha = 0.7f),
                    modifier = Modifier.size(16.dp),
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}
