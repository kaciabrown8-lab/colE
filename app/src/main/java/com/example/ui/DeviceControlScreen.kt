package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Message
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.actions.DeviceAppShortcut
import com.example.actions.DeviceController
import com.example.actions.DeviceStreamType
import com.example.actions.SystemPanel
import com.example.ui.theme.AuraCyanBright
import com.example.ui.theme.AuraGlassBorder
import com.example.ui.theme.LocalIsDarkTheme
import kotlin.math.roundToInt

@Composable
fun DeviceControlScreen(
  onNotify: (String) -> Unit,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val isDark = LocalIsDarkTheme.current

  val cardColor = if (isDark) Color(0xB8111738) else MaterialTheme.colorScheme.surfaceContainerLow
  val tileColor = if (isDark) Color(0x990B0F29) else MaterialTheme.colorScheme.surface
  val cardBorder = BorderStroke(1.dp, if (isDark) AuraGlassBorder else MaterialTheme.colorScheme.outlineVariant)
  val accentColor = if (isDark) AuraCyanBright else MaterialTheme.colorScheme.primary

  var snapshot by remember { mutableStateOf(DeviceController.readSnapshot(context)) }
  var flashlightOn by remember { mutableStateOf(false) }
  var mediaVol by remember(snapshot.mediaVolumePercent) { mutableFloatStateOf(snapshot.mediaVolumePercent.toFloat()) }
  var alarmVol by remember(snapshot.alarmVolumePercent) { mutableFloatStateOf(snapshot.alarmVolumePercent.toFloat()) }
  var ringVol by remember(snapshot.ringVolumePercent) { mutableFloatStateOf(snapshot.ringVolumePercent.toFloat()) }
  var commandInput by remember { mutableStateOf("") }
  var lastFeedback by remember { mutableStateOf<String?>(null) }

  val refreshSnapshot: () -> Unit = {
    snapshot = DeviceController.readSnapshot(context)
  }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        refreshSnapshot()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  val reportResult: (String) -> Unit = { message ->
    lastFeedback = message
    onNotify(message)
  }

  Box(
    modifier = Modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 760.dp).fillMaxSize(),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // 1. Live Device Status Card
      item {
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("device_status_card"),
          shape = RoundedCornerShape(20.dp),
          color = cardColor,
          border = cardBorder,
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                  modifier = Modifier.size(38.dp).clip(CircleShape).background(accentColor.copy(alpha = 0.16f)),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, tint = accentColor, modifier = Modifier.size(20.dp))
                }
                Column {
                  Text("Device Control", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                  Text(
                    text = "Live status & direct Android controls",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
              IconButton(
                onClick = {
                  refreshSnapshot()
                  reportResult("Device status refreshed")
                },
                modifier = Modifier.testTag("device_refresh_button"),
              ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh device status")
              }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              TelemetryChip(
                icon = if (snapshot.isCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                label = "Battery",
                value = if (snapshot.batteryPercent >= 0) "${snapshot.batteryPercent}%" else "N/A",
                tileColor = tileColor,
                border = cardBorder,
                tint = accentColor,
                modifier = Modifier.weight(1f),
              )
              TelemetryChip(
                icon = Icons.Rounded.Storage,
                label = "Free",
                value = String.format("%.1f GB", snapshot.freeStorageGb),
                tileColor = tileColor,
                border = cardBorder,
                tint = accentColor,
                modifier = Modifier.weight(1f),
              )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              TelemetryChip(
                icon = Icons.Rounded.Wifi,
                label = "Network",
                value = snapshot.networkLabel,
                tileColor = tileColor,
                border = cardBorder,
                tint = accentColor,
                modifier = Modifier.weight(1f),
              )
              TelemetryChip(
                icon = Icons.Rounded.GraphicEq,
                label = "Ringer",
                value = snapshot.ringerLabel,
                tileColor = tileColor,
                border = cardBorder,
                tint = accentColor,
                modifier = Modifier.weight(1f),
              )
            }

            if (lastFeedback != null) {
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = accentColor.copy(alpha = 0.12f),
              ) {
                Text(
                  text = lastFeedback.orEmpty(),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurface,
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                )
              }
            }
          }
        }
      }

      // 2. Quick Command Runner
      item {
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("device_command_card"),
          shape = RoundedCornerShape(20.dp),
          color = cardColor,
          border = cardBorder,
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Run Device Command", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedTextField(
                value = commandInput,
                onValueChange = { commandInput = it },
                modifier = Modifier.weight(1f).testTag("device_command_input"),
                placeholder = { Text("e.g., turn on flashlight, battery status, open wifi") },
                singleLine = true,
              )
              Button(
                onClick = {
                  val res = DeviceController.tryHandleNaturalDeviceCommand(context, commandInput)
                  if (res != null) {
                    if (commandInput.lowercase().contains("flashlight") || commandInput.lowercase().contains("torch")) {
                      flashlightOn = res.label.contains("On")
                    }
                    refreshSnapshot()
                    reportResult(res.detail)
                  } else {
                    reportResult("Try: turn on flashlight, open wifi, battery status, volume 50%, open camera.")
                  }
                },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("device_command_run_button"),
              ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Run device command")
              }
            }
          }
        }
      }

      // 3. Hardware & Volume Controls
      item {
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("device_hardware_card"),
          shape = RoundedCornerShape(20.dp),
          color = cardColor,
          border = cardBorder,
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Hardware & Audio", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Button(
                onClick = {
                  val next = !flashlightOn
                  val res = DeviceController.toggleFlashlight(context, next)
                  if (res.succeeded) flashlightOn = next
                  reportResult(res.detail)
                },
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("device_flashlight_button"),
              ) {
                Icon(
                  imageVector = if (flashlightOn) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (flashlightOn) "Light On" else "Flashlight")
              }

              OutlinedButton(
                onClick = {
                  val res = DeviceController.triggerHapticBuzz(context)
                  reportResult(res.detail)
                },
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("device_buzz_button"),
              ) {
                Icon(Icons.Rounded.Vibration, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Buzz Phone")
              }

              IconButton(
                onClick = {
                  val summary =
                    "Device Status: Battery ${if (snapshot.batteryPercent >= 0) "${snapshot.batteryPercent}%" else "N/A"}, " +
                      "${snapshot.networkLabel}, ${String.format("%.1f GB", snapshot.freeStorageGb)} free."
                  reportResult(DeviceController.shareText(context, summary).detail)
                },
                modifier = Modifier.testTag("device_share_status_button"),
              ) {
                Icon(Icons.Rounded.Share, contentDescription = "Share device status")
              }
            }

            VolumeControlRow(
              label = "Media",
              value = mediaVol,
              onChange = { mediaVol = it },
              onFinish = {
                val res = DeviceController.setStreamVolumePercent(context, DeviceStreamType.MEDIA, mediaVol.roundToInt())
                reportResult(res.detail)
              },
            )
            VolumeControlRow(
              label = "Alarm",
              value = alarmVol,
              onChange = { alarmVol = it },
              onFinish = {
                val res = DeviceController.setStreamVolumePercent(context, DeviceStreamType.ALARM, alarmVol.roundToInt())
                reportResult(res.detail)
              },
            )
            VolumeControlRow(
              label = "Ring",
              value = ringVol,
              onChange = { ringVol = it },
              onFinish = {
                val res = DeviceController.setStreamVolumePercent(context, DeviceStreamType.RING, ringVol.roundToInt())
                reportResult(res.detail)
              },
            )
          }
        }
      }

      // 4. Android System Panels Grid
      item {
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("device_panels_card"),
          shape = RoundedCornerShape(20.dp),
          color = cardColor,
          border = cardBorder,
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("System Controls", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            val rows = SystemPanel.entries.chunked(2)
            rows.forEach { pair ->
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { panel ->
                  ActionGridTile(
                    label = panel.label,
                    icon = panelIcon(panel),
                    tileColor = tileColor,
                    border = cardBorder,
                    tint = accentColor,
                    tag = "device_panel_${panel.name.lowercase()}",
                    onClick = { reportResult(DeviceController.openSystemPanel(context, panel).detail) },
                    modifier = Modifier.weight(1f),
                  )
                }
                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
              }
            }
          }
        }
      }

      // 5. Device App Shortcuts Grid
      item {
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("device_apps_card"),
          shape = RoundedCornerShape(20.dp),
          color = cardColor,
          border = cardBorder,
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Open Apps & Tools", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            val rows = DeviceAppShortcut.entries.chunked(2)
            rows.forEach { pair ->
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { shortcut ->
                  ActionGridTile(
                    label = shortcut.label,
                    icon = appIcon(shortcut),
                    tileColor = tileColor,
                    border = cardBorder,
                    tint = accentColor,
                    tag = "device_app_${shortcut.name.lowercase()}",
                    onClick = { reportResult(DeviceController.openAppShortcut(context, shortcut).detail) },
                    modifier = Modifier.weight(1f),
                  )
                }
                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun TelemetryChip(
  icon: ImageVector,
  label: String,
  value: String,
  tileColor: Color,
  border: BorderStroke,
  tint: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(14.dp),
    color = tileColor,
    border = border,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
      Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    }
  }
}

@Composable
private fun VolumeControlRow(
  label: String,
  value: Float,
  onChange: (Float) -> Unit,
  onFinish: () -> Unit,
) {
  Column {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(label, style = MaterialTheme.typography.labelLarge)
      Text("${value.roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Slider(
      value = value,
      onValueChange = onChange,
      onValueChangeFinished = onFinish,
      valueRange = 0f..100f,
      modifier = Modifier.fillMaxWidth(),
    )
  }
}

@Composable
private fun ActionGridTile(
  label: String,
  icon: ImageVector,
  tileColor: Color,
  border: BorderStroke,
  tint: Color,
  tag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .height(52.dp)
        .clip(RoundedCornerShape(14.dp))
        .clickable { onClick() }
        .testTag(tag),
    shape = RoundedCornerShape(14.dp),
    color = tileColor,
    border = border,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
      Text(label, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
  }
}

private fun panelIcon(panel: SystemPanel): ImageVector =
  when (panel) {
    SystemPanel.INTERNET -> Icons.Rounded.Language
    SystemPanel.WIFI -> Icons.Rounded.Wifi
    SystemPanel.BLUETOOTH -> Icons.Rounded.Bluetooth
    SystemPanel.DISPLAY -> Icons.Rounded.Brightness6
    SystemPanel.SOUND -> Icons.Rounded.GraphicEq
    SystemPanel.VOLUME -> Icons.AutoMirrored.Rounded.VolumeUp
    SystemPanel.BATTERY -> Icons.Rounded.BatteryStd
    SystemPanel.NOTIFICATIONS -> Icons.Rounded.Notifications
    SystemPanel.DND -> Icons.Rounded.DoNotDisturbOn
    SystemPanel.APPS -> Icons.Rounded.Apps
  }

private fun appIcon(shortcut: DeviceAppShortcut): ImageVector =
  when (shortcut) {
    DeviceAppShortcut.CAMERA -> Icons.Rounded.CameraAlt
    DeviceAppShortcut.CLOCK -> Icons.Rounded.Alarm
    DeviceAppShortcut.CALENDAR -> Icons.Rounded.CalendarMonth
    DeviceAppShortcut.MAPS -> Icons.Rounded.Map
    DeviceAppShortcut.MESSAGES -> Icons.Rounded.Message
    DeviceAppShortcut.DIALER -> Icons.Rounded.Call
    DeviceAppShortcut.BROWSER -> Icons.Rounded.Language
    DeviceAppShortcut.EMAIL -> Icons.Rounded.Email
    DeviceAppShortcut.CALCULATOR -> Icons.Rounded.Calculate
    DeviceAppShortcut.FILES -> Icons.Rounded.Folder
    DeviceAppShortcut.CONTACTS -> Icons.Rounded.Contacts
    DeviceAppShortcut.MUSIC -> Icons.Rounded.MusicNote
  }
