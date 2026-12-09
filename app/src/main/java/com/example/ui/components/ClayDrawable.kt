package com.example.ui.components

import android.graphics.BlurMaskFilter
import android.graphics.Canvas as AndroidCanvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.core.graphics.ColorUtils
import com.example.ui.theme.Theme

/**
 * Reusable 3D Clay Morphism drawable rendering outer drop/highlight shadows,
 * soft rounded body fill, and inner top-left highlight / bottom-right bevels.
 * Supports an inverted [isPressed] state where the surface sinks inward.
 */
class ClayDrawable(
  var fillColor: Int = Theme.clayWhite.toArgb(),
  var cornerRadiusPx: Float = 84f,
  var depthPx: Float = 24f,
  var isPressed: Boolean = false,
  var outerShadowColor: Int = ColorUtils.setAlphaComponent(Theme.clayShadow.toArgb(), 115),
  var outerHighlightColor: Int = ColorUtils.setAlphaComponent(Theme.clayHighlight.toArgb(), 215),
) : Drawable() {

  private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
  private val bodyRect = RectF()
  private val shadowRect = RectF()
  private val highlightRect = RectF()
  private val innerClipPath = Path()
  private val innerStrokeRect = RectF()

  override fun draw(canvas: AndroidCanvas) {
    val b = bounds
    if (b.isEmpty) return

    val width = b.width().toFloat()
    val height = b.height().toFloat()
    val radius = cornerRadiusPx.coerceAtMost(minOf(width, height) / 2f)
    val depth = depthPx.coerceAtLeast(2f)

    bodyRect.set(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())

    if (!isPressed) {
      // 1. Outer bottom-right dark soft shadow
      val shadowOffset = depth * 0.55f
      val shadowBlur = (depth * 1.15f).coerceAtLeast(2f)
      shadowRect.set(bodyRect)
      shadowRect.offset(shadowOffset, shadowOffset * 1.15f)
      paint.reset()
      paint.isAntiAlias = true
      paint.style = Paint.Style.FILL
      paint.color = outerShadowColor
      paint.maskFilter = BlurMaskFilter(shadowBlur, BlurMaskFilter.Blur.NORMAL)
      canvas.drawRoundRect(shadowRect, radius, radius, paint)

      // 2. Outer top-left soft white highlight
      val hiOffset = depth * 0.42f
      val hiBlur = (depth * 0.95f).coerceAtLeast(2f)
      highlightRect.set(bodyRect)
      highlightRect.offset(-hiOffset, -hiOffset)
      paint.color = outerHighlightColor
      paint.maskFilter = BlurMaskFilter(hiBlur, BlurMaskFilter.Blur.NORMAL)
      canvas.drawRoundRect(highlightRect, radius, radius, paint)
    } else {
      // Subtle grounded shadow when pressed inward
      val pressedBlur = (depth * 0.55f).coerceAtLeast(2f)
      shadowRect.set(bodyRect)
      shadowRect.offset(depth * 0.16f, depth * 0.2f)
      paint.reset()
      paint.isAntiAlias = true
      paint.style = Paint.Style.FILL
      paint.color = ColorUtils.setAlphaComponent(outerShadowColor, 55)
      paint.maskFilter = BlurMaskFilter(pressedBlur, BlurMaskFilter.Blur.NORMAL)
      canvas.drawRoundRect(shadowRect, radius, radius, paint)
    }

    // 3. Soft clay fill body
    paint.reset()
    paint.isAntiAlias = true
    paint.style = Paint.Style.FILL
    paint.color = fillColor
    canvas.drawRoundRect(bodyRect, radius, radius, paint)

    // 4. Inner highlights & shading clipped to body
    canvas.save()
    innerClipPath.reset()
    innerClipPath.addRoundRect(bodyRect, radius, radius, Path.Direction.CW)
    canvas.clipPath(innerClipPath)

    val bevelStroke = (depth * 0.65f).coerceIn(3f, 18f)
    val bevelBlur = (depth * 0.55f).coerceAtLeast(2f)

    if (!isPressed) {
      // Raised clay: inner top-left bright rim + inner bottom-right soft shade
      paint.style = Paint.Style.STROKE
      paint.strokeWidth = bevelStroke
      paint.maskFilter = BlurMaskFilter(bevelBlur, BlurMaskFilter.Blur.NORMAL)

      innerStrokeRect.set(bodyRect)
      innerStrokeRect.offset(bevelStroke * 0.45f, bevelStroke * 0.45f)
      paint.color = ColorUtils.setAlphaComponent(android.graphics.Color.WHITE, 195)
      canvas.drawRoundRect(innerStrokeRect, radius, radius, paint)

      innerStrokeRect.set(bodyRect)
      innerStrokeRect.offset(-bevelStroke * 0.45f, -bevelStroke * 0.45f)
      paint.color = ColorUtils.setAlphaComponent(Theme.clayShadow.toArgb(), 95)
      canvas.drawRoundRect(innerStrokeRect, radius, radius, paint)
    } else {
      // Pressed inward: invert inner lighting (top-left dark inset + bottom-right bright bounce)
      paint.style = Paint.Style.STROKE
      paint.strokeWidth = bevelStroke * 1.15f
      paint.maskFilter = BlurMaskFilter(bevelBlur, BlurMaskFilter.Blur.NORMAL)

      innerStrokeRect.set(bodyRect)
      innerStrokeRect.offset(bevelStroke * 0.52f, bevelStroke * 0.52f)
      paint.color = ColorUtils.setAlphaComponent(Theme.clayShadow.toArgb(), 145)
      canvas.drawRoundRect(innerStrokeRect, radius, radius, paint)

      innerStrokeRect.set(bodyRect)
      innerStrokeRect.offset(-bevelStroke * 0.45f, -bevelStroke * 0.45f)
      paint.color = ColorUtils.setAlphaComponent(android.graphics.Color.WHITE, 175)
      canvas.drawRoundRect(innerStrokeRect, radius, radius, paint)
    }

    canvas.restore()
  }

  override fun setAlpha(alpha: Int) {
    paint.alpha = alpha
  }

  override fun setColorFilter(colorFilter: ColorFilter?) {
    paint.colorFilter = colorFilter
  }

  @Deprecated("Deprecated in Java")
  override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/**
 * Draws a 3D Clay Morphism background behind a Composable using [ClayDrawable].
 */
fun Modifier.claySurface(
  color: Color = Theme.clayWhite,
  cornerRadius: Dp = Theme.clayCorner,
  depth: Dp = Theme.clayDepthDefault,
  pressed: Boolean = false,
  isCircle: Boolean = false,
): Modifier = drawBehind {
  val w = size.width.toInt().coerceAtLeast(1)
  val h = size.height.toInt().coerceAtLeast(1)
  val radiusPx = if (isCircle) {
    minOf(size.width, size.height) / 2f
  } else {
    cornerRadius.toPx()
  }
  val drawable = ClayDrawable(
    fillColor = color.toArgb(),
    cornerRadiusPx = radiusPx,
    depthPx = depth.toPx(),
    isPressed = pressed,
  )
  drawable.setBounds(0, 0, w, h)
  drawIntoCanvas { canvas ->
    drawable.draw(canvas.nativeCanvas)
  }
}
