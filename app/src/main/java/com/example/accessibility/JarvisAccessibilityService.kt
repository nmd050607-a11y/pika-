package com.example.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.CompletableDeferred

class JarvisAccessibilityService : AccessibilityService() {

  override fun onServiceConnected() {
    super.onServiceConnected()
    instance = this
    if (isWhatsAppFlagArmed()) {
      tryClickWhatsAppSendButton()
    }
    if (isYouTubeFlagArmed()) {
      tryClickFirstRealYouTubeVideo()
    }
  }

  override fun onAccessibilityEvent(event: AccessibilityEvent?) {
    val eventPkg = event?.packageName?.toString()
    val rootPkg = rootInActiveWindow?.packageName?.toString()
    val activePkg = rootPkg ?: eventPkg

    if (activePkg == WHATSAPP_PACKAGE && isWhatsAppFlagArmed()) {
      tryClickWhatsAppSendButton()
    }
    if (activePkg == YOUTUBE_PACKAGE && isYouTubeFlagArmed()) {
      tryClickFirstRealYouTubeVideo()
    }
  }

  override fun onInterrupt() {
    // No ongoing feedback to interrupt.
  }

  override fun onUnbind(intent: Intent?): Boolean {
    if (instance === this) {
      instance = null
    }
    return super.onUnbind(intent)
  }

  override fun onDestroy() {
    if (instance === this) {
      instance = null
    }
    super.onDestroy()
  }

  private fun tryClickWhatsAppSendButton() {
    if (!isWhatsAppFlagArmed()) return
    val root = rootInActiveWindow ?: return
    if (root.packageName?.toString() != WHATSAPP_PACKAGE) return

    val byId = try {
      root.findAccessibilityNodeInfosByViewId(WHATSAPP_SEND_ID)
    } catch (_: Exception) {
      emptyList()
    }

    val target = byId.firstOrNull { isLikelyTextSendButton(it) }
      ?: findSendNodeByContentDescription(root)
      ?: return

    val clickableTarget = findClickableAncestorOrSelf(target) ?: return
    if (!isWhatsAppFlagArmed()) return

    val clicked = clickableTarget.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    if (clicked) {
      clearPendingSend(sent = true)
    }
  }

  private fun tryClickFirstRealYouTubeVideo() {
    if (!isYouTubeFlagArmed()) return
    val root = rootInActiveWindow ?: return
    if (root.packageName?.toString() != YOUTUBE_PACKAGE) return

    val candidates = mutableListOf<YouTubeCandidate>()
    collectYouTubeVideoCandidates(root, candidates)
    if (candidates.isEmpty()) return

    val bestTop = candidates
      .sortedBy { it.topPx }
      .firstOrNull()
      ?: return

    if (!isYouTubeFlagArmed()) return
    val clicked = bestTop.clickableNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    if (clicked) {
      clearPendingYouTubePlay(videoTitle = bestTop.title)
    }
  }

  private fun collectYouTubeVideoCandidates(
    node: AccessibilityNodeInfo?,
    out: MutableList<YouTubeCandidate>,
  ) {
    if (node == null) return

    val desc = node.contentDescription?.toString()?.trim().orEmpty()
    if (desc.isNotEmpty() && node.isVisibleToUser && node.isEnabled) {
      val subtreeTexts = collectSubtreeLabels(node, maxDepth = 3)
      val combinedForFiltering = buildString {
        append(desc)
        if (subtreeTexts.isNotEmpty()) {
          append(" ")
          append(subtreeTexts.joinToString(" "))
        }
      }

      val looksLikeAd = AD_REGEX.containsMatchIn(combinedForFiltering)
      val looksLikeShorts = SHORTS_REGEX.containsMatchIn(combinedForFiltering)
      val hasDuration = DURATION_REGEX.containsMatchIn(desc)
      val hasViews = VIEWS_REGEX.containsMatchIn(desc)

      if (!looksLikeAd && !looksLikeShorts && hasDuration && hasViews) {
        val clickable = findClickableAncestorOrSelf(node)
        if (clickable != null) {
          val rect = Rect()
          clickable.getBoundsInScreen(rect)
          if (rect.height() > 0 && rect.top >= 0) {
            out.add(
              YouTubeCandidate(
                title = extractVideoTitle(desc, subtreeTexts),
                topPx = rect.top,
                clickableNode = clickable,
              ),
            )
            return
          }
        }
      }
    }

    for (i in 0 until node.childCount) {
      collectYouTubeVideoCandidates(node.getChild(i), out)
    }
  }

  private fun collectSubtreeLabels(
    node: AccessibilityNodeInfo?,
    maxDepth: Int,
    depth: Int = 0,
    out: MutableList<String> = mutableListOf(),
  ): List<String> {
    if (node == null || depth > maxDepth) return out
    node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
    node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
    if (depth < maxDepth) {
      for (i in 0 until node.childCount) {
        collectSubtreeLabels(node.getChild(i), maxDepth, depth + 1, out)
      }
    }
    return out
  }

  private fun extractVideoTitle(desc: String, subtreeTexts: List<String>): String {
    val firstChildTitle = subtreeTexts.firstOrNull { text ->
      text.length >= 4 &&
        !DURATION_REGEX.containsMatchIn(text) &&
        !VIEWS_REGEX.containsMatchIn(text) &&
        !AD_REGEX.containsMatchIn(text) &&
        !SHORTS_REGEX.containsMatchIn(text)
    }
    if (!firstChildTitle.isNullOrBlank()) {
      return firstChildTitle.take(90)
    }
    val cleaned = desc
      .replace(Regex("\\s*-\\s*play video.*$", RegexOption.IGNORE_CASE), "")
      .trim()
    val durationMatch = DURATION_REGEX.find(cleaned)
    val beforeMeta = if (durationMatch != null && durationMatch.range.first > 4) {
      cleaned.substring(0, durationMatch.range.first).trim().trimEnd(',', '-', '·')
    } else {
      cleaned
    }
    return beforeMeta.ifBlank { cleaned }.take(90)
  }

  private fun isLikelyTextSendButton(node: AccessibilityNodeInfo): Boolean {
    if (!node.isVisibleToUser || !node.isEnabled) return false
    val desc = node.contentDescription?.toString()?.trim().orEmpty()
    if (desc.contains("voice", ignoreCase = true) ||
      desc.contains("audio", ignoreCase = true) ||
      desc.contains("mic", ignoreCase = true)
    ) {
      return false
    }
    return true
  }

  private fun findSendNodeByContentDescription(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
    if (node == null) return null
    val desc = node.contentDescription?.toString()?.trim().orEmpty()
    if (desc.equals("Send", ignoreCase = true) && node.isVisibleToUser && node.isEnabled) {
      return node
    }
    for (i in 0 until node.childCount) {
      val match = findSendNodeByContentDescription(node.getChild(i))
      if (match != null) return match
    }
    return null
  }

  private fun findClickableAncestorOrSelf(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
    var current: AccessibilityNodeInfo? = node
    var depth = 0
    while (current != null && depth <= 3) {
      if (current.isClickable && current.isEnabled) {
        return current
      }
      current = current.parent
      depth++
    }
    return null
  }

  private data class YouTubeCandidate(
    val title: String,
    val topPx: Int,
    val clickableNode: AccessibilityNodeInfo,
  )

  companion object {
    private const val WHATSAPP_PACKAGE = "com.whatsapp"
    private const val WHATSAPP_SEND_ID = "com.whatsapp:id/send"
    private const val YOUTUBE_PACKAGE = "com.google.android.youtube"

    private const val WHATSAPP_POLL_INTERVAL_MS = 350L
    private const val YOUTUBE_POLL_INTERVAL_MS = 500L

    private val AD_REGEX = Regex("\\b(ad|ads|sponsored|promoted|advertiser)\\b", RegexOption.IGNORE_CASE)
    private val SHORTS_REGEX = Regex("\\bshorts\\b", RegexOption.IGNORE_CASE)
    private val DURATION_REGEX = Regex(
      "(\\b\\d+\\s*(hours?|hrs?|minutes?|mins?|seconds?|secs?)\\b|\\b\\d+:\\d{2}\\b)",
      RegexOption.IGNORE_CASE,
    )
    private val VIEWS_REGEX = Regex(
      "(\\bviews?\\b|\\bno views\\b|\\bwatching\\b)",
      RegexOption.IGNORE_CASE,
    )

    @Volatile
    private var instance: JarvisAccessibilityService? = null

    @Volatile
    private var pendingSendExpiresAtMs: Long = 0L

    @Volatile
    private var pendingSendResult: CompletableDeferred<Boolean>? = null

    @Volatile
    private var pendingYouTubeExpiresAtMs: Long = 0L

    @Volatile
    private var pendingYouTubeResult: CompletableDeferred<String?>? = null

    private val whatsAppHandler = Handler(Looper.getMainLooper())
    private val youTubeHandler = Handler(Looper.getMainLooper())

    fun isEnabled(context: Context): Boolean {
      if (instance != null) return true
      val enabledSetting = try {
        Settings.Secure.getInt(
          context.contentResolver,
          Settings.Secure.ACCESSIBILITY_ENABLED,
          0,
        )
      } catch (_: Exception) {
        0
      }
      if (enabledSetting != 1) return false

      val enabledServices = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
      ) ?: return false

      val expectedComponent = ComponentName(context, JarvisAccessibilityService::class.java)
      val splitter = TextUtils.SimpleStringSplitter(':')
      splitter.setString(enabledServices)
      while (splitter.hasNext()) {
        val component = ComponentName.unflattenFromString(splitter.next())
        if (component == expectedComponent) {
          return true
        }
      }
      return false
    }

    fun armPendingSend(timeoutMs: Long = 10_000L): CompletableDeferred<Boolean> {
      clearPendingSend(sent = false)
      val deferred = CompletableDeferred<Boolean>()
      pendingSendResult = deferred
      pendingSendExpiresAtMs = SystemClock.elapsedRealtime() + timeoutMs
      scheduleWhatsAppPoll()
      return deferred
    }

    fun clearPendingSend(sent: Boolean = false) {
      pendingSendExpiresAtMs = 0L
      val deferred = pendingSendResult
      pendingSendResult = null
      whatsAppHandler.removeCallbacksAndMessages(null)
      deferred?.complete(sent)
    }

    fun armPendingYouTubePlay(timeoutMs: Long = 15_000L): CompletableDeferred<String?> {
      clearPendingYouTubePlay(videoTitle = null)
      val deferred = CompletableDeferred<String?>()
      pendingYouTubeResult = deferred
      pendingYouTubeExpiresAtMs = SystemClock.elapsedRealtime() + timeoutMs
      scheduleYouTubePoll()
      return deferred
    }

    fun clearPendingYouTubePlay(videoTitle: String? = null) {
      pendingYouTubeExpiresAtMs = 0L
      val deferred = pendingYouTubeResult
      pendingYouTubeResult = null
      youTubeHandler.removeCallbacksAndMessages(null)
      deferred?.complete(videoTitle)
    }

    private fun isWhatsAppFlagArmed(): Boolean {
      val expiresAt = pendingSendExpiresAtMs
      if (expiresAt <= 0L) return false
      if (SystemClock.elapsedRealtime() > expiresAt) {
        clearPendingSend(sent = false)
        return false
      }
      return true
    }

    private fun isYouTubeFlagArmed(): Boolean {
      val expiresAt = pendingYouTubeExpiresAtMs
      if (expiresAt <= 0L) return false
      if (SystemClock.elapsedRealtime() > expiresAt) {
        clearPendingYouTubePlay(videoTitle = null)
        return false
      }
      return true
    }

    private fun scheduleWhatsAppPoll() {
      whatsAppHandler.postDelayed(
        {
          if (isWhatsAppFlagArmed()) {
            instance?.tryClickWhatsAppSendButton()
            if (isWhatsAppFlagArmed()) {
              scheduleWhatsAppPoll()
            }
          }
        },
        WHATSAPP_POLL_INTERVAL_MS,
      )
    }

    private fun scheduleYouTubePoll() {
      youTubeHandler.postDelayed(
        {
          if (isYouTubeFlagArmed()) {
            instance?.tryClickFirstRealYouTubeVideo()
            if (isYouTubeFlagArmed()) {
              scheduleYouTubePoll()
            }
          }
        },
        YOUTUBE_POLL_INTERVAL_MS,
      )
    }
  }
}
