package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Star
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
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
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      modifier = Modifier.weight(1f),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // Luxury Metallic Bullion Emblem Crest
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
          text = "تسعير البورصة العالمية المباشر • معايير السبائك والهامش السعري بتوقيت بغداد",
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
      .clip(RoundedCornerShape(18.dp))
      .background(
        Brush.verticalGradient(
          listOf(palette.elevated.copy(alpha = 0.96f), palette.cardInner.copy(alpha = 0.96f)),
        ),
      )
      .border(
        width = 1.1.dp,
        brush = Brush.verticalGradient(listOf(palette.accent.copy(alpha = 0.42f), palette.border)),
        shape = RoundedCornerShape(18.dp),
      )
      .padding(13.dp),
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

private enum class PerformanceScopeTab(val label: String) {
  BOTH("يومي وأسبوعي"),
  DAILY("اليومي"),
  WEEKLY("الأسبوعي"),
}

@OptIn(ExperimentalLayoutApi::class)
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
  onWeeklyPrevCloseChange: (String) -> Unit = {},
  onCmpGradeChange: (String) -> Unit,
  onSelectTimeframe: (ChartTimeframe) -> Unit,
  onSelectBaseline: (ChartBaseline) -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  val haptics = LocalHapticFeedback.current
  val validFx = fxRate?.takeIf { it.isFinite() && it > 0.0 }
  val curOz = MarketTimeUtils.parsePositive(metalState.ozInput)
  val openOz = GoldSilverMath.effectiveOpenOz(metalState)
  val prevCloseOz = GoldSilverMath.effectivePrevCloseOz(metalState)
  val weeklyPrevCloseOz = GoldSilverMath.effectiveWeeklyPrevCloseOz(metalState)
  val highOz = listOfNotNull(metalState.highOz, curOz).maxOrNull()
  val lowOz = listOfNotNull(metalState.lowOz, curOz).minOrNull()
  val weeklyHighOz = listOfNotNull(metalState.weeklyHighOz, curOz).maxOrNull()
  val weeklyLowOz = listOfNotNull(metalState.weeklyLowOz, curOz).minOrNull()

  var scopeTab by remember { mutableStateOf(PerformanceScopeTab.BOTH) }

  val ouncePerf = remember(activeMetal, metalState, validFx) {
    GoldSilverMath.computeOuncePerformance(activeMetal, metalState, validFx)
  }

  val gramCmp = remember(activeMetal, metalState, validFx) {
    GoldSilverMath.computeGramComparison(activeMetal, metalState, validFx)
  }

  val liveRefLabel = if (sessionInfo.isOpen) "السعر المباشر" else "آخر سعر توقف عنده السوق"
  val liveRefShort = if (sessionInfo.isOpen) "المباشر" else "آخر توقف"

  Column(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(18.dp))
      .background(
        Brush.verticalGradient(
          listOf(palette.elevated.copy(alpha = 0.96f), palette.cardInner.copy(alpha = 0.95f)),
        ),
      )
      .border(
        width = 1.1.dp,
        brush = Brush.verticalGradient(listOf(palette.accent.copy(alpha = 0.42f), palette.border)),
        shape = RoundedCornerShape(18.dp),
      )
      .padding(13.dp),
    verticalArrangement = Arrangement.spacedBy(11.dp),
  ) {
    // Card Header + Live / Last Stopped Reference + Market Open Badge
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
          text = "أداء ${activeMetal.arabicName} — الافتتاح والإغلاق اليومي والأسبوعي",
          style = MaterialTheme.typography.titleSmall,
          color = palette.textPrimary,
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = "$liveRefLabel:",
            style = MaterialTheme.typography.labelSmall,
            color = if (sessionInfo.isOpen) TrendUp else palette.accentHighlight,
            fontWeight = FontWeight.Bold,
          )
          CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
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
      }

      Spacer(Modifier.width(6.dp))
      Box(
        modifier = Modifier
          .clip(RoundedCornerShape(999.dp))
          .background(if (sessionInfo.isOpen) TrendUpBg else StatusWarning.copy(alpha = 0.14f))
          .border(1.dp, if (sessionInfo.isOpen) TrendUpBorder else StatusWarning.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
          .padding(horizontal = 10.dp, vertical = 5.dp),
      ) {
        Text(
          text = sessionInfo.badgeText,
          style = MaterialTheme.typography.labelSmall,
          color = if (sessionInfo.isOpen) TrendUp else StatusWarning,
          fontWeight = FontWeight.Bold,
        )
      }
    }

    // Market Session Baghdad / UTC Box
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .background(palette.cardInner.copy(alpha = 0.78f))
        .border(1.dp, palette.border.copy(alpha = 0.75f), RoundedCornerShape(12.dp))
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

    // Scope Switcher: Daily & Weekly / Daily / Weekly
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(11.dp))
        .background(palette.cardInner)
        .border(1.dp, palette.border.copy(alpha = 0.8f), RoundedCornerShape(11.dp))
        .padding(3.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      PerformanceScopeTab.entries.forEach { tab ->
        val selected = scopeTab == tab
        Box(
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) palette.accentTint else Color.Transparent)
            .then(
              if (selected) Modifier.border(1.dp, palette.accent.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
              else Modifier,
            )
            .clickable {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              scopeTab = tab
            }
            .testTag("perf_scope_${tab.name.lowercase()}")
            .padding(horizontal = 6.dp, vertical = 8.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = tab.label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) palette.accentHighlight else palette.textMuted,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.Center,
          )
        }
      }
    }

    // DAILY PANEL: Open, Close, Difference between Open & Close + Comparison with Live / Last Stop
    if (scopeTab == PerformanceScopeTab.BOTH || scopeTab == PerformanceScopeTab.DAILY) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(13.dp))
          .background(palette.cardInner.copy(alpha = 0.86f))
          .border(1.dp, palette.accent.copy(alpha = 0.25f), RoundedCornerShape(13.dp))
          .padding(10.dp)
          .testTag("daily_open_close_panel"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "الأداء اليومي (الافتتاح والإغلاق اليومي)",
            style = MaterialTheme.typography.labelMedium,
            color = palette.accentHighlight,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "مقارنة مع $liveRefShort",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = palette.textMuted,
          )
        }

        // Open | Close | Gap/Diff between Open & Close
        OpenCloseGapRow(
          openTitle = "الافتتاح اليومي",
          openUsd = ouncePerf.dailyOpenUsdText,
          openIqd = ouncePerf.dailyOpenIqdText,
          closeTitle = "الإغلاق اليومي السابق",
          closeUsd = ouncePerf.dailyCloseUsdText,
          closeIqd = ouncePerf.dailyCloseIqdText,
          gapTitle = "الفرق (افتتاح ↔ إغلاق)",
          gapSide = ouncePerf.dailyOpenVsClose,
        )

        // Compare Live / Last Stopped against Daily Open and Daily Close
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OunceDiffTile(
            title = "مقارنة $liveRefShort مع الافتتاح اليومي",
            refTitle = "الافتتاح اليومي:",
            side = ouncePerf.vsOpen,
            modifier = Modifier.weight(1f),
          )
          OunceDiffTile(
            title = "مقارنة $liveRefShort مع الإغلاق اليومي",
            refTitle = "الإغلاق اليومي:",
            side = ouncePerf.vsPrevClose,
            modifier = Modifier.weight(1f),
          )
        }

        // Daily High / Low Range Bar
        RangeAmplitudeBar(
          label = "نطاق اليوم",
          activeMetal = activeMetal,
          lowOz = lowOz,
          highOz = highOz,
          curOz = curOz,
          validFx = validFx,
        )
      }
    }

    // WEEKLY PANEL: Weekly Open, Weekly Close, Difference between Open & Close + Comparison with Live / Last Stop
    if (scopeTab == PerformanceScopeTab.BOTH || scopeTab == PerformanceScopeTab.WEEKLY) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(13.dp))
          .background(palette.cardInner.copy(alpha = 0.86f))
          .border(1.dp, palette.closeLine.copy(alpha = 0.30f), RoundedCornerShape(13.dp))
          .padding(10.dp)
          .testTag("weekly_open_close_panel"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = "الأداء الأسبوعي (الافتتاح والإغلاق الأسبوعي)",
              style = MaterialTheme.typography.labelMedium,
              color = palette.closeLine,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "مقارنة الافتتاح والإغلاق الأسبوعي مع $liveRefLabel",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
              color = palette.textMuted,
            )
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = "إغلاق الأسبوع: $",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
              color = palette.textMuted,
            )
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
              BasicTextField(
                value = metalState.weeklyPrevCloseOzInput,
                onValueChange = onWeeklyPrevCloseChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                textStyle = MaterialTheme.typography.labelMedium.copy(
                  fontFamily = MonoFontFamily,
                  color = palette.textPrimary,
                  textAlign = TextAlign.End,
                ),
                cursorBrush = SolidColor(palette.closeLine),
                modifier = Modifier
                  .width(92.dp)
                  .heightIn(min = 48.dp)
                  .clip(RoundedCornerShape(8.dp))
                  .background(palette.surface)
                  .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                  .padding(horizontal = 8.dp, vertical = 12.dp)
                  .testTag("weekly_prev_close_oz_input"),
                decorationBox = { inner ->
                  if (metalState.weeklyPrevCloseOzInput.isEmpty()) {
                    val dec = if (activeMetal == MetalType.SILVER) 3 else 2
                    Text(
                      text = weeklyPrevCloseOz?.let { MarketTimeUtils.formatFixedInput(it, dec) } ?: "تلقائي",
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
        }

        OpenCloseGapRow(
          openTitle = "الافتتاح الأسبوعي",
          openUsd = ouncePerf.weeklyOpenUsdText,
          openIqd = ouncePerf.weeklyOpenIqdText,
          closeTitle = "الإغلاق الأسبوعي السابق",
          closeUsd = ouncePerf.weeklyCloseUsdText,
          closeIqd = ouncePerf.weeklyCloseIqdText,
          gapTitle = "الفرق (افتتاح ↔ إغلاق)",
          gapSide = ouncePerf.weeklyOpenVsClose,
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OunceDiffTile(
            title = "مقارنة $liveRefShort مع الافتتاح الأسبوعي",
            refTitle = "الافتتاح الأسبوعي:",
            side = ouncePerf.vsWeeklyOpen,
            modifier = Modifier.weight(1f),
          )
          OunceDiffTile(
            title = "مقارنة $liveRefShort مع الإغلاق الأسبوعي",
            refTitle = "الإغلاق الأسبوعي:",
            side = ouncePerf.vsWeeklyPrevClose,
            modifier = Modifier.weight(1f),
          )
        }

        RangeAmplitudeBar(
          label = "نطاق الأسبوع",
          activeMetal = activeMetal,
          lowOz = weeklyLowOz,
          highOz = weeklyHighOz,
          curOz = curOz,
          validFx = validFx,
        )
      }
    }

    // Gram Comparison vs Previous Close
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .background(palette.cardInner.copy(alpha = 0.85f))
        .border(1.dp, palette.border.copy(alpha = 0.85f), RoundedCornerShape(12.dp))
        .padding(10.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = "مقارنة الغرام: اليوم مقابل الإغلاق السابق",
        style = MaterialTheme.typography.labelMedium,
        color = palette.accentHighlight,
      )

      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        GradeCompactSelectorPills(
          metal = activeMetal,
          selectedGradeVal = metalState.cmpGradeVal,
          onSelect = onCmpGradeChange,
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "أونصة الإغلاق المرجعية",
              style = MaterialTheme.typography.labelSmall,
              color = palette.textMuted,
            )
            if (prevCloseOz != null && validFx != null) {
              Text(
                text = "يعادل ${MarketTimeUtils.formatNumber(prevCloseOz * validFx, 0)} د.ع",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = palette.textMuted,
              )
            }
          }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = "$",
              style = MaterialTheme.typography.labelSmall,
              color = palette.accent,
              fontWeight = FontWeight.Bold,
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
                  .width(104.dp)
                  .heightIn(min = 48.dp)
                  .clip(RoundedCornerShape(8.dp))
                  .background(palette.surface)
                  .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                  .padding(horizontal = 8.dp, vertical = 12.dp)
                  .testTag("prev_close_oz_input"),
                decorationBox = { inner ->
                  if (metalState.prevCloseOzInput.isEmpty()) {
                    val dec = if (activeMetal == MetalType.SILVER) 3 else 2
                    Text(
                      text = prevCloseOz?.let { MarketTimeUtils.formatFixedInput(it, dec) } ?: "تلقائي",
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
      weeklyOpenPrice = GoldSilverMath.effectiveWeeklyOpenOz(metalState),
      weeklyPrevClosePrice = weeklyPrevCloseOz,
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
private fun OpenCloseGapRow(
  openTitle: String,
  openUsd: String,
  openIqd: String,
  closeTitle: String,
  closeUsd: String,
  closeIqd: String,
  gapTitle: String,
  gapSide: OunceComparisonSideUi,
) {
  val palette = LocalCalcPalette.current
  val gapBg = when {
    gapSide.trendSign > 0 -> TrendUpBg
    gapSide.trendSign < 0 -> TrendDownBg
    else -> palette.surface.copy(alpha = 0.72f)
  }
  val gapBd = when {
    gapSide.trendSign > 0 -> TrendUpBorder
    gapSide.trendSign < 0 -> TrendDownBorder
    else -> palette.border.copy(alpha = 0.75f)
  }
  val gapFg = when {
    gapSide.trendSign > 0 -> TrendUp
    gapSide.trendSign < 0 -> TrendDown
    else -> palette.textMuted
  }

  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    OpenCloseRefMiniCol(
      title = openTitle,
      usd = openUsd,
      iqd = openIqd,
      accentColor = palette.openLine,
      modifier = Modifier.weight(1f),
    )
    OpenCloseRefMiniCol(
      title = closeTitle,
      usd = closeUsd,
      iqd = closeIqd,
      accentColor = palette.closeLine,
      modifier = Modifier.weight(1f),
    )
    Column(
      modifier = Modifier
        .weight(1.05f)
        .clip(RoundedCornerShape(9.dp))
        .background(gapBg)
        .border(1.dp, gapBd, RoundedCornerShape(9.dp))
        .padding(horizontal = 6.dp, vertical = 7.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = gapTitle,
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
        color = palette.textPrimary,
        textAlign = TextAlign.Center,
        fontWeight = FontWeight.SemiBold,
      )
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Text(
          text = gapSide.diffUsdText,
          style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily, fontSize = 11.sp),
          color = gapFg,
          fontWeight = FontWeight.Bold,
          textAlign = TextAlign.Center,
        )
        if (gapSide.diffPctText.isNotEmpty()) {
          val pctWord = when {
            gapSide.trendSign > 0 -> "ارتفاع"
            gapSide.trendSign < 0 -> "انخفاض"
            else -> ""
          }
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(999.dp))
              .background(
                when {
                  gapSide.trendSign > 0 -> TrendUp.copy(alpha = 0.16f)
                  gapSide.trendSign < 0 -> TrendDown.copy(alpha = 0.16f)
                  else -> palette.cardInner
                },
              )
              .padding(horizontal = 6.dp, vertical = 2.dp),
          ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
              ) {
                if (pctWord.isNotEmpty()) {
                  Text(
                    text = pctWord,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = gapFg,
                    fontWeight = FontWeight.Bold,
                  )
                }
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                  Text(
                    text = gapSide.diffPctText,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 9.5.sp),
                    color = gapFg,
                    fontWeight = FontWeight.Bold,
                  )
                }
              }
            }
          }
        }
        if (gapSide.diffIqdText.isNotEmpty()) {
          Text(
            text = gapSide.diffIqdText,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 9.sp),
            color = gapFg.copy(alpha = 0.92f),
            textAlign = TextAlign.Center,
          )
        }
      }
    }
  }
}

@Composable
private fun OpenCloseRefMiniCol(
  title: String,
  usd: String,
  iqd: String,
  accentColor: Color,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  Column(
    modifier = modifier
      .clip(RoundedCornerShape(9.dp))
      .background(palette.surface.copy(alpha = 0.78f))
      .border(1.dp, palette.border.copy(alpha = 0.7f), RoundedCornerShape(9.dp))
      .padding(horizontal = 6.dp, vertical = 7.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Box(
        modifier = Modifier
          .size(6.dp)
          .clip(CircleShape)
          .background(accentColor),
      )
      Text(
        text = title,
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
        color = palette.textMuted,
        textAlign = TextAlign.Center,
        maxLines = 2,
      )
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
      Text(
        text = usd,
        style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily, fontSize = 11.5.sp),
        color = palette.textPrimary,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
      )
      if (iqd.isNotEmpty()) {
        Text(
          text = iqd,
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 9.sp),
          color = palette.textMuted,
          textAlign = TextAlign.Center,
        )
      }
    }
  }
}

@Composable
private fun RangeAmplitudeBar(
  label: String,
  activeMetal: MetalType,
  lowOz: Double?,
  highOz: Double?,
  curOz: Double?,
  validFx: Double?,
) {
  val palette = LocalCalcPalette.current
  val rangeDec = if (activeMetal == MetalType.SILVER && ((lowOz != null && abs(lowOz * 100 - kotlin.math.round(lowOz * 100)) >= 0.05) || (highOz != null && abs(highOz * 100 - kotlin.math.round(highOz * 100)) >= 0.05))) 3 else 2
  val span = if (highOz != null && lowOz != null && highOz >= lowOz) highOz - lowOz else null
  val spanPct = if (span != null && lowOz != null && lowOz > 0.0) (span / lowOz) * 100.0 else null

  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    if (span != null && span > 0.0) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "$label (أدنى ↔ أعلى)",
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
          color = palette.textMuted,
        )
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
          val pctStr = spanPct?.let { " (${MarketTimeUtils.formatNumber(it, 2)}%)" } ?: ""
          val iqdStr = validFx?.let { " • ${MarketTimeUtils.formatNumber(span * it, 0)} د.ع" } ?: ""
          Text(
            text = "المدى: $${MarketTimeUtils.formatNumber(span, rangeDec)}$pctStr$iqdStr",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 10.sp),
            color = palette.accentHighlight,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
    }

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
            .background(palette.surface)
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
        text = side.diffUsdText,
        style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
        color = fg,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
      )
      if (side.diffPctText.isNotEmpty()) {
        val dirWord = when {
          side.trendSign > 0 -> "ارتفاع"
          side.trendSign < 0 -> "انخفاض"
          else -> "ثبات"
        }
        val arrowSym = when {
          side.trendSign > 0 -> "▲"
          side.trendSign < 0 -> "▼"
          else -> ""
        }
        Box(
          modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(
              when {
                side.trendSign > 0 -> TrendUp.copy(alpha = 0.16f)
                side.trendSign < 0 -> TrendDown.copy(alpha = 0.16f)
                else -> palette.surface.copy(alpha = 0.7f)
              },
            )
            .border(
              width = 0.8.dp,
              color = when {
                side.trendSign > 0 -> TrendUpBorder
                side.trendSign < 0 -> TrendDownBorder
                else -> palette.border.copy(alpha = 0.6f)
              },
              shape = RoundedCornerShape(999.dp),
            )
            .padding(horizontal = 8.dp, vertical = 2.dp),
        ) {
          CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Text(
                text = dirWord,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                color = fg,
                fontWeight = FontWeight.Bold,
              )
              CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                  text = if (arrowSym.isNotEmpty()) "$arrowSym ${side.diffPctText}" else side.diffPctText,
                  style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 10.sp),
                  color = fg,
                  fontWeight = FontWeight.Bold,
                )
              }
            }
          }
        }
      }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GradeCompactSelectorPills(
  metal: MetalType,
  selectedGradeVal: String,
  onSelect: (String) -> Unit,
) {
  val palette = LocalCalcPalette.current
  val haptics = LocalHapticFeedback.current

  FlowRow(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    metal.grades.forEach { g ->
      val selected = g.value == selectedGradeVal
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
            onSelect(g.value)
          }
          .testTag("cmp_grade_pill_${g.value}")
          .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = g.shortOpt,
          style = MaterialTheme.typography.labelMedium,
          color = if (selected) palette.accentHighlight else palette.textPrimary,
          fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickJumpBar(
  onJumpPopular: () -> Unit,
  onJumpHub: () -> Unit,
  onJumpMarket: () -> Unit,
  onJumpSaved: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  val haptics = LocalHapticFeedback.current

  FlowRow(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(13.dp))
      .background(palette.surface.copy(alpha = 0.85f))
      .border(1.dp, palette.border.copy(alpha = 0.85f), RoundedCornerShape(13.dp))
      .padding(6.dp),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    QuickJumpPill(
      label = "الأسعار الشعبية",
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
      label = "السوق والشارت",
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
        width = 1.3.dp,
        brush = Brush.verticalGradient(listOf(palette.accent.copy(alpha = 0.72f), palette.border)),
        shape = RoundedCornerShape(18.dp),
      )
      .padding(13.dp)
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
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
          Text(
            text = if (metal == MetalType.GOLD) "أسعار الذهب الأكثر شعبية (21 و 24)" else "أسعار الفضة الأكثر شعبية (999 و 925)",
            style = MaterialTheme.typography.titleSmall,
            color = palette.accentHighlight,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "سعر الغرام المباشر والمثقال • اضغط على أي عيار للتسعير الفوري",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = palette.textMuted,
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
        val deltaColor = when {
          item.deltaSign > 0 -> TrendUp
          item.deltaSign < 0 -> TrendDown
          else -> palette.textMuted
        }
        Column(
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 120.dp)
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
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
              color = if (selected) palette.accentHighlight else palette.textMuted,
              fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            )
          }

          Text(
            text = item.subtitle,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = palette.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )

          CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text(
              text = item.usdPerGramText,
              style = MaterialTheme.typography.titleLarge.copy(fontFamily = MonoFontFamily, fontSize = 20.sp),
              color = palette.accentHighlight,
              fontWeight = FontWeight.Bold,
            )
            if (item.iqdPerGramText.isNotEmpty()) {
              Text(
                text = item.iqdPerGramText,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                color = palette.textPrimary,
                fontWeight = FontWeight.SemiBold,
              )
            }
            item.deltaText?.let { dt ->
              Text(
                text = dt,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 10.sp),
                color = deltaColor,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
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
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                color = palette.accent,
                fontWeight = FontWeight.Bold,
              )
              CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                  text = item.benchmarkUsdText,
                  style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                  color = palette.textPrimary,
                  fontWeight = FontWeight.Bold,
                )
                if (!item.benchmarkIqdText.isNullOrEmpty()) {
                  Text(
                    text = item.benchmarkIqdText,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 10.sp),
                    color = palette.textMuted,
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
          val deltaColor = when {
            item.deltaSign > 0 -> TrendUp
            item.deltaSign < 0 -> TrendDown
            else -> palette.textMuted
          }
          Column(
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 68.dp)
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
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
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
              item.deltaText?.let { dt ->
                Text(
                  text = dt,
                  style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 9.5.sp),
                  color = deltaColor,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }
    }
  }
}

