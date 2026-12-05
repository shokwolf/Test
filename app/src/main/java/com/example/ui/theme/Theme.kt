package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

@Immutable
data class CalcAccentPalette(
  val accent: Color,
  val accentHighlight: Color,
  val accentDeep: Color,
  val accentTint: Color,
  val accentGlow: Color,
  val ingotTop: Color,
  val ingotMid: Color,
  val ingotBot: Color,
  val ingotInk: Color,
  val background: Color = EmeraldDeep,
  val surface: Color = EmeraldSurface,
  val cardInner: Color = EmeraldCardInner,
  val border: Color = EmeraldBorder,
  val textPrimary: Color = IvoryText,
  val textMuted: Color = MutedSage,
  val openLine: Color = ChartOpenLine,
  val closeLine: Color = ChartCloseLine,
)

private val GoldPalette = CalcAccentPalette(
  accent = GoldAccent,
  accentHighlight = GoldHighlight,
  accentDeep = GoldDeep,
  accentTint = Color(0x29E4B84D),
  accentGlow = Color(0x6BE4B84D),
  ingotTop = GoldIngotTop,
  ingotMid = GoldIngotMid,
  ingotBot = GoldIngotBot,
  ingotInk = GoldInk,
)

private val SilverPalette = CalcAccentPalette(
  accent = SilverAccent,
  accentHighlight = SilverHighlight,
  accentDeep = SilverDeep,
  accentTint = Color(0x26CFD8DC),
  accentGlow = Color(0x61CFD8DC),
  ingotTop = SilverIngotTop,
  ingotMid = SilverIngotMid,
  ingotBot = SilverIngotBot,
  ingotInk = SilverInk,
)

val LocalCalcPalette = staticCompositionLocalOf { GoldPalette }

private val AppShapes = Shapes(
  small = RoundedCornerShape(8.dp),
  medium = RoundedCornerShape(12.dp),
  large = RoundedCornerShape(16.dp),
  extraLarge = RoundedCornerShape(22.dp),
)

@Composable
fun GoldSilverTheme(
  isSilver: Boolean = false,
  content: @Composable () -> Unit,
) {
  val palette = if (isSilver) SilverPalette else GoldPalette
  val colorScheme = darkColorScheme(
    primary = palette.accent,
    onPrimary = palette.ingotInk,
    primaryContainer = palette.accentTint,
    onPrimaryContainer = palette.accentHighlight,
    secondary = palette.border,
    onSecondary = palette.textPrimary,
    background = palette.background,
    onBackground = palette.textPrimary,
    surface = palette.surface,
    onSurface = palette.textPrimary,
    surfaceVariant = palette.cardInner,
    onSurfaceVariant = palette.textMuted,
    outline = palette.border,
    error = TrendDown,
    onError = Color.Black,
  )

  CompositionLocalProvider(LocalCalcPalette provides palette) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = AppTypography,
      shapes = AppShapes,
      content = content,
    )
  }
}
