package com.example.ui.components

import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.model.ChartTimeframe
import com.example.model.MarketSessionInfo
import com.example.model.MetalType
import com.example.model.OhlcSnapshotUi
import com.example.ui.theme.LocalCalcPalette
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.TrendDown
import com.example.ui.theme.TrendDownBg
import com.example.ui.theme.TrendDownBorder
import com.example.ui.theme.TrendUp
import com.example.ui.theme.TrendUpBg
import com.example.ui.theme.TrendUpBorder

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TradingViewChartCard(
  activeMetal: MetalType,
  chartTimeframe: ChartTimeframe,
  ohlc: OhlcSnapshotUi,
  sessionInfo: MarketSessionInfo,
  isOnline: Boolean,
  isFullscreen: Boolean = false,
  onSelectTimeframe: (ChartTimeframe) -> Unit,
  onRefreshOhlc: () -> Unit,
  onToggleFullscreen: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  val haptics = LocalHapticFeedback.current
  var reloadNonce by remember { mutableIntStateOf(0) }

  Column(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(if (isFullscreen) 0.dp else 18.dp))
      .background(
        Brush.verticalGradient(
          listOf(palette.elevated.copy(alpha = 0.96f), palette.cardInner.copy(alpha = 0.97f)),
        ),
      )
      .then(
        if (!isFullscreen) {
          Modifier.border(
            width = 1.2.dp,
            brush = Brush.verticalGradient(listOf(palette.accent.copy(alpha = 0.55f), palette.border)),
            shape = RoundedCornerShape(18.dp),
          )
        } else {
          Modifier
        },
      )
      .padding(13.dp)
      .testTag(if (isFullscreen) "tradingview_fullscreen_card" else "tradingview_chart_card"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    // Header Row: Title, Symbol Pill, Market Session, Fullscreen Toggle
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Default.CandlestickChart,
          contentDescription = "شارت TradingView",
          tint = palette.accentHighlight,
          modifier = Modifier.size(22.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = "شارت TradingView — ${activeMetal.arabicName}",
            style = MaterialTheme.typography.titleSmall,
            color = palette.accentHighlight,
            fontWeight = FontWeight.Bold,
          )
          CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(
                text = activeMetal.tvSymbol,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 10.sp),
                color = palette.textPrimary,
                fontWeight = FontWeight.SemiBold,
              )
              Text(
                text = "• Asia/Baghdad",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = palette.textMuted,
              )
            }
          }
        }
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Box(
          modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (sessionInfo.isOpen) TrendUpBg else StatusWarning.copy(alpha = 0.14f))
            .border(1.dp, if (sessionInfo.isOpen) TrendUpBorder else StatusWarning.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
          Text(
            text = sessionInfo.badgeText,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = if (sessionInfo.isOpen) TrendUp else StatusWarning,
            fontWeight = FontWeight.Bold,
          )
        }

        Box(
          modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surface)
            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
            .clickable {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onToggleFullscreen()
            }
            .testTag("tv_fullscreen_button"),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = if (isFullscreen) Icons.Default.CloseFullscreen else Icons.Default.OpenInFull,
            contentDescription = if (isFullscreen) "تصغير الشارت" else "تكبير الشارت",
            tint = palette.accentHighlight,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }

    // OHLC Strip (Open / High / Low / Close)
    OhlcReadoutCard(
      ohlc = ohlc,
      iraqClockText = sessionInfo.iraqClockText,
      onRefreshOhlc = {
        reloadNonce++
        onRefreshOhlc()
      },
    )

    // Popular Timeframe Selector Pills (1m, 5m, 15m, 1h, 4h, 1D, 1W, 1M)
    FlowRow(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .background(palette.surface)
        .border(1.dp, palette.border, RoundedCornerShape(12.dp))
        .padding(4.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      ChartTimeframe.entries.forEach { tf ->
        val selected = chartTimeframe == tf
        Box(
          modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) palette.accentTint else Color.Transparent)
            .then(
              if (selected) Modifier.border(1.dp, palette.accent.copy(alpha = 0.7f), RoundedCornerShape(9.dp))
              else Modifier,
            )
            .clickable {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onSelectTimeframe(tf)
            }
            .testTag("tv_tf_${tf.name.lowercase()}")
            .padding(horizontal = 11.dp, vertical = 10.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = tf.label,
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
            color = if (selected) palette.accentHighlight else palette.textMuted,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
          )
        }
      }
    }

    // Embedded TradingView Chart Widget (WebView)
    TradingViewWebViewBox(
      symbol = activeMetal.tvSymbol,
      interval = chartTimeframe.tvInterval,
      bgHex = palette.bgHex,
      surfaceHex = palette.surfaceHex,
      isOnline = isOnline,
      reloadNonce = reloadNonce,
      height = if (isFullscreen) 460.dp else 340.dp,
      modifier = if (isFullscreen) Modifier.weight(1f, fill = true) else Modifier,
    )
  }
}

@Composable
private fun OhlcReadoutCard(
  ohlc: OhlcSnapshotUi,
  iraqClockText: String,
  onRefreshOhlc: () -> Unit,
) {
  val palette = LocalCalcPalette.current
  val haptics = LocalHapticFeedback.current
  val changeBg = when {
    ohlc.changeSign > 0 -> TrendUpBg
    ohlc.changeSign < 0 -> TrendDownBg
    else -> palette.surface
  }
  val changeBorder = when {
    ohlc.changeSign > 0 -> TrendUpBorder
    ohlc.changeSign < 0 -> TrendDownBorder
    else -> palette.border
  }
  val changeColor = when {
    ohlc.changeSign > 0 -> TrendUp
    ohlc.changeSign < 0 -> TrendDown
    else -> palette.textMuted
  }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(13.dp))
      .background(palette.cardInner.copy(alpha = 0.92f))
      .border(1.dp, palette.border.copy(alpha = 0.9f), RoundedCornerShape(13.dp))
      .padding(10.dp)
      .testTag("ohlc_readout_strip"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
          text = "مؤشر الشمعة OHLC • ${ohlc.timeframeLabel}",
          style = MaterialTheme.typography.labelMedium,
          color = palette.accentHighlight,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text = buildString {
            if (ohlc.sourceLabel.isNotBlank()) append("المصدر: ${ohlc.sourceLabel}")
            if (iraqClockText.isNotBlank()) {
              if (isNotEmpty()) append(" • ")
              append(iraqClockText)
            }
          }.ifBlank { "بيانات البورصة العالمية للأونصة" },
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
          color = palette.textMuted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        if (ohlc.changePctText.isNotEmpty()) {
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(8.dp))
              .background(changeBg)
              .border(1.dp, changeBorder, RoundedCornerShape(8.dp))
              .padding(horizontal = 8.dp, vertical = 5.dp),
          ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
              Text(
                text = ohlc.changePctText,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                color = changeColor,
                fontWeight = FontWeight.Bold,
              )
            }
          }
        }

        Box(
          modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(palette.surface)
            .border(1.dp, palette.border, RoundedCornerShape(9.dp))
            .clickable {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onRefreshOhlc()
            }
            .testTag("refresh_ohlc_button"),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Default.Refresh,
            contentDescription = "تحديث الشارت وبيانات OHLC",
            tint = palette.accentHighlight,
            modifier = Modifier.size(17.dp),
          )
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      OhlcCell(
        code = "O",
        label = "الافتتاح",
        usdText = ohlc.openUsdText,
        iqdText = ohlc.openIqdText,
        valueColor = palette.accentHighlight,
        modifier = Modifier.weight(1f),
      )
      OhlcCell(
        code = "H",
        label = "الأعلى",
        usdText = ohlc.highUsdText,
        iqdText = ohlc.highIqdText,
        valueColor = TrendUp,
        modifier = Modifier.weight(1f),
      )
      OhlcCell(
        code = "L",
        label = "الأدنى",
        usdText = ohlc.lowUsdText,
        iqdText = ohlc.lowIqdText,
        valueColor = TrendDown,
        modifier = Modifier.weight(1f),
      )
      OhlcCell(
        code = "C",
        label = "الإغلاق",
        usdText = ohlc.closeUsdText,
        iqdText = ohlc.closeIqdText,
        valueColor = changeColor,
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
private fun OhlcCell(
  code: String,
  label: String,
  usdText: String,
  iqdText: String,
  valueColor: Color,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  Column(
    modifier = modifier
      .clip(RoundedCornerShape(10.dp))
      .background(palette.surface.copy(alpha = 0.88f))
      .border(1.dp, palette.borderSoft, RoundedCornerShape(10.dp))
      .padding(horizontal = 6.dp, vertical = 7.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
      Text(
        text = code,
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 10.sp),
        color = palette.accent,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
        color = palette.textMuted,
        maxLines = 1,
      )
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
      Text(
        text = usdText,
        style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
        color = valueColor,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (iqdText.isNotEmpty()) {
        Text(
          text = iqdText,
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 9.sp),
          color = palette.textMuted,
          textAlign = TextAlign.Center,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
private fun TradingViewWebViewBox(
  symbol: String,
  interval: String,
  bgHex: String,
  surfaceHex: String,
  isOnline: Boolean,
  reloadNonce: Int,
  height: Dp,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  val bgInt = palette.cardInner.toArgb()
  val widgetKey = "$symbol|$interval|$bgHex|$reloadNonce"

  if (!isOnline) {
    Column(
      modifier = modifier
        .fillMaxWidth()
        .height(220.dp)
        .clip(RoundedCornerShape(14.dp))
        .background(palette.cardInner)
        .border(1.dp, palette.border, RoundedCornerShape(14.dp))
        .padding(16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Icon(
        imageVector = Icons.Default.CloudOff,
        contentDescription = "لا يوجد اتصال",
        tint = StatusWarning,
        modifier = Modifier.size(28.dp),
      )
      Spacer(Modifier.height(8.dp))
      Text(
        text = "شارت TradingView يتطلب اتصالاً بالإنترنت",
        style = MaterialTheme.typography.labelLarge,
        color = palette.accentHighlight,
        textAlign = TextAlign.Center,
      )
      Text(
        text = "يمكنك الاستمرار باستخدام الحاسبة وآخر قيم OHLC والأسعار المخزّنة حتى عودة الشبكة.",
        style = MaterialTheme.typography.bodySmall,
        color = palette.textMuted,
        textAlign = TextAlign.Center,
      )
    }
    return
  }

  Box(
    modifier = modifier
      .fillMaxWidth()
      .height(height)
      .clip(RoundedCornerShape(14.dp))
      .background(palette.cardInner)
      .border(1.dp, palette.border, RoundedCornerShape(14.dp))
      .testTag("tradingview_webview_container"),
  ) {
    AndroidView(
      modifier = Modifier.fillMaxSize(),
      factory = { context ->
        WebView(context).apply {
          layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
          )
          setBackgroundColor(bgInt)
          settings.javaScriptEnabled = true
          settings.domStorageEnabled = true
          settings.useWideViewPort = true
          settings.loadWithOverviewMode = true
          settings.cacheMode = WebSettings.LOAD_DEFAULT
          settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
          webViewClient = object : WebViewClient() {}
          setOnTouchListener { view, event ->
            when (event.actionMasked) {
              MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE ->
                view.parent?.requestDisallowInterceptTouchEvent(true)
              MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                view.parent?.requestDisallowInterceptTouchEvent(false)
            }
            false
          }
        }
      },
      update = { webView ->
        webView.setBackgroundColor(bgInt)
        if (webView.tag != widgetKey) {
          webView.tag = widgetKey
          val html = buildTradingViewHtml(
            symbol = symbol,
            interval = interval,
            bgHex = bgHex,
            surfaceHex = surfaceHex,
          )
          webView.loadDataWithBaseURL(
            "https://s3.tradingview.com",
            html,
            "text/html",
            "UTF-8",
            null,
          )
        }
      },
    )
  }
}

private fun buildTradingViewHtml(
  symbol: String,
  interval: String,
  bgHex: String,
  surfaceHex: String,
): String = """
<!DOCTYPE html>
<html lang="ar" dir="ltr">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
  <style>
    html, body, #tv_chart_wrap, .tradingview-widget-container, iframe {
      margin: 0;
      padding: 0;
      width: 100%;
      height: 100%;
      border: 0;
      overflow: hidden;
      background-color: $bgHex;
    }
  </style>
</head>
<body>
  <div class="tradingview-widget-container">
    <div id="tv_chart_wrap"></div>
  </div>
  <script type="text/javascript">
    function mountFallbackIframe() {
      var wrap = document.getElementById("tv_chart_wrap");
      if (!wrap) return;
      var toolbarHex = "${surfaceHex.removePrefix("#")}";
      var src = "https://s3.tradingview.com/widgetembed/?frameElementId=tv_android_frame"
        + "&symbol=" + encodeURIComponent("$symbol")
        + "&interval=" + encodeURIComponent("$interval")
        + "&hidesidetoolbar=1&hidetoptoolbar=0&symboledit=0&saveimage=0"
        + "&toolbarbg=" + encodeURIComponent(toolbarHex)
        + "&theme=dark&style=1&timezone=Asia%2FBaghdad&locale=ar_AE";
      wrap.innerHTML = '<iframe src="' + src + '" allowtransparency="true" allowfullscreen="true"></iframe>';
    }
  </script>
  <script type="text/javascript" src="https://s3.tradingview.com/tv.js" onerror="mountFallbackIframe()"></script>
  <script type="text/javascript">
    (function() {
      if (typeof TradingView !== 'undefined' && typeof TradingView.widget === 'function') {
        try {
          new TradingView.widget({
            autosize: true,
            symbol: "$symbol",
            interval: "$interval",
            timezone: "Asia/Baghdad",
            theme: "dark",
            style: "1",
            locale: "ar_AE",
            toolbar_bg: "$surfaceHex",
            backgroundColor: "$bgHex",
            gridColor: "rgba(35, 67, 120, 0.28)",
            enable_publishing: false,
            hide_top_toolbar: false,
            hide_legend: false,
            save_image: false,
            allow_symbol_change: false,
            withdateranges: false,
            container_id: "tv_chart_wrap"
          });
          return;
        } catch (e) {}
      }
      mountFallbackIframe();
    })();
  </script>
</body>
</html>
""".trimIndent()
