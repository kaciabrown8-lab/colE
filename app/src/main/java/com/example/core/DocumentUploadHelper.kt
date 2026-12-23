package com.example.core

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.BufferedReader
import java.io.InputStreamReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AttachedDocument(
  val name: String,
  val content: String,
  val charCount: Int,
  val wasTruncated: Boolean,
)

/**
 * Zero-permission Android SAF document loader for plain-text, markdown, JSON, CSV, and source files.
 */
object DocumentUploadHelper {
  const val MAX_CHARS = 16_000

  val SUPPORTED_MIME_TYPES =
    arrayOf(
      "text/*",
      "application/json",
      "application/xml",
      "application/csv",
      "application/x-yaml",
      "application/javascript",
    )

  suspend fun readTextDocument(
    context: Context,
    uri: Uri,
    maxChars: Int = MAX_CHARS,
  ): AttachedDocument? =
    withContext(Dispatchers.IO) {
      runCatching {
        val displayName = queryDisplayName(context, uri) ?: "document.txt"
        val stream = context.contentResolver.openInputStream(uri) ?: return@runCatching null
        val text =
          stream.use { input ->
            BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { reader ->
              val buffer = CharArray(maxChars + 1)
              var total = 0
              val sb = StringBuilder()
              while (total < maxChars + 1) {
                val read = reader.read(buffer, 0, (maxChars + 1) - total)
                if (read <= 0) break
                sb.append(buffer, 0, read)
                total += read
              }
              sb.toString()
            }
          }
        val clean = text.trim()
        if (clean.isEmpty()) return@runCatching null
        val truncated = clean.length > maxChars
        val finalContent = if (truncated) clean.take(maxChars) else clean
        AttachedDocument(
          name = displayName,
          content = finalContent,
          charCount = finalContent.length,
          wasTruncated = truncated,
        )
      }.getOrNull()
    }

  private fun queryDisplayName(context: Context, uri: Uri): String? =
    runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
          val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          if (idx >= 0) cursor.getString(idx) else null
        } else {
          null
        }
      }
    }.getOrNull()
}
