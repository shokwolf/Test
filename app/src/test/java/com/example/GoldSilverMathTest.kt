package com.example

import com.example.domain.GoldSilverMath
import com.example.domain.MarketTimeUtils
import com.example.model.ChartTimeframe
import com.example.model.MakingCurrency
import com.example.model.MakingType
import com.example.model.MetalState
import com.example.model.MetalType
import com.example.model.OhlcBar
import com.example.model.SpreadMode
import com.example.model.TROY_OUNCE_GRAMS
import com.example.model.WeightUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
  fun sanitizeDecimalInput_and_formatCleanDecimal_handleEdgeCases() {
    assertEquals("٢٦٥٠٫٥", MarketTimeUtils.sanitizeDecimalInput("abc ٢٦٥٠٫٥ !"))
    assertEquals("1310", MarketTimeUtils.formatCleanDecimal(1310.0, 2))
    assertEquals("1310.25", MarketTimeUtils.formatCleanDecimal(1310.25, 2))
    assertEquals("1500", MarketTimeUtils.formatCleanDecimal(1500.0, 0))
    val huge = MarketTimeUtils.formatCleanDecimal(1e20, 2)
    assertFalse(huge.contains(Long.MAX_VALUE.toString()))
    assertEquals("—", MarketTimeUtils.formatNumber(Double.NaN, 2))
    assertEquals("—", MarketTimeUtils.formatNumber(Double.POSITIVE_INFINITY, 2))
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
  fun tradingSession_detectsOpenMarketAndWeekendClosure() {
    val utcCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
    utcCal.clear()
    utcCal.set(2026, java.util.Calendar.DECEMBER, 2, 21, 59, 0)
    assertTrue(MarketTimeUtils.getMarketSessionInfo(utcCal.timeInMillis).isOpen)

    utcCal.set(2026, java.util.Calendar.DECEMBER, 5, 12, 0, 0)
    assertFalse(MarketTimeUtils.getMarketSessionInfo(utcCal.timeInMillis).isOpen)
  }

  @Test
  fun isPriceSane_and_recordLiveQuote_guardSpikesAndPreserveBidAsk() {
    val initial = GoldSilverMath.recordLiveQuote(MetalState(), price = 2700.0, bidUsd = 2699.4, askUsd = 2700.6)
    assertEquals(2700.0, initial.lastSeenOz!!, 0.001)
    assertEquals(2699.4, initial.marketBidUsd!!, 0.001)
    assertEquals(2700.6, initial.marketAskUsd!!, 0.001)

    assertFalse(GoldSilverMath.isPriceSane(initial, 3500.0)) // +29.6% spike rejected
    assertTrue(GoldSilverMath.isPriceSane(initial, 2725.0))  // +0.9% move accepted
  }

  @Test
  fun chartTimeframe_exposesPopularEightTradingViewIntervalsAndOhlcGrouping() {
    assertEquals(8, ChartTimeframe.entries.size)
    assertEquals("1", ChartTimeframe.M1.tvInterval)
    assertEquals("5", ChartTimeframe.M5.tvInterval)
    assertEquals("15", ChartTimeframe.M15.tvInterval)
    assertEquals("60", ChartTimeframe.H1.tvInterval)
    assertEquals("240", ChartTimeframe.H4.tvInterval)
    assertEquals("D", ChartTimeframe.D1.tvInterval)
    assertEquals("W", ChartTimeframe.W1.tvInterval)
    assertEquals("M", ChartTimeframe.MO1.tvInterval)
    assertEquals(4, ChartTimeframe.H4.ohlcGroupSize)
    assertEquals("OANDA:XAUUSD", MetalType.GOLD.tvSymbol)
    assertEquals("OANDA:XAGUSD", MetalType.SILVER.tvSymbol)
  }

  @Test
  fun extractLatestOhlcFromBars_groupsCandlesAndFiltersInvalidBars() {
    val bars = listOf(
      OhlcBar(openUsd = 50.0, highUsd = 55.0, lowUsd = 49.0, closeUsd = 52.0, timestampMs = 1L),       // out-of-range
      OhlcBar(openUsd = 2640.0, highUsd = 2635.0, lowUsd = 2645.0, closeUsd = 2642.0, timestampMs = 2L), // high < low
      OhlcBar(openUsd = 2650.0, highUsd = 2654.0, lowUsd = 2648.0, closeUsd = 2652.0, timestampMs = 3L),
      OhlcBar(openUsd = 2652.0, highUsd = 2660.0, lowUsd = 2651.0, closeUsd = 2658.0, timestampMs = 4L),
      OhlcBar(openUsd = 2658.0, highUsd = 2659.0, lowUsd = 2644.0, closeUsd = 2646.0, timestampMs = 5L),
      OhlcBar(openUsd = 2646.0, highUsd = 2655.0, lowUsd = 2645.0, closeUsd = 2653.5, timestampMs = 6L),
    )

    val latestSingle = GoldSilverMath.extractLatestOhlcFromBars(bars, minPrice = 300.0, maxPrice = 30000.0, groupSize = 1)
    assertNotNull(latestSingle)
    assertEquals(2646.0, latestSingle!!.openUsd, 0.001)
    assertEquals(2655.0, latestSingle.highUsd, 0.001)
    assertEquals(2645.0, latestSingle.lowUsd, 0.001)
    assertEquals(2653.5, latestSingle.closeUsd, 0.001)

    val grouped4H = GoldSilverMath.extractLatestOhlcFromBars(bars, minPrice = 300.0, maxPrice = 30000.0, groupSize = 4)
    assertNotNull(grouped4H)
    assertEquals(2650.0, grouped4H!!.openUsd, 0.001)  // first valid open
    assertEquals(2660.0, grouped4H.highUsd, 0.001)    // max high across 4 bars
    assertEquals(2644.0, grouped4H.lowUsd, 0.001)     // min low across 4 bars
    assertEquals(2653.5, grouped4H.closeUsd, 0.001)   // last valid close

    assertNull(GoldSilverMath.extractLatestOhlcFromBars(bars.take(2), minPrice = 300.0, maxPrice = 30000.0))
  }

  @Test
  fun extractOhlcSeriesFromBars_and_updateOhlcSeriesWithLivePrice_maintainGroupedCandlesAndLiveLastCandle() {
    val bars = listOf(
      OhlcBar(openUsd = 2640.0, highUsd = 2644.0, lowUsd = 2638.0, closeUsd = 2642.0, timestampMs = 1_000L),
      OhlcBar(openUsd = 2642.0, highUsd = 2650.0, lowUsd = 2641.0, closeUsd = 2648.0, timestampMs = 2_000L),
      OhlcBar(openUsd = 2648.0, highUsd = 2652.0, lowUsd = 2645.0, closeUsd = 2651.0, timestampMs = 3_000L),
      OhlcBar(openUsd = 2651.0, highUsd = 2656.0, lowUsd = 2649.0, closeUsd = 2654.0, timestampMs = 4_000L),
    )
    val grouped = GoldSilverMath.extractOhlcSeriesFromBars(
      bars = bars,
      minPrice = 300.0,
      maxPrice = 30000.0,
      groupSize = 2,
      maxCandles = 48,
    )
    assertEquals(2, grouped.size)
    assertEquals(2640.0, grouped[0].openUsd, 0.001)
    assertEquals(2650.0, grouped[0].highUsd, 0.001)
    assertEquals(2648.0, grouped[0].closeUsd, 0.001)
    assertEquals(2648.0, grouped[1].openUsd, 0.001)
    assertEquals(2656.0, grouped[1].highUsd, 0.001)
    assertEquals(2654.0, grouped[1].closeUsd, 0.001)

    val ticked = GoldSilverMath.updateOhlcSeriesWithLivePrice(grouped, 2660.0)
    assertEquals(2, ticked.size)
    assertEquals(2648.0, ticked[0].closeUsd, 0.001) // previous candle untouched
    assertEquals(2660.0, ticked[1].highUsd, 0.001)  // last candle stretches high
    assertEquals(2660.0, ticked[1].closeUsd, 0.001)
  }

  @Test
  fun buildOhlcSnapshotUi_updatesExtremesWithLiveSpotAndCalculatesPercentChange() {
    val bar = OhlcBar(openUsd = 2640.0, highUsd = 2652.0, lowUsd = 2638.0, closeUsd = 2648.0, timestampMs = 1_000L)
    val ui = GoldSilverMath.buildOhlcSnapshotUi(
      bar = bar,
      liveSpotUsd = 2666.4, // stretches high & updates live close
      fxRate = 1600.0,
      decimals = 2,
      timeframeLabel = "15 دقيقة (15m)",
      sourceLabel = "XAUUSD",
      isLoading = false,
    )
    assertEquals("$2,640.00", ui.openUsdText)
    assertEquals("4,224,000 د.ع", ui.openIqdText)
    assertEquals("$2,666.40", ui.highUsdText)
    assertEquals("$2,638.00", ui.lowUsdText)
    assertEquals("$2,666.40", ui.closeUsdText)
    assertEquals(1, ui.changeSign)
    assertEquals("+1.00%", ui.changePctText)

    val silverDown = GoldSilverMath.buildOhlcSnapshotUi(
      bar = OhlcBar(openUsd = 32.000, highUsd = 32.150, lowUsd = 31.800, closeUsd = 31.850),
      liveSpotUsd = 31.680, // -1.00% & new low
      fxRate = null,
      decimals = 3,
      timeframeLabel = "ساعة واحدة (1h)",
    )
    assertEquals("$32.000", silverDown.openUsdText)
    assertEquals("$31.680", silverDown.lowUsdText)
    assertEquals("$31.680", silverDown.closeUsdText)
    assertEquals(-1, silverDown.changeSign)
    assertEquals("-1.00%", silverDown.changePctText)
    assertEquals("", silverDown.openIqdText)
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
    assertEquals("$437.50", result.preUsdText)
    assertEquals("$487.50", result.postUsdText)
    assertEquals("487.50", result.totalUsdText)
    assertTrue(result.invoiceSummary.contains("487.50"))
  }

  @Test
  fun computePiece_calculatesSilverKilogramAndTotalMakingFee() {
    val fx = 1510.0
    val ozPrice = TROY_OUNCE_GRAMS // exactly $1.00/g pure silver
    val state = MetalState(
      ozInput = ozPrice.toString(),
      wtInput = "1",
      weightUnit = WeightUnit.KILOGRAM, // 1000g
      gradeVal = "925",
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
  fun computePiece_allWeightUnitsCalculateExactUsdAndIqd() {
    val fx = 1600.0
    val ozPrice = TROY_OUNCE_GRAMS * 100.0

    val gramRes = GoldSilverMath.computePiece(
      MetalType.GOLD,
      MetalState(ozInput = ozPrice.toString(), wtInput = "10", weightUnit = WeightUnit.GRAM, gradeVal = "24"),
      fx,
    )
    assertEquals("1,000.00", gramRes.totalUsdText)
    assertEquals("1,600,000 دينار عراقي", gramRes.totalIqdText)

    val ozRes = GoldSilverMath.computePiece(
      MetalType.GOLD,
      MetalState(ozInput = ozPrice.toString(), wtInput = "2", weightUnit = WeightUnit.TROY_OZ, gradeVal = "24"),
      fx,
    )
    assertEquals("6,220.70", ozRes.totalUsdText)

    val mithqalRes = GoldSilverMath.computePiece(
      MetalType.GOLD,
      MetalState(ozInput = ozPrice.toString(), wtInput = "1", weightUnit = WeightUnit.MITHQAL, gradeVal = "24"),
      fx,
    )
    assertEquals("500.00", mithqalRes.totalUsdText)

    val tolaRes = GoldSilverMath.computePiece(
      MetalType.GOLD,
      MetalState(ozInput = ozPrice.toString(), wtInput = "1", weightUnit = WeightUnit.TOLA, gradeVal = "24"),
      fx,
    )
    assertEquals("1,166.38", tolaRes.totalUsdText)

    val kgRes = GoldSilverMath.computePiece(
      MetalType.GOLD,
      MetalState(ozInput = ozPrice.toString(), wtInput = "0.5", weightUnit = WeightUnit.KILOGRAM, gradeVal = "24"),
      fx,
    )
    assertEquals("50,000.00", kgRes.totalUsdText)
  }

  @Test
  fun computePiece_handlesPercentAndFixedAmountSpreadWithAskAndBid() {
    val fx = 1600.0
    val ozPrice = TROY_OUNCE_GRAMS * 100.0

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
    assertTrue(pctRes.hasSpread)
    assertEquals("$1,000.00", pctRes.preUsdText)
    assertEquals("$1,100.00", pctRes.postUsdText)
    assertEquals("$1,122.00", pctRes.askWithSpreadUsdText)
    assertEquals("1,122.00", pctRes.totalUsdText)
    assertEquals("$978.00", pctRes.bidTotalUsdText)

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
    assertEquals("$1,050.00", fixedRes.askWithSpreadUsdText)
    assertEquals("$950.00", fixedRes.bidTotalUsdText)
  }

  @Test
  fun computeReverseBudget_calculatesWeightAndInvertsSpreadAndMaking() {
    val fx = 1600.0
    val ozPrice = TROY_OUNCE_GRAMS * 100.0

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

    val belowMaking = GoldSilverMath.computeReverseBudget(
      MetalType.GOLD,
      MetalState(
        ozInput = "2650",
        gradeVal = "21",
        makingFeeInput = "200",
        makingType = MakingType.TOTAL,
        makingCurrency = MakingCurrency.USD,
        budgetInput = "150",
        budgetCurrency = MakingCurrency.USD,
      ),
      fx,
    )
    assertFalse(belowMaking.isValid)
    assertTrue(belowMaking.isBelowFixedMakingFee)

    val missingFx = GoldSilverMath.computeReverseBudget(
      MetalType.GOLD,
      MetalState(
        ozInput = "2650",
        gradeVal = "21",
        makingFeeInput = "15000",
        makingType = MakingType.PER_GRAM,
        makingCurrency = MakingCurrency.IQD,
        budgetInput = "500",
        budgetCurrency = MakingCurrency.USD,
      ),
      fxRate = null,
    )
    assertTrue(missingFx.needsFxWarning)
    assertFalse(missingFx.isValid)
  }

  @Test
  fun metalTypeGrades_gramTable_and_popularKarats_reflectFiveApprovedPurities() {
    assertEquals(listOf("24", "22", "21", "18", "9"), MetalType.GOLD.grades.map { it.value })
    assertEquals(listOf("999.9", "999", "925", "900", "800"), MetalType.SILVER.grades.map { it.value })

    val fx = 1600.0
    val goldState = MetalState(ozInput = (TROY_OUNCE_GRAMS * 100.0).toString())
    val rows = GoldSilverMath.computeGramTable(MetalType.GOLD, goldState, fx)
    assertEquals(5, rows.size)
    val k21 = rows.first { it.grade.value == "21" }
    assertEquals("87.50", k21.usdPerGramText)
    assertEquals("140,000", k21.iqdPerGramText)

    val popularGold = GoldSilverMath.computePopularKarats(MetalType.GOLD, goldState, fx)
    assertEquals(listOf("21", "24", "22", "18"), popularGold.map { it.grade.value })
    assertEquals("المثقال (5 غ)", popularGold[0].benchmarkLabel)
    assertEquals("$437.50", popularGold[0].benchmarkUsdText)

    val silverState = MetalState(ozInput = TROY_OUNCE_GRAMS.toString())
    val popularSilver = GoldSilverMath.computePopularKarats(MetalType.SILVER, silverState, fx)
    assertEquals(listOf("999", "925", "999.9", "900"), popularSilver.map { it.grade.value })
    assertEquals("100 غرام", popularSilver[0].benchmarkLabel)
    assertEquals("$99.90", popularSilver[0].benchmarkUsdText)
  }

  @Test
  fun computeGoldSilverRatio_handlesNullAndZeroSafely() {
    assertEquals(85.0, GoldSilverMath.computeGoldSilverRatio(MetalState(ozInput = "2550"), MetalState(ozInput = "30"))!!, 0.0001)
    assertNull(GoldSilverMath.computeGoldSilverRatio(MetalState(ozInput = "2550"), MetalState(ozInput = "0")))
    assertNull(GoldSilverMath.computeGoldSilverRatio(MetalState(), MetalState(ozInput = "30")))
  }

  @Test
  fun computePiece_and_currencyConversion_exposeUnifiedJewelerMarkupAndDualFx() {
    val fx = 1600.0
    val ozPrice = TROY_OUNCE_GRAMS * 100.0
    val state = MetalState(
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
    val res = GoldSilverMath.computePiece(MetalType.GOLD, state, fx)
    assertEquals("$122.00", res.jewelerMarkupUsdText)
    assertEquals("+12.20%", res.jewelerMarkupPctText)
    assertEquals("$144.00", res.roundTripDiffUsdText)

    val usdToIqd = GoldSilverMath.computeCurrencyConversion("100", 1671.0, isUsdToIqd = true)
    assertTrue(usdToIqd.isValid)
    assertEquals("$100.00", usdToIqd.usdText)
    assertEquals("167,100 د.ع", usdToIqd.iqdText)

    val iqdToUsd = GoldSilverMath.computeCurrencyConversion("1671000", 1671.0, isUsdToIqd = false)
    assertTrue(iqdToUsd.isValid)
    assertEquals("$1,000.00", iqdToUsd.usdText)
  }

  @Test
  fun updateOhlcWithLivePrice_updatesHighLowCloseAndPreservesOpen() {
    assertNull(GoldSilverMath.updateOhlcWithLivePrice(null, 2650.0))
    val base = OhlcBar(openUsd = 2650.0, highUsd = 2655.0, lowUsd = 2645.0, closeUsd = 2652.0, timestampMs = 100L)

    val invalid = GoldSilverMath.updateOhlcWithLivePrice(base, -5.0)
    assertEquals(base, invalid)

    val highTick = GoldSilverMath.updateOhlcWithLivePrice(base, 2662.5)!!
    assertEquals(2650.0, highTick.openUsd, 0.0001)
    assertEquals(2662.5, highTick.highUsd, 0.0001)
    assertEquals(2645.0, highTick.lowUsd, 0.0001)
    assertEquals(2662.5, highTick.closeUsd, 0.0001)

    val lowTick = GoldSilverMath.updateOhlcWithLivePrice(highTick, 2639.25)!!
    assertEquals(2650.0, lowTick.openUsd, 0.0001)
    assertEquals(2662.5, lowTick.highUsd, 0.0001)
    assertEquals(2639.25, lowTick.lowUsd, 0.0001)
    assertEquals(2639.25, lowTick.closeUsd, 0.0001)
  }

  @Test
  fun computePiece_makingOnlyHasZeroRoundTripSpreadAndAllUnitEquivalentsAreExact() {
    val fx = 1600.0
    val ozPrice = TROY_OUNCE_GRAMS * 100.0
    val makingOnly = MetalState(
      ozInput = ozPrice.toString(),
      wtInput = "1",
      weightUnit = WeightUnit.TOLA,
      gradeVal = "21",
      makingFeeInput = "10",
      makingType = MakingType.PER_GRAM,
      makingCurrency = MakingCurrency.USD,
      spreadInput = "",
    )
    val res = GoldSilverMath.computePiece(MetalType.GOLD, makingOnly, fx)
    assertFalse(res.hasSpread)
    assertEquals("$0.00", res.roundTripDiffUsdText)
    assertEquals(5, res.unitEquivalents.size)
    assertEquals("11.664", res.unitEquivalents.first { it.unit == WeightUnit.GRAM }.valueText)
    assertEquals("1", res.unitEquivalents.first { it.unit == WeightUnit.TOLA }.valueText)

    // Verify Silver 999.9, 999, 925, 900, 800 on $1.000/g pure silver (SILVER.decimals = 3)
    val silverGramTable = GoldSilverMath.computeGramTable(
      MetalType.SILVER,
      MetalState(ozInput = TROY_OUNCE_GRAMS.toString()),
      fx,
    )
    assertEquals("1.000", silverGramTable.first { it.grade.value == "999.9" }.usdPerGramText)
    assertEquals("0.999", silverGramTable.first { it.grade.value == "999" }.usdPerGramText)
    assertEquals("0.925", silverGramTable.first { it.grade.value == "925" }.usdPerGramText)
    assertEquals("0.900", silverGramTable.first { it.grade.value == "900" }.usdPerGramText)
    assertEquals("0.800", silverGramTable.first { it.grade.value == "800" }.usdPerGramText)
  }

  @Test
  fun computeReverseBudget_roundTripsWithIqdMakingAndIqdFixedSpread() {
    val fx = 1600.0
    val ozPrice = TROY_OUNCE_GRAMS * 100.0 // $100/g raw 24k
    // Suppose 10g of 24k = $1,000 + $10/g (16,000 IQD/g) making = $1,100 + 80,000 IQD ($50) total fixed spread = $1,150 = 1,840,000 IQD
    val revState = MetalState(
      ozInput = ozPrice.toString(),
      gradeVal = "24",
      makingFeeInput = "16000",
      makingType = MakingType.PER_GRAM,
      makingCurrency = MakingCurrency.IQD,
      spreadInput = "80000",
      spreadMode = SpreadMode.AMOUNT,
      spreadScope = MakingType.TOTAL,
      spreadCurrency = MakingCurrency.IQD,
      budgetInput = "1840000",
      budgetCurrency = MakingCurrency.IQD,
    )
    val rev = GoldSilverMath.computeReverseBudget(MetalType.GOLD, revState, fx)
    assertTrue(rev.isValid)
    assertEquals("10.00 غ", rev.gramsText)

    val forward = GoldSilverMath.computePiece(
      MetalType.GOLD,
      revState.copy(wtInput = "10", weightUnit = WeightUnit.GRAM),
      fx,
    )
    assertEquals("1,150.00", forward.totalUsdText)
    assertEquals("1,840,000 دينار عراقي", forward.totalIqdText)
  }

  @Test
  fun recordLiveQuote_recentersBboWhenSpotMovesWithoutIncomingBboAndBracketsSpot() {
    val initial = GoldSilverMath.recordLiveQuote(
      ms = MetalState(),
      price = 2700.0,
      bidUsd = 2699.5,
      askUsd = 2700.5,
    )
    val movedUpWithoutBbo = GoldSilverMath.recordLiveQuote(
      ms = initial,
      price = 2720.0,
      bidUsd = null,
      askUsd = null,
    )
    assertEquals(2719.5, movedUpWithoutBbo.marketBidUsd!!, 0.0001)
    assertEquals(2720.5, movedUpWithoutBbo.marketAskUsd!!, 0.0001)
    assertTrue((movedUpWithoutBbo.marketBidUsd ?: 0.0) <= 2720.0)
    assertTrue((movedUpWithoutBbo.marketAskUsd ?: 0.0) >= 2720.0)

    val skewedIncomingBbo = GoldSilverMath.recordLiveQuote(
      ms = movedUpWithoutBbo,
      price = 2730.0,
      bidUsd = 2731.0,
      askUsd = 2729.0,
    )
    assertEquals(2729.0, skewedIncomingBbo.marketBidUsd!!, 0.0001)
    assertEquals(2731.0, skewedIncomingBbo.marketAskUsd!!, 0.0001)
  }

  @Test
  fun labels_purities_and_missingFxMarkupGuard_areExact() {
    assertEquals("الفضة الخالصة (صافي 100%):", MetalType.SILVER.pureLabel)
    val silver9999 = MetalType.SILVER.grades.first { it.value == "999.9" }
    assertEquals(0.9999, silver9999.purity, 1e-7)

    val popularGold = GoldSilverMath.computePopularKarats(
      MetalType.GOLD,
      MetalState(ozInput = TROY_OUNCE_GRAMS.toString()),
      fxRate = 1600.0,
    )
    val k24 = popularGold.first { it.grade.value == "24" }
    assertEquals("أونصة (31.103 غ)", k24.benchmarkLabel)

    val iqdMarkupNoFx = GoldSilverMath.computePiece(
      MetalType.SILVER,
      MetalState(
        ozInput = "31.1034768",
        wtInput = "100",
        weightUnit = WeightUnit.GRAM,
        gradeVal = "925",
        makingFeeInput = "5000",
        makingType = MakingType.PER_GRAM,
        makingCurrency = MakingCurrency.IQD,
      ),
      fxRate = null,
    )
    assertEquals("بحاجة لسعر الصرف", iqdMarkupNoFx.postUsdText)
    assertEquals("—", iqdMarkupNoFx.totalUsdText)
    assertEquals("بحاجة لسعر الصرف", iqdMarkupNoFx.jewelerMarkupUsdText)
    assertEquals("", iqdMarkupNoFx.invoiceSummary)
  }

  @Test
  fun liveOuncePriceChange_propagatesProportionallyAcrossAllOutputs() {
    val fx = 1600.0
    val oz1 = TROY_OUNCE_GRAMS * 80.0
    val oz2 = TROY_OUNCE_GRAMS * 88.0 // +10% live ounce jump

    val gold1 = MetalState(ozInput = oz1.toString(), wtInput = "10", weightUnit = WeightUnit.GRAM, gradeVal = "24", budgetInput = "880", budgetCurrency = MakingCurrency.USD)
    val gold2 = gold1.copy(ozInput = oz2.toString())

    val gram1 = GoldSilverMath.computeGramTable(MetalType.GOLD, gold1, fx).first { it.grade.value == "24" }
    val gram2 = GoldSilverMath.computeGramTable(MetalType.GOLD, gold2, fx).first { it.grade.value == "24" }
    assertEquals("80.00", gram1.usdPerGramText)
    assertEquals("88.00", gram2.usdPerGramText)
    assertEquals("140,800", gram2.iqdPerGramText)

    val piece1 = GoldSilverMath.computePiece(MetalType.GOLD, gold1, fx)
    val piece2 = GoldSilverMath.computePiece(MetalType.GOLD, gold2, fx)
    assertEquals("800.00", piece1.totalUsdText)
    assertEquals("880.00", piece2.totalUsdText)

    val rev1 = GoldSilverMath.computeReverseBudget(MetalType.GOLD, gold1, fx)
    val rev2 = GoldSilverMath.computeReverseBudget(MetalType.GOLD, gold2, fx)
    assertEquals("11.00 غ", rev1.gramsText)
    assertEquals("10.00 غ", rev2.gramsText)

    val silver1 = MetalState(ozInput = "30.000", wtInput = "1", weightUnit = WeightUnit.TROY_OZ, gradeVal = "999.9")
    val silver2 = silver1.copy(ozInput = "33.000")
    assertEquals(80.0, GoldSilverMath.computeGoldSilverRatio(MetalState(ozInput = "2400"), silver1)!!, 0.001)
    assertEquals(80.0, GoldSilverMath.computeGoldSilverRatio(MetalState(ozInput = "2640"), silver2)!!, 0.001)
  }
}
