package com.example

import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.BatteryManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.ui.JarvisScreen
import com.example.ui.theme.JarvisTheme
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
    )
    setContent {
      JarvisTheme {
        JarvisScreen(onToolCall = ::onToolCall)
      }
    }
  }

  private fun onToolCall(name: String, args: JSONObject): String {
    return when (name) {
      "set_torch" -> handleSetTorch(args.optBoolean("on", false))
      "get_time" -> handleGetTime()
      "get_battery" -> handleGetBattery()
      else -> "unknown tool: $name"
    }
  }

  private fun handleSetTorch(turnOn: Boolean): String {
    return try {
      val cameraManager = getSystemService(CAMERA_SERVICE) as CameraManager
      val backTorchCameraId = cameraManager.cameraIdList.firstOrNull { id ->
        val characteristics = cameraManager.getCameraCharacteristics(id)
        val facing = characteristics.get(CameraCharacteristics.LENS_FACING)
        val hasFlash = characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        facing == CameraCharacteristics.LENS_FACING_BACK && hasFlash
      }
      if (backTorchCameraId == null) {
        "torch failed: no rear camera flash available"
      } else {
        cameraManager.setTorchMode(backTorchCameraId, turnOn)
        if (turnOn) "torch on" else "torch off"
      }
    } catch (e: Exception) {
      "torch failed: ${e.localizedMessage ?: e.javaClass.simpleName}"
    }
  }

  private fun handleGetTime(): String {
    return try {
      val formatter = SimpleDateFormat("EEEE, d MMMM yyyy, h:mm a", Locale.ENGLISH)
      formatter.format(Date())
    } catch (e: Exception) {
      "time failed: ${e.localizedMessage ?: e.javaClass.simpleName}"
    }
  }

  private fun handleGetBattery(): String {
    return try {
      val batteryIntent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
      val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
      val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
      val percent = if (level >= 0 && scale > 0) {
        (level * 100) / scale
      } else {
        val batteryManager = getSystemService(BATTERY_SERVICE) as BatteryManager
        batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
      }
      val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
      val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
        status == BatteryManager.BATTERY_STATUS_FULL
      val chargeText = if (isCharging) "charging" else "not charging"
      "Battery $percent%, $chargeText"
    } catch (e: Exception) {
      "battery failed: ${e.localizedMessage ?: e.javaClass.simpleName}"
    }
  }
}
