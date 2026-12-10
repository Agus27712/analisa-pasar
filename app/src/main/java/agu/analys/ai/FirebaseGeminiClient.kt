package agu.analys.ai

import agu.analys.AppContextProvider
import agu.analys.BuildConfig
import agu.analys.util.AppPreferences
import android.util.Log
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/**
 * Klien tunggal Gemini REST API menggunakan API Key langsung (tanpa Firebase App Check).
 *
 * Mendukung teks bebas ([generateText]) dan keputusan trading terstruktur JSON
 * ([generateTradingDecision]) dengan failover otomatis ke [FALLBACK_MODEL] pada error transien
 * (timeout, HTTP 429 kuota, atau 500/503/504 overload).
 */
object FirebaseGeminiClient {

    private const val TAG = "FirebaseGeminiClient"
    const val PRIMARY_MODEL = "gemini-2.5-flash"
    const val FALLBACK_MODEL = "gemini-2.5-flash-lite"

    private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
    private const val PRIMARY_TIMEOUT_MS = 30_000L
    private const val FALLBACK_TIMEOUT_MS = 30_000L
    private const val MAX_OUTPUT_TOKENS = 8192

    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    private val TRANSIENT_HTTP_CODES = setOf(429, 500, 503, 504)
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

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    data class TextGenerationResult(
        val text: String,
        val modelUsed: String,
        val thinkingLevel: String = "STANDARD"
    )

    private class GeminiApiException(
        val httpCode: Int,
        message: String
    ) : IOException(message)

    private fun resolveApiKey(explicitKey: String?): String {
        val explicit = explicitKey?.trim().orEmpty()
        if (explicit.isNotEmpty()) return explicit
        val fromPrefs = runCatching {
            AppPreferences(AppContextProvider.context).geminiApiKey.trim()
        }.getOrDefault("")
        if (fromPrefs.isNotEmpty()) return fromPrefs
        val fromBuild = BuildConfig.GEMINI_API_KEY.trim()
        if (fromBuild.isNotEmpty()) return fromBuild
        throw IllegalStateException(
            "Gemini API Key belum diatur. Masukkan API Key di Pengaturan -> AI Assistant."
        )
    }

    private fun buildTradingDecisionSchemaJson(): JSONObject {
        fun prop(type: String, description: String) = JSONObject().apply {
            put("type", type)
            put("description", description)
        }

        fun enumProp(values: List<String>, description: String) = JSONObject().apply {
            put("type", "STRING")
            put("enum", JSONArray(values))
            put("description", description)
        }

        val exitItemProps = JSONObject().apply {
            put("symbol", prop("STRING", "Simbol posisi terbuka"))
            put(
                "decision",
                enumProp(
                    listOf("HOLD", "EXIT_SELL"),
                    "HOLD untuk tahan atau EXIT_SELL untuk jual instan via Taker MARKET"
                )
            )
            put("reason", prop("STRING", "Alasan keputusan exit dalam Bahasa Indonesia"))
        }

        val exitItemSchema = JSONObject().apply {
            put("type", "OBJECT")
            put("properties", exitItemProps)
            put("required", JSONArray(listOf("symbol", "decision", "reason")))
        }

        val rootProps = JSONObject().apply {
            put(
                "marketRegime",
                prop("STRING", "Ringkasan kondisi pasar bursa aktif dalam 1 kalimat singkat Bahasa Indonesia")
            )
            put(
                "selectedPair",
                prop("STRING", "Maksimal 1 simbol pair terbaik (misal BTCUSDT atau BTCIDR) yang layak dipantau/dibeli, atau string kosong jika belum ada")
            )
            put(
                "selectedReason",
                prop("STRING", "Alasan singkat Bahasa Indonesia mengapa pair tersebut dipilih")
            )
            put(
                "entryAction",
                enumProp(
                    listOf("BUY", "HOLD", "WAIT"),
                    "BUY hanya jika net profit setelah Taker fee + slippage positif dan R:R layak; jika ragu pilih HOLD atau WAIT"
                )
            )
            put("confidence", prop("INTEGER", "Skor keyakinan 0 sampai 100"))
            put(
                "entryReason",
                prop("STRING", "Alasan teknikal, momentum, dan friksi Taker dalam Bahasa Indonesia")
            )
            put(
                "stopLossPct",
                prop("NUMBER", "Persentase Stop Loss di bawah harga beli (contoh 2.0 untuk -2.0%)")
            )
            put(
                "takeProfitPct",
                prop("NUMBER", "Persentase target Take Profit di atas harga beli, harus menutupi fee Taker + slippage (contoh 3.5)")
            )
            put(
                "exitDecisions",
                JSONObject().apply {
                    put("type", "ARRAY")
                    put("description", "Daftar evaluasi keluar untuk setiap posisi terbuka yang ada di prompt")
                    put("items", exitItemSchema)
                }
            )
        }

        return JSONObject().apply {
            put("type", "OBJECT")
            put("properties", rootProps)
            put(
                "required",
                JSONArray(
                    listOf(
                        "marketRegime",
                        "selectedPair",
                        "selectedReason",
                        "entryAction",
                        "confidence",
                        "entryReason",
                        "stopLossPct",
                        "takeProfitPct",
                        "exitDecisions"
                    )
                )
            )
        }
    }

    private fun buildRequestBody(
        prompt: String,
        systemInstruction: String?,
        temperature: Float,
        responseSchema: JSONObject? = null
    ): JSONObject {
        val contents = JSONArray().put(
            JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", prompt)))
            }
        )

        val genConfig = JSONObject().apply {
            put("temperature", temperature.toDouble())
            put("maxOutputTokens", MAX_OUTPUT_TOKENS)
            if (responseSchema != null) {
                put("responseMimeType", "application/json")
                put("responseSchema", responseSchema)
            }
        }

        return JSONObject().apply {
            put("contents", contents)
            put("generationConfig", genConfig)
            if (!systemInstruction.isNullOrBlank()) {
                put(
                    "systemInstruction",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", systemInstruction))
                    )
                )
            }
        }
    }

    private suspend fun executeGenerateContent(
        apiKey: String,
        modelName: String,
        body: JSONObject
    ): String = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("$BASE_URL/$modelName:generateContent")
            .header("x-goog-api-key", apiKey)
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val errMsg = runCatching {
                    JSONObject(raw).optJSONObject("error")?.optString("message").orEmpty()
                }.getOrDefault("").ifBlank { response.message.ifBlank { "HTTP ${response.code}" } }
                throw GeminiApiException(response.code, "Gemini ($modelName) HTTP ${response.code}: $errMsg")
            }

            val root = JSONObject(raw)
            val candidates = root.optJSONArray("candidates")
            val first = candidates?.optJSONObject(0)
            val parts = first?.optJSONObject("content")?.optJSONArray("parts")
            val sb = StringBuilder()
            if (parts != null) {
                for (i in 0 until parts.length()) {
                    val part = parts.optJSONObject(i) ?: continue
                    if (part.optBoolean("thought", false)) continue
                    val text = part.optString("text", "")
                    if (text.isNotEmpty()) sb.append(text)
                }
            }
            sb.toString().trim()
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is GeminiApiException) {
            if (e.httpCode in TRANSIENT_HTTP_CODES) return true
            val msg = e.message.orEmpty().lowercase()
            return TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }
        }
        return e is IOException
    }

    private suspend fun <T> runWithFallback(
        block: suspend (String) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(PRIMARY_MODEL) }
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
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(FALLBACK_MODEL) }
    }

    suspend fun generateText(
        prompt: String,
        systemInstruction: String? = null,
        temperature: Float = 0.45f,
        apiKey: String? = null
    ): TextGenerationResult {
        val resolvedKey = resolveApiKey(apiKey)
        val body = buildRequestBody(
            prompt = prompt,
            systemInstruction = systemInstruction,
            temperature = temperature
        )
        return runWithFallback { usedModel ->
            val output = executeGenerateContent(resolvedKey, usedModel, body)
            if (output.isBlank()) {
                throw IllegalStateException("Respons Gemini ($usedModel) kosong.")
            }
            TextGenerationResult(
                text = output,
                modelUsed = usedModel,
                thinkingLevel = "STANDARD"
            )
        }
    }

    suspend fun generateTradingDecision(
        prompt: String,
        systemInstruction: String,
        apiKey: String? = null
    ): GeminiDecisionPayload {
        val resolvedKey = resolveApiKey(apiKey)
        val body = buildRequestBody(
            prompt = prompt,
            systemInstruction = systemInstruction,
            temperature = 0.25f,
            responseSchema = buildTradingDecisionSchemaJson()
        )
        return runWithFallback { usedModel ->
            val rawJson = executeGenerateContent(resolvedKey, usedModel, body)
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
            thinkingLevel = "STANDARD",
            rawJson = rawJson
        )
    }
}
