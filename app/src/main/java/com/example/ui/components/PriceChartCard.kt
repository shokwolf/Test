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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun PriceChartSection(
  metal: MetalType,
  series: List<PricePoint>,
  currentPrice: Double?,
  openPrice: Double?,
  prevClosePrice: Double?,
  timeframe: ChartTimeframe,
  baseline: ChartBaseline,
  onSelectTimeframe: (ChartTimeframe) -> Unit,
  onSelectBaseline: (ChartBaseline) -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  val nowMs = remember(series.lastOrNull()?.timestampMs, currentPrice) { System.currentTimeMillis() }

  val refPrice = remember(baseline, prevClosePrice, openPrice, series, currentPrice) {
    when (baseline) {
      ChartBaseline.PREV_CLOSE -> prevClosePrice ?: openPrice ?: series.firstOrNull()?.priceUsd ?: currentPrice
      ChartBaseline.OPEN -> openPrice ?: prevClosePrice ?: series.firstOrNull()?.priceUsd ?: currentPrice
    }
  }

  val secondaryRefPrice = remember(baseline, prevClosePrice, openPrice) {
    when (baseline) {
      ChartBaseline.OPEN -> prevClosePrice?.takeIf { openPrice == null || abs(it - openPrice) > 0.01 }
      ChartBaseline.PREV_CLOSE -> openPrice?.takeIf { prevClosePrice == null || abs(it - prevClosePrice) > 0.01 }
    }
  }

  val filteredPoints = remember(series, timeframe, currentPrice, openPrice, refPrice) {
    val sliced = when (timeframe) {
      ChartTimeframe.LIVE -> series.takeLast(45)
      ChartTimeframe.ONE_HOUR -> {
        val cutoff = nowMs - 3_600_000L
        val recent = series.filter { it.timestampMs >= cutoff }
        if (recent.size >= 2) recent else series.takeLast(60)
      }
      ChartTimeframe.DAY -> series
    }
    when {
      sliced.size >= 2 -> sliced
      sliced.size == 1 -> {
        val only = sliced[0]
        val startVal = refPrice ?: openPrice ?: only.priceUsd
        listOf(PricePoint(startVal, only.timestampMs - 1000L), only)
      }
      currentPrice != null && currentPrice.isFinite() -> {
        val base = refPrice ?: openPrice ?: currentPrice
        listOf(PricePoint(base, nowMs - 1000L), PricePoint(currentPrice, nowMs))
      }
      else -> emptyList()
    }
  }

  val latestChartPrice = currentPrice ?: filteredPoints.lastOrNull()?.priceUsd
  val refDelta = if (latestChartPrice != null && refPrice != null) latestChartPrice - refPrice else 0.0
  val refDeltaPct = if (latestChartPrice != null && refPrice != null && refPrice > 0.0) (refDelta / refPrice) * 100.0 else 0.0
  val chartColor = if (refDelta < -0.005) TrendDown else TrendUp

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
            text = "${baseline.label}: $sign$${MarketTimeUtils.formatNumber(abs(refDelta), 2)} ($sign${MarketTimeUtils.formatNumber(abs(refDeltaPct), 2)}%)",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
            color = deltaColor,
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
        val tStr = MarketTimeUtils.formatIraqClock(inspectedPoint.timestampMs, includeSeconds = true)
        val prefix = if (inspectedIdx == null) "الأحدث: " else "نقطة: "
        Text(
          text = "$prefix$tStr (بغداد)",
          style = MaterialTheme.typography.labelSmall,
          color = palette.accentHighlight,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier.clickable(enabled = inspectedIdx != null) { hoveredIndex = null },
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
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
      BoxWithConstraints(
        modifier = Modifier
          .fillMaxWidth()
          .height(148.dp)
          .testTag("price_chart_canvas")
          .pointerInput(filteredPoints) {
            detectTapGestures { offset ->
              if (filteredPoints.isNotEmpty() && size.width > 0) {
                val ratio = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                val tappedIdx = (ratio * (filteredPoints.size - 1)).roundToInt()
                hoveredIndex = if (hoveredIndex == tappedIdx) null else tappedIdx
              }
            }
          }
          .pointerInput(filteredPoints) {
            detectHorizontalDragGestures(
              onDragEnd = { hoveredIndex = null },
              onDragCancel = { hoveredIndex = null },
              onHorizontalDrag = { change, _ ->
                if (filteredPoints.isNotEmpty() && size.width > 0) {
                  val ratio = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                  hoveredIndex = (ratio * (filteredPoints.size - 1)).roundToInt()
                }
              },
            )
          },
        contentAlignment = Alignment.Center,
      ) {
        if (filteredPoints.isEmpty()) {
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
          val minV = listOfNotNull(values.minOrNull(), refPrice, secondaryRefPrice).minOrNull() ?: 0.0
          val maxV = listOfNotNull(values.maxOrNull(), refPrice, secondaryRefPrice).maxOrNull() ?: 0.0
          val pad = max((maxV - minV) * 0.14, max(maxV * 0.0008, 0.05))
          val lo = minV - pad
          val hi = maxV + pad
          val range = (hi - lo).coerceAtLeast(0.01)

          val boxHeightPx = constraints.maxHeight.toFloat()
          val topPadPx = with(androidx.compose.ui.platform.LocalDensity.current) { 10.dp.toPx() }
          val botPadPx = with(androidx.compose.ui.platform.LocalDensity.current) { 10.dp.toPx() }
          val usableHPx = (boxHeightPx - topPadPx - botPadPx).coerceAtLeast(10f)

          fun normY(price: Double): Float {
            val norm = ((price - lo) / range).toFloat().coerceIn(0f, 1f)
            return topPadPx + (1f - norm) * usableHPx
          }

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

            // Secondary subtle reference line (the other baseline: PrevClose if Open active, or Open if PrevClose active)
            if (secondaryRefPrice != null) {
              val secY = mapY(secondaryRefPrice).coerceIn(topPad, topPad + usableH)
              drawLine(
                color = palette.textMuted.copy(alpha = 0.34f),
                start = Offset(0f, secY),
                end = Offset(w, secY),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 7f), 0f),
              )
            }

            // Primary selected reference line (Open or Previous Close)
            if (refPrice != null) {
              val refY = mapY(refPrice).coerceIn(topPad, topPad + usableH)
              drawLine(
                color = palette.accent.copy(alpha = 0.82f),
                start = Offset(0f, refY),
                end = Offset(w, refY),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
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

          // Inline floating pill badge right on the Open / Prev-Close reference line
          if (refPrice != null) {
            val refYPx = normY(refPrice)
            val badgeYPx = (refYPx - 24f).coerceIn(4f, (boxHeightPx - 36f).coerceAtLeast(4f))
            Box(
              modifier = Modifier
                .align(Alignment.TopEnd)
                .offset { IntOffset(-8, badgeYPx.roundToInt()) }
                .clip(RoundedCornerShape(6.dp))
                .background(palette.background.copy(alpha = 0.88f))
                .border(1.dp, palette.accent.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp)
                .testTag("chart_ref_pill"),
            ) {
              Text(
                text = "${baseline.label} $${MarketTimeUtils.formatNumber(refPrice, 2)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 9.sp),
                color = palette.accentHighlight,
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

    // Chart Footer Axis: Start Time | Open & PrevClose Reference | Latest Time
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(top = 2.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      val startLabel = filteredPoints.firstOrNull()?.let {
        "البداية: ${MarketTimeUtils.formatIraqClock(it.timestampMs, includeSeconds = false)}"
      } ?: "البداية: —"
      val refLabel = buildString {
        if (openPrice != null) append("فتح: $${MarketTimeUtils.formatNumber(openPrice, 2)}")
        if (openPrice != null && prevClosePrice != null) append(" | ")
        if (prevClosePrice != null) append("إغلاق: $${MarketTimeUtils.formatNumber(prevClosePrice, 2)}")
        if (isEmpty()) append("المرجع: —")
      }
      val endLabel = filteredPoints.lastOrNull()?.let {
        "الأحدث: ${MarketTimeUtils.formatIraqClock(it.timestampMs, includeSeconds = false)}"
      } ?: "الأحدث: —"

      Text(text = startLabel, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = palette.textMuted)
      Text(text = refLabel, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = palette.accent)
      Text(text = endLabel, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = palette.textMuted)
    }
  }
}

@Composable
private fun <T> SegmentedChipRow(
  items: List<T>,
  selected: T,
  labelOf: (T) -> String,
  tagPrefix: String,
  onSelect: (T) -> Unit,
) {
  val palette = LocalCalcPalette.current
  Row(
    modifier = Modifier
      .clip(RoundedCornerShape(9.dp))
      .background(palette.surface.copy(alpha = 0.72f))
      .border(1.dp, palette.border.copy(alpha = 0.7f), RoundedCornerShape(9.dp))
      .padding(2.dp),
    horizontalArrangement = Arrangement.spacedBy(2.dp),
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
          .padding(horizontal = 10.dp, vertical = 8.dp),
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
