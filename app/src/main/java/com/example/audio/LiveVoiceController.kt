package com.example.audio

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class LiveVoiceState(
  val isAvailable: Boolean = true,
  val isListening: Boolean = false,
  val partialTranscript: String = "",
  val rmsLevel: Float = 0f,
  val errorMessage: String? = null,
)

/**
 * Wraps Android SpeechRecognizer for continuous, free-flowing voice input
 * with live partial captions and rms audio level feedback for the animated orb.
 */
class LiveVoiceController(
  context: Context,
  private val onFinalTranscript: (String) -> Unit,
) {
  private val appContext = context.applicationContext
  private var recognizer: SpeechRecognizer? = null
  private val _state =
    MutableStateFlow(LiveVoiceState(isAvailable = SpeechRecognizer.isRecognitionAvailable(appContext)))
  val state: StateFlow<LiveVoiceState> = _state.asStateFlow()

  private fun ensureRecognizer(): SpeechRecognizer? {
    if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
      _state.value = _state.value.copy(isAvailable = false, errorMessage = "Speech recognition unavailable on this device.")
      return null
    }
    if (recognizer == null) {
      recognizer =
        SpeechRecognizer.createSpeechRecognizer(appContext).apply {
          setRecognitionListener(
            object : RecognitionListener {
              override fun onReadyForSpeech(params: Bundle?) {
                _state.value = _state.value.copy(isListening = true, errorMessage = null, partialTranscript = "")
              }

              override fun onBeginningOfSpeech() {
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
                val message =
                  when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH -> null
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> null
                    SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission needed"
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network error during speech capture"
                    else -> null
                  }
                _state.value =
                  _state.value.copy(
                    isListening = false,
                    rmsLevel = 0f,
                    errorMessage = message,
                  )
              }

              override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val finalText = matches?.firstOrNull()?.trim().orEmpty()
                _state.value = _state.value.copy(isListening = false, rmsLevel = 0f, partialTranscript = "")
                if (finalText.isNotEmpty()) {
                  onFinalTranscript(finalText)
                }
              }

              override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val partial = matches?.firstOrNull()?.trim().orEmpty()
                if (partial.isNotEmpty()) {
                  _state.value = _state.value.copy(partialTranscript = partial)
                }
              }

              override fun onEvent(eventType: Int, params: Bundle?) = Unit
            }
          )
        }
    }
    return recognizer
  }

  fun startListening() {
    val sr = ensureRecognizer() ?: return
    val intent =
      Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
      }
    _state.value = _state.value.copy(isListening = true, errorMessage = null, partialTranscript = "")
    runCatching { sr.startListening(intent) }
      .onFailure {
        _state.value = _state.value.copy(isListening = false, errorMessage = "Could not start microphone.")
      }
  }

  fun stopListening() {
    runCatching { recognizer?.stopListening() }
    _state.value = _state.value.copy(isListening = false, rmsLevel = 0f)
  }

  fun release() {
    runCatching {
      recognizer?.cancel()
      recognizer?.destroy()
    }
    recognizer = null
  }
}
