package com.example.voice

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.actions.BackgroundApprovalManager
import com.example.actions.PendingApprovalRequest
import com.example.actions.WakePhraseDetector
import com.example.ai.OfflineAssistantEngine
import com.example.data.LocalWorkspaceStore
import com.example.proactive.ProactivePreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Foreground microphone service that listens in the background for "Hey Cole"
 * and displays the glowing Cole avatar floating on the device home screen.
 */
class ColeBackgroundService : Service() {
  private val handler = Handler(Looper.getMainLooper())
  private var recognizer: SpeechRecognizer? = null
  private var shouldKeepListening = false
  private var lastWakeMs = 0L

  private val restartRunnable = Runnable {
    if (shouldKeepListening) {
      startRecognitionCycle()
    }
  }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_STOP -> {
        shouldKeepListening = false
        ProactivePreferences.setBackgroundWakeEnabled(this, false)
        ColeAvatarOverlayManager.hide()
        stopSelf()
        return START_NOT_STICKY
      }
      ACTION_PREVIEW_AVATAR -> {
        if (!ColeAvatarOverlayManager.show(this, "Cole • Say \"Hey Cole\"")) {
          postWakeNotification("Enable Display Over Other Apps in Settings to show Cole on your home screen.")
        }
        return if (shouldKeepListening) START_STICKY else START_NOT_STICKY
      }
    }

    if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
      stopSelf()
      return START_NOT_STICKY
    }

    ensureChannels()
    val notification = buildForegroundNotification()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      ServiceCompat.startForeground(
        this,
        FG_NOTIFICATION_ID,
        notification,
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
          ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else {
          0
        },
      )
    } else {
      startForeground(FG_NOTIFICATION_ID, notification)
    }

    shouldKeepListening = true
    _isRunning.value = true
    handler.removeCallbacks(restartRunnable)
    handler.post(restartRunnable)
    return START_STICKY
  }

  override fun onDestroy() {
    shouldKeepListening = false
    _isRunning.value = false
    handler.removeCallbacksAndMessages(null)
    runCatching {
      recognizer?.cancel()
      recognizer?.destroy()
    }
    recognizer = null
    super.onDestroy()
  }

  private fun ensureRecognizer(): SpeechRecognizer? {
    if (!SpeechRecognizer.isRecognitionAvailable(this)) return null
    if (recognizer == null) {
      recognizer =
        SpeechRecognizer.createSpeechRecognizer(this).apply {
          setRecognitionListener(
            object : RecognitionListener {
              override fun onReadyForSpeech(params: Bundle?) = Unit
              override fun onBeginningOfSpeech() = Unit
              override fun onRmsChanged(rmsdB: Float) = Unit
              override fun onBufferReceived(buffer: ByteArray?) = Unit
              override fun onEndOfSpeech() = Unit

              override fun onError(error: Int) {
                if (!shouldKeepListening) return
                val backoffMs =
                  when (error) {
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                      stopSelf()
                      return
                    }
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> 550L
                    else -> 2500L
                  }
                handler.removeCallbacks(restartRunnable)
                handler.postDelayed(restartRunnable, backoffMs)
              }

              override fun onPartialResults(partialResults: Bundle?) {
                val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (text.isNotBlank()) handleTranscript(text)
              }

              override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (text.isNotBlank()) handleTranscript(text)
                if (shouldKeepListening) {
                  handler.removeCallbacks(restartRunnable)
                  handler.postDelayed(restartRunnable, 500L)
                }
              }

              override fun onEvent(eventType: Int, params: Bundle?) = Unit
            }
          )
        }
    }
    return recognizer
  }

  private fun startRecognitionCycle() {
    val sr = ensureRecognizer() ?: return
    val intent =
      Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
      }
    runCatching { sr.startListening(intent) }
      .onFailure {
        if (shouldKeepListening) {
          handler.postDelayed(restartRunnable, 3000L)
        }
      }
  }

  private fun handleTranscript(transcript: String) {
    val now = System.currentTimeMillis()
    if (now - lastWakeMs < 4000L) return
    if (!WakePhraseDetector.matchesWakeWord(transcript, "Cole")) return

    lastWakeMs = now
    playWakeChime()
    val commandAfterWake =
      transcript
        .replace(Regex("^.*?(?:hey|hi|ok|okay)\\s+(?:cole|coal|relay|hermes)[,\\s]*", RegexOption.IGNORE_CASE), "")
        .trim()

    val shownOverlay = ColeAvatarOverlayManager.show(this, "Cole • Tap to talk")
    if (commandAfterWake.length >= 4) {
      val localStore = LocalWorkspaceStore(this)
      val plan =
        OfflineAssistantEngine.handleTurn(
          utterance = commandAfterWake,
          notes = localStore.getNotesSnapshot(),
          lists = localStore.getListsSnapshot(),
          memories = emptyList(),
          openGoals = emptyList(),
          fallbackReason = "Background voice command",
        )
      if (plan.actions.isNotEmpty()) {
        val requireApproval = ProactivePreferences.isBackgroundApprovalRequired(this)
        plan.actions.forEach { action ->
          val req =
            PendingApprovalRequest(
              title = action.title.ifBlank { action.type.name.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() } },
              detail = "Heard \"Hey Cole, $commandAfterWake\". Tap Approve to run or Deny to cancel.",
              source = "Hey Cole",
              actionType = action.type,
              actionTitle = action.title,
              actionBody = action.body,
              listName = action.listName,
              items = action.items,
              hour = action.hour,
              minute = action.minute,
              durationSeconds = action.durationSeconds,
              startOffsetMinutes = action.startOffsetMinutes,
            )
          if (requireApproval) {
            BackgroundApprovalManager.enqueueAndNotify(this, req)
          } else {
            BackgroundApprovalManager.executeApprovedRequest(this, req)
          }
        }
        return
      }
    }

    postWakeNotification(
      if (shownOverlay) "Tap Cole's avatar on your screen to chat."
      else "Say \"Hey Cole\" or tap here to start live voice chat."
    )
  }

  private fun playWakeChime() {
    runCatching {
      val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 55)
      tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 160)
      handler.postDelayed({ runCatching { tg.release() } }, 350L)
    }
  }

  private fun ensureChannels() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      if (nm.getNotificationChannel(BG_CHANNEL_ID) == null) {
        nm.createNotificationChannel(
          NotificationChannel(BG_CHANNEL_ID, "Cole Background Listener", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Keeps Cole ready when you say \"Hey Cole\"."
          }
        )
      }
      if (nm.getNotificationChannel(WAKE_CHANNEL_ID) == null) {
        nm.createNotificationChannel(
          NotificationChannel(WAKE_CHANNEL_ID, "Cole Wake Alerts", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Alerts when Cole hears \"Hey Cole\"."
          }
        )
      }
    }
  }

  private fun buildForegroundNotification(): Notification {
    val openAppPending =
      PendingIntent.getActivity(
        this,
        101,
        Intent(this, MainActivity::class.java).apply {
          putExtra(EXTRA_LAUNCH_LIVE_VOICE, true)
          flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    val stopPending =
      PendingIntent.getService(
        this,
        102,
        Intent(this, ColeBackgroundService::class.java).setAction(ACTION_STOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    val previewPending =
      PendingIntent.getService(
        this,
        103,
        Intent(this, ColeBackgroundService::class.java).setAction(ACTION_PREVIEW_AVATAR),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    return NotificationCompat.Builder(this, BG_CHANNEL_ID)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle("Cole is listening in the background")
      .setContentText("Say \"Hey Cole\" to summon Cole's avatar on your home screen.")
      .setOngoing(true)
      .setContentIntent(openAppPending)
      .addAction(0, "Show Avatar", previewPending)
      .addAction(0, "Stop", stopPending)
      .build()
  }

  private fun postWakeNotification(body: String) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) return

    val openLive =
      PendingIntent.getActivity(
        this,
        104,
        Intent(this, MainActivity::class.java).apply {
          putExtra(EXTRA_LAUNCH_LIVE_VOICE, true)
          flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val notif =
      NotificationCompat.Builder(this, WAKE_CHANNEL_ID)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle("Cole heard \"Hey Cole\"")
        .setContentText(body)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setAutoCancel(true)
        .setContentIntent(openLive)
        .build()

    NotificationManagerCompat.from(this).notify(WAKE_NOTIFICATION_ID, notif)
  }

  companion object {
    const val ACTION_START = "com.example.voice.ACTION_START_COLE"
    const val ACTION_STOP = "com.example.voice.ACTION_STOP_COLE"
    const val ACTION_PREVIEW_AVATAR = "com.example.voice.ACTION_PREVIEW_AVATAR"

    private const val BG_CHANNEL_ID = "cole_bg_listener_channel"
    private const val WAKE_CHANNEL_ID = "cole_wake_alert_channel"
    private const val FG_NOTIFICATION_ID = 5101
    private const val WAKE_NOTIFICATION_ID = 5102

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    fun start(context: Context) {
      val intent = Intent(context, ColeBackgroundService::class.java).setAction(ACTION_START)
      ContextCompat.startForegroundService(context, intent)
    }

    fun stop(context: Context) {
      val intent = Intent(context, ColeBackgroundService::class.java).setAction(ACTION_STOP)
      context.startService(intent)
    }
  }
}
