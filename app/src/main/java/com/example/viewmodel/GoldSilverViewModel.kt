package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.MetalPriceRepository
import com.example.data.TradingViewSeriesUpdate
import com.example.data.TradingViewTick
import com.example.domain.GoldSilverMath
import com.example.domain.MarketTimeUtils
import com.example.model.CachedMarketSnapshot
import com.example.model.ChartTimeframe
import com.example.model.ConnectionMode
import com.example.model.FxSource
import com.example.model.MainSectionTab
import com.example.model.MakingCurrency
import com.example.model.MakingType
import com.example.model.MarketSessionInfo
import com.example.model.MetalState
import com.example.model.MetalType
import com.example.model.OhlcBar
import com.example.model.PersistedAppState
import com.example.model.PieceBreakdownUi
import com.example.model.PricePulse
import com.example.model.SavedValuationItem
import com.example.model.SpreadMode
import com.example.model.WeightChipSpec
import com.example.model.WeightUnit
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class CalculatorUiState(
  val appState: PersistedAppState = PersistedAppState(),
  val cachedSnapshot: CachedMarketSnapshot = CachedMarketSnapshot(),
  val cacheAgeText: String = "",
  val isFetchingNow: Boolean = false,
  val isFetchingOhlc: Boolean = false,
  val isInitialized: Boolean = false,
  val isOnline: Boolean = true,
  val isRealtimeStreamActive: Boolean = false,
  val activeFeedLabel: String = "",
  val connectionMode: ConnectionMode = ConnectionMode.LOADING,
  val statusMessage: String = "جارٍ الاتصال ببورصة TradingView...",
  val sessionInfo: MarketSessionInfo = MarketTimeUtils.getMarketSessionInfo(),
  val pricePulse: PricePulse = PricePulse(),
  val goldOhlcBar: OhlcBar? = null,
  val silverOhlcBar: OhlcBar? = null,
  val goldOhlcHistory: List<OhlcBar> = emptyList(),
  val silverOhlcHistory: List<OhlcBar> = emptyList(),
  val goldOhlcSource: String = "",
  val silverOhlcSource: String = "",
)

class GoldSilverViewModel(application: Application) : AndroidViewModel(application) {

  private val repository = MetalPriceRepository(application.applicationContext)

  private val _uiState = MutableStateFlow(CalculatorUiState())
  val uiState: StateFlow<CalculatorUiState> = _uiState.asStateFlow()

  private var isForcedFetchRunning = false
  private var consecutiveQuoteFailures = 0
  private var lastFxApiFetchMs = 0L
  private var lastOhlcFetchMs = 0L
  private var lastDiskCacheFlushMs = 0L
  private var lastTvTickReceivedAtMs = 0L
  private var lastGoldPrice: Double? = null
  private var lastSilverPrice: Double? = null
  @Volatile private var hasLiveGoldBaseline = false
  @Volatile private var hasLiveSilverBaseline = false

  private val pendingGoldTick = AtomicReference<TradingViewTick?>(null)
  private val pendingSilverTick = AtomicReference<TradingViewTick?>(null)
  private val pendingFxTick = AtomicReference<TradingViewTick?>(null)

  private var persistJob: Job? = null
  private val persistMutex = Mutex()
  private var liveFetchJob: Job? = null
  private var ohlcFetchJob: Job? = null
  private var pollJob: Job? = null
  private var pulseResetJob: Job? = null
  private var tickFlushJob: Job? = null

  private fun silverOzDecimals(price: Double): Int =
    if (kotlin.math.abs(price * 100.0 - kotlin.math.round(price * 100.0)) >= 0.05) 3 else 2

  private fun acceptGoldQuote(ms: MetalState, price: Double, force: Boolean = false): Boolean =
    !hasLiveGoldBaseline || force || GoldSilverMath.isPriceSane(ms, price)

  private fun acceptSilverQuote(ms: MetalState, price: Double, force: Boolean = false): Boolean =
    !hasLiveSilverBaseline || force || GoldSilverMath.isPriceSane(ms, price)

  init {
    viewModelScope.launch {
      // Pre-start WebSocket connection immediately in parallel with local state loading
      val onlineNowInitial = repository.isCurrentlyOnline()
      if (onlineNowInitial) {
        repository.startTvRealtimeStream()
      }

      val loaded = repository.loadState()
      val cached = repository.loadCachedSnapshot()
      val hydrated = hydrateMissingPricesFromCache(loaded, cached)

      lastGoldPrice = MarketTimeUtils.parsePositive(hydrated.gold.ozInput)
      lastSilverPrice = MarketTimeUtils.parsePositive(hydrated.silver.ozInput)
      val onlineNow = repository.isCurrentlyOnline()
      val ageText = if (cached.fetchedAtMillis > 0L) {
        MarketTimeUtils.formatRelativeAgeArabic(cached.fetchedAtMillis)
      } else ""

      _uiState.update {
        it.copy(
          appState = hydrated,
          cachedSnapshot = cached,
          cacheAgeText = ageText,
          isInitialized = true,
          isOnline = onlineNow,
          connectionMode = when {
            !onlineNow -> ConnectionMode.OFFLINE
            !hydrated.autoSync -> ConnectionMode.MANUAL_PAUSED
            else -> ConnectionMode.LOADING
          },
          statusMessage = when {
            !onlineNow && cached.hasAnyPrice ->
              "غير متصل — عرض آخر أسعار مخزّنة (${cached.fetchedAtFormatted.ifBlank { hydrated.lastSyncTime }})"
            !onlineNow ->
              "وضع بدون إنترنت — أدخل السعر يدوياً أو اتصل بالشبكة"
            !hydrated.autoSync ->
              "التحديث التلقائي متوقف (وضع يدوي / أوفلاين)"
            else ->
              "جارٍ الاتصال ببورصة TradingView..."
          },
        )
      }

      startClockTicker()
      observeConnectivity()
      observeTradingViewTicks()
      observeTradingViewSeries()
      restartPollingLoop()

      if (onlineNow) {
        if (hydrated.autoSync) {
          repository.startTvRealtimeStream()
        }
        if (hydrated.autoSync || (hydrated.fxAuto && hydrated.fxSource == FxSource.FX_API)) {
          fetchLivePrices(force = true)
        }
        fetchOhlcForActive(force = true)
      }
    }
  }

  private fun hydrateMissingPricesFromCache(
    state: PersistedAppState,
    cache: CachedMarketSnapshot,
  ): PersistedAppState {
    var next = state
    if (MarketTimeUtils.parsePositive(next.gold.ozInput) == null && cache.goldOzUsd != null) {
      next = next.copy(
        gold = next.gold.copy(
          ozInput = MarketTimeUtils.formatFixedInput(cache.goldOzUsd, 2),
          lastSeenOz = cache.goldOzUsd,
        ),
      )
    }
    if (MarketTimeUtils.parsePositive(next.silver.ozInput) == null && cache.silverOzUsd != null) {
      next = next.copy(
        silver = next.silver.copy(
          ozInput = MarketTimeUtils.formatFixedInput(cache.silverOzUsd, silverOzDecimals(cache.silverOzUsd)),
          lastSeenOz = cache.silverOzUsd,
        ),
      )
    }
    if (next.fxApiRate.isBlank() && cache.usdToIqdApi != null) {
      val fxStr = MarketTimeUtils.formatCleanDecimal(cache.usdToIqdApi, 2)
      next = next.copy(
        fxApiRate = fxStr,
        fxInput = if (next.fxAuto && next.fxSource == FxSource.FX_API) fxStr else next.fxInput,
      )
    }
    if (next.lastSyncTime.isBlank() && cache.fetchedAtFormatted.isNotBlank()) {
      next = next.copy(lastSyncTime = cache.fetchedAtFormatted)
    }
    return next
  }

  private fun observeTradingViewTicks() {
    viewModelScope.launch {
      repository.tvLiveTicks.collect { tick ->
        val s = _uiState.value.appState
        if (!s.autoSync && !(tick.isFxUsdIqd && s.fxAuto && s.fxSource == FxSource.FX_API)) {
          return@collect
        }

        lastTvTickReceivedAtMs = System.currentTimeMillis()
        when {
          tick.metal == MetalType.GOLD -> {
            val existing = pendingGoldTick.get()
            if (existing == null || tick.isPrimaryOanda || !existing.isPrimaryOanda) {
              pendingGoldTick.set(tick)
            }
          }
          tick.metal == MetalType.SILVER -> {
            val existing = pendingSilverTick.get()
            if (existing == null || tick.isPrimaryOanda || !existing.isPrimaryOanda) {
              pendingSilverTick.set(tick)
            }
          }
          tick.isFxUsdIqd -> pendingFxTick.set(tick)
        }

        if (tickFlushJob?.isActive != true) {
          tickFlushJob = viewModelScope.launch {
            delay(85L) // Coalesce burst ticks cleanly at ~12Hz max UI commit rate for silky 60fps UI
            flushPendingTradingViewTicks()
          }
        }
      }
    }
  }

  private fun observeTradingViewSeries() {
    viewModelScope.launch {
      repository.tvSeriesUpdates.collect { update: TradingViewSeriesUpdate ->
        if (update.bars.isEmpty()) return@collect
        val targetMetal = when {
          update.tvSymbol.contains("XAU") -> MetalType.GOLD
          update.tvSymbol.contains("XAG") -> MetalType.SILVER
          else -> return@collect
        }
        val activeTf = _uiState.value.appState.chartTimeframe
        if (update.wsResolution != activeTf.tvWsResolution) return@collect

        _uiState.update { prev ->
          val curHistory = if (targetMetal == MetalType.GOLD) prev.goldOhlcHistory else prev.silverOhlcHistory
          val mergedHistory = if (update.isSnapshot || curHistory.isEmpty()) {
            update.bars.takeLast(48)
          } else {
            val map = LinkedHashMap<Long, OhlcBar>(curHistory.size + update.bars.size)
            curHistory.forEach { map[it.timestampMs] = it }
            update.bars.forEach { map[it.timestampMs] = it }
            map.values.sortedBy { it.timestampMs }.takeLast(48)
          }
          val spot = MarketTimeUtils.parsePositive(
            if (targetMetal == MetalType.GOLD) prev.appState.gold.ozInput else prev.appState.silver.ozInput,
          )
          val syncedSeries = if (spot != null) GoldSilverMath.updateOhlcSeriesWithLivePrice(mergedHistory, spot) else mergedHistory
          val latestBar = syncedSeries.lastOrNull() ?: return@update prev

          if (targetMetal == MetalType.GOLD) {
            prev.copy(
              goldOhlcBar = latestBar,
              goldOhlcHistory = syncedSeries,
              goldOhlcSource = update.source,
            )
          } else {
            prev.copy(
              silverOhlcBar = latestBar,
              silverOhlcHistory = syncedSeries,
              silverOhlcSource = update.source,
            )
          }
        }
      }
    }
  }

  private fun flushPendingTradingViewTicks() {
    val gTick = pendingGoldTick.getAndSet(null)
    val sTick = pendingSilverTick.getAndSet(null)
    val fxTick = pendingFxTick.getAndSet(null)
    if (gTick == null && sTick == null && fxTick == null) return

    val nowMs = System.currentTimeMillis()
    val formattedTime = MarketTimeUtils.formatIraqTimestamp(nowMs)
    consecutiveQuoteFailures = 0

    var goldDir = 0
    var silverDir = 0
    var snapshotForDisk: CachedMarketSnapshot? = null

    _uiState.update { prev ->
      var nextState = prev.appState
      var nextCache = prev.cachedSnapshot
      var anyAccepted = false
      var nextGoldOhlc = prev.goldOhlcBar
      var nextSilverOhlc = prev.silverOhlcBar
      var nextGoldHistory = prev.goldOhlcHistory
      var nextSilverHistory = prev.silverOhlcHistory
      var nextGoldOhlcSource = prev.goldOhlcSource
      var nextSilverOhlcSource = prev.silverOhlcSource

      if (gTick != null && nextState.autoSync && acceptGoldQuote(nextState.gold, gTick.priceUsd)) {
        anyAccepted = true
        hasLiveGoldBaseline = true
        var updatedGold = GoldSilverMath.recordLiveQuote(
          ms = nextState.gold,
          price = gTick.priceUsd,
          bidUsd = gTick.bidUsd,
          askUsd = gTick.askUsd,
        )
        val gStr = MarketTimeUtils.formatFixedInput(gTick.priceUsd, 2)
        val prevG = lastGoldPrice
        if (prevG != null && gTick.priceUsd != prevG) {
          goldDir = if (gTick.priceUsd > prevG) 1 else -1
        }
        lastGoldPrice = gTick.priceUsd
        updatedGold = updatedGold.copy(ozInput = gStr)
        nextState = nextState.copy(gold = updatedGold)
        nextCache = nextCache.copy(
          goldOzUsd = gTick.priceUsd,
          goldSource = "TradingView (${gTick.tvSymbol})",
        )
        if (nextGoldOhlc == null && nextState.chartTimeframe == ChartTimeframe.D1 && gTick.openUsd != null && gTick.highUsd != null && gTick.lowUsd != null) {
          nextGoldOhlc = OhlcBar(
            openUsd = gTick.openUsd,
            highUsd = kotlin.math.max(gTick.highUsd, gTick.priceUsd),
            lowUsd = kotlin.math.min(gTick.lowUsd, gTick.priceUsd),
            closeUsd = gTick.priceUsd,
            timestampMs = nowMs,
          )
          if (nextGoldOhlcSource.isBlank()) nextGoldOhlcSource = "TradingView (${gTick.tvSymbol})"
        } else {
          nextGoldOhlc = GoldSilverMath.updateOhlcWithLivePrice(nextGoldOhlc, gTick.priceUsd)
        }
        nextGoldHistory = GoldSilverMath.updateOhlcSeriesWithLivePrice(nextGoldHistory, gTick.priceUsd)
      }

      if (sTick != null && nextState.autoSync && acceptSilverQuote(nextState.silver, sTick.priceUsd)) {
        anyAccepted = true
        hasLiveSilverBaseline = true
        var updatedSilver = GoldSilverMath.recordLiveQuote(
          ms = nextState.silver,
          price = sTick.priceUsd,
          bidUsd = sTick.bidUsd,
          askUsd = sTick.askUsd,
        )
        val sStr = MarketTimeUtils.formatFixedInput(sTick.priceUsd, silverOzDecimals(sTick.priceUsd))
        val prevS = lastSilverPrice
        if (prevS != null && sTick.priceUsd != prevS) {
          silverDir = if (sTick.priceUsd > prevS) 1 else -1
        }
        lastSilverPrice = sTick.priceUsd
        updatedSilver = updatedSilver.copy(ozInput = sStr)
        nextState = nextState.copy(silver = updatedSilver)
        nextCache = nextCache.copy(
          silverOzUsd = sTick.priceUsd,
          silverSource = "TradingView (${sTick.tvSymbol})",
        )
        if (nextSilverOhlc == null && nextState.chartTimeframe == ChartTimeframe.D1 && sTick.openUsd != null && sTick.highUsd != null && sTick.lowUsd != null) {
          nextSilverOhlc = OhlcBar(
            openUsd = sTick.openUsd,
            highUsd = kotlin.math.max(sTick.highUsd, sTick.priceUsd),
            lowUsd = kotlin.math.min(sTick.lowUsd, sTick.priceUsd),
            closeUsd = sTick.priceUsd,
            timestampMs = nowMs,
          )
          if (nextSilverOhlcSource.isBlank()) nextSilverOhlcSource = "TradingView (${sTick.tvSymbol})"
        } else {
          nextSilverOhlc = GoldSilverMath.updateOhlcWithLivePrice(nextSilverOhlc, sTick.priceUsd)
        }
        nextSilverHistory = GoldSilverMath.updateOhlcSeriesWithLivePrice(nextSilverHistory, sTick.priceUsd)
      }

      if (fxTick != null && nextState.fxAuto && nextState.fxSource == FxSource.FX_API && fxTick.priceUsd > 100.0) {
        anyAccepted = true
        val fxStr = MarketTimeUtils.formatCleanDecimal(fxTick.priceUsd, 2)
        nextState = nextState.copy(fxApiRate = fxStr, fxInput = fxStr)
        nextCache = nextCache.copy(usdToIqdApi = fxTick.priceUsd)
      }

      if (!anyAccepted) return@update prev

      nextCache = nextCache.copy(
        fetchedAtMillis = nowMs,
        fetchedAtFormatted = formattedTime,
      )
      nextState = nextState.copy(lastSyncTime = formattedTime)
      snapshotForDisk = nextCache

      val sess = MarketTimeUtils.getMarketSessionInfo(nowMs)
      val statusTxt = if (sess.isOpen) {
        "بث TradingView لحظي مباشر ⚡"
      } else {
        "TradingView متصل (السوق مغلق — أسعار الإغلاق)"
      }

      prev.copy(
        appState = nextState,
        cachedSnapshot = nextCache,
        cacheAgeText = "الآن",
        isFetchingNow = false,
        isOnline = true,
        isRealtimeStreamActive = true,
        activeFeedLabel = "TradingView مباشر ⚡",
        connectionMode = ConnectionMode.ONLINE,
        statusMessage = statusTxt,
        sessionInfo = sess,
        pricePulse = if (goldDir != 0 || silverDir != 0) PricePulse(goldDir, silverDir) else prev.pricePulse,
        goldOhlcBar = nextGoldOhlc,
        silverOhlcBar = nextSilverOhlc,
        goldOhlcHistory = nextGoldHistory,
        silverOhlcHistory = nextSilverHistory,
        goldOhlcSource = nextGoldOhlcSource,
        silverOhlcSource = nextSilverOhlcSource,
      )
    }

    if (goldDir != 0 || silverDir != 0) {
      pulseResetJob?.cancel()
      pulseResetJob = viewModelScope.launch {
        delay(450L)
        _uiState.update { it.copy(pricePulse = PricePulse()) }
      }
    }

    snapshotForDisk?.let { snap ->
      if (nowMs - lastDiskCacheFlushMs >= 4_000L) {
        lastDiskCacheFlushMs = nowMs
        viewModelScope.launch { repository.saveCachedSnapshot(snap) }
        schedulePersist(immediate = false)
      }
    }
  }

  private fun startClockTicker() {
    viewModelScope.launch {
      while (true) {
        _uiState.update { current ->
          val nowMs = System.currentTimeMillis()
          val fetchedAt = current.cachedSnapshot.fetchedAtMillis
          val nextSess = MarketTimeUtils.getMarketSessionInfo(nowMs)
          val nextAge = if (fetchedAt > 0L) MarketTimeUtils.formatRelativeAgeArabic(fetchedAt, nowMs) else ""
          val streamAlive = repository.isTvStreamConnected.value && (nowMs - lastTvTickReceivedAtMs) < 12_000L
          if (nextSess == current.sessionInfo && nextAge == current.cacheAgeText && streamAlive == current.isRealtimeStreamActive) {
            current
          } else {
            current.copy(
              sessionInfo = nextSess,
              cacheAgeText = nextAge,
              isRealtimeStreamActive = streamAlive,
            )
          }
        }
        delay(1000L)
      }
    }
  }

  private fun observeConnectivity() {
    viewModelScope.launch {
      var wasOnline = _uiState.value.isOnline
      repository.observeNetworkAvailability().collect { online ->
        _uiState.update { current ->
          val cache = current.cachedSnapshot
          val msg = when {
            !online && cache.hasAnyPrice ->
              "انقطع الإنترنت — عرض آخر أسعار مخزّنة (${cache.fetchedAtFormatted})"
            !online ->
              "انقطع الإنترنت — يعمل بآخر سعر محفوظ"
            !current.appState.autoSync ->
              "التحديث التلقائي متوقف (وضع يدوي / أوفلاين)"
            else -> current.statusMessage
          }
          val mode = when {
            !online -> ConnectionMode.OFFLINE
            !current.appState.autoSync -> ConnectionMode.MANUAL_PAUSED
            else -> current.connectionMode
          }
          current.copy(
            isOnline = online,
            isRealtimeStreamActive = online && repository.isTvStreamConnected.value,
            connectionMode = mode,
            statusMessage = msg,
          )
        }
        if (online && !wasOnline) {
          val s = _uiState.value.appState
          if (s.autoSync) {
            repository.reconnectTvRealtimeStream()
          }
          if (s.autoSync || (s.fxAuto && s.fxSource == FxSource.FX_API)) {
            fetchLivePrices(force = true)
          }
          fetchOhlcForActive(force = true)
        } else if (!online) {
          repository.stopTvRealtimeStream()
        }
        wasOnline = online
      }
    }
  }

  private fun restartPollingLoop() {
    pollJob?.cancel()
    pollJob = viewModelScope.launch {
      while (true) {
        val pollSec = _uiState.value.appState.pollSec
        val delayMs = when (pollSec) {
          1 -> 1000L
          2 -> 2000L
          else -> 5000L
        }
        delay(delayMs)
        val s = _uiState.value.appState
        val shouldPoll = s.autoSync || (s.fxAuto && s.fxSource == FxSource.FX_API)
        if (shouldPoll && repository.isCurrentlyOnline()) {
          val nowMs = System.currentTimeMillis()
          val streamActiveAndFresh = repository.isTvStreamConnected.value &&
            (nowMs - lastTvTickReceivedAtMs) < 4_000L &&
            (!s.fxAuto || s.fxSource != FxSource.FX_API || (nowMs - lastFxApiFetchMs) < 25_000L)

          if (!streamActiveAndFresh) {
            if (s.autoSync && !repository.isTvStreamConnected.value) {
              repository.startTvRealtimeStream()
            }
            fetchLivePrices(force = false)
          }

          val ohlcIntervalMs = when (s.chartTimeframe) {
            ChartTimeframe.M1, ChartTimeframe.M5, ChartTimeframe.M15 -> 10_000L
            else -> 25_000L
          }
          if (nowMs - lastOhlcFetchMs >= ohlcIntervalMs) {
            fetchOhlcForActive(force = false)
          }
        }
      }
    }
  }

  fun fetchOhlcForActive(force: Boolean = false) {
    if (!repository.isCurrentlyOnline()) return
    if (force) {
      ohlcFetchJob?.cancel()
    } else if (ohlcFetchJob?.isActive == true) {
      return
    }
    ohlcFetchJob = viewModelScope.launch {
      val s = _uiState.value.appState
      val activeMetal = s.activeMetal
      val otherMetal = if (activeMetal == MetalType.GOLD) MetalType.SILVER else MetalType.GOLD
      val tf = s.chartTimeframe
      lastOhlcFetchMs = System.currentTimeMillis()
      _uiState.update { it.copy(isFetchingOhlc = true) }
      try {
        coroutineScope {
          val activeDeferred = async { repository.fetchOhlcSeries(activeMetal.symbol, tf) }
          val otherDeferred = async { repository.fetchOhlcSeries(otherMetal.symbol, tf) }

          val activeRes = activeDeferred.await()
          if (activeRes != null) {
            val (rawSeries, source) = activeRes
            _uiState.update { cur ->
              val spot = MarketTimeUtils.parsePositive(
                if (activeMetal == MetalType.GOLD) cur.appState.gold.ozInput else cur.appState.silver.ozInput,
              )
              val syncedSeries = if (spot != null) GoldSilverMath.updateOhlcSeriesWithLivePrice(rawSeries, spot) else rawSeries
              val latestBar = syncedSeries.lastOrNull()
              if (activeMetal == MetalType.GOLD) {
                cur.copy(goldOhlcBar = latestBar, goldOhlcHistory = syncedSeries, goldOhlcSource = source, isFetchingOhlc = false)
              } else {
                cur.copy(silverOhlcBar = latestBar, silverOhlcHistory = syncedSeries, silverOhlcSource = source, isFetchingOhlc = false)
              }
            }
          } else {
            _uiState.update { it.copy(isFetchingOhlc = false) }
          }

          val otherRes = otherDeferred.await()
          if (otherRes != null) {
            val (rawSeries, source) = otherRes
            _uiState.update { cur ->
              val spot = MarketTimeUtils.parsePositive(
                if (otherMetal == MetalType.GOLD) cur.appState.gold.ozInput else cur.appState.silver.ozInput,
              )
              val syncedSeries = if (spot != null) GoldSilverMath.updateOhlcSeriesWithLivePrice(rawSeries, spot) else rawSeries
              val latestBar = syncedSeries.lastOrNull()
              if (otherMetal == MetalType.GOLD) {
                cur.copy(goldOhlcBar = latestBar, goldOhlcHistory = syncedSeries, goldOhlcSource = source)
              } else {
                cur.copy(silverOhlcBar = latestBar, silverOhlcHistory = syncedSeries, silverOhlcSource = source)
              }
            }
          }
        }
      } finally {
        _uiState.update { it.copy(isFetchingOhlc = false) }
      }
    }
  }

  fun fetchLivePrices(force: Boolean = false) {
    if (!force && liveFetchJob?.isActive == true) return
    if (force && isForcedFetchRunning && liveFetchJob?.isActive == true) return
    if (force) {
      liveFetchJob?.cancel()
    }
    isForcedFetchRunning = force
    liveFetchJob = viewModelScope.launch {
      try {
        runFetchLivePrices(force = force)
      } finally {
        if (force) isForcedFetchRunning = false
      }
    }
  }

  private suspend fun runFetchLivePrices(force: Boolean = false) {
    val current = _uiState.value
    val s = current.appState
    val needMetals = s.autoSync
    val needFxApi = s.fxAuto && s.fxSource == FxSource.FX_API

    if (!force && !needMetals && !needFxApi) {
      _uiState.update {
        it.copy(
          connectionMode = ConnectionMode.MANUAL_PAUSED,
          isRealtimeStreamActive = false,
          statusMessage = "التحديث التلقائي متوقف (وضع يدوي / أوفلاين)",
        )
      }
      return
    }

    if (!repository.isCurrentlyOnline()) {
      val cache = current.cachedSnapshot
      _uiState.update {
        it.copy(
          isOnline = false,
          isRealtimeStreamActive = false,
          connectionMode = ConnectionMode.OFFLINE,
          statusMessage = if (cache.hasAnyPrice) {
            "غير متصل — عرض آخر أسعار مخزّنة (${cache.fetchedAtFormatted})"
          } else {
            "وضع بدون إنترنت — أدخل السعر يدوياً أو اتصل بالشبكة"
          },
        )
      }
      return
    }

    coroutineScope {
      _uiState.update {
        it.copy(
          isFetchingNow = true,
          isOnline = true,
          connectionMode = if (force || s.lastSyncTime.isBlank()) ConnectionMode.LOADING else it.connectionMode,
          statusMessage = if (force || s.lastSyncTime.isBlank()) "جارٍ تحديث أسعار البورصة من TradingView..." else it.statusMessage,
        )
      }

      try {
        val nowMs = System.currentTimeMillis()
        val fxCooldown = if (s.fxApiRate.isBlank()) 4_000L else 25_000L
        val fetchFxNow = needFxApi && (force || nowMs - lastFxApiFetchMs >= fxCooldown)

        val bundle = repository.fetchFastMarketBundle(fetchFxApi = fetchFxNow)
        val qGold = bundle.gold
        val qSilver = bundle.silver
        val fxApiVal = bundle.usdToIqdApi

        if (qGold == null && qSilver == null && fxApiVal == null) {
          consecutiveQuoteFailures++
          val shouldSurfaceOffline = force || consecutiveQuoteFailures >= 3 || s.lastSyncTime.isBlank()
          if (shouldSurfaceOffline) {
            val cache = _uiState.value.cachedSnapshot
            _uiState.update {
              it.copy(
                isFetchingNow = false,
                connectionMode = ConnectionMode.OFFLINE,
                statusMessage = if (cache.hasAnyPrice) {
                  "تعذر الوصول للبورصة — عرض آخر أسعار مخزّنة (${cache.fetchedAtFormatted})"
                } else {
                  "تعذر الاتصال بالبورصة — يعمل بآخر سعر محفوظ"
                },
              )
            }
          } else {
            _uiState.update { it.copy(isFetchingNow = false) }
          }
          return@coroutineScope
        }
        consecutiveQuoteFailures = 0

        var goldDir = 0
        var silverDir = 0
        val formattedTime = MarketTimeUtils.formatIraqTimestamp(nowMs)
        var updatedSnapshotToSave: CachedMarketSnapshot? = null

        _uiState.update { prev ->
          var nextState = prev.appState
          var nextCache = prev.cachedSnapshot
          var anyAcceptedUpdate = false

          val qGoldAccepted = qGold?.takeIf { acceptGoldQuote(nextState.gold, it.priceUsd, force) }
          if (qGoldAccepted != null) {
            anyAcceptedUpdate = true
            hasLiveGoldBaseline = true
            var updatedGold = GoldSilverMath.recordLiveQuote(
              ms = nextState.gold,
              price = qGoldAccepted.priceUsd,
              bidUsd = qGoldAccepted.bidUsd,
              askUsd = qGoldAccepted.askUsd,
            )
            if (nextState.autoSync) {
              val gStr = MarketTimeUtils.formatFixedInput(qGoldAccepted.priceUsd, 2)
              val prevG = lastGoldPrice
              if (prevG != null && qGoldAccepted.priceUsd != prevG) {
                goldDir = if (qGoldAccepted.priceUsd > prevG) 1 else -1
              }
              lastGoldPrice = qGoldAccepted.priceUsd
              updatedGold = updatedGold.copy(ozInput = gStr)
            }
            nextState = nextState.copy(gold = updatedGold)
            nextCache = nextCache.copy(
              goldOzUsd = qGoldAccepted.priceUsd,
              goldSource = qGoldAccepted.source,
            )
          }

          val qSilverAccepted = qSilver?.takeIf { acceptSilverQuote(nextState.silver, it.priceUsd, force) }
          if (qSilverAccepted != null) {
            anyAcceptedUpdate = true
            hasLiveSilverBaseline = true
            var updatedSilver = GoldSilverMath.recordLiveQuote(
              ms = nextState.silver,
              price = qSilverAccepted.priceUsd,
              bidUsd = qSilverAccepted.bidUsd,
              askUsd = qSilverAccepted.askUsd,
            )
            if (nextState.autoSync) {
              val sStr = MarketTimeUtils.formatFixedInput(qSilverAccepted.priceUsd, silverOzDecimals(qSilverAccepted.priceUsd))
              val prevS = lastSilverPrice
              if (prevS != null && qSilverAccepted.priceUsd != prevS) {
                silverDir = if (qSilverAccepted.priceUsd > prevS) 1 else -1
              }
              lastSilverPrice = qSilverAccepted.priceUsd
              updatedSilver = updatedSilver.copy(ozInput = sStr)
            }
            nextState = nextState.copy(silver = updatedSilver)
            nextCache = nextCache.copy(
              silverOzUsd = qSilverAccepted.priceUsd,
              silverSource = qSilverAccepted.source,
            )
          }

          if (fetchFxNow && fxApiVal != null) {
            anyAcceptedUpdate = true
            lastFxApiFetchMs = nowMs
            val fxStr = MarketTimeUtils.formatCleanDecimal(fxApiVal, 2)
            nextState = nextState.copy(
              fxApiRate = fxStr,
              fxInput = if (nextState.fxSource == FxSource.FX_API && nextState.fxAuto) fxStr else nextState.fxInput,
            )
            nextCache = nextCache.copy(usdToIqdApi = fxApiVal)
          }

          if (anyAcceptedUpdate) {
            nextCache = nextCache.copy(
              fetchedAtMillis = nowMs,
              fetchedAtFormatted = formattedTime,
            )
            nextState = nextState.copy(lastSyncTime = formattedTime)
            updatedSnapshotToSave = nextCache
          }

          val sess = MarketTimeUtils.getMarketSessionInfo(nowMs)
          val nextMode = if (nextState.autoSync) ConnectionMode.ONLINE else ConnectionMode.MANUAL_PAUSED
          val pollLabel = when (nextState.pollSec) {
            1 -> "ثانية"
            2 -> "ثانيتين"
            else -> "${nextState.pollSec} ثوانٍ"
          }
          val isTvSource = (nextState.activeMetal == MetalType.GOLD && qGold?.source?.contains("TradingView") == true) ||
            (nextState.activeMetal == MetalType.SILVER && qSilver?.source?.contains("TradingView") == true)
          val streamConnected = repository.isTvStreamConnected.value
          val statusSuffix = when {
            !nextState.autoSync -> "التحديث التلقائي متوقف (وضع يدوي / أوفلاين)"
            sess.isOpen && streamConnected -> "بث TradingView لحظي مباشر ⚡"
            sess.isOpen && isTvSource -> "متصل بـ TradingView — تحديث كل $pollLabel"
            sess.isOpen -> "متصل — تحديث فوري كل $pollLabel"
            else -> "متصل (السوق مغلق — أسعار الإغلاق)"
          }

          val baseGoldBar = prev.goldOhlcBar ?: if (nextState.chartTimeframe == ChartTimeframe.D1) bundle.goldOhlc else null
          val baseSilverBar = prev.silverOhlcBar ?: if (nextState.chartTimeframe == ChartTimeframe.D1) bundle.silverOhlc else null

          val nextGoldOhlc = if (qGoldAccepted != null) {
            GoldSilverMath.updateOhlcWithLivePrice(baseGoldBar, qGoldAccepted.priceUsd)
          } else baseGoldBar

          val nextSilverOhlc = if (qSilverAccepted != null) {
            GoldSilverMath.updateOhlcWithLivePrice(baseSilverBar, qSilverAccepted.priceUsd)
          } else baseSilverBar

          val nextGoldHistory = if (qGoldAccepted != null) {
            GoldSilverMath.updateOhlcSeriesWithLivePrice(prev.goldOhlcHistory, qGoldAccepted.priceUsd)
          } else prev.goldOhlcHistory

          val nextSilverHistory = if (qSilverAccepted != null) {
            GoldSilverMath.updateOhlcSeriesWithLivePrice(prev.silverOhlcHistory, qSilverAccepted.priceUsd)
          } else prev.silverOhlcHistory

          prev.copy(
            appState = nextState,
            cachedSnapshot = nextCache,
            cacheAgeText = if (nextCache.fetchedAtMillis > 0L) MarketTimeUtils.formatRelativeAgeArabic(nextCache.fetchedAtMillis, nowMs) else "",
            isFetchingNow = false,
            isOnline = true,
            isRealtimeStreamActive = streamConnected,
            activeFeedLabel = if (isTvSource || streamConnected) "TradingView ⚡" else (qGold?.source ?: qSilver?.source ?: ""),
            connectionMode = nextMode,
            statusMessage = statusSuffix,
            sessionInfo = sess,
            pricePulse = PricePulse(goldDirection = goldDir, silverDirection = silverDir),
            goldOhlcBar = nextGoldOhlc,
            silverOhlcBar = nextSilverOhlc,
            goldOhlcHistory = nextGoldHistory,
            silverOhlcHistory = nextSilverHistory,
            goldOhlcSource = prev.goldOhlcSource.ifBlank { if (bundle.goldOhlc != null) "TradingView (OANDA:XAUUSD)" else "" },
            silverOhlcSource = prev.silverOhlcSource.ifBlank { if (bundle.silverOhlc != null) "TradingView (OANDA:XAGUSD)" else "" },
          )
        }

        updatedSnapshotToSave?.let { snap ->
          if (force || nowMs - lastDiskCacheFlushMs >= 4_000L) {
            lastDiskCacheFlushMs = nowMs
            viewModelScope.launch { repository.saveCachedSnapshot(snap) }
          }
        }

        if (goldDir != 0 || silverDir != 0) {
          pulseResetJob?.cancel()
          pulseResetJob = viewModelScope.launch {
            delay(450L)
            _uiState.update { it.copy(pricePulse = PricePulse()) }
          }
        }
        schedulePersist(immediate = false)
      } finally {
        _uiState.update { it.copy(isFetchingNow = false) }
      }
    }
  }

  fun restoreCachedPrices(): Boolean {
    val cache = _uiState.value.cachedSnapshot
    if (!cache.hasAnyPrice) return false
    _uiState.update { current ->
      var nextApp = current.appState
      cache.goldOzUsd?.let { g ->
        nextApp = nextApp.copy(
          gold = nextApp.gold.copy(ozInput = MarketTimeUtils.formatFixedInput(g, 2)),
        )
      }
      cache.silverOzUsd?.let { s ->
        nextApp = nextApp.copy(
          silver = nextApp.silver.copy(ozInput = MarketTimeUtils.formatFixedInput(s, silverOzDecimals(s))),
        )
      }
      cache.usdToIqdApi?.let { fx ->
        val fxStr = MarketTimeUtils.formatCleanDecimal(fx, 2)
        nextApp = nextApp.copy(
          fxApiRate = fxStr,
          fxInput = if (nextApp.fxAuto && nextApp.fxSource == FxSource.FX_API) fxStr else nextApp.fxInput,
        )
      }
      current.copy(
        appState = nextApp,
        statusMessage = if (current.isOnline) current.statusMessage else "تمت استعادة آخر أسعار مخزّنة (${cache.fetchedAtFormatted})",
      )
    }
    schedulePersist(immediate = true)
    return true
  }

  private fun schedulePersist(immediate: Boolean) {
    if (immediate) {
      persistJob?.cancel()
      viewModelScope.launch {
        persistMutex.withLock {
          repository.saveState(_uiState.value.appState)
        }
      }
    } else {
      if (persistJob?.isActive == true) return
      persistJob = viewModelScope.launch {
        delay(2_500L)
        persistMutex.withLock {
          repository.saveState(_uiState.value.appState)
        }
      }
    }
  }

  private fun updateActiveMetal(transform: (MetalState) -> MetalState) {
    _uiState.update { current ->
      val active = current.appState.activeMetal
      val nextApp = when (active) {
        MetalType.GOLD -> current.appState.copy(gold = transform(current.appState.gold))
        MetalType.SILVER -> current.appState.copy(silver = transform(current.appState.silver))
      }
      current.copy(appState = nextApp)
    }
    schedulePersist(immediate = false)
  }

  fun selectMetal(metal: MetalType) {
    if (_uiState.value.appState.activeMetal == metal) return
    _uiState.update { it.copy(appState = it.appState.copy(activeMetal = metal)) }
    schedulePersist(immediate = true)
    fetchOhlcForActive(force = true)
  }

  fun selectSubTab(subTab: MainSectionTab) {
    _uiState.update { current ->
      val s = current.appState
      if (s.subTabFor(s.activeMetal) == subTab) return@update current
      val nextApp = if (s.activeMetal == MetalType.GOLD) {
        s.copy(goldSubTab = subTab)
      } else {
        s.copy(silverSubTab = subTab)
      }
      current.copy(appState = nextApp)
    }
    schedulePersist(immediate = true)
  }

  fun selectMetalAndSubTab(metal: MetalType, subTab: MainSectionTab) {
    val changedMetal = _uiState.value.appState.activeMetal != metal
    _uiState.update { current ->
      val s = current.appState
      val nextApp = if (metal == MetalType.GOLD) {
        s.copy(activeMetal = MetalType.GOLD, goldSubTab = subTab)
      } else {
        s.copy(activeMetal = MetalType.SILVER, silverSubTab = subTab)
      }
      current.copy(appState = nextApp)
    }
    schedulePersist(immediate = true)
    if (changedMetal) fetchOhlcForActive(force = true)
  }

  fun setPollSec(sec: Int) {
    if (sec !in setOf(1, 2, 5)) return
    _uiState.update {
      it.copy(appState = it.appState.copy(pollSec = sec, autoSync = true))
    }
    schedulePersist(immediate = true)
    repository.startTvRealtimeStream()
    restartPollingLoop()
    fetchLivePrices(force = true)
  }

  fun toggleAutoSync() {
    val nextAuto = !_uiState.value.appState.autoSync
    if (nextAuto) {
      hasLiveGoldBaseline = false
      hasLiveSilverBaseline = false
    }
    _uiState.update { current ->
      var nextApp = current.appState.copy(autoSync = nextAuto)
      if (nextAuto) {
        current.cachedSnapshot.goldOzUsd?.let { g ->
          lastGoldPrice = g
          nextApp = nextApp.copy(
            gold = nextApp.gold.copy(
              ozInput = MarketTimeUtils.formatFixedInput(g, 2),
              lastSeenOz = g,
            ),
          )
        }
        current.cachedSnapshot.silverOzUsd?.let { s ->
          lastSilverPrice = s
          nextApp = nextApp.copy(
            silver = nextApp.silver.copy(
              ozInput = MarketTimeUtils.formatFixedInput(s, silverOzDecimals(s)),
              lastSeenOz = s,
            ),
          )
        }
      }
      current.copy(
        appState = nextApp,
        isRealtimeStreamActive = nextAuto && repository.isTvStreamConnected.value,
        connectionMode = if (!nextAuto) ConnectionMode.MANUAL_PAUSED else current.connectionMode,
        statusMessage = if (!nextAuto) "التحديث التلقائي متوقف (وضع يدوي / أوفلاين)" else current.statusMessage,
      )
    }
    schedulePersist(immediate = true)
    if (nextAuto) {
      repository.startTvRealtimeStream()
      fetchLivePrices(force = true)
    } else {
      repository.stopTvRealtimeStream()
    }
  }

  fun manualRefresh() {
    hasLiveGoldBaseline = false
    hasLiveSilverBaseline = false
    _uiState.update { current ->
      var nextApp = current.appState.copy(autoSync = true)
      if (nextApp.fxSource != FxSource.MANUAL) {
        nextApp = nextApp.copy(fxAuto = true)
        nextApp.fxSource.presetRate?.let { preset ->
          nextApp = nextApp.copy(fxInput = preset)
        }
      }
      current.copy(appState = nextApp)
    }
    schedulePersist(immediate = true)
    repository.reconnectTvRealtimeStream()
    fetchLivePrices(force = true)
    fetchOhlcForActive(force = true)
  }

  fun setChartTimeframe(tf: ChartTimeframe) {
    if (_uiState.value.appState.chartTimeframe == tf) return
    _uiState.update {
      it.copy(
        appState = it.appState.copy(chartTimeframe = tf),
        goldOhlcBar = null,
        silverOhlcBar = null,
        goldOhlcHistory = emptyList(),
        silverOhlcHistory = emptyList(),
        goldOhlcSource = "",
        silverOhlcSource = "",
        isFetchingOhlc = repository.isCurrentlyOnline(),
      )
    }
    schedulePersist(immediate = true)
    fetchOhlcForActive(force = true)
  }

  fun onOzInputChange(value: String) {
    val clean = MarketTimeUtils.sanitizeDecimalInput(value)
    repository.stopTvRealtimeStream()
    _uiState.update { current ->
      val wasAuto = current.appState.autoSync
      val active = current.appState.activeMetal
      val nextApp = current.appState.copy(
        autoSync = false,
        gold = if (active == MetalType.GOLD) current.appState.gold.copy(ozInput = clean) else current.appState.gold,
        silver = if (active == MetalType.SILVER) current.appState.silver.copy(ozInput = clean) else current.appState.silver,
      )
      current.copy(
        appState = nextApp,
        isRealtimeStreamActive = false,
        connectionMode = if (wasAuto || current.isOnline) ConnectionMode.MANUAL_PAUSED else ConnectionMode.OFFLINE,
        statusMessage = if (wasAuto) "تعديل يدوي — التحديث التلقائي متوقف مؤقتاً" else current.statusMessage,
      )
    }
    schedulePersist(immediate = false)
  }

  fun onFxSourceChange(source: FxSource) {
    _uiState.update { current ->
      val s = current.appState
      val (nextAuto, nextFx) = when (source) {
        FxSource.MARKET -> true to (FxSource.MARKET.presetRate ?: s.fxInput)
        FxSource.OFFICIAL -> true to (FxSource.OFFICIAL.presetRate ?: s.fxInput)
        FxSource.FX_API -> true to (s.fxApiRate.ifBlank { s.fxInput })
        FxSource.MANUAL -> false to s.fxInput
      }
      current.copy(appState = s.copy(fxSource = source, fxAuto = nextAuto, fxInput = nextFx))
    }
    schedulePersist(immediate = true)
    if (source == FxSource.FX_API) {
      fetchLivePrices(force = true)
    }
  }

  fun toggleFxAuto() {
    _uiState.update { current ->
      val s = current.appState
      val nextAuto = !s.fxAuto
      if (nextAuto) {
        val nextSource = if (s.fxSource == FxSource.MANUAL) FxSource.MARKET else s.fxSource
        val nextFx = when (nextSource) {
          FxSource.MARKET -> FxSource.MARKET.presetRate ?: s.fxInput
          FxSource.OFFICIAL -> FxSource.OFFICIAL.presetRate ?: s.fxInput
          FxSource.FX_API -> s.fxApiRate.ifBlank { s.fxInput }
          FxSource.MANUAL -> s.fxInput
        }
        current.copy(appState = s.copy(fxAuto = true, fxSource = nextSource, fxInput = nextFx))
      } else {
        current.copy(appState = s.copy(fxAuto = false, fxSource = FxSource.MANUAL))
      }
    }
    schedulePersist(immediate = true)
    if (_uiState.value.appState.fxAuto && _uiState.value.appState.fxSource == FxSource.FX_API) {
      fetchLivePrices(force = true)
    }
  }

  fun onFxInputChange(value: String) {
    val clean = MarketTimeUtils.sanitizeDecimalInput(value)
    _uiState.update { current ->
      current.copy(
        appState = current.appState.copy(
          fxInput = clean,
          fxSource = FxSource.MANUAL,
          fxAuto = false,
        ),
      )
    }
    schedulePersist(immediate = false)
  }

  fun adjustFxBy(delta: Double) {
    _uiState.update { current ->
      val cur = MarketTimeUtils.parsePositive(current.appState.fxInput) ?: 1671.0
      val next = (cur + delta).coerceAtLeast(100.0)
      val formatted = MarketTimeUtils.formatCleanDecimal(next, 2)
      current.copy(
        appState = current.appState.copy(
          fxInput = formatted,
          fxSource = FxSource.MANUAL,
          fxAuto = false,
        ),
      )
    }
    schedulePersist(immediate = true)
  }

  fun applyQuickFxPreset(rate: String, source: FxSource) {
    _uiState.update { current ->
      current.copy(
        appState = current.appState.copy(
          fxInput = rate,
          fxSource = source,
          fxAuto = source != FxSource.MANUAL,
        ),
      )
    }
    schedulePersist(immediate = true)
  }

  fun onPieceGradeChange(gradeVal: String) {
    updateActiveMetal { it.copy(gradeVal = gradeVal) }
  }

  fun selectGradeFromTable(gradeVal: String) {
    updateActiveMetal { it.copy(gradeVal = gradeVal) }
  }

  fun onWeightInputChange(value: String) {
    val clean = MarketTimeUtils.sanitizeDecimalInput(value)
    updateActiveMetal { it.copy(wtInput = clean) }
  }

  fun onWeightUnitChange(unit: WeightUnit) {
    updateActiveMetal { it.copy(weightUnit = unit) }
  }

  fun applyWeightChip(chip: WeightChipSpec) {
    updateActiveMetal { it.copy(wtInput = chip.weight, weightUnit = chip.unit) }
  }

  fun onMakingFeeChange(value: String) {
    val clean = MarketTimeUtils.sanitizeDecimalInput(value)
    updateActiveMetal { it.copy(makingFeeInput = clean) }
  }

  fun onMakingTypeChange(type: MakingType) {
    updateActiveMetal { it.copy(makingType = type) }
  }

  fun onMakingCurrencyChange(currency: MakingCurrency) {
    updateActiveMetal { it.copy(makingCurrency = currency) }
  }

  fun onSpreadInputChange(value: String) {
    val clean = MarketTimeUtils.sanitizeDecimalInput(value)
    updateActiveMetal { it.copy(spreadInput = clean) }
  }

  fun onSpreadModeChange(mode: SpreadMode) {
    updateActiveMetal { it.copy(spreadMode = mode) }
  }

  fun onSpreadScopeChange(scope: MakingType) {
    updateActiveMetal { it.copy(spreadScope = scope) }
  }

  fun onSpreadCurrencyChange(currency: MakingCurrency) {
    updateActiveMetal { it.copy(spreadCurrency = currency) }
  }

  fun onBudgetInputChange(value: String) {
    val clean = MarketTimeUtils.sanitizeDecimalInput(value)
    updateActiveMetal { it.copy(budgetInput = clean) }
  }

  fun onBudgetCurrencyChange(currency: MakingCurrency) {
    updateActiveMetal { it.copy(budgetCurrency = currency) }
  }

  fun saveCurrentValuation(breakdown: PieceBreakdownUi): Boolean {
    if (breakdown.invoiceSummary.isBlank() || breakdown.totalUsdText == "—") return false
    val nowMs = System.currentTimeMillis()
    val active = _uiState.value.appState.activeMetal
    val newItem = SavedValuationItem(
      id = UUID.randomUUID().toString(),
      timestampMs = nowMs,
      timestampFormatted = MarketTimeUtils.formatIraqTimestamp(nowMs),
      metal = active,
      gradeLabel = breakdown.gradeLabelShort,
      weightSummary = breakdown.weightSummaryShort,
      totalUsdText = "$${breakdown.totalUsdText}",
      totalIqdText = breakdown.totalIqdText,
      fullSummary = breakdown.invoiceSummary,
    )
    _uiState.update { current ->
      val updatedList = (listOf(newItem) + current.appState.savedValuations).take(15)
      current.copy(appState = current.appState.copy(savedValuations = updatedList))
    }
    schedulePersist(immediate = true)
    return true
  }

  fun deleteSavedValuation(id: String) {
    _uiState.update { current ->
      current.copy(
        appState = current.appState.copy(
          savedValuations = current.appState.savedValuations.filterNot { it.id == id },
        ),
      )
    }
    schedulePersist(immediate = true)
  }

  fun clearSavedValuations() {
    _uiState.update { current ->
      current.copy(appState = current.appState.copy(savedValuations = emptyList()))
    }
    schedulePersist(immediate = true)
  }

  fun resetActivePiece() {
    updateActiveMetal { current ->
      val active = _uiState.value.appState.activeMetal
      MetalState(
        ozInput = current.ozInput,
        gradeVal = active.defaultGrade,
        lastSeenOz = current.lastSeenOz,
        marketBidUsd = current.marketBidUsd,
        marketAskUsd = current.marketAskUsd,
      )
    }
    schedulePersist(immediate = true)
  }

  fun onLifecycleResume() {
    if (!_uiState.value.isInitialized) return
    val onlineNow = repository.isCurrentlyOnline()
    _uiState.update { current ->
      val cache = current.cachedSnapshot
      current.copy(
        sessionInfo = MarketTimeUtils.getMarketSessionInfo(),
        isOnline = onlineNow,
        connectionMode = when {
          !onlineNow -> ConnectionMode.OFFLINE
          !current.appState.autoSync -> ConnectionMode.MANUAL_PAUSED
          else -> current.connectionMode
        },
        statusMessage = when {
          !onlineNow && cache.hasAnyPrice ->
            "غير متصل — عرض آخر أسعار مخزّنة (${cache.fetchedAtFormatted.ifBlank { current.appState.lastSyncTime }})"
          !onlineNow ->
            "وضع بدون إنترنت — أدخل السعر يدوياً أو اتصل بالشبكة"
          !current.appState.autoSync ->
            "التحديث التلقائي متوقف (وضع يدوي / أوفلاين)"
          else -> current.statusMessage
        },
      )
    }
    val s = _uiState.value.appState
    if (onlineNow) {
      if (s.autoSync) {
        repository.startTvRealtimeStream()
      }
      if (s.autoSync || (s.fxAuto && s.fxSource == FxSource.FX_API)) {
        fetchLivePrices(force = true)
      }
      fetchOhlcForActive(force = true)
    }
  }

  fun onLifecyclePause() {
    repository.stopTvRealtimeStream()
    if (_uiState.value.isInitialized) {
      schedulePersist(immediate = true)
      val snap = _uiState.value.cachedSnapshot
      if (snap.hasAnyPrice) {
        viewModelScope.launch { repository.saveCachedSnapshot(snap) }
      }
    }
  }

  override fun onCleared() {
    repository.stopTvRealtimeStream()
    super.onCleared()
  }
}
