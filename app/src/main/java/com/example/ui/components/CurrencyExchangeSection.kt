package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.GoldSilverMath
import com.example.domain.MarketTimeUtils
import com.example.model.FxSource
import com.example.ui.theme.LocalCalcPalette
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.TrendUp

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DedicatedCurrencyExchangeContent(
  fxInput: String,
  fxSource: FxSource,
  fxAuto: Boolean,
  fxRate: Double?,
  fxApiRate: String,
  goldOz: Double?,
  silverOz: Double?,
  goldSilverRatio: Double?,
  onFxSourceChange: (FxSource) -> Unit,
  onToggleFxAuto: () -> Unit,
  onFxInputChange: (String) -> Unit,
  onAdjustFxBy: (Double) -> Unit,
  onApplyQuickFxPreset: (String, FxSource) -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  val haptics = LocalHapticFeedback.current
  var converterAmountInput by rememberSaveable { mutableStateOf("100") }
  var isUsdToIqd by rememberSaveable { mutableStateOf(true) }

  val conversion = GoldSilverMath.computeCurrencyConversion(
    amountInput = converterAmountInput,
    fxRate = fxRate,
    isUsdToIqd = isUsdToIqd,
  )

  val marketPresetRate = 1671.0
  val officialPresetRate = 1510.0
  val globalForexRate = MarketTimeUtils.parsePositive(fxApiRate)

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // 1. Royal Currency Overview Banner + 3 Benchmark Cards
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(18.dp))
        .background(
          Brush.verticalGradient(
            listOf(palette.elevated.copy(alpha = 0.96f), palette.cardInner.copy(alpha = 0.97f)),
          ),
        )
        .border(1.3.dp, palette.accent.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
        .royalCardFrame(palette, emphasized = true)
        .padding(14.dp)
        .testTag("currency_overview_card"),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Default.CurrencyExchange,
          contentDescription = "الصيرفة العالمية والمحلية",
          tint = palette.accentHighlight,
          modifier = Modifier.size(22.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = "الصيرفة العالمية والمحلية (الدولار والدينار)",
            style = MaterialTheme.typography.titleMedium,
            color = palette.accentHighlight,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "متابعة بورصة الكفاح المحلية، السعر الرسمي CBI، ومؤشر الفوركس العالمي USD/IQD.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textMuted,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FxBenchmarkMiniTile(
          title = "السوق / الكفاح",
          rateText = "${MarketTimeUtils.formatNumber(marketPresetRate, 0)} د.ع",
          subText = "100$ = 167,100 د.ع",
          selected = fxSource == FxSource.MARKET,
          tag = "fx_benchmark_market",
          onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onFxSourceChange(FxSource.MARKET)
          },
          modifier = Modifier.weight(1f),
        )
        FxBenchmarkMiniTile(
          title = "الفوركس العالمي",
          rateText = globalForexRate?.let { "${MarketTimeUtils.formatNumber(it, 1)} د.ع" } ?: "مباشر...",
          subText = "USD / IQD",
          selected = fxSource == FxSource.FX_API,
          tag = "fx_benchmark_api",
          onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onFxSourceChange(FxSource.FX_API)
          },
          modifier = Modifier.weight(1f),
        )
        FxBenchmarkMiniTile(
          title = "الرسمي CBI",
          rateText = "${MarketTimeUtils.formatNumber(officialPresetRate, 0)} د.ع",
          subText = "100$ = 151,000 د.ع",
          selected = fxSource == FxSource.OFFICIAL,
          tag = "fx_benchmark_official",
          onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onFxSourceChange(FxSource.OFFICIAL)
          },
          modifier = Modifier.weight(1f),
        )
      }

      RoyalRosetteDivider()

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
    }

    // 2. Instant Dual Currency Converter ($ <-> IQD)
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(18.dp))
        .background(
          Brush.verticalGradient(
            listOf(palette.elevated.copy(alpha = 0.96f), palette.cardInner.copy(alpha = 0.96f)),
          ),
        )
        .border(1.2.dp, palette.accent.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
        .royalCardFrame(palette, emphasized = false)
        .padding(14.dp)
        .testTag("currency_converter_card"),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "محوّل الدولار ↔ الدينار العراقي الفوري",
          style = MaterialTheme.typography.titleSmall,
          color = palette.accentHighlight,
          fontWeight = FontWeight.Bold,
        )
        Row(
          modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(palette.accentTint)
            .border(1.dp, palette.accent.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
            .clickable {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              isUsdToIqd = !isUsdToIqd
              converterAmountInput = if (isUsdToIqd) "100" else "167100"
            }
            .testTag("currency_direction_swap")
            .padding(horizontal = 10.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            imageVector = Icons.Default.SwapVert,
            contentDescription = "تبديل اتجاه التحويل",
            tint = palette.accentHighlight,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = if (isUsdToIqd) "USD ← IQD" else "IQD ← USD",
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
            color = palette.accentHighlight,
            fontWeight = FontWeight.Bold,
          )
        }
      }

      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surface)
            .border(1.dp, palette.border, RoundedCornerShape(12.dp)),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier = Modifier
              .heightIn(min = 52.dp)
              .background(palette.cardInner)
              .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = if (isUsdToIqd) "$ USD" else "د.ع IQD",
              style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
              color = palette.accentHighlight,
              fontWeight = FontWeight.Bold,
            )
          }
          BasicTextField(
            value = converterAmountInput,
            onValueChange = { converterAmountInput = MarketTimeUtils.sanitizeDecimalInput(it) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            textStyle = MaterialTheme.typography.titleMedium.copy(
              fontFamily = MonoFontFamily,
              fontSize = 20.sp,
              color = palette.textPrimary,
              textAlign = TextAlign.End,
            ),
            cursorBrush = SolidColor(palette.accent),
            modifier = Modifier
              .weight(1f)
              .padding(horizontal = 12.dp, vertical = 10.dp)
              .testTag("currency_converter_input"),
          )
        }
      }

      val chips = if (isUsdToIqd) {
        listOf("100" to "$100", "500" to "$500", "1000" to "$1,000", "5000" to "$5,000")
      } else {
        listOf("100000" to "100 ألف", "500000" to "500 ألف", "1000000" to "1 مليون", "5000000" to "5 مليون")
      }
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        chips.forEach { (valStr, lbl) ->
          val active = converterAmountInput == valStr
          Box(
            modifier = Modifier
              .heightIn(min = 48.dp)
              .clip(RoundedCornerShape(999.dp))
              .background(if (active) palette.accentTint else palette.surface)
              .border(1.dp, if (active) palette.accent else palette.border, RoundedCornerShape(999.dp))
              .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                converterAmountInput = valStr
              }
              .padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = lbl,
              style = MaterialTheme.typography.labelMedium,
              color = if (active) palette.accentHighlight else palette.textMuted,
              fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            )
          }
        }
      }

      // Conversion Output Box
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(14.dp))
          .background(Brush.verticalGradient(listOf(palette.accentTint, palette.surface)))
          .border(1.4.dp, palette.accent, RoundedCornerShape(14.dp))
          .padding(14.dp)
          .testTag("currency_converter_result"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = if (isUsdToIqd) "المقابل بالدينار العراقي (${fxSource.badge})" else "المقابل بالدولار الأمريكي (${fxSource.badge})",
          style = MaterialTheme.typography.labelMedium,
          color = palette.accent,
        )
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
          Text(
            text = if (isUsdToIqd) conversion.iqdText else conversion.usdText,
            style = MaterialTheme.typography.headlineSmall.copy(fontFamily = MonoFontFamily),
            color = palette.accentHighlight,
            fontWeight = FontWeight.Bold,
          )
        }
        val parsedAmount = MarketTimeUtils.parsePositive(converterAmountInput)
        if (parsedAmount != null) {
          HorizontalDivider(color = palette.borderSoft, modifier = Modifier.padding(vertical = 4.dp))
          val mktCompare = GoldSilverMath.computeCurrencyConversion(converterAmountInput, marketPresetRate, isUsdToIqd)
          val offCompare = GoldSilverMath.computeCurrencyConversion(converterAmountInput, officialPresetRate, isUsdToIqd)
          ComparisonRow(
            label = "حسب السوق الموازي (1671):",
            value = if (isUsdToIqd) mktCompare.iqdText else mktCompare.usdText,
          )
          ComparisonRow(
            label = "حسب الرسمي CBI (1510):",
            value = if (isUsdToIqd) offCompare.iqdText else offCompare.usdText,
          )
          if (globalForexRate != null) {
            val apiCompare = GoldSilverMath.computeCurrencyConversion(converterAmountInput, globalForexRate, isUsdToIqd)
            ComparisonRow(
              label = "حسب الفوركس العالمي:",
              value = if (isUsdToIqd) apiCompare.iqdText else apiCompare.usdText,
              highlightColor = TrendUp,
            )
          }
        }
      }
    }

    // 3. Global Bullion in IQD + Gold/Silver Ratio
    if (goldSilverRatio != null || goldOz != null || silverOz != null) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(16.dp))
          .background(palette.surface.copy(alpha = 0.92f))
          .border(1.dp, palette.border, RoundedCornerShape(16.dp))
          .royalCardFrame(palette)
          .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = "مرجع الأونصة العالمية بسعر الصرف الحالي",
          style = MaterialTheme.typography.titleSmall,
          color = palette.accentHighlight,
          fontWeight = FontWeight.Bold,
        )
        if (goldOz != null) {
          val gIqd = fxRate?.let { "${MarketTimeUtils.formatNumber(goldOz * it, 0)} د.ع" } ?: "—"
          ComparisonRow(
            label = "أونصة الذهب (XAU):",
            value = "$${MarketTimeUtils.formatNumber(goldOz, 2)} • $gIqd",
            highlightColor = palette.accentHighlight,
          )
        }
        if (silverOz != null) {
          val sIqd = fxRate?.let { "${MarketTimeUtils.formatNumber(silverOz * it, 0)} د.ع" } ?: "—"
          ComparisonRow(
            label = "أونصة الفضة (XAG):",
            value = "$${MarketTimeUtils.formatNumber(silverOz, 3)} • $sIqd",
            highlightColor = palette.textPrimary,
          )
        }
        if (goldSilverRatio != null) {
          GoldSilverRatioCard(ratio = goldSilverRatio)
        }
      }
    }
  }
}

@Composable
private fun FxBenchmarkMiniTile(
  title: String,
  rateText: String,
  subText: String,
  selected: Boolean,
  tag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  Column(
    modifier = modifier
      .heightIn(min = 78.dp)
      .clip(RoundedCornerShape(12.dp))
      .background(if (selected) palette.accentTint else palette.surface)
      .border(
        width = if (selected) 1.4.dp else 1.dp,
        color = if (selected) palette.accent else palette.border,
        shape = RoundedCornerShape(12.dp),
      )
      .clickable(onClick = onClick)
      .testTag(tag)
      .padding(horizontal = 6.dp, vertical = 8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(3.dp),
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.labelSmall,
      color = if (selected) palette.accentHighlight else palette.textMuted,
      fontWeight = FontWeight.Bold,
      textAlign = TextAlign.Center,
    )
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
      Text(
        text = rateText,
        style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
        color = if (selected) palette.accentHighlight else palette.textPrimary,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
      )
      Text(
        text = subText,
        style = MaterialTheme.typography.labelSmall,
        color = palette.textMuted,
        textAlign = TextAlign.Center,
      )
    }
  }
}

@Composable
private fun ComparisonRow(
  label: String,
  value: String,
  highlightColor: androidx.compose.ui.graphics.Color? = null,
) {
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
        style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
        color = highlightColor ?: palette.textPrimary,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}
