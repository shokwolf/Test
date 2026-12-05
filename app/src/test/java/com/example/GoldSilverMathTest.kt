package com.example

import com.example.domain.GoldSilverMath
import com.example.domain.MarketTimeUtils
import com.example.model.ChartTimeframe
import com.example.model.MakingCurrency
import com.example.model.MakingType
import com.example.model.MetalState
import com.example.model.MetalType
import com.example.model.PricePoint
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
  fun computePiece_calculatesMithqalMakingFeeAndTaxInUsdAndIqd() {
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
      taxInput = "10",
    )

    val result = GoldSilverMath.computePiece(MetalType.GOLD, state, fx)
    // Raw 21k 5g = 100 * 0.875 * 5 = $437.50
    assertEquals("$437.50", result.preUsdText)
    // Making = 5 * $10 = $50 -> post = $487.50
    assertEquals("$487.50", result.postUsdText)
    // Tax 10% = $48.75 -> total = $536.25
    assertEquals("536.25", result.totalUsdText)
    assertTrue(result.invoiceSummary.contains("536.25"))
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
  fun computeReverseBudget_calculatesWeightForIqdBudgetIncludingMakingAndTax() {
    val fx = 1671.0
    val ozPrice = 3110.34768 // $100/g 24k
    val state = MetalState(
      ozInput = ozPrice.toString(),
      gradeVal = "24", // $100/g raw
      makingFeeInput = "0",
      taxInput = "0",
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
      taxInput = "0",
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
}
