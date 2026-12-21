package com.example.actions

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class DeviceControllerTest {

  @Test
  fun parseDeviceCommandHandlesFlashlightAndBuzz() {
    assertEquals(ParsedDeviceCommand.Flashlight(true), DeviceController.parseDeviceCommand("Turn on the flashlight"))
    assertEquals(ParsedDeviceCommand.Flashlight(false), DeviceController.parseDeviceCommand("Turn off torch"))
    assertEquals(ParsedDeviceCommand.BuzzPhone, DeviceController.parseDeviceCommand("buzz my phone"))
  }

  @Test
  fun parseDeviceCommandHandlesVolumeAndTelemetry() {
    assertEquals(
      ParsedDeviceCommand.SetVolume(DeviceStreamType.MEDIA, 65),
      DeviceController.parseDeviceCommand("set volume to 65%"),
    )
    assertEquals(
      ParsedDeviceCommand.SetVolume(DeviceStreamType.ALARM, 90),
      DeviceController.parseDeviceCommand("set alarm volume 90"),
    )
    assertEquals(
      ParsedDeviceCommand.SetVolume(DeviceStreamType.MEDIA, 0),
      DeviceController.parseDeviceCommand("mute media"),
    )
    assertEquals(ParsedDeviceCommand.BatteryStatus, DeviceController.parseDeviceCommand("what's my battery"))
    assertEquals(ParsedDeviceCommand.StorageStatus, DeviceController.parseDeviceCommand("how much free space do I have"))
    assertEquals(ParsedDeviceCommand.DeviceSummary, DeviceController.parseDeviceCommand("show device status"))
  }

  @Test
  fun parseDeviceCommandHandlesPanelsAppsAndIgnoresHomeCameraCheck() {
    assertEquals(
      ParsedDeviceCommand.OpenPanel(SystemPanel.WIFI),
      DeviceController.parseDeviceCommand("open wifi"),
    )
    assertEquals(
      ParsedDeviceCommand.OpenPanel(SystemPanel.BLUETOOTH),
      DeviceController.parseDeviceCommand("open bluetooth"),
    )
    assertEquals(
      ParsedDeviceCommand.OpenApp(DeviceAppShortcut.CALCULATOR),
      DeviceController.parseDeviceCommand("open calculator"),
    )
    assertEquals(
      ParsedDeviceCommand.OpenApp(DeviceAppShortcut.CAMERA),
      DeviceController.parseDeviceCommand("open camera"),
    )
    // Smart-home camera checks stay routed to the AI/Google Home planner instead of launching phone Camera
    assertNull(DeviceController.parseDeviceCommand("check camera did a package come"))
    assertNull(DeviceController.parseDeviceCommand("tell me a bedtime story"))
  }

  @Test
  fun tryHandleTelemetryReturnsHonestResult() {
    val ctx = RuntimeEnvironment.getApplication()
    val res = DeviceController.tryHandleNaturalDeviceCommand(ctx, "show device status")
    assertTrue(res != null && res.succeeded)
    assertTrue(res!!.detail.contains("Battery"))
    assertTrue(res.detail.contains("Ringer"))
  }
}
