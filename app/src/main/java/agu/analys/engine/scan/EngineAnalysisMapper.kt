package agu.analys.engine.scan

import agu.analys.model.AISignalState
import agu.analys.model.TechnicalIndicators
import agu.analys.service.TokocryptoMarketService

/**
 * Pemetaan murni hasil mesin (`AISignalState` & `TechnicalIndicators`) ke model ringkasan internal.
 *
 * Angka keluar apa adanya dari mesin; tidak menghitung ulang skor, R:R, atau indikator.
 */
object EngineAnalysisMapper {

    private val KNOWN_QUOTES = listOf("USDT", "IDR")

    /**
     * Normalisasi simbol ke format standar app (`BTCUSDT`, `BTCIDR`) menggunakan definisi tunggal
     * [TokocryptoMarketService.toTokocryptoSymbol].
     */
    fun normalizeSymbol(raw: String): String? {
        val s = raw.trim().uppercase().replace("/", "").replace("_", "").replace("-", "")
        if (s.isEmpty()) return null
        val market = TokocryptoMarketService.toTokocryptoSymbol(s)
        return if (quoteSupported(quoteOf(market))) market else null
    }

    fun quoteOf(symbol: String): String {
        val s = symbol.uppercase()
        return when {
            s.endsWith("USDT") -> "USDT"
            s.endsWith("IDR") -> "IDR"
            else -> ""
        }
    }

    fun quoteSupported(quote: String): Boolean = quote.uppercase() in KNOWN_QUOTES

    fun overallBias(actions: List<String>): String {
        val buys = actions.count { it == "BUY" }
        val sells = actions.count { it == "SELL" }
        return when {
            buys >= 2 -> "BULLISH_CONFLUENCE"
            buys == 1 && sells == 0 -> "LEAN_BULLISH"
            sells >= 2 -> "BEARISH_CONFLUENCE"
            sells == 1 && buys == 0 -> "LEAN_BEARISH"
            else -> "NEUTRAL_MIXED"
        }
    }

    fun indicatorsOf(ind: TechnicalIndicators): TechnicalIndicatorsSnapshot = TechnicalIndicatorsSnapshot(
        rsi14 = ind.rsi14.validOrNull(),
        macd = ind.macd.validOrNull(),
        macdSignal = ind.macdSignal.validOrNull(),
        macdHist = ind.macdHist.validOrNull(),
        ema20 = ind.ema20.validOrNull(),
        ema50 = ind.ema50.validOrNull(),
        ema200 = ind.ema200.validOrNull(),
        bbUpper = ind.bbUpper.validOrNull(),
        bbLower = ind.bbLower.validOrNull(),
        atr = ind.atr.validOrNull(),
        rvol = ind.rvol.validOrNull(),
        vwap = ind.vwap.validOrNull()
    )

    fun scalpingOf(signal: AISignalState, price: Double): ScalpingAnalysisSummary = ScalpingAnalysisSummary(
        action = signal.action.name,
        stage = signal.scalpingStage.displayName,
        confidence = signal.confidence,
        setup = signal.scalpingSetup.ifBlank { signal.patternDetected.orEmpty() },
        score = signal.scalpingScore,
        scoreCategory = signal.scalpingScoreCategory,
        regime = signal.scalpingRegime.ifBlank { signal.regimeDetected },
        entryPrice = if (signal.entryPrice > 0.0) signal.entryPrice else price,
        entryZoneLow = signal.entryZoneLow,
        entryZoneHigh = signal.entryZoneHigh,
        tp1 = signal.targetPrice1,
        tp2 = signal.targetPrice2,
        sl = signal.stopLoss,
        riskReward = signal.riskRewardRatio,
        checkpoints = signal.mtf.resolvedCheckpoints().map {
            EngineCheckpoint(
                code = it.code,
                label = it.label,
                isOk = it.isOk,
                metricValue = it.metricValue,
                detail = it.detail
            )
        },
        reasoning = signal.reasoning
    )

    fun intradayOf(signal: AISignalState): IntradayAnalysisSummary = IntradayAnalysisSummary(
        action = signal.action.name,
        confidence = signal.confidence,
        setup = signal.patternDetected ?: "Intraday Momentum",
        session = "H4 / Daily Session",
        targetPrice = signal.targetPrice1,
        stopLoss = signal.stopLoss,
        riskReward = signal.riskRewardRatio,
        reasoning = signal.reasoning
    )

    fun swingOf(signal: AISignalState, indicators: TechnicalIndicators): SwingAnalysisSummary =
        SwingAnalysisSummary(
            action = signal.action.name,
            confidence = signal.confidence,
            trend = signal.sentiment.displayName,
            regime = signal.regimeDetected,
            support = indicators.bbLower.validOrNull() ?: 0.0,
            resistance = indicators.bbUpper.validOrNull() ?: 0.0,
            targetPrice = signal.targetPrice1,
            stopLoss = signal.stopLoss,
            reasoning = signal.reasoning
        )

    private fun Double.validOrNull(): Double? = if (isNaN() || isInfinite()) null else this
}
