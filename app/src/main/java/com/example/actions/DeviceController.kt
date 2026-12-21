package com.example.actions

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import kotlin.math.roundToInt

enum class SystemPanel(val label: String) {
  INTERNET("Internet"),
  WIFI("Wi-Fi"),
  BLUETOOTH("Bluetooth"),
  DISPLAY("Display"),
  SOUND("Sound"),
  VOLUME("Volume"),
  BATTERY("Battery"),
  NOTIFICATIONS("Alerts"),
  DND("Do Not Disturb"),
  APPS("Apps"),
}

enum class DeviceAppShortcut(val label: String) {
  CAMERA("Camera"),
  CLOCK("Clock"),
  CALENDAR("Calendar"),
  MAPS("Maps"),
  MESSAGES("Messages"),
  DIALER("Phone"),
  BROWSER("Browser"),
  EMAIL("Email"),
  CALCULATOR("Calculator"),
  FILES("Files"),
  CONTACTS("Contacts"),
  MUSIC("Music"),
}

enum class DeviceStreamType(val label: String, val androidStream: Int) {
  MEDIA("Media Volume", AudioManager.STREAM_MUSIC),
  ALARM("Alarm Volume", AudioManager.STREAM_ALARM),
  RING("Ring Volume", AudioManager.STREAM_RING),
}

data class DeviceSnapshot(
  val batteryPercent: Int,
  val isCharging: Boolean,
  val networkLabel: String,
  val ringerLabel: String,
  val freeStorageGb: Double,
  val totalStorageGb: Double,
  val brightnessPercent: Int,
  val mediaVolumePercent: Int,
  val alarmVolumePercent: Int,
  val ringVolumePercent: Int,
  val hasFlashlight: Boolean,
)

sealed interface ParsedDeviceCommand {
  data class Flashlight(val enable: Boolean) : ParsedDeviceCommand
  data class OpenPanel(val panel: SystemPanel) : ParsedDeviceCommand
  data class OpenApp(val shortcut: DeviceAppShortcut) : ParsedDeviceCommand
  data class SetVolume(val stream: DeviceStreamType, val percent: Int) : ParsedDeviceCommand
  data object BatteryStatus : ParsedDeviceCommand
  data object StorageStatus : ParsedDeviceCommand
  data object DeviceSummary : ParsedDeviceCommand
  data object BuzzPhone : ParsedDeviceCommand
}

/**
 * Play-policy-compliant Android hardware & system interaction layer using only standard
 * system APIs and zero-permission Android intents (no AccessibilityService, no QUERY_ALL_PACKAGES).
 */
object DeviceController {

  fun readSnapshot(context: Context): DeviceSnapshot {
    val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    val batteryPct = if (level >= 0 && scale > 0) ((level * 100f) / scale).roundToInt().coerceIn(0, 100) else -1
    val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val isCharging =
      status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

    val networkLabel =
      runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val active = cm.activeNetwork
        val caps = if (active != null) cm.getNetworkCapabilities(active) else null
        when {
          caps == null -> "Offline"
          caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
          caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
          caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
          else -> "Connected"
        }
      }.getOrDefault("Unknown")

    val audio = runCatching { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }.getOrNull()
    val ringerLabel =
      when (audio?.ringerMode) {
        AudioManager.RINGER_MODE_SILENT -> "Silent"
        AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"
        AudioManager.RINGER_MODE_NORMAL -> "Normal"
        else -> "Normal"
      }

    val (freeGb, totalGb) =
      runCatching {
        val stat = StatFs(Environment.getDataDirectory().path)
        val total = stat.totalBytes / (1024.0 * 1024.0 * 1024.0)
        val free = stat.availableBytes / (1024.0 * 1024.0 * 1024.0)
        free to total
      }.getOrDefault(0.0 to 0.0)

    val brightnessPct =
      runCatching {
        val raw = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
        ((raw / 255f) * 100f).roundToInt().coerceIn(0, 100)
      }.getOrDefault(50)

    return DeviceSnapshot(
      batteryPercent = batteryPct,
      isCharging = isCharging,
      networkLabel = networkLabel,
      ringerLabel = ringerLabel,
      freeStorageGb = freeGb,
      totalStorageGb = totalGb,
      brightnessPercent = brightnessPct,
      mediaVolumePercent = readStreamPercent(audio, DeviceStreamType.MEDIA),
      alarmVolumePercent = readStreamPercent(audio, DeviceStreamType.ALARM),
      ringVolumePercent = readStreamPercent(audio, DeviceStreamType.RING),
      hasFlashlight = findRearFlashCameraId(context) != null,
    )
  }

  private fun readStreamPercent(audio: AudioManager?, stream: DeviceStreamType): Int {
    if (audio == null) return 0
    return runCatching {
      val max = audio.getStreamMaxVolume(stream.androidStream).coerceAtLeast(1)
      val cur = audio.getStreamVolume(stream.androidStream)
      ((cur * 100f) / max).roundToInt().coerceIn(0, 100)
    }.getOrDefault(0)
  }

  private fun findRearFlashCameraId(context: Context): String? =
    runCatching {
      val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
      cm.cameraIdList.firstOrNull { id ->
        val chars = cm.getCameraCharacteristics(id)
        val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        val lens = chars.get(CameraCharacteristics.LENS_FACING)
        hasFlash && (lens == CameraCharacteristics.LENS_FACING_BACK || lens == null)
      } ?: cm.cameraIdList.firstOrNull { id ->
        cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
      }
    }.getOrNull()

  fun toggleFlashlight(context: Context, enable: Boolean): ExecutedActionResult {
    val camId = findRearFlashCameraId(context)
    if (camId == null) {
      return ExecutedActionResult(
        label = "Flashlight",
        detail = "No camera flash detected on this device.",
        succeeded = false,
      )
    }
    return runCatching {
      val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
      cm.setTorchMode(camId, enable)
      ExecutedActionResult(
        label = if (enable) "Flashlight On" else "Flashlight Off",
        detail = if (enable) "Turned on the device flashlight." else "Turned off the device flashlight.",
        succeeded = true,
      )
    }.getOrElse {
      ExecutedActionResult(
        label = "Flashlight",
        detail = "Camera flash is currently busy or unavailable.",
        succeeded = false,
      )
    }
  }

  fun setStreamVolumePercent(
    context: Context,
    stream: DeviceStreamType,
    percent: Int,
  ): ExecutedActionResult {
    val clamped = percent.coerceIn(0, 100)
    return runCatching {
      val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
      val max = audio.getStreamMaxVolume(stream.androidStream).coerceAtLeast(1)
      val target = ((clamped / 100f) * max).roundToInt().coerceIn(0, max)
      audio.setStreamVolume(stream.androidStream, target, AudioManager.FLAG_SHOW_UI)
      ExecutedActionResult(
        label = "${stream.label} • $clamped%",
        detail = "Set ${stream.label.lowercase()} to $clamped%.",
        succeeded = true,
      )
    }.getOrElse {
      ExecutedActionResult(
        label = stream.label,
        detail = "Could not adjust ${stream.label.lowercase()} (check Do Not Disturb).",
        succeeded = false,
      )
    }
  }

  fun triggerHapticBuzz(context: Context): ExecutedActionResult {
    return runCatching {
      val vibrator =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
          val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
          vm.defaultVibrator
        } else {
          @Suppress("DEPRECATION")
          context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
      if (!vibrator.hasVibrator()) {
        return ExecutedActionResult("Buzz Phone", "This device has no vibrator motor.", false)
      }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        vibrator.vibrate(VibrationEffect.createOneShot(180L, VibrationEffect.DEFAULT_AMPLITUDE))
      } else {
        @Suppress("DEPRECATION")
        vibrator.vibrate(180L)
      }
      ExecutedActionResult("Buzz Phone", "Sent haptic confirmation pulse.", true)
    }.getOrElse {
      ExecutedActionResult("Buzz Phone", "Vibration unavailable on this device.", false)
    }
  }

  fun openSystemPanel(context: Context, panel: SystemPanel): ExecutedActionResult {
    if (panel == SystemPanel.VOLUME) {
      return DeviceActionExecutor.openVolumePanel(context)
    }
    val action =
      when (panel) {
        SystemPanel.INTERNET ->
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.Panel.ACTION_INTERNET_CONNECTIVITY
          else Settings.ACTION_WIFI_SETTINGS
        SystemPanel.WIFI -> Settings.ACTION_WIFI_SETTINGS
        SystemPanel.BLUETOOTH -> Settings.ACTION_BLUETOOTH_SETTINGS
        SystemPanel.DISPLAY -> Settings.ACTION_DISPLAY_SETTINGS
        SystemPanel.SOUND -> Settings.ACTION_SOUND_SETTINGS
        SystemPanel.BATTERY -> Intent.ACTION_POWER_USAGE_SUMMARY
        SystemPanel.NOTIFICATIONS -> Settings.ACTION_APP_NOTIFICATION_SETTINGS
        SystemPanel.DND -> Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS
        SystemPanel.APPS -> Settings.ACTION_APPLICATION_SETTINGS
        SystemPanel.VOLUME -> Settings.ACTION_SOUND_SETTINGS
      }
    return runCatching {
      val intent =
        Intent(action).apply {
          if (panel == SystemPanel.NOTIFICATIONS) {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
          }
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      context.startActivity(intent)
      ExecutedActionResult("Opened ${panel.label}", "Opened Android ${panel.label} settings.", true)
    }.getOrElse {
      runCatching {
        context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        ExecutedActionResult("Opened Settings", "Opened main Android Settings.", true)
      }.getOrElse {
        ExecutedActionResult(panel.label, "Could not open ${panel.label} settings.", false)
      }
    }
  }

  fun openAppShortcut(context: Context, shortcut: DeviceAppShortcut): ExecutedActionResult {
    if (shortcut == DeviceAppShortcut.MUSIC) {
      return DeviceActionExecutor.playMusic(context)
    }
    val intent =
      when (shortcut) {
        DeviceAppShortcut.CAMERA -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
        DeviceAppShortcut.CLOCK -> Intent(AlarmClock.ACTION_SHOW_ALARMS)
        DeviceAppShortcut.CALENDAR ->
          Intent(Intent.ACTION_VIEW).apply {
            data = CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build()
          }
        DeviceAppShortcut.MAPS -> Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q="))
        DeviceAppShortcut.MESSAGES -> Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"))
        DeviceAppShortcut.DIALER -> Intent(Intent.ACTION_DIAL)
        DeviceAppShortcut.BROWSER -> Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com"))
        DeviceAppShortcut.EMAIL -> Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
        DeviceAppShortcut.CALCULATOR ->
          Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALCULATOR)
        DeviceAppShortcut.FILES -> Intent(Intent.ACTION_GET_CONTENT).apply { type = "*/*" }
        DeviceAppShortcut.CONTACTS ->
          Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CONTACTS)
        DeviceAppShortcut.MUSIC ->
          Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC)
      }.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

    return runCatching {
      context.startActivity(intent)
      ExecutedActionResult("Opened ${shortcut.label}", "Launched ${shortcut.label} app.", true)
    }.getOrElse {
      ExecutedActionResult(
        label = shortcut.label,
        detail = "No ${shortcut.label.lowercase()} app available to open on this device.",
        succeeded = false,
      )
    }
  }

  fun shareText(context: Context, text: String): ExecutedActionResult {
    return runCatching {
      val share =
        Intent(Intent.ACTION_SEND).apply {
          type = "text/plain"
          putExtra(Intent.EXTRA_TEXT, text)
        }
      val chooser = Intent.createChooser(share, "Share from Cole").apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
      context.startActivity(chooser)
      ExecutedActionResult("Share", "Opened Android share sheet.", true)
    }.getOrElse {
      ExecutedActionResult("Share", "Could not open share sheet.", false)
    }
  }

  /**
   * Parses plain-language on-device control commands (works offline & online with zero latency).
   */
  fun parseDeviceCommand(utterance: String): ParsedDeviceCommand? {
    val lower = utterance.lowercase().trim()
    if (lower.isEmpty()) return null

    // Flashlight
    if (lower.contains("flashlight") || lower.contains("torch")) {
      return when {
        listOf("off", "disable", "stop", "shut").any { it in lower } ->
          ParsedDeviceCommand.Flashlight(enable = false)
        listOf("on", "enable", "start", "turn", "light up").any { it in lower } || lower == "flashlight" || lower == "torch" ->
          ParsedDeviceCommand.Flashlight(enable = true)
        else -> ParsedDeviceCommand.Flashlight(enable = true)
      }
    }

    // Vibrate / Buzz
    if (lower.contains("buzz my phone") || lower.contains("vibrate") || lower == "buzz phone") {
      return ParsedDeviceCommand.BuzzPhone
    }

    // Volume percent e.g. "set volume to 60%" or "alarm volume 80" or "mute media"
    if (lower.contains("mute media") || lower.contains("mute volume")) {
      return ParsedDeviceCommand.SetVolume(DeviceStreamType.MEDIA, 0)
    }
    val volumeMatch =
      Regex("(?:set\\s+)?(media|alarm|ring|ringer)?\\s*volume\\s*(?:to\\s+)?(\\d{1,3})\\s*%?").find(lower)
    if (volumeMatch != null) {
      val kind = volumeMatch.groupValues[1]
      val pct = volumeMatch.groupValues[2].toIntOrNull()?.coerceIn(0, 100) ?: 50
      val stream =
        when {
          kind.startsWith("alarm") -> DeviceStreamType.ALARM
          kind.startsWith("ring") -> DeviceStreamType.RING
          else -> DeviceStreamType.MEDIA
        }
      return ParsedDeviceCommand.SetVolume(stream, pct)
    }

    // Device telemetry questions
    if (lower.contains("battery")) {
      return if (lower.contains("open") && lower.contains("setting")) {
        ParsedDeviceCommand.OpenPanel(SystemPanel.BATTERY)
      } else {
        ParsedDeviceCommand.BatteryStatus
      }
    }
    if (lower.contains("storage") || lower.contains("free space") || lower.contains("how much space")) {
      return ParsedDeviceCommand.StorageStatus
    }
    if (lower.contains("device status") || lower.contains("phone status") || lower.contains("system status")) {
      return ParsedDeviceCommand.DeviceSummary
    }

    // System panels
    val wantsOpen = lower.contains("open") || lower.contains("show") || lower.contains("go to") || lower.contains("toggle") || lower.contains("check")
    if (wantsOpen) {
      when {
        lower.contains("wi-fi") || lower.contains("wifi") -> return ParsedDeviceCommand.OpenPanel(SystemPanel.WIFI)
        lower.contains("internet") -> return ParsedDeviceCommand.OpenPanel(SystemPanel.INTERNET)
        lower.contains("bluetooth") -> return ParsedDeviceCommand.OpenPanel(SystemPanel.BLUETOOTH)
        lower.contains("brightness") || lower.contains("display") -> return ParsedDeviceCommand.OpenPanel(SystemPanel.DISPLAY)
        lower.contains("do not disturb") || lower.contains("dnd") -> return ParsedDeviceCommand.OpenPanel(SystemPanel.DND)
        lower.contains("sound setting") -> return ParsedDeviceCommand.OpenPanel(SystemPanel.SOUND)
        lower.contains("volume") -> return ParsedDeviceCommand.OpenPanel(SystemPanel.VOLUME)
        lower.contains("notification setting") -> return ParsedDeviceCommand.OpenPanel(SystemPanel.NOTIFICATIONS)
        lower.contains("app setting") -> return ParsedDeviceCommand.OpenPanel(SystemPanel.APPS)
        lower.contains("camera") && !lower.contains("package") && !lower.contains("driveway") && !lower.contains("front door") ->
          return ParsedDeviceCommand.OpenApp(DeviceAppShortcut.CAMERA)
        lower.contains("calculator") -> return ParsedDeviceCommand.OpenApp(DeviceAppShortcut.CALCULATOR)
        lower.contains("maps") -> return ParsedDeviceCommand.OpenApp(DeviceAppShortcut.MAPS)
        lower.contains("messages") || lower.contains("texts") -> return ParsedDeviceCommand.OpenApp(DeviceAppShortcut.MESSAGES)
        lower.contains("dialer") || lower.contains("phone app") -> return ParsedDeviceCommand.OpenApp(DeviceAppShortcut.DIALER)
        lower.contains("browser") -> return ParsedDeviceCommand.OpenApp(DeviceAppShortcut.BROWSER)
        lower.contains("email") || lower.contains("mail app") -> return ParsedDeviceCommand.OpenApp(DeviceAppShortcut.EMAIL)
        lower.contains("contacts") -> return ParsedDeviceCommand.OpenApp(DeviceAppShortcut.CONTACTS)
        lower.contains("files") || lower.contains("file manager") -> return ParsedDeviceCommand.OpenApp(DeviceAppShortcut.FILES)
        lower.contains("calendar app") -> return ParsedDeviceCommand.OpenApp(DeviceAppShortcut.CALENDAR)
        lower.contains("clock app") -> return ParsedDeviceCommand.OpenApp(DeviceAppShortcut.CLOCK)
      }
    }

    return null
  }

  fun tryHandleNaturalDeviceCommand(context: Context, utterance: String): ExecutedActionResult? {
    val cmd = parseDeviceCommand(utterance) ?: return null
    return when (cmd) {
      is ParsedDeviceCommand.Flashlight -> toggleFlashlight(context, cmd.enable)
      is ParsedDeviceCommand.OpenPanel -> openSystemPanel(context, cmd.panel)
      is ParsedDeviceCommand.OpenApp -> openAppShortcut(context, cmd.shortcut)
      is ParsedDeviceCommand.SetVolume -> setStreamVolumePercent(context, cmd.stream, cmd.percent)
      ParsedDeviceCommand.BuzzPhone -> triggerHapticBuzz(context)
      ParsedDeviceCommand.BatteryStatus -> {
        val snap = readSnapshot(context)
        val pct = if (snap.batteryPercent >= 0) "${snap.batteryPercent}%" else "unknown"
        val charge = if (snap.isCharging) "and charging" else "on battery"
        ExecutedActionResult("Battery • $pct", "Your battery is at $pct $charge.", true)
      }
      ParsedDeviceCommand.StorageStatus -> {
        val snap = readSnapshot(context)
        val free = String.format("%.1f GB", snap.freeStorageGb)
        val total = String.format("%.1f GB", snap.totalStorageGb)
        ExecutedActionResult("Storage • $free free", "You have $free free out of $total total internal storage.", true)
      }
      ParsedDeviceCommand.DeviceSummary -> {
        val snap = readSnapshot(context)
        val batt = if (snap.batteryPercent >= 0) "${snap.batteryPercent}%" else "N/A"
        val free = String.format("%.1f GB", snap.freeStorageGb)
        ExecutedActionResult(
          label = "Device Status",
          detail = "Battery $batt${if (snap.isCharging) " (charging)" else ""} • ${snap.networkLabel} • $free free • Ringer: ${snap.ringerLabel} • Media vol: ${snap.mediaVolumePercent}%.",
          succeeded = true,
        )
      }
    }
  }
}
