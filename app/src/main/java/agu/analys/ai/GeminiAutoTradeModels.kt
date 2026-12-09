package agu.analys.ai

import org.json.JSONArray
import org.json.JSONObject

/**
 * Mode alokasi modal per transaksi untuk eksekusi Gemini Auto-Trade.
 */
enum class GeminiAllocationMode(val key: String, val label: String) {
    FIXED_QUOTE("fixed", "Nominal Tetap (IDR)"),
    BALANCE_PCT("pct", "% Saldo Tersedia");

    companion object {
        fun fromKey(raw: String?): GeminiAllocationMode =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: FIXED_QUOTE
    }
}

/**
 * Konfigurasi fitur Gemini Auto-Trade.
 * Disimpan secara terenkripsi di [agu.analys.util.AppPreferences].
 */
data class GeminiAutoTradeConfig(
    val enabled: Boolean = false,
    val intervalSeconds: Int = 60,
    val allocationMode: GeminiAllocationMode = GeminiAllocationMode.FIXED_QUOTE,
    val fixedAmountIdr: Double = 100_000.0,
    val allocationPct: Double = 20.0,
    val maxConcurrentPositions: Int = 2,
    val minConfidence: Int = 72,
    val maxSpreadPct: Double = 0.65,
    val minNetRr: Double = 1.35,
    val cooldownMinutes: Int = 15,
    val emergencySlPct: Double = 3.5
) {
    fun normalized(): GeminiAutoTradeConfig = copy(
        intervalSeconds = intervalSeconds.coerceIn(30, 300),
        fixedAmountIdr = fixedAmountIdr.coerceIn(20_000.0, 50_000_000.0),
        allocationPct = allocationPct.coerceIn(5.0, 50.0),
        maxConcurrentPositions = maxConcurrentPositions.coerceIn(1, 5),
        minConfidence = minConfidence.coerceIn(55, 95),
        maxSpreadPct = maxSpreadPct.coerceIn(0.15, 2.5),
        minNetRr = minNetRr.coerceIn(1.0, 3.5),
        cooldownMinutes = cooldownMinutes.coerceIn(5, 180),
        emergencySlPct = emergencySlPct.coerceIn(1.0, 12.0)
    )

    fun toJsonString(): String = JSONObject().apply {
        put("enabled", enabled)
        put("intervalSeconds", intervalSeconds)
        put("allocationMode", allocationMode.key)
        put("fixedAmountIdr", fixedAmountIdr)
        put("allocationPct", allocationPct)
        put("maxConcurrentPositions", maxConcurrentPositions)
        put("minConfidence", minConfidence)
        put("maxSpreadPct", maxSpreadPct)
        put("minNetRr", minNetRr)
        put("cooldownMinutes", cooldownMinutes)
        put("emergencySlPct", emergencySlPct)
    }.toString()

    companion object {
        fun fromJson(raw: String?): GeminiAutoTradeConfig {
            if (raw.isNullOrBlank()) return GeminiAutoTradeConfig()
            return runCatching {
                val obj = JSONObject(raw)
                GeminiAutoTradeConfig(
                    enabled = obj.optBoolean("enabled", false),
                    intervalSeconds = obj.optInt("intervalSeconds", 60),
                    allocationMode = GeminiAllocationMode.fromKey(obj.optString("allocationMode")),
                    fixedAmountIdr = obj.optDouble("fixedAmountIdr", 100_000.0),
                    allocationPct = obj.optDouble("allocationPct", 20.0),
                    maxConcurrentPositions = obj.optInt("maxConcurrentPositions", 2),
                    minConfidence = obj.optInt("minConfidence", 72),
                    maxSpreadPct = obj.optDouble("maxSpreadPct", 0.65),
                    minNetRr = obj.optDouble("minNetRr", 1.35),
                    cooldownMinutes = obj.optInt("cooldownMinutes", 15),
                    emergencySlPct = obj.optDouble("emergencySlPct", 3.5)
                ).normalized()
            }.getOrDefault(GeminiAutoTradeConfig())
        }
    }
}

data class GeminiExitDecision(
    val symbol: String,
    val decision: String,
    val reason: String
)

data class GeminiDecisionPayload(
    val marketRegime: String,
    val selectedPair: String,
    val selectedReason: String,
    val entryAction: String,
    val confidence: Int,
    val entryReason: String,
    val stopLossPct: Double,
    val takeProfitPct: Double,
    val exitDecisions: List<GeminiExitDecision>,
    val modelUsed: String = "",
    val thinkingLevel: String = "MEDIUM",
    val rawJson: String = ""
)

data class GeminiDecisionLog(
    val timestampMs: Long,
    val exchange: String,
    val executionMode: String,
    val selectedPair: String,
    val action: String,
    val executed: Boolean,
    val confidence: Int,
    val modelUsed: String,
    val summary: String,
    val rejectReason: String? = null
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("timestampMs", timestampMs)
        put("exchange", exchange)
        put("executionMode", executionMode)
        put("selectedPair", selectedPair)
        put("action", action)
        put("executed", executed)
        put("confidence", confidence)
        put("modelUsed", modelUsed)
        put("summary", summary)
        if (!rejectReason.isNullOrBlank()) put("rejectReason", rejectReason)
    }

    companion object {
        private const val MAX_LOGS = 40

        fun fromJson(obj: JSONObject): GeminiDecisionLog = GeminiDecisionLog(
            timestampMs = obj.optLong("timestampMs", 0L),
            exchange = obj.optString("exchange", "TOKOCRYPTO"),
            executionMode = obj.optString("executionMode", "PAPER"),
            selectedPair = obj.optString("selectedPair", ""),
            action = obj.optString("action", "HOLD"),
            executed = obj.optBoolean("executed", false),
            confidence = obj.optInt("confidence", 0),
            modelUsed = obj.optString("modelUsed", ""),
            summary = obj.optString("summary", ""),
            rejectReason = obj.optString("rejectReason", "").ifBlank { null }
        )

        fun decodeList(raw: String?): List<GeminiDecisionLog> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                (0 until arr.length()).mapNotNull { idx ->
                    arr.optJSONObject(idx)?.let { fromJson(it) }
                }
            }.getOrDefault(emptyList())
        }

        fun encodeList(logs: List<GeminiDecisionLog>): String {
            val arr = JSONArray()
            logs.take(MAX_LOGS).forEach { arr.put(it.toJson()) }
            return arr.toString()
        }
    }
}

data class GeminiAutoTradeUiState(
    val config: GeminiAutoTradeConfig = GeminiAutoTradeConfig(),
    val isRunning: Boolean = false,
    val isEvaluating: Boolean = false,
    val activeModeLabel: String = "PAPER",
    val activeExchange: String = "TOKOCRYPTO",
    val statusMessage: String = "Gemini Auto-Trade nonaktif",
    val blockerReason: String? = null,
    val lastModelUsed: String? = null,
    val lastEvalAtMs: Long = 0L,
    val nextEvalAtMs: Long = 0L,
    val selectedPair: String? = null,
    val selectedReason: String? = null,
    val lastActionSummary: String? = null,
    val managedPositionCount: Int = 0,
    val logs: List<GeminiDecisionLog> = emptyList()
)
