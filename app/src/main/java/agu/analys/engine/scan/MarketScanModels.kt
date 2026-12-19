package agu.analys.engine.scan

import kotlinx.serialization.Serializable

/**
 * Model hasil pemindaian seluruh pair pasar aktif dan ringkasan analisis tiga engine
 * untuk kebutuhan internal aplikasi (termasuk Gemini Auto-Trade).
 *
 * Seluruh data pemindaian dibatasi ke **satu bursa aktif** (Tokocrypto atau Indodax), tidak
 * pernah mencampur dua bursa dalam satu payload.
 */

@Serializable
data class EngineCheckpoint(
    val code: String,
    val label: String,
    val isOk: Boolean = false,
    val metricValue: String = "",
    val detail: String = ""
)

@Serializable
data class ScalpingAnalysisSummary(
    val action: String = "HOLD",
    val stage: String = "HOLD",
    val confidence: Int = 0,
    val setup: String = "",
    val score: Int = 0,
    val scoreCategory: String = "",
    val regime: String = "",
    val entryPrice: Double = 0.0,
    val entryZoneLow: Double = 0.0,
    val entryZoneHigh: Double = 0.0,
    val tp1: Double = 0.0,
    val tp2: Double = 0.0,
    val sl: Double = 0.0,
    val riskReward: String = "",
    val checkpoints: List<EngineCheckpoint> = emptyList(),
    val reasoning: List<String> = emptyList()
)

@Serializable
data class IntradayAnalysisSummary(
    val action: String = "HOLD",
    val confidence: Int = 0,
    val setup: String = "",
    val session: String = "",
    val targetPrice: Double = 0.0,
    val stopLoss: Double = 0.0,
    val riskReward: String = "",
    val reasoning: List<String> = emptyList()
)

@Serializable
data class SwingAnalysisSummary(
    val action: String = "HOLD",
    val confidence: Int = 0,
    val trend: String = "",
    val regime: String = "",
    val support: Double = 0.0,
    val resistance: Double = 0.0,
    val targetPrice: Double = 0.0,
    val stopLoss: Double = 0.0,
    val reasoning: List<String> = emptyList()
)

@Serializable
data class TechnicalIndicatorsSnapshot(
    val rsi14: Double? = null,
    val macd: Double? = null,
    val macdSignal: Double? = null,
    val macdHist: Double? = null,
    val ema20: Double? = null,
    val ema50: Double? = null,
    val ema200: Double? = null,
    val bbUpper: Double? = null,
    val bbLower: Double? = null,
    val atr: Double? = null,
    val rvol: Double? = null,
    val vwap: Double? = null
)

@Serializable
data class EngineAnalysisSnapshot(
    val symbol: String,
    val available: Boolean,
    val source: String = "ENGINE_EVALUATOR",
    val exchange: String = "",
    val price: Double = 0.0,
    val scalping: ScalpingAnalysisSummary? = null,
    val intraday: IntradayAnalysisSummary? = null,
    val swing: SwingAnalysisSummary? = null,
    val indicators: TechnicalIndicatorsSnapshot? = null,
    val overallBias: String = "NEUTRAL",
    val ts: Long = System.currentTimeMillis(),
    val error: String? = null
)

@Serializable
data class MarketPairScoreItem(
    val symbol: String,
    val baseAsset: String,
    val quoteAsset: String,
    val price: Double,
    val change24h: Double,
    val high24h: Double,
    val low24h: Double,
    val volume24h: Double,
    val volumeIdr: Double,
    val rangePositionPct: Double,
    val serverScore: Double,
    val momentumTier: String,
    val reasonSummary: String
)

@Serializable
data class MarketScanCandidate(
    val rank: Int,
    val symbol: String,
    val baseAsset: String,
    val quoteAsset: String,
    val exchange: String,
    val price: Double,
    val change24h: Double,
    val volume24h: Double,
    val volumeIdr: Double,
    val rangePositionPct: Double,
    val serverScore: Double,
    val momentumTier: String,
    val reasonSummary: String,
    val engineAnalysis: EngineAnalysisSnapshot? = null
)

@Serializable
data class MarketScanOutput(
    val ts: Long,
    val available: Boolean = true,
    val exchange: String,
    val usdtIdrRate: Double = 0.0,
    val totalPairsScanned: Int = 0,
    val bullishCount: Int = 0,
    val marketSummary: String = "",
    val topCandidates: List<MarketScanCandidate> = emptyList(),
    val pairs: List<MarketPairScoreItem> = emptyList(),
    val error: String? = null
)
