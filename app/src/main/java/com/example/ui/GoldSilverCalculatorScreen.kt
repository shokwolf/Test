package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.domain.GoldSilverMath
import com.example.domain.MarketTimeUtils
import com.example.model.MainSectionTab
import com.example.model.MetalType
import com.example.ui.components.CalculatorHubTab
import com.example.ui.components.DedicatedCurrencyExchangeContent
import com.example.ui.components.MetalIdentityBanner
import com.example.ui.components.PinnedRoyalMetalNavHeader
import com.example.ui.components.PopularKaratsSpotlightCard
import com.example.ui.components.SavedValuationsCard
import com.example.ui.components.SplashScreenOverlay
import com.example.ui.components.TopHeaderBar
import com.example.ui.components.TradingViewChartCard
import com.example.ui.components.UnifiedCalculatorHubCard
import com.example.ui.components.royalLatticeBackground
import com.example.ui.theme.GoldSilverTheme
import com.example.ui.theme.LocalCalcPalette
import com.example.viewmodel.GoldSilverViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun GoldSilverCalculatorScreen(
  viewModel: GoldSilverViewModel,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val appState = uiState.appState
  val activeMetal = appState.activeMetal
  val metalState = if (activeMetal == MetalType.GOLD) appState.gold else appState.silver
  val activeMainTab = appState.subTabFor(activeMetal)

  var showSplash by rememberSaveable { mutableStateOf(true) }
  var activeHubTab by rememberSaveable { mutableStateOf(CalculatorHubTab.PIECE) }
  var isChartFullscreen by rememberSaveable { mutableStateOf(false) }
  var copiedFeedback by remember { mutableStateOf(false) }
  var savedFeedback by remember { mutableStateOf(false) }
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  val context = LocalContext.current

  if (isChartFullscreen) {
    BackHandler { isChartFullscreen = false }
  } else if (activeMainTab != MainSectionTab.EXCHANGE) {
    BackHandler { viewModel.selectSubTab(MainSectionTab.EXCHANGE) }
  }

  LaunchedEffect(uiState.isInitialized) {
    if (uiState.isInitialized) {
      delay(320L)
      showSplash = false
    }
  }

  LaunchedEffect(copiedFeedback) {
    if (copiedFeedback) {
      delay(1800L)
      copiedFeedback = false
    }
  }

  LaunchedEffect(savedFeedback) {
    if (savedFeedback) {
      delay(1800L)
      savedFeedback = false
    }
  }

  val goldOz = remember(appState.gold.ozInput) { MarketTimeUtils.parsePositive(appState.gold.ozInput) }
  val silverOz = remember(appState.silver.ozInput) { MarketTimeUtils.parsePositive(appState.silver.ozInput) }
  val activeOz = if (activeMetal == MetalType.GOLD) goldOz else silverOz
  val fxRate = remember(appState.fxInput) { MarketTimeUtils.parsePositive(appState.fxInput) }

  val activeOhlcBar = if (activeMetal == MetalType.GOLD) uiState.goldOhlcBar else uiState.silverOhlcBar
  val activeOhlcHistory = if (activeMetal == MetalType.GOLD) uiState.goldOhlcHistory else uiState.silverOhlcHistory
  val activeOhlcSource = if (activeMetal == MetalType.GOLD) uiState.goldOhlcSource else uiState.silverOhlcSource
  val ohlcUi = remember(
    activeOhlcBar,
    activeOz,
    fxRate,
    activeMetal,
    appState.chartTimeframe,
    activeOhlcSource,
    uiState.isFetchingOhlc,
  ) {
    GoldSilverMath.buildOhlcSnapshotUi(
      bar = activeOhlcBar,
      liveSpotUsd = activeOz,
      fxRate = fxRate,
      decimals = activeMetal.decimals,
      timeframeLabel = appState.chartTimeframe.statusLabel,
      sourceLabel = activeOhlcSource,
      isLoading = uiState.isFetchingOhlc,
    )
  }

  val popularKarats = remember(activeMetal, metalState, fxRate) {
    GoldSilverMath.computePopularKarats(activeMetal, metalState, fxRate)
  }

  val gramRows = remember(activeMetal, metalState, fxRate) {
    GoldSilverMath.computeGramTable(activeMetal, metalState, fxRate)
  }

  val pieceBreakdown = remember(
    activeMetal,
    metalState.ozInput,
    metalState.wtInput,
    metalState.weightUnit,
    metalState.gradeVal,
    metalState.makingFeeInput,
    metalState.makingType,
    metalState.makingCurrency,
    metalState.spreadInput,
    metalState.spreadMode,
    metalState.spreadScope,
    metalState.spreadCurrency,
    fxRate,
  ) {
    GoldSilverMath.computePiece(activeMetal, metalState, fxRate)
  }

  val reverseBudgetResult = remember(
    activeMetal,
    metalState.ozInput,
    metalState.gradeVal,
    metalState.makingFeeInput,
    metalState.makingType,
    metalState.makingCurrency,
    metalState.spreadInput,
    metalState.spreadMode,
    metalState.spreadScope,
    metalState.spreadCurrency,
    metalState.budgetInput,
    metalState.budgetCurrency,
    fxRate,
  ) {
    GoldSilverMath.computeReverseBudget(activeMetal, metalState, fxRate)
  }

  val goldSilverRatio = remember(appState.gold.ozInput, appState.silver.ozInput) {
    GoldSilverMath.computeGoldSilverRatio(appState.gold, appState.silver)
  }

  fun showToastMessage(msg: String) {
    scope.launch {
      snackbarHostState.currentSnackbarData?.dismiss()
      snackbarHostState.showSnackbar(message = msg, duration = SnackbarDuration.Short)
    }
  }

  fun copyToClipboard(text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText("تسعيرة الذهب والفضة", text))
  }

  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
    GoldSilverTheme(isSilver = activeMetal == MetalType.SILVER) {
      val palette = LocalCalcPalette.current

      Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
          containerColor = Color.Transparent,
          contentWindowInsets = WindowInsets.safeDrawing,
          snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
              Snackbar(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                shape = RoundedCornerShape(12.dp),
                containerColor = palette.surface,
                contentColor = palette.textPrimary,
                actionContentColor = palette.accentHighlight,
              ) {
                Text(
                  text = data.visuals.message,
                  style = MaterialTheme.typography.bodySmall,
                  color = palette.accentHighlight,
                )
              }
            }
          },
          modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .royalLatticeBackground(palette),
        ) { innerPadding ->
          BoxWithConstraints(
            modifier = Modifier
              .fillMaxSize()
              .padding(innerPadding)
              .imePadding(),
          ) {
            val isExpandedScreen = maxWidth >= 840.dp
            val maxContentWidth = if (isExpandedScreen) 1200.dp else 600.dp
            val horizPad = if (isExpandedScreen) 20.dp else 16.dp

            val onRestoreCacheClick = {
              if (viewModel.restoreCachedPrices()) {
                showToastMessage("تمت استعادة آخر أسعار مخزّنة من ذاكرة الجهاز ✓")
              }
            }

            val onResetPieceClick = {
              viewModel.resetActivePiece()
              showToastMessage("تم تفريغ حقول القطعة الحالية")
            }

            val onCopyInvoiceClick = {
              val summary = pieceBreakdown.invoiceSummary
              if (summary.isNotEmpty()) {
                copyToClipboard(summary)
                copiedFeedback = true
              }
            }

            val onSaveValuationClick = {
              if (viewModel.saveCurrentValuation(pieceBreakdown)) {
                savedFeedback = true
              }
            }

            val onShareInvoiceClick = {
              val summary = pieceBreakdown.invoiceSummary
              if (summary.isNotEmpty()) {
                runCatching {
                  val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "حاسبة الذهب والفضة")
                    putExtra(Intent.EXTRA_TEXT, summary)
                  }
                  context.startActivity(Intent.createChooser(shareIntent, "مشاركة التسعيرة"))
                }.onFailure {
                  copyToClipboard(summary)
                  showToastMessage("تم نسخ التسعيرة للحافظة (لا يوجد تطبيق مشاركة متاح)")
                }
              }
            }

            Column(modifier = Modifier.fillMaxSize()) {
              // Fixed Pinned Top Chrome (Header + Fixed Primary Metal Tabs + 3 Sub-Tabs)
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .background(palette.background.copy(alpha = 0.95f)),
                contentAlignment = Alignment.TopCenter,
              ) {
                Column(
                  modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = maxContentWidth)
                    .padding(horizontal = horizPad, vertical = 8.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  TopHeaderBar(onResetPiece = onResetPieceClick)
                  PinnedRoyalMetalNavHeader(
                    activeMetal = activeMetal,
                    activeSubTab = activeMainTab,
                    goldOz = goldOz,
                    silverOz = silverOz,
                    pulse = uiState.pricePulse,
                    onSelectMetal = viewModel::selectMetal,
                    onSelectSubTab = viewModel::selectSubTab,
                  )
                }
              }
              HorizontalDivider(color = palette.accent.copy(alpha = 0.25f))

              // Scrollable Active Tab Content
              Box(
                modifier = Modifier
                  .weight(1f)
                  .fillMaxWidth(),
                contentAlignment = Alignment.TopCenter,
              ) {
                when (activeMainTab) {
                  MainSectionTab.EXCHANGE -> {
                    if (isExpandedScreen) {
                      val leftScrollState = rememberScrollState()
                      val rightScrollState = rememberScrollState()

                      Row(
                        modifier = Modifier
                          .fillMaxSize()
                          .widthIn(max = 1200.dp)
                          .padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                      ) {
                        Column(
                          modifier = Modifier
                            .weight(0.92f)
                            .fillMaxHeight()
                            .verticalScroll(leftScrollState),
                          verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                          PopularKaratsSpotlightCard(
                            metal = activeMetal,
                            items = popularKarats,
                            selectedGradeVal = metalState.gradeVal,
                            onSelectPopularKarat = { gradeVal ->
                              viewModel.selectGradeFromTable(gradeVal)
                              activeHubTab = CalculatorHubTab.PIECE
                              viewModel.selectSubTab(MainSectionTab.CALCULATOR)
                            },
                          )

                          AppFooterNote(textColor = palette.textMuted)
                          Spacer(Modifier.height(16.dp))
                        }

                        Column(
                          modifier = Modifier
                            .weight(1.18f)
                            .fillMaxHeight()
                            .verticalScroll(rightScrollState),
                          verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                          TradingViewChartCard(
                            activeMetal = activeMetal,
                            chartTimeframe = appState.chartTimeframe,
                            ohlc = ohlcUi,
                            ohlcBars = activeOhlcHistory,
                            sessionInfo = uiState.sessionInfo,
                            isOnline = uiState.isOnline,
                            isFullscreen = false,
                            isFetchingOhlc = uiState.isFetchingOhlc,
                            isRealtimeStreamActive = uiState.isRealtimeStreamActive,
                            liveSpotUsd = activeOz,
                            fxRate = fxRate,
                            priceDirection = if (activeMetal == MetalType.GOLD) uiState.pricePulse.goldDirection else uiState.pricePulse.silverDirection,
                            connectionMode = uiState.connectionMode,
                            isFetchingNow = uiState.isFetchingNow,
                            statusMessage = uiState.statusMessage,
                            autoSync = appState.autoSync,
                            lastSyncTime = appState.lastSyncTime,
                            cachedSnapshot = uiState.cachedSnapshot,
                            cacheAgeText = uiState.cacheAgeText,
                            goldOz = goldOz,
                            silverOz = silverOz,
                            onToggleAutoSync = viewModel::toggleAutoSync,
                            onManualRefresh = viewModel::manualRefresh,
                            onRestoreCachedPrices = onRestoreCacheClick,
                            onSelectTimeframe = viewModel::setChartTimeframe,
                            onRefreshOhlc = { viewModel.fetchOhlcForActive(force = true) },
                            onToggleFullscreen = { isChartFullscreen = true },
                          )
                          Spacer(Modifier.height(16.dp))
                        }
                      }
                    } else {
                      val exchangeScrollState = rememberScrollState()
                      Column(
                        modifier = Modifier
                          .fillMaxWidth()
                          .widthIn(max = 600.dp)
                          .verticalScroll(exchangeScrollState)
                          .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                      ) {
                        TradingViewChartCard(
                          activeMetal = activeMetal,
                          chartTimeframe = appState.chartTimeframe,
                          ohlc = ohlcUi,
                          ohlcBars = activeOhlcHistory,
                          sessionInfo = uiState.sessionInfo,
                          isOnline = uiState.isOnline,
                          isFullscreen = false,
                          isFetchingOhlc = uiState.isFetchingOhlc,
                          isRealtimeStreamActive = uiState.isRealtimeStreamActive,
                          liveSpotUsd = activeOz,
                          fxRate = fxRate,
                          priceDirection = if (activeMetal == MetalType.GOLD) uiState.pricePulse.goldDirection else uiState.pricePulse.silverDirection,
                          connectionMode = uiState.connectionMode,
                          isFetchingNow = uiState.isFetchingNow,
                          statusMessage = uiState.statusMessage,
                          autoSync = appState.autoSync,
                          lastSyncTime = appState.lastSyncTime,
                          cachedSnapshot = uiState.cachedSnapshot,
                          cacheAgeText = uiState.cacheAgeText,
                          goldOz = goldOz,
                          silverOz = silverOz,
                          onToggleAutoSync = viewModel::toggleAutoSync,
                          onManualRefresh = viewModel::manualRefresh,
                          onRestoreCachedPrices = onRestoreCacheClick,
                          onSelectTimeframe = viewModel::setChartTimeframe,
                          onRefreshOhlc = { viewModel.fetchOhlcForActive(force = true) },
                          onToggleFullscreen = { isChartFullscreen = true },
                        )

                        PopularKaratsSpotlightCard(
                          metal = activeMetal,
                          items = popularKarats,
                          selectedGradeVal = metalState.gradeVal,
                          onSelectPopularKarat = { gradeVal ->
                            viewModel.selectGradeFromTable(gradeVal)
                            activeHubTab = CalculatorHubTab.PIECE
                            viewModel.selectSubTab(MainSectionTab.CALCULATOR)
                          },
                        )

                        AppFooterNote(textColor = palette.textMuted)
                        Spacer(Modifier.height(16.dp))
                      }
                    }
                  }

                  MainSectionTab.CALCULATOR -> {
                    if (isExpandedScreen) {
                      val leftScroll = rememberScrollState()
                      val rightScroll = rememberScrollState()
                      Row(
                        modifier = Modifier
                          .fillMaxSize()
                          .widthIn(max = 1200.dp)
                          .padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                      ) {
                        Column(
                          modifier = Modifier
                            .weight(0.9f)
                            .fillMaxHeight()
                            .verticalScroll(leftScroll),
                          verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                          MetalIdentityBanner(metal = activeMetal)

                          PopularKaratsSpotlightCard(
                            metal = activeMetal,
                            items = popularKarats,
                            selectedGradeVal = metalState.gradeVal,
                            onSelectPopularKarat = { gradeVal ->
                              viewModel.selectGradeFromTable(gradeVal)
                              activeHubTab = CalculatorHubTab.PIECE
                              scope.launch { rightScroll.animateScrollTo(0) }
                            },
                          )

                          SavedValuationsCard(
                            items = appState.savedValuations,
                            onCopyItem = { item ->
                              copyToClipboard(item.fullSummary)
                              showToastMessage("تم نسخ التسعيرة المحفوظة إلى الحافظة ✓")
                            },
                            onDeleteItem = viewModel::deleteSavedValuation,
                            onClearAll = viewModel::clearSavedValuations,
                          )

                          AppFooterNote(textColor = palette.textMuted)
                          Spacer(Modifier.height(16.dp))
                        }

                        Column(
                          modifier = Modifier
                            .weight(1.1f)
                            .fillMaxHeight()
                            .verticalScroll(rightScroll),
                          verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                          UnifiedCalculatorHubCard(
                            activeTab = activeHubTab,
                            onSelectTab = { activeHubTab = it },
                            activeMetal = activeMetal,
                            metalState = metalState,
                            fxInput = appState.fxInput,
                            fxSource = appState.fxSource,
                            fxAuto = appState.fxAuto,
                            fxRate = fxRate,
                            fxApiRate = appState.fxApiRate,
                            goldSilverRatio = goldSilverRatio,
                            autoSync = appState.autoSync,
                            isOnline = uiState.isOnline,
                            pollSec = appState.pollSec,
                            gramRows = gramRows,
                            pieceBreakdown = pieceBreakdown,
                            reverseBudgetResult = reverseBudgetResult,
                            copiedFeedback = copiedFeedback,
                            savedFeedback = savedFeedback,
                            onOzChange = viewModel::onOzInputChange,
                            onFxSourceChange = viewModel::onFxSourceChange,
                            onToggleFxAuto = viewModel::toggleFxAuto,
                            onFxInputChange = viewModel::onFxInputChange,
                            onAdjustFxBy = viewModel::adjustFxBy,
                            onApplyQuickFxPreset = viewModel::applyQuickFxPreset,
                            onSelectGradeFromTable = viewModel::selectGradeFromTable,
                            onGradeChange = viewModel::onPieceGradeChange,
                            onWeightChange = viewModel::onWeightInputChange,
                            onWeightUnitChange = viewModel::onWeightUnitChange,
                            onApplyChip = viewModel::applyWeightChip,
                            onMakingFeeChange = viewModel::onMakingFeeChange,
                            onMakingTypeChange = viewModel::onMakingTypeChange,
                            onMakingCurrencyChange = viewModel::onMakingCurrencyChange,
                            onSpreadInputChange = viewModel::onSpreadInputChange,
                            onSpreadModeChange = viewModel::onSpreadModeChange,
                            onSpreadScopeChange = viewModel::onSpreadScopeChange,
                            onSpreadCurrencyChange = viewModel::onSpreadCurrencyChange,
                            onCopyInvoice = onCopyInvoiceClick,
                            onSaveValuation = onSaveValuationClick,
                            onShareInvoice = onShareInvoiceClick,
                            onBudgetChange = viewModel::onBudgetInputChange,
                            onBudgetCurrencyChange = viewModel::onBudgetCurrencyChange,
                          )
                          Spacer(Modifier.height(16.dp))
                        }
                      }
                    } else {
                      val calcScrollState = rememberScrollState()
                      var hubY by remember { mutableFloatStateOf(0f) }

                      Column(
                        modifier = Modifier
                          .fillMaxWidth()
                          .widthIn(max = 600.dp)
                          .verticalScroll(calcScrollState)
                          .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                      ) {
                        MetalIdentityBanner(metal = activeMetal)

                        PopularKaratsSpotlightCard(
                          metal = activeMetal,
                          items = popularKarats,
                          selectedGradeVal = metalState.gradeVal,
                          onSelectPopularKarat = { gradeVal ->
                            viewModel.selectGradeFromTable(gradeVal)
                            activeHubTab = CalculatorHubTab.PIECE
                            scope.launch { calcScrollState.animateScrollTo(hubY.toInt().coerceAtLeast(0)) }
                          },
                        )

                        UnifiedCalculatorHubCard(
                          activeTab = activeHubTab,
                          onSelectTab = { activeHubTab = it },
                          activeMetal = activeMetal,
                          metalState = metalState,
                          fxInput = appState.fxInput,
                          fxSource = appState.fxSource,
                          fxAuto = appState.fxAuto,
                          fxRate = fxRate,
                          fxApiRate = appState.fxApiRate,
                          goldSilverRatio = goldSilverRatio,
                          autoSync = appState.autoSync,
                          isOnline = uiState.isOnline,
                          pollSec = appState.pollSec,
                          gramRows = gramRows,
                          pieceBreakdown = pieceBreakdown,
                          reverseBudgetResult = reverseBudgetResult,
                          copiedFeedback = copiedFeedback,
                          savedFeedback = savedFeedback,
                          onOzChange = viewModel::onOzInputChange,
                          onFxSourceChange = viewModel::onFxSourceChange,
                          onToggleFxAuto = viewModel::toggleFxAuto,
                          onFxInputChange = viewModel::onFxInputChange,
                          onAdjustFxBy = viewModel::adjustFxBy,
                          onApplyQuickFxPreset = viewModel::applyQuickFxPreset,
                          onSelectGradeFromTable = viewModel::selectGradeFromTable,
                          onGradeChange = viewModel::onPieceGradeChange,
                          onWeightChange = viewModel::onWeightInputChange,
                          onWeightUnitChange = viewModel::onWeightUnitChange,
                          onApplyChip = viewModel::applyWeightChip,
                          onMakingFeeChange = viewModel::onMakingFeeChange,
                          onMakingTypeChange = viewModel::onMakingTypeChange,
                          onMakingCurrencyChange = viewModel::onMakingCurrencyChange,
                          onSpreadInputChange = viewModel::onSpreadInputChange,
                          onSpreadModeChange = viewModel::onSpreadModeChange,
                          onSpreadScopeChange = viewModel::onSpreadScopeChange,
                          onSpreadCurrencyChange = viewModel::onSpreadCurrencyChange,
                          onCopyInvoice = onCopyInvoiceClick,
                          onSaveValuation = onSaveValuationClick,
                          onShareInvoice = onShareInvoiceClick,
                          onBudgetChange = viewModel::onBudgetInputChange,
                          onBudgetCurrencyChange = viewModel::onBudgetCurrencyChange,
                          modifier = Modifier.onGloballyPositioned { hubY = it.positionInParent().y },
                        )

                        SavedValuationsCard(
                          items = appState.savedValuations,
                          onCopyItem = { item ->
                            copyToClipboard(item.fullSummary)
                            showToastMessage("تم نسخ التسعيرة المحفوظة إلى الحافظة ✓")
                          },
                          onDeleteItem = viewModel::deleteSavedValuation,
                          onClearAll = viewModel::clearSavedValuations,
                        )

                        AppFooterNote(textColor = palette.textMuted)
                        Spacer(Modifier.height(16.dp))
                      }
                    }
                  }

                  MainSectionTab.CURRENCY -> {
                    val currencyScrollState = rememberScrollState()
                    Column(
                      modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = if (isExpandedScreen) 920.dp else 600.dp)
                        .verticalScroll(currencyScrollState)
                        .padding(horizontal = horizPad, vertical = 14.dp),
                      verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                      DedicatedCurrencyExchangeContent(
                        fxInput = appState.fxInput,
                        fxSource = appState.fxSource,
                        fxAuto = appState.fxAuto,
                        fxRate = fxRate,
                        fxApiRate = appState.fxApiRate,
                        goldOz = goldOz,
                        silverOz = silverOz,
                        goldSilverRatio = goldSilverRatio,
                        onFxSourceChange = viewModel::onFxSourceChange,
                        onToggleFxAuto = viewModel::toggleFxAuto,
                        onFxInputChange = viewModel::onFxInputChange,
                        onAdjustFxBy = viewModel::adjustFxBy,
                        onApplyQuickFxPreset = viewModel::applyQuickFxPreset,
                      )
                      AppFooterNote(textColor = palette.textMuted)
                      Spacer(Modifier.height(16.dp))
                    }
                  }
                }
              }
            }
          }
        }

        // In-tree Fullscreen TradingView Overlay (avoids PopupWindow/Dialog surface issues)
        AnimatedVisibility(
          visible = isChartFullscreen,
          enter = fadeIn(animationSpec = androidx.compose.animation.core.tween(200)),
          exit = fadeOut(animationSpec = androidx.compose.animation.core.tween(180)),
        ) {
          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(palette.background)
              .windowInsetsPadding(WindowInsets.safeDrawing),
          ) {
            TradingViewChartCard(
              activeMetal = activeMetal,
              chartTimeframe = appState.chartTimeframe,
              ohlc = ohlcUi,
              ohlcBars = activeOhlcHistory,
              sessionInfo = uiState.sessionInfo,
              isOnline = uiState.isOnline,
              isFullscreen = true,
              isFetchingOhlc = uiState.isFetchingOhlc,
              isRealtimeStreamActive = uiState.isRealtimeStreamActive,
              liveSpotUsd = activeOz,
              fxRate = fxRate,
              priceDirection = if (activeMetal == MetalType.GOLD) uiState.pricePulse.goldDirection else uiState.pricePulse.silverDirection,
              onSelectTimeframe = viewModel::setChartTimeframe,
              onRefreshOhlc = { viewModel.fetchOhlcForActive(force = true) },
              onToggleFullscreen = { isChartFullscreen = false },
              modifier = Modifier.fillMaxSize(),
            )
          }
        }

        SplashScreenOverlay(
          visible = showSplash,
          onDismiss = { showSplash = false },
        )
      }
    }
  }
}

@Composable
private fun AppFooterNote(textColor: Color) {
  Column(
    modifier = Modifier.padding(top = 4.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Text(
      text = "نظام العمل المزدوج (Online + Offline): يتم تخزين آخر أسعار تم جلبها مع التاريخ والمصدر في ذاكرة التخزين المؤقت للجهاز لعرضها تلقائياً عند انقطاع الإنترنت، مع التحديث التلقائي فور استعادة الاتصال.",
      style = MaterialTheme.typography.bodySmall,
      color = textColor,
    )
    Text(
      text = "الإصدار ${BuildConfig.VERSION_NAME} • الأسعار استرشادية وفق بيانات البورصة العالمية وسعر الصرف المُدخل.",
      style = MaterialTheme.typography.labelSmall,
      color = textColor.copy(alpha = 0.78f),
    )
  }
}
