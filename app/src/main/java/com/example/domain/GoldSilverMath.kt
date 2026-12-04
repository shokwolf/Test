package com.example.domain

import com.example.model.GramComparisonUi
import com.example.model.GramTableRow
import com.example.model.MakingCurrency
import com.example.model.MakingType
import com.example.model.MetalState
import com.example.model.MetalType
import com.example.model.PieceBreakdownUi
import com.example.model.PricePoint
import com.example.model.TROY_OUNCE_GRAMS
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
    val isNewDay = updated.dayKey != sessionKey || updated.openOz == null || updated.openOz?.isFinite() != true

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
      val existingOpen = updated.openOz!!
      val firstSeriesPrice = updated.series.firstOrNull()?.priceUsd
      val openWasGuessed = firstSeriesPrice != null && abs(existingOpen - firstSeriesPrice) < 0.01
      val openVal = if (apiOpen != null && apiOpen.isFinite() && apiOpen > 0.0 && (updated.series.size <= 2 || openWasGuessed)) {
        apiOpen
      } else {
        existingOpen
      }
      val highVal = max(max(updated.highOz ?: price, price), openVal)
      val lowVal = min(min(updated.lowOz ?: price, price), openVal)
      updated = updated.copy(openOz = openVal, highOz = highVal, lowOz = lowVal)
    }

    if (updated.prevCloseAuto) {
      if (apiPrevClose != null && apiPrevClose.isFinite() && apiPrevClose > 0.0) {
        updated = updated.copy(prevCloseOzInput = MarketTimeUtils.formatFixedInput(apiPrevClose, 2))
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

    return updated.copy(lastSeenOz = price, series = nextSeries)
  }

  fun effectivePrevCloseOz(ms: MetalState): Double? {
    MarketTimeUtils.parsePositive(ms.prevCloseOzInput)?.let { return it }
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

    if (hasMkInput && mkVal != null && weightInGrams != null) {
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
    val taxUsd = if (subUsd != null && hasTaxInput && taxPct != null) subUsd * (taxPct / 100.0) else 0.0
    val totUsd = subUsd?.plus(taxUsd)

    val metalIqd = if (fxRate != null && metalUsd != null) metalUsd * fxRate else null
    val subIqd = if (metalIqd != null) metalIqd + (mkTotIqd ?: 0.0) else null
    val taxIqd = if (subIqd != null && hasTaxInput && taxPct != null) subIqd * (taxPct / 100.0) else 0.0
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

    val taxDetailLabel = if (hasTaxInput && taxPct != null) "الضريبة (${MarketTimeUtils.formatNumber(taxPct, 1)}%):" else null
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
        if (hasTaxInput && taxPct != null) {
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

    if (ms.budgetCurrency == MakingCurrency.IQD && fxRate == null) {
      return com.example.model.ReverseBudgetResult(needsFxWarning = true)
    }

    val budgetUsd = if (ms.budgetCurrency == MakingCurrency.USD) budget else budget / fxRate!!
    val grade = metal.grades.find { it.value == ms.gradeVal }
      ?: metal.grades.find { it.value == metal.defaultGrade }
      ?: metal.grades.first()

    val rawUsdPerGram = (oz / TROY_OUNCE_GRAMS) * grade.purity
    val taxMultiplier = 1.0 + ((MarketTimeUtils.parseNonNegative(ms.taxInput) ?: 0.0) / 100.0)
    val mkVal = MarketTimeUtils.parseNonNegative(ms.makingFeeInput) ?: 0.0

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

    return com.example.model.ReverseBudgetResult(
      isValid = grams > 0.0,
      gramsText = "${MarketTimeUtils.formatNumber(grams, 2)} غ",
      mithqalText = "${MarketTimeUtils.formatNumber(mithqals, 2)} مثقال",
      ouncesText = "${MarketTimeUtils.formatNumber(ounces, 3)} أونصة",
      budgetUsdEquivalentText = if (ms.budgetCurrency == MakingCurrency.IQD) {
        "يعادل $${MarketTimeUtils.formatNumber(budgetUsd, 2)}"
      } else if (fxRate != null) {
        "يعادل ${MarketTimeUtils.formatNumber(budgetUsd * fxRate, 0)} د.ع"
      } else null,
    )
  }
}
