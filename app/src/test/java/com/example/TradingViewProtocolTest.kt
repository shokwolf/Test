package com.example

import com.example.data.QuoteFieldState
import com.example.data.ScannerRowInput
import com.example.data.TradingViewProtocol
import com.example.model.MetalType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TradingViewProtocolTest {

  @Test
  fun encodePacket_and_decodeFrames_roundTripMultiFramePayloadsAndHeartbeats() {
    val cmd = TradingViewProtocol.encodeCommand("quote_add_symbols", listOf("qs_1", "OANDA:XAUUSD"))
    val heartbeat = TradingViewProtocol.encodePacket("~h~7")
    val combined = "$cmd$heartbeat"

    val decoded = TradingViewProtocol.decodeFrames(combined)
    assertEquals(2, decoded.size)
    assertTrue(decoded[0].contains("\"m\":\"quote_add_symbols\""))
    assertTrue(decoded[0].contains("\"OANDA:XAUUSD\""))
    assertEquals("~h~7", decoded[1])
  }

  @Test
  fun decodeFrames_handlesEmptyAndTruncatedGracefully() {
    assertTrue(TradingViewProtocol.decodeFrames("").isEmpty())
    assertTrue(TradingViewProtocol.decodeFrames("no_marker_here").isEmpty())
    val partial = TradingViewProtocol.decodeFrames("~m~5~m~hi")
    assertEquals(listOf("hi"), partial)
  }

  @Test
  fun mergeQuotePatch_mergesDeltaUpdatesAndFallsBackToBidAskMid() {
    val acc = mutableMapOf<String, QuoteFieldState>()

    // Initial full snapshot with lp + ohlc
    val tick1 = TradingViewProtocol.mergeQuotePatch(
      symbol = "OANDA:XAUUSD",
      patch = QuoteFieldState(
        lp = 2685.40,
        bid = 2685.10,
        ask = 2685.70,
        open = 2670.0,
        high = 2690.0,
        low = 2665.0,
        chp = 0.58,
      ),
      accumulator = acc,
      nowMs = 1000L,
    )
    assertNotNull(tick1)
    assertEquals(MetalType.GOLD, tick1!!.metal)
    assertTrue(tick1.isPrimaryOanda)
    assertEquals(2685.40, tick1.priceUsd, 0.001)
    assertEquals(2685.10, tick1.bidUsd!!, 0.001)
    assertEquals(2685.70, tick1.askUsd!!, 0.001)
    assertEquals(2670.0, tick1.openUsd!!, 0.001)

    // Subsequent delta update containing only bid/ask — preserves lp, open, high, low
    val tick2 = TradingViewProtocol.mergeQuotePatch(
      symbol = "OANDA:XAUUSD",
      patch = QuoteFieldState(bid = 2686.00, ask = 2686.60),
      accumulator = acc,
      nowMs = 2000L,
    )
    assertNotNull(tick2)
    assertEquals(2685.40, tick2!!.priceUsd, 0.001)
    assertEquals(2686.00, tick2.bidUsd!!, 0.001)
    assertEquals(2670.0, tick2.openUsd!!, 0.001)

    // TVC:SILVER without lp should compute mid from bid/ask
    val silverMid = TradingViewProtocol.mergeQuotePatch(
      symbol = "TVC:SILVER",
      patch = QuoteFieldState(bid = 31.40, ask = 31.50),
      accumulator = acc,
      nowMs = 3000L,
    )
    assertNotNull(silverMid)
    assertEquals(MetalType.SILVER, silverMid!!.metal)
    assertEquals(31.45, silverMid.priceUsd, 0.001)

    // FX_IDC:USDIQD quote
    val fxTick = TradingViewProtocol.mergeQuotePatch(
      symbol = "FX_IDC:USDIQD",
      patch = QuoteFieldState(lp = 1310.0),
      accumulator = acc,
      nowMs = 4000L,
    )
    assertNotNull(fxTick)
    assertTrue(fxTick!!.isFxUsdIqd)
    assertEquals(1310.0, fxTick.priceUsd, 0.001)

    // Out-of-bounds price must be rejected safely
    assertNull(
      TradingViewProtocol.mergeQuotePatch(
        symbol = "OANDA:XAUUSD",
        patch = QuoteFieldState(lp = 999999.0),
        accumulator = mutableMapOf(),
      ),
    )
  }

  @Test
  fun parseChartBarsRows_sortsValidBarsAndFiltersCorrupted() {
    val rows = listOf(
      doubleArrayOf(1700000300.0, 2682.0, 2688.0, 2680.0, 2686.5),
      doubleArrayOf(1700000000.0, 2678.0, 2683.0, 2676.0, 2682.0),
      doubleArrayOf(1700000600.0, 2680.0, 2670.0, 2690.0, 2685.0), // invalid high < low
    )
    val bars = TradingViewProtocol.parseChartBarsRows(rows, minPrice = 300.0, maxPrice = 30000.0)
    assertEquals(2, bars.size)
    assertEquals(1700000000000L, bars[0].timestampMs)
    assertEquals(1700000300000L, bars[1].timestampMs)
    assertEquals(2686.5, bars[1].closeUsd, 0.001)
  }

  @Test
  fun buildScannerSnapshot_prefersOandaOverTvcAndExtractsOhlcAndFx() {
    val snap = TradingViewProtocol.buildScannerSnapshot(
      rows = listOf(
        ScannerRowInput("TVC:GOLD", close = 2680.0, bid = 2679.5, ask = 2680.5, open = 2670.0, high = 2685.0, low = 2668.0),
        ScannerRowInput("OANDA:XAUUSD", close = 2684.25, bid = 2684.0, ask = 2684.5, open = 2672.0, high = 2689.0, low = 2670.0),
        ScannerRowInput("TVC:SILVER", close = 31.20, bid = 31.18, ask = 31.22, open = 31.0, high = 31.5, low = 30.9),
        ScannerRowInput("FX_IDC:USDIQD", close = 1310.0, bid = 1309.0, ask = 1311.0),
      ),
      nowMs = 5000L,
    )
    assertNotNull(snap.gold)
    assertEquals(2684.25, snap.gold!!.priceUsd, 0.001)
    assertEquals("TradingView (OANDA:XAUUSD)", snap.goldSource)
    assertEquals(2689.0, snap.goldOhlc!!.highUsd, 0.001)

    assertNotNull(snap.silver)
    assertEquals(31.20, snap.silver!!.priceUsd, 0.001)
    assertEquals("TradingView (TVC:SILVER)", snap.silverSource)
    assertEquals(1310.0, snap.usdToIqd!!, 0.001)
  }
}
