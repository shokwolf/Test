package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.GoldSilverMath
import com.example.domain.MarketTimeUtils
import com.example.model.ChartBaseline
import com.example.model.ChartTimeframe
import com.example.model.MetalType
import com.example.model.PricePoint
import com.example.ui.theme.LocalCalcPalette
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.TrendDown
import com.example.ui.theme.TrendUp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PriceChartSection(
  metal: MetalType,
  fxRate: Double? = null,
  series: List<PricePoint>,
  intradaySeries: List<PricePoint> = emptyList(),
  intradayHistorySource: String = "",
  weeklySeries: List<PricePoint> = emptyList(),
  weeklyHistorySource: String = "",
  isFetchingChartHistory: Boolean = false,
  isOnline: Boolean = true,
  currentPrice: Double?,
  openPrice: Double?,
  weeklyOpenPrice: Double? = null,
  weeklyPrevClosePrice: Double? = null,
  prevClosePrice: Double?,
  prevCloseAuto: Boolean = true,
  timeframe: ChartTimeframe,
  baseline: ChartBaseline,
  onSelectTimeframe: (ChartTimeframe) -> Unit,
  onSelectBaseline: (ChartBaseline) -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  val validFx = fxRate?.takeIf { it.isFinite() && it > 0.0 }
  val haptics = LocalHapticFeedback.current
  val viewConfig = LocalViewConfiguration.current

  val isWeekly = timeframe == ChartTimeframe.WEEK
  val isIntradayWindow = timeframe == ChartTimeframe.ONE_HOUR ||
    timeframe == ChartTimeframe.FOUR_HOURS ||
    timeframe == ChartTimeframe.DAY

  val relevantHistSeries = when {
    isWeekly -> weeklySeries
    isIntradayWindow -> intradaySeries
    else -> series
  }

  val nowMs = remember(
    metal,
    series.lastOrNull()?.timestampMs,
    intradaySeries.lastOrNull()?.timestampMs,
    weeklySeries.lastOrNull()?.timestampMs,
    currentPrice,
    timeframe,
  ) { System.currentTimeMillis() }

  val filteredPoints = remember(
    metal,
    timeframe,
    series,
    intradaySeries,
    weeklySeries,
    currentPrice,
    openPrice,
    weeklyOpenPrice,
    nowMs,
  ) {
    GoldSilverMath.selectChartPoints(
      timeframe = timeframe,
      liveSeries = series,
      intradaySeries = intradaySeries,
      weeklySeries = weeklySeries,
      currentPrice = currentPrice,
      fallbackOpenPrice = if (isWeekly) (weeklyOpenPrice ?: openPrice) else openPrice,
      nowMs = nowMs,
    )
  }

  val baselines = remember(
    metal,
    timeframe,
    filteredPoints,
    intradaySeries,
    weeklySeries,
    openPrice,
    weeklyOpenPrice,
    weeklyPrevClosePrice,
    prevClosePrice,
    prevCloseAuto,
  ) {
    GoldSilverMath.resolveChartBaselines(
      timeframe = timeframe,
      filteredPoints = filteredPoints,
      intradaySeries = intradaySeries,
      weeklySeries = weeklySeries,
      openPrice = openPrice,
      weeklyOpenPrice = weeklyOpenPrice,
      weeklyPrevClosePrice = weeklyPrevClosePrice,
      prevClosePrice = prevClosePrice,
      prevCloseAuto = prevCloseAuto,
    )
  }

  val openLinePrice = baselines.sessionOpen
  val closeLinePrice = baselines.sessionClose
  val isCloseSelected = baseline == ChartBaseline.PREV_CLOSE

  val refPrice = if (isCloseSelected) {
    closeLinePrice ?: openLinePrice ?: filteredPoints.firstOrNull()?.priceUsd ?: currentPrice
  } else {
    openLinePrice ?: closeLinePrice ?: filteredPoints.firstOrNull()?.priceUsd ?: currentPrice
  }
  val primaryIsClose = isCloseSelected && closeLinePrice != null
  val primaryLabelText = if (primaryIsClose) baselines.closeLabel else baselines.openLabel
  val primaryLineColor = if (primaryIsClose) palette.closeLine else palette.openLine

  val refCompareEps = if (metal == MetalType.SILVER) 0.002 else 0.01
  val secondaryRefPrice = if (primaryIsClose) {
    openLinePrice?.takeIf { refPrice == null || abs(it - refPrice) > refCompareEps }
  } else {
    closeLinePrice?.takeIf { refPrice == null || abs(it - refPrice) > refCompareEps }
  }
  val secondaryIsClose = !primaryIsClose
  val secondaryLabelText = if (secondaryIsClose) baselines.closeLabel else baselines.openLabel
  val secondaryLineColor = if (secondaryIsClose) palette.closeLine else palette.openLine

  val latestChartPrice = filteredPoints.lastOrNull()?.priceUsd ?: currentPrice
  val deltaThresh = metal.deltaThreshold
  val refDelta = if (latestChartPrice != null && refPrice != null) latestChartPrice - refPrice else 0.0
  val refDeltaPct = if (latestChartPrice != null && refPrice != null && refPrice > 0.0) (refDelta / refPrice) * 100.0 else 0.0
  val chartColor = if (refDelta < -deltaThresh) TrendDown else TrendUp

  val showDayInLabels = remember(metal, isWeekly, filteredPoints, timeframe, nowMs) {
    val spansMultipleDays = filteredPoints.size >= 2 &&
      MarketTimeUtils.getTradingSessionKey(filteredPoints.first().timestampMs) !=
      MarketTimeUtils.getTradingSessionKey(filteredPoints.last().timestampMs)
    val closedHistory = timeframe != ChartTimeframe.LIVE && !MarketTimeUtils.getMarketSessionInfo(nowMs).isOpen
    isWeekly || spansMultipleDays || closedHistory
  }

  var hoveredIndex by remember(metal, timeframe, baseline) { mutableStateOf<Int?>(null) }
  var isScrubbing by remember(metal, timeframe, baseline) { mutableStateOf(false) }

  val inspectedIdx = hoveredIndex?.coerceIn(0, max(0, filteredPoints.lastIndex))
  val inspectedPoint = if (filteredPoints.isNotEmpty()) {
    filteredPoints[inspectedIdx ?: filteredPoints.lastIndex]
  } else null

  val rawSpan = remember(filteredPoints) {
    if (filteredPoints.size >= 2) {
      (filteredPoints.maxOf { it.priceUsd } - filteredPoints.minOf { it.priceUsd }).coerceAtLeast(0.0)
    } else 0.0
  }
  val valueDecimals = if (metal == MetalType.SILVER && (rawSpan < 1.5 || abs(refDelta) < 0.15)) 3 else 2

  Column(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(12.dp))
      .background(palette.cardInner.copy(alpha = 0.85f))
      .border(1.dp, palette.border.copy(alpha = 0.85f), RoundedCornerShape(12.dp))
      .padding(horizontal = 10.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    // Top Header: Timeframe title + Delta vs selected Open/PrevClose baseline
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
        text = "${metal.arabicName} • ${timeframe.statusLabel}",
        style = MaterialTheme.typography.labelMedium,
        color = palette.textMuted,
      )
      if (latestChartPrice != null && refPrice != null) {
        val sign = if (refDelta > deltaThresh) "+" else if (refDelta < -deltaThresh) "-" else ""
        val deltaColor = when {
          refDelta < -deltaThresh -> TrendDown
          refDelta > deltaThresh -> TrendUp
          else -> palette.textMuted
        }
        val iqdDeltaPart = if (validFx != null) {
          val iqdDiff = refDelta * validFx
          val iqdSign = when {
            iqdDiff >= 0.5 -> "+"
            iqdDiff <= -0.5 -> "-"
            else -> ""
          }
          " • $iqdSign${MarketTimeUtils.formatNumber(abs(iqdDiff), 0)} د.ع"
        } else ""
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
          Text(
            text = "$primaryLabelText: $sign$${MarketTimeUtils.formatNumber(abs(refDelta), valueDecimals)} ($sign${MarketTimeUtils.formatNumber(abs(refDeltaPct), 2)}%)$iqdDeltaPart",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
            color = deltaColor,
            fontWeight = FontWeight.Bold,
          )
        }
      }
    }

    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      SegmentedChipRow(
        items = ChartBaseline.entries,
        selected = baseline,
        labelOf = { it.label },
        tagPrefix = "chart_base",
        onSelect = onSelectBaseline,
      )
      SegmentedChipRow(
        items = ChartTimeframe.entries,
        selected = timeframe,
        labelOf = { it.label },
        tagPrefix = "chart_tf",
        onSelect = onSelectTimeframe,
      )
    }

    // Inspector bar: shows inspected (tapped/scrubbed) point OR latest point + clear/touch hint
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(9.dp))
        .background(if (inspectedIdx != null) palette.accentTint.copy(alpha = 0.45f) else palette.surface.copy(alpha = 0.85f))
        .border(
          1.dp,
          if (inspectedIdx != null) palette.accent.copy(alpha = 0.7f) else palette.border.copy(alpha = 0.65f),
          RoundedCornerShape(9.dp),
        )
        .clickable(enabled = inspectedIdx != null) { hoveredIndex = null }
        .padding(horizontal = 10.dp, vertical = 7.dp),
      verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
      if (inspectedPoint != null) {
        val base = refPrice ?: filteredPoints.first().priceUsd
        val diff = inspectedPoint.priceUsd - base
        val diffPct = if (base > 0.0) (diff / base) * 100.0 else 0.0
        val sign = if (diff > deltaThresh) "+" else if (diff < -deltaThresh) "-" else ""
        val diffColor = when {
          diff < -deltaThresh -> TrendDown
          diff > deltaThresh -> TrendUp
          else -> palette.textMuted
        }
        val iqdPointText = if (validFx != null) {
          "${MarketTimeUtils.formatNumber(inspectedPoint.priceUsd * validFx, 0)} د.ع"
        } else ""
        val iqdDiffText = if (validFx != null) {
          val diffIqd = diff * validFx
          val iqdSign = when {
            diffIqd >= 0.5 -> "+"
            diffIqd <= -0.5 -> "-"
            else -> ""
          }
          " | $iqdSign${MarketTimeUtils.formatNumber(abs(diffIqd), 0)} د.ع"
        } else ""
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
              Text(
                text = if (inspectedIdx != null) "النقطة المحددة:" else "آخر نقطة:",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted,
              )
              CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                  text = "$${MarketTimeUtils.formatNumber(inspectedPoint.priceUsd, valueDecimals)}",
                  style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                  color = palette.textPrimary,
                  fontWeight = FontWeight.Bold,
                )
                if (iqdPointText.isNotEmpty()) {
                  Text(
                    text = "($iqdPointText)",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = palette.accentHighlight,
                    fontWeight = FontWeight.SemiBold,
                  )
                }
              }
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
              Text(
                text = "$primaryLabelText: $sign$${MarketTimeUtils.formatNumber(abs(diff), valueDecimals)} ($sign${MarketTimeUtils.formatNumber(abs(diffPct), 2)}%)$iqdDiffText",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 10.sp),
                color = diffColor,
                fontWeight = FontWeight.SemiBold,
              )
            }
          }

          if (inspectedIdx != null) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
              Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "إلغاء تثبيت المؤشر",
                tint = palette.accentHighlight,
                modifier = Modifier.size(14.dp),
              )
              Text(
                text = "إلغاء",
                style = MaterialTheme.typography.labelSmall,
                color = palette.accentHighlight,
                fontWeight = FontWeight.Bold,
              )
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          val tStr = if (showDayInLabels) {
            MarketTimeUtils.formatIraqDayAndClock(inspectedPoint.timestampMs)
          } else {
            MarketTimeUtils.formatIraqClock(inspectedPoint.timestampMs, includeSeconds = true)
          }
          Text(
            text = "التوقيت: $tStr (بغداد)",
            style = MaterialTheme.typography.labelSmall,
            color = palette.accentHighlight,
            fontWeight = FontWeight.SemiBold,
          )
          if (inspectedIdx == null && filteredPoints.size >= 2) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
              Icon(
                imageVector = Icons.Default.TouchApp,
                contentDescription = "تلميح التفاعل باللمس",
                tint = palette.textMuted,
                modifier = Modifier.size(13.dp),
              )
              Text(
                text = "المس أو اسحب للمعاينة",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = palette.textMuted,
              )
            }
          }
        }
      } else {
        Text(
          text = "المؤشر: — • لا توجد نقاط مسجلة بعد",
          style = MaterialTheme.typography.labelSmall,
          color = palette.textMuted,
        )
      }
    }

    // Canvas Chart (LTR coordinate space)
    val latestFilteredPoints by rememberUpdatedState(filteredPoints)
    val latestHoveredIndex by rememberUpdatedState(hoveredIndex)
    val density = LocalDensity.current
    val hInsetPx = with(density) { 10.dp.toPx() }

    fun indexForX(xPx: Float, widthPx: Float, count: Int): Int {
      if (count <= 1) return 0
      val usableW = (widthPx - hInsetPx * 2f).coerceAtLeast(1f)
      val ratio = ((xPx - hInsetPx) / usableW).coerceIn(0f, 1f)
      return (ratio * (count - 1)).roundToInt().coerceIn(0, count - 1)
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
      BoxWithConstraints(
        modifier = Modifier
          .fillMaxWidth()
          .height(206.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(palette.surface.copy(alpha = 0.45f))
          .border(
            1.dp,
            if (isScrubbing) palette.accent.copy(alpha = 0.75f) else palette.border.copy(alpha = 0.5f),
            RoundedCornerShape(10.dp),
          )
          .testTag("price_chart_canvas")
          .pointerInput(metal, timeframe, baseline) {
            awaitEachGesture {
              val down = awaitFirstDown(requireUnconsumed = false)
              val pts = latestFilteredPoints
              if (pts.isEmpty() || size.width <= 0) return@awaitEachGesture

              val touchSlop = viewConfig.touchSlop
              val startPos = down.position
              var scrubbing = false
              var lastIdx = latestHoveredIndex
              val holdThresholdMs = System.currentTimeMillis() + 110L

              while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id }
                  ?: event.changes.firstOrNull()
                  ?: break

                if (change.isConsumed) break
                if (!change.pressed) {
                  if (!scrubbing) {
                    val tappedIdx = indexForX(change.position.x, size.width.toFloat(), pts.size)
                    val cur = latestHoveredIndex
                    hoveredIndex = if (cur != null && abs(cur - tappedIdx) <= 1 && pts.size > 4) {
                      null
                    } else {
                      haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                      tappedIdx
                    }
                    change.consume()
                  }
                  break
                }

                val dx = change.position.x - startPos.x
                val dy = change.position.y - startPos.y
                val heldEnough = System.currentTimeMillis() >= holdThresholdMs

                if (!scrubbing) {
                  if (abs(dy) > touchSlop && abs(dy) > abs(dx) * 1.15f && !heldEnough) {
                    // User is scrolling vertically; do not intercept
                    break
                  }
                  if (heldEnough || (abs(dx) > touchSlop * 0.55f && abs(dx) >= abs(dy) * 0.65f)) {
                    scrubbing = true
                    isScrubbing = true
                  }
                }

                if (scrubbing) {
                  change.consume()
                  val idx = indexForX(change.position.x, size.width.toFloat(), pts.size)
                  if (idx != lastIdx) {
                    lastIdx = idx
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  }
                  hoveredIndex = idx
                }
              }
              isScrubbing = false
            }
          },
        contentAlignment = Alignment.Center,
      ) {
        if (timeframe != ChartTimeframe.LIVE && isFetchingChartHistory && relevantHistSeries.size < 6) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            CircularProgressIndicator(
              color = palette.accentHighlight,
              strokeWidth = 2.5.dp,
            )
            Text(
              text = if (isWeekly) "جارٍ تحميل حركة الأسبوع من البورصة..." else "جارٍ تحميل بيانات السوق للفترة...",
              style = MaterialTheme.typography.bodySmall,
              color = palette.textMuted,
            )
          }
        } else if (filteredPoints.isEmpty()) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ShowChart,
              contentDescription = "رسم بياني فارغ",
              tint = palette.textMuted.copy(alpha = 0.6f),
            )
            Text(
              text = "سيظهر الشارت تلقائياً عند توفر سعر الأونصة",
              style = MaterialTheme.typography.bodySmall,
              color = palette.textMuted,
            )
          }
        } else {
          val values = filteredPoints.map { it.priceUsd }
          val dataMin = values.minOrNull() ?: 0.0
          val dataMax = values.maxOrNull() ?: 0.0
          val dataMid = (dataMin + dataMax) / 2.0
          val minSpanFloor = if (metal == MetalType.SILVER) 0.02 else 0.25
          val dataSpan = max(dataMax - dataMin, max(dataMax * 0.0006, minSpanFloor))

          val includeSecondaryInBounds = secondaryRefPrice != null && (
            (timeframe != ChartTimeframe.ONE_HOUR && timeframe != ChartTimeframe.FOUR_HOURS) ||
              abs(secondaryRefPrice - dataMid) <= dataSpan * 2.5
            )
          val boundedSecondary = if (includeSecondaryInBounds) secondaryRefPrice else null

          val minV = listOfNotNull(dataMin, refPrice, boundedSecondary).minOrNull() ?: 0.0
          val maxV = listOfNotNull(dataMax, refPrice, boundedSecondary).maxOrNull() ?: 0.0
          val rawVRange = max(maxV - minV, minSpanFloor)
          val pad = max(rawVRange * 0.16, max(maxV * 0.0005, minSpanFloor * 0.35))
          val lo = minV - pad
          val hi = maxV + pad
          val range = (hi - lo).coerceAtLeast(0.005)
          val axisDecimals = if (metal == MetalType.SILVER && range < 2.5) 3 else 2

          val boxHeightPx = constraints.maxHeight.toFloat()
          val topPadPx = with(density) { 14.dp.toPx() }
          val botPadPx = with(density) { 14.dp.toPx() }
          val pillHeightPx = with(density) { 19.dp.toPx() }
          val pillEdgePadPx = with(density) { 4.dp.toPx() }
          val pillGapPx = with(density) { 3.dp.toPx() }
          val pillHorizontalOffsetPx = with(density) { 6.dp.toPx() }.roundToInt()
          val usableHPx = (boxHeightPx - topPadPx - botPadPx).coerceAtLeast(12f)

          fun normY(price: Double): Float {
            val norm = ((price - lo) / range).toFloat().coerceIn(0f, 1f)
            return topPadPx + (1f - norm) * usableHPx
          }

          val visibleSecondaryPrice = secondaryRefPrice?.takeIf { it in lo..hi }
          val minPointIdx = values.indices.minByOrNull { values[it] } ?: 0
          val maxPointIdx = values.indices.maxByOrNull { values[it] } ?: 0

          Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val topPad = 14.dp.toPx()
            val botPad = 14.dp.toPx()
            val usableH = (h - topPad - botPad).coerceAtLeast(12f)
            val usableW = (w - hInsetPx * 2f).coerceAtLeast(12f)

            val gridDash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
            val gridColor = palette.textMuted.copy(alpha = 0.16f)
            drawLine(gridColor, Offset(0f, topPad), Offset(w, topPad), strokeWidth = 0.8.dp.toPx(), pathEffect = gridDash)
            drawLine(gridColor, Offset(0f, topPad + usableH * 0.5f), Offset(w, topPad + usableH * 0.5f), strokeWidth = 0.8.dp.toPx(), pathEffect = gridDash)
            drawLine(gridColor, Offset(0f, topPad + usableH), Offset(w, topPad + usableH), strokeWidth = 0.8.dp.toPx(), pathEffect = gridDash)

            fun mapX(idx: Int, total: Int): Float =
              if (total <= 1) w - hInsetPx else hInsetPx + (idx.toFloat() / (total - 1).toFloat()) * usableW

            fun mapY(price: Double): Float {
              val norm = ((price - lo) / range).toFloat().coerceIn(0f, 1f)
              return topPad + (1f - norm) * usableH
            }

            val openDash = PathEffect.dashPathEffect(floatArrayOf(12f, 7f), 0f)
            val closeDash = PathEffect.dashPathEffect(floatArrayOf(5f, 6f), 0f)

            if (visibleSecondaryPrice != null) {
              val secY = mapY(visibleSecondaryPrice).coerceIn(topPad, topPad + usableH)
              drawLine(
                color = secondaryLineColor.copy(alpha = 0.68f),
                start = Offset(0f, secY),
                end = Offset(w, secY),
                strokeWidth = 1.2.dp.toPx(),
                pathEffect = if (secondaryIsClose) closeDash else openDash,
              )
            }

            if (refPrice != null) {
              val refY = mapY(refPrice).coerceIn(topPad, topPad + usableH)
              drawLine(
                color = primaryLineColor.copy(alpha = 0.90f),
                start = Offset(0f, refY),
                end = Offset(w, refY),
                strokeWidth = 1.6.dp.toPx(),
                pathEffect = if (primaryIsClose) closeDash else openDash,
              )
            }

            val coords = filteredPoints.mapIndexed { idx, pt ->
              Offset(mapX(idx, filteredPoints.size), mapY(pt.priceUsd))
            }

            val linePath = Path().apply {
              coords.forEachIndexed { i, offset ->
                if (i == 0) moveTo(offset.x, offset.y) else lineTo(offset.x, offset.y)
              }
            }

            val areaPath = Path().apply {
              addPath(linePath)
              lineTo(coords.last().x, topPad + usableH)
              lineTo(coords.first().x, topPad + usableH)
              close()
            }

            drawPath(
              path = areaPath,
              brush = Brush.verticalGradient(
                colors = listOf(chartColor.copy(alpha = 0.32f), Color.Transparent),
                startY = topPad,
                endY = topPad + usableH,
              ),
            )

            drawPath(
              path = linePath,
              color = chartColor,
              style = Stroke(
                width = 2.3.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
              ),
            )

            // Peak and trough markers if there is real movement
            if (filteredPoints.size >= 3 && (dataMax - dataMin) > deltaThresh) {
              val peakPt = coords[maxPointIdx]
              val troughPt = coords[minPointIdx]
              drawCircle(color = TrendUp.copy(alpha = 0.85f), radius = 3.2.dp.toPx(), center = peakPt)
              drawCircle(color = TrendDown.copy(alpha = 0.85f), radius = 3.2.dp.toPx(), center = troughPt)
            }

            val endPt = coords.last()
            drawCircle(color = chartColor.copy(alpha = 0.25f), radius = 7.5.dp.toPx(), center = endPt)
            drawCircle(color = chartColor, radius = 3.8.dp.toPx(), center = endPt)

            val hiIdx = inspectedIdx
            if (hiIdx != null && hiIdx in coords.indices) {
              val hp = coords[hiIdx]
              val crossDash = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f)
              drawLine(
                color = palette.accentHighlight.copy(alpha = 0.6f),
                start = Offset(hp.x, topPad),
                end = Offset(hp.x, topPad + usableH),
                strokeWidth = 1.2.dp.toPx(),
                pathEffect = crossDash,
              )
              drawLine(
                color = palette.accentHighlight.copy(alpha = 0.35f),
                start = Offset(0f, hp.y),
                end = Offset(w, hp.y),
                strokeWidth = 1.dp.toPx(),
                pathEffect = crossDash,
              )
              drawCircle(color = palette.accentHighlight.copy(alpha = 0.28f), radius = 9.dp.toPx(), center = hp)
              drawCircle(color = palette.background, radius = 5.5.dp.toPx(), center = hp)
              drawCircle(color = palette.accentHighlight, radius = 4.dp.toPx(), center = hp)
            }
          }

          val maxBadgeY = (boxHeightPx - pillHeightPx - pillEdgePadPx).coerceAtLeast(pillEdgePadPx)
          val primaryRawY = refPrice?.let { normY(it) }
          val secondaryRawY = visibleSecondaryPrice?.let { normY(it) }

          var primaryBadgeY = primaryRawY?.let { (it - pillHeightPx / 2f).coerceIn(pillEdgePadPx, maxBadgeY) }
          var secondaryBadgeY = secondaryRawY?.let { (it - pillHeightPx / 2f).coerceIn(pillEdgePadPx, maxBadgeY) }

          if (primaryBadgeY != null && secondaryBadgeY != null && primaryRawY != null && secondaryRawY != null) {
            val minStep = pillHeightPx + pillGapPx
            if (abs(secondaryBadgeY - primaryBadgeY) < minStep) {
              if (secondaryRawY <= primaryRawY) {
                val above = primaryBadgeY - minStep
                if (above >= pillEdgePadPx) {
                  secondaryBadgeY = above
                } else {
                  secondaryBadgeY = pillEdgePadPx
                  primaryBadgeY = (pillEdgePadPx + minStep).coerceAtMost(maxBadgeY)
                }
              } else {
                val below = primaryBadgeY + minStep
                if (below <= maxBadgeY) {
                  secondaryBadgeY = below
                } else {
                  secondaryBadgeY = maxBadgeY
                  primaryBadgeY = (maxBadgeY - minStep).coerceAtLeast(pillEdgePadPx)
                }
              }
            }
          }

          if (visibleSecondaryPrice != null && secondaryBadgeY != null) {
            Box(
              modifier = Modifier
                .align(Alignment.TopEnd)
                .offset { IntOffset(-pillHorizontalOffsetPx, secondaryBadgeY.roundToInt()) }
                .clip(RoundedCornerShape(6.dp))
                .background(palette.background.copy(alpha = 0.88f))
                .border(1.dp, secondaryLineColor.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp)
                .testTag("chart_secondary_ref_pill"),
            ) {
              Text(
                text = "$secondaryLabelText $${MarketTimeUtils.formatNumber(visibleSecondaryPrice, valueDecimals)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 9.sp),
                color = secondaryLineColor.copy(alpha = 0.92f),
                fontWeight = FontWeight.SemiBold,
              )
            }
          }

          if (refPrice != null && primaryBadgeY != null) {
            Box(
              modifier = Modifier
                .align(Alignment.TopEnd)
                .offset { IntOffset(-pillHorizontalOffsetPx, primaryBadgeY.roundToInt()) }
                .clip(RoundedCornerShape(6.dp))
                .background(palette.background.copy(alpha = 0.92f))
                .border(1.2.dp, primaryLineColor.copy(alpha = 0.85f), RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp)
                .testTag("chart_ref_pill"),
            ) {
              Text(
                text = "$primaryLabelText $${MarketTimeUtils.formatNumber(refPrice, valueDecimals)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 9.sp),
                color = primaryLineColor,
                fontWeight = FontWeight.Bold,
              )
            }
          }

          // Floating crosshair callout badge when user touches/scrubs a point
          if (inspectedIdx != null && inspectedPoint != null) {
            val calloutTime = if (showDayInLabels) {
              MarketTimeUtils.formatIraqDayAndClock(inspectedPoint.timestampMs)
            } else {
              MarketTimeUtils.formatIraqClock(inspectedPoint.timestampMs, includeSeconds = false)
            }
            Box(
              modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 6.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(palette.background.copy(alpha = 0.94f))
                .border(1.2.dp, palette.accentHighlight.copy(alpha = 0.8f), RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp)
                .testTag("chart_hover_callout"),
            ) {
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                  text = "$${MarketTimeUtils.formatNumber(inspectedPoint.priceUsd, valueDecimals)}",
                  style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                  color = palette.textPrimary,
                  fontWeight = FontWeight.Bold,
                )
                if (validFx != null) {
                  Text(
                    text = "${MarketTimeUtils.formatNumber(inspectedPoint.priceUsd * validFx, 0)} د.ع",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 9.5.sp),
                    color = palette.textPrimary.copy(alpha = 0.88f),
                  )
                }
                Text(
                  text = calloutTime,
                  style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                  color = palette.accentHighlight,
                )
              }
            }
          }

          // Left Y-Axis scale labels (hi / mid / lo)
          val midPrice = (hi + lo) / 2.0
          Column(
            modifier = Modifier
              .fillMaxSize()
              .padding(horizontal = 5.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.Start,
          ) {
            AxisScaleBadge(text = "$${MarketTimeUtils.formatNumber(hi, axisDecimals)}")
            AxisScaleBadge(text = "$${MarketTimeUtils.formatNumber(midPrice, axisDecimals)}")
            AxisScaleBadge(text = "$${MarketTimeUtils.formatNumber(lo, axisDecimals)}")
          }
        }
      }
    }

    // Chart Footer Axis: Start / Mid / Latest Times + High/Low range summary + Baseline Legend
    val startLabel = filteredPoints.firstOrNull()?.let {
      val formatted = if (showDayInLabels) MarketTimeUtils.formatIraqDayAndClock(it.timestampMs) else MarketTimeUtils.formatIraqClock(it.timestampMs, includeSeconds = false)
      formatted
    } ?: "—"
    val midLabel = if (filteredPoints.size >= 3) {
      val midPt = filteredPoints[filteredPoints.size / 2]
      if (showDayInLabels) MarketTimeUtils.formatIraqDayAndClock(midPt.timestampMs)
      else MarketTimeUtils.formatIraqClock(midPt.timestampMs, includeSeconds = false)
    } else null
    val endLabel = filteredPoints.lastOrNull()?.let {
      val formatted = if (showDayInLabels) MarketTimeUtils.formatIraqDayAndClock(it.timestampMs) else MarketTimeUtils.formatIraqClock(it.timestampMs, includeSeconds = false)
      formatted
    } ?: "—"

    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(top = 2.dp),
      verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(text = "البداية: $startLabel", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp), color = palette.textMuted)
        if (midLabel != null) {
          Text(text = midLabel, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp), color = palette.textMuted.copy(alpha = 0.78f))
        }
        Text(text = "الأحدث: $endLabel", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp), color = palette.textMuted)
      }

      if (filteredPoints.size >= 2) {
        val periodLow = filteredPoints.minOf { it.priceUsd }
        val periodHigh = filteredPoints.maxOf { it.priceUsd }
        val periodDecimals = if (metal == MetalType.SILVER && (periodHigh - periodLow) < 2.5) 3 else 2
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
          FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            val lowIqd = if (validFx != null) " (${MarketTimeUtils.formatNumber(periodLow * validFx, 0)} د.ع)" else ""
            val highIqd = if (validFx != null) " (${MarketTimeUtils.formatNumber(periodHigh * validFx, 0)} د.ع)" else ""
            Text(
              text = "أدنى الفترة: $${MarketTimeUtils.formatNumber(periodLow, periodDecimals)}$lowIqd",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 9.5.sp),
              color = TrendDown,
            )
            Text(
              text = "أعلى الفترة: $${MarketTimeUtils.formatNumber(periodHigh, periodDecimals)}$highIqd",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 9.5.sp),
              color = TrendUp,
            )
          }
        }
      }

      if (openLinePrice != null || closeLinePrice != null) {
        val lineDecimals = if (metal == MetalType.SILVER && valueDecimals == 3) 3 else 2
        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
          if (openLinePrice != null) {
            val openIqd = if (validFx != null) " (${MarketTimeUtils.formatNumber(openLinePrice * validFx, 0)} د.ع)" else ""
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
              Box(
                modifier = Modifier
                  .size(7.dp)
                  .clip(CircleShape)
                  .background(palette.openLine),
              )
              Text(
                text = "${baselines.openLabel}: $${MarketTimeUtils.formatNumber(openLinePrice, lineDecimals)}$openIqd",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 10.sp),
                color = palette.openLine,
                fontWeight = if (!isCloseSelected) FontWeight.Bold else FontWeight.Medium,
              )
            }
          }
          if (closeLinePrice != null) {
            val closeIqd = if (validFx != null) " (${MarketTimeUtils.formatNumber(closeLinePrice * validFx, 0)} د.ع)" else ""
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
              Box(
                modifier = Modifier
                  .size(7.dp)
                  .clip(CircleShape)
                  .background(palette.closeLine),
              )
              Text(
                text = "${baselines.closeLabel}: $${MarketTimeUtils.formatNumber(closeLinePrice, lineDecimals)}$closeIqd",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 10.sp),
                color = palette.closeLine,
                fontWeight = if (isCloseSelected) FontWeight.Bold else FontWeight.Medium,
              )
            }
          }
        }
      }

      if (timeframe != ChartTimeframe.LIVE) {
        val activeSrc = if (isWeekly) weeklyHistorySource else intradayHistorySource
        val historyNote = when {
          relevantHistSeries.size >= 6 -> {
            val granularity = if (isWeekly) "نقطة ساعية" else "نقطة (كل 5د)"
            val srcDesc = when {
              activeSrc.startsWith("yahoo:XAUUSD") || activeSrc.startsWith("yahoo:XAGUSD") ->
                "السوق العالمي الفوري (${filteredPoints.size} $granularity)"
              activeSrc.startsWith("yahoo:") ->
                "مؤشر العقود العالمية معادل للفوري (${filteredPoints.size} $granularity)"
              activeSrc.startsWith("binance:") ->
                "مؤشر الذهب الرقمي المربوط بالأونصة (${filteredPoints.size} $granularity)"
              activeSrc.startsWith("coingecko:") ->
                "بيانات السوق المسجلة (${filteredPoints.size} نقطة)"
              else -> "مسار السوق المسجل (${filteredPoints.size} نقطة)"
            }
            "مصدر الفترة: $srcDesc"
          }
          !isOnline -> "وضع بدون إنترنت — تتوفر كامل حركة السوق للفترة عند الاتصال واضغط تحديث"
          !isFetchingChartHistory -> "تعذر جلب سجل الفترة حالياً — اضغط «تحديث» لإعادة المحاولة"
          else -> null
        }
        if (historyNote != null) {
          Text(
            text = historyNote,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = palette.textMuted,
          )
        }
      }
    }
  }
}

@Composable
private fun AxisScaleBadge(text: String) {
  val palette = LocalCalcPalette.current
  Text(
    text = text,
    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 9.sp),
    color = palette.textMuted.copy(alpha = 0.82f),
    modifier = Modifier
      .clip(RoundedCornerShape(4.dp))
      .background(palette.background.copy(alpha = 0.68f))
      .padding(horizontal = 4.dp, vertical = 1.dp),
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> SegmentedChipRow(
  items: List<T>,
  selected: T,
  labelOf: (T) -> String,
  tagPrefix: String,
  onSelect: (T) -> Unit,
) {
  val palette = LocalCalcPalette.current
  FlowRow(
    modifier = Modifier
      .clip(RoundedCornerShape(9.dp))
      .background(palette.surface.copy(alpha = 0.72f))
      .border(1.dp, palette.border.copy(alpha = 0.7f), RoundedCornerShape(9.dp))
      .padding(2.dp),
    horizontalArrangement = Arrangement.spacedBy(2.dp),
    verticalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    items.forEach { item ->
      val isSelected = item == selected
      Box(
        modifier = Modifier
          .heightIn(min = 48.dp)
          .clip(RoundedCornerShape(7.dp))
          .background(if (isSelected) palette.accentTint else Color.Transparent)
          .then(
            if (isSelected) Modifier.border(1.dp, palette.accent.copy(alpha = 0.5f), RoundedCornerShape(7.dp))
            else Modifier,
          )
          .clickable { onSelect(item) }
          .testTag("${tagPrefix}_${item.toString().lowercase()}")
          .padding(horizontal = 8.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = labelOf(item),
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Bold,
          color = if (isSelected) palette.accentHighlight else palette.textMuted,
        )
      }
    }
  }
}
