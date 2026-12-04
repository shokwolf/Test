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
import com.example.model.WeightUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

private val Context.calcDataStore: DataStore<Preferences> by preferencesDataStore(name = "gold_silver_calc_v1")

class MetalPriceRepository(private val context: Context) {

  private val stateKey = stringPreferencesKey("persisted_state_json")
  private val priceCacheKey = stringPreferencesKey("price_cache_snapshot_json")
  private val cacheFile: File by lazy { File(context.cacheDir, "last_market_prices_cache.json") }

  private val httpClient: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(3500, TimeUnit.MILLISECONDS)
    .readTimeout(3500, TimeUnit.MILLISECONDS)
    .writeTimeout(3500, TimeUnit.MILLISECONDS)
    .build()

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

  suspend fun fetchMetalQuote(symbol: String): MetalQuote? = withContext(Dispatchers.IO) {
    val (minPrice, maxPrice) = if (symbol == "XAU") 300.0 to 30000.0 else 3.0 to 1500.0
    fun isOk(p: Double?): Boolean = p != null && p.isFinite() && p in minPrice..maxPrice

    // Source 1: gold-api.com
    getBody("https://api.gold-api.com/price/$symbol")?.let { body ->
      runCatching {
        val json = JSONObject(body)
        val p1 = json.optDouble("price", Double.NaN)
        if (isOk(p1)) {
          val prev = json.optDouble("prev_close_price", json.optDouble("prevClose", Double.NaN))
            .takeIf { it.isFinite() && it > 0.0 }
          val open = json.optDouble("open_price", json.optDouble("open", Double.NaN))
            .takeIf { it.isFinite() && it > 0.0 }
          return@withContext MetalQuote(priceUsd = p1, prevCloseUsd = prev, openUsd = open, source = "gold-api")
        }
      }
    }

    // Source 2: Swissquote BBO feed
    getBody("https://forex-data-feed.swissquote.com/public-quotes/bboquotes/instrument/$symbol/USD")?.let { body ->
      runCatching {
        val arr = JSONArray(body)
        if (arr.length() > 0) {
          val prices = arr.getJSONObject(0).optJSONArray("spreadProfilePrices")
          if (prices != null && prices.length() > 0) {
            val sp = prices.getJSONObject(0)
            val bid = sp.optDouble("bid", Double.NaN)
            val ask = sp.optDouble("ask", Double.NaN)
            val mid = (bid + ask) / 2.0
            if (isOk(mid)) {
              return@withContext MetalQuote(priceUsd = mid, source = "swissquote")
            }
          }
        }
      }
    }

    // Source 3: goldprice.org
    getBody("https://data-asg.goldprice.org/dbXRates/USD")?.let { body ->
      runCatching {
        val json = JSONObject(body)
        val items = json.optJSONArray("items")
        if (items != null && items.length() > 0) {
          val item = items.getJSONObject(0)
          val p3 = item.optDouble(if (symbol == "XAU") "xauPrice" else "xagPrice", Double.NaN)
          if (isOk(p3)) {
            val prev = item.optDouble(if (symbol == "XAU") "xauClose" else "xagClose", Double.NaN)
              .takeIf { it.isFinite() && it > 0.0 }
            return@withContext MetalQuote(priceUsd = p3, prevCloseUsd = prev, source = "goldprice")
          }
        }
      }
    }

    null
  }

  suspend fun fetchUsdToIqdRate(): Double? = withContext(Dispatchers.IO) {
    getBody("https://open.er-api.com/v6/latest/USD")?.let { body ->
      runCatching {
        val json = JSONObject(body)
        val rates = json.optJSONObject("rates") ?: return@let null
        val iqd = rates.optDouble("IQD", Double.NaN)
        if (iqd.isFinite() && iqd > 100.0) iqd else null
      }.getOrNull()
    }
  }

  private fun getBody(url: String): String? {
    val req = Request.Builder()
      .url(url)
      .header("Cache-Control", "no-cache")
      .header("Accept", "application/json")
      .build()
    return runCatching {
      httpClient.newCall(req).execute().use { resp ->
        if (resp.isSuccessful) resp.body?.string() else null
      }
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
    c.goldOzUsd?.let { put("goldOzUsd", it) }
    c.silverOzUsd?.let { put("silverOzUsd", it) }
    c.goldPrevCloseUsd?.let { put("goldPrevCloseUsd", it) }
    c.silverPrevCloseUsd?.let { put("silverPrevCloseUsd", it) }
    c.goldOpenUsd?.let { put("goldOpenUsd", it) }
    c.silverOpenUsd?.let { put("silverOpenUsd", it) }
    c.usdToIqdApi?.let { put("usdToIqdApi", it) }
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
    put("cmpGradeVal", m.cmpGradeVal)
    put("wtInput", m.wtInput)
    put("weightUnit", m.weightUnit.name)
    put("gradeVal", m.gradeVal)
    put("makingFeeInput", m.makingFeeInput)
    put("makingType", m.makingType.name)
    put("makingCurrency", m.makingCurrency.name)
    put("taxInput", m.taxInput)
    put("budgetInput", m.budgetInput)
    put("budgetCurrency", m.budgetCurrency.name)
    put("dayKey", m.dayKey)
    m.openOz?.let { put("openOz", it) }
    m.highOz?.let { put("highOz", it) }
    m.lowOz?.let { put("lowOz", it) }
    m.lastSeenOz?.let { put("lastSeenOz", it) }
    val arr = JSONArray()
    m.series.forEach { pt ->
      arr.put(JSONObject().apply {
        put("p", pt.priceUsd)
        put("t", pt.timestampMs)
      })
    }
    put("series", arr)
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
    return MetalState(
      ozInput = o.optString("ozInput", ""),
      prevCloseOzInput = o.optString("prevCloseOzInput", ""),
      prevCloseAuto = o.optBoolean("prevCloseAuto", true),
      cmpGradeVal = o.optString("cmpGradeVal").ifBlank { metal.defaultCmpGrade },
      wtInput = o.optString("wtInput", ""),
      weightUnit = enumValueOr(o.optString("weightUnit"), WeightUnit.GRAM),
      gradeVal = o.optString("gradeVal").ifBlank { metal.defaultGrade },
      makingFeeInput = o.optString("makingFeeInput", ""),
      makingType = enumValueOr(o.optString("makingType"), MakingType.PER_GRAM),
      makingCurrency = enumValueOr(o.optString("makingCurrency"), MakingCurrency.USD),
      taxInput = o.optString("taxInput", ""),
      budgetInput = o.optString("budgetInput", ""),
      budgetCurrency = enumValueOr(o.optString("budgetCurrency"), MakingCurrency.IQD),
      dayKey = o.optString("dayKey", ""),
      openOz = o.optDouble("openOz", Double.NaN).takeIf { it.isFinite() && it > 0.0 },
      highOz = o.optDouble("highOz", Double.NaN).takeIf { it.isFinite() && it > 0.0 },
      lowOz = o.optDouble("lowOz", Double.NaN).takeIf { it.isFinite() && it > 0.0 },
      lastSeenOz = o.optDouble("lastSeenOz", Double.NaN).takeIf { it.isFinite() && it > 0.0 },
      series = series,
    )
  }

  private inline fun <reified T : Enum<T>> enumValueOr(name: String?, fallback: T): T {
    if (name.isNullOrBlank()) return fallback
    return runCatching { enumValueOf<T>(name) }.getOrElse { fallback }
  }
}
