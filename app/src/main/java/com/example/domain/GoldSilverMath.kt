package com.example.domain

import com.example.model.ChartBaselines
import com.example.model.ChartTimeframe
import com.example.model.GramComparisonUi
import com.example.model.GramTableRow
import com.example.model.MakingCurrency
import com.example.model.MakingType
import com.example.model.MetalState
import com.example.model.MetalType
import com.example.model.PieceBreakdownUi
import com.example.model.PricePoint
import com.example.model.TROY_OUNCE_GRAMS
import com.example.model.WeeklyChartHistory
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

object GoldSilverMath {

  fun isPriceSane(ms: MetalState, price: Double, nowMs: Long = System.currentTimeMillis()): Boolean {
    val last = ms.series.lastOrNull() ?: return true
    if (nowMs - last.timestampMs > 600_000L) return true
    if (last.priceUsd <= 0.0) return true
    return abs(price / last.priceUsd - 1.0) < 0.10
  }

  fun extractPriorDayClose(
    intradaySeries: List<PricePoint>,
    currentDayKey: String? = null,
  ): Double? {
    if (intradaySeries.isEmpty()) return null
    val refDayKey = currentDayKey?.takeIf { it.isNotBlank() }
      ?: MarketTimeUtils.getTradingSessionKey(intradaySeries.last().timestampMs)
    return intradaySeries
      .lastOrNull { pt ->
        pt.priceUsd.isFinite() &&
          pt.priceUsd > 0.0 &&
          MarketTimeUtils.getTradingSessionKey(pt.timestampMs) < refDayKey
      }
      ?.priceUsd
  }

  fun recordPricePoint(
    ms: MetalState,
    price: Double,
    apiPrevClose: Double? = null,
    apiOpen: Double? = null,
    nowMs: Long = System.currentTimeMillis(),
  ): MetalState {
    if (!price.isFinite() || price <= 0.0) return ms
    val sessionKey = MarketTimeUtils.getTradingSessionKey(nowMs)

    var updated = ms
    val currentOpen = updated.openOz
    val isNewDay = updated.dayKey != sessionKey || currentOpen == null || !currentOpen.isFinite()

    if (isNewDay) {
      val prevCloseStr = if (updated.dayKey.isNotEmpty() && updated.dayKey != sessionKey) {
        val lastSeen = updated.lastSeenOz
        if (updated.prevCloseAuto && lastSeen != null && lastSeen.isFinite() && lastSeen > 0.0) {
          MarketTimeUtils.formatFixedInput(lastSeen, 2)
        } else {
          updated.prevCloseOzInput
        }
      } else {
        updated.prevCloseOzInput
      }

      val openVal = if (apiOpen != null && apiOpen.isFinite() && apiOpen > 0.0) apiOpen else price
      updated = updated.copy(
        dayKey = sessionKey,
        openOz = openVal,
        highOz = max(openVal, price),
        lowOz = min(openVal, price),
        prevCloseOzInput = prevCloseStr,
        series = if (updated.dayKey.isNotEmpty() && updated.dayKey != sessionKey) emptyList() else updated.series,
      )
    } else {
      val existingOpen = currentOpen
      val firstSeriesPrice = updated.series.firstOrNull()?.priceUsd
      val openWasGuessed = firstSeriesPrice == null || abs(existingOpen - firstSeriesPrice) < 0.01
      val apiOpenSane = apiOpen != null && apiOpen.isFinite() && apiOpen > 0.0 && abs(apiOpen - price) / price < 0.20
      val openVal = if (apiOpenSane && (updated.series.size <= 2 || openWasGuessed)) {
        apiOpen
      } else {
        existingOpen
      }
      val highVal = max(max(updated.highOz ?: price, price), openVal)
      val lowVal = min(min(updated.lowOz ?: price, price), openVal)
      updated = updated.copy(openOz = openVal, highOz = highVal, lowOz = lowVal)
    }

    if (updated.prevCloseAuto) {
      val priorFromHist = extractPriorDayClose(updated.intradaySeries, sessionKey)
      if (apiPrevClose != null && apiPrevClose.isFinite() && apiPrevClose > 0.0) {
        updated = updated.copy(prevCloseOzInput = MarketTimeUtils.formatFixedInput(apiPrevClose, 2))
      } else if (priorFromHist != null) {
        val currentPrev = MarketTimeUtils.parsePositive(updated.prevCloseOzInput)
        val openVal = updated.openOz
        if (currentPrev == null || (openVal != null && abs(currentPrev - openVal) < 0.01 && abs(priorFromHist - openVal) >= 0.01)) {
          updated = updated.copy(prevCloseOzInput = MarketTimeUtils.formatFixedInput(priorFromHist, 2))
        }
      } else if (MarketTimeUtils.parsePositive(updated.prevCloseOzInput) == null) {
        val fallbackOpen = updated.openOz ?: price
        updated = updated.copy(prevCloseOzInput = MarketTimeUtils.formatFixedInput(fallbackOpen, 2))
      }
    }

    val lastPt = updated.series.lastOrNull()
    val nextSeries = if (lastPt == null || abs(lastPt.priceUsd - price) >= 0.005 || (nowMs - lastPt.timestampMs) >= 3500L) {
      val trimmed = if (updated.series.size >= 260) updated.series.drop(updated.series.size - 259) else updated.series
      trimmed + PricePoint(MarketTimeUtils.roundTo(price, 2), nowMs)
    } else {
      updated.series
    }

    val weekKey = MarketTimeUtils.getWeeklySessionKey(nowMs)
    val hasHistoricalBaseline = updated.weeklyHistorySyncedAtMs > 0L || updated.weeklySeries.size >= 6
    val rollingCutoffMs = nowMs - 8L * 86_400_000L
    val isNewWeekWithoutHistory = !hasHistoricalBaseline && updated.weekKey.isNotEmpty() && updated.weekKey != weekKey

    val baseWeeklySeries = when {
      isNewWeekWithoutHistory -> emptyList()
      updated.weekKey.isEmpty() && updated.weeklySeries.isEmpty() ->
        nextSeries.filter { it.timestampMs >= rollingCutoffMs }
      else -> updated.weeklySeries.filter { it.timestampMs >= rollingCutoffMs }
    }

    val nextWeeklyOpen = when {
      isNewWeekWithoutHistory -> updated.openOz ?: price
      hasHistoricalBaseline && baseWeeklySeries.isNotEmpty() ->
        updated.weeklyOpenOz?.takeIf { it.isFinite() && it > 0.0 } ?: baseWeeklySeries.first().priceUsd
      updated.weeklyOpenOz == null || !updated.weeklyOpenOz.isFinite() || updated.weeklyOpenOz <= 0.0 -> {
        if (updated.weekKey.isEmpty() && ms.series.isNotEmpty()) {
          baseWeeklySeries.firstOrNull()?.priceUsd ?: updated.openOz ?: price
        } else {
          updated.openOz ?: baseWeeklySeries.firstOrNull()?.priceUsd ?: price
        }
      }
      sessionKey == weekKey && updated.weeklySeries.size <= 2 &&
        apiOpen != null && apiOpen.isFinite() && apiOpen > 0.0 && abs(apiOpen - price) / price < 0.20 ->
        updated.openOz ?: updated.weeklyOpenOz
      else -> updated.weeklyOpenOz
    }

    val nextWeeklyPrevClose = when {
      isNewWeekWithoutHistory -> updated.lastSeenOz ?: updated.weeklyPrevCloseOz
      else -> updated.weeklyPrevCloseOz
    }

    val lastWeekly = baseWeeklySeries.lastOrNull()
    val minIntervalMs = if (baseWeeklySeries.size > 180) 300_000L else 60_000L
    val priceChanged = lastWeekly == null || abs(price - lastWeekly.priceUsd) >= 0.005
    val significantMove = lastWeekly != null && lastWeekly.priceUsd > 0.0 &&
      abs(price - lastWeekly.priceUsd) / lastWeekly.priceUsd >= 0.0025
    val allowSamePriceHeartbeat = !hasHistoricalBaseline &&
      lastWeekly != null &&
      (nowMs - lastWeekly.timestampMs) >= 15L * 60_000L &&
      MarketTimeUtils.getMarketSessionInfo(nowMs).isOpen

    val shouldAppendWeekly = lastWeekly == null ||
      significantMove ||
      (priceChanged && (nowMs - lastWeekly.timestampMs) >= minIntervalMs) ||
      allowSamePriceHeartbeat

    val nextWeeklySeries = if (shouldAppendWeekly) {
      val compacted = if (baseWeeklySeries.size >= 420) {
        val anchor = baseWeeklySeries.first()
        val olderHalf = baseWeeklySeries.drop(1).take(220).filterIndexed { index, _ -> index % 2 == 0 }
        val recentHalf = baseWeeklySeries.drop(221)
        listOf(anchor) + olderHalf + recentHalf
      } else {
        baseWeeklySeries
      }
      compacted + PricePoint(MarketTimeUtils.roundTo(price, 2), nowMs)
    } else {
      baseWeeklySeries
    }

    val intradayCutoffMs = nowMs - 36L * 3_600_000L
    val baseIntraday = updated.intradaySeries.filter { it.timestampMs >= intradayCutoffMs }
    val lastIntraday = baseIntraday.lastOrNull()
    val intradayChanged = lastIntraday == null || abs(price - lastIntraday.priceUsd) >= 0.005
    val nextIntradaySeries = if (
      lastIntraday != null &&
      ((intradayChanged && (nowMs - lastIntraday.timestampMs) >= 45_000L) ||
        (MarketTimeUtils.getMarketSessionInfo(nowMs).isOpen && (nowMs - lastIntraday.timestampMs) >= 5L * 60_000L))
    ) {
      val trimmed = if (baseIntraday.size >= 450) baseIntraday.drop(baseIntraday.size - 449) else baseIntraday
      trimmed + PricePoint(MarketTimeUtils.roundTo(price, 2), nowMs)
    } else {
      baseIntraday
    }

    return updated.copy(
      lastSeenOz = price,
      series = nextSeries,
      weekKey = weekKey,
      weeklyOpenOz = nextWeeklyOpen,
      weeklyPrevCloseOz = nextWeeklyPrevClose,
      weeklySeries = nextWeeklySeries,
      intradaySeries = nextIntradaySeries,
    )
  }

  fun mergeIntradayHistory(
    ms: MetalState,
    history: WeeklyChartHistory,
    liveSpotPrice: Double? = null,
    nowMs: Long = System.currentTimeMillis(),
  ): MetalState {
    val allClean = history.points
      .filter { it.priceUsd.isFinite() && it.priceUsd > 0.0 && it.timestampMs > 0L }
      .sortedBy { it.timestampMs }
    if (allClean.isEmpty()) return ms

    val lastHistTs = allClean.last().timestampMs
    val windowStartTs = lastHistTs - 36L * 3_600_000L
    val windowed = allClean.filter { it.timestampMs >= windowStartTs }.ifEmpty { allClean.takeLast(120) }

    val spotRef = liveSpotPrice?.takeIf { it.isFinite() && it > 0.0 }
      ?: MarketTimeUtils.parsePositive(ms.ozInput)
    val lastHistPrice = windowed.last().priceUsd
    val rawRatio = if (history.isFuturesBasis && spotRef != null && lastHistPrice > 0.0) {
      spotRef / lastHistPrice
    } else 1.0
    val scale = if (rawRatio in 0.94..1.06) rawRatio else 1.0

    val scaledHist = windowed.map { pt ->
      PricePoint(
        priceUsd = MarketTimeUtils.roundTo(pt.priceUsd * scale, 2),
        timestampMs = pt.timestampMs,
      )
    }

    val lastScaledMs = scaledHist.last().timestampMs
    val newerLocalPoints = (ms.intradaySeries + ms.series)
      .filter { pt ->
        pt.timestampMs > lastScaledMs + 45_000L &&
          pt.timestampMs <= nowMs + 60_000L &&
          pt.priceUsd.isFinite() &&
          pt.priceUsd > 0.0 &&
          abs(pt.priceUsd - scaledHist.last().priceUsd) / scaledHist.last().priceUsd < 0.12
      }
      .sortedBy { it.timestampMs }
      .fold(mutableListOf<PricePoint>()) { acc, pt ->
        val prev = acc.lastOrNull()
        if (prev == null || (pt.timestampMs - prev.timestampMs) >= 45_000L || abs(pt.priceUsd - prev.priceUsd) >= 0.005) {
          acc.add(PricePoint(MarketTimeUtils.roundTo(pt.priceUsd, 2), pt.timestampMs))
        }
        acc
      }

    val combined = (scaledHist + newerLocalPoints).toMutableList()
    if (spotRef != null && nowMs > (combined.lastOrNull()?.timestampMs ?: 0L) + 45_000L) {
      val lastCombined = combined.last()
      val diffPct = abs(spotRef - lastCombined.priceUsd) / lastCombined.priceUsd
      if (diffPct < 0.12 && (MarketTimeUtils.getMarketSessionInfo(nowMs).isOpen || abs(spotRef - lastCombined.priceUsd) >= 0.01)) {
        combined.add(PricePoint(MarketTimeUtils.roundTo(spotRef, 2), nowMs))
      }
    }

    val finalSeries = if (combined.size > 460) combined.takeLast(460) else combined
    val latestDayKey = finalSeries.lastOrNull()?.let { MarketTimeUtils.getTradingSessionKey(it.timestampMs) }
    val currentDayKey = MarketTimeUtils.getTradingSessionKey(nowMs)
    val histIsCurrentSession = !MarketTimeUtils.getMarketSessionInfo(nowMs).isOpen ||
      ms.dayKey.isEmpty() ||
      ms.dayKey == latestDayKey ||
      latestDayKey == currentDayKey

    var nextDayKey = ms.dayKey
    var nextOpen = ms.openOz
    var nextHigh = ms.highOz
    var nextLow = ms.lowOz
    var nextPrevCloseInput = ms.prevCloseOzInput
    var nextLiveSeries = ms.series

    if (latestDayKey != null && histIsCurrentSession) {
      val dayRolledOver = ms.dayKey.isNotEmpty() && ms.dayKey != latestDayKey
      val dayBars = finalSeries.filter { MarketTimeUtils.getTradingSessionKey(it.timestampMs) == latestDayKey }
      val priorDayClose = extractPriorDayClose(finalSeries, latestDayKey)

      if (dayRolledOver && latestDayKey == currentDayKey) {
        nextDayKey = latestDayKey
        nextLiveSeries = emptyList()
      } else if (ms.dayKey.isEmpty()) {
        nextDayKey = latestDayKey
      }

      if (dayBars.isNotEmpty()) {
        val dayHigh = dayBars.maxOf { it.priceUsd }
        val dayLow = dayBars.minOf { it.priceUsd }
        val dayOpen = dayBars.first().priceUsd

        if (dayRolledOver || ms.dayKey.isEmpty()) {
          nextHigh = dayHigh
          nextLow = dayLow
          nextOpen = dayOpen
        } else {
          nextHigh = max(ms.highOz ?: dayHigh, dayHigh)
          nextLow = min(ms.lowOz ?: dayLow, dayLow)
          val firstLive = ms.series.firstOrNull()
          val openWasMissingOrGuessed = nextOpen == null ||
            ms.series.isEmpty() ||
            ms.series.size <= 2 ||
            (firstLive != null &&
              abs(nextOpen - firstLive.priceUsd) < 0.01 &&
              firstLive.timestampMs > dayBars.first().timestampMs + 30L * 60_000L)
          if (openWasMissingOrGuessed) {
            nextOpen = dayOpen
          }
        }
      }

      if (ms.prevCloseAuto && priorDayClose != null) {
        val curPrev = MarketTimeUtils.parsePositive(nextPrevCloseInput)
        val oldOpen = ms.openOz
        val firstLivePrice = ms.series.firstOrNull()?.priceUsd
        val prevWasMissingOrCopiedFromOpen = dayRolledOver ||
          curPrev == null ||
          (oldOpen != null && abs(curPrev - oldOpen) < 0.01 && abs(priorDayClose - oldOpen) >= 0.01) ||
          (nextOpen != null && abs(curPrev - nextOpen) < 0.01 && abs(priorDayClose - nextOpen) >= 0.01) ||
          (firstLivePrice != null && abs(curPrev - firstLivePrice) < 0.01 && abs(priorDayClose - firstLivePrice) >= 0.01)
        if (prevWasMissingOrCopiedFromOpen) {
          nextPrevCloseInput = MarketTimeUtils.formatFixedInput(priorDayClose, 2)
        }
      }
    }

    return ms.copy(
      dayKey = nextDayKey,
      openOz = nextOpen,
      highOz = nextHigh,
      lowOz = nextLow,
      prevCloseOzInput = nextPrevCloseInput,
      series = nextLiveSeries,
      intradaySeries = finalSeries,
      intradayHistorySource = history.source,
      intradayHistorySyncedAtMs = nowMs,
    )
  }

  fun mergeWeeklyHistory(
    ms: MetalState,
    history: WeeklyChartHistory,
    liveSpotPrice: Double? = null,
    nowMs: Long = System.currentTimeMillis(),
  ): MetalState {
    val cleanPoints = history.points
      .filter { it.priceUsd.isFinite() && it.priceUsd > 0.0 && it.timestampMs > 0L }
      .sortedBy { it.timestampMs }
    if (cleanPoints.isEmpty()) return ms

    val spotRef = liveSpotPrice?.takeIf { it.isFinite() && it > 0.0 }
      ?: MarketTimeUtils.parsePositive(ms.ozInput)
    val lastHistPrice = cleanPoints.last().priceUsd
    val rawRatio = if (history.isFuturesBasis && spotRef != null && lastHistPrice > 0.0) {
      spotRef / lastHistPrice
    } else 1.0
    val scale = if (rawRatio in 0.94..1.06) rawRatio else 1.0

    val scaledHist = cleanPoints.map { pt ->
      PricePoint(
        priceUsd = MarketTimeUtils.roundTo(pt.priceUsd * scale, 2),
        timestampMs = pt.timestampMs,
      )
    }
    val scaledOpen = history.openPriceUsd
      ?.takeIf { it.isFinite() && it > 0.0 }
      ?.let { MarketTimeUtils.roundTo(it * scale, 2) }
    val scaledPrevClose = history.prevClosePriceUsd
      ?.takeIf { it.isFinite() && it > 0.0 }
      ?.let { MarketTimeUtils.roundTo(it * scale, 2) }

    val lastHistMs = scaledHist.last().timestampMs
    val newerLocalPoints = (ms.weeklySeries + ms.series)
      .filter { pt ->
        pt.timestampMs > lastHistMs + 60_000L &&
          pt.timestampMs <= nowMs + 60_000L &&
          pt.priceUsd.isFinite() &&
          pt.priceUsd > 0.0 &&
          abs(pt.priceUsd - scaledHist.last().priceUsd) / scaledHist.last().priceUsd < 0.12
      }
      .sortedBy { it.timestampMs }
      .fold(mutableListOf<PricePoint>()) { acc, pt ->
        val prev = acc.lastOrNull()
        if (prev == null || (pt.timestampMs - prev.timestampMs) >= 60_000L || abs(pt.priceUsd - prev.priceUsd) >= 0.005) {
          acc.add(PricePoint(MarketTimeUtils.roundTo(pt.priceUsd, 2), pt.timestampMs))
        }
        acc
      }

    val combined = (scaledHist + newerLocalPoints).toMutableList()
    if (spotRef != null && nowMs > (combined.lastOrNull()?.timestampMs ?: 0L) + 60_000L) {
      val lastCombined = combined.last()
      val diffPct = abs(spotRef - lastCombined.priceUsd) / lastCombined.priceUsd
      if (diffPct < 0.12 && (MarketTimeUtils.getMarketSessionInfo(nowMs).isOpen || abs(spotRef - lastCombined.priceUsd) >= 0.01)) {
        combined.add(PricePoint(MarketTimeUtils.roundTo(spotRef, 2), nowMs))
      }
    }

    val finalSeries = if (combined.size > 360) {
      val stride = (combined.size / 300.0).toInt().coerceAtLeast(2)
      val head = combined.first()
      val tail = combined.last()
      val sampled = combined.drop(1).dropLast(1).filterIndexed { idx, _ -> idx % stride == 0 }
      listOf(head) + sampled + listOf(tail)
    } else {
      combined
    }

    val activeWeekKey = finalSeries.lastOrNull()?.let { MarketTimeUtils.getWeeklySessionKey(it.timestampMs) }
      ?: MarketTimeUtils.getWeeklySessionKey(nowMs)
    val activeWeekBars = finalSeries.filter { MarketTimeUtils.getWeeklySessionKey(it.timestampMs) == activeWeekKey }
    val priorWeekBars = finalSeries.filter { MarketTimeUtils.getWeeklySessionKey(it.timestampMs) < activeWeekKey }

    val resolvedWeeklyOpen = if (priorWeekBars.isNotEmpty() && activeWeekBars.isNotEmpty()) {
      activeWeekBars.first().priceUsd
    } else {
      scaledOpen ?: finalSeries.firstOrNull()?.priceUsd ?: ms.weeklyOpenOz ?: ms.openOz
    }

    val resolvedWeeklyPrevClose = priorWeekBars.lastOrNull()?.priceUsd
      ?: scaledPrevClose
      ?: ms.weeklyPrevCloseOz

    return ms.copy(
      weekKey = activeWeekKey,
      weeklyOpenOz = resolvedWeeklyOpen,
      weeklyPrevCloseOz = resolvedWeeklyPrevClose,
      weeklySeries = finalSeries,
      weeklyHistorySource = history.source,
      weeklyHistorySyncedAtMs = nowMs,
    )
  }

  fun buildWeeklyHistoryFromBars(
    timestampsMs: List<Long>,
    closes: List<Double?>,
    opens: List<Double?>,
    metaPrevClose: Double?,
    minPrice: Double,
    maxPrice: Double,
    source: String,
    isFuturesBasis: Boolean,
    minSpanMs: Long = 6L * 3600_000L,
  ): WeeklyChartHistory? {
    val points = ArrayList<PricePoint>(timestampsMs.size)
    var lastTs = 0L
    var firstValidBarOpen: Double? = null
    for (i in timestampsMs.indices) {
      val tsMs = timestampsMs[i]
      if (tsMs <= lastTs) continue
      val closeVal = closes.getOrNull(i)?.takeIf { it.isFinite() && it in minPrice..maxPrice }
      val openVal = opens.getOrNull(i)?.takeIf { it.isFinite() && it in minPrice..maxPrice }
      val chosen = closeVal ?: openVal ?: continue
      if (points.isEmpty()) {
        firstValidBarOpen = openVal ?: chosen
      }
      points.add(PricePoint(priceUsd = chosen, timestampMs = tsMs))
      lastTs = tsMs
    }
    if (points.size < 6) return null
    val spanMs = points.last().timestampMs - points.first().timestampMs
    if (spanMs < minSpanMs) return null

    val validPrevClose = metaPrevClose?.takeIf { it.isFinite() && it in minPrice..maxPrice }

    return WeeklyChartHistory(
      points = points,
      openPriceUsd = firstValidBarOpen ?: points.first().priceUsd,
      prevClosePriceUsd = validPrevClose,
      source = source,
      isFuturesBasis = isFuturesBasis,
    )
  }

  fun selectChartPoints(
    timeframe: ChartTimeframe,
    liveSeries: List<PricePoint>,
    intradaySeries: List<PricePoint>,
    weeklySeries: List<PricePoint>,
    currentPrice: Double?,
    fallbackOpenPrice: Double?,
    nowMs: Long = System.currentTimeMillis(),
  ): List<PricePoint> {
    val marketOpen = MarketTimeUtils.getMarketSessionInfo(nowMs).isOpen

    fun withLiveTip(base: List<PricePoint>, allowClosedGapTip: Boolean): List<PricePoint> {
      if (currentPrice == null || !currentPrice.isFinite() || currentPrice <= 0.0) return base
      val last = base.lastOrNull()
      if (last == null) {
        val anchor = fallbackOpenPrice?.takeIf { it.isFinite() && it > 0.0 } ?: currentPrice
        return listOf(PricePoint(anchor, nowMs - 1000L), PricePoint(MarketTimeUtils.roundTo(currentPrice, 2), nowMs))
      }
      val diffEnough = abs(currentPrice - last.priceUsd) >= 0.005
      val saneJump = last.priceUsd > 0.0 && abs(currentPrice - last.priceUsd) / last.priceUsd < 0.12
      val canAppendTime = allowClosedGapTip || (marketOpen && (nowMs - last.timestampMs) <= 3L * 3_600_000L)
      return if (nowMs > last.timestampMs && diffEnough && saneJump && canAppendTime) {
        base + PricePoint(MarketTimeUtils.roundTo(currentPrice, 2), nowMs)
      } else {
        base
      }
    }

    val rawSliced: List<PricePoint> = when (timeframe) {
      ChartTimeframe.LIVE -> withLiveTip(liveSeries.takeLast(45), allowClosedGapTip = true)
      ChartTimeframe.ONE_HOUR, ChartTimeframe.FOUR_HOURS, ChartTimeframe.DAY -> {
        val baseHist = if (intradaySeries.isNotEmpty()) intradaySeries else liveSeries
        val lastHistTs = baseHist.lastOrNull()?.timestampMs ?: 0L
        val newerLive = if (intradaySeries.isNotEmpty()) {
          liveSeries.filter { it.timestampMs > lastHistTs + 45_000L && it.timestampMs <= nowMs + 60_000L }
        } else {
          emptyList()
        }
        val combined = withLiveTip(baseHist + newerLive, allowClosedGapTip = intradaySeries.isEmpty())
        val anchorEndMs = combined.lastOrNull()?.timestampMs ?: nowMs
        when (timeframe) {
          ChartTimeframe.ONE_HOUR -> {
            val recent = combined.filter { it.timestampMs >= anchorEndMs - 3_600_000L }
            if (recent.size >= 2) recent else combined.takeLast(12)
          }
          ChartTimeframe.FOUR_HOURS -> {
            val recent = combined.filter { it.timestampMs >= anchorEndMs - 4L * 3_600_000L }
            if (recent.size >= 2) recent else combined.takeLast(48)
          }
          else -> {
            val targetDayKey = MarketTimeUtils.getTradingSessionKey(anchorEndMs)
            val dayPts = combined.filter { MarketTimeUtils.getTradingSessionKey(it.timestampMs) == targetDayKey }
            if (dayPts.size >= 6) {
              dayPts
            } else {
              val rollingDay = combined.filter { it.timestampMs >= anchorEndMs - 24L * 3_600_000L }
              if (rollingDay.size >= 2) rollingDay else combined.takeLast(120)
            }
          }
        }
      }
      ChartTimeframe.WEEK -> {
        val base = if (weeklySeries.isNotEmpty()) weeklySeries else liveSeries
        withLiveTip(base, allowClosedGapTip = false)
      }
    }

    return when {
      rawSliced.size >= 2 -> rawSliced
      rawSliced.size == 1 -> {
        val only = rawSliced[0]
        val startVal = fallbackOpenPrice?.takeIf { it.isFinite() && it > 0.0 } ?: only.priceUsd
        listOf(PricePoint(startVal, only.timestampMs - 1000L), only)
      }
      currentPrice != null && currentPrice.isFinite() && currentPrice > 0.0 -> {
        val base = fallbackOpenPrice?.takeIf { it.isFinite() && it > 0.0 } ?: currentPrice
        listOf(PricePoint(base, nowMs - 1000L), PricePoint(currentPrice, nowMs))
      }
      else -> emptyList()
    }
  }

  fun resolveChartBaselines(
    timeframe: ChartTimeframe,
    filteredPoints: List<PricePoint>,
    intradaySeries: List<PricePoint>,
    weeklySeries: List<PricePoint>,
    openPrice: Double?,
    weeklyOpenPrice: Double?,
    weeklyPrevClosePrice: Double?,
    prevClosePrice: Double?,
    prevCloseAuto: Boolean = true,
  ): ChartBaselines {
    val cleanOpen = openPrice?.takeIf { it.isFinite() && it > 0.0 }
    val cleanPrevClose = prevClosePrice?.takeIf { it.isFinite() && it > 0.0 }
    val cleanWeeklyOpen = weeklyOpenPrice?.takeIf { it.isFinite() && it > 0.0 }
    val cleanWeeklyPrevClose = weeklyPrevClosePrice?.takeIf { it.isFinite() && it > 0.0 }

    val targetDayKey = filteredPoints.lastOrNull()?.let { MarketTimeUtils.getTradingSessionKey(it.timestampMs) }
    val priorDayClose = extractPriorDayClose(intradaySeries, targetDayKey)
    val resolvedDailyPrevClose = when {
      !prevCloseAuto && cleanPrevClose != null -> cleanPrevClose
      cleanPrevClose != null && cleanOpen != null &&
        abs(cleanPrevClose - cleanOpen) < 0.01 &&
        priorDayClose != null && abs(priorDayClose - cleanOpen) >= 0.01 -> priorDayClose
      cleanPrevClose != null -> cleanPrevClose
      else -> priorDayClose
    }

    return when (timeframe) {
      ChartTimeframe.WEEK -> {
        val latestWeekKey = filteredPoints.lastOrNull()?.let { MarketTimeUtils.getWeeklySessionKey(it.timestampMs) }
        val activeWeekStart = latestWeekKey?.let { wk ->
          filteredPoints.firstOrNull { MarketTimeUtils.getWeeklySessionKey(it.timestampMs) == wk }?.priceUsd
        } ?: filteredPoints.firstOrNull()?.priceUsd
        val priorWeekCloseFromSeries = latestWeekKey?.let { wk ->
          weeklySeries.lastOrNull { MarketTimeUtils.getWeeklySessionKey(it.timestampMs) < wk }?.priceUsd
        }
        val weekOpen = cleanWeeklyOpen ?: activeWeekStart ?: cleanOpen
        val weekClose = cleanWeeklyPrevClose ?: priorWeekCloseFromSeries ?: resolvedDailyPrevClose
        ChartBaselines(
          sessionOpen = weekOpen,
          sessionClose = weekClose,
          openLabel = "افتتاح الأسبوع",
          closeLabel = "إغلاق الأسبوع السابق",
        )
      }
      ChartTimeframe.ONE_HOUR -> {
        val windowStart = filteredPoints.firstOrNull()?.priceUsd ?: cleanOpen
        ChartBaselines(
          sessionOpen = windowStart,
          sessionClose = resolvedDailyPrevClose,
          openLabel = "بداية الساعة",
          closeLabel = "الإغلاق السابق",
        )
      }
      ChartTimeframe.FOUR_HOURS -> {
        val windowStart = filteredPoints.firstOrNull()?.priceUsd ?: cleanOpen
        ChartBaselines(
          sessionOpen = windowStart,
          sessionClose = resolvedDailyPrevClose,
          openLabel = "بداية 4س",
          closeLabel = "الإغلاق السابق",
        )
      }
      ChartTimeframe.DAY -> {
        val dayFirst = filteredPoints.firstOrNull()?.priceUsd
        val dayOpen = if (intradaySeries.isNotEmpty() && dayFirst != null) dayFirst else (cleanOpen ?: dayFirst)
        ChartBaselines(
          sessionOpen = dayOpen,
          sessionClose = resolvedDailyPrevClose,
          openLabel = "افتتاح اليوم",
          closeLabel = "الإغلاق السابق",
        )
      }
      ChartTimeframe.LIVE -> {
        val liveOpen = cleanOpen ?: filteredPoints.firstOrNull()?.priceUsd
        ChartBaselines(
          sessionOpen = liveOpen,
          sessionClose = resolvedDailyPrevClose,
          openLabel = "افتتاح الجلسة",
          closeLabel = "الإغلاق السابق",
        )
      }
    }
  }

  fun effectivePrevCloseOz(ms: MetalState): Double? {
    val parsed = MarketTimeUtils.parsePositive(ms.prevCloseOzInput)
    if (!ms.prevCloseAuto && parsed != null) return parsed
    val priorFromHist = extractPriorDayClose(ms.intradaySeries, ms.dayKey.ifBlank { null })
    if (parsed != null) {
      val open = ms.openOz
      if (ms.prevCloseAuto && priorFromHist != null && open != null &&
        abs(parsed - open) < 0.01 && abs(priorFromHist - open) >= 0.01
      ) {
        return priorFromHist
      }
      return parsed
    }
    if (priorFromHist != null) return priorFromHist
    ms.openOz?.takeIf { it.isFinite() && it > 0.0 }?.let { return it }
    return MarketTimeUtils.parsePositive(ms.ozInput)
  }

  fun computeGoldSilverRatio(goldOz: Double?, silverOz: Double?): Double? {
    if (goldOz == null || silverOz == null || silverOz <= 0.0) return null
    return goldOz / silverOz
  }

  fun computeGramTable(metal: MetalType, ms: MetalState, fxRate: Double?): List<GramTableRow> {
    val curOz = MarketTimeUtils.parsePositive(ms.ozInput)
    val prevOz = effectivePrevCloseOz(ms)
    val gramBaseUsd = curOz?.div(TROY_OUNCE_GRAMS)
    val prevGramBaseUsd = prevOz?.div(TROY_OUNCE_GRAMS)
    val dec = metal.decimals
    val thresh = metal.deltaThreshold

    return metal.grades.map { grade ->
      val pctDecimals = if (grade.value == "999.9") 2 else 1
      val pctText = "${MarketTimeUtils.formatNumber(grade.purity * 100.0, pctDecimals)}%"

      val valUsd = gramBaseUsd?.times(grade.purity)
      val valIqd = if (valUsd != null && fxRate != null) valUsd * fxRate else null

      var usdDeltaText: String? = null
      var usdSign = 0
      var iqdDeltaText: String? = null
      var iqdSign = 0

      if (valUsd != null && prevGramBaseUsd != null) {
        val prevValUsd = prevGramBaseUsd * grade.purity
        val dUsd = valUsd - prevValUsd
        usdSign = when {
          dUsd > thresh -> 1
          dUsd < -thresh -> -1
          else -> 0
        }
        val signPrefix = if (usdSign > 0) "+" else if (usdSign < 0) "-" else ""
        usdDeltaText = "$signPrefix$${MarketTimeUtils.formatNumber(abs(dUsd), dec)}"

        if (valIqd != null && fxRate != null) {
          val prevValIqd = prevValUsd * fxRate
          val dIqd = valIqd - prevValIqd
          iqdSign = when {
            dIqd > 0.5 -> 1
            dIqd < -0.5 -> -1
            else -> 0
          }
          val iqdPrefix = if (iqdSign > 0) "+" else if (iqdSign < 0) "-" else ""
          iqdDeltaText = "$iqdPrefix${MarketTimeUtils.formatNumber(abs(dIqd), 0)}"
        }
      }

      GramTableRow(
        grade = grade,
        purityPctText = pctText,
        usdPerGramText = if (valUsd != null) MarketTimeUtils.formatNumber(valUsd, dec) else "—",
        usdDeltaText = usdDeltaText,
        usdDeltaSign = usdSign,
        iqdPerGramText = if (valIqd != null) MarketTimeUtils.formatNumber(valIqd, 0) else "—",
        iqdDeltaText = iqdDeltaText,
        iqdDeltaSign = iqdSign,
      )
    }
  }

  fun computeGramComparison(metal: MetalType, ms: MetalState, fxRate: Double?): GramComparisonUi {
    val curOz = MarketTimeUtils.parsePositive(ms.ozInput)
    val prevOz = effectivePrevCloseOz(ms)
    val grade = metal.grades.find { it.value == ms.cmpGradeVal }
      ?: metal.grades.find { it.value == metal.defaultCmpGrade }
      ?: metal.grades.first()
    val purity = grade.purity
    val dec = metal.decimals

    val nowUsd = curOz?.let { (it / TROY_OUNCE_GRAMS) * purity }
    val prevUsd = prevOz?.let { (it / TROY_OUNCE_GRAMS) * purity }

    val prevUsdText = if (prevUsd != null) "$${MarketTimeUtils.formatNumber(prevUsd, dec)}" else "—"
    val prevIqdText = if (prevUsd != null && fxRate != null) "${MarketTimeUtils.formatNumber(prevUsd * fxRate, 0)} د.ع" else ""
    val nowUsdText = if (nowUsd != null) "$${MarketTimeUtils.formatNumber(nowUsd, dec)}" else "—"
    val nowIqdText = if (nowUsd != null && fxRate != null) "${MarketTimeUtils.formatNumber(nowUsd * fxRate, 0)} د.ع" else ""

    if (nowUsd != null && prevUsd != null && prevUsd > 0.0) {
      val diffUsd = nowUsd - prevUsd
      val diffPct = (diffUsd / prevUsd) * 100.0
      val trendSign = when {
        diffUsd > metal.deltaThreshold -> 1
        diffUsd < -metal.deltaThreshold -> -1
        else -> 0
      }
      val sign = if (trendSign > 0) "+" else if (trendSign < 0) "-" else ""
      val arrow = if (trendSign > 0) "▲ " else if (trendSign < 0) "▼ " else ""
      val diffUsdText = "$arrow$sign$${MarketTimeUtils.formatNumber(abs(diffUsd), dec)} ($sign${MarketTimeUtils.formatNumber(abs(diffPct), 2)}%)"
      val diffIqdText = if (fxRate != null) "$sign${MarketTimeUtils.formatNumber(abs(diffUsd) * fxRate, 0)} د.ع / غرام" else ""

      return GramComparisonUi(
        prevUsdText = prevUsdText,
        prevIqdText = prevIqdText,
        nowUsdText = nowUsdText,
        nowIqdText = nowIqdText,
        diffUsdText = diffUsdText,
        diffIqdText = diffIqdText,
        trendSign = trendSign,
      )
    }

    return GramComparisonUi(
      prevUsdText = prevUsdText,
      prevIqdText = prevIqdText,
      nowUsdText = nowUsdText,
      nowIqdText = nowIqdText,
      diffUsdText = "—",
      diffIqdText = "",
      trendSign = 0,
    )
  }

  fun computePiece(metal: MetalType, ms: MetalState, fxRate: Double?): PieceBreakdownUi {
    val oz = MarketTimeUtils.parsePositive(ms.ozInput)
    val gramBaseUsd = oz?.div(TROY_OUNCE_GRAMS)
    val grade = metal.grades.find { it.value == ms.gradeVal }
      ?: metal.grades.find { it.value == metal.defaultGrade }
      ?: metal.grades.first()
    val purity = grade.purity

    val rawW = MarketTimeUtils.parsePositive(ms.wtInput)
    val weightInGrams = rawW?.times(ms.weightUnit.factorGrams)
    val metalUsd = if (gramBaseUsd != null && weightInGrams != null) {
      gramBaseUsd * purity * weightInGrams
    } else null

    val mkVal = MarketTimeUtils.parseNonNegative(ms.makingFeeInput)
    val taxPct = MarketTimeUtils.parseNonNegative(ms.taxInput)

    val hasMkInput = mkVal != null && mkVal > 0.0 && weightInGrams != null
    val hasTaxInput = taxPct != null && taxPct > 0.0 && metalUsd != null

    var mkTotUsd: Double? = 0.0
    var mkTotIqd: Double? = 0.0
    var mkMissingFx = false

    if (hasMkInput) {
      val rawMkTotal = if (ms.makingType == MakingType.PER_GRAM) mkVal * weightInGrams else mkVal
      if (ms.makingCurrency == MakingCurrency.USD) {
        mkTotUsd = rawMkTotal
        mkTotIqd = fxRate?.let { rawMkTotal * it }
      } else {
        mkTotIqd = rawMkTotal
        if (fxRate != null) {
          mkTotUsd = rawMkTotal / fxRate
        } else {
          mkTotUsd = null
          mkMissingFx = true
        }
      }
    }

    val subUsd = if (metalUsd != null && mkTotUsd != null) metalUsd + mkTotUsd else null
    val taxUsd = if (subUsd != null && hasTaxInput) subUsd * (taxPct / 100.0) else 0.0
    val totUsd = subUsd?.plus(taxUsd)

    val metalIqd = if (fxRate != null && metalUsd != null) metalUsd * fxRate else null
    val subIqd = if (metalIqd != null) metalIqd + (mkTotIqd ?: 0.0) else null
    val taxIqd = if (subIqd != null && hasTaxInput) subIqd * (taxPct / 100.0) else 0.0
    val totIqd = subIqd?.plus(taxIqd)

    val totalLabel = when {
      hasMkInput && hasTaxInput -> "السعر الإجمالي (شامل المصنعية والضريبة)"
      hasMkInput -> "السعر الإجمالي (شامل المصنعية / الصياغة)"
      hasTaxInput -> "السعر الإجمالي (شامل الضريبة)"
      metalUsd != null -> "السعر الإجمالي (${metal.arabicName} خام)"
      else -> "السعر الإجمالي"
    }

    val totalIqdText = when {
      fxRate != null && totIqd != null -> "${MarketTimeUtils.formatNumber(totIqd, 0)} دينار عراقي"
      mkMissingFx -> "أدخل سعر الصرف لتحويل مصنعية الدينار إلى دولار"
      else -> ""
    }

    val eqGramsText = if (weightInGrams != null && ms.weightUnit != com.example.model.WeightUnit.GRAM) {
      "${MarketTimeUtils.formatNumber(weightInGrams, 3)} غ"
    } else null

    val pureGramsText = weightInGrams?.let { "${MarketTimeUtils.formatNumber(it * purity, 3)} غ" }

    val makingDetailText = if (hasMkInput) {
      if (mkTotUsd != null) {
        val iqdPart = if (fxRate != null && mkTotIqd != null) " (${MarketTimeUtils.formatNumber(mkTotIqd, 0)} د.ع)" else ""
        "$${MarketTimeUtils.formatNumber(mkTotUsd, 2)}$iqdPart"
      } else if (mkTotIqd != null) {
        "${MarketTimeUtils.formatNumber(mkTotIqd, 0)} د.ع"
      } else null
    } else null

    val taxDetailLabel = if (hasTaxInput) "الضريبة (${MarketTimeUtils.formatNumber(taxPct, 1)}%):" else null
    val taxDetailText = if (hasTaxInput) {
      val iqdPart = if (fxRate != null && taxIqd > 0.0) " (${MarketTimeUtils.formatNumber(taxIqd, 0)} د.ع)" else ""
      "$${MarketTimeUtils.formatNumber(taxUsd, 2)}$iqdPart"
    } else null

    val summary = if (metalUsd != null && totUsd != null && rawW != null && weightInGrams != null) {
      val gradeTxt = if (metal == MetalType.GOLD) "عيار ${grade.label}" else "نقاوة ${grade.label}"
      val wtTxt = if (ms.weightUnit == com.example.model.WeightUnit.GRAM) {
        "${MarketTimeUtils.formatNumber(rawW, 2)} غ"
      } else {
        "${MarketTimeUtils.formatNumber(rawW, 2)} ${ms.weightUnit.shortLabel} (${MarketTimeUtils.formatNumber(weightInGrams, 2)} غ)"
      }
      buildList {
        add("تسعيرة ${metal.arabicName} ($gradeTxt | الوزن $wtTxt)")
        add("• سعر المعدن الخام: $${MarketTimeUtils.formatNumber(metalUsd, 2)}${if (metalIqd != null) " (${MarketTimeUtils.formatNumber(metalIqd, 0)} د.ع)" else ""}")
        if (hasMkInput && mkTotUsd != null) {
          add("• المصنعية: $${MarketTimeUtils.formatNumber(mkTotUsd, 2)}${if (fxRate != null && mkTotIqd != null) " (${MarketTimeUtils.formatNumber(mkTotIqd, 0)} د.ع)" else ""}")
        }
        if (hasTaxInput) {
          add("• الضريبة (${MarketTimeUtils.formatNumber(taxPct, 1)}%): $${MarketTimeUtils.formatNumber(taxUsd, 2)}${if (fxRate != null) " (${MarketTimeUtils.formatNumber(taxIqd, 0)} د.ع)" else ""}")
        }
        add("• الإجمالي النهائي: $${MarketTimeUtils.formatNumber(totUsd, 2)}${if (totIqd != null) " (${MarketTimeUtils.formatNumber(totIqd, 0)} د.ع)" else ""}")
      }.joinToString("\n")
    } else ""

    val gradeLabelShort = if (metal == MetalType.GOLD) "عيار ${grade.label}" else "نقاوة ${grade.label}"
    val weightSummaryShort = if (rawW != null) {
      "${MarketTimeUtils.formatNumber(rawW, 2)} ${ms.weightUnit.shortLabel}"
    } else ""

    return PieceBreakdownUi(
      preUsdText = if (metalUsd != null) "$${MarketTimeUtils.formatNumber(metalUsd, 2)}" else "—",
      preIqdText = if (metalIqd != null) "${MarketTimeUtils.formatNumber(metalIqd, 0)} د.ع" else "",
      postUsdText = when {
        subUsd != null -> "$${MarketTimeUtils.formatNumber(subUsd, 2)}"
        mkMissingFx -> "بحاجة لسعر الصرف"
        else -> "—"
      },
      postIqdText = if (subIqd != null && !mkMissingFx) "${MarketTimeUtils.formatNumber(subIqd, 0)} د.ع" else "",
      totalLabel = totalLabel,
      totalUsdText = if (totUsd != null) MarketTimeUtils.formatNumber(totUsd, 2) else "—",
      totalIqdText = totalIqdText,
      equivalentGramsText = eqGramsText,
      pureGramsLabel = if (pureGramsText != null) metal.pureLabel else null,
      pureGramsText = pureGramsText,
      makingDetailText = makingDetailText,
      taxDetailLabel = taxDetailLabel,
      taxDetailText = taxDetailText,
      gradeLabelShort = gradeLabelShort,
      weightSummaryShort = weightSummaryShort,
      invoiceSummary = summary,
    )
  }

  fun computeReverseBudget(
    metal: MetalType,
    ms: MetalState,
    fxRate: Double?,
  ): com.example.model.ReverseBudgetResult {
    val oz = MarketTimeUtils.parsePositive(ms.ozInput) ?: return com.example.model.ReverseBudgetResult()
    val budget = MarketTimeUtils.parsePositive(ms.budgetInput) ?: return com.example.model.ReverseBudgetResult()

    val mkVal = MarketTimeUtils.parseNonNegative(ms.makingFeeInput) ?: 0.0
    val needsFxForMaking = mkVal > 0.0 && ms.makingCurrency == MakingCurrency.IQD
    if ((ms.budgetCurrency == MakingCurrency.IQD || needsFxForMaking) && fxRate == null) {
      return com.example.model.ReverseBudgetResult(needsFxWarning = true)
    }

    val budgetUsd = if (ms.budgetCurrency == MakingCurrency.USD) budget else budget / fxRate!!
    val grade = metal.grades.find { it.value == ms.gradeVal }
      ?: metal.grades.find { it.value == metal.defaultGrade }
      ?: metal.grades.first()

    val rawUsdPerGram = (oz / TROY_OUNCE_GRAMS) * grade.purity
    val taxMultiplier = 1.0 + ((MarketTimeUtils.parseNonNegative(ms.taxInput) ?: 0.0) / 100.0)

    val mkPerGramUsd = if (mkVal > 0.0 && ms.makingType == MakingType.PER_GRAM) {
      if (ms.makingCurrency == MakingCurrency.USD) mkVal else (fxRate?.let { mkVal / it } ?: 0.0)
    } else 0.0

    val mkFixedUsd = if (mkVal > 0.0 && ms.makingType == MakingType.TOTAL) {
      if (ms.makingCurrency == MakingCurrency.USD) mkVal else (fxRate?.let { mkVal / it } ?: 0.0)
    } else 0.0

    val netBeforeTaxUsd = (budgetUsd / taxMultiplier) - mkFixedUsd
    val effectiveUsdPerGram = rawUsdPerGram + mkPerGramUsd
    val grams = if (netBeforeTaxUsd > 0.0 && effectiveUsdPerGram > 0.0) netBeforeTaxUsd / effectiveUsdPerGram else 0.0
    val mithqals = grams / 5.0
    val ounces = grams / TROY_OUNCE_GRAMS
    val budgetEqText = if (ms.budgetCurrency == MakingCurrency.IQD) {
      "يعادل $${MarketTimeUtils.formatNumber(budgetUsd, 2)}"
    } else if (fxRate != null) {
      "يعادل ${MarketTimeUtils.formatNumber(budgetUsd * fxRate, 0)} د.ع"
    } else null

    return com.example.model.ReverseBudgetResult(
      isValid = grams > 0.0,
      gramsText = "${MarketTimeUtils.formatNumber(grams, 2)} غ",
      mithqalText = "${MarketTimeUtils.formatNumber(mithqals, 2)} مثقال",
      ouncesText = "${MarketTimeUtils.formatNumber(ounces, 3)} أونصة",
      budgetUsdEquivalentText = budgetEqText,
      isBelowFixedMakingFee = budgetUsd > 0.0 && mkFixedUsd > 0.0 && netBeforeTaxUsd <= 0.0,
    )
  }
}
