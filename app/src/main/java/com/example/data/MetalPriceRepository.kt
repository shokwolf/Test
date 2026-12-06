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
import com.example.domain.MarketTimeUtils
import com.example.model.CachedMarketSnapshot
import com.example.model.ChartBaseline
import com.example.model.ChartTimeframe
import com.example.model.FxSource
import com.example.model.MakingCurrency
import com.example.model.MakingType
import com.example.model.MetalQuote
import com.example.model.MetalState
import com.example.model.MetalType
import com.example.model.PersistedAppState
import com.example.model.PricePoint
import com.example.model.SavedValuationItem
import com.example.model.SpreadMode
import com.example.model.WeeklyChartHistory
import com.example.model.WeightUnit
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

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

  private val httpClient: OkHttpClient = OkHttpClient.Builder()
    .cookieJar(inMemoryCookieJar)
    .connectTimeout(7000, TimeUnit.MILLISECONDS)
    .readTimeout(8000, TimeUnit.MILLISECONDS)
    .writeTimeout(7000, TimeUnit.MILLISECONDS)
    .build()

  private val liveQuoteClient: OkHttpClient = httpClient.newBuilder()
    .connectTimeout(2500, TimeUnit.MILLISECONDS)
    .readTimeout(3000, TimeUnit.MILLISECONDS)
    .writeTimeout(2500, TimeUnit.MILLISECONDS)
    .callTimeout(4500, TimeUnit.MILLISECONDS)
    .build()

  private val goldPriceClosesMutex = Mutex()
  private val sourceFailureUntilMs = ConcurrentHashMap<String, Long>()

  @Volatile private var cachedYahooCrumb: String? = null
  @Volatile private var cachedYahooCrumbAtMs: Long = 0L
  @Volatile private var cachedGoldPriceCloses: Pair<Double?, Double?>? = null
  @Volatile private var cachedGoldPriceClosesAtMs: Long = 0L
  @Volatile private var cachedGoldPriceClosesSession: String = ""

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
        val hasNet = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        trySend(hasNet)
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

  private fun markSourceFailed(key: String, cooldownMs: Long = 45_000L) {
    sourceFailureUntilMs[key] = System.currentTimeMillis() + cooldownMs
  }

  private fun clearSourceFailed(key: String) {
    sourceFailureUntilMs.remove(key)
  }

  private suspend fun fetchGoldPriceOrgCloses(): Pair<Double?, Double?> = goldPriceClosesMutex.withLock {
    val now = System.currentTimeMillis()
    val sessionKey = MarketTimeUtils.getTradingSessionKey(now)
    val cached = cachedGoldPriceCloses
    if (cached != null &&
      cached.first != null &&
      cached.second != null &&
      cachedGoldPriceClosesSession == sessionKey &&
      (now - cachedGoldPriceClosesAtMs) < 900_000L
    ) {
      return@withLock cached
    }
    if (isSourceCoolingDown("goldprice_closes", now) && cached != null) {
      return@withLock cached
    }
    val body = getLiveBody("https://data-asg.goldprice.org/dbXRates/USD")
    if (body == null) {
      markSourceFailed("goldprice_closes", 60_000L)
      return@withLock (cached ?: (null to null))
    }
    return@withLock runCatching {
      val json = JSONObject(body)
      val items = json.optJSONArray("items")
      if (items != null && items.length() > 0) {
        val item = items.getJSONObject(0)
        val xauClose = item.optDouble("xauClose", Double.NaN).takeIf { it.isFinite() && it in 300.0..30000.0 }
        val xagClose = item.optDouble("xagClose", Double.NaN).takeIf { it.isFinite() && it in 3.0..1500.0 }
        val res = xauClose to xagClose
        cachedGoldPriceCloses = res
        cachedGoldPriceClosesAtMs = now
        cachedGoldPriceClosesSession = sessionKey
        clearSourceFailed("goldprice_closes")
        res
      } else {
        cached ?: (null to null)
      }
    }.getOrElse { cached ?: (null to null) }
  }

  suspend fun fetchMetalQuote(symbol: String, includeBbo: Boolean = false): MetalQuote? = withContext(Dispatchers.IO) {
    val (minPrice, maxPrice) = if (symbol == "XAU") 300.0 to 30000.0 else 3.0 to 1500.0
    fun isOk(p: Double?): Boolean = p != null && p.isFinite() && p in minPrice..maxPrice

    val now = System.currentTimeMillis()
    var primaryQuote: MetalQuote? = null
    val goldApiKey = "gold-api:$symbol"

    // Source 1: gold-api.com (skipped briefly for 45s if it failed/timed out so 1s polls don't stall)
    if (!isSourceCoolingDown(goldApiKey, now)) {
      val body1 = getLiveBody("https://api.gold-api.com/price/$symbol")
      val parsed1 = body1?.let { body ->
        runCatching {
          val json = JSONObject(body)
          val p1 = json.optDouble("price", Double.NaN)
          if (isOk(p1)) {
            val prev = json.optDouble("prev_close_price", json.optDouble("prevClose", Double.NaN))
              .takeIf { it.isFinite() && it in minPrice..maxPrice }
            val open = json.optDouble("open_price", json.optDouble("open", Double.NaN))
              .takeIf { it.isFinite() && it in minPrice..maxPrice }
            MetalQuote(priceUsd = p1, prevCloseUsd = prev, openUsd = open, source = "gold-api")
          } else null
        }.getOrNull()
      }
      if (parsed1 != null) {
        clearSourceFailed(goldApiKey)
        primaryQuote = parsed1
      } else {
        markSourceFailed(goldApiKey, 45_000L)
      }
    }

    // Source 2: Swissquote BBO feed (fast real-time FX/metals tick feed + live bid/ask spread)
    val swissKey = "swissquote:$symbol"
    val needSwissquote = (primaryQuote == null || (includeBbo && primaryQuote.bidUsd == null)) &&
      !isSourceCoolingDown(swissKey, now)
    if (needSwissquote) {
      val body2 = getLiveBody("https://forex-data-feed.swissquote.com/public-quotes/bboquotes/instrument/$symbol/USD")
      val parsed2 = body2?.let { body ->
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
      if (parsed2 != null) {
        clearSourceFailed(swissKey)
        primaryQuote = if (primaryQuote == null) {
          parsed2
        } else {
          primaryQuote.copy(bidUsd = parsed2.bidUsd, askUsd = parsed2.askUsd)
        }
      } else {
        markSourceFailed(swissKey, 30_000L)
      }
    }

    // Source 3: goldprice.org (live price + authoritative prevClose when available)
    if (primaryQuote == null && !isSourceCoolingDown("goldprice_closes", now)) {
      getLiveBody("https://data-asg.goldprice.org/dbXRates/USD")?.let { body ->
        runCatching {
          val json = JSONObject(body)
          val items = json.optJSONArray("items")
          if (items != null && items.length() > 0) {
            val item = items.getJSONObject(0)
            val p3 = item.optDouble(if (symbol == "XAU") "xauPrice" else "xagPrice", Double.NaN)
            val prev = item.optDouble(if (symbol == "XAU") "xauClose" else "xagClose", Double.NaN)
              .takeIf { it.isFinite() && it in minPrice..maxPrice }
            if (isOk(p3)) {
              primaryQuote = MetalQuote(priceUsd = p3, prevCloseUsd = prev, source = "goldprice")
            }
          }
        }
      }
    }

    // Source 4 (Gold last resort): Binance PAXGUSDT real-time ticker
    if (primaryQuote == null && symbol == "XAU") {
      getLiveBody("https://api.binance.com/api/v3/ticker/price?symbol=PAXGUSDT")?.let { body ->
        runCatching {
          val p4 = JSONObject(body).optString("price").toDoubleOrNull()
          if (isOk(p4)) {
            primaryQuote = MetalQuote(priceUsd = p4!!, source = "binance:PAXG")
          }
        }
      }
    }

    val quote = primaryQuote ?: return@withContext null
    if (quote.prevCloseUsd == null) {
      val (xauClose, xagClose) = fetchGoldPriceOrgCloses()
      val fallbackPrev = if (symbol == "XAU") xauClose else xagClose
      if (fallbackPrev != null) {
        return@withContext quote.copy(prevCloseUsd = fallbackPrev)
      }
    }
    quote
  }

  suspend fun fetchUsdToIqdRate(): Double? = withContext(Dispatchers.IO) {
    // Primary: open.er-api.com
    getLiveBody("https://open.er-api.com/v6/latest/USD")?.let { body ->
      runCatching {
        val json = JSONObject(body)
        val rates = json.optJSONObject("rates") ?: return@let null
        val iqd = rates.optDouble("IQD", Double.NaN)
        if (iqd.isFinite() && iqd > 100.0) iqd else null
      }.getOrNull()
    }?.let { return@withContext it }

    // Backup: fawazahmed0 currency-api via jsDelivr CDN
    getLiveBody("https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@latest/v1/currencies/usd.json")?.let { body ->
      runCatching {
        val json = JSONObject(body)
        val usd = json.optJSONObject("usd") ?: return@let null
        val iqd = usd.optDouble("iqd", Double.NaN)
        if (iqd.isFinite() && iqd > 100.0) iqd else null
      }.getOrNull()
    }
  }

  /**
   * Fetches both intraday (5m bars) and weekly (5-day bars) for a metal in a single coordinated
   * pass to prevent burst 429 rate-limits on Yahoo Finance and CoinGecko.
   */
  suspend fun fetchSymbolHistories(
    symbol: String,
    needIntraday: Boolean,
    needWeekly: Boolean,
  ): Pair<WeeklyChartHistory?, WeeklyChartHistory?> = withContext(Dispatchers.IO) {
    if (!needIntraday && !needWeekly) return@withContext (null to null)

    var intradayHist: WeeklyChartHistory? = null
    var weeklyHist: WeeklyChartHistory? = null

    // 1. Primary: Yahoo Finance 5d / 5m covers BOTH 5 trading days (weekly) AND 5m intraday!
    val yahoo5d5m = fetchYahooHistory(
      symbol = symbol,
      yahooRange = "5d",
      yahooInterval = "5m",
      minSpanMs = 45L * 60_000L,
    )
    if (yahoo5d5m != null) {
      intradayHist = yahoo5d5m
      val spanMs = yahoo5d5m.points.last().timestampMs - yahoo5d5m.points.first().timestampMs
      if (needWeekly && spanMs >= 18L * 3600_000L) {
        weeklyHist = downsampleToWeeklyHistory(yahoo5d5m)
      }
    }

    fun hasPriorWeekBars(hist: WeeklyChartHistory?): Boolean {
      val pts = hist?.points ?: return false
      if (pts.isEmpty()) return false
      val latestWk = MarketTimeUtils.getWeeklySessionKey(pts.last().timestampMs)
      return pts.any { MarketTimeUtils.getWeeklySessionKey(it.timestampMs) < latestWk }
    }

    // If weekly still needed or lacks prior week bars for weekly-close comparison, try Yahoo 1mo/1h (trimmed to 14d)
    if (needWeekly && (weeklyHist == null || !hasPriorWeekBars(weeklyHist))) {
      val yahoo1mo = fetchYahooHistory(
        symbol = symbol,
        yahooRange = "1mo",
        yahooInterval = "1h",
        minSpanMs = 24L * 3600_000L,
      )
      if (yahoo1mo != null && yahoo1mo.points.isNotEmpty()) {
        val cutoff = yahoo1mo.points.last().timestampMs - 14L * 86_400_000L
        val sliced = yahoo1mo.points.filter { it.timestampMs >= cutoff }
        if (sliced.size >= 6) {
          weeklyHist = yahoo1mo.copy(points = sliced)
        }
      }
      if (weeklyHist == null) {
        weeklyHist = fetchYahooHistory(
          symbol = symbol,
          yahooRange = "5d",
          yahooInterval = "1h",
          minSpanMs = 6L * 3600_000L,
        )
      }
    }

    // 2. Reliable Gold Backup: Binance PAXGUSDT (1:1 London Good Delivery Gold token, filtered to real market hours)
    if (symbol == "XAU") {
      if (needIntraday && intradayHist == null) {
        intradayHist = fetchBinanceKlinesHistory(
          pair = "PAXGUSDT",
          interval = "5m",
          limit = 1000,
          symbol = symbol,
          minSpanMs = 45L * 60_000L,
        )
      }
      if (needWeekly && (weeklyHist == null || !hasPriorWeekBars(weeklyHist))) {
        val binance14d = fetchBinanceKlinesHistory(
          pair = "PAXGUSDT",
          interval = "1h",
          limit = 336,
          symbol = symbol,
          minSpanMs = 6L * 3600_000L,
        )
        if (binance14d != null && (weeklyHist == null || hasPriorWeekBars(binance14d))) {
          weeklyHist = binance14d
        }
      }
    }

    // 3. Secondary Fallback: CoinGecko 1:1 metal-backed tokens (only called if primary failed)
    val cgCoin = if (symbol == "XAU") "tether-gold" else "kinesis-silver"
    val cgSource = if (symbol == "XAU") "coingecko:XAUT" else "coingecko:KAG"
    if (needWeekly && weeklyHist == null) {
      getBrowserBody("https://api.coingecko.com/api/v3/coins/$cgCoin/market_chart?vs_currency=usd&days=14")?.let { body ->
        weeklyHist = parseCoinGeckoWeeklyHistory(
          body = body,
          symbol = symbol,
          source = cgSource,
          minSpanMs = 6L * 3600_000L,
        )?.copy(isFuturesBasis = true)
      }
    }
    if (needIntraday && intradayHist == null) {
      getBrowserBody("https://api.coingecko.com/api/v3/coins/$cgCoin/market_chart?vs_currency=usd&days=5")?.let { body ->
        intradayHist = parseCoinGeckoWeeklyHistory(
          body = body,
          symbol = symbol,
          source = cgSource,
          minSpanMs = 45L * 60_000L,
        )?.copy(isFuturesBasis = true)
      }
    }

    intradayHist to weeklyHist
  }

  private fun downsampleToWeeklyHistory(hist: WeeklyChartHistory): WeeklyChartHistory {
    val pts = hist.points
    if (pts.size <= 220) return hist
    val stride = (pts.size / 180.0).toInt().coerceAtLeast(2)
    val head = pts.first()
    val tail = pts.last()
    val sampled = pts.drop(1).dropLast(1).filterIndexed { idx, _ -> idx % stride == 0 }
    return hist.copy(points = listOf(head) + sampled + listOf(tail))
  }

  private fun ensureYahooCrumb(forceRefresh: Boolean = false): String? {
    val now = System.currentTimeMillis()
    val existing = cachedYahooCrumb
    if (!forceRefresh && !existing.isNullOrBlank() && (now - cachedYahooCrumbAtMs) < 900_000L) {
      return existing
    }
    // Seed cookies via fc.yahoo.com then fetch crumb
    getBrowserResponse("https://fc.yahoo.com")
    val crumbResp = getBrowserResponse("https://query1.finance.yahoo.com/v1/test/getcrumb")
    val crumb = crumbResp.second?.trim()?.takeIf { crumbResp.first == 200 && it.isNotBlank() && !it.contains("<") }
    if (crumb != null) {
      cachedYahooCrumb = crumb
      cachedYahooCrumbAtMs = now
    }
    return crumb
  }

  private fun fetchYahooHistory(
    symbol: String,
    yahooRange: String,
    yahooInterval: String,
    minSpanMs: Long,
  ): WeeklyChartHistory? {
    val tickers = if (symbol == "XAU") {
      listOf("XAUUSD=X" to false, "GC=F" to true)
    } else {
      listOf("XAGUSD=X" to false, "SI=F" to true)
    }
    val hosts = listOf("query1.finance.yahoo.com", "query2.finance.yahoo.com")
    val nowMs = System.currentTimeMillis()

    for ((ticker, isFuturesBasis) in tickers) {
      val cooldownKey = "yahoo:$ticker"
      if (isSourceCoolingDown(cooldownKey, nowMs)) continue
      val encoded = runCatching { URLEncoder.encode(ticker, "UTF-8") }.getOrElse { ticker }
      for (host in hosts) {
        val baseUrl = "https://$host/v8/finance/chart/$encoded?range=$yahooRange&interval=$yahooInterval&includePrePost=true"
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
            val retryUrl = "$baseUrl&crumb=${URLEncoder.encode(freshCrumb, "UTF-8")}"
            val retry = getBrowserResponse(retryUrl)
            code = retry.first
            body = retry.second
          }
        }
        if (code == 404) {
          markSourceFailed(cooldownKey, 600_000L)
          break
        }
        if (body != null) {
          val parsed = parseYahooWeeklyHistory(
            body = body,
            symbol = symbol,
            tickerSource = "yahoo:$ticker",
            isFuturesBasis = isFuturesBasis,
            minSpanMs = minSpanMs,
          )
          if (parsed != null) {
            clearSourceFailed(cooldownKey)
            return parsed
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

  private fun fetchBinanceKlinesHistory(
    pair: String,
    interval: String,
    limit: Int,
    symbol: String,
    minSpanMs: Long,
  ): WeeklyChartHistory? {
    val url = "https://api.binance.com/api/v3/klines?symbol=$pair&interval=$interval&limit=$limit"
    val body = getBody(url) ?: return null
    return parseBinanceKlines(
      body = body,
      symbol = symbol,
      source = "binance:$pair",
      minSpanMs = minSpanMs,
    )
  }

  suspend fun fetchWeeklyHistory(symbol: String): WeeklyChartHistory? =
    fetchSymbolHistories(symbol, needIntraday = false, needWeekly = true).second

  suspend fun fetchIntradayHistory(symbol: String): WeeklyChartHistory? =
    fetchSymbolHistories(symbol, needIntraday = true, needWeekly = false).first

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

  private fun getBody(url: String): String? = getBodyWithClient(httpClient, url)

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

  private fun getBrowserBody(url: String): String? = getBrowserResponse(url).second

  internal companion object {
    fun parseYahooWeeklyHistory(
      body: String,
      symbol: String,
      tickerSource: String,
      isFuturesBasis: Boolean,
      minSpanMs: Long = 6L * 3600_000L,
    ): WeeklyChartHistory? = runCatching {
      val (minPrice, maxPrice) = if (symbol == "XAU") 300.0 to 30000.0 else 3.0 to 1500.0
      val root = JSONObject(body)
      val chart = root.optJSONObject("chart") ?: return@runCatching null
      val resultArr = chart.optJSONArray("result") ?: return@runCatching null
      if (resultArr.length() == 0) return@runCatching null
      val res0 = resultArr.getJSONObject(0)
      val timestamps = res0.optJSONArray("timestamp") ?: return@runCatching null
      val quoteArr = res0.optJSONObject("indicators")?.optJSONArray("quote") ?: return@runCatching null
      if (quoteArr.length() == 0) return@runCatching null
      val quote0 = quoteArr.getJSONObject(0)
      val closes = quote0.optJSONArray("close")
      val opens = quote0.optJSONArray("open")
      val highs = quote0.optJSONArray("high")
      val lows = quote0.optJSONArray("low")

      val timestampsMs = List(timestamps.length()) { i ->
        val tsSec = timestamps.optLong(i, 0L)
        if (tsSec > 0L) tsSec * 1000L else 0L
      }
      val closeList = List(timestamps.length()) { i ->
        closes?.optDouble(i, Double.NaN)?.takeIf { it.isFinite() }
      }
      val openList = List(timestamps.length()) { i ->
        opens?.optDouble(i, Double.NaN)?.takeIf { it.isFinite() }
      }
      val highList = List(timestamps.length()) { i ->
        highs?.optDouble(i, Double.NaN)?.takeIf { it.isFinite() }
      }
      val lowList = List(timestamps.length()) { i ->
        lows?.optDouble(i, Double.NaN)?.takeIf { it.isFinite() }
      }
      val meta = res0.optJSONObject("meta")
      // NEVER use chartPreviousClose (which is the close before the entire 5d/1mo chart range, not previous day close).
      val metaPrevClose = meta?.optDouble(
        "previousClose",
        meta.optDouble("regularMarketPreviousClose", Double.NaN),
      )?.takeIf { it.isFinite() }
      val metaDayHigh = meta?.optDouble("regularMarketDayHigh", Double.NaN)?.takeIf { it.isFinite() && it in minPrice..maxPrice }
      val metaDayLow = meta?.optDouble("regularMarketDayLow", Double.NaN)?.takeIf { it.isFinite() && it in minPrice..maxPrice }

      GoldSilverMath.buildWeeklyHistoryFromBars(
        timestampsMs = timestampsMs,
        closes = closeList,
        opens = openList,
        metaPrevClose = metaPrevClose,
        minPrice = minPrice,
        maxPrice = maxPrice,
        source = tickerSource,
        isFuturesBasis = isFuturesBasis,
        minSpanMs = minSpanMs,
        highs = highList,
        lows = lowList,
        filterToMarketOpen = false,
      )?.let { built ->
        val resolvedDayHigh = listOfNotNull(built.dayHighUsd, metaDayHigh).maxOrNull()
        val resolvedDayLow = listOfNotNull(built.dayLowUsd, metaDayLow).minOrNull()
        built.copy(dayHighUsd = resolvedDayHigh, dayLowUsd = resolvedDayLow)
      }
    }.getOrNull()

    fun parseCoinGeckoWeeklyHistory(
      body: String,
      symbol: String,
      source: String,
      minSpanMs: Long = 6L * 3600_000L,
    ): WeeklyChartHistory? = runCatching {
      val (minPrice, maxPrice) = if (symbol == "XAU") 300.0 to 30000.0 else 3.0 to 1500.0
      val json = JSONObject(body)
      val prices = json.optJSONArray("prices") ?: return@runCatching null
      val timestampsMs = ArrayList<Long>(prices.length())
      val closeList = ArrayList<Double?>(prices.length())
      for (i in 0 until prices.length()) {
        val entry = prices.optJSONArray(i) ?: continue
        timestampsMs.add(entry.optLong(0, 0L))
        closeList.add(entry.optDouble(1, Double.NaN).takeIf { it.isFinite() })
      }
      GoldSilverMath.buildWeeklyHistoryFromBars(
        timestampsMs = timestampsMs,
        closes = closeList,
        opens = emptyList(),
        metaPrevClose = null,
        minPrice = minPrice,
        maxPrice = maxPrice,
        source = source,
        isFuturesBasis = false,
        minSpanMs = minSpanMs,
        filterToMarketOpen = true,
      )
    }.getOrNull()

    fun parseBinanceKlines(
      body: String,
      symbol: String,
      source: String,
      minSpanMs: Long = 6L * 3600_000L,
    ): WeeklyChartHistory? = runCatching {
      val (minPrice, maxPrice) = if (symbol == "XAU") 300.0 to 30000.0 else 3.0 to 1500.0
      val arr = JSONArray(body)
      val timestampsMs = ArrayList<Long>(arr.length())
      val opens = ArrayList<Double?>(arr.length())
      val highs = ArrayList<Double?>(arr.length())
      val lows = ArrayList<Double?>(arr.length())
      val closes = ArrayList<Double?>(arr.length())
      for (i in 0 until arr.length()) {
        val bar = arr.optJSONArray(i) ?: continue
        val openTimeMs = bar.optLong(0, 0L)
        val openPx = bar.optString(1).toDoubleOrNull()?.takeIf { it.isFinite() }
        val highPx = bar.optString(2).toDoubleOrNull()?.takeIf { it.isFinite() }
        val lowPx = bar.optString(3).toDoubleOrNull()?.takeIf { it.isFinite() }
        val closePx = bar.optString(4).toDoubleOrNull()?.takeIf { it.isFinite() }
        timestampsMs.add(openTimeMs)
        opens.add(openPx)
        highs.add(highPx)
        lows.add(lowPx)
        closes.add(closePx)
      }
      GoldSilverMath.buildWeeklyHistoryFromBars(
        timestampsMs = timestampsMs,
        closes = closes,
        opens = opens,
        metaPrevClose = null,
        minPrice = minPrice,
        maxPrice = maxPrice,
        source = source,
        isFuturesBasis = true,
        minSpanMs = minSpanMs,
        highs = highs,
        lows = lows,
        filterToMarketOpen = true,
      )
    }.getOrNull()
  }

  suspend fun loadCachedSnapshot(): CachedMarketSnapshot = withContext(Dispatchers.IO) {
    // Prefer DataStore backup, fall back to cacheDir JSON file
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
    c.goldPrevCloseUsd?.takeIf { it.isFinite() }?.let { put("goldPrevCloseUsd", it) }
    c.silverPrevCloseUsd?.takeIf { it.isFinite() }?.let { put("silverPrevCloseUsd", it) }
    c.goldOpenUsd?.takeIf { it.isFinite() }?.let { put("goldOpenUsd", it) }
    c.silverOpenUsd?.takeIf { it.isFinite() }?.let { put("silverOpenUsd", it) }
    c.usdToIqdApi?.takeIf { it.isFinite() }?.let { put("usdToIqdApi", it) }
    c.goldSource?.let { put("goldSource", it) }
    c.silverSource?.let { put("silverSource", it) }
    put("fetchedAtMillis", c.fetchedAtMillis)
    put("fetchedAtFormatted", c.fetchedAtFormatted)
  }

  private fun decodeCachedSnapshot(o: JSONObject): CachedMarketSnapshot = CachedMarketSnapshot(
    goldOzUsd = o.optDouble("goldOzUsd", Double.NaN).takeIf { it.isFinite() && it > 0.0 },
    silverOzUsd = o.optDouble("silverOzUsd", Double.NaN).takeIf { it.isFinite() && it > 0.0 },
    goldPrevCloseUsd = o.optDouble("goldPrevCloseUsd", Double.NaN).takeIf { it.isFinite() && it > 0.0 },
    silverPrevCloseUsd = o.optDouble("silverPrevCloseUsd", Double.NaN).takeIf { it.isFinite() && it > 0.0 },
    goldOpenUsd = o.optDouble("goldOpenUsd", Double.NaN).takeIf { it.isFinite() && it > 0.0 },
    silverOpenUsd = o.optDouble("silverOpenUsd", Double.NaN).takeIf { it.isFinite() && it > 0.0 },
    usdToIqdApi = o.optDouble("usdToIqdApi", Double.NaN).takeIf { it.isFinite() && it > 100.0 },
    goldSource = o.optString("goldSource").takeIf { it.isNotBlank() },
    silverSource = o.optString("silverSource").takeIf { it.isNotBlank() },
    fetchedAtMillis = o.optLong("fetchedAtMillis", 0L),
    fetchedAtFormatted = o.optString("fetchedAtFormatted", ""),
  )

  private fun encodeState(s: PersistedAppState): JSONObject = JSONObject().apply {
    put("activeMetal", s.activeMetal.name)
    put("autoSync", s.autoSync)
    put("pollSec", s.pollSec)
    put("chartTimeframe", s.chartTimeframe.name)
    put("chartBaseline", s.chartBaseline.name)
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
    put("prevCloseOzInput", m.prevCloseOzInput)
    put("prevCloseAuto", m.prevCloseAuto)
    put("weeklyPrevCloseOzInput", m.weeklyPrevCloseOzInput)
    put("weeklyPrevCloseAuto", m.weeklyPrevCloseAuto)
    put("cmpGradeVal", m.cmpGradeVal)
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
    put("dayKey", m.dayKey)
    m.openOz?.takeIf { it.isFinite() }?.let { put("openOz", it) }
    m.highOz?.takeIf { it.isFinite() }?.let { put("highOz", it) }
    m.lowOz?.takeIf { it.isFinite() }?.let { put("lowOz", it) }
    m.lastSeenOz?.takeIf { it.isFinite() }?.let { put("lastSeenOz", it) }
    m.marketBidUsd?.takeIf { it.isFinite() }?.let { put("marketBidUsd", it) }
    m.marketAskUsd?.takeIf { it.isFinite() }?.let { put("marketAskUsd", it) }
    val arr = JSONArray()
    m.series.forEach { pt ->
      if (pt.priceUsd.isFinite()) {
        arr.put(JSONObject().apply {
          put("p", pt.priceUsd)
          put("t", pt.timestampMs)
        })
      }
    }
    put("series", arr)
    put("weekKey", m.weekKey)
    m.weeklyOpenOz?.takeIf { it.isFinite() }?.let { put("weeklyOpenOz", it) }
    m.weeklyPrevCloseOz?.takeIf { it.isFinite() }?.let { put("weeklyPrevCloseOz", it) }
    m.weeklyHighOz?.takeIf { it.isFinite() }?.let { put("weeklyHighOz", it) }
    m.weeklyLowOz?.takeIf { it.isFinite() }?.let { put("weeklyLowOz", it) }
    val weeklyArr = JSONArray()
    m.weeklySeries.forEach { pt ->
      if (pt.priceUsd.isFinite()) {
        weeklyArr.put(JSONObject().apply {
          put("p", pt.priceUsd)
          put("t", pt.timestampMs)
        })
      }
    }
    put("weeklySeries", weeklyArr)
    put("weeklyHistorySource", m.weeklyHistorySource)
    put("weeklyHistorySyncedAtMs", m.weeklyHistorySyncedAtMs)
    val intradayArr = JSONArray()
    m.intradaySeries.forEach { pt ->
      if (pt.priceUsd.isFinite()) {
        intradayArr.put(JSONObject().apply {
          put("p", pt.priceUsd)
          put("t", pt.timestampMs)
        })
      }
    }
    put("intradaySeries", intradayArr)
    put("intradayHistorySource", m.intradayHistorySource)
    put("intradayHistorySyncedAtMs", m.intradayHistorySyncedAtMs)
  }

  private fun decodeState(o: JSONObject): PersistedAppState {
    val active = enumValueOr(o.optString("activeMetal"), MetalType.GOLD)
    val poll = o.optInt("pollSec", 5).let { if (it == 1 || it == 5) it else 5 }
    val tf = enumValueOr(o.optString("chartTimeframe"), ChartTimeframe.LIVE)
    val base = enumValueOr(o.optString("chartBaseline"), ChartBaseline.OPEN)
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
      autoSync = o.optBoolean("autoSync", true),
      pollSec = poll,
      chartTimeframe = tf,
      chartBaseline = base,
      fxAuto = o.optBoolean("fxAuto", true),
      fxSource = fxSrc,
      lastSyncTime = o.optString("lastSyncTime", ""),
      fxInput = fxIn,
      fxApiRate = o.optString("fxApiRate", ""),
      gold = o.optJSONObject("gold")?.let { decodeMetalState(it, MetalType.GOLD) }
        ?: MetalState(cmpGradeVal = MetalType.GOLD.defaultCmpGrade, gradeVal = MetalType.GOLD.defaultGrade),
      silver = o.optJSONObject("silver")?.let { decodeMetalState(it, MetalType.SILVER) }
        ?: MetalState(cmpGradeVal = MetalType.SILVER.defaultCmpGrade, gradeVal = MetalType.SILVER.defaultGrade),
      savedValuations = savedList,
    )
  }

  private fun decodeMetalState(o: JSONObject, metal: MetalType): MetalState {
    val arr = o.optJSONArray("series")
    val series = buildList {
      if (arr != null) {
        for (i in 0 until arr.length()) {
          val item = arr.optJSONObject(i) ?: continue
          val p = item.optDouble("p", Double.NaN)
          val t = item.optLong("t", 0L)
          if (p.isFinite() && p > 0.0 && t > 0L) add(PricePoint(p, t))
        }
      }
    }
    val weeklyArr = o.optJSONArray("weeklySeries")
    val weeklySeries = buildList {
      if (weeklyArr != null) {
        for (i in 0 until weeklyArr.length()) {
          val item = weeklyArr.optJSONObject(i) ?: continue
          val p = item.optDouble("p", Double.NaN)
          val t = item.optLong("t", 0L)
          if (p.isFinite() && p > 0.0 && t > 0L) add(PricePoint(p, t))
        }
      }
    }
    val intradayArr = o.optJSONArray("intradaySeries")
    val intradaySeries = buildList {
      if (intradayArr != null) {
        for (i in 0 until intradayArr.length()) {
          val item = intradayArr.optJSONObject(i) ?: continue
          val p = item.optDouble("p", Double.NaN)
          val t = item.optLong("t", 0L)
          if (p.isFinite() && p > 0.0 && t > 0L) add(PricePoint(p, t))
        }
      }
    }
    val allowedGrades = metal.grades.mapTo(HashSet()) { it.value }
    val rawCmpGrade = o.optString("cmpGradeVal")
    val rawPieceGrade = o.optString("gradeVal")
    return MetalState(
      ozInput = o.optString("ozInput", ""),
      prevCloseOzInput = o.optString("prevCloseOzInput", ""),
      prevCloseAuto = o.optBoolean("prevCloseAuto", true),
      weeklyPrevCloseOzInput = o.optString("weeklyPrevCloseOzInput", ""),
      weeklyPrevCloseAuto = o.optBoolean("weeklyPrevCloseAuto", true),
      cmpGradeVal = if (rawCmpGrade in allowedGrades) rawCmpGrade else metal.defaultCmpGrade,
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
      dayKey = o.optString("dayKey", ""),
      openOz = o.optDouble("openOz", Double.NaN).takeIf { it.isFinite() && it > 0.0 },
      highOz = o.optDouble("highOz", Double.NaN).takeIf { it.isFinite() && it > 0.0 },
      lowOz = o.optDouble("lowOz", Double.NaN).takeIf { it.isFinite() && it > 0.0 },
      lastSeenOz = o.optDouble("lastSeenOz", Double.NaN).takeIf { it.isFinite() && it > 0.0 },
      marketBidUsd = o.optDouble("marketBidUsd", Double.NaN).takeIf { it.isFinite() && it > 0.0 },
      marketAskUsd = o.optDouble("marketAskUsd", Double.NaN).takeIf { it.isFinite() && it > 0.0 },
      series = series,
      weekKey = o.optString("weekKey", ""),
      weeklyOpenOz = o.optDouble("weeklyOpenOz", Double.NaN).takeIf { it.isFinite() && it > 0.0 },
      weeklyPrevCloseOz = o.optDouble("weeklyPrevCloseOz", Double.NaN).takeIf { it.isFinite() && it > 0.0 },
      weeklyHighOz = o.optDouble("weeklyHighOz", Double.NaN).takeIf { it.isFinite() && it > 0.0 },
      weeklyLowOz = o.optDouble("weeklyLowOz", Double.NaN).takeIf { it.isFinite() && it > 0.0 },
      weeklySeries = weeklySeries,
      weeklyHistorySource = o.optString("weeklyHistorySource", ""),
      weeklyHistorySyncedAtMs = o.optLong("weeklyHistorySyncedAtMs", 0L),
      intradaySeries = intradaySeries,
      intradayHistorySource = o.optString("intradayHistorySource", ""),
      intradayHistorySyncedAtMs = o.optLong("intradayHistorySyncedAtMs", 0L),
    )
  }

  private inline fun <reified T : Enum<T>> enumValueOr(name: String?, fallback: T): T {
    if (name.isNullOrBlank()) return fallback
    return runCatching { enumValueOf<T>(name) }.getOrElse { fallback }
  }
}
