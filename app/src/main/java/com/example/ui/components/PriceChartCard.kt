package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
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
    series.lastOrNull()?.timestampMs,
    intradaySeries.lastOrNull()?.timestampMs,
    weeklySeries.lastOrNull()?.timestampMs,
    currentPrice,
    timeframe,
  ) { System.currentTimeMillis() }

  val filteredPoints = remember(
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

  val secondaryRefPrice = if (primaryIsClose) {
    openLinePrice?.takeIf { refPrice == null || abs(it - refPrice) > 0.01 }
  } else {
    closeLinePrice?.takeIf { refPrice == null || abs(it - refPrice) > 0.01 }
  }
  val secondaryIsClose = !primaryIsClose
  val secondaryLabelText = if (secondaryIsClose) baselines.closeLabel else baselines.openLabel
  val secondaryLineColor = if (secondaryIsClose) palette.closeLine else palette.openLine

  val latestChartPrice = if (
    timeframe != ChartTimeframe.LIVE &&
    !MarketTimeUtils.getMarketSessionInfo(nowMs).isOpen &&
    filteredPoints.isNotEmpty()
  ) {
    filteredPoints.last().priceUsd
  } else {
    currentPrice ?: filteredPoints.lastOrNull()?.priceUsd
  }
  val refDelta = if (latestChartPrice != null && refPrice != null) latestChartPrice - refPrice else 0.0
  val refDeltaPct = if (latestChartPrice != null && refPrice != null && refPrice > 0.0) (refDelta / refPrice) * 100.0 else 0.0
  val chartColor = if (refDelta < -0.005) TrendDown else TrendUp

  val showDayInLabels = remember(isWeekly, filteredPoints, timeframe, nowMs) {
    val spansMultipleDays = filteredPoints.size >= 2 &&
      MarketTimeUtils.getTradingSessionKey(filteredPoints.first().timestampMs) !=
      MarketTimeUtils.getTradingSessionKey(filteredPoints.last().timestampMs)
    val closedHistory = timeframe != ChartTimeframe.LIVE && !MarketTimeUtils.getMarketSessionInfo(nowMs).isOpen
    isWeekly || spansMultipleDays || closedHistory
  }

  var hoveredIndex by remember(metal, timeframe, baseline) { mutableStateOf<Int?>(null) }

  val inspectedIdx = hoveredIndex?.coerceIn(0, max(0, filteredPoints.lastIndex))
  val inspectedPoint = if (filteredPoints.isNotEmpty()) {
    filteredPoints[inspectedIdx ?: filteredPoints.lastIndex]
  } else null

  Column(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(12.dp))
      .background(palette.cardInner.copy(alpha = 0.82f))
      .border(1.dp, palette.border.copy(alpha = 0.85f), RoundedCornerShape(12.dp))
      .padding(horizontal = 10.dp, vertical = 9.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    // Top Header: Timeframe title + Delta vs selected Open/PrevClose baseline
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = timeframe.statusLabel,
        style = MaterialTheme.typography.labelMedium,
        color = palette.textMuted,
      )
      if (latestChartPrice != null && refPrice != null) {
        val sign = if (refDelta > 0.005) "+" else if (refDelta < -0.005) "-" else ""
        val deltaColor = when {
          refDelta < -0.005 -> TrendDown
          refDelta > 0.005 -> TrendUp
          else -> palette.textMuted
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
          Text(
            text = "$primaryLabelText: $sign$${MarketTimeUtils.formatNumber(abs(refDelta), 2)} ($sign${MarketTimeUtils.formatNumber(abs(refDeltaPct), 2)}%)",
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

    // Inspector bar
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(8.dp))
        .background(palette.surface.copy(alpha = 0.8f))
        .border(1.dp, palette.border.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
        .clickable(enabled = inspectedIdx != null) { hoveredIndex = null }
        .padding(horizontal = 10.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (inspectedPoint != null) {
        val base = refPrice ?: filteredPoints.first().priceUsd
        val diff = inspectedPoint.priceUsd - base
        val sign = if (diff > 0.005) "+" else if (diff < -0.005) "-" else ""
        val diffColor = when {
          diff < -0.005 -> TrendDown
          diff > 0.005 -> TrendUp
          else -> palette.textMuted
        }
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = "المؤشر:",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textMuted,
          )
          CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text(
              text = "$${MarketTimeUtils.formatNumber(inspectedPoint.priceUsd, 2)}",
              style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
              color = palette.textPrimary,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "($sign$${MarketTimeUtils.formatNumber(abs(diff), 2)})",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
              color = diffColor,
            )
          }
        }
        val tStr = if (showDayInLabels) {
          MarketTimeUtils.formatIraqDayAndClock(inspectedPoint.timestampMs)
        } else {
          MarketTimeUtils.formatIraqClock(inspectedPoint.timestampMs, includeSeconds = true)
        }
        val prefix = if (inspectedIdx == null) "الأحدث: " else "نقطة: "
        Text(
          text = "$prefix$tStr (بغداد)",
          style = MaterialTheme.typography.labelSmall,
          color = palette.accentHighlight,
          fontWeight = FontWeight.SemiBold,
        )
      } else {
        Text(
          text = "المؤشر: —",
          style = MaterialTheme.typography.labelSmall,
          color = palette.textMuted,
        )
        Text(
          text = "لا توجد نقاط مسجلة بعد",
          style = MaterialTheme.typography.labelSmall,
          color = palette.textMuted,
        )
      }
    }

    // Canvas Chart (LTR coordinate space)
    val latestFilteredPoints by rememberUpdatedState(filteredPoints)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
      BoxWithConstraints(
        modifier = Modifier
          .fillMaxWidth()
          .height(152.dp)
          .testTag("price_chart_canvas")
          .pointerInput(Unit) {
            detectTapGestures { offset ->
              val pts = latestFilteredPoints
              if (pts.isNotEmpty() && size.width > 0) {
                val ratio = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                val tappedIdx = (ratio * (pts.size - 1)).roundToInt()
                hoveredIndex = if (hoveredIndex == tappedIdx) null else tappedIdx
              }
            }
          }
          .pointerInput(Unit) {
            detectHorizontalDragGestures(
              onDragEnd = { hoveredIndex = null },
              onDragCancel = { hoveredIndex = null },
              onHorizontalDrag = { change, _ ->
                val pts = latestFilteredPoints
                if (pts.isNotEmpty() && size.width > 0) {
                  val ratio = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                  hoveredIndex = (ratio * (pts.size - 1)).roundToInt()
                }
              },
            )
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
          val dataSpan = max(dataMax - dataMin, max(dataMax * 0.001, 0.1))

          val includeSecondaryInBounds = secondaryRefPrice != null && (
            (timeframe != ChartTimeframe.ONE_HOUR && timeframe != ChartTimeframe.FOUR_HOURS) ||
              abs(secondaryRefPrice - dataMid) <= dataSpan * 2.5
            )
          val boundedSecondary = if (includeSecondaryInBounds) secondaryRefPrice else null

          val minV = listOfNotNull(dataMin, refPrice, boundedSecondary).minOrNull() ?: 0.0
          val maxV = listOfNotNull(dataMax, refPrice, boundedSecondary).maxOrNull() ?: 0.0
          val pad = max((maxV - minV) * 0.14, max(maxV * 0.0008, 0.05))
          val lo = minV - pad
          val hi = maxV + pad
          val range = (hi - lo).coerceAtLeast(0.01)

          val density = LocalDensity.current
          val boxHeightPx = constraints.maxHeight.toFloat()
          val topPadPx = with(density) { 10.dp.toPx() }
          val botPadPx = with(density) { 10.dp.toPx() }
          val pillHeightPx = with(density) { 20.dp.toPx() }
          val pillEdgePadPx = with(density) { 4.dp.toPx() }
          val pillGapPx = with(density) { 3.dp.toPx() }
          val pillHorizontalOffsetPx = with(density) { 6.dp.toPx() }.roundToInt()
          val usableHPx = (boxHeightPx - topPadPx - botPadPx).coerceAtLeast(10f)

          fun normY(price: Double): Float {
            val norm = ((price - lo) / range).toFloat().coerceIn(0f, 1f)
            return topPadPx + (1f - norm) * usableHPx
          }

          val visibleSecondaryPrice = secondaryRefPrice?.takeIf { it in lo..hi }

          Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val topPad = 10.dp.toPx()
            val botPad = 10.dp.toPx()
            val usableH = (h - topPad - botPad).coerceAtLeast(10f)

            val gridDash = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
            val gridColor = palette.textMuted.copy(alpha = 0.16f)
            drawLine(gridColor, Offset(0f, topPad + usableH * 0.15f), Offset(w, topPad + usableH * 0.15f), strokeWidth = 1.dp.toPx(), pathEffect = gridDash)
            drawLine(gridColor, Offset(0f, topPad + usableH * 0.5f), Offset(w, topPad + usableH * 0.5f), strokeWidth = 1.dp.toPx(), pathEffect = gridDash)
            drawLine(gridColor, Offset(0f, topPad + usableH * 0.85f), Offset(w, topPad + usableH * 0.85f), strokeWidth = 1.dp.toPx(), pathEffect = gridDash)

            fun mapX(idx: Int, total: Int): Float =
              if (total <= 1) w - 8.dp.toPx() else (idx.toFloat() / (total - 1).toFloat()) * (w - 10.dp.toPx()) + 4.dp.toPx()

            fun mapY(price: Double): Float {
              val norm = ((price - lo) / range).toFloat().coerceIn(0f, 1f)
              return topPad + (1f - norm) * usableH
            }

            val openDash = PathEffect.dashPathEffect(floatArrayOf(12f, 7f), 0f)
            val closeDash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

            // Draw secondary reference linear path first (if in range)
            if (visibleSecondaryPrice != null) {
              val secY = mapY(visibleSecondaryPrice).coerceIn(topPad, topPad + usableH)
              drawLine(
                color = secondaryLineColor.copy(alpha = 0.72f),
                start = Offset(0f, secY),
                end = Offset(w, secY),
                strokeWidth = 1.2.dp.toPx(),
                pathEffect = if (secondaryIsClose) closeDash else openDash,
              )
            }

            // Draw primary selected reference linear path (Session Open or Previous Close)
            if (refPrice != null) {
              val refY = mapY(refPrice).coerceIn(topPad, topPad + usableH)
              drawLine(
                color = primaryLineColor.copy(alpha = 0.92f),
                start = Offset(0f, refY),
                end = Offset(w, refY),
                strokeWidth = 1.65.dp.toPx(),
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
                colors = listOf(chartColor.copy(alpha = 0.34f), Color.Transparent),
                startY = topPad,
                endY = topPad + usableH,
              ),
            )

            drawPath(
              path = linePath,
              color = chartColor,
              style = Stroke(
                width = 2.4.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
              ),
            )

            val endPt = coords.last()
            drawCircle(color = chartColor.copy(alpha = 0.25f), radius = 8.dp.toPx(), center = endPt)
            drawCircle(color = chartColor, radius = 4.dp.toPx(), center = endPt)

            val hiIdx = inspectedIdx
            if (hiIdx != null && hiIdx in coords.indices) {
              val hp = coords[hiIdx]
              drawLine(
                color = palette.textPrimary.copy(alpha = 0.45f),
                start = Offset(hp.x, topPad),
                end = Offset(hp.x, topPad + usableH),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f),
              )
              drawCircle(color = palette.background, radius = 6.dp.toPx(), center = hp)
              drawCircle(color = palette.accentHighlight, radius = 4.5.dp.toPx(), center = hp)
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
                text = "$secondaryLabelText $${MarketTimeUtils.formatNumber(visibleSecondaryPrice, 2)}",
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
                text = "$primaryLabelText $${MarketTimeUtils.formatNumber(refPrice, 2)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 9.sp),
                color = primaryLineColor,
                fontWeight = FontWeight.Bold,
              )
            }
          }

          // Accurate Y-Axis scale readouts reflecting full chart vertical range (hi / lo)
          Column(
            modifier = Modifier
              .fillMaxSize()
              .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.Start,
          ) {
            Text(
              text = "$${MarketTimeUtils.formatNumber(hi, 2)}",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 9.sp),
              color = palette.textMuted.copy(alpha = 0.78f),
              modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(palette.background.copy(alpha = 0.65f))
                .padding(horizontal = 4.dp, vertical = 1.dp),
            )
            Text(
              text = "$${MarketTimeUtils.formatNumber(lo, 2)}",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 9.sp),
              color = palette.textMuted.copy(alpha = 0.78f),
              modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(palette.background.copy(alpha = 0.65f))
                .padding(horizontal = 4.dp, vertical = 1.dp),
            )
          }
        }
      }
    }

    // Chart Footer Axis: Start/Latest Times + Color-coded Open/PrevClose Legend
    val startLabel = filteredPoints.firstOrNull()?.let {
      val formatted = if (showDayInLabels) MarketTimeUtils.formatIraqDayAndClock(it.timestampMs) else MarketTimeUtils.formatIraqClock(it.timestampMs, includeSeconds = false)
      "البداية: $formatted"
    } ?: "البداية: —"
    val endLabel = filteredPoints.lastOrNull()?.let {
      val formatted = if (showDayInLabels) MarketTimeUtils.formatIraqDayAndClock(it.timestampMs) else MarketTimeUtils.formatIraqClock(it.timestampMs, includeSeconds = false)
      "الأحدث: $formatted"
    } ?: "الأحدث: —"

    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(top = 2.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(text = startLabel, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = palette.textMuted)
        Text(text = endLabel, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = palette.textMuted)
      }

      if (openLinePrice != null || closeLinePrice != null) {
        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
          if (openLinePrice != null) {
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
                text = "${baselines.openLabel}: $${MarketTimeUtils.formatNumber(openLinePrice, 2)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 10.sp),
                color = palette.openLine,
                fontWeight = if (!isCloseSelected) FontWeight.Bold else FontWeight.Medium,
              )
            }
          }
          if (closeLinePrice != null) {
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
                text = "${baselines.closeLabel}: $${MarketTimeUtils.formatNumber(closeLinePrice, 2)}",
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
