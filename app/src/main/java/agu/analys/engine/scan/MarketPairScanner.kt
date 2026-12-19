package agu.analys.engine.scan

import agu.analys.model.MarketTick
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Perhitungan pemindaian & pemeringkatan pair pasar secara murni (tanpa jaringan/UI).
 *
 * Angka `serverScore` (0..100) adalah peringkat kuantitatif kondisi ticker saat ini untuk
 * menyaring kandidat ke evaluasi `ModeSignalEvaluator`, bukan jaminan profit historis.
 */
object MarketPairScanner {

    const val OVEREXTENSION_CHANGE_PCT = 15.0

    private val STABLE_BASES = setOf(
        "USDT", "USDC", "DAI", "BUSD", "TUSD", "FDUSD", "IDRT", "EUR", "GBP", "AUD"
    )

    fun computeRangePositionPct(price: Double, high24h: Double, low24h: Double): Double {
        if (!price.isFinite() || price <= 0.0) return 50.0
        if (!high24h.isFinite() || !low24h.isFinite() || high24h <= low24h || low24h <= 0.0) return 50.0
        val raw = ((price - low24h) / (high24h - low24h)) * 100.0
        return raw.coerceIn(0.0, 100.0)
    }

    fun splitBaseQuote(normalizedSymbol: String): Pair<String, String>? {
        val upper = normalizedSymbol.trim().uppercase()
        val quote = EngineAnalysisMapper.quoteOf(upper)
        if (quote.isEmpty() || upper.length <= quote.length) return null
        val base = upper.removeSuffix(quote)
        return base to quote
    }

    fun isStableOrFiatPair(normalizedSymbol: String): Boolean {
        val (base, quote) = splitBaseQuote(normalizedSymbol) ?: return true
        if (quote != "USDT" && quote != "IDR") return true
        return base in STABLE_BASES
    }

    fun volumeIdrOf(symbol: String, volume24h: Double, usdtIdrRate: Double): Double {
        if (!volume24h.isFinite() || volume24h <= 0.0) return 0.0
        val quote = EngineAnalysisMapper.quoteOf(symbol)
        return if (quote == "USDT") {
            val safeRate = if (usdtIdrRate > 1000.0) usdtIdrRate else 0.0
            volume24h * safeRate
        } else {
            volume24h
        }
    }

    /**
     * Hitung skor kuantitatif dan urutkan pair layak untuk **satu bursa** saja:
     * - `INDODAX`: hanya kuotasi `IDR`.
     * - `TOKOCRYPTO`: kuotasi `USDT` dan `IDR` (tanpa BIDR).
     */
    fun scoreAllPairs(
        exchange: String,
        ticks: Collection<MarketTick>,
        usdtIdrRate: Double,
        quoteFilter: String? = null
    ): List<MarketPairScoreItem> {
        val ex = exchange.trim().uppercase()
        val qFilter = quoteFilter?.trim()?.uppercase()?.takeIf { it.isNotEmpty() && it != "ALL" }

        val cleaned = ticks
            .asSequence()
            .mapNotNull { tick ->
                val norm = EngineAnalysisMapper.normalizeSymbol(tick.symbol) ?: return@mapNotNull null
                if (!tick.price.isFinite() || tick.price <= 0.0) return@mapNotNull null
                if (isStableOrFiatPair(norm)) return@mapNotNull null
                val quote = EngineAnalysisMapper.quoteOf(norm)
                if (ex == "INDODAX" && quote != "IDR") return@mapNotNull null
                if (qFilter != null && quote != qFilter) return@mapNotNull null
                val vol = if (tick.volume24h.isFinite() && tick.volume24h > 0.0) tick.volume24h else 0.0
                if (quote == "IDR" && (tick.price <= 5.0 || vol < 1_000_000.0)) return@mapNotNull null
                if (quote == "USDT" && vol < 10_000.0) return@mapNotNull null
                norm to tick.copy(symbol = norm)
            }
            .distinctBy { it.first }
            .map { it.second }
            .toList()

        if (cleaned.isEmpty()) return emptyList()

        val volumesIdr = cleaned.map { volumeIdrOf(it.symbol, it.volume24h, usdtIdrRate) }
        val maxVolLog = volumesIdr.maxOfOrNull { kotlin.math.ln(1.0 + it) }?.takeIf { it > 0.0 } ?: 1.0

        return cleaned.mapIndexed { idx, tick ->
            val volIdr = volumesIdr[idx]
            scoreSingleTick(tick, volIdr, maxVolLog)
        }.sortedWith(
            compareByDescending<MarketPairScoreItem> { it.serverScore }
                .thenByDescending { it.volumeIdr }
        )
    }

    private fun scoreSingleTick(
        tick: MarketTick,
        volumeIdr: Double,
        maxVolLog: Double
    ): MarketPairScoreItem {
        val (base, quote) = splitBaseQuote(tick.symbol) ?: (tick.symbol to "")
        val change = if (tick.change24h.isFinite()) tick.change24h else 0.0
        val rangePct = computeRangePositionPct(tick.price, tick.high24h, tick.low24h)

        val momentumPts = when {
            change in 1.5..8.0 -> 34.0 + ((change - 1.5) / 6.5) * 6.0
            change > 8.0 && change <= 12.0 -> 34.0 - ((change - 8.0) / 4.0) * 6.0
            change > 12.0 && change <= OVEREXTENSION_CHANGE_PCT -> 28.0 - ((change - 12.0) / 3.0) * 10.0
            change > OVEREXTENSION_CHANGE_PCT -> (18.0 - (change - OVEREXTENSION_CHANGE_PCT) * 0.8).coerceAtLeast(2.0)
            change in 0.2..1.5 -> 24.0 + ((change - 0.2) / 1.3) * 10.0
            change in -1.5..0.2 -> 14.0 + ((change + 1.5) / 1.7) * 10.0
            else -> (14.0 + (change + 1.5) * 1.2).coerceAtLeast(0.0)
        }

        val rangePts = when {
            rangePct in 55.0..88.0 -> 25.0 + ((rangePct - 55.0) / 33.0) * 5.0
            rangePct > 88.0 -> 26.0 - ((rangePct - 88.0) / 12.0) * 8.0
            rangePct in 35.0..55.0 -> 15.0 + ((rangePct - 35.0) / 20.0) * 10.0
            else -> (rangePct / 35.0) * 15.0
        }

        val volLog = kotlin.math.ln(1.0 + volumeIdr.coerceAtLeast(0.0))
        val liquidityPts = ((volLog / maxVolLog) * 30.0).coerceIn(0.0, 30.0)

        val totalScore = ((momentumPts + rangePts + liquidityPts).coerceIn(0.0, 100.0) * 10.0).roundToInt() / 10.0

        val tier = when {
            change > OVEREXTENSION_CHANGE_PCT -> "OVEREXTENDED"
            totalScore >= 72.0 && change >= 1.0 -> "STRONG_UP"
            totalScore >= 56.0 && change >= -0.5 -> "BUILDING_UP"
            totalScore >= 40.0 -> "NEUTRAL"
            else -> "WEAK"
        }

        val changeStr = String.format(Locale.US, "%+.2f%%", change)
        val rangeStr = String.format(Locale.US, "%.0f%%", rangePct)
        val reason = when (tier) {
            "STRONG_UP" -> "Momentum naik sehat ($changeStr), posisi rentang 24j $rangeStr, likuiditas tinggi"
            "BUILDING_UP" -> "Dorongan naik terbentuk ($changeStr), posisi rentang 24j $rangeStr"
            "OVEREXTENDED" -> "Sudah melonjak tinggi ($changeStr > ${OVEREXTENSION_CHANGE_PCT.toInt()}%), rawan koreksi"
            "NEUTRAL" -> "Konsolidasi ($changeStr), posisi rentang 24j $rangeStr"
            else -> "Momentum lemah ($changeStr), posisi rentang 24j $rangeStr"
        }

        return MarketPairScoreItem(
            symbol = tick.symbol,
            baseAsset = base,
            quoteAsset = quote,
            price = tick.price,
            change24h = (change * 100.0).roundToInt() / 100.0,
            high24h = tick.high24h,
            low24h = tick.low24h,
            volume24h = tick.volume24h,
            volumeIdr = volumeIdr,
            rangePositionPct = (rangePct * 10.0).roundToInt() / 10.0,
            serverScore = totalScore,
            momentumTier = tier,
            reasonSummary = reason
        )
    }
}
