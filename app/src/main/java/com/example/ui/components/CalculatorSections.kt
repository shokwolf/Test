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
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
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
import com.example.model.SpreadMode
import com.example.model.TROY_OUNCE_GRAMS
import com.example.model.WeightChipSpec
import com.example.model.WeightUnit
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.LocalCalcPalette
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.SplashNavy
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.TrendDown
import com.example.ui.theme.TrendDownBg
import com.example.ui.theme.TrendDownBorder
import com.example.ui.theme.TrendUp
import com.example.ui.theme.TrendUpBg
import com.example.ui.theme.TrendUpBorder

@Composable
fun IngotOunceInputCard(
  metal: MetalType,
  metalState: MetalState = MetalState(),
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
  val stampText = if (metal == MetalType.GOLD) "◆ AU 999.9 FINE GOLD" else "◆ AG 999.9 FINE SILVER"
  val badgeText = when {
    !isOnline && ozInput.isNotBlank() -> "من الكاش"
    autoSync -> "مباشر (${pollSec}ث)"
    else -> "وضع يدوي"
  }

  // Compute indicative Ounce Bid / Mid / Ask from user spread or live market BBO feed
  val spInputVal = MarketTimeUtils.parseNonNegative(metalState.spreadInput)
  val userSpreadOzUsd = if (parsedOz != null && spInputVal != null && spInputVal > 0.0) {
    when (metalState.spreadMode) {
      SpreadMode.PERCENT -> parsedOz * (spInputVal / 100.0)
      SpreadMode.AMOUNT -> {
        val rawUsd = if (metalState.spreadCurrency == MakingCurrency.USD) {
          spInputVal
        } else {
          validFx?.let { spInputVal / it } ?: 0.0
        }
        if (metalState.spreadScope == MakingType.PER_GRAM) rawUsd * TROY_OUNCE_GRAMS else rawUsd
      }
    }
  } else 0.0

  val ozAskUsd = when {
    parsedOz != null && userSpreadOzUsd > 0.0 -> (parsedOz + userSpreadOzUsd)
    metalState.marketAskUsd != null && parsedOz != null -> maxOf(metalState.marketAskUsd, parsedOz)
    metalState.marketAskUsd != null -> metalState.marketAskUsd
    else -> null
  }
  val ozBidUsd = when {
    parsedOz != null && userSpreadOzUsd > 0.0 -> (parsedOz - userSpreadOzUsd).coerceAtLeast(0.0)
    metalState.marketBidUsd != null && parsedOz != null -> minOf(metalState.marketBidUsd, parsedOz).coerceAtLeast(0.0)
    metalState.marketBidUsd != null -> metalState.marketBidUsd
    else -> null
  }
  val ozDec = if (metal == MetalType.SILVER) 3 else 2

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
          .border(1.dp, (if (!isOnline && ozInput.isNotBlank()) StatusWarning else palette.accent).copy(alpha = 0.4f), RoundedCornerShape(999.dp))
          .padding(horizontal = 10.dp, vertical = 3.dp),
      ) {
        Text(
          text = badgeText,
          style = MaterialTheme.typography.labelSmall,
          color = if (!isOnline && ozInput.isNotBlank()) StatusWarning else palette.accentHighlight,
        )
      }
    }

    // Minted Metallic Bullion Ingot Card
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
      val ingotShape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 78.dp)
          .shadow(18.dp, ingotShape, ambientColor = palette.accentGlow, spotColor = palette.accentGlow)
          .clip(ingotShape)
          .background(Brush.verticalGradient(listOf(palette.ingotTop, palette.ingotMid, palette.ingotBot)))
          .background(
            Brush.linearGradient(
              colors = listOf(Color.White.copy(alpha = 0.34f), Color.Transparent, Color.White.copy(alpha = 0.16f)),
              start = Offset(0f, 0f),
              end = Offset(900f, 320f),
            ),
          )
          .border(1.3.dp, Color.White.copy(alpha = 0.58f), ingotShape),
      ) {
        Column(modifier = Modifier.fillMaxWidth()) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(start = 12.dp, end = 12.dp, top = 6.dp),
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
              color = palette.ingotInk.copy(alpha = 0.62f),
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "LBMA • 1 TROY OZ ◆",
              style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = MonoFontFamily,
                fontSize = 9.sp,
                letterSpacing = 0.8.sp,
              ),
              color = palette.ingotInk.copy(alpha = 0.55f),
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
                fontSize = 30.sp,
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
                    text = if (metal == MetalType.SILVER) "0.000" else "0.00",
                    style = MaterialTheme.typography.displaySmall.copy(
                      fontFamily = MonoFontFamily,
                      fontSize = 30.sp,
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
              .background(Color.Black.copy(alpha = 0.15f))
              .padding(horizontal = 12.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = ozIqdText ?: "أدخل سعر الصرف للعرض بالدينار",
              style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
              color = palette.ingotInk.copy(alpha = if (ozIqdText != null) 0.94f else 0.55f),
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "الأونصة بالدينار",
              style = MaterialTheme.typography.labelSmall,
              color = palette.ingotInk.copy(alpha = 0.74f),
            )
          }
        }
      }
    }

    // Indicative Ounce Bid / Spot / Ask Bullion Strip
    if (parsedOz != null && (ozAskUsd != null || ozBidUsd != null)) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .background(palette.surface.copy(alpha = 0.88f))
          .border(1.dp, palette.border.copy(alpha = 0.85f), RoundedCornerShape(12.dp))
          .padding(horizontal = 8.dp, vertical = 7.dp)
          .testTag("ingot_bid_ask_strip"),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        IngotQuoteCol(
          title = "شراء بالسبريد (Ask)",
          usd = ozAskUsd?.let { "$${MarketTimeUtils.formatNumber(it, ozDec)}" } ?: "—",
          iqd = if (ozAskUsd != null && validFx != null) "${MarketTimeUtils.formatNumber(ozAskUsd * validFx, 0)} د.ع" else "",
          valueColor = TrendUp,
          modifier = Modifier.weight(1f),
        )
        IngotQuoteCol(
          title = "وسطي فوري (Spot)",
          usd = "$${MarketTimeUtils.formatNumber(parsedOz, ozDec)}",
          iqd = ozIqdText ?: "",
          valueColor = palette.accentHighlight,
          modifier = Modifier.weight(1f),
        )
        IngotQuoteCol(
          title = "استرداد / بيع (Bid)",
          usd = ozBidUsd?.let { "$${MarketTimeUtils.formatNumber(it, ozDec)}" } ?: "—",
          iqd = if (ozBidUsd != null && validFx != null) "${MarketTimeUtils.formatNumber(ozBidUsd * validFx, 0)} د.ع" else "",
          valueColor = TrendDown,
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun IngotQuoteCol(
  title: String,
  usd: String,
  iqd: String,
  valueColor: Color,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  Column(
    modifier = modifier
      .clip(RoundedCornerShape(8.dp))
      .background(palette.cardInner.copy(alpha = 0.8f))
      .padding(horizontal = 5.dp, vertical = 5.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(1.dp),
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
      color = palette.textMuted,
      textAlign = TextAlign.Center,
    )
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
      Text(
        text = usd,
        style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily, fontSize = 12.sp),
        color = valueColor,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
      )
      if (iqd.isNotEmpty()) {
        Text(
          text = iqd,
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 10.sp),
          color = palette.textMuted,
          textAlign = TextAlign.Center,
        )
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

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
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
      Spacer(Modifier.width(8.dp))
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

    // Inline FX Source Pills (Zero PopupWindow)
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      FxSource.entries.forEach { src ->
        val selected = fxSource == src
        val shortTitle = when (src) {
          FxSource.MARKET -> "السوق (الكفاح)"
          FxSource.FX_API -> "مؤشر الفوركس"
          FxSource.OFFICIAL -> "الرسمي (CBI)"
          FxSource.MANUAL -> "يدوي مخصص"
        }
        Box(
          modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) palette.accentTint else palette.surface)
            .border(
              width = if (selected) 1.3.dp else 1.dp,
              color = if (selected) palette.accent else palette.border,
              shape = RoundedCornerShape(10.dp),
            )
            .clickable {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onFxSourceChange(src)
            }
            .testTag("fx_source_${src.name.lowercase()}")
            .padding(horizontal = 12.dp, vertical = 10.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = shortTitle,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) palette.accentHighlight else palette.textPrimary,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
          )
        }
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

            Text(
              text = row.usdPerGramText,
              style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
              color = palette.textPrimary,
              fontWeight = if (isHot || isSelected) FontWeight.Bold else FontWeight.Normal,
              textAlign = TextAlign.Center,
              modifier = Modifier.weight(1.2f),
            )

            if (hasFx) {
              Text(
                text = row.iqdPerGramText,
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                color = palette.textPrimary,
                fontWeight = if (isHot || isSelected) FontWeight.Bold else FontWeight.Normal,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1.3f),
              )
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
  onSpreadInputChange: (String) -> Unit = {},
  onSpreadModeChange: (SpreadMode) -> Unit = {},
  onSpreadScopeChange: (MakingType) -> Unit = {},
  onSpreadCurrencyChange: (MakingCurrency) -> Unit = {},
  onCopyInvoice: () -> Unit,
  onShareInvoice: () -> Unit,
  onSaveValuation: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  val haptics = LocalHapticFeedback.current

  Column(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 12.dp, bottomEnd = 12.dp))
      .background(
        Brush.verticalGradient(
          listOf(palette.elevated.copy(alpha = 0.92f), palette.cardInner.copy(alpha = 0.92f)),
        ),
      )
      .border(1.3.dp, palette.accent.copy(alpha = 0.85f), RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 12.dp, bottomEnd = 12.dp))
      .padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(
      text = metal.pieceTitle,
      style = MaterialTheme.typography.headlineSmall,
      color = palette.textPrimary,
    )

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      // Inline 5-Grade Karat / Purity Selector Pills (Zero PopupWindow)
      Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(text = metal.gradeLabel, style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          metal.grades.forEach { g ->
            val selected = g.value == metalState.gradeVal
            val pctDecimals = if (g.value == "999.9") 2 else 1
            val pctLabel = "${MarketTimeUtils.formatNumber(g.purity * 100.0, pctDecimals)}%"
            Column(
              modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(if (selected) palette.accentTint else palette.surface)
                .border(
                  width = if (selected) 1.5.dp else 1.dp,
                  color = if (selected) palette.accent else palette.border,
                  shape = RoundedCornerShape(11.dp),
                )
                .clickable {
                  haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  onGradeChange(g.value)
                }
                .testTag("piece_grade_pill_${g.value}")
                .padding(horizontal = 12.dp, vertical = 7.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Center,
            ) {
              Text(
                text = g.shortOpt,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) palette.accentHighlight else palette.textPrimary,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
              )
              Text(
                text = pctLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 11.sp),
                color = if (selected) palette.accent else palette.textMuted,
              )
            }
          }
        }
      }

      // Weight Unit Pills + Weight Numeric Input
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text = "الوزن والوحدة", style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          WeightUnit.entries.forEach { u ->
            val selected = metalState.weightUnit == u
            Box(
              modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(if (selected) palette.accentTint else palette.surface)
                .border(
                  width = if (selected) 1.3.dp else 1.dp,
                  color = if (selected) palette.accent else palette.border,
                  shape = RoundedCornerShape(9.dp),
                )
                .clickable {
                  haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  onWeightUnitChange(u)
                }
                .testTag("weight_unit_pill_${u.name.lowercase()}")
                .padding(horizontal = 11.dp, vertical = 10.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = u.shortLabel,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) palette.accentHighlight else palette.textPrimary,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
              )
            }
          }
        }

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
                .heightIn(min = 50.dp)
                .background(palette.border.copy(alpha = 0.45f))
                .padding(horizontal = 12.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = metalState.weightUnit.fullLabel,
                style = MaterialTheme.typography.labelMedium,
                color = palette.accent,
                fontWeight = FontWeight.Bold,
              )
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

    // Quick Weight Presets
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

    // Live Simultaneous Multi-Unit Weight Converter Strip
    if (breakdown.unitEquivalents.isNotEmpty()) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .background(palette.cardInner.copy(alpha = 0.85f))
          .border(1.dp, palette.border.copy(alpha = 0.85f), RoundedCornerShape(12.dp))
          .padding(10.dp)
          .testTag("unit_equivalents_strip"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = "تحويل الوزن الفوري بين جميع الوحدات",
          style = MaterialTheme.typography.labelSmall,
          color = palette.accent,
          fontWeight = FontWeight.Bold,
        )
        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          breakdown.unitEquivalents.forEach { eq ->
            val activeUnit = eq.unit == metalState.weightUnit
            Row(
              modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(if (activeUnit) palette.accentTint else palette.surface.copy(alpha = 0.9f))
                .border(
                  width = 1.dp,
                  color = if (activeUnit) palette.accent.copy(alpha = 0.6f) else palette.border.copy(alpha = 0.7f),
                  shape = RoundedCornerShape(8.dp),
                )
                .padding(horizontal = 8.dp, vertical = 5.dp),
              horizontalArrangement = Arrangement.spacedBy(4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = eq.valueText,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                color = if (activeUnit) palette.accentHighlight else palette.textPrimary,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = eq.shortLabel,
                style = MaterialTheme.typography.labelSmall,
                color = if (activeUnit) palette.accent else palette.textMuted,
              )
            }
          }
        }
      }
    }

    RoyalRosetteDivider()

    // Unified Workmanship (Making Fee) & Jeweler Buy/Sell Margin Panel
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(15.dp))
        .background(palette.cardInner.copy(alpha = 0.84f))
        .border(1.2.dp, palette.accent.copy(alpha = 0.55f), RoundedCornerShape(15.dp))
        .royalCardFrame(palette, emphasized = false)
        .padding(12.dp)
        .testTag("unified_workmanship_margin_card"),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = "وحدة المصنعية والصياغة وهامش الصائغ",
            style = MaterialTheme.typography.titleSmall,
            color = palette.accentHighlight,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "توحيد أجور الصياغة مع هامش البيع والشراء لحساب Ask و Bid وصافي عائد الصائغ",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textMuted,
          )
        }
      }

      // 1. Making Fee (Workmanship)
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(text = "1) أجور المصنعية / الصياغة", style = MaterialTheme.typography.labelMedium, color = palette.textPrimary)
          Row(
            modifier = Modifier
              .clip(RoundedCornerShape(9.dp))
              .background(palette.surface)
              .border(1.dp, palette.border, RoundedCornerShape(9.dp))
              .padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            MakingType.entries.forEach { mt ->
              val selected = metalState.makingType == mt
              Box(
                modifier = Modifier
                  .heightIn(min = 48.dp)
                  .clip(RoundedCornerShape(7.dp))
                  .background(if (selected) palette.accentTint else Color.Transparent)
                  .clickable {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onMakingTypeChange(mt)
                  }
                  .testTag("making_type_pill_${mt.name.lowercase()}")
                  .padding(horizontal = 10.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = mt.label,
                  style = MaterialTheme.typography.labelSmall,
                  color = if (selected) palette.accentHighlight else palette.textMuted,
                  fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                )
              }
            }
          }
        }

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
            Row(
              modifier = Modifier
                .background(palette.cardInner)
                .padding(3.dp),
              horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              MakingCurrency.entries.forEach { mc ->
                val selected = metalState.makingCurrency == mc
                Box(
                  modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) palette.accentTint else Color.Transparent)
                    .then(
                      if (selected) Modifier.border(1.dp, palette.accent.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                      else Modifier,
                    )
                    .clickable {
                      haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                      onMakingCurrencyChange(mc)
                    }
                    .testTag("making_currency_pill_${mc.name.lowercase()}")
                    .padding(horizontal = 12.dp),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = mc.symbol,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) palette.accentHighlight else palette.textMuted,
                    fontWeight = FontWeight.Bold,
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
                .padding(horizontal = 12.dp, vertical = 10.dp)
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

      HorizontalDivider(color = palette.borderSoft)

      // 2. Jeweler Buy/Sell Margin (Spread: % or Fixed USD/IQD)
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "2) هامش البيع والشراء للصائغ (السبريد)",
            style = MaterialTheme.typography.labelMedium,
            color = palette.textPrimary,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = metalState.spreadMode.shortLabel,
            style = MaterialTheme.typography.labelSmall,
            color = palette.accentHighlight,
          )
        }

        // Toggle: Percentage (%) vs Fixed Numerical Amount ($ / IQD)
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surface)
            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
            .padding(3.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          SpreadMode.entries.forEach { mode ->
            val selected = metalState.spreadMode == mode
            Box(
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(if (selected) palette.accentTint else Color.Transparent)
                .then(
                  if (selected) Modifier.border(1.dp, palette.accent.copy(alpha = 0.6f), RoundedCornerShape(7.dp))
                  else Modifier,
                )
                .clickable {
                  haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  onSpreadModeChange(mode)
                }
                .testTag("spread_mode_${mode.name.lowercase()}")
                .padding(horizontal = 8.dp, vertical = 8.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = mode.label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) palette.accentHighlight else palette.textMuted,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
              )
            }
          }
        }

        if (metalState.spreadMode == SpreadMode.PERCENT) {
          CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(palette.surface)
                .border(1.dp, palette.border, RoundedCornerShape(11.dp)),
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
                value = metalState.spreadInput,
                onValueChange = onSpreadInputChange,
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
                  .testTag("spread_input"),
                decorationBox = { inner ->
                  if (metalState.spreadInput.isEmpty()) {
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
        } else {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.surface)
                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                .padding(2.dp),
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              MakingType.entries.forEach { st ->
                val selected = metalState.spreadScope == st
                Box(
                  modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) palette.accentTint else Color.Transparent)
                    .clickable {
                      haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                      onSpreadScopeChange(st)
                    }
                    .testTag("spread_scope_pill_${st.name.lowercase()}")
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = st.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) palette.accentHighlight else palette.textMuted,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                  )
                }
              }
            }

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .heightIn(min = 48.dp)
                  .clip(RoundedCornerShape(11.dp))
                  .background(palette.surface)
                  .border(1.dp, palette.border, RoundedCornerShape(11.dp)),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(
                  modifier = Modifier
                    .background(palette.cardInner)
                    .padding(3.dp),
                  horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                  MakingCurrency.entries.forEach { sc ->
                    val selected = metalState.spreadCurrency == sc
                    Box(
                      modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) palette.accentTint else Color.Transparent)
                        .then(
                          if (selected) Modifier.border(1.dp, palette.accent.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                          else Modifier,
                        )
                        .clickable {
                          haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                          onSpreadCurrencyChange(sc)
                        }
                        .testTag("spread_currency_pill_${sc.name.lowercase()}")
                        .padding(horizontal = 12.dp),
                      contentAlignment = Alignment.Center,
                    ) {
                      Text(
                        text = sc.symbol,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) palette.accentHighlight else palette.textMuted,
                        fontWeight = FontWeight.Bold,
                      )
                    }
                  }
                }
                BasicTextField(
                  value = metalState.spreadInput,
                  onValueChange = onSpreadInputChange,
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
                    .testTag("spread_input"),
                  decorationBox = { inner ->
                    if (metalState.spreadInput.isEmpty()) {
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
      }

      // Unified Jeweler Markup & Round-Trip Summary Strip
      if (breakdown.makingDetailText != null || breakdown.hasSpread) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(11.dp))
            .background(palette.surface.copy(alpha = 0.92f))
            .border(1.dp, palette.accent.copy(alpha = 0.4f), RoundedCornerShape(11.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "مجموع المصنعية + هامش الصائغ:",
              style = MaterialTheme.typography.labelSmall,
              color = palette.textMuted,
            )
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
              Text(
                text = buildString {
                  append(breakdown.jewelerMarkupUsdText)
                  if (breakdown.jewelerMarkupPctText.isNotEmpty()) append(" (${breakdown.jewelerMarkupPctText})")
                  if (breakdown.jewelerMarkupIqdText.isNotEmpty()) append(" • ${breakdown.jewelerMarkupIqdText}")
                },
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                color = palette.accentHighlight,
                fontWeight = FontWeight.Bold,
              )
            }
          }
          if (breakdown.hasSpread) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "فارق البيع والاسترداد (Ask - Bid):",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted,
              )
              CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                  text = buildString {
                    append(breakdown.roundTripDiffUsdText)
                    if (breakdown.roundTripDiffIqdText.isNotEmpty()) append(" • ${breakdown.roundTripDiffIqdText}")
                  },
                  style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                  color = TrendUp,
                  fontWeight = FontWeight.Bold,
                )
              }
            }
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
        title = "بعد المصنعية",
        usd = breakdown.postUsdText,
        iqd = breakdown.postIqdText,
        modifier = Modifier.weight(1f),
      )
    }

    // Buy (Ask w/ Spread) vs Sellback / Redemption (Bid) when Spread is configured
    if (breakdown.hasSpread) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        StageBox(
          title = "سعر الشراء + السبريد (Ask)",
          usd = breakdown.askWithSpreadUsdText,
          iqd = breakdown.askWithSpreadIqdText,
          borderColor = TrendUpBorder,
          bgColor = TrendUpBg,
          valueColor = TrendUp,
          modifier = Modifier.weight(1f),
        )
        StageBox(
          title = "سعر البيع / الاسترداد (Bid)",
          usd = breakdown.bidTotalUsdText,
          iqd = breakdown.bidTotalIqdText,
          borderColor = TrendDownBorder,
          bgColor = TrendDownBg,
          valueColor = TrendDown,
          modifier = Modifier.weight(1f),
        )
      }
    }

    // Grand Total Hero Card
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
        .background(Brush.verticalGradient(listOf(palette.accentTint, palette.surface.copy(alpha = 0.96f))))
        .border(1.5.dp, palette.accent, RoundedCornerShape(16.dp))
        .padding(16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
        text = if (breakdown.hasSpread) "${breakdown.totalLabel} — Ask" else breakdown.totalLabel,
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

      if (breakdown.pureGramsText != null || breakdown.makingDetailText != null || breakdown.spreadDetailText != null) {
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
          breakdown.fineOzText?.let {
            BreakdownRow(label = "الأونصة الخالصة (المعيار العالمي):", value = it)
          }
          breakdown.mithqalEqText?.let {
            BreakdownRow(label = "المعادل بالمثقال العراقي:", value = it)
          }
          breakdown.makingDetailText?.let {
            BreakdownRow(label = "أجور المصنعية:", value = it)
          }
          if (breakdown.spreadDetailLabel != null && breakdown.spreadDetailText != null) {
            BreakdownRow(label = breakdown.spreadDetailLabel, value = breakdown.spreadDetailText)
          }
          if (breakdown.hasSpread && breakdown.bidTotalUsdText != "—") {
            val bidLine = if (breakdown.bidTotalIqdText.isNotEmpty()) "${breakdown.bidTotalUsdText} (${breakdown.bidTotalIqdText})" else breakdown.bidTotalUsdText
            BreakdownRow(label = "سعر الاسترداد الصافي (Bid):", value = bidLine)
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

@OptIn(ExperimentalLayoutApi::class)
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
  val haptics = LocalHapticFeedback.current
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
          text = "يحسب الوزن التقريبي لـ ${grade.shortOpt} شامل المصنعية والسبريد المحددة في حاسبة القطعة.",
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
        Row(
          modifier = Modifier
            .background(palette.surface)
            .padding(3.dp),
          horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          MakingCurrency.entries.forEach { c ->
            val selected = metalState.budgetCurrency == c
            Box(
              modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (selected) palette.accentTint else Color.Transparent)
                .then(
                  if (selected) Modifier.border(1.dp, palette.accent.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                  else Modifier,
                )
                .clickable {
                  haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  onBudgetCurrencyChange(c)
                }
                .testTag("budget_currency_pill_${c.name.lowercase()}")
                .padding(horizontal = 12.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = c.symbol,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) palette.accentHighlight else palette.textMuted,
                fontWeight = FontWeight.Bold,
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

    // Quick Budget Presets
    val presets = if (metalState.budgetCurrency == MakingCurrency.IQD) {
      listOf("500000" to "500 ألف د.ع", "1000000" to "1 مليون د.ع", "5000000" to "5 مليون د.ع")
    } else {
      listOf("250" to "$250", "500" to "$500", "1000" to "$1,000")
    }
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      presets.forEach { (amount, label) ->
        val active = metalState.budgetInput == amount
        Box(
          modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(if (active) palette.accentTint else palette.cardInner)
            .border(1.dp, if (active) palette.accent else palette.border, RoundedCornerShape(999.dp))
            .clickable {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onBudgetChange(amount)
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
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
    }

    if (result.needsFxWarning) {
      Text(
        text = "أدخل سعر صرف الدولار لتحويل الميزانية بالدينار العراقي.",
        style = MaterialTheme.typography.labelSmall,
        color = StatusWarning,
      )
    } else if (result.isBelowFixedMakingFee) {
      Text(
        text = "الميزانية أقل من الأجور الثابتة المحددة (المصنعية / السبريد).",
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
    Text(text = title, style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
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
            style = MaterialTheme.typography.labelSmall,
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
  borderColor: Color? = null,
  bgColor: Color? = null,
  valueColor: Color? = null,
) {
  val palette = LocalCalcPalette.current
  Column(
    modifier = modifier
      .clip(RoundedCornerShape(12.dp))
      .background(bgColor ?: palette.surface)
      .border(1.dp, borderColor ?: palette.border, RoundedCornerShape(12.dp))
      .padding(10.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(3.dp),
  ) {
    Text(text = title, style = MaterialTheme.typography.labelSmall, color = palette.textMuted, textAlign = TextAlign.Center)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
      Text(
        text = usd,
        style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
        color = valueColor ?: palette.textPrimary,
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

enum class CalculatorHubTab(val label: String, val tag: String) {
  PIECE("حاسبة القطعة", "hub_tab_piece"),
  BUDGET("بالميزانية", "hub_tab_budget"),
  TABLE("جدول العيارات", "hub_tab_table"),
  OUNCE_FX("الأونصة والصرف", "hub_tab_ounce_fx"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UnifiedCalculatorHubCard(
  activeTab: CalculatorHubTab,
  onSelectTab: (CalculatorHubTab) -> Unit,
  activeMetal: MetalType,
  metalState: MetalState,
  fxInput: String,
  fxSource: FxSource,
  fxAuto: Boolean,
  fxRate: Double?,
  fxApiRate: String,
  goldSilverRatio: Double?,
  autoSync: Boolean,
  isOnline: Boolean,
  pollSec: Int,
  gramRows: List<GramTableRow>,
  pieceBreakdown: PieceBreakdownUi,
  reverseBudgetResult: ReverseBudgetResult,
  copiedFeedback: Boolean,
  savedFeedback: Boolean,
  onOzChange: (String) -> Unit,
  onFxSourceChange: (FxSource) -> Unit,
  onToggleFxAuto: () -> Unit,
  onFxInputChange: (String) -> Unit,
  onAdjustFxBy: (Double) -> Unit,
  onApplyQuickFxPreset: (String, FxSource) -> Unit,
  onSelectGradeFromTable: (String) -> Unit,
  onGradeChange: (String) -> Unit,
  onWeightChange: (String) -> Unit,
  onWeightUnitChange: (WeightUnit) -> Unit,
  onApplyChip: (WeightChipSpec) -> Unit,
  onMakingFeeChange: (String) -> Unit,
  onMakingTypeChange: (MakingType) -> Unit,
  onMakingCurrencyChange: (MakingCurrency) -> Unit,
  onSpreadInputChange: (String) -> Unit,
  onSpreadModeChange: (SpreadMode) -> Unit,
  onSpreadScopeChange: (MakingType) -> Unit,
  onSpreadCurrencyChange: (MakingCurrency) -> Unit,
  onCopyInvoice: () -> Unit,
  onSaveValuation: () -> Unit,
  onShareInvoice: () -> Unit,
  onBudgetChange: (String) -> Unit,
  onBudgetCurrencyChange: (MakingCurrency) -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  val haptics = LocalHapticFeedback.current
  val parsedOz = MarketTimeUtils.parsePositive(metalState.ozInput)
  val validFx = fxRate?.takeIf { it.isFinite() && it > 0.0 }
  val ozDec = if (activeMetal == MetalType.SILVER) 3 else 2

  Column(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(20.dp))
      .background(
        Brush.verticalGradient(
          listOf(palette.elevated.copy(alpha = 0.96f), palette.cardInner.copy(alpha = 0.96f)),
        ),
      )
      .border(
        width = 1.4.dp,
        brush = Brush.verticalGradient(listOf(palette.accentHighlight.copy(alpha = 0.72f), palette.border)),
        shape = RoundedCornerShape(20.dp),
      )
      .royalCardFrame(palette, emphasized = true)
      .padding(14.dp)
      .testTag("unified_calculator_hub"),
    verticalArrangement = Arrangement.spacedBy(11.dp),
  ) {
    // Hub Header
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Default.Calculate,
          contentDescription = "مركز حساب الأوزان والأسعار",
          tint = palette.accentHighlight,
          modifier = Modifier.size(22.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
          Text(
            text = "مركز حساب الأوزان وأسعار المعادن",
            style = MaterialTheme.typography.titleMedium,
            color = palette.accentHighlight,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "تسعير القطع والتحويل، الميزانية، جدول العيارات، والأونصة وسعر الصرف في مكان واحد",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textMuted,
          )
        }
      }
    }

    // Compact Live Reference Strip (always visible, tap jumps to Ounce & FX tab)
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .clip(RoundedCornerShape(12.dp))
        .background(palette.surface.copy(alpha = 0.9f))
        .border(1.dp, palette.accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
        .clickable {
          haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          onSelectTab(CalculatorHubTab.OUNCE_FX)
        }
        .testTag("hub_reference_summary_strip")
        .padding(horizontal = 10.dp, vertical = 8.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "${activeMetal.symbol}: ${if (parsedOz != null) "$${MarketTimeUtils.formatNumber(parsedOz, ozDec)}" else "—"}",
              style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
              color = palette.accentHighlight,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "FX: ${if (validFx != null) "${MarketTimeUtils.formatNumber(validFx, 0)} د.ع" else "—"}",
              style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
              color = palette.textPrimary,
              fontWeight = FontWeight.SemiBold,
            )
            if (goldSilverRatio != null) {
              Text(
                text = "1:${MarketTimeUtils.formatNumber(goldSilverRatio, 1)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                color = palette.accent,
              )
            }
          }
        }
        Text(
          text = "سعر الأونصة المرجعي وسعر الصرف الحالي (${fxSource.badge})",
          style = MaterialTheme.typography.labelSmall,
          color = palette.textMuted,
        )
      }
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
          .clip(RoundedCornerShape(8.dp))
          .background(palette.accentTint)
          .padding(horizontal = 8.dp, vertical = 5.dp),
      ) {
        Icon(
          imageVector = Icons.Default.Tune,
          contentDescription = "تعديل الأونصة وسعر الصرف",
          tint = palette.accentHighlight,
          modifier = Modifier.size(14.dp),
        )
        Text(
          text = "تعديل",
          style = MaterialTheme.typography.labelSmall,
          color = palette.accentHighlight,
          fontWeight = FontWeight.Bold,
        )
      }
    }

    // 4-Tab Hub Switcher (Zero PopupWindow)
    FlowRow(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(13.dp))
        .background(palette.surface)
        .border(1.dp, palette.border, RoundedCornerShape(13.dp))
        .padding(4.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      CalculatorHubTab.entries.forEach { tab ->
        val selected = activeTab == tab
        Box(
          modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) palette.accentTint else Color.Transparent)
            .then(
              if (selected) Modifier.border(1.dp, palette.accent.copy(alpha = 0.65f), RoundedCornerShape(9.dp))
              else Modifier,
            )
            .clickable {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onSelectTab(tab)
            }
            .testTag(tab.tag)
            .padding(horizontal = 11.dp, vertical = 10.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = tab.label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) palette.accentHighlight else palette.textMuted,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
          )
        }
      }
    }

    // Active Hub Panel
    when (activeTab) {
      CalculatorHubTab.PIECE -> {
        PieceCalculatorCard(
          metal = activeMetal,
          metalState = metalState,
          breakdown = pieceBreakdown,
          copiedFeedback = copiedFeedback,
          savedFeedback = savedFeedback,
          onGradeChange = onGradeChange,
          onWeightChange = onWeightChange,
          onWeightUnitChange = onWeightUnitChange,
          onApplyChip = onApplyChip,
          onMakingFeeChange = onMakingFeeChange,
          onMakingTypeChange = onMakingTypeChange,
          onMakingCurrencyChange = onMakingCurrencyChange,
          onSpreadInputChange = onSpreadInputChange,
          onSpreadModeChange = onSpreadModeChange,
          onSpreadScopeChange = onSpreadScopeChange,
          onSpreadCurrencyChange = onSpreadCurrencyChange,
          onCopyInvoice = onCopyInvoice,
          onSaveValuation = onSaveValuation,
          onShareInvoice = onShareInvoice,
        )
      }

      CalculatorHubTab.BUDGET -> {
        ReverseBudgetCard(
          metal = activeMetal,
          metalState = metalState,
          result = reverseBudgetResult,
          onBudgetChange = onBudgetChange,
          onBudgetCurrencyChange = onBudgetCurrencyChange,
        )
      }

      CalculatorHubTab.TABLE -> {
        GramRatesTableCard(
          metal = activeMetal,
          selectedGradeVal = metalState.gradeVal,
          rows = gramRows,
          hasFx = validFx != null,
          onSelectGrade = { valKey ->
            onSelectGradeFromTable(valKey)
            onSelectTab(CalculatorHubTab.PIECE)
          },
        )
      }

      CalculatorHubTab.OUNCE_FX -> {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          IngotOunceInputCard(
            metal = activeMetal,
            metalState = metalState,
            ozInput = metalState.ozInput,
            fxRate = fxRate,
            autoSync = autoSync,
            isOnline = isOnline,
            pollSec = pollSec,
            onOzChange = onOzChange,
          )
          ExchangeRateCard(
            fxInput = fxInput,
            fxSource = fxSource,
            fxAuto = fxAuto,
            fxRateParsed = fxRate,
            fxApiRate = fxApiRate,
            onFxSourceChange = onFxSourceChange,
            onToggleFxAuto = onToggleFxAuto,
            onFxInputChange = onFxInputChange,
            onAdjustFxBy = onAdjustFxBy,
            onApplyQuickFxPreset = onApplyQuickFxPreset,
          )
          if (goldSilverRatio != null) {
            GoldSilverRatioCard(ratio = goldSilverRatio)
          }
        }
      }
    }
  }
}

