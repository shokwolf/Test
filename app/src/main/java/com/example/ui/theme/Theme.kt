package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class CalcAccentPalette(
  val accent: Color,
  val accentHighlight: Color,
  val accentDeep: Color,
  val accentTint: Color,
  val accentGlow: Color,
  val filigree: Color,
  val ingotTop: Color,
  val ingotMid: Color,
  val ingotBot: Color,
  val ingotInk: Color,
  val background: Color,
  val surface: Color,
  val elevated: Color,
  val cardInner: Color,
  val border: Color,
  val borderSoft: Color,
  val textPrimary: Color,
  val textMuted: Color,
  val bgHex: String,
  val surfaceHex: String,
)

private val GoldPalette = CalcAccentPalette(
  accent = GoldAccent,
  accentHighlight = GoldHighlight,
  accentDeep = GoldDeep,
  accentTint = Color(0x30EEC152),
  accentGlow = Color(0x88EEC152),
  filigree = Color(0x66FFE89B),
  ingotTop = GoldIngotTop,
  ingotMid = GoldIngotMid,
  ingotBot = GoldIngotBot,
  ingotInk = GoldInk,
  background = NavyGoldDeep,
  surface = NavyGoldSurface,
  elevated = NavyGoldElevated,
  cardInner = NavyGoldCardInner,
  border = NavyGoldBorder,
  borderSoft = NavyGoldBorderSoft,
  textPrimary = IvoryText,
  textMuted = NavyGoldMuted,
  bgHex = "#061227",
  surfaceHex = "#091833",
)

private val SilverPalette = CalcAccentPalette(
  accent = SilverAccent,
  accentHighlight = SilverHighlight,
  accentDeep = SilverDeep,
  accentTint = Color(0x2CD5E2EE),
  accentGlow = Color(0x7ED5E2EE),
  filigree = Color(0x66F5FAFF),
  ingotTop = SilverIngotTop,
  ingotMid = SilverIngotMid,
  ingotBot = SilverIngotBot,
  ingotInk = SilverInk,
  background = NavySilverDeep,
  surface = NavySilverSurface,
  elevated = NavySilverElevated,
  cardInner = NavySilverCardInner,
  border = NavySilverBorder,
  borderSoft = NavySilverBorderSoft,
  textPrimary = PlatinumText,
  textMuted = NavySilverMuted,
  bgHex = "#061329",
  surfaceHex = "#081935",
)

val LocalCalcPalette = staticCompositionLocalOf { GoldPalette }

private val AppShapes = Shapes(
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(14.dp),
  large = RoundedCornerShape(18.dp),
  extraLarge = RoundedCornerShape(24.dp),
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
