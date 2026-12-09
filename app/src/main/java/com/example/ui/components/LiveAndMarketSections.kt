package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.MarketTimeUtils
import com.example.model.MainSectionTab
import com.example.model.MetalType
import com.example.model.PopularKaratUi
import com.example.model.PricePulse
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.GoldInk
import com.example.ui.theme.LocalCalcPalette
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.SilverAccent
import com.example.ui.theme.SilverHighlight
import com.example.ui.theme.SilverInk
import com.example.ui.theme.TrendDown
import com.example.ui.theme.TrendUp
import kotlin.math.abs

@Composable
fun TopHeaderBar(
  onResetPiece: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  val haptics = LocalHapticFeedback.current
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      modifier = Modifier.weight(1f),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier = Modifier
          .size(46.dp)
          .shadow(10.dp, RoundedCornerShape(13.dp), ambientColor = palette.accentGlow, spotColor = palette.accentGlow)
          .clip(RoundedCornerShape(13.dp))
          .background(Brush.verticalGradient(listOf(palette.ingotTop, palette.ingotMid, palette.ingotBot)))
          .border(1.2.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(13.dp)),
        contentAlignment = Alignment.Center,
      ) {
        Canvas(modifier = Modifier.size(24.dp)) {
          val cx = size.width / 2f
          val cy = size.height / 2f
          val rx = size.width * 0.42f
          val ry = size.height * 0.42f
          val outer = Path().apply {
            moveTo(cx, cy - ry)
            lineTo(cx + rx, cy)
            lineTo(cx, cy + ry)
            lineTo(cx - rx, cy)
            close()
          }
          val inner = Path().apply {
            moveTo(cx, cy - ry * 0.52f)
            lineTo(cx + rx * 0.52f, cy)
            lineTo(cx, cy + ry * 0.52f)
            lineTo(cx - rx * 0.52f, cy)
            close()
          }
          drawPath(outer, color = palette.ingotInk.copy(alpha = 0.85f), style = Stroke(width = 2.dp.toPx()))
          drawPath(inner, color = palette.ingotInk.copy(alpha = 0.72f))
        }
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = "حاسبة الذهب والفضة",
          style = MaterialTheme.typography.displaySmall,
          color = palette.accentHighlight,
        )
        Text(
          text = "تسعير البورصة المباشر • شارت TradingView والهامش السعري بتوقيت بغداد",
          style = MaterialTheme.typography.bodySmall,
          color = palette.textMuted,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    Spacer(Modifier.width(10.dp))
    Row(
      modifier = Modifier
        .heightIn(min = 48.dp)
        .clip(RoundedCornerShape(12.dp))
        .background(
          Brush.verticalGradient(
            listOf(palette.elevated, palette.surface),
          ),
        )
        .border(1.dp, palette.accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
        .clickable {
          haptics.performHapticFeedback(HapticFeedbackType.LongPress)
          onResetPiece()
        }
        .testTag("reset_piece_button")
        .padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(
        imageVector = Icons.Default.RestartAlt,
        contentDescription = "تفريغ حقول القطعة",
        tint = palette.accentHighlight,
        modifier = Modifier.size(18.dp),
      )
      Text(
        text = "تفريغ",
        style = MaterialTheme.typography.labelMedium,
        color = palette.textPrimary,
      )
    }
  }
}

@Composable
fun MetalSwitcherTabs(
  activeMetal: MetalType,
  onSelectMetal: (MetalType) -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  val haptics = LocalHapticFeedback.current
  Row(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .background(palette.surface)
      .border(1.dp, palette.border, RoundedCornerShape(14.dp))
      .padding(5.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    MetalTabButton(
      title = "الذهب (Gold)",
      dotColor = GoldAccent,
      selected = activeMetal == MetalType.GOLD,
      selectedBrush = Brush.verticalGradient(listOf(GoldHighlight, GoldAccent)),
      selectedInk = GoldInk,
      tag = "tab_gold",
      onClick = {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onSelectMetal(MetalType.GOLD)
      },
      modifier = Modifier.weight(1f),
    )
    MetalTabButton(
      title = "الفضة (Silver)",
      dotColor = SilverAccent,
      selected = activeMetal == MetalType.SILVER,
      selectedBrush = Brush.verticalGradient(listOf(SilverHighlight, SilverAccent)),
      selectedInk = SilverInk,
      tag = "tab_silver",
      onClick = {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onSelectMetal(MetalType.SILVER)
      },
      modifier = Modifier.weight(1f),
    )
  }
}

@Composable
private fun MetalTabButton(
  title: String,
  dotColor: Color,
  selected: Boolean,
  selectedBrush: Brush,
  selectedInk: Color,
  tag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  Row(
    modifier = modifier
      .heightIn(min = 48.dp)
      .clip(RoundedCornerShape(10.dp))
      .then(
        if (selected) Modifier.background(selectedBrush)
        else Modifier.background(Color.Transparent),
      )
      .clickable(onClick = onClick)
      .testTag(tag)
      .padding(horizontal = 8.dp, vertical = 10.dp),
    horizontalArrangement = Arrangement.Center,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier = Modifier
        .size(10.dp)
        .clip(CircleShape)
        .background(if (selected) selectedInk.copy(alpha = 0.75f) else dotColor),
    )
    Spacer(Modifier.width(8.dp))
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      color = if (selected) selectedInk else palette.textMuted,
      fontWeight = FontWeight.Bold,
    )
  }
}

@Composable
fun PinnedRoyalMetalNavHeader(
  activeMetal: MetalType,
  activeSubTab: MainSectionTab,
  goldOz: Double?,
  silverOz: Double?,
  pulse: PricePulse,
  onSelectMetal: (MetalType) -> Unit,
  onSelectSubTab: (MainSectionTab) -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  val haptics = LocalHapticFeedback.current
  val silverDec = if (silverOz != null && abs(silverOz * 100.0 - kotlin.math.round(silverOz * 100.0)) >= 0.05) 3 else 2

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(7.dp),
  ) {
    // Primary Pinned Metal Tabs: الذهب | الفضة
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
        .background(
          Brush.verticalGradient(
            listOf(palette.elevated.copy(alpha = 0.98f), palette.cardInner.copy(alpha = 0.98f)),
          ),
        )
        .border(1.3.dp, palette.accent.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
        .padding(4.dp)
        .testTag("pinned_primary_metal_tabs"),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      PrimaryMetalNavTab(
        title = "الذهب",
        symbolLabel = "XAU",
        priceText = if (goldOz != null) "$${MarketTimeUtils.formatNumber(goldOz, 2)}" else "—",
        dotColor = GoldAccent,
        selected = activeMetal == MetalType.GOLD,
        selectedBrush = Brush.verticalGradient(listOf(GoldHighlight, GoldAccent)),
        selectedInk = GoldInk,
        pulseDirection = pulse.goldDirection,
        tag = "tab_gold",
        onClick = {
          haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          onSelectMetal(MetalType.GOLD)
        },
        modifier = Modifier.weight(1f),
      )

      PrimaryMetalNavTab(
        title = "الفضة",
        symbolLabel = "XAG",
        priceText = if (silverOz != null) "$${MarketTimeUtils.formatNumber(silverOz, silverDec)}" else "—",
        dotColor = SilverAccent,
        selected = activeMetal == MetalType.SILVER,
        selectedBrush = Brush.verticalGradient(listOf(SilverHighlight, SilverAccent)),
        selectedInk = SilverInk,
        pulseDirection = pulse.silverDirection,
        tag = "tab_silver",
        onClick = {
          haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          onSelectMetal(MetalType.SILVER)
        },
        modifier = Modifier.weight(1f),
      )
    }

    // Secondary Pinned Sub-Tabs under active metal: البورصة | الحاسبة والميزان | الصيرفة
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .background(palette.surface.copy(alpha = 0.96f))
        .border(1.dp, palette.border, RoundedCornerShape(14.dp))
        .padding(4.dp)
        .testTag("pinned_main_tabs_bar"),
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      MainSectionTab.entries.forEach { tab ->
        val selected = activeSubTab == tab
        val icon = when (tab) {
          MainSectionTab.EXCHANGE -> Icons.Default.CandlestickChart
          MainSectionTab.CALCULATOR -> Icons.Default.Calculate
          MainSectionTab.CURRENCY -> Icons.Default.CurrencyExchange
        }
        Row(
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .then(
              if (selected) {
                Modifier
                  .background(palette.accentTint)
                  .border(1.2.dp, palette.accent.copy(alpha = 0.78f), RoundedCornerShape(10.dp))
              } else {
                Modifier.background(Color.Transparent)
              },
            )
            .clickable {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onSelectSubTab(tab)
            }
            .testTag(tab.tag)
            .padding(horizontal = 6.dp, vertical = 8.dp),
          horizontalArrangement = Arrangement.Center,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = icon,
            contentDescription = tab.title,
            tint = if (selected) palette.accentHighlight else palette.textMuted,
            modifier = Modifier.size(16.dp),
          )
          Spacer(Modifier.width(5.dp))
          Text(
            text = tab.shortTitle,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) palette.accentHighlight else palette.textPrimary,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@Composable
private fun PrimaryMetalNavTab(
  title: String,
  symbolLabel: String,
  priceText: String,
  dotColor: Color,
  selected: Boolean,
  selectedBrush: Brush,
  selectedInk: Color,
  pulseDirection: Int,
  tag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  val priceColor by animateColorAsState(
    targetValue = when {
      pulseDirection > 0 && !selected -> TrendUp
      pulseDirection < 0 && !selected -> TrendDown
      selected -> selectedInk
      else -> palette.accentHighlight
    },
    label = "primaryMetalTabPriceColor",
  )

  Row(
    modifier = modifier
      .heightIn(min = 50.dp)
      .clip(RoundedCornerShape(12.dp))
      .then(
        if (selected) {
          Modifier
            .background(selectedBrush)
            .border(1.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
        } else {
          Modifier.background(Color.Transparent)
        },
      )
      .clickable(onClick = onClick)
      .testTag(tag)
      .padding(horizontal = 10.dp, vertical = 8.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      modifier = Modifier.weight(1f, fill = false),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Box(
        modifier = Modifier
          .size(10.dp)
          .clip(CircleShape)
          .background(if (selected) selectedInk.copy(alpha = 0.78f) else dotColor),
      )
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.5.sp),
        color = if (selected) selectedInk else palette.textPrimary,
        fontWeight = FontWeight.ExtraBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = symbolLabel,
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 11.sp),
        color = if (selected) selectedInk.copy(alpha = 0.72f) else palette.textMuted,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
      )
    }

    Spacer(Modifier.width(4.dp))
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
      Box(
        modifier = Modifier
          .clip(RoundedCornerShape(8.dp))
          .background(if (selected) selectedInk.copy(alpha = 0.12f) else palette.surface)
          .padding(horizontal = 7.dp, vertical = 3.dp),
      ) {
        Text(
          text = priceText,
          style = MaterialTheme.typography.labelMedium.copy(
            fontFamily = MonoFontFamily,
            fontSize = 12.sp,
            fontFeatureSettings = "tnum",
          ),
          color = priceColor,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickJumpBar(
  onJumpPopular: () -> Unit,
  onJumpHub: () -> Unit,
  onJumpMarket: () -> Unit,
  onJumpSaved: (() -> Unit)?,
  modifier: Modifier = Modifier,
) {
  val haptics = LocalHapticFeedback.current
  FlowRow(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    QuickJumpPill(
      label = "الأكثر شعبية",
      highlighted = true,
      tag = "quick_jump_popular",
      onClick = {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onJumpPopular()
      },
    )
    QuickJumpPill(
      label = "حاسبة الأوزان",
      highlighted = true,
      tag = "quick_jump_hub",
      onClick = {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onJumpHub()
      },
    )
    QuickJumpPill(
      label = "شارت TradingView",
      highlighted = false,
      tag = "quick_jump_market",
      onClick = {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onJumpMarket()
      },
    )
    if (onJumpSaved != null) {
      QuickJumpPill(
        label = "السجل المحفوظ",
        highlighted = false,
        tag = "quick_jump_saved",
        onClick = {
          haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          onJumpSaved()
        },
      )
    }
  }
}

@Composable
private fun QuickJumpPill(
  label: String,
  highlighted: Boolean,
  tag: String,
  onClick: () -> Unit,
) {
  val palette = LocalCalcPalette.current
  Box(
    modifier = Modifier
      .heightIn(min = 48.dp)
      .clip(RoundedCornerShape(10.dp))
      .background(if (highlighted) palette.accentTint else palette.cardInner)
      .border(
        width = 1.dp,
        color = if (highlighted) palette.accent.copy(alpha = 0.55f) else palette.border,
        shape = RoundedCornerShape(10.dp),
      )
      .clickable(onClick = onClick)
      .testTag(tag)
      .padding(horizontal = 12.dp, vertical = 10.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = if (highlighted) palette.accentHighlight else palette.textPrimary,
      fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium,
    )
  }
}

@Composable
fun PopularKaratsSpotlightCard(
  metal: MetalType,
  items: List<PopularKaratUi>,
  selectedGradeVal: String,
  onSelectPopularKarat: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  val haptics = LocalHapticFeedback.current
  if (items.isEmpty()) return

  val flagshipItems = items.take(2)
  val secondaryItems = items.drop(2)

  Column(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(18.dp))
      .background(
        Brush.verticalGradient(
          listOf(palette.elevated.copy(alpha = 0.98f), palette.cardInner.copy(alpha = 0.96f)),
        ),
      )
      .border(
        width = 1.4.dp,
        brush = Brush.verticalGradient(listOf(palette.accentHighlight.copy(alpha = 0.72f), palette.border)),
        shape = RoundedCornerShape(18.dp),
      )
      .royalCardFrame(palette, emphasized = true)
      .padding(14.dp)
      .testTag("popular_karats_spotlight"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
      ) {
        Icon(
          imageVector = Icons.Default.Star,
          contentDescription = "العيارات الأكثر شعبية",
          tint = palette.accentHighlight,
          modifier = Modifier.size(18.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = if (metal == MetalType.GOLD) "أسعار الذهب الأكثر شعبية (21 و 24)" else "أسعار الفضة الأكثر شعبية (999 و 925)",
            style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.5.sp),
            color = palette.accentHighlight,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "سعر الغرام المباشر والمثقال • اضغط على أي عيار للتسعير الفوري",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
            color = palette.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      flagshipItems.forEach { item ->
        val selected = item.grade.value == selectedGradeVal
        Column(
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 112.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(
              if (selected) Brush.verticalGradient(listOf(palette.accentTint, palette.surface))
              else Brush.verticalGradient(listOf(palette.surface.copy(alpha = 0.96f), palette.cardInner)),
            )
            .border(
              width = if (selected) 1.5.dp else 1.dp,
              color = if (selected) palette.accent else palette.accent.copy(alpha = 0.38f),
              shape = RoundedCornerShape(14.dp),
            )
            .clickable {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onSelectPopularKarat(item.grade.value)
            }
            .testTag("popular_karat_${item.grade.value}")
            .padding(10.dp),
          verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier = Modifier
                .clip(RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp, bottomStart = 12.dp, bottomEnd = 12.dp))
                .background(palette.accent)
                .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
              Text(
                text = item.grade.shortOpt,
                style = MaterialTheme.typography.labelMedium,
                color = palette.ingotInk,
                fontWeight = FontWeight.Bold,
              )
            }
            Text(
              text = if (selected) "مختار ✓" else "للغرام",
              style = MaterialTheme.typography.labelSmall,
              color = if (selected) palette.accentHighlight else palette.textMuted,
              fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            )
          }

          Text(
            text = item.subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = palette.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )

          CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text(
              text = item.usdPerGramText,
              style = MaterialTheme.typography.titleLarge.copy(
                fontFamily = MonoFontFamily,
                fontSize = 20.sp,
                fontFeatureSettings = "tnum",
              ),
              color = palette.accentHighlight,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
            )
            if (item.iqdPerGramText.isNotEmpty()) {
              Text(
                text = item.iqdPerGramText,
                style = MaterialTheme.typography.labelMedium.copy(
                  fontFamily = MonoFontFamily,
                  fontSize = 12.5.sp,
                  fontFeatureSettings = "tnum",
                ),
                color = palette.textPrimary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
              )
            }
          }

          if (item.benchmarkLabel != null && item.benchmarkUsdText != null) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(palette.cardInner.copy(alpha = 0.85f))
                .border(1.dp, palette.border.copy(alpha = 0.7f), RoundedCornerShape(9.dp))
                .padding(horizontal = 7.dp, vertical = 5.dp),
              verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
              Text(
                text = item.benchmarkLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = palette.accent,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
              )
              CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                  text = item.benchmarkUsdText,
                  style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = MonoFontFamily,
                    fontSize = 12.5.sp,
                    fontFeatureSettings = "tnum",
                  ),
                  color = palette.textPrimary,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                )
                if (!item.benchmarkIqdText.isNullOrEmpty()) {
                  Text(
                    text = item.benchmarkIqdText,
                    style = MaterialTheme.typography.labelSmall.copy(
                      fontFamily = MonoFontFamily,
                      fontSize = 11.sp,
                      fontFeatureSettings = "tnum",
                    ),
                    color = palette.textMuted,
                    maxLines = 1,
                  )
                }
              }
            }
          }
        }
      }
    }

    if (secondaryItems.isNotEmpty()) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        secondaryItems.forEach { item ->
          val selected = item.grade.value == selectedGradeVal
          Column(
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 64.dp)
              .clip(RoundedCornerShape(12.dp))
              .background(if (selected) palette.accentTint else palette.surface.copy(alpha = 0.88f))
              .border(
                width = if (selected) 1.3.dp else 1.dp,
                color = if (selected) palette.accent else palette.border,
                shape = RoundedCornerShape(12.dp),
              )
              .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSelectPopularKarat(item.grade.value)
              }
              .testTag("popular_karat_${item.grade.value}")
              .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = item.grade.shortOpt,
                style = MaterialTheme.typography.labelMedium,
                color = palette.accentHighlight,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = "للغرام",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted,
              )
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = item.usdPerGramText,
                  style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
                  color = palette.textPrimary,
                  fontWeight = FontWeight.Bold,
                )
                if (item.iqdPerGramText.isNotEmpty()) {
                  Text(
                    text = item.iqdPerGramText,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = palette.accent,
                    fontWeight = FontWeight.SemiBold,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}
