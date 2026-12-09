package com.example

import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.BatteryManager
import android.os.Build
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
      "open_app" -> handleOpenApp(args.optString("name", ""))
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

  private fun handleOpenApp(rawName: String): String {
    val query = rawName.trim()
    if (query.isEmpty()) {
      return "app nahi mili: (naam khali hai)"
    }

    return try {
      val mainIntent = Intent(Intent.ACTION_MAIN).apply {
        addCategory(Intent.CATEGORY_LAUNCHER)
      }
      val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        packageManager.queryIntentActivities(
          mainIntent,
          PackageManager.ResolveInfoFlags.of(0L),
        )
      } else {
        @Suppress("DEPRECATION")
        packageManager.queryIntentActivities(mainIntent, 0)
      }

      val apps = resolveInfos
        .mapNotNull { info ->
          val activityInfo = info.activityInfo ?: return@mapNotNull null
          val label = info.loadLabel(packageManager).toString().trim()
          if (label.isEmpty()) return@mapNotNull null
          LaunchableApp(
            label = label,
            packageName = activityInfo.packageName,
            activityName = activityInfo.name,
          )
        }
        .distinctBy { it.packageName }

      if (apps.isEmpty()) {
        return "app nahi mili: $query"
      }

      val scored = apps
        .map { app -> app to computeAppMatchScore(query, app.label) }
        .sortedByDescending { it.second }

      val best = scored.first()
      if (best.second >= 0.58) {
        val launchIntent = packageManager.getLaunchIntentForPackage(best.first.packageName)
          ?: Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            setClassName(best.first.packageName, best.first.activityName)
          }
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(launchIntent)
        "opened ${best.first.label}"
      } else {
        val suggestions = scored.take(3).joinToString(", ") { it.first.label }
        "app nahi mili: $query — milte naam: $suggestions"
      }
    } catch (e: Exception) {
      "open_app failed: ${e.localizedMessage ?: e.javaClass.simpleName}"
    }
  }

  private fun computeAppMatchScore(query: String, label: String): Double {
    val queryNorm = query.lowercase(Locale.ROOT).trim()
    val labelNorm = label.lowercase(Locale.ROOT).trim()
    if (queryNorm == labelNorm) return 1.0

    val nonAlnum = Regex("[^a-z0-9]")
    val queryCompact = queryNorm.replace(nonAlnum, "")
    val labelCompact = labelNorm.replace(nonAlnum, "")
    if (queryCompact.isEmpty() || labelCompact.isEmpty()) return 0.0
    if (queryCompact == labelCompact) return 0.99

    val minLen = minOf(queryCompact.length, labelCompact.length).toDouble()
    val maxLen = maxOf(queryCompact.length, labelCompact.length).toDouble()

    if (labelCompact.startsWith(queryCompact) ||
      (queryCompact.length >= 3 && queryCompact.startsWith(labelCompact))
    ) {
      return 0.90 + 0.06 * (minLen / maxLen)
    }

    val labelWords = labelNorm
      .split(Regex("[^a-z0-9]+"))
      .filter { it.isNotEmpty() }

    val exactWordMatch = labelWords.any { it == queryCompact }
    if (exactWordMatch) return 0.95

    if (queryCompact.length >= 3 && labelCompact.contains(queryCompact)) {
      return 0.84 + 0.06 * (minLen / maxLen)
    }

    val fullDist = levenshteinDistance(queryCompact, labelCompact)
    val fullSim = 1.0 - (fullDist.toDouble() / maxLen)

    val bestWordSim = labelWords.maxOfOrNull { word ->
      val wordMax = maxOf(queryCompact.length, word.length).coerceAtLeast(1)
      val dist = levenshteinDistance(queryCompact, word)
      1.0 - (dist.toDouble() / wordMax)
    } ?: 0.0

    return maxOf(fullSim, bestWordSim * 0.95)
  }

  private fun levenshteinDistance(a: String, b: String): Int {
    if (a == b) return 0
    if (a.isEmpty()) return b.length
    if (b.isEmpty()) return a.length

    var prev = IntArray(b.length + 1) { it }
    var curr = IntArray(b.length + 1)

    for (i in a.indices) {
      curr[0] = i + 1
      for (j in b.indices) {
        val cost = if (a[i] == b[j]) 0 else 1
        curr[j + 1] = minOf(
          curr[j] + 1,
          prev[j + 1] + 1,
          prev[j] + cost,
        )
      }
      val tmp = prev
      prev = curr
      curr = tmp
    }
    return prev[b.length]
  }

  private data class LaunchableApp(
    val label: String,
    val packageName: String,
    val activityName: String,
  )
}
