package com.example.audio

import android.content.ContentValues
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ReaderState(
  val isActive: Boolean = false,
  val isPlaying: Boolean = false,
  val isReady: Boolean = false,
  val sourceLabel: String = "",
  val paragraphs: List<String> = emptyList(),
  val currentIndex: Int = 0,
  val speed: Float = 1.0f,
  val volume: Float = 0.85f,
  val isMuted: Boolean = false,
  val activeSpeaker: String = "",
  val usingServerAudio: Boolean = false,
  val isSynthesizingServer: Boolean = false,
  val errorMessage: String? = null,
) {
  val effectiveVolume: Float
    get() = if (isMuted) 0f else volume.coerceIn(0f, 1f)

  val currentParagraph: String
    get() = paragraphs.getOrNull(currentIndex).orEmpty()

  val progressLabel: String
    get() = if (paragraphs.isEmpty()) "0/0" else "${currentIndex + 1}/${paragraphs.size}"
}

class VoiceReaderController(context: Context) {
  private val appContext = context.applicationContext
  private val mainHandler = Handler(Looper.getMainLooper())
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  private var tts: TextToSpeech? = null
  private var mediaPlayer: MediaPlayer? = null
  private var pendingAction: (() -> Unit)? = null
  private var utteranceCounter = 0L

  private var activeDefaultProfile: VoiceProfile =
    VoiceStudioStore.starterProfiles.first()
  private var serverConfig: SelfHostedTtsConfig = SelfHostedTtsConfig()
  private var segmentQueue: List<VoiceScriptSegment> = emptyList()
  private var profileLookup: Map<String, VoiceProfile> = emptyMap()
  private var onExportCallback: ((Result<String>) -> Unit)? = null
  private var pendingExportFile: File? = null
  private var pendingExportName: String = ""

  private val _state = MutableStateFlow(ReaderState())
  val state: StateFlow<ReaderState> = _state.asStateFlow()

  private val _installedVoices = MutableStateFlow<List<InstalledVoiceInfo>>(emptyList())
  val installedVoices: StateFlow<List<InstalledVoiceInfo>> = _installedVoices.asStateFlow()

  fun setDefaultProfile(profile: VoiceProfile) {
    activeDefaultProfile = profile
    _state.update { it.copy(speed = profile.speechRate) }
  }

  fun setServerConfig(config: SelfHostedTtsConfig) {
    serverConfig = config
  }

  fun setVoiceVolume(volume: Float) {
    val clamped = volume.coerceIn(0f, 1f)
    val shouldMute = clamped <= 0.001f
    _state.update { it.copy(volume = clamped, isMuted = shouldMute) }
    val eff = if (shouldMute) 0f else clamped
    runCatching { mediaPlayer?.setVolume(eff, eff) }
  }

  fun setVoiceMuted(muted: Boolean) {
    _state.update { it.copy(isMuted = muted) }
    val eff = if (muted) 0f else _state.value.volume.coerceIn(0f, 1f)
    runCatching { mediaPlayer?.setVolume(eff, eff) }
  }

  fun toggleMute() {
    setVoiceMuted(!_state.value.isMuted)
  }

  fun warmUpVoices() {
    ensureInitialized()
  }

  private fun ensureInitialized() {
    if (tts != null) return
    tts =
      TextToSpeech(appContext) { status ->
        mainHandler.post {
          if (status == TextToSpeech.SUCCESS) {
            val langResult = tts?.setLanguage(Locale.getDefault())
            val supported =
              langResult != TextToSpeech.LANG_MISSING_DATA &&
                langResult != TextToSpeech.LANG_NOT_SUPPORTED
            if (!supported) {
              tts?.language = Locale.US
            }
            tts?.setSpeechRate(activeDefaultProfile.speechRate)
            tts?.setPitch(activeDefaultProfile.pitch)
            attachListener()
            refreshInstalledVoices()
            _state.update { it.copy(isReady = true, errorMessage = null) }
            val action = pendingAction
            pendingAction = null
            action?.invoke()
          } else {
            pendingAction = null
            _state.update {
              it.copy(
                isReady = false,
                isPlaying = false,
                errorMessage = "Device voice engine unavailable.",
              )
            }
          }
        }
      }
  }

  private fun refreshInstalledVoices() {
    val rawVoices: Set<Voice> = runCatching { tts?.voices.orEmpty() }.getOrDefault(emptySet())
    val mapped =
      rawVoices
        .map { v ->
          val loc = v.locale ?: Locale.US
          val prettyName =
            v.name
              .replace(Regex("[-_]"), " ")
              .split(" ")
              .filter { it.isNotBlank() }
              .take(4)
              .joinToString(" ") { part -> part.replaceFirstChar { it.uppercase() } }
          InstalledVoiceInfo(
            name = v.name,
            displayName = "$prettyName (${loc.displayLanguage})",
            localeTag = loc.toLanguageTag(),
            languageLabel = loc.displayName.ifBlank { loc.toLanguageTag() },
            requiresNetwork = v.isNetworkConnectionRequired,
            quality = v.quality,
          )
        }
        .sortedWith(compareBy<InstalledVoiceInfo> { it.requiresNetwork }.thenByDescending { it.quality }.thenBy { it.localeTag })
    _installedVoices.value = mapped
  }

  private fun attachListener() {
    tts?.setOnUtteranceProgressListener(
      object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) {}

        override fun onDone(utteranceId: String?) {
          mainHandler.post {
            if (utteranceId == "relay_export_wav") {
              finishWavExportSuccess()
              return@post
            }
            val expectedId = "relay_read_$utteranceCounter"
            if (utteranceId != expectedId) return@post
            advancePlayback()
          }
        }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) {
          mainHandler.post {
            if (utteranceId == "relay_export_wav") {
              val cb = onExportCallback
              onExportCallback = null
              cb?.invoke(Result.failure(IllegalStateException("Voice synthesis export failed.")))
              return@post
            }
            _state.update {
              it.copy(
                isPlaying = false,
                errorMessage = "Could not play audio for this segment.",
              )
            }
          }
        }
      }
    )
  }

  private fun advancePlayback() {
    val current = _state.value
    if (!current.isActive || !current.isPlaying) return
    val nextIndex = current.currentIndex + 1
    if (nextIndex < segmentQueue.size) {
      _state.update { it.copy(currentIndex = nextIndex) }
      playCurrentSegment()
    } else {
      _state.update { it.copy(isPlaying = false, usingServerAudio = false) }
    }
  }

  fun readText(sourceLabel: String, rawText: String) {
    val parsed =
      VoiceScriptParser.parse(
        rawScript = rawText,
        defaultSpeaker = sourceLabel.ifBlank { "Cole" },
        maxChunkChars = 420,
      )
    if (parsed.isEmpty()) return
    val segments = parsed
    profileLookup = mapOf(activeDefaultProfile.id to activeDefaultProfile)
    startSegments(sourceLabel, segments, activeDefaultProfile.speechRate)
  }

  fun playScript(
    sourceLabel: String,
    rawScript: String,
    profiles: List<VoiceProfile>,
    speakerProfileMap: Map<String, String>,
    fallbackProfile: VoiceProfile = activeDefaultProfile,
  ) {
    val parsed =
      VoiceScriptParser.parse(
        rawScript = rawScript,
        speakerProfileMap = speakerProfileMap,
        defaultSpeaker = fallbackProfile.name,
        maxChunkChars = 360,
      )
    if (parsed.isEmpty()) return
    profileLookup = profiles.associateBy { it.id } + (fallbackProfile.id to fallbackProfile)
    activeDefaultProfile = fallbackProfile
    startSegments(sourceLabel, parsed, fallbackProfile.speechRate)
  }

  fun previewVoice(profile: VoiceProfile, sampleText: String = "Hi, I'm ${profile.name}. Ready to help whenever you need me.") {
    stopMediaPlayer()
    segmentQueue = listOf(VoiceScriptSegment.Speak(profile.name, sampleText, profile.id))
    profileLookup = mapOf(profile.id to profile)
    _state.value =
      ReaderState(
        isActive = true,
        isPlaying = true,
        isReady = _state.value.isReady,
        sourceLabel = "Preview • ${profile.name}",
        paragraphs = listOf(sampleText),
        currentIndex = 0,
        speed = profile.speechRate,
        volume = _state.value.volume,
        isMuted = _state.value.isMuted,
        activeSpeaker = profile.name,
      )
    if (_state.value.isReady && tts != null) {
      speakSegmentOnDevice(VoiceScriptSegment.Speak(profile.name, sampleText, profile.id), profile)
    } else {
      pendingAction = {
        speakSegmentOnDevice(VoiceScriptSegment.Speak(profile.name, sampleText, profile.id), profile)
      }
      ensureInitialized()
    }
  }

  private fun startSegments(sourceLabel: String, segments: List<VoiceScriptSegment>, speed: Float) {
    stopMediaPlayer()
    segmentQueue = segments
    val displayList =
      segments.map { seg ->
        when (seg) {
          is VoiceScriptSegment.Speak ->
            if (segments.any { it is VoiceScriptSegment.Speak && it.speaker != seg.speaker })
              "${seg.speaker}: ${seg.text}"
            else seg.text
          is VoiceScriptSegment.Pause -> "[pause ${seg.durationMs}ms]"
        }
      }
    _state.value =
      ReaderState(
        isActive = true,
        isPlaying = true,
        isReady = _state.value.isReady,
        sourceLabel = sourceLabel,
        paragraphs = displayList,
        currentIndex = 0,
        speed = speed,
        volume = _state.value.volume,
        isMuted = _state.value.isMuted,
        activeSpeaker = (segments.firstOrNull() as? VoiceScriptSegment.Speak)?.speaker.orEmpty(),
        usingServerAudio = false,
        isSynthesizingServer = false,
        errorMessage = null,
      )
    playCurrentSegment()
  }

  private fun playCurrentSegment() {
    val current = _state.value
    val seg = segmentQueue.getOrNull(current.currentIndex) ?: return
    when (seg) {
      is VoiceScriptSegment.Pause -> {
        _state.update { it.copy(usingServerAudio = false, isSynthesizingServer = false) }
        if (_state.value.isReady && tts != null) {
          utteranceCounter++
          tts?.playSilentUtterance(seg.durationMs, TextToSpeech.QUEUE_FLUSH, "relay_read_$utteranceCounter")
        } else {
          val expected = current.currentIndex
          mainHandler.postDelayed({
            if (_state.value.isActive && _state.value.isPlaying && _state.value.currentIndex == expected) {
              advancePlayback()
            }
          }, seg.durationMs)
        }
      }
      is VoiceScriptSegment.Speak -> {
        val profile = seg.profileId?.let { profileLookup[it] } ?: activeDefaultProfile
        _state.update { it.copy(activeSpeaker = seg.speaker, errorMessage = null) }

        val shouldTryServer =
          serverConfig.backendMode != TtsBackendMode.DEVICE_ONLY &&
            serverConfig.serverUrl.isNotBlank()

        if (shouldTryServer) {
          _state.update { it.copy(isSynthesizingServer = true) }
          val expectedIndex = current.currentIndex
          scope.launch {
            val result =
              SelfHostedTtsClient.synthesizeToFile(
                context = appContext,
                config = serverConfig,
                text = seg.text,
                speechRate = _state.value.speed,
                speakerOverride = serverConfig.speakerId.ifBlank { seg.speaker },
              )
            if (!_state.value.isActive || !_state.value.isPlaying || _state.value.currentIndex != expectedIndex) {
              return@launch
            }
            _state.update { it.copy(isSynthesizingServer = false) }
            when (result) {
              is SelfHostedTtsResult.Success -> {
                _state.update { it.copy(usingServerAudio = true, errorMessage = null) }
                playAudioFile(result.audioFile)
              }
              is SelfHostedTtsResult.Failure -> {
                if (serverConfig.backendMode == TtsBackendMode.SERVER_ONLY) {
                  _state.update {
                    it.copy(isPlaying = false, usingServerAudio = false, errorMessage = result.message)
                  }
                } else {
                  _state.update {
                    it.copy(
                      usingServerAudio = false,
                      errorMessage = "Server unavailable (${result.message}) — fell back to on-device voice.",
                    )
                  }
                  speakOnDeviceWhenReady(seg, profile)
                }
              }
            }
          }
        } else {
          speakOnDeviceWhenReady(seg, profile)
        }
      }
    }
  }

  private fun speakOnDeviceWhenReady(seg: VoiceScriptSegment.Speak, profile: VoiceProfile) {
    if (_state.value.isReady && tts != null) {
      speakSegmentOnDevice(seg, profile)
    } else {
      pendingAction = { speakSegmentOnDevice(seg, profile) }
      ensureInitialized()
    }
  }

  private fun speakSegmentOnDevice(seg: VoiceScriptSegment.Speak, profile: VoiceProfile) {
    val engine = tts ?: return
    applyProfileToTts(engine, profile, overrideRate = _state.value.speed)
    utteranceCounter++
    val id = "relay_read_$utteranceCounter"
    engine.speak(seg.text, TextToSpeech.QUEUE_FLUSH, buildVolumeBundle(_state.value.effectiveVolume), id)
  }

  private fun buildVolumeBundle(volume: Float): Bundle =
    Bundle().apply {
      putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume.coerceIn(0f, 1f))
    }

  private fun applyProfileToTts(engine: TextToSpeech, profile: VoiceProfile, overrideRate: Float? = null) {
    val targetVoice =
      if (profile.voiceName.isNotBlank()) {
        runCatching { engine.voices?.firstOrNull { it.name == profile.voiceName } }.getOrNull()
      } else null
    if (targetVoice != null) {
      runCatching { engine.voice = targetVoice }
    } else if (profile.localeTag.isNotBlank()) {
      val locale = Locale.forLanguageTag(profile.localeTag)
      val res = runCatching { engine.setLanguage(locale) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
      if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
        engine.language = Locale.US
      }
    }
    engine.setSpeechRate((overrideRate ?: profile.speechRate).coerceIn(0.5f, 2.0f))
    engine.setPitch(profile.pitch.coerceIn(0.5f, 1.8f))
  }

  private fun playAudioFile(file: File) {
    stopMediaPlayer()
    try {
      mediaPlayer =
        MediaPlayer().apply {
          setAudioAttributes(
            AudioAttributes.Builder()
              .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
              .setUsage(AudioAttributes.USAGE_MEDIA)
              .build()
          )
          setDataSource(file.absolutePath)
          setOnCompletionListener {
            mainHandler.post { advancePlayback() }
          }
          setOnErrorListener { _, _, _ ->
            mainHandler.post {
              _state.update { it.copy(isPlaying = false, errorMessage = "Failed to play server audio.") }
            }
            true
          }
          val eff = _state.value.effectiveVolume
          setVolume(eff, eff)
          prepare()
          start()
        }
    } catch (e: Exception) {
      _state.update { it.copy(isPlaying = false, errorMessage = e.localizedMessage ?: "Playback failed.") }
    }
  }

  private fun stopMediaPlayer() {
    runCatching {
      mediaPlayer?.stop()
      mediaPlayer?.release()
    }
    mediaPlayer = null
  }

  fun exportWav(
    label: String,
    rawText: String,
    profile: VoiceProfile = activeDefaultProfile,
    onComplete: (Result<String>) -> Unit,
  ) {
    val clean = rawText.replace(Regex("\\[pause(?::\\d+(?:ms)?)?\\]", RegexOption.IGNORE_CASE), "... ").trim()
    if (clean.isEmpty()) {
      onComplete(Result.failure(IllegalArgumentException("Write some text first.")))
      return
    }
    val safeName = label.replace(Regex("[^A-Za-z0-9_-]+"), "_").take(32).ifBlank { "voice_export" }
    val tempFile = File(appContext.cacheDir, "${safeName}_${System.currentTimeMillis()}.wav")
    pendingExportFile = tempFile
    pendingExportName = "${safeName}_${System.currentTimeMillis()}.wav"
    onExportCallback = onComplete

    val runSynth = {
      val engine = tts
      if (engine == null) {
        onExportCallback = null
        onComplete(Result.failure(IllegalStateException("Voice engine unavailable.")))
      } else {
        applyProfileToTts(engine, profile)
        val res = engine.synthesizeToFile(clean, null, tempFile, "relay_export_wav")
        if (res != TextToSpeech.SUCCESS) {
          onExportCallback = null
          onComplete(Result.failure(IllegalStateException("Could not synthesize WAV file.")))
        }
      }
    }

    if (_state.value.isReady && tts != null) runSynth()
    else {
      pendingAction = runSynth
      ensureInitialized()
    }
  }

  private fun finishWavExportSuccess() {
    val tempFile = pendingExportFile
    val fileName = pendingExportName
    val cb = onExportCallback
    pendingExportFile = null
    onExportCallback = null
    if (tempFile == null || !tempFile.exists() || tempFile.length() == 0L) {
      cb?.invoke(Result.failure(IllegalStateException("Synthesized audio file was empty.")))
      return
    }
    scope.launch(Dispatchers.IO) {
      val savedMessage =
        try {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values =
              ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav")
                put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/RelayVoiceStudio")
              }
            val uri = appContext.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
              appContext.contentResolver.openOutputStream(uri)?.use { out ->
                tempFile.inputStream().use { inp -> inp.copyTo(out) }
              }
              "Saved WAV to Music/RelayVoiceStudio/$fileName"
            } else {
              "Saved WAV to ${tempFile.absolutePath}"
            }
          } else {
            val outDir = File(appContext.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "RelayVoiceStudio")
            outDir.mkdirs()
            val dest = File(outDir, fileName)
            tempFile.copyTo(dest, overwrite = true)
            "Saved WAV to ${dest.name}"
          }
        } catch (_: Exception) {
          "Saved WAV to app cache (${tempFile.name})"
        }
      mainHandler.post { cb?.invoke(Result.success(savedMessage)) }
    }
  }

  fun togglePlayPause() {
    val current = _state.value
    if (!current.isActive || segmentQueue.isEmpty()) return
    if (current.isPlaying) {
      utteranceCounter++
      tts?.stop()
      stopMediaPlayer()
      _state.update { it.copy(isPlaying = false, isSynthesizingServer = false) }
    } else {
      _state.update { it.copy(isPlaying = true, errorMessage = null) }
      playCurrentSegment()
    }
  }

  fun repeatCurrent() {
    val current = _state.value
    if (!current.isActive || segmentQueue.isEmpty()) return
    _state.update { it.copy(isPlaying = true, errorMessage = null) }
    playCurrentSegment()
  }

  fun nextParagraph() {
    val current = _state.value
    if (!current.isActive || current.currentIndex + 1 >= segmentQueue.size) return
    _state.update {
      it.copy(currentIndex = it.currentIndex + 1, isPlaying = true, errorMessage = null)
    }
    playCurrentSegment()
  }

  fun previousParagraph() {
    val current = _state.value
    if (!current.isActive || current.currentIndex <= 0) return
    _state.update {
      it.copy(currentIndex = it.currentIndex - 1, isPlaying = true, errorMessage = null)
    }
    playCurrentSegment()
  }

  fun cycleSpeed() {
    val speeds = listOf(0.85f, 1.0f, 1.25f, 1.5f)
    val currentSpeed = _state.value.speed
    val nextIdx = (speeds.indexOfFirst { it == currentSpeed } + 1) % speeds.size
    val nextSpeed = speeds[nextIdx]
    tts?.setSpeechRate(nextSpeed)
    _state.update { it.copy(speed = nextSpeed) }
    if (_state.value.isPlaying && _state.value.isReady && !_state.value.usingServerAudio) {
      playCurrentSegment()
    }
  }

  fun stopAndClose() {
    pendingAction = null
    utteranceCounter++
    tts?.stop()
    stopMediaPlayer()
    segmentQueue = emptyList()
    _state.update {
      ReaderState(
        isReady = it.isReady,
        speed = it.speed,
        volume = it.volume,
        isMuted = it.isMuted,
      )
    }
  }

  fun release() {
    pendingAction = null
    utteranceCounter++
    stopMediaPlayer()
    tts?.stop()
    tts?.shutdown()
    tts = null
    scope.cancel()
  }

  companion object {
    fun splitIntoParagraphs(raw: String): List<String> {
      val cleaned =
        raw.replace(Regex("```[\\s\\S]*?```"), "Code block omitted for voice reading.")
          .replace(Regex("[#*_`]+"), "")
          .trim()
      if (cleaned.isEmpty()) return emptyList()
      return cleaned
        .split(Regex("\\n{2,}|\\r\\n\\r\\n"))
        .flatMap { para ->
          val trimmed = para.trim()
          if (trimmed.length <= 420) {
            listOf(trimmed)
          } else {
            trimmed.split(Regex("(?<=[.!?])\\s+"))
              .chunked(2)
              .map { it.joinToString(" ").trim() }
          }
        }
        .filter { it.isNotBlank() }
    }
  }
}
