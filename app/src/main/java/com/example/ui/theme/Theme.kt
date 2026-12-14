package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
  primary = EmeraldPrimary,
  onPrimary = OnEmeraldPrimary,
  primaryContainer = EmeraldContainer,
  onPrimaryContainer = OnEmeraldContainer,
  secondary = CyanSecondary,
  onSecondary = OnCyanSecondary,
  secondaryContainer = CyanContainer,
  onSecondaryContainer = OnCyanContainer,
  tertiary = AmberTertiary,
  onTertiary = OnAmberTertiary,
  tertiaryContainer = AmberContainer,
  onTertiaryContainer = OnAmberContainer,
  background = ObsidianBackground,
  onBackground = OnObsidianText,
  surface = ObsidianSurface,
  onSurface = OnObsidianText,
  surfaceVariant = ObsidianSurfaceVariant,
  onSurfaceVariant = OnObsidianMuted,
  surfaceContainerHigh = ObsidianSurfaceHigh,
  outline = ObsidianOutline,
  error = CrimsonError,
  errorContainer = CrimsonContainer,
)

private val LightColorScheme = lightColorScheme(
  primary = LightPrimary,
  onPrimary = LightSurface,
  primaryContainer = ColorBox.EmeraldTint,
  onPrimaryContainer = ColorBox.EmeraldDeep,
  secondary = LightSecondary,
  onSecondary = LightSurface,
  tertiary = LightTertiary,
  onTertiary = LightSurface,
  background = LightBackground,
  onBackground = LightOnText,
  surface = LightSurface,
  onSurface = LightOnText,
  surfaceVariant = LightSurfaceVariant,
  onSurfaceVariant = LightOnMuted,
)

private object ColorBox {
  val EmeraldTint = androidx.compose.ui.graphics.Color(0xFFD1FAE5)
  val EmeraldDeep = androidx.compose.ui.graphics.Color(0xFF064E3B)
}

val VoxelShapes = Shapes(
  small = RoundedCornerShape(8.dp),
  medium = RoundedCornerShape(12.dp),
  large = RoundedCornerShape(18.dp),
)

@Composable
fun VoxelForgeTheme(
  darkTheme: Boolean = true,
  dynamicColor: Boolean = false,
  content: @Composable () -> Unit,
) {
  val colorScheme = when {
    dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
      val context = LocalContext.current
      if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    }
    darkTheme -> DarkColorScheme
    else -> LightColorScheme
  }

  MaterialTheme(
    colorScheme = colorScheme,
    typography = Typography,
    shapes = VoxelShapes,
    content = content,
  )
}
