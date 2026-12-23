package com.example.audio

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class LiveVoiceState(
  val isAvailable: Boolean = true,
  val isListening: Boolean = false,
  val isContinuousMode: Boolean = false,
  val isPausedForSpeech: Boolean = false,
  val preferOffline: Boolean = false,
  val partialTranscript: String = "",
  val rmsLevel: Float = 0f,
  val errorMessage: String? = null,
)

/**
 * Wraps Android SpeechRecognizer for zero-touch, continuous voice activation
 * and recognition with automatic restart, echo-free pause/resume during TTS,
 * optional on-device offline preference, and live RMS feedback for the orb.
 */
class LiveVoiceController(
  context: Context,
  private val onFinalTranscript: (String) -> Unit,
  private val onPartialTranscript: (String) -> Unit = {},
) {
  private val appContext = context.applicationContext
  private val mainHandler = Handler(Looper.getMainLooper())
  private var recognizer: SpeechRecognizer? = null
  private var continuousDesired = false
  private var pausedForSpeech = false
  private var preferOffline = false
  private var busyErrorStreak = 0
  private var isReleased = false

  private val _state =
    MutableStateFlow(LiveVoiceState(isAvailable = SpeechRecognizer.isRecognitionAvailable(appContext)))
  val state: StateFlow<LiveVoiceState> = _state.asStateFlow()

  private val restartRunnable = Runnable {
    if (!isReleased && continuousDesired && !pausedForSpeech) {
      startRecognitionInternal()
    }
  }

  private fun scheduleRestart(delayMs: Long) {
    mainHandler.removeCallbacks(restartRunnable)
    if (!isReleased && continuousDesired && !pausedForSpeech) {
      mainHandler.postDelayed(restartRunnable, delayMs)
    }
  }

  private fun destroyRecognizer() {
    runCatching {
      recognizer?.cancel()
      recognizer?.destroy()
    }
    recognizer = null
  }

  private fun ensureRecognizer(): SpeechRecognizer? {
    if (isReleased) return null
    if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
      _state.value =
        _state.value.copy(
          isAvailable = false,
          isListening = false,
          errorMessage = "Speech recognition unavailable on this device.",
        )
      return null
    }
    if (recognizer == null) {
      recognizer =
        SpeechRecognizer.createSpeechRecognizer(appContext).apply {
          setRecognitionListener(
            object : RecognitionListener {
              override fun onReadyForSpeech(params: Bundle?) {
                busyErrorStreak = 0
                _state.value =
                  _state.value.copy(
                    isListening = true,
                    errorMessage = null,
                    partialTranscript = "",
                  )
              }

              override fun onBeginningOfSpeech() {
                busyErrorStreak = 0
                _state.value = _state.value.copy(isListening = true)
              }

              override fun onRmsChanged(rmsdB: Float) {
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                _state.value = _state.value.copy(rmsLevel = normalized)
              }

              override fun onBufferReceived(buffer: ByteArray?) = Unit

              override fun onEndOfSpeech() {
                _state.value = _state.value.copy(isListening = false, rmsLevel = 0f)
              }

              override fun onError(error: Int) {
                val stopDueToPermission = error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
                val message =
                  when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
                    SpeechRecognizer.ERROR_CLIENT -> null
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> null
                    SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission needed"
                    SpeechRecognizer.ERROR_NETWORK,
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network error during speech capture"
                    else -> null
                  }
                _state.value =
                  _state.value.copy(
                    isListening = false,
                    rmsLevel = 0f,
                    errorMessage = if (continuousDesired && message == null) null else message,
                  )

                if (stopDueToPermission) {
                  continuousDesired = false
                  _state.value = _state.value.copy(isContinuousMode = false)
                  return
                }

                if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) {
                  busyErrorStreak += 1
                  if (busyErrorStreak >= 2) {
                    destroyRecognizer()
                    busyErrorStreak = 0
                  }
                  scheduleRestart(850L)
                  return
                }

                busyErrorStreak = 0
                if (continuousDesired && !pausedForSpeech) {
                  val backoff =
                    when (error) {
                      SpeechRecognizer.ERROR_NO_MATCH,
                      SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> 320L
                      SpeechRecognizer.ERROR_CLIENT -> 500L
                      SpeechRecognizer.ERROR_NETWORK,
                      SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> 1800L
                      else -> 1400L
                    }
                  scheduleRestart(backoff)
                }
              }

              override fun onResults(results: Bundle?) {
                busyErrorStreak = 0
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val finalText = matches?.firstOrNull()?.trim().orEmpty()
                _state.value = _state.value.copy(isListening = false, rmsLevel = 0f, partialTranscript = "")
                if (finalText.isNotEmpty()) {
                  onFinalTranscript(finalText)
                }
                if (continuousDesired && !pausedForSpeech) {
                  scheduleRestart(350L)
                }
              }

              override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val partial = matches?.firstOrNull()?.trim().orEmpty()
                if (partial.isNotEmpty()) {
                  _state.value = _state.value.copy(partialTranscript = partial)
                  onPartialTranscript(partial)
                }
              }

              override fun onEvent(eventType: Int, params: Bundle?) = Unit
            }
          )
        }
    }
    return recognizer
  }

  private fun startRecognitionInternal() {
    val sr = ensureRecognizer() ?: return
    val intent =
      Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1400L)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1100L)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
        if (preferOffline) {
          putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        }
      }
    _state.value = _state.value.copy(isListening = true, errorMessage = null, partialTranscript = "")
    runCatching { sr.startListening(intent) }
      .onFailure {
        _state.value = _state.value.copy(isListening = false, errorMessage = "Could not start microphone.")
        scheduleRestart(1500L)
      }
  }

  fun setPreferOffline(prefer: Boolean) {
    preferOffline = prefer
    _state.value = _state.value.copy(preferOffline = prefer)
  }

  /**
   * Enables or disables zero-touch continuous listening. When enabled, SpeechRecognizer
   * automatically restarts after every utterance or timeout until disabled or paused.
   */
  fun setContinuousMode(enabled: Boolean) {
    mainHandler.post {
      continuousDesired = enabled
      _state.value = _state.value.copy(isContinuousMode = enabled)
      if (enabled && !pausedForSpeech) {
        if (!_state.value.isListening) {
          mainHandler.removeCallbacks(restartRunnable)
          startRecognitionInternal()
        }
      } else if (!enabled) {
        mainHandler.removeCallbacks(restartRunnable)
        stopRecognitionOnly()
      }
    }
  }

  /**
   * Temporarily pauses mic capture while Cole speaks or thinks so it never transcribes itself.
   */
  fun pauseForSpeech() {
    mainHandler.post {
      if (pausedForSpeech) return@post
      pausedForSpeech = true
      mainHandler.removeCallbacks(restartRunnable)
      runCatching { recognizer?.cancel() }
      _state.value = _state.value.copy(isListening = false, isPausedForSpeech = true, rmsLevel = 0f, partialTranscript = "")
    }
  }

  /**
   * Resumes continuous hands-free listening right after Cole finishes speaking.
   */
  fun resumeAfterSpeech() {
    mainHandler.post {
      if (!pausedForSpeech) return@post
      pausedForSpeech = false
      _state.value = _state.value.copy(isPausedForSpeech = false)
      if (continuousDesired && !isReleased) {
        scheduleRestart(250L)
      }
    }
  }

  fun startListening() {
    mainHandler.post {
      pausedForSpeech = false
      _state.value = _state.value.copy(isPausedForSpeech = false)
      mainHandler.removeCallbacks(restartRunnable)
      startRecognitionInternal()
    }
  }

  fun stopListening() {
    mainHandler.post {
      continuousDesired = false
      pausedForSpeech = false
      mainHandler.removeCallbacks(restartRunnable)
      _state.value = _state.value.copy(isContinuousMode = false, isPausedForSpeech = false)
      stopRecognitionOnly()
    }
  }

  private fun stopRecognitionOnly() {
    runCatching { recognizer?.cancel() }
    _state.value = _state.value.copy(isListening = false, rmsLevel = 0f, partialTranscript = "")
  }

  fun release() {
    isReleased = true
    continuousDesired = false
    pausedForSpeech = false
    mainHandler.removeCallbacksAndMessages(null)
    destroyRecognizer()
  }
}
