package com.example.audio

import android.content.Context
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

data class VoiceProfile(
  val id: String = UUID.randomUUID().toString(),
  val name: String,
  val voiceName: String = "",
  val localeTag: String = "en-US",
  val speechRate: Float = 1.0f,
  val pitch: Float = 1.0f,
  val styleTag: String = "Natural",
)

enum class TtsBackendMode(val label: String, val description: String) {
  DEVICE_ONLY("On-Device TTS", "100% local Android voices, works offline anytime."),
  AUTO_PREFER_SERVER(
    "Auto (Server → Device)",
    "Uses your self-hosted Coqui/VibeVoice/VoiceStudio server when reachable, otherwise falls back to on-device TTS.",
  ),
  SERVER_ONLY("Self-Hosted Only", "Always sends speech synthesis to your configured neural TTS server."),
}

enum class TtsServerPreset(val label: String, val defaultPath: String, val hint: String) {
  COQUI_XTTS(
    label = "Coqui XTTS-v2",
    defaultPath = "/api/tts",
    hint = "GET/POST /api/tts with text, speaker_id & language_id",
  ),
  OPENAI_COMPAT(
    label = "OpenAI / VibeVoice",
    defaultPath = "/v1/audio/speech",
    hint = "POST /v1/audio/speech JSON {input, voice, speed}",
  ),
  VOICESTUDIO_OMNI(
    label = "VoiceStudio / OmniVoice",
    defaultPath = "/api/synthesize",
    hint = "POST /api/synthesize JSON {text, voice, language, speed}",
  ),
}

data class SelfHostedTtsConfig(
  val serverUrl: String = "",
  val preset: TtsServerPreset = TtsServerPreset.COQUI_XTTS,
  val speakerId: String = "default",
  val languageCode: String = "en",
  val modelName: String = "tts-1",
  val apiKey: String = "",
  val backendMode: TtsBackendMode = TtsBackendMode.DEVICE_ONLY,
)

data class InstalledVoiceInfo(
  val name: String,
  val displayName: String,
  val localeTag: String,
  val languageLabel: String,
  val requiresNetwork: Boolean,
  val quality: Int,
)

sealed class VoiceScriptSegment {
  data class Speak(
    val speaker: String,
    val text: String,
    val profileId: String? = null,
  ) : VoiceScriptSegment()

  data class Pause(
    val durationMs: Long,
  ) : VoiceScriptSegment()
}

/**
 * Parses VibeVoice / VoiceStudio style scripts containing speaker lines (up to 4 speakers)
 * and inline pause directives such as `[pause]` or `[pause:800]` / `[pause:1200ms]`.
 */
object VoiceScriptParser {
  const val DEFAULT_PAUSE_MS = 500L
  const val MIN_PAUSE_MS = 100L
  const val MAX_PAUSE_MS = 5000L
  const val MAX_SPEAKERS = 4

  private val pauseTagRegex = Regex("\\[pause(?::(\\d+)(?:ms)?)?\\]", RegexOption.IGNORE_CASE)
  private val speakerLineRegex = Regex("^([A-Za-z][A-Za-z0-9 _-]{0,20}):\\s+(.+)$")

  fun extractSpeakers(script: String): List<String> {
    val found = LinkedHashSet<String>()
    script.lines().forEach { line ->
      val match = speakerLineRegex.matchEntire(line.trim())
      if (match != null) {
        val name = match.groupValues[1].trim()
        if (found.size < MAX_SPEAKERS && found.none { it.equals(name, ignoreCase = true) }) {
          found += name
        }
      }
    }
    return found.toList()
  }

  fun parse(
    rawScript: String,
    speakerProfileMap: Map<String, String> = emptyMap(),
    defaultSpeaker: String = "Cole",
    maxChunkChars: Int = 360,
  ): List<VoiceScriptSegment> {
    val cleaned =
      rawScript
        .replace(Regex("```[\\s\\S]*?```"), "Code block omitted for voice reading.")
        .replace(Regex("[#*_`]+"), "")
        .trim()
    if (cleaned.isEmpty()) return emptyList()

    val segments = mutableListOf<VoiceScriptSegment>()
    val lines = cleaned.lines().map { it.trim() }.filter { it.isNotEmpty() }
    var currentSpeaker = defaultSpeaker
    val knownSpeakers = LinkedHashSet<String>()

    for (line in lines) {
      val speakerMatch = speakerLineRegex.matchEntire(line)
      val body =
        if (speakerMatch != null) {
          val candidate = speakerMatch.groupValues[1].trim()
          val existing = knownSpeakers.firstOrNull { it.equals(candidate, ignoreCase = true) }
          currentSpeaker =
            when {
              existing != null -> existing
              knownSpeakers.size < MAX_SPEAKERS -> {
                knownSpeakers += candidate
                candidate
              }
              else -> knownSpeakers.last()
            }
          speakerMatch.groupValues[2].trim()
        } else {
          if (knownSpeakers.isEmpty()) knownSpeakers += defaultSpeaker
          line
        }

      appendTextWithPauses(
        target = segments,
        speaker = currentSpeaker,
        text = body,
        profileId = lookupProfileId(currentSpeaker, speakerProfileMap),
        maxChunkChars = maxChunkChars,
      )
    }

    return segments
  }

  private fun lookupProfileId(speaker: String, map: Map<String, String>): String? {
    map[speaker]?.let { return it }
    return map.entries.firstOrNull { it.key.equals(speaker, ignoreCase = true) }?.value
  }

  private fun appendTextWithPauses(
    target: MutableList<VoiceScriptSegment>,
    speaker: String,
    text: String,
    profileId: String?,
    maxChunkChars: Int,
  ) {
    var cursor = 0
    for (match in pauseTagRegex.findAll(text)) {
      if (match.range.first > cursor) {
        val spokenPart = text.substring(cursor, match.range.first).trim()
        appendChunkedSpeech(target, speaker, spokenPart, profileId, maxChunkChars)
      }
      val ms =
        match.groupValues[1]
          .toLongOrNull()
          ?.coerceIn(MIN_PAUSE_MS, MAX_PAUSE_MS)
          ?: DEFAULT_PAUSE_MS
      target += VoiceScriptSegment.Pause(ms)
      cursor = match.range.last + 1
    }
    if (cursor < text.length) {
      val tail = text.substring(cursor).trim()
      appendChunkedSpeech(target, speaker, tail, profileId, maxChunkChars)
    }
  }

  private fun appendChunkedSpeech(
    target: MutableList<VoiceScriptSegment>,
    speaker: String,
    text: String,
    profileId: String?,
    maxChunkChars: Int,
  ) {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return
    if (trimmed.length <= maxChunkChars) {
      target += VoiceScriptSegment.Speak(speaker = speaker, text = trimmed, profileId = profileId)
      return
    }
    val sentences = trimmed.split(Regex("(?<=[.!?])\\s+"))
    val buffer = StringBuilder()
    for (sentence in sentences) {
      if (buffer.isNotEmpty() && buffer.length + sentence.length + 1 > maxChunkChars) {
        target += VoiceScriptSegment.Speak(speaker, buffer.toString().trim(), profileId)
        buffer.setLength(0)
      }
      if (buffer.isNotEmpty()) buffer.append(' ')
      buffer.append(sentence)
    }
    if (buffer.isNotEmpty()) {
      target += VoiceScriptSegment.Speak(speaker, buffer.toString().trim(), profileId)
    }
  }
}

object VoiceStudioStore {
  private const val PREFS = "relay_voice_studio_prefs"
  private const val KEY_PROFILES = "voice_profiles_json"
  private const val KEY_DEFAULT_PROFILE_ID = "default_voice_profile_id"
  private const val KEY_AGENT_VOICE_PREFIX = "agent_voice_"
  private const val KEY_SERVER_CONFIG = "self_hosted_tts_config"

  val starterProfiles =
    listOf(
      VoiceProfile(
        id = "cole_natural",
        name = "Cole Natural",
        localeTag = "en-US",
        speechRate = 1.0f,
        pitch = 1.0f,
        styleTag = "Balanced",
      ),
      VoiceProfile(
        id = "narrator_calm",
        name = "Calm Narrator",
        localeTag = "en-US",
        speechRate = 0.9f,
        pitch = 0.9f,
        styleTag = "Warm & Slow",
      ),
      VoiceProfile(
        id = "brief_crisp",
        name = "Crisp Briefing",
        localeTag = "en-US",
        speechRate = 1.15f,
        pitch = 1.05f,
        styleTag = "Fast & Clear",
      ),
      VoiceProfile(
        id = "studio_bright",
        name = "Bright Co-Host",
        localeTag = "en-GB",
        speechRate = 1.05f,
        pitch = 1.15f,
        styleTag = "Upbeat",
      ),
    )

  fun loadProfiles(context: Context): List<VoiceProfile> {
    val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_PROFILES, null)
    if (raw.isNullOrBlank()) return starterProfiles
    return runCatching {
      val arr = JSONArray(raw)
      val list = mutableListOf<VoiceProfile>()
      for (i in 0 until arr.length()) {
        val obj = arr.getJSONObject(i)
        list +=
          VoiceProfile(
            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
            name = obj.optString("name", "Custom Voice"),
            voiceName = obj.optString("voiceName", ""),
            localeTag = obj.optString("localeTag", "en-US"),
            speechRate = obj.optDouble("speechRate", 1.0).toFloat().coerceIn(0.6f, 2.0f),
            pitch = obj.optDouble("pitch", 1.0).toFloat().coerceIn(0.5f, 1.8f),
            styleTag = obj.optString("styleTag", "Custom"),
          )
      }
      if (list.isEmpty()) starterProfiles else list
    }.getOrDefault(starterProfiles)
  }

  fun saveProfiles(context: Context, profiles: List<VoiceProfile>) {
    val arr = JSONArray()
    profiles.forEach { p ->
      arr.put(
        JSONObject().apply {
          put("id", p.id)
          put("name", p.name)
          put("voiceName", p.voiceName)
          put("localeTag", p.localeTag)
          put("speechRate", p.speechRate.toDouble())
          put("pitch", p.pitch.toDouble())
          put("styleTag", p.styleTag)
        }
      )
    }
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_PROFILES, arr.toString()).apply()
  }

  fun getDefaultProfileId(context: Context): String =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_DEFAULT_PROFILE_ID, "cole_natural")
      ?: "cole_natural"

  fun setDefaultProfileId(context: Context, profileId: String) {
    context
      .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_DEFAULT_PROFILE_ID, profileId)
      .apply()
  }

  fun getAgentVoiceProfileId(context: Context, agentId: String): String? =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("$KEY_AGENT_VOICE_PREFIX$agentId", null)

  fun setAgentVoiceProfileId(context: Context, agentId: String, profileId: String) {
    context
      .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
      .edit()
      .putString("$KEY_AGENT_VOICE_PREFIX$agentId", profileId)
      .apply()
  }

  fun loadServerConfig(context: Context): SelfHostedTtsConfig {
    val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_SERVER_CONFIG, null)
      ?: return SelfHostedTtsConfig()
    return runCatching {
      val obj = JSONObject(raw)
      val preset =
        TtsServerPreset.entries.firstOrNull { it.name == obj.optString("preset") }
          ?: TtsServerPreset.COQUI_XTTS
      val mode =
        TtsBackendMode.entries.firstOrNull { it.name == obj.optString("backendMode") }
          ?: TtsBackendMode.DEVICE_ONLY
      SelfHostedTtsConfig(
        serverUrl = obj.optString("serverUrl", ""),
        preset = preset,
        speakerId = obj.optString("speakerId", "default"),
        languageCode = obj.optString("languageCode", "en"),
        modelName = obj.optString("modelName", "tts-1"),
        apiKey = obj.optString("apiKey", ""),
        backendMode = mode,
      )
    }.getOrDefault(SelfHostedTtsConfig())
  }

  fun saveServerConfig(context: Context, config: SelfHostedTtsConfig) {
    val obj =
      JSONObject().apply {
        put("serverUrl", config.serverUrl.trim())
        put("preset", config.preset.name)
        put("speakerId", config.speakerId.trim())
        put("languageCode", config.languageCode.trim())
        put("modelName", config.modelName.trim())
        put("apiKey", config.apiKey.trim())
        put("backendMode", config.backendMode.name)
      }
    context
      .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_SERVER_CONFIG, obj.toString())
      .apply()
  }
}
