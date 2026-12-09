package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.EmotionState
import com.example.ui.theme.Theme
import com.example.viewmodel.ConnectionState
import kotlin.math.PI
import kotlin.math.sin

/**
 * 3D Clay Morphism sphere orb with smooth squash-and-stretch audio reactivity,
 * glossy top-left specular highlight, soft responsive drop shadow underneath,
 * and three distinct pastel state palettes (Listening, Thinking, Speaking)
 * subtly tinted by the assistant's active emotion.
 */
@Composable
fun JarvisOrb(
  connectionState: ConnectionState,
  audioLevel: Float,
  isThinking: Boolean = false,
  emotionState: EmotionState = EmotionState(),
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val infiniteTransition = rememberInfiniteTransition(label = "clay_orb_idle")

  val breathingPhase by infiniteTransition.animateFloat(
    initialValue = 0f,
    targetValue = (2.0 * PI).toFloat(),
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 3200, easing = LinearEasing),
      repeatMode = RepeatMode.Restart,
    ),
    label = "breathing_phase",
  )

  val wobblePhase by infiniteTransition.animateFloat(
    initialValue = 0f,
    targetValue = (2.0 * PI).toFloat(),
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 1200, easing = LinearEasing),
      repeatMode = RepeatMode.Restart,
    ),
    label = "wobble_phase",
  )

  val thinkingFloat by infiniteTransition.animateFloat(
    initialValue = 0.96f,
    targetValue = 1.04f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 1350, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "thinking_float",
  )

  val smoothedLevel by animateFloatAsState(
    targetValue = audioLevel.coerceIn(0f, 1f),
    animationSpec = spring(dampingRatio = 0.62f, stiffness = 280f),
    label = "orb_audio_rms",
  )

  val isThinkingState = connectionState == ConnectionState.CONNECTING ||
    (isThinking && connectionState == ConnectionState.LISTENING)

  val emotionKey = emotionState.assistantEmotion.lowercase()
  val (emotionTopTint, emotionBottomTint) = when (emotionKey) {
    "cheerful", "enthusiastic" -> Theme.orbCheerTop to Theme.orbCheerBottom
    "playful" -> Theme.orbPlayfulTop to Theme.orbPlayfulBottom
    "calm_supportive", "empathetic" -> Theme.orbCalmTop to Theme.orbCalmBottom
    "warm_caring" -> Theme.orbWarmTop to Theme.orbWarmBottom
    else -> Theme.orbCyan to Theme.orbBlue
  }

  val topHighlightColor by animateColorAsState(
    targetValue = when {
      connectionState == ConnectionState.ERROR -> Theme.orbErrorTop
      connectionState == ConnectionState.MUTED -> Theme.orbMutedTop
      isThinkingState -> Theme.orbThinkTop
      connectionState == ConnectionState.LISTENING -> Theme.orbListenTop
      connectionState == ConnectionState.SPEAKING -> emotionTopTint
      else -> emotionTopTint
    },
    animationSpec = tween(durationMillis = 480),
    label = "orb_top_color",
  )

  val bodyBottomColor by animateColorAsState(
    targetValue = when {
      connectionState == ConnectionState.ERROR -> Theme.orbErrorBottom
      connectionState == ConnectionState.MUTED -> Theme.orbMutedBottom
      isThinkingState -> Theme.orbThinkBottom
      connectionState == ConnectionState.LISTENING -> Theme.orbListenBottom
      connectionState == ConnectionState.SPEAKING -> emotionBottomTint
      else -> emotionBottomTint
    },
    animationSpec = tween(durationMillis = 480),
    label = "orb_bottom_color",
  )

  val orbStatusLabel = when {
    connectionState == ConnectionState.CONNECTING -> stringResource(R.string.status_connecting)
    connectionState == ConnectionState.SPEAKING -> stringResource(R.string.status_speaking)
    connectionState == ConnectionState.LISTENING && isThinking -> stringResource(R.string.status_thinking)
    connectionState == ConnectionState.LISTENING -> stringResource(R.string.status_listening)
    connectionState == ConnectionState.MUTED -> stringResource(R.string.status_muted)
    else -> stringResource(R.string.status_offline)
  }

  val interactionSource = remember { MutableInteractionSource() }

  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier
      .sizeIn(minWidth = 170.dp, minHeight = 170.dp, maxWidth = 260.dp, maxHeight = 260.dp)
      .aspectRatio(1f)
      .clip(CircleShape)
      .clickable(
        interactionSource = interactionSource,
        indication = ripple(bounded = true, color = topHighlightColor),
        role = Role.Button,
        onClick = onClick,
      )
      .semantics {
        contentDescription = "Assistant Orb, status $orbStatusLabel. Tap to toggle live session."
      }
      .testTag("orb_button"),
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val minDim = size.minDimension
      val cx = size.width / 2f
      val cy = size.height * 0.46f

      val breathWave = sin(breathingPhase.toDouble()).toFloat()
      val wobbleWave = sin(wobblePhase.toDouble()).toFloat()

      val idleScale = 1f + breathWave * 0.032f
      val activePuff = 1f + smoothedLevel * 0.14f
      val baseScale = when {
        isThinkingState -> thinkingFloat
        connectionState == ConnectionState.IDLE ||
          connectionState == ConnectionState.MUTED ||
          connectionState == ConnectionState.ERROR -> idleScale
        else -> activePuff
      }

      // Organic clay squash & stretch while keeping zero harsh jitter
      val squashAmount = if (connectionState == ConnectionState.LISTENING ||
        connectionState == ConnectionState.SPEAKING
      ) {
        smoothedLevel * 0.065f * wobbleWave
      } else {
        breathWave * 0.012f
      }

      val baseRadius = minDim * 0.365f
      val rx = baseRadius * (baseScale + squashAmount)
      val ry = baseRadius * (baseScale - squashAmount * 0.85f)

      // 1. Soft floor drop shadow under the clay sphere
      val shadowCenterY = cy + ry + minDim * 0.065f
      val shadowRx = rx * (0.86f + (baseScale - 1f) * 0.4f)
      val shadowRy = minDim * 0.055f
      drawOval(
        brush = Brush.radialGradient(
          colors = listOf(
            bodyBottomColor.copy(alpha = 0.28f),
            Theme.clayShadow.copy(alpha = 0.24f),
            Color.Transparent,
          ),
          center = Offset(cx, shadowCenterY),
          radius = shadowRx * 1.15f,
        ),
        topLeft = Offset(cx - shadowRx * 1.15f, shadowCenterY - shadowRy * 1.5f),
        size = Size(shadowRx * 2.3f, shadowRy * 3.0f),
      )

      // 2. Soft pastel outer ambient halo when speaking, listening, or thinking
      if (connectionState != ConnectionState.IDLE) {
        val haloRadius = maxOf(rx, ry) * (1.22f + smoothedLevel * 0.14f)
        drawCircle(
          brush = Brush.radialGradient(
            colors = listOf(
              topHighlightColor.copy(alpha = 0.24f + smoothedLevel * 0.18f),
              Color.Transparent,
            ),
            center = Offset(cx, cy),
            radius = haloRadius,
          ),
          radius = haloRadius,
          center = Offset(cx, cy),
        )
      }

      // 3. Main 3D Clay Sphere Body
      val orbTopLeft = Offset(cx - rx, cy - ry)
      val orbSize = Size(rx * 2f, ry * 2f)
      val lightCenter = Offset(cx - rx * 0.34f, cy - ry * 0.36f)
      drawOval(
        brush = Brush.radialGradient(
          colorStops = arrayOf(
            0.0f to Color.White.copy(alpha = 0.92f),
            0.22f to topHighlightColor,
            0.72f to bodyBottomColor,
            1.0f to bodyBottomColor.copy(alpha = 0.94f),
          ),
          center = lightCenter,
          radius = maxOf(rx, ry) * 1.58f,
        ),
        topLeft = orbTopLeft,
        size = orbSize,
      )

      // 4. Subtle bottom-right bounce rim highlight (gives tactile clay fullness)
      drawOval(
        brush = Brush.radialGradient(
          colors = listOf(
            Color.Transparent,
            Color.Transparent,
            Color.White.copy(alpha = 0.26f),
          ),
          center = Offset(cx - rx * 0.18f, cy - ry * 0.18f),
          radius = maxOf(rx, ry) * 1.05f,
        ),
        topLeft = orbTopLeft,
        size = orbSize,
      )

      // 5. Top-left glossy clay specular highlight
      val specCenter = Offset(cx - rx * 0.38f, cy - ry * 0.40f)
      rotate(degrees = -32f, pivot = specCenter) {
        drawOval(
          brush = Brush.radialGradient(
            colors = listOf(
              Color.White.copy(alpha = 0.86f),
              Color.White.copy(alpha = 0.28f),
              Color.Transparent,
            ),
            center = specCenter,
            radius = rx * 0.34f,
          ),
          topLeft = Offset(specCenter.x - rx * 0.26f, specCenter.y - ry * 0.13f),
          size = Size(rx * 0.52f, ry * 0.26f),
        )
      }

      // 6. Tiny crisp secondary highlight dot
      drawCircle(
        color = Color.White.copy(alpha = 0.72f),
        radius = minDim * 0.016f,
        center = Offset(cx - rx * 0.55f, cy - ry * 0.14f),
      )
    }
  }
}
