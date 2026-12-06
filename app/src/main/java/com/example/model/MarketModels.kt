package com.example.model

const val TROY_OUNCE_GRAMS = 31.1034768

enum class MetalType(
  val symbol: String,
  val arabicName: String,
  val ozLabel: String,
  val tableTitle: String,
  val tableHint: String,
  val gradeColumnLabel: String,
  val pieceTitle: String,
  val gradeLabel: String,
  val pureLabel: String,
  val defaultGrade: String,
  val defaultCmpGrade: String,
  val decimals: Int,
  val deltaThreshold: Double,
) {
  GOLD(
    symbol = "XAU",
    arabicName = "الذهب",
    ozLabel = "سعر أونصة الذهب بالدولار",
    tableTitle = "سعر الغرام لكل عيار",
    tableHint = "عيارات الذهب المعتمدة (24، 22، 21، 18، 9) مع الفارق مقابل الإغلاق السابق.",
    gradeColumnLabel = "العيار",
    pieceTitle = "قيمة قطعة ذهب",
    gradeLabel = "العيار",
    pureLabel = "الذهب الخالص (عيار 24):",
    defaultGrade = "21",
    defaultCmpGrade = "21",
    decimals = 2,
    deltaThreshold = 0.005,
  ),
  SILVER(
    symbol = "XAG",
    arabicName = "الفضة",
    ozLabel = "سعر أونصة الفضة بالدولار",
    tableTitle = "سعر الغرام حسب النقاوة",
    tableHint = "عيارات الفضة الخمسة المعتمدة (999.9، 999، 925، 900، 800) مع الفارق مقابل الإغلاق السابق.",
    gradeColumnLabel = "النقاوة",
    pieceTitle = "قيمة قطعة / سبيكة فضة",
    gradeLabel = "درجة النقاوة",
    pureLabel = "الفضة الخالصة (999):",
    defaultGrade = "925",
    defaultCmpGrade = "925",
    decimals = 3,
    deltaThreshold = 0.0005,
  );

  val grades: List<GradeSpec> by lazy {
    when (this) {
      GOLD -> listOf(24, 22, 21, 18, 9).map { k ->
        val pct = (k.toDouble() / 24.0) * 100.0
        val pctStr = String.format(java.util.Locale.US, "%.1f", pct)
        GradeSpec(
          value = k.toString(),
          label = k.toString(),
          shortOpt = "عيار $k",
          optionLabel = "عيار $k ($pctStr%)",
          purity = k.toDouble() / 24.0,
          isHot = k in listOf(24, 22, 21, 18),
        )
      }
      SILVER -> listOf(
        GradeSpec("999.9", "999.9", "نقاوة 999.9", "999.9 — سبائك سويسرية فائقة النقاء", 0.9999, true),
        GradeSpec("999", "999", "نقاوة 999", "999 — فضة خالصة (Fine)", 0.999, true),
        GradeSpec("925", "925", "نقاوة 925", "925 — إسترليني (Sterling)", 0.925, true),
        GradeSpec("900", "900", "نقاوة 900", "900 — مسكوكات / عملات", 0.900, true),
        GradeSpec("800", "800", "نقاوة 800", "800 — فضة تركية / مشغولات", 0.800, false),
      )
    }
  }

  val chips: List<WeightChipSpec> by lazy {
    when (this) {
      GOLD -> listOf(
        WeightChipSpec("1", WeightUnit.GRAM, "1 غ"),
        WeightChipSpec("1", WeightUnit.MITHQAL, "1 مثقال (5 غ)"),
        WeightChipSpec("10", WeightUnit.GRAM, "10 غ"),
        WeightChipSpec("0.5", WeightUnit.TROY_OZ, "نصف أونصة"),
        WeightChipSpec("1", WeightUnit.TROY_OZ, "1 أونصة"),
      )
      SILVER -> listOf(
        WeightChipSpec("10", WeightUnit.GRAM, "10 غ"),
        WeightChipSpec("1", WeightUnit.TROY_OZ, "1 أونصة"),
        WeightChipSpec("100", WeightUnit.GRAM, "100 غ"),
        WeightChipSpec("500", WeightUnit.GRAM, "500 غ"),
        WeightChipSpec("1", WeightUnit.KILOGRAM, "1 كغم"),
      )
    }
  }
}

enum class WeightUnit(val factorGrams: Double, val shortLabel: String, val fullLabel: String) {
  GRAM(1.0, "غ", "غرام (g)"),
  TROY_OZ(TROY_OUNCE_GRAMS, "أونصة", "أونصة تروية (oz)"),
  KILOGRAM(1000.0, "كغم", "كيلوغرام (kg)"),
  MITHQAL(5.0, "مثقال", "مثقال عراقي (5 غ)"),
  TOLA(11.6638038, "تولة", "تولة (11.664 غ)"),
}

enum class MakingType(val label: String) {
  PER_GRAM("لكل غرام"),
  TOTAL("شامل"),
}

enum class MakingCurrency(val symbol: String) {
  USD("$"),
  IQD("د.ع"),
}

enum class SpreadMode(val label: String, val shortLabel: String) {
  PERCENT("نسبة مئوية (%)", "%"),
  AMOUNT("مبلغ رقمي", "$ / د.ع"),
}

enum class FxSource(
  val title: String,
  val badge: String,
  val note: String,
  val presetRate: String?,
) {
  MARKET(
    title = "سعر السوق / البورصة (تقديري سوقي)",
    badge = "السوق المحلي",
    note = "مرجع السوق الموازي وبورصة الكفاح (قابل للتعديل اليدوي)",
    presetRate = "1671",
  ),
  FX_API(
    title = "مؤشر الفوركس العالمي (USD/IQD)",
    badge = "مؤشر FX",
    note = "المصدر: مؤشر سعر الصرف العالمي USD/IQD",
    presetRate = null,
  ),
  OFFICIAL(
    title = "السعر الرسمي المرجعي (CBI)",
    badge = "مرجع رسمي",
    note = "السعر المرجعي الرسمي للبنك المركزي (قابل للتعديل اليدوي)",
    presetRate = "1510",
  ),
  MANUAL(
    title = "إدخال يدوي مخصص",
    badge = "يدوي مخصص",
    note = "إدخال يدوي مباشر من قِبل المستخدم",
    presetRate = null,
  ),
}

enum class ChartTimeframe(val label: String, val statusLabel: String) {
  LIVE("مباشر", "مباشر (آخر 45 نقطة)"),
  ONE_HOUR("1س", "حركة السوق (آخر ساعة)"),
  FOUR_HOURS("4س", "حركة السوق (آخر 4 ساعات)"),
  DAY("اليوم", "أداء السوق (الجلسة اليومية)"),
  WEEK("أسبوعي", "أداء السوق (آخر أسبوع تداول)"),
}

enum class ChartBaseline(val label: String) {
  OPEN("الافتتاح"),
  PREV_CLOSE("الإغلاق السابق"),
}

enum class ConnectionMode {
  LOADING,
  ONLINE,
  OFFLINE,
  MANUAL_PAUSED,
}

data class GradeSpec(
  val value: String,
  val label: String,
  val shortOpt: String,
  val optionLabel: String,
  val purity: Double,
  val isHot: Boolean,
)

data class WeightChipSpec(
  val weight: String,
  val unit: WeightUnit,
  val label: String,
)

data class PricePoint(
  val priceUsd: Double,
  val timestampMs: Long,
)

data class MetalState(
  val ozInput: String = "",
  val prevCloseOzInput: String = "",
  val prevCloseAuto: Boolean = true,
  val weeklyPrevCloseOzInput: String = "",
  val weeklyPrevCloseAuto: Boolean = true,
  val cmpGradeVal: String = "21",
  val wtInput: String = "",
  val weightUnit: WeightUnit = WeightUnit.GRAM,
  val gradeVal: String = "21",
  val makingFeeInput: String = "",
  val makingType: MakingType = MakingType.PER_GRAM,
  val makingCurrency: MakingCurrency = MakingCurrency.USD,
  val spreadInput: String = "",
  val spreadMode: SpreadMode = SpreadMode.PERCENT,
  val spreadScope: MakingType = MakingType.PER_GRAM,
  val spreadCurrency: MakingCurrency = MakingCurrency.USD,
  val budgetInput: String = "",
  val budgetCurrency: MakingCurrency = MakingCurrency.IQD,
  val dayKey: String = "",
  val openOz: Double? = null,
  val highOz: Double? = null,
  val lowOz: Double? = null,
  val lastSeenOz: Double? = null,
  val marketBidUsd: Double? = null,
  val marketAskUsd: Double? = null,
  val series: List<PricePoint> = emptyList(),
  val weekKey: String = "",
  val weeklyOpenOz: Double? = null,
  val weeklyPrevCloseOz: Double? = null,
  val weeklyHighOz: Double? = null,
  val weeklyLowOz: Double? = null,
  val weeklySeries: List<PricePoint> = emptyList(),
  val weeklyHistorySource: String = "",
  val weeklyHistorySyncedAtMs: Long = 0L,
  val intradaySeries: List<PricePoint> = emptyList(),
  val intradayHistorySource: String = "",
  val intradayHistorySyncedAtMs: Long = 0L,
)

data class CachedMarketSnapshot(
  val goldOzUsd: Double? = null,
  val silverOzUsd: Double? = null,
  val goldPrevCloseUsd: Double? = null,
  val silverPrevCloseUsd: Double? = null,
  val goldOpenUsd: Double? = null,
  val silverOpenUsd: Double? = null,
  val usdToIqdApi: Double? = null,
  val goldSource: String? = null,
  val silverSource: String? = null,
  val fetchedAtMillis: Long = 0L,
  val fetchedAtFormatted: String = "",
) {
  val hasAnyPrice: Boolean
    get() = goldOzUsd != null || silverOzUsd != null
}

data class SavedValuationItem(
  val id: String,
  val timestampMs: Long,
  val timestampFormatted: String,
  val metal: MetalType,
  val gradeLabel: String,
  val weightSummary: String,
  val totalUsdText: String,
  val totalIqdText: String,
  val fullSummary: String,
)

data class ReverseBudgetResult(
  val isValid: Boolean = false,
  val gramsText: String = "—",
  val mithqalText: String = "—",
  val ouncesText: String = "—",
  val budgetUsdEquivalentText: String? = null,
  val needsFxWarning: Boolean = false,
  val isBelowFixedMakingFee: Boolean = false,
)

data class PersistedAppState(
  val activeMetal: MetalType = MetalType.GOLD,
  val autoSync: Boolean = true,
  val pollSec: Int = 5,
  val chartTimeframe: ChartTimeframe = ChartTimeframe.LIVE,
  val chartBaseline: ChartBaseline = ChartBaseline.OPEN,
  val fxAuto: Boolean = true,
  val fxSource: FxSource = FxSource.MARKET,
  val lastSyncTime: String = "",
  val fxInput: String = "1671",
  val fxApiRate: String = "",
  val gold: MetalState = MetalState(
    cmpGradeVal = MetalType.GOLD.defaultCmpGrade,
    gradeVal = MetalType.GOLD.defaultGrade,
  ),
  val silver: MetalState = MetalState(
    cmpGradeVal = MetalType.SILVER.defaultCmpGrade,
    gradeVal = MetalType.SILVER.defaultGrade,
  ),
  val savedValuations: List<SavedValuationItem> = emptyList(),
)

data class MetalQuote(
  val priceUsd: Double,
  val prevCloseUsd: Double? = null,
  val openUsd: Double? = null,
  val bidUsd: Double? = null,
  val askUsd: Double? = null,
  val source: String,
)

data class WeeklyChartHistory(
  val points: List<PricePoint>,
  val openPriceUsd: Double? = null,
  val prevClosePriceUsd: Double? = null,
  val latestDayOpenUsd: Double? = null,
  val dayHighUsd: Double? = null,
  val dayLowUsd: Double? = null,
  val weeklyHighUsd: Double? = null,
  val weeklyLowUsd: Double? = null,
  val source: String,
  val isFuturesBasis: Boolean = false,
)

data class ChartBaselines(
  val sessionOpen: Double?,
  val sessionClose: Double?,
  val openLabel: String,
  val closeLabel: String,
)

data class MarketSessionInfo(
  val isOpen: Boolean,
  val badgeText: String,
  val phaseDescription: String,
  val iraqClockText: String,
  val openIraqLabel: String = "الإثنين 01:00 ص (بغداد)",
  val openUtcLabel: String = "Sun 22:00 UTC (الافتتاح الأسبوعي)",
  val closeIraqLabel: String = "السبت 01:00 ص (بغداد)",
  val closeUtcLabel: String = "Fri 22:00 UTC (الإغلاق الأسبوعي)",
)

data class GramTableRow(
  val grade: GradeSpec,
  val purityPctText: String,
  val usdPerGramText: String,
  val usdDeltaText: String?,
  val usdDeltaSign: Int,
  val iqdPerGramText: String,
  val iqdDeltaText: String?,
  val iqdDeltaSign: Int,
)

data class GramComparisonUi(
  val prevUsdText: String,
  val prevIqdText: String,
  val nowUsdText: String,
  val nowIqdText: String,
  val diffUsdText: String,
  val diffIqdText: String,
  val trendSign: Int,
)

data class OunceComparisonSideUi(
  val refUsdText: String = "—",
  val refIqdText: String = "",
  val diffUsdText: String = "—",
  val diffPctText: String = "",
  val diffIqdText: String = "",
  val trendSign: Int = 0,
)

data class OuncePerformanceUi(
  val curUsdText: String = "—",
  val curIqdText: String = "",
  val dailyOpenUsdText: String = "—",
  val dailyOpenIqdText: String = "",
  val dailyCloseUsdText: String = "—",
  val dailyCloseIqdText: String = "",
  val dailyOpenVsClose: OunceComparisonSideUi = OunceComparisonSideUi(),
  val vsOpen: OunceComparisonSideUi = OunceComparisonSideUi(),
  val vsPrevClose: OunceComparisonSideUi = OunceComparisonSideUi(),
  val weeklyOpenUsdText: String = "—",
  val weeklyOpenIqdText: String = "",
  val weeklyCloseUsdText: String = "—",
  val weeklyCloseIqdText: String = "",
  val weeklyOpenVsClose: OunceComparisonSideUi = OunceComparisonSideUi(),
  val vsWeeklyOpen: OunceComparisonSideUi = OunceComparisonSideUi(),
  val vsWeeklyPrevClose: OunceComparisonSideUi = OunceComparisonSideUi(),
  val weeklyHighUsdText: String = "—",
  val weeklyLowUsdText: String = "—",
)

data class PieceBreakdownUi(
  val preUsdText: String = "—",
  val preIqdText: String = "",
  val postUsdText: String = "—",
  val postIqdText: String = "",
  val askWithSpreadUsdText: String = "—",
  val askWithSpreadIqdText: String = "",
  val bidTotalUsdText: String = "—",
  val bidTotalIqdText: String = "",
  val spreadDetailLabel: String? = null,
  val spreadDetailText: String? = null,
  val spreadAmountUsd: Double = 0.0,
  val hasSpread: Boolean = false,
  val totalLabel: String = "السعر الإجمالي",
  val totalUsdText: String = "—",
  val totalIqdText: String = "",
  val equivalentGramsText: String? = null,
  val pureGramsLabel: String? = null,
  val pureGramsText: String? = null,
  val fineOzText: String? = null,
  val mithqalEqText: String? = null,
  val makingDetailText: String? = null,
  val gradeLabelShort: String = "",
  val weightSummaryShort: String = "",
  val invoiceSummary: String = "",
  val unitEquivalents: List<UnitEquivalentUi> = emptyList(),
)

data class UnitEquivalentUi(
  val unit: WeightUnit,
  val shortLabel: String,
  val valueText: String,
)

data class PopularKaratUi(
  val grade: GradeSpec,
  val subtitle: String,
  val usdPerGramText: String,
  val iqdPerGramText: String,
  val deltaText: String?,
  val deltaSign: Int,
  val benchmarkLabel: String? = null,
  val benchmarkUsdText: String? = null,
  val benchmarkIqdText: String? = null,
  val isFlagship: Boolean = false,
)

data class PricePulse(
  val goldDirection: Int = 0,
  val silverDirection: Int = 0,
)
