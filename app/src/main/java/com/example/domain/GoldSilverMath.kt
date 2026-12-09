package com.example.domain

import com.example.model.CurrencyConversionResult
import com.example.model.GramTableRow
import com.example.model.MakingCurrency
import com.example.model.MakingType
import com.example.model.MetalState
import com.example.model.MetalType
import com.example.model.OhlcBar
import com.example.model.OhlcSnapshotUi
import com.example.model.PieceBreakdownUi
import com.example.model.PopularKaratUi
import com.example.model.ReverseBudgetResult
import com.example.model.SpreadMode
import com.example.model.TROY_OUNCE_GRAMS
import com.example.model.UnitEquivalentUi
import com.example.model.WeightUnit
import kotlin.math.abs
import kotlin.math.max

object GoldSilverMath {

  fun isPriceSane(ms: MetalState, price: Double): Boolean {
    if (!price.isFinite() || price <= 0.0) return false
    val last = ms.lastSeenOz?.takeIf { it.isFinite() && it > 0.0 } ?: return true
    return abs(price / last - 1.0) < 0.20
  }

  fun recordLiveQuote(
    ms: MetalState,
    price: Double,
    bidUsd: Double? = null,
    askUsd: Double? = null,
  ): MetalState {
    if (!price.isFinite() || price <= 0.0) return ms
    val rawBid = bidUsd?.takeIf { it.isFinite() && it > 0.0 }
    val rawAsk = askUsd?.takeIf { it.isFinite() && it > 0.0 }

    val (resolvedBid, resolvedAsk) = when {
      rawBid != null && rawAsk != null -> {
        val lo = minOf(rawBid, rawAsk, price)
        val hi = maxOf(rawBid, rawAsk, price)
        lo to hi
      }
      ms.marketBidUsd != null && ms.marketAskUsd != null -> {
        val oldBid = ms.marketBidUsd
        val oldAsk = ms.marketAskUsd
        if (oldAsk >= oldBid && price in oldBid..oldAsk) {
          oldBid to oldAsk
        } else if (oldAsk > oldBid) {
          val halfSpread = ((oldAsk - oldBid) / 2.0).coerceAtMost(price * 0.02)
          (price - halfSpread).coerceAtLeast(0.0) to (price + halfSpread)
        } else {
          null to null
        }
      }
      else -> null to null
    }

    return ms.copy(
      lastSeenOz = price,
      marketBidUsd = resolvedBid,
      marketAskUsd = resolvedAsk,
    )
  }

  fun updateOhlcWithLivePrice(bar: OhlcBar?, livePrice: Double): OhlcBar? {
    if (bar == null || !livePrice.isFinite() || livePrice <= 0.0) return bar
    return bar.copy(
      highUsd = max(bar.highUsd, livePrice),
      lowUsd = minOf(bar.lowUsd, livePrice),
      closeUsd = livePrice,
    )
  }

  fun updateOhlcSeriesWithLivePrice(series: List<OhlcBar>, livePrice: Double): List<OhlcBar> {
    if (!livePrice.isFinite() || livePrice <= 0.0) return series
    if (series.isEmpty()) return series
    val updatedLast = updateOhlcWithLivePrice(series.last(), livePrice) ?: return series
    return series.dropLast(1) + updatedLast
  }

  fun extractOhlcSeriesFromBars(
    bars: List<OhlcBar>,
    minPrice: Double,
    maxPrice: Double,
    groupSize: Int = 1,
    maxCandles: Int = 48,
  ): List<OhlcBar> {
    val valid = bars.filter { bar ->
      bar.openUsd.isFinite() && bar.openUsd in minPrice..maxPrice &&
        bar.highUsd.isFinite() && bar.highUsd in minPrice..maxPrice &&
        bar.lowUsd.isFinite() && bar.lowUsd in minPrice..maxPrice &&
        bar.closeUsd.isFinite() && bar.closeUsd in minPrice..maxPrice &&
        bar.highUsd >= bar.lowUsd
    }
    if (valid.isEmpty()) return emptyList()
    val step = groupSize.coerceAtLeast(1)
    val grouped = if (step == 1) {
      valid
    } else {
      val tailOffset = valid.size % step
      val aligned = if (tailOffset == 0) valid else valid.drop(tailOffset)
      val chunks = aligned.chunked(step).ifEmpty { listOf(valid.takeLast(step)) }
      chunks.map { chunk ->
        val open = chunk.first().openUsd
        val close = chunk.last().closeUsd
        val high = max(max(open, close), chunk.maxOf { it.highUsd })
        val low = minOf(minOf(open, close), chunk.minOf { it.lowUsd })
        OhlcBar(
          openUsd = open,
          highUsd = high,
          lowUsd = low,
          closeUsd = close,
          timestampMs = chunk.last().timestampMs,
        )
      }
    }
    return grouped.takeLast(maxCandles.coerceAtLeast(1))
  }

  fun extractLatestOhlcFromBars(
    bars: List<OhlcBar>,
    minPrice: Double,
    maxPrice: Double,
    groupSize: Int = 1,
  ): OhlcBar? {
    val valid = bars.filter { bar ->
      bar.openUsd.isFinite() && bar.openUsd in minPrice..maxPrice &&
        bar.highUsd.isFinite() && bar.highUsd in minPrice..maxPrice &&
        bar.lowUsd.isFinite() && bar.lowUsd in minPrice..maxPrice &&
        bar.closeUsd.isFinite() && bar.closeUsd in minPrice..maxPrice &&
        bar.highUsd >= bar.lowUsd
    }
    if (valid.isEmpty()) return null
    val takeCount = groupSize.coerceAtLeast(1)
    val slice = valid.takeLast(takeCount)
    val open = slice.first().openUsd
    val close = slice.last().closeUsd
    val high = max(max(open, close), slice.maxOf { it.highUsd })
    val low = minOf(minOf(open, close), slice.minOf { it.lowUsd })
    return OhlcBar(
      openUsd = open,
      highUsd = high,
      lowUsd = low,
      closeUsd = close,
      timestampMs = slice.last().timestampMs,
    )
  }

  fun buildOhlcSnapshotUi(
    bar: OhlcBar?,
    liveSpotUsd: Double?,
    fxRate: Double?,
    decimals: Int,
    timeframeLabel: String,
    sourceLabel: String = "",
    isLoading: Boolean = false,
  ): OhlcSnapshotUi {
    val validFx = fxRate?.takeIf { it.isFinite() && it > 0.0 }
    val spot = liveSpotUsd?.takeIf { it.isFinite() && it > 0.0 }

    val openVal = bar?.openUsd?.takeIf { it.isFinite() && it > 0.0 } ?: spot
    val closeVal = spot ?: bar?.closeUsd?.takeIf { it.isFinite() && it > 0.0 }

    val rawHigh = bar?.highUsd?.takeIf { it.isFinite() && it > 0.0 }
    val rawLow = bar?.lowUsd?.takeIf { it.isFinite() && it > 0.0 }

    val highVal = listOfNotNull(rawHigh, openVal, closeVal).maxOrNull()
    val lowVal = listOfNotNull(rawLow, openVal, closeVal).minOrNull()

    fun fmtUsd(v: Double?): String =
      if (v != null && v.isFinite() && v > 0.0) "$${MarketTimeUtils.formatNumber(v, decimals)}" else "—"

    fun fmtIqd(v: Double?): String =
      if (v != null && v.isFinite() && v > 0.0 && validFx != null) "${MarketTimeUtils.formatNumber(v * validFx, 0)} د.ع" else ""

    var changeSign = 0
    var changePctText = ""
    if (openVal != null && closeVal != null && openVal > 0.0) {
      val diff = closeVal - openVal
      val pct = (diff / openVal) * 100.0
      changeSign = when {
        pct > 0.005 -> 1
        pct < -0.005 -> -1
        else -> 0
      }
      val sign = if (changeSign > 0) "+" else if (changeSign < 0) "-" else ""
      changePctText = "$sign${MarketTimeUtils.formatNumber(abs(pct), 2)}%"
    }

    return OhlcSnapshotUi(
      openUsdText = fmtUsd(openVal),
      openIqdText = fmtIqd(openVal),
      highUsdText = fmtUsd(highVal),
      highIqdText = fmtIqd(highVal),
      lowUsdText = fmtUsd(lowVal),
      lowIqdText = fmtIqd(lowVal),
      closeUsdText = fmtUsd(closeVal),
      closeIqdText = fmtIqd(closeVal),
      changeSign = changeSign,
      changePctText = changePctText,
      timeframeLabel = timeframeLabel,
      sourceLabel = sourceLabel,
      isLoading = isLoading && openVal == null,
    )
  }

  fun computeGoldSilverRatio(goldMs: MetalState, silverMs: MetalState): Double? {
    val goldOz = MarketTimeUtils.parsePositive(goldMs.ozInput) ?: return null
    val silverOz = MarketTimeUtils.parsePositive(silverMs.ozInput) ?: return null
    if (silverOz <= 0.0) return null
    return goldOz / silverOz
  }

  fun computeGramTable(metal: MetalType, ms: MetalState, fxRate: Double?): List<GramTableRow> {
    val validFx = fxRate?.takeIf { it.isFinite() && it > 0.0 }
    val curOz = MarketTimeUtils.parsePositive(ms.ozInput)
    val gramBaseUsd = curOz?.div(TROY_OUNCE_GRAMS)
    val dec = metal.decimals

    return metal.grades.map { grade ->
      val pctDecimals = if (grade.value == "999.9") 2 else 1
      val pctText = "${MarketTimeUtils.formatNumber(grade.purity * 100.0, pctDecimals)}%"

      val valUsd = gramBaseUsd?.times(grade.purity)
      val valIqd = if (valUsd != null && validFx != null) valUsd * validFx else null

      GramTableRow(
        grade = grade,
        purityPctText = pctText,
        usdPerGramText = if (valUsd != null) MarketTimeUtils.formatNumber(valUsd, dec) else "—",
        iqdPerGramText = if (valIqd != null) MarketTimeUtils.formatNumber(valIqd, 0) else "—",
      )
    }
  }

  fun computePopularKarats(
    metal: MetalType,
    ms: MetalState,
    fxRate: Double?,
  ): List<PopularKaratUi> {
    val validFx = fxRate?.takeIf { it.isFinite() && it > 0.0 }
    val curOz = MarketTimeUtils.parsePositive(ms.ozInput)
    val gramBaseUsd = curOz?.div(TROY_OUNCE_GRAMS)
    val dec = metal.decimals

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

      var benchLabel: String? = null
      var benchUsd: String? = null
      var benchIqd: String? = null
      if (metal == MetalType.GOLD && grade.value == "21") {
        benchLabel = "المثقال (5 غ)"
        benchUsd = usdPerG?.let { "$${MarketTimeUtils.formatNumber(it * 5.0, 2)}" } ?: "—"
        benchIqd = iqdPerG?.let { "${MarketTimeUtils.formatNumber(it * 5.0, 0)} د.ع" } ?: ""
      } else if (metal == MetalType.GOLD && grade.value == "24") {
        benchLabel = "أونصة (31.103 غ)"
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
    val subIqd = if (metalIqd != null && !mkMissingFx) (metalIqd + (mkTotIqd ?: 0.0)).takeIf { it.isFinite() } else null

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
        "السبريد / الهامش (${MarketTimeUtils.formatCleanDecimal(spVal, 3)}%):"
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
      val rawWTxt = MarketTimeUtils.formatCleanDecimal(rawW, 4)
      val wtTxt = if (ms.weightUnit == WeightUnit.GRAM) {
        "$rawWTxt غ"
      } else {
        "$rawWTxt ${ms.weightUnit.shortLabel} (${MarketTimeUtils.formatCleanDecimal(weightInGrams, 3)} غ)"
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
      "${MarketTimeUtils.formatCleanDecimal(rawW, 4)} ${ms.weightUnit.shortLabel}"
    } else ""

    val markupUsd = if (mkTotUsd != null && spTotUsd != null && (hasMkInput || hasSpreadInput)) {
      (mkTotUsd + spTotUsd).takeIf { it.isFinite() }
    } else null
    val markupIqd = if (markupUsd != null && validFx != null && !anyMissingFx) (markupUsd * validFx).takeIf { it.isFinite() } else null
    val markupPctText = if (markupUsd != null && metalUsd != null && metalUsd > 0.0) {
      "+${MarketTimeUtils.formatNumber((markupUsd / metalUsd) * 100.0, 2)}%"
    } else ""

    val roundTripUsd = if (totUsd != null && bidUsd != null && hasSpreadInput) {
      max(0.0, totUsd - bidUsd).takeIf { it.isFinite() }
    } else null
    val roundTripIqd = if (roundTripUsd != null && validFx != null && !anyMissingFx) (roundTripUsd * validFx).takeIf { it.isFinite() } else null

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
      jewelerMarkupUsdText = when {
        markupUsd != null -> "$${MarketTimeUtils.formatNumber(markupUsd, 2)}"
        anyMissingFx -> "بحاجة لسعر الصرف"
        else -> "$0.00"
      },
      jewelerMarkupIqdText = if (markupIqd != null) "${MarketTimeUtils.formatNumber(markupIqd, 0)} د.ع" else "",
      jewelerMarkupPctText = markupPctText,
      roundTripDiffUsdText = if (roundTripUsd != null) "$${MarketTimeUtils.formatNumber(roundTripUsd, 2)}" else "$0.00",
      roundTripDiffIqdText = if (roundTripIqd != null) "${MarketTimeUtils.formatNumber(roundTripIqd, 0)} د.ع" else "",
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
  ): ReverseBudgetResult {
    val validFx = fxRate?.takeIf { it.isFinite() && it > 0.0 }
    val oz = MarketTimeUtils.parsePositive(ms.ozInput) ?: return ReverseBudgetResult()
    val budget = MarketTimeUtils.parsePositive(ms.budgetInput) ?: return ReverseBudgetResult()

    val mkVal = MarketTimeUtils.parseNonNegative(ms.makingFeeInput) ?: 0.0
    val spVal = MarketTimeUtils.parseNonNegative(ms.spreadInput) ?: 0.0
    val needsFxForMaking = mkVal > 0.0 && ms.makingCurrency == MakingCurrency.IQD
    val needsFxForSpread = spVal > 0.0 && ms.spreadMode == SpreadMode.AMOUNT && ms.spreadCurrency == MakingCurrency.IQD
    if ((ms.budgetCurrency == MakingCurrency.IQD || needsFxForMaking || needsFxForSpread) && validFx == null) {
      return ReverseBudgetResult(needsFxWarning = true)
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

    return ReverseBudgetResult(
      isValid = isValidResult,
      gramsText = "${MarketTimeUtils.formatNumber(grams, 2)} غ",
      mithqalText = "${MarketTimeUtils.formatNumber(mithqals, 2)} مثقال",
      ouncesText = "${MarketTimeUtils.formatNumber(ounces, 3)} أونصة",
      budgetUsdEquivalentText = budgetEqText,
      isBelowFixedMakingFee = budgetUsd > 0.0 && (mkFixedUsd > 0.0 || spFixedUsd > 0.0) && netAfterFixedUsd <= 0.0,
    )
  }

  fun computeCurrencyConversion(
    amountInput: String,
    fxRate: Double?,
    isUsdToIqd: Boolean,
  ): CurrencyConversionResult {
    val validFx = fxRate?.takeIf { it.isFinite() && it > 0.0 } ?: return CurrencyConversionResult()
    val rawAmount = MarketTimeUtils.parsePositive(amountInput)
    val per100 = "${MarketTimeUtils.formatNumber(validFx * 100.0, 0)} د.ع"
    if (rawAmount == null) {
      return CurrencyConversionResult(
        isValid = false,
        usdText = "—",
        iqdText = "—",
        perHundredUsdText = per100,
      )
    }
    return if (isUsdToIqd) {
      val iqd = rawAmount * validFx
      CurrencyConversionResult(
        isValid = true,
        usdText = "$${MarketTimeUtils.formatNumber(rawAmount, 2)}",
        iqdText = "${MarketTimeUtils.formatNumber(iqd, 0)} د.ع",
        perHundredUsdText = per100,
      )
    } else {
      val usd = rawAmount / validFx
      CurrencyConversionResult(
        isValid = true,
        usdText = "$${MarketTimeUtils.formatNumber(usd, 2)}",
        iqdText = "${MarketTimeUtils.formatNumber(rawAmount, 0)} د.ع",
        perHundredUsdText = per100,
      )
    }
  }
}
