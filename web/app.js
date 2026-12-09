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

  const TIMEFRAMES = {
    M1: { label: "1د", tvInterval: "1", binance: "1m", cbGranularity: 60, cbGroup: 1, cgDays: "1", title: "دقيقة واحدة (1m)" },
    M5: { label: "5د", tvInterval: "5", binance: "5m", cbGranularity: 300, cbGroup: 1, cgDays: "1", title: "5 دقائق (5m)" },
    M15: { label: "15د", tvInterval: "15", binance: "15m", cbGranularity: 900, cbGroup: 1, cgDays: "1", title: "15 دقيقة (15m)" },
    H1: { label: "1س", tvInterval: "60", binance: "1h", cbGranularity: 3600, cbGroup: 1, cgDays: "7", title: "ساعة واحدة (1h)" },
    H4: { label: "4س", tvInterval: "240", binance: "4h", cbGranularity: 3600, cbGroup: 4, cgDays: "14", title: "4 ساعات (4h)" },
    D1: { label: "يومي", tvInterval: "D", binance: "1d", cbGranularity: 86400, cbGroup: 1, cgDays: "30", title: "يومي (1D)" },
    W1: { label: "أسبوعي", tvInterval: "W", binance: "1w", cbGranularity: 86400, cbGroup: 7, cgDays: "90", title: "أسبوعي (1W)" },
    MO1: { label: "شهري", tvInterval: "M", binance: "1M", cbGranularity: 86400, cbGroup: 30, cgDays: "180", title: "شهري (1M)" }
  };

  const METALS = {
    GOLD: {
      symbol: "XAU",
      tvSymbol: "OANDA:XAUUSD",
      arabicName: "الذهب",
      ozLabel: "سعر أونصة الذهب بالدولار",
      tableTitle: "سعر الغرام لكل عيار",
      tableHint: "عيارات الذهب المعتمدة (24، 22، 21، 18، 9) بالدولار والدينار العراقي. اضغط على أي عيار لفتحه في الحاسبة.",
      gradeCol: "العيار",
      pieceTitle: "قيمة قطعة ذهب",
      gradeLabel: "العيار",
      pureLabel: "الذهب الخالص (عيار 24):",
      stamp: "◆ AU 999.9 FINE GOLD",
      defaultGrade: "21",
      decimals: 2,
      thresh: 0.005,
      bgHex: "#040B1A",
      surfaceHex: "#0B1B38",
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
      tvSymbol: "OANDA:XAGUSD",
      arabicName: "الفضة",
      ozLabel: "سعر أونصة الفضة بالدولار",
      tableTitle: "سعر الغرام حسب النقاوة",
      tableHint: "عيارات الفضة الخمسة المعتمدة (999.9، 999، 925، 900، 800) بالدولار والدينار. اضغط على أي نقاوة لفتحها في الحاسبة.",
      gradeCol: "النقاوة",
      pieceTitle: "قيمة قطعة / سبيكة فضة",
      gradeLabel: "درجة النقاوة",
      pureLabel: "الفضة الخالصة (صافي 100%):",
      stamp: "◆ AG 999.9 FINE SILVER",
      defaultGrade: "925",
      decimals: 3,
      thresh: 0.0005,
      bgHex: "#030A18",
      surfaceHex: "#0A1B3A",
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
      lastSeenOz: null,
      marketBidUsd: null,
      marketAskUsd: null
    };
  }

  let appState = {
    activeMetal: "GOLD",
    activeMainTab: "EXCHANGE",
    goldSubTab: "EXCHANGE",
    silverSubTab: "EXCHANGE",
    activeHubTab: "PIECE",
    autoSync: true,
    pollSec: 1,
    chartTimeframe: "M15",
    fxAuto: true,
    fxSource: "MARKET",
    lastSyncTime: "",
    fxInput: "1671",
    fxApiRate: "",
    convAmount: "100",
    convUsdToIqd: true,
    GOLD: defaultMetalState("GOLD"),
    SILVER: defaultMetalState("SILVER"),
    savedValuations: []
  };

  function getActiveSubTab(metalKey = appState.activeMetal) {
    const raw = metalKey === "SILVER" ? appState.silverSubTab : appState.goldSubTab;
    return ["EXCHANGE", "CALCULATOR", "CURRENCY"].includes(raw) ? raw : "EXCHANGE";
  }

  function setActiveSubTab(subTab, metalKey = appState.activeMetal) {
    const valid = ["EXCHANGE", "CALCULATOR", "CURRENCY"].includes(subTab) ? subTab : "EXCHANGE";
    if (metalKey === "SILVER") appState.silverSubTab = valid;
    else appState.goldSubTab = valid;
    if (metalKey === appState.activeMetal) {
      appState.activeMainTab = valid;
    }
  }

  let cachedSnapshot = {
    goldOzUsd: null,
    silverOzUsd: null,
    usdToIqdApi: null,
    goldSource: null,
    silverSource: null,
    fetchedAtMillis: 0,
    fetchedAtFormatted: ""
  };

  let ohlcState = {
    GOLD: { bar: null, source: "", tfKey: "" },
    SILVER: { bar: null, source: "", tfKey: "" }
  };

  let isOnline = navigator.onLine !== false;
  let isFetchingNow = false;
  let isFetchingOhlc = false;
  let isFullscreenChart = false;
  let isTvWsActive = false;
  let isBinanceWsActive = false;
  let lastGoldPrice = null;
  let lastSilverPrice = null;
  let hasLiveGoldBaseline = false;
  let hasLiveSilverBaseline = false;
  let lastFxFetchMs = 0;
  let lastBboFetchMs = 0;
  let lastOhlcFetchMs = 0;
  let lastTvTickMs = 0;
  let lastPrimaryGoldTvMs = 0;
  let lastPrimarySilverTvMs = 0;
  let lastDiskSaveMs = 0;
  let consecutiveQuoteFailures = 0;
  let lastTvKey = "";
  let lastFullscreenTvKey = "";
  let tvRetryCount = 0;
  let tvScriptFailed = false;
  let tvErrorMsg = "";
  let pollTimer = null;
  let toastTimer = null;
  let tvWaitTimer = null;
  let rafTickId = 0;
  let diskSaveTimer = null;
  const sourceCooldownUntil = Object.create(null);
  const ohlcCache = Object.create(null);
  const tvQuoteState = Object.create(null);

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

  function isMarketOpenAt(nowMs) {
    const d = new Date(nowMs);
    const dow = d.getUTCDay();
    const mins = d.getUTCHours() * 60 + d.getUTCMinutes();
    const rollover = 22 * 60;
    return (dow >= 1 && dow <= 4) || (dow === 0 && mins >= rollover) || (dow === 5 && mins < rollover);
  }

  function getMarketSessionInfo(nowMs = Date.now()) {
    const d = new Date(nowMs);
    const mins = d.getUTCHours() * 60 + d.getUTCMinutes();
    const rollover = 22 * 60;
    const open = isMarketOpenAt(nowMs);
    let phase = "تصفية الجلسة الأمريكية";
    if (!open) phase = "عطلة نهاية الأسبوع للبورصة العالمية";
    else if (mins >= rollover || mins < 7 * 60) phase = "جلسة آسيا / أوقيانوسيا";
    else if (mins < 13 * 60) phase = "جلسة لندن / أوروبا";
    else if (mins < 21 * 60) phase = "جلسة نيويورك / أمريكا";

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
      iraqClockText: `${baghdadClock} • بغداد`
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

  function migrateTimeframe(tf) {
    if (TIMEFRAMES[tf]) return tf;
    switch (tf) {
      case "LIVE":
      case "ONE_HOUR":
        return "M15";
      case "FOUR_HOURS":
        return "H4";
      case "DAY":
        return "D1";
      case "WEEK":
        return "W1";
      default:
        return "M15";
    }
  }

  // --- Persistence (Immediate for User Actions + Debounced for Rapid WebSocket Bursts) ---
  function saveToStorage() {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(appState));
      lastDiskSaveMs = Date.now();
    } catch (_) {}
  }

  function saveCacheStorage() {
    try {
      localStorage.setItem(CACHE_KEY, JSON.stringify(cachedSnapshot));
    } catch (_) {}
  }

  function flushPendingPersist() {
    clearTimeout(diskSaveTimer);
    diskSaveTimer = null;
    saveCacheStorage();
    saveToStorage();
  }

  function scheduleDebouncedPersist() {
    const now = Date.now();
    if (now - lastDiskSaveMs >= 3500) {
      flushPendingPersist();
      return;
    }
    if (!diskSaveTimer) {
      diskSaveTimer = setTimeout(() => {
        diskSaveTimer = null;
        saveCacheStorage();
        saveToStorage();
      }, 3500);
    }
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
            pollSec: 1,
            chartTimeframe: migrateTimeframe(parsed.chartTimeframe),
            GOLD: { ...defaultMetalState("GOLD"), ...(parsed.GOLD || {}) },
            SILVER: { ...defaultMetalState("SILVER"), ...(parsed.SILVER || {}) },
            savedValuations: Array.isArray(parsed.savedValuations) ? parsed.savedValuations : []
          };
          ["GOLD", "SILVER"].forEach((k) => {
            const validGrades = new Set(METALS[k].grades.map((g) => g.value));
            if (!validGrades.has(appState[k].gradeVal)) appState[k].gradeVal = METALS[k].defaultGrade;
          });
          if (!["PIECE", "BUDGET", "TABLE", "RATES"].includes(appState.activeHubTab)) {
            appState.activeHubTab = "PIECE";
          }
          const validTabs = new Set(["EXCHANGE", "CALCULATOR", "CURRENCY"]);
          const legacyMain = validTabs.has(parsed.activeMainTab) ? parsed.activeMainTab : "EXCHANGE";
          appState.goldSubTab = validTabs.has(parsed.goldSubTab) ? parsed.goldSubTab : legacyMain;
          appState.silverSubTab = validTabs.has(parsed.silverSubTab) ? parsed.silverSubTab : legacyMain;
          appState.activeMainTab = getActiveSubTab();
          if (typeof appState.convUsdToIqd !== "boolean") {
            appState.convUsdToIqd = true;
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
      }
      if (!parsePositive(appState.SILVER.ozInput) && cachedSnapshot.silverOzUsd) {
        appState.SILVER.ozInput = cachedSnapshot.silverOzUsd.toFixed(silverOzDecimals(cachedSnapshot.silverOzUsd));
      }
    } catch (_) {}
  }

  // --- Fast Parallel Fetching (CORS-Safe + Cooldown-Guarded) ---
  function isSourceCoolingDown(key, nowMs = Date.now()) {
    return (sourceCooldownUntil[key] || 0) > nowMs;
  }

  function markSourceFailed(key, cooldownMs = 30000) {
    sourceCooldownUntil[key] = Date.now() + cooldownMs;
  }

  function clearSourceFailed(key) {
    delete sourceCooldownUntil[key];
  }

  function isPriceSane(ms, price) {
    if (!Number.isFinite(price) || price <= 0) return false;
    const last = ms?.lastSeenOz;
    if (!Number.isFinite(last) || last <= 0) return true;
    return Math.abs(price / last - 1) < 0.20;
  }

  function acceptGoldQuote(ms, price, force = false) {
    if (!Number.isFinite(price) || price <= 0) return false;
    return !hasLiveGoldBaseline || force || isPriceSane(ms, price);
  }

  function acceptSilverQuote(ms, price, force = false) {
    if (!Number.isFinite(price) || price <= 0) return false;
    return !hasLiveSilverBaseline || force || isPriceSane(ms, price);
  }

  async function fetchJsonWithStatus(url, timeoutMs = 1800) {
    const ctrl = new AbortController();
    const id = setTimeout(() => ctrl.abort(), timeoutMs);
    try {
      const res = await fetch(url, { cache: "no-store", signal: ctrl.signal });
      if (!res.ok) return { ok: false, status: res.status, data: null };
      const data = await res.json();
      return { ok: true, status: res.status, data };
    } catch (_) {
      return { ok: false, status: 0, data: null };
    } finally {
      clearTimeout(id);
    }
  }

  // --- Real-Time TradingView Socket.IO Stream + Secondary Binance PAXG BBO Stream ---
  const TV_WS_ENDPOINTS = [
    "wss://data.tradingview.com/socket.io/websocket?from=chart%2F",
    "wss://prodata.tradingview.com/socket.io/websocket?from=chart%2F"
  ];
  const TV_WATCHED_SYMBOLS = ["OANDA:XAUUSD", "OANDA:XAGUSD", "TVC:GOLD", "TVC:SILVER", "FX_IDC:USDIQD"];

  function tvEncodePacket(payload) {
    return `~m~${payload.length}~m~${payload}`;
  }

  function tvEncodeCommand(method, params) {
    return tvEncodePacket(JSON.stringify({ m: method, p: params }));
  }

  function tvDecodeFrames(raw) {
    if (!raw || typeof raw !== "string") return [];
    const frames = [];
    let cursor = 0;
    const total = raw.length;
    while (cursor < total) {
      const hdrStart = raw.indexOf("~m~", cursor);
      if (hdrStart === -1) break;
      const lenStart = hdrStart + 3;
      const hdrEnd = raw.indexOf("~m~", lenStart);
      if (hdrEnd === -1) break;
      const len = parseInt(raw.slice(lenStart, hdrEnd), 10);
      if (!Number.isFinite(len) || len < 0) {
        cursor = hdrEnd + 3;
        continue;
      }
      const pStart = hdrEnd + 3;
      const pEnd = Math.min(pStart + len, total);
      if (pEnd > pStart) frames.push(raw.slice(pStart, pEnd));
      cursor = pEnd;
    }
    return frames;
  }

  function tvMergeQuoteFields(symbol, vObj) {
    if (!vObj || typeof vObj !== "object") return null;
    const prev = tvQuoteState[symbol] || {};
    const numPos = (val) => (typeof val === "number" && Number.isFinite(val) && val > 0 ? val : null);
    const updated = {
      lp: numPos(vObj.lp) ?? prev.lp ?? null,
      bid: numPos(vObj.bid) ?? prev.bid ?? null,
      ask: numPos(vObj.ask) ?? prev.ask ?? null,
      open: numPos(vObj.open_price) ?? prev.open ?? null,
      high: numPos(vObj.high_price) ?? prev.high ?? null,
      low: numPos(vObj.low_price) ?? prev.low ?? null
    };
    tvQuoteState[symbol] = updated;
    const mid = updated.bid && updated.ask ? (updated.bid + updated.ask) / 2 : null;
    const price = updated.lp ?? mid;
    if (!price) return null;
    if (symbol === "OANDA:XAUUSD" || symbol === "TVC:GOLD") {
      if (price < 300 || price > 30000) return null;
      return { metalKey: "GOLD", isFx: false, priceUsd: price, ...updated, isPrimary: symbol === "OANDA:XAUUSD", symbol };
    }
    if (symbol === "OANDA:XAGUSD" || symbol === "TVC:SILVER") {
      if (price < 3 || price > 1500) return null;
      return { metalKey: "SILVER", isFx: false, priceUsd: price, ...updated, isPrimary: symbol === "OANDA:XAGUSD", symbol };
    }
    if (symbol === "FX_IDC:USDIQD") {
      if (price < 100 || price > 20000) return null;
      return { metalKey: null, isFx: true, priceUsd: price, symbol };
    }
    return null;
  }

  function scheduleTickRender() {
    if (rafTickId) return;
    rafTickId = requestAnimationFrame(() => {
      rafTickId = 0;
      const mainTab = getActiveSubTab();
      renderSyncBanner();
      renderInputsAndFx();
      if (mainTab === "EXCHANGE") {
        renderPopularKarats();
        renderTradingViewAndOhlc();
      } else if (mainTab === "CALCULATOR") {
        renderGramTableAndPiece();
      } else if (mainTab === "CURRENCY") {
        renderCurrencyTab();
      }
    });
  }

  function applyStreamingTick(tick) {
    const now = Date.now();
    const syncFmt = formatBaghdadTimestamp(now);
    let touched = false;

    if (tick.metalKey === "GOLD") {
      if (!tick.isPrimary && now - lastPrimaryGoldTvMs < 4000) return;
      if (tick.isPrimary) lastPrimaryGoldTvMs = now;
      if (!acceptGoldQuote(appState.GOLD, tick.priceUsd)) return;
      hasLiveGoldBaseline = true;
      appState.GOLD = recordLiveQuote(appState.GOLD, tick.priceUsd, tick.bid ?? null, tick.ask ?? null);
      if (tick.open && tick.high && tick.low) {
        const tfKey = migrateTimeframe(appState.chartTimeframe);
        if (tfKey === "D1" && (ohlcState.GOLD.tfKey !== "D1" || !ohlcState.GOLD.bar)) {
          ohlcState.GOLD = {
            bar: { openUsd: tick.open, highUsd: Math.max(tick.high, tick.priceUsd), lowUsd: Math.min(tick.low, tick.priceUsd), closeUsd: tick.priceUsd, timestampMs: now },
            source: `TradingView ${tick.symbol}`,
            tfKey: "D1"
          };
        }
      }
      updateOhlcSessionExtremes("GOLD", tick.priceUsd);
      if (appState.autoSync) {
        pulseTicker("navGoldPrice", lastGoldPrice, tick.priceUsd);
        if (appState.activeMetal === "GOLD") pulseTicker("tvLiveSpotUsd", lastGoldPrice, tick.priceUsd);
        lastGoldPrice = tick.priceUsd;
        appState.GOLD.ozInput = tick.priceUsd.toFixed(2);
      }
      cachedSnapshot.goldOzUsd = tick.priceUsd;
      cachedSnapshot.goldSource = `TradingView ${tick.symbol}`;
      touched = true;
    } else if (tick.metalKey === "SILVER") {
      if (!tick.isPrimary && now - lastPrimarySilverTvMs < 4000) return;
      if (tick.isPrimary) lastPrimarySilverTvMs = now;
      if (!acceptSilverQuote(appState.SILVER, tick.priceUsd)) return;
      hasLiveSilverBaseline = true;
      appState.SILVER = recordLiveQuote(appState.SILVER, tick.priceUsd, tick.bid ?? null, tick.ask ?? null);
      if (tick.open && tick.high && tick.low) {
        const tfKey = migrateTimeframe(appState.chartTimeframe);
        if (tfKey === "D1" && (ohlcState.SILVER.tfKey !== "D1" || !ohlcState.SILVER.bar)) {
          ohlcState.SILVER = {
            bar: { openUsd: tick.open, highUsd: Math.max(tick.high, tick.priceUsd), lowUsd: Math.min(tick.low, tick.priceUsd), closeUsd: tick.priceUsd, timestampMs: now },
            source: `TradingView ${tick.symbol}`,
            tfKey: "D1"
          };
        }
      }
      updateOhlcSessionExtremes("SILVER", tick.priceUsd);
      if (appState.autoSync) {
        pulseTicker("navSilverPrice", lastSilverPrice, tick.priceUsd);
        if (appState.activeMetal === "SILVER") pulseTicker("tvLiveSpotUsd", lastSilverPrice, tick.priceUsd);
        lastSilverPrice = tick.priceUsd;
        appState.SILVER.ozInput = tick.priceUsd.toFixed(silverOzDecimals(tick.priceUsd));
      }
      cachedSnapshot.silverOzUsd = tick.priceUsd;
      cachedSnapshot.silverSource = `TradingView ${tick.symbol}`;
      touched = true;
    } else if (tick.isFx) {
      const fxStr = formatCleanDecimal(tick.priceUsd, 2);
      appState.fxApiRate = fxStr;
      if (appState.fxAuto && appState.fxSource === "FX_API") {
        appState.fxInput = fxStr;
      }
      cachedSnapshot.usdToIqdApi = tick.priceUsd;
      touched = true;
    }

    if (touched) {
      consecutiveQuoteFailures = 0;
      cachedSnapshot.fetchedAtMillis = now;
      cachedSnapshot.fetchedAtFormatted = syncFmt;
      appState.lastSyncTime = syncFmt;
      scheduleDebouncedPersist();
      scheduleTickRender();
    }
  }

  let tvWs = null;
  let tvWsReconnectTimer = null;
  let tvWsBackoffMs = 750;
  let tvWsEndpointIdx = 0;
  let tvWsCooldownUntil = 0;

  let binWs = null;
  let binWsReconnectTimer = null;
  let binWsBackoffMs = 1500;

  function stopRealtimeStreams() {
    clearTimeout(tvWsReconnectTimer);
    tvWsReconnectTimer = null;
    clearTimeout(binWsReconnectTimer);
    binWsReconnectTimer = null;
    isTvWsActive = false;
    isBinanceWsActive = false;
    if (tvWs) {
      try { tvWs.close(1000, "stop"); } catch (_) {}
      tvWs = null;
    }
    if (binWs) {
      try { binWs.close(1000, "stop"); } catch (_) {}
      binWs = null;
    }
  }

  function connectBinanceGoldWs() {
    if (!navigator.onLine || typeof WebSocket === "undefined") return;
    if (binWs && (binWs.readyState === WebSocket.OPEN || binWs.readyState === WebSocket.CONNECTING)) return;
    try {
      const ws = new WebSocket("wss://stream.binance.com:9443/ws/paxgusdt@bookTicker");
      binWs = ws;
      ws.onopen = () => {
        isBinanceWsActive = true;
        binWsBackoffMs = 1500;
        scheduleTickRender();
      };
      ws.onmessage = (evt) => {
        if (!evt?.data) return;
        try {
          const obj = JSON.parse(evt.data);
          const bid = Number(obj.b);
          const ask = Number(obj.a);
          const mid = Number.isFinite(bid) && Number.isFinite(ask) && bid > 0 && ask > 0 ? (bid + ask) / 2 : NaN;
          if (!Number.isFinite(mid) || mid < 300 || mid > 30000) return;
          // Only feed Gold if primary TradingView WS hasn't ticked in the last 3.5s
          if (!isTvWsActive || Date.now() - lastTvTickMs > 3500) {
            applyStreamingTick({
              metalKey: "GOLD",
              isFx: false,
              priceUsd: mid,
              bid,
              ask,
              isPrimary: false,
              symbol: "Binance PAXGUSDT"
            });
          } else {
            // Update live BBO bid/ask passively
            appState.GOLD.marketBidUsd = bid;
            appState.GOLD.marketAskUsd = ask;
          }
        } catch (_) {}
      };
      ws.onerror = () => {};
      ws.onclose = () => {
        if (binWs === ws) binWs = null;
        isBinanceWsActive = false;
        if (!navigator.onLine) return;
        clearTimeout(binWsReconnectTimer);
        binWsReconnectTimer = setTimeout(connectBinanceGoldWs, binWsBackoffMs);
        binWsBackoffMs = Math.min(binWsBackoffMs * 2, 15000);
      };
    } catch (_) {}
  }

  function connectTradingViewWs() {
    if (!navigator.onLine || typeof WebSocket === "undefined") return;
    if (Date.now() < tvWsCooldownUntil) return;
    if (tvWs && (tvWs.readyState === WebSocket.OPEN || tvWs.readyState === WebSocket.CONNECTING)) return;

    const url = TV_WS_ENDPOINTS[tvWsEndpointIdx % TV_WS_ENDPOINTS.length];
    let gotAnyQuoteData = false;
    try {
      const ws = new WebSocket(url);
      tvWs = ws;
      const quoteSid = "qs_" + Math.random().toString(36).slice(2, 10);

      ws.onopen = () => {
        tvWsBackoffMs = 750;
        try {
          ws.send(tvEncodeCommand("set_auth_token", ["unauthorized_user_token"]));
          ws.send(tvEncodeCommand("quote_create_session", [quoteSid]));
          ws.send(tvEncodeCommand("quote_set_fields", [
            quoteSid, "lp", "bid", "ask", "open_price", "high_price", "low_price", "prev_close_price", "chp"
          ]));
          ws.send(tvEncodeCommand("quote_add_symbols", [quoteSid, ...TV_WATCHED_SYMBOLS]));
        } catch (_) {}
      };

      ws.onmessage = (evt) => {
        if (!evt?.data || typeof evt.data !== "string") return;
        const frames = tvDecodeFrames(evt.data);
        for (const frame of frames) {
          if (frame.startsWith("~h~")) {
            try { ws.send(tvEncodePacket(frame)); } catch (_) {}
            continue;
          }
          if (!frame.startsWith("{")) continue;
          try {
            const obj = JSON.parse(frame);
            if (obj.m === "qsd" && Array.isArray(obj.p) && obj.p.length >= 2) {
              const payload = obj.p[1];
              if (payload && payload.s === "ok" && typeof payload.n === "string" && payload.v) {
                const tick = tvMergeQuoteFields(payload.n, payload.v);
                if (tick) {
                  gotAnyQuoteData = true;
                  isTvWsActive = true;
                  lastTvTickMs = Date.now();
                  applyStreamingTick(tick);
                }
              }
            }
          } catch (_) {}
        }
      };

      ws.onerror = () => {};

      ws.onclose = () => {
        if (tvWs === ws) tvWs = null;
        isTvWsActive = false;
        scheduleTickRender();
        if (!navigator.onLine) return;
        if (!gotAnyQuoteData) {
          tvWsEndpointIdx++;
          if (tvWsEndpointIdx >= TV_WS_ENDPOINTS.length * 2) {
            // Browser cross-origin Origin rejected by TV WS -> pause WS retries cleanly for 45s & rely on Binance WS + HTTP
            tvWsCooldownUntil = Date.now() + 45000;
            tvWsEndpointIdx = 0;
            return;
          }
        }
        clearTimeout(tvWsReconnectTimer);
        tvWsReconnectTimer = setTimeout(connectTradingViewWs, tvWsBackoffMs);
        tvWsBackoffMs = Math.min(tvWsBackoffMs * 2, 10000);
      };
    } catch (_) {}
  }

  function startRealtimeStreams() {
    if (!navigator.onLine) return;
    connectTradingViewWs();
    connectBinanceGoldWs();
  }

  async function fetchMetalQuote(symbol, includeBbo = false) {
    const [minP, maxP] = symbol === "XAU" ? [300, 30000] : [3, 1500];
    const ok = (p) => Number.isFinite(p) && p >= minP && p <= maxP;
    const now = Date.now();

    const goldApiKey = `gold-api:${symbol}`;
    const pGoldApi = !isSourceCoolingDown(goldApiKey, now)
      ? fetchJsonWithStatus(`https://api.gold-api.com/price/${symbol}`, 1700).then((r) => {
          const p = Number(r.data?.price);
          if (r.ok && ok(p)) {
            clearSourceFailed(goldApiKey);
            return { priceUsd: p, bidUsd: null, askUsd: null, source: "gold-api" };
          }
          markSourceFailed(goldApiKey, r.status === 429 ? 15000 : 4000);
          return null;
        })
      : Promise.resolve(null);

    const binanceBboKey = "binance:PAXGUSDT";
    const pBinanceBbo = symbol === "XAU" && !isSourceCoolingDown(binanceBboKey, now) && (includeBbo || isSourceCoolingDown(goldApiKey, now))
      ? fetchJsonWithStatus("https://api.binance.com/api/v3/ticker/bookTicker?symbol=PAXGUSDT", 1700).then((r) => {
          if (r.ok && r.data) {
            const b = Number(r.data.bidPrice);
            const a = Number(r.data.askPrice);
            const mid = Number.isFinite(b) && Number.isFinite(a) && b > 0 && a > 0 ? (b + a) / 2 : NaN;
            if (ok(mid)) {
              clearSourceFailed(binanceBboKey);
              return { priceUsd: mid, bidUsd: b, askUsd: a, source: "binance:PAXG" };
            }
          }
          markSourceFailed(binanceBboKey, r.status === 451 ? 300000 : 12000);
          return null;
        })
      : Promise.resolve(null);

    const [rPrimary, rBinance] = await Promise.all([pGoldApi, pBinanceBbo]);
    if (rPrimary) {
      return {
        ...rPrimary,
        bidUsd: rBinance?.bidUsd ?? null,
        askUsd: rBinance?.askUsd ?? null
      };
    }
    if (rBinance) return rBinance;

    // CORS-safe fallbacks if primary & Binance BBO are unavailable
    if (symbol === "XAU") {
      const cbKey = "coinbase:PAXG";
      if (!isSourceCoolingDown(cbKey, now)) {
        const rCb = await fetchJsonWithStatus("https://api.coinbase.com/v2/prices/PAXG-USD/spot", 1800);
        const pCb = Number(rCb.data?.data?.amount);
        if (rCb.ok && ok(pCb)) {
          clearSourceFailed(cbKey);
          return { priceUsd: pCb, bidUsd: null, askUsd: null, source: "coinbase:PAXG" };
        }
        markSourceFailed(cbKey, 15000);
      }
      const jsdKey = "jsdelivr:xau";
      if (!isSourceCoolingDown(jsdKey, now)) {
        const rJ = await fetchJsonWithStatus("https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@latest/v1/currencies/xau.json", 2200);
        const usdPerXau = Number(rJ.data?.xau?.usd);
        if (rJ.ok && ok(usdPerXau)) {
          clearSourceFailed(jsdKey);
          return { priceUsd: usdPerXau, bidUsd: null, askUsd: null, source: "fx-cdn:XAU" };
        }
        markSourceFailed(jsdKey, 30000);
      }
    } else {
      const cgKey = "coingecko:KAG";
      if (!isSourceCoolingDown(cgKey, now)) {
        const rCg = await fetchJsonWithStatus("https://api.coingecko.com/api/v3/simple/price?ids=kinesis-silver&vs_currencies=usd", 2200);
        const pCg = Number(rCg.data?.["kinesis-silver"]?.usd);
        if (rCg.ok && ok(pCg)) {
          clearSourceFailed(cgKey);
          return { priceUsd: pCg, bidUsd: null, askUsd: null, source: "coingecko:KAG" };
        }
        markSourceFailed(cgKey, rCg.status === 429 ? 45000 : 18000);
      }
      const jsdKey = "jsdelivr:xag";
      if (!isSourceCoolingDown(jsdKey, now)) {
        const rJ = await fetchJsonWithStatus("https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@latest/v1/currencies/xag.json", 2200);
        const usdPerXag = Number(rJ.data?.xag?.usd);
        if (rJ.ok && ok(usdPerXag)) {
          clearSourceFailed(jsdKey);
          return { priceUsd: usdPerXag, bidUsd: null, askUsd: null, source: "fx-cdn:XAG" };
        }
        markSourceFailed(jsdKey, 30000);
      }
    }

    return null;
  }

  async function fetchUsdToIqdRate() {
    const [r1, r2] = await Promise.all([
      fetchJsonWithStatus("https://open.er-api.com/v6/latest/USD", 3200),
      fetchJsonWithStatus("https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@latest/v1/currencies/usd.json", 3200)
    ]);
    const v1 = Number(r1.data?.rates?.IQD);
    if (r1.ok && Number.isFinite(v1) && v1 > 100) return v1;
    const v2 = Number(r2.data?.usd?.iqd);
    if (r2.ok && Number.isFinite(v2) && v2 > 100) return v2;
    return null;
  }

  function aggregateBars(bars, minP, maxP, groupSize = 1) {
    const valid = (bars || []).filter((b) =>
      Number.isFinite(b.openUsd) && b.openUsd >= minP && b.openUsd <= maxP &&
      Number.isFinite(b.highUsd) && b.highUsd >= minP && b.highUsd <= maxP &&
      Number.isFinite(b.lowUsd) && b.lowUsd >= minP && b.lowUsd <= maxP &&
      Number.isFinite(b.closeUsd) && b.closeUsd >= minP && b.closeUsd <= maxP &&
      b.highUsd >= b.lowUsd
    );
    if (!valid.length) return null;
    const take = Math.max(1, groupSize);
    const slice = valid.slice(-take);
    const openUsd = slice[0].openUsd;
    const closeUsd = slice[slice.length - 1].closeUsd;
    const highUsd = slice.reduce((acc, item) => Math.max(acc, item.highUsd), Math.max(openUsd, closeUsd));
    const lowUsd = slice.reduce((acc, item) => Math.min(acc, item.lowUsd), Math.min(openUsd, closeUsd));
    return {
      openUsd,
      highUsd,
      lowUsd,
      closeUsd,
      timestampMs: slice[slice.length - 1].timestampMs
    };
  }

  async function fetchOhlcForMetal(metalKey, force = false) {
    if (!navigator.onLine) return;

    const tfKey = migrateTimeframe(appState.chartTimeframe);
    const tf = TIMEFRAMES[tfKey] || TIMEFRAMES.M15;
    const cacheKey = `${metalKey}|${tfKey}`;
    const now = Date.now();
    const minCacheMs = ["M1", "M5", "M15"].includes(tfKey) ? 6000 : 20000;
    const cachedOhlc = ohlcCache[cacheKey];

    if (!force && cachedOhlc && (now - cachedOhlc.fetchedAtMs) < minCacheMs) {
      ohlcState[metalKey] = { bar: cachedOhlc.bar, source: cachedOhlc.source, tfKey };
      if (metalKey === appState.activeMetal) renderTradingViewAndOhlc();
      return;
    }

    const [minP, maxP] = metalKey === "GOLD" ? [300, 30000] : [3, 1500];
    const isActive = metalKey === appState.activeMetal;
    if (isActive) {
      isFetchingOhlc = true;
      lastOhlcFetchMs = now;
      renderTradingViewAndOhlc();
    }

    try {
      let bar = null;
      let source = "";

      if (metalKey === "GOLD") {
        const binKey = "binance:klines";
        if (!isSourceCoolingDown(binKey, now)) {
          const rBin = await fetchJsonWithStatus(
            `https://api.binance.com/api/v3/klines?symbol=PAXGUSDT&interval=${tf.binance}&limit=6`,
            3200
          );
          if (rBin.ok && Array.isArray(rBin.data)) {
            const parsed = rBin.data.map((k) => ({
              timestampMs: Number(k[0]),
              openUsd: Number(k[1]),
              highUsd: Number(k[2]),
              lowUsd: Number(k[3]),
              closeUsd: Number(k[4])
            }));
            bar = aggregateBars(parsed, minP, maxP, 1);
            if (bar) {
              clearSourceFailed(binKey);
              source = "PAXG / XAUUSD";
            }
          } else if (rBin.status === 451 || rBin.status === 429) {
            markSourceFailed(binKey, rBin.status === 451 ? 300000 : 60000);
          }
        }

        if (!bar) {
          const cbCandlesKey = "coinbase:candles";
          if (!isSourceCoolingDown(cbCandlesKey, now)) {
            const rCb = await fetchJsonWithStatus(
              `https://api.exchange.coinbase.com/products/PAXG-USD/candles?granularity=${tf.cbGranularity}`,
              3500
            );
            if (rCb.ok && Array.isArray(rCb.data)) {
              const parsed = rCb.data
                .map((c) => ({
                  timestampMs: Number(c[0]) * 1000,
                  lowUsd: Number(c[1]),
                  highUsd: Number(c[2]),
                  openUsd: Number(c[3]),
                  closeUsd: Number(c[4])
                }))
                .sort((a, b) => a.timestampMs - b.timestampMs);
              bar = aggregateBars(parsed, minP, maxP, tf.cbGroup || 1);
              if (bar) {
                clearSourceFailed(cbCandlesKey);
                source = "Coinbase PAXG / XAUUSD";
              }
            } else {
              markSourceFailed(cbCandlesKey, 45000);
            }
          }
        }
      } else {
        const cgOhlcKey = "coingecko:kag-ohlc";
        if (!isSourceCoolingDown(cgOhlcKey, now)) {
          const rCg = await fetchJsonWithStatus(
            `https://api.coingecko.com/api/v3/coins/kinesis-silver/ohlc?vs_currency=usd&days=${tf.cgDays}`,
            3800
          );
          if (rCg.ok && Array.isArray(rCg.data)) {
            const parsed = rCg.data.map((row) => ({
              timestampMs: Number(row[0]),
              openUsd: Number(row[1]),
              highUsd: Number(row[2]),
              lowUsd: Number(row[3]),
              closeUsd: Number(row[4])
            }));
            bar = aggregateBars(parsed, minP, maxP, 1);
            if (bar) {
              clearSourceFailed(cgOhlcKey);
              source = "KAG / XAGUSD";
            }
          } else {
            markSourceFailed(cgOhlcKey, rCg.status === 429 ? 60000 : 35000);
          }
        }
      }

      if (bar) {
        ohlcCache[cacheKey] = { bar, source, fetchedAtMs: Date.now() };
        ohlcState[metalKey] = { bar, source, tfKey };
      } else if (cachedOhlc) {
        ohlcState[metalKey] = { bar: cachedOhlc.bar, source: cachedOhlc.source, tfKey };
      } else {
        const existingSameTf = ohlcState[metalKey]?.tfKey === tfKey && ohlcState[metalKey]?.bar;
        if (!existingSameTf) {
          const spot = parsePositive(appState[metalKey].ozInput);
          if (spot) {
            ohlcState[metalKey] = {
              bar: { openUsd: spot, highUsd: spot, lowUsd: spot, closeUsd: spot, timestampMs: Date.now() },
              source: "تتبع الجلسة المباشر",
              tfKey
            };
          }
        }
      }
    } catch (_) {
      // Keep any previously loaded bar safely intact
    } finally {
      if (metalKey === appState.activeMetal) {
        isFetchingOhlc = false;
        renderTradingViewAndOhlc();
      }
    }
  }

  async function fetchOhlcForActive(force = false) {
    if (!navigator.onLine) return;
    if (isFetchingOhlc && !force) return;
    const active = appState.activeMetal;
    const other = active === "GOLD" ? "SILVER" : "GOLD";
    await Promise.all([
      fetchOhlcForMetal(active, force),
      fetchOhlcForMetal(other, false)
    ]);
  }

  function recordLiveQuote(ms, price, bidUsd = null, askUsd = null) {
    if (!Number.isFinite(price) || price <= 0) return ms;
    const validIncomingBid = Number.isFinite(bidUsd) && bidUsd > 0 ? bidUsd : null;
    const validIncomingAsk = Number.isFinite(askUsd) && askUsd > 0 ? askUsd : null;
    let resolvedBid = validIncomingBid ?? (Number.isFinite(ms.marketBidUsd) && ms.marketBidUsd > 0 ? ms.marketBidUsd : null);
    let resolvedAsk = validIncomingAsk ?? (Number.isFinite(ms.marketAskUsd) && ms.marketAskUsd > 0 ? ms.marketAskUsd : null);

    if (
      validIncomingBid === null &&
      validIncomingAsk === null &&
      resolvedBid !== null &&
      resolvedAsk !== null &&
      (price < resolvedBid || price > resolvedAsk)
    ) {
      const prevHalf = Math.min(Math.max((resolvedAsk - resolvedBid) / 2, 0), price * 0.02);
      resolvedBid = prevHalf > 0 ? Math.max(0, price - prevHalf) : null;
      resolvedAsk = prevHalf > 0 ? price + prevHalf : null;
    }

    let clampedBid = null;
    let clampedAsk = null;
    if (resolvedBid !== null || resolvedAsk !== null) {
      let lo = resolvedBid !== null ? Math.min(resolvedBid, price) : price;
      let hi = resolvedAsk !== null ? Math.max(resolvedAsk, price) : price;
      if (lo > hi) {
        const tmp = lo;
        lo = hi;
        hi = tmp;
      }
      clampedBid = lo;
      clampedAsk = hi;
    }

    return {
      ...ms,
      lastSeenOz: price,
      marketBidUsd: clampedBid,
      marketAskUsd: clampedAsk
    };
  }

  function updateOhlcSessionExtremes(metalKey, price) {
    const entry = ohlcState[metalKey];
    if (!entry || !entry.bar || !Number.isFinite(price) || price <= 0) return;
    entry.bar = {
      ...entry.bar,
      highUsd: Math.max(entry.bar.highUsd, price),
      lowUsd: Math.min(entry.bar.lowUsd, price),
      closeUsd: price
    };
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

    const now = Date.now();
    const tvFresh = isTvWsActive && (now - lastTvTickMs < 4000);
    const shouldFx = needFx && (force || !appState.fxApiRate || now - lastFxFetchMs >= 25000);
    if (!force && tvFresh && !shouldFx) {
      return;
    }

    isFetchingNow = true;
    isOnline = true;
    renderSyncBanner();

    try {
      const includeBbo = force || !appState.GOLD.marketBidUsd || !appState.SILVER.marketBidUsd || (now - lastBboFetchMs >= 8000);
      if (includeBbo) lastBboFetchMs = now;

      const fetchMetalsNow = force || !tvFresh;
      const [qGold, qSilver, fxVal] = await Promise.all([
        fetchMetalsNow && (!isBinanceWsActive || force) ? fetchMetalQuote("XAU", includeBbo) : Promise.resolve(null),
        fetchMetalsNow ? fetchMetalQuote("XAG", includeBbo) : Promise.resolve(null),
        shouldFx ? fetchUsdToIqdRate() : Promise.resolve(null)
      ]);

      let anyUpdated = false;
      const syncFmt = formatBaghdadTimestamp(now);

      if (qGold && acceptGoldQuote(appState.GOLD, qGold.priceUsd, force)) {
        anyUpdated = true;
        hasLiveGoldBaseline = true;
        appState.GOLD = recordLiveQuote(appState.GOLD, qGold.priceUsd, qGold.bidUsd ?? null, qGold.askUsd ?? null);
        updateOhlcSessionExtremes("GOLD", qGold.priceUsd);
        if (appState.autoSync) {
          pulseTicker("navGoldPrice", lastGoldPrice, qGold.priceUsd);
          if (appState.activeMetal === "GOLD") pulseTicker("tvLiveSpotUsd", lastGoldPrice, qGold.priceUsd);
          lastGoldPrice = qGold.priceUsd;
          appState.GOLD.ozInput = qGold.priceUsd.toFixed(2);
        }
        cachedSnapshot.goldOzUsd = qGold.priceUsd;
        cachedSnapshot.goldSource = qGold.source;
      }

      if (qSilver && acceptSilverQuote(appState.SILVER, qSilver.priceUsd, force)) {
        anyUpdated = true;
        hasLiveSilverBaseline = true;
        appState.SILVER = recordLiveQuote(appState.SILVER, qSilver.priceUsd, qSilver.bidUsd ?? null, qSilver.askUsd ?? null);
        updateOhlcSessionExtremes("SILVER", qSilver.priceUsd);
        if (appState.autoSync) {
          pulseTicker("navSilverPrice", lastSilverPrice, qSilver.priceUsd);
          if (appState.activeMetal === "SILVER") pulseTicker("tvLiveSpotUsd", lastSilverPrice, qSilver.priceUsd);
          lastSilverPrice = qSilver.priceUsd;
          appState.SILVER.ozInput = qSilver.priceUsd.toFixed(silverOzDecimals(qSilver.priceUsd));
        }
        cachedSnapshot.silverOzUsd = qSilver.priceUsd;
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
        consecutiveQuoteFailures = 0;
        cachedSnapshot.fetchedAtMillis = now;
        cachedSnapshot.fetchedAtFormatted = syncFmt;
        appState.lastSyncTime = syncFmt;
        saveCacheStorage();
        saveToStorage();
      } else if (fetchMetalsNow && !isBinanceWsActive) {
        consecutiveQuoteFailures++;
      }
    } catch (_) {
      consecutiveQuoteFailures++;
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
    setTimeout(() => el.classList.remove("up", "down"), 600);
  }

  // --- TradingView Widget Lifecycle + Fallback ---
  function mountTradingViewIframeFallback(containerId, tvSymbol, tvInterval, bgHex, surfaceHex) {
    const el = document.getElementById(containerId);
    if (!el) return false;
    el.replaceChildren();
    const params = new URLSearchParams({
      frameElementId: `${containerId}_tv_frame`,
      symbol: tvSymbol,
      interval: tvInterval,
      hidesidetoolbar: containerId === "tv_chart_container" ? "1" : "0",
      hidetoptoolbar: "0",
      symboledit: "1",
      saveimage: "0",
      toolbarbg: surfaceHex.replace("#", ""),
      theme: "dark",
      style: "1",
      timezone: "Asia/Baghdad",
      locale: "ar_AE",
      withdateranges: "0"
    });
    const iframe = document.createElement("iframe");
    iframe.id = `${containerId}_tv_frame`;
    iframe.title = `TradingView ${tvSymbol}`;
    iframe.src = `https://s3.tradingview.com/widgetembed/?${params.toString()}`;
    iframe.setAttribute("allowtransparency", "true");
    iframe.setAttribute("allowfullscreen", "true");
    iframe.style.width = "100%";
    iframe.style.height = "100%";
    iframe.style.border = "0";
    iframe.style.background = bgHex;
    iframe.onerror = () => {
      tvErrorMsg = "تعذر تحميل شارت TradingView من المزوّد الخارجي.";
      renderTradingViewAndOhlc();
    };
    el.appendChild(iframe);
    tvErrorMsg = "";
    return true;
  }

  function mountTradingView(containerId, tvSymbol, tvInterval, bgHex, surfaceHex) {
    const el = document.getElementById(containerId);
    if (!el) return false;

    if (typeof window.TradingView === "undefined" || typeof window.TradingView.widget !== "function") {
      if (tvScriptFailed || tvRetryCount >= 12) {
        return mountTradingViewIframeFallback(containerId, tvSymbol, tvInterval, bgHex, surfaceHex);
      }
      clearTimeout(tvWaitTimer);
      tvWaitTimer = setTimeout(() => {
        tvRetryCount++;
        renderTradingViewAndOhlc();
      }, 350);
      return false;
    }

    el.replaceChildren();
    tvErrorMsg = "";
    try {
      new window.TradingView.widget({
        autosize: true,
        symbol: tvSymbol,
        interval: tvInterval,
        timezone: "Asia/Baghdad",
        theme: "dark",
        style: "1",
        locale: "ar_AE",
        enable_publishing: false,
        allow_symbol_change: true,
        withdateranges: false,
        hide_top_toolbar: false,
        hide_side_toolbar: containerId === "tv_chart_container",
        hide_legend: false,
        details: false,
        calendar: false,
        backgroundColor: bgHex,
        gridColor: "rgba(152, 172, 200, 0.08)",
        toolbar_bg: surfaceHex,
        container_id: containerId
      });
      return true;
    } catch (_) {
      return mountTradingViewIframeFallback(containerId, tvSymbol, tvInterval, bgHex, surfaceHex);
    }
  }

  function renderTradingViewAndOhlc() {
    const metalKey = appState.activeMetal;
    const cfg = METALS[metalKey];
    const ms = appState[metalKey];
    const fx = parsePositive(appState.fxInput);
    const curOz = parsePositive(ms.ozInput);
    const tfKey = migrateTimeframe(appState.chartTimeframe);
    const tf = TIMEFRAMES[tfKey] || TIMEFRAMES.M15;
    const sess = getMarketSessionInfo();
    const dec = metalKey === "SILVER" ? 3 : 2;

    document.getElementById("tvTitle").textContent = `شارت ${cfg.arabicName} المباشر — TradingView`;
    document.getElementById("tvSymbolBadge").textContent = cfg.tvSymbol;
    const tvExtLink = document.getElementById("tvExternalLink");
    if (tvExtLink) {
      tvExtLink.href = `https://www.tradingview.com/chart/?symbol=${encodeURIComponent(cfg.tvSymbol)}`;
    }

    const mb = document.getElementById("marketOpenBadge");
    mb.textContent = sess.badgeText;
    mb.className = "market-badge " + (sess.isOpen ? "open" : "closed");
    document.getElementById("baghdadClock").textContent = sess.iraqClockText;
    document.getElementById("sessionPhase").textContent = sess.phase;

    document.getElementById("tvLiveSpotUsd").textContent = curOz ? `$${formatNumber(curOz, dec)}` : "—";
    document.getElementById("tvLiveSpotIqd").textContent = curOz && fx ? `• ${formatNumber(curOz * fx, 0)} د.ع` : "";

    document.querySelectorAll(".tv-tf-btn").forEach((b) => {
      b.classList.toggle("active", b.dataset.tf === tfKey);
    });

    // OHLC Readout
    const ohlcEntry = ohlcState[metalKey];
    const bar = ohlcEntry?.tfKey === tfKey ? ohlcEntry.bar : null;
    const openVal = bar?.openUsd || curOz || null;
    const closeVal = curOz || bar?.closeUsd || null;
    const highVal = [bar?.highUsd, openVal, closeVal].filter((v) => Number.isFinite(v) && v > 0).reduce((a, b) => Math.max(a, b), -Infinity);
    const lowVal = [bar?.lowUsd, openVal, closeVal].filter((v) => Number.isFinite(v) && v > 0).reduce((a, b) => Math.min(a, b), Infinity);

    const safeHigh = Number.isFinite(highVal) && highVal > 0 ? highVal : null;
    const safeLow = Number.isFinite(lowVal) && lowVal < Infinity ? lowVal : null;

    document.getElementById("ohlcTitle").textContent = isFetchingOhlc && !bar
      ? `جارٍ تحميل OHLC • ${tf.title}...`
      : `بيانات الشمعة OHLC • ${tf.title}`;

    document.getElementById("ohlcOpenUsd").textContent = openVal ? `$${formatNumber(openVal, dec)}` : "—";
    document.getElementById("ohlcOpenIqd").textContent = openVal && fx ? `${formatNumber(openVal * fx, 0)} د.ع` : "";
    document.getElementById("ohlcHighUsd").textContent = safeHigh ? `$${formatNumber(safeHigh, dec)}` : "—";
    document.getElementById("ohlcHighIqd").textContent = safeHigh && fx ? `${formatNumber(safeHigh * fx, 0)} د.ع` : "";
    document.getElementById("ohlcLowUsd").textContent = safeLow ? `$${formatNumber(safeLow, dec)}` : "—";
    document.getElementById("ohlcLowIqd").textContent = safeLow && fx ? `${formatNumber(safeLow * fx, 0)} د.ع` : "";
    document.getElementById("ohlcCloseUsd").textContent = closeVal ? `$${formatNumber(closeVal, dec)}` : "—";
    document.getElementById("ohlcCloseIqd").textContent = closeVal && fx ? `${formatNumber(closeVal * fx, 0)} د.ع` : "";

    const chgBadge = document.getElementById("ohlcChangeBadge");
    chgBadge.classList.remove("up", "down", "hidden");
    if (openVal && closeVal && openVal > 0) {
      const pct = ((closeVal - openVal) / openVal) * 100;
      const sgn = pct > 0.005 ? 1 : pct < -0.005 ? -1 : 0;
      if (sgn > 0) chgBadge.classList.add("up");
      else if (sgn < 0) chgBadge.classList.add("down");
      const arrow = sgn > 0 ? "▲ +" : sgn < 0 ? "▼ -" : "";
      chgBadge.textContent = `${arrow}${formatNumber(Math.abs(pct), 2)}%`;
    } else {
      chgBadge.classList.add("hidden");
    }

    document.getElementById("ohlcSourceNote").textContent = ohlcEntry?.source
      ? `المرجع: ${ohlcEntry.source} • توقيت بغداد (+03)`
      : `توقيت الشارت: بغداد (+03)`;

    // TradingView Widget Mounting (guarded so live ticks never reload iframe)
    const offlineOverlay = document.getElementById("tvOfflineOverlay");
    const overlayTitle = document.getElementById("tvOverlayTitle");
    const overlayDesc = document.getElementById("tvOverlayDesc");
    const retryBtn = document.getElementById("tvRetryBtn");
    const showOverlay = !isOnline || Boolean(tvErrorMsg);
    offlineOverlay.classList.toggle("hidden", !showOverlay);
    if (!isOnline) {
      overlayTitle.textContent = "شارت TradingView غير متاح بدون إنترنت";
      overlayDesc.textContent = "تظهر آخر قراءة OHLC وأسعار الحاسبة من الذاكرة المحلية تلقائياً.";
      retryBtn.classList.add("hidden");
    } else if (tvErrorMsg) {
      overlayTitle.textContent = tvErrorMsg;
      overlayDesc.textContent = "يمكنك إعادة المحاولة أو الاعتماد على قراءة OHLC المباشرة أعلاه.";
      retryBtn.classList.remove("hidden");
    }

    if (isOnline) {
      const key = `${cfg.tvSymbol}|${tf.tvInterval}|${cfg.bgHex}`;
      if (getActiveSubTab() === "EXCHANGE") {
        const tvBox = document.getElementById("tv_chart_container");
        const hasChild = Boolean(tvBox && tvBox.firstElementChild);
        const isVisible = Boolean(tvBox && tvBox.offsetWidth > 0);
        if (isVisible && (key !== lastTvKey || !hasChild)) {
          if (mountTradingView("tv_chart_container", cfg.tvSymbol, tf.tvInterval, cfg.bgHex, cfg.surfaceHex)) {
            lastTvKey = key;
          }
        }
      }
      if (isFullscreenChart) {
        document.getElementById("tvFullscreenTitle").textContent = `شارت ${cfg.arabicName} — ${tf.title}`;
        document.getElementById("tvFullscreenSymbol").textContent = cfg.tvSymbol;
        const fsKey = `FS|${key}`;
        if (fsKey !== lastFullscreenTvKey) {
          if (mountTradingView("tv_fullscreen_container", cfg.tvSymbol, tf.tvInterval, cfg.bgHex, cfg.surfaceHex)) {
            lastFullscreenTvKey = fsKey;
          }
        }
      }
    }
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

    const jewelerMarkupUsd = (mkUsd || 0) + (spUsd || 0);
    const jewelerMarkupIqd = fx && metalUsd !== null ? jewelerMarkupUsd * fx : null;
    const jewelerMarkupPct = metalUsd && metalUsd > 0 && jewelerMarkupUsd > 0 ? (jewelerMarkupUsd / metalUsd) * 100 : null;
    const roundTripDiffUsd = hasSpread && totUsd !== null && bidUsd !== null ? Math.max(0, totUsd - bidUsd) : null;
    const roundTripDiffIqd = roundTripDiffUsd !== null && fx ? roundTripDiffUsd * fx : null;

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
        ? `${formatCleanDecimal(rawW, 4)} غ`
        : `${formatCleanDecimal(rawW, 4)} ${unitInfo.short} (${formatCleanDecimal(grams, 3)} غ)`;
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
      jewelerMarkupUsd,
      jewelerMarkupIqd,
      jewelerMarkupPct,
      roundTripDiffUsd,
      roundTripDiffIqd,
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

    const isUnreachable = !isOnline || (consecutiveQuoteFailures >= 3 && !isFetchingNow);
    dot.className = "status-dot " + (isUnreachable ? "offline" : appState.autoSync ? (appState.lastSyncTime ? "online" : "loading") : "offline");
    badge.textContent = isOnline ? (consecutiveQuoteFailures >= 3 ? "تعذر الوصول" : "متصل") : "غير متصل";
    badge.classList.toggle("offline", isUnreachable);
    spin.classList.toggle("spinning", isFetchingNow || isFetchingOhlc);

    autoBtn.textContent = appState.autoSync ? "تلقائي: مفعّل" : "تلقائي: متوقف";
    autoBtn.classList.toggle("active", appState.autoSync);

    const streamActive = isOnline && appState.autoSync && (isTvWsActive || isBinanceWsActive);
    const sess = getMarketSessionInfo();
    if (!isOnline) {
      msg.textContent = cachedSnapshot.fetchedAtFormatted
        ? `غير متصل — عرض آخر أسعار مخزّنة (${cachedSnapshot.fetchedAtFormatted})`
        : "وضع بدون إنترنت — أدخل السعر يدوياً أو اتصل بالشبكة";
    } else if (!appState.autoSync) {
      msg.textContent = "التحديث التلقائي متوقف (وضع يدوي / أوفلاين)";
    } else if (consecutiveQuoteFailures >= 3 && !streamActive) {
      msg.textContent = cachedSnapshot.fetchedAtFormatted
        ? `تعذر الوصول للبورصة — عرض آخر أسعار مخزّنة (${cachedSnapshot.fetchedAtFormatted})`
        : "تعذر الاتصال بالبورصة — يرجى المحاولة أو الإدخال يدوياً";
    } else if (isTvWsActive && sess.isOpen) {
      msg.textContent = "بث TradingView لحظي مباشر ⚡";
    } else if (isBinanceWsActive && sess.isOpen) {
      msg.textContent = "متصل — بث فوري مباشر";
    } else if (!appState.lastSyncTime) {
      msg.textContent = "جارٍ الاتصال ببورصة TradingView...";
    } else if (sess.isOpen) {
      msg.textContent = "متصل — تحديث فوري تلقائي";
    } else {
      msg.textContent = "متصل (السوق مغلق — أسعار الإغلاق)";
    }

    const goldOz = parsePositive(appState.GOLD.ozInput);
    const silverOz = parsePositive(appState.SILVER.ozInput);
    const goldBadgeTxt = goldOz ? "$" + formatNumber(goldOz, 2) : "—";
    const silverBadgeTxt = silverOz ? "$" + formatNumber(silverOz, silverOzDecimals(silverOz)) : "—";
    const navGoldEl = document.getElementById("navGoldPrice");
    if (navGoldEl) navGoldEl.textContent = goldBadgeTxt;
    const navSilverEl = document.getElementById("navSilverPrice");
    if (navSilverEl) navSilverEl.textContent = silverBadgeTxt;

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
    ozEl.placeholder = metalKey === "SILVER" ? "0.000" : "0.00";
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
    const ozAskUsd = oz && userSpreadOzUsd > 0
      ? oz + userSpreadOzUsd
      : (ms.marketAskUsd != null && oz ? Math.max(ms.marketAskUsd, oz) : (ms.marketAskUsd || null));
    const ozBidUsd = oz && userSpreadOzUsd > 0
      ? Math.max(0, oz - userSpreadOzUsd)
      : (ms.marketBidUsd != null && oz ? Math.max(0, Math.min(ms.marketBidUsd, oz)) : (ms.marketBidUsd || null));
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
    const gramBase = curOz ? curOz / TROY_OUNCE_GRAMS : null;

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
          bLabel = "أونصة (31.103 غ):";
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
        setActiveSubTab("CALCULATOR", metalKey);
        appState.activeHubTab = "PIECE";
        saveToStorage();
        renderAll();
        window.scrollTo({ top: 0, behavior: "smooth" });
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
      const tdUsd = document.createElement("td");
      tdUsd.className = "mono ltr";
      const mainUsd = document.createElement("span");
      mainUsd.textContent = valUsd ? formatNumber(valUsd, cfg.decimals) : "—";
      if (g.hot || g.value === ms.gradeVal) mainUsd.style.fontWeight = "700";
      tdUsd.appendChild(mainUsd);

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

    const markupSummary = document.getElementById("jewelerMarkupSummary");
    const showMarkup = (res.hasMk || res.hasSpread) && res.metalUsd !== null;
    markupSummary.classList.toggle("hidden", !showMarkup);
    if (showMarkup) {
      if (res.anyMissingFx) {
        document.getElementById("jewelerMarkupVal").textContent = "بحاجة لسعر الصرف";
      } else {
        const pctPart = res.jewelerMarkupPct !== null ? ` (${formatNumber(res.jewelerMarkupPct, 1)}%)` : "";
        const iqdPart = res.jewelerMarkupIqd !== null ? ` • ${formatNumber(res.jewelerMarkupIqd, 0)} د.ع` : "";
        document.getElementById("jewelerMarkupVal").textContent = `$${formatNumber(res.jewelerMarkupUsd, 2)}${pctPart}${iqdPart}`;
      }
      const rtRow = document.getElementById("roundTripDiffRow");
      const showRt = res.hasSpread && res.roundTripDiffUsd !== null;
      rtRow.classList.toggle("hidden", !showRt);
      if (showRt) {
        const rtIqd = res.roundTripDiffIqd !== null ? ` • ${formatNumber(res.roundTripDiffIqd, 0)} د.ع` : "";
        document.getElementById("roundTripDiffVal").textContent = `$${formatNumber(res.roundTripDiffUsd, 2)}${rtIqd}`;
      }
    }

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
        ? `السبريد / الهامش (${formatCleanDecimal(res.spVal, 3)}%):`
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

    // Reverse budget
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

  function renderCurrencyTab() {
    const fx = parsePositive(appState.fxInput);
    const apiVal = parsePositive(appState.fxApiRate);
    document.getElementById("fxBenchApiVal").textContent = apiVal ? `${formatNumber(apiVal, 1)} د.ع` : "مباشر...";
    document.querySelectorAll(".fx-benchmark-card").forEach((c) => {
      c.classList.toggle("active", c.dataset.fxQuick === appState.fxSource);
    });

    const isUsdToIqd = appState.convUsdToIqd !== false;
    document.getElementById("convDirectionText").textContent = isUsdToIqd ? "USD ← IQD" : "IQD ← USD";
    document.getElementById("convInputPrefix").textContent = isUsdToIqd ? "$ USD" : "د.ع IQD";
    const convEl = document.getElementById("convInput");
    if (document.activeElement !== convEl) convEl.value = appState.convAmount || "";

    const chipsRow = document.getElementById("convChipsRow");
    chipsRow.replaceChildren();
    const chipSpecs = isUsdToIqd
      ? [
          { val: "100", lbl: "$100" },
          { val: "500", lbl: "$500" },
          { val: "1000", lbl: "$1,000" },
          { val: "5000", lbl: "$5,000" }
        ]
      : [
          { val: "100000", lbl: "100 ألف" },
          { val: "500000", lbl: "500 ألف" },
          { val: "1000000", lbl: "1 مليون" },
          { val: "5000000", lbl: "5 مليون" }
        ];
    chipSpecs.forEach((c) => {
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "fx-pill" + (appState.convAmount === c.val ? " active" : "");
      btn.textContent = c.lbl;
      btn.addEventListener("click", () => {
        appState.convAmount = c.val;
        saveToStorage();
        renderCurrencyTab();
      });
      chipsRow.appendChild(btn);
    });

    const amt = parsePositive(appState.convAmount);
    const fxMeta = FX_SOURCES[appState.fxSource];
    document.getElementById("convOutputLabel").textContent = isUsdToIqd
      ? `المقابل بالدينار العراقي (${fxMeta.badge})`
      : `المقابل بالدولار الأمريكي (${fxMeta.badge})`;

    const outValEl = document.getElementById("convOutputValue");
    const cmpEl = document.getElementById("convCompareRows");
    cmpEl.replaceChildren();

    if (amt && fx) {
      if (isUsdToIqd) {
        outValEl.textContent = `${formatNumber(amt * fx, 0)} د.ع`;
      } else {
        outValEl.textContent = `$${formatNumber(amt / fx, 2)}`;
      }
      const addCmp = (label, rate, isHi = false) => {
        const row = document.createElement("div");
        row.className = "breakdown-row";
        const s1 = document.createElement("span");
        s1.className = "tiny-muted";
        s1.textContent = label;
        const s2 = document.createElement("span");
        s2.className = "mono bold ltr" + (isHi ? " delta-up" : "");
        s2.textContent = isUsdToIqd ? `${formatNumber(amt * rate, 0)} د.ع` : `$${formatNumber(amt / rate, 2)}`;
        row.appendChild(s1);
        row.appendChild(s2);
        cmpEl.appendChild(row);
      };
      addCmp("حسب السوق الموازي (1671):", 1671);
      addCmp("حسب الرسمي CBI (1510):", 1510);
      if (apiVal) addCmp("حسب الفوركس العالمي:", apiVal, true);
    } else {
      outValEl.textContent = "—";
    }

    const gOz = parsePositive(appState.GOLD.ozInput);
    const sOz = parsePositive(appState.SILVER.ozInput);
    document.getElementById("fxGoldOzIqd").textContent = gOz
      ? `$${formatNumber(gOz, 2)}${fx ? ` • ${formatNumber(gOz * fx, 0)} د.ع` : ""}`
      : "—";
    document.getElementById("fxSilverOzIqd").textContent = sOz
      ? `$${formatNumber(sOz, 3)}${fx ? ` • ${formatNumber(sOz * fx, 0)} د.ع` : ""}`
      : "—";
  }

  function renderAll() {
    const isSilver = appState.activeMetal === "SILVER";
    const mainTab = getActiveSubTab();
    appState.activeMainTab = mainTab;
    document.body.className = isSilver ? "theme-silver" : "theme-gold";
    const metaTheme = document.querySelector('meta[name="theme-color"]');
    if (metaTheme) metaTheme.setAttribute("content", isSilver ? "#030A18" : "#040B1A");

    document.querySelectorAll(".primary-metal-tab").forEach((b) => {
      const active = b.dataset.metal === appState.activeMetal;
      b.classList.toggle("active", active);
      b.setAttribute("aria-selected", String(active));
    });
    document.querySelectorAll(".main-tab-btn").forEach((b) => {
      const active = b.dataset.mainTab === mainTab;
      b.classList.toggle("active", active);
      b.setAttribute("aria-selected", String(active));
    });
    document.getElementById("tabViewExchange").classList.toggle("hidden", mainTab !== "EXCHANGE");
    document.getElementById("tabViewCalculator").classList.toggle("hidden", mainTab !== "CALCULATOR");
    document.getElementById("tabViewCurrency").classList.toggle("hidden", mainTab !== "CURRENCY");

    document.getElementById("metalIdentityTitle").textContent = isSilver
      ? "قسم الفضة الخالصة والإسترلينية (XAG)"
      : "قسم الذهب والسبائك (XAU)";
    document.getElementById("metalIdentityDesc").textContent = isSilver
      ? "نقاوة 999.9 • 999 • 925 • 900 • 800 والسبائك"
      : "عيارات 24 • 22 • 21 • 18 • 9 والمثقال العراقي";

    renderSyncBanner();
    renderInputsAndFx();
    if (mainTab === "EXCHANGE") {
      renderPopularKarats();
      renderTradingViewAndOhlc();
    } else if (mainTab === "CALCULATOR") {
      renderHubTabsAndPanels();
      renderGramTableAndPiece();
      renderSaved();
    } else if (mainTab === "CURRENCY") {
      renderCurrencyTab();
    }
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
    const delayMs = appState.pollSec === 1 ? 1000 : (appState.pollSec === 5 ? 5000 : 2000);
    pollTimer = setInterval(() => {
      if (document.visibilityState === "hidden") return;
      if (!navigator.onLine) return;
      if (appState.autoSync || (appState.fxAuto && appState.fxSource === "FX_API")) {
        fetchLivePrices(false);
        const tfKey = migrateTimeframe(appState.chartTimeframe);
        const ohlcMs = ["M1", "M5", "M15"].includes(tfKey) ? 12000 : 30000;
        if (Date.now() - lastOhlcFetchMs >= ohlcMs) {
          fetchOhlcForActive(false);
        }
      }
    }, delayMs);
  }

  // --- Event Listeners ---
  function bindEvents() {
    document.querySelectorAll(".primary-metal-tab").forEach((btn) => {
      btn.addEventListener("click", () => {
        const nextMetal = btn.dataset.metal === "SILVER" ? "SILVER" : "GOLD";
        if (nextMetal !== appState.activeMetal) {
          lastTvKey = "";
          appState.activeMetal = nextMetal;
        }
        saveToStorage();
        renderAll();
        if (getActiveSubTab() === "EXCHANGE") {
          requestAnimationFrame(() => renderTradingViewAndOhlc());
        }
        fetchOhlcForActive(true);
      });
    });

    document.getElementById("toggleAutoSyncBtn").addEventListener("click", () => {
      appState.autoSync = !appState.autoSync;
      if (appState.autoSync) {
        hasLiveGoldBaseline = false;
        hasLiveSilverBaseline = false;
        if (cachedSnapshot.goldOzUsd) {
          lastGoldPrice = cachedSnapshot.goldOzUsd;
          appState.GOLD.ozInput = cachedSnapshot.goldOzUsd.toFixed(2);
          appState.GOLD.lastSeenOz = cachedSnapshot.goldOzUsd;
        }
        if (cachedSnapshot.silverOzUsd) {
          lastSilverPrice = cachedSnapshot.silverOzUsd;
          appState.SILVER.ozInput = cachedSnapshot.silverOzUsd.toFixed(silverOzDecimals(cachedSnapshot.silverOzUsd));
          appState.SILVER.lastSeenOz = cachedSnapshot.silverOzUsd;
        }
      }
      saveToStorage();
      if (appState.autoSync) {
        startRealtimeStreams();
        fetchLivePrices(true);
      } else {
        stopRealtimeStreams();
      }
      renderAll();
    });

    document.getElementById("manualRefreshBtn").addEventListener("click", () => {
      appState.autoSync = true;
      hasLiveGoldBaseline = false;
      hasLiveSilverBaseline = false;
      tvWsCooldownUntil = 0;
      if (appState.fxSource !== "MANUAL") {
        appState.fxAuto = true;
        if (FX_SOURCES[appState.fxSource]?.preset) appState.fxInput = FX_SOURCES[appState.fxSource].preset;
      }
      saveToStorage();
      startRealtimeStreams();
      fetchLivePrices(true);
      fetchOhlcForActive(true);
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

    document.getElementById("ozInput").addEventListener("input", (e) => {
      const clean = sanitizeDecimalInput(e.target.value);
      if (e.target.value !== clean) e.target.value = clean;
      appState.autoSync = false;
      appState[appState.activeMetal].ozInput = clean;
      saveToStorage();
      renderAll();
    });

    // TradingView Timeframe, Retry & Fullscreen controls
    const tvScriptEl = document.getElementById("tradingviewTvScript");
    if (tvScriptEl) {
      tvScriptEl.addEventListener("load", () => {
        tvScriptFailed = false;
        tvRetryCount = 0;
        lastTvKey = "";
        lastFullscreenTvKey = "";
        renderTradingViewAndOhlc();
      });
      tvScriptEl.addEventListener("error", () => {
        tvScriptFailed = true;
        lastTvKey = "";
        lastFullscreenTvKey = "";
        renderTradingViewAndOhlc();
      });
    }

    document.getElementById("tvRetryBtn").addEventListener("click", () => {
      tvErrorMsg = "";
      tvScriptFailed = false;
      tvRetryCount = 0;
      lastTvKey = "";
      lastFullscreenTvKey = "";
      renderTradingViewAndOhlc();
    });

    document.querySelectorAll(".tv-tf-btn").forEach((b) => {
      b.addEventListener("click", () => {
        const nextTf = migrateTimeframe(b.dataset.tf);
        if (nextTf === appState.chartTimeframe) return;
        appState.chartTimeframe = nextTf;
        ohlcState.GOLD = { bar: null, source: "", tfKey: "" };
        ohlcState.SILVER = { bar: null, source: "", tfKey: "" };
        saveToStorage();
        renderTradingViewAndOhlc();
        fetchOhlcForActive(true);
      });
    });

    function closeFullscreenChart() {
      if (!isFullscreenChart) return;
      isFullscreenChart = false;
      lastFullscreenTvKey = "";
      document.body.style.overflow = "";
      document.getElementById("tvFullscreenOverlay").classList.add("hidden");
      document.getElementById("tv_fullscreen_container").replaceChildren();
    }

    document.getElementById("tvFullscreenBtn").addEventListener("click", () => {
      isFullscreenChart = true;
      lastFullscreenTvKey = "";
      document.body.style.overflow = "hidden";
      document.getElementById("tvFullscreenOverlay").classList.remove("hidden");
      renderTradingViewAndOhlc();
    });

    document.getElementById("tvCloseFullscreenBtn").addEventListener("click", closeFullscreenChart);

    document.addEventListener("keydown", (e) => {
      if (e.key === "Escape" && isFullscreenChart) closeFullscreenChart();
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
      if (e.target.value !== clean) e.target.value = clean;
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

    // Pinned Sub-Tabs & Cross-Section Links
    document.querySelectorAll(".main-tab-btn").forEach((btn) => {
      btn.addEventListener("click", () => {
        const nextTab = btn.dataset.mainTab || "EXCHANGE";
        setActiveSubTab(nextTab);
        saveToStorage();
        renderAll();
        if (nextTab === "EXCHANGE") {
          requestAnimationFrame(() => renderTradingViewAndOhlc());
        }
        window.scrollTo({ top: 0, behavior: "smooth" });
      });
    });

    document.getElementById("popularToHubBtn").addEventListener("click", () => {
      setActiveSubTab("CALCULATOR");
      appState.activeHubTab = "PIECE";
      saveToStorage();
      renderAll();
      window.scrollTo({ top: 0, behavior: "smooth" });
    });

    document.getElementById("ratesToCurrencyBtn").addEventListener("click", () => {
      setActiveSubTab("CURRENCY");
      saveToStorage();
      renderAll();
      window.scrollTo({ top: 0, behavior: "smooth" });
    });

    document.querySelectorAll(".fx-benchmark-card").forEach((btn) => {
      btn.addEventListener("click", () => {
        const src = btn.dataset.fxQuick;
        appState.fxSource = src;
        appState.fxAuto = true;
        if (FX_SOURCES[src]?.preset) appState.fxInput = FX_SOURCES[src].preset;
        else if (appState.fxApiRate) appState.fxInput = appState.fxApiRate;
        saveToStorage();
        if (src === "FX_API") fetchLivePrices(true);
        renderAll();
      });
    });

    document.getElementById("convSwapBtn").addEventListener("click", () => {
      appState.convUsdToIqd = !(appState.convUsdToIqd !== false);
      appState.convAmount = appState.convUsdToIqd ? "100" : "167100";
      saveToStorage();
      renderCurrencyTab();
    });

    document.getElementById("convInput").addEventListener("input", (e) => {
      const clean = sanitizeDecimalInput(e.target.value);
      if (e.target.value !== clean) e.target.value = clean;
      appState.convAmount = clean;
      saveToStorage();
      renderCurrencyTab();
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
      if (e.target.value !== clean) e.target.value = clean;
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
      if (e.target.value !== clean) e.target.value = clean;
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
      if (e.target.value !== clean) e.target.value = clean;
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
      if (e.target.value !== clean) e.target.value = clean;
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
        weightSummary: `${formatCleanDecimal(res.rawW, 4)} ${res.unitInfo.short}`,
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
      consecutiveQuoteFailures = 0;
      tvWsCooldownUntil = 0;
      lastTvKey = "";
      lastFullscreenTvKey = "";
      startRealtimeStreams();
      fetchLivePrices(true);
      fetchOhlcForActive(true);
      renderSyncBanner();
      renderTradingViewAndOhlc();
    });
    window.addEventListener("offline", () => {
      isOnline = false;
      stopRealtimeStreams();
      renderSyncBanner();
      renderTradingViewAndOhlc();
    });
    window.addEventListener("pagehide", () => {
      flushPendingPersist();
    });
    document.addEventListener("visibilitychange", () => {
      if (document.visibilityState === "hidden") {
        flushPendingPersist();
        return;
      }
      if (document.visibilityState === "visible" && navigator.onLine) {
        startRealtimeStreams();
        if (appState.autoSync || (appState.fxAuto && appState.fxSource === "FX_API")) {
          fetchLivePrices(true);
        }
        if (Date.now() - lastOhlcFetchMs >= 20000) {
          fetchOhlcForActive(false);
        }
      }
    });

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
    startRealtimeStreams();
    if (appState.autoSync || (appState.fxAuto && appState.fxSource === "FX_API")) {
      fetchLivePrices(true);
    }
    fetchOhlcForActive(true);
  }

  if ("serviceWorker" in navigator) {
    window.addEventListener("load", () => {
      navigator.serviceWorker.register("./sw.js").catch(() => {});
    });
  }
})();
