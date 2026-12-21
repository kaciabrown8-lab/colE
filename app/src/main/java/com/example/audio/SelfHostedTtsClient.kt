package com.example.audio

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

sealed class SelfHostedTtsResult {
  data class Success(val audioFile: File, val mimeHint: String) : SelfHostedTtsResult()
  data class Failure(val message: String) : SelfHostedTtsResult()
}

/**
 * Connects directly to a user's self-hosted Coqui XTTS-v2, VibeVoice, or VoiceStudio/OmniVoice
 * server over HTTP/HTTPS. Never embeds API keys and validates URL schemes cleanly.
 */
object SelfHostedTtsClient {
  private const val CONNECT_TIMEOUT_MS = 6000
  private const val READ_TIMEOUT_MS = 25000

  fun validateServerUrl(rawUrl: String): String? {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return "Enter your TTS server URL first."
    return runCatching {
      val uri = URI(trimmed)
      val scheme = uri.scheme?.lowercase()
      if (scheme != "https" && scheme != "http") {
        return "Server URL must start with https:// or http://"
      }
      if (uri.host.isNullOrBlank()) {
        return "Server URL is missing a valid hostname or IP address."
      }
      null
    }.getOrElse { "Invalid URL format." }
  }

  fun buildEndpointUrl(config: SelfHostedTtsConfig, textForGet: String? = null): String {
    val base = config.serverUrl.trim().trimEnd('/')
    val uri = URI(base)
    val hasExplicitPath = !uri.path.isNullOrBlank() && uri.path != "/"
    val fullPath = if (hasExplicitPath) base else base + config.preset.defaultPath
    if (config.preset == TtsServerPreset.COQUI_XTTS && textForGet != null) {
      val qText = URLEncoder.encode(textForGet, "UTF-8")
      val qSpeaker = URLEncoder.encode(config.speakerId.ifBlank { "default" }, "UTF-8")
      val qLang = URLEncoder.encode(config.languageCode.ifBlank { "en" }, "UTF-8")
      val sep = if (fullPath.contains('?')) "&" else "?"
      return "$fullPath${sep}text=$qText&speaker_id=$qSpeaker&language_id=$qLang"
    }
    return fullPath
  }

  suspend fun synthesizeToFile(
    context: Context,
    config: SelfHostedTtsConfig,
    text: String,
    speechRate: Float = 1.0f,
    speakerOverride: String? = null,
  ): SelfHostedTtsResult =
    withContext(Dispatchers.IO) {
      val validationError = validateServerUrl(config.serverUrl)
      if (validationError != null) {
        return@withContext SelfHostedTtsResult.Failure(validationError)
      }
      val cleanText = text.trim()
      if (cleanText.isEmpty()) {
        return@withContext SelfHostedTtsResult.Failure("No text to synthesize.")
      }

      val speaker = speakerOverride?.takeIf { it.isNotBlank() } ?: config.speakerId.ifBlank { "default" }
      val endpoint =
        buildEndpointUrl(
          config = config.copy(speakerId = speaker),
          textForGet = if (config.preset == TtsServerPreset.COQUI_XTTS) cleanText else null,
        )

      var connection: HttpURLConnection? = null
      try {
        connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
          connectTimeout = CONNECT_TIMEOUT_MS
          readTimeout = READ_TIMEOUT_MS
          doInput = true
          if (config.apiKey.isNotBlank()) {
            setRequestProperty("Authorization", "Bearer ${config.apiKey.trim()}")
          }
        }

        if (config.preset == TtsServerPreset.COQUI_XTTS) {
          connection.requestMethod = "GET"
          connection.setRequestProperty("Accept", "audio/wav, audio/mpeg, */*")
        } else {
          connection.requestMethod = "POST"
          connection.doOutput = true
          connection.setRequestProperty("Content-Type", "application/json")
          connection.setRequestProperty("Accept", "audio/wav, audio/mpeg, */*")

          val payload =
            when (config.preset) {
              TtsServerPreset.OPENAI_COMPAT ->
                JSONObject().apply {
                  put("model", config.modelName.ifBlank { "tts-1" })
                  put("input", cleanText)
                  put("voice", speaker)
                  put("speed", speechRate.coerceIn(0.5f, 2.0f).toDouble())
                  put("response_format", "wav")
                }
              TtsServerPreset.VOICESTUDIO_OMNI ->
                JSONObject().apply {
                  put("text", cleanText)
                  put("voice", speaker)
                  put("language", config.languageCode.ifBlank { "en" })
                  put("speed", speechRate.coerceIn(0.5f, 2.0f).toDouble())
                }
              TtsServerPreset.COQUI_XTTS -> JSONObject()
            }
          connection.outputStream.use { os ->
            os.write(payload.toString().toByteArray(Charsets.UTF_8))
          }
        }

        val status = connection.responseCode
        if (status !in 200..299) {
          val errText =
            runCatching { connection.errorStream?.bufferedReader()?.readText()?.take(180) }
              .getOrNull()
              .orEmpty()
          return@withContext SelfHostedTtsResult.Failure(
            "Server returned HTTP $status${if (errText.isNotBlank()) ": $errText" else "."}"
          )
        }

        val contentType = connection.contentType.orEmpty().lowercase()
        val ext =
          when {
            contentType.contains("mpeg") || contentType.contains("mp3") -> "mp3"
            contentType.contains("ogg") -> "ogg"
            else -> "wav"
          }
        val outFile = File(context.cacheDir, "tts_server_output.$ext")
        connection.inputStream.use { input ->
          outFile.outputStream().use { output -> input.copyTo(output) }
        }
        if (outFile.length() == 0L) {
          return@withContext SelfHostedTtsResult.Failure("Server returned an empty audio response.")
        }
        SelfHostedTtsResult.Success(outFile, contentType.ifBlank { "audio/$ext" })
      } catch (e: Exception) {
        val hint =
          when {
            e.message?.contains("CLEARTEXT", ignoreCase = true) == true ->
              "Android blocked plain HTTP. Use an https:// endpoint or HTTPS tunnel."
            else -> e.localizedMessage ?: "Could not reach TTS server."
          }
        SelfHostedTtsResult.Failure(hint)
      } finally {
        connection?.disconnect()
      }
    }
}
