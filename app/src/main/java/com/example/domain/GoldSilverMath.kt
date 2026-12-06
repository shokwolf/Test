package com.example.domain

import com.example.model.ChartBaselines
import com.example.model.ChartTimeframe
import com.example.model.GramComparisonUi
import com.example.model.GramTableRow
import com.example.model.MakingCurrency
import com.example.model.MakingType
import com.example.model.MetalState
import com.example.model.MetalType
import com.example.model.OunceComparisonSideUi
import com.example.model.OuncePerformanceUi
import com.example.model.PieceBreakdownUi
import com.example.model.PopularKaratUi
import com.example.model.PricePoint
import com.example.model.SpreadMode
import com.example.model.TROY_OUNCE_GRAMS
import com.example.model.UnitEquivalentUi
import com.example.model.WeeklyChartHistory
import com.example.model.WeightUnit
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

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
      ?: MarketTimeUtils.getActiveTradingSessionKey(intradaySeries.last().timestampMs)
    return intradaySeries
      .lastOrNull { pt ->
        pt.priceUsd.isFinite() &&
          pt.priceUsd > 0.0 &&
          MarketTimeUtils.getActiveTradingSessionKey(pt.timestampMs) < refDayKey
      }
      ?.priceUsd
  }

  fun recordPricePoint(
    ms: MetalState,
    price: Double,
    apiPrevClose: Double? = null,
    apiOpen: Double? = null,
    nowMs: Long = System.currentTimeMillis(),
    bidUsd: Double? = null,
    askUsd: Double? = null,
  ): MetalState {
    if (!price.isFinite() || price <= 0.0) return ms
    val sessionKey = MarketTimeUtils.getActiveTradingSessionKey(nowMs)
    val marketOpen = MarketTimeUtils.getMarketSessionInfo(nowMs).isOpen

    var updated = ms
    val currentOpen = updated.openOz
    val isForwardDayAdvance = updated.dayKey.isNotEmpty() && updated.dayKey < sessionKey
    val isHealingWeekendDayKey = updated.dayKey.isNotEmpty() && updated.dayKey > sessionKey
    val isNewDay = updated.dayKey != sessionKey || currentOpen == null || !currentOpen.isFinite()

    val priceDecimals = if (price < 200.0) 3 else 2

    if (isNewDay) {
      if (isHealingWeekendDayKey) {
        val activeDayBars = updated.intradaySeries.filter {
          it.priceUsd.isFinite() && it.priceUsd > 0.0 &&
            MarketTimeUtils.getActiveTradingSessionKey(it.timestampMs) == sessionKey
        }
        val healedOpen = activeDayBars.firstOrNull()?.priceUsd ?: apiOpen?.takeIf { it.isFinite() && it > 0.0 } ?: currentOpen ?: price
        val healedHigh = listOfNotNull(activeDayBars.maxOfOrNull { it.priceUsd }, healedOpen, price).maxOrNull() ?: price
        val healedLow = listOfNotNull(activeDayBars.minOfOrNull { it.priceUsd }, healedOpen, price).minOrNull() ?: price
        val priorFromHist = extractPriorDayClose(updated.intradaySeries, sessionKey)
        val healedPrevStr = if (updated.prevCloseAuto && priorFromHist != null) {
          MarketTimeUtils.formatFixedInput(priorFromHist, if (priorFromHist < 200.0) 3 else 2)
        } else {
          updated.prevCloseOzInput
        }
        updated = updated.copy(
          dayKey = sessionKey,
          openOz = healedOpen,
          highOz = healedHigh,
          lowOz = healedLow,
          prevCloseOzInput = healedPrevStr,
        )
      } else {
        val prevCloseStr = if (isForwardDayAdvance) {
          val lastSeen = updated.lastSeenOz
          if (updated.prevCloseAuto && lastSeen != null && lastSeen.isFinite() && lastSeen > 0.0) {
            MarketTimeUtils.formatFixedInput(lastSeen, if (lastSeen < 200.0) 3 else 2)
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
          series = if (isForwardDayAdvance) emptyList() else updated.series,
        )
      }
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
        updated = updated.copy(prevCloseOzInput = MarketTimeUtils.formatFixedInput(apiPrevClose, priceDecimals))
      } else if (priorFromHist != null) {
        val currentPrev = MarketTimeUtils.parsePositive(updated.prevCloseOzInput)
        val openVal = updated.openOz
        if (currentPrev == null || (openVal != null && abs(currentPrev - openVal) < 0.01 && abs(priorFromHist - openVal) >= 0.01)) {
          updated = updated.copy(prevCloseOzInput = MarketTimeUtils.formatFixedInput(priorFromHist, priceDecimals))
        }
      } else if (MarketTimeUtils.parsePositive(updated.prevCloseOzInput) == null) {
        val fallbackOpen = updated.openOz ?: price
        updated = updated.copy(prevCloseOzInput = MarketTimeUtils.formatFixedInput(fallbackOpen, priceDecimals))
      }
    }

    val tickThreshold = if (price < 200.0) 0.0005 else 0.005
    val lastPt = updated.series.lastOrNull()
    val shouldAppendLive = lastPt == null ||
      abs(lastPt.priceUsd - price) >= tickThreshold ||
      (marketOpen && (nowMs - lastPt.timestampMs) >= 3500L)
    val nextSeries = if (shouldAppendLive) {
      val trimmed = if (updated.series.size >= 260) updated.series.drop(updated.series.size - 259) else updated.series
      trimmed + PricePoint(MarketTimeUtils.roundTo(price, priceDecimals), nowMs)
    } else {
      updated.series
    }

    val weekKey = MarketTimeUtils.getWeeklySessionKey(nowMs)
    val hasHistoricalBaseline = updated.weeklyHistorySyncedAtMs > 0L || updated.weeklySeries.size >= 6
    val rollingCutoffMs = nowMs - 14L * 86_400_000L
    val weekRolledOver = updated.weekKey.isNotEmpty() && updated.weekKey < weekKey
    val isNewWeekWithoutHistory = !hasHistoricalBaseline && updated.weekKey.isNotEmpty() && updated.weekKey != weekKey

    val baseWeeklySeries = when {
      isNewWeekWithoutHistory -> emptyList()
      updated.weekKey.isEmpty() && updated.weeklySeries.isEmpty() ->
        nextSeries.filter { it.timestampMs >= rollingCutoffMs }
      else -> updated.weeklySeries.filter { it.timestampMs >= rollingCutoffMs }
    }

    val nextWeeklyOpen = when {
      weekRolledOver -> updated.openOz ?: price
      isNewWeekWithoutHistory -> updated.openOz ?: price
      hasHistoricalBaseline && baseWeeklySeries.isNotEmpty() -> {
        val wkOpenFromHist = baseWeeklySeries.firstOrNull {
          MarketTimeUtils.getWeeklySessionKey(it.timestampMs) == weekKey
        }?.priceUsd
        updated.weeklyOpenOz?.takeIf { it.isFinite() && it > 0.0 } ?: wkOpenFromHist ?: baseWeeklySeries.first().priceUsd
      }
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
      weekRolledOver -> updated.lastSeenOz ?: updated.weeklyPrevCloseOz
      isNewWeekWithoutHistory -> updated.lastSeenOz ?: updated.weeklyPrevCloseOz
      else -> updated.weeklyPrevCloseOz
    }
    val nextWeeklyPrevCloseInput = if (weekRolledOver && updated.weeklyPrevCloseAuto && nextWeeklyPrevClose != null) {
      MarketTimeUtils.formatFixedInput(nextWeeklyPrevClose, priceDecimals)
    } else {
      updated.weeklyPrevCloseOzInput
    }

    val lastWeekly = baseWeeklySeries.lastOrNull()
    val minIntervalMs = if (baseWeeklySeries.size > 180) 300_000L else 60_000L
    val priceChanged = lastWeekly == null || abs(price - lastWeekly.priceUsd) >= tickThreshold
    val significantMove = lastWeekly != null && lastWeekly.priceUsd > 0.0 &&
      abs(price - lastWeekly.priceUsd) / lastWeekly.priceUsd >= 0.0025
    val allowSamePriceHeartbeat = !hasHistoricalBaseline &&
      lastWeekly != null &&
      (nowMs - lastWeekly.timestampMs) >= 15L * 60_000L &&
      marketOpen

    val shouldAppendWeekly = if (marketOpen || baseWeeklySeries.isEmpty()) {
      lastWeekly == null ||
        significantMove ||
        (priceChanged && (nowMs - lastWeekly.timestampMs) >= minIntervalMs) ||
        allowSamePriceHeartbeat
    } else {
      false
    }

    val nextWeeklySeries = if (shouldAppendWeekly) {
      val compacted = if (baseWeeklySeries.size >= 420) {
        val anchor = baseWeeklySeries.first()
        val olderHalf = baseWeeklySeries.drop(1).take(220).filterIndexed { index, _ -> index % 2 == 0 }
        val recentHalf = baseWeeklySeries.drop(221)
        listOf(anchor) + olderHalf + recentHalf
      } else {
        baseWeeklySeries
      }
      compacted + PricePoint(MarketTimeUtils.roundTo(price, priceDecimals), nowMs)
    } else {
      baseWeeklySeries
    }

    val intradayCutoffMs = nowMs - 84L * 3_600_000L
    val baseIntraday = updated.intradaySeries.filter { it.timestampMs >= intradayCutoffMs }
    val lastIntraday = baseIntraday.lastOrNull()
    val intradayChanged = lastIntraday == null || abs(price - lastIntraday.priceUsd) >= tickThreshold
    val shouldSeedOrAppendIntraday = if (marketOpen || baseIntraday.isEmpty()) {
      lastIntraday == null ||
        (intradayChanged && (nowMs - lastIntraday.timestampMs) >= 45_000L) ||
        (marketOpen && (nowMs - lastIntraday.timestampMs) >= 5L * 60_000L)
    } else {
      false
    }
    val nextIntradaySeries = if (shouldSeedOrAppendIntraday) {
      val trimmed = if (baseIntraday.size >= 450) baseIntraday.drop(baseIntraday.size - 449) else baseIntraday
      trimmed + PricePoint(MarketTimeUtils.roundTo(price, priceDecimals), nowMs)
    } else {
      baseIntraday
    }

    val nextWeeklyHigh = if (weekRolledOver || isNewWeekWithoutHistory) {
      max(nextWeeklyOpen, price)
    } else {
      max(max(updated.weeklyHighOz ?: price, price), nextWeeklyOpen)
    }
    val nextWeeklyLow = if (weekRolledOver || isNewWeekWithoutHistory) {
      min(nextWeeklyOpen, price)
    } else {
      min(min(updated.weeklyLowOz ?: price, price), nextWeeklyOpen)
    }

    return updated.copy(
      lastSeenOz = price,
      marketBidUsd = bidUsd?.takeIf { it.isFinite() && it > 0.0 } ?: updated.marketBidUsd,
      marketAskUsd = askUsd?.takeIf { it.isFinite() && it > 0.0 } ?: updated.marketAskUsd,
      series = nextSeries,
      weekKey = weekKey,
      weeklyOpenOz = nextWeeklyOpen,
      weeklyPrevCloseOz = nextWeeklyPrevClose,
      weeklyPrevCloseOzInput = nextWeeklyPrevCloseInput,
      weeklyHighOz = nextWeeklyHigh,
      weeklyLowOz = nextWeeklyLow,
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
    val lastHistDayKey = MarketTimeUtils.getActiveTradingSessionKey(lastHistTs)
    val window36h = allClean.filter { it.timestampMs >= lastHistTs - 36L * 3_600_000L }
    val hasPriorSessionIn36h = window36h.any { MarketTimeUtils.getActiveTradingSessionKey(it.timestampMs) < lastHistDayKey }
    val windowed = if (hasPriorSessionIn36h) {
      window36h
    } else {
      allClean.filter { it.timestampMs >= lastHistTs - 84L * 3_600_000L }
    }.ifEmpty { allClean.takeLast(120) }

    val spotRef = liveSpotPrice?.takeIf { it.isFinite() && it > 0.0 }
      ?: MarketTimeUtils.parsePositive(ms.ozInput)
    val lastHistPrice = windowed.last().priceUsd
    val rawRatio = if (history.isFuturesBasis && spotRef != null && lastHistPrice > 0.0) {
      spotRef / lastHistPrice
    } else 1.0
    val scale = if (rawRatio in 0.94..1.06) rawRatio else 1.0
    val decimals = if ((spotRef ?: lastHistPrice) < 200.0) 3 else 2

    val scaledHist = windowed.map { pt ->
      PricePoint(
        priceUsd = MarketTimeUtils.roundTo(pt.priceUsd * scale, decimals),
        timestampMs = pt.timestampMs,
      )
    }
    val scaledLatestDayOpen = history.latestDayOpenUsd
      ?.takeIf { it.isFinite() && it > 0.0 }
      ?.let { MarketTimeUtils.roundTo(it * scale, decimals) }
    val scaledDayHigh = history.dayHighUsd
      ?.takeIf { it.isFinite() && it > 0.0 }
      ?.let { MarketTimeUtils.roundTo(it * scale, decimals) }
    val scaledDayLow = history.dayLowUsd
      ?.takeIf { it.isFinite() && it > 0.0 }
      ?.let { MarketTimeUtils.roundTo(it * scale, decimals) }
    val scaledMetaPrevClose = history.prevClosePriceUsd
      ?.takeIf { it.isFinite() && it > 0.0 }
      ?.let { MarketTimeUtils.roundTo(it * scale, decimals) }

    val isMarketOpenNow = MarketTimeUtils.getMarketSessionInfo(nowMs).isOpen
    val localTickThresh = if (decimals >= 3) 0.0005 else 0.005
    val lastScaledMs = scaledHist.last().timestampMs
    val newerLocalPoints = if (isMarketOpenNow) {
      (ms.intradaySeries + ms.series)
        .filter { pt ->
          pt.timestampMs > lastScaledMs + 45_000L &&
            pt.timestampMs <= nowMs + 60_000L &&
            MarketTimeUtils.getMarketSessionInfo(pt.timestampMs).isOpen &&
            pt.priceUsd.isFinite() &&
            pt.priceUsd > 0.0 &&
            abs(pt.priceUsd - scaledHist.last().priceUsd) / scaledHist.last().priceUsd < 0.12
        }
        .sortedBy { it.timestampMs }
        .fold(mutableListOf<PricePoint>()) { acc, pt ->
          val prev = acc.lastOrNull()
          if (prev == null || (pt.timestampMs - prev.timestampMs) >= 45_000L || abs(pt.priceUsd - prev.priceUsd) >= localTickThresh) {
            acc.add(PricePoint(MarketTimeUtils.roundTo(pt.priceUsd, decimals), pt.timestampMs))
          }
          acc
        }
    } else emptyList()

    val combined = (scaledHist + newerLocalPoints).toMutableList()
    if (spotRef != null && isMarketOpenNow && nowMs > (combined.lastOrNull()?.timestampMs ?: 0L) + 45_000L) {
      val lastCombined = combined.last()
      val diffPct = abs(spotRef - lastCombined.priceUsd) / lastCombined.priceUsd
      if (diffPct < 0.12) {
        combined.add(PricePoint(MarketTimeUtils.roundTo(spotRef, decimals), nowMs))
      }
    }

    val finalSeries = if (combined.size > 460) combined.takeLast(460) else combined
    val latestDayKey = finalSeries.lastOrNull()?.let { MarketTimeUtils.getActiveTradingSessionKey(it.timestampMs) }
    val currentDayKey = MarketTimeUtils.getActiveTradingSessionKey(nowMs)
    val histIsCurrentSession = !isMarketOpenNow ||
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
      val dayBars = finalSeries.filter { MarketTimeUtils.getActiveTradingSessionKey(it.timestampMs) == latestDayKey }
      val priorDayClose = extractPriorDayClose(finalSeries, latestDayKey) ?: scaledMetaPrevClose

      if (dayRolledOver && latestDayKey == currentDayKey) {
        nextDayKey = latestDayKey
        nextLiveSeries = if (ms.dayKey > latestDayKey) ms.series else emptyList()
      } else if (ms.dayKey.isEmpty()) {
        nextDayKey = latestDayKey
      }

      if (dayBars.isNotEmpty()) {
        val barCloseHigh = dayBars.maxOf { it.priceUsd }
        val barCloseLow = dayBars.minOf { it.priceUsd }
        val dayHigh = listOfNotNull(scaledDayHigh, barCloseHigh).maxOrNull() ?: barCloseHigh
        val dayLow = listOfNotNull(scaledDayLow, barCloseLow).minOrNull() ?: barCloseLow
        val dayOpen = scaledLatestDayOpen ?: dayBars.first().priceUsd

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
          nextPrevCloseInput = MarketTimeUtils.formatFixedInput(priorDayClose, decimals)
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

    val decimals = if ((spotRef ?: lastHistPrice) < 200.0) 3 else 2

    val scaledHist = cleanPoints.map { pt ->
      PricePoint(
        priceUsd = MarketTimeUtils.roundTo(pt.priceUsd * scale, decimals),
        timestampMs = pt.timestampMs,
      )
    }
    val scaledOpen = history.openPriceUsd
      ?.takeIf { it.isFinite() && it > 0.0 }
      ?.let { MarketTimeUtils.roundTo(it * scale, decimals) }
    val scaledWeeklyHigh = history.weeklyHighUsd
      ?.takeIf { it.isFinite() && it > 0.0 }
      ?.let { MarketTimeUtils.roundTo(it * scale, decimals) }
    val scaledWeeklyLow = history.weeklyLowUsd
      ?.takeIf { it.isFinite() && it > 0.0 }
      ?.let { MarketTimeUtils.roundTo(it * scale, decimals) }

    val isMarketOpenNow = MarketTimeUtils.getMarketSessionInfo(nowMs).isOpen
    val weeklyTickThresh = if (decimals >= 3) 0.0005 else 0.005
    val lastHistMs = scaledHist.last().timestampMs
    val newerLocalPoints = if (isMarketOpenNow) {
      (ms.weeklySeries + ms.series)
        .filter { pt ->
          pt.timestampMs > lastHistMs + 60_000L &&
            pt.timestampMs <= nowMs + 60_000L &&
            MarketTimeUtils.getMarketSessionInfo(pt.timestampMs).isOpen &&
            pt.priceUsd.isFinite() &&
            pt.priceUsd > 0.0 &&
            abs(pt.priceUsd - scaledHist.last().priceUsd) / scaledHist.last().priceUsd < 0.12
        }
        .sortedBy { it.timestampMs }
        .fold(mutableListOf<PricePoint>()) { acc, pt ->
          val prev = acc.lastOrNull()
          if (prev == null || (pt.timestampMs - prev.timestampMs) >= 60_000L || abs(pt.priceUsd - prev.priceUsd) >= weeklyTickThresh) {
            acc.add(PricePoint(MarketTimeUtils.roundTo(pt.priceUsd, decimals), pt.timestampMs))
          }
          acc
        }
    } else emptyList()

    val combined = (scaledHist + newerLocalPoints).toMutableList()
    if (spotRef != null && nowMs > (combined.lastOrNull()?.timestampMs ?: 0L) + 60_000L) {
      val lastCombined = combined.last()
      val diffPct = abs(spotRef - lastCombined.priceUsd) / lastCombined.priceUsd
      if (diffPct < 0.12 && (isMarketOpenNow || diffPct >= 0.002)) {
        val appendTs = if (isMarketOpenNow) nowMs else lastCombined.timestampMs + 1000L
        combined.add(PricePoint(MarketTimeUtils.roundTo(spotRef, decimals), appendTs))
      }
    }

    val activeWeekKey = combined.lastOrNull()?.let { MarketTimeUtils.getWeeklySessionKey(it.timestampMs) }
      ?: MarketTimeUtils.getWeeklySessionKey(nowMs)
    val fullActiveWeekBars = combined.filter { MarketTimeUtils.getWeeklySessionKey(it.timestampMs) == activeWeekKey }
    val fullPriorWeekBars = combined.filter { MarketTimeUtils.getWeeklySessionKey(it.timestampMs) < activeWeekKey }
    val weekRolledOver = ms.weekKey.isNotEmpty() && ms.weekKey != activeWeekKey

    val finalSeries = if (combined.size > 360) {
      val stride = (combined.size / 300.0).toInt().coerceAtLeast(2)
      val head = combined.first()
      val tail = combined.last()
      val sampled = combined.drop(1).dropLast(1).filterIndexed { idx, _ -> idx % stride == 0 }
      listOf(head) + sampled + listOf(tail)
    } else {
      combined
    }

    val resolvedWeeklyOpen = if (fullPriorWeekBars.isNotEmpty() && fullActiveWeekBars.isNotEmpty()) {
      scaledOpen ?: fullActiveWeekBars.first().priceUsd
    } else {
      scaledOpen ?: finalSeries.firstOrNull()?.priceUsd ?: ms.weeklyOpenOz ?: ms.openOz
    }

    // Do NOT inject daily meta.previousClose into weeklyPrevCloseOz when prior-week bars are absent.
    val resolvedWeeklyPrevClose = fullPriorWeekBars.lastOrNull()?.priceUsd
      ?: if (weekRolledOver) null else ms.weeklyPrevCloseOz

    val activeHigh = fullActiveWeekBars.maxOfOrNull { it.priceUsd } ?: finalSeries.maxOfOrNull { it.priceUsd }
    val activeLow = fullActiveWeekBars.minOfOrNull { it.priceUsd } ?: finalSeries.minOfOrNull { it.priceUsd }
    val nextWeeklyPrevCloseInput = if (ms.weeklyPrevCloseAuto && resolvedWeeklyPrevClose != null) {
      MarketTimeUtils.formatFixedInput(resolvedWeeklyPrevClose, decimals)
    } else {
      ms.weeklyPrevCloseOzInput
    }

    val mergedWeeklyHigh = listOfNotNull(
      scaledWeeklyHigh,
      activeHigh,
      if (weekRolledOver || ms.weekKey.isEmpty()) null else ms.weeklyHighOz,
    ).maxOrNull()
    val mergedWeeklyLow = listOfNotNull(
      scaledWeeklyLow,
      activeLow,
      if (weekRolledOver || ms.weekKey.isEmpty()) null else ms.weeklyLowOz,
    ).minOrNull()

    return ms.copy(
      weekKey = activeWeekKey,
      weeklyOpenOz = resolvedWeeklyOpen,
      weeklyPrevCloseOz = resolvedWeeklyPrevClose,
      weeklyPrevCloseOzInput = nextWeeklyPrevCloseInput,
      weeklyHighOz = mergedWeeklyHigh,
      weeklyLowOz = mergedWeeklyLow,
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
    highs: List<Double?> = emptyList(),
    lows: List<Double?> = emptyList(),
    filterToMarketOpen: Boolean = false,
  ): WeeklyChartHistory? {
    data class RawBar(
      val tsMs: Long,
      val close: Double,
      val open: Double,
      val high: Double,
      val low: Double,
    )
    val bars = ArrayList<RawBar>(timestampsMs.size)
    var lastTs = 0L
    for (i in timestampsMs.indices) {
      val tsMs = timestampsMs[i]
      if (tsMs <= lastTs) continue
      if (filterToMarketOpen && !MarketTimeUtils.getMarketSessionInfo(tsMs).isOpen) continue
      val closeVal = closes.getOrNull(i)?.takeIf { it.isFinite() && it in minPrice..maxPrice }
      val openVal = opens.getOrNull(i)?.takeIf { it.isFinite() && it in minPrice..maxPrice }
      val chosenClose = closeVal ?: openVal ?: continue
      val chosenOpen = openVal ?: chosenClose
      val highVal = highs.getOrNull(i)?.takeIf { it.isFinite() && it in minPrice..maxPrice }
        ?: max(chosenOpen, chosenClose)
      val lowVal = lows.getOrNull(i)?.takeIf { it.isFinite() && it in minPrice..maxPrice }
        ?: min(chosenOpen, chosenClose)
      bars.add(RawBar(tsMs, chosenClose, chosenOpen, max(highVal, max(chosenOpen, chosenClose)), min(lowVal, min(chosenOpen, chosenClose))))
      lastTs = tsMs
    }
    if (bars.size < 6) return null
    val spanMs = bars.last().tsMs - bars.first().tsMs
    if (spanMs < minSpanMs) return null

    val points = bars.map { PricePoint(priceUsd = it.close, timestampMs = it.tsMs) }
    val latestDayKey = MarketTimeUtils.getActiveTradingSessionKey(bars.last().tsMs)
    val latestWeekKey = MarketTimeUtils.getWeeklySessionKey(bars.last().tsMs)
    val dayBars = bars.filter { MarketTimeUtils.getActiveTradingSessionKey(it.tsMs) == latestDayKey }
    val weekBars = bars.filter { MarketTimeUtils.getWeeklySessionKey(it.tsMs) == latestWeekKey }

    val validPrevClose = metaPrevClose?.takeIf { it.isFinite() && it in minPrice..maxPrice }

    return WeeklyChartHistory(
      points = points,
      openPriceUsd = weekBars.firstOrNull()?.open ?: bars.first().open,
      prevClosePriceUsd = validPrevClose,
      latestDayOpenUsd = dayBars.firstOrNull()?.open,
      dayHighUsd = dayBars.maxOfOrNull { it.high },
      dayLowUsd = dayBars.minOfOrNull { it.low },
      weeklyHighUsd = weekBars.maxOfOrNull { it.high },
      weeklyLowUsd = weekBars.minOfOrNull { it.low },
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
      val dec = if (currentPrice < 200.0) 3 else 2
      val thresh = if (currentPrice < 200.0) 0.0005 else 0.005
      val last = base.lastOrNull()
      if (last == null) {
        val anchor = fallbackOpenPrice?.takeIf { it.isFinite() && it > 0.0 } ?: currentPrice
        return listOf(PricePoint(anchor, nowMs - 1000L), PricePoint(MarketTimeUtils.roundTo(currentPrice, dec), nowMs))
      }
      val diffEnough = abs(currentPrice - last.priceUsd) >= thresh
      val saneJump = last.priceUsd > 0.0 && abs(currentPrice - last.priceUsd) / last.priceUsd < 0.12
      val canAppendTime = allowClosedGapTip || (marketOpen && (nowMs - last.timestampMs) <= 3L * 3_600_000L)
      return if (nowMs > last.timestampMs && diffEnough && saneJump && canAppendTime) {
        base + PricePoint(MarketTimeUtils.roundTo(currentPrice, dec), nowMs)
      } else {
        base
      }
    }

    val rawSliced: List<PricePoint> = when (timeframe) {
      ChartTimeframe.LIVE -> withLiveTip(liveSeries.takeLast(45), allowClosedGapTip = true)
      ChartTimeframe.ONE_HOUR, ChartTimeframe.FOUR_HOURS, ChartTimeframe.DAY -> {
        val baseHist = when {
          intradaySeries.isNotEmpty() -> intradaySeries
          weeklySeries.isNotEmpty() -> weeklySeries
          else -> liveSeries
        }
        val lastHistTs = baseHist.lastOrNull()?.timestampMs ?: 0L
        val newerLive = if (baseHist !== liveSeries) {
          liveSeries.filter { it.timestampMs > lastHistTs + 45_000L && it.timestampMs <= nowMs + 60_000L }
        } else {
          emptyList()
        }
        val combined = withLiveTip(baseHist + newerLive, allowClosedGapTip = baseHist === liveSeries)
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
            val targetDayKey = MarketTimeUtils.getActiveTradingSessionKey(anchorEndMs)
            val dayPts = combined.filter { MarketTimeUtils.getActiveTradingSessionKey(it.timestampMs) == targetDayKey }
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
        val tipped = withLiveTip(base, allowClosedGapTip = false)
        val anchorEndMs = tipped.lastOrNull()?.timestampMs ?: nowMs
        val latestWk = MarketTimeUtils.getWeeklySessionKey(anchorEndMs)
        val activeWeekPts = tipped.filter { MarketTimeUtils.getWeeklySessionKey(it.timestampMs) == latestWk }
        if (activeWeekPts.size >= 6) {
          activeWeekPts
        } else {
          val rolling7d = tipped.filter { it.timestampMs >= anchorEndMs - 7L * 86_400_000L }
          if (rolling7d.size >= 2) rolling7d else tipped
        }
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

    val targetDayKey = filteredPoints.lastOrNull()?.let { MarketTimeUtils.getActiveTradingSessionKey(it.timestampMs) }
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
        val targetDayFirst = targetDayKey?.let { dk ->
          filteredPoints.firstOrNull { MarketTimeUtils.getActiveTradingSessionKey(it.timestampMs) == dk }?.priceUsd
        }
        val firstIsTargetDay = targetDayKey != null &&
          filteredPoints.firstOrNull()?.let { MarketTimeUtils.getActiveTradingSessionKey(it.timestampMs) == targetDayKey } == true
        val dayOpen = when {
          intradaySeries.isNotEmpty() && firstIsTargetDay && targetDayFirst != null -> targetDayFirst
          cleanOpen != null -> cleanOpen
          targetDayFirst != null -> targetDayFirst
          else -> filteredPoints.firstOrNull()?.priceUsd
        }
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

  fun effectiveOpenOz(ms: MetalState): Double? {
    ms.openOz?.takeIf { it.isFinite() && it > 0.0 }?.let { return it }
    val curDayKey = ms.dayKey.ifBlank { null }
    if (curDayKey != null) {
      ms.intradaySeries.firstOrNull {
        it.priceUsd.isFinite() && it.priceUsd > 0.0 &&
          MarketTimeUtils.getActiveTradingSessionKey(it.timestampMs) == curDayKey
      }?.priceUsd?.let { return it }
    }
    return MarketTimeUtils.parsePositive(ms.ozInput)
  }

  fun effectiveWeeklyOpenOz(ms: MetalState): Double? {
    ms.weeklyOpenOz?.takeIf { it.isFinite() && it > 0.0 }?.let { return it }
    val wk = ms.weekKey.ifBlank {
      ms.weeklySeries.lastOrNull()?.let { MarketTimeUtils.getWeeklySessionKey(it.timestampMs) }
    }
    if (!wk.isNullOrBlank()) {
      ms.weeklySeries.firstOrNull {
        it.priceUsd.isFinite() && it.priceUsd > 0.0 &&
          MarketTimeUtils.getWeeklySessionKey(it.timestampMs) == wk
      }?.priceUsd?.let { return it }
    }
    return ms.weeklySeries.firstOrNull { it.priceUsd.isFinite() && it.priceUsd > 0.0 }?.priceUsd
      ?: effectiveOpenOz(ms)
  }

  fun effectiveWeeklyPrevCloseOz(ms: MetalState): Double? {
    val parsedManual = MarketTimeUtils.parsePositive(ms.weeklyPrevCloseOzInput)
    if (!ms.weeklyPrevCloseAuto && parsedManual != null) return parsedManual
    val wk = ms.weekKey.ifBlank {
      ms.weeklySeries.lastOrNull()?.let { MarketTimeUtils.getWeeklySessionKey(it.timestampMs) }
    }
    val priorFromSeries = if (!wk.isNullOrBlank()) {
      ms.weeklySeries.lastOrNull {
        it.priceUsd.isFinite() && it.priceUsd > 0.0 &&
          MarketTimeUtils.getWeeklySessionKey(it.timestampMs) < wk
      }?.priceUsd
    } else null
    return priorFromSeries
      ?: ms.weeklyPrevCloseOz?.takeIf { it.isFinite() && it > 0.0 }
      ?: parsedManual
  }

  private fun hasSubCentFraction(price: Double): Boolean =
    abs(price * 100.0 - round(price * 100.0)) >= 0.05

  fun computeOuncePerformance(
    metal: MetalType,
    ms: MetalState,
    fxRate: Double?,
  ): OuncePerformanceUi {
    val curOz = MarketTimeUtils.parsePositive(ms.ozInput)
    val openOz = effectiveOpenOz(ms)
    val prevCloseOz = effectivePrevCloseOz(ms)
    val weeklyOpenOz = effectiveWeeklyOpenOz(ms)
    val weeklyPrevCloseOz = effectiveWeeklyPrevCloseOz(ms)
    val validFx = fxRate?.takeIf { it.isFinite() && it > 0.0 }

    val anySubCent = metal == MetalType.SILVER && listOfNotNull(
      curOz, openOz, prevCloseOz, weeklyOpenOz, weeklyPrevCloseOz
    ).any { hasSubCentFraction(it) }
    val priceDec = if (anySubCent) 3 else 2

    val curUsdText = if (curOz != null) "$${MarketTimeUtils.formatNumber(curOz, priceDec)}" else "—"
    val curIqdText = if (curOz != null && validFx != null) {
      "${MarketTimeUtils.formatNumber(curOz * validFx, 0)} د.ع"
    } else ""

    fun formatUsd(v: Double?): String = if (v != null) "$${MarketTimeUtils.formatNumber(v, priceDec)}" else "—"
    fun formatIqd(v: Double?): String = if (v != null && validFx != null) "${MarketTimeUtils.formatNumber(v * validFx, 0)} د.ع" else ""

    fun buildComparisonSide(targetOz: Double?, refOz: Double?): OunceComparisonSideUi {
      val refUsdText = formatUsd(refOz)
      val refIqdText = formatIqd(refOz)

      if (targetOz != null && refOz != null && refOz > 0.0) {
        val diffUsd = MarketTimeUtils.roundTo(targetOz - refOz, 6)
        val diffPct = (diffUsd / refOz) * 100.0
        val thresh = metal.deltaThreshold
        val trendSign = when {
          diffUsd > thresh -> 1
          diffUsd < -thresh -> -1
          else -> 0
        }
        val diffDec = if (metal == MetalType.SILVER && (anySubCent || (abs(diffUsd) < 1.0 && abs(diffUsd) >= thresh))) 3 else 2
        val sign = if (trendSign > 0) "+" else if (trendSign < 0) "-" else ""
        val arrow = if (trendSign > 0) "▲ " else if (trendSign < 0) "▼ " else ""
        val diffUsdText = "$arrow$sign$${MarketTimeUtils.formatNumber(abs(diffUsd), diffDec)}"
        val diffPctText = "$sign${MarketTimeUtils.formatNumber(abs(diffPct), 2)}%"
        val diffIqdText = if (validFx != null) {
          val diffIqd = diffUsd * validFx
          val iqdSign = when {
            diffIqd >= 0.5 -> "+"
            diffIqd <= -0.5 -> "-"
            else -> ""
          }
          "$iqdSign${MarketTimeUtils.formatNumber(abs(diffIqd), 0)} د.ع"
        } else ""

        return OunceComparisonSideUi(
          refUsdText = refUsdText,
          refIqdText = refIqdText,
          diffUsdText = diffUsdText,
          diffPctText = diffPctText,
          diffIqdText = diffIqdText,
          trendSign = trendSign,
        )
      }

      return OunceComparisonSideUi(
        refUsdText = refUsdText,
        refIqdText = refIqdText,
      )
    }

    val wHigh = listOfNotNull(ms.weeklyHighOz, curOz).maxOrNull()
    val wLow = listOfNotNull(ms.weeklyLowOz, curOz).minOrNull()

    return OuncePerformanceUi(
      curUsdText = curUsdText,
      curIqdText = curIqdText,
      dailyOpenUsdText = formatUsd(openOz),
      dailyOpenIqdText = formatIqd(openOz),
      dailyCloseUsdText = formatUsd(prevCloseOz),
      dailyCloseIqdText = formatIqd(prevCloseOz),
      dailyOpenVsClose = buildComparisonSide(openOz, prevCloseOz),
      vsOpen = buildComparisonSide(curOz, openOz),
      vsPrevClose = buildComparisonSide(curOz, prevCloseOz),
      weeklyOpenUsdText = formatUsd(weeklyOpenOz),
      weeklyOpenIqdText = formatIqd(weeklyOpenOz),
      weeklyCloseUsdText = formatUsd(weeklyPrevCloseOz),
      weeklyCloseIqdText = formatIqd(weeklyPrevCloseOz),
      weeklyOpenVsClose = buildComparisonSide(weeklyOpenOz, weeklyPrevCloseOz),
      vsWeeklyOpen = buildComparisonSide(curOz, weeklyOpenOz),
      vsWeeklyPrevClose = buildComparisonSide(curOz, weeklyPrevCloseOz),
      weeklyHighUsdText = formatUsd(wHigh),
      weeklyLowUsdText = formatUsd(wLow),
    )
  }

  fun computeGoldSilverRatio(goldOz: Double?, silverOz: Double?): Double? {
    if (goldOz == null || silverOz == null || silverOz <= 0.0) return null
    return goldOz / silverOz
  }

  fun computeGramTable(metal: MetalType, ms: MetalState, fxRate: Double?): List<GramTableRow> {
    val validFx = fxRate?.takeIf { it.isFinite() && it > 0.0 }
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
      val valIqd = if (valUsd != null && validFx != null) valUsd * validFx else null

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

        if (valIqd != null && validFx != null) {
          val prevValIqd = prevValUsd * validFx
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
    val validFx = fxRate?.takeIf { it.isFinite() && it > 0.0 }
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
    val prevIqdText = if (prevUsd != null && validFx != null) "${MarketTimeUtils.formatNumber(prevUsd * validFx, 0)} د.ع" else ""
    val nowUsdText = if (nowUsd != null) "$${MarketTimeUtils.formatNumber(nowUsd, dec)}" else "—"
    val nowIqdText = if (nowUsd != null && validFx != null) "${MarketTimeUtils.formatNumber(nowUsd * validFx, 0)} د.ع" else ""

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
      val diffIqdText = if (validFx != null) {
        val diffIqd = diffUsd * validFx
        val iqdSign = when {
          diffIqd >= 0.5 -> "+"
          diffIqd <= -0.5 -> "-"
          else -> ""
        }
        "$iqdSign${MarketTimeUtils.formatNumber(abs(diffIqd), 0)} د.ع / غرام"
      } else ""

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

  fun computePopularKarats(
    metal: MetalType,
    ms: MetalState,
    fxRate: Double?,
  ): List<PopularKaratUi> {
    val validFx = fxRate?.takeIf { it.isFinite() && it > 0.0 }
    val curOz = MarketTimeUtils.parsePositive(ms.ozInput)
    val prevOz = effectivePrevCloseOz(ms)
    val gramBaseUsd = curOz?.div(TROY_OUNCE_GRAMS)
    val prevGramBaseUsd = prevOz?.div(TROY_OUNCE_GRAMS)
    val dec = metal.decimals
    val thresh = metal.deltaThreshold

    val featuredSpecs: List<Triple<String, String, Boolean>> = if (metal == MetalType.GOLD) {
      listOf(
        Triple("21", "الأكثر شعبية وتداولاً", true),
        Triple("24", "الذهب الخالص (سبائك)", true),
        Triple("22", "عيار 22 الخليجي", false),
        Triple("18", "مجوهرات عيار 18", false),
      )
    } else {
      listOf(
        Triple("999", "فضة خالصة (سبائك)", true),
        Triple("925", "إسترليني (الأكثر شعبية)", true),
        Triple("999.9", "فائقة النقاء 999.9", false),
        Triple("900", "مسكوكات وعملات", false),
      )
    }

    return featuredSpecs.mapNotNull { (valKey, subtitle, flagship) ->
      val grade = metal.grades.find { it.value == valKey } ?: return@mapNotNull null
      val usdPerG = gramBaseUsd?.times(grade.purity)
      val iqdPerG = if (usdPerG != null && validFx != null) usdPerG * validFx else null

      var deltaText: String? = null
      var deltaSign = 0
      if (usdPerG != null && prevGramBaseUsd != null && prevGramBaseUsd > 0.0) {
        val prevPerG = prevGramBaseUsd * grade.purity
        val dUsd = usdPerG - prevPerG
        deltaSign = when {
          dUsd > thresh -> 1
          dUsd < -thresh -> -1
          else -> 0
        }
        val sign = if (deltaSign > 0) "+" else if (deltaSign < 0) "-" else ""
        val arrow = if (deltaSign > 0) "▲ " else if (deltaSign < 0) "▼ " else ""
        val pct = (dUsd / prevPerG) * 100.0
        deltaText = "$arrow$sign$${MarketTimeUtils.formatNumber(abs(dUsd), dec)} ($sign${MarketTimeUtils.formatNumber(abs(pct), 2)}%)"
      }

      var benchLabel: String? = null
      var benchUsd: String? = null
      var benchIqd: String? = null
      if (metal == MetalType.GOLD && grade.value == "21") {
        benchLabel = "المثقال (5 غ)"
        benchUsd = usdPerG?.let { "$${MarketTimeUtils.formatNumber(it * 5.0, 2)}" } ?: "—"
        benchIqd = iqdPerG?.let { "${MarketTimeUtils.formatNumber(it * 5.0, 0)} د.ع" } ?: ""
      } else if (metal == MetalType.GOLD && grade.value == "24") {
        benchLabel = "أونصة (31.1 غ)"
        benchUsd = curOz?.let { "$${MarketTimeUtils.formatNumber(it, 2)}" } ?: "—"
        benchIqd = if (curOz != null && validFx != null) "${MarketTimeUtils.formatNumber(curOz * validFx, 0)} د.ع" else ""
      } else if (metal == MetalType.SILVER && grade.value == "999") {
        benchLabel = "100 غرام"
        benchUsd = usdPerG?.let { "$${MarketTimeUtils.formatNumber(it * 100.0, 2)}" } ?: "—"
        benchIqd = iqdPerG?.let { "${MarketTimeUtils.formatNumber(it * 100.0, 0)} د.ع" } ?: ""
      } else if (metal == MetalType.SILVER && grade.value == "925") {
        benchLabel = "10 غرام"
        benchUsd = usdPerG?.let { "$${MarketTimeUtils.formatNumber(it * 10.0, 2)}" } ?: "—"
        benchIqd = iqdPerG?.let { "${MarketTimeUtils.formatNumber(it * 10.0, 0)} د.ع" } ?: ""
      }

      PopularKaratUi(
        grade = grade,
        subtitle = subtitle,
        usdPerGramText = if (usdPerG != null) "$${MarketTimeUtils.formatNumber(usdPerG, dec)}" else "—",
        iqdPerGramText = if (iqdPerG != null) "${MarketTimeUtils.formatNumber(iqdPerG, 0)} د.ع" else "",
        deltaText = deltaText,
        deltaSign = deltaSign,
        benchmarkLabel = benchLabel,
        benchmarkUsdText = benchUsd,
        benchmarkIqdText = benchIqd,
        isFlagship = flagship,
      )
    }
  }

  fun computePiece(metal: MetalType, ms: MetalState, fxRate: Double?): PieceBreakdownUi {
    val validFx = fxRate?.takeIf { it.isFinite() && it > 0.0 }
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
    val spVal = MarketTimeUtils.parseNonNegative(ms.spreadInput)

    val hasMkInput = mkVal != null && mkVal > 0.0 && weightInGrams != null
    val hasSpreadInput = spVal != null && spVal > 0.0 && weightInGrams != null

    var mkTotUsd: Double? = 0.0
    var mkTotIqd: Double? = 0.0
    var mkMissingFx = false

    if (hasMkInput) {
      val rawMkTotal = if (ms.makingType == MakingType.PER_GRAM) mkVal * weightInGrams else mkVal
      if (ms.makingCurrency == MakingCurrency.USD) {
        mkTotUsd = rawMkTotal
        mkTotIqd = validFx?.let { rawMkTotal * it }
      } else {
        mkTotIqd = rawMkTotal
        if (validFx != null) {
          mkTotUsd = rawMkTotal / validFx
        } else {
          mkTotUsd = null
          mkMissingFx = true
        }
      }
    }

    val subUsd = if (metalUsd != null && mkTotUsd != null) (metalUsd + mkTotUsd).takeIf { it.isFinite() } else null
    val metalIqd = if (validFx != null && metalUsd != null) (metalUsd * validFx).takeIf { it.isFinite() } else null
    val subIqd = if (metalIqd != null) (metalIqd + (mkTotIqd ?: 0.0)).takeIf { it.isFinite() } else null

    var spTotUsd: Double? = 0.0
    var spTotIqd: Double? = 0.0
    var spMissingFx = false
    if (hasSpreadInput) {
      if (ms.spreadMode == SpreadMode.PERCENT) {
        if (subUsd != null) {
          spTotUsd = (subUsd * (spVal / 100.0)).takeIf { it.isFinite() }
          spTotIqd = if (validFx != null && spTotUsd != null) spTotUsd * validFx else null
        }
      } else {
        val rawSpTotal = if (ms.spreadScope == MakingType.PER_GRAM) spVal * weightInGrams else spVal
        if (ms.spreadCurrency == MakingCurrency.USD) {
          spTotUsd = rawSpTotal
          spTotIqd = validFx?.let { rawSpTotal * it }
        } else {
          spTotIqd = rawSpTotal
          if (validFx != null) {
            spTotUsd = rawSpTotal / validFx
          } else {
            spTotUsd = null
            spMissingFx = true
          }
        }
      }
    }

    val totUsd = if (subUsd != null && spTotUsd != null) (subUsd + spTotUsd).takeIf { it.isFinite() } else null
    val totIqd = if (subIqd != null && !spMissingFx) (subIqd + (spTotIqd ?: 0.0)).takeIf { it.isFinite() } else null

    // Bid (Sell-back / Buyback raw metal value minus spread)
    val bidUsd = if (metalUsd != null && spTotUsd != null) max(0.0, metalUsd - spTotUsd).takeIf { it.isFinite() } else null
    val bidIqd = if (bidUsd != null && validFx != null) (bidUsd * validFx).takeIf { it.isFinite() } else null

    val anyMissingFx = mkMissingFx || spMissingFx
    val totalLabel = buildList {
      if (hasMkInput) add("المصنعية")
      if (hasSpreadInput) add("السبريد")
    }.let { extras ->
      when {
        extras.isNotEmpty() -> "السعر الإجمالي (شامل ${extras.joinToString(" و")})"
        metalUsd != null -> "السعر الإجمالي (${metal.arabicName} خام)"
        else -> "السعر الإجمالي"
      }
    }

    val totalIqdText = when {
      validFx != null && totIqd != null -> "${MarketTimeUtils.formatNumber(totIqd, 0)} دينار عراقي"
      mkMissingFx -> "أدخل سعر الصرف لتحويل مصنعية الدينار إلى دولار"
      spMissingFx -> "أدخل سعر الصرف لتحويل سبريد الدينار إلى دولار"
      else -> ""
    }

    val eqGramsText = if (weightInGrams != null && ms.weightUnit != WeightUnit.GRAM) {
      "${MarketTimeUtils.formatNumber(weightInGrams, 3)} غ"
    } else null

    val pureGrams = weightInGrams?.times(purity)
    val pureGramsText = pureGrams?.let { "${MarketTimeUtils.formatNumber(it, 3)} غ" }
    val fineOzText = pureGrams?.let { "${MarketTimeUtils.formatNumber(it / TROY_OUNCE_GRAMS, 4)} أونصة خالصة" }
    val mithqalEqText = weightInGrams?.let { "${MarketTimeUtils.formatNumber(it / 5.0, 2)} مثقال" }

    val unitEquivalents = if (weightInGrams != null && weightInGrams > 0.0) {
      listOf(
        UnitEquivalentUi(WeightUnit.GRAM, "غرام", MarketTimeUtils.formatCleanDecimal(weightInGrams, 3)),
        UnitEquivalentUi(WeightUnit.MITHQAL, "مثقال", MarketTimeUtils.formatCleanDecimal(weightInGrams / WeightUnit.MITHQAL.factorGrams, 3)),
        UnitEquivalentUi(WeightUnit.TROY_OZ, "أونصة", MarketTimeUtils.formatCleanDecimal(weightInGrams / WeightUnit.TROY_OZ.factorGrams, 4)),
        UnitEquivalentUi(WeightUnit.TOLA, "تولة", MarketTimeUtils.formatCleanDecimal(weightInGrams / WeightUnit.TOLA.factorGrams, 3)),
        UnitEquivalentUi(WeightUnit.KILOGRAM, "كغم", MarketTimeUtils.formatCleanDecimal(weightInGrams / WeightUnit.KILOGRAM.factorGrams, 4)),
      )
    } else emptyList()

    val makingDetailText = if (hasMkInput) {
      if (mkTotUsd != null) {
        val iqdPart = if (validFx != null && mkTotIqd != null) " (${MarketTimeUtils.formatNumber(mkTotIqd, 0)} د.ع)" else ""
        "$${MarketTimeUtils.formatNumber(mkTotUsd, 2)}$iqdPart"
      } else if (mkTotIqd != null) {
        "${MarketTimeUtils.formatNumber(mkTotIqd, 0)} د.ع"
      } else null
    } else null

    val spreadDetailLabel = if (hasSpreadInput) {
      if (ms.spreadMode == SpreadMode.PERCENT) {
        "السبريد / الهامش (${MarketTimeUtils.formatNumber(spVal, 2)}%):"
      } else {
        "السبريد / الهامش (${ms.spreadScope.label}):"
      }
    } else null

    val spreadDetailText = if (hasSpreadInput) {
      if (spTotUsd != null) {
        val iqdPart = if (validFx != null && spTotIqd != null) " (${MarketTimeUtils.formatNumber(spTotIqd, 0)} د.ع)" else ""
        "$${MarketTimeUtils.formatNumber(spTotUsd, 2)}$iqdPart"
      } else if (spTotIqd != null) {
        "${MarketTimeUtils.formatNumber(spTotIqd, 0)} د.ع"
      } else null
    } else null

    val summary = if (metalUsd != null && totUsd != null && rawW != null && weightInGrams != null) {
      val gradeTxt = if (metal == MetalType.GOLD) "عيار ${grade.label}" else "نقاوة ${grade.label}"
      val wtTxt = if (ms.weightUnit == WeightUnit.GRAM) {
        "${MarketTimeUtils.formatNumber(rawW, 2)} غ"
      } else {
        "${MarketTimeUtils.formatNumber(rawW, 2)} ${ms.weightUnit.shortLabel} (${MarketTimeUtils.formatNumber(weightInGrams, 2)} غ)"
      }
      buildList {
        add("تسعيرة ${metal.arabicName} ($gradeTxt | الوزن $wtTxt)")
        add("• سعر المعدن الخام: $${MarketTimeUtils.formatNumber(metalUsd, 2)}${if (metalIqd != null) " (${MarketTimeUtils.formatNumber(metalIqd, 0)} د.ع)" else ""}")
        if (hasMkInput && mkTotUsd != null) {
          add("• المصنعية: $${MarketTimeUtils.formatNumber(mkTotUsd, 2)}${if (validFx != null && mkTotIqd != null) " (${MarketTimeUtils.formatNumber(mkTotIqd, 0)} د.ع)" else ""}")
        }
        if (hasSpreadInput && spTotUsd != null) {
          add("• السبريد (هامش السعر): $${MarketTimeUtils.formatNumber(spTotUsd, 2)}${if (validFx != null && spTotIqd != null) " (${MarketTimeUtils.formatNumber(spTotIqd, 0)} د.ع)" else ""}")
        }
        add("• سعر الشراء (Ask / الإجمالي): $${MarketTimeUtils.formatNumber(totUsd, 2)}${if (totIqd != null) " (${MarketTimeUtils.formatNumber(totIqd, 0)} د.ع)" else ""}")
        if (hasSpreadInput && bidUsd != null) {
          add("• سعر الاسترداد / البيع (Bid): $${MarketTimeUtils.formatNumber(bidUsd, 2)}${if (bidIqd != null) " (${MarketTimeUtils.formatNumber(bidIqd, 0)} د.ع)" else ""}")
        }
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
      askWithSpreadUsdText = when {
        totUsd != null -> "$${MarketTimeUtils.formatNumber(totUsd, 2)}"
        anyMissingFx -> "بحاجة لسعر الصرف"
        else -> "—"
      },
      askWithSpreadIqdText = if (totIqd != null && !anyMissingFx) "${MarketTimeUtils.formatNumber(totIqd, 0)} د.ع" else "",
      bidTotalUsdText = if (bidUsd != null) "$${MarketTimeUtils.formatNumber(bidUsd, 2)}" else "—",
      bidTotalIqdText = if (bidIqd != null) "${MarketTimeUtils.formatNumber(bidIqd, 0)} د.ع" else "",
      spreadDetailLabel = spreadDetailLabel,
      spreadDetailText = spreadDetailText,
      spreadAmountUsd = spTotUsd ?: 0.0,
      hasSpread = hasSpreadInput,
      totalLabel = totalLabel,
      totalUsdText = if (totUsd != null) MarketTimeUtils.formatNumber(totUsd, 2) else "—",
      totalIqdText = totalIqdText,
      equivalentGramsText = eqGramsText,
      pureGramsLabel = if (pureGramsText != null) metal.pureLabel else null,
      pureGramsText = pureGramsText,
      fineOzText = fineOzText,
      mithqalEqText = mithqalEqText,
      makingDetailText = makingDetailText,
      gradeLabelShort = gradeLabelShort,
      weightSummaryShort = weightSummaryShort,
      invoiceSummary = summary,
      unitEquivalents = unitEquivalents,
    )
  }

  fun computeReverseBudget(
    metal: MetalType,
    ms: MetalState,
    fxRate: Double?,
  ): com.example.model.ReverseBudgetResult {
    val validFx = fxRate?.takeIf { it.isFinite() && it > 0.0 }
    val oz = MarketTimeUtils.parsePositive(ms.ozInput) ?: return com.example.model.ReverseBudgetResult()
    val budget = MarketTimeUtils.parsePositive(ms.budgetInput) ?: return com.example.model.ReverseBudgetResult()

    val mkVal = MarketTimeUtils.parseNonNegative(ms.makingFeeInput) ?: 0.0
    val spVal = MarketTimeUtils.parseNonNegative(ms.spreadInput) ?: 0.0
    val needsFxForMaking = mkVal > 0.0 && ms.makingCurrency == MakingCurrency.IQD
    val needsFxForSpread = spVal > 0.0 && ms.spreadMode == SpreadMode.AMOUNT && ms.spreadCurrency == MakingCurrency.IQD
    if ((ms.budgetCurrency == MakingCurrency.IQD || needsFxForMaking || needsFxForSpread) && validFx == null) {
      return com.example.model.ReverseBudgetResult(needsFxWarning = true)
    }

    val budgetUsd = if (ms.budgetCurrency == MakingCurrency.USD) budget else budget / validFx!!
    val grade = metal.grades.find { it.value == ms.gradeVal }
      ?: metal.grades.find { it.value == metal.defaultGrade }
      ?: metal.grades.first()

    val rawUsdPerGram = (oz / TROY_OUNCE_GRAMS) * grade.purity
    val spreadPctMultiplier = if (spVal > 0.0 && ms.spreadMode == SpreadMode.PERCENT) 1.0 + (spVal / 100.0) else 1.0

    val mkPerGramUsd = if (mkVal > 0.0 && ms.makingType == MakingType.PER_GRAM) {
      if (ms.makingCurrency == MakingCurrency.USD) mkVal else (validFx?.let { mkVal / it } ?: 0.0)
    } else 0.0

    val mkFixedUsd = if (mkVal > 0.0 && ms.makingType == MakingType.TOTAL) {
      if (ms.makingCurrency == MakingCurrency.USD) mkVal else (validFx?.let { mkVal / it } ?: 0.0)
    } else 0.0

    val spPerGramUsd = if (spVal > 0.0 && ms.spreadMode == SpreadMode.AMOUNT && ms.spreadScope == MakingType.PER_GRAM) {
      if (ms.spreadCurrency == MakingCurrency.USD) spVal else (validFx?.let { spVal / it } ?: 0.0)
    } else 0.0

    val spFixedUsd = if (spVal > 0.0 && ms.spreadMode == SpreadMode.AMOUNT && ms.spreadScope == MakingType.TOTAL) {
      if (ms.spreadCurrency == MakingCurrency.USD) spVal else (validFx?.let { spVal / it } ?: 0.0)
    } else 0.0

    val netBeforeSpreadUsd = (budgetUsd - spFixedUsd) / spreadPctMultiplier
    val netAfterFixedUsd = netBeforeSpreadUsd - mkFixedUsd
    val effectiveUsdPerGram = rawUsdPerGram + mkPerGramUsd + (spPerGramUsd / spreadPctMultiplier)
    val grams = if (netAfterFixedUsd > 0.0 && effectiveUsdPerGram > 0.0) netAfterFixedUsd / effectiveUsdPerGram else 0.0
    val mithqals = grams / 5.0
    val ounces = grams / TROY_OUNCE_GRAMS
    val isValidResult = grams.isFinite() && grams > 0.0 && mithqals.isFinite() && ounces.isFinite()
    val budgetEqText = if (ms.budgetCurrency == MakingCurrency.IQD) {
      "يعادل $${MarketTimeUtils.formatNumber(budgetUsd, 2)}"
    } else if (validFx != null) {
      "يعادل ${MarketTimeUtils.formatNumber(budgetUsd * validFx, 0)} د.ع"
    } else null

    return com.example.model.ReverseBudgetResult(
      isValid = isValidResult,
      gramsText = "${MarketTimeUtils.formatNumber(grams, 2)} غ",
      mithqalText = "${MarketTimeUtils.formatNumber(mithqals, 2)} مثقال",
      ouncesText = "${MarketTimeUtils.formatNumber(ounces, 3)} أونصة",
      budgetUsdEquivalentText = budgetEqText,
      isBelowFixedMakingFee = budgetUsd > 0.0 && (mkFixedUsd > 0.0 || spFixedUsd > 0.0) && netAfterFixedUsd <= 0.0,
    )
  }
}
