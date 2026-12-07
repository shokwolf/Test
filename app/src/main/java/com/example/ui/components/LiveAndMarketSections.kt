package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.MarketTimeUtils
import com.example.model.CachedMarketSnapshot
import com.example.model.ConnectionMode
import com.example.model.MetalType
import com.example.model.PopularKaratUi
import com.example.model.PricePulse
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.GoldInk
import com.example.ui.theme.LocalCalcPalette
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.SilverAccent
import com.example.ui.theme.SilverHighlight
import com.example.ui.theme.SilverInk
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.TrendDown
import com.example.ui.theme.TrendUp
import com.example.ui.theme.TrendUpBg
import kotlin.math.abs

@Composable
fun TopHeaderBar(
  onResetPiece: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  val haptics = LocalHapticFeedback.current
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      modifier = Modifier.weight(1f),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier = Modifier
          .size(46.dp)
          .shadow(10.dp, RoundedCornerShape(13.dp), ambientColor = palette.accentGlow, spotColor = palette.accentGlow)
          .clip(RoundedCornerShape(13.dp))
          .background(Brush.verticalGradient(listOf(palette.ingotTop, palette.ingotMid, palette.ingotBot)))
          .border(1.2.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(13.dp)),
        contentAlignment = Alignment.Center,
      ) {
        Canvas(modifier = Modifier.size(24.dp)) {
          val cx = size.width / 2f
          val cy = size.height / 2f
          val rx = size.width * 0.42f
          val ry = size.height * 0.42f
          val outer = Path().apply {
            moveTo(cx, cy - ry)
            lineTo(cx + rx, cy)
            lineTo(cx, cy + ry)
            lineTo(cx - rx, cy)
            close()
          }
          val inner = Path().apply {
            moveTo(cx, cy - ry * 0.52f)
            lineTo(cx + rx * 0.52f, cy)
            lineTo(cx, cy + ry * 0.52f)
            lineTo(cx - rx * 0.52f, cy)
            close()
          }
          drawPath(outer, color = palette.ingotInk.copy(alpha = 0.85f), style = Stroke(width = 2.dp.toPx()))
          drawPath(inner, color = palette.ingotInk.copy(alpha = 0.72f))
        }
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = "حاسبة الذهب والفضة",
          style = MaterialTheme.typography.displaySmall,
          color = palette.accentHighlight,
        )
        Text(
          text = "تسعير البورصة المباشر • شارت TradingView والهامش السعري بتوقيت بغداد",
          style = MaterialTheme.typography.bodySmall,
          color = palette.textMuted,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    Spacer(Modifier.width(10.dp))
    Row(
      modifier = Modifier
        .heightIn(min = 48.dp)
        .clip(RoundedCornerShape(12.dp))
        .background(
          Brush.verticalGradient(
            listOf(palette.elevated, palette.surface),
          ),
        )
        .border(1.dp, palette.accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
        .clickable {
          haptics.performHapticFeedback(HapticFeedbackType.LongPress)
          onResetPiece()
        }
        .testTag("reset_piece_button")
        .padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(
        imageVector = Icons.Default.RestartAlt,
        contentDescription = "تفريغ حقول القطعة",
        tint = palette.accentHighlight,
        modifier = Modifier.size(18.dp),
      )
      Text(
        text = "تفريغ",
        style = MaterialTheme.typography.labelMedium,
        color = palette.textPrimary,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiveSyncBanner(
  connectionMode: ConnectionMode,
  isOnline: Boolean,
  isFetchingNow: Boolean,
  statusMessage: String,
  autoSync: Boolean,
  pollSec: Int,
  lastSyncTime: String,
  cachedSnapshot: CachedMarketSnapshot,
  cacheAgeText: String,
  activeMetal: MetalType,
  goldOz: Double?,
  silverOz: Double?,
  pulse: PricePulse,
  onSelectPollSec: (Int) -> Unit,
  onToggleAutoSync: () -> Unit,
  onManualRefresh: () -> Unit,
  onRestoreCachedPrices: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  val haptics = LocalHapticFeedback.current
  val infiniteTransition = rememberInfiniteTransition(label = "pulse")
  val pulseAlpha by infiniteTransition.animateFloat(
    initialValue = 1f,
    targetValue = 0.35f,
    animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
    label = "pulseAlpha",
  )
  val spinAngle by infiniteTransition.animateFloat(
    initialValue = 0f,
    targetValue = 360f,
    animationSpec = infiniteRepeatable(tween(800, easing = LinearEasing), RepeatMode.Restart),
    label = "refreshSpin",
  )

  val dotColor = when (connectionMode) {
    ConnectionMode.ONLINE -> TrendUp
    ConnectionMode.LOADING -> palette.accent
    ConnectionMode.OFFLINE, ConnectionMode.MANUAL_PAUSED -> StatusWarning
  }

  val cachedDiffersFromCurrent = remember(cachedSnapshot, goldOz, silverOz) {
    val gDiff = cachedSnapshot.goldOzUsd != null && (goldOz == null || abs(cachedSnapshot.goldOzUsd - goldOz) > 0.01)
    val sDiff = cachedSnapshot.silverOzUsd != null && (silverOz == null || abs(cachedSnapshot.silverOzUsd - silverOz) > 0.01)
    gDiff || sDiff
  }

  Column(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(18.dp))
      .background(
        Brush.verticalGradient(
          listOf(palette.elevated.copy(alpha = 0.96f), palette.cardInner.copy(alpha = 0.96f)),
        ),
      )
      .border(
        width = 1.1.dp,
        brush = Brush.verticalGradient(listOf(palette.accent.copy(alpha = 0.45f), palette.border)),
        shape = RoundedCornerShape(18.dp),
      )
      .padding(13.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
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
        Box(
          modifier = Modifier
            .size(10.dp)
            .alpha(if (connectionMode == ConnectionMode.ONLINE || connectionMode == ConnectionMode.LOADING) pulseAlpha else 1f)
            .clip(CircleShape)
            .background(dotColor),
        )
        Text(
          text = statusMessage,
          style = MaterialTheme.typography.labelMedium,
          color = palette.textPrimary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Spacer(Modifier.width(6.dp))
      Icon(
        imageVector = if (isOnline) Icons.Default.CloudDone else Icons.Default.CloudOff,
        contentDescription = if (isOnline) "متصل بالإنترنت" else "غير متصل بالإنترنت",
        tint = if (isOnline) TrendUp else StatusWarning,
        modifier = Modifier.size(18.dp),
      )
    }

    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier
          .clip(RoundedCornerShape(9.dp))
          .background(palette.cardInner)
          .border(1.dp, palette.border, RoundedCornerShape(9.dp))
          .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
      ) {
        listOf(1, 2, 5).forEach { sec ->
          val active = pollSec == sec
          Box(
            modifier = Modifier
              .heightIn(min = 48.dp)
              .clip(RoundedCornerShape(7.dp))
              .background(if (active) palette.accentTint else Color.Transparent)
              .then(if (active) Modifier.border(1.dp, palette.accent.copy(alpha = 0.55f), RoundedCornerShape(7.dp)) else Modifier)
              .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSelectPollSec(sec)
              }
              .testTag("poll_rate_${sec}s")
              .padding(horizontal = 10.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = "${sec}ث",
              style = MaterialTheme.typography.labelMedium,
              color = if (active) palette.accentHighlight else palette.textMuted,
            )
          }
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
          modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (autoSync) TrendUpBg else palette.border.copy(alpha = 0.45f))
            .border(1.dp, if (autoSync) TrendUp else palette.border, RoundedCornerShape(9.dp))
            .clickable {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onToggleAutoSync()
            }
            .testTag("toggle_auto_sync_button")
            .padding(horizontal = 10.dp, vertical = 10.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = if (autoSync) "تلقائي: مفعّل" else "تلقائي: متوقف",
            style = MaterialTheme.typography.labelMedium,
            color = if (autoSync) TrendUp else palette.textPrimary,
          )
        }

        Row(
          modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(palette.border.copy(alpha = 0.5f))
            .border(1.dp, palette.border, RoundedCornerShape(9.dp))
            .clickable {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onManualRefresh()
            }
            .testTag("manual_refresh_button")
            .padding(horizontal = 10.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            imageVector = Icons.Default.Refresh,
            contentDescription = "تحديث الأسعار الآن",
            tint = palette.textPrimary,
            modifier = Modifier
              .size(16.dp)
              .rotate(if (isFetchingNow) spinAngle else 0f),
          )
          Text(
            text = "تحديث",
            style = MaterialTheme.typography.labelMedium,
            color = palette.textPrimary,
          )
        }
      }
    }

    AnimatedVisibility(visible = cachedSnapshot.hasAnyPrice && (!isOnline || !autoSync || cachedDiffersFromCurrent)) {
      val activeCachedSource = if (activeMetal == MetalType.GOLD) cachedSnapshot.goldSource else cachedSnapshot.silverSource
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(10.dp))
          .background(StatusWarning.copy(alpha = 0.11f))
          .border(1.dp, StatusWarning.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
          .padding(horizontal = 10.dp, vertical = 8.dp)
          .testTag("offline_cache_banner"),
        verticalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Default.History,
              contentDescription = "ذاكرة التخزين المؤقت",
              tint = StatusWarning,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = if (!isOnline) "عرض الأسعار من ذاكرة التخزين المؤقت" else "آخر أسعار مخزّنة من الإنترنت",
              style = MaterialTheme.typography.labelMedium,
              color = StatusWarning,
              fontWeight = FontWeight.Bold,
            )
          }
          if (cacheAgeText.isNotEmpty()) {
            Text(
              text = cacheAgeText,
              style = MaterialTheme.typography.labelSmall,
              color = palette.accentHighlight,
              fontWeight = FontWeight.SemiBold,
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = "تاريخ آخر تحديث: ${cachedSnapshot.fetchedAtFormatted.ifBlank { lastSyncTime }}",
              style = MaterialTheme.typography.labelSmall,
              color = palette.textPrimary,
            )
            if (!activeCachedSource.isNullOrBlank()) {
              Text(
                text = "المصدر المحفوظ: $activeCachedSource",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = palette.textMuted,
              )
            }
          }

          if (cachedDiffersFromCurrent) {
            Spacer(Modifier.width(8.dp))
            Row(
              modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(palette.accentTint)
                .border(1.dp, palette.accent, RoundedCornerShape(8.dp))
                .clickable {
                  haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  onRestoreCachedPrices()
                }
                .testTag("restore_cache_button")
                .padding(horizontal = 10.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                imageVector = Icons.Default.Restore,
                contentDescription = "استعادة سعر الكاش",
                tint = palette.accentHighlight,
                modifier = Modifier.size(14.dp),
              )
              Text(
                text = "استعادة الكاش",
                style = MaterialTheme.typography.labelSmall,
                color = palette.accentHighlight,
                fontWeight = FontWeight.Bold,
              )
            }
          }
        }
      }
    }

    HorizontalDivider(color = palette.border.copy(alpha = 0.55f))

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      val syncDisplay = when {
        cachedSnapshot.fetchedAtFormatted.isNotBlank() && cacheAgeText.isNotBlank() ->
          "آخر تحديث: ${cachedSnapshot.fetchedAtFormatted} ($cacheAgeText)"
        lastSyncTime.isNotBlank() ->
          "آخر تحديث: $lastSyncTime"
        else ->
          "آخر تحديث: بانتظار الاتصال الأول"
      }
      Text(
        text = syncDisplay,
        style = MaterialTheme.typography.labelSmall,
        color = palette.textMuted,
        modifier = Modifier.weight(1f),
      )
      Spacer(Modifier.width(8.dp))
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        val goldColor by animateColorAsState(
          targetValue = when {
            pulse.goldDirection > 0 -> TrendUp
            pulse.goldDirection < 0 -> TrendDown
            else -> palette.accentHighlight
          },
          label = "goldTickColor",
        )
        val silverColor by animateColorAsState(
          targetValue = when {
            pulse.silverDirection > 0 -> TrendUp
            pulse.silverDirection < 0 -> TrendDown
            else -> palette.accentHighlight
          },
          label = "silverTickColor",
        )
        val silverDec = if (silverOz != null && abs(silverOz * 100.0 - kotlin.math.round(silverOz * 100.0)) >= 0.05) 3 else 2
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "XAU: ${if (goldOz != null) "$${MarketTimeUtils.formatNumber(goldOz, 2)}" else "—"}",
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
            color = goldColor,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "XAG: ${if (silverOz != null) "$${MarketTimeUtils.formatNumber(silverOz, silverDec)}" else "—"}",
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
            color = silverColor,
            fontWeight = FontWeight.Bold,
          )
        }
      }
    }
  }
}

@Composable
fun MetalSwitcherTabs(
  activeMetal: MetalType,
  onSelectMetal: (MetalType) -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  val haptics = LocalHapticFeedback.current
  Row(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .background(palette.surface)
      .border(1.dp, palette.border, RoundedCornerShape(14.dp))
      .padding(5.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    MetalTabButton(
      title = "الذهب (Gold)",
      dotColor = GoldAccent,
      selected = activeMetal == MetalType.GOLD,
      selectedBrush = Brush.verticalGradient(listOf(GoldHighlight, GoldAccent)),
      selectedInk = GoldInk,
      tag = "tab_gold",
      onClick = {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onSelectMetal(MetalType.GOLD)
      },
      modifier = Modifier.weight(1f),
    )
    MetalTabButton(
      title = "الفضة (Silver)",
      dotColor = SilverAccent,
      selected = activeMetal == MetalType.SILVER,
      selectedBrush = Brush.verticalGradient(listOf(SilverHighlight, SilverAccent)),
      selectedInk = SilverInk,
      tag = "tab_silver",
      onClick = {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onSelectMetal(MetalType.SILVER)
      },
      modifier = Modifier.weight(1f),
    )
  }
}

@Composable
private fun MetalTabButton(
  title: String,
  dotColor: Color,
  selected: Boolean,
  selectedBrush: Brush,
  selectedInk: Color,
  tag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  Row(
    modifier = modifier
      .heightIn(min = 48.dp)
      .clip(RoundedCornerShape(10.dp))
      .then(
        if (selected) Modifier.background(selectedBrush)
        else Modifier.background(Color.Transparent),
      )
      .clickable(onClick = onClick)
      .testTag(tag)
      .padding(horizontal = 8.dp, vertical = 10.dp),
    horizontalArrangement = Arrangement.Center,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier = Modifier
        .size(10.dp)
        .clip(CircleShape)
        .background(if (selected) selectedInk.copy(alpha = 0.75f) else dotColor),
    )
    Spacer(Modifier.width(8.dp))
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      color = if (selected) selectedInk else palette.textMuted,
      fontWeight = FontWeight.Bold,
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickJumpBar(
  onJumpPopular: () -> Unit,
  onJumpHub: () -> Unit,
  onJumpMarket: () -> Unit,
  onJumpSaved: (() -> Unit)?,
  modifier: Modifier = Modifier,
) {
  val haptics = LocalHapticFeedback.current
  FlowRow(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    QuickJumpPill(
      label = "الأكثر شعبية",
      highlighted = true,
      tag = "quick_jump_popular",
      onClick = {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onJumpPopular()
      },
    )
    QuickJumpPill(
      label = "حاسبة الأوزان",
      highlighted = true,
      tag = "quick_jump_hub",
      onClick = {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onJumpHub()
      },
    )
    QuickJumpPill(
      label = "شارت TradingView",
      highlighted = false,
      tag = "quick_jump_market",
      onClick = {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onJumpMarket()
      },
    )
    if (onJumpSaved != null) {
      QuickJumpPill(
        label = "السجل المحفوظ",
        highlighted = false,
        tag = "quick_jump_saved",
        onClick = {
          haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          onJumpSaved()
        },
      )
    }
  }
}

@Composable
private fun QuickJumpPill(
  label: String,
  highlighted: Boolean,
  tag: String,
  onClick: () -> Unit,
) {
  val palette = LocalCalcPalette.current
  Box(
    modifier = Modifier
      .heightIn(min = 48.dp)
      .clip(RoundedCornerShape(10.dp))
      .background(if (highlighted) palette.accentTint else palette.cardInner)
      .border(
        width = 1.dp,
        color = if (highlighted) palette.accent.copy(alpha = 0.55f) else palette.border,
        shape = RoundedCornerShape(10.dp),
      )
      .clickable(onClick = onClick)
      .testTag(tag)
      .padding(horizontal = 12.dp, vertical = 10.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = if (highlighted) palette.accentHighlight else palette.textPrimary,
      fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium,
    )
  }
}

@Composable
fun PopularKaratsSpotlightCard(
  metal: MetalType,
  items: List<PopularKaratUi>,
  selectedGradeVal: String,
  onSelectPopularKarat: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  val haptics = LocalHapticFeedback.current
  if (items.isEmpty()) return

  val flagshipItems = items.take(2)
  val secondaryItems = items.drop(2)

  Column(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(18.dp))
      .background(
        Brush.verticalGradient(
          listOf(palette.elevated.copy(alpha = 0.98f), palette.cardInner.copy(alpha = 0.96f)),
        ),
      )
      .border(
        width = 1.3.dp,
        brush = Brush.verticalGradient(listOf(palette.accent.copy(alpha = 0.72f), palette.border)),
        shape = RoundedCornerShape(18.dp),
      )
      .padding(13.dp)
      .testTag("popular_karats_spotlight"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
      ) {
        Icon(
          imageVector = Icons.Default.Star,
          contentDescription = "العيارات الأكثر شعبية",
          tint = palette.accentHighlight,
          modifier = Modifier.size(18.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
          Text(
            text = if (metal == MetalType.GOLD) "أسعار الذهب الأكثر شعبية (21 و 24)" else "أسعار الفضة الأكثر شعبية (999 و 925)",
            style = MaterialTheme.typography.titleSmall,
            color = palette.accentHighlight,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "سعر الغرام المباشر والمثقال • اضغط على أي عيار للتسعير الفوري",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = palette.textMuted,
          )
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      flagshipItems.forEach { item ->
        val selected = item.grade.value == selectedGradeVal
        Column(
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 112.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(
              if (selected) Brush.verticalGradient(listOf(palette.accentTint, palette.surface))
              else Brush.verticalGradient(listOf(palette.surface.copy(alpha = 0.96f), palette.cardInner)),
            )
            .border(
              width = if (selected) 1.5.dp else 1.dp,
              color = if (selected) palette.accent else palette.accent.copy(alpha = 0.38f),
              shape = RoundedCornerShape(14.dp),
            )
            .clickable {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onSelectPopularKarat(item.grade.value)
            }
            .testTag("popular_karat_${item.grade.value}")
            .padding(10.dp),
          verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier = Modifier
                .clip(RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp, bottomStart = 12.dp, bottomEnd = 12.dp))
                .background(palette.accent)
                .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
              Text(
                text = item.grade.shortOpt,
                style = MaterialTheme.typography.labelMedium,
                color = palette.ingotInk,
                fontWeight = FontWeight.Bold,
              )
            }
            Text(
              text = if (selected) "مختار ✓" else "للغرام",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
              color = if (selected) palette.accentHighlight else palette.textMuted,
              fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            )
          }

          Text(
            text = item.subtitle,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = palette.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )

          CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text(
              text = item.usdPerGramText,
              style = MaterialTheme.typography.titleLarge.copy(fontFamily = MonoFontFamily, fontSize = 20.sp),
              color = palette.accentHighlight,
              fontWeight = FontWeight.Bold,
            )
            if (item.iqdPerGramText.isNotEmpty()) {
              Text(
                text = item.iqdPerGramText,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                color = palette.textPrimary,
                fontWeight = FontWeight.SemiBold,
              )
            }
          }

          if (item.benchmarkLabel != null && item.benchmarkUsdText != null) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(palette.cardInner.copy(alpha = 0.85f))
                .border(1.dp, palette.border.copy(alpha = 0.7f), RoundedCornerShape(9.dp))
                .padding(horizontal = 7.dp, vertical = 5.dp),
              verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
              Text(
                text = item.benchmarkLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                color = palette.accent,
                fontWeight = FontWeight.Bold,
              )
              CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                  text = item.benchmarkUsdText,
                  style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                  color = palette.textPrimary,
                  fontWeight = FontWeight.Bold,
                )
                if (!item.benchmarkIqdText.isNullOrEmpty()) {
                  Text(
                    text = item.benchmarkIqdText,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 10.sp),
                    color = palette.textMuted,
                  )
                }
              }
            }
          }
        }
      }
    }

    if (secondaryItems.isNotEmpty()) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        secondaryItems.forEach { item ->
          val selected = item.grade.value == selectedGradeVal
          Column(
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 64.dp)
              .clip(RoundedCornerShape(12.dp))
              .background(if (selected) palette.accentTint else palette.surface.copy(alpha = 0.88f))
              .border(
                width = if (selected) 1.3.dp else 1.dp,
                color = if (selected) palette.accent else palette.border,
                shape = RoundedCornerShape(12.dp),
              )
              .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSelectPopularKarat(item.grade.value)
              }
              .testTag("popular_karat_${item.grade.value}")
              .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = item.grade.shortOpt,
                style = MaterialTheme.typography.labelMedium,
                color = palette.accentHighlight,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = "للغرام",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                color = palette.textMuted,
              )
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = item.usdPerGramText,
                  style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
                  color = palette.textPrimary,
                  fontWeight = FontWeight.Bold,
                )
                if (item.iqdPerGramText.isNotEmpty()) {
                  Text(
                    text = item.iqdPerGramText,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = palette.accent,
                    fontWeight = FontWeight.SemiBold,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}
