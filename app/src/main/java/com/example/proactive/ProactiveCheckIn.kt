package com.example.proactive

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import java.util.Calendar

private const val CHANNEL_ID = "relay_proactive_channel"
private const val CHANNEL_NAME = "Proactive Agent Check-Ins"
private const val NOTIFICATION_ID = 4201
private const val PREFS_NAME = "relay_proactive_prefs"
private const val KEY_AUTO_BRIEFING = "auto_briefing_enabled"
private const val KEY_DAILY_NUDGE = "daily_nudge_enabled"
private const val KEY_ACCESS_READER_MODE = "access_reader_mode"
private const val KEY_ANTI_SYCOPHANCY = "cal_anti_sycophancy"
private const val KEY_ZERO_FLUFF = "cal_zero_fluff"
private const val KEY_DIRECT_CRITIQUE = "cal_direct_critique"
private const val KEY_BACKGROUND_WAKE = "cole_background_wake_enabled"
private const val KEY_BACKGROUND_APPROVAL = "cole_background_approval_required"
private const val KEY_AI_VOICE_VOLUME = "ai_voice_volume"
private const val KEY_AI_VOICE_MUTED = "ai_voice_muted"
private const val KEY_THEME_MODE = "app_theme_mode"
private const val KEY_GLOBAL_MODEL = "global_model_option"
private const val KEY_AGENT_MODEL_PREFIX = "agent_model_"
private const val KEY_HANDS_FREE_ALWAYS_LISTEN = "hands_free_always_listen"
private const val KEY_HANDS_FREE_AUTO_CONTINUE = "hands_free_auto_continue"
private const val KEY_PREFER_OFFLINE_STT = "prefer_offline_stt"
private const val KEY_BACKGROUND_SPOKEN_REPLY = "background_spoken_reply"
private const val KEY_CUSTOM_WAKE_WORD = "custom_wake_word"

enum class AppThemeMode(val label: String) {
  DARK("Dark (Aura)"),
  LIGHT("Light (Minimal)"),
  SYSTEM("System");

  companion object {
    fun fromRaw(raw: String?): AppThemeMode =
      entries.firstOrNull { it.name == raw } ?: DARK
  }
}

data class ResponseCalibration(
  val antiSycophancy: Boolean = false,
  val zeroFluff: Boolean = false,
  val directCritique: Boolean = false,
) {
  fun toDirectiveLines(): List<String> = buildList {
    if (antiSycophancy) {
      add("Anti-Sycophancy: Do not flatter the user or agree just to be polite. Challenge flawed premises directly with evidence.")
    }
    if (zeroFluff) {
      add("Zero-Fluff: Skip filler intros, emojis, repetitive disclaimers, and generic sign-offs. Deliver substance immediately.")
    }
    if (directCritique) {
      add("Direct Critique: State trade-offs, weak spots, and failure modes plainly and objectively.")
    }
  }
}

object ProactivePreferences {
  fun isAutoBriefingEnabled(context: Context): Boolean =
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getBoolean(KEY_AUTO_BRIEFING, true)

  fun setAutoBriefingEnabled(context: Context, enabled: Boolean) {
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putBoolean(KEY_AUTO_BRIEFING, enabled)
      .apply()
  }

  fun isDailyNudgeEnabled(context: Context): Boolean =
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getBoolean(KEY_DAILY_NUDGE, false)

  fun setDailyNudgeEnabled(context: Context, enabled: Boolean) {
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putBoolean(KEY_DAILY_NUDGE, enabled)
      .apply()
  }

  fun isAccessReaderModeEnabled(context: Context): Boolean =
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getBoolean(KEY_ACCESS_READER_MODE, false)

  fun setAccessReaderModeEnabled(context: Context, enabled: Boolean) {
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putBoolean(KEY_ACCESS_READER_MODE, enabled)
      .apply()
  }

  fun loadResponseCalibration(context: Context): ResponseCalibration {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    return ResponseCalibration(
      antiSycophancy = prefs.getBoolean(KEY_ANTI_SYCOPHANCY, false),
      zeroFluff = prefs.getBoolean(KEY_ZERO_FLUFF, false),
      directCritique = prefs.getBoolean(KEY_DIRECT_CRITIQUE, false),
    )
  }

  fun saveResponseCalibration(context: Context, calibration: ResponseCalibration) {
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putBoolean(KEY_ANTI_SYCOPHANCY, calibration.antiSycophancy)
      .putBoolean(KEY_ZERO_FLUFF, calibration.zeroFluff)
      .putBoolean(KEY_DIRECT_CRITIQUE, calibration.directCritique)
      .apply()
  }

  fun isBackgroundWakeEnabled(context: Context): Boolean =
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getBoolean(KEY_BACKGROUND_WAKE, false)

  fun setBackgroundWakeEnabled(context: Context, enabled: Boolean) {
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putBoolean(KEY_BACKGROUND_WAKE, enabled)
      .apply()
  }

  fun isBackgroundApprovalRequired(context: Context): Boolean =
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getBoolean(KEY_BACKGROUND_APPROVAL, true)

  fun setBackgroundApprovalRequired(context: Context, required: Boolean) {
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putBoolean(KEY_BACKGROUND_APPROVAL, required)
      .apply()
  }

  fun getAiVoiceVolume(context: Context): Float =
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getFloat(KEY_AI_VOICE_VOLUME, 0.85f)
      .coerceIn(0f, 1f)

  fun setAiVoiceVolume(context: Context, volume: Float) {
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putFloat(KEY_AI_VOICE_VOLUME, volume.coerceIn(0f, 1f))
      .apply()
  }

  fun isAiVoiceMuted(context: Context): Boolean =
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getBoolean(KEY_AI_VOICE_MUTED, false)

  fun setAiVoiceMuted(context: Context, muted: Boolean) {
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putBoolean(KEY_AI_VOICE_MUTED, muted)
      .apply()
  }

  fun getThemeMode(context: Context): AppThemeMode =
    AppThemeMode.fromRaw(
      context
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getString(KEY_THEME_MODE, AppThemeMode.DARK.name)
    )

  fun setThemeMode(context: Context, mode: AppThemeMode) {
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_THEME_MODE, mode.name)
      .apply()
  }

  fun getGlobalModelOption(context: Context): String =
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getString(KEY_GLOBAL_MODEL, "AUTO")
      ?: "AUTO"

  fun setGlobalModelOption(context: Context, optionName: String) {
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_GLOBAL_MODEL, optionName)
      .apply()
  }

  fun getAgentModelOption(context: Context, agentId: String): String? =
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getString("$KEY_AGENT_MODEL_PREFIX$agentId", null)

  fun setAgentModelOption(context: Context, agentId: String, optionName: String) {
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString("$KEY_AGENT_MODEL_PREFIX$agentId", optionName)
      .apply()
  }

  fun loadAllAgentModelOverrides(context: Context): Map<String, String> {
    val all = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).all
    return all.entries
      .filter { it.key.startsWith(KEY_AGENT_MODEL_PREFIX) && it.value is String }
      .associate { it.key.removePrefix(KEY_AGENT_MODEL_PREFIX) to (it.value as String) }
  }

  fun isHandsFreeAlwaysListenEnabled(context: Context): Boolean =
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getBoolean(KEY_HANDS_FREE_ALWAYS_LISTEN, true)

  fun setHandsFreeAlwaysListenEnabled(context: Context, enabled: Boolean) {
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putBoolean(KEY_HANDS_FREE_ALWAYS_LISTEN, enabled)
      .apply()
  }

  fun isAutoContinueVoiceEnabled(context: Context): Boolean =
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getBoolean(KEY_HANDS_FREE_AUTO_CONTINUE, true)

  fun setAutoContinueVoiceEnabled(context: Context, enabled: Boolean) {
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putBoolean(KEY_HANDS_FREE_AUTO_CONTINUE, enabled)
      .apply()
  }

  fun isPreferOfflineRecognitionEnabled(context: Context): Boolean =
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getBoolean(KEY_PREFER_OFFLINE_STT, false)

  fun setPreferOfflineRecognitionEnabled(context: Context, enabled: Boolean) {
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putBoolean(KEY_PREFER_OFFLINE_STT, enabled)
      .apply()
  }

  fun isBackgroundSpokenReplyEnabled(context: Context): Boolean =
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getBoolean(KEY_BACKGROUND_SPOKEN_REPLY, true)

  fun setBackgroundSpokenReplyEnabled(context: Context, enabled: Boolean) {
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putBoolean(KEY_BACKGROUND_SPOKEN_REPLY, enabled)
      .apply()
  }

  fun getCustomWakeWord(context: Context): String =
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getString(KEY_CUSTOM_WAKE_WORD, "Cole")
      ?.trim()
      ?.takeIf { it.isNotEmpty() }
      ?: "Cole"

  fun setCustomWakeWord(context: Context, wakeWord: String) {
    val clean = wakeWord.trim().take(24).ifEmpty { "Cole" }
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_CUSTOM_WAKE_WORD, clean)
      .apply()
  }
}

object ProactiveNotificationHelper {
  fun ensureChannel(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      if (manager.getNotificationChannel(CHANNEL_ID) == null) {
        val channel =
          NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_DEFAULT,
          ).apply {
            description = "Scheduled check-ins and proactive briefings from Relay Agent."
          }
        manager.createNotificationChannel(channel)
      }
    }
  }

  fun hasNotificationPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  fun showCheckInNotification(context: Context, title: String, body: String) {
    if (!hasNotificationPermission(context)) return
    ensureChannel(context)

    val launchIntent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    val pendingIntent =
      PendingIntent.getActivity(
        context,
        NOTIFICATION_ID,
        launchIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val notification =
      NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle(title)
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .setAutoCancel(true)
        .setContentIntent(pendingIntent)
        .build()

    NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
  }

  fun scheduleDailyCheckIn(context: Context, enabled: Boolean) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val intent = Intent(context, ProactiveCheckInReceiver::class.java)
    val pendingIntent =
      PendingIntent.getBroadcast(
        context,
        NOTIFICATION_ID,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    if (!enabled) {
      alarmManager.cancel(pendingIntent)
      return
    }

    ensureChannel(context)
    val triggerAt =
      Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 9)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        if (timeInMillis <= System.currentTimeMillis()) {
          add(Calendar.DAY_OF_YEAR, 1)
        }
      }

    alarmManager.setInexactRepeating(
      AlarmManager.RTC_WAKEUP,
      triggerAt.timeInMillis,
      AlarmManager.INTERVAL_DAY,
      pendingIntent,
    )
  }
}

class ProactiveCheckInReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent?) {
    if (!ProactivePreferences.isDailyNudgeEnabled(context)) return
    ProactiveNotificationHelper.showCheckInNotification(
      context = context,
      title = "Relay Agent Daily Check-In",
      body = "Tap to review your open missions and run your proactive /brief check-in.",
    )
  }
}
