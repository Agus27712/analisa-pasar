package agu.analys.viewmodel

import android.content.Context
import agu.analys.ai.FirebaseGeminiClient
import agu.analys.ai.GeminiAutoTradeConfig
import agu.analys.ai.GeminiAutoTradeUiState
import agu.analys.ai.GeminiAutoTradeValidator
import agu.analys.ai.GeminiDecisionLog
import agu.analys.ai.GeminiDecisionPayload
import agu.analys.engine.scan.MarketScanCandidate
import agu.analys.engine.scan.MarketScanOutput
import agu.analys.engine.scan.MarketScanProvider
import agu.analys.config.FeeSchedule
import agu.analys.config.MarketDataSource
import agu.analys.data.OrderBookDepthCache
import agu.analys.model.MarketTick
import agu.analys.model.TradingPair
import agu.analys.service.IndodaxRateGate
import agu.analys.service.TokocryptoRateGate
import agu.analys.trading.SimulationOrderResult
import agu.analys.trading.SimulationOrderSide
import agu.analys.trading.SimulationOrderType
import agu.analys.trading.SpotPosition
import agu.analys.trading.SpotPositionStore
import agu.analys.util.AppLogManager
import agu.analys.util.AppPreferences
import agu.analys.util.DashboardRanking
import agu.analys.util.ExchangeRateManager
import agu.analys.util.PriceFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.resume

/**
 * Koordinator eksekusi otonom berbasis Firebase AI Logic (Gemini).
 *
 * Peran penuh:
 * - Memilih maksimal 1 pair terbaik di bursa aktif (ditampilkan di kartu Gemini Auto-Pilot).
 * - Mengevaluasi entry BUY / HOLD / WAIT dan posisi terbuka (HOLD / EXIT_SELL).
 * - Mengeksekusi order Taker (`MARKET`) langsung di mode Paper atau Real sesuai mode aktif.
 * - Penjaga deterministik: batas posisi, cooldown, spread, Net R:R setelah fee Taker + slippage,
 *   gerbang PIN/API key mode Real, dan hard Stop-Loss darurat per tick harga.
 */
class GeminiAutoTradeCoordinator(
    private val appContext: Context,
    private val scope: CoroutineScope,
    private val prefs: AppPreferences,
    private val positionStore: SpotPositionStore,
    private val simCoordinator: SimulationCoordinator,
    private val realCoordinator: RealTradeCoordinator,
    private val isRealModeProvider: () -> Boolean,
    private val dashboardTicksProvider: () -> Map<String, MarketTick>,
    private val strategyModeNameProvider: () -> String,
    private val refreshPositionsCallback: (String) -> Unit
) {
    private val evalMutex = Mutex()
    private val emergencyInFlight = ConcurrentHashMap.newKeySet<String>()
    private val managedKeys = ConcurrentHashMap.newKeySet<String>()
    private var loopJob: Job? = null

    private val initialConfig = GeminiAutoTradeConfig.fromJson(prefs.geminiAutoTradeConfigJson)
    private val initialLogs = GeminiDecisionLog.decodeList(prefs.geminiAutoTradeLogsJson)

    private val _uiState = MutableStateFlow(
        GeminiAutoTradeUiState(
            config = initialConfig,
            isRunning = initialConfig.enabled,
            activeModeLabel = if (isRealModeProvider()) "REAL" else "PAPER",
            activeExchange = prefs.marketDataSource.name,
            statusMessage = if (initialConfig.enabled) {
                "Menunggu jadwal evaluasi Gemini..."
            } else {
                "Gemini Auto-Trade nonaktif"
            },
            logs = initialLogs
        )
    )
    val uiState: StateFlow<GeminiAutoTradeUiState> = _uiState.asStateFlow()

    init {
        managedKeys.addAll(prefs.getGeminiManagedSymbols())
        refreshModeAndGuards()
        if (initialConfig.enabled) {
            startLoop()
        }
    }

    fun setEnabled(enabled: Boolean) {
        val updated = _uiState.value.config.copy(enabled = enabled).normalized()
        updateConfig(updated)
    }

    fun updateConfig(config: GeminiAutoTradeConfig) {
        val normalized = config.normalized()
        prefs.geminiAutoTradeConfigJson = normalized.toJsonString()
        val gate = checkExecutionGate(prefs.marketDataSource, isRealModeProvider())
        _uiState.update { state ->
            state.copy(
                config = normalized,
                isRunning = normalized.enabled,
                activeModeLabel = if (isRealModeProvider()) "REAL" else "PAPER",
                activeExchange = prefs.marketDataSource.name,
                blockerReason = gate,
                statusMessage = when {
                    !normalized.enabled -> "Gemini Auto-Trade nonaktif"
                    gate != null -> gate
                    else -> "Aktif (${if (isRealModeProvider()) "REAL" else "PAPER"} · ${prefs.marketDataSource.name})"
                }
            )
        }
        AppLogManager.service(
            "GeminiAutoTrade",
            "⚙️ Konfigurasi Gemini diperbarui: aktif=${normalized.enabled}, interval=${normalized.intervalSeconds}d, minConf=${normalized.minConfidence}%, maxPos=${normalized.maxConcurrentPositions}"
        )
        if (normalized.enabled) {
            startLoop()
        } else {
            stopLoop()
        }
    }

    fun triggerNow() {
        refreshModeAndGuards()
        val cfg = _uiState.value.config
        if (!cfg.enabled) {
            _uiState.update {
                it.copy(statusMessage = "Aktifkan sakelar Gemini Auto-Trade dulu sebelum evaluasi manual.")
            }
            return
        }
        scope.launch(Dispatchers.IO) {
            runCycleSafely()
        }
    }

    fun onExchangeChanged(newExchange: String) {
        MarketScanProvider.onExchangeChanged(newExchange)
        refreshModeAndGuards()
        if (_uiState.value.config.enabled) {
            startLoop()
        }
        AppLogManager.service(
            "GeminiAutoTrade",
            "🔀 Bursa aktif beralih ke ${newExchange.uppercase()}; evaluasi Gemini kini terkunci ke ${newExchange.uppercase()}."
        )
    }

    fun refreshModeAndGuards() {
        val source = prefs.marketDataSource
        val isReal = isRealModeProvider()
        val gate = checkExecutionGate(source, isReal)
        val managedCount = countManagedActivePositions(source.name, isReal)
        _uiState.update { state ->
            state.copy(
                activeModeLabel = if (isReal) "REAL" else "PAPER",
                activeExchange = source.name,
                blockerReason = gate,
                managedPositionCount = managedCount,
                statusMessage = when {
                    !state.config.enabled -> "Gemini Auto-Trade nonaktif"
                    gate != null -> gate
                    state.isEvaluating -> state.statusMessage
                    else -> "Aktif (${if (isReal) "REAL" else "PAPER"} · ${source.name})"
                }
            )
        }
    }

    /**
     * Penjaga darurat deterministik per tick harga (hemat tanpa alokasi prefs):
     * hanya berjalan jika pair termasuk posisi terkelola Gemini dan menyentuh lantai Stop-Loss.
     */
    fun onPriceTick(symbol: String, exchange: String, currentPrice: Double) {
        if (currentPrice <= 0.0 || !currentPrice.isFinite()) return
        val cfg = _uiState.value.config
        if (!cfg.enabled) return
        val normSym = symbol.trim().uppercase().replace("_", "")
        val managedKey = "${exchange.trim().uppercase()}|$normSym"
        if (!managedKeys.contains(managedKey)) return

        val isReal = isRealModeProvider()
        val pos = positionStore.get(normSym, isReal = isReal, exchange = exchange)
        if (!pos.isHolding || pos.quantity <= 0.0 || pos.entryPrice <= 0.0) {
            clearManagedSymbol(exchange, normSym)
            return
        }

        val slFloor = if (pos.stopLossPrice > 0.0) {
            pos.stopLossPrice
        } else {
            pos.entryPrice * (1.0 - cfg.emergencySlPct / 100.0)
        }
        if (currentPrice > slFloor) return

        val lockKey = "$managedKey|$isReal"
        if (!emergencyInFlight.add(lockKey)) return

        scope.launch(Dispatchers.IO) {
            try {
                val latestPos = positionStore.get(normSym, isReal = isReal, exchange = exchange)
                if (!latestPos.isHolding || latestPos.quantity <= 0.0) {
                    clearManagedSymbol(exchange, normSym)
                    return@launch
                }
                val gate = checkExecutionGate(prefs.marketDataSource, isReal)
                if (isReal && gate != null) {
                    AppLogManager.trade(
                        "GeminiEmergencySL",
                        "⛔ [$normSym] Stop-Loss darurat Gemini tertahan ($gate)"
                    )
                    return@launch
                }
                val ok = executeTakerSell(
                    symbol = normSym,
                    exchange = exchange,
                    isReal = isReal,
                    quantity = latestPos.quantity,
                    marketPrice = currentPrice,
                    position = latestPos,
                    reason = "Gemini Stop-Loss Darurat (${PriceFormatter.formatPrice(currentPrice, quoteAsset = GeminiAutoTradeValidator.extractQuoteAsset(normSym))})"
                )
                if (ok) {
                    appendDecisionLog(
                        GeminiDecisionLog(
                            timestampMs = System.currentTimeMillis(),
                            exchange = exchange.uppercase(),
                            executionMode = if (isReal) "REAL" else "PAPER",
                            selectedPair = normSym,
                            action = "EMERGENCY_SL",
                            executed = true,
                            confidence = 100,
                            modelUsed = "deterministic-guard",
                            summary = "Hard Stop-Loss terpicu @ ${PriceFormatter.formatPrice(currentPrice, quoteAsset = GeminiAutoTradeValidator.extractQuoteAsset(normSym))}"
                        )
                    )
                }
            } finally {
                emergencyInFlight.remove(lockKey)
                refreshModeAndGuards()
            }
        }
    }

    fun stop() {
        stopLoop()
    }

    private fun startLoop() {
        loopJob?.cancel()
        loopJob = scope.launch(Dispatchers.IO) {
            while (isActive && _uiState.value.config.enabled) {
                runCycleSafely()
                val intervalMs = _uiState.value.config.intervalSeconds.toLong() * 1000L
                _uiState.update { it.copy(nextEvalAtMs = System.currentTimeMillis() + intervalMs) }
                delay(intervalMs)
            }
        }
    }

    private fun stopLoop() {
        loopJob?.cancel()
        loopJob = null
        _uiState.update { it.copy(isRunning = false, isEvaluating = false, nextEvalAtMs = 0L) }
    }

    private fun checkExecutionGate(source: MarketDataSource, isReal: Boolean): String? {
        if (!isReal) return null
        if (AppPreferences.isKeyStoreRecoveryOccurred) {
            return "KeyStore recovery terdeteksi; simpan ulang API Key sebelum trading Real."
        }
        val hasCreds = if (source == MarketDataSource.TOKOCRYPTO) {
            prefs.hasTokocryptoCredentials()
        } else {
            prefs.hasIndodaxCredentials()
        }
        if (!hasCreds) {
            return "API Key & Secret ${source.label} belum dikonfigurasi untuk mode Real."
        }
        if (prefs.hasSecurityPin() && !realCoordinator.isPinUnlocked.value) {
            return "PIN Keamanan terkunci — buka PIN terlebih dahulu untuk eksekusi Real."
        }
        return null
    }

    private suspend fun runCycleSafely() {
        if (!evalMutex.tryLock()) return
        try {
            runCycle()
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            AppLogManager.service("GeminiAutoTrade", "❌ Evaluasi Gemini gagal: ${t.message}")
            _uiState.update {
                it.copy(
                    isEvaluating = false,
                    statusMessage = "Error evaluasi Gemini: ${t.message ?: t.javaClass.simpleName}"
                )
            }
        } finally {
            evalMutex.unlock()
        }
    }

    private suspend fun runCycle() {
        val cfg = _uiState.value.config
        if (!cfg.enabled) return

        val source = prefs.marketDataSource
        val activeExchange = source.name
        val isReal = isRealModeProvider()
        val modeLabel = if (isReal) "REAL" else "PAPER"
        val nowMs = System.currentTimeMillis()

        val gate = checkExecutionGate(source, isReal)
        if (gate != null) {
            _uiState.update {
                it.copy(
                    isEvaluating = false,
                    activeModeLabel = modeLabel,
                    activeExchange = activeExchange,
                    blockerReason = gate,
                    statusMessage = gate
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                isEvaluating = true,
                activeModeLabel = modeLabel,
                activeExchange = activeExchange,
                blockerReason = null,
                statusMessage = "Memindai pasar $activeExchange & meminta analisis Gemini..."
            )
        }

        // 1. Pindai pasar hanya untuk bursa aktif; hormati rate gate 429 dengan fallback live ticks.
        val rateBlocked = if (source == MarketDataSource.TOKOCRYPTO) {
            TokocryptoRateGate.shouldBlock(nowMs)
        } else {
            IndodaxRateGate.shouldBlock(nowMs)
        }

        val liveTicks = dashboardTicksProvider()
        val scanOutput: MarketScanOutput = if (rateBlocked) {
            MarketScanProvider.scanFromLiveTicks(appContext, activeExchange, liveTicks.values)
        } else {
            val fresh = MarketScanProvider.scanActiveExchange(
                context = appContext,
                requestedExchange = activeExchange,
                deepEvalCount = 6,
                forceRefresh = false
            )
            if (fresh.available) fresh else {
                MarketScanProvider.scanFromLiveTicks(appContext, activeExchange, liveTicks.values)
            }
        }

        val openPositions = collectActivePositions(activeExchange, isReal)
        if (!scanOutput.available && openPositions.isEmpty()) {
            val errMsg = scanOutput.error ?: "Data scan $activeExchange belum tersedia."
            _uiState.update { it.copy(isEvaluating = false, statusMessage = errMsg) }
            return
        }

        val slippagePct = prefs.scalpingRuntimeConfig.slippagePct
        val usdtIdrRate = ExchangeRateManager.currentRate().takeIf { it > 1000.0 } ?: scanOutput.usdtIdrRate
        val idrBalance = availableQuoteBalance("IDR", isReal)
        val usdtBalance = if (source == MarketDataSource.TOKOCRYPTO) availableQuoteBalance("USDT", isReal) else 0.0

        val systemInstruction = buildSystemInstruction(
            exchange = activeExchange,
            modeLabel = modeLabel,
            slippagePct = slippagePct,
            config = cfg
        )
        val prompt = buildEvaluationPrompt(
            source = source,
            modeLabel = modeLabel,
            idrBalance = idrBalance,
            usdtBalance = usdtBalance,
            usdtIdrRate = usdtIdrRate,
            slippagePct = slippagePct,
            config = cfg,
            scan = scanOutput,
            openPositions = openPositions,
            liveTicks = liveTicks
        )

        val payload: GeminiDecisionPayload = FirebaseGeminiClient.generateTradingDecision(
            prompt = prompt,
            systemInstruction = systemInstruction,
            apiKey = prefs.geminiApiKey
        )

        // Pastikan bursa aktif tidak berpindah saat Gemini sedang berpikir
        if (prefs.marketDataSource != source) {
            AppLogManager.service(
                "GeminiAutoTrade",
                "⚠️ Bursa berpindah selama evaluasi Gemini; keputusan $activeExchange dibatalkan."
            )
            _uiState.update { it.copy(isEvaluating = false, statusMessage = "Bursa berpindah; keputusan dibuang.") }
            return
        }

        // 2. Evaluasi posisi terbuka terlebih dahulu (EXIT_SELL -> Taker MARKET)
        val openMap = openPositions.associateBy { it.symbol.uppercase().replace("_", "") }
        var exitExecutedSummary: String? = null
        for (exitDec in payload.exitDecisions) {
            if (!exitDec.decision.equals("EXIT_SELL", ignoreCase = true)) continue
            val normSym = exitDec.symbol.uppercase().replace("_", "")
            val pos = openMap[normSym] ?: continue
            val isManaged = managedKeys.contains("${activeExchange.uppercase()}|$normSym") ||
                prefs.isGeminiManagedSymbol(activeExchange, normSym)
            if (!isManaged) continue

            val currentPrice = liveTicks[normSym]?.price
                ?: scanOutput.pairs.firstOrNull { it.symbol.equals(normSym, true) }?.price
                ?: pos.entryPrice
            if (currentPrice <= 0.0) continue

            val ok = executeTakerSell(
                symbol = normSym,
                exchange = activeExchange,
                isReal = isReal,
                quantity = pos.quantity,
                marketPrice = currentPrice,
                position = pos,
                reason = "Gemini Exit: ${exitDec.reason.ifBlank { "Sinyal keluar" }}"
            )
            appendDecisionLog(
                GeminiDecisionLog(
                    timestampMs = System.currentTimeMillis(),
                    exchange = activeExchange,
                    executionMode = modeLabel,
                    selectedPair = normSym,
                    action = "EXIT_SELL",
                    executed = ok,
                    confidence = payload.confidence,
                    modelUsed = payload.modelUsed,
                    summary = exitDec.reason.ifBlank { "Exit Taker MARKET" },
                    rejectReason = if (ok) null else "Eksekusi jual gagal"
                )
            )
            if (ok) {
                exitExecutedSummary = "EXIT $normSym sukses"
            }
        }

        // 3. Validasi pilihan maksimal 1 pair di bursa aktif
        val pickedPair = payload.selectedPair.trim().uppercase().replace("_", "")
        val validPickedPair = pickedPair.takeIf {
            it.isNotBlank() && DashboardRanking.symbolListed(source, it)
        }

        // 4. Validasi & eksekusi BUY Taker jika diminta Gemini
        val activePositionsAfterExits = collectActivePositions(activeExchange, isReal)
        val alreadyHoldingPicked = pickedPair.isNotBlank() &&
            activePositionsAfterExits.any { it.symbol.equals(pickedPair, ignoreCase = true) }

        val targetQuote = if (pickedPair.isNotBlank()) {
            GeminiAutoTradeValidator.extractQuoteAsset(pickedPair, source.defaultQuoteAsset)
        } else {
            source.defaultQuoteAsset
        }
        val quoteBalanceForPick = availableQuoteBalance(targetQuote, isReal)
        val pickTick = liveTicks[pickedPair]
            ?: liveTicks.values.firstOrNull { it.symbol.equals(pickedPair, ignoreCase = true) }
        val pickPrice = pickTick?.price?.takeIf { it > 0.0 }
            ?: scanOutput.pairs.firstOrNull { it.symbol.equals(pickedPair, true) }?.price
            ?: 0.0
        val spreadPct = computeOrderBookSpreadPct(pickedPair, activeExchange)
        val lastSoldAt = if (!isReal && pickedPair.isNotBlank()) {
            positionStore.lastPaperSoldAt(pickedPair, activeExchange)
        } else {
            0L
        }

        var entryLogAction = payload.entryAction
        var entryExecuted = false
        var entryRejectReason: String? = null
        var finalSummary = listOfNotNull(
            exitExecutedSummary,
            payload.entryReason.takeIf { it.isNotBlank() } ?: payload.selectedReason.takeIf { it.isNotBlank() }
        ).joinToString(" · ").ifBlank { payload.marketRegime }

        if (payload.entryAction.equals("BUY", ignoreCase = true)) {
            val validation = GeminiAutoTradeValidator.validateEntryDecision(
                payload = payload,
                exchange = activeExchange,
                currentPrice = pickPrice,
                spreadPct = spreadPct,
                availableQuoteBalance = quoteBalanceForPick,
                usdtIdrRate = usdtIdrRate,
                activeOpenPositionsCount = activePositionsAfterExits.size,
                alreadyHoldingSymbol = alreadyHoldingPicked,
                lastClosedAtMs = lastSoldAt,
                nowMs = System.currentTimeMillis(),
                slippagePct = slippagePct,
                config = cfg,
                isSymbolListed = { sym -> DashboardRanking.symbolListed(source, sym) }
            )

            if (!validation.approved) {
                entryRejectReason = validation.rejectReason
                entryLogAction = "REJECTED"
                AppLogManager.service(
                    "GeminiAutoTrade",
                    "🛡️ [$pickedPair] BUY Gemini ditolak guardrail: ${validation.rejectReason}"
                )
            } else {
                val buyOk = executeTakerBuy(
                    validation = validation,
                    exchange = activeExchange,
                    isReal = isReal,
                    currentPrice = pickPrice,
                    source = source
                )
                entryExecuted = buyOk
                if (buyOk) {
                    entryLogAction = "BUY"
                    finalSummary = String.format(
                        Locale.US,
                        "BUY Taker %s @ %s | TP +%.2f%% net | SL -%.2f%% (R:R %.2f)",
                        validation.normalizedSymbol,
                        PriceFormatter.formatPrice(pickPrice, quoteAsset = validation.quoteAsset),
                        validation.netTpPct,
                        kotlin.math.abs(validation.netSlPct),
                        validation.netRr
                    )
                } else {
                    entryRejectReason = "Order BUY gagal dieksekusi di jalur $modeLabel."
                }
            }
        }

        appendDecisionLog(
            GeminiDecisionLog(
                timestampMs = System.currentTimeMillis(),
                exchange = activeExchange,
                executionMode = modeLabel,
                selectedPair = validPickedPair ?: pickedPair,
                action = entryLogAction,
                executed = entryExecuted,
                confidence = payload.confidence,
                modelUsed = payload.modelUsed,
                summary = finalSummary,
                rejectReason = entryRejectReason
            )
        )

        val updatedCount = countManagedActivePositions(activeExchange, isReal)
        _uiState.update { state ->
            state.copy(
                isEvaluating = false,
                activeModeLabel = modeLabel,
                activeExchange = activeExchange,
                lastModelUsed = "${payload.modelUsed} (${payload.thinkingLevel})",
                lastEvalAtMs = System.currentTimeMillis(),
                selectedPair = validPickedPair ?: pickedPair.ifBlank { state.selectedPair },
                selectedReason = payload.selectedReason.ifBlank { state.selectedReason },
                lastActionSummary = finalSummary,
                managedPositionCount = updatedCount,
                statusMessage = when {
                    entryExecuted -> "Eksekusi BUY $pickedPair sukses ($modeLabel)"
                    entryRejectReason != null -> "$pickedPair ditandai · BUY ditahan: $entryRejectReason"
                    exitExecutedSummary != null -> exitExecutedSummary
                    pickedPair.isNotBlank() -> "Pantau $pickedPair (${payload.entryAction}, ${payload.confidence}%)"
                    else -> "Evaluasi selesai: ${payload.entryAction}"
                }
            )
        }
    }

    private suspend fun executeTakerBuy(
        validation: GeminiAutoTradeValidator.EntryValidationResult,
        exchange: String,
        isReal: Boolean,
        currentPrice: Double,
        source: MarketDataSource
    ): Boolean {
        val sym = validation.normalizedSymbol
        val pair = TradingPair.fromCustomSymbol(
            raw = sym,
            defaultQuote = validation.quoteAsset,
            exchange = exchange
        )
        // Tandai lebih dulu agar armPaperExitEngine tidak mendaftarkan Paper FSM di hook fill simulasi.
        markManagedSymbol(exchange, sym)

        val ok = if (isReal) {
            val (success, msg) = executeMarketRealAwait(
                pair = sym,
                type = "buy",
                price = currentPrice,
                amountOrQty = validation.orderNotionalQuote,
                exchange = exchange
            )
            if (success) {
                val fill = realCoordinator.lastRealFillFor(sym, "buy")
                val fillPrice = fill?.requestedPrice?.takeIf { it.isFinite() && it > 0.0 } ?: currentPrice
                val fillQty = fill?.executedQty?.takeIf { it.isFinite() && it > 0.0 } ?: validation.orderQuantity
                val pos = positionStore.get(sym, isReal = true, exchange = exchange)
                if (!pos.isHolding) {
                    positionStore.markBought(
                        symbol = sym,
                        entryPrice = fillPrice,
                        invested = fillPrice * fillQty,
                        quantity = fillQty,
                        isReal = true,
                        exchange = exchange
                    )
                }
                positionStore.setAutoSellParams(
                    symbol = sym,
                    enabled = false,
                    tp1Price = validation.takeProfitPrice,
                    tp1Percent = 50.0,
                    tp2Price = validation.takeProfitPrice,
                    tp2Percent = 50.0,
                    isReal = true,
                    exchange = exchange,
                    stopLossPrice = validation.stopLossPrice
                )
                refreshPositionsCallback(sym)
                AppLogManager.trade(
                    "GeminiRealBuy",
                    "🤖 [REAL TAKER BUY] $sym @ $fillPrice (qty $fillQty): $msg — " +
                        "catatan: auto-sell bursa dimatikan, pastikan pemantauan Gemini tetap aktif."
                )
            } else {
                AppLogManager.trade("GeminiRealBuyFail", "⚠️ [REAL TAKER BUY GAGAL] $sym: $msg")
            }
            success
        } else {
            val res = simCoordinator.submitOrder(
                pair = pair,
                currentPrice = currentPrice,
                side = SimulationOrderSide.BUY,
                type = SimulationOrderType.MARKET,
                price = currentPrice,
                quantity = validation.orderQuantity,
                strategyMode = strategyModeNameProvider()
            )
            val success = res is SimulationOrderResult.Success
            if (success) {
                positionStore.setAutoSellParams(
                    symbol = sym,
                    enabled = false,
                    tp1Price = validation.takeProfitPrice,
                    tp1Percent = 50.0,
                    tp2Price = validation.takeProfitPrice,
                    tp2Percent = 50.0,
                    isReal = false,
                    exchange = exchange,
                    stopLossPrice = validation.stopLossPrice
                )
                positionStore.setTrailingStop(
                    symbol = sym,
                    enabled = false,
                    trailingPercent = 0.0,
                    isReal = false,
                    exchange = exchange
                )
                refreshPositionsCallback(sym)
                AppLogManager.trade(
                    "GeminiPaperBuy",
                    "🤖 [PAPER TAKER BUY] ${pair.symbol} (${source.label}) @ $currentPrice"
                )
            }
            success
        }

        if (!ok) {
            clearManagedSymbol(exchange, sym)
        }
        return ok
    }

    private suspend fun executeTakerSell(
        symbol: String,
        exchange: String,
        isReal: Boolean,
        quantity: Double,
        marketPrice: Double,
        position: SpotPosition,
        reason: String
    ): Boolean {
        val quote = GeminiAutoTradeValidator.extractQuoteAsset(symbol)
        val pair = TradingPair.fromCustomSymbol(
            raw = symbol,
            defaultQuote = quote,
            exchange = exchange
        )
        val ok = if (isReal) {
            val (success, msg) = executeMarketRealAwait(
                pair = symbol,
                type = "sell",
                price = marketPrice,
                amountOrQty = quantity,
                exchange = exchange
            )
            if (success) {
                positionStore.markSold(symbol, isReal = true, exchange = exchange)
                refreshPositionsCallback(symbol)
                AppLogManager.trade("GeminiRealSell", "🤖 [REAL TAKER SELL] $symbol ($reason): $msg")
            } else {
                AppLogManager.trade("GeminiRealSellFail", "⚠️ [REAL TAKER SELL GAGAL] $symbol: $msg")
            }
            success
        } else {
            val holdMs = if (position.openedAt > 0L) {
                (System.currentTimeMillis() - position.openedAt).coerceAtLeast(0L)
            } else null
            val res = simCoordinator.submitOrder(
                pair = pair,
                currentPrice = marketPrice,
                side = SimulationOrderSide.SELL,
                type = SimulationOrderType.MARKET,
                price = marketPrice,
                quantity = quantity,
                strategyMode = strategyModeNameProvider(),
                holdingDurationMs = holdMs,
                entryPrice = position.entryPrice,
                entryTimestamp = position.openedAt.takeIf { it > 0L }
            )
            val success = res is SimulationOrderResult.Success
            if (success) {
                refreshPositionsCallback(symbol)
                AppLogManager.trade("GeminiPaperSell", "🤖 [PAPER TAKER SELL] $symbol ($reason) @ $marketPrice")
            }
            success
        }

        if (ok) {
            clearManagedSymbol(exchange, symbol)
        }
        return ok
    }

    private suspend fun executeMarketRealAwait(
        pair: String,
        type: String,
        price: Double,
        amountOrQty: Double,
        exchange: String
    ): Pair<Boolean, String> = suspendCancellableCoroutine { cont ->
        realCoordinator.executeMarketRealTrade(
            p = pair,
            t = type,
            pr = price,
            a = amountOrQty,
            tp1 = 0.0,
            tp2 = 0.0,
            exchange = exchange
        ) { success, msg ->
            if (cont.isActive) {
                cont.resume(success to msg)
            }
        }
    }

    private fun markManagedSymbol(exchange: String, symbol: String) {
        val normKey = "${exchange.trim().uppercase()}|${symbol.trim().uppercase().replace("_", "")}"
        managedKeys.add(normKey)
        prefs.setGeminiManagedSymbol(exchange, symbol, true)
    }

    private fun clearManagedSymbol(exchange: String, symbol: String) {
        val normKey = "${exchange.trim().uppercase()}|${symbol.trim().uppercase().replace("_", "")}"
        managedKeys.remove(normKey)
        prefs.setGeminiManagedSymbol(exchange, symbol, false)
    }

    private fun collectActivePositions(exchange: String, isReal: Boolean): List<SpotPosition> =
        positionStore.getAllActivePositions(exchange = exchange, isReal = isReal)
            .filter { it.isHolding && it.quantity > 0.0 }

    private fun countManagedActivePositions(exchange: String, isReal: Boolean): Int {
        val exPrefix = "${exchange.trim().uppercase()}|"
        return collectActivePositions(exchange, isReal).count { pos ->
            val key = "$exPrefix${pos.symbol.trim().uppercase().replace("_", "")}"
            managedKeys.contains(key) || prefs.isGeminiManagedSymbol(exchange, pos.symbol)
        }
    }

    private fun availableQuoteBalance(quoteAsset: String, isReal: Boolean): Double {
        return if (isReal) {
            realCoordinator.realFreeBalanceForQuote(quoteAsset)
        } else {
            simCoordinator.wallet.value.getAvailableQuote(quoteAsset)
        }
    }

    private fun computeOrderBookSpreadPct(symbol: String, exchange: String): Double {
        if (symbol.isBlank()) return Double.NaN
        val book = OrderBookDepthCache.getOrderBook(symbol, exchange) ?: return Double.NaN
        val bestBid = book.first.maxOfOrNull { it.price } ?: return Double.NaN
        val bestAsk = book.second.filter { it.price > 0.0 }.minOfOrNull { it.price } ?: return Double.NaN
        if (bestBid <= 0.0 || bestAsk <= 0.0 || bestAsk < bestBid) return Double.NaN
        val mid = (bestBid + bestAsk) / 2.0
        return ((bestAsk - bestBid) / mid) * 100.0
    }

    private fun buildSystemInstruction(
        exchange: String,
        modeLabel: String,
        slippagePct: Double,
        config: GeminiAutoTradeConfig
    ): String = """
        Anda adalah pengambil keputusan trading spot kripto otonom untuk aplikasi analisa-pasar.
        Bursa aktif SAAT INI adalah $exchange (mode eksekusi $modeLabel).
        Aturan keras:
        1. Semua order beli & jual dieksekusi sebagai TAKER MARKET untuk fill instan.
        2. ${GeminiAutoTradeValidator.takerFeePromptRule(exchange, slippagePct)}
        3. Anda hanya boleh memilih MAKSIMAL 1 simbol pair milik $exchange (${if (exchange.equals("INDODAX", true)) "hanya kuotasi IDR" else "hanya USDT atau IDR"}).
        4. Jangan memaksa BUY: bila momentum lemah, spread lebar, atau target TP bruto tidak cukup besar untuk memberi R:R bersih >= ${String.format(Locale.US, "%.2f", config.minNetRr)} setelah biaya Taker + slippage, pilih HOLD atau WAIT.
        5. Untuk posisi terbuka terkelola Gemini, evaluasi secara objektif apakah harus EXIT_SELL sekarang atau HOLD.
        6. Seluruh teks alasan harus berbahasa Indonesia singkat, faktual, dan tanpa janji profit.
    """.trimIndent()

    private fun buildEvaluationPrompt(
        source: MarketDataSource,
        modeLabel: String,
        idrBalance: Double,
        usdtBalance: Double,
        usdtIdrRate: Double,
        slippagePct: Double,
        config: GeminiAutoTradeConfig,
        scan: MarketScanOutput,
        openPositions: List<SpotPosition>,
        liveTicks: Map<String, MarketTick>
    ): String = buildString {
        appendLine("=== STATUS AKUN & BURSA ===")
        appendLine("Bursa aktif: ${source.name} | Mode eksekusi: $modeLabel | Strategi aktif: ${strategyModeNameProvider()}")
        appendLine(
            String.format(
                Locale.US,
                "Saldo bebas IDR: Rp %.0f | Saldo bebas USDT: %.2f USDT | Kurs USDT/IDR: %.0f",
                idrBalance, usdtBalance, usdtIdrRate
            )
        )
        appendLine(
            String.format(
                Locale.US,
                "Guardrail: maxPos=%d (terbuka=%d), minConfidence=%d, maxSpread=%.2f%%, minNetRR=%.2f, emergencySL=%.2f%%, slippagePerSisi=%.2f%%",
                config.maxConcurrentPositions,
                openPositions.size,
                config.minConfidence,
                config.maxSpreadPct,
                config.minNetRr,
                config.emergencySlPct,
                slippagePct
            )
        )
        appendLine()

        appendLine("=== POSISI TERBUKA SAAT INI ===")
        if (openPositions.isEmpty()) {
            appendLine("(Tidak ada posisi terbuka)")
        } else {
            val nowMs = System.currentTimeMillis()
            openPositions.forEach { pos ->
                val sym = pos.symbol.uppercase().replace("_", "")
                val quote = GeminiAutoTradeValidator.extractQuoteAsset(sym, source.defaultQuoteAsset)
                val nowPrice = liveTicks[sym]?.price ?: pos.entryPrice
                val netPnlPct = FeeSchedule.netProfitPctFor(
                    entry = pos.entryPrice,
                    price = nowPrice,
                    exchange = source.name,
                    quoteAsset = quote,
                    useMaker = false,
                    slippagePct = slippagePct
                )
                val holdMinutes = if (pos.openedAt > 0L) ((nowMs - pos.openedAt) / 60_000L) else 0L
                val isGeminiOwned = managedKeys.contains("${source.name}|$sym") ||
                    prefs.isGeminiManagedSymbol(source.name, sym)
                appendLine(
                    String.format(
                        Locale.US,
                        "- %s | ownedBy=%s | entry=%.6f | hargaKini=%.6f | netTakerPnL=%.2f%% | durasi=%dm | SL=%.6f | TP=%.6f",
                        sym,
                        if (isGeminiOwned) "GEMINI" else "MANUAL_OR_PAPER",
                        pos.entryPrice,
                        nowPrice,
                        netPnlPct,
                        holdMinutes,
                        pos.stopLossPrice,
                        pos.tp1Price
                    )
                )
            }
        }
        appendLine()

        appendLine("=== KANDIDAT SCAN ENGINE (${source.name}) ===")
        if (scan.marketSummary.isNotBlank()) {
            appendLine("Ringkasan scan: ${scan.marketSummary}")
        }
        val candidates: List<MarketScanCandidate> = scan.topCandidates.take(8)
        if (candidates.isNotEmpty()) {
            candidates.forEach { c ->
                val spread = computeOrderBookSpreadPct(c.symbol, source.name)
                val takerRt = GeminiAutoTradeValidator.takerRoundTripPct(source.name, c.quoteAsset, slippagePct)
                val scalp = c.engineAnalysis?.scalping
                val intra = c.engineAnalysis?.intraday
                val swing = c.engineAnalysis?.swing
                val ind = c.engineAnalysis?.indicators
                appendLine(
                    String.format(
                        Locale.US,
                        "#%d %s | harga=%.6f | 24h=%+.2f%% | volIDR=Rp%.0f | skor=%.1f | tier=%s | spread=%.2f%% | takerRT=%.2f%% | bias=%s",
                        c.rank,
                        c.symbol,
                        c.price,
                        c.change24h,
                        c.volumeIdr,
                        c.serverScore,
                        c.momentumTier,
                        if (spread.isFinite()) spread else -1.0,
                        takerRt,
                        c.engineAnalysis?.overallBias ?: c.momentumTier
                    )
                )
                if (scalp != null || intra != null || swing != null) {
                    append("   Engine -> ")
                    if (scalp != null) {
                        append("Scalp=${scalp.action}/${scalp.stage}(score=${scalp.score},SL=${scalp.sl},TP1=${scalp.tp1},RR=${scalp.riskReward}) ")
                    }
                    if (intra != null) {
                        append("Intraday=${intra.action}(conf=${intra.confidence},RR=${intra.riskReward}) ")
                    }
                    if (swing != null) {
                        append("Swing=${swing.action}(conf=${swing.confidence},trend=${swing.trend}) ")
                    }
                    if (ind != null) {
                        append("RSI=${ind.rsi14 ?: "-"} RVOL=${ind.rvol ?: "-"}")
                    }
                    appendLine()
                }
                if (c.reasonSummary.isNotBlank()) {
                    appendLine("   Ringkas: ${c.reasonSummary}")
                }
            }
        } else {
            scan.pairs.take(8).forEachIndexed { idx, p ->
                val takerRt = GeminiAutoTradeValidator.takerRoundTripPct(source.name, p.quoteAsset, slippagePct)
                appendLine(
                    String.format(
                        Locale.US,
                        "#%d %s | harga=%.6f | 24h=%+.2f%% | skor=%.1f | tier=%s | takerRT=%.2f%% | %s",
                        idx + 1, p.symbol, p.price, p.change24h, p.serverScore, p.momentumTier, takerRt, p.reasonSummary
                    )
                )
            }
        }
    }

    private fun appendDecisionLog(entry: GeminiDecisionLog) {
        val current = _uiState.value.logs
        val updated = (listOf(entry) + current).take(40)
        prefs.geminiAutoTradeLogsJson = GeminiDecisionLog.encodeList(updated)
        _uiState.update { it.copy(logs = updated) }
    }
}
