package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.GoldSilverMath
import com.example.domain.MarketTimeUtils
import com.example.model.CachedMarketSnapshot
import com.example.model.ChartTimeframe
import com.example.model.ConnectionMode
import com.example.model.MarketSessionInfo
import com.example.model.MetalType
import com.example.model.OhlcBar
import com.example.model.OhlcSnapshotUi
import com.example.ui.theme.LocalCalcPalette
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.TrendDown
import com.example.ui.theme.TrendDownBg
import com.example.ui.theme.TrendDownBorder
import com.example.ui.theme.TrendUp
import com.example.ui.theme.TrendUpBg
import com.example.ui.theme.TrendUpBorder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TradingViewChartCard(
  activeMetal: MetalType,
  chartTimeframe: ChartTimeframe,
  ohlc: OhlcSnapshotUi,
  ohlcBars: List<OhlcBar>,
  sessionInfo: MarketSessionInfo,
  isOnline: Boolean,
  isFullscreen: Boolean = false,
  isFetchingOhlc: Boolean = false,
  isRealtimeStreamActive: Boolean = false,
  liveSpotUsd: Double? = null,
  fxRate: Double? = null,
  priceDirection: Int = 0,
  connectionMode: ConnectionMode = ConnectionMode.ONLINE,
  isFetchingNow: Boolean = false,
  statusMessage: String = "",
  autoSync: Boolean = true,
  lastSyncTime: String = "",
  cachedSnapshot: CachedMarketSnapshot = CachedMarketSnapshot(),
  cacheAgeText: String = "",
  goldOz: Double? = null,
  silverOz: Double? = null,
  onToggleAutoSync: () -> Unit = {},
  onManualRefresh: () -> Unit = {},
  onRestoreCachedPrices: () -> Unit = {},
  onSelectTimeframe: (ChartTimeframe) -> Unit,
  onRefreshOhlc: () -> Unit,
  onToggleFullscreen: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  val haptics = LocalHapticFeedback.current
  val context = LocalContext.current

  Column(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(if (isFullscreen) 0.dp else 18.dp))
      .background(
        Brush.verticalGradient(
          listOf(palette.elevated.copy(alpha = 0.96f), palette.cardInner.copy(alpha = 0.97f)),
        ),
      )
      .then(
        if (!isFullscreen) {
          Modifier
            .border(
              width = 1.3.dp,
              brush = Brush.verticalGradient(listOf(palette.accentHighlight.copy(alpha = 0.65f), palette.border)),
              shape = RoundedCornerShape(18.dp),
            )
            .royalCardFrame(palette, emphasized = true)
        } else {
          Modifier
        },
      )
      .padding(14.dp)
      .testTag(if (isFullscreen) "tradingview_fullscreen_card" else "tradingview_chart_card"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    // Header Row: Title, Symbol Pill, External TradingView Link, Fullscreen Toggle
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
          imageVector = Icons.Default.CandlestickChart,
          contentDescription = "تشارت البورصة المباشر",
          tint = palette.accentHighlight,
          modifier = Modifier.size(22.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = "تشارت TradingView — ${activeMetal.arabicName}",
            style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.5.sp),
            color = palette.accentHighlight,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(
                text = activeMetal.tvSymbol,
                style = MaterialTheme.typography.labelSmall.copy(
                  fontFamily = MonoFontFamily,
                  fontSize = 11.5.sp,
                ),
                color = palette.textPrimary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
              )
              Text(
                text = "• Asia/Baghdad",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                color = palette.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Box(
          modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (sessionInfo.isOpen) TrendUpBg else StatusWarning.copy(alpha = 0.14f))
            .border(1.dp, if (sessionInfo.isOpen) TrendUpBorder else StatusWarning.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
            .padding(horizontal = 9.dp, vertical = 4.dp),
        ) {
          Text(
            text = sessionInfo.badgeText,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
            color = if (sessionInfo.isOpen) TrendUp else StatusWarning,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
          )
        }

        Box(
          modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surface)
            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
            .clickable {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              runCatching {
                val tvUrl = Uri.parse("https://www.tradingview.com/chart/?symbol=${Uri.encode(activeMetal.tvSymbol)}")
                context.startActivity(Intent(Intent.ACTION_VIEW, tvUrl))
              }
            }
            .testTag("tv_external_open_button"),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
            contentDescription = "فتح في TradingView",
            tint = palette.accent,
            modifier = Modifier.size(18.dp),
          )
        }

        Box(
          modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surface)
            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
            .clickable {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onToggleFullscreen()
            }
            .testTag("tv_fullscreen_button"),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = if (isFullscreen) Icons.Default.CloseFullscreen else Icons.Default.OpenInFull,
            contentDescription = if (isFullscreen) "تصغير الشارت" else "تكبير الشارت",
            tint = palette.accentHighlight,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }

    // Merged Live Sync & Connection Strip (no duplicate badges, no seconds selector)
    if (!isFullscreen) {
      MergedLiveSyncStrip(
        activeMetal = activeMetal,
        connectionMode = connectionMode,
        isOnline = isOnline,
        isFetching = isFetchingNow || isFetchingOhlc,
        statusMessage = statusMessage,
        autoSync = autoSync,
        lastSyncTime = lastSyncTime,
        cachedSnapshot = cachedSnapshot,
        cacheAgeText = cacheAgeText,
        goldOz = goldOz,
        silverOz = silverOz,
        onToggleAutoSync = onToggleAutoSync,
        onManualRefresh = onManualRefresh,
        onRestoreCachedPrices = onRestoreCachedPrices,
      )
    }

    // Live Spot Price Strip synchronized moment-by-moment
    TradingViewLiveSpotStrip(
      activeMetal = activeMetal,
      liveSpotUsd = liveSpotUsd,
      fxRate = fxRate,
      priceDirection = priceDirection,
      phaseDescription = sessionInfo.phaseDescription,
    )

    // OHLC Strip (Open / High / Low / Close)
    OhlcReadoutCard(
      ohlc = ohlc,
      iraqClockText = sessionInfo.iraqClockText,
      showRefreshButton = isFullscreen,
      onRefreshOhlc = onRefreshOhlc,
    )

    // Popular Timeframe Selector Pills (1m, 5m, 15m, 1h, 4h, 1D, 1W, 1M)
    FlowRow(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .background(palette.surface)
        .border(1.dp, palette.border, RoundedCornerShape(12.dp))
        .padding(4.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      ChartTimeframe.entries.forEach { tf ->
        val selected = chartTimeframe == tf
        Box(
          modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) palette.accentTint else Color.Transparent)
            .then(
              if (selected) Modifier.border(1.dp, palette.accent.copy(alpha = 0.7f), RoundedCornerShape(9.dp))
              else Modifier,
            )
            .clickable {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onSelectTimeframe(tf)
            }
            .testTag("tv_tf_${tf.name.lowercase()}")
            .padding(horizontal = 11.dp, vertical = 10.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = tf.label,
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
            color = if (selected) palette.accentHighlight else palette.textMuted,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
          )
        }
      }
    }

    // Native High-Speed Interactive Live Candlestick Chart (Crash-free 60fps Compose Canvas)
    NativeCandlestickChartBox(
      activeMetal = activeMetal,
      chartTimeframe = chartTimeframe,
      ohlcBars = ohlcBars,
      liveSpotUsd = liveSpotUsd,
      priceDirection = priceDirection,
      isOnline = isOnline,
      isFetchingOhlc = isFetchingOhlc,
      height = if (isFullscreen) 440.dp else 310.dp,
      onRefreshOhlc = onRefreshOhlc,
      modifier = if (isFullscreen) Modifier.weight(1f, fill = true) else Modifier,
    )
  }
}

@Composable
private fun NativeCandlestickChartBox(
  activeMetal: MetalType,
  chartTimeframe: ChartTimeframe,
  ohlcBars: List<OhlcBar>,
  liveSpotUsd: Double?,
  priceDirection: Int,
  isOnline: Boolean,
  isFetchingOhlc: Boolean,
  height: Dp,
  onRefreshOhlc: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  val density = LocalDensity.current
  val validSpot = liveSpotUsd?.takeIf { it.isFinite() && it > 0.0 }

  val displayBars = remember(ohlcBars, validSpot) {
    when {
      ohlcBars.isNotEmpty() && validSpot != null ->
        GoldSilverMath.updateOhlcSeriesWithLivePrice(ohlcBars, validSpot)
      ohlcBars.isNotEmpty() -> ohlcBars
      validSpot != null -> listOf(
        OhlcBar(
          openUsd = validSpot,
          highUsd = validSpot,
          lowUsd = validSpot,
          closeUsd = validSpot,
          timestampMs = System.currentTimeMillis(),
        ),
      )
      else -> emptyList()
    }
  }

  var inspectedIndex by remember(activeMetal, chartTimeframe, displayBars.size) { mutableStateOf<Int?>(null) }
  var chartWidthPx by remember { mutableStateOf(1) }

  if (displayBars.isEmpty()) {
    Column(
      modifier = modifier
        .fillMaxWidth()
        .height(220.dp)
        .clip(RoundedCornerShape(14.dp))
        .background(palette.cardInner)
        .border(1.dp, palette.border, RoundedCornerShape(14.dp))
        .padding(16.dp)
        .testTag("tradingview_empty_chart"),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      if (isFetchingOhlc && isOnline) {
        CircularProgressIndicator(color = palette.accent, modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
        Spacer(Modifier.height(10.dp))
        Text(
          text = "جارٍ تحميل شموع ${activeMetal.arabicName} (${chartTimeframe.label})...",
          style = MaterialTheme.typography.labelLarge,
          color = palette.accentHighlight,
          textAlign = TextAlign.Center,
        )
      } else {
        Icon(
          imageVector = if (isOnline) Icons.Default.CandlestickChart else Icons.Default.CloudOff,
          contentDescription = "حالة الشارت",
          tint = StatusWarning,
          modifier = Modifier.size(28.dp),
        )
        Spacer(Modifier.height(8.dp))
        Text(
          text = if (isOnline) "تعذر تحميل تاريخ الشموع حالياً" else "لا يوجد اتصال بالإنترنت لعرض الشموع",
          style = MaterialTheme.typography.labelLarge,
          color = palette.accentHighlight,
          textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Row(
          modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(palette.accentTint)
            .border(1.dp, palette.accent, RoundedCornerShape(10.dp))
            .clickable(onClick = onRefreshOhlc)
            .padding(horizontal = 14.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(Icons.Default.Refresh, contentDescription = "إعادة التحميل", tint = palette.accentHighlight, modifier = Modifier.size(16.dp))
          Text("تحديث التشارت", style = MaterialTheme.typography.labelMedium, color = palette.accentHighlight)
        }
      }
    }
    return
  }

  val minPriceRaw = minOf(
    displayBars.minOf { it.lowUsd },
    validSpot ?: Double.POSITIVE_INFINITY,
  )
  val maxPriceRaw = maxOf(
    displayBars.maxOf { it.highUsd },
    validSpot ?: Double.NEGATIVE_INFINITY,
  )
  val rawSpan = maxPriceRaw - minPriceRaw
  val pad = if (rawSpan > 0.0) rawSpan * 0.14 else (maxPriceRaw * 0.0025).coerceAtLeast(if (activeMetal == MetalType.SILVER) 0.05 else 1.5)
  val minPrice = (minPriceRaw - pad).coerceAtLeast(0.01)
  val maxPrice = maxPriceRaw + pad
  val priceSpan = (maxPrice - minPrice).coerceAtLeast(0.0001)

  val midPrice = (minPrice + maxPrice) / 2.0
  val qHighPrice = minPrice + priceSpan * 0.75
  val qLowPrice = minPrice + priceSpan * 0.25

  val lastBar = displayBars.last()
  val spotForLine = validSpot ?: lastBar.closeUsd
  val targetSpotRatio = ((spotForLine - minPrice) / priceSpan).toFloat().coerceIn(0f, 1f)
  val animatedSpotRatio by animateFloatAsState(
    targetValue = targetSpotRatio,
    animationSpec = tween(durationMillis = 150),
    label = "animatedSpotRatio",
  )

  val activeColor = when {
    priceDirection > 0 -> TrendUp
    priceDirection < 0 -> TrendDown
    lastBar.closeUsd >= lastBar.openUsd -> TrendUp
    else -> TrendDown
  }

  val inspectedBar = inspectedIndex?.let { idx -> displayBars.getOrNull(idx) }
  val timeAxisLabelWidth = remember(displayBars, chartTimeframe) {
    val firstTs = displayBars.firstOrNull()?.timestampMs ?: 0L
    val midTs = displayBars.getOrNull(displayBars.size / 2)?.timestampMs ?: 0L
    val lastTs = displayBars.lastOrNull()?.timestampMs ?: 0L
    val useDay = chartTimeframe in setOf(ChartTimeframe.H4, ChartTimeframe.D1, ChartTimeframe.W1, ChartTimeframe.MO1)
    fun fmt(ts: Long): String {
      if (ts <= 0L) return "—"
      return if (useDay) MarketTimeUtils.formatIraqDayAndClock(ts) else MarketTimeUtils.formatIraqClock(ts, includeSeconds = false)
    }
    Triple(fmt(firstTs), fmt(midTs), fmt(lastTs))
  }

  val rightAxisWidthDp = 70.dp
  val rightAxisWidthPx = with(density) { rightAxisWidthDp.toPx() }

  fun pickCandleIndex(offsetX: Float): Int? {
    if (displayBars.isEmpty()) return null
    val plotWidth = (chartWidthPx - rightAxisWidthPx - with(density) { 12.dp.toPx() }).coerceAtLeast(1f)
    val leftMargin = with(density) { 6.dp.toPx() }
    val rel = ((offsetX - leftMargin) / plotWidth).coerceIn(0f, 0.9999f)
    return (rel * displayBars.size).toInt().coerceIn(0, displayBars.lastIndex)
  }

  Column(
    modifier = modifier
      .fillMaxWidth()
      .height(height)
      .clip(RoundedCornerShape(14.dp))
      .background(palette.background.copy(alpha = 0.94f))
      .border(1.dp, palette.border, RoundedCornerShape(14.dp))
      .padding(horizontal = 8.dp, vertical = 8.dp)
      .testTag("native_candlestick_chart"),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    // Top Chart Sub-bar: Selected Candle OHLC or Live Touch Prompt (fixed height prevents jitter)
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .height(20.dp)
        .padding(horizontal = 4.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (inspectedBar != null) {
        val barUp = inspectedBar.closeUsd >= inspectedBar.openUsd
        val barColor = if (barUp) TrendUp else TrendDown
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
          Text(
            text = "${MarketTimeUtils.formatIraqDayAndClock(inspectedBar.timestampMs)} | " +
              "O:${MarketTimeUtils.formatNumber(inspectedBar.openUsd, activeMetal.decimals)} " +
              "H:${MarketTimeUtils.formatNumber(inspectedBar.highUsd, activeMetal.decimals)} " +
              "L:${MarketTimeUtils.formatNumber(inspectedBar.lowUsd, activeMetal.decimals)} " +
              "C:${MarketTimeUtils.formatNumber(inspectedBar.closeUsd, activeMetal.decimals)}",
            style = MaterialTheme.typography.labelSmall.copy(
              fontFamily = MonoFontFamily,
              fontSize = 11.sp,
              fontFeatureSettings = "tnum",
            ),
            color = barColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
              .weight(1f)
              .clickable { inspectedIndex = null },
          )
        }
      } else {
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = "اسحب أو المس الشموع لمعاينة O/H/L/C • تحديث فوري مع البورصة",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = palette.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      if (isFetchingOhlc) {
        CircularProgressIndicator(
          color = palette.accent,
          strokeWidth = 2.dp,
          modifier = Modifier.size(14.dp),
        )
      }
    }

    // Plot Area + Right Price Scale (forced LTR so candles advance left -> right cleanly)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
      Box(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .onSizeChanged { chartWidthPx = it.width.coerceAtLeast(1) }
          .pointerInput(displayBars) {
            detectTapGestures(
              onTap = { pos ->
                val picked = pickCandleIndex(pos.x)
                inspectedIndex = if (inspectedIndex == picked) null else picked
              },
              onDoubleTap = { inspectedIndex = null },
            )
          }
          .pointerInput(displayBars) {
            detectHorizontalDragGestures(
              onDragStart = { pos -> inspectedIndex = pickCandleIndex(pos.x) },
              onHorizontalDrag = { change, _ ->
                change.consume()
                inspectedIndex = pickCandleIndex(change.position.x)
              },
              onDragEnd = { },
            )
          },
      ) {
        val gridLineColor = palette.borderSoft.copy(alpha = 0.45f)
        val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f) }

        Canvas(modifier = Modifier.fillMaxSize()) {
          val leftPad = 6.dp.toPx()
          val plotRight = (size.width - rightAxisWidthPx - 4.dp.toPx()).coerceAtLeast(leftPad + 20f)
          val plotWidth = plotRight - leftPad
          val topPad = 8.dp.toPx()
          val botPad = 8.dp.toPx()
          val plotHeight = (size.height - topPad - botPad).coerceAtLeast(20f)

          fun yFor(price: Double): Float {
            val ratio = ((price - minPrice) / priceSpan).toFloat().coerceIn(0f, 1f)
            return topPad + plotHeight * (1f - ratio)
          }

          // Horizontal & Vertical Grid
          listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { frac ->
            val y = topPad + plotHeight * frac
            drawLine(
              color = gridLineColor,
              start = Offset(leftPad, y),
              end = Offset(plotRight, y),
              strokeWidth = 1.dp.toPx(),
            )
          }
          listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
            val x = leftPad + plotWidth * frac
            drawLine(
              color = gridLineColor.copy(alpha = 0.25f),
              start = Offset(x, topPad),
              end = Offset(x, topPad + plotHeight),
              strokeWidth = 1.dp.toPx(),
            )
          }

          // Candlesticks
          val count = displayBars.size
          val slotWidth = plotWidth / count.coerceAtLeast(1)
          val candleBodyWidth = min(max(slotWidth * 0.62f, 2.5.dp.toPx()), 16.dp.toPx())
          val wickWidth = min(max(slotWidth * 0.16f, 1.2.dp.toPx()), 2.4.dp.toPx())

          displayBars.forEachIndexed { idx, bar ->
            val cx = if (count == 1) {
              leftPad + plotWidth * 0.72f
            } else {
              leftPad + slotWidth * idx + slotWidth * 0.5f
            }
            val isBull = bar.closeUsd >= bar.openUsd
            val candleColor = if (isBull) TrendUp else TrendDown

            val yHigh = yFor(bar.highUsd)
            val yLow = yFor(bar.lowUsd)
            val yOpen = yFor(bar.openUsd)
            val yClose = yFor(bar.closeUsd)

            // Selected Highlight Band
            if (inspectedIndex == idx) {
              drawLine(
                color = palette.accentHighlight.copy(alpha = 0.55f),
                start = Offset(cx, topPad),
                end = Offset(cx, topPad + plotHeight),
                strokeWidth = 1.2.dp.toPx(),
                pathEffect = dashEffect,
              )
            }

            // Wick
            drawLine(
              color = candleColor.copy(alpha = 0.9f),
              start = Offset(cx, yHigh),
              end = Offset(cx, yLow),
              strokeWidth = wickWidth,
            )

            // Candle Body
            val bodyTop = min(yOpen, yClose)
            val bodyHeight = max(abs(yClose - yOpen), 2.2.dp.toPx())
            drawRoundRect(
              color = candleColor,
              topLeft = Offset(cx - candleBodyWidth / 2f, bodyTop),
              size = Size(candleBodyWidth, bodyHeight),
              cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
            )
          }

          // Live Spot Price Dashed Line + Tracker Dot (smoothly interpolated at 60fps)
          val spotY = topPad + plotHeight * (1f - animatedSpotRatio)
          drawLine(
            color = activeColor.copy(alpha = 0.85f),
            start = Offset(leftPad, spotY),
            end = Offset(plotRight, spotY),
            strokeWidth = 1.4.dp.toPx(),
            pathEffect = dashEffect,
          )
          val lastCx = if (count == 1) {
            leftPad + plotWidth * 0.72f
          } else {
            leftPad + slotWidth * (count - 1) + slotWidth * 0.5f
          }
          drawCircle(
            color = activeColor.copy(alpha = 0.35f),
            radius = 7.dp.toPx(),
            center = Offset(lastCx, spotY),
          )
          drawCircle(
            color = activeColor,
            radius = 3.5.dp.toPx(),
            center = Offset(lastCx, spotY),
          )
        }

        // Right Price Axis Labels + Floating Live Spot Pill
        Box(
          modifier = Modifier
            .align(Alignment.CenterEnd)
            .width(rightAxisWidthDp)
            .fillMaxSize()
            .padding(vertical = 4.dp),
        ) {
          Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End,
          ) {
            PriceAxisTick(MarketTimeUtils.formatNumber(maxPrice, activeMetal.decimals), palette.textMuted)
            PriceAxisTick(MarketTimeUtils.formatNumber(qHighPrice, activeMetal.decimals), palette.textMuted.copy(alpha = 0.78f))
            PriceAxisTick(MarketTimeUtils.formatNumber(midPrice, activeMetal.decimals), palette.textMuted.copy(alpha = 0.78f))
            PriceAxisTick(MarketTimeUtils.formatNumber(qLowPrice, activeMetal.decimals), palette.textMuted.copy(alpha = 0.78f))
            PriceAxisTick(MarketTimeUtils.formatNumber(minPrice, activeMetal.decimals), palette.textMuted)
          }

          val spotForBadge = validSpot ?: lastBar.closeUsd
          val liveBadgeFrac = (1f - animatedSpotRatio).coerceIn(0.04f, 0.88f)
          Box(
            modifier = Modifier
              .fillMaxSize()
              .padding(vertical = 2.dp),
          ) {
            val alignmentBias = ((liveBadgeFrac * 2f) - 1f).coerceIn(-1f, 1f)
            Box(
              modifier = Modifier
                .align(
                  androidx.compose.ui.BiasAlignment(
                    horizontalBias = 1f,
                    verticalBias = alignmentBias,
                  ),
                )
                .clip(RoundedCornerShape(6.dp))
                .background(activeColor)
                .padding(horizontal = 5.dp, vertical = 2.dp),
            ) {
              Text(
                text = MarketTimeUtils.formatNumber(spotForBadge, activeMetal.decimals),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 10.sp),
                color = Color(0xFF040B1A),
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
              )
            }
          }
        }
      }

      // Bottom Time Axis (Baghdad Time)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = 6.dp, end = rightAxisWidthDp + 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = timeAxisLabelWidth.first,
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 9.5.sp),
          color = palette.textMuted,
          maxLines = 1,
        )
        Text(
          text = timeAxisLabelWidth.second,
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 9.5.sp),
          color = palette.textMuted,
          maxLines = 1,
        )
        Text(
          text = timeAxisLabelWidth.third,
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 9.5.sp),
          color = palette.accentHighlight,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
        )
      }
    }
  }
}

@Composable
private fun PriceAxisTick(label: String, color: Color) {
  Text(
    text = label,
    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 9.5.sp),
    color = color,
    maxLines = 1,
    overflow = TextOverflow.Clip,
  )
}

@Composable
private fun MergedLiveSyncStrip(
  activeMetal: MetalType,
  connectionMode: ConnectionMode,
  isOnline: Boolean,
  isFetching: Boolean,
  statusMessage: String,
  autoSync: Boolean,
  lastSyncTime: String,
  cachedSnapshot: CachedMarketSnapshot,
  cacheAgeText: String,
  goldOz: Double?,
  silverOz: Double?,
  onToggleAutoSync: () -> Unit,
  onManualRefresh: () -> Unit,
  onRestoreCachedPrices: () -> Unit,
) {
  val palette = LocalCalcPalette.current
  val haptics = LocalHapticFeedback.current
  val infiniteTransition = rememberInfiniteTransition(label = "mergedSync")
  val pulseAlpha by infiniteTransition.animateFloat(
    initialValue = 1f,
    targetValue = 0.35f,
    animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
    label = "mergedPulseAlpha",
  )
  val spinAngle by infiniteTransition.animateFloat(
    initialValue = 0f,
    targetValue = 360f,
    animationSpec = infiniteRepeatable(tween(800, easing = LinearEasing), RepeatMode.Restart),
    label = "mergedRefreshSpin",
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

  val syncDisplay = when {
    cachedSnapshot.fetchedAtFormatted.isNotBlank() && cacheAgeText.isNotBlank() ->
      "آخر تحديث: ${cachedSnapshot.fetchedAtFormatted} ($cacheAgeText)"
    lastSyncTime.isNotBlank() ->
      "آخر تحديث: $lastSyncTime"
    else ->
      "آخر تحديث: بانتظار الاتصال الأول"
  }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(12.dp))
      .background(palette.cardInner.copy(alpha = 0.90f))
      .border(1.dp, palette.borderSoft, RoundedCornerShape(12.dp))
      .padding(horizontal = 10.dp, vertical = 8.dp)
      .testTag("merged_live_sync_strip"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 20.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Box(
            modifier = Modifier
              .size(9.dp)
              .alpha(if (connectionMode == ConnectionMode.ONLINE || connectionMode == ConnectionMode.LOADING) pulseAlpha else 1f)
              .clip(CircleShape)
              .background(dotColor),
          )
          Text(
            text = statusMessage.ifBlank { "بث TradingView لحظي مباشر ⚡" },
            style = MaterialTheme.typography.labelLarge.copy(
              fontSize = 13.sp,
              lineHeight = 18.sp,
              fontWeight = FontWeight.Bold,
            ),
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          Icon(
            imageVector = if (isOnline) Icons.Default.CloudDone else Icons.Default.CloudOff,
            contentDescription = if (isOnline) "متصل بالإنترنت" else "غير متصل بالإنترنت",
            tint = if (isOnline) TrendUp else StatusWarning,
            modifier = Modifier.size(16.dp),
          )
        }
        Text(
          text = syncDisplay,
          style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 11.sp,
            lineHeight = 15.sp,
            fontFeatureSettings = "tnum",
          ),
          color = palette.textMuted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Spacer(Modifier.width(8.dp))
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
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
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
            color = if (autoSync) TrendUp else palette.textPrimary,
            maxLines = 1,
          )
        }

        Row(
          modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(palette.surface)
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
            contentDescription = "تحديث الأسعار والشارت",
            tint = palette.accentHighlight,
            modifier = Modifier
              .size(16.dp)
              .rotate(if (isFetching) spinAngle else 0f),
          )
          Text(
            text = "تحديث",
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
            color = palette.accentHighlight,
            maxLines = 1,
          )
        }
      }
    }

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
                style = MaterialTheme.typography.labelSmall,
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
  }
}

@Composable
private fun TradingViewLiveSpotStrip(
  activeMetal: MetalType,
  liveSpotUsd: Double?,
  fxRate: Double?,
  priceDirection: Int,
  phaseDescription: String,
) {
  val palette = LocalCalcPalette.current
  val validSpot = liveSpotUsd?.takeIf { it.isFinite() && it > 0.0 }
  val validFx = fxRate?.takeIf { it.isFinite() && it > 0.0 }
  val spotColor = when {
    priceDirection > 0 -> TrendUp
    priceDirection < 0 -> TrendDown
    else -> palette.accentHighlight
  }
  val spotBg = when {
    priceDirection > 0 -> TrendUpBg
    priceDirection < 0 -> TrendDownBg
    else -> palette.cardInner.copy(alpha = 0.88f)
  }
  val spotBorder = when {
    priceDirection > 0 -> TrendUpBorder
    priceDirection < 0 -> TrendDownBorder
    else -> palette.borderSoft
  }

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 60.dp)
      .clip(RoundedCornerShape(12.dp))
      .background(spotBg)
      .border(1.dp, spotBorder, RoundedCornerShape(12.dp))
      .padding(horizontal = 12.dp, vertical = 9.dp)
      .testTag("tv_live_spot_strip"),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        text = "السعر الفوري المباشر (الأونصة)",
        style = MaterialTheme.typography.labelLarge.copy(
          fontSize = 13.sp,
          lineHeight = 18.sp,
          fontWeight = FontWeight.Bold,
        ),
        color = palette.textPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = phaseDescription,
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 15.sp),
        color = palette.textMuted,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    Spacer(Modifier.width(8.dp))
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
      Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        val dirArrow = when {
          priceDirection > 0 -> " ▲"
          priceDirection < 0 -> " ▼"
          else -> ""
        }
        Text(
          text = if (validSpot != null) {
            "$${MarketTimeUtils.formatNumber(validSpot, activeMetal.decimals)}$dirArrow"
          } else "—",
          style = MaterialTheme.typography.titleMedium.copy(
            fontFamily = MonoFontFamily,
            fontSize = 17.5.sp,
            lineHeight = 22.sp,
            fontFeatureSettings = "tnum",
          ),
          color = spotColor,
          fontWeight = FontWeight.ExtraBold,
          maxLines = 1,
        )
        Text(
          text = if (validSpot != null && validFx != null) {
            "${MarketTimeUtils.formatNumber(validSpot * validFx, 0)} د.ع"
          } else "—",
          style = MaterialTheme.typography.labelSmall.copy(
            fontFamily = MonoFontFamily,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontFeatureSettings = "tnum",
          ),
          color = palette.textMuted,
          maxLines = 1,
        )
      }
    }
  }
}

@Composable
private fun OhlcReadoutCard(
  ohlc: OhlcSnapshotUi,
  iraqClockText: String,
  showRefreshButton: Boolean,
  onRefreshOhlc: () -> Unit,
) {
  val palette = LocalCalcPalette.current
  val haptics = LocalHapticFeedback.current
  val changeBg = when {
    ohlc.changeSign > 0 -> TrendUpBg
    ohlc.changeSign < 0 -> TrendDownBg
    else -> palette.surface
  }
  val changeBorder = when {
    ohlc.changeSign > 0 -> TrendUpBorder
    ohlc.changeSign < 0 -> TrendDownBorder
    else -> palette.border
  }
  val changeColor = when {
    ohlc.changeSign > 0 -> TrendUp
    ohlc.changeSign < 0 -> TrendDown
    else -> palette.textMuted
  }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(13.dp))
      .background(palette.cardInner.copy(alpha = 0.92f))
      .border(1.dp, palette.border.copy(alpha = 0.9f), RoundedCornerShape(13.dp))
      .padding(10.dp)
      .testTag("ohlc_readout_strip"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = if (showRefreshButton) 48.dp else 38.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = "مؤشر الشمعة OHLC • ${ohlc.timeframeLabel}",
          style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.5.sp, lineHeight = 18.sp),
          color = palette.accentHighlight,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = buildString {
            if (ohlc.sourceLabel.isNotBlank()) append("المصدر: ${ohlc.sourceLabel}")
            if (iraqClockText.isNotBlank()) {
              if (isNotEmpty()) append(" • ")
              append(iraqClockText)
            }
          }.ifBlank { "بيانات البورصة العالمية للأونصة" },
          style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 11.sp,
            lineHeight = 15.sp,
            fontFeatureSettings = "tnum",
          ),
          color = palette.textMuted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Spacer(Modifier.width(6.dp))
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        if (ohlc.changePctText.isNotEmpty()) {
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(8.dp))
              .background(changeBg)
              .border(1.dp, changeBorder, RoundedCornerShape(8.dp))
              .padding(horizontal = 8.dp, vertical = 5.dp),
          ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
              Text(
                text = ohlc.changePctText,
                style = MaterialTheme.typography.labelSmall.copy(
                  fontFamily = MonoFontFamily,
                  fontSize = 12.sp,
                  fontFeatureSettings = "tnum",
                ),
                color = changeColor,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
              )
            }
          }
        }

        if (showRefreshButton) {
          Box(
            modifier = Modifier
              .size(48.dp)
              .clip(RoundedCornerShape(9.dp))
              .background(palette.surface)
              .border(1.dp, palette.border, RoundedCornerShape(9.dp))
              .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onRefreshOhlc()
              }
              .testTag("refresh_ohlc_button"),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Default.Refresh,
              contentDescription = "تحديث الشارت وبيانات OHLC",
              tint = palette.accentHighlight,
              modifier = Modifier.size(17.dp),
            )
          }
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      OhlcCell(
        code = "O",
        label = "الافتتاح",
        usdText = ohlc.openUsdText,
        iqdText = ohlc.openIqdText,
        valueColor = palette.accentHighlight,
        modifier = Modifier.weight(1f),
      )
      OhlcCell(
        code = "H",
        label = "الأعلى",
        usdText = ohlc.highUsdText,
        iqdText = ohlc.highIqdText,
        valueColor = TrendUp,
        modifier = Modifier.weight(1f),
      )
      OhlcCell(
        code = "L",
        label = "الأدنى",
        usdText = ohlc.lowUsdText,
        iqdText = ohlc.lowIqdText,
        valueColor = TrendDown,
        modifier = Modifier.weight(1f),
      )
      OhlcCell(
        code = "C",
        label = "الإغلاق",
        usdText = ohlc.closeUsdText,
        iqdText = ohlc.closeIqdText,
        valueColor = changeColor,
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
private fun OhlcCell(
  code: String,
  label: String,
  usdText: String,
  iqdText: String,
  valueColor: Color,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  Column(
    modifier = modifier
      .heightIn(min = 68.dp)
      .clip(RoundedCornerShape(10.dp))
      .background(palette.surface.copy(alpha = 0.88f))
      .border(1.dp, palette.borderSoft, RoundedCornerShape(10.dp))
      .padding(horizontal = 6.dp, vertical = 7.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
      Text(
        text = code,
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 11.sp),
        color = palette.accent,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
        color = palette.textMuted,
        maxLines = 1,
      )
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
      Text(
        text = usdText,
        style = MaterialTheme.typography.labelMedium.copy(
          fontFamily = MonoFontFamily,
          fontSize = 13.5.sp,
          fontFeatureSettings = "tnum",
        ),
        color = valueColor,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = iqdText.ifEmpty { "—" },
        style = MaterialTheme.typography.labelSmall.copy(
          fontFamily = MonoFontFamily,
          fontSize = 11.sp,
          fontFeatureSettings = "tnum",
        ),
        color = palette.textMuted,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
