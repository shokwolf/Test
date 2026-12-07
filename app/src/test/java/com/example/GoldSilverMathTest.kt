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
}
