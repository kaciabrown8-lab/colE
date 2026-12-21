package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.VoiceReaderController
import com.example.auth.AuthScreen
import com.example.auth.authStateFlow
import com.example.core.configureAppCheck
import com.example.data.LOCAL_USER_ID
import com.example.proactive.AppThemeMode
import com.example.proactive.ProactivePreferences
import com.example.ui.RelayAppShell
import com.example.ui.theme.RelayAgentTheme
import com.example.voice.EXTRA_LAUNCH_LIVE_VOICE
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
  private var sharedIncomingText by mutableStateOf<String?>(null)
  private var launchLiveVoice by mutableStateOf(false)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    // Configure Firebase App Check with launch intent before rendering UI or creating ViewModels
    configureAppCheck(this, intent)
    sharedIncomingText = extractSharedText(intent)
    launchLiveVoice = intent?.getBooleanExtra(EXTRA_LAUNCH_LIVE_VOICE, false) == true

    enableEdgeToEdge()
    setContent {
      var themeMode by remember { mutableStateOf(ProactivePreferences.getThemeMode(this)) }
      val systemDark = isSystemInDarkTheme()
      val useDark =
        when (themeMode) {
          AppThemeMode.DARK -> true
          AppThemeMode.LIGHT -> false
          AppThemeMode.SYSTEM -> systemDark
        }
      RelayAgentTheme(darkTheme = useDark) {
        AppContent(
          sharedText = sharedIncomingText,
          launchLiveVoice = launchLiveVoice,
          themeMode = themeMode,
          onChangeThemeMode = { next ->
            themeMode = next
            ProactivePreferences.setThemeMode(this, next)
          },
          onConsumeSharedText = { sharedIncomingText = null },
          onConsumeLaunchLiveVoice = { launchLiveVoice = false },
        )
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    extractSharedText(intent)?.let { incoming ->
      sharedIncomingText = incoming
    }
    if (intent.getBooleanExtra(EXTRA_LAUNCH_LIVE_VOICE, false)) {
      launchLiveVoice = true
    }
  }

  private fun extractSharedText(intent: Intent?): String? {
    if (intent?.action != Intent.ACTION_SEND) return null
    val type = intent.type ?: return null
    if (!type.startsWith("text/")) return null
    val raw = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
    return raw?.takeIf { it.isNotEmpty() }?.take(8000)
  }
}


@Composable
private fun AppContent(
  sharedText: String?,
  launchLiveVoice: Boolean,
  themeMode: AppThemeMode,
  onChangeThemeMode: (AppThemeMode) -> Unit,
  onConsumeSharedText: () -> Unit,
  onConsumeLaunchLiveVoice: () -> Unit,
  auth: FirebaseAuth = Firebase.auth,
) {
  val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
  val user = currentUser
  val activeId = user?.uid ?: LOCAL_USER_ID
  key(activeId) {
    RelayAppShell(
      currentUserId = activeId,
      userDisplayName = user?.displayName ?: "Local Mode",
      userEmail = user?.email,
      isLocalOnly = (user == null),
      sharedIncomingText = sharedText,
      onConsumeSharedText = onConsumeSharedText,
      launchLiveVoice = launchLiveVoice,
      onConsumeLaunchLiveVoice = onConsumeLaunchLiveVoice,
      themeMode = themeMode,
      onChangeThemeMode = onChangeThemeMode,
    )
  }
}

@Composable
private fun PairingFreeSharedReaderCard(
  sharedText: String,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val reader = remember(context) { VoiceReaderController(context) }
  val readerState by reader.state.collectAsStateWithLifecycle()

  DisposableEffect(reader) {
    onDispose { reader.release() }
  }

  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    tonalElevation = 6.dp,
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Shared Text Ready to Read", style = MaterialTheme.typography.titleSmall)
        IconButton(onClick = {
          reader.stopAndClose()
          onDismiss()
        }) {
          Icon(Icons.Rounded.Close, contentDescription = "Dismiss shared reader")
        }
      }
      Text(
        text = sharedText.take(220),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.height(10.dp))
      Button(
        onClick = {
          if (readerState.isActive) reader.togglePlayPause()
          else reader.readText("Shared Text", sharedText)
        },
        modifier = Modifier.fillMaxWidth(),
      ) {
        Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          when {
            readerState.isActive && readerState.isPlaying -> "Pause Reading"
            readerState.isActive -> "Resume Reading"
            else -> "Read Aloud (No Sign-In Needed)"
          }
        )
      }
    }
  }
}
