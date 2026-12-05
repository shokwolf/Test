package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.MarketTimeUtils
import com.example.model.FxSource
import com.example.model.GramTableRow
import com.example.model.MakingCurrency
import com.example.model.MakingType
import com.example.model.MetalState
import com.example.model.MetalType
import com.example.model.PieceBreakdownUi
import com.example.model.ReverseBudgetResult
import com.example.model.SavedValuationItem
import com.example.model.WeightChipSpec
import com.example.model.WeightUnit
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.LocalCalcPalette
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.SplashNavy
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.TrendDown
import com.example.ui.theme.TrendUp
import com.example.ui.theme.TrendUpBg

@Composable
fun IngotOunceInputCard(
  metal: MetalType,
  ozInput: String,
  fxRate: Double? = null,
  autoSync: Boolean,
  isOnline: Boolean,
  pollSec: Int,
  onOzChange: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  val parsedOz = MarketTimeUtils.parsePositive(ozInput)
  val validFx = fxRate?.takeIf { it.isFinite() && it > 0.0 }
  val ozIqdText = if (parsedOz != null && validFx != null) {
    "${MarketTimeUtils.formatNumber(parsedOz * validFx, 0)} د.ع"
  } else null
  val stampText = if (metal == MetalType.GOLD) "AU 999.9 FINE GOLD" else "AG 999.9 FINE SILVER"
  val badgeText = when {
    !isOnline && ozInput.isNotBlank() -> "من الكاش"
    autoSync -> "مباشر (${pollSec}ث)"
    else -> "وضع يدوي"
  }

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = metal.ozLabel,
        style = MaterialTheme.typography.bodyMedium,
        color = palette.textMuted,
      )
      Box(
        modifier = Modifier
          .clip(RoundedCornerShape(999.dp))
          .background(if (!isOnline && ozInput.isNotBlank()) StatusWarning.copy(alpha = 0.16f) else palette.accentTint)
          .padding(horizontal = 10.dp, vertical = 3.dp),
      ) {
        Text(
          text = badgeText,
          style = MaterialTheme.typography.labelSmall,
          color = if (!isOnline && ozInput.isNotBlank()) StatusWarning else palette.accent,
        )
      }
    }

    // Minted Metallic Bullion Ingot Card
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
      val ingotShape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 76.dp)
          .shadow(16.dp, ingotShape, ambientColor = palette.accentGlow, spotColor = palette.accentGlow)
          .clip(ingotShape)
          .background(Brush.verticalGradient(listOf(palette.ingotTop, palette.ingotMid, palette.ingotBot)))
          .background(
            Brush.linearGradient(
              colors = listOf(Color.White.copy(alpha = 0.28f), Color.Transparent, Color.White.copy(alpha = 0.12f)),
              start = Offset(0f, 0f),
              end = Offset(900f, 300f),
            ),
          )
          .border(1.2.dp, Color.White.copy(alpha = 0.52f), ingotShape),
      ) {
        Column(modifier = Modifier.fillMaxWidth()) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(start = 12.dp, end = 12.dp, top = 5.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = stampText,
              style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = MonoFontFamily,
                fontSize = 9.sp,
                letterSpacing = 1.sp,
              ),
              color = palette.ingotInk.copy(alpha = 0.55f),
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "1 TROY OZ",
              style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = MonoFontFamily,
                fontSize = 9.sp,
                letterSpacing = 0.8.sp,
              ),
              color = palette.ingotInk.copy(alpha = 0.5f),
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier = Modifier
                .width(56.dp)
                .heightIn(min = 52.dp)
                .border(0.5.dp, Color.Black.copy(alpha = 0.12f)),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = "$",
                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = MonoFontFamily),
                color = palette.ingotInk,
                fontWeight = FontWeight.Bold,
              )
            }
            BasicTextField(
              value = ozInput,
              onValueChange = onOzChange,
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              textStyle = MaterialTheme.typography.displaySmall.copy(
                fontFamily = MonoFontFamily,
                fontSize = 29.sp,
                color = palette.ingotInk,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.End,
              ),
              cursorBrush = SolidColor(palette.ingotInk),
              modifier = Modifier
                .weight(1f)
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .testTag("oz_price_input"),
              decorationBox = { inner ->
                if (ozInput.isEmpty()) {
                  Text(
                    text = "0.00",
                    style = MaterialTheme.typography.displaySmall.copy(
                      fontFamily = MonoFontFamily,
                      fontSize = 29.sp,
                      color = palette.ingotInk.copy(alpha = 0.35f),
                      textAlign = TextAlign.End,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                  )
                }
                inner()
              },
            )
          }

          Row(
            modifier = Modifier
              .fillMaxWidth()
              .background(Color.Black.copy(alpha = 0.14f))
              .padding(horizontal = 12.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = ozIqdText ?: "أدخل سعر الصرف للعرض بالدينار",
              style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
              color = palette.ingotInk.copy(alpha = if (ozIqdText != null) 0.92f else 0.55f),
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "الأونصة بالدينار",
              style = MaterialTheme.typography.labelSmall,
              color = palette.ingotInk.copy(alpha = 0.72f),
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExchangeRateCard(
  fxInput: String,
  fxSource: FxSource,
  fxAuto: Boolean,
  fxRateParsed: Double?,
  fxApiRate: String = "",
  onFxSourceChange: (FxSource) -> Unit,
  onToggleFxAuto: () -> Unit,
  onFxInputChange: (String) -> Unit,
  onAdjustFxBy: (Double) -> Unit,
  onApplyQuickFxPreset: (String, FxSource) -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  val haptics = LocalHapticFeedback.current
  var dropdownExpanded by remember { mutableStateOf(false) }

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "سعر صرف الدولار بالدينار العراقي (مشترك)",
        style = MaterialTheme.typography.bodySmall,
        color = palette.textMuted,
      )
      Box(
        modifier = Modifier
          .clip(RoundedCornerShape(999.dp))
          .background(palette.accentTint)
          .padding(horizontal = 9.dp, vertical = 2.dp),
      ) {
        Text(
          text = fxSource.badge,
          style = MaterialTheme.typography.labelSmall,
          color = palette.accent,
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(modifier = Modifier.weight(1f)) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surface)
            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
            .clickable { dropdownExpanded = true }
            .testTag("fx_source_dropdown")
            .padding(horizontal = 12.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = fxSource.title,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textPrimary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
          )
          Icon(imageVector = Icons.Default.ArrowDropDown, contentDescription = "مصدر سعر الصرف", tint = palette.textMuted)
        }
        DropdownMenu(
          expanded = dropdownExpanded,
          onDismissRequest = { dropdownExpanded = false },
          modifier = Modifier.background(palette.surface),
        ) {
          FxSource.entries.forEach { src ->
            DropdownMenuItem(
              text = { Text(text = src.title, color = palette.textPrimary) },
              onClick = {
                dropdownExpanded = false
                onFxSourceChange(src)
              },
            )
          }
        }
      }

      Box(
        modifier = Modifier
          .heightIn(min = 48.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(if (fxAuto) TrendUpBg else palette.border.copy(alpha = 0.45f))
          .border(1.dp, if (fxAuto) TrendUp else palette.border, RoundedCornerShape(10.dp))
          .clickable {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onToggleFxAuto()
          }
          .testTag("fx_auto_toggle_button")
          .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = if (fxAuto) "صرف تلقائي" else "صرف يدوي",
          style = MaterialTheme.typography.labelMedium,
          color = if (fxAuto) TrendUp else palette.textPrimary,
        )
      }
    }

    // FX Input field
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 50.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(palette.surface)
          .border(1.dp, palette.border, RoundedCornerShape(12.dp)),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier = Modifier
            .width(56.dp)
            .heightIn(min = 50.dp)
            .border(0.5.dp, palette.border),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = "د.ع",
            style = MaterialTheme.typography.titleSmall,
            color = palette.accent,
            fontWeight = FontWeight.Bold,
          )
        }
        BasicTextField(
          value = fxInput,
          onValueChange = onFxInputChange,
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          textStyle = MaterialTheme.typography.titleMedium.copy(
            fontFamily = MonoFontFamily,
            fontSize = 19.sp,
            color = palette.textPrimary,
            textAlign = TextAlign.End,
          ),
          cursorBrush = SolidColor(palette.accent),
          modifier = Modifier
            .weight(1f)
            .padding(horizontal = 12.dp, vertical = 11.dp)
            .testTag("fx_rate_input"),
          decorationBox = { inner ->
            if (fxInput.isEmpty()) {
              Text(
                text = "1671",
                style = MaterialTheme.typography.titleMedium.copy(
                  fontFamily = MonoFontFamily,
                  color = palette.textMuted.copy(alpha = 0.5f),
                  textAlign = TextAlign.End,
                ),
                modifier = Modifier.fillMaxWidth(),
              )
            }
            inner()
          },
        )
      }
    }

    // Quick Iraqi Market FX Steppers & Presets
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      FxQuickPill(label = "-10", onClick = {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onAdjustFxBy(-10.0)
      }, tag = "fx_step_minus10")
      FxQuickPill(label = "1510 (رسمي)", active = fxInput == "1510", onClick = {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onApplyQuickFxPreset("1510", FxSource.OFFICIAL)
      }, tag = "fx_preset_official")
      FxQuickPill(label = "1671 (سوق)", active = fxInput == "1671", onClick = {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onApplyQuickFxPreset("1671", FxSource.MARKET)
      }, tag = "fx_preset_market")
      FxQuickPill(label = "+10", onClick = {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onAdjustFxBy(10.0)
      }, tag = "fx_step_plus10")
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = fxSource.note,
          style = MaterialTheme.typography.labelSmall,
          color = palette.textMuted,
        )
        if (fxSource == FxSource.FX_API) {
          Text(
            text = if (fxApiRate.isNotBlank()) "آخر مؤشر عالمي مجلوب: $fxApiRate د.ع" else "جارٍ جلب مؤشر USD/IQD العالمي...",
            style = MaterialTheme.typography.labelSmall,
            color = palette.accent,
          )
        }
      }
      Spacer(Modifier.width(8.dp))
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Text(
          text = if (fxRateParsed != null) "100$ = ${MarketTimeUtils.formatNumber(fxRateParsed * 100.0, 0)} د.ع" else "100$ = —",
          style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
          color = palette.accentHighlight,
        )
      }
    }
  }
}

@Composable
private fun FxQuickPill(
  label: String,
  active: Boolean = false,
  tag: String,
  onClick: () -> Unit,
) {
  val palette = LocalCalcPalette.current
  Box(
    modifier = Modifier
      .heightIn(min = 48.dp)
      .clip(RoundedCornerShape(999.dp))
      .background(if (active) palette.accentTint else palette.surface)
      .border(1.dp, if (active) palette.accent else palette.border, RoundedCornerShape(999.dp))
      .clickable(onClick = onClick)
      .testTag(tag)
      .padding(horizontal = 12.dp, vertical = 8.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = if (active) palette.accentHighlight else palette.textMuted,
      fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
    )
  }
}

@Composable
fun GoldSilverRatioCard(
  ratio: Double,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  Column(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(12.dp))
      .background(palette.surface)
      .border(1.dp, palette.border, RoundedCornerShape(12.dp))
      .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "نسبة الذهب إلى الفضة (Gold/Silver Ratio)",
        style = MaterialTheme.typography.bodySmall,
        color = palette.textMuted,
      )
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Text(
          text = "1 : ${MarketTimeUtils.formatNumber(ratio, 1)}",
          style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
          color = palette.accentHighlight,
        )
      }
    }
    HorizontalDivider(color = palette.border.copy(alpha = 0.7f))
    Text(
      text = "تعني أن أونصة ذهب واحدة تعادل قيمة ${MarketTimeUtils.formatNumber(ratio, 1)} أونصة فضة تقريباً (سعر الذهب ÷ سعر الفضة)، وتُستخدم لمقارنة قوة تسعير المعدنين.",
      style = MaterialTheme.typography.bodySmall,
      color = palette.textMuted,
    )
  }
}

@Composable
fun GramRatesTableCard(
  metal: MetalType,
  selectedGradeVal: String,
  rows: List<GramTableRow>,
  hasFx: Boolean,
  onSelectGrade: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  val haptics = LocalHapticFeedback.current
  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Text(
      text = metal.tableTitle,
      style = MaterialTheme.typography.headlineSmall,
      color = palette.textPrimary,
    )
    Text(
      text = "${metal.tableHint} اضغط على أي عيار لاختياره في الحاسبة.",
      style = MaterialTheme.typography.bodySmall,
      color = palette.textMuted,
    )

    Column(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .background(palette.surface.copy(alpha = 0.82f))
        .border(1.dp, palette.border, RoundedCornerShape(14.dp))
        .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(text = metal.gradeColumnLabel, style = MaterialTheme.typography.labelSmall, color = palette.textMuted, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        Text(text = "النقاء", style = MaterialTheme.typography.labelSmall, color = palette.textMuted, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        Text(text = "دولار للغرام", style = MaterialTheme.typography.labelSmall, color = palette.textMuted, textAlign = TextAlign.Center, modifier = Modifier.weight(1.2f))
        if (hasFx) {
          Text(text = "دينار للغرام", style = MaterialTheme.typography.labelSmall, color = palette.textMuted, textAlign = TextAlign.Center, modifier = Modifier.weight(1.3f))
        }
      }
      HorizontalDivider(color = palette.accent, thickness = 1.dp)

      rows.forEach { row ->
        val isHot = row.grade.isHot
        val isSelected = row.grade.value == selectedGradeVal
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (isSelected) palette.accentTint.copy(alpha = 0.45f) else Color.Transparent)
            .clickable {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onSelectGrade(row.grade.value)
            }
            .padding(vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Box(
              modifier = Modifier
                .clip(RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp, bottomStart = 14.dp, bottomEnd = 14.dp))
                .background(if (isHot || isSelected) palette.accent else Color.Transparent)
                .border(1.dp, palette.accent, RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp, bottomStart = 14.dp, bottomEnd = 14.dp))
                .padding(horizontal = 7.dp, vertical = 3.dp),
            ) {
              Text(
                text = row.grade.label,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                color = if (isHot || isSelected) palette.ingotInk else palette.accent,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
              )
            }
          }

          CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text(
              text = row.purityPctText,
              style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
              color = palette.textPrimary,
              fontWeight = if (isHot || isSelected) FontWeight.Bold else FontWeight.Normal,
              textAlign = TextAlign.Center,
              modifier = Modifier.weight(1f),
            )

            Column(
              modifier = Modifier.weight(1.2f),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Text(
                text = row.usdPerGramText,
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                color = palette.textPrimary,
                fontWeight = if (isHot || isSelected) FontWeight.Bold else FontWeight.Normal,
              )
              row.usdDeltaText?.let { dt ->
                Text(
                  text = dt,
                  style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 10.sp),
                  color = when {
                    row.usdDeltaSign > 0 -> TrendUp
                    row.usdDeltaSign < 0 -> TrendDown
                    else -> palette.textMuted
                  },
                )
              }
            }

            if (hasFx) {
              Column(
                modifier = Modifier.weight(1.3f),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Text(
                  text = row.iqdPerGramText,
                  style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                  color = palette.textPrimary,
                  fontWeight = if (isHot || isSelected) FontWeight.Bold else FontWeight.Normal,
                )
                row.iqdDeltaText?.let { dt ->
                  Text(
                    text = dt,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 10.sp),
                    color = when {
                      row.iqdDeltaSign > 0 -> TrendUp
                      row.iqdDeltaSign < 0 -> TrendDown
                      else -> palette.textMuted
                    },
                  )
                }
              }
            }
          }
        }
        HorizontalDivider(color = palette.border.copy(alpha = 0.7f))
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PieceCalculatorCard(
  metal: MetalType,
  metalState: MetalState,
  breakdown: PieceBreakdownUi,
  copiedFeedback: Boolean,
  savedFeedback: Boolean,
  onGradeChange: (String) -> Unit,
  onWeightChange: (String) -> Unit,
  onWeightUnitChange: (WeightUnit) -> Unit,
  onApplyChip: (WeightChipSpec) -> Unit,
  onMakingFeeChange: (String) -> Unit,
  onMakingTypeChange: (MakingType) -> Unit,
  onMakingCurrencyChange: (MakingCurrency) -> Unit,
  onTaxChange: (String) -> Unit,
  onCopyInvoice: () -> Unit,
  onShareInvoice: () -> Unit,
  onSaveValuation: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  val haptics = LocalHapticFeedback.current
  var gradeMenu by remember { mutableStateOf(false) }
  var unitMenu by remember { mutableStateOf(false) }
  var mkTypeMenu by remember { mutableStateOf(false) }
  var mkCurrMenu by remember { mutableStateOf(false) }

  val selectedGrade = metal.grades.find { it.value == metalState.gradeVal } ?: metal.grades.first()

  Column(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 8.dp, bottomEnd = 8.dp))
      .background(palette.surface.copy(alpha = 0.65f))
      .border(1.2.dp, palette.accent, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 8.dp, bottomEnd = 8.dp))
      .padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(
      text = metal.pieceTitle,
      style = MaterialTheme.typography.headlineSmall,
      color = palette.textPrimary,
    )

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = metal.gradeLabel, style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
        Box {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .clip(RoundedCornerShape(12.dp))
              .background(palette.surface)
              .border(1.dp, palette.border, RoundedCornerShape(12.dp))
              .clickable { gradeMenu = true }
              .testTag("piece_grade_dropdown")
              .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(text = selectedGrade.optionLabel, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
            Icon(imageVector = Icons.Default.ArrowDropDown, contentDescription = "اختيار العيار", tint = palette.textMuted)
          }
          DropdownMenu(
            expanded = gradeMenu,
            onDismissRequest = { gradeMenu = false },
            modifier = Modifier.background(palette.surface),
          ) {
            metal.grades.forEach { g ->
              DropdownMenuItem(
                text = { Text(text = g.optionLabel, color = palette.textPrimary) },
                onClick = {
                  gradeMenu = false
                  onGradeChange(g.value)
                },
              )
            }
          }
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = "الوزن والوحدة", style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 50.dp)
              .clip(RoundedCornerShape(12.dp))
              .background(palette.surface)
              .border(1.dp, palette.border, RoundedCornerShape(12.dp)),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box {
              Row(
                modifier = Modifier
                  .heightIn(min = 50.dp)
                  .background(palette.border.copy(alpha = 0.5f))
                  .clickable { unitMenu = true }
                  .testTag("weight_unit_dropdown")
                  .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = metalState.weightUnit.fullLabel,
                  style = MaterialTheme.typography.labelMedium,
                  color = palette.accent,
                )
                Icon(imageVector = Icons.Default.ArrowDropDown, contentDescription = "وحدة الوزن", tint = palette.accent)
              }
              DropdownMenu(
                expanded = unitMenu,
                onDismissRequest = { unitMenu = false },
                modifier = Modifier.background(palette.surface),
              ) {
                WeightUnit.entries.forEach { u ->
                  DropdownMenuItem(
                    text = { Text(text = u.fullLabel, color = palette.textPrimary) },
                    onClick = {
                      unitMenu = false
                      onWeightUnitChange(u)
                    },
                  )
                }
              }
            }
            BasicTextField(
              value = metalState.wtInput,
              onValueChange = onWeightChange,
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              textStyle = MaterialTheme.typography.titleMedium.copy(
                fontFamily = MonoFontFamily,
                fontSize = 19.sp,
                color = palette.textPrimary,
                textAlign = TextAlign.End,
              ),
              cursorBrush = SolidColor(palette.accent),
              modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp, vertical = 11.dp)
                .testTag("piece_weight_input"),
              decorationBox = { inner ->
                if (metalState.wtInput.isEmpty()) {
                  Text(
                    text = "0",
                    style = MaterialTheme.typography.titleMedium.copy(
                      fontFamily = MonoFontFamily,
                      color = palette.textMuted.copy(alpha = 0.45f),
                      textAlign = TextAlign.End,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                  )
                }
                inner()
              },
            )
          }
        }
      }
    }

    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      metal.chips.forEachIndexed { idx, chip ->
        Box(
          modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(palette.surface)
            .border(1.dp, palette.border, RoundedCornerShape(999.dp))
            .clickable {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onApplyChip(chip)
            }
            .testTag("weight_chip_$idx")
            .padding(horizontal = 12.dp, vertical = 10.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = chip.label,
            style = MaterialTheme.typography.labelMedium,
            color = palette.textMuted,
          )
        }
      }
    }

    HorizontalDivider(color = palette.border)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = "أجور المصنعية / الصياغة", style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Box(modifier = Modifier.weight(0.95f)) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(palette.surface)
                .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                .clickable { mkTypeMenu = true }
                .testTag("making_type_dropdown")
                .padding(horizontal = 10.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(text = metalState.makingType.label, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
              Icon(imageVector = Icons.Default.ArrowDropDown, contentDescription = "نوع المصنعية", tint = palette.textMuted)
            }
            DropdownMenu(
              expanded = mkTypeMenu,
              onDismissRequest = { mkTypeMenu = false },
              modifier = Modifier.background(palette.surface),
            ) {
              MakingType.entries.forEach { mt ->
                DropdownMenuItem(
                  text = { Text(text = mt.label, color = palette.textPrimary) },
                  onClick = {
                    mkTypeMenu = false
                    onMakingTypeChange(mt)
                  },
                )
              }
            }
          }

          CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
              modifier = Modifier
                .weight(1.35f)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(palette.surface)
                .border(1.dp, palette.border, RoundedCornerShape(12.dp)),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box {
                Row(
                  modifier = Modifier
                    .heightIn(min = 48.dp)
                    .background(palette.border.copy(alpha = 0.45f))
                    .clickable { mkCurrMenu = true }
                    .testTag("making_currency_dropdown")
                    .padding(horizontal = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(text = metalState.makingCurrency.symbol, style = MaterialTheme.typography.labelLarge, color = palette.accent)
                  Icon(imageVector = Icons.Default.ArrowDropDown, contentDescription = "عملة المصنعية", tint = palette.accent)
                }
                DropdownMenu(
                  expanded = mkCurrMenu,
                  onDismissRequest = { mkCurrMenu = false },
                  modifier = Modifier.background(palette.surface),
                ) {
                  MakingCurrency.entries.forEach { mc ->
                    DropdownMenuItem(
                      text = { Text(text = mc.symbol, color = palette.textPrimary) },
                      onClick = {
                        mkCurrMenu = false
                        onMakingCurrencyChange(mc)
                      },
                    )
                  }
                }
              }
              BasicTextField(
                value = metalState.makingFeeInput,
                onValueChange = onMakingFeeChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                textStyle = MaterialTheme.typography.titleMedium.copy(
                  fontFamily = MonoFontFamily,
                  color = palette.textPrimary,
                  textAlign = TextAlign.End,
                ),
                cursorBrush = SolidColor(palette.accent),
                modifier = Modifier
                  .weight(1f)
                  .padding(horizontal = 10.dp, vertical = 10.dp)
                  .testTag("making_fee_input"),
                decorationBox = { inner ->
                  if (metalState.makingFeeInput.isEmpty()) {
                    Text(
                      text = "0",
                      style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = MonoFontFamily,
                        color = palette.textMuted.copy(alpha = 0.45f),
                        textAlign = TextAlign.End,
                      ),
                      modifier = Modifier.fillMaxWidth(),
                    )
                  }
                  inner()
                },
              )
            }
          }
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = "الضريبة (%)", style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .clip(RoundedCornerShape(12.dp))
              .background(palette.surface)
              .border(1.dp, palette.border, RoundedCornerShape(12.dp)),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier = Modifier
                .width(52.dp)
                .heightIn(min = 48.dp)
                .border(0.5.dp, palette.border),
              contentAlignment = Alignment.Center,
            ) {
              Text(text = "%", style = MaterialTheme.typography.titleMedium, color = palette.accent)
            }
            BasicTextField(
              value = metalState.taxInput,
              onValueChange = onTaxChange,
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              textStyle = MaterialTheme.typography.titleMedium.copy(
                fontFamily = MonoFontFamily,
                color = palette.textPrimary,
                textAlign = TextAlign.End,
              ),
              cursorBrush = SolidColor(palette.accent),
              modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag("tax_percent_input"),
              decorationBox = { inner ->
                if (metalState.taxInput.isEmpty()) {
                  Text(
                    text = "0",
                    style = MaterialTheme.typography.titleMedium.copy(
                      fontFamily = MonoFontFamily,
                      color = palette.textMuted.copy(alpha = 0.45f),
                      textAlign = TextAlign.End,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                  )
                }
                inner()
              },
            )
          }
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      StageBox(
        title = "السعر قبل المصنعية (خام)",
        usd = breakdown.preUsdText,
        iqd = breakdown.preIqdText,
        modifier = Modifier.weight(1f),
      )
      StageBox(
        title = "السعر بعد المصنعية (قبل الضريبة)",
        usd = breakdown.postUsdText,
        iqd = breakdown.postIqdText,
        modifier = Modifier.weight(1f),
      )
    }

    // Grand Total Hero Card
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .background(Brush.verticalGradient(listOf(palette.accentTint, palette.surface.copy(alpha = 0.94f))))
        .border(1.5.dp, palette.accent, RoundedCornerShape(14.dp))
        .padding(16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
        text = breakdown.totalLabel,
        style = MaterialTheme.typography.labelLarge,
        color = palette.accent,
        textAlign = TextAlign.Center,
      )
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Text(
          text = "$${breakdown.totalUsdText}",
          style = MaterialTheme.typography.displaySmall.copy(
            fontFamily = MonoFontFamily,
            fontSize = 34.sp,
            fontWeight = FontWeight.Bold,
          ),
          color = palette.accentHighlight,
          modifier = Modifier.testTag("piece_total_usd"),
        )
      }
      if (breakdown.totalIqdText.isNotEmpty()) {
        Text(
          text = breakdown.totalIqdText,
          style = MaterialTheme.typography.titleMedium,
          color = palette.textPrimary,
          textAlign = TextAlign.Center,
          modifier = Modifier.testTag("piece_total_iqd"),
        )
      }

      if (breakdown.pureGramsText != null || breakdown.makingDetailText != null || breakdown.taxDetailText != null) {
        HorizontalDivider(color = palette.border.copy(alpha = 0.7f), modifier = Modifier.padding(top = 8.dp, bottom = 6.dp))
        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          breakdown.equivalentGramsText?.let {
            BreakdownRow(label = "الوزن المعادل بالغرام:", value = it)
          }
          if (breakdown.pureGramsLabel != null && breakdown.pureGramsText != null) {
            BreakdownRow(label = breakdown.pureGramsLabel, value = breakdown.pureGramsText)
          }
          breakdown.makingDetailText?.let {
            BreakdownRow(label = "أجور المصنعية:", value = it)
          }
          if (breakdown.taxDetailLabel != null && breakdown.taxDetailText != null) {
            BreakdownRow(label = breakdown.taxDetailLabel, value = breakdown.taxDetailText)
          }
        }
      }
    }

    // Copy, Save, and Share Actions
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier
          .weight(1.1f)
          .heightIn(min = 48.dp)
          .clip(RoundedCornerShape(11.dp))
          .background(if (copiedFeedback) TrendUpBg else palette.accentTint)
          .border(1.dp, if (copiedFeedback) TrendUp else palette.accent, RoundedCornerShape(11.dp))
          .clickable(enabled = breakdown.invoiceSummary.isNotEmpty()) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onCopyInvoice()
          }
          .testTag("copy_invoice_button")
          .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = if (copiedFeedback) Icons.Default.Check else Icons.Default.ContentCopy,
          contentDescription = "نسخ الفاتورة",
          tint = if (copiedFeedback) TrendUp else palette.accentHighlight,
          modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(
          text = if (copiedFeedback) "تم النسخ ✓" else "نسخ",
          style = MaterialTheme.typography.labelLarge,
          color = if (copiedFeedback) TrendUp else palette.accentHighlight,
        )
      }

      Row(
        modifier = Modifier
          .weight(1f)
          .heightIn(min = 48.dp)
          .clip(RoundedCornerShape(11.dp))
          .background(if (savedFeedback) TrendUpBg else palette.surface)
          .border(1.dp, if (savedFeedback) TrendUp else palette.border, RoundedCornerShape(11.dp))
          .clickable(enabled = breakdown.invoiceSummary.isNotEmpty()) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onSaveValuation()
          }
          .testTag("save_valuation_button")
          .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = if (savedFeedback) Icons.Default.BookmarkAdded else Icons.Default.BookmarkAdd,
          contentDescription = "حفظ التسعيرة",
          tint = if (savedFeedback) TrendUp else palette.textPrimary,
          modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(
          text = if (savedFeedback) "محفوظ ✓" else "حفظ",
          style = MaterialTheme.typography.labelLarge,
          color = if (savedFeedback) TrendUp else palette.textPrimary,
        )
      }

      Row(
        modifier = Modifier
          .weight(1f)
          .heightIn(min = 48.dp)
          .clip(RoundedCornerShape(11.dp))
          .background(palette.surface)
          .border(1.dp, palette.border, RoundedCornerShape(11.dp))
          .clickable(enabled = breakdown.invoiceSummary.isNotEmpty()) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onShareInvoice()
          }
          .testTag("share_invoice_button")
          .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Default.Share,
          contentDescription = "مشاركة النتيجة",
          tint = palette.textPrimary,
          modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(
          text = "مشاركة",
          style = MaterialTheme.typography.labelLarge,
          color = palette.textPrimary,
        )
      }
    }
  }
}

@Composable
fun ReverseBudgetCard(
  metal: MetalType,
  metalState: MetalState,
  result: ReverseBudgetResult,
  onBudgetChange: (String) -> Unit,
  onBudgetCurrencyChange: (MakingCurrency) -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  var currMenu by remember { mutableStateOf(false) }
  val grade = metal.grades.find { it.value == metalState.gradeVal } ?: metal.grades.first()

  Column(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .background(palette.surface.copy(alpha = 0.85f))
      .border(1.dp, palette.border, RoundedCornerShape(14.dp))
      .padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector = Icons.Default.SwapHoriz,
        contentDescription = "حاسبة الوزن بالميزانية",
        tint = palette.accentHighlight,
        modifier = Modifier.size(20.dp),
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "حاسبة الوزن بالميزانية (كم تشتري بمبلغك؟)",
          style = MaterialTheme.typography.titleSmall,
          color = palette.textPrimary,
        )
        Text(
          text = "يحسب الوزن التقريبي لـ ${grade.shortOpt} شامل المصنعية والضريبة المحددة أعلاه.",
          style = MaterialTheme.typography.labelSmall,
          color = palette.textMuted,
        )
      }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(palette.cardInner)
          .border(1.dp, palette.border, RoundedCornerShape(12.dp)),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box {
          Row(
            modifier = Modifier
              .heightIn(min = 48.dp)
              .background(palette.border.copy(alpha = 0.45f))
              .clickable { currMenu = true }
              .testTag("budget_currency_dropdown")
              .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(text = metalState.budgetCurrency.symbol, style = MaterialTheme.typography.labelLarge, color = palette.accent)
            Icon(imageVector = Icons.Default.ArrowDropDown, contentDescription = "عملة الميزانية", tint = palette.accent)
          }
          DropdownMenu(
            expanded = currMenu,
            onDismissRequest = { currMenu = false },
            modifier = Modifier.background(palette.surface),
          ) {
            MakingCurrency.entries.forEach { c ->
              DropdownMenuItem(
                text = { Text(text = c.symbol, color = palette.textPrimary) },
                onClick = {
                  currMenu = false
                  onBudgetCurrencyChange(c)
                },
              )
            }
          }
        }
        BasicTextField(
          value = metalState.budgetInput,
          onValueChange = onBudgetChange,
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          textStyle = MaterialTheme.typography.titleMedium.copy(
            fontFamily = MonoFontFamily,
            color = palette.textPrimary,
            textAlign = TextAlign.End,
          ),
          cursorBrush = SolidColor(palette.accent),
          modifier = Modifier
            .weight(1f)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("budget_amount_input"),
          decorationBox = { inner ->
            if (metalState.budgetInput.isEmpty()) {
              Text(
                text = if (metalState.budgetCurrency == MakingCurrency.IQD) "1000000" else "500",
                style = MaterialTheme.typography.titleMedium.copy(
                  fontFamily = MonoFontFamily,
                  color = palette.textMuted.copy(alpha = 0.4f),
                  textAlign = TextAlign.End,
                ),
                modifier = Modifier.fillMaxWidth(),
              )
            }
            inner()
          },
        )
      }
    }

    if (result.needsFxWarning) {
      Text(
        text = "أدخل سعر صرف الدولار لتحويل الميزانية بالدينار العراقي.",
        style = MaterialTheme.typography.labelSmall,
        color = StatusWarning,
      )
    } else if (result.isBelowFixedMakingFee) {
      Text(
        text = "الميزانية أقل من أجور المصنعية الثابتة المحددة.",
        style = MaterialTheme.typography.labelSmall,
        color = StatusWarning,
      )
    } else if (result.isValid) {
      result.budgetUsdEquivalentText?.let { eq ->
        Text(text = eq, style = MaterialTheme.typography.labelSmall, color = palette.accent)
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        BudgetResultTile(title = "بالغرام", value = result.gramsText, modifier = Modifier.weight(1f))
        BudgetResultTile(title = "بالمثقال العراقي", value = result.mithqalText, modifier = Modifier.weight(1f))
        BudgetResultTile(title = "بالأونصة", value = result.ouncesText, modifier = Modifier.weight(1f))
      }
    }
  }
}

@Composable
private fun BudgetResultTile(
  title: String,
  value: String,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  Column(
    modifier = modifier
      .clip(RoundedCornerShape(10.dp))
      .background(palette.cardInner)
      .border(1.dp, palette.border.copy(alpha = 0.8f), RoundedCornerShape(10.dp))
      .padding(horizontal = 6.dp, vertical = 8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(3.dp),
  ) {
    Text(text = title, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = palette.textMuted)
    Text(
      text = value,
      style = MaterialTheme.typography.labelMedium,
      color = palette.accentHighlight,
      fontWeight = FontWeight.Bold,
      textAlign = TextAlign.Center,
    )
  }
}

@Composable
fun SavedValuationsCard(
  items: List<SavedValuationItem>,
  onCopyItem: (SavedValuationItem) -> Unit,
  onDeleteItem: (String) -> Unit,
  onClearAll: () -> Unit,
  modifier: Modifier = Modifier,
) {
  if (items.isEmpty()) return
  val palette = LocalCalcPalette.current
  val haptics = LocalHapticFeedback.current

  Column(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .background(palette.surface.copy(alpha = 0.85f))
      .border(1.dp, palette.border, RoundedCornerShape(14.dp))
      .padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "سجل التسعيرات المحفوظة (${items.size})",
        style = MaterialTheme.typography.titleSmall,
        color = palette.textPrimary,
      )
      Box(
        modifier = Modifier
          .heightIn(min = 48.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(palette.cardInner)
          .border(1.dp, palette.border, RoundedCornerShape(8.dp))
          .clickable {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onClearAll()
          }
          .testTag("clear_saved_valuations_button")
          .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
      ) {
        Text(text = "مسح الكل", style = MaterialTheme.typography.labelSmall, color = TrendDown)
      }
    }

    items.forEach { item ->
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(10.dp))
          .background(palette.cardInner)
          .border(1.dp, palette.border.copy(alpha = 0.8f), RoundedCornerShape(10.dp))
          .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Text(
            text = "${item.metal.arabicName} • ${item.gradeLabel} • ${item.weightSummary}",
            style = MaterialTheme.typography.labelMedium,
            color = palette.textPrimary,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "${item.totalUsdText}${if (item.totalIqdText.isNotEmpty()) " • ${item.totalIqdText}" else ""}",
            style = MaterialTheme.typography.bodySmall,
            color = palette.accentHighlight,
          )
          Text(
            text = item.timestampFormatted,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = palette.textMuted,
          )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Box(
            modifier = Modifier
              .size(48.dp)
              .clip(RoundedCornerShape(8.dp))
              .background(palette.surface)
              .border(1.dp, palette.border, RoundedCornerShape(8.dp))
              .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCopyItem(item)
              },
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Default.ContentCopy,
              contentDescription = "نسخ التسعيرة المحفوظة",
              tint = palette.accent,
              modifier = Modifier.size(18.dp),
            )
          }
          Box(
            modifier = Modifier
              .size(48.dp)
              .clip(RoundedCornerShape(8.dp))
              .background(palette.surface)
              .border(1.dp, palette.border, RoundedCornerShape(8.dp))
              .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onDeleteItem(item.id)
              },
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Default.DeleteOutline,
              contentDescription = "حذف التسعيرة",
              tint = TrendDown,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun StageBox(
  title: String,
  usd: String,
  iqd: String,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  Column(
    modifier = modifier
      .clip(RoundedCornerShape(12.dp))
      .background(palette.surface)
      .border(1.dp, palette.border, RoundedCornerShape(12.dp))
      .padding(10.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(3.dp),
  ) {
    Text(text = title, style = MaterialTheme.typography.labelSmall, color = palette.textMuted, textAlign = TextAlign.Center)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
      Text(
        text = usd,
        style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
        color = palette.textPrimary,
        fontWeight = FontWeight.Bold,
      )
      if (iqd.isNotEmpty()) {
        Text(text = iqd, style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
      }
    }
  }
}

@Composable
private fun BreakdownRow(label: String, value: String) {
  val palette = LocalCalcPalette.current
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(text = label, style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
      Text(
        text = value,
        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
        color = palette.textPrimary,
        fontWeight = FontWeight.SemiBold,
      )
    }
  }
}

@Composable
fun SplashScreenOverlay(
  visible: Boolean,
  onDismiss: () -> Unit,
) {
  AnimatedVisibility(
    visible = visible,
    enter = fadeIn(animationSpec = tween(250)),
    exit = fadeOut(animationSpec = tween(420)),
  ) {
    val infinite = rememberInfiniteTransition(label = "splashProgress")
    val progressFrac by infinite.animateFloat(
      initialValue = 0.2f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
      label = "progressFrac",
    )

    BoxWithConstraints(
      modifier = Modifier
        .fillMaxSize()
        .background(SplashNavy)
        .clickable(onClick = onDismiss)
        .testTag("splash_screen_overlay"),
      contentAlignment = Alignment.Center,
    ) {
      val isPortrait = maxHeight >= maxWidth
      Image(
        painter = painterResource(id = R.drawable.splash_screen_art),
        contentDescription = "شاشة ترحيب حاسبة الذهب والفضة",
        contentScale = if (isPortrait) ContentScale.Crop else ContentScale.Fit,
        modifier = Modifier.fillMaxSize(),
      )

      Box(
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .padding(bottom = 36.dp)
          .width(180.dp)
          .height(4.dp)
          .clip(RoundedCornerShape(999.dp))
          .background(Color.White.copy(alpha = 0.14f)),
      ) {
        Box(
          modifier = Modifier
            .fillMaxWidth(progressFrac)
            .fillMaxHeight()
            .clip(RoundedCornerShape(999.dp))
            .background(Brush.horizontalGradient(listOf(GoldAccent, GoldHighlight))),
        )
      }
    }
  }
}
