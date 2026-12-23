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
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.actions.ApprovalStatus
import com.example.actions.BackgroundApprovalManager
import com.example.actions.DeviceController
import com.example.actions.PendingApprovalRequest
import com.example.actions.PendingApprovalStore
import com.example.actions.WakePhraseDetector
import com.example.ai.OfflineAssistantEngine
import com.example.data.LocalWorkspaceStore
import com.example.proactive.ProactivePreferences
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Foreground microphone service that provides zero-tap hands-free "Hey Cole"
 * wake-word activation, automatic follow-up command capture, spoken approval
 * responses, on-device TTS replies, and clean foreground mic handoff.
 */
class ColeBackgroundService : Service(), TextToSpeech.OnInitListener {
  private enum class ListenPhase {
    STANDBY,
    AWAITING_COMMAND,
  }

  private val handler = Handler(Looper.getMainLooper())
  private var recognizer: SpeechRecognizer? = null
  private var tts: TextToSpeech? = null
  private var ttsReady = false
  private var shouldKeepListening = false
  private var pausedForForeground = false
  private var speakingNow = false
  private var busyErrorStreak = 0
  private var lastWakeMs = 0L
  private var listenPhase = ListenPhase.STANDBY

  private val restartRunnable = Runnable {
    if (shouldKeepListening && !pausedForForeground && !speakingNow) {
      startRecognitionCycle()
    }
  }

  private val commandTimeoutRunnable = Runnable {
    if (listenPhase == ListenPhase.AWAITING_COMMAND) {
      listenPhase = ListenPhase.STANDBY
      ColeAvatarOverlayManager.hide()
      updateForegroundNotification()
      if (shouldKeepListening && !pausedForForeground && !speakingNow) {
        handler.removeCallbacks(restartRunnable)
        handler.postDelayed(restartRunnable, 400L)
      }
    }
  }

  override fun onCreate() {
    super.onCreate()
    PendingApprovalStore.ensureLoaded(this)
    tts = runCatching { TextToSpeech(this, this) }.getOrNull()
  }

  override fun onInit(status: Int) {
    if (status == TextToSpeech.SUCCESS) {
      runCatching {
        tts?.language = Locale.getDefault()
        tts?.setOnUtteranceProgressListener(
          object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
              speakingNow = true
            }

            override fun onDone(utteranceId: String?) {
              handler.post { finishSpeakingAndResume() }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
              handler.post { finishSpeakingAndResume() }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
              handler.post { finishSpeakingAndResume() }
            }
          }
        )
      }
      ttsReady = true
    }
  }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_STOP -> {
        shouldKeepListening = false
        pausedForForeground = false
        listenPhase = ListenPhase.STANDBY
        ProactivePreferences.setBackgroundWakeEnabled(this, false)
        ColeAvatarOverlayManager.hide()
        stopSelf()
        return START_NOT_STICKY
      }
      ACTION_PAUSE_FOR_APP -> {
        pausedForForeground = true
        listenPhase = ListenPhase.STANDBY
        handler.removeCallbacks(restartRunnable)
        handler.removeCallbacks(commandTimeoutRunnable)
        destroyRecognizer()
        return if (shouldKeepListening) START_STICKY else START_NOT_STICKY
      }
      ACTION_RESUME_AFTER_APP -> {
        pausedForForeground = false
        if (shouldKeepListening && !speakingNow) {
          handler.removeCallbacks(restartRunnable)
          handler.postDelayed(restartRunnable, 500L)
        }
        return if (shouldKeepListening) START_STICKY else START_NOT_STICKY
      }
      ACTION_PREVIEW_AVATAR -> {
        val wakeWord = ProactivePreferences.getCustomWakeWord(this)
        if (!ColeAvatarOverlayManager.show(this, "$wakeWord • Listening hands-free")) {
          postWakeNotification("Enable Display Over Other Apps in Settings to show $wakeWord on your home screen.")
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
    pausedForForeground = false
    listenPhase = ListenPhase.STANDBY
    _isRunning.value = true
    handler.removeCallbacks(restartRunnable)
    handler.post(restartRunnable)
    return START_STICKY
  }

  override fun onDestroy() {
    shouldKeepListening = false
    pausedForForeground = false
    speakingNow = false
    _isRunning.value = false
    handler.removeCallbacksAndMessages(null)
    destroyRecognizer()
    runCatching {
      tts?.stop()
      tts?.shutdown()
    }
    tts = null
    ttsReady = false
    super.onDestroy()
  }

  private fun destroyRecognizer() {
    runCatching {
      recognizer?.cancel()
      recognizer?.destroy()
    }
    recognizer = null
  }

  private fun ensureRecognizer(): SpeechRecognizer? {
    if (!SpeechRecognizer.isRecognitionAvailable(this)) return null
    if (recognizer == null) {
      recognizer =
        SpeechRecognizer.createSpeechRecognizer(this).apply {
          setRecognitionListener(
            object : RecognitionListener {
              override fun onReadyForSpeech(params: Bundle?) {
                busyErrorStreak = 0
              }

              override fun onBeginningOfSpeech() {
                busyErrorStreak = 0
              }

              override fun onRmsChanged(rmsdB: Float) = Unit
              override fun onBufferReceived(buffer: ByteArray?) = Unit
              override fun onEndOfSpeech() = Unit

              override fun onError(error: Int) {
                if (!shouldKeepListening || pausedForForeground || speakingNow) return
                when (error) {
                  SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                    stopSelf()
                    return
                  }
                  SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                    busyErrorStreak += 1
                    if (busyErrorStreak >= 2) {
                      destroyRecognizer()
                      busyErrorStreak = 0
                    }
                    handler.removeCallbacks(restartRunnable)
                    handler.postDelayed(restartRunnable, 1000L)
                    return
                  }
                }
                busyErrorStreak = 0
                val backoffMs =
                  when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> if (listenPhase == ListenPhase.AWAITING_COMMAND) 300L else 480L
                    else -> 2200L
                  }
                handler.removeCallbacks(restartRunnable)
                handler.postDelayed(restartRunnable, backoffMs)
              }

              override fun onPartialResults(partialResults: Bundle?) {
                if (listenPhase != ListenPhase.STANDBY) return
                val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (text.isNotBlank()) {
                  val wakeWord = ProactivePreferences.getCustomWakeWord(this@ColeBackgroundService)
                  if (WakePhraseDetector.matchesWakeWord(text, wakeWord)) {
                    val remainder = WakePhraseDetector.stripWakePrefix(text, wakeWord)
                    if (remainder.isBlank()) {
                      // Immediately surface listening feedback before user finishes pause
                      ColeAvatarOverlayManager.show(this@ColeBackgroundService, "$wakeWord • Listening…")
                    }
                  }
                }
              }

              override fun onResults(results: Bundle?) {
                busyErrorStreak = 0
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (text.isNotBlank()) {
                  handleTranscript(text)
                }
                if (shouldKeepListening && !pausedForForeground && !speakingNow) {
                  handler.removeCallbacks(restartRunnable)
                  handler.postDelayed(restartRunnable, 420L)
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
    val preferOffline = ProactivePreferences.isPreferOfflineRecognitionEnabled(this)
    val silenceMs = if (listenPhase == ListenPhase.AWAITING_COMMAND) 1600L else 1200L
    val intent =
      Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, silenceMs)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, silenceMs - 200L)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
        if (preferOffline) {
          putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        }
      }
    runCatching { sr.startListening(intent) }
      .onFailure {
        if (shouldKeepListening && !pausedForForeground && !speakingNow) {
          handler.postDelayed(restartRunnable, 2800L)
        }
      }
  }

  private fun handleTranscript(transcript: String) {
    val wakeWord = ProactivePreferences.getCustomWakeWord(this)

    // Phase 2: User already said "Hey Cole" and is now speaking their follow-up command hands-free
    if (listenPhase == ListenPhase.AWAITING_COMMAND) {
      handler.removeCallbacks(commandTimeoutRunnable)
      listenPhase = ListenPhase.STANDBY
      updateForegroundNotification()

      if (WakePhraseDetector.matchesStandbyCommand(transcript)) {
        ColeAvatarOverlayManager.hide()
        speakFeedback("Standing by.")
        return
      }
      val stripped =
        if (WakePhraseDetector.matchesWakeWord(transcript, wakeWord)) {
          WakePhraseDetector.stripWakePrefix(transcript, wakeWord)
        } else {
          transcript.trim()
        }
      if (stripped.isNotBlank()) {
        processSpokenCommand(stripped, wakeWord)
      }
      return
    }

    // Phase 1: Passive wake-word standby
    val now = System.currentTimeMillis()
    if (now - lastWakeMs < 2400L) return
    if (!WakePhraseDetector.matchesWakeWord(transcript, wakeWord)) return

    lastWakeMs = now
    playWakeChime()
    val commandAfterWake = WakePhraseDetector.stripWakePrefix(transcript, wakeWord)

    if (commandAfterWake.length >= 2) {
      processSpokenCommand(commandAfterWake, wakeWord)
      return
    }

    // No command spoken yet -> immediately capture follow-up speech hands-free (zero buttons!)
    listenPhase = ListenPhase.AWAITING_COMMAND
    updateForegroundNotification()
    val shownOverlay = ColeAvatarOverlayManager.show(this, "$wakeWord • Listening…")
    if (!shownOverlay) {
      postWakeNotification("Listening hands-free—speak your command now.")
    }
    handler.removeCallbacks(commandTimeoutRunnable)
    handler.postDelayed(commandTimeoutRunnable, COMMAND_WINDOW_MS)
  }

  private fun processSpokenCommand(command: String, wakeWord: String) {
    // Allow zero-touch spoken approve/deny for any pending background request
    val pending = PendingApprovalStore.requests.value.firstOrNull { it.status == ApprovalStatus.PENDING }
    if (pending != null) {
      if (WakePhraseDetector.matchesConfirmCommand(command)) {
        PendingApprovalStore.updateStatus(this, pending.id, ApprovalStatus.APPROVED)
        BackgroundApprovalManager.executeApprovedRequest(this, pending)
        ColeAvatarOverlayManager.show(this, "$wakeWord • Approved")
        speakFeedback("Approved: ${pending.title}")
        return
      }
      if (WakePhraseDetector.matchesDenyCommand(command)) {
        PendingApprovalStore.updateStatus(this, pending.id, ApprovalStatus.DENIED)
        ColeAvatarOverlayManager.show(this, "$wakeWord • Cancelled")
        speakFeedback("Cancelled: ${pending.title}")
        return
      }
    }

    // Direct zero-tap device commands (flashlight, volume, battery, storage, apps, etc.)
    val deviceResult = DeviceController.tryHandleNaturalDeviceCommand(this, command)
    if (deviceResult != null) {
      ColeAvatarOverlayManager.show(this, "$wakeWord • ${deviceResult.label}")
      speakFeedback(deviceResult.detail)
      return
    }

    val localStore = LocalWorkspaceStore(this)
    val plan =
      OfflineAssistantEngine.handleTurn(
        utterance = command,
        notes = localStore.getNotesSnapshot(),
        lists = localStore.getListsSnapshot(),
        memories = emptyList(),
        openGoals = emptyList(),
        fallbackReason = "Hands-free voice command",
      )

    if (plan.actions.isNotEmpty()) {
      val requireApproval = ProactivePreferences.isBackgroundApprovalRequired(this)
      plan.actions.forEach { action ->
        val req =
          PendingApprovalRequest(
            title = action.title.ifBlank { action.type.name.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() } },
            detail = "Heard \"Hey $wakeWord, $command\". Say yes to approve or no to deny.",
            source = "Hey $wakeWord",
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
      if (requireApproval) {
        ColeAvatarOverlayManager.show(this, "$wakeWord • Say yes or no")
        speakFeedback("Ready to ${plan.actions.first().title.ifBlank { "run that action" }}. Say yes to approve or no to cancel.")
        // Open follow-up listening window so user can approve hands-free!
        listenPhase = ListenPhase.AWAITING_COMMAND
        handler.removeCallbacks(commandTimeoutRunnable)
        handler.postDelayed(commandTimeoutRunnable, COMMAND_WINDOW_MS)
      } else {
        val summary = plan.spokenReply.ifBlank { "Done." }
        ColeAvatarOverlayManager.show(this, "$wakeWord • Done")
        speakFeedback(summary)
      }
      return
    }

    // Conversational reply spoken aloud without opening the app or pressing a button
    val reply = plan.spokenReply.ifBlank { "I'm here and ready." }.take(280)
    ColeAvatarOverlayManager.show(this, "$wakeWord • ${reply.take(42)}")
    speakFeedback(reply)
  }

  private fun speakFeedback(text: String) {
    val clean = text.trim()
    if (clean.isEmpty()) return
    if (!ProactivePreferences.isBackgroundSpokenReplyEnabled(this) || ProactivePreferences.isAiVoiceMuted(this)) {
      return
    }
    if (!ttsReady || tts == null) {
      postWakeNotification(clean)
      return
    }

    speakingNow = true
    handler.removeCallbacks(restartRunnable)
    runCatching { recognizer?.cancel() }

    val volume = ProactivePreferences.getAiVoiceVolume(this).coerceIn(0f, 1f)
    val params =
      Bundle().apply {
        putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume)
      }
    val spoken =
      runCatching {
        tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, params, "cole_bg_${System.currentTimeMillis()}")
      }.getOrDefault(TextToSpeech.ERROR)
    if (spoken != TextToSpeech.SUCCESS) {
      finishSpeakingAndResume()
    } else {
      // Safety fallback in case TTS callback never fires on some OEM engines
      handler.postDelayed({ if (speakingNow) finishSpeakingAndResume() }, 12_000L)
    }
  }

  private fun finishSpeakingAndResume() {
    speakingNow = false
    if (shouldKeepListening && !pausedForForeground) {
      handler.removeCallbacks(restartRunnable)
      handler.postDelayed(restartRunnable, 400L)
    }
  }

  private fun playWakeChime() {
    runCatching {
      val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 55)
      tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 140)
      handler.postDelayed({ runCatching { tg.release() } }, 320L)
    }
  }

  private fun ensureChannels() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      if (nm.getNotificationChannel(BG_CHANNEL_ID) == null) {
        nm.createNotificationChannel(
          NotificationChannel(BG_CHANNEL_ID, "Cole Background Listener", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Keeps Cole ready hands-free when you say your wake word."
          }
        )
      }
      if (nm.getNotificationChannel(WAKE_CHANNEL_ID) == null) {
        nm.createNotificationChannel(
          NotificationChannel(WAKE_CHANNEL_ID, "Cole Wake Alerts", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Alerts when Cole hears your wake word."
          }
        )
      }
    }
  }

  private fun updateForegroundNotification() {
    runCatching {
      val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      nm.notify(FG_NOTIFICATION_ID, buildForegroundNotification())
    }
  }

  private fun buildForegroundNotification(): Notification {
    val wakeWord = ProactivePreferences.getCustomWakeWord(this)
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

    val title =
      if (listenPhase == ListenPhase.AWAITING_COMMAND) "$wakeWord is listening for your command…"
      else "$wakeWord hands-free listener active"
    val text =
      if (listenPhase == ListenPhase.AWAITING_COMMAND) "Speak now—no buttons needed."
      else "Say \"Hey $wakeWord\" followed by any command."

    return NotificationCompat.Builder(this, BG_CHANNEL_ID)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle(title)
      .setContentText(text)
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

    val wakeWord = ProactivePreferences.getCustomWakeWord(this)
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
        .setContentTitle("$wakeWord heard \"Hey $wakeWord\"")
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
    const val ACTION_PAUSE_FOR_APP = "com.example.voice.ACTION_PAUSE_FOR_APP"
    const val ACTION_RESUME_AFTER_APP = "com.example.voice.ACTION_RESUME_AFTER_APP"
    const val ACTION_PREVIEW_AVATAR = "com.example.voice.ACTION_PREVIEW_AVATAR"

    private const val BG_CHANNEL_ID = "cole_bg_listener_channel"
    private const val WAKE_CHANNEL_ID = "cole_wake_alert_channel"
    private const val FG_NOTIFICATION_ID = 5101
    private const val WAKE_NOTIFICATION_ID = 5102
    private const val COMMAND_WINDOW_MS = 10_000L

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    fun start(context: Context) {
      val intent = Intent(context, ColeBackgroundService::class.java).setAction(ACTION_START)
      ContextCompat.startForegroundService(context, intent)
    }

    fun stop(context: Context) {
      val intent = Intent(context, ColeBackgroundService::class.java).setAction(ACTION_STOP)
      runCatching { context.startService(intent) }
    }

    fun pauseForForeground(context: Context) {
      if (!_isRunning.value) return
      val intent = Intent(context, ColeBackgroundService::class.java).setAction(ACTION_PAUSE_FOR_APP)
      runCatching { context.startService(intent) }
    }

    fun resumeAfterForeground(context: Context) {
      if (!_isRunning.value) return
      val intent = Intent(context, ColeBackgroundService::class.java).setAction(ACTION_RESUME_AFTER_APP)
      runCatching { context.startService(intent) }
    }
  }
}
