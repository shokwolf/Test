package com.example.data

import com.example.model.MetalQuote
import com.example.model.MetalType
import com.example.model.OhlcBar
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject

data class TradingViewTick(
  val tvSymbol: String,
  val metal: MetalType?,
  val isFxUsdIqd: Boolean = false,
  val priceUsd: Double,
  val bidUsd: Double? = null,
  val askUsd: Double? = null,
  val openUsd: Double? = null,
  val highUsd: Double? = null,
  val lowUsd: Double? = null,
  val prevCloseUsd: Double? = null,
  val changePct: Double? = null,
  val isPrimaryOanda: Boolean = false,
  val timestampMs: Long = System.currentTimeMillis(),
)

data class TradingViewScannerSnapshot(
  val gold: MetalQuote? = null,
  val silver: MetalQuote? = null,
  val goldOhlc: OhlcBar? = null,
  val silverOhlc: OhlcBar? = null,
  val usdToIqd: Double? = null,
  val goldSource: String? = null,
  val silverSource: String? = null,
)

data class TradingViewSeriesUpdate(
  val tvSymbol: String,
  val wsResolution: String,
  val bars: List<OhlcBar>,
  val isSnapshot: Boolean,
  val source: String,
)

data class QuoteFieldState(
  val lp: Double? = null,
  val bid: Double? = null,
  val ask: Double? = null,
  val open: Double? = null,
  val high: Double? = null,
  val low: Double? = null,
  val prevClose: Double? = null,
  val chp: Double? = null,
)

internal data class ScannerRowInput(
  val symbol: String,
  val close: Double,
  val bid: Double? = null,
  val ask: Double? = null,
  val open: Double? = null,
  val high: Double? = null,
  val low: Double? = null,
)

internal object TradingViewProtocol {
  val WATCHED_SYMBOLS = listOf(
    "OANDA:XAUUSD",
    "OANDA:XAGUSD",
    "TVC:GOLD",
    "TVC:SILVER",
    "FX_IDC:USDIQD",
  )

  private fun jsonEscape(value: String): String = buildString(value.length + 4) {
    append('"')
    for (ch in value) {
      when (ch) {
        '"' -> append("\\\"")
        '\\' -> append("\\\\")
        '\n' -> append("\\n")
        '\r' -> append("\\r")
        '\t' -> append("\\t")
        else -> append(ch)
      }
    }
    append('"')
  }

  private fun encodeJsonValue(v: Any?): String = when (v) {
    null -> "null"
    is String -> jsonEscape(v)
    is Number, is Boolean -> v.toString()
    else -> jsonEscape(v.toString())
  }

  fun encodePacket(payload: String): String = "~m~${payload.length}~m~$payload"

  fun encodeCommand(method: String, params: List<Any>): String {
    val json = buildString(96) {
      append("{\"m\":")
      append(jsonEscape(method))
      append(",\"p\":[")
      params.forEachIndexed { idx, p ->
        if (idx > 0) append(',')
        append(encodeJsonValue(p))
      }
      append("]}")
    }
    return encodePacket(json)
  }

  fun decodeFrames(raw: String): List<String> {
    if (raw.isEmpty()) return emptyList()
    val frames = ArrayList<String>(4)
    var cursor = 0
    val total = raw.length
    while (cursor < total) {
      val headerStart = raw.indexOf("~m~", cursor)
      if (headerStart == -1) break
      val lenStart = headerStart + 3
      val headerEnd = raw.indexOf("~m~", lenStart)
      if (headerEnd == -1) break
      val lenStr = raw.substring(lenStart, headerEnd)
      val payloadLen = lenStr.toIntOrNull()
      if (payloadLen == null || payloadLen < 0) {
        cursor = headerEnd + 3
        continue
      }
      val payloadStart = headerEnd + 3
      val payloadEnd = min(payloadStart + payloadLen, total)
      if (payloadEnd > payloadStart) {
        frames.add(raw.substring(payloadStart, payloadEnd))
      }
      cursor = payloadEnd
    }
    return frames
  }

  fun mergeQuotePatch(
    symbol: String,
    patch: QuoteFieldState,
    accumulator: MutableMap<String, QuoteFieldState>,
    nowMs: Long = System.currentTimeMillis(),
  ): TradingViewTick? {
    val prev = accumulator[symbol] ?: QuoteFieldState()
    val updated = QuoteFieldState(
      lp = patch.lp?.takeIf { it.isFinite() && it > 0.0 } ?: prev.lp,
      bid = patch.bid?.takeIf { it.isFinite() && it > 0.0 } ?: prev.bid,
      ask = patch.ask?.takeIf { it.isFinite() && it > 0.0 } ?: prev.ask,
      open = patch.open?.takeIf { it.isFinite() && it > 0.0 } ?: prev.open,
      high = patch.high?.takeIf { it.isFinite() && it > 0.0 } ?: prev.high,
      low = patch.low?.takeIf { it.isFinite() && it > 0.0 } ?: prev.low,
      prevClose = patch.prevClose?.takeIf { it.isFinite() && it > 0.0 } ?: prev.prevClose,
      chp = patch.chp?.takeIf { it.isFinite() } ?: prev.chp,
    )
    accumulator[symbol] = updated

    val midFromBbo = if (updated.bid != null && updated.ask != null) {
      (updated.bid + updated.ask) / 2.0
    } else null
    val effectivePrice = updated.lp ?: midFromBbo ?: return null

    val isGold = symbol == "OANDA:XAUUSD" || symbol == "TVC:GOLD"
    val isSilver = symbol == "OANDA:XAGUSD" || symbol == "TVC:SILVER"
    val isFx = symbol == "FX_IDC:USDIQD"
    val metal = when {
      isGold -> MetalType.GOLD
      isSilver -> MetalType.SILVER
      else -> null
    }

    val sane = when {
      metal == MetalType.GOLD -> effectivePrice in 300.0..30000.0
      metal == MetalType.SILVER -> effectivePrice in 3.0..1500.0
      isFx -> effectivePrice in 100.0..20000.0
      else -> false
    }
    if (!sane) return null

    return TradingViewTick(
      tvSymbol = symbol,
      metal = metal,
      isFxUsdIqd = isFx,
      priceUsd = effectivePrice,
      bidUsd = updated.bid,
      askUsd = updated.ask,
      openUsd = updated.open,
      highUsd = updated.high,
      lowUsd = updated.low,
      prevCloseUsd = updated.prevClose,
      changePct = updated.chp,
      isPrimaryOanda = symbol.startsWith("OANDA:"),
      timestampMs = nowMs,
    )
  }

  fun mergeQuoteFields(
    symbol: String,
    vObj: JSONObject,
    accumulator: MutableMap<String, QuoteFieldState>,
    nowMs: Long = System.currentTimeMillis(),
  ): TradingViewTick? {
    fun optFinite(key: String): Double? {
      if (!vObj.has(key) || vObj.isNull(key)) return null
      val d = vObj.optDouble(key, Double.NaN)
      return d.takeIf { it.isFinite() }
    }
    return mergeQuotePatch(
      symbol = symbol,
      patch = QuoteFieldState(
        lp = optFinite("lp"),
        bid = optFinite("bid"),
        ask = optFinite("ask"),
        open = optFinite("open_price"),
        high = optFinite("high_price"),
        low = optFinite("low_price"),
        prevClose = optFinite("prev_close_price"),
        chp = optFinite("chp"),
      ),
      accumulator = accumulator,
      nowMs = nowMs,
    )
  }

  fun parseChartBarsRows(
    rows: List<DoubleArray>,
    minPrice: Double,
    maxPrice: Double,
  ): List<OhlcBar> {
    if (rows.isEmpty()) return emptyList()
    val parsed = ArrayList<OhlcBar>(rows.size)
    for (v in rows) {
      if (v.size < 5) continue
      val tsSec = v[0]
      val open = v[1]
      val high = v[2]
      val low = v[3]
      val close = v[4]
      if (!tsSec.isFinite() || tsSec <= 0.0) continue
      if (!open.isFinite() || !high.isFinite() || !low.isFinite() || !close.isFinite()) continue
      if (open !in minPrice..maxPrice || high !in minPrice..maxPrice || low !in minPrice..maxPrice || close !in minPrice..maxPrice) continue
      if (high < low) continue
      parsed.add(
        OhlcBar(
          openUsd = open,
          highUsd = max(high, max(open, close)),
          lowUsd = min(low, min(open, close)),
          closeUsd = close,
          timestampMs = (tsSec * 1000.0).toLong(),
        ),
      )
    }
    return parsed.sortedBy { it.timestampMs }
  }

  fun parseChartBarsPayload(
    seriesObj: JSONObject?,
    minPrice: Double,
    maxPrice: Double,
  ): List<OhlcBar> {
    if (seriesObj == null) return emptyList()
    val sArr = seriesObj.optJSONArray("s") ?: return emptyList()
    if (sArr.length() == 0) return emptyList()
    val rows = ArrayList<DoubleArray>(sArr.length())
    for (i in 0 until sArr.length()) {
      val item = sArr.optJSONObject(i) ?: continue
      val v = item.optJSONArray("v") ?: continue
      if (v.length() < 5) continue
      rows.add(
        doubleArrayOf(
          v.optDouble(0, Double.NaN),
          v.optDouble(1, Double.NaN),
          v.optDouble(2, Double.NaN),
          v.optDouble(3, Double.NaN),
          v.optDouble(4, Double.NaN),
        ),
      )
    }
    return parseChartBarsRows(rows, minPrice, maxPrice)
  }

  fun buildScannerSnapshot(
    rows: List<ScannerRowInput>,
    nowMs: Long = System.currentTimeMillis(),
  ): TradingViewScannerSnapshot {
    var oandaGold: Pair<MetalQuote, OhlcBar?>? = null
    var tvcGold: Pair<MetalQuote, OhlcBar?>? = null
    var oandaSilver: Pair<MetalQuote, OhlcBar?>? = null
    var tvcSilver: Pair<MetalQuote, OhlcBar?>? = null
    var fxUsdIqd: Double? = null

    for (row in rows) {
      val close = row.close.takeIf { it.isFinite() && it > 0.0 } ?: continue
      val bid = row.bid?.takeIf { it.isFinite() && it > 0.0 }
      val ask = row.ask?.takeIf { it.isFinite() && it > 0.0 }
      val open = row.open?.takeIf { it.isFinite() && it > 0.0 }
      val high = row.high?.takeIf { it.isFinite() && it > 0.0 }
      val low = row.low?.takeIf { it.isFinite() && it > 0.0 }

      val ohlc = if (open != null && high != null && low != null && high >= low) {
        OhlcBar(
          openUsd = open,
          highUsd = max(high, close),
          lowUsd = min(low, close),
          closeUsd = close,
          timestampMs = nowMs,
        )
      } else null

      when (row.symbol) {
        "OANDA:XAUUSD" -> if (close in 300.0..30000.0) {
          oandaGold = MetalQuote(priceUsd = close, bidUsd = bid, askUsd = ask, source = "TradingView (OANDA:XAUUSD)") to ohlc
        }
        "TVC:GOLD" -> if (close in 300.0..30000.0) {
          tvcGold = MetalQuote(priceUsd = close, bidUsd = bid, askUsd = ask, source = "TradingView (TVC:GOLD)") to ohlc
        }
        "OANDA:XAGUSD" -> if (close in 3.0..1500.0) {
          oandaSilver = MetalQuote(priceUsd = close, bidUsd = bid, askUsd = ask, source = "TradingView (OANDA:XAGUSD)") to ohlc
        }
        "TVC:SILVER" -> if (close in 3.0..1500.0) {
          tvcSilver = MetalQuote(priceUsd = close, bidUsd = bid, askUsd = ask, source = "TradingView (TVC:SILVER)") to ohlc
        }
        "FX_IDC:USDIQD" -> if (close in 100.0..20000.0) {
          fxUsdIqd = close
        }
      }
    }

    val bestGold = oandaGold ?: tvcGold
    val bestSilver = oandaSilver ?: tvcSilver
    return TradingViewScannerSnapshot(
      gold = bestGold?.first,
      silver = bestSilver?.first,
      goldOhlc = bestGold?.second,
      silverOhlc = bestSilver?.second,
      usdToIqd = fxUsdIqd,
      goldSource = bestGold?.first?.source,
      silverSource = bestSilver?.first?.source,
    )
  }

  fun parseScannerResponse(jsonText: String, nowMs: Long = System.currentTimeMillis()): TradingViewScannerSnapshot {
    val root = runCatching { JSONObject(jsonText) }.getOrNull() ?: return TradingViewScannerSnapshot()
    val dataArr = root.optJSONArray("data") ?: return TradingViewScannerSnapshot()
    val rows = ArrayList<ScannerRowInput>(dataArr.length())
    for (i in 0 until dataArr.length()) {
      val row = dataArr.optJSONObject(i) ?: continue
      val sym = row.optString("s")
      val d = row.optJSONArray("d") ?: continue
      if (d.length() < 2) continue
      val close = d.optDouble(1, Double.NaN)
      if (!close.isFinite() || close <= 0.0) continue
      rows.add(
        ScannerRowInput(
          symbol = sym,
          close = close,
          bid = if (d.length() > 2) d.optDouble(2, Double.NaN).takeIf { it.isFinite() } else null,
          ask = if (d.length() > 3) d.optDouble(3, Double.NaN).takeIf { it.isFinite() } else null,
          open = if (d.length() > 4) d.optDouble(4, Double.NaN).takeIf { it.isFinite() } else null,
          high = if (d.length() > 5) d.optDouble(5, Double.NaN).takeIf { it.isFinite() } else null,
          low = if (d.length() > 6) d.optDouble(6, Double.NaN).takeIf { it.isFinite() } else null,
        ),
      )
    }
    return buildScannerSnapshot(rows, nowMs)
  }
}

class TradingViewRealtimeClient(
  private val httpClient: OkHttpClient,
  private val wsClient: OkHttpClient,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val scannerJsonMedia = "application/json; charset=utf-8".toMediaType()
  private val sessionSeq = AtomicInteger(1)

  private val quoteFieldState = ConcurrentHashMap<String, QuoteFieldState>()
  private val pendingChartRequests = ConcurrentHashMap<String, PendingChartSeries>()
  private val activeChartSessions = ConcurrentHashMap<String, ActiveChartBinding>()

  private val _isConnected = MutableStateFlow(false)
  val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

  private val _liveTicks = MutableSharedFlow<TradingViewTick>(
    extraBufferCapacity = 128,
    onBufferOverflow = BufferOverflow.DROP_OLDEST,
  )
  val liveTicks: SharedFlow<TradingViewTick> = _liveTicks.asSharedFlow()

  private val _seriesUpdates = MutableSharedFlow<TradingViewSeriesUpdate>(
    extraBufferCapacity = 32,
    onBufferOverflow = BufferOverflow.DROP_OLDEST,
  )
  val seriesUpdates: SharedFlow<TradingViewSeriesUpdate> = _seriesUpdates.asSharedFlow()

  private val wsLock = Any()
  @Volatile private var activeSocket: WebSocket? = null
  @Volatile private var quoteSessionId: String = ""
  private val chartSessionBySymbol = ConcurrentHashMap<String, String>()
  @Volatile private var desiredRunning = false
  private var reconnectJob: Job? = null
  private var backoffMs = 500L

  private data class PendingChartSeries(
    val chartSessionId: String,
    val tvSymbol: String,
    val wsResolution: String,
    val minPrice: Double,
    val maxPrice: Double,
    val deferred: CompletableDeferred<List<OhlcBar>?>,
  )

  private data class ActiveChartBinding(
    val tvSymbol: String,
    val wsResolution: String,
    val minPrice: Double,
    val maxPrice: Double,
  )

  fun start() {
    desiredRunning = true
    synchronized(wsLock) {
      if (activeSocket != null) return
    }
    openWebSocketConnection()
  }

  fun stop() {
    desiredRunning = false
    reconnectJob?.cancel()
    reconnectJob = null
    synchronized(wsLock) {
      activeSocket?.close(1000, "Lifecycle pause")
      activeSocket = null
    }
    chartSessionBySymbol.clear()
    activeChartSessions.clear()
    pendingChartRequests.values.forEach { pending ->
      if (!pending.deferred.isCompleted) pending.deferred.complete(null)
    }
    pendingChartRequests.clear()
    _isConnected.value = false
  }

  fun reconnectNow() {
    desiredRunning = true
    backoffMs = 500L
    reconnectJob?.cancel()
    synchronized(wsLock) {
      activeSocket?.cancel()
      activeSocket = null
    }
    _isConnected.value = false
    openWebSocketConnection()
  }

  private fun openWebSocketConnection() {
    if (!desiredRunning) return
    val endpoints = listOf(
      "wss://data.tradingview.com/socket.io/websocket",
      "wss://prodata.tradingview.com/socket.io/websocket",
    )
    val url = endpoints[(sessionSeq.get() - 1) % endpoints.size]
    val req = Request.Builder()
      .url(url)
      .header("Origin", "https://s3.tradingview.com")
      .header("Referer", "https://www.tradingview.com/")
      .header(
        "User-Agent",
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
      )
      .build()

    val listener = object : WebSocketListener() {
      override fun onOpen(webSocket: WebSocket, response: Response) {
        synchronized(wsLock) {
          if (activeSocket != null && activeSocket !== webSocket) {
            webSocket.close(1000, "Superseded")
            return
          }
          activeSocket = webSocket
        }
        backoffMs = 500L
        _isConnected.value = true

        val qSession = "qs_calc_${sessionSeq.incrementAndGet()}"
        quoteSessionId = qSession

        webSocket.send(TradingViewProtocol.encodeCommand("set_auth_token", listOf("unauthorized_user_token")))
        webSocket.send(TradingViewProtocol.encodeCommand("quote_create_session", listOf(qSession)))
        webSocket.send(
          TradingViewProtocol.encodeCommand(
            "quote_set_fields",
            listOf(
              qSession,
              "lp",
              "bid",
              "ask",
              "open_price",
              "high_price",
              "low_price",
              "prev_close_price",
              "ch",
              "chp",
              "short_name",
              "exchange",
            ),
          ),
        )
        webSocket.send(
          TradingViewProtocol.encodeCommand(
            "quote_add_symbols",
            listOf(qSession) + TradingViewProtocol.WATCHED_SYMBOLS,
          ),
        )
      }

      override fun onMessage(webSocket: WebSocket, text: String) {
        val frames = TradingViewProtocol.decodeFrames(text)
        for (frame in frames) {
          if (frame.startsWith("~h~")) {
            webSocket.send(TradingViewProtocol.encodePacket(frame))
            continue
          }
          if (!frame.startsWith("{")) continue
          handleJsonFrame(frame)
        }
      }

      override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
        handleDisconnect(webSocket)
      }

      override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
        handleDisconnect(webSocket)
      }

      override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
        handleDisconnect(webSocket)
      }
    }

    synchronized(wsLock) {
      if (!desiredRunning) return
      activeSocket = wsClient.newWebSocket(req, listener)
    }
  }

  private fun handleDisconnect(socket: WebSocket) {
    synchronized(wsLock) {
      if (activeSocket === socket) {
        activeSocket = null
        _isConnected.value = false
      }
    }
    pendingChartRequests.values.forEach { pending ->
      if (!pending.deferred.isCompleted) pending.deferred.complete(null)
    }
    pendingChartRequests.clear()
    chartSessionBySymbol.clear()
    activeChartSessions.clear()

    if (desiredRunning) {
      scheduleReconnect()
    }
  }

  private fun scheduleReconnect() {
    if (reconnectJob?.isActive == true) return
    reconnectJob = scope.launch {
      val waitMs = backoffMs
      backoffMs = (backoffMs * 2L).coerceAtMost(8_000L)
      delay(waitMs)
      if (isActive && desiredRunning && activeSocket == null) {
        openWebSocketConnection()
      }
    }
  }

  private fun handleJsonFrame(frame: String) {
    val obj = runCatching { JSONObject(frame) }.getOrNull() ?: return
    val method = obj.optString("m")
    val pArr = obj.optJSONArray("p") ?: return

    when (method) {
      "qsd" -> {
        if (pArr.length() < 2) return
        val quoteObj = pArr.optJSONObject(1) ?: return
        val symbol = quoteObj.optString("n")
        val status = quoteObj.optString("s", "ok")
        if (symbol.isBlank() || status == "error") return
        val vObj = quoteObj.optJSONObject("v") ?: return
        val tick = TradingViewProtocol.mergeQuoteFields(symbol, vObj, quoteFieldState) ?: return
        _liveTicks.tryEmit(tick)
      }

      "timescale_update", "du" -> {
        if (pArr.length() < 2) return
        val chartSession = pArr.optString(0)
        val payloadObj = pArr.optJSONObject(1) ?: return
        val seriesObj = payloadObj.optJSONObject("sds_1") ?: run {
          val firstKey = payloadObj.keys().asSequence().firstOrNull() ?: return
          payloadObj.optJSONObject(firstKey)
        }

        val pending = pendingChartRequests[chartSession]
        val binding = activeChartSessions[chartSession] ?: pending?.let {
          ActiveChartBinding(it.tvSymbol, it.wsResolution, it.minPrice, it.maxPrice)
        } ?: return

        val bars = TradingViewProtocol.parseChartBarsPayload(seriesObj, binding.minPrice, binding.maxPrice)
        if (bars.isEmpty()) return

        if (pending != null && !pending.deferred.isCompleted) {
          pendingChartRequests.remove(chartSession)
          pending.deferred.complete(bars)
        }

        _seriesUpdates.tryEmit(
          TradingViewSeriesUpdate(
            tvSymbol = binding.tvSymbol,
            wsResolution = binding.wsResolution,
            bars = bars,
            isSnapshot = method == "timescale_update",
            source = "TradingView (${binding.tvSymbol})",
          ),
        )
      }

      "symbol_error", "series_error" -> {
        val chartSession = pArr.optString(0)
        pendingChartRequests.remove(chartSession)?.deferred?.complete(null)
      }
    }
  }

  suspend fun fetchChartSeries(
    tvSymbol: String,
    wsResolution: String,
    minPrice: Double,
    maxPrice: Double,
    timeoutMs: Long = 2200L,
  ): List<OhlcBar>? {
    val socket = activeSocket ?: run {
      start()
      // Give the socket a brief moment to complete TCP/TLS handshake
      var waited = 0L
      while (activeSocket == null && !_isConnected.value && waited < 900L) {
        delay(60L)
        waited += 60L
      }
      activeSocket
    } ?: return null

    if (!_isConnected.value) {
      var waited = 0L
      while (!_isConnected.value && waited < 700L) {
        delay(50L)
        waited += 50L
      }
      if (!_isConnected.value) return null
    }

    val prevChart = chartSessionBySymbol.remove(tvSymbol)
    if (prevChart != null) {
      activeChartSessions.remove(prevChart)
      pendingChartRequests.remove(prevChart)?.deferred?.complete(null)
      runCatching {
        socket.send(TradingViewProtocol.encodeCommand("chart_delete_session", listOf(prevChart)))
      }
    }

    val chartSession = "cs_calc_${sessionSeq.incrementAndGet()}"
    chartSessionBySymbol[tvSymbol] = chartSession
    val binding = ActiveChartBinding(tvSymbol, wsResolution, minPrice, maxPrice)
    activeChartSessions[chartSession] = binding

    val deferred = CompletableDeferred<List<OhlcBar>?>()
    pendingChartRequests[chartSession] = PendingChartSeries(
      chartSessionId = chartSession,
      tvSymbol = tvSymbol,
      wsResolution = wsResolution,
      minPrice = minPrice,
      maxPrice = maxPrice,
      deferred = deferred,
    )

    val sentOk = runCatching {
      socket.send(TradingViewProtocol.encodeCommand("chart_create_session", listOf(chartSession, "")))
      socket.send(TradingViewProtocol.encodeCommand("switch_timezone", listOf(chartSession, "Asia/Baghdad")))
      val symPayload = "={\"symbol\":\"$tvSymbol\",\"adjustment\":\"splits\"}"
      socket.send(TradingViewProtocol.encodeCommand("resolve_symbol", listOf(chartSession, "sds_sym_1", symPayload)))
      socket.send(TradingViewProtocol.encodeCommand("create_series", listOf(chartSession, "sds_1", "s1", "sds_sym_1", wsResolution, 48, "")))
    }.getOrDefault(false)

    if (!sentOk) {
      pendingChartRequests.remove(chartSession)
      return null
    }

    val bars = withTimeoutOrNull(timeoutMs) { deferred.await() }
    pendingChartRequests.remove(chartSession)
    return bars?.takeLast(48)
  }

  fun fetchScannerSnapshotSync(): TradingViewScannerSnapshot? {
    val payload = JSONObject().apply {
      put(
        "symbols",
        JSONObject().apply {
          put("tickers", JSONArray(TradingViewProtocol.WATCHED_SYMBOLS))
          put("query", JSONObject().apply { put("types", JSONArray()) })
        },
      )
      put("columns", JSONArray(listOf("name", "close", "bid", "ask", "open", "high", "low", "change", "change_abs")))
    }.toString()

    val body = payload.toRequestBody(scannerJsonMedia)
    val urls = listOf(
      "https://scanner.tradingview.com/global/scan",
      "https://scanner.tradingview.com/forex/scan",
    )

    for (url in urls) {
      val req = Request.Builder()
        .url(url)
        .post(body)
        .header("Origin", "https://www.tradingview.com")
        .header("Referer", "https://www.tradingview.com/")
        .header("Accept", "application/json")
        .header("Cache-Control", "no-cache")
        .header(
          "User-Agent",
          "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
        )
        .build()

      val raw = runCatching {
        httpClient.newCall(req).execute().use { resp ->
          if (resp.isSuccessful) resp.body?.string() else null
        }
      }.getOrNull()

      if (!raw.isNullOrBlank()) {
        val snap = TradingViewProtocol.parseScannerResponse(raw)
        if (snap.gold != null || snap.silver != null) {
          return snap
        }
      }
    }
    return null
  }
}
