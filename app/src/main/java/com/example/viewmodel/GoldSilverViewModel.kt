package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.MetalPriceRepository
import com.example.domain.GoldSilverMath
import com.example.domain.MarketTimeUtils
import com.example.model.CachedMarketSnapshot
import com.example.model.ChartBaseline
import com.example.model.ChartTimeframe
import com.example.model.ConnectionMode
import com.example.model.FxSource
import com.example.model.MakingCurrency
import com.example.model.MakingType
import com.example.model.MarketSessionInfo
import com.example.model.MetalState
import com.example.model.MetalType
import com.example.model.PersistedAppState
import com.example.model.PieceBreakdownUi
import com.example.model.PricePulse
import com.example.model.SavedValuationItem
import com.example.model.WeightChipSpec
import com.example.model.WeightUnit
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class CalculatorUiState(
  val appState: PersistedAppState = PersistedAppState(),
  val cachedSnapshot: CachedMarketSnapshot = CachedMarketSnapshot(),
  val cacheAgeText: String = "",
  val isFetchingNow: Boolean = false,
  val isFetchingChartHistory: Boolean = false,
  val isInitialized: Boolean = false,
  val isOnline: Boolean = true,
  val connectionMode: ConnectionMode = ConnectionMode.LOADING,
  val statusMessage: String = "جارٍ جلب أسعار البورصة...",
  val sessionInfo: MarketSessionInfo = MarketTimeUtils.getMarketSessionInfo(),
  val pricePulse: PricePulse = PricePulse(),
)

class GoldSilverViewModel(application: Application) : AndroidViewModel(application) {

  private val repository = MetalPriceRepository(application.applicationContext)

  private val _uiState = MutableStateFlow(CalculatorUiState())
  val uiState: StateFlow<CalculatorUiState> = _uiState.asStateFlow()

  private var isFetching = false
  private var isFetchingHistory = false
  private var lastFxApiFetchMs = 0L
  private var lastHistoryAttemptMs = 0L
  private var lastGoldPrice: Double? = null
  private var lastSilverPrice: Double? = null
  private var persistJob: Job? = null
  private var pollJob: Job? = null
  private var pulseResetJob: Job? = null

  init {
    viewModelScope.launch {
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
              "جارٍ جلب أسعار البورصة..."
          },
        )
      }

      startClockTicker()
      observeConnectivity()
      restartPollingLoop()
      if (onlineNow) {
        if (hydrated.autoSync || (hydrated.fxAuto && hydrated.fxSource == FxSource.FX_API)) {
          fetchLivePrices(force = true)
        }
        val staleHistory = hydrated.gold.weeklySeries.size < 6 ||
          hydrated.silver.weeklySeries.size < 6 ||
          hydrated.gold.intradaySeries.size < 6 ||
          hydrated.silver.intradaySeries.size < 6 ||
          (System.currentTimeMillis() - hydrated.gold.intradayHistorySyncedAtMs) > 300_000L
        fetchChartHistories(force = staleHistory)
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
          openOz = next.gold.openOz ?: cache.goldOpenUsd ?: cache.goldOzUsd,
          prevCloseOzInput = next.gold.prevCloseOzInput.ifBlank {
            cache.goldPrevCloseUsd?.let { MarketTimeUtils.formatFixedInput(it, 2) } ?: ""
          },
        ),
      )
    }
    if (MarketTimeUtils.parsePositive(next.silver.ozInput) == null && cache.silverOzUsd != null) {
      next = next.copy(
        silver = next.silver.copy(
          ozInput = MarketTimeUtils.formatFixedInput(cache.silverOzUsd, 2),
          openOz = next.silver.openOz ?: cache.silverOpenUsd ?: cache.silverOzUsd,
          prevCloseOzInput = next.silver.prevCloseOzInput.ifBlank {
            cache.silverPrevCloseUsd?.let { MarketTimeUtils.formatFixedInput(it, 2) } ?: ""
          },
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

  private fun startClockTicker() {
    viewModelScope.launch {
      while (true) {
        _uiState.update { current ->
          val nowMs = System.currentTimeMillis()
          val fetchedAt = current.cachedSnapshot.fetchedAtMillis
          current.copy(
            sessionInfo = MarketTimeUtils.getMarketSessionInfo(nowMs),
            cacheAgeText = if (fetchedAt > 0L) MarketTimeUtils.formatRelativeAgeArabic(fetchedAt, nowMs) else "",
          )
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
          current.copy(isOnline = online, connectionMode = mode, statusMessage = msg)
        }
        if (online && !wasOnline) {
          val s = _uiState.value.appState
          if (s.autoSync || (s.fxAuto && s.fxSource == FxSource.FX_API)) {
            fetchLivePrices(force = true)
          }
          fetchChartHistories(force = true)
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
        delay(if (pollSec == 1) 1000L else 5000L)
        val current = _uiState.value
        val s = current.appState
        val shouldPoll = s.autoSync || (s.fxAuto && s.fxSource == FxSource.FX_API)
        if (shouldPoll && repository.isCurrentlyOnline()) {
          fetchLivePrices(force = false)
          fetchChartHistories(force = false)
        }
      }
    }
  }

  fun fetchChartHistories(force: Boolean = false) {
    if (isFetchingHistory) return
    if (!repository.isCurrentlyOnline()) return
    val currentApp = _uiState.value.appState
    val nowCheck = System.currentTimeMillis()
    if (!force && (nowCheck - lastHistoryAttemptMs) < 30_000L) return

    val needIntraday = force ||
      currentApp.gold.intradaySeries.size < 6 ||
      currentApp.silver.intradaySeries.size < 6 ||
      (nowCheck - minOf(currentApp.gold.intradayHistorySyncedAtMs, currentApp.silver.intradayHistorySyncedAtMs)) >= 300_000L
    val needWeekly = force ||
      currentApp.gold.weeklySeries.size < 6 ||
      currentApp.silver.weeklySeries.size < 6 ||
      (nowCheck - minOf(currentApp.gold.weeklyHistorySyncedAtMs, currentApp.silver.weeklyHistorySyncedAtMs)) >= 600_000L

    if (!needIntraday && !needWeekly) return

    viewModelScope.launch {
      isFetchingHistory = true
      lastHistoryAttemptMs = nowCheck
      _uiState.update { it.copy(isFetchingChartHistory = true) }
      try {
        val goldWeeklyDef = if (needWeekly) async { repository.fetchWeeklyHistory("XAU") } else null
        val silverWeeklyDef = if (needWeekly) async { repository.fetchWeeklyHistory("XAG") } else null
        val goldIntraDef = if (needIntraday) async { repository.fetchIntradayHistory("XAU") } else null
        val silverIntraDef = if (needIntraday) async { repository.fetchIntradayHistory("XAG") } else null

        val goldWeekly = goldWeeklyDef?.await()
        val silverWeekly = silverWeeklyDef?.await()
        val goldIntra = goldIntraDef?.await()
        val silverIntra = silverIntraDef?.await()
        val nowMs = System.currentTimeMillis()

        if (goldWeekly != null || silverWeekly != null || goldIntra != null || silverIntra != null) {
          _uiState.update { prev ->
            var nextState = prev.appState
            val goldSpot = MarketTimeUtils.parsePositive(nextState.gold.ozInput) ?: prev.cachedSnapshot.goldOzUsd
            val silverSpot = MarketTimeUtils.parsePositive(nextState.silver.ozInput) ?: prev.cachedSnapshot.silverOzUsd

            var nextGold = nextState.gold
            if (goldWeekly != null) {
              nextGold = GoldSilverMath.mergeWeeklyHistory(nextGold, goldWeekly, goldSpot, nowMs)
            }
            if (goldIntra != null) {
              nextGold = GoldSilverMath.mergeIntradayHistory(nextGold, goldIntra, goldSpot, nowMs)
            }

            var nextSilver = nextState.silver
            if (silverWeekly != null) {
              nextSilver = GoldSilverMath.mergeWeeklyHistory(nextSilver, silverWeekly, silverSpot, nowMs)
            }
            if (silverIntra != null) {
              nextSilver = GoldSilverMath.mergeIntradayHistory(nextSilver, silverIntra, silverSpot, nowMs)
            }

            nextState = nextState.copy(gold = nextGold, silver = nextSilver)
            prev.copy(appState = nextState, isFetchingChartHistory = false)
          }
          schedulePersist(immediate = true)
        } else {
          _uiState.update { it.copy(isFetchingChartHistory = false) }
        }
      } finally {
        isFetchingHistory = false
        _uiState.update { it.copy(isFetchingChartHistory = false) }
      }
    }
  }

  fun fetchLivePrices(force: Boolean = false) {
    if (isFetching) return
    val current = _uiState.value
    val s = current.appState
    val needMetals = s.autoSync
    val needFxApi = s.fxAuto && s.fxSource == FxSource.FX_API

    if (!force && !needMetals && !needFxApi) {
      _uiState.update {
        it.copy(
          connectionMode = ConnectionMode.MANUAL_PAUSED,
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

    viewModelScope.launch {
      isFetching = true
      _uiState.update {
        it.copy(
          isFetchingNow = true,
          isOnline = true,
          connectionMode = if (force || s.lastSyncTime.isBlank()) ConnectionMode.LOADING else it.connectionMode,
          statusMessage = if (force || s.lastSyncTime.isBlank()) "جارٍ تحديث أسعار البورصة..." else it.statusMessage,
        )
      }

      try {
        val nowMs = System.currentTimeMillis()
        val fetchFxNow = needFxApi && (force || nowMs - lastFxApiFetchMs >= 30_000L)

        val goldDeferred = async { repository.fetchMetalQuote("XAU") }
        val silverDeferred = async { repository.fetchMetalQuote("XAG") }
        val fxDeferred = if (fetchFxNow) async { repository.fetchUsdToIqdRate() } else null

        val qGold = goldDeferred.await()
        val qSilver = silverDeferred.await()
        val fxApiVal = fxDeferred?.await()

        if (qGold == null && qSilver == null && fxApiVal == null) {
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
          return@launch
        }

        var goldDir = 0
        var silverDir = 0
        val formattedTime = MarketTimeUtils.formatIraqTimestamp(nowMs)
        var updatedSnapshotToSave: CachedMarketSnapshot? = null

        _uiState.update { prev ->
          var nextState = prev.appState
          var nextCache = prev.cachedSnapshot
          var anyAcceptedUpdate = false

          if (qGold != null && GoldSilverMath.isPriceSane(nextState.gold, qGold.priceUsd, nowMs)) {
            anyAcceptedUpdate = true
            var updatedGold = GoldSilverMath.recordPricePoint(
              ms = nextState.gold,
              price = qGold.priceUsd,
              apiPrevClose = qGold.prevCloseUsd,
              apiOpen = qGold.openUsd,
              nowMs = nowMs,
            )
            if (nextState.autoSync) {
              val gStr = MarketTimeUtils.formatFixedInput(qGold.priceUsd, 2)
              val prevG = lastGoldPrice
              if (prevG != null && qGold.priceUsd != prevG) {
                goldDir = if (qGold.priceUsd > prevG) 1 else -1
              }
              lastGoldPrice = qGold.priceUsd
              updatedGold = updatedGold.copy(ozInput = gStr)
            }
            nextState = nextState.copy(gold = updatedGold)
            nextCache = nextCache.copy(
              goldOzUsd = qGold.priceUsd,
              goldPrevCloseUsd = qGold.prevCloseUsd ?: nextCache.goldPrevCloseUsd,
              goldOpenUsd = qGold.openUsd ?: updatedGold.openOz ?: nextCache.goldOpenUsd,
              goldSource = qGold.source,
            )
          }

          if (qSilver != null && GoldSilverMath.isPriceSane(nextState.silver, qSilver.priceUsd, nowMs)) {
            anyAcceptedUpdate = true
            var updatedSilver = GoldSilverMath.recordPricePoint(
              ms = nextState.silver,
              price = qSilver.priceUsd,
              apiPrevClose = qSilver.prevCloseUsd,
              apiOpen = qSilver.openUsd,
              nowMs = nowMs,
            )
            if (nextState.autoSync) {
              val sStr = MarketTimeUtils.formatFixedInput(qSilver.priceUsd, 2)
              val prevS = lastSilverPrice
              if (prevS != null && qSilver.priceUsd != prevS) {
                silverDir = if (qSilver.priceUsd > prevS) 1 else -1
              }
              lastSilverPrice = qSilver.priceUsd
              updatedSilver = updatedSilver.copy(ozInput = sStr)
            }
            nextState = nextState.copy(silver = updatedSilver)
            nextCache = nextCache.copy(
              silverOzUsd = qSilver.priceUsd,
              silverPrevCloseUsd = qSilver.prevCloseUsd ?: nextCache.silverPrevCloseUsd,
              silverOpenUsd = qSilver.openUsd ?: updatedSilver.openOz ?: nextCache.silverOpenUsd,
              silverSource = qSilver.source,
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
          val statusSuffix = when {
            !nextState.autoSync -> "التحديث التلقائي متوقف (وضع يدوي / أوفلاين)"
            sess.isOpen -> "متصل — تحديث كل ${nextState.pollSec} ${if (nextState.pollSec == 1) "ثانية" else "ثوانٍ"}"
            else -> "متصل (السوق مغلق — أسعار الإغلاق)"
          }

          prev.copy(
            appState = nextState,
            cachedSnapshot = nextCache,
            cacheAgeText = if (nextCache.fetchedAtMillis > 0L) MarketTimeUtils.formatRelativeAgeArabic(nextCache.fetchedAtMillis, nowMs) else "",
            isFetchingNow = false,
            isOnline = true,
            connectionMode = nextMode,
            statusMessage = statusSuffix,
            sessionInfo = sess,
            pricePulse = PricePulse(goldDirection = goldDir, silverDirection = silverDir),
          )
        }

        updatedSnapshotToSave?.let { snap ->
          viewModelScope.launch { repository.saveCachedSnapshot(snap) }
        }

        if (goldDir != 0 || silverDir != 0) {
          pulseResetJob?.cancel()
          pulseResetJob = viewModelScope.launch {
            delay(600L)
            _uiState.update { it.copy(pricePulse = PricePulse()) }
          }
        }
        schedulePersist(immediate = false)
      } finally {
        isFetching = false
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
          silver = nextApp.silver.copy(ozInput = MarketTimeUtils.formatFixedInput(s, 2)),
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
      val snapshot = _uiState.value.appState
      viewModelScope.launch { repository.saveState(snapshot) }
    } else {
      if (persistJob?.isActive == true) return
      persistJob = viewModelScope.launch {
        delay(350L)
        repository.saveState(_uiState.value.appState)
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
  }

  fun setPollSec(sec: Int) {
    if (sec != 1 && sec != 5) return
    _uiState.update {
      it.copy(appState = it.appState.copy(pollSec = sec, autoSync = true))
    }
    schedulePersist(immediate = true)
    restartPollingLoop()
    fetchLivePrices(force = true)
  }

  fun toggleAutoSync() {
    val nextAuto = !_uiState.value.appState.autoSync
    _uiState.update {
      it.copy(
        appState = it.appState.copy(autoSync = nextAuto),
        connectionMode = if (!nextAuto) ConnectionMode.MANUAL_PAUSED else it.connectionMode,
        statusMessage = if (!nextAuto) "التحديث التلقائي متوقف (وضع يدوي / أوفلاين)" else it.statusMessage,
      )
    }
    schedulePersist(immediate = true)
    if (nextAuto) {
      fetchLivePrices(force = true)
    }
  }

  fun manualRefresh() {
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
    fetchLivePrices(force = true)
    fetchChartHistories(force = true)
  }

  fun setChartTimeframe(tf: ChartTimeframe) {
    _uiState.update { it.copy(appState = it.appState.copy(chartTimeframe = tf)) }
    schedulePersist(immediate = true)
    if (tf != ChartTimeframe.LIVE) {
      val s = _uiState.value.appState
      val activeMs = if (s.activeMetal == MetalType.GOLD) s.gold else s.silver
      val nowMs = System.currentTimeMillis()
      val stale = if (tf == ChartTimeframe.WEEK) {
        activeMs.weeklySeries.size < 6 || (nowMs - activeMs.weeklyHistorySyncedAtMs) > 300_000L
      } else {
        activeMs.intradaySeries.size < 6 || (nowMs - activeMs.intradayHistorySyncedAtMs) > 180_000L
      }
      if (stale) {
        fetchChartHistories(force = true)
      }
    }
  }

  fun setChartBaseline(base: ChartBaseline) {
    _uiState.update { it.copy(appState = it.appState.copy(chartBaseline = base)) }
    schedulePersist(immediate = true)
  }

  fun onOzInputChange(value: String) {
    val clean = MarketTimeUtils.sanitizeDecimalInput(value)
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
        connectionMode = if (wasAuto || current.isOnline) ConnectionMode.MANUAL_PAUSED else ConnectionMode.OFFLINE,
        statusMessage = if (wasAuto) "تعديل يدوي — التحديث التلقائي متوقف مؤقتاً" else current.statusMessage,
      )
    }
    schedulePersist(immediate = false)
  }

  fun onPrevCloseOzChange(value: String) {
    val clean = MarketTimeUtils.sanitizeDecimalInput(value)
    updateActiveMetal {
      it.copy(prevCloseOzInput = clean, prevCloseAuto = clean.trim().isEmpty())
    }
  }

  fun onCmpGradeChange(gradeVal: String) {
    updateActiveMetal { it.copy(cmpGradeVal = gradeVal) }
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
    updateActiveMetal { it.copy(gradeVal = gradeVal, cmpGradeVal = gradeVal) }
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

  fun onTaxInputChange(value: String) {
    val clean = MarketTimeUtils.sanitizeDecimalInput(value)
    updateActiveMetal { it.copy(taxInput = clean) }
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
        prevCloseOzInput = current.prevCloseOzInput,
        prevCloseAuto = current.prevCloseAuto,
        cmpGradeVal = current.cmpGradeVal,
        gradeVal = active.defaultGrade,
        dayKey = current.dayKey,
        openOz = current.openOz,
        highOz = current.highOz,
        lowOz = current.lowOz,
        lastSeenOz = current.lastSeenOz,
        series = current.series,
        weekKey = current.weekKey,
        weeklyOpenOz = current.weeklyOpenOz,
        weeklyPrevCloseOz = current.weeklyPrevCloseOz,
        weeklySeries = current.weeklySeries,
        weeklyHistorySource = current.weeklyHistorySource,
        weeklyHistorySyncedAtMs = current.weeklyHistorySyncedAtMs,
        intradaySeries = current.intradaySeries,
        intradayHistorySource = current.intradayHistorySource,
        intradayHistorySyncedAtMs = current.intradayHistorySyncedAtMs,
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
      if (s.autoSync || (s.fxAuto && s.fxSource == FxSource.FX_API)) {
        fetchLivePrices(force = true)
      }
      fetchChartHistories(force = false)
    }
  }

  fun onLifecyclePause() {
    if (_uiState.value.isInitialized) {
      schedulePersist(immediate = true)
    }
  }
}
