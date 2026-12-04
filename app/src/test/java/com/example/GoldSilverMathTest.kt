package com.example

import com.example.domain.GoldSilverMath
import com.example.domain.MarketTimeUtils
import com.example.model.MakingCurrency
import com.example.model.MakingType
import com.example.model.MetalState
import com.example.model.MetalType
import com.example.model.TROY_OUNCE_GRAMS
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
}
