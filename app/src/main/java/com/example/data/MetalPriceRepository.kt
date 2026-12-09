package com.example.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.GoldSilverMath
import com.example.model.CachedMarketSnapshot
import com.example.model.ChartTimeframe
import com.example.model.FxSource
import com.example.model.MainSectionTab
import com.example.model.MakingCurrency
import com.example.model.MakingType
import com.example.model.MetalQuote
import com.example.model.MetalState
import com.example.model.MetalType
import com.example.model.OhlcBar
import com.example.model.PersistedAppState
import com.example.model.SavedValuationItem
import com.example.model.SpreadMode
import com.example.model.WeightUnit
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Dispatcher
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

data class FastMarketBundle(
  val gold: MetalQuote? = null,
  val silver: MetalQuote? = null,
  val goldOhlc: OhlcBar? = null,
  val silverOhlc: OhlcBar? = null,
  val usdToIqdApi: Double? = null,
)

private val Context.calcDataStore: DataStore<Preferences> by preferencesDataStore(name = "gold_silver_calc_v1")

class MetalPriceRepository(private val context: Context) {

  private val stateKey = stringPreferencesKey("persisted_state_json")
  private val priceCacheKey = stringPreferencesKey("price_cache_snapshot_json")
  private val cacheFile: File by lazy { File(context.cacheDir, "last_market_prices_cache.json") }

  private val cookieStore = ConcurrentHashMap<String, List<Cookie>>()
  private val inMemoryCookieJar = object : CookieJar {
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
      val host = url.host
      val now = System.currentTimeMillis()
      cookieStore.compute(host) { _, existing ->
        (existing.orEmpty().filter { old ->
          cookies.none { it.name == old.name }
        } + cookies).filter { it.expiresAt > now }
      }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
      val now = System.currentTimeMillis()
      val exact = cookieStore[url.host].orEmpty().filter { it.expiresAt > now }
      val yahooShared = if (url.host.endsWith("yahoo.com")) {
        cookieStore["fc.yahoo.com"].orEmpty().filter { it.expiresAt > now } +
          cookieStore["yahoo.com"].orEmpty().filter { it.expiresAt > now }
      } else emptyList()
      return (exact + yahooShared).distinctBy { it.name }
    }
  }

  private val sharedPool = ConnectionPool(16, 5, TimeUnit.MINUTES)
  private val fastDispatcher = Dispatcher().apply {
    maxRequests = 64
    maxRequestsPerHost = 16
  }

  private val httpClient: OkHttpClient = OkHttpClient.Builder()
    .dispatcher(fastDispatcher)
    .connectionPool(sharedPool)
    .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
    .cookieJar(inMemoryCookieJar)
    .retryOnConnectionFailure(true)
    .connectTimeout(3200, TimeUnit.MILLISECONDS)
    .readTimeout(4200, TimeUnit.MILLISECONDS)
    .writeTimeout(3200, TimeUnit.MILLISECONDS)
    .build()

  private val liveQuoteClient: OkHttpClient = httpClient.newBuilder()
    .connectTimeout(1100, TimeUnit.MILLISECONDS)
    .readTimeout(1200, TimeUnit.MILLISECONDS)
    .writeTimeout(1100, TimeUnit.MILLISECONDS)
    .callTimeout(1600, TimeUnit.MILLISECONDS)
    .build()

  private val wsClient: OkHttpClient = OkHttpClient.Builder()
    .dispatcher(fastDispatcher)
    .connectionPool(sharedPool)
    .pingInterval(15, TimeUnit.SECONDS)
    .connectTimeout(4000, TimeUnit.MILLISECONDS)
    .readTimeout(0, TimeUnit.MILLISECONDS)
    .writeTimeout(4000, TimeUnit.MILLISECONDS)
    .retryOnConnectionFailure(true)
    .build()

  private val tvClient = TradingViewRealtimeClient(
    httpClient = liveQuoteClient,
    wsClient = wsClient,
  )

  val isTvStreamConnected: StateFlow<Boolean> get() = tvClient.isConnected
  val tvLiveTicks: SharedFlow<TradingViewTick> get() = tvClient.liveTicks
  val tvSeriesUpdates: SharedFlow<TradingViewSeriesUpdate> get() = tvClient.seriesUpdates

  private val sourceFailureUntilMs = ConcurrentHashMap<String, Long>()
  @Volatile private var cachedYahooCrumb: String? = null
  @Volatile private var cachedYahooCrumbAtMs: Long = 0L

  fun startTvRealtimeStream() {
    if (isCurrentlyOnline()) {
      tvClient.start()
    }
  }

  fun stopTvRealtimeStream() {
    tvClient.stop()
  }

  fun reconnectTvRealtimeStream() {
    if (isCurrentlyOnline()) {
      tvClient.reconnectNow()
    }
  }

  fun isCurrentlyOnline(): Boolean {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
      (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) ||
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
  }

  fun observeNetworkAvailability(): Flow<Boolean> = callbackFlow {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    if (cm == null) {
      trySend(false)
      close()
      return@callbackFlow
    }

    trySend(isCurrentlyOnline())

    val callback = object : ConnectivityManager.NetworkCallback() {
      override fun onAvailable(network: Network) {
        trySend(true)
      }

      override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
        trySend(networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))
      }

      override fun onLost(network: Network) {
        trySend(isCurrentlyOnline())
      }
    }

    val request = NetworkRequest.Builder()
      .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
      .build()

    runCatching {
      cm.registerNetworkCallback(request, callback)
    }.onFailure {
      trySend(isCurrentlyOnline())
    }

    awaitClose {
      runCatching { cm.unregisterNetworkCallback(callback) }
    }
  }.distinctUntilChanged()

  private fun isSourceCoolingDown(key: String, nowMs: Long = System.currentTimeMillis()): Boolean {
    val until = sourceFailureUntilMs[key] ?: return false
    return nowMs < until
  }

  private fun markSourceFailed(key: String, cooldownMs: Long = 20_000L) {
    sourceFailureUntilMs[key] = System.currentTimeMillis() + cooldownMs
  }

  private fun clearSourceFailed(key: String) {
    sourceFailureUntilMs.remove(key)
  }

  suspend fun fetchFastMarketBundle(fetchFxApi: Boolean): FastMarketBundle = withContext(Dispatchers.IO) {
    val now = System.currentTimeMillis()
    val tvScannerKey = "tv:scanner"

    coroutineScope {
      val tvDeferred = if (!isSourceCoolingDown(tvScannerKey, now)) {
        async {
          val snap = tvClient.fetchScannerSnapshotSync()
          if (snap != null && (snap.gold != null || snap.silver != null)) {
            clearSourceFailed(tvScannerKey)
          } else {
            markSourceFailed(tvScannerKey, 4_000L)
          }
          snap
        }
      } else null

      val goldFallbackDeferred = async { fetchMetalQuoteDirect("XAU") }
      val silverFallbackDeferred = async { fetchMetalQuoteDirect("XAG") }
      val fxDeferred = if (fetchFxApi) async { fetchUsdToIqdRate() } else null

      val tvSnap = tvDeferred?.await()
      val fbGold = goldFallbackDeferred.await()
      val fbSilver = silverFallbackDeferred.await()
      val apiFx = fxDeferred?.await()

      val resolvedGold = when {
        tvSnap?.gold != null -> tvSnap.gold.copy(
          bidUsd = tvSnap.gold.bidUsd ?: fbGold?.bidUsd,
          askUsd = tvSnap.gold.askUsd ?: fbGold?.askUsd,
        )
        else -> fbGold
      }
      val resolvedSilver = when {
        tvSnap?.silver != null -> tvSnap.silver.copy(
          bidUsd = tvSnap.silver.bidUsd ?: fbSilver?.bidUsd,
          askUsd = tvSnap.silver.askUsd ?: fbSilver?.askUsd,
        )
        else -> fbSilver
      }
      val resolvedFx = apiFx ?: tvSnap?.usdToIqd

      FastMarketBundle(
        gold = resolvedGold,
        silver = resolvedSilver,
        goldOhlc = tvSnap?.goldOhlc,
        silverOhlc = tvSnap?.silverOhlc,
        usdToIqdApi = resolvedFx,
      )
    }
  }

  suspend fun fetchMetalQuote(symbol: String, includeBbo: Boolean = false): MetalQuote? = withContext(Dispatchers.IO) {
    val tvScannerKey = "tv:scanner"
    val now = System.currentTimeMillis()
    val tvSnap = if (!isSourceCoolingDown(tvScannerKey, now)) {
      tvClient.fetchScannerSnapshotSync()?.also { snap ->
        if (snap.gold != null || snap.silver != null) clearSourceFailed(tvScannerKey)
        else markSourceFailed(tvScannerKey, 4_000L)
      }
    } else null

    val tvMatch = if (symbol == "XAU") tvSnap?.gold else tvSnap?.silver
    if (tvMatch != null) return@withContext tvMatch
    fetchMetalQuoteDirect(symbol)
  }

  private suspend fun fetchMetalQuoteDirect(symbol: String): MetalQuote? = withContext(Dispatchers.IO) {
    val (minPrice, maxPrice) = if (symbol == "XAU") 300.0 to 30000.0 else 3.0 to 1500.0
    fun isOk(p: Double?): Boolean = p != null && p.isFinite() && p in minPrice..maxPrice

    val now = System.currentTimeMillis()
    val goldApiKey = "gold-api:$symbol"
    val swissKey = "swissquote:$symbol"

    // Query direct feeds in parallel with minimal latency
    val (goldApiQuote, swissQuote) = coroutineScope {
      val gDeferred = if (!isSourceCoolingDown(goldApiKey, now)) {
        async {
          val body1 = getLiveBody("https://api.gold-api.com/price/$symbol")
          val parsed = body1?.let { body ->
            runCatching {
              val p1 = JSONObject(body).optDouble("price", Double.NaN)
              if (isOk(p1)) MetalQuote(priceUsd = p1, source = "gold-api") else null
            }.getOrNull()
          }
          if (parsed != null) clearSourceFailed(goldApiKey) else markSourceFailed(goldApiKey, 4_000L)
          parsed
        }
      } else null

      val sDeferred = if (!isSourceCoolingDown(swissKey, now)) {
        async {
          val body2 = getLiveBody("https://forex-data-feed.swissquote.com/public-quotes/bboquotes/instrument/$symbol/USD")
          val parsed = body2?.let { body ->
            runCatching {
              val arr = JSONArray(body)
              if (arr.length() > 0) {
                val prices = arr.getJSONObject(0).optJSONArray("spreadProfilePrices")
                if (prices != null && prices.length() > 0) {
                  val sp = prices.getJSONObject(0)
                  val bid = sp.optDouble("bid", Double.NaN)
                  val ask = sp.optDouble("ask", Double.NaN)
                  if (bid.isFinite() && ask.isFinite() && bid > 0.0 && ask > 0.0) {
                    val mid = (bid + ask) / 2.0
                    if (isOk(mid)) MetalQuote(priceUsd = mid, bidUsd = bid, askUsd = ask, source = "swissquote") else null
                  } else null
                } else null
              } else null
            }.getOrNull()
          }
          if (parsed != null) clearSourceFailed(swissKey) else markSourceFailed(swissKey, 4_000L)
          parsed
        }
      } else null

      gDeferred?.await() to sDeferred?.await()
    }

    if (goldApiQuote != null) {
      return@withContext if (swissQuote != null) {
        goldApiQuote.copy(bidUsd = swissQuote.bidUsd, askUsd = swissQuote.askUsd)
      } else {
        goldApiQuote
      }
    }
    if (swissQuote != null) return@withContext swissQuote

    // Gold & Silver rapid fallbacks
    if (symbol == "XAU") {
      val binanceKey = "binance:PAXG"
      if (!isSourceCoolingDown(binanceKey, now)) {
        getLiveBody("https://api.binance.com/api/v3/ticker/price?symbol=PAXGUSDT")?.let { body ->
          runCatching {
            val p4 = JSONObject(body).optString("price").toDoubleOrNull()
            if (isOk(p4)) {
              clearSourceFailed(binanceKey)
              return@withContext MetalQuote(priceUsd = p4!!, source = "binance:PAXG")
            }
          }
        }
        markSourceFailed(binanceKey, 30_000L)
      }

      val cbKey = "coinbase:PAXG"
      if (!isSourceCoolingDown(cbKey, now)) {
        getLiveBody("https://api.coinbase.com/v2/prices/PAXG-USD/spot")?.let { body ->
          runCatching {
            val amount = JSONObject(body).optJSONObject("data")?.optString("amount")?.toDoubleOrNull()
            if (isOk(amount)) {
              clearSourceFailed(cbKey)
              return@withContext MetalQuote(priceUsd = amount!!, source = "coinbase:PAXG")
            }
          }
        }
        markSourceFailed(cbKey, 30_000L)
      }

      val jsdGoldKey = "jsdelivr:xau"
      if (!isSourceCoolingDown(jsdGoldKey, now)) {
        getLiveBody("https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@latest/v1/currencies/xau.json")?.let { body ->
          runCatching {
            val p = JSONObject(body).optJSONObject("xau")?.optDouble("usd", Double.NaN)
            if (isOk(p)) {
              clearSourceFailed(jsdGoldKey)
              return@withContext MetalQuote(priceUsd = p!!, source = "market-ref")
            }
          }
        }
        markSourceFailed(jsdGoldKey, 60_000L)
      }
    } else {
      val cgSilverKey = "coingecko:kag"
      if (!isSourceCoolingDown(cgSilverKey, now)) {
        getLiveBody("https://api.coingecko.com/api/v3/simple/price?ids=kinesis-silver&vs_currencies=usd")?.let { body ->
          runCatching {
            val p = JSONObject(body).optJSONObject("kinesis-silver")?.optDouble("usd", Double.NaN)
            if (isOk(p)) {
              clearSourceFailed(cgSilverKey)
              return@withContext MetalQuote(priceUsd = p!!, source = "kag:XAG")
            }
          }
        }
        markSourceFailed(cgSilverKey, 30_000L)
      }

      val jsdSilverKey = "jsdelivr:xag"
      if (!isSourceCoolingDown(jsdSilverKey, now)) {
        getLiveBody("https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@latest/v1/currencies/xag.json")?.let { body ->
          runCatching {
            val p = JSONObject(body).optJSONObject("xag")?.optDouble("usd", Double.NaN)
            if (isOk(p)) {
              clearSourceFailed(jsdSilverKey)
              return@withContext MetalQuote(priceUsd = p!!, source = "market-ref")
            }
          }
        }
        markSourceFailed(jsdSilverKey, 60_000L)
      }
    }

    null
  }

  suspend fun fetchUsdToIqdRate(): Double? = withContext(Dispatchers.IO) {
    getLiveBody("https://open.er-api.com/v6/latest/USD")?.let { body ->
      runCatching {
        val rates = JSONObject(body).optJSONObject("rates") ?: return@let null
        val iqd = rates.optDouble("IQD", Double.NaN)
        if (iqd.isFinite() && iqd > 100.0) iqd else null
      }.getOrNull()
    }?.let { return@withContext it }

    getLiveBody("https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@latest/v1/currencies/usd.json")?.let { body ->
      runCatching {
        val usd = JSONObject(body).optJSONObject("usd") ?: return@let null
        val iqd = usd.optDouble("iqd", Double.NaN)
        if (iqd.isFinite() && iqd > 100.0) iqd else null
      }.getOrNull()
    }
  }

  suspend fun fetchOhlcSnapshot(
    symbol: String,
    timeframe: ChartTimeframe,
  ): Pair<OhlcBar, String>? = fetchOhlcSeries(symbol, timeframe)?.let { (series, source) ->
    series.lastOrNull()?.let { it to source }
  }

  suspend fun fetchOhlcSeries(
    symbol: String,
    timeframe: ChartTimeframe,
  ): Pair<List<OhlcBar>, String>? = withContext(Dispatchers.IO) {
    val (minPrice, maxPrice) = if (symbol == "XAU") 300.0 to 30000.0 else 3.0 to 1500.0
    val tvSymbol = if (symbol == "XAU") "OANDA:XAUUSD" else "OANDA:XAGUSD"

    // 1. Primary authentic TradingView real-time chart candles via WebSocket
    val tvBars = tvClient.fetchChartSeries(
      tvSymbol = tvSymbol,
      wsResolution = timeframe.tvWsResolution,
      minPrice = minPrice,
      maxPrice = maxPrice,
      timeoutMs = 1900L,
    )
    if (!tvBars.isNullOrEmpty()) {
      return@withContext tvBars.takeLast(48) to "TradingView ($tvSymbol)"
    }

    // 2. Multi-source rapid fallbacks
    val yahooResult = fetchYahooOhlcSeries(
      symbol = symbol,
      timeframe = timeframe,
      minPrice = minPrice,
      maxPrice = maxPrice,
    )
    if (yahooResult != null) return@withContext yahooResult

    if (symbol == "XAU") {
      val binanceResult = fetchBinanceOhlcSeries(
        pair = "PAXGUSDT",
        interval = timeframe.binanceInterval,
        minPrice = minPrice,
        maxPrice = maxPrice,
      )
      if (binanceResult != null) return@withContext binanceResult

      val coinbaseResult = fetchCoinbaseOhlcSeries(
        timeframe = timeframe,
        minPrice = minPrice,
        maxPrice = maxPrice,
      )
      if (coinbaseResult != null) return@withContext coinbaseResult
    } else {
      val cgResult = fetchCoinGeckoSilverOhlcSeries(
        timeframe = timeframe,
        minPrice = minPrice,
        maxPrice = maxPrice,
      )
      if (cgResult != null) return@withContext cgResult
    }

    null
  }

  private fun ensureYahooCrumb(forceRefresh: Boolean = false): String? {
    val now = System.currentTimeMillis()
    val existing = cachedYahooCrumb
    if (!forceRefresh && !existing.isNullOrBlank() && (now - cachedYahooCrumbAtMs) < 900_000L) {
      return existing
    }
    getBrowserResponse("https://fc.yahoo.com")
    val crumbResp = getBrowserResponse("https://query1.finance.yahoo.com/v1/test/getcrumb")
    val crumb = crumbResp.second?.trim()?.takeIf { crumbResp.first == 200 && it.isNotBlank() && !it.contains("<") }
    if (crumb != null) {
      cachedYahooCrumb = crumb
      cachedYahooCrumbAtMs = now
    }
    return crumb
  }

  private fun fetchYahooOhlcSeries(
    symbol: String,
    timeframe: ChartTimeframe,
    minPrice: Double,
    maxPrice: Double,
  ): Pair<List<OhlcBar>, String>? {
    val tickers = if (symbol == "XAU") {
      listOf("XAUUSD=X", "GC=F")
    } else {
      listOf("XAGUSD=X", "SI=F")
    }
    val hosts = listOf("query1.finance.yahoo.com", "query2.finance.yahoo.com")
    val nowMs = System.currentTimeMillis()

    for (ticker in tickers) {
      val cooldownKey = "yahoo:$ticker"
      if (isSourceCoolingDown(cooldownKey, nowMs)) continue
      val encoded = runCatching { URLEncoder.encode(ticker, "UTF-8") }.getOrElse { ticker }
      for (host in hosts) {
        val baseUrl = "https://$host/v8/finance/chart/$encoded?range=${timeframe.yahooRange}&interval=${timeframe.yahooInterval}&includePrePost=true"
        val existingCrumb = cachedYahooCrumb
        val firstUrl = if (!existingCrumb.isNullOrBlank()) {
          "$baseUrl&crumb=${URLEncoder.encode(existingCrumb, "UTF-8")}"
        } else {
          baseUrl
        }
        var (code, body) = getBrowserResponse(firstUrl)
        if ((code == 401 || code == 403 || body == null) && code != 404) {
          val freshCrumb = ensureYahooCrumb(forceRefresh = true)
          if (!freshCrumb.isNullOrBlank()) {
            val retry = getBrowserResponse("$baseUrl&crumb=${URLEncoder.encode(freshCrumb, "UTF-8")}")
            code = retry.first
            body = retry.second
          }
        }
        if (code == 404) {
          markSourceFailed(cooldownKey, 600_000L)
          break
        }
        if (body != null) {
          val parsed = parseYahooOhlcBars(body)
          val series = GoldSilverMath.extractOhlcSeriesFromBars(
            bars = parsed,
            minPrice = minPrice,
            maxPrice = maxPrice,
            groupSize = timeframe.ohlcGroupSize,
            maxCandles = 48,
          )
          if (series.isNotEmpty()) {
            clearSourceFailed(cooldownKey)
            return series to "Yahoo ($ticker)"
          }
        }
        if (code == 429) {
          markSourceFailed(cooldownKey, 90_000L)
          break
        }
      }
    }
    return null
  }

  private fun fetchBinanceOhlcSeries(
    pair: String,
    interval: String,
    minPrice: Double,
    maxPrice: Double,
  ): Pair<List<OhlcBar>, String>? {
    val cooldownKey = "binance:klines"
    if (isSourceCoolingDown(cooldownKey)) return null
    val url = "https://api.binance.com/api/v3/klines?symbol=$pair&interval=$interval&limit=48"
    val body = getLiveBody(url) ?: run {
      markSourceFailed(cooldownKey, 20_000L)
      return null
    }
    val bars = parseBinanceOhlcBars(body)
    val series = GoldSilverMath.extractOhlcSeriesFromBars(
      bars = bars,
      minPrice = minPrice,
      maxPrice = maxPrice,
      groupSize = 1,
      maxCandles = 48,
    )
    if (series.isEmpty()) return null
    clearSourceFailed(cooldownKey)
    return series to "Binance:$pair"
  }

  private fun fetchCoinbaseOhlcSeries(
    timeframe: ChartTimeframe,
    minPrice: Double,
    maxPrice: Double,
  ): Pair<List<OhlcBar>, String>? {
    val cooldownKey = "coinbase:candles"
    if (isSourceCoolingDown(cooldownKey)) return null
    val (granularity, groupSize) = when (timeframe) {
      ChartTimeframe.M1 -> 60 to 1
      ChartTimeframe.M5 -> 300 to 1
      ChartTimeframe.M15 -> 900 to 1
      ChartTimeframe.H1 -> 3600 to 1
      ChartTimeframe.H4 -> 3600 to 4
      ChartTimeframe.D1 -> 86400 to 1
      ChartTimeframe.W1 -> 86400 to 7
      ChartTimeframe.MO1 -> 86400 to 30
    }
    val url = "https://api.exchange.coinbase.com/products/PAXG-USD/candles?granularity=$granularity"
    val body = getBodyWithClient(httpClient, url) ?: run {
      markSourceFailed(cooldownKey, 20_000L)
      return null
    }
    val bars = parseCoinbaseOhlcBars(body)
    val series = GoldSilverMath.extractOhlcSeriesFromBars(
      bars = bars,
      minPrice = minPrice,
      maxPrice = maxPrice,
      groupSize = groupSize,
      maxCandles = 48,
    )
    if (series.isEmpty()) return null
    clearSourceFailed(cooldownKey)
    return series to "Coinbase:PAXG"
  }

  private fun fetchCoinGeckoSilverOhlcSeries(
    timeframe: ChartTimeframe,
    minPrice: Double,
    maxPrice: Double,
  ): Pair<List<OhlcBar>, String>? {
    val cooldownKey = "coingecko:kag-ohlc"
    if (isSourceCoolingDown(cooldownKey)) return null
    val days = when (timeframe) {
      ChartTimeframe.M1, ChartTimeframe.M5, ChartTimeframe.M15 -> "1"
      ChartTimeframe.H1 -> "7"
      ChartTimeframe.H4 -> "14"
      ChartTimeframe.D1 -> "30"
      ChartTimeframe.W1 -> "90"
      ChartTimeframe.MO1 -> "180"
    }
    val url = "https://api.coingecko.com/api/v3/coins/kinesis-silver/ohlc?vs_currency=usd&days=$days"
    val body = getBodyWithClient(httpClient, url) ?: run {
      markSourceFailed(cooldownKey, 25_000L)
      return null
    }
    val bars = parseCoinGeckoOhlcBars(body)
    val series = GoldSilverMath.extractOhlcSeriesFromBars(
      bars = bars,
      minPrice = minPrice,
      maxPrice = maxPrice,
      groupSize = 1,
      maxCandles = 48,
    )
    if (series.isEmpty()) return null
    clearSourceFailed(cooldownKey)
    return series to "KAG / XAGUSD"
  }

  private fun getBodyWithClient(client: OkHttpClient, url: String): String? {
    val req = Request.Builder()
      .url(url)
      .header("Cache-Control", "no-cache")
      .header("Accept", "application/json")
      .header("User-Agent", "GoldSilverCalc-Android/1.0")
      .build()
    return runCatching {
      client.newCall(req).execute().use { resp ->
        if (resp.isSuccessful) resp.body?.string() else null
      }
    }.getOrNull()
  }

  private fun getLiveBody(url: String): String? = getBodyWithClient(liveQuoteClient, url)

  private fun getBrowserResponse(url: String): Pair<Int, String?> {
    val req = Request.Builder()
      .url(url)
      .header("Cache-Control", "no-cache")
      .header("Accept", "application/json,text/plain,*/*")
      .header("Accept-Language", "en-US,en;q=0.9")
      .header("Referer", "https://finance.yahoo.com/")
      .header(
        "User-Agent",
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
      )
      .build()
    return runCatching {
      httpClient.newCall(req).execute().use { resp ->
        val bodyStr = if (resp.isSuccessful) resp.body?.string() else null
        resp.code to bodyStr
      }
    }.getOrElse { -1 to null }
  }

  internal companion object {
    fun parseYahooOhlcBars(body: String): List<OhlcBar> = runCatching {
      val root = JSONObject(body)
      val resultArr = root.optJSONObject("chart")?.optJSONArray("result") ?: return@runCatching emptyList()
      if (resultArr.length() == 0) return@runCatching emptyList()
      val res0 = resultArr.getJSONObject(0)
      val timestamps = res0.optJSONArray("timestamp") ?: return@runCatching emptyList()
      val quoteArr = res0.optJSONObject("indicators")?.optJSONArray("quote") ?: return@runCatching emptyList()
      if (quoteArr.length() == 0) return@runCatching emptyList()
      val quote0 = quoteArr.getJSONObject(0)
      val opens = quote0.optJSONArray("open") ?: return@runCatching emptyList()
      val highs = quote0.optJSONArray("high") ?: return@runCatching emptyList()
      val lows = quote0.optJSONArray("low") ?: return@runCatching emptyList()
      val closes = quote0.optJSONArray("close") ?: return@runCatching emptyList()

      buildList {
        for (i in 0 until timestamps.length()) {
          val tsMs = timestamps.optLong(i, 0L) * 1000L
          val o = opens.optDouble(i, Double.NaN)
          val h = highs.optDouble(i, Double.NaN)
          val l = lows.optDouble(i, Double.NaN)
          val c = closes.optDouble(i, Double.NaN)
          if (o.isFinite() && h.isFinite() && l.isFinite() && c.isFinite() && tsMs > 0L) {
            add(OhlcBar(openUsd = o, highUsd = h, lowUsd = l, closeUsd = c, timestampMs = tsMs))
          }
        }
      }
    }.getOrElse { emptyList() }

    fun parseBinanceOhlcBars(body: String): List<OhlcBar> = runCatching {
      val arr = JSONArray(body)
      buildList {
        for (i in 0 until arr.length()) {
          val bar = arr.optJSONArray(i) ?: continue
          val tsMs = bar.optLong(0, 0L)
          val o = bar.optString(1).toDoubleOrNull() ?: continue
          val h = bar.optString(2).toDoubleOrNull() ?: continue
          val l = bar.optString(3).toDoubleOrNull() ?: continue
          val c = bar.optString(4).toDoubleOrNull() ?: continue
          if (o.isFinite() && h.isFinite() && l.isFinite() && c.isFinite()) {
            add(OhlcBar(openUsd = o, highUsd = h, lowUsd = l, closeUsd = c, timestampMs = tsMs))
          }
        }
      }
    }.getOrElse { emptyList() }

    fun parseCoinbaseOhlcBars(body: String): List<OhlcBar> = runCatching {
      val arr = JSONArray(body)
      buildList {
        for (i in 0 until arr.length()) {
          val bar = arr.optJSONArray(i) ?: continue
          val tsMs = bar.optLong(0, 0L) * 1000L
          val l = bar.optDouble(1, Double.NaN)
          val h = bar.optDouble(2, Double.NaN)
          val o = bar.optDouble(3, Double.NaN)
          val c = bar.optDouble(4, Double.NaN)
          if (o.isFinite() && h.isFinite() && l.isFinite() && c.isFinite() && tsMs > 0L) {
            add(OhlcBar(openUsd = o, highUsd = h, lowUsd = l, closeUsd = c, timestampMs = tsMs))
          }
        }
      }.sortedBy { it.timestampMs }
    }.getOrElse { emptyList() }

    fun parseCoinGeckoOhlcBars(body: String): List<OhlcBar> = runCatching {
      val arr = JSONArray(body)
      buildList {
        for (i in 0 until arr.length()) {
          val bar = arr.optJSONArray(i) ?: continue
          val tsMs = bar.optLong(0, 0L)
          val o = bar.optDouble(1, Double.NaN)
          val h = bar.optDouble(2, Double.NaN)
          val l = bar.optDouble(3, Double.NaN)
          val c = bar.optDouble(4, Double.NaN)
          if (o.isFinite() && h.isFinite() && l.isFinite() && c.isFinite() && tsMs > 0L) {
            add(OhlcBar(openUsd = o, highUsd = h, lowUsd = l, closeUsd = c, timestampMs = tsMs))
          }
        }
      }.sortedBy { it.timestampMs }
    }.getOrElse { emptyList() }
  }

  suspend fun loadCachedSnapshot(): CachedMarketSnapshot = withContext(Dispatchers.IO) {
    val dsRaw = runCatching { context.calcDataStore.data.first()[priceCacheKey] }.getOrNull()
    val raw = if (!dsRaw.isNullOrBlank()) {
      dsRaw
    } else {
      runCatching { if (cacheFile.exists()) cacheFile.readText() else null }.getOrNull()
    }
    if (raw.isNullOrBlank()) return@withContext CachedMarketSnapshot()
    runCatching { decodeCachedSnapshot(JSONObject(raw)) }.getOrElse { CachedMarketSnapshot() }
  }

  suspend fun saveCachedSnapshot(snapshot: CachedMarketSnapshot) {
    withContext(Dispatchers.IO) {
      val jsonStr = encodeCachedSnapshot(snapshot).toString()
      runCatching {
        val tmp = File(context.cacheDir, "last_market_prices_cache.tmp")
        tmp.writeText(jsonStr)
        tmp.renameTo(cacheFile)
      }
      runCatching {
        context.calcDataStore.edit { prefs ->
          prefs[priceCacheKey] = jsonStr
        }
      }
    }
  }

  suspend fun loadState(): PersistedAppState = withContext(Dispatchers.IO) {
    val raw = runCatching { context.calcDataStore.data.first()[stateKey] }.getOrNull()
    if (raw.isNullOrBlank()) return@withContext PersistedAppState()
    runCatching { decodeState(JSONObject(raw)) }.getOrElse { PersistedAppState() }
  }

  suspend fun saveState(state: PersistedAppState) {
    withContext(Dispatchers.IO) {
      val json = encodeState(state).toString()
      runCatching {
        context.calcDataStore.edit { prefs ->
          prefs[stateKey] = json
        }
      }
    }
  }

  private fun encodeCachedSnapshot(c: CachedMarketSnapshot): JSONObject = JSONObject().apply {
    c.goldOzUsd?.takeIf { it.isFinite() }?.let { put("goldOzUsd", it) }
    c.silverOzUsd?.takeIf { it.isFinite() }?.let { put("silverOzUsd", it) }
    c.usdToIqdApi?.takeIf { it.isFinite() }?.let { put("usdToIqdApi", it) }
    c.goldSource?.let { put("goldSource", it) }
    c.silverSource?.let { put("silverSource", it) }
    put("fetchedAtMillis", c.fetchedAtMillis)
    put("fetchedAtFormatted", c.fetchedAtFormatted)
  }

  private fun decodeCachedSnapshot(o: JSONObject): CachedMarketSnapshot = CachedMarketSnapshot(
    goldOzUsd = o.optDouble("goldOzUsd", Double.NaN).takeIf { it.isFinite() && it > 0.0 },
    silverOzUsd = o.optDouble("silverOzUsd", Double.NaN).takeIf { it.isFinite() && it > 0.0 },
    usdToIqdApi = o.optDouble("usdToIqdApi", Double.NaN).takeIf { it.isFinite() && it > 100.0 },
    goldSource = o.optString("goldSource").takeIf { it.isNotBlank() },
    silverSource = o.optString("silverSource").takeIf { it.isNotBlank() },
    fetchedAtMillis = o.optLong("fetchedAtMillis", 0L),
    fetchedAtFormatted = o.optString("fetchedAtFormatted", ""),
  )

  private fun encodeState(s: PersistedAppState): JSONObject = JSONObject().apply {
    put("activeMetal", s.activeMetal.name)
    put("goldSubTab", s.goldSubTab.name)
    put("silverSubTab", s.silverSubTab.name)
    put("autoSync", s.autoSync)
    put("pollSec", s.pollSec)
    put("chartTimeframe", s.chartTimeframe.name)
    put("fxAuto", s.fxAuto)
    put("fxSource", s.fxSource.name)
    put("lastSyncTime", s.lastSyncTime)
    put("fxInput", s.fxInput)
    put("fxApiRate", s.fxApiRate)
    put("gold", encodeMetalState(s.gold))
    put("silver", encodeMetalState(s.silver))
    val savedArr = JSONArray()
    s.savedValuations.forEach { item ->
      savedArr.put(JSONObject().apply {
        put("id", item.id)
        put("timestampMs", item.timestampMs)
        put("timestampFormatted", item.timestampFormatted)
        put("metal", item.metal.name)
        put("gradeLabel", item.gradeLabel)
        put("weightSummary", item.weightSummary)
        put("totalUsdText", item.totalUsdText)
        put("totalIqdText", item.totalIqdText)
        put("fullSummary", item.fullSummary)
      })
    }
    put("savedValuations", savedArr)
  }

  private fun encodeMetalState(m: MetalState): JSONObject = JSONObject().apply {
    put("ozInput", m.ozInput)
    put("wtInput", m.wtInput)
    put("weightUnit", m.weightUnit.name)
    put("gradeVal", m.gradeVal)
    put("makingFeeInput", m.makingFeeInput)
    put("makingType", m.makingType.name)
    put("makingCurrency", m.makingCurrency.name)
    put("spreadInput", m.spreadInput)
    put("spreadMode", m.spreadMode.name)
    put("spreadScope", m.spreadScope.name)
    put("spreadCurrency", m.spreadCurrency.name)
    put("budgetInput", m.budgetInput)
    put("budgetCurrency", m.budgetCurrency.name)
    m.lastSeenOz?.takeIf { it.isFinite() }?.let { put("lastSeenOz", it) }
    m.marketBidUsd?.takeIf { it.isFinite() }?.let { put("marketBidUsd", it) }
    m.marketAskUsd?.takeIf { it.isFinite() }?.let { put("marketAskUsd", it) }
  }

  private fun decodeTimeframe(raw: String?): ChartTimeframe = when (raw) {
    "LIVE", "ONE_HOUR", "M15" -> ChartTimeframe.M15
    "FOUR_HOURS", "H4" -> ChartTimeframe.H4
    "DAY", "D1" -> ChartTimeframe.D1
    "WEEK", "W1" -> ChartTimeframe.W1
    else -> enumValueOr(raw, ChartTimeframe.M15)
  }

  private fun decodeState(o: JSONObject): PersistedAppState {
    val active = enumValueOr(o.optString("activeMetal"), MetalType.GOLD)
    val poll = o.optInt("pollSec", 1).let { if (it in setOf(1, 2, 5)) it else 1 }
    val tf = decodeTimeframe(o.optString("chartTimeframe"))
    val fxSrc = enumValueOr(o.optString("fxSource"), FxSource.MARKET)
    val fxIn = o.optString("fxInput").ifBlank { "1671" }

    val savedArr = o.optJSONArray("savedValuations")
    val savedList = buildList {
      if (savedArr != null) {
        for (i in 0 until savedArr.length()) {
          val it = savedArr.optJSONObject(i) ?: continue
          val id = it.optString("id")
          if (id.isBlank()) continue
          add(
            SavedValuationItem(
              id = id,
              timestampMs = it.optLong("timestampMs", 0L),
              timestampFormatted = it.optString("timestampFormatted", ""),
              metal = enumValueOr(it.optString("metal"), MetalType.GOLD),
              gradeLabel = it.optString("gradeLabel", ""),
              weightSummary = it.optString("weightSummary", ""),
              totalUsdText = it.optString("totalUsdText", ""),
              totalIqdText = it.optString("totalIqdText", ""),
              fullSummary = it.optString("fullSummary", ""),
            ),
          )
        }
      }
    }

    return PersistedAppState(
      activeMetal = active,
      goldSubTab = enumValueOr(o.optString("goldSubTab"), MainSectionTab.EXCHANGE),
      silverSubTab = enumValueOr(o.optString("silverSubTab"), MainSectionTab.EXCHANGE),
      autoSync = o.optBoolean("autoSync", true),
      pollSec = poll,
      chartTimeframe = tf,
      fxAuto = o.optBoolean("fxAuto", true),
      fxSource = fxSrc,
      lastSyncTime = o.optString("lastSyncTime", ""),
      fxInput = fxIn,
      fxApiRate = o.optString("fxApiRate", ""),
      gold = o.optJSONObject("gold")?.let { decodeMetalState(it, MetalType.GOLD) }
        ?: MetalState(gradeVal = MetalType.GOLD.defaultGrade),
      silver = o.optJSONObject("silver")?.let { decodeMetalState(it, MetalType.SILVER) }
        ?: MetalState(gradeVal = MetalType.SILVER.defaultGrade),
      savedValuations = savedList,
    )
  }

  private fun decodeMetalState(o: JSONObject, metal: MetalType): MetalState {
    val allowedGrades = metal.grades.mapTo(HashSet()) { it.value }
    val rawPieceGrade = o.optString("gradeVal")
    return MetalState(
      ozInput = o.optString("ozInput", ""),
      wtInput = o.optString("wtInput", ""),
      weightUnit = enumValueOr(o.optString("weightUnit"), WeightUnit.GRAM),
      gradeVal = if (rawPieceGrade in allowedGrades) rawPieceGrade else metal.defaultGrade,
      makingFeeInput = o.optString("makingFeeInput", ""),
      makingType = enumValueOr(o.optString("makingType"), MakingType.PER_GRAM),
      makingCurrency = enumValueOr(o.optString("makingCurrency"), MakingCurrency.USD),
      spreadInput = o.optString("spreadInput", ""),
      spreadMode = enumValueOr(o.optString("spreadMode"), SpreadMode.PERCENT),
      spreadScope = enumValueOr(o.optString("spreadScope"), MakingType.PER_GRAM),
      spreadCurrency = enumValueOr(o.optString("spreadCurrency"), MakingCurrency.USD),
      budgetInput = o.optString("budgetInput", ""),
      budgetCurrency = enumValueOr(o.optString("budgetCurrency"), MakingCurrency.IQD),
      lastSeenOz = o.optDouble("lastSeenOz", Double.NaN).takeIf { it.isFinite() && it > 0.0 },
      marketBidUsd = o.optDouble("marketBidUsd", Double.NaN).takeIf { it.isFinite() && it > 0.0 },
      marketAskUsd = o.optDouble("marketAskUsd", Double.NaN).takeIf { it.isFinite() && it > 0.0 },
    )
  }

  private inline fun <reified T : Enum<T>> enumValueOr(name: String?, fallback: T): T {
    if (name.isNullOrBlank()) return fallback
    return runCatching { enumValueOf<T>(name) }.getOrElse { fallback }
  }
}
