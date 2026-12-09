package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val JarvisColorScheme = darkColorScheme(
  primary = ArcCyan,
  onPrimary = VoidBlack,
  primaryContainer = ObsidianElevated,
  onPrimaryContainer = ArcCyanSoft,
  secondary = ArcBlue,
  onSecondary = IceWhite,
  secondaryContainer = ObsidianCard,
  onSecondaryContainer = IceWhite,
  tertiary = AmberPulse,
  onTertiary = VoidBlack,
  background = VoidBlack,
  onBackground = IceWhite,
  surface = ObsidianSurface,
  onSurface = IceWhite,
  surfaceVariant = ObsidianCard,
  onSurfaceVariant = MistGray,
  outline = SlateBorder,
  outlineVariant = CyanBorder,
  error = CrimsonStop,
  onError = IceWhite,
  errorContainer = CrimsonContainer,
  onErrorContainer = IceWhite,
)

private val JarvisShapes = Shapes(
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(16.dp),
  large = RoundedCornerShape(24.dp),
  extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun JarvisTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = JarvisColorScheme,
    typography = JarvisTypography,
    shapes = JarvisShapes,
    content = content,
  )
}
