package agu.analys.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import agu.analys.model.*
import agu.analys.ui.components.SignalHistoryPanel
import agu.analys.ui.components.detail.*
import agu.analys.ui.components.detail.scalp.PaperTradeDeskCard
import agu.analys.ui.components.detail.scalp.ScalpDeskCard
import agu.analys.ui.components.settings.LogcatDiagnosticDialog
import agu.analys.ui.components.simulation.PaperExitFsmCard
import agu.analys.ui.theme.*
import agu.analys.util.AppPreferences
import agu.analys.util.HapticUtil
import agu.analys.util.PriceFormatter
import agu.analys.viewmodel.*

private enum class DetailAnalysisTab(val label: String) {
    RINGKASAN("Ringkasan"),
    EKSEKUSI("Eksekusi"),
    TEKNIKAL("Teknikal"),
    RIWAYAT("Riwayat")
}

@Composable
fun DetailChartScreen(
    viewModel: TradingViewModel,
    onNavigateToDashboard: () -> Unit,
    onOpenLandscapeChart: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    // ── 1. Single aggregated UI state ─────────────────────────────────────
    val ui by viewModel.detailUiState.collectAsStateWithLifecycle()

    val mtfStateAll by viewModel.mtfState.collectAsStateWithLifecycle()
    val mtfState by remember(mtfStateAll, ui.pair.symbol) {
        derivedStateOf {
            DetailUiStateFactory.resolveMtfForPair(mtfStateAll, ui.pair)
        }
    }

    val pair = ui.pair
    val tick = ui.tick
    val candles = ui.candles
    val indicators = ui.indicators
    val signal = ui.signal
    val selectedTimeframe = ui.selectedTimeframe
    val marketDataSource = ui.marketDataSource
    val isScalping = ui.isScalping
    val strategyMode = ui.strategyMode
    val tradingFees = ui.tradingFees
    val isRealBuyMode = ui.isRealBuyMode
    val orderBookBids = ui.orderBookBids
    val orderBookAsks = ui.orderBookAsks
    val displayPrice = ui.displayPrice
    val change24h = ui.change24h
    val volume24h = ui.volume24h
    val activityText = ui.activityText
    val activityColor = when (activityText) {
        "Aktivitas tinggi" -> TvGreen
        "Aktivitas sedang" -> TvAmber
        else -> TvTextSecondary
    }
    val availableIdr = ui.availableIdr
    val availableCoin = ui.availableCoin
    val avgBuyPrice = ui.avgBuyPrice
    val isFavorite = ui.isFavorite
    val isConnected = ui.isConnected
    val priceAlerts = ui.priceAlerts
    val signalHistory = ui.signalHistory
    val currentPosition = ui.currentPosition
    val effectivePositionContext = ui.effectivePositionContext
    val effectiveDisplayPosition = ui.effectiveDisplayPosition
    val effectiveSellSignal = ui.effectiveSellSignal
    val effectiveWorkflow = ui.workflow
    val marketStructure = ui.marketStructure
        ?: agu.analys.engine.MarketStructureAnalyzer.analyze(emptyList())
    val isHolding = ui.isHolding

    // ── 1b. Paper trade (P2) — dipakai panel scalping ─────────────────────
    val paperConfig by viewModel.paperAutoTradeConfig.collectAsStateWithLifecycle()
    val paperSnapshotFlow by viewModel.paperExitSnapshots.collectAsStateWithLifecycle()
    val scalpingRuntime by viewModel.scalpingRuntimeConfig.collectAsStateWithLifecycle()

    val scalpSymbol = signal.marketSymbol.ifBlank { pair.symbol }

    val paperSnapshot = remember(paperSnapshotFlow, displayPrice, scalpSymbol, marketDataSource) {
        viewModel.paperSnapshotFor(
            exchange = marketDataSource.name,
            symbol = scalpSymbol,
            currentPrice = displayPrice
        )
    }
    val scalpReadiness = remember(signal, paperSnapshot, paperConfig.minStage) {
        agu.analys.engine.scalping.ScalpReadiness.resolve(
            signal = signal,
            hasPaperPosition = paperSnapshot != null,
            minStage = paperConfig.minStage
        )
    }

    // ── 2. Local UI-only state ────────────────────────────────────────────
    var selectedTab by remember(pair.symbol) { mutableStateOf(DetailAnalysisTab.RINGKASAN) }
    var showPriceAlertDialog by remember { mutableStateOf(false) }
    var showAiAssistantDialog by remember { mutableStateOf(false) }
    var showLogcatDialog by remember { mutableStateOf(false) }

    var buyCooldownRemainingMs by remember { mutableLongStateOf(0L) }
    var buyCooldownTotalMs by remember { mutableLongStateOf(0L) }
    var buyCooldownReason by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(buyCooldownRemainingMs > 0) {
        if (buyCooldownRemainingMs > 0) {
            val stepMs = 35L
            while (buyCooldownRemainingMs > 0) {
                kotlinx.coroutines.delay(stepMs)
                buyCooldownRemainingMs = (buyCooldownRemainingMs - stepMs).coerceAtLeast(0L)
            }
            HapticUtil.vibrateTick(context)
        }
    }

    val provider = remember { AppPreferences(context).aiProvider }
    val scrollState = rememberScrollState()

    val latestDisplayPrice by rememberUpdatedState(displayPrice)
    val latestSignal by rememberUpdatedState(signal)
    val latestPair by rememberUpdatedState(pair)
    val latestIsReal by rememberUpdatedState(isRealBuyMode)
    val latestBids by rememberUpdatedState(orderBookBids)

    DisposableEffect(pair.baseAsset) {
        if (pair.baseAsset.isNotBlank()) {
            agu.analys.engine.global.GlobalContextManager.subscribeCoin(pair.baseAsset)
        }
        onDispose { agu.analys.engine.global.GlobalContextManager.stop() }
    }

    LaunchedEffect(isRealBuyMode, pair.symbol) {
        if (isRealBuyMode && viewModel.hasRealCredentialsConfigured()) {
            viewModel.fetchRealBalance(force = true)
        }
    }

    LaunchedEffect(effectivePositionContext.hasPosition, isRealBuyMode, pair.symbol) {
        if (effectivePositionContext.hasPosition && !currentPosition.isHolding) {
            val entryP = effectivePositionContext.entryPrice ?: 0.0
            val qty = effectivePositionContext.quantity ?: 0.0
            if (entryP > 0.0 && qty > 0.0 && pair.symbol.isNotBlank()) {
                viewModel.positionStore.markBought(
                    symbol = pair.symbol,
                    entryPrice = entryP,
                    quantity = qty,
                    invested = entryP * qty,
                    isReal = isRealBuyMode
                )
                viewModel.refreshSpotPosition()
            }
        }
    }

    // ── 4. Dialogs ───────────────────────────────────────────────────────
    if (showPriceAlertDialog) {
        PriceAlertDialog(
            symbol = pair.symbol,
            currentPrice = displayPrice,
            quoteAsset = pair.quoteAsset,
            alerts = priceAlerts,
            onAddAlert = { alert ->
                viewModel.addPriceAlert(alert)
                HapticUtil.vibrateTradeSuccess(context)
                android.widget.Toast.makeText(context, "Alert tersimpan!", android.widget.Toast.LENGTH_SHORT).show()
            },
            onRemoveAlert = { id ->
                viewModel.removePriceAlert(id)
                android.widget.Toast.makeText(context, "Alert dihapus", android.widget.Toast.LENGTH_SHORT).show()
            },
            onToggleAlert = { id -> viewModel.togglePriceAlert(id) },
            onDismiss = { showPriceAlertDialog = false }
        )
    }

    if (showAiAssistantDialog) {
        AiAssistantDialog(
            aiSignal = ui.aiReportText,
            isLoading = ui.isAiLoading,
            provider = provider,
            onDismiss = { showAiAssistantDialog = false },
            onAnalyze = { viewModel.requestGeminiChartSummary() }
        )
    }

    // ── 5. UI Tree ───────────────────────────────────────────────────────
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(TvBackground)
            .statusBarsPadding()
    ) {
        Surface(color = TvBackground, modifier = Modifier.fillMaxWidth()) {
            Column {
                DetailTopBar(
                    pair = pair,
                    onNavigateToDashboard = onNavigateToDashboard,
                    isConnected = isConnected,
                    onOpenLogcat = { showLogcatDialog = true },
                    strategyMode = strategyMode,
                    currentPrice = displayPrice,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
                HorizontalDivider(color = TvBorder.copy(alpha = 0.7f), thickness = 1.dp)
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            // ── Hero Top Card: Harga + Kontrol + Grafik Candlestick ────
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = TvCardBackground,
                border = BorderStroke(1.dp, TvBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    DetailPriceHeader(
                        price = displayPrice,
                        change24h = change24h,
                        activityText = activityText,
                        activityColor = activityColor,
                        quoteAsset = pair.quoteAsset,
                        baseAsset = pair.baseAsset,
                        symbol = pair.symbol,
                        isFavorite = isFavorite
                    )

                    Spacer(Modifier.height(14.dp))

                    DetailControlsRow(
                        selectedTimeframe = selectedTimeframe,
                        onSelectTimeframe = { viewModel.selectTimeframe(it) },
                        priceAlerts = priceAlerts,
                        isFavorite = isFavorite,
                        onOpenAlerts = { showPriceAlertDialog = true },
                        onOpenPortfolio = { viewModel.openPortfolio() },
                        onOpenAiAssistant = { showAiAssistantDialog = true },
                        onOpenSimulation = { viewModel.openSimulation(pair) },
                        onOpenLearning = { viewModel.openLearning() },
                        onOpenSignalLogs = { viewModel.openSignalLogs() },
                        onToggleFavorite = {
                            viewModel.toggleFavorite(pair.symbol)
                            HapticUtil.vibrateTick(context)
                        }
                    )

                    Spacer(Modifier.height(14.dp))

                    DetailChartSection(
                        candles = candles,
                        tick = tick,
                        signal = signal,
                        pair = pair,
                        selectedTimeframe = selectedTimeframe,
                        onOpenLandscapeChart = onOpenLandscapeChart
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // ── 4 Analysis Tabs Strip ───────────────────────────────────
            DetailAnalysisTabStrip(
                selectedTab = selectedTab,
                onSelectTab = { selectedTab = it }
            )

            Spacer(Modifier.height(14.dp))

            // ── Active Tab Content ──────────────────────────────────────
            when (selectedTab) {
                DetailAnalysisTab.RINGKASAN -> {
                    DetailKeyLevelsSummaryCard(
                        signal = signal,
                        quoteAsset = pair.quoteAsset,
                        isHolding = isHolding,
                        onOpenExecutionTab = { selectedTab = DetailAnalysisTab.EKSEKUSI }
                    )

                    Spacer(Modifier.height(12.dp))

                    if (!(isScalping && isHolding)) {
                        MarketConditionCard(
                            structure = marketStructure,
                            indicators = indicators,
                            signal = signal,
                            strategyMode = strategyMode,
                            scalping = isScalping,
                            onRetry = { viewModel.refreshMtfForActiveSymbol() },
                            mtfState = mtfState
                        )

                        Spacer(Modifier.height(12.dp))
                    }

                    ImportantLevelsCard(
                        signal = signal,
                        structure = marketStructure,
                        price = displayPrice,
                        quoteAsset = pair.quoteAsset
                    )
                }

                DetailAnalysisTab.EKSEKUSI -> {
                    when (resolveDetailScalpPanel(isScalping = isScalping, isHolding = isHolding)) {
                        DetailScalpPanel.EXIT_FSM -> {
                            if (paperSnapshot != null) {
                                PaperExitFsmCard(
                                    snapshot = paperSnapshot,
                                    autoTradeConfig = paperConfig,
                                    exitParams = scalpingRuntime.exit,
                                    quoteAsset = pair.quoteAsset,
                                    onOpenSettings = { viewModel.openSettings() }
                                )

                                Spacer(Modifier.height(12.dp))
                            }
                        }

                        DetailScalpPanel.SCALPING_DESK -> {
                            ScalpDeskCard(
                                symbol = scalpSymbol,
                                signal = signal,
                                currentPrice = displayPrice,
                                quoteAsset = pair.quoteAsset,
                                exchange = marketDataSource.name,
                                fees = tradingFees,
                                runtimeConfig = scalpingRuntime,
                                hasPaperPosition = paperSnapshot != null
                            )

                            Spacer(Modifier.height(12.dp))

                            PaperTradeDeskCard(
                                snapshot = paperSnapshot,
                                config = paperConfig,
                                exitParams = scalpingRuntime.exit,
                                quoteAsset = pair.quoteAsset,
                                canAutoBuy = scalpReadiness.canAutoBuy,
                                onConfigChange = { viewModel.updatePaperAutoTradeConfig(it) },
                                onOpenSettings = { viewModel.openSettings() }
                            )

                            Spacer(Modifier.height(12.dp))
                        }

                        DetailScalpPanel.NONE -> Unit
                    }

                    WaitingEntryRadarCard(
                        signal = signal,
                        strategyMode = strategyMode,
                        scalping = isScalping,
                        hideAnalysis = isScalping,
                        fees = tradingFees,
                        currentPrice = displayPrice,
                        baseAsset = pair.baseAsset,
                        quoteAsset = pair.quoteAsset,
                        exchange = marketDataSource.name,
                        slippagePct = scalpingRuntime.slippagePct,
                        availableIdr = availableIdr,
                        availableCoin = availableCoin,
                        avgBuyPrice = avgBuyPrice,
                        isRealBuyMode = isRealBuyMode,
                        orderBookBids = orderBookBids,
                        orderBookAsks = orderBookAsks,
                        buyCooldownRemainingMs = if (isRealBuyMode) 0L else buyCooldownRemainingMs,
                        buyCooldownTotalMs = if (isRealBuyMode) 0L else buyCooldownTotalMs,
                        buyCooldownReason = if (isRealBuyMode) null else buyCooldownReason,
                        onExecuteBuy = { nominalIdr, customBuyPrice, tp1Price, tp2Price ->
                            val price = latestDisplayPrice
                            val execPrice = when {
                                customBuyPrice > 0.0 -> customBuyPrice
                                price > 0.0 -> price
                                else -> latestSignal.entryPrice
                            }
                            if (execPrice > 0) {
                                if (latestIsReal) {
                                    viewModel.executeRealTrade(
                                        latestPair.symbol, "buy", execPrice, nominalIdr, tp1Price, tp2Price
                                    ) { success, msg ->
                                        buyCooldownRemainingMs = 0L
                                        buyCooldownTotalMs = 0L
                                        buyCooldownReason = null
                                        if (success) HapticUtil.vibrateTradeSuccess(context)
                                        else HapticUtil.vibrateTradeFailure(context)
                                        android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_LONG).show()
                                    }
                                } else {
                                    val qty = nominalIdr / execPrice
                                    val orderType = if (price > 0.0 && execPrice < price) {
                                        agu.analys.trading.SimulationOrderType.LIMIT
                                    } else {
                                        agu.analys.trading.SimulationOrderType.MARKET
                                    }
                                    val res = viewModel.submitSimulationOrder(
                                        side = agu.analys.trading.SimulationOrderSide.BUY,
                                        type = orderType,
                                        price = execPrice,
                                        quantity = qty
                                    )
                                    val isSuccess = res is agu.analys.trading.SimulationOrderResult.Success
                                    val msg = when (res) {
                                        is agu.analys.trading.SimulationOrderResult.Success -> res.message
                                        is agu.analys.trading.SimulationOrderResult.Error -> res.message
                                    }
                                    if (orderType == agu.analys.trading.SimulationOrderType.MARKET && isSuccess) {
                                        viewModel.setOwnership(
                                            true, execPrice, quantity = qty, invested = nominalIdr, isReal = false
                                        )
                                    }
                                    if (isSuccess) {
                                        HapticUtil.vibrateTradeSuccess(context)
                                        buyCooldownRemainingMs = 0L
                                        android.widget.Toast.makeText(context, "Simulasi: $msg", android.widget.Toast.LENGTH_SHORT).show()
                                    } else {
                                        HapticUtil.vibrateTradeFailure(context)
                                        buyCooldownTotalMs = 3500L
                                        buyCooldownRemainingMs = 3500L
                                        buyCooldownReason = "Simulasi: $msg"
                                    }
                                }
                            } else {
                                HapticUtil.vibrateTradeFailure(context)
                                if (latestIsReal) {
                                    buyCooldownRemainingMs = 0L
                                    buyCooldownTotalMs = 0L
                                    buyCooldownReason = null
                                    android.widget.Toast.makeText(
                                        context,
                                        "Harga belum tersedia dari pasar. Coba sesaat lagi.",
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                } else {
                                    buyCooldownTotalMs = 3000L
                                    buyCooldownRemainingMs = 3000L
                                    buyCooldownReason = "Harga belum tersedia dari pasar. Menunggu tick baru..."
                                }
                            }
                        },
                        onExecuteSell = { sellQty, isAutoSell, tp1P, tp1Pct, tp2P, tp2Pct ->
                            val topBid = latestBids.firstOrNull { it.price > 0.0 }?.price
                            val execPrice = topBid
                                ?: latestDisplayPrice.takeIf { it > 0.0 }
                                ?: latestSignal.targetPrice1
                            if (execPrice > 0) {
                                viewModel.executeSellOrders(
                                    pair = latestPair,
                                    sellQty = sellQty,
                                    marketPrice = execPrice,
                                    isAutoTpEnabled = isAutoSell,
                                    tp1Price = tp1P,
                                    tp1Percent = tp1Pct,
                                    tp2Price = tp2P,
                                    tp2Percent = tp2Pct,
                                    isRealMode = latestIsReal
                                ) { success, msg ->
                                    if (success) HapticUtil.vibrateTradeSuccess(context)
                                    else HapticUtil.vibrateTradeFailure(context)
                                    android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_LONG).show()
                                }
                            } else {
                                HapticUtil.vibrateTradeFailure(context)
                                android.widget.Toast.makeText(
                                    context,
                                    "Harga belum tersedia dari pasar.",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        spotPosition = currentPosition,
                        sellSignalState = effectiveSellSignal,
                        positionContext = effectivePositionContext,
                        workflow = effectiveWorkflow,
                        onSetTrailingStop = { enabled, pct ->
                            viewModel.setTrailingStop(pair.symbol, enabled, pct)
                            HapticUtil.vibrateTradeSuccess(context)
                            android.widget.Toast.makeText(
                                context,
                                if (enabled) "Trailing $pct% aktif" else "Trailing off",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        },
                        onSetTieredTrailingStop = { enabled, pct, isTiered, json ->
                            viewModel.setTrailingStop(pair.symbol, enabled, pct, isTiered, json)
                            HapticUtil.vibrateTradeSuccess(context)
                            android.widget.Toast.makeText(
                                context,
                                if (enabled) "Trailing $pct% ${if (isTiered) "(Smart Step Aktif)" else ""} disimpan"
                                else "Trailing off",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        },
                        onResetTrailingTrigger = { viewModel.resetTrailingTrigger() },
                        onSetAutoSellParams = { enabled, tp1Price, tp1Percent, tp2Price, tp2Percent ->
                            viewModel.setAutoSellParams(enabled, tp1Price, tp1Percent, tp2Price, tp2Percent) { _, msg ->
                                android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_LONG).show()
                            }
                            HapticUtil.vibrateTradeSuccess(context)
                        },
                        onDeployTrailingOrder = {
                            val deployed = viewModel.deployTrailingOrder(pair.symbol)
                            if (deployed) {
                                HapticUtil.vibrateTradeSuccess(context)
                                android.widget.Toast.makeText(context, "Trailing Aktif!", android.widget.Toast.LENGTH_SHORT).show()
                            } else {
                                android.widget.Toast.makeText(
                                    context,
                                    "Trailing tidak diaktifkan: exit pair ini sedang dipegang engine paper (P2).",
                                    android.widget.Toast.LENGTH_LONG
                                ).show()
                            }
                        },
                        onCancelTrailingOrder = {
                            viewModel.cancelTrailingOrder(pair.symbol)
                            HapticUtil.vibrateTradeSuccess(context)
                            android.widget.Toast.makeText(context, "Trailing Dimatikan", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    )
                }

                DetailAnalysisTab.TEKNIKAL -> {
                    DetailTechnicalDetailsSection(
                        indicators = indicators,
                        structure = marketStructure,
                        volume24h = volume24h,
                        scalping = isScalping,
                        signal = signal,
                        price = displayPrice,
                        quoteAsset = pair.quoteAsset,
                        defaultExpanded = true
                    )

                    Spacer(Modifier.height(12.dp))

                    ImportantLevelsCard(
                        signal = signal,
                        structure = marketStructure,
                        price = displayPrice,
                        quoteAsset = pair.quoteAsset
                    )
                }

                DetailAnalysisTab.RIWAYAT -> {
                    SignalHistoryPanel(
                        history = signalHistory,
                        currentSymbol = pair.symbol,
                        position = effectiveDisplayPosition,
                        onOpenAllLogs = { viewModel.openSignalLogs() },
                        defaultExpanded = true
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
        }

        // ── Docked Bottom Action Bar ────────────────────────────────────
        Surface(color = TvSurface, modifier = Modifier.fillMaxWidth()) {
            Column {
                HorizontalDivider(color = TvBorder, thickness = 1.dp)
                DetailBottomActions(
                    marketDataSource = marketDataSource,
                    onOpenPortfolio = { viewModel.openPortfolio() },
                    onOpenExchange = { openExchange(context, marketDataSource) },
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }

        if (showLogcatDialog) {
            LogcatDiagnosticDialog(onDismissRequest = { showLogcatDialog = false })
        }
    }
}

@Composable
private fun DetailAnalysisTabStrip(
    selectedTab: DetailAnalysisTab,
    onSelectTab: (DetailAnalysisTab) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = TvSurface,
        border = BorderStroke(1.dp, TvBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            DetailAnalysisTab.entries.forEach { tab ->
                val active = tab == selectedTab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) TvCyan.copy(alpha = 0.14f) else Color.Transparent)
                        .border(
                            width = 1.dp,
                            color = if (active) TvCyan.copy(alpha = 0.55f) else Color.Transparent,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable { onSelectTab(tab) }
                        .padding(vertical = 10.dp, horizontal = 4.dp)
                        .testTag("detail_tab_${tab.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tab.label,
                        color = if (active) TvCyan else TvTextSecondary,
                        fontSize = 11.5.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailKeyLevelsSummaryCard(
    signal: AISignalState,
    quoteAsset: String,
    isHolding: Boolean,
    onOpenExecutionTab: () -> Unit
) {
    val actionColor = when (signal.action) {
        SignalAction.BUY -> TvGreen
        SignalAction.SELL -> TvRed
        SignalAction.HOLD -> TvAmber
    }
    val actionLabel = when {
        isHolding -> "POSISI AKTIF"
        signal.action == SignalAction.BUY -> "BUY SETUP"
        signal.action == SignalAction.SELL -> "SELL"
        else -> "OBSERVASI"
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = TvCardBackground,
        border = BorderStroke(1.dp, TvBorder)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "LEVEL KUNCI SINYAL",
                    color = TvTextSecondary,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.7.sp
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = actionColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, actionColor.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = "$actionLabel · ${signal.confidence}%",
                        color = actionColor,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KeyLevelMetricBox(
                    label = "Entry",
                    value = if (signal.entryPrice > 0.0) {
                        PriceFormatter.formatPrice(signal.entryPrice, quoteAsset = quoteAsset)
                    } else "—",
                    valueColor = TvCyan,
                    modifier = Modifier.weight(1f)
                )
                KeyLevelMetricBox(
                    label = "TP1",
                    value = if (signal.targetPrice1 > 0.0) {
                        PriceFormatter.formatPrice(signal.targetPrice1, quoteAsset = quoteAsset)
                    } else "—",
                    valueColor = TvGreen,
                    modifier = Modifier.weight(1f)
                )
                KeyLevelMetricBox(
                    label = "SL",
                    value = if (signal.stopLoss > 0.0) {
                        PriceFormatter.formatPrice(signal.stopLoss, quoteAsset = quoteAsset)
                    } else "—",
                    valueColor = TvRed,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(12.dp))

            OutlinedButton(
                onClick = onOpenExecutionTab,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("btn_open_execution_tab"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = TvCyan),
                border = BorderStroke(1.dp, TvCyan.copy(alpha = 0.45f))
            ) {
                Text(
                    text = if (isHolding) "Kelola Posisi & Exit di Tab Eksekusi" else "Buka Tab Eksekusi",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun KeyLevelMetricBox(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = TvSurface,
        border = BorderStroke(1.dp, TvBorder.copy(alpha = 0.8f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
            Text(
                text = label,
                color = TvTextSecondary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MonoNumberStyle.copy(
                    color = valueColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
