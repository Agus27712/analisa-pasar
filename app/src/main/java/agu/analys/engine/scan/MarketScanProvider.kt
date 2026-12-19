package agu.analys.engine.scan

import android.content.Context
import agu.analys.config.MarketDataSource
import agu.analys.config.StrategyMode
import agu.analys.data.IndodaxSymbolRepository
import agu.analys.engine.ModeSignalEvaluator
import agu.analys.engine.ModeSignalInput
import agu.analys.model.CandleBar
import agu.analys.model.MarketTick
import agu.analys.model.OrderBookItem
import agu.analys.model.Timeframe
import agu.analys.service.IndodaxMarketService
import agu.analys.service.IndodaxRateGate
import agu.analys.service.TokocryptoMarketService
import agu.analys.service.TokocryptoRateGate
import agu.analys.util.AppPreferences
import agu.analys.util.DashboardRanking
import agu.analys.util.ExchangeRateManager
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Penyedia pemindaian seluruh pair pasar aktif & evaluasi 3 mode engine (`ModeSignalEvaluator`).
 *
 * Isolasi ketat per bursa aktif (`AppPreferences.marketDataSource`) + gerbang HTTP 429 + tarif FEE_TRUTH.
 */
object MarketScanProvider {

    private const val CACHE_TTL_MS = 20_000L
    private const val DEEP_ANALYSIS_CACHE_TTL_MS = 90_000L
    private const val DEFAULT_DEEP_EVAL = 6
    private const val MAX_DEEP_EVAL = 10
    private const val FETCH_TIMEOUT_MS = 15_000L
    private const val CANDLE_LIMIT = 60

    private data class CachedScan(
        val ts: Long,
        val output: MarketScanOutput
    )

    private data class CachedDeepAnalysis(
        val ts: Long,
        val analysis: EngineAnalysisSnapshot
    )

    private val cacheByExchange = ConcurrentHashMap<String, CachedScan>()
    private val deepAnalysisCache = ConcurrentHashMap<String, CachedDeepAnalysis>()

    @Volatile
    private var prefsCache: AppPreferences? = null

    private fun prefsFor(context: Context): AppPreferences {
        prefsCache?.let { return it }
        return synchronized(this) {
            prefsCache ?: AppPreferences(context.applicationContext).also { prefsCache = it }
        }
    }

    fun onExchangeChanged(newActiveExchange: String) {
        val normEx = newActiveExchange.trim().uppercase()
        cacheByExchange.keys.filter { it != normEx }.forEach { cacheByExchange.remove(it) }
        deepAnalysisCache.keys.filter { !it.startsWith("$normEx|") }.forEach { deepAnalysisCache.remove(it) }
    }

    fun invalidateScanCache() {
        cacheByExchange.clear()
        deepAnalysisCache.clear()
    }

    suspend fun scanActiveExchange(
        context: Context,
        requestedExchange: String? = null,
        quoteFilter: String? = null,
        limit: Int = 0,
        deepEvalCount: Int = DEFAULT_DEEP_EVAL,
        forceRefresh: Boolean = false
    ): MarketScanOutput {
        val prefs = prefsFor(context)
        val activeSource = prefs.marketDataSource
        val activeName = activeSource.name

        if (!requestedExchange.isNullOrBlank() &&
            !requestedExchange.trim().equals(activeName, ignoreCase = true)
        ) {
            return MarketScanOutput(
                ts = System.currentTimeMillis(),
                available = false,
                exchange = activeName,
                error = "Bursa aktif saat ini adalah $activeName; permintaan ke '${requestedExchange.trim().uppercase()}' ditolak agar data antar bursa tidak tercampur."
            )
        }

        val now = System.currentTimeMillis()
        val cached = cacheByExchange[activeName]
        val fullScan = if (!forceRefresh && cached != null && now - cached.ts < CACHE_TTL_MS && cached.output.available) {
            cached.output
        } else {
            runFreshScan(context, activeSource).also { fresh ->
                if (fresh.available && prefs.marketDataSource == activeSource) {
                    cacheByExchange[activeName] = CachedScan(System.currentTimeMillis(), fresh)
                }
            }
        }

        if (!fullScan.available) return fullScan

        if (prefs.marketDataSource != activeSource) {
            return MarketScanOutput(
                ts = System.currentTimeMillis(),
                available = false,
                exchange = prefs.marketDataSource.name,
                error = "Bursa aktif berpindah selama pemindaian; hasil $activeName dibuang."
            )
        }

        val qFilter = quoteFilter?.trim()?.uppercase()?.takeIf { it.isNotEmpty() && it != "ALL" }
        val filteredPairs = if (qFilter == null) {
            fullScan.pairs
        } else {
            fullScan.pairs.filter { it.quoteAsset.equals(qFilter, ignoreCase = true) }
        }
        val cappedPairs = if (limit > 0) filteredPairs.take(limit) else filteredPairs

        val requestedDeep = deepEvalCount.coerceIn(0, MAX_DEEP_EVAL)
        val filteredCandidates = if (qFilter == null) {
            fullScan.topCandidates
        } else {
            fullScan.topCandidates.filter { it.quoteAsset.equals(qFilter, ignoreCase = true) }
        }.take(requestedDeep)

        return fullScan.copy(
            topCandidates = filteredCandidates,
            pairs = cappedPairs
        )
    }

    suspend fun scanFromLiveTicks(
        context: Context,
        expectedExchange: String,
        liveTicks: Collection<MarketTick>
    ): MarketScanOutput {
        val prefs = prefsFor(context)
        val activeSource = prefs.marketDataSource
        if (!activeSource.name.equals(expectedExchange.trim(), ignoreCase = true)) {
            return MarketScanOutput(
                ts = System.currentTimeMillis(),
                available = false,
                exchange = activeSource.name,
                error = "Tick live berasal dari ${expectedExchange.uppercase()}, sedangkan bursa aktif adalah ${activeSource.name}."
            )
        }
        return try {
            if (!ExchangeRateManager.isRateAvailable()) {
                ExchangeRateManager.refresh()
            }
            val usdtIdrRate = ExchangeRateManager.currentRate()
            val filteredTicks = filterRankableTicks(activeSource, liveTicks)
            buildScanFromTicks(context, activeSource, filteredTicks, usdtIdrRate).also { scan ->
                if (scan.available && prefs.marketDataSource == activeSource) {
                    cacheByExchange[activeSource.name] = CachedScan(System.currentTimeMillis(), scan)
                }
            }
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            MarketScanOutput(
                ts = System.currentTimeMillis(),
                available = false,
                exchange = activeSource.name,
                error = "Pemindaian live ${activeSource.name} gagal: ${t.javaClass.simpleName}: ${t.message ?: "tanpa pesan"}"
            )
        }
    }

    private fun filterRankableTicks(source: MarketDataSource, rawTicks: Collection<MarketTick>): List<MarketTick> {
        return when (source) {
            MarketDataSource.TOKOCRYPTO -> rawTicks
                .distinctBy { it.symbol.uppercase().replace("_", "") }
                .filter { DashboardRanking.isRankable(MarketDataSource.TOKOCRYPTO, it) }
            MarketDataSource.INDODAX -> rawTicks
                .distinctBy { it.symbol.uppercase().replace("_", "") }
                .filter {
                    DashboardRanking.symbolListed(MarketDataSource.INDODAX, it.symbol) &&
                        DashboardRanking.isRankable(MarketDataSource.INDODAX, it)
                }
        }
    }

    private suspend fun runFreshScan(
        context: Context,
        source: MarketDataSource
    ): MarketScanOutput {
        return try {
            val nowMs = System.currentTimeMillis()
            if (!ExchangeRateManager.isRateAvailable()) {
                ExchangeRateManager.refresh()
            }
            val usdtIdrRate = ExchangeRateManager.currentRate()

            val ticks: List<MarketTick> = when (source) {
                MarketDataSource.TOKOCRYPTO -> {
                    val rankings = TokocryptoMarketService.fetchMarketRankings(limit = 500)
                    filterRankableTicks(MarketDataSource.TOKOCRYPTO, rankings.allTicks.values)
                }
                MarketDataSource.INDODAX -> {
                    IndodaxSymbolRepository.ensurePairsLoaded(false)
                    filterRankableTicks(
                        MarketDataSource.INDODAX,
                        IndodaxMarketService.fetchAllMarketTicks().values
                    )
                }
            }

            if (ticks.isEmpty()) {
                return MarketScanOutput(
                    ts = nowMs,
                    available = false,
                    exchange = source.name,
                    usdtIdrRate = usdtIdrRate,
                    error = "Data ticker pasar ${source.name} belum tersedia dari bursa."
                )
            }

            buildScanFromTicks(context, source, ticks, usdtIdrRate)
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            MarketScanOutput(
                ts = System.currentTimeMillis(),
                available = false,
                exchange = source.name,
                error = "Pemindaian pasar ${source.name} gagal: ${t.javaClass.simpleName}: ${t.message ?: "tanpa pesan"}"
            )
        }
    }

    private suspend fun buildScanFromTicks(
        context: Context,
        source: MarketDataSource,
        ticks: List<MarketTick>,
        usdtIdrRate: Double
    ): MarketScanOutput {
        val nowMs = System.currentTimeMillis()
        if (ticks.isEmpty()) {
            return MarketScanOutput(
                ts = nowMs,
                available = false,
                exchange = source.name,
                usdtIdrRate = usdtIdrRate,
                error = "Data ticker pasar ${source.name} kosong."
            )
        }

        val tickBySymbol = ticks.associateBy {
            EngineAnalysisMapper.normalizeSymbol(it.symbol) ?: it.symbol.uppercase()
        }
        val scoredPairs = MarketPairScanner.scoreAllPairs(
            exchange = source.name,
            ticks = ticks,
            usdtIdrRate = usdtIdrRate
        )

        if (scoredPairs.isEmpty()) {
            return MarketScanOutput(
                ts = nowMs,
                available = false,
                exchange = source.name,
                usdtIdrRate = usdtIdrRate,
                error = "Tidak ada pair layak yang lolos filter kelayakan ${source.name}."
            )
        }

        val deepTargets = scoredPairs
            .filter { it.momentumTier != "OVEREXTENDED" }
            .ifEmpty { scoredPairs }
            .take(DEFAULT_DEEP_EVAL)

        val nowGateMs = System.currentTimeMillis()
        val allowFreshDeep = if (source == MarketDataSource.TOKOCRYPTO) {
            !TokocryptoRateGate.shouldBlock(nowGateMs)
        } else {
            !IndodaxRateGate.shouldBlock(nowGateMs)
        }

        val sem = Semaphore(3)
        val evaluatedCandidates = coroutineScope {
            deepTargets.mapIndexed { idx, item ->
                async {
                    val cacheKey = "${source.name}|${item.symbol}"
                    val cachedDeep = deepAnalysisCache[cacheKey]
                        ?.takeIf { System.currentTimeMillis() - it.ts < DEEP_ANALYSIS_CACHE_TTL_MS }
                        ?.analysis
                        ?.copy(price = item.price)

                    val analysis: EngineAnalysisSnapshot? = if (cachedDeep != null) {
                        cachedDeep
                    } else if (!allowFreshDeep) {
                        null
                    } else {
                        sem.withPermit {
                            runCatching {
                                evaluateWithKnownTick(
                                    context = context,
                                    norm = item.symbol,
                                    source = source,
                                    prefetchedTick = tickBySymbol[item.symbol]
                                )
                            }.getOrNull()?.also { freshAnalysis ->
                                if (freshAnalysis.available) {
                                    deepAnalysisCache[cacheKey] = CachedDeepAnalysis(
                                        ts = System.currentTimeMillis(),
                                        analysis = freshAnalysis
                                    )
                                }
                            }
                        }
                    }

                    MarketScanCandidate(
                        rank = idx + 1,
                        symbol = item.symbol,
                        baseAsset = item.baseAsset,
                        quoteAsset = item.quoteAsset,
                        exchange = source.name,
                        price = item.price,
                        change24h = item.change24h,
                        volume24h = item.volume24h,
                        volumeIdr = item.volumeIdr,
                        rangePositionPct = item.rangePositionPct,
                        serverScore = item.serverScore,
                        momentumTier = item.momentumTier,
                        reasonSummary = item.reasonSummary,
                        engineAnalysis = analysis
                    )
                }
            }.awaitAll()
        }

        val bullishCount = scoredPairs.count {
            it.momentumTier == "STRONG_UP" || it.momentumTier == "BUILDING_UP"
        }
        val topDesc = evaluatedCandidates.take(3).joinToString(", ") {
            val bias = it.engineAnalysis?.overallBias ?: it.momentumTier
            "${it.symbol} (skor ${it.serverScore}, $bias)"
        }
        val summary = "${source.name}: ${scoredPairs.size} pair dipindai, $bullishCount berbias naik. Teratas: $topDesc"

        return MarketScanOutput(
            ts = System.currentTimeMillis(),
            available = true,
            exchange = source.name,
            usdtIdrRate = usdtIdrRate,
            totalPairsScanned = scoredPairs.size,
            bullishCount = bullishCount,
            marketSummary = summary,
            topCandidates = evaluatedCandidates,
            pairs = scoredPairs
        )
    }

    internal suspend fun evaluateWithKnownTick(
        context: Context,
        norm: String,
        source: MarketDataSource,
        prefetchedTick: MarketTick? = null
    ): EngineAnalysisSnapshot {
        val nowMs = System.currentTimeMillis()
        if (source == MarketDataSource.TOKOCRYPTO && TokocryptoRateGate.shouldBlock(nowMs)) {
            return EngineAnalysisSnapshot(
                symbol = norm,
                available = false,
                exchange = source.name,
                error = "Host data Tokocrypto sedang dalam jeda 429 (rate limit)."
            )
        }
        if (source == MarketDataSource.INDODAX && IndodaxRateGate.shouldBlock(nowMs)) {
            return EngineAnalysisSnapshot(
                symbol = norm,
                available = false,
                exchange = source.name,
                error = "Host data Indodax sedang dalam jeda 429 (rate limit)."
            )
        }

        val prefs = prefsFor(context)
        return try {
            coroutineScope {
                val tickerJob = if (prefetchedTick != null) null else async {
                    withTimeoutOrNull(FETCH_TIMEOUT_MS) { fetchTicker(source, norm) }
                }
                val h1Job = async { withTimeoutOrNull(FETCH_TIMEOUT_MS) { fetchCandles(source, norm, Timeframe.H1) }.orEmpty() }
                val h4Job = async { withTimeoutOrNull(FETCH_TIMEOUT_MS) { fetchCandles(source, norm, Timeframe.H4) }.orEmpty() }
                val d1Job = async { withTimeoutOrNull(FETCH_TIMEOUT_MS) { fetchCandles(source, norm, Timeframe.D1) }.orEmpty() }
                val m15Job = async { withTimeoutOrNull(FETCH_TIMEOUT_MS) { fetchCandles(source, norm, Timeframe.M15) }.orEmpty() }
                val m5Job = async { withTimeoutOrNull(FETCH_TIMEOUT_MS) { fetchCandles(source, norm, Timeframe.M5) }.orEmpty() }
                val m1Job = async { withTimeoutOrNull(FETCH_TIMEOUT_MS) { fetchCandles(source, norm, Timeframe.M1) }.orEmpty() }
                val bookJob = async { withTimeoutOrNull(FETCH_TIMEOUT_MS) { fetchOrderBook(source, norm) } }

                val tick = prefetchedTick ?: tickerJob?.await()
                val price = tick?.price ?: 0.0
                if (price <= 0.0) {
                    return@coroutineScope EngineAnalysisSnapshot(
                        symbol = norm,
                        available = false,
                        exchange = source.name,
                        error = "Ticker atau harga $norm belum tersedia dari bursa."
                    )
                }

                val h1 = h1Job.await()
                val h4 = h4Job.await()
                val d1 = d1Job.await()
                val m15 = m15Job.await()
                val m5 = m5Job.await()
                val m1 = m1Job.await()
                val (bids, asks) = bookJob.await() ?: (emptyList<OrderBookItem>() to emptyList())

                val evalNowMs = System.currentTimeMillis()
                val fees = prefs.feeConfigFor(norm, source.name)

                val baseInput = ModeSignalInput(
                    mode = StrategyMode.SCALPING,
                    symbol = norm,
                    price = price,
                    nowMs = evalNowMs,
                    change24h = tick?.change24h ?: Double.NaN,
                    h1Candles = h1.dropLast(1),
                    h4Candles = h4.dropLast(1),
                    d1Candles = d1,
                    m15Candles = m15,
                    m5Candles = m5,
                    m1Candles = m1,
                    bids = bids,
                    asks = asks,
                    fees = fees
                )

                val scalp = safeEval { ModeSignalEvaluator.evaluate(baseInput.copy(mode = StrategyMode.SCALPING)) }
                val intraday = safeEval { ModeSignalEvaluator.evaluate(baseInput.copy(mode = StrategyMode.OFFICE_DAILY)) }
                val swing = safeEval { ModeSignalEvaluator.evaluate(baseInput.copy(mode = StrategyMode.SWING)) }

                val scalpDto = scalp?.let { EngineAnalysisMapper.scalpingOf(it.signal, price) }
                val intradayDto = intraday?.let { EngineAnalysisMapper.intradayOf(it.signal) }
                val swingDto = swing?.let { EngineAnalysisMapper.swingOf(it.signal, it.indicators) }
                val indicators = (scalp?.indicators ?: intraday?.indicators ?: swing?.indicators)
                    ?.let { EngineAnalysisMapper.indicatorsOf(it) }

                val bias = EngineAnalysisMapper.overallBias(
                    listOfNotNull(scalpDto?.action, intradayDto?.action, swingDto?.action)
                )

                EngineAnalysisSnapshot(
                    symbol = norm,
                    available = true,
                    source = "ENGINE_EVALUATOR",
                    exchange = source.name,
                    price = price,
                    scalping = scalpDto,
                    intraday = intradayDto,
                    swing = swingDto,
                    indicators = indicators,
                    overallBias = bias,
                    ts = evalNowMs
                )
            }
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            EngineAnalysisSnapshot(
                symbol = norm,
                available = false,
                exchange = source.name,
                error = "Analisis engine gagal: ${t.javaClass.simpleName}: ${t.message ?: "tanpa pesan"}"
            )
        }
    }

    private suspend fun fetchTicker(source: MarketDataSource, symbol: String) = when (source) {
        MarketDataSource.TOKOCRYPTO -> TokocryptoMarketService.fetchTicker(symbol)
        MarketDataSource.INDODAX -> IndodaxMarketService.fetchTicker(symbol)
    }

    private suspend fun fetchCandles(
        source: MarketDataSource,
        symbol: String,
        timeframe: Timeframe
    ): List<CandleBar> = when (source) {
        MarketDataSource.TOKOCRYPTO -> TokocryptoMarketService.fetchCandles(symbol, timeframe, CANDLE_LIMIT)
        MarketDataSource.INDODAX -> IndodaxMarketService.fetchCandles(symbol, timeframe, CANDLE_LIMIT)
    }

    private suspend fun fetchOrderBook(
        source: MarketDataSource,
        symbol: String
    ): Pair<List<OrderBookItem>, List<OrderBookItem>> = when (source) {
        MarketDataSource.TOKOCRYPTO -> TokocryptoMarketService.fetchOrderBook(symbol, 20)
        MarketDataSource.INDODAX -> IndodaxMarketService.fetchOrderBook(symbol, 20)
    }

    private inline fun <T> safeEval(block: () -> T): T? = try {
        block()
    } catch (c: CancellationException) {
        throw c
    } catch (_: Throwable) {
        null
    }
}
