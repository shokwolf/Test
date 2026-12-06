(() => {
  "use strict";

  const TROY_OUNCE_GRAMS = 31.1034768;
  const STORAGE_KEY = "gold_silver_calc_pwa_v1";
  const CACHE_KEY = "gold_silver_calc_pwa_cache_v1";

  const WEIGHT_FACTORS = {
    GRAM: { factor: 1.0, short: "غ" },
    TROY_OZ: { factor: TROY_OUNCE_GRAMS, short: "أونصة" },
    KILOGRAM: { factor: 1000.0, short: "كغم" },
    MITHQAL: { factor: 5.0, short: "مثقال" },
    TOLA: { factor: 11.6638038, short: "تولة" }
  };

  const FX_SOURCES = {
    MARKET: {
      badge: "السوق المحلي",
      note: "مرجع السوق الموازي وبورصة الكفاح (قابل للتعديل اليدوي)",
      preset: "1671"
    },
    FX_API: {
      badge: "مؤشر FX",
      note: "المصدر: مؤشر سعر الصرف العالمي USD/IQD",
      preset: null
    },
    OFFICIAL: {
      badge: "مرجع رسمي",
      note: "السعر المرجعي الرسمي للبنك المركزي (قابل للتعديل اليدوي)",
      preset: "1510"
    },
    MANUAL: {
      badge: "يدوي مخصص",
      note: "إدخال يدوي مباشر من قِبل المستخدم",
      preset: null
    }
  };

  const METALS = {
    GOLD: {
      symbol: "XAU",
      arabicName: "الذهب",
      ozLabel: "سعر أونصة الذهب بالدولار",
      tableTitle: "سعر الغرام لكل عيار",
      tableHint: "العيارات المعتمدة (24 و22 و21 و18 و9) مع الفارق مقابل الإغلاق السابق. اضغط على أي عيار لفتحه في الحاسبة.",
      gradeCol: "العيار",
      pieceTitle: "قيمة قطعة ذهب",
      gradeLabel: "العيار",
      pureLabel: "الذهب الخالص (عيار 24):",
      stamp: "◆ AU 999.9 FINE GOLD",
      defaultGrade: "21",
      decimals: 2,
      thresh: 0.005,
      grades: [24, 22, 21, 18, 9].map((k) => {
        const pct = ((k / 24) * 100).toFixed(1);
        return {
          value: String(k),
          label: String(k),
          shortOpt: `عيار ${k}`,
          optionLabel: `عيار ${k} (${pct}%)`,
          purity: k / 24,
          hot: [24, 22, 21, 18].includes(k)
        };
      }),
      chips: [
        { weight: "1", unit: "GRAM", label: "1 غ" },
        { weight: "1", unit: "MITHQAL", label: "1 مثقال (5 غ)" },
        { weight: "10", unit: "GRAM", label: "10 غ" },
        { weight: "0.5", unit: "TROY_OZ", label: "نصف أونصة" },
        { weight: "1", unit: "TROY_OZ", label: "1 أونصة" }
      ]
    },
    SILVER: {
      symbol: "XAG",
      arabicName: "الفضة",
      ozLabel: "سعر أونصة الفضة بالدولار",
      tableTitle: "سعر الغرام حسب النقاوة",
      tableHint: "العيارات المعتمدة (999.9 و999 و925 و900 و800) مع الفارق مقابل الإغلاق السابق. اضغط على أي نقاوة لفتحها في الحاسبة.",
      gradeCol: "النقاوة",
      pieceTitle: "قيمة قطعة / سبيكة فضة",
      gradeLabel: "درجة النقاوة",
      pureLabel: "الفضة الخالصة (999):",
      stamp: "◆ AG 999.9 FINE SILVER",
      defaultGrade: "925",
      decimals: 3,
      thresh: 0.0005,
      grades: [
        { value: "999.9", label: "999.9", shortOpt: "نقاوة 999.9", optionLabel: "999.9 — سبائك فائقة النقاء", purity: 0.9999, hot: true },
        { value: "999", label: "999", shortOpt: "نقاوة 999", optionLabel: "999 — فضة خالصة (Fine)", purity: 0.999, hot: true },
        { value: "925", label: "925", shortOpt: "نقاوة 925", optionLabel: "925 — إسترليني (Sterling)", purity: 0.925, hot: true },
        { value: "900", label: "900", shortOpt: "نقاوة 900", optionLabel: "900 — مسكوكات / عملات", purity: 0.900, hot: true },
        { value: "800", label: "800", shortOpt: "نقاوة 800", optionLabel: "800 — فضة تركية / مشغولات", purity: 0.800, hot: false }
      ],
      chips: [
        { weight: "10", unit: "GRAM", label: "10 غ" },
        { weight: "1", unit: "TROY_OZ", label: "1 أونصة" },
        { weight: "100", unit: "GRAM", label: "100 غ" },
        { weight: "500", unit: "GRAM", label: "500 غ" },
        { weight: "1", unit: "KILOGRAM", label: "1 كغم" }
      ]
    }
  };

  function defaultMetalState(metalKey) {
    const def = METALS[metalKey].defaultGrade;
    return {
      ozInput: "",
      prevCloseOzInput: "",
      prevCloseAuto: true,
      weeklyPrevCloseOzInput: "",
      weeklyPrevCloseAuto: true,
      cmpGradeVal: def,
      wtInput: "",
      weightUnit: "GRAM",
      gradeVal: def,
      makingFeeInput: "",
      makingType: "PER_GRAM",
      makingCurrency: "USD",
      spreadInput: "",
      spreadMode: "PERCENT",
      spreadScope: "PER_GRAM",
      spreadCurrency: "USD",
      budgetInput: "",
      budgetCurrency: "IQD",
      dayKey: "",
      openOz: null,
      highOz: null,
      lowOz: null,
      lastSeenOz: null,
      marketBidUsd: null,
      marketAskUsd: null,
      series: [],
      weekKey: "",
      weeklyOpenOz: null,
      weeklyPrevCloseOz: null,
      weeklyHighOz: null,
      weeklyLowOz: null,
      weeklySeries: [],
      weeklyHistorySource: "",
      weeklyHistorySyncedAtMs: 0,
      intradaySeries: [],
      intradayHistorySource: "",
      intradayHistorySyncedAtMs: 0
    };
  }

  let appState = {
    activeMetal: "GOLD",
    activeHubTab: "PIECE",
    perfScope: "BOTH",
    autoSync: true,
    pollSec: 5,
    chartTimeframe: "LIVE",
    chartBaseline: "OPEN",
    fxAuto: true,
    fxSource: "MARKET",
    lastSyncTime: "",
    fxInput: "1671",
    fxApiRate: "",
    GOLD: defaultMetalState("GOLD"),
    SILVER: defaultMetalState("SILVER"),
    savedValuations: []
  };

  let cachedSnapshot = {
    goldOzUsd: null,
    silverOzUsd: null,
    goldPrevCloseUsd: null,
    silverPrevCloseUsd: null,
    goldOpenUsd: null,
    silverOpenUsd: null,
    usdToIqdApi: null,
    goldSource: null,
    silverSource: null,
    fetchedAtMillis: 0,
    fetchedAtFormatted: ""
  };

  let isOnline = navigator.onLine !== false;
  let isFetchingNow = false;
  let isFetchingHistory = false;
  let lastGoldPrice = null;
  let lastSilverPrice = null;
  let lastFxFetchMs = 0;
  let lastHistoryFetchMs = 0;
  let hoveredIndex = null;
  let lastRenderedChartPoints = [];
  let pollTimer = null;
  let toastTimer = null;

  // --- Utilities ---
  function normalizeDigits(str) {
    if (!str) return "";
    let out = "";
    for (const ch of String(str)) {
      const code = ch.charCodeAt(0);
      if (code >= 0x0660 && code <= 0x0669) out += String.fromCharCode(code - 0x0660 + 48);
      else if (code >= 0x06f0 && code <= 0x06f9) out += String.fromCharCode(code - 0x06f0 + 48);
      else if (ch === "\u066C" || ch === "\u060C") out += ",";
      else if (ch === "\u066B") out += ".";
      else if (!/\s/.test(ch)) out += ch;
    }
    const lc = out.lastIndexOf(",");
    const ld = out.lastIndexOf(".");
    if (lc > -1 && ld > -1) {
      out = lc > ld ? out.replace(/\./g, "").replace(/,/g, ".") : out.replace(/,/g, "");
    } else if (lc > -1) {
      out = /^\d{1,3}(,\d{3})+$/.test(out) ? out.replace(/,/g, "") : out.replace(/,/g, ".");
    } else if (/^\d{1,3}(\.\d{3}){2,}$/.test(out)) {
      out = out.replace(/\./g, "");
    }
    return out;
  }

  function sanitizeDecimalInput(input) {
    return String(input || "")
      .replace(/[^0-9\u0660-\u0669\u06F0-\u06F9.,\u066B\u066C\u060C]/g, "")
      .slice(0, 18);
  }

  function parsePositive(str) {
    if (!str) return null;
    const s = normalizeDigits(str);
    if (!/^[+-]?(\d+\.?\d*|\.\d+)$/.test(s)) return null;
    const n = Number(s);
    return Number.isFinite(n) && n > 0 ? n : null;
  }

  function parseNonNegative(str) {
    if (!str) return null;
    const s = normalizeDigits(str);
    if (!/^[+-]?(\d+\.?\d*|\.\d+)$/.test(s)) return null;
    const n = Number(s);
    return Number.isFinite(n) && n >= 0 ? n : null;
  }

  function roundTo(val, dec = 2) {
    if (!Number.isFinite(val)) return val;
    const safe = Math.min(Math.max(dec, 0), 12);
    const factor = Math.pow(10, safe);
    const scaled = val * factor;
    if (!Number.isFinite(scaled)) return val;
    return Math.round(scaled) / factor;
  }

  function formatNumber(val, dec = 2) {
    if (val === null || val === undefined || !Number.isFinite(val)) return "—";
    const safe = Math.min(Math.max(dec, 0), 12);
    const rounded = roundTo(val, safe);
    if (!Number.isFinite(rounded)) return "—";
    return rounded.toLocaleString("en-US", {
      minimumFractionDigits: safe,
      maximumFractionDigits: safe
    });
  }

  function formatCleanDecimal(val, maxDec = 2) {
    if (!Number.isFinite(val)) return "";
    const r = roundTo(val, maxDec);
    if (!Number.isFinite(r)) return "";
    if (r % 1 === 0 && Math.abs(r) < 9e15) return String(Math.trunc(r));
    const fixed = r.toFixed(maxDec);
    return fixed.includes(".") ? fixed.replace(/\.?0+$/, "") : fixed;
  }

  function hasSubCent(price) {
    return Math.abs(price * 100 - Math.round(price * 100)) >= 0.05;
  }

  function silverOzDecimals(price) {
    return hasSubCent(price) ? 3 : 2;
  }

  function getTradingSessionKey(nowMs = Date.now()) {
    const d = new Date(nowMs + 2 * 3600_000);
    const y = d.getUTCFullYear();
    const m = String(d.getUTCMonth() + 1).padStart(2, "0");
    const day = String(d.getUTCDate()).padStart(2, "0");
    return `${y}-${m}-${day}`;
  }

  function getActiveTradingSessionKey(nowMs = Date.now()) {
    const d = new Date(nowMs + 2 * 3600_000);
    const utcDay = d.getUTCDay(); // 0=Sun .. 6=Sat
    if (utcDay === 6) d.setUTCDate(d.getUTCDate() - 1);
    else if (utcDay === 0) d.setUTCDate(d.getUTCDate() - 2);
    const y = d.getUTCFullYear();
    const m = String(d.getUTCMonth() + 1).padStart(2, "0");
    const day = String(d.getUTCDate()).padStart(2, "0");
    return `${y}-${m}-${day}`;
  }

  function isMarketOpenAt(nowMs) {
    const d = new Date(nowMs);
    const dow = d.getUTCDay();
    const mins = d.getUTCHours() * 60 + d.getUTCMinutes();
    const rollover = 22 * 60;
    return (dow >= 1 && dow <= 4) || (dow === 0 && mins >= rollover) || (dow === 5 && mins < rollover);
  }

  function getWeeklySessionKey(nowMs = Date.now()) {
    const d = new Date(nowMs + 2 * 3600_000);
    const utcDay = d.getUTCDay(); // 0=Sun..6=Sat
    const daysSinceMon = (utcDay + 6) % 7;
    d.setUTCDate(d.getUTCDate() - daysSinceMon);
    const y = d.getUTCFullYear();
    const m = String(d.getUTCMonth() + 1).padStart(2, "0");
    const day = String(d.getUTCDate()).padStart(2, "0");
    return `${y}-${m}-${day}`;
  }

  function getMarketSessionInfo(nowMs = Date.now()) {
    const d = new Date(nowMs);
    const mins = d.getUTCHours() * 60 + d.getUTCMinutes();
    const rollover = 22 * 60;
    const open = isMarketOpenAt(nowMs);
    let phase = "تصفية الجلسة الأمريكية (ما قبل الإغلاق اليومي)";
    if (!open) phase = "عطلة نهاية الأسبوع للبورصة العالمية";
    else if (mins >= rollover || mins < 7 * 60) phase = "جلسة آسيا / أوقيانوسيا (سيدني وطوكيو)";
    else if (mins < 13 * 60) phase = "جلسة لندن / أوروبا";
    else if (mins < 21 * 60) phase = "جلسة نيويورك / أمريكا (ذروة السيولة)";

    const baghdadClock = new Intl.DateTimeFormat("ar-IQ", {
      timeZone: "Asia/Baghdad",
      hour: "2-digit",
      minute: "2-digit",
      second: "2-digit",
      hour12: true
    }).format(d);

    return {
      isOpen: open,
      badgeText: open ? "السوق مفتوح" : "السوق مغلق",
      phase,
      iraqClockText: `${baghdadClock} • بغداد (+03)`
    };
  }

  function formatBaghdadClock(ms, withSec = false) {
    return new Intl.DateTimeFormat("ar-IQ", {
      timeZone: "Asia/Baghdad",
      hour: "2-digit",
      minute: "2-digit",
      ...(withSec ? { second: "2-digit" } : {}),
      hour12: true
    }).format(new Date(ms));
  }

  function formatBaghdadDayClock(ms) {
    return new Intl.DateTimeFormat("ar-IQ", {
      timeZone: "Asia/Baghdad",
      weekday: "short",
      hour: "2-digit",
      minute: "2-digit",
      hour12: true
    }).format(new Date(ms));
  }

  function formatBaghdadTimestamp(ms = Date.now()) {
    const d = new Date(ms);
    const clock = formatBaghdadClock(ms, true);
    const dateStr = new Intl.DateTimeFormat("en-GB", {
      timeZone: "Asia/Baghdad",
      day: "2-digit",
      month: "2-digit",
      year: "numeric"
    }).format(d);
    return `${clock} — ${dateStr}`;
  }

  function formatRelativeAge(fetchedMs, nowMs = Date.now()) {
    if (!fetchedMs) return "";
    const diff = Math.max(0, Math.floor((nowMs - fetchedMs) / 1000));
    if (diff < 10) return "الآن";
    if (diff < 60) return `منذ ${diff} ثانية`;
    if (diff < 3600) {
      const m = Math.floor(diff / 60);
      if (m === 1) return "منذ دقيقة";
      if (m === 2) return "منذ دقيقتين";
      return m <= 10 ? `منذ ${m} دقائق` : `منذ ${m} دقيقة`;
    }
    if (diff < 86400) {
      const h = Math.floor(diff / 3600);
      if (h === 1) return "منذ ساعة";
      if (h === 2) return "منذ ساعتين";
      return h <= 10 ? `منذ ${h} ساعات` : `منذ ${h} ساعة`;
    }
    const days = Math.floor(diff / 86400);
    if (days === 1) return "منذ يوم";
    if (days === 2) return "منذ يومين";
    return days <= 10 ? `منذ ${days} أيام` : `منذ ${days} يوماً`;
  }

  // --- Persistence ---
  function saveToStorage() {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(appState));
    } catch (_) {}
  }

  function saveCacheStorage() {
    try {
      localStorage.setItem(CACHE_KEY, JSON.stringify(cachedSnapshot));
    } catch (_) {}
  }

  function loadFromStorage() {
    try {
      const raw = localStorage.getItem(STORAGE_KEY);
      if (raw) {
        const parsed = JSON.parse(raw);
        if (parsed && typeof parsed === "object") {
          appState = {
            ...appState,
            ...parsed,
            GOLD: { ...defaultMetalState("GOLD"), ...(parsed.GOLD || {}) },
            SILVER: { ...defaultMetalState("SILVER"), ...(parsed.SILVER || {}) },
            savedValuations: Array.isArray(parsed.savedValuations) ? parsed.savedValuations : []
          };
          ["GOLD", "SILVER"].forEach((k) => {
            const validGrades = new Set(METALS[k].grades.map((g) => g.value));
            if (!validGrades.has(appState[k].gradeVal)) appState[k].gradeVal = METALS[k].defaultGrade;
            if (!validGrades.has(appState[k].cmpGradeVal)) appState[k].cmpGradeVal = METALS[k].defaultGrade;
            delete appState[k].taxInput;
          });
          if (!["PIECE", "BUDGET", "TABLE", "RATES"].includes(appState.activeHubTab)) {
            appState.activeHubTab = "PIECE";
          }
        }
      }
      const cacheRaw = localStorage.getItem(CACHE_KEY);
      if (cacheRaw) {
        const parsedCache = JSON.parse(cacheRaw);
        if (parsedCache && typeof parsedCache === "object") {
          cachedSnapshot = { ...cachedSnapshot, ...parsedCache };
        }
      }
      if (!parsePositive(appState.GOLD.ozInput) && cachedSnapshot.goldOzUsd) {
        appState.GOLD.ozInput = cachedSnapshot.goldOzUsd.toFixed(2);
        appState.GOLD.openOz = appState.GOLD.openOz || cachedSnapshot.goldOpenUsd || cachedSnapshot.goldOzUsd;
        if (!appState.GOLD.prevCloseOzInput && cachedSnapshot.goldPrevCloseUsd) {
          appState.GOLD.prevCloseOzInput = cachedSnapshot.goldPrevCloseUsd.toFixed(2);
        }
      }
      if (!parsePositive(appState.SILVER.ozInput) && cachedSnapshot.silverOzUsd) {
        appState.SILVER.ozInput = cachedSnapshot.silverOzUsd.toFixed(silverOzDecimals(cachedSnapshot.silverOzUsd));
        appState.SILVER.openOz = appState.SILVER.openOz || cachedSnapshot.silverOpenUsd || cachedSnapshot.silverOzUsd;
        if (!appState.SILVER.prevCloseOzInput && cachedSnapshot.silverPrevCloseUsd) {
          appState.SILVER.prevCloseOzInput = cachedSnapshot.silverPrevCloseUsd.toFixed(silverOzDecimals(cachedSnapshot.silverPrevCloseUsd));
        }
      }
    } catch (_) {}
  }

  // --- Market Math & History ---
  function extractPriorDayClose(intradaySeries, currentDayKey) {
    if (!intradaySeries || !intradaySeries.length) return null;
    const refDay = currentDayKey || getActiveTradingSessionKey(intradaySeries[intradaySeries.length - 1].timestampMs);
    for (let i = intradaySeries.length - 1; i >= 0; i--) {
      const pt = intradaySeries[i];
      if (Number.isFinite(pt.priceUsd) && pt.priceUsd > 0 && getActiveTradingSessionKey(pt.timestampMs) < refDay) {
        return pt.priceUsd;
      }
    }
    return null;
  }

  function effectiveOpenOz(ms) {
    if (Number.isFinite(ms.openOz) && ms.openOz > 0) return ms.openOz;
    if (ms.dayKey && ms.intradaySeries) {
      const match = ms.intradaySeries.find(
        (p) => Number.isFinite(p.priceUsd) && p.priceUsd > 0 && getActiveTradingSessionKey(p.timestampMs) === ms.dayKey
      );
      if (match) return match.priceUsd;
    }
    return parsePositive(ms.ozInput);
  }

  function effectivePrevCloseOz(ms) {
    const parsed = parsePositive(ms.prevCloseOzInput);
    if (!ms.prevCloseAuto && parsed) return parsed;
    const prior = extractPriorDayClose(ms.intradaySeries, ms.dayKey || null);
    if (parsed) {
      if (ms.prevCloseAuto && prior && ms.openOz && Math.abs(parsed - ms.openOz) < 0.01 && Math.abs(prior - ms.openOz) >= 0.01) {
        return prior;
      }
      return parsed;
    }
    return prior || (Number.isFinite(ms.openOz) && ms.openOz > 0 ? ms.openOz : null) || parsePositive(ms.ozInput);
  }

  function effectiveWeeklyOpenOz(ms) {
    if (Number.isFinite(ms.weeklyOpenOz) && ms.weeklyOpenOz > 0) return ms.weeklyOpenOz;
    const wk = ms.weekKey || (ms.weeklySeries?.length ? getWeeklySessionKey(ms.weeklySeries[ms.weeklySeries.length - 1].timestampMs) : "");
    if (wk && ms.weeklySeries?.length) {
      const m = ms.weeklySeries.find((p) => Number.isFinite(p.priceUsd) && p.priceUsd > 0 && getWeeklySessionKey(p.timestampMs) === wk);
      if (m) return m.priceUsd;
    }
    const firstValid = (ms.weeklySeries || []).find((p) => Number.isFinite(p.priceUsd) && p.priceUsd > 0);
    return firstValid ? firstValid.priceUsd : effectiveOpenOz(ms);
  }

  function effectiveWeeklyPrevCloseOz(ms) {
    const parsedManual = parsePositive(ms.weeklyPrevCloseOzInput);
    if (!ms.weeklyPrevCloseAuto && parsedManual) return parsedManual;
    const wk = ms.weekKey || (ms.weeklySeries?.length ? getWeeklySessionKey(ms.weeklySeries[ms.weeklySeries.length - 1].timestampMs) : "");
    if (wk && ms.weeklySeries?.length) {
      for (let i = ms.weeklySeries.length - 1; i >= 0; i--) {
        const pt = ms.weeklySeries[i];
        if (Number.isFinite(pt.priceUsd) && pt.priceUsd > 0 && getWeeklySessionKey(pt.timestampMs) < wk) {
          return pt.priceUsd;
        }
      }
    }
    if (Number.isFinite(ms.weeklyPrevCloseOz) && ms.weeklyPrevCloseOz > 0) return ms.weeklyPrevCloseOz;
    return parsedManual;
  }

  function recordPricePoint(ms, price, apiPrevClose = null, apiOpen = null, nowMs = Date.now(), bidUsd = null, askUsd = null) {
    if (!Number.isFinite(price) || price <= 0) return ms;
    const sessionKey = getActiveTradingSessionKey(nowMs);
    const marketOpen = isMarketOpenAt(nowMs);
    const updated = { ...ms };
    const isForwardDayAdvance = Boolean(updated.dayKey && updated.dayKey < sessionKey);
    const isHealingWeekendKey = Boolean(updated.dayKey && updated.dayKey > sessionKey);
    const isNewDay = updated.dayKey !== sessionKey || !Number.isFinite(updated.openOz);
    const dec = price < 200 ? 3 : 2;
    const thresh = price < 200 ? 0.0005 : 0.005;

    if (isNewDay) {
      if (isHealingWeekendKey) {
        const activeDayBars = (updated.intradaySeries || []).filter(
          (p) => Number.isFinite(p.priceUsd) && p.priceUsd > 0 && getActiveTradingSessionKey(p.timestampMs) === sessionKey
        );
        const healedOpen = activeDayBars.length
          ? activeDayBars[0].priceUsd
          : (apiOpen && apiOpen > 0 ? apiOpen : updated.openOz || price);
        const dayVals = activeDayBars.map((p) => p.priceUsd);
        const healedHigh = Math.max(healedOpen, price, ...(dayVals.length ? dayVals : [price]));
        const healedLow = Math.min(healedOpen, price, ...(dayVals.length ? dayVals : [price]));
        const prior = extractPriorDayClose(updated.intradaySeries, sessionKey);
        if (updated.prevCloseAuto && prior) {
          updated.prevCloseOzInput = prior.toFixed(prior < 200 ? 3 : 2);
        }
        updated.dayKey = sessionKey;
        updated.openOz = healedOpen;
        updated.highOz = healedHigh;
        updated.lowOz = healedLow;
      } else {
        if (isForwardDayAdvance && updated.prevCloseAuto && updated.lastSeenOz > 0) {
          updated.prevCloseOzInput = updated.lastSeenOz.toFixed(updated.lastSeenOz < 200 ? 3 : 2);
        }
        const openVal = apiOpen && apiOpen > 0 ? apiOpen : price;
        updated.dayKey = sessionKey;
        updated.openOz = openVal;
        updated.highOz = Math.max(openVal, price);
        updated.lowOz = Math.min(openVal, price);
        if (isForwardDayAdvance) updated.series = [];
      }
    } else {
      const firstSeriesPrice = updated.series.length ? updated.series[0].priceUsd : null;
      const openWasGuessed = firstSeriesPrice === null || Math.abs(updated.openOz - firstSeriesPrice) < 0.01;
      const apiOpenSane = apiOpen && apiOpen > 0 && Math.abs(apiOpen - price) / price < 0.2;
      const openVal = apiOpenSane && (updated.series.length <= 2 || openWasGuessed) ? apiOpen : updated.openOz;
      updated.openOz = openVal;
      updated.highOz = Math.max(updated.highOz || price, price, openVal);
      updated.lowOz = Math.min(updated.lowOz || price, price, openVal);
    }

    if (updated.prevCloseAuto) {
      const prior = extractPriorDayClose(updated.intradaySeries, sessionKey);
      if (apiPrevClose && apiPrevClose > 0) {
        updated.prevCloseOzInput = apiPrevClose.toFixed(dec);
      } else if (prior) {
        const curPrev = parsePositive(updated.prevCloseOzInput);
        if (!curPrev || (updated.openOz && Math.abs(curPrev - updated.openOz) < 0.01 && Math.abs(prior - updated.openOz) >= 0.01)) {
          updated.prevCloseOzInput = prior.toFixed(dec);
        }
      } else if (!parsePositive(updated.prevCloseOzInput)) {
        updated.prevCloseOzInput = (updated.openOz || price).toFixed(dec);
      }
    }

    const lastPt = updated.series[updated.series.length - 1];
    if (!lastPt || Math.abs(lastPt.priceUsd - price) >= thresh || (marketOpen && nowMs - lastPt.timestampMs >= 3500)) {
      updated.series = [...updated.series.slice(-259), { priceUsd: roundTo(price, dec), timestampMs: nowMs }];
    }

    const weekKey = getWeeklySessionKey(nowMs);
    const hasHist = updated.weeklyHistorySyncedAtMs > 0 || (updated.weeklySeries && updated.weeklySeries.length >= 6);
    const rollingCutoff = nowMs - 14 * 86400_000;
    const weekRolledOver = Boolean(updated.weekKey && updated.weekKey < weekKey);
    const isNewWeekNoHist = !hasHist && updated.weekKey && updated.weekKey !== weekKey;
    const baseWeekly = isNewWeekNoHist
      ? []
      : !updated.weekKey && !updated.weeklySeries.length
        ? updated.series.filter((p) => p.timestampMs >= rollingCutoff)
        : (updated.weeklySeries || []).filter((p) => p.timestampMs >= rollingCutoff);

    if (weekRolledOver || isNewWeekNoHist) {
      updated.weeklyOpenOz = updated.openOz || price;
      updated.weeklyPrevCloseOz = updated.lastSeenOz || updated.weeklyPrevCloseOz;
      if (updated.weeklyPrevCloseAuto && updated.weeklyPrevCloseOz) {
        updated.weeklyPrevCloseOzInput = updated.weeklyPrevCloseOz.toFixed(dec);
      }
    } else if (!updated.weeklyOpenOz) {
      const wkBar = baseWeekly.find((p) => getWeeklySessionKey(p.timestampMs) === weekKey);
      updated.weeklyOpenOz = (wkBar ? wkBar.priceUsd : baseWeekly[0]?.priceUsd) || updated.openOz || price;
    }
    updated.weekKey = weekKey;

    updated.weeklyHighOz = (weekRolledOver || isNewWeekNoHist)
      ? Math.max(updated.weeklyOpenOz, price)
      : Math.max(updated.weeklyHighOz || price, price, updated.weeklyOpenOz);
    updated.weeklyLowOz = (weekRolledOver || isNewWeekNoHist)
      ? Math.min(updated.weeklyOpenOz, price)
      : Math.min(updated.weeklyLowOz || price, price, updated.weeklyOpenOz);

    if (Number.isFinite(bidUsd) && bidUsd > 0) updated.marketBidUsd = bidUsd;
    if (Number.isFinite(askUsd) && askUsd > 0) updated.marketAskUsd = askUsd;

    const lastWeekly = baseWeekly[baseWeekly.length - 1];
    const minInterval = baseWeekly.length > 180 ? 300_000 : 60_000;
    const priceChanged = !lastWeekly || Math.abs(price - lastWeekly.priceUsd) >= thresh;
    if ((marketOpen || !baseWeekly.length) && (!lastWeekly || (priceChanged && nowMs - lastWeekly.timestampMs >= minInterval) || (!hasHist && marketOpen && nowMs - lastWeekly.timestampMs >= 15 * 60_000))) {
      updated.weeklySeries = [...baseWeekly.slice(-419), { priceUsd: roundTo(price, dec), timestampMs: nowMs }];
    } else {
      updated.weeklySeries = baseWeekly;
    }

    const intraCutoff = nowMs - 84 * 3600_000;
    const baseIntra = (updated.intradaySeries || []).filter((p) => p.timestampMs >= intraCutoff);
    const lastIntra = baseIntra[baseIntra.length - 1];
    const intraChanged = !lastIntra || Math.abs(price - lastIntra.priceUsd) >= thresh;
    if ((marketOpen || !baseIntra.length) && (!lastIntra || (intraChanged && nowMs - lastIntra.timestampMs >= 45_000) || (marketOpen && nowMs - lastIntra.timestampMs >= 5 * 60_000))) {
      updated.intradaySeries = [...baseIntra.slice(-449), { priceUsd: roundTo(price, dec), timestampMs: nowMs }];
    } else {
      updated.intradaySeries = baseIntra;
    }

    updated.lastSeenOz = price;
    return updated;
  }

  function mergeHistory(ms, bars, source, isWeekly, scaleToSpot, nowMs = Date.now(), filterToMarketOpen = true) {
    const clean = bars
      .filter((p) => Number.isFinite(p.priceUsd) && p.priceUsd > 0 && p.timestampMs > 0 && (!filterToMarketOpen || isMarketOpenAt(p.timestampMs)))
      .sort((a, b) => a.timestampMs - b.timestampMs);
    if (clean.length < 4) return ms;

    const lastTs = clean[clean.length - 1].timestampMs;
    const lastDayKey = getActiveTradingSessionKey(lastTs);
    let sliced;
    if (isWeekly) {
      sliced = clean.filter((p) => p.timestampMs >= lastTs - 14 * 86400_000);
    } else {
      const s36 = clean.filter((p) => p.timestampMs >= lastTs - 36 * 3600_000);
      const hasPrior = s36.some((p) => getActiveTradingSessionKey(p.timestampMs) < lastDayKey);
      sliced = hasPrior ? s36 : clean.filter((p) => p.timestampMs >= lastTs - 84 * 3600_000);
    }
    const windowed = sliced.length >= 6 ? sliced : clean.slice(-120);
    const lastP = windowed[windowed.length - 1].priceUsd;
    const spotRef = scaleToSpot || parsePositive(ms.ozInput);
    const rawRatio = spotRef && lastP > 0 ? spotRef / lastP : 1;
    const scale = rawRatio >= 0.94 && rawRatio <= 1.06 ? rawRatio : 1;
    const dec = (spotRef || lastP) < 200 ? 3 : 2;
    const scaledBars = windowed.map((p) => ({
      priceUsd: roundTo(p.priceUsd * scale, dec),
      openUsd: Number.isFinite(p.openUsd) && p.openUsd > 0 ? roundTo(p.openUsd * scale, dec) : null,
      highUsd: Number.isFinite(p.highUsd) && p.highUsd > 0 ? roundTo(p.highUsd * scale, dec) : null,
      lowUsd: Number.isFinite(p.lowUsd) && p.lowUsd > 0 ? roundTo(p.lowUsd * scale, dec) : null,
      timestampMs: p.timestampMs
    }));
    const marketOpenNow = isMarketOpenAt(nowMs);
    if (spotRef && marketOpenNow && nowMs > scaledBars[scaledBars.length - 1].timestampMs + 45_000) {
      const diffPct = Math.abs(spotRef - scaledBars[scaledBars.length - 1].priceUsd) / scaledBars[scaledBars.length - 1].priceUsd;
      if (diffPct < 0.12) {
        scaledBars.push({ priceUsd: roundTo(spotRef, dec), openUsd: null, highUsd: null, lowUsd: null, timestampMs: nowMs });
      }
    }

    const scaledPts = scaledBars.map((p) => ({ priceUsd: p.priceUsd, timestampMs: p.timestampMs }));
    const updated = { ...ms };
    if (isWeekly) {
      updated.weeklySeries = scaledPts;
      updated.weeklyHistorySource = source;
      updated.weeklyHistorySyncedAtMs = nowMs;
      const wk = getWeeklySessionKey(scaledBars[scaledBars.length - 1].timestampMs);
      const weekRolled = Boolean(ms.weekKey && ms.weekKey !== wk);
      updated.weekKey = wk;
      const curBars = scaledBars.filter((p) => getWeeklySessionKey(p.timestampMs) === wk);
      const priorBars = scaledBars.filter((p) => getWeeklySessionKey(p.timestampMs) < wk);
      const wkSourceBars = curBars.length ? curBars : scaledBars;
      updated.weeklyOpenOz = wkSourceBars[0].openUsd || wkSourceBars[0].priceUsd;
      if (priorBars.length) {
        updated.weeklyPrevCloseOz = priorBars[priorBars.length - 1].priceUsd;
      } else if (weekRolled) {
        updated.weeklyPrevCloseOz = null;
      }
      if (updated.weeklyPrevCloseAuto && updated.weeklyPrevCloseOz) {
        updated.weeklyPrevCloseOzInput = updated.weeklyPrevCloseOz.toFixed(dec);
      }
      const wHi = Math.max(...wkSourceBars.map((p) => p.highUsd || p.priceUsd));
      const wLo = Math.min(...wkSourceBars.map((p) => p.lowUsd || p.priceUsd));
      updated.weeklyHighOz = (weekRolled || !ms.weekKey) ? wHi : Math.max(updated.weeklyHighOz || wHi, wHi);
      updated.weeklyLowOz = (weekRolled || !ms.weekKey) ? wLo : (updated.weeklyLowOz ? Math.min(updated.weeklyLowOz, wLo) : wLo);
    } else {
      updated.intradaySeries = scaledPts;
      updated.intradayHistorySource = source;
      updated.intradayHistorySyncedAtMs = nowMs;
      const latestDay = getActiveTradingSessionKey(scaledBars[scaledBars.length - 1].timestampMs);
      const dayRolled = Boolean(ms.dayKey && ms.dayKey !== latestDay);
      updated.dayKey = latestDay;
      const dayBars = scaledBars.filter((p) => getActiveTradingSessionKey(p.timestampMs) === latestDay);
      const priorClose = extractPriorDayClose(scaledPts, latestDay);
      if (dayBars.length) {
        const hi = Math.max(...dayBars.map((p) => p.highUsd || p.priceUsd));
        const lo = Math.min(...dayBars.map((p) => p.lowUsd || p.priceUsd));
        const dayOpen = dayBars[0].openUsd || dayBars[0].priceUsd;
        updated.highOz = (dayRolled || !ms.dayKey) ? hi : Math.max(updated.highOz || hi, hi);
        updated.lowOz = (dayRolled || !ms.dayKey) ? lo : Math.min(updated.lowOz || lo, lo);
        if (dayRolled || !updated.openOz || updated.series.length <= 2) {
          updated.openOz = dayOpen;
        }
      }
      if (updated.prevCloseAuto && priorClose) {
        updated.prevCloseOzInput = priorClose.toFixed(dec);
      }
    }
    return updated;
  }

  function selectChartPoints(tf, ms, curPrice, nowMs = Date.now()) {
    const marketOpen = isMarketOpenAt(nowMs);
    const dec = (curPrice || 1000) < 200 ? 3 : 2;
    const thresh = (curPrice || 1000) < 200 ? 0.0005 : 0.005;

    function withTip(base, allowClosedGap) {
      if (!curPrice || !Number.isFinite(curPrice) || curPrice <= 0) return base;
      if (!base.length) {
        const anchor = ms.openOz && ms.openOz > 0 ? ms.openOz : curPrice;
        return [
          { priceUsd: anchor, timestampMs: nowMs - 1000 },
          { priceUsd: roundTo(curPrice, dec), timestampMs: nowMs }
        ];
      }
      const last = base[base.length - 1];
      const diffEnough = Math.abs(curPrice - last.priceUsd) >= thresh;
      const sane = last.priceUsd > 0 && Math.abs(curPrice - last.priceUsd) / last.priceUsd < 0.12;
      const canAppend = allowClosedGap || (marketOpen && nowMs - last.timestampMs <= 3 * 3600_000);
      if (nowMs > last.timestampMs && diffEnough && sane && canAppend) {
        return [...base, { priceUsd: roundTo(curPrice, dec), timestampMs: nowMs }];
      }
      return base;
    }

    let pts;
    if (tf === "LIVE") {
      pts = withTip((ms.series || []).slice(-45), true);
    } else if (tf === "WEEK") {
      const base = (ms.weeklySeries && ms.weeklySeries.length) ? ms.weeklySeries : (ms.series || []);
      const tipped = withTip(base, false);
      const endMs = tipped.length ? tipped[tipped.length - 1].timestampMs : nowMs;
      const latestWk = getWeeklySessionKey(endMs);
      const activeWkPts = tipped.filter((p) => getWeeklySessionKey(p.timestampMs) === latestWk);
      if (activeWkPts.length >= 6) pts = activeWkPts;
      else {
        const r7 = tipped.filter((p) => p.timestampMs >= endMs - 7 * 86400_000);
        pts = r7.length >= 2 ? r7 : tipped;
      }
    } else {
      const baseHist = (ms.intradaySeries && ms.intradaySeries.length)
        ? ms.intradaySeries
        : ((ms.weeklySeries && ms.weeklySeries.length) ? ms.weeklySeries : (ms.series || []));
      const lastTs = baseHist.length ? baseHist[baseHist.length - 1].timestampMs : 0;
      const extraLive = (baseHist !== ms.series && marketOpen)
        ? (ms.series || []).filter((p) => p.timestampMs > lastTs + 45_000 && isMarketOpenAt(p.timestampMs))
        : [];
      const combined = withTip([...baseHist, ...extraLive], baseHist === ms.series);
      const endMs = combined.length ? combined[combined.length - 1].timestampMs : nowMs;
      if (tf === "ONE_HOUR") {
        const recent = combined.filter((p) => p.timestampMs >= endMs - 3600_000);
        pts = recent.length >= 2 ? recent : combined.slice(-12);
      } else if (tf === "FOUR_HOURS") {
        const recent = combined.filter((p) => p.timestampMs >= endMs - 4 * 3600_000);
        pts = recent.length >= 2 ? recent : combined.slice(-48);
      } else {
        const targetDay = getActiveTradingSessionKey(endMs);
        const dayPts = combined.filter((p) => getActiveTradingSessionKey(p.timestampMs) === targetDay);
        if (dayPts.length >= 6) pts = dayPts;
        else {
          const rolling = combined.filter((p) => p.timestampMs >= endMs - 24 * 3600_000);
          pts = rolling.length >= 2 ? rolling : combined.slice(-120);
        }
      }
    }

    if (pts.length === 1) {
      const only = pts[0];
      const startVal = (tf === "WEEK" ? ms.weeklyOpenOz : ms.openOz) || only.priceUsd;
      return [{ priceUsd: startVal, timestampMs: only.timestampMs - 1000 }, only];
    }
    return pts;
  }

  function resolveChartBaselines(tf, filteredPts, ms) {
    const cleanOpen = effectiveOpenOz(ms);
    const cleanPrevClose = effectivePrevCloseOz(ms);
    const targetDay = filteredPts.length ? getActiveTradingSessionKey(filteredPts[filteredPts.length - 1].timestampMs) : null;

    if (tf === "WEEK") {
      const latestWk = filteredPts.length ? getWeeklySessionKey(filteredPts[filteredPts.length - 1].timestampMs) : null;
      const wkFirst = latestWk
        ? filteredPts.find((p) => getWeeklySessionKey(p.timestampMs) === latestWk)?.priceUsd
        : filteredPts[0]?.priceUsd;
      const priorFromSeries = latestWk && ms.weeklySeries?.length
        ? (() => {
            for (let i = ms.weeklySeries.length - 1; i >= 0; i--) {
              if (getWeeklySessionKey(ms.weeklySeries[i].timestampMs) < latestWk) return ms.weeklySeries[i].priceUsd;
            }
            return null;
          })()
        : null;
      return {
        open: effectiveWeeklyOpenOz(ms) || wkFirst || cleanOpen,
        close: effectiveWeeklyPrevCloseOz(ms) || priorFromSeries || cleanPrevClose,
        openLabel: "افتتاح الأسبوع",
        closeLabel: "إغلاق الأسبوع السابق"
      };
    }
    if (tf === "ONE_HOUR") {
      return {
        open: filteredPts[0]?.priceUsd || cleanOpen,
        close: cleanPrevClose,
        openLabel: "بداية الساعة",
        closeLabel: "الإغلاق السابق"
      };
    }
    if (tf === "FOUR_HOURS") {
      return {
        open: filteredPts[0]?.priceUsd || cleanOpen,
        close: cleanPrevClose,
        openLabel: "بداية 4س",
        closeLabel: "الإغلاق السابق"
      };
    }
    if (tf === "DAY") {
      const dayFirst = targetDay ? filteredPts.find((p) => getActiveTradingSessionKey(p.timestampMs) === targetDay)?.priceUsd : null;
      const firstIsToday = targetDay && filteredPts.length && getActiveTradingSessionKey(filteredPts[0].timestampMs) === targetDay;
      return {
        open: (ms.intradaySeries?.length && firstIsToday && dayFirst) ? dayFirst : (cleanOpen || dayFirst || filteredPts[0]?.priceUsd),
        close: cleanPrevClose,
        openLabel: "افتتاح اليوم",
        closeLabel: "الإغلاق السابق"
      };
    }
    return {
      open: cleanOpen || filteredPts[0]?.priceUsd,
      close: cleanPrevClose,
      openLabel: "افتتاح الجلسة",
      closeLabel: "الإغلاق السابق"
    };
  }

  // --- Network Fetching (CORS-ready feeds) ---
  async function fetchJsonTimeout(url, timeoutMs = 4500) {
    const ctrl = new AbortController();
    const id = setTimeout(() => ctrl.abort(), timeoutMs);
    try {
      const res = await fetch(url, { cache: "no-store", signal: ctrl.signal });
      if (!res.ok) return null;
      return await res.json();
    } catch (_) {
      return null;
    } finally {
      clearTimeout(id);
    }
  }

  async function fetchMetalQuote(symbol) {
    const [minP, maxP] = symbol === "XAU" ? [300, 30000] : [3, 1500];
    const ok = (p) => Number.isFinite(p) && p >= minP && p <= maxP;

    const j1 = await fetchJsonTimeout(`https://api.gold-api.com/price/${symbol}`, 4000);
    if (j1 && ok(Number(j1.price))) {
      const prev = Number(j1.prev_close_price ?? j1.prevClose);
      const open = Number(j1.open_price ?? j1.open);
      return {
        priceUsd: Number(j1.price),
        prevCloseUsd: ok(prev) ? prev : null,
        openUsd: ok(open) ? open : null,
        source: "gold-api"
      };
    }

    const j2 = await fetchJsonTimeout(`https://forex-data-feed.swissquote.com/public-quotes/bboquotes/instrument/${symbol}/USD`, 4000);
    if (Array.isArray(j2) && j2[0]?.spreadProfilePrices?.[0]) {
      const sp = j2[0].spreadProfilePrices[0];
      const b = Number(sp.bid);
      const a = Number(sp.ask);
      const mid = (b + a) / 2;
      if (ok(mid)) return { priceUsd: mid, bidUsd: b, askUsd: a, prevCloseUsd: null, openUsd: null, source: "swissquote" };
    }

    if (symbol === "XAU") {
      const j3 = await fetchJsonTimeout("https://api.binance.com/api/v3/ticker/price?symbol=PAXGUSDT", 4000);
      if (j3 && ok(Number(j3.price))) {
        return { priceUsd: Number(j3.price), prevCloseUsd: null, openUsd: null, source: "binance:PAXG" };
      }
    } else {
      const j3 = await fetchJsonTimeout("https://api.coingecko.com/api/v3/simple/price?ids=kinesis-silver&vs_currencies=usd", 4500);
      const p3 = Number(j3?.["kinesis-silver"]?.usd);
      if (ok(p3)) {
        return { priceUsd: p3, prevCloseUsd: null, openUsd: null, source: "coingecko:KAG" };
      }
    }
    return null;
  }

  async function fetchUsdToIqdRate() {
    const j1 = await fetchJsonTimeout("https://open.er-api.com/v6/latest/USD", 4500);
    const r1 = Number(j1?.rates?.IQD);
    if (Number.isFinite(r1) && r1 > 100) return r1;

    const j2 = await fetchJsonTimeout("https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@latest/v1/currencies/usd.json", 4500);
    const r2 = Number(j2?.usd?.iqd);
    if (Number.isFinite(r2) && r2 > 100) return r2;
    return null;
  }

  async function fetchMetalHistories(metalKey) {
    const spot = parsePositive(appState[metalKey].ozInput);
    if (metalKey === "GOLD") {
      const k5m = await fetchJsonTimeout("https://api.binance.com/api/v3/klines?symbol=PAXGUSDT&interval=5m&limit=1000", 6500);
      if (Array.isArray(k5m) && k5m.length >= 12) {
        const pts5m = k5m.map((bar) => ({
          timestampMs: Number(bar[0]),
          openUsd: Number(bar[1]),
          highUsd: Number(bar[2]),
          lowUsd: Number(bar[3]),
          priceUsd: Number(bar[4])
        }));
        appState.GOLD = mergeHistory(appState.GOLD, pts5m, "binance:PAXGUSDT", false, spot, Date.now(), true);
      }
      const k1h = await fetchJsonTimeout("https://api.binance.com/api/v3/klines?symbol=PAXGUSDT&interval=1h&limit=336", 6500);
      if (Array.isArray(k1h) && k1h.length >= 12) {
        const pts1h = k1h.map((bar) => ({
          timestampMs: Number(bar[0]),
          openUsd: Number(bar[1]),
          highUsd: Number(bar[2]),
          lowUsd: Number(bar[3]),
          priceUsd: Number(bar[4])
        }));
        appState.GOLD = mergeHistory(appState.GOLD, pts1h, "binance:PAXGUSDT", true, spot, Date.now(), true);
      }
    } else {
      const cg5 = await fetchJsonTimeout("https://api.coingecko.com/api/v3/coins/kinesis-silver/market_chart?vs_currency=usd&days=5", 6500);
      if (Array.isArray(cg5?.prices) && cg5.prices.length >= 8) {
        const pts5d = cg5.prices.map((p) => ({ timestampMs: Number(p[0]), priceUsd: Number(p[1]) }));
        appState.SILVER = mergeHistory(appState.SILVER, pts5d, "coingecko:KAG", false, spot, Date.now(), true);
      }
      const cg14 = await fetchJsonTimeout("https://api.coingecko.com/api/v3/coins/kinesis-silver/market_chart?vs_currency=usd&days=14", 6500);
      if (Array.isArray(cg14?.prices) && cg14.prices.length >= 12) {
        const pts14d = cg14.prices.map((p) => ({ timestampMs: Number(p[0]), priceUsd: Number(p[1]) }));
        appState.SILVER = mergeHistory(appState.SILVER, pts14d, "coingecko:KAG", true, spot, Date.now(), true);
      }
    }
  }

  async function refreshAllHistories(force = false) {
    if (isFetchingHistory || !navigator.onLine) return;
    const now = Date.now();
    if (!force && now - lastHistoryFetchMs < 120_000) return;
    isFetchingHistory = true;
    lastHistoryFetchMs = now;
    renderAll();
    try {
      await fetchMetalHistories("GOLD");
      await fetchMetalHistories("SILVER");
      saveToStorage();
    } finally {
      isFetchingHistory = false;
      renderAll();
    }
  }

  async function fetchLivePrices(force = false) {
    if (isFetchingNow) return;
    const needMetals = appState.autoSync;
    const needFx = appState.fxAuto && appState.fxSource === "FX_API";
    if (!force && !needMetals && !needFx) return;

    if (!navigator.onLine) {
      isOnline = false;
      renderSyncBanner();
      return;
    }

    isFetchingNow = true;
    isOnline = true;
    renderSyncBanner();

    try {
      const now = Date.now();
      const shouldFx = needFx && (force || !appState.fxApiRate || now - lastFxFetchMs >= 30_000);
      const [qGold, qSilver, fxVal] = await Promise.all([
        fetchMetalQuote("XAU"),
        fetchMetalQuote("XAG"),
        shouldFx ? fetchUsdToIqdRate() : Promise.resolve(null)
      ]);

      let anyUpdated = false;
      const syncFmt = formatBaghdadTimestamp(now);

      if (qGold) {
        anyUpdated = true;
        appState.GOLD = recordPricePoint(appState.GOLD, qGold.priceUsd, qGold.prevCloseUsd, qGold.openUsd, now, qGold.bidUsd ?? null, qGold.askUsd ?? null);
        if (appState.autoSync) {
          pulseTicker("tickerXau", lastGoldPrice, qGold.priceUsd);
          lastGoldPrice = qGold.priceUsd;
          appState.GOLD.ozInput = qGold.priceUsd.toFixed(2);
        }
        cachedSnapshot.goldOzUsd = qGold.priceUsd;
        cachedSnapshot.goldPrevCloseUsd = qGold.prevCloseUsd || cachedSnapshot.goldPrevCloseUsd;
        cachedSnapshot.goldOpenUsd = qGold.openUsd || appState.GOLD.openOz || cachedSnapshot.goldOpenUsd;
        cachedSnapshot.goldSource = qGold.source;
      }

      if (qSilver) {
        anyUpdated = true;
        appState.SILVER = recordPricePoint(appState.SILVER, qSilver.priceUsd, qSilver.prevCloseUsd, qSilver.openUsd, now, qSilver.bidUsd ?? null, qSilver.askUsd ?? null);
        if (appState.autoSync) {
          pulseTicker("tickerXag", lastSilverPrice, qSilver.priceUsd);
          lastSilverPrice = qSilver.priceUsd;
          appState.SILVER.ozInput = qSilver.priceUsd.toFixed(silverOzDecimals(qSilver.priceUsd));
        }
        cachedSnapshot.silverOzUsd = qSilver.priceUsd;
        cachedSnapshot.silverPrevCloseUsd = qSilver.prevCloseUsd || cachedSnapshot.silverPrevCloseUsd;
        cachedSnapshot.silverOpenUsd = qSilver.openUsd || appState.SILVER.openOz || cachedSnapshot.silverOpenUsd;
        cachedSnapshot.silverSource = qSilver.source;
      }

      if (fxVal) {
        anyUpdated = true;
        lastFxFetchMs = now;
        const fxStr = formatCleanDecimal(fxVal, 2);
        appState.fxApiRate = fxStr;
        if (appState.fxSource === "FX_API" && appState.fxAuto) {
          appState.fxInput = fxStr;
        }
        cachedSnapshot.usdToIqdApi = fxVal;
      }

      if (anyUpdated) {
        cachedSnapshot.fetchedAtMillis = now;
        cachedSnapshot.fetchedAtFormatted = syncFmt;
        appState.lastSyncTime = syncFmt;
        saveCacheStorage();
        saveToStorage();
      }
    } finally {
      isFetchingNow = false;
      renderAll();
    }
  }

  function pulseTicker(id, oldP, newP) {
    const el = document.getElementById(id);
    if (!el || oldP === null || oldP === newP) return;
    el.classList.remove("up", "down");
    el.classList.add(newP > oldP ? "up" : "down");
    setTimeout(() => el.classList.remove("up", "down"), 650);
  }

  // --- Calculations ---
  function computePiece(metalKey, ms, fx) {
    const cfg = METALS[metalKey];
    const oz = parsePositive(ms.ozInput);
    const grade = cfg.grades.find((g) => g.value === ms.gradeVal) || cfg.grades[0];
    const unitInfo = WEIGHT_FACTORS[ms.weightUnit] || WEIGHT_FACTORS.GRAM;
    const rawW = parsePositive(ms.wtInput);
    const grams = rawW ? rawW * unitInfo.factor : null;
    const metalUsd = oz && grams ? (oz / TROY_OUNCE_GRAMS) * grade.purity * grams : null;

    const mkVal = parseNonNegative(ms.makingFeeInput);
    const spVal = parseNonNegative(ms.spreadInput);
    const hasMk = mkVal !== null && mkVal > 0 && grams !== null;
    const hasSpread = spVal !== null && spVal > 0 && grams !== null;

    let mkUsd = 0;
    let mkIqd = 0;
    let mkMissingFx = false;
    if (hasMk) {
      const rawMk = ms.makingType === "PER_GRAM" ? mkVal * grams : mkVal;
      if (ms.makingCurrency === "USD") {
        mkUsd = rawMk;
        mkIqd = fx ? rawMk * fx : null;
      } else {
        mkIqd = rawMk;
        if (fx) mkUsd = rawMk / fx;
        else {
          mkUsd = null;
          mkMissingFx = true;
        }
      }
    }

    const subUsd = metalUsd !== null && mkUsd !== null ? metalUsd + mkUsd : null;
    const metalIqd = fx && metalUsd !== null ? metalUsd * fx : null;
    const subIqd = metalIqd !== null ? metalIqd + (mkIqd || 0) : null;

    let spUsd = 0;
    let spIqd = 0;
    let spMissingFx = false;
    if (hasSpread) {
      if (ms.spreadMode === "PERCENT") {
        if (subUsd !== null) {
          spUsd = subUsd * (spVal / 100);
          spIqd = fx ? spUsd * fx : null;
        }
      } else {
        const rawSp = ms.spreadScope === "PER_GRAM" ? spVal * grams : spVal;
        if (ms.spreadCurrency === "USD") {
          spUsd = rawSp;
          spIqd = fx ? rawSp * fx : null;
        } else {
          spIqd = rawSp;
          if (fx) spUsd = rawSp / fx;
          else {
            spUsd = null;
            spMissingFx = true;
          }
        }
      }
    }

    const totUsd = subUsd !== null && spUsd !== null ? subUsd + spUsd : null;
    const totIqd = subIqd !== null && !spMissingFx ? subIqd + (spIqd || 0) : null;

    const bidUsd = metalUsd !== null && spUsd !== null ? Math.max(0, metalUsd - spUsd) : null;
    const bidIqd = bidUsd !== null && fx ? bidUsd * fx : null;

    const pureGrams = grams ? grams * grade.purity : null;
    const fineOz = pureGrams ? pureGrams / TROY_OUNCE_GRAMS : null;
    const mithqals = grams ? grams / 5 : null;

    const unitEquivalents = grams && grams > 0
      ? [
          { unit: "GRAM", label: "غرام", valText: formatCleanDecimal(grams, 3) },
          { unit: "MITHQAL", label: "مثقال", valText: formatCleanDecimal(grams / WEIGHT_FACTORS.MITHQAL.factor, 3) },
          { unit: "TROY_OZ", label: "أونصة", valText: formatCleanDecimal(grams / WEIGHT_FACTORS.TROY_OZ.factor, 4) },
          { unit: "TOLA", label: "تولة", valText: formatCleanDecimal(grams / WEIGHT_FACTORS.TOLA.factor, 3) },
          { unit: "KILOGRAM", label: "كغم", valText: formatCleanDecimal(grams / WEIGHT_FACTORS.KILOGRAM.factor, 4) }
        ]
      : [];

    let summary = "";
    if (metalUsd !== null && totUsd !== null && rawW !== null && grams !== null) {
      const gradeTxt = metalKey === "GOLD" ? `عيار ${grade.label}` : `نقاوة ${grade.label}`;
      const wtTxt = ms.weightUnit === "GRAM"
        ? `${formatNumber(rawW, 2)} غ`
        : `${formatNumber(rawW, 2)} ${unitInfo.short} (${formatNumber(grams, 2)} غ)`;
      const lines = [
        `تسعيرة ${cfg.arabicName} (${gradeTxt} | الوزن ${wtTxt})`,
        `• سعر المعدن الخام: $${formatNumber(metalUsd, 2)}${metalIqd !== null ? ` (${formatNumber(metalIqd, 0)} د.ع)` : ""}`
      ];
      if (hasMk && mkUsd !== null) {
        lines.push(`• المصنعية: $${formatNumber(mkUsd, 2)}${fx && mkIqd !== null ? ` (${formatNumber(mkIqd, 0)} د.ع)` : ""}`);
      }
      if (hasSpread && spUsd !== null) {
        lines.push(`• السبريد (هامش السعر): $${formatNumber(spUsd, 2)}${fx && spIqd !== null ? ` (${formatNumber(spIqd, 0)} د.ع)` : ""}`);
      }
      lines.push(`• سعر الشراء (Ask / الإجمالي): $${formatNumber(totUsd, 2)}${totIqd !== null ? ` (${formatNumber(totIqd, 0)} د.ع)` : ""}`);
      if (hasSpread && bidUsd !== null) {
        lines.push(`• سعر الاسترداد / البيع (Bid): $${formatNumber(bidUsd, 2)}${bidIqd !== null ? ` (${formatNumber(bidIqd, 0)} د.ع)` : ""}`);
      }
      summary = lines.join("\n");
    }

    return {
      grade,
      unitInfo,
      rawW,
      grams,
      purity: grade.purity,
      pureGrams,
      fineOz,
      mithqals,
      unitEquivalents,
      metalUsd,
      metalIqd,
      subUsd,
      subIqd,
      bidUsd,
      bidIqd,
      totUsd,
      totIqd,
      mkUsd,
      mkIqd,
      hasMk,
      mkMissingFx,
      hasSpread,
      spVal,
      spUsd,
      spIqd,
      spMissingFx,
      anyMissingFx: mkMissingFx || spMissingFx,
      summary
    };
  }

  // --- Rendering ---
  function renderSyncBanner() {
    const dot = document.getElementById("statusDot");
    const msg = document.getElementById("statusMessage");
    const badge = document.getElementById("networkBadge");
    const spin = document.getElementById("refreshIcon");
    const autoBtn = document.getElementById("toggleAutoSyncBtn");

    dot.className = "status-dot " + (!isOnline ? "offline" : appState.autoSync ? (appState.lastSyncTime ? "online" : "loading") : "offline");
    badge.textContent = isOnline ? "متصل" : "غير متصل";
    badge.classList.toggle("offline", !isOnline);
    spin.classList.toggle("spinning", isFetchingNow);

    autoBtn.textContent = appState.autoSync ? "تلقائي: مفعّل" : "تلقائي: متوقف";
    autoBtn.classList.toggle("active", appState.autoSync);

    document.querySelectorAll(".poll-btn").forEach((b) => {
      b.classList.toggle("active", Number(b.dataset.poll) === appState.pollSec);
    });

    const sess = getMarketSessionInfo();
    if (!isOnline) {
      msg.textContent = cachedSnapshot.fetchedAtFormatted
        ? `غير متصل — عرض آخر أسعار مخزّنة (${cachedSnapshot.fetchedAtFormatted})`
        : "وضع بدون إنترنت — أدخل السعر يدوياً أو اتصل بالشبكة";
    } else if (!appState.autoSync) {
      msg.textContent = "التحديث التلقائي متوقف (وضع يدوي / أوفلاين)";
    } else if (!appState.lastSyncTime) {
      msg.textContent = "جارٍ جلب أسعار البورصة...";
    } else if (sess.isOpen) {
      msg.textContent = `متصل — تحديث كل ${appState.pollSec} ${appState.pollSec === 1 ? "ثانية" : "ثوانٍ"}`;
    } else {
      msg.textContent = "متصل (السوق مغلق — أسعار الإغلاق)";
    }

    const goldOz = parsePositive(appState.GOLD.ozInput);
    const silverOz = parsePositive(appState.SILVER.ozInput);
    document.getElementById("tickerXau").textContent = `XAU: ${goldOz ? "$" + formatNumber(goldOz, 2) : "—"}`;
    document.getElementById("tickerXag").textContent = `XAG: ${silverOz ? "$" + formatNumber(silverOz, silverOzDecimals(silverOz)) : "—"}`;

    const ageTxt = formatRelativeAge(cachedSnapshot.fetchedAtMillis);
    document.getElementById("lastSyncFooter").textContent = cachedSnapshot.fetchedAtFormatted && ageTxt
      ? `آخر تحديث: ${cachedSnapshot.fetchedAtFormatted} (${ageTxt})`
      : (appState.lastSyncTime ? `آخر تحديث: ${appState.lastSyncTime}` : "آخر تحديث: بانتظار الاتصال الأول");

    const hasCache = Boolean(cachedSnapshot.goldOzUsd || cachedSnapshot.silverOzUsd);
    const differs = (cachedSnapshot.goldOzUsd && (!goldOz || Math.abs(cachedSnapshot.goldOzUsd - goldOz) > 0.01)) ||
      (cachedSnapshot.silverOzUsd && (!silverOz || Math.abs(cachedSnapshot.silverOzUsd - silverOz) > 0.01));
    const showBanner = hasCache && (!isOnline || !appState.autoSync || differs);
    const cacheBanner = document.getElementById("cacheBanner");
    cacheBanner.classList.toggle("hidden", !showBanner);
    if (showBanner) {
      document.getElementById("cacheTitle").textContent = !isOnline ? "عرض الأسعار من ذاكرة التخزين المؤقت" : "آخر أسعار مخزّنة من الإنترنت";
      document.getElementById("cacheAgeText").textContent = ageTxt;
      document.getElementById("cacheTimeText").textContent = `تاريخ آخر تحديث: ${cachedSnapshot.fetchedAtFormatted || appState.lastSyncTime}`;
      const src = appState.activeMetal === "GOLD" ? cachedSnapshot.goldSource : cachedSnapshot.silverSource;
      document.getElementById("cacheSourceText").textContent = src ? `المصدر المحفوظ: ${src}` : "";
      document.getElementById("restoreCacheBtn").classList.toggle("hidden", !differs);
    }
  }

  function renderPerformanceAndChart() {
    const metalKey = appState.activeMetal;
    const cfg = METALS[metalKey];
    const ms = appState[metalKey];
    const fx = parsePositive(appState.fxInput);
    const curOz = parsePositive(ms.ozInput);
    const openOz = effectiveOpenOz(ms);
    const prevOz = effectivePrevCloseOz(ms);
    const weeklyOpenOz = effectiveWeeklyOpenOz(ms);
    const weeklyPrevOz = effectiveWeeklyPrevCloseOz(ms);
    const sess = getMarketSessionInfo();

    const liveRefLabel = sess.isOpen ? "السعر المباشر" : "آخر سعر توقف عنده السوق";
    const liveRefShort = sess.isOpen ? "المباشر" : "آخر توقف";

    document.getElementById("perfTitle").textContent = `أداء ${cfg.arabicName} — الافتتاح والإغلاق اليومي والأسبوعي`;
    const refLblEl = document.getElementById("perfLiveRefLabel");
    refLblEl.textContent = `${liveRefLabel}:`;
    refLblEl.style.color = sess.isOpen ? "var(--trend-up)" : "var(--accent-hi)";

    const anySub = metalKey === "SILVER" && [curOz, openOz, prevOz, weeklyOpenOz, weeklyPrevOz].some((v) => v && hasSubCent(v));
    const dec = anySub ? 3 : 2;
    document.getElementById("perfCurUsd").textContent = curOz ? `$${formatNumber(curOz, dec)}` : "—";
    document.getElementById("perfCurIqd").textContent = curOz && fx ? `• ${formatNumber(curOz * fx, 0)} د.ع` : "";

    const mb = document.getElementById("marketOpenBadge");
    mb.textContent = sess.badgeText;
    mb.className = "market-badge " + (sess.isOpen ? "open" : "closed");
    document.getElementById("sessionPhase").textContent = sess.phase;
    document.getElementById("baghdadClock").textContent = sess.iraqClockText;

    // Scope switcher
    const scope = appState.perfScope || "BOTH";
    document.querySelectorAll(".scope-btn").forEach((b) => b.classList.toggle("active", b.dataset.scope === scope));
    document.getElementById("dailyPerfPanel").classList.toggle("hidden", scope === "WEEKLY");
    document.getElementById("weeklyPerfPanel").classList.toggle("hidden", scope === "DAILY");
    document.getElementById("dailyCompareBadge").textContent = `مقارنة مع ${liveRefShort}`;
    document.getElementById("weeklyCompareBadge").textContent = `مقارنة الافتتاح والإغلاق الأسبوعي مع ${liveRefLabel}`;
    document.getElementById("tileVsOpenTitle").textContent = `مقارنة ${liveRefShort} مع الافتتاح اليومي`;
    document.getElementById("tileVsCloseTitle").textContent = `مقارنة ${liveRefShort} مع الإغلاق اليومي`;
    document.getElementById("tileVsWeeklyOpenTitle").textContent = `مقارنة ${liveRefShort} مع الافتتاح الأسبوعي`;
    document.getElementById("tileVsWeeklyCloseTitle").textContent = `مقارنة ${liveRefShort} مع الإغلاق الأسبوعي`;

    function fillGapCell(boxId, usdId, pctId, iqdId, targetVal, refVal) {
      const box = document.getElementById(boxId);
      box.classList.remove("up", "down");
      if (targetVal && refVal && refVal > 0) {
        const diff = roundTo(targetVal - refVal, 6);
        const pct = (diff / refVal) * 100;
        const sgn = diff > cfg.thresh ? 1 : diff < -cfg.thresh ? -1 : 0;
        if (sgn > 0) box.classList.add("up");
        else if (sgn < 0) box.classList.add("down");
        const arrow = sgn > 0 ? "▲ " : sgn < 0 ? "▼ " : "";
        const pfx = sgn > 0 ? "+" : sgn < 0 ? "-" : "";
        const dirWord = sgn > 0 ? "ارتفاع " : sgn < 0 ? "انخفاض " : "";
        const dDec = metalKey === "SILVER" && (anySub || (Math.abs(diff) < 1 && Math.abs(diff) >= cfg.thresh)) ? 3 : 2;
        document.getElementById(usdId).textContent = `${arrow}${pfx}$${formatNumber(Math.abs(diff), dDec)}`;
        document.getElementById(pctId).textContent = `${dirWord}${pfx}${formatNumber(Math.abs(pct), 2)}%`;
        if (fx) {
          const dIqd = diff * fx;
          const iP = dIqd >= 0.5 ? "+" : dIqd <= -0.5 ? "-" : "";
          document.getElementById(iqdId).textContent = `${iP}${formatNumber(Math.abs(dIqd), 0)} د.ع`;
        } else {
          document.getElementById(iqdId).textContent = "";
        }
      } else {
        document.getElementById(usdId).textContent = "—";
        document.getElementById(pctId).textContent = "";
        document.getElementById(iqdId).textContent = "";
      }
    }

    function fillDiffTile(tileId, usdId, pctId, iqdId, refUsdId, refIqdId, refVal) {
      const tile = document.getElementById(tileId);
      tile.classList.remove("up", "down");
      document.getElementById(refUsdId).textContent = refVal ? `$${formatNumber(refVal, dec)}` : "—";
      document.getElementById(refIqdId).textContent = refVal && fx ? `${formatNumber(refVal * fx, 0)} د.ع` : "";
      const pctEl = document.getElementById(pctId);
      if (curOz && refVal && refVal > 0) {
        const diff = roundTo(curOz - refVal, 6);
        const pct = (diff / refVal) * 100;
        const signNum = diff > cfg.thresh ? 1 : diff < -cfg.thresh ? -1 : 0;
        if (signNum > 0) tile.classList.add("up");
        else if (signNum < 0) tile.classList.add("down");
        const arrow = signNum > 0 ? "▲ " : signNum < 0 ? "▼ " : "";
        const prefix = signNum > 0 ? "+" : signNum < 0 ? "-" : "";
        const dirWord = signNum > 0 ? "ارتفاع" : signNum < 0 ? "انخفاض" : "ثبات";
        const dDec = metalKey === "SILVER" && (anySub || (Math.abs(diff) < 1 && Math.abs(diff) >= cfg.thresh)) ? 3 : 2;
        document.getElementById(usdId).textContent = `${arrow}${prefix}$${formatNumber(Math.abs(diff), dDec)}`;
        if (pctEl) {
          pctEl.textContent = `${dirWord} ${arrow}${prefix}${formatNumber(Math.abs(pct), 2)}%`;
          pctEl.classList.toggle("hidden", false);
        }
        if (fx) {
          const iqdDiff = diff * fx;
          const iPre = iqdDiff >= 0.5 ? "+" : iqdDiff <= -0.5 ? "-" : "";
          document.getElementById(iqdId).textContent = `${iPre}${formatNumber(Math.abs(iqdDiff), 0)} د.ع`;
        } else {
          document.getElementById(iqdId).textContent = "";
        }
      } else {
        document.getElementById(usdId).textContent = "—";
        if (pctEl) {
          pctEl.textContent = "";
          pctEl.classList.toggle("hidden", true);
        }
        document.getElementById(iqdId).textContent = "";
      }
    }

    // Daily Open, Close, Open<->Close Gap, and Live/Stop comparisons
    document.getElementById("dailyOpenUsd").textContent = openOz ? `$${formatNumber(openOz, dec)}` : "—";
    document.getElementById("dailyOpenIqd").textContent = openOz && fx ? `${formatNumber(openOz * fx, 0)} د.ع` : "";
    document.getElementById("dailyCloseUsd").textContent = prevOz ? `$${formatNumber(prevOz, dec)}` : "—";
    document.getElementById("dailyCloseIqd").textContent = prevOz && fx ? `${formatNumber(prevOz * fx, 0)} د.ع` : "";
    fillGapCell("dailyGapBox", "dailyGapUsd", "dailyGapPct", "dailyGapIqd", openOz, prevOz);
    fillDiffTile("tileVsOpen", "vsOpenUsd", "vsOpenPct", "vsOpenIqd", "refOpenUsd", "refOpenIqd", openOz);
    fillDiffTile("tileVsClose", "vsCloseUsd", "vsClosePct", "vsCloseIqd", "refCloseUsd", "refCloseIqd", prevOz);

    // Weekly Open, Close, Open<->Close Gap, and Live/Stop comparisons
    const wkPrevInput = document.getElementById("weeklyPrevCloseInput");
    if (document.activeElement !== wkPrevInput) wkPrevInput.value = ms.weeklyPrevCloseOzInput || "";
    wkPrevInput.placeholder = weeklyPrevOz ? weeklyPrevOz.toFixed(metalKey === "SILVER" ? 3 : 2) : "تلقائي";

    document.getElementById("weeklyOpenUsd").textContent = weeklyOpenOz ? `$${formatNumber(weeklyOpenOz, dec)}` : "—";
    document.getElementById("weeklyOpenIqd").textContent = weeklyOpenOz && fx ? `${formatNumber(weeklyOpenOz * fx, 0)} د.ع` : "";
    document.getElementById("weeklyCloseUsd").textContent = weeklyPrevOz ? `$${formatNumber(weeklyPrevOz, dec)}` : "—";
    document.getElementById("weeklyCloseIqd").textContent = weeklyPrevOz && fx ? `${formatNumber(weeklyPrevOz * fx, 0)} د.ع` : "";
    fillGapCell("weeklyGapBox", "weeklyGapUsd", "weeklyGapPct", "weeklyGapIqd", weeklyOpenOz, weeklyPrevOz);
    fillDiffTile("tileVsWeeklyOpen", "vsWeeklyOpenUsd", "vsWeeklyOpenPct", "vsWeeklyOpenIqd", "refWeeklyOpenUsd", "refWeeklyOpenIqd", weeklyOpenOz);
    fillDiffTile("tileVsWeeklyClose", "vsWeeklyCloseUsd", "vsWeeklyClosePct", "vsWeeklyCloseIqd", "refWeeklyCloseUsd", "refWeeklyCloseIqd", weeklyPrevOz);

    // Gram comparison
    const cmpSel = document.getElementById("cmpGradeSelect");
    const cmpGrade = cfg.grades.find((g) => g.value === ms.cmpGradeVal) || cfg.grades[0];
    if (cmpSel.dataset.metal !== metalKey) {
      cmpSel.dataset.metal = metalKey;
      cmpSel.replaceChildren();
      cfg.grades.forEach((g) => {
        const opt = document.createElement("option");
        opt.value = g.value;
        opt.textContent = g.shortOpt;
        cmpSel.appendChild(opt);
      });
    }
    cmpSel.value = cmpGrade.value;

    const prevCloseInput = document.getElementById("prevCloseInput");
    if (document.activeElement !== prevCloseInput) prevCloseInput.value = ms.prevCloseOzInput;
    prevCloseInput.placeholder = prevOz ? prevOz.toFixed(metalKey === "SILVER" ? 3 : 2) : "تلقائي";
    document.getElementById("prevCloseIqdHint").textContent = prevOz && fx ? `يعادل ${formatNumber(prevOz * fx, 0)} د.ع` : "";

    const nowG = curOz ? (curOz / TROY_OUNCE_GRAMS) * cmpGrade.purity : null;
    const prevG = prevOz ? (prevOz / TROY_OUNCE_GRAMS) * cmpGrade.purity : null;
    document.getElementById("cmpPrevUsd").textContent = prevG ? `$${formatNumber(prevG, cfg.decimals)}` : "—";
    document.getElementById("cmpPrevIqd").textContent = prevG && fx ? `${formatNumber(prevG * fx, 0)} د.ع` : "";
    document.getElementById("cmpNowUsd").textContent = nowG ? `$${formatNumber(nowG, cfg.decimals)}` : "—";
    document.getElementById("cmpNowIqd").textContent = nowG && fx ? `${formatNumber(nowG * fx, 0)} د.ع` : "";
    const diffBox = document.getElementById("cmpDiffBox");
    diffBox.classList.remove("up", "down");
    if (nowG && prevG && prevG > 0) {
      const dg = nowG - prevG;
      const pct = (dg / prevG) * 100;
      const sgn = dg > cfg.thresh ? 1 : dg < -cfg.thresh ? -1 : 0;
      if (sgn > 0) diffBox.classList.add("up");
      else if (sgn < 0) diffBox.classList.add("down");
      const arrow = sgn > 0 ? "▲ " : sgn < 0 ? "▼ " : "";
      const pfx = sgn > 0 ? "+" : sgn < 0 ? "-" : "";
      document.getElementById("cmpDiffUsd").textContent = `${arrow}${pfx}$${formatNumber(Math.abs(dg), cfg.decimals)} (${pfx}${formatNumber(Math.abs(pct), 2)}%)`;
      if (fx) {
        const dIqd = dg * fx;
        const iP = dIqd >= 0.5 ? "+" : dIqd <= -0.5 ? "-" : "";
        document.getElementById("cmpDiffIqd").textContent = `${iP}${formatNumber(Math.abs(dIqd), 0)} د.ع / غرام`;
      } else {
        document.getElementById("cmpDiffIqd").textContent = "";
      }
    } else {
      document.getElementById("cmpDiffUsd").textContent = "—";
      document.getElementById("cmpDiffIqd").textContent = "";
    }

    function fillRangeBar(lowUsdElId, lowIqdElId, highUsdElId, highIqdElId, fillElId, loV, hiV) {
      const rDec = metalKey === "SILVER" && ((loV && hasSubCent(loV)) || (hiV && hasSubCent(hiV))) ? 3 : 2;
      document.getElementById(lowUsdElId).textContent = `أدنى: ${loV ? "$" + formatNumber(loV, rDec) : "—"}`;
      document.getElementById(lowIqdElId).textContent = loV && fx ? `${formatNumber(loV * fx, 0)} د.ع` : "";
      document.getElementById(highUsdElId).textContent = `أعلى: ${hiV ? "$" + formatNumber(hiV, rDec) : "—"}`;
      document.getElementById(highIqdElId).textContent = hiV && fx ? `${formatNumber(hiV * fx, 0)} د.ع` : "";
      const ratioPct = hiV && loV && curOz && hiV - loV > cfg.thresh
        ? Math.max(4, Math.min(100, ((curOz - loV) / (hiV - loV)) * 100))
        : 50;
      document.getElementById(fillElId).style.width = `${ratioPct}%`;
    }

    const lowOz = ms.lowOz ? (curOz ? Math.min(ms.lowOz, curOz) : ms.lowOz) : curOz;
    const highOz = ms.highOz ? (curOz ? Math.max(ms.highOz, curOz) : ms.highOz) : curOz;
    fillRangeBar("dayLowUsd", "dayLowIqd", "dayHighUsd", "dayHighIqd", "rangeFill", lowOz, highOz);

    const wkLowOz = ms.weeklyLowOz ? (curOz ? Math.min(ms.weeklyLowOz, curOz) : ms.weeklyLowOz) : curOz;
    const wkHighOz = ms.weeklyHighOz ? (curOz ? Math.max(ms.weeklyHighOz, curOz) : ms.weeklyHighOz) : curOz;
    fillRangeBar("weekLowUsd", "weekLowIqd", "weekHighUsd", "weekHighIqd", "weekRangeFill", wkLowOz, wkHighOz);

    renderChart();
  }

  function renderChart() {
    const metalKey = appState.activeMetal;
    const cfg = METALS[metalKey];
    const ms = appState[metalKey];
    const fx = parsePositive(appState.fxInput);
    const curOz = parsePositive(ms.ozInput);
    const tf = appState.chartTimeframe;
    const base = appState.chartBaseline;

    const tfLabels = {
      LIVE: "مباشر (آخر 45 نقطة)",
      ONE_HOUR: "حركة السوق (آخر ساعة)",
      FOUR_HOURS: "حركة السوق (آخر 4 ساعات)",
      DAY: "أداء السوق (الجلسة اليومية)",
      WEEK: "أداء السوق (آخر أسبوع تداول)"
    };
    document.getElementById("chartTitleText").textContent = `${cfg.arabicName} • ${tfLabels[tf]}`;

    document.querySelectorAll(".base-btn").forEach((b) => b.classList.toggle("active", b.dataset.base === base));
    document.querySelectorAll(".tf-btn").forEach((b) => b.classList.toggle("active", b.dataset.tf === tf));

    const pts = selectChartPoints(tf, ms, curOz);
    lastRenderedChartPoints = pts;
    const baselines = resolveChartBaselines(tf, pts, ms);
    const primaryIsClose = base === "PREV_CLOSE" && baselines.close;
    const refPrice = primaryIsClose ? baselines.close : (baselines.open || baselines.close || pts[0]?.priceUsd || curOz);
    const primaryLabel = primaryIsClose ? baselines.closeLabel : baselines.openLabel;
    const secPrice = primaryIsClose ? baselines.open : baselines.close;

    const latestP = pts.length ? pts[pts.length - 1].priceUsd : curOz;
    const valDec = metalKey === "SILVER" ? 3 : 2;
    const headerDeltaEl = document.getElementById("chartHeaderDelta");
    if (latestP && refPrice) {
      const d = latestP - refPrice;
      const pct = (d / refPrice) * 100;
      const sgn = d > cfg.thresh ? "+" : d < -cfg.thresh ? "-" : "";
      const iqdP = fx ? ` • ${d * fx >= 0.5 ? "+" : d * fx <= -0.5 ? "-" : ""}${formatNumber(Math.abs(d * fx), 0)} د.ع` : "";
      headerDeltaEl.textContent = `${primaryLabel}: ${sgn}$${formatNumber(Math.abs(d), valDec)} (${sgn}${formatNumber(Math.abs(pct), 2)}%)${iqdP}`;
      headerDeltaEl.style.color = d < -cfg.thresh ? "var(--trend-down)" : d > cfg.thresh ? "var(--trend-up)" : "var(--text-muted)";
    } else {
      headerDeltaEl.textContent = "";
    }

    // Inspector bar
    const idx = hoveredIndex !== null && pts.length ? Math.max(0, Math.min(pts.length - 1, hoveredIndex)) : null;
    const pt = pts.length ? pts[idx !== null ? idx : pts.length - 1] : null;
    const bar = document.getElementById("inspectorBar");
    bar.classList.toggle("active", idx !== null);
    document.getElementById("clearInspectBtn").classList.toggle("hidden", idx === null);
    document.getElementById("touchHint").classList.toggle("hidden", idx !== null || pts.length < 2);
    const showDay = tf === "WEEK" || (pts.length >= 2 && getTradingSessionKey(pts[0].timestampMs) !== getTradingSessionKey(pts[pts.length - 1].timestampMs)) || (tf !== "LIVE" && !getMarketSessionInfo().isOpen);

    if (pt) {
      const baseP = refPrice || pts[0].priceUsd;
      const diff = pt.priceUsd - baseP;
      const pct = baseP > 0 ? (diff / baseP) * 100 : 0;
      const sgn = diff > cfg.thresh ? "+" : diff < -cfg.thresh ? "-" : "";
      const diffIqd = fx ? ` | ${diff * fx >= 0.5 ? "+" : diff * fx <= -0.5 ? "-" : ""}${formatNumber(Math.abs(diff * fx), 0)} د.ع` : "";
      document.getElementById("inspectorPrefix").textContent = idx !== null ? "النقطة المحددة:" : "آخر نقطة:";
      document.getElementById("inspectorUsd").textContent = `$${formatNumber(pt.priceUsd, valDec)}`;
      document.getElementById("inspectorIqd").textContent = fx ? `(${formatNumber(pt.priceUsd * fx, 0)} د.ع)` : "";
      const iDiff = document.getElementById("inspectorDiff");
      iDiff.textContent = `${primaryLabel}: ${sgn}$${formatNumber(Math.abs(diff), valDec)} (${sgn}${formatNumber(Math.abs(pct), 2)}%)${diffIqd}`;
      iDiff.style.color = diff < -cfg.thresh ? "var(--trend-down)" : diff > cfg.thresh ? "var(--trend-up)" : "var(--text-muted)";
      const tStr = showDay ? formatBaghdadDayClock(pt.timestampMs) : formatBaghdadClock(pt.timestampMs, true);
      document.getElementById("inspectorTime").textContent = `التوقيت: ${tStr} (بغداد)`;
    } else {
      document.getElementById("inspectorUsd").textContent = "—";
      document.getElementById("inspectorIqd").textContent = "";
      document.getElementById("inspectorDiff").textContent = "";
      document.getElementById("inspectorTime").textContent = "التوقيت: —";
    }

    // Axis footer & legend
    document.getElementById("chartStartLabel").textContent = pts[0]
      ? `البداية: ${showDay ? formatBaghdadDayClock(pts[0].timestampMs) : formatBaghdadClock(pts[0].timestampMs)}`
      : "البداية: —";
    document.getElementById("chartMidLabel").textContent = pts.length >= 3
      ? (showDay ? formatBaghdadDayClock(pts[Math.floor(pts.length / 2)].timestampMs) : formatBaghdadClock(pts[Math.floor(pts.length / 2)].timestampMs))
      : "";
    document.getElementById("chartEndLabel").textContent = pts.length
      ? `الأحدث: ${showDay ? formatBaghdadDayClock(pts[pts.length - 1].timestampMs) : formatBaghdadClock(pts[pts.length - 1].timestampMs)}`
      : "الأحدث: —";

    const minMaxEl = document.getElementById("chartPeriodMinMax");
    minMaxEl.replaceChildren();
    if (pts.length >= 2) {
      const loP = Math.min(...pts.map((p) => p.priceUsd));
      const hiP = Math.max(...pts.map((p) => p.priceUsd));
      const sLo = document.createElement("span");
      sLo.className = "mono delta-down";
      sLo.textContent = `أدنى الفترة: $${formatNumber(loP, valDec)}${fx ? ` (${formatNumber(loP * fx, 0)} د.ع)` : ""}`;
      const sHi = document.createElement("span");
      sHi.className = "mono delta-up";
      sHi.textContent = `أعلى الفترة: $${formatNumber(hiP, valDec)}${fx ? ` (${formatNumber(hiP * fx, 0)} د.ع)` : ""}`;
      minMaxEl.appendChild(sLo);
      minMaxEl.appendChild(sHi);
    }

    const legend = document.getElementById("chartLegend");
    legend.replaceChildren();
    if (baselines.open) {
      const item = document.createElement("span");
      item.className = "legend-item mono";
      item.style.color = "var(--open-line)";
      const dot = document.createElement("span");
      dot.className = "legend-dot";
      dot.style.background = "var(--open-line)";
      item.appendChild(dot);
      item.appendChild(document.createTextNode(`${baselines.openLabel}: $${formatNumber(baselines.open, valDec)}${fx ? ` (${formatNumber(baselines.open * fx, 0)} د.ع)` : ""}`));
      legend.appendChild(item);
    }
    if (baselines.close) {
      const item = document.createElement("span");
      item.className = "legend-item mono";
      item.style.color = "var(--close-line)";
      const dot = document.createElement("span");
      dot.className = "legend-dot";
      dot.style.background = "var(--close-line)";
      item.appendChild(dot);
      item.appendChild(document.createTextNode(`${baselines.closeLabel}: $${formatNumber(baselines.close, valDec)}${fx ? ` (${formatNumber(baselines.close * fx, 0)} د.ع)` : ""}`));
      legend.appendChild(item);
    }

    const histArr = tf === "WEEK" ? ms.weeklySeries : (tf === "LIVE" ? ms.series : ms.intradaySeries);
    document.getElementById("chartLoadingOverlay").classList.toggle("hidden", !(tf !== "LIVE" && isFetchingHistory && (!histArr || histArr.length < 6)));
    document.getElementById("chartEmptyOverlay").classList.toggle("hidden", pts.length > 0);
    document.getElementById("chartSourceNote").textContent = tf !== "LIVE" && histArr?.length >= 6
      ? `بيانات الفترة مسجلة (${pts.length} نقطة)`
      : "";

    drawCanvasChart(pts, refPrice, secPrice, primaryIsClose, metalKey, idx, cfg.thresh);
  }

  function drawCanvasChart(pts, refPrice, secPrice, primaryIsClose, metalKey, idx, thresh) {
    const canvas = document.getElementById("priceChartCanvas");
    const box = canvas.parentElement;
    const dpr = Math.min(window.devicePixelRatio || 1, 2.5);
    const w = box.clientWidth || 320;
    const h = box.clientHeight || 220;
    canvas.width = Math.round(w * dpr);
    canvas.height = Math.round(h * dpr);
    const ctx = canvas.getContext("2d");
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    ctx.clearRect(0, 0, w, h);
    if (!pts.length) return;

    const vals = pts.map((p) => p.priceUsd);
    const dataMin = Math.min(...vals);
    const dataMax = Math.max(...vals);
    const floorSpan = metalKey === "SILVER" ? 0.02 : 0.25;
    const boundedSec = secPrice && Math.abs(secPrice - (dataMin + dataMax) / 2) <= Math.max(dataMax - dataMin, floorSpan) * 2.5 ? secPrice : null;
    const minV = Math.min(...[dataMin, refPrice, boundedSec].filter((v) => Number.isFinite(v)));
    const maxV = Math.max(...[dataMax, refPrice, boundedSec].filter((v) => Number.isFinite(v)));
    const rawSpan = Math.max(maxV - minV, floorSpan);
    const pad = Math.max(rawSpan * 0.16, maxV * 0.0005, floorSpan * 0.35);
    const lo = minV - pad;
    const hi = maxV + pad;
    const range = Math.max(hi - lo, 0.005);

    const hInset = 12;
    const topPad = 16;
    const botPad = 16;
    const usableW = Math.max(w - hInset * 2, 12);
    const usableH = Math.max(h - topPad - botPad, 12);

    const mapX = (i) => (pts.length <= 1 ? w - hInset : hInset + (i / (pts.length - 1)) * usableW);
    const mapY = (p) => topPad + (1 - Math.max(0, Math.min(1, (p - lo) / range))) * usableH;

    // Grid
    ctx.save();
    ctx.strokeStyle = "rgba(157, 180, 172, 0.16)";
    ctx.lineWidth = 1;
    ctx.setLineDash([4, 5]);
    [topPad, topPad + usableH * 0.5, topPad + usableH].forEach((y) => {
      ctx.beginPath();
      ctx.moveTo(0, y);
      ctx.lineTo(w, y);
      ctx.stroke();
    });
    ctx.restore();

    // Secondary reference line
    if (secPrice && secPrice >= lo && secPrice <= hi) {
      ctx.save();
      ctx.strokeStyle = primaryIsClose ? "rgba(245, 183, 73, 0.65)" : "rgba(79, 195, 247, 0.65)";
      ctx.lineWidth = 1.3;
      ctx.setLineDash(primaryIsClose ? [7, 5] : [3, 4]);
      const sy = mapY(secPrice);
      ctx.beginPath();
      ctx.moveTo(0, sy);
      ctx.lineTo(w, sy);
      ctx.stroke();
      ctx.restore();
    }

    // Primary reference line
    if (refPrice) {
      ctx.save();
      ctx.strokeStyle = primaryIsClose ? "#4FC3F7" : "#F5B749";
      ctx.lineWidth = 1.6;
      ctx.setLineDash(primaryIsClose ? [3, 4] : [8, 5]);
      const ry = Math.max(topPad, Math.min(topPad + usableH, mapY(refPrice)));
      ctx.beginPath();
      ctx.moveTo(0, ry);
      ctx.lineTo(w, ry);
      ctx.stroke();
      ctx.restore();
    }

    const latest = vals[vals.length - 1];
    const isDown = refPrice && latest - refPrice < -thresh;
    const strokeCol = isDown ? "#F27C7C" : "#5AD19A";
    const areaRgb = isDown ? "242, 124, 124" : "90, 209, 154";

    const grad = ctx.createLinearGradient(0, topPad, 0, topPad + usableH);
    grad.addColorStop(0, `rgba(${areaRgb}, 0.30)`);
    grad.addColorStop(1, `rgba(${areaRgb}, 0.0)`);

    ctx.beginPath();
    pts.forEach((p, i) => {
      const x = mapX(i);
      const y = mapY(p.priceUsd);
      if (i === 0) ctx.moveTo(x, y);
      else ctx.lineTo(x, y);
    });
    ctx.lineTo(mapX(pts.length - 1), topPad + usableH);
    ctx.lineTo(mapX(0), topPad + usableH);
    ctx.closePath();
    ctx.fillStyle = grad;
    ctx.fill();

    ctx.beginPath();
    pts.forEach((p, i) => {
      const x = mapX(i);
      const y = mapY(p.priceUsd);
      if (i === 0) ctx.moveTo(x, y);
      else ctx.lineTo(x, y);
    });
    ctx.strokeStyle = strokeCol;
    ctx.lineWidth = 2.4;
    ctx.lineJoin = "round";
    ctx.lineCap = "round";
    ctx.stroke();

    // End dot
    const ex = mapX(pts.length - 1);
    const ey = mapY(latest);
    ctx.beginPath();
    ctx.arc(ex, ey, 6.5, 0, Math.PI * 2);
    ctx.fillStyle = `rgba(${areaRgb}, 0.28)`;
    ctx.fill();
    ctx.beginPath();
    ctx.arc(ex, ey, 3.6, 0, Math.PI * 2);
    ctx.fillStyle = strokeCol;
    ctx.fill();

    // Crosshair on inspected index
    if (idx !== null && pts[idx]) {
      const cx = mapX(idx);
      const cy = mapY(pts[idx].priceUsd);
      ctx.save();
      ctx.strokeStyle = "rgba(255, 216, 107, 0.65)";
      ctx.lineWidth = 1.2;
      ctx.setLineDash([4, 4]);
      ctx.beginPath();
      ctx.moveTo(cx, topPad);
      ctx.lineTo(cx, topPad + usableH);
      ctx.stroke();
      ctx.beginPath();
      ctx.moveTo(0, cy);
      ctx.lineTo(w, cy);
      ctx.stroke();
      ctx.restore();

      ctx.beginPath();
      ctx.arc(cx, cy, 8, 0, Math.PI * 2);
      ctx.fillStyle = "rgba(255, 216, 107, 0.25)";
      ctx.fill();
      ctx.beginPath();
      ctx.arc(cx, cy, 4.2, 0, Math.PI * 2);
      ctx.fillStyle = "#FFD86B";
      ctx.fill();
    }

    // Y-axis scale pills
    const dec = metalKey === "SILVER" && range < 2.5 ? 3 : 2;
    ctx.font = "600 10px 'JetBrains Mono', monospace";
    [
      { val: hi, y: 14 },
      { val: (hi + lo) / 2, y: h / 2 + 3 },
      { val: lo, y: h - 8 }
    ].forEach((lbl) => {
      const txt = `$${formatNumber(lbl.val, dec)}`;
      const tw = ctx.measureText(txt).width + 8;
      ctx.fillStyle = "rgba(14, 38, 39, 0.78)";
      ctx.fillRect(6, lbl.y - 10, tw, 14);
      ctx.fillStyle = "rgba(157, 180, 172, 0.9)";
      ctx.fillText(txt, 10, lbl.y);
    });
  }

  function renderInputsAndFx() {
    const metalKey = appState.activeMetal;
    const cfg = METALS[metalKey];
    const ms = appState[metalKey];
    const fx = parsePositive(appState.fxInput);
    const oz = parsePositive(ms.ozInput);

    document.getElementById("ozLabel").textContent = cfg.ozLabel;
    document.getElementById("ingotStamp").textContent = cfg.stamp;
    const ozBadge = document.getElementById("ozBadge");
    ozBadge.textContent = !isOnline && ms.ozInput ? "من الكاش" : appState.autoSync ? `مباشر (${appState.pollSec}ث)` : "وضع يدوي";
    ozBadge.classList.toggle("warning", !isOnline && Boolean(ms.ozInput));

    const ozEl = document.getElementById("ozInput");
    if (document.activeElement !== ozEl) ozEl.value = ms.ozInput;
    document.getElementById("ozIqdFooter").textContent = oz && fx ? `${formatNumber(oz * fx, 0)} د.ع` : "أدخل سعر الصرف للعرض بالدينار";

    // Indicative Ounce Bid / Spot / Ask Strip
    const spIn = parseNonNegative(ms.spreadInput);
    let userSpreadOzUsd = 0;
    if (oz && spIn && spIn > 0) {
      if (ms.spreadMode === "PERCENT") {
        userSpreadOzUsd = oz * (spIn / 100);
      } else {
        const rawUsd = ms.spreadCurrency === "USD" ? spIn : (fx ? spIn / fx : 0);
        userSpreadOzUsd = ms.spreadScope === "PER_GRAM" ? rawUsd * TROY_OUNCE_GRAMS : rawUsd;
      }
    }
    const ozAskUsd = oz && userSpreadOzUsd > 0 ? oz + userSpreadOzUsd : (ms.marketAskUsd || null);
    const ozBidUsd = oz && userSpreadOzUsd > 0 ? Math.max(0, oz - userSpreadOzUsd) : (ms.marketBidUsd || null);
    const ozDec = metalKey === "SILVER" ? 3 : 2;
    const stripEl = document.getElementById("ingotBidAskStrip");
    const showStrip = Boolean(oz && (ozAskUsd || ozBidUsd));
    stripEl.classList.toggle("hidden", !showStrip);
    if (showStrip) {
      document.getElementById("ozAskUsd").textContent = ozAskUsd ? `$${formatNumber(ozAskUsd, ozDec)}` : "—";
      document.getElementById("ozAskIqd").textContent = ozAskUsd && fx ? `${formatNumber(ozAskUsd * fx, 0)} د.ع` : "";
      document.getElementById("ozSpotUsd").textContent = `$${formatNumber(oz, ozDec)}`;
      document.getElementById("ozSpotIqd").textContent = fx ? `${formatNumber(oz * fx, 0)} د.ع` : "";
      document.getElementById("ozBidUsd").textContent = ozBidUsd ? `$${formatNumber(ozBidUsd, ozDec)}` : "—";
      document.getElementById("ozBidIqd").textContent = ozBidUsd && fx ? `${formatNumber(ozBidUsd * fx, 0)} د.ع` : "";
    }

    // FX Card
    const fxMeta = FX_SOURCES[appState.fxSource];
    document.getElementById("fxBadge").textContent = fxMeta.badge;
    document.getElementById("fxNote").textContent = fxMeta.note;
    document.getElementById("fxSourceSelect").value = appState.fxSource;
    const fxAutoBtn = document.getElementById("toggleFxAutoBtn");
    fxAutoBtn.textContent = appState.fxAuto ? "صرف تلقائي" : "صرف يدوي";
    fxAutoBtn.classList.toggle("active", appState.fxAuto);

    const fxEl = document.getElementById("fxInput");
    if (document.activeElement !== fxEl) fxEl.value = appState.fxInput;
    document.getElementById("fxOfficialBtn").classList.toggle("active", appState.fxInput === "1510");
    document.getElementById("fxMarketBtn").classList.toggle("active", appState.fxInput === "1671");

    const fxApiHint = document.getElementById("fxApiHint");
    fxApiHint.classList.toggle("hidden", appState.fxSource !== "FX_API");
    fxApiHint.textContent = appState.fxApiRate ? `آخر مؤشر عالمي مجلوب: ${appState.fxApiRate} د.ع` : "جارٍ جلب مؤشر USD/IQD العالمي...";
    document.getElementById("fx100Usd").textContent = fx ? `100$ = ${formatNumber(fx * 100, 0)} د.ع` : "100$ = —";

    // Gold/Silver Ratio
    const gOz = parsePositive(appState.GOLD.ozInput);
    const sOz = parsePositive(appState.SILVER.ozInput);
    const ratioCard = document.getElementById("ratioCard");
    if (gOz && sOz) {
      const ratio = gOz / sOz;
      ratioCard.classList.remove("hidden");
      document.getElementById("ratioValue").textContent = `1 : ${formatNumber(ratio, 1)}`;
      document.getElementById("ratioDesc").textContent = `تعني أن أونصة ذهب واحدة تعادل قيمة ${formatNumber(ratio, 1)} أونصة فضة تقريباً (سعر الذهب ÷ سعر الفضة)، وتُستخدم لمقارنة قوة تسعير المعدنين.`;
      document.getElementById("hubRefRatio").textContent = `1:${formatNumber(ratio, 1)}`;
    } else {
      ratioCard.classList.add("hidden");
      document.getElementById("hubRefRatio").textContent = "—";
    }

    // Compact Hub Live Reference Strip
    document.getElementById("hubRefMetalName").textContent = cfg.arabicName;
    document.getElementById("hubRefOzUsd").textContent = oz ? `$${formatNumber(oz, ozDec)}` : "—";
    document.getElementById("hubRefFxIqd").textContent = fx ? `${formatNumber(fx, 0)} د.ع` : "—";
  }

  function renderPopularKarats() {
    const metalKey = appState.activeMetal;
    const cfg = METALS[metalKey];
    const ms = appState[metalKey];
    const fx = parsePositive(appState.fxInput);
    const curOz = parsePositive(ms.ozInput);
    const prevOz = effectivePrevCloseOz(ms);
    const gramBase = curOz ? curOz / TROY_OUNCE_GRAMS : null;
    const prevBase = prevOz ? prevOz / TROY_OUNCE_GRAMS : null;

    document.getElementById("popularTitle").textContent = metalKey === "GOLD"
      ? "أسعار الذهب الأكثر شعبية"
      : "عيارات الفضة الأكثر شعبية";

    const specs = metalKey === "GOLD"
      ? [
          { val: "21", sub: "الأكثر شعبية وتداولاً", flagship: true },
          { val: "24", sub: "الذهب الخالص (سبائك)", flagship: true },
          { val: "22", sub: "عيار 22 الخليجي", flagship: false },
          { val: "18", sub: "مجوهرات عيار 18", flagship: false }
        ]
      : [
          { val: "999", sub: "فضة خالصة (سبائك)", flagship: true },
          { val: "925", sub: "إسترليني (الأكثر شعبية)", flagship: true },
          { val: "999.9", sub: "فائقة النقاء 999.9", flagship: false },
          { val: "900", sub: "مسكوكات وعملات", flagship: false }
        ];

    const flagGrid = document.getElementById("popularFlagshipGrid");
    const secGrid = document.getElementById("popularSecondaryGrid");
    flagGrid.replaceChildren();
    secGrid.replaceChildren();

    specs.forEach((sp) => {
      const grade = cfg.grades.find((g) => g.value === sp.val);
      if (!grade) return;
      const usdPerG = gramBase ? gramBase * grade.purity : null;
      const iqdPerG = usdPerG && fx ? usdPerG * fx : null;

      const card = document.createElement("button");
      card.type = "button";
      card.className = "popular-karat-card" + (sp.flagship ? " flagship" : "") + (ms.gradeVal === grade.value ? " selected" : "");
      card.setAttribute("aria-pressed", String(ms.gradeVal === grade.value));

      const topRow = document.createElement("div");
      topRow.className = "popular-card-top";
      const pill = document.createElement("span");
      pill.className = "popular-karat-pill";
      pill.textContent = metalKey === "GOLD" ? `عيار ${grade.label}` : `نقاوة ${grade.label}`;
      topRow.appendChild(pill);

      if (usdPerG && prevBase && prevBase > 0) {
        const dUsd = usdPerG - prevBase * grade.purity;
        const pct = (dUsd / (prevBase * grade.purity)) * 100;
        const sgn = dUsd > cfg.thresh ? 1 : dUsd < -cfg.thresh ? -1 : 0;
        const arrow = sgn > 0 ? "▲ " : sgn < 0 ? "▼ " : "";
        const pfx = sgn > 0 ? "+" : sgn < 0 ? "-" : "";
        const dBadge = document.createElement("span");
        dBadge.className = "mono tiny-text bold ltr " + (sgn > 0 ? "delta-up" : sgn < 0 ? "delta-down" : "tiny-muted");
        dBadge.textContent = `${arrow}${pfx}${formatNumber(Math.abs(pct), 2)}%`;
        topRow.appendChild(dBadge);
      }

      const subEl = document.createElement("div");
      subEl.className = "tiny-text tiny-muted";
      subEl.textContent = sp.sub;

      const priceEl = document.createElement("div");
      priceEl.className = "popular-karat-price mono ltr";
      priceEl.textContent = usdPerG ? `$${formatNumber(usdPerG, cfg.decimals)} / غ` : "—";

      const iqdEl = document.createElement("div");
      iqdEl.className = "tiny-text tiny-muted mono ltr";
      iqdEl.textContent = iqdPerG ? `${formatNumber(iqdPerG, 0)} د.ع / غ` : "";

      card.appendChild(topRow);
      card.appendChild(subEl);
      card.appendChild(priceEl);
      if (iqdEl.textContent) card.appendChild(iqdEl);

      if (sp.flagship && usdPerG) {
        let bLabel = "";
        let bUsd = null;
        let bIqd = null;
        if (metalKey === "GOLD" && grade.value === "21") {
          bLabel = "المثقال (5 غ):";
          bUsd = usdPerG * 5;
          bIqd = iqdPerG ? iqdPerG * 5 : null;
        } else if (metalKey === "GOLD" && grade.value === "24") {
          bLabel = "أونصة (31.1 غ):";
          bUsd = curOz;
          bIqd = curOz && fx ? curOz * fx : null;
        } else if (metalKey === "SILVER" && grade.value === "999") {
          bLabel = "100 غرام:";
          bUsd = usdPerG * 100;
          bIqd = iqdPerG ? iqdPerG * 100 : null;
        } else if (metalKey === "SILVER" && grade.value === "925") {
          bLabel = "10 غرام:";
          bUsd = usdPerG * 10;
          bIqd = iqdPerG ? iqdPerG * 10 : null;
        }
        if (bLabel && bUsd !== null) {
          const bench = document.createElement("div");
          bench.className = "popular-karat-bench";
          const lbl = document.createElement("span");
          lbl.className = "tiny-muted";
          lbl.textContent = bLabel;
          const val = document.createElement("span");
          val.className = "mono bold ltr accent-highlight";
          val.textContent = bIqd ? `$${formatNumber(bUsd, 2)} • ${formatNumber(bIqd, 0)} د.ع` : `$${formatNumber(bUsd, 2)}`;
          bench.appendChild(lbl);
          bench.appendChild(val);
          card.appendChild(bench);
        }
      }

      card.addEventListener("click", () => {
        appState[metalKey].gradeVal = grade.value;
        appState[metalKey].cmpGradeVal = grade.value;
        appState.activeHubTab = "PIECE";
        saveToStorage();
        renderAll();
        document.getElementById("calcHubCard").scrollIntoView({ behavior: "smooth", block: "start" });
      });

      (sp.flagship ? flagGrid : secGrid).appendChild(card);
    });
  }

  function renderHubTabsAndPanels() {
    const tab = appState.activeHubTab || "PIECE";
    document.querySelectorAll(".hub-tab-btn").forEach((b) => {
      const active = b.dataset.hubTab === tab;
      b.classList.toggle("active", active);
      b.setAttribute("aria-selected", String(active));
    });
    document.getElementById("hubPanelPiece").classList.toggle("hidden", tab !== "PIECE");
    document.getElementById("hubPanelBudget").classList.toggle("hidden", tab !== "BUDGET");
    document.getElementById("hubPanelTable").classList.toggle("hidden", tab !== "TABLE");
    document.getElementById("hubPanelRates").classList.toggle("hidden", tab !== "RATES");
  }

  function renderGramTableAndPiece() {
    const metalKey = appState.activeMetal;
    const cfg = METALS[metalKey];
    const ms = appState[metalKey];
    const fx = parsePositive(appState.fxInput);
    const curOz = parsePositive(ms.ozInput);
    const prevOz = effectivePrevCloseOz(ms);

    document.getElementById("tableTitle").textContent = cfg.tableTitle;
    document.getElementById("tableHint").textContent = cfg.tableHint;
    document.getElementById("gradeColHeader").textContent = cfg.gradeCol;
    document.getElementById("iqdColHeader").classList.toggle("hidden", !fx);

    const tbody = document.getElementById("gramTableBody");
    tbody.replaceChildren();
    cfg.grades.forEach((g) => {
      const tr = document.createElement("tr");
      if (g.value === ms.gradeVal) tr.classList.add("selected");
      tr.addEventListener("click", () => {
        appState[metalKey].gradeVal = g.value;
        appState[metalKey].cmpGradeVal = g.value;
        appState.activeHubTab = "PIECE";
        saveToStorage();
        renderAll();
      });

      const tdGrade = document.createElement("td");
      const badge = document.createElement("span");
      badge.className = "grade-badge mono" + (g.hot || g.value === ms.gradeVal ? " hot" : "");
      badge.textContent = g.label;
      tdGrade.appendChild(badge);

      const tdPct = document.createElement("td");
      tdPct.className = "mono ltr";
      tdPct.textContent = `${formatNumber(g.purity * 100, g.value === "999.9" ? 2 : 1)}%`;

      const valUsd = curOz ? (curOz / TROY_OUNCE_GRAMS) * g.purity : null;
      const prevUsd = prevOz ? (prevOz / TROY_OUNCE_GRAMS) * g.purity : null;
      const tdUsd = document.createElement("td");
      tdUsd.className = "mono ltr";
      const mainUsd = document.createElement("span");
      mainUsd.textContent = valUsd ? formatNumber(valUsd, cfg.decimals) : "—";
      if (g.hot || g.value === ms.gradeVal) mainUsd.style.fontWeight = "700";
      tdUsd.appendChild(mainUsd);

      if (valUsd && prevUsd) {
        const dUsd = valUsd - prevUsd;
        const deltaSpan = document.createElement("span");
        const sgn = dUsd > cfg.thresh ? 1 : dUsd < -cfg.thresh ? -1 : 0;
        deltaSpan.className = "delta-mini " + (sgn > 0 ? "delta-up" : sgn < 0 ? "delta-down" : "tiny-muted");
        deltaSpan.textContent = `${sgn > 0 ? "+" : sgn < 0 ? "-" : ""}$${formatNumber(Math.abs(dUsd), cfg.decimals)}`;
        tdUsd.appendChild(deltaSpan);
      }

      tr.appendChild(tdGrade);
      tr.appendChild(tdPct);
      tr.appendChild(tdUsd);

      if (fx) {
        const tdIqd = document.createElement("td");
        tdIqd.className = "mono ltr";
        const valIqd = valUsd ? valUsd * fx : null;
        const mainIqd = document.createElement("span");
        mainIqd.textContent = valIqd ? formatNumber(valIqd, 0) : "—";
        if (g.hot || g.value === ms.gradeVal) mainIqd.style.fontWeight = "700";
        tdIqd.appendChild(mainIqd);
        if (valIqd && prevUsd) {
          const dIqd = valIqd - prevUsd * fx;
          const sgnI = dIqd > 0.5 ? 1 : dIqd < -0.5 ? -1 : 0;
          const deltaSpan = document.createElement("span");
          deltaSpan.className = "delta-mini " + (sgnI > 0 ? "delta-up" : sgnI < 0 ? "delta-down" : "tiny-muted");
          deltaSpan.textContent = `${sgnI > 0 ? "+" : sgnI < 0 ? "-" : ""}${formatNumber(Math.abs(dIqd), 0)}`;
          tdIqd.appendChild(deltaSpan);
        }
        tr.appendChild(tdIqd);
      }
      tbody.appendChild(tr);
    });

    // Piece Calculator Controls
    document.getElementById("pieceTitle").textContent = cfg.pieceTitle;
    document.getElementById("pieceGradeLabel").textContent = cfg.gradeLabel;

    const pillsContainer = document.getElementById("pieceGradePills");
    pillsContainer.replaceChildren();
    cfg.grades.forEach((g) => {
      const btn = document.createElement("button");
      btn.type = "button";
      const isSelected = g.value === ms.gradeVal;
      btn.className = "grade-pill-btn" + (isSelected ? " active" : "");
      btn.setAttribute("aria-pressed", String(isSelected));
      const mainLbl = document.createElement("span");
      mainLbl.textContent = metalKey === "GOLD" ? `عيار ${g.label}` : g.label;
      const subLbl = document.createElement("span");
      subLbl.className = "grade-pill-sub mono ltr";
      subLbl.textContent = `${formatNumber(g.purity * 100, g.value === "999.9" ? 2 : 1)}%`;
      btn.appendChild(mainLbl);
      btn.appendChild(subLbl);
      btn.addEventListener("click", () => {
        appState[metalKey].gradeVal = g.value;
        appState[metalKey].cmpGradeVal = g.value;
        saveToStorage();
        renderAll();
      });
      pillsContainer.appendChild(btn);
    });

    document.getElementById("weightUnitSelect").value = ms.weightUnit;
    const wEl = document.getElementById("weightInput");
    if (document.activeElement !== wEl) wEl.value = ms.wtInput;

    const chipsRow = document.getElementById("weightChipsRow");
    if (chipsRow.dataset.metal !== metalKey) {
      chipsRow.dataset.metal = metalKey;
      chipsRow.replaceChildren();
      cfg.chips.forEach((chip) => {
        const btn = document.createElement("button");
        btn.type = "button";
        btn.className = "weight-chip";
        btn.textContent = chip.label;
        btn.addEventListener("click", () => {
          appState[metalKey].wtInput = chip.weight;
          appState[metalKey].weightUnit = chip.unit;
          saveToStorage();
          renderAll();
        });
        chipsRow.appendChild(btn);
      });
    }

    document.getElementById("makingTypeSelect").value = ms.makingType;
    document.getElementById("makingCurrencySelect").value = ms.makingCurrency;
    const mkEl = document.getElementById("makingFeeInput");
    if (document.activeElement !== mkEl) mkEl.value = ms.makingFeeInput;

    // Spread controls
    const isPercentSpread = (ms.spreadMode || "PERCENT") === "PERCENT";
    document.getElementById("spreadModeShort").textContent = isPercentSpread ? "نسبة مئوية" : "مبلغ رقمي";
    document.getElementById("spreadModePercentBtn").classList.toggle("active", isPercentSpread);
    document.getElementById("spreadModeAmountBtn").classList.toggle("active", !isPercentSpread);
    document.getElementById("spreadInputLayout").classList.toggle("amount-mode", !isPercentSpread);
    document.getElementById("spreadScopeSelect").classList.toggle("hidden", isPercentSpread);
    document.getElementById("spreadPercentPrefix").classList.toggle("hidden", !isPercentSpread);
    document.getElementById("spreadCurrencySelect").classList.toggle("hidden", isPercentSpread);
    document.getElementById("spreadScopeSelect").value = ms.spreadScope || "PER_GRAM";
    document.getElementById("spreadCurrencySelect").value = ms.spreadCurrency || "USD";
    const spEl = document.getElementById("spreadInput");
    if (document.activeElement !== spEl) spEl.value = ms.spreadInput || "";

    const res = computePiece(metalKey, ms, fx);

    // Simultaneous 5-Unit Equivalents Converter Strip
    const eqStrip = document.getElementById("unitEquivalentsStrip");
    const eqGrid = document.getElementById("unitEquivalentsGrid");
    eqGrid.replaceChildren();
    eqStrip.classList.toggle("hidden", !res.unitEquivalents.length);
    res.unitEquivalents.forEach((eq) => {
      const tile = document.createElement("div");
      tile.className = "unit-eq-tile" + (eq.unit === ms.weightUnit ? " current" : "");
      const vSpan = document.createElement("span");
      vSpan.className = "mono tiny-bold" + (eq.unit === ms.weightUnit ? " accent-highlight" : "");
      vSpan.textContent = eq.valText;
      const lSpan = document.createElement("span");
      lSpan.className = "tiny-text tiny-muted";
      lSpan.textContent = eq.label;
      tile.appendChild(vSpan);
      tile.appendChild(lSpan);
      eqGrid.appendChild(tile);
    });

    document.getElementById("stagePreUsd").textContent = res.metalUsd !== null ? `$${formatNumber(res.metalUsd, 2)}` : "—";
    document.getElementById("stagePreIqd").textContent = res.metalIqd !== null ? `${formatNumber(res.metalIqd, 0)} د.ع` : "";
    document.getElementById("stagePostUsd").textContent = res.subUsd !== null ? `$${formatNumber(res.subUsd, 2)}` : (res.mkMissingFx ? "بحاجة لسعر الصرف" : "—");
    document.getElementById("stagePostIqd").textContent = res.subIqd !== null && !res.mkMissingFx ? `${formatNumber(res.subIqd, 0)} د.ع` : "";

    const bidAskGrid = document.getElementById("spreadBidAskGrid");
    bidAskGrid.classList.toggle("hidden", !res.hasSpread);
    if (res.hasSpread) {
      document.getElementById("stageAskUsd").textContent = res.totUsd !== null
        ? `$${formatNumber(res.totUsd, 2)}`
        : (res.anyMissingFx ? "بحاجة لسعر الصرف" : "—");
      document.getElementById("stageAskIqd").textContent = res.totIqd !== null && !res.anyMissingFx
        ? `${formatNumber(res.totIqd, 0)} د.ع`
        : "";
      document.getElementById("stageBidUsd").textContent = res.bidUsd !== null ? `$${formatNumber(res.bidUsd, 2)}` : "—";
      document.getElementById("stageBidIqd").textContent = res.bidIqd !== null ? `${formatNumber(res.bidIqd, 0)} د.ع` : "";
    }

    const extras = [];
    if (res.hasMk) extras.push("المصنعية");
    if (res.hasSpread) extras.push("السبريد");
    const baseTotalLabel = extras.length
      ? `السعر الإجمالي (شامل ${extras.join(" و")})`
      : (res.metalUsd !== null ? `السعر الإجمالي (${cfg.arabicName} خام)` : "السعر الإجمالي");
    document.getElementById("totalLabel").textContent = res.hasSpread ? `${baseTotalLabel} — Ask` : baseTotalLabel;

    document.getElementById("totalUsd").textContent = `$${res.totUsd !== null ? formatNumber(res.totUsd, 2) : "—"}`;
    document.getElementById("totalIqd").textContent = fx && res.totIqd !== null
      ? `${formatNumber(res.totIqd, 0)} دينار عراقي`
      : (res.mkMissingFx
          ? "أدخل سعر الصرف لتحويل مصنعية الدينار إلى دولار"
          : (res.spMissingFx ? "أدخل سعر الصرف لتحويل سبريد الدينار إلى دولار" : ""));

    const detailsEl = document.getElementById("breakdownDetails");
    detailsEl.replaceChildren();
    const rows = [];
    if (res.grams && ms.weightUnit !== "GRAM") rows.push(["الوزن المعادل بالغرام:", `${formatNumber(res.grams, 3)} غ`]);
    if (res.pureGrams) rows.push([cfg.pureLabel, `${formatNumber(res.pureGrams, 3)} غ`]);
    if (res.fineOz) rows.push(["الأونصة الخالصة (المعيار العالمي):", `${formatNumber(res.fineOz, 4)} أونصة خالصة`]);
    if (res.mithqals) rows.push(["المعادل بالمثقال العراقي:", `${formatNumber(res.mithqals, 2)} مثقال`]);
    if (res.hasMk) {
      const mkTxt = res.mkUsd !== null
        ? `$${formatNumber(res.mkUsd, 2)}${fx && res.mkIqd !== null ? ` (${formatNumber(res.mkIqd, 0)} د.ع)` : ""}`
        : `${formatNumber(res.mkIqd, 0)} د.ع`;
      rows.push(["أجور المصنعية:", mkTxt]);
    }
    if (res.hasSpread) {
      const spLabel = (ms.spreadMode || "PERCENT") === "PERCENT"
        ? `السبريد / الهامش (${formatNumber(res.spVal, 2)}%):`
        : `السبريد / الهامش (${(ms.spreadScope || "PER_GRAM") === "PER_GRAM" ? "لكل غرام" : "شامل"}):`;
      const spTxt = res.spUsd !== null
        ? `$${formatNumber(res.spUsd, 2)}${fx && res.spIqd !== null ? ` (${formatNumber(res.spIqd, 0)} د.ع)` : ""}`
        : `${formatNumber(res.spIqd, 0)} د.ع`;
      rows.push([spLabel, spTxt]);
    }
    if (res.hasSpread && res.bidUsd !== null) {
      rows.push([
        "سعر الاسترداد / البيع (Bid):",
        `$${formatNumber(res.bidUsd, 2)}${fx && res.bidIqd !== null ? ` (${formatNumber(res.bidIqd, 0)} د.ع)` : ""}`
      ]);
    }

    detailsEl.classList.toggle("hidden", rows.length === 0);
    rows.forEach(([lbl, val]) => {
      const r = document.createElement("div");
      r.className = "breakdown-row";
      const s1 = document.createElement("span");
      s1.className = "tiny-muted";
      s1.textContent = lbl;
      const s2 = document.createElement("span");
      s2.className = "mono ltr";
      s2.textContent = val;
      r.appendChild(s1);
      r.appendChild(s2);
      detailsEl.appendChild(r);
    });

    const hasSummary = Boolean(res.summary);
    document.getElementById("copyInvoiceBtn").disabled = !hasSummary;
    document.getElementById("saveValuationBtn").disabled = !hasSummary;
    document.getElementById("shareInvoiceBtn").disabled = !hasSummary;

    // Reverse budget (exact inverse with Making + Spread (% or fixed $/IQD), tax-free)
    document.getElementById("budgetHint").textContent = `يحسب الوزن التقريبي لـ ${res.grade.shortOpt} شامل المصنعية والسبريد المحددة أعلاه.`;
    document.getElementById("budgetCurrencySelect").value = ms.budgetCurrency;
    const bEl = document.getElementById("budgetInput");
    if (document.activeElement !== bEl) bEl.value = ms.budgetInput;
    bEl.placeholder = ms.budgetCurrency === "IQD" ? "1000000" : "500";

    const presetsEl = document.getElementById("budgetPresetsRow");
    presetsEl.replaceChildren();
    const presets = ms.budgetCurrency === "IQD"
      ? [
          { val: "250000", lbl: "250 ألف د.ع" },
          { val: "500000", lbl: "500 ألف د.ع" },
          { val: "1000000", lbl: "1 مليون د.ع" },
          { val: "2000000", lbl: "2 مليون د.ع" }
        ]
      : [
          { val: "100", lbl: "$100" },
          { val: "500", lbl: "$500" },
          { val: "1000", lbl: "$1,000" },
          { val: "2500", lbl: "$2,500" }
        ];
    presets.forEach((p) => {
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "fx-pill" + (ms.budgetInput === p.val ? " active" : "");
      btn.textContent = p.lbl;
      btn.addEventListener("click", () => {
        appState[metalKey].budgetInput = p.val;
        saveToStorage();
        renderGramTableAndPiece();
      });
      presetsEl.appendChild(btn);
    });

    const budgetVal = parsePositive(ms.budgetInput);
    const warnEl = document.getElementById("budgetWarning");
    const eqEl = document.getElementById("budgetEqUsd");
    const gridEl = document.getElementById("budgetTilesGrid");
    warnEl.classList.add("hidden");
    eqEl.classList.add("hidden");
    gridEl.classList.add("hidden");

    if (curOz && budgetVal) {
      const mkNum = parseNonNegative(ms.makingFeeInput) || 0;
      const spNum = parseNonNegative(ms.spreadInput) || 0;
      const spMode = ms.spreadMode || "PERCENT";
      const spScope = ms.spreadScope || "PER_GRAM";
      const spCurr = ms.spreadCurrency || "USD";
      const needsFx = ms.budgetCurrency === "IQD" ||
        (mkNum > 0 && ms.makingCurrency === "IQD") ||
        (spNum > 0 && spMode === "AMOUNT" && spCurr === "IQD");
      if (needsFx && !fx) {
        warnEl.textContent = "أدخل سعر صرف الدولار لتحويل الميزانية بالدينار العراقي.";
        warnEl.classList.remove("hidden");
      } else {
        const budgetUsd = ms.budgetCurrency === "USD" ? budgetVal : budgetVal / fx;
        const spreadPctMult = spNum > 0 && spMode === "PERCENT" ? 1 + spNum / 100 : 1;
        const mkPerG = mkNum > 0 && ms.makingType === "PER_GRAM" ? (ms.makingCurrency === "USD" ? mkNum : mkNum / fx) : 0;
        const mkFixed = mkNum > 0 && ms.makingType === "TOTAL" ? (ms.makingCurrency === "USD" ? mkNum : mkNum / fx) : 0;
        const spPerG = spNum > 0 && spMode === "AMOUNT" && spScope === "PER_GRAM" ? (spCurr === "USD" ? spNum : spNum / fx) : 0;
        const spFixed = spNum > 0 && spMode === "AMOUNT" && spScope === "TOTAL" ? (spCurr === "USD" ? spNum : spNum / fx) : 0;

        const netBeforeSpread = (budgetUsd - spFixed) / spreadPctMult;
        const netUsd = netBeforeSpread - mkFixed;
        const effPerG = (curOz / TROY_OUNCE_GRAMS) * res.purity + mkPerG + spPerG / spreadPctMult;

        if ((mkFixed > 0 || spFixed > 0) && netUsd <= 0) {
          warnEl.textContent = "الميزانية أقل من أجور المصنعية / السبريد الثابت المحدد.";
          warnEl.classList.remove("hidden");
        } else if (netUsd > 0 && effPerG > 0) {
          const bGrams = netUsd / effPerG;
          eqEl.textContent = ms.budgetCurrency === "IQD"
            ? `يعادل $${formatNumber(budgetUsd, 2)}`
            : (fx ? `يعادل ${formatNumber(budgetUsd * fx, 0)} د.ع` : "");
          if (eqEl.textContent) eqEl.classList.remove("hidden");
          document.getElementById("budgetGrams").textContent = `${formatNumber(bGrams, 2)} غ`;
          document.getElementById("budgetMithqals").textContent = `${formatNumber(bGrams / 5, 2)} مثقال`;
          document.getElementById("budgetOunces").textContent = `${formatNumber(bGrams / TROY_OUNCE_GRAMS, 3)} أونصة`;
          gridEl.classList.remove("hidden");
        }
      }
    }
  }

  function renderSaved() {
    const card = document.getElementById("savedCard");
    const list = document.getElementById("savedList");
    const items = appState.savedValuations || [];
    card.classList.toggle("hidden", items.length === 0);
    if (!items.length) return;
    document.getElementById("savedTitle").textContent = `سجل التسعيرات المحفوظة (${items.length})`;
    list.replaceChildren();
    items.forEach((item) => {
      const row = document.createElement("div");
      row.className = "saved-item";
      const info = document.createElement("div");
      const title = document.createElement("div");
      title.className = "tiny-bold";
      title.textContent = `${item.metalName} • ${item.gradeLabel} • ${item.weightSummary}`;
      const price = document.createElement("div");
      price.className = "small-text accent-highlight";
      price.textContent = `${item.totalUsdText}${item.totalIqdText ? ` • ${item.totalIqdText}` : ""}`;
      const dt = document.createElement("div");
      dt.className = "tiny-text tiny-muted";
      dt.textContent = item.timestampFormatted;
      info.appendChild(title);
      info.appendChild(price);
      info.appendChild(dt);

      const acts = document.createElement("div");
      acts.className = "saved-item-actions";
      const copyB = document.createElement("button");
      copyB.type = "button";
      copyB.className = "icon-btn";
      copyB.title = "نسخ";
      copyB.textContent = "📋";
      copyB.addEventListener("click", () => {
        copyText(item.fullSummary);
        showToast("تم نسخ التسعيرة المحفوظة إلى الحافظة ✓");
      });
      const delB = document.createElement("button");
      delB.type = "button";
      delB.className = "icon-btn";
      delB.title = "حذف";
      delB.textContent = "🗑";
      delB.addEventListener("click", () => {
        appState.savedValuations = appState.savedValuations.filter((x) => x.id !== item.id);
        saveToStorage();
        renderSaved();
      });
      acts.appendChild(copyB);
      acts.appendChild(delB);

      row.appendChild(info);
      row.appendChild(acts);
      list.appendChild(row);
    });
  }

  function renderAll() {
    document.body.className = appState.activeMetal === "SILVER" ? "theme-silver" : "theme-gold";
    document.getElementById("tabGold").classList.toggle("active", appState.activeMetal === "GOLD");
    document.getElementById("tabSilver").classList.toggle("active", appState.activeMetal === "SILVER");
    renderSyncBanner();
    renderPopularKarats();
    renderInputsAndFx();
    renderPerformanceAndChart();
    renderHubTabsAndPanels();
    renderGramTableAndPiece();
    renderSaved();
  }

  function showToast(text) {
    const el = document.getElementById("toast");
    el.textContent = text;
    el.classList.remove("hidden");
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => el.classList.add("hidden"), 2400);
  }

  async function copyText(txt) {
    try {
      await navigator.clipboard.writeText(txt);
    } catch (_) {
      const ta = document.createElement("textarea");
      ta.value = txt;
      document.body.appendChild(ta);
      ta.select();
      document.execCommand("copy");
      document.body.removeChild(ta);
    }
  }

  function restartPolling() {
    clearInterval(pollTimer);
    pollTimer = setInterval(() => {
      if ((appState.autoSync || (appState.fxAuto && appState.fxSource === "FX_API")) && navigator.onLine) {
        fetchLivePrices(false);
        refreshAllHistories(false);
      }
    }, appState.pollSec === 1 ? 1000 : 5000);
  }

  // --- Event Listeners ---
  function bindEvents() {
    document.querySelectorAll(".metal-tab").forEach((btn) => {
      btn.addEventListener("click", () => {
        appState.activeMetal = btn.dataset.metal;
        hoveredIndex = null;
        saveToStorage();
        renderAll();
      });
    });

    document.querySelectorAll(".poll-btn").forEach((btn) => {
      btn.addEventListener("click", () => {
        appState.pollSec = Number(btn.dataset.poll) === 1 ? 1 : 5;
        appState.autoSync = true;
        saveToStorage();
        restartPolling();
        fetchLivePrices(true);
        renderAll();
      });
    });

    document.getElementById("toggleAutoSyncBtn").addEventListener("click", () => {
      appState.autoSync = !appState.autoSync;
      saveToStorage();
      if (appState.autoSync) fetchLivePrices(true);
      renderAll();
    });

    document.getElementById("manualRefreshBtn").addEventListener("click", () => {
      appState.autoSync = true;
      if (appState.fxSource !== "MANUAL") {
        appState.fxAuto = true;
        if (FX_SOURCES[appState.fxSource]?.preset) appState.fxInput = FX_SOURCES[appState.fxSource].preset;
      }
      saveToStorage();
      fetchLivePrices(true);
      refreshAllHistories(true);
      renderAll();
    });

    document.getElementById("restoreCacheBtn").addEventListener("click", () => {
      if (cachedSnapshot.goldOzUsd) appState.GOLD.ozInput = cachedSnapshot.goldOzUsd.toFixed(2);
      if (cachedSnapshot.silverOzUsd) appState.SILVER.ozInput = cachedSnapshot.silverOzUsd.toFixed(silverOzDecimals(cachedSnapshot.silverOzUsd));
      if (cachedSnapshot.usdToIqdApi && appState.fxAuto && appState.fxSource === "FX_API") {
        appState.fxInput = formatCleanDecimal(cachedSnapshot.usdToIqdApi, 2);
      }
      saveToStorage();
      renderAll();
      showToast("تمت استعادة آخر أسعار مخزّنة من ذاكرة الجهاز ✓");
    });

    document.getElementById("resetPieceBtn").addEventListener("click", () => {
      const m = appState.activeMetal;
      const ms = appState[m];
      ms.wtInput = "";
      ms.weightUnit = "GRAM";
      ms.gradeVal = METALS[m].defaultGrade;
      ms.makingFeeInput = "";
      ms.makingType = "PER_GRAM";
      ms.makingCurrency = "USD";
      ms.spreadInput = "";
      ms.spreadMode = "PERCENT";
      ms.spreadScope = "PER_GRAM";
      ms.spreadCurrency = "USD";
      ms.budgetInput = "";
      ms.budgetCurrency = "IQD";
      saveToStorage();
      renderAll();
      showToast("تم تفريغ حقول القطعة الحالية");
    });

    document.querySelectorAll(".scope-btn").forEach((btn) => {
      btn.addEventListener("click", () => {
        appState.perfScope = btn.dataset.scope;
        saveToStorage();
        renderPerformanceAndChart();
      });
    });

    document.getElementById("ozInput").addEventListener("input", (e) => {
      const clean = sanitizeDecimalInput(e.target.value);
      e.target.value = clean;
      appState.autoSync = false;
      appState[appState.activeMetal].ozInput = clean;
      saveToStorage();
      renderAll();
    });

    document.getElementById("prevCloseInput").addEventListener("input", (e) => {
      const clean = sanitizeDecimalInput(e.target.value);
      e.target.value = clean;
      const ms = appState[appState.activeMetal];
      ms.prevCloseOzInput = clean;
      ms.prevCloseAuto = clean.trim().length === 0;
      saveToStorage();
      renderAll();
    });

    document.getElementById("weeklyPrevCloseInput").addEventListener("input", (e) => {
      const clean = sanitizeDecimalInput(e.target.value);
      e.target.value = clean;
      const ms = appState[appState.activeMetal];
      ms.weeklyPrevCloseOzInput = clean;
      ms.weeklyPrevCloseAuto = clean.trim().length === 0;
      saveToStorage();
      renderAll();
    });

    document.getElementById("cmpGradeSelect").addEventListener("change", (e) => {
      appState[appState.activeMetal].cmpGradeVal = e.target.value;
      saveToStorage();
      renderAll();
    });

    document.querySelectorAll(".base-btn").forEach((b) => {
      b.addEventListener("click", () => {
        appState.chartBaseline = b.dataset.base;
        hoveredIndex = null;
        saveToStorage();
        renderChart();
      });
    });

    document.querySelectorAll(".tf-btn").forEach((b) => {
      b.addEventListener("click", () => {
        appState.chartTimeframe = b.dataset.tf;
        hoveredIndex = null;
        saveToStorage();
        if (b.dataset.tf !== "LIVE") refreshAllHistories(false);
        renderChart();
      });
    });

    document.getElementById("clearInspectBtn").addEventListener("click", () => {
      hoveredIndex = null;
      renderChart();
    });

    // Interactive chart pointer scrub/tap
    const canvasBox = document.getElementById("priceChartCanvas").parentElement;
    let draggingChart = false;
    function updateHoverFromEvent(clientX) {
      const pts = lastRenderedChartPoints;
      if (!pts.length) return;
      const rect = canvasBox.getBoundingClientRect();
      const usableW = Math.max(rect.width - 24, 1);
      const ratio = Math.max(0, Math.min(1, (clientX - rect.left - 12) / usableW));
      hoveredIndex = Math.round(ratio * (pts.length - 1));
      renderChart();
    }
    canvasBox.addEventListener("pointerdown", (e) => {
      if (!lastRenderedChartPoints.length) return;
      draggingChart = true;
      updateHoverFromEvent(e.clientX);
    });
    canvasBox.addEventListener("pointermove", (e) => {
      if (!draggingChart) return;
      updateHoverFromEvent(e.clientX);
    });
    window.addEventListener("pointerup", () => {
      draggingChart = false;
    });
    window.addEventListener("pointercancel", () => {
      draggingChart = false;
    });

    // FX controls
    document.getElementById("fxSourceSelect").addEventListener("change", (e) => {
      const src = e.target.value;
      appState.fxSource = src;
      if (src === "MANUAL") appState.fxAuto = false;
      else {
        appState.fxAuto = true;
        if (FX_SOURCES[src].preset) appState.fxInput = FX_SOURCES[src].preset;
        else if (appState.fxApiRate) appState.fxInput = appState.fxApiRate;
      }
      saveToStorage();
      if (src === "FX_API") fetchLivePrices(true);
      renderAll();
    });

    document.getElementById("toggleFxAutoBtn").addEventListener("click", () => {
      appState.fxAuto = !appState.fxAuto;
      if (appState.fxAuto) {
        if (appState.fxSource === "MANUAL") appState.fxSource = "MARKET";
        if (FX_SOURCES[appState.fxSource].preset) appState.fxInput = FX_SOURCES[appState.fxSource].preset;
        else if (appState.fxApiRate) appState.fxInput = appState.fxApiRate;
      } else {
        appState.fxSource = "MANUAL";
      }
      saveToStorage();
      if (appState.fxAuto && appState.fxSource === "FX_API") fetchLivePrices(true);
      renderAll();
    });

    document.getElementById("fxInput").addEventListener("input", (e) => {
      const clean = sanitizeDecimalInput(e.target.value);
      e.target.value = clean;
      appState.fxInput = clean;
      appState.fxSource = "MANUAL";
      appState.fxAuto = false;
      saveToStorage();
      renderAll();
    });

    function adjustFx(delta) {
      const cur = parsePositive(appState.fxInput) || 1671;
      appState.fxInput = formatCleanDecimal(Math.max(100, cur + delta), 2);
      appState.fxSource = "MANUAL";
      appState.fxAuto = false;
      saveToStorage();
      renderAll();
    }
    document.getElementById("fxMinus10").addEventListener("click", () => adjustFx(-10));
    document.getElementById("fxPlus10").addEventListener("click", () => adjustFx(10));
    document.getElementById("fxOfficialBtn").addEventListener("click", () => {
      appState.fxInput = "1510";
      appState.fxSource = "OFFICIAL";
      appState.fxAuto = true;
      saveToStorage();
      renderAll();
    });
    document.getElementById("fxMarketBtn").addEventListener("click", () => {
      appState.fxInput = "1671";
      appState.fxSource = "MARKET";
      appState.fxAuto = true;
      saveToStorage();
      renderAll();
    });

    // Quick-jump bar & Hub navigation
    document.querySelectorAll(".quick-jump-btn").forEach((btn) => {
      btn.addEventListener("click", () => {
        document.querySelectorAll(".quick-jump-btn").forEach((b) => b.classList.toggle("active", b === btn));
        const jump = btn.dataset.jump;
        if (jump === "popular") {
          document.getElementById("popularKaratsCard").scrollIntoView({ behavior: "smooth", block: "start" });
        } else if (jump === "hub-piece") {
          appState.activeHubTab = "PIECE";
          saveToStorage();
          renderHubTabsAndPanels();
          document.getElementById("calcHubCard").scrollIntoView({ behavior: "smooth", block: "start" });
        } else if (jump === "market") {
          document.getElementById("marketPerfSection").scrollIntoView({ behavior: "smooth", block: "start" });
        } else if (jump === "saved") {
          const savedCard = document.getElementById("savedCard");
          if (savedCard.classList.contains("hidden")) {
            showToast("لا توجد تسعيرات محفوظة بعد — اضغط «حفظ» داخل الحاسبة.");
          } else {
            savedCard.scrollIntoView({ behavior: "smooth", block: "start" });
          }
        }
      });
    });

    document.getElementById("popularToHubBtn").addEventListener("click", () => {
      appState.activeHubTab = "PIECE";
      saveToStorage();
      renderHubTabsAndPanels();
      document.getElementById("calcHubCard").scrollIntoView({ behavior: "smooth", block: "start" });
    });

    document.getElementById("hubRefStripBtn").addEventListener("click", () => {
      appState.activeHubTab = "RATES";
      saveToStorage();
      renderHubTabsAndPanels();
    });

    document.querySelectorAll(".hub-tab-btn").forEach((btn) => {
      btn.addEventListener("click", () => {
        appState.activeHubTab = btn.dataset.hubTab || "PIECE";
        saveToStorage();
        renderHubTabsAndPanels();
      });
    });

    document.getElementById("weightUnitSelect").addEventListener("change", (e) => {
      appState[appState.activeMetal].weightUnit = e.target.value;
      saveToStorage();
      renderAll();
    });
    document.getElementById("weightInput").addEventListener("input", (e) => {
      const clean = sanitizeDecimalInput(e.target.value);
      e.target.value = clean;
      appState[appState.activeMetal].wtInput = clean;
      saveToStorage();
      renderGramTableAndPiece();
    });
    document.getElementById("makingTypeSelect").addEventListener("change", (e) => {
      appState[appState.activeMetal].makingType = e.target.value;
      saveToStorage();
      renderGramTableAndPiece();
    });
    document.getElementById("makingCurrencySelect").addEventListener("change", (e) => {
      appState[appState.activeMetal].makingCurrency = e.target.value;
      saveToStorage();
      renderGramTableAndPiece();
    });
    document.getElementById("makingFeeInput").addEventListener("input", (e) => {
      const clean = sanitizeDecimalInput(e.target.value);
      e.target.value = clean;
      appState[appState.activeMetal].makingFeeInput = clean;
      saveToStorage();
      renderGramTableAndPiece();
    });
    document.querySelectorAll(".spread-mode-btn").forEach((btn) => {
      btn.addEventListener("click", () => {
        appState[appState.activeMetal].spreadMode = btn.dataset.spreadMode;
        saveToStorage();
        renderInputsAndFx();
        renderGramTableAndPiece();
      });
    });
    document.getElementById("spreadScopeSelect").addEventListener("change", (e) => {
      appState[appState.activeMetal].spreadScope = e.target.value;
      saveToStorage();
      renderInputsAndFx();
      renderGramTableAndPiece();
    });
    document.getElementById("spreadCurrencySelect").addEventListener("change", (e) => {
      appState[appState.activeMetal].spreadCurrency = e.target.value;
      saveToStorage();
      renderInputsAndFx();
      renderGramTableAndPiece();
    });
    document.getElementById("spreadInput").addEventListener("input", (e) => {
      const clean = sanitizeDecimalInput(e.target.value);
      e.target.value = clean;
      appState[appState.activeMetal].spreadInput = clean;
      saveToStorage();
      renderInputsAndFx();
      renderGramTableAndPiece();
    });
    document.getElementById("budgetCurrencySelect").addEventListener("change", (e) => {
      appState[appState.activeMetal].budgetCurrency = e.target.value;
      saveToStorage();
      renderGramTableAndPiece();
    });
    document.getElementById("budgetInput").addEventListener("input", (e) => {
      const clean = sanitizeDecimalInput(e.target.value);
      e.target.value = clean;
      appState[appState.activeMetal].budgetInput = clean;
      saveToStorage();
      renderGramTableAndPiece();
    });

    // Invoice Copy / Save / Share
    document.getElementById("copyInvoiceBtn").addEventListener("click", () => {
      const res = computePiece(appState.activeMetal, appState[appState.activeMetal], parsePositive(appState.fxInput));
      if (!res.summary) return;
      copyText(res.summary);
      showToast("تم نسخ التسعيرة ✓");
    });

    document.getElementById("saveValuationBtn").addEventListener("click", () => {
      const metalKey = appState.activeMetal;
      const ms = appState[metalKey];
      const res = computePiece(metalKey, ms, parsePositive(appState.fxInput));
      if (!res.summary || res.totUsd === null) return;
      const item = {
        id: String(Date.now()) + Math.random().toString(16).slice(2, 6),
        timestampFormatted: formatBaghdadTimestamp(),
        metalName: METALS[metalKey].arabicName,
        gradeLabel: metalKey === "GOLD" ? `عيار ${res.grade.label}` : `نقاوة ${res.grade.label}`,
        weightSummary: `${formatNumber(res.rawW, 2)} ${res.unitInfo.short}`,
        totalUsdText: `$${formatNumber(res.totUsd, 2)}`,
        totalIqdText: res.totIqd !== null ? `${formatNumber(res.totIqd, 0)} د.ع` : "",
        fullSummary: res.summary
      };
      appState.savedValuations = [item, ...(appState.savedValuations || [])].slice(0, 15);
      saveToStorage();
      renderSaved();
      showToast("تم حفظ التسعيرة في السجل ✓");
    });

    document.getElementById("shareInvoiceBtn").addEventListener("click", async () => {
      const res = computePiece(appState.activeMetal, appState[appState.activeMetal], parsePositive(appState.fxInput));
      if (!res.summary) return;
      if (navigator.share) {
        try {
          await navigator.share({ title: "حاسبة الذهب والفضة", text: res.summary });
          return;
        } catch (_) {}
      }
      copyText(res.summary);
      showToast("تم نسخ التسعيرة للحافظة ✓");
    });

    document.getElementById("clearSavedBtn").addEventListener("click", () => {
      appState.savedValuations = [];
      saveToStorage();
      renderSaved();
    });

    window.addEventListener("online", () => {
      isOnline = true;
      fetchLivePrices(true);
      refreshAllHistories(false);
      renderSyncBanner();
    });
    window.addEventListener("offline", () => {
      isOnline = false;
      renderSyncBanner();
    });
    window.addEventListener("resize", () => renderChart());

    // iOS Add-to-Home-Screen prompt
    const isIos = /iphone|ipad|ipod/i.test(navigator.userAgent);
    const isStandalone = window.navigator.standalone === true || window.matchMedia("(display-mode: standalone)").matches;
    if (isIos && !isStandalone && !localStorage.getItem("ios_hint_dismissed")) {
      document.getElementById("iosInstallBanner").classList.remove("hidden");
    }
    document.getElementById("dismissIosHintBtn").addEventListener("click", () => {
      localStorage.setItem("ios_hint_dismissed", "1");
      document.getElementById("iosInstallBanner").classList.add("hidden");
    });
  }

  // --- Bootstrap ---
  loadFromStorage();
  lastGoldPrice = parsePositive(appState.GOLD.ozInput);
  lastSilverPrice = parsePositive(appState.SILVER.ozInput);
  bindEvents();
  renderAll();
  restartPolling();

  setInterval(() => {
    const sess = getMarketSessionInfo();
    const clk = document.getElementById("baghdadClock");
    if (clk) clk.textContent = sess.iraqClockText;
    const syncAge = formatRelativeAge(cachedSnapshot.fetchedAtMillis);
    const footer = document.getElementById("lastSyncFooter");
    if (footer && cachedSnapshot.fetchedAtFormatted && syncAge) {
      footer.textContent = `آخر تحديث: ${cachedSnapshot.fetchedAtFormatted} (${syncAge})`;
    }
  }, 1000);

  if (navigator.onLine) {
    if (appState.autoSync || (appState.fxAuto && appState.fxSource === "FX_API")) {
      fetchLivePrices(true);
    }
    refreshAllHistories(true);
  }

  if ("serviceWorker" in navigator) {
    window.addEventListener("load", () => {
      navigator.serviceWorker.register("./sw.js").catch(() => {});
    });
  }
})();
