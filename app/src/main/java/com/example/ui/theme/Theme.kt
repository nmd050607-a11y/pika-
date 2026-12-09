package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

/**
 * Centralized colors and sizing tokens for both the 3D Clay main screen
 * and the dark HUD Settings/Diagnostics screens.
 */
object Theme {
  // Settings / HUD Dark Palette
  val hudBg = VoidBlack
  val hudSurface = ObsidianSurface
  val hudCard = ObsidianCard
  val hudElevated = ObsidianElevated
  val hudCyan = ArcCyan
  val hudCyanSoft = ArcCyanSoft
  val hudBlue = ArcBlue
  val hudEmerald = LiveEmerald
  val hudAmber = AmberPulse
  val hudError = CrimsonStop
  val hudErrorBg = CrimsonContainer
  val hudTextPrimary = IceWhite
  val hudTextSlate = MistGray
  val hudBorder = SlateBorder

  // Main Screen 3D Clay Palette
  val clayBgTop = ClayBgTop
  val clayBgBottom = ClayBgBottom
  val clayBlobPink = ClayBlobPink
  val clayBlobBlue = ClayBlobBlue
  val clayBlobPurple = ClayBlobPurple
  val clayTextPrimary = ClayTextPrimary
  val clayTextSecondary = ClayTextSecondary
  val clayWhite = ClaySurfaceWhite
  val clayElevated = ClaySurfaceElevated
  val clayUserBubble = ClayUserBubbleBlue
  val clayHighlight = ClayHighlightWhite
  val clayShadow = ClayShadowDark

  // Orb 3+ distinct pastel clay states
  val orbCyan = ClayOrbCyan
  val orbBlue = ClayOrbBlue
  val orbListenTop = ClayOrbListenTop
  val orbListenBottom = ClayOrbListenBottom
  val orbThinkTop = ClayOrbThinkTop
  val orbThinkBottom = ClayOrbThinkBottom
  val orbMutedTop = ClayOrbMutedTop
  val orbMutedBottom = ClayOrbMutedBottom
  val orbErrorTop = ClayOrbErrorTop
  val orbErrorBottom = ClayOrbErrorBottom
  val orbCheerTop = ClayOrbCheerTop
  val orbCheerBottom = ClayOrbCheerBottom
  val orbWarmTop = ClayOrbWarmTop
  val orbWarmBottom = ClayOrbWarmBottom
  val orbPlayfulTop = ClayOrbPlayfulTop
  val orbPlayfulBottom = ClayOrbPlayfulBottom
  val orbCalmTop = ClayOrbCalmTop
  val orbCalmBottom = ClayOrbCalmBottom

  // Tool Chips
  val chipRunningBg = ClayChipYellow
  val chipRunningInk = ClayChipYellowInk
  val chipSuccessBg = ClayChipGreen
  val chipSuccessInk = ClayChipGreenInk
  val chipFailedBg = ClayChipRed
  val chipFailedInk = ClayChipRedInk

  // Centralized Sizes & Radii
  val clayCorner = 28.dp
  val clayCardCorner = 30.dp
  val clayChipCorner = 24.dp
  val clayDepthDefault = 9.dp
  val clayDepthCard = 11.dp
  val clayDepthPressed = 5.dp

  val hudCardCorner = 20.dp
  val hudInputCorner = 16.dp
  val hudChipCorner = 12.dp

  val headerButtonSize = 48.dp
  val dockSmallButtonSize = 56.dp
  val dockPrimaryButtonSize = 72.dp
  val orbWidthFraction = 0.60f
}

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
  small = RoundedCornerShape(12.dp),
  medium = RoundedCornerShape(20.dp),
  large = RoundedCornerShape(28.dp),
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
