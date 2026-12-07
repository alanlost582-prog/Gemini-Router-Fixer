package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.MetroAccent

@Immutable
data class MetroExtendedColors(
  val modifiableBg: Color,
  val modifiableOnBg: Color,
  val modifiableAccent: Color,
  val permanentBg: Color,
  val permanentOnBg: Color,
  val permanentAccent: Color,
  val healthyAccent: Color,
  val tileBorder: Color,
  val strongBorder: Color,
  val isDarkHighContrast: Boolean,
)

val LocalMetroColors =
  staticCompositionLocalOf {
    MetroExtendedColors(
      modifiableBg = MetroAmber,
      modifiableOnBg = MetroBlack,
      modifiableAccent = MetroAmber,
      permanentBg = MetroCrimson,
      permanentOnBg = MetroWhite,
      permanentAccent = MetroCrimsonBright,
      healthyAccent = MetroEmeraldBright,
      tileBorder = MetroBorderDark,
      strongBorder = MetroWhite,
      isDarkHighContrast = true,
    )
  }

// Strictly square 0.dp Metro corners across all Material 3 components
val MetroShapes =
  Shapes(
    extraSmall = RoundedCornerShape(0.dp),
    small = RoundedCornerShape(0.dp),
    medium = RoundedCornerShape(0.dp),
    large = RoundedCornerShape(0.dp),
    extraLarge = RoundedCornerShape(0.dp),
  )

@Composable
fun MetroRouterTheme(
  darkHighContrast: Boolean = true,
  accent: MetroAccent = MetroAccent.COBALT,
  content: @Composable () -> Unit,
) {
  val accentColor = Color(accent.hex)
  val onAccent = if (accent == MetroAccent.AMBER) MetroBlack else MetroWhite

  val colorScheme =
    if (darkHighContrast) {
      darkColorScheme(
        primary = accentColor,
        onPrimary = onAccent,
        primaryContainer = MetroTileDark,
        onPrimaryContainer = MetroWhite,
        secondary = MetroCyan,
        onSecondary = MetroBlack,
        background = MetroBlack,
        onBackground = MetroWhite,
        surface = MetroCharcoal,
        onSurface = MetroWhite,
        surfaceVariant = MetroTileDark,
        onSurfaceVariant = MetroTextMutedDark,
        outline = MetroBorderDark,
        outlineVariant = MetroWhite,
        error = MetroCrimsonBright,
        onError = MetroWhite,
      )
    } else {
      lightColorScheme(
        primary = accentColor,
        onPrimary = onAccent,
        primaryContainer = MetroTileLight,
        onPrimaryContainer = MetroBlack,
        secondary = MetroCobalt,
        onSecondary = MetroWhite,
        background = MetroWhite,
        onBackground = MetroBlack,
        surface = MetroOffWhite,
        onSurface = MetroBlack,
        surfaceVariant = MetroTileLight,
        onSurfaceVariant = MetroTextMutedLight,
        outline = MetroBorderLight,
        outlineVariant = MetroBlack,
        error = MetroCrimsonDarkContrast,
        onError = MetroWhite,
      )
    }

  val extended =
    if (darkHighContrast) {
      MetroExtendedColors(
        modifiableBg = MetroAmber,
        modifiableOnBg = MetroBlack,
        modifiableAccent = MetroAmber,
        permanentBg = MetroCrimson,
        permanentOnBg = MetroWhite,
        permanentAccent = MetroCrimsonBright,
        healthyAccent = MetroEmeraldBright,
        tileBorder = MetroBorderDark,
        strongBorder = MetroWhite,
        isDarkHighContrast = true,
      )
    } else {
      MetroExtendedColors(
        modifiableBg = MetroAmber,
        modifiableOnBg = MetroBlack,
        modifiableAccent = MetroAmberDarkContrast,
        permanentBg = MetroCrimsonDarkContrast,
        permanentOnBg = MetroWhite,
        permanentAccent = MetroCrimsonDarkContrast,
        healthyAccent = MetroEmerald,
        tileBorder = MetroBorderLight,
        strongBorder = MetroBlack,
        isDarkHighContrast = false,
      )
    }

  CompositionLocalProvider(LocalMetroColors provides extended) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = MetroTypography,
      shapes = MetroShapes,
      content = content,
    )
  }
}
