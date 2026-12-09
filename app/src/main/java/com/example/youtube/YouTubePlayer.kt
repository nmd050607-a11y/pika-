package com.example.youtube

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.accessibility.JarvisAccessibilityService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

object YouTubePlayer {

  private const val YOUTUBE_PACKAGE = "com.google.android.youtube"
  private const val AUTO_PLAY_TIMEOUT_MS = 15_000L

  suspend fun playQuery(context: Context, rawQuery: String): String {
    val query = rawQuery.trim()
    if (query.isEmpty()) {
      return "gaana ka naam khali hai"
    }

    val searchUri = Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(query)}")
    val appSearchIntent = Intent(Intent.ACTION_VIEW, searchUri).apply {
      setPackage(YOUTUBE_PACKAGE)
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    if (!JarvisAccessibilityService.isEnabled(context)) {
      return launchSearchFallback(context, appSearchIntent, searchUri)
    }

    val playDeferred = JarvisAccessibilityService.armPendingYouTubePlay(AUTO_PLAY_TIMEOUT_MS)
    return try {
      val launchedApp = withContext(Dispatchers.Main) {
        try {
          context.startActivity(appSearchIntent)
          true
        } catch (_: ActivityNotFoundException) {
          false
        }
      }
      if (!launchedApp) {
        JarvisAccessibilityService.clearPendingYouTubePlay(null)
        return launchBrowserSearch(context, searchUri)
      }

      val clickedTitle = withTimeoutOrNull(AUTO_PLAY_TIMEOUT_MS) {
        playDeferred.await()
      }
      if (!clickedTitle.isNullOrBlank()) {
        "chala diya: $clickedTitle"
      } else {
        "search khol di, gaana khud chuno"
      }
    } catch (e: Exception) {
      "youtube failed: ${e.localizedMessage ?: e.javaClass.simpleName}"
    } finally {
      JarvisAccessibilityService.clearPendingYouTubePlay(null)
    }
  }

  private suspend fun launchSearchFallback(
    context: Context,
    appSearchIntent: Intent,
    searchUri: Uri,
  ): String {
    return try {
      withContext(Dispatchers.Main) {
        try {
          context.startActivity(appSearchIntent)
        } catch (_: ActivityNotFoundException) {
          context.startActivity(
            Intent(Intent.ACTION_VIEW, searchUri).apply {
              addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
          )
        }
      }
      "search khol di, gaana khud chuno"
    } catch (e: Exception) {
      "youtube failed: ${e.localizedMessage ?: e.javaClass.simpleName}"
    }
  }

  private suspend fun launchBrowserSearch(context: Context, searchUri: Uri): String {
    return try {
      withContext(Dispatchers.Main) {
        context.startActivity(
          Intent(Intent.ACTION_VIEW, searchUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          },
        )
      }
      "search khol di, gaana khud chuno"
    } catch (e: Exception) {
      "youtube failed: ${e.localizedMessage ?: e.javaClass.simpleName}"
    }
  }
}
