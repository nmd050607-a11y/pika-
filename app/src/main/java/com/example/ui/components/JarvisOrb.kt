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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.AmberPulse
import com.example.ui.theme.ArcBlue
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.ArcCyanSoft
import com.example.ui.theme.CrimsonStop
import com.example.ui.theme.IceWhite
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.MistGray
import com.example.viewmodel.ConnectionState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun JarvisOrb(
  connectionState: ConnectionState,
  audioLevel: Float,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val infiniteTransition = rememberInfiniteTransition(label = "orb_infinite")

  val outerRotation by infiniteTransition.animateFloat(
    initialValue = 0f,
    targetValue = 360f,
    animationSpec = infiniteRepeatable(
      animation = tween(
        durationMillis = when (connectionState) {
          ConnectionState.SPEAKING -> 6000
          ConnectionState.CONNECTING -> 4500
          ConnectionState.LISTENING -> 9000
          else -> 18000
        },
        easing = LinearEasing,
      ),
      repeatMode = RepeatMode.Restart,
    ),
    label = "outer_rotation",
  )

  val innerRotation by infiniteTransition.animateFloat(
    initialValue = 360f,
    targetValue = 0f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 12000, easing = LinearEasing),
      repeatMode = RepeatMode.Restart,
    ),
    label = "inner_rotation",
  )

  val breathingPulse by infiniteTransition.animateFloat(
    initialValue = 0.92f,
    targetValue = 1.06f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "breathing_pulse",
  )

  val smoothedLevel by animateFloatAsState(
    targetValue = audioLevel.coerceIn(0f, 1f),
    animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
    label = "smoothed_audio_level",
  )

  val primaryColor by animateColorAsState(
    targetValue = when (connectionState) {
      ConnectionState.IDLE -> ArcCyan
      ConnectionState.CONNECTING -> AmberPulse
      ConnectionState.LISTENING -> LiveEmerald
      ConnectionState.SPEAKING -> ArcCyanSoft
      ConnectionState.MUTED -> MistGray
      ConnectionState.ERROR -> CrimsonStop
    },
    animationSpec = tween(300),
    label = "orb_primary_color",
  )

  val secondaryColor by animateColorAsState(
    targetValue = when (connectionState) {
      ConnectionState.IDLE -> ArcBlue
      ConnectionState.CONNECTING -> ArcCyan
      ConnectionState.LISTENING -> ArcCyan
      ConnectionState.SPEAKING -> ArcBlue
      ConnectionState.MUTED -> ArcBlue.copy(alpha = 0.5f)
      ConnectionState.ERROR -> CrimsonStop.copy(alpha = 0.6f)
    },
    animationSpec = tween(300),
    label = "orb_secondary_color",
  )

  val orbLabel = when (connectionState) {
    ConnectionState.IDLE -> stringResource(R.string.orb_state_idle)
    ConnectionState.CONNECTING -> stringResource(R.string.orb_state_connecting)
    ConnectionState.LISTENING -> stringResource(R.string.orb_state_listening)
    ConnectionState.SPEAKING -> stringResource(R.string.orb_state_speaking)
    ConnectionState.MUTED -> stringResource(R.string.orb_state_muted)
    ConnectionState.ERROR -> stringResource(R.string.orb_state_error)
  }

  val interactionSource = remember { MutableInteractionSource() }

  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier
      .sizeIn(minWidth = 176.dp, minHeight = 176.dp, maxWidth = 270.dp, maxHeight = 270.dp)
      .aspectRatio(1f)
      .clip(CircleShape)
      .clickable(
        interactionSource = interactionSource,
        indication = ripple(bounded = true, color = primaryColor),
        role = Role.Button,
        onClick = onClick,
      )
      .semantics {
        contentDescription = "Pika Orb, status $orbLabel. Tap to toggle live session."
      }
      .testTag("orb_button"),
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val center = Offset(size.width / 2f, size.height / 2f)
      val minDim = size.minDimension
      val baseRadius = minDim * 0.27f
      val energyScale = 1f + (smoothedLevel * 0.24f)
      val coreRadius = baseRadius * (if (connectionState == ConnectionState.IDLE) breathingPulse else energyScale)

      // 1. Ambient outer plasma aura
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(
            primaryColor.copy(alpha = 0.28f + smoothedLevel * 0.28f),
            secondaryColor.copy(alpha = 0.12f),
            Color.Transparent,
          ),
          center = center,
          radius = minDim * 0.5f,
        ),
        radius = minDim * 0.5f,
        center = center,
      )

      // 2. Outer rotating dashed telemetry ring
      val outerRingRadius = minDim * 0.43f
      rotate(degrees = outerRotation, pivot = center) {
        val segmentCount = 12
        val sweep = 18f
        val step = 360f / segmentCount
        for (i in 0 until segmentCount) {
          drawArc(
            color = primaryColor.copy(alpha = if (i % 2 == 0) 0.65f else 0.28f),
            startAngle = i * step,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = Offset(center.x - outerRingRadius, center.y - outerRingRadius),
            size = androidx.compose.ui.geometry.Size(outerRingRadius * 2, outerRingRadius * 2),
            style = Stroke(width = minDim * 0.012f, cap = StrokeCap.Round),
          )
        }
      }

      // 3. Radial reactive spectrum bars
      val barCount = 40
      val ringStart = minDim * 0.34f
      val maxBarLen = minDim * 0.085f
      for (i in 0 until barCount) {
        val angleRad = (i * (360f / barCount) + innerRotation * 0.5f) * (PI / 180.0)
        val harmonic = 0.45f + 0.55f * sin((i * 0.65f + outerRotation * 0.08f)).toFloat()
        val amplitude = when (connectionState) {
          ConnectionState.IDLE -> 0.14f + 0.08f * harmonic
          ConnectionState.CONNECTING -> 0.28f + 0.35f * harmonic
          ConnectionState.MUTED -> 0.10f
          ConnectionState.ERROR -> 0.25f * harmonic
          else -> 0.18f + (smoothedLevel * 0.82f * harmonic)
        }
        val barLen = maxBarLen * amplitude
        val start = Offset(
          x = center.x + (ringStart * cos(angleRad)).toFloat(),
          y = center.y + (ringStart * sin(angleRad)).toFloat(),
        )
        val end = Offset(
          x = center.x + ((ringStart + barLen) * cos(angleRad)).toFloat(),
          y = center.y + ((ringStart + barLen) * sin(angleRad)).toFloat(),
        )
        drawLine(
          color = primaryColor.copy(alpha = (0.35f + amplitude * 0.65f).coerceIn(0f, 1f)),
          start = start,
          end = end,
          strokeWidth = minDim * 0.011f,
          cap = StrokeCap.Round,
        )
      }

      // 4. Inner counter-rotating arc ring
      val innerRingRadius = minDim * 0.31f
      rotate(degrees = innerRotation, pivot = center) {
        for (i in 0 until 3) {
          drawArc(
            color = secondaryColor.copy(alpha = 0.82f),
            startAngle = i * 120f,
            sweepAngle = 72f,
            useCenter = false,
            topLeft = Offset(center.x - innerRingRadius, center.y - innerRingRadius),
            size = androidx.compose.ui.geometry.Size(innerRingRadius * 2, innerRingRadius * 2),
            style = Stroke(width = minDim * 0.018f, cap = StrokeCap.Round),
          )
        }
      }

      // 5. Core Arc-Reactor Sphere
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(
            IceWhite.copy(alpha = 0.92f),
            primaryColor.copy(alpha = 0.88f),
            secondaryColor.copy(alpha = 0.72f),
            primaryColor.copy(alpha = 0.15f),
          ),
          center = center,
          radius = coreRadius,
        ),
        radius = coreRadius,
        center = center,
      )

      // 6. Crisp core rim
      drawCircle(
        color = IceWhite.copy(alpha = 0.45f),
        radius = coreRadius * 0.94f,
        center = center,
        style = Stroke(width = minDim * 0.008f),
      )
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Text(
        text = "P.I.K.A",
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        color = Color(0xFF04070E).copy(alpha = 0.85f),
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = orbLabel,
        style = MaterialTheme.typography.labelSmall,
        color = Color(0xFF04070E).copy(alpha = 0.72f),
      )
    }
  }
}
