package agu.analys.service

import agu.analys.AppContextProvider
import agu.analys.ai.FirebaseGeminiClient
import agu.analys.model.AISignalState
import agu.analys.model.MarketTick
import agu.analys.model.TechnicalIndicators
import agu.analys.util.PriceFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber

/** Chart summary Gemini via Firebase AI Logic — output wajib Bahasa Indonesia. */
object GeminiAiService {

    suspend fun generateChartSummary24h(
        apiKey: String = "",
        tick: MarketTick,
        indicators: TechnicalIndicators,
        signal: AISignalState
    ): String = withContext(Dispatchers.IO) {
        val base = extractBase(tick.symbol)
        val headlines = runCatching { CryptoHeadlineService.snapshotForBase(base) }.getOrNull()
        val headlineBlock = headlines?.promptBlock() ?: "Headline: tidak tersedia."

        val pairCtx = PairNarrative.forBase(base)
        val move = describeMove(tick.change24h)
        val quote = PriceFormatter.extractQuote(tick.symbol)
        val rsiFormatted = if (indicators.rsi14.isFinite()) String.format(java.util.Locale.US, "%.1f", indicators.rsi14) else "—"
        val rsiExplanation = when {
            !indicators.rsi14.isFinite() -> "Data RSI belum cukup"
            indicators.rsi14 > 70 -> "**Jenuh Beli (Overbought)** ($rsiFormatted) — Tekanan beli sangat tinggi, waspada potensi koreksi / taking profit"
            indicators.rsi14 < 30 -> "**Jenuh Jual (Oversold)** ($rsiFormatted) — Tekanan jual klimaks, peluang technical rebound / pantulan harga"
            indicators.rsi14 >= 50 -> "**Netral Bullish** ($rsiFormatted) — Momentum beli aktif dalam batas wajar"
            else -> "**Netral Bearish** ($rsiFormatted) — Tekanan jual moderat dalam batas wajar"
        }
        val trendExplanation = when {
            indicators.ema20.isFinite() && indicators.ema50.isFinite() && indicators.ema20 > indicators.ema50 && tick.price >= indicators.ema20 ->
                "**Struktur Bullish Kuat** (Harga di atas EMA 20 & EMA 50)"
            indicators.ema20.isFinite() && indicators.ema50.isFinite() && indicators.ema20 < indicators.ema50 && tick.price <= indicators.ema20 ->
                "**Struktur Bearish Kuat** (Harga di bawah EMA 20 & EMA 50)"
            else -> "**Konsolidasi / Sideways** (EMA berhimpit atau fase transisi)"
        }
        val macdExplanation = when {
            !indicators.macdHist.isFinite() -> "Data MACD belum cukup"
            indicators.macdHist > 0 -> "**Histogram Positif (Bullish Momentum)** — Volume dorongan beli sedang menguat"
            indicators.macdHist < 0 -> "**Histogram Negatif (Bearish Momentum)** — Tekanan distribusi jual sedang dominan"
            else -> "**Netral** — Momentum berimbang"
        }
        val atrExplanation = if (indicators.atr.isFinite() && indicators.atr > 0) {
            "Rentang fluktuasi candle rata-rata: ${PriceFormatter.formatPrice(indicators.atr, quoteAsset = quote)}"
        } else "Volatilitas normal"

        val sysPrompt = """
Kamu adalah asisten quantitative & technical analyst pasar Spot Kripto (Tokocrypto USDT/IDR & Indodax IDR).
Sajikan seluruh analisis dalam Bahasa Indonesia (termasuk terjemahan intisari headline berita).
Gunakan format Markdown terstruktur dengan poin-poin bullet (-), teks tebal (**bold**), dan judul bab (###).
ATURAN SPOT MURNI (WAJIB DIPATUHI):
1. Pasar Spot murni hanya mengizinkan Beli (Long) aset fisik dan Jual aset yang dimiliki.
2. DILARANG menyarankan posisi SHORT, FUTURES, DERIVATIF, atau MARGIN.
3. Level TP harus selalu > Entry dan level SL harus selalu < Entry.
        """.trimIndent()

        val userPrompt = """
[DATA PASAR REAL-TIME]
- Pair: ${tick.symbol} (base: $base, quote: $quote)
- Identitas & Profil: ${pairCtx.label}
- Ekosistem: ${pairCtx.ecosystem}
- Narasi: ${pairCtx.narrative}
- Pergerakan 24J: $move (${PriceFormatter.formatPercentage(tick.change24h)})
- Harga Terakhir: ${PriceFormatter.formatPrice(tick.price, quoteAsset = quote)} | Volume 24J: ${PriceFormatter.formatVolume(tick.volume24h)}
- Status Indikator Teknikal:
  * RSI (14): $rsiExplanation
  * Tren EMA 20/50: $trendExplanation
  * MACD Histogram: $macdExplanation
  * ATR / Volatilitas: $atrExplanation
  * Engine Sinyal System: ${signal.action.name} (Confidence: ${signal.confidence}/100)

[FEED BERITA & SENTIMEN TERKINI]
$headlineBlock

Susun jawaban dalam format Markdown berikut:

### 🔎 1. Profil & Ekosistem Aset
- **Aset**: ${pairCtx.label} ($base)
- **Karakteristik & Korelasi**: Ulas peran dalam ${pairCtx.ecosystem} dan narasi penggeraknya.

### 📊 2. Analisis Indikator Teknikal
- **RSI (14)**: Evaluasi kondisi RSI ($rsiFormatted) dan implikasinya.
- **Tren EMA & MACD**: Evaluasi arah tren EMA 20/50 serta dorongan momentum Histogram MACD.
- **Volatilitas**: Kondisi ATR dan batas toleransi risiko.

### 📰 3. Sentimen Pasar & Alasan Gerakan
- **Faktor Penggerak**: Terjemahkan headline di atas ke Bahasa Indonesia dan bedah dampaknya terhadap aksi harga.
- **Analisis Kritis**: Hubungkan pergerakan ${tick.symbol} (${PriceFormatter.formatPercentage(tick.change24h)}) dengan berita tersebut.

### 💡 4. Panduan Strategi & Action Plan (Spot)
- **Sinyal Engine**: **${signal.action.name}** (Confidence: ${signal.confidence}/100)
- **Rekomendasi**: [Tindakan spot: Beli / Tahan posisi / Wait & See]
- **Level Acuan Spot**:
  * Area Beli (Entry)
  * Take Profit (TP > Entry, perhitungkan biaya Taker)
  * Stop Loss (SL < Entry)
        """.trimIndent()

        try {
            val result = FirebaseGeminiClient.generateText(
                prompt = userPrompt,
                systemInstruction = sysPrompt,
                temperature = 0.55f,
                apiKey = apiKey
            )
            if (result.text.isNotBlank()) {
                return@withContext result.text
            }
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            Timber.e(e, "Firebase Gemini chart summary gagal")
            return@withContext buildFallback(tick, indicators, signal, headlineBlock, e.localizedMessage ?: "Firebase AI tidak merespons")
        }

        buildFallback(tick, indicators, signal, headlineBlock, "Respons Gemini kosong")
    }

    private fun extractBase(symbol: String): String {
        val s = symbol.lowercase().replace("_", "")
        return when {
            s.endsWith("idr") -> s.removeSuffix("idr")
            s.endsWith("usdt") -> s.removeSuffix("usdt")
            else -> s
        }
    }

    private fun describeMove(change24h: Double): String = when {
        change24h >= 8 -> "naik tajam"
        change24h >= 3 -> "naik"
        change24h <= -8 -> "turun tajam"
        change24h <= -3 -> "turun"
        else -> "relatif flat"
    }

    private fun buildFallback(
        tick: MarketTick,
        indicators: TechnicalIndicators,
        signal: AISignalState,
        headlineBlock: String,
        errorReason: String? = null
    ): String {
        val base = extractBase(tick.symbol)
        val quote = PriceFormatter.extractQuote(tick.symbol)
        val ctx = PairNarrative.forBase(base)
        val move = describeMove(tick.change24h)
        val rsiFormatted = if (indicators.rsi14.isFinite()) String.format(java.util.Locale.US, "%.1f", indicators.rsi14) else "—"
        val rsiStatus = when {
            !indicators.rsi14.isFinite() -> "Netral (Data belum cukup)"
            indicators.rsi14 > 70 -> "**Jenuh Beli (Overbought)** ($rsiFormatted) — Tekanan beli mencapai puncak, waspada aksi ambil untung"
            indicators.rsi14 < 30 -> "**Jenuh Jual (Oversold)** ($rsiFormatted) — Tekanan jual klimaks, peluang pantulan teknikal"
            indicators.rsi14 >= 50 -> "**Netral Bullish** ($rsiFormatted) — Tren beli stabil dalam batas aman"
            else -> "**Netral Bearish** ($rsiFormatted) — Tekanan jual moderat dalam batas aman"
        }
        val emaStatus = when {
            indicators.ema20.isFinite() && indicators.ema50.isFinite() && indicators.ema20 > indicators.ema50 && tick.price >= indicators.ema20 ->
                "**Bullish Alignment** (Harga di atas EMA 20 & 50)"
            indicators.ema20.isFinite() && indicators.ema50.isFinite() && indicators.ema20 < indicators.ema50 && tick.price <= indicators.ema20 ->
                "**Bearish Alignment** (Harga di bawah EMA 20 & 50)"
            else -> "**Konsolidasi / Sideways** (EMA berhimpit)"
        }
        val macdStatus = when {
            !indicators.macdHist.isFinite() -> "Netral"
            indicators.macdHist > 0 -> "**Histogram Positif (Bullish Momentum)**"
            indicators.macdHist < 0 -> "**Histogram Negatif (Bearish Momentum)**"
            else -> "Netral"
        }
        val atrStatus = if (indicators.atr.isFinite() && indicators.atr > 0) {
            PriceFormatter.formatPrice(indicators.atr, quoteAsset = quote)
        } else "Normal"

        val cleanHeadlineText = headlineBlock.replace(
            "Headline publik terbaru (boleh campuran EN/ID — WAJIB diterjemahkan ke Bahasa Indonesia di jawaban):",
            "Headlines Berita Publik Terkini:"
        )

        val noteText = if (errorReason != null) {
            "(Catatan: Firebase AI Logic gagal merespons: $errorReason. Menampilkan ringkasan lokal sementara)."
        } else {
            "(Catatan: Ringkasan lokal ditampilkan sementara layanan Firebase AI sedang memulihkan koneksi)."
        }

        return """
### 🔎 1. Profil & Ekosistem Aset
- **Aset**: ${ctx.label}
- **Karakteristik**: ${ctx.narrative}
- **Korelasi**: ${ctx.ecosystem}

### 📊 2. Analisis Indikator Teknikal
- **RSI (14)**: $rsiStatus
- **Struktur EMA**: $emaStatus
- **Momentum MACD**: $macdStatus
- **Rentang ATR**: $atrStatus (rentang fluktuasi candle untuk toleransi risiko)

### 📰 3. Sentimen Pasar & Alasan Gerakan
- **Pergerakan 24J**: $move (${PriceFormatter.formatPercentage(tick.change24h)}), Volume: ${PriceFormatter.formatVolume(tick.volume24h)}
- **Sentimen & Berita**:
$cleanHeadlineText

### 💡 4. Panduan Strategi & Action Plan
- **Sinyal Engine**: **${signal.action.name}** (Confidence: ${signal.confidence}/100)
- **Tindakan**: Pantau konfirmasi arah BTC dan hitung biaya Taker round-trip sebelum entry.
$noteText
        """.trimIndent()
    }

    private val safeContextReady: Boolean
        get() = try {
            AppContextProvider.context; true
        } catch (_: UninitializedPropertyAccessException) {
            false
        }

    suspend fun generateSimpleText(
        apiKey: String = "",
        prompt: String
    ): String = withContext(Dispatchers.IO) {
        try {
            FirebaseGeminiClient.generateText(prompt = prompt, temperature = 0.45f).text
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            Timber.e(e, "Firebase Gemini generateSimpleText gagal")
            "Gagal memproses Gemini via Firebase AI Logic: ${e.localizedMessage ?: "koneksi bermasalah"}."
        }
    }
}
