package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Restore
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.GoldSilverMath
import com.example.domain.MarketTimeUtils
import com.example.model.CachedMarketSnapshot
import com.example.model.ChartBaseline
import com.example.model.ChartTimeframe
import com.example.model.ConnectionMode
import com.example.model.MarketSessionInfo
import com.example.model.MetalState
import com.example.model.MetalType
import com.example.model.OunceComparisonSideUi
import com.example.model.PricePulse
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.GoldInk
import com.example.ui.theme.LocalCalcPalette
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.SilverAccent
import com.example.ui.theme.SilverHighlight
import com.example.ui.theme.SilverInk
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.TrendDown
import com.example.ui.theme.TrendDownBg
import com.example.ui.theme.TrendDownBorder
import com.example.ui.theme.TrendUp
import com.example.ui.theme.TrendUpBg
import com.example.ui.theme.TrendUpBorder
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
    verticalAlignment = Alignment.Top,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = "حاسبة الذهب والفضة",
        style = MaterialTheme.typography.displaySmall,
        color = palette.accentHighlight,
      )
      Text(
        text = "تسعير مباشر لحظي مع ذاكرة تخزين مؤقت للعمل بدون إنترنت، مقارنة الإغلاق السابق، ومواقيت البورصة بتوقيت بغداد.",
        style = MaterialTheme.typography.bodySmall,
        color = palette.textMuted,
      )
    }
    Spacer(Modifier.width(10.dp))
    Row(
      modifier = Modifier
        .heightIn(min = 48.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(palette.surface)
        .border(1.dp, palette.border, RoundedCornerShape(10.dp))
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
        tint = palette.textMuted,
        modifier = Modifier.size(18.dp),
      )
      Text(
        text = "تفريغ",
        style = MaterialTheme.typography.labelMedium,
        color = palette.textMuted,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiveSyncBanner(
  connectionMode: ConnectionMode,
  isOnline: Boolean,
  isFetchingNow: Boolean,
  statusMessage: String,
  autoSync: Boolean,
  pollSec: Int,
  lastSyncTime: String,
  cachedSnapshot: CachedMarketSnapshot,
  cacheAgeText: String,
  activeMetal: MetalType,
  goldOz: Double?,
  silverOz: Double?,
  pulse: PricePulse,
  onSelectPollSec: (Int) -> Unit,
  onToggleAutoSync: () -> Unit,
  onManualRefresh: () -> Unit,
  onRestoreCachedPrices: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  val haptics = LocalHapticFeedback.current
  val infiniteTransition = rememberInfiniteTransition(label = "pulse")
  val pulseAlpha by infiniteTransition.animateFloat(
    initialValue = 1f,
    targetValue = 0.35f,
    animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
    label = "pulseAlpha",
  )
  val spinAngle by infiniteTransition.animateFloat(
    initialValue = 0f,
    targetValue = 360f,
    animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
    label = "refreshSpin",
  )

  val dotColor = when (connectionMode) {
    ConnectionMode.ONLINE -> TrendUp
    ConnectionMode.LOADING -> palette.accent
    ConnectionMode.OFFLINE, ConnectionMode.MANUAL_PAUSED -> StatusWarning
  }

  val cachedDiffersFromCurrent = remember(cachedSnapshot, goldOz, silverOz) {
    val gDiff = cachedSnapshot.goldOzUsd != null && (goldOz == null || abs(cachedSnapshot.goldOzUsd - goldOz) > 0.01)
    val sDiff = cachedSnapshot.silverOzUsd != null && (silverOz == null || abs(cachedSnapshot.silverOzUsd - silverOz) > 0.01)
    gDiff || sDiff
  }

  Column(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(16.dp))
      .background(
        Brush.verticalGradient(
          listOf(palette.surface.copy(alpha = 0.96f), palette.cardInner.copy(alpha = 0.94f)),
        ),
      )
      .border(
        width = 1.dp,
        brush = Brush.verticalGradient(listOf(palette.accent.copy(alpha = 0.35f), palette.border)),
        shape = RoundedCornerShape(16.dp),
      )
      .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    // Status row with network icon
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
        Box(
          modifier = Modifier
            .size(10.dp)
            .alpha(if (connectionMode == ConnectionMode.ONLINE || connectionMode == ConnectionMode.LOADING) pulseAlpha else 1f)
            .clip(CircleShape)
            .background(dotColor),
        )
        Text(
          text = statusMessage,
          style = MaterialTheme.typography.labelMedium,
          color = palette.textPrimary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Spacer(Modifier.width(6.dp))
      Icon(
        imageVector = if (isOnline) Icons.Default.CloudDone else Icons.Default.CloudOff,
        contentDescription = if (isOnline) "متصل بالإنترنت" else "غير متصل بالإنترنت",
        tint = if (isOnline) TrendUp else StatusWarning,
        modifier = Modifier.size(18.dp),
      )
    }

    // Controls row
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier
          .clip(RoundedCornerShape(9.dp))
          .background(palette.cardInner)
          .border(1.dp, palette.border, RoundedCornerShape(9.dp))
          .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
      ) {
        listOf(1, 5).forEach { sec ->
          val active = pollSec == sec
          Box(
            modifier = Modifier
              .heightIn(min = 48.dp)
              .clip(RoundedCornerShape(7.dp))
              .background(if (active) palette.accentTint else Color.Transparent)
              .then(if (active) Modifier.border(1.dp, palette.accent.copy(alpha = 0.5f), RoundedCornerShape(7.dp)) else Modifier)
              .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSelectPollSec(sec)
              }
              .testTag("poll_rate_${sec}s")
              .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = "${sec}ث",
              style = MaterialTheme.typography.labelMedium,
              color = if (active) palette.accentHighlight else palette.textMuted,
            )
          }
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
          modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (autoSync) TrendUpBg else palette.border.copy(alpha = 0.45f))
            .border(1.dp, if (autoSync) TrendUp else palette.border, RoundedCornerShape(9.dp))
            .clickable {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onToggleAutoSync()
            }
            .testTag("toggle_auto_sync_button")
            .padding(horizontal = 10.dp, vertical = 10.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = if (autoSync) "تلقائي: مفعّل" else "تلقائي: متوقف",
            style = MaterialTheme.typography.labelMedium,
            color = if (autoSync) TrendUp else palette.textPrimary,
          )
        }

        Row(
          modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(palette.border.copy(alpha = 0.5f))
            .border(1.dp, palette.border, RoundedCornerShape(9.dp))
            .clickable {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onManualRefresh()
            }
            .testTag("manual_refresh_button")
            .padding(horizontal = 10.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            imageVector = Icons.Default.Refresh,
            contentDescription = "تحديث الأسعار الآن",
            tint = palette.textPrimary,
            modifier = Modifier
              .size(16.dp)
              .rotate(if (isFetchingNow) spinAngle else 0f),
          )
          Text(
            text = "تحديث",
            style = MaterialTheme.typography.labelMedium,
            color = palette.textPrimary,
          )
        }
      }
    }

    // Explicit Offline / Cache Card
    AnimatedVisibility(visible = cachedSnapshot.hasAnyPrice && (!isOnline || !autoSync || cachedDiffersFromCurrent)) {
      val activeCachedSource = if (activeMetal == MetalType.GOLD) cachedSnapshot.goldSource else cachedSnapshot.silverSource
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(10.dp))
          .background(StatusWarning.copy(alpha = 0.11f))
          .border(1.dp, StatusWarning.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
          .padding(horizontal = 10.dp, vertical = 8.dp)
          .testTag("offline_cache_banner"),
        verticalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Default.History,
              contentDescription = "ذاكرة التخزين المؤقت",
              tint = StatusWarning,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = if (!isOnline) "عرض الأسعار من ذاكرة التخزين المؤقت" else "آخر أسعار مخزّنة من الإنترنت",
              style = MaterialTheme.typography.labelMedium,
              color = StatusWarning,
              fontWeight = FontWeight.Bold,
            )
          }
          if (cacheAgeText.isNotEmpty()) {
            Text(
              text = cacheAgeText,
              style = MaterialTheme.typography.labelSmall,
              color = palette.accentHighlight,
              fontWeight = FontWeight.SemiBold,
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = "تاريخ آخر تحديث: ${cachedSnapshot.fetchedAtFormatted.ifBlank { lastSyncTime }}",
              style = MaterialTheme.typography.labelSmall,
              color = palette.textPrimary,
            )
            if (!activeCachedSource.isNullOrBlank()) {
              Text(
                text = "المصدر المحفوظ: $activeCachedSource",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = palette.textMuted,
              )
            }
          }

          if (cachedDiffersFromCurrent) {
            Spacer(Modifier.width(8.dp))
            Row(
              modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(palette.accentTint)
                .border(1.dp, palette.accent, RoundedCornerShape(8.dp))
                .clickable {
                  haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  onRestoreCachedPrices()
                }
                .testTag("restore_cache_button")
                .padding(horizontal = 10.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                imageVector = Icons.Default.Restore,
                contentDescription = "استعادة سعر الكاش",
                tint = palette.accentHighlight,
                modifier = Modifier.size(14.dp),
              )
              Text(
                text = "استعادة الكاش",
                style = MaterialTheme.typography.labelSmall,
                color = palette.accentHighlight,
                fontWeight = FontWeight.Bold,
              )
            }
          }
        }
      }
    }

    HorizontalDivider(color = palette.border.copy(alpha = 0.55f))

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      val syncDisplay = when {
        cachedSnapshot.fetchedAtFormatted.isNotBlank() && cacheAgeText.isNotBlank() ->
          "آخر تحديث: ${cachedSnapshot.fetchedAtFormatted} ($cacheAgeText)"
        lastSyncTime.isNotBlank() ->
          "آخر تحديث: $lastSyncTime"
        else ->
          "آخر تحديث: بانتظار الاتصال الأول"
      }
      Text(
        text = syncDisplay,
        style = MaterialTheme.typography.labelSmall,
        color = palette.textMuted,
        modifier = Modifier.weight(1f),
      )
      Spacer(Modifier.width(8.dp))
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        val goldColor by animateColorAsState(
          targetValue = when {
            pulse.goldDirection > 0 -> TrendUp
            pulse.goldDirection < 0 -> TrendDown
            else -> palette.accentHighlight
          },
          label = "goldTickColor",
        )
        val silverColor by animateColorAsState(
          targetValue = when {
            pulse.silverDirection > 0 -> TrendUp
            pulse.silverDirection < 0 -> TrendDown
            else -> palette.accentHighlight
          },
          label = "silverTickColor",
        )
        val silverDec = if (silverOz != null && abs(silverOz * 100.0 - kotlin.math.round(silverOz * 100.0)) >= 0.05) 3 else 2
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "XAU: ${if (goldOz != null) "$${MarketTimeUtils.formatNumber(goldOz, 2)}" else "—"}",
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
            color = goldColor,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "XAG: ${if (silverOz != null) "$${MarketTimeUtils.formatNumber(silverOz, silverDec)}" else "—"}",
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
            color = silverColor,
            fontWeight = FontWeight.Bold,
          )
        }
      }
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
fun DailyPerformanceCard(
  activeMetal: MetalType,
  metalState: MetalState,
  fxRate: Double?,
  sessionInfo: MarketSessionInfo,
  chartTimeframe: ChartTimeframe,
  chartBaseline: ChartBaseline,
  isFetchingChartHistory: Boolean = false,
  isOnline: Boolean = true,
  onPrevCloseChange: (String) -> Unit,
  onCmpGradeChange: (String) -> Unit,
  onSelectTimeframe: (ChartTimeframe) -> Unit,
  onSelectBaseline: (ChartBaseline) -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  val validFx = fxRate?.takeIf { it.isFinite() && it > 0.0 }
  val curOz = MarketTimeUtils.parsePositive(metalState.ozInput)
  val openOz = GoldSilverMath.effectiveOpenOz(metalState)
  val prevCloseOz = GoldSilverMath.effectivePrevCloseOz(metalState)
  val highOz = listOfNotNull(metalState.highOz, curOz).maxOrNull()
  val lowOz = listOfNotNull(metalState.lowOz, curOz).minOrNull()

  val ouncePerf = remember(activeMetal, metalState, validFx) {
    GoldSilverMath.computeOuncePerformance(activeMetal, metalState, validFx)
  }

  val gramCmp = remember(activeMetal, metalState, validFx) {
    GoldSilverMath.computeGramComparison(activeMetal, metalState, validFx)
  }

  Column(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(16.dp))
      .background(
        Brush.verticalGradient(
          listOf(palette.surface.copy(alpha = 0.96f), palette.cardInner.copy(alpha = 0.92f)),
        ),
      )
      .border(
        width = 1.dp,
        brush = Brush.verticalGradient(listOf(palette.accent.copy(alpha = 0.28f), palette.border)),
        shape = RoundedCornerShape(16.dp),
      )
      .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    // Card Header + Current Price (USD + IQD) + Market Open Badge
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.Top,
    ) {
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = "أداء ${activeMetal.arabicName} اليومي (دولار ودينار)",
          style = MaterialTheme.typography.titleSmall,
          color = palette.textPrimary,
        )
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = ouncePerf.curUsdText,
              style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
              color = palette.accentHighlight,
              fontWeight = FontWeight.Bold,
            )
            if (ouncePerf.curIqdText.isNotEmpty()) {
              Text(
                text = "• ${ouncePerf.curIqdText}",
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                color = palette.textPrimary,
                fontWeight = FontWeight.SemiBold,
              )
            }
          }
        }
      }

      Box(
        modifier = Modifier
          .clip(RoundedCornerShape(999.dp))
          .background(if (sessionInfo.isOpen) TrendUpBg else palette.textMuted.copy(alpha = 0.14f))
          .border(1.dp, if (sessionInfo.isOpen) TrendUpBorder else palette.textMuted.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
          .padding(horizontal = 10.dp, vertical = 5.dp),
      ) {
        Text(
          text = sessionInfo.badgeText,
          style = MaterialTheme.typography.labelSmall,
          color = if (sessionInfo.isOpen) TrendUp else palette.textMuted,
          fontWeight = FontWeight.Bold,
        )
      }
    }

    // Market Session Baghdad / UTC Box
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(10.dp))
        .background(palette.cardInner.copy(alpha = 0.75f))
        .border(1.dp, palette.border.copy(alpha = 0.72f), RoundedCornerShape(10.dp))
        .padding(9.dp),
      verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = sessionInfo.phaseDescription,
          style = MaterialTheme.typography.labelSmall,
          color = palette.textMuted,
          modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
          text = sessionInfo.iraqClockText,
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
          color = palette.accentHighlight,
          fontWeight = FontWeight.SemiBold,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        SessionTimeMiniBox(
          title = "فتح البورصة الأسبوعي",
          iraq = sessionInfo.openIraqLabel,
          utc = sessionInfo.openUtcLabel,
          modifier = Modifier.weight(1f),
        )
        SessionTimeMiniBox(
          title = "إغلاق البورصة الأسبوعي",
          iraq = sessionInfo.closeIraqLabel,
          utc = sessionInfo.closeUtcLabel,
          modifier = Modifier.weight(1f),
        )
      }
    }

    // Ounce Comparison: Current vs Session Open AND Current vs Previous Close (USD + IQD)
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OunceDiffTile(
        title = "مقابل افتتاح اليوم",
        refTitle = "سعر الافتتاح:",
        side = ouncePerf.vsOpen,
        modifier = Modifier.weight(1f),
      )
      OunceDiffTile(
        title = "مقابل الإغلاق السابق",
        refTitle = "الإغلاق السابق:",
        side = ouncePerf.vsPrevClose,
        modifier = Modifier.weight(1f),
      )
    }

    // Gram Comparison vs Previous Close
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(11.dp))
        .background(palette.cardInner.copy(alpha = 0.85f))
        .border(1.dp, palette.border.copy(alpha = 0.85f), RoundedCornerShape(11.dp))
        .padding(10.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = "مقارنة الغرام: اليوم مقابل الإغلاق السابق",
        style = MaterialTheme.typography.labelMedium,
        color = palette.accentHighlight,
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        GradeCompactDropdown(
          metal = activeMetal,
          selectedGradeVal = metalState.cmpGradeVal,
          onSelect = onCmpGradeChange,
        )

        Column(horizontalAlignment = Alignment.End) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = "أونصة الإغلاق: $",
              style = MaterialTheme.typography.labelSmall,
              color = palette.textMuted,
            )
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
              BasicTextField(
                value = metalState.prevCloseOzInput,
                onValueChange = onPrevCloseChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                textStyle = MaterialTheme.typography.labelMedium.copy(
                  fontFamily = MonoFontFamily,
                  color = palette.textPrimary,
                  textAlign = TextAlign.End,
                ),
                cursorBrush = SolidColor(palette.accent),
                modifier = Modifier
                  .width(92.dp)
                  .heightIn(min = 48.dp)
                  .clip(RoundedCornerShape(7.dp))
                  .background(palette.surface)
                  .border(1.dp, palette.border, RoundedCornerShape(7.dp))
                  .padding(horizontal = 8.dp, vertical = 12.dp)
                  .testTag("prev_close_oz_input"),
                decorationBox = { inner ->
                  if (metalState.prevCloseOzInput.isEmpty()) {
                    Text(
                      text = prevCloseOz?.let { MarketTimeUtils.formatFixedInput(it, 2) } ?: "تلقائي",
                      style = MaterialTheme.typography.labelSmall,
                      color = palette.textMuted.copy(alpha = 0.7f),
                      textAlign = TextAlign.End,
                      modifier = Modifier.fillMaxWidth(),
                    )
                  }
                  inner()
                },
              )
            }
          }
          if (prevCloseOz != null && validFx != null) {
            Text(
              text = "يعادل ${MarketTimeUtils.formatNumber(prevCloseOz * validFx, 0)} د.ع",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
              color = palette.textMuted,
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        GramCmpCol(
          title = "سعر الغرام عند الإغلاق",
          usd = gramCmp.prevUsdText,
          iqd = gramCmp.prevIqdText,
          trendSign = 0,
          modifier = Modifier.weight(1f),
        )
        GramCmpCol(
          title = "سعر الغرام اليوم",
          usd = gramCmp.nowUsdText,
          iqd = gramCmp.nowIqdText,
          trendSign = 0,
          modifier = Modifier.weight(1f),
        )
        GramCmpCol(
          title = "فارق الغرام",
          usd = gramCmp.diffUsdText,
          iqd = gramCmp.diffIqdText,
          trendSign = gramCmp.trendSign,
          modifier = Modifier.weight(1f),
        )
      }
    }

    // Day High / Low Range Bar (USD + IQD)
    val rangeDec = if (activeMetal == MetalType.SILVER && ((lowOz != null && abs(lowOz * 100 - kotlin.math.round(lowOz * 100)) >= 0.05) || (highOz != null && abs(highOz * 100 - kotlin.math.round(highOz * 100)) >= 0.05))) 3 else 2
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Column(horizontalAlignment = Alignment.Start) {
          Text(
            text = "أدنى: ${if (lowOz != null) "$${MarketTimeUtils.formatNumber(lowOz, rangeDec)}" else "—"}",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
            color = palette.textMuted,
          )
          if (lowOz != null && validFx != null) {
            Text(
              text = "${MarketTimeUtils.formatNumber(lowOz * validFx, 0)} د.ع",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
              color = palette.textMuted.copy(alpha = 0.8f),
            )
          }
        }
        val ratio = if (highOz != null && lowOz != null && curOz != null && (highOz - lowOz) > activeMetal.deltaThreshold) {
          ((curOz - lowOz) / (highOz - lowOz)).toFloat().coerceIn(0f, 1f)
        } else 0.5f

        Box(
          modifier = Modifier
            .weight(1f)
            .height(8.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(palette.cardInner)
            .border(1.dp, palette.border.copy(alpha = 0.65f), RoundedCornerShape(999.dp)),
        ) {
          Box(
            modifier = Modifier
              .fillMaxWidth(ratio.coerceAtLeast(0.04f))
              .height(8.dp)
              .clip(RoundedCornerShape(999.dp))
              .background(Brush.horizontalGradient(listOf(TrendDown, palette.accent, TrendUp))),
          )
        }
        Column(horizontalAlignment = Alignment.End) {
          Text(
            text = "أعلى: ${if (highOz != null) "$${MarketTimeUtils.formatNumber(highOz, rangeDec)}" else "—"}",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
            color = palette.textMuted,
          )
          if (highOz != null && validFx != null) {
            Text(
              text = "${MarketTimeUtils.formatNumber(highOz * validFx, 0)} د.ع",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
              color = palette.textMuted.copy(alpha = 0.8f),
            )
          }
        }
      }
    }

    // Interactive Chart
    PriceChartSection(
      metal = activeMetal,
      fxRate = validFx,
      series = metalState.series,
      intradaySeries = metalState.intradaySeries,
      intradayHistorySource = metalState.intradayHistorySource,
      weeklySeries = metalState.weeklySeries,
      weeklyHistorySource = metalState.weeklyHistorySource,
      isFetchingChartHistory = isFetchingChartHistory,
      isOnline = isOnline,
      currentPrice = curOz,
      openPrice = openOz,
      weeklyOpenPrice = metalState.weeklyOpenOz,
      weeklyPrevClosePrice = metalState.weeklyPrevCloseOz,
      prevClosePrice = prevCloseOz,
      prevCloseAuto = metalState.prevCloseAuto,
      timeframe = chartTimeframe,
      baseline = chartBaseline,
      onSelectTimeframe = onSelectTimeframe,
      onSelectBaseline = onSelectBaseline,
    )
  }
}

@Composable
private fun SessionTimeMiniBox(
  title: String,
  iraq: String,
  utc: String,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  Column(
    modifier = modifier
      .clip(RoundedCornerShape(8.dp))
      .background(palette.surface.copy(alpha = 0.78f))
      .border(1.dp, palette.border.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
      .padding(horizontal = 8.dp, vertical = 6.dp),
    verticalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    Text(text = title, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = palette.textMuted)
    Text(text = iraq, style = MaterialTheme.typography.labelSmall, color = palette.textPrimary, fontWeight = FontWeight.Bold)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
      Text(text = utc, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = palette.accent)
    }
  }
}

@Composable
private fun OunceDiffTile(
  title: String,
  refTitle: String,
  side: OunceComparisonSideUi,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  val bg = when {
    side.trendSign > 0 -> TrendUpBg
    side.trendSign < 0 -> TrendDownBg
    else -> palette.cardInner.copy(alpha = 0.78f)
  }
  val bd = when {
    side.trendSign > 0 -> TrendUpBorder
    side.trendSign < 0 -> TrendDownBorder
    else -> palette.border.copy(alpha = 0.75f)
  }
  val fg = when {
    side.trendSign > 0 -> TrendUp
    side.trendSign < 0 -> TrendDown
    else -> palette.textMuted
  }

  Column(
    modifier = modifier
      .clip(RoundedCornerShape(10.dp))
      .background(bg)
      .border(1.dp, bd, RoundedCornerShape(10.dp))
      .padding(horizontal = 8.dp, vertical = 8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(3.dp),
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.labelSmall,
      color = palette.textPrimary,
      fontWeight = FontWeight.Bold,
      textAlign = TextAlign.Center,
    )
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
      Text(
        text = "${side.diffUsdText}${if (side.diffPctText.isNotEmpty()) " (${side.diffPctText})" else ""}",
        style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
        color = fg,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
      )
      if (side.diffIqdText.isNotEmpty()) {
        Text(
          text = side.diffIqdText,
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 10.sp),
          color = fg,
          fontWeight = FontWeight.SemiBold,
          textAlign = TextAlign.Center,
        )
      }
    }
    HorizontalDivider(color = palette.border.copy(alpha = 0.45f), modifier = Modifier.padding(vertical = 2.dp))
    Text(
      text = refTitle,
      style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
      color = palette.textMuted,
      textAlign = TextAlign.Center,
    )
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
      Text(
        text = side.refUsdText,
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
        color = palette.textPrimary,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center,
      )
      if (side.refIqdText.isNotEmpty()) {
        Text(
          text = side.refIqdText,
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
          color = palette.textMuted,
          textAlign = TextAlign.Center,
        )
      }
    }
  }
}

@Composable
private fun GradeCompactDropdown(
  metal: MetalType,
  selectedGradeVal: String,
  onSelect: (String) -> Unit,
) {
  val palette = LocalCalcPalette.current
  var expanded by remember { mutableStateOf(false) }
  val selected = metal.grades.find { it.value == selectedGradeVal } ?: metal.grades.first()

  Box {
    Row(
      modifier = Modifier
        .heightIn(min = 48.dp)
        .clip(RoundedCornerShape(8.dp))
        .background(palette.surface)
        .border(1.dp, palette.border, RoundedCornerShape(8.dp))
        .clickable { expanded = true }
        .testTag("cmp_grade_dropdown")
        .padding(horizontal = 10.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(text = selected.shortOpt, style = MaterialTheme.typography.labelMedium, color = palette.textPrimary)
      Icon(imageVector = Icons.Default.ArrowDropDown, contentDescription = "اختيار العيار للمقارنة", tint = palette.textMuted)
    }
    DropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
      modifier = Modifier.background(palette.surface),
    ) {
      metal.grades.forEach { g ->
        DropdownMenuItem(
          text = { Text(text = g.shortOpt, color = palette.textPrimary) },
          onClick = {
            expanded = false
            onSelect(g.value)
          },
        )
      }
    }
  }
}

@Composable
private fun GramCmpCol(
  title: String,
  usd: String,
  iqd: String,
  trendSign: Int,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  val bg = when {
    trendSign > 0 -> TrendUpBg
    trendSign < 0 -> TrendDownBg
    else -> palette.surface.copy(alpha = 0.72f)
  }
  val bd = when {
    trendSign > 0 -> TrendUpBorder
    trendSign < 0 -> TrendDownBorder
    else -> palette.border.copy(alpha = 0.7f)
  }
  val fg = when {
    trendSign > 0 -> TrendUp
    trendSign < 0 -> TrendDown
    else -> palette.textPrimary
  }

  Column(
    modifier = modifier
      .clip(RoundedCornerShape(8.dp))
      .background(bg)
      .border(1.dp, bd, RoundedCornerShape(8.dp))
      .padding(horizontal = 6.dp, vertical = 7.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
      color = palette.textMuted,
      textAlign = TextAlign.Center,
    )
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
      Text(
        text = usd,
        style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
        color = fg,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
      )
      if (iqd.isNotEmpty()) {
        Text(
          text = iqd,
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
          color = if (trendSign == 0) palette.textMuted else fg,
          textAlign = TextAlign.Center,
        )
      }
    }
  }
}
