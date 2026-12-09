package agu.analys.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

/**
 * Klien tunggal Firebase AI Logic untuk Gemini API tanpa API key manual.
 *
 * Seluruh model menggunakan [ThinkingLevel.MEDIUM] sesuai konfigurasi aplikasi,
 * streaming [GenerativeModel.generateContentStream], batas waktu terpisah 30s + 30s,
 * serta failover otomatis ke `gemini-3.5-flash-lite` khusus pada error transien
 * (timeout, HTTP 429 kuota, atau 503/504 overload).
 */
object FirebaseGeminiClient {

    private const val TAG = "FirebaseGeminiClient"
    const val PRIMARY_MODEL = "gemini-4-hydrogen"
    const val FALLBACK_MODEL = "gemini-3.5-flash-lite"

    private const val PRIMARY_TIMEOUT_MS = 30_000L
    private const val FALLBACK_TIMEOUT_MS = 30_000L
    private const val MAX_OUTPUT_TOKENS = 8192

    private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
    private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
    private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
        "unavailable",
        "overloaded",
        "high demand",
        "resource exhausted",
        "resource_exhausted",
        "quota",
        "rate limit",
        "too many requests",
        "deadline exceeded"
    )

    data class TextGenerationResult(
        val text: String,
        val modelUsed: String,
        val thinkingLevel: String = "MEDIUM"
    )

    private val tradingDecisionSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "marketRegime" to Schema.string(
                    description = "Ringkasan kondisi pasar bursa aktif dalam 1 kalimat singkat Bahasa Indonesia"
                ),
                "selectedPair" to Schema.string(
                    description = "Maksimal 1 simbol pair terbaik (misal BTCUSDT atau BTCIDR) yang layak dipantau/dibeli, atau string kosong jika belum ada"
                ),
                "selectedReason" to Schema.string(
                    description = "Alasan singkat Bahasa Indonesia mengapa pair tersebut dipilih"
                ),
                "entryAction" to Schema.enumeration(
                    values = listOf("BUY", "HOLD", "WAIT"),
                    description = "BUY hanya jika net profit setelah Taker fee + slippage positif dan R:R layak; jika ragu pilih HOLD atau WAIT"
                ),
                "confidence" to Schema.integer(
                    description = "Skor keyakinan 0 sampai 100"
                ),
                "entryReason" to Schema.string(
                    description = "Alasan teknikal, momentum, dan friksi Taker dalam Bahasa Indonesia"
                ),
                "stopLossPct" to Schema.double(
                    description = "Persentase Stop Loss di bawah harga beli (contoh 2.0 untuk -2.0%)"
                ),
                "takeProfitPct" to Schema.double(
                    description = "Persentase target Take Profit di atas harga beli, harus menutupi fee Taker + slippage (contoh 3.5)"
                ),
                "exitDecisions" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "symbol" to Schema.string(description = "Simbol posisi terbuka"),
                            "decision" to Schema.enumeration(
                                values = listOf("HOLD", "EXIT_SELL"),
                                description = "HOLD untuk tahan atau EXIT_SELL untuk jual instan via Taker MARKET"
                            ),
                            "reason" to Schema.string(description = "Alasan keputusan exit dalam Bahasa Indonesia")
                        )
                    ),
                    description = "Daftar evaluasi keluar untuk setiap posisi terbuka yang ada di prompt"
                )
            )
        )
    }

    private fun aiBackend() = Firebase.ai(backend = GenerativeBackend.googleAI())

    private fun createTextModel(
        modelName: String,
        systemInstruction: String?,
        temperature: Float
    ): GenerativeModel = aiBackend().generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            this.temperature = temperature
            maxOutputTokens = MAX_OUTPUT_TOKENS
            thinkingConfig = thinkingConfig {
                thinkingLevel = ThinkingLevel.MEDIUM
            }
        },
        systemInstruction = systemInstruction?.takeIf { it.isNotBlank() }?.let { sys ->
            content { text(sys) }
        }
    )

    private fun createDecisionModel(
        modelName: String,
        systemInstruction: String
    ): GenerativeModel = aiBackend().generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            temperature = 0.25f
            maxOutputTokens = MAX_OUTPUT_TOKENS
            responseMimeType = "application/json"
            responseSchema = tradingDecisionSchema
            thinkingConfig = thinkingConfig {
                thinkingLevel = ThinkingLevel.MEDIUM
            }
        },
        systemInstruction = content { text(systemInstruction) }
    )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel, String) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary, PRIMARY_MODEL) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Model utama $PRIMARY_MODEL timeout setelah ${PRIMARY_TIMEOUT_MS}ms; beralih ke $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Model utama $PRIMARY_MODEL gagal transien (${e.message}); beralih ke $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback, FALLBACK_MODEL) }
    }

    private suspend fun collectStream(model: GenerativeModel, prompt: String): String {
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                buffer.append(delta)
            }
        }
        return buffer.toString().trim()
    }

    suspend fun generateText(
        prompt: String,
        systemInstruction: String? = null,
        temperature: Float = 0.45f
    ): TextGenerationResult {
        val primary = createTextModel(PRIMARY_MODEL, systemInstruction, temperature)
        val fallback = createTextModel(FALLBACK_MODEL, systemInstruction, temperature)
        return runWithFallback(primary, fallback) { model, usedModel ->
            val output = collectStream(model, prompt)
            if (output.isBlank()) {
                throw IllegalStateException("Respons Gemini ($usedModel) kosong.")
            }
            TextGenerationResult(
                text = output,
                modelUsed = usedModel,
                thinkingLevel = "MEDIUM"
            )
        }
    }

    suspend fun generateTradingDecision(
        prompt: String,
        systemInstruction: String
    ): GeminiDecisionPayload {
        val primary = createDecisionModel(PRIMARY_MODEL, systemInstruction)
        val fallback = createDecisionModel(FALLBACK_MODEL, systemInstruction)
        return runWithFallback(primary, fallback) { model, usedModel ->
            val rawJson = collectStream(model, prompt)
            if (rawJson.isBlank()) {
                throw IllegalStateException("Respons JSON keputusan Gemini ($usedModel) kosong.")
            }
            parseDecisionJson(rawJson, usedModel)
        }
    }

    internal fun parseDecisionJson(rawJson: String, modelUsed: String): GeminiDecisionPayload {
        val obj = JSONObject(rawJson)
        val exitsArr = obj.optJSONArray("exitDecisions")
        val exits = if (exitsArr != null) {
            (0 until exitsArr.length()).mapNotNull { i ->
                val item = exitsArr.optJSONObject(i) ?: return@mapNotNull null
                val sym = item.optString("symbol").trim().uppercase()
                if (sym.isBlank()) return@mapNotNull null
                val dec = item.optString("decision", "HOLD").trim().uppercase()
                GeminiExitDecision(
                    symbol = sym,
                    decision = if (dec == "EXIT_SELL") "EXIT_SELL" else "HOLD",
                    reason = item.optString("reason", "").trim()
                )
            }
        } else {
            emptyList()
        }

        val action = obj.optString("entryAction", "WAIT").trim().uppercase()
        val normalizedAction = when (action) {
            "BUY", "HOLD", "WAIT" -> action
            else -> "WAIT"
        }

        return GeminiDecisionPayload(
            marketRegime = obj.optString("marketRegime", "").trim(),
            selectedPair = obj.optString("selectedPair", "").trim().uppercase().replace("_", ""),
            selectedReason = obj.optString("selectedReason", "").trim(),
            entryAction = normalizedAction,
            confidence = obj.optInt("confidence", 0).coerceIn(0, 100),
            entryReason = obj.optString("entryReason", "").trim(),
            stopLossPct = obj.optDouble("stopLossPct", 0.0).coerceAtLeast(0.0),
            takeProfitPct = obj.optDouble("takeProfitPct", 0.0).coerceAtLeast(0.0),
            exitDecisions = exits,
            modelUsed = modelUsed,
            thinkingLevel = "MEDIUM",
            rawJson = rawJson
        )
    }
}
