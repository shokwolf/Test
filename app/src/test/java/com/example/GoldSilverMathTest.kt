package com.example

import com.example.domain.GoldSilverMath
import com.example.domain.MarketTimeUtils
import com.example.model.ChartTimeframe
import com.example.model.MakingCurrency
import com.example.model.MakingType
import com.example.model.MetalState
import com.example.model.MetalType
import com.example.model.PricePoint
import com.example.model.SpreadMode
import com.example.model.TROY_OUNCE_GRAMS
import com.example.model.WeeklyChartHistory
import com.example.model.WeightUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoldSilverMathTest {

  @Test
  fun parsePositive_normalizesArabicAndPersianNumerals() {
    assertEquals(2650.5, MarketTimeUtils.parsePositive("٢٦٥٠٫٥")!!, 0.0001)
    assertEquals(1671.0, MarketTimeUtils.parsePositive("١٦٧١")!!, 0.0001)
    assertEquals(31.25, MarketTimeUtils.parsePositive("۳۱٬۲۵")!!, 0.0001)
  }

  @Test
  fun computePiece_calculatesMithqalMakingFeeWithoutTaxInUsdAndIqd() {
    val fx = 1671.0
    val ozPrice = 3110.34768 // exactly $100/g for 24k
    val state = MetalState(
      ozInput = ozPrice.toString(),
      wtInput = "1",
      weightUnit = WeightUnit.MITHQAL, // 5g
      gradeVal = "21", // 21/24 = 0.875
      makingFeeInput = "16710", // 16,710 IQD per gram = $10/g
      makingType = MakingType.PER_GRAM,
      makingCurrency = MakingCurrency.IQD,
    )

    val result = GoldSilverMath.computePiece(MetalType.GOLD, state, fx)
    // Raw 21k 5g = 100 * 0.875 * 5 = $437.50
    assertEquals("$437.50", result.preUsdText)
    // Making = 5 * $10 = $50 -> post = $487.50 (no tax)
    assertEquals("$487.50", result.postUsdText)
    assertEquals("487.50", result.totalUsdText)
    assertTrue(result.invoiceSummary.contains("487.50"))
  }

  @Test
  fun recordPricePoint_rejectsAnomalousSpikeWithinTenMinutes() {
    val now = 1_700_000_000_000L
    val ms = GoldSilverMath.recordPricePoint(MetalState(), 2700.0, nowMs = now)
    assertFalse(GoldSilverMath.isPriceSane(ms, 3500.0, nowMs = now + 60_000L))
    assertTrue(GoldSilverMath.isPriceSane(ms, 2715.0, nowMs = now + 60_000L))
  }

  @Test
  fun computeGramComparison_showsPositiveDifferenceCorrectly() {
    val ms = MetalState(
      ozInput = (TROY_OUNCE_GRAMS * 100.0).toString(),
      prevCloseOzInput = (TROY_OUNCE_GRAMS * 90.0).toString(),
      prevCloseAuto = false,
      cmpGradeVal = "24",
    )
    val cmp = GoldSilverMath.computeGramComparison(MetalType.GOLD, ms, 1671.0)
    assertEquals("$90.00", cmp.prevUsdText)
    assertEquals("$100.00", cmp.nowUsdText)
    assertEquals(1, cmp.trendSign)
    assertNotNull(cmp.diffUsdText)
    assertTrue(cmp.diffUsdText.contains("+$10.00"))
  }

  @Test
  fun formatRelativeAgeArabic_formatsSecondsMinutesHoursDays() {
    val now = 1_700_000_000_000L
    assertEquals("الآن", MarketTimeUtils.formatRelativeAgeArabic(now - 5_000L, now))
    assertEquals("منذ 30 ثانية", MarketTimeUtils.formatRelativeAgeArabic(now - 30_000L, now))
    assertEquals("منذ دقيقتين", MarketTimeUtils.formatRelativeAgeArabic(now - 120_000L, now))
    assertEquals("منذ 5 دقائق", MarketTimeUtils.formatRelativeAgeArabic(now - 300_000L, now))
    assertEquals("منذ ساعة", MarketTimeUtils.formatRelativeAgeArabic(now - 3_600_000L, now))
    assertEquals("منذ يومين", MarketTimeUtils.formatRelativeAgeArabic(now - 2 * 86_400_000L, now))
  }

  @Test
  fun computeReverseBudget_calculatesWeightForIqdBudgetIncludingMaking() {
    val fx = 1671.0
    val ozPrice = 3110.34768 // $100/g 24k
    val state = MetalState(
      ozInput = ozPrice.toString(),
      gradeVal = "24", // $100/g raw
      makingFeeInput = "0",
      budgetInput = "1671000", // 1,671,000 IQD = $1000 -> 10.00 g = 2.00 mithqal
      budgetCurrency = MakingCurrency.IQD,
    )
    val res = GoldSilverMath.computeReverseBudget(MetalType.GOLD, state, fx)
    assertTrue(res.isValid)
    assertEquals("10.00 غ", res.gramsText)
    assertEquals("2.00 مثقال", res.mithqalText)
    assertEquals("يعادل $1,000.00", res.budgetUsdEquivalentText)
  }

  @Test
  fun recordPricePoint_backfillsApiOpenAndPreservesPrevClose() {
    val now = 1_700_000_000_000L
    // First tick from fallback source without open/prevClose
    var ms = GoldSilverMath.recordPricePoint(MetalState(), 2650.0, apiPrevClose = null, apiOpen = null, nowMs = now)
    assertEquals(2650.0, ms.openOz!!, 0.001)
    assertEquals("2650.00", ms.prevCloseOzInput)

    // Subsequent polls from fallback
    ms = GoldSilverMath.recordPricePoint(ms, 2652.0, apiPrevClose = null, apiOpen = null, nowMs = now + 5_000L)
    ms = GoldSilverMath.recordPricePoint(ms, 2654.0, apiPrevClose = null, apiOpen = null, nowMs = now + 10_000L)

    // Poll #4 from primary source arrives with real apiOpen & apiPrevClose
    ms = GoldSilverMath.recordPricePoint(ms, 2655.0, apiPrevClose = 2638.50, apiOpen = 2642.00, nowMs = now + 15_000L)
    assertEquals(2642.0, ms.openOz!!, 0.001)
    assertEquals(2642.0, ms.lowOz!!, 0.001)
    assertEquals(2655.0, ms.highOz!!, 0.001)
    assertEquals("2638.50", ms.prevCloseOzInput)
    assertEquals(2638.5, GoldSilverMath.effectivePrevCloseOz(ms)!!, 0.001)
  }

  @Test
  fun computePiece_calculatesSilverKilogramAndTotalMakingFee() {
    val fx = 1510.0
    val ozPrice = TROY_OUNCE_GRAMS // exactly $1.00/g pure silver
    val state = MetalState(
      ozInput = ozPrice.toString(),
      wtInput = "1",
      weightUnit = WeightUnit.KILOGRAM, // 1000g
      gradeVal = "925", // 0.925 purity -> $925.00 raw
      makingFeeInput = "75",
      makingType = MakingType.TOTAL,
      makingCurrency = MakingCurrency.USD,
    )

    val res = GoldSilverMath.computePiece(MetalType.SILVER, state, fx)
    assertEquals("$925.00", res.preUsdText)
    assertEquals("$1,000.00", res.postUsdText)
    assertEquals("1,000.00", res.totalUsdText)
    assertEquals("1,510,000 دينار عراقي", res.totalIqdText)
  }

  @Test
  fun computeGoldSilverRatio_handlesNullAndZeroSafely() {
    assertEquals(85.0, GoldSilverMath.computeGoldSilverRatio(2550.0, 30.0)!!, 0.0001)
    assertEquals(null, GoldSilverMath.computeGoldSilverRatio(2550.0, 0.0))
    assertEquals(null, GoldSilverMath.computeGoldSilverRatio(null, 30.0))
  }

  @Test
  fun tradingSession_rollsOverAt22UtcAndDetectsWeekendClosure() {
    val utcCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
    // Wednesday 21:59 UTC -> still Wednesday session
    utcCal.set(2026, java.util.Calendar.DECEMBER, 2, 21, 59, 0)
    val beforeRollover = utcCal.timeInMillis
    assertEquals("2026-12-02", MarketTimeUtils.getTradingSessionKey(beforeRollover))
    assertTrue(MarketTimeUtils.getMarketSessionInfo(beforeRollover).isOpen)

    // Wednesday 22:01 UTC -> rolled over to Thursday session (01:01 AM Baghdad)
    utcCal.set(2026, java.util.Calendar.DECEMBER, 2, 22, 1, 0)
    val afterRollover = utcCal.timeInMillis
    assertEquals("2026-12-03", MarketTimeUtils.getTradingSessionKey(afterRollover))

    // Saturday 12:00 UTC -> weekend closed
    utcCal.set(2026, java.util.Calendar.DECEMBER, 5, 12, 0, 0)
    assertFalse(MarketTimeUtils.getMarketSessionInfo(utcCal.timeInMillis).isOpen)
  }

  @Test
  fun sanitizeDecimalInput_and_formatCleanDecimal_handleEdgeCases() {
    assertEquals("٢٦٥٠٫٥", MarketTimeUtils.sanitizeDecimalInput("abc ٢٦٥٠٫٥ !"))
    assertEquals("1310", MarketTimeUtils.formatCleanDecimal(1310.0, 2))
    assertEquals("1310.25", MarketTimeUtils.formatCleanDecimal(1310.25, 2))
  }

  @Test
  fun computeReverseBudget_flagsBudgetBelowFixedMakingFee() {
    val state = MetalState(
      ozInput = "2650",
      gradeVal = "21",
      makingFeeInput = "200",
      makingType = MakingType.TOTAL,
      makingCurrency = MakingCurrency.USD,
      budgetInput = "150",
      budgetCurrency = MakingCurrency.USD,
    )
    val res = GoldSilverMath.computeReverseBudget(MetalType.GOLD, state, 1671.0)
    assertFalse(res.isValid)
    assertTrue(res.isBelowFixedMakingFee)
  }

  @Test
  fun weeklySessionKey_alignsToSunday22UtcMarketWeek() {
    val utcCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
    utcCal.clear()

    // Sunday 2026-12-06 21:59 UTC -> still belongs to week starting Monday 2026-11-30
    utcCal.set(2026, java.util.Calendar.DECEMBER, 6, 21, 59, 0)
    assertEquals("2026-11-30", MarketTimeUtils.getWeeklySessionKey(utcCal.timeInMillis))

    // Sunday 2026-12-06 22:01 UTC -> opens trading week anchored at Monday 2026-12-07
    utcCal.set(2026, java.util.Calendar.DECEMBER, 6, 22, 1, 0)
    assertEquals("2026-12-07", MarketTimeUtils.getWeeklySessionKey(utcCal.timeInMillis))

    // Wednesday 2026-12-09 12:00 UTC -> same week
    utcCal.set(2026, java.util.Calendar.DECEMBER, 9, 12, 0, 0)
    assertEquals("2026-12-07", MarketTimeUtils.getWeeklySessionKey(utcCal.timeInMillis))

    // Saturday 2026-12-12 18:00 UTC (weekend closed) -> keeps completed week 2026-12-07
    utcCal.set(2026, java.util.Calendar.DECEMBER, 12, 18, 0, 0)
    assertEquals("2026-12-07", MarketTimeUtils.getWeeklySessionKey(utcCal.timeInMillis))

    // Next Sunday 2026-12-13 22:01 UTC -> rolls into 2026-12-14
    utcCal.set(2026, java.util.Calendar.DECEMBER, 13, 22, 1, 0)
    assertEquals("2026-12-14", MarketTimeUtils.getWeeklySessionKey(utcCal.timeInMillis))
  }

  @Test
  fun recordPricePoint_persistsWeeklyPathAcrossDailyRolloverAndResetsOnNewWeek() {
    val utcCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
    utcCal.clear()

    // Monday Dec 7, 10:00 UTC
    utcCal.set(2026, java.util.Calendar.DECEMBER, 7, 10, 0, 0)
    val monMorning = utcCal.timeInMillis
    var ms = GoldSilverMath.recordPricePoint(
      MetalState(),
      price = 2650.0,
      apiPrevClose = 2640.0,
      apiOpen = 2645.0,
      nowMs = monMorning,
    )
    assertEquals("2026-12-07", ms.weekKey)
    assertEquals(2645.0, ms.weeklyOpenOz!!, 0.001)
    assertEquals(1, ms.series.size)
    assertEquals(1, ms.weeklySeries.size)

    // Same day +5 min
    ms = GoldSilverMath.recordPricePoint(
      ms,
      price = 2660.0,
      apiPrevClose = 2640.0,
      apiOpen = 2645.0,
      nowMs = monMorning + 300_000L,
    )
    assertEquals(2, ms.series.size)
    assertEquals(2, ms.weeklySeries.size)

    // Tuesday Dec 8, 10:00 UTC -> daily series resets, weekly series & open persist
    utcCal.set(2026, java.util.Calendar.DECEMBER, 8, 10, 0, 0)
    val tueMorning = utcCal.timeInMillis
    ms = GoldSilverMath.recordPricePoint(
      ms,
      price = 2675.0,
      apiPrevClose = 2660.0,
      apiOpen = 2662.0,
      nowMs = tueMorning,
    )
    assertEquals("2026-12-08", ms.dayKey)
    assertEquals("2026-12-07", ms.weekKey)
    assertEquals(1, ms.series.size)
    assertEquals(3, ms.weeklySeries.size)
    assertEquals(2645.0, ms.weeklyOpenOz!!, 0.001)

    // Next Monday Dec 14, 10:00 UTC -> new week resets weekly series & weekly open
    utcCal.set(2026, java.util.Calendar.DECEMBER, 14, 10, 0, 0)
    val nextMonMorning = utcCal.timeInMillis
    ms = GoldSilverMath.recordPricePoint(
      ms,
      price = 2690.0,
      apiPrevClose = 2675.0,
      apiOpen = 2688.0,
      nowMs = nextMonMorning,
    )
    assertEquals("2026-12-14", ms.weekKey)
    assertEquals(1, ms.weeklySeries.size)
    assertEquals(2688.0, ms.weeklyOpenOz!!, 0.001)
  }

  @Test
  fun recordPricePoint_backfillsWeeklySeriesWhenUpgradingLegacyState() {
    val utcCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
    utcCal.clear()
    utcCal.set(2026, java.util.Calendar.DECEMBER, 9, 10, 0, 0)
    val wedMorning = utcCal.timeInMillis

    val legacyState = MetalState(
      dayKey = "2026-12-09",
      openOz = 2650.0,
      highOz = 2655.0,
      lowOz = 2648.0,
      weekKey = "",
      weeklySeries = emptyList(),
      series = listOf(
        com.example.model.PricePoint(2650.0, wedMorning - 120_000L),
        com.example.model.PricePoint(2654.0, wedMorning - 60_000L),
      ),
    )

    val upgraded = GoldSilverMath.recordPricePoint(
      legacyState,
      price = 2658.0,
      nowMs = wedMorning,
    )
    assertEquals("2026-12-07", upgraded.weekKey)
    assertEquals(3, upgraded.weeklySeries.size)
    assertEquals(2650.0, upgraded.weeklyOpenOz!!, 0.001)
  }

  @Test
  fun buildWeeklyHistoryFromBars_skipsNullsEnforcesMinSpanAndBounds() {
    val startMs = 1_733_100_000_000L
    val timestamps = (0..9).map { startMs + it * 3_600_000L }
    val opens = listOf<Double?>(2612.5, 2615.0, 2620.0, 2618.0, 2625.0, 2630.0, 2628.0, 2635.0, 2640.0, 2642.0)
    val closes = listOf<Double?>(2615.0, 2620.0, null, 2625.0, 2630.0, 2628.0, 2635.0, 2640.0, 2642.0, 2648.0)

    val parsed = GoldSilverMath.buildWeeklyHistoryFromBars(
      timestampsMs = timestamps,
      closes = closes,
      opens = opens,
      metaPrevClose = 2610.0,
      minPrice = 300.0,
      maxPrice = 30000.0,
      source = "yahoo:XAUUSD=X",
      isFuturesBasis = false,
    )
    assertNotNull(parsed)
    assertEquals(10, parsed!!.points.size)
    // Null close falls back to open (2620.0)
    assertEquals(2620.0, parsed.points[2].priceUsd, 0.001)
    assertEquals(2612.5, parsed.openPriceUsd!!, 0.001)

    // Short <6h stub is rejected
    val shortTimes = (0..5).map { startMs + it * 600_000L }
    val shortCloses = listOf<Double?>(2610.0, 2611.0, 2612.0, 2613.0, 2614.0, 2615.0)
    assertEquals(
      null,
      GoldSilverMath.buildWeeklyHistoryFromBars(
        timestampsMs = shortTimes,
        closes = shortCloses,
        opens = emptyList(),
        metaPrevClose = null,
        minPrice = 300.0,
        maxPrice = 30000.0,
        source = "yahoo:XAUUSD=X",
        isFuturesBasis = false,
      ),
    )
  }

  @Test
  fun mergeWeeklyHistory_alignsFuturesBasisAndPreservesRollingHistoryAcrossWeekRollover() {
    val startMs = 1_733_100_000_000L
    val futuresPts = (0..7).map { i ->
      PricePoint(priceUsd = 2660.0 + i * 2.0, timestampMs = startMs + i * 3_600_000L)
    }
    val hist = WeeklyChartHistory(
      points = futuresPts,
      openPriceUsd = 2658.0,
      source = "yahoo:GC=F",
      isFuturesBasis = true,
    )
    // Last futures point = 2674.0, live spot = 2647.26 (-1.0% futures carry offset)
    val nowMs = startMs + 8L * 3_600_000L
    val merged = GoldSilverMath.mergeWeeklyHistory(
      ms = MetalState(ozInput = "2647.26"),
      history = hist,
      liveSpotPrice = 2647.26,
      nowMs = nowMs,
    )
    assertEquals("yahoo:GC=F", merged.weeklyHistorySource)
    assertEquals(9, merged.weeklySeries.size)
    // Tip ends cleanly on live spot instead of jumping sharply
    assertEquals(2647.26, merged.weeklySeries.last().priceUsd, 0.01)
    // Scaled weekly open stays ~1% below 2658.0 -> ~2631.42
    assertTrue(merged.weeklyOpenOz!! < 2640.0)

    // Subsequent recordPricePoint into next week keeps rolling historical curve instead of wiping
    val nextWeekMs = nowMs + 7L * 86_400_000L - 3_600_000L
    val keptRolling = GoldSilverMath.recordPricePoint(
      ms = merged,
      price = 2652.0,
      nowMs = nextWeekMs,
    )
    assertTrue(keptRolling.weeklySeries.size >= 6)
  }

  @Test
  fun mergeIntradayHistory_enrichesDayHighLowAndWindowsTo36Hours() {
    val utcCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
    utcCal.clear()
    // Wednesday 2026-12-02 18:00 UTC -> active trading day 2026-12-02
    utcCal.set(2026, java.util.Calendar.DECEMBER, 2, 18, 0, 0)
    val endMs = utcCal.timeInMillis
    val stepMs = 5L * 60_000L
    // Build 48 hours of 5m bars (577 bars) with a known dip/peak on Wednesday
    val pts = (0..576).map { i ->
      val t = endMs - (576 - i) * stepMs
      val p = 2640.0 + kotlin.math.sin(i / 6.0) * 18.0
      PricePoint(priceUsd = p, timestampMs = t)
    }
    val hist = WeeklyChartHistory(
      points = pts,
      openPriceUsd = pts.first().priceUsd,
      source = "yahoo:XAUUSD=X",
      isFuturesBasis = false,
    )

    val merged = GoldSilverMath.mergeIntradayHistory(
      ms = MetalState(ozInput = "2642.00"),
      history = hist,
      liveSpotPrice = 2642.0,
      nowMs = endMs,
    )
    assertEquals("yahoo:XAUUSD=X", merged.intradayHistorySource)
    // Trimmed strictly within 36 hours (433 bars + optional tip <= 460)
    assertTrue(merged.intradaySeries.size in 400..460)
    assertTrue((merged.highOz ?: 0.0) > 2655.0)
    assertTrue((merged.lowOz ?: 9999.0) < 2625.0)
  }

  @Test
  fun selectChartPoints_slicesOneHourFourHoursAndDayProperlyIncludingWeekends() {
    val utcCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
    utcCal.clear()
    // Friday 2026-12-04 21:55 UTC (final 5m bar before Friday 22:00 UTC close)
    utcCal.set(2026, java.util.Calendar.DECEMBER, 4, 21, 55, 0)
    val friCloseMs = utcCal.timeInMillis
    // Saturday 2026-12-05 12:00 UTC (weekend closed!)
    utcCal.set(2026, java.util.Calendar.DECEMBER, 5, 12, 0, 0)
    val satNoonMs = utcCal.timeInMillis

    val stepMs = 5L * 60_000L
    // 30 hours of 5m bars ending Friday 21:55 UTC (361 bars)
    val intraday = (0..360).map { i ->
      val t = friCloseMs - (360 - i) * stepMs
      PricePoint(priceUsd = 2630.0 + (i % 20) * 0.8, timestampMs = t)
    }

    val oneHourPts = GoldSilverMath.selectChartPoints(
      timeframe = ChartTimeframe.ONE_HOUR,
      liveSeries = emptyList(),
      intradaySeries = intraday,
      weeklySeries = emptyList(),
      currentPrice = 2635.0,
      fallbackOpenPrice = 2630.0,
      nowMs = satNoonMs,
    )
    assertEquals(13, oneHourPts.size)
    assertEquals(friCloseMs, oneHourPts.last().timestampMs)
    assertEquals(3_600_000L, oneHourPts.last().timestampMs - oneHourPts.first().timestampMs)

    val fourHourPts = GoldSilverMath.selectChartPoints(
      timeframe = ChartTimeframe.FOUR_HOURS,
      liveSeries = emptyList(),
      intradaySeries = intraday,
      weeklySeries = emptyList(),
      currentPrice = 2635.0,
      fallbackOpenPrice = 2630.0,
      nowMs = satNoonMs,
    )
    assertEquals(49, fourHourPts.size)
    assertEquals(4L * 3_600_000L, fourHourPts.last().timestampMs - fourHourPts.first().timestampMs)

    val dayPts = GoldSilverMath.selectChartPoints(
      timeframe = ChartTimeframe.DAY,
      liveSeries = emptyList(),
      intradaySeries = intraday,
      weeklySeries = emptyList(),
      currentPrice = 2635.0,
      fallbackOpenPrice = 2630.0,
      nowMs = satNoonMs,
    )
    // Friday trading session runs Thu 22:00 UTC -> Fri 21:55 UTC = 288 bars (5m)
    assertEquals(288, dayPts.size)
    assertEquals("2026-12-04", MarketTimeUtils.getTradingSessionKey(dayPts.first().timestampMs))
    assertEquals("2026-12-04", MarketTimeUtils.getTradingSessionKey(dayPts.last().timestampMs))
  }

  @Test
  fun mergeIntradayHistory_fixesMiddayOpenAndSeparatesPriorDayClose() {
    val utcCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
    utcCal.clear()
    // Prior session end: Tuesday 2026-12-01 21:55 UTC
    utcCal.set(2026, java.util.Calendar.DECEMBER, 1, 21, 55, 0)
    val priorCloseMs = utcCal.timeInMillis
    // Wednesday session open: Tuesday 2026-12-01 22:00 UTC -> session key 2026-12-02
    val dayOpenMs = priorCloseMs + 5L * 60_000L
    // App opened mid-day Wednesday at 10:00 UTC after multiple fallback polls
    utcCal.set(2026, java.util.Calendar.DECEMBER, 2, 10, 0, 0)
    val middayMs = utcCal.timeInMillis

    var ms = MetalState()
    for (i in 0..3) {
      ms = GoldSilverMath.recordPricePoint(
        ms = ms,
        price = 2665.0 + i * 0.5,
        apiPrevClose = null,
        apiOpen = null,
        nowMs = middayMs + i * 5_000L,
      )
    }
    // Before history arrives, both open and prevClose collapsed onto 2665.0
    assertEquals(2665.0, ms.openOz!!, 0.001)
    assertEquals("2665.00", ms.prevCloseOzInput)

    val stepMs = 5L * 60_000L
    val bars = mutableListOf<PricePoint>()
    // 12 bars from prior session ending at 2634.75
    for (i in 11 downTo 0) {
      bars.add(PricePoint(priceUsd = 2630.0 + (11 - i) * 0.43 + if (i == 0) 0.02 else 0.0, timestampMs = priorCloseMs - i * stepMs))
    }
    // Force exact prior close bar at priorCloseMs
    bars[bars.lastIndex] = PricePoint(2634.75, priorCloseMs)
    // Wednesday session opening at 2642.50
    for (i in 0..143) {
      val price = if (i == 0) 2642.50 else 2644.0 + (i % 10) * 1.5
      bars.add(PricePoint(priceUsd = price, timestampMs = dayOpenMs + i * stepMs))
    }

    val merged = GoldSilverMath.mergeIntradayHistory(
      ms = ms,
      history = WeeklyChartHistory(
        points = bars,
        openPriceUsd = bars.first().priceUsd,
        source = "yahoo:XAUUSD=X",
        isFuturesBasis = false,
      ),
      liveSpotPrice = 2666.5,
      nowMs = middayMs + 20_000L,
    )

    // Mid-day guessed open (2665.0) is corrected to real 22:00 UTC day open (2642.50)
    assertEquals(2642.50, merged.openOz!!, 0.01)
    // Copied prevClose ("2665.00") is replaced with prior trading day's close (2634.75)
    assertEquals("2634.75", merged.prevCloseOzInput)
    assertEquals(2634.75, GoldSilverMath.effectivePrevCloseOz(merged)!!, 0.01)
  }

  @Test
  fun resolveChartBaselines_returnsDistinctOpenAndCloseAcrossAllTimeframes() {
    val utcCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
    utcCal.clear()
    utcCal.set(2026, java.util.Calendar.DECEMBER, 4, 21, 55, 0)
    val friEndMs = utcCal.timeInMillis

    val step5m = 5L * 60_000L
    // Thursday 2026-12-03 prior close at 2628.40, Friday 2026-12-04 open at 2641.20
    val intraday = (0..320).map { i ->
      val t = friEndMs - (320 - i) * step5m
      val p = when {
        MarketTimeUtils.getTradingSessionKey(t) < "2026-12-04" -> 2628.40
        t == friEndMs - 287 * step5m -> 2641.20
        else -> 2645.0 + (i % 15) * 0.6
      }
      PricePoint(priceUsd = p, timestampMs = t)
    }

    val weeklyStartMs = friEndMs - 4L * 86_400_000L
    val weeklyPts = (0..96).map { i ->
      PricePoint(priceUsd = 2615.0 + i * 0.4, timestampMs = weeklyStartMs + i * 3_600_000L)
    }
    val weeklyHist = GoldSilverMath.buildWeeklyHistoryFromBars(
      timestampsMs = weeklyPts.map { it.timestampMs },
      closes = weeklyPts.map { it.priceUsd },
      opens = weeklyPts.mapIndexed { idx, pt -> if (idx == 0) 2612.0 else pt.priceUsd },
      metaPrevClose = 2598.60,
      minPrice = 300.0,
      maxPrice = 30000.0,
      source = "yahoo:XAUUSD=X",
      isFuturesBasis = false,
    )!!
    assertEquals(2612.0, weeklyHist.openPriceUsd!!, 0.001)
    assertEquals(2598.60, weeklyHist.prevClosePriceUsd!!, 0.001)

    val dayPts = GoldSilverMath.selectChartPoints(
      timeframe = ChartTimeframe.DAY,
      liveSeries = emptyList(),
      intradaySeries = intraday,
      weeklySeries = weeklyPts,
      currentPrice = 2652.0,
      fallbackOpenPrice = 2641.20,
      nowMs = friEndMs,
    )
    val dayBaselines = GoldSilverMath.resolveChartBaselines(
      timeframe = ChartTimeframe.DAY,
      filteredPoints = dayPts,
      intradaySeries = intraday,
      weeklySeries = weeklyPts,
      openPrice = 2641.20,
      weeklyOpenPrice = 2612.0,
      weeklyPrevClosePrice = 2598.60,
      prevClosePrice = 2628.40,
      prevCloseAuto = true,
    )
    assertEquals(2641.20, dayBaselines.sessionOpen!!, 0.01)
    assertEquals(2628.40, dayBaselines.sessionClose!!, 0.01)

    val oneHourPts = GoldSilverMath.selectChartPoints(
      timeframe = ChartTimeframe.ONE_HOUR,
      liveSeries = emptyList(),
      intradaySeries = intraday,
      weeklySeries = weeklyPts,
      currentPrice = 2652.0,
      fallbackOpenPrice = 2641.20,
      nowMs = friEndMs,
    )
    val oneHourBaselines = GoldSilverMath.resolveChartBaselines(
      timeframe = ChartTimeframe.ONE_HOUR,
      filteredPoints = oneHourPts,
      intradaySeries = intraday,
      weeklySeries = weeklyPts,
      openPrice = 2641.20,
      weeklyOpenPrice = 2612.0,
      weeklyPrevClosePrice = 2598.60,
      prevClosePrice = 2628.40,
      prevCloseAuto = true,
    )
    assertEquals(oneHourPts.first().priceUsd, oneHourBaselines.sessionOpen!!, 0.001)
    assertEquals(2628.40, oneHourBaselines.sessionClose!!, 0.01)

    val weekBaselines = GoldSilverMath.resolveChartBaselines(
      timeframe = ChartTimeframe.WEEK,
      filteredPoints = weeklyPts,
      intradaySeries = intraday,
      weeklySeries = weeklyPts,
      openPrice = 2641.20,
      weeklyOpenPrice = 2612.0,
      weeklyPrevClosePrice = 2598.60,
      prevClosePrice = 2628.40,
      prevCloseAuto = true,
    )
    assertEquals(2612.0, weekBaselines.sessionOpen!!, 0.01)
    assertEquals(2598.60, weekBaselines.sessionClose!!, 0.01)
  }

  @Test
  fun computeReverseBudget_requiresFxWhenMakingFeeIsInIqd() {
    val state = MetalState(
      ozInput = "2650",
      gradeVal = "21",
      makingFeeInput = "15000",
      makingType = MakingType.PER_GRAM,
      makingCurrency = MakingCurrency.IQD,
      budgetInput = "500",
      budgetCurrency = MakingCurrency.USD,
    )
    val res = GoldSilverMath.computeReverseBudget(MetalType.GOLD, state, fxRate = null)
    assertTrue(res.needsFxWarning)
    assertFalse(res.isValid)
  }

  @Test
  fun mergeIntradayHistory_resetsStalePriorDayHighLowOnSessionRollover() {
    val utcCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
    utcCal.clear()
    utcCal.set(2026, java.util.Calendar.DECEMBER, 2, 21, 55, 0)
    val priorCloseMs = utcCal.timeInMillis
    val newDayOpenMs = priorCloseMs + 5L * 60_000L
    utcCal.set(2026, java.util.Calendar.DECEMBER, 3, 9, 0, 0)
    val morningMs = utcCal.timeInMillis

    val staleState = MetalState(
      ozInput = "2640.00",
      dayKey = "2026-12-02",
      openOz = 2600.0,
      highOz = 2999.0, // stale spike from yesterday must NOT leak into new day!
      lowOz = 2100.0,
      prevCloseOzInput = "2590.00",
      prevCloseAuto = true,
    )

    val stepMs = 5L * 60_000L
    val bars = listOf(
      PricePoint(2635.0, priorCloseMs - 2 * stepMs),
      PricePoint(2638.0, priorCloseMs - stepMs),
      PricePoint(2640.5, priorCloseMs),
      PricePoint(2641.0, newDayOpenMs),
      PricePoint(2645.0, newDayOpenMs + stepMs),
      PricePoint(2643.0, newDayOpenMs + 2 * stepMs),
      PricePoint(2647.0, newDayOpenMs + 3 * stepMs),
    )

    val merged = GoldSilverMath.mergeIntradayHistory(
      ms = staleState,
      history = WeeklyChartHistory(
        points = bars,
        openPriceUsd = bars.first().priceUsd,
        source = "yahoo:XAUUSD=X",
        isFuturesBasis = false,
      ),
      liveSpotPrice = 2647.0,
      nowMs = morningMs,
    )

    assertEquals("2026-12-03", merged.dayKey)
    assertEquals(2641.0, merged.openOz!!, 0.01)
    assertEquals(2647.0, merged.highOz!!, 0.01)
    assertEquals(2641.0, merged.lowOz!!, 0.01)
    assertEquals("2640.50", merged.prevCloseOzInput)
  }

  @Test
  fun mergeIntradayHistory_preservesFridayCloseAcrossWeekendIntoMondayAndSilverDecimals() {
    val utcCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
    utcCal.clear()
    // Friday 2026-12-04 21:55 UTC (market close before 48h weekend)
    utcCal.set(2026, java.util.Calendar.DECEMBER, 4, 21, 55, 0)
    val friCloseMs = utcCal.timeInMillis
    // Monday 2026-12-07 06:00 UTC (>56 hours later!)
    utcCal.set(2026, java.util.Calendar.DECEMBER, 7, 6, 0, 0)
    val monMorningMs = utcCal.timeInMillis
    val monOpenMs = friCloseMs + 48L * 3_600_000L + 5L * 60_000L // Sunday 22:00 UTC

    val stepMs = 5L * 60_000L
    val bars = mutableListOf<PricePoint>()
    for (i in 10 downTo 1) {
      bars.add(PricePoint(31.100 + (10 - i) * 0.012, friCloseMs - i * stepMs))
    }
    bars.add(PricePoint(31.235, friCloseMs))
    for (i in 0..96) {
      val price = if (i == 0) 31.310 else 31.320 + (i % 8) * 0.004
      bars.add(PricePoint(price, monOpenMs + i * stepMs))
    }

    val merged = GoldSilverMath.mergeIntradayHistory(
      ms = MetalState(ozInput = "31.34", prevCloseAuto = true),
      history = WeeklyChartHistory(
        points = bars,
        openPriceUsd = bars.first().priceUsd,
        source = "yahoo:XAGUSD=X",
        isFuturesBasis = false,
      ),
      liveSpotPrice = 31.345,
      nowMs = monMorningMs,
    )

    assertEquals("2026-12-07", merged.dayKey)
    assertEquals(31.310, merged.openOz!!, 0.001)
    assertTrue(merged.intradaySeries.any { kotlin.math.abs(it.priceUsd - 31.235) < 0.0005 })
    assertEquals("31.235", merged.prevCloseOzInput)
    assertEquals(31.235, GoldSilverMath.effectivePrevCloseOz(merged)!!, 0.001)
  }

  @Test
  fun computePiece_allWeightUnitsCalculateExactUsdAndIqd() {
    val fx = 1600.0
    val ozPrice = TROY_OUNCE_GRAMS * 100.0 // $100.00 per pure gram

    // 1. GRAM (10g pure) -> $1,000.00 / 1,600,000 IQD
    val gramRes = GoldSilverMath.computePiece(
      MetalType.GOLD,
      MetalState(ozInput = ozPrice.toString(), wtInput = "10", weightUnit = WeightUnit.GRAM, gradeVal = "24"),
      fx,
    )
    assertEquals("1,000.00", gramRes.totalUsdText)
    assertEquals("1,600,000 دينار عراقي", gramRes.totalIqdText)

    // 2. TROY_OZ (2 oz 24k) -> $6,220.70 / 9,953,113 IQD
    val ozRes = GoldSilverMath.computePiece(
      MetalType.GOLD,
      MetalState(ozInput = ozPrice.toString(), wtInput = "2", weightUnit = WeightUnit.TROY_OZ, gradeVal = "24"),
      fx,
    )
    assertEquals("6,220.70", ozRes.totalUsdText)
    assertEquals("9,953,113 دينار عراقي", ozRes.totalIqdText)

    // 3. MITHQAL (1 mithqal = 5g 24k) -> $500.00 / 800,000 IQD
    val mithqalRes = GoldSilverMath.computePiece(
      MetalType.GOLD,
      MetalState(ozInput = ozPrice.toString(), wtInput = "1", weightUnit = WeightUnit.MITHQAL, gradeVal = "24"),
      fx,
    )
    assertEquals("500.00", mithqalRes.totalUsdText)
    assertEquals("800,000 دينار عراقي", mithqalRes.totalIqdText)

    // 4. TOLA (1 tola = 11.6638038g 24k) -> $1,166.38 / 1,866,209 IQD
    val tolaRes = GoldSilverMath.computePiece(
      MetalType.GOLD,
      MetalState(ozInput = ozPrice.toString(), wtInput = "1", weightUnit = WeightUnit.TOLA, gradeVal = "24"),
      fx,
    )
    assertEquals("1,166.38", tolaRes.totalUsdText)
    assertEquals("1,866,209 دينار عراقي", tolaRes.totalIqdText)

    // 5. KILOGRAM (0.5 kg = 500g 24k) -> $50,000.00 / 80,000,000 IQD
    val kgRes = GoldSilverMath.computePiece(
      MetalType.GOLD,
      MetalState(ozInput = ozPrice.toString(), wtInput = "0.5", weightUnit = WeightUnit.KILOGRAM, gradeVal = "24"),
      fx,
    )
    assertEquals("50,000.00", kgRes.totalUsdText)
    assertEquals("80,000,000 دينار عراقي", kgRes.totalIqdText)
  }

  @Test
  fun computeOuncePerformance_calculatesOpenAndPrevCloseDiffsInUsdAndIqd() {
    val fx = 1671.0
    val goldState = MetalState(
      ozInput = "2660.00",
      openOz = 2640.00,
      prevCloseOzInput = "2650.00",
      prevCloseAuto = false,
    )
    val goldPerf = GoldSilverMath.computeOuncePerformance(MetalType.GOLD, goldState, fx)
    assertEquals("$2,660.00", goldPerf.curUsdText)
    assertEquals("4,444,860 د.ع", goldPerf.curIqdText)
    assertEquals(1, goldPerf.vsOpen.trendSign)
    assertEquals("▲ +$20.00", goldPerf.vsOpen.diffUsdText)
    assertEquals("+33,420 د.ع", goldPerf.vsOpen.diffIqdText)
    assertEquals("$2,640.00", goldPerf.vsOpen.refUsdText)
    assertEquals(1, goldPerf.vsPrevClose.trendSign)
    assertEquals("▲ +$10.00", goldPerf.vsPrevClose.diffUsdText)
    assertEquals("+16,710 د.ع", goldPerf.vsPrevClose.diffIqdText)

    // Silver sub-cent mixed directions: down vs open, up vs prevClose
    val silverState = MetalState(
      ozInput = "31.425",
      openOz = 31.500,
      prevCloseOzInput = "31.200",
      prevCloseAuto = false,
    )
    val silverPerf = GoldSilverMath.computeOuncePerformance(MetalType.SILVER, silverState, 1500.0)
    assertEquals("$31.425", silverPerf.curUsdText)
    assertEquals(-1, silverPerf.vsOpen.trendSign)
    assertEquals("▼ -$0.075", silverPerf.vsOpen.diffUsdText)
    assertEquals("-112 د.ع", silverPerf.vsOpen.diffIqdText)
    assertEquals(1, silverPerf.vsPrevClose.trendSign)
    assertEquals("▲ +$0.225", silverPerf.vsPrevClose.diffUsdText)
    assertEquals("+338 د.ع", silverPerf.vsPrevClose.diffIqdText)

    // Invalid fxRate (0.0) is safely ignored without division/Infinity issues
    val noFxPerf = GoldSilverMath.computeOuncePerformance(MetalType.GOLD, goldState, 0.0)
    assertEquals("", noFxPerf.curIqdText)
    assertEquals("", noFxPerf.vsOpen.diffIqdText)
  }

  @Test
  fun computeGramTable_and_reverseBudget_handleSpreadAndMakingFees() {
    val fx = 1600.0
    val ozPrice = TROY_OUNCE_GRAMS * 100.0 // $100/g 24k
    val ms = MetalState(
      ozInput = ozPrice.toString(),
      prevCloseOzInput = (TROY_OUNCE_GRAMS * 90.0).toString(),
      prevCloseAuto = false,
      gradeVal = "21", // $87.50/g raw
      makingFeeInput = "8000", // 5.00 USD/g
      makingType = MakingType.PER_GRAM,
      makingCurrency = MakingCurrency.IQD,
      budgetInput = "925", // $925 budget / ($87.50 + $5.00 = $92.50/g) = 10.00 g
      budgetCurrency = MakingCurrency.USD,
    )

    val rows = GoldSilverMath.computeGramTable(MetalType.GOLD, ms, fx)
    val k21 = rows.first { it.grade.value == "21" }
    assertEquals("87.50", k21.usdPerGramText)
    assertEquals("140,000", k21.iqdPerGramText)
    assertEquals("+$8.75", k21.usdDeltaText)
    assertEquals("+14,000", k21.iqdDeltaText)

    val rev = GoldSilverMath.computeReverseBudget(MetalType.GOLD, ms, fx)
    assertTrue(rev.isValid)
    assertEquals("10.00 غ", rev.gramsText)
    assertEquals("2.00 مثقال", rev.mithqalText)
    assertEquals("يعادل 1,480,000 د.ع", rev.budgetUsdEquivalentText)
  }

  @Test
  fun recordPricePoint_preservesSilverThreeDecimalsAcrossLiveIntradayAndWeeklySeries() {
    val utcCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
    utcCal.clear()
    utcCal.set(2026, java.util.Calendar.DECEMBER, 8, 12, 0, 0)
    val t0 = utcCal.timeInMillis

    var ms = GoldSilverMath.recordPricePoint(MetalState(), price = 31.234, apiPrevClose = 31.125, nowMs = t0)
    assertEquals("31.125", ms.prevCloseOzInput)
    assertEquals(31.234, ms.series.last().priceUsd, 0.0001)
    assertEquals(31.234, ms.intradaySeries.last().priceUsd, 0.0001)
    assertEquals(31.234, ms.weeklySeries.last().priceUsd, 0.0001)

    // Small 0.002 Silver tick >60s later is preserved with 3 decimals across all three series
    ms = GoldSilverMath.recordPricePoint(ms, price = 31.236, nowMs = t0 + 65_000L)
    assertEquals(2, ms.series.size)
    assertEquals(31.236, ms.series.last().priceUsd, 0.0001)
    assertEquals(2, ms.intradaySeries.size)
    assertEquals(31.236, ms.intradaySeries.last().priceUsd, 0.0001)
    assertEquals(2, ms.weeklySeries.size)
    assertEquals(31.236, ms.weeklySeries.last().priceUsd, 0.0001)
  }

  @Test
  fun marketTimeUtils_handlesZeroDecimalsAndLargeExponentsWithoutLongSaturation() {
    assertEquals("1500", MarketTimeUtils.formatCleanDecimal(1500.0, 0))
    val huge = MarketTimeUtils.formatCleanDecimal(1e20, 2)
    assertFalse(huge.contains(Long.MAX_VALUE.toString()))
    assertEquals("—", MarketTimeUtils.formatNumber(Double.NaN, 2))
    assertEquals("—", MarketTimeUtils.formatNumber(Double.POSITIVE_INFINITY, 2))
  }

  @Test
  fun computePiece_hidesTotalAndAskWhenIqdMakingFeeLacksFxRate() {
    val ms = MetalState(
      ozInput = "2650.00",
      wtInput = "10",
      gradeVal = "21",
      makingFeeInput = "15000",
      makingType = MakingType.PER_GRAM,
      makingCurrency = MakingCurrency.IQD,
    )
    val res = GoldSilverMath.computePiece(MetalType.GOLD, ms, fxRate = null)
    assertEquals("بحاجة لسعر الصرف", res.postUsdText)
    assertEquals("بحاجة لسعر الصرف", res.askWithSpreadUsdText)
    assertEquals("—", res.totalUsdText)
  }

  @Test
  fun resolveChartBaselines_dayRollingFallbackUsesTodayOpenInsteadOfYesterday() {
    val utcCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
    utcCal.clear()
    // Yesterday 2026-12-07 15:00 UTC
    utcCal.set(2026, java.util.Calendar.DECEMBER, 7, 15, 0, 0)
    val yesterdayMs = utcCal.timeInMillis
    // Early in new session 2026-12-08 (2026-12-07 22:10 UTC) with only 2 bars today
    utcCal.set(2026, java.util.Calendar.DECEMBER, 7, 22, 10, 0)
    val todayOpenMs = utcCal.timeInMillis

    val intraday = listOf(
      PricePoint(2610.0, yesterdayMs),
      PricePoint(2615.0, yesterdayMs + 3_600_000L),
      PricePoint(2620.0, yesterdayMs + 6L * 3_600_000L),
      PricePoint(2632.0, todayOpenMs),
      PricePoint(2634.0, todayOpenMs + 300_000L),
    )

    val dayPts = GoldSilverMath.selectChartPoints(
      timeframe = ChartTimeframe.DAY,
      liveSeries = emptyList(),
      intradaySeries = intraday,
      weeklySeries = emptyList(),
      currentPrice = 2634.0,
      fallbackOpenPrice = 2632.0,
      nowMs = todayOpenMs + 300_000L,
    )
    val baselines = GoldSilverMath.resolveChartBaselines(
      timeframe = ChartTimeframe.DAY,
      filteredPoints = dayPts,
      intradaySeries = intraday,
      weeklySeries = emptyList(),
      openPrice = 2632.0,
      weeklyOpenPrice = null,
      weeklyPrevClosePrice = null,
      prevClosePrice = 2620.0,
      prevCloseAuto = true,
    )
    assertEquals(2632.0, baselines.sessionOpen!!, 0.01)
    assertEquals(2620.0, baselines.sessionClose!!, 0.01)
  }

  @Test
  fun computeOuncePerformance_calculatesDailyAndWeeklyOpenCloseGapsAndLiveComparisons() {
    val fx = 1600.0
    val state = MetalState(
      ozInput = "2700.00",
      openOz = 2680.00,
      prevCloseOzInput = "2660.00",
      prevCloseAuto = false,
      weeklyOpenOz = 2640.00,
      weeklyPrevCloseOz = 2620.00,
      weeklyHighOz = 2715.00,
      weeklyLowOz = 2635.00,
    )
    val perf = GoldSilverMath.computeOuncePerformance(MetalType.GOLD, state, fx)

    // Daily Open vs Daily Close: 2680 - 2660 = +$20.00 (+32,000 IQD)
    assertEquals("$2,680.00", perf.dailyOpenUsdText)
    assertEquals("$2,660.00", perf.dailyCloseUsdText)
    assertEquals(1, perf.dailyOpenVsClose.trendSign)
    assertEquals("▲ +$20.00", perf.dailyOpenVsClose.diffUsdText)
    assertEquals("+32,000 د.ع", perf.dailyOpenVsClose.diffIqdText)

    // Weekly Open vs Weekly Close: 2640 - 2620 = +$20.00 (+32,000 IQD)
    assertEquals("$2,640.00", perf.weeklyOpenUsdText)
    assertEquals("$2,620.00", perf.weeklyCloseUsdText)
    assertEquals(1, perf.weeklyOpenVsClose.trendSign)
    assertEquals("▲ +$20.00", perf.weeklyOpenVsClose.diffUsdText)

    // Live vs Weekly Open (2700 - 2640 = +$60) & Live vs Weekly Close (2700 - 2620 = +$80)
    assertEquals("▲ +$60.00", perf.vsWeeklyOpen.diffUsdText)
    assertEquals("+96,000 د.ع", perf.vsWeeklyOpen.diffIqdText)
    assertEquals("▲ +$80.00", perf.vsWeeklyPrevClose.diffUsdText)
    assertEquals("+128,000 د.ع", perf.vsWeeklyPrevClose.diffIqdText)
    assertEquals("$2,715.00", perf.weeklyHighUsdText)
    assertEquals("$2,635.00", perf.weeklyLowUsdText)

    // Manual override for weekly previous close takes precedence
    val overridden = state.copy(weeklyPrevCloseOzInput = "2710.00", weeklyPrevCloseAuto = false)
    val perfOverridden = GoldSilverMath.computeOuncePerformance(MetalType.GOLD, overridden, fx)
    assertEquals("$2,710.00", perfOverridden.weeklyCloseUsdText)
    assertEquals(-1, perfOverridden.vsWeeklyPrevClose.trendSign)
    assertEquals("▼ -$10.00", perfOverridden.vsWeeklyPrevClose.diffUsdText)
  }

  @Test
  fun computePiece_handlesPercentAndFixedAmountSpreadWithAskAndBid() {
    val fx = 1600.0
    val ozPrice = TROY_OUNCE_GRAMS * 100.0 // $100/g 24K

    // Case 1: Spread 2% + Making $10/g on 10g 24K ($1,000 raw metal)
    val percentState = MetalState(
      ozInput = ozPrice.toString(),
      wtInput = "10",
      weightUnit = WeightUnit.GRAM,
      gradeVal = "24",
      makingFeeInput = "10",
      makingType = MakingType.PER_GRAM,
      makingCurrency = MakingCurrency.USD,
      spreadInput = "2",
      spreadMode = SpreadMode.PERCENT,
    )
    val pctRes = GoldSilverMath.computePiece(MetalType.GOLD, percentState, fx)
    // Metal = $1000, Making = $100 -> SubBase = $1100
    // Spread 2% of $1100 = $22 -> Ask Total = $1122
    // Bid = max(0, Metal $1000 - Spread $22) = $978.00
    assertTrue(pctRes.hasSpread)
    assertEquals("$1,000.00", pctRes.preUsdText)
    assertEquals("$1,100.00", pctRes.postUsdText)
    assertEquals("$1,122.00", pctRes.askWithSpreadUsdText)
    assertEquals("1,122.00", pctRes.totalUsdText)
    assertEquals("$978.00", pctRes.bidTotalUsdText)
    assertEquals("2.00 مثقال", pctRes.mithqalEqText)
    assertTrue(pctRes.fineOzText!!.contains("0.3215"))

    // Case 2: Fixed IQD Spread (8,000 IQD/g = $5/g) on 10g 24K ($1,000 raw, $0 making)
    val fixedIqdState = MetalState(
      ozInput = ozPrice.toString(),
      wtInput = "10",
      weightUnit = WeightUnit.GRAM,
      gradeVal = "24",
      makingFeeInput = "0",
      spreadInput = "8000",
      spreadMode = SpreadMode.AMOUNT,
      spreadScope = MakingType.PER_GRAM,
      spreadCurrency = MakingCurrency.IQD,
    )
    val fixedRes = GoldSilverMath.computePiece(MetalType.GOLD, fixedIqdState, fx)
    // Spread = 10 * $5 = $50 -> Ask Total = $1050
    // Bid = $1000 - $50 = $950.00
    assertEquals("$1,050.00", fixedRes.askWithSpreadUsdText)
    assertEquals("1,050.00", fixedRes.totalUsdText)
    assertEquals("$950.00", fixedRes.bidTotalUsdText)
  }

  @Test
  fun computeReverseBudget_invertsPercentAndFixedSpreadWithMakingExactly() {
    val fx = 1600.0
    val ozPrice = TROY_OUNCE_GRAMS * 100.0 // $100/g 24K
    // Forward math verification:
    // Weight = 10g 24K -> Metal = $1,000.00
    // Making = $10/g -> +$100 -> $1,100.00
    // Spread = 2% -> +$22 -> Budget = $1,122.00 USD
    val revState = MetalState(
      ozInput = ozPrice.toString(),
      gradeVal = "24",
      makingFeeInput = "10",
      makingType = MakingType.PER_GRAM,
      makingCurrency = MakingCurrency.USD,
      spreadInput = "2",
      spreadMode = SpreadMode.PERCENT,
      budgetInput = "1122.00",
      budgetCurrency = MakingCurrency.USD,
    )
    val rev = GoldSilverMath.computeReverseBudget(MetalType.GOLD, revState, fx)
    assertTrue(rev.isValid)
    assertEquals("10.00 غ", rev.gramsText)
    assertEquals("2.00 مثقال", rev.mithqalText)
  }

  @Test
  fun metalTypeGrades_areStrictlyLimitedToFiveApprovedGoldAndSilverPurities() {
    assertEquals(listOf("24", "22", "21", "18", "9"), MetalType.GOLD.grades.map { it.value })
    assertEquals(listOf("999.9", "999", "925", "900", "800"), MetalType.SILVER.grades.map { it.value })
    assertEquals("21", MetalType.GOLD.defaultGrade)
    assertEquals("925", MetalType.SILVER.defaultGrade)
  }

  @Test
  fun computePopularKarats_highlightsGold21And24AndSilver999And925First() {
    val fx = 1600.0
    val goldState = MetalState(ozInput = (TROY_OUNCE_GRAMS * 100.0).toString()) // $100/g 24K
    val popularGold = GoldSilverMath.computePopularKarats(MetalType.GOLD, goldState, fx)
    assertEquals(listOf("21", "24", "22", "18"), popularGold.map { it.grade.value })
    assertTrue(popularGold[0].isFlagship)
    assertEquals("$87.50", popularGold[0].usdPerGramText)
    assertEquals("المثقال (5 غ)", popularGold[0].benchmarkLabel)
    assertEquals("$437.50", popularGold[0].benchmarkUsdText)
    assertEquals("أونصة (31.1 غ)", popularGold[1].benchmarkLabel)

    val silverState = MetalState(ozInput = TROY_OUNCE_GRAMS.toString()) // $1/g pure silver
    val popularSilver = GoldSilverMath.computePopularKarats(MetalType.SILVER, silverState, fx)
    assertEquals(listOf("999", "925", "999.9", "900"), popularSilver.map { it.grade.value })
    assertEquals("100 غرام", popularSilver[0].benchmarkLabel)
    assertEquals("$99.90", popularSilver[0].benchmarkUsdText)
    assertEquals("10 غرام", popularSilver[1].benchmarkLabel)
    assertEquals("$9.25", popularSilver[1].benchmarkUsdText)
  }

  @Test
  fun computePiece_populatesSimultaneousFiveUnitEquivalents() {
    val state = MetalState(
      ozInput = "2650.00",
      wtInput = "2",
      weightUnit = WeightUnit.MITHQAL, // 10 grams
      gradeVal = "21",
    )
    val res = GoldSilverMath.computePiece(MetalType.GOLD, state, 1600.0)
    assertEquals(5, res.unitEquivalents.size)
    assertEquals("10", res.unitEquivalents.first { it.unit == WeightUnit.GRAM }.valueText)
    assertEquals("2", res.unitEquivalents.first { it.unit == WeightUnit.MITHQAL }.valueText)
    assertEquals("0.01", res.unitEquivalents.first { it.unit == WeightUnit.KILOGRAM }.valueText)
  }

  @Test
  fun recordPricePoint_preservesFridaySessionOverWeekendAndSelfHealsStaleWeekendDayKey() {
    val utcCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
    utcCal.clear()
    // Thursday 2026-12-03 21:55 UTC (prior day close = 2625.00)
    utcCal.set(2026, java.util.Calendar.DECEMBER, 3, 21, 55, 0)
    val thuCloseMs = utcCal.timeInMillis
    // Friday 2026-12-04 08:00 UTC (active day 2026-12-04)
    utcCal.set(2026, java.util.Calendar.DECEMBER, 4, 8, 0, 0)
    val friMorningMs = utcCal.timeInMillis
    // Saturday 2026-12-05 14:00 UTC & Sunday 2026-12-06 10:00 UTC (market closed weekend)
    utcCal.set(2026, java.util.Calendar.DECEMBER, 5, 14, 0, 0)
    val satNoonMs = utcCal.timeInMillis
    utcCal.set(2026, java.util.Calendar.DECEMBER, 6, 10, 0, 0)
    val sunMorningMs = utcCal.timeInMillis

    val friSeries = listOf(
      PricePoint(2625.00, thuCloseMs),
      PricePoint(2632.00, friMorningMs),
      PricePoint(2658.50, friMorningMs + 4L * 3_600_000L),
      PricePoint(2648.00, friMorningMs + 10L * 3_600_000L),
    )

    val fridayState = MetalState(
      ozInput = "2648.00",
      dayKey = "2026-12-04",
      openOz = 2632.00,
      highOz = 2658.50,
      lowOz = 2630.00,
      prevCloseOzInput = "2625.00",
      prevCloseAuto = true,
      lastSeenOz = 2648.00,
      weekKey = "2026-11-30",
      weeklyOpenOz = 2610.00,
      weeklyPrevCloseOz = 2595.00,
      intradaySeries = friSeries,
      weeklySeries = friSeries,
      weeklyHistorySyncedAtMs = friMorningMs,
    )

    // Polling during Saturday & Sunday keeps Friday's active session, open, high/low, Thursday prevClose, and does NOT stamp weekend ticks into series
    val satPolled = GoldSilverMath.recordPricePoint(fridayState, price = 2648.00, nowMs = satNoonMs)
    assertEquals("2026-12-04", satPolled.dayKey)
    assertEquals(2632.00, satPolled.openOz!!, 0.001)
    assertEquals(2658.50, satPolled.highOz!!, 0.001)
    assertEquals(2630.00, satPolled.lowOz!!, 0.001)
    assertEquals("2625.00", satPolled.prevCloseOzInput)
    assertEquals(friSeries.size, satPolled.intradaySeries.size)
    assertEquals(friSeries.size, satPolled.weeklySeries.size)

    // Stale persisted state with corrupted Sunday dayKey ("2026-12-06") self-heals back to Friday & recovers Thursday prior close
    val staleSundayState = fridayState.copy(
      dayKey = "2026-12-06",
      openOz = 2648.00,
      prevCloseOzInput = "2648.00",
    )
    val healed = GoldSilverMath.recordPricePoint(staleSundayState, price = 2648.00, nowMs = sunMorningMs)
    assertEquals("2026-12-04", healed.dayKey)
    assertEquals(2632.00, healed.openOz!!, 0.001)
    assertEquals(2658.50, healed.highOz!!, 0.001)
    assertEquals("2625.00", healed.prevCloseOzInput)
  }

  @Test
  fun recordPricePoint_advancesWeeklyBaselinesWhenHistoricalBaselineExists() {
    val utcCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
    utcCal.clear()
    utcCal.set(2026, java.util.Calendar.DECEMBER, 4, 21, 0, 0)
    val friMs = utcCal.timeInMillis
    utcCal.set(2026, java.util.Calendar.DECEMBER, 7, 1, 0, 0) // New trading week 2026-12-07
    val nextMonMs = utcCal.timeInMillis

    val lastWeekBars = (0..7).map { i ->
      PricePoint(2610.0 + i * 5.0, friMs - (7 - i) * 3_600_000L)
    }
    val fridayCloseState = MetalState(
      ozInput = "2645.00",
      dayKey = "2026-12-04",
      openOz = 2635.00,
      lastSeenOz = 2645.00,
      weekKey = "2026-11-30",
      weeklyOpenOz = 2600.00,
      weeklyPrevCloseOz = 2580.00,
      weeklyPrevCloseOzInput = "2580.00",
      weeklyPrevCloseAuto = true,
      weeklyHighOz = 2699.00, // Prior week peak must reset in new week
      weeklyLowOz = 2575.00,
      weeklySeries = lastWeekBars,
      weeklyHistorySyncedAtMs = friMs,
    )

    val newWeek = GoldSilverMath.recordPricePoint(
      fridayCloseState,
      price = 2652.00,
      apiPrevClose = 2645.00,
      apiOpen = 2650.00,
      nowMs = nextMonMs,
    )
    assertEquals("2026-12-07", newWeek.weekKey)
    assertEquals(2650.00, newWeek.weeklyOpenOz!!, 0.001)
    assertEquals(2645.00, newWeek.weeklyPrevCloseOz!!, 0.001)
    assertEquals("2645.00", newWeek.weeklyPrevCloseOzInput)
    assertEquals(2652.00, newWeek.weeklyHighOz!!, 0.001)
    assertEquals(2650.00, newWeek.weeklyLowOz!!, 0.001)
    assertTrue(newWeek.weeklySeries.size > lastWeekBars.size)
  }

  @Test
  fun buildWeeklyHistoryFromBars_extractsOhlcExtremesAndFiltersClosedWeekendBars() {
    val utcCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
    utcCal.clear()

    // 4 Friday open bars + 3 Saturday closed bars (volatile 24/7 crypto drift) + 4 Monday open bars
    val barTimes = mutableListOf<Long>()
    utcCal.set(2026, java.util.Calendar.DECEMBER, 4, 15, 0, 0)
    repeat(4) { i -> barTimes.add(utcCal.timeInMillis + i * 3_600_000L) }
    utcCal.set(2026, java.util.Calendar.DECEMBER, 5, 12, 0, 0)
    repeat(3) { i -> barTimes.add(utcCal.timeInMillis + i * 3_600_000L) }
    utcCal.set(2026, java.util.Calendar.DECEMBER, 7, 8, 0, 0)
    repeat(4) { i -> barTimes.add(utcCal.timeInMillis + i * 3_600_000L) }

    val opens = barTimes.indices.map { i -> if (i in 4..6) 2795.0 else 2640.0 + i }
    val highs = barTimes.indices.map { i -> if (i in 4..6) 2820.0 else 2642.0 + i }
    val lows = barTimes.indices.map { i -> if (i in 4..6) 2760.0 else 2638.0 + i }
    val closes = barTimes.indices.map { i -> if (i in 4..6) 2805.0 else 2641.0 + i }

    val filtered = GoldSilverMath.buildWeeklyHistoryFromBars(
      timestampsMs = barTimes,
      closes = closes,
      opens = opens,
      metaPrevClose = 2635.50,
      minPrice = 300.0,
      maxPrice = 30000.0,
      source = "binance:PAXGUSDT",
      isFuturesBasis = true,
      highs = highs,
      lows = lows,
      filterToMarketOpen = true,
    )
    assertNotNull(filtered)
    // Only the 8 open-market bars survive (4 Friday + 4 Monday)
    assertEquals(8, filtered!!.points.size)
    assertTrue(filtered.points.none { it.priceUsd > 2750.0 })
    // Latest active day (Monday 2026-12-07) open/high/low extracted accurately from bars 7..10
    assertEquals(2647.0, filtered.latestDayOpenUsd!!, 0.001) // index 7 open = 2640 + 7
    assertEquals(2652.0, filtered.dayHighUsd!!, 0.001)       // index 10 high = 2642 + 10
    assertEquals(2645.0, filtered.dayLowUsd!!, 0.001)        // index 7 low = 2638 + 7
    assertEquals(2652.0, filtered.weeklyHighUsd!!, 0.001)
    assertEquals(2645.0, filtered.weeklyLowUsd!!, 0.001)
    assertEquals(2635.50, filtered.prevClosePriceUsd!!, 0.001)
  }

  @Test
  fun computeOuncePerformance_populatesRiseAndFallPercentageStringsAccurately() {
    val state = MetalState(
      ozInput = "2650.00",
      openOz = 2600.00,          // vsOpen: +50.00 / 2600 = +1.92%, dailyOpenVsClose (2600 vs 2625): -25 / 2625 = -0.95%
      prevCloseOzInput = "2625.00", // vsPrevClose: +25 / 2625 = +0.95%
      prevCloseAuto = false,
      weeklyOpenOz = 2700.00,    // vsWeeklyOpen: -50 / 2700 = -1.85%, weeklyOpenVsClose (2700 vs 2680): +20 / 2680 = +0.75%
      weeklyPrevCloseOz = 2680.00, // vsWeeklyPrevClose: -30 / 2680 = -1.12%
    )
    val perf = GoldSilverMath.computeOuncePerformance(MetalType.GOLD, state, 1600.0)
    assertEquals("+1.92%", perf.vsOpen.diffPctText)
    assertEquals("+0.95%", perf.vsPrevClose.diffPctText)
    assertEquals("-0.95%", perf.dailyOpenVsClose.diffPctText)
    assertEquals("-1.85%", perf.vsWeeklyOpen.diffPctText)
    assertEquals("-1.12%", perf.vsWeeklyPrevClose.diffPctText)
    assertEquals("+0.75%", perf.weeklyOpenVsClose.diffPctText)
  }
}
