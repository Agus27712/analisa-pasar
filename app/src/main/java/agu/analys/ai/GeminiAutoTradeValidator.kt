package agu.analys.ai

import agu.analys.config.FeeSchedule
import agu.analys.config.MarketDataSource
import java.util.Locale
import kotlin.math.abs

/**
 * Validator murni (tanpa dependensi Android) untuk menjaga agar keputusan Gemini Auto-Trade
 * selalu mematuhi isolasi bursa, listing resmi, matematika Taker + slippage, dan batas risiko.
 */
object GeminiAutoTradeValidator {

    private const val MIN_ORDER_NOTIONAL_IDR = 15_000.0
    private const val MIN_ORDER_NOTIONAL_USDT = 5.5

    data class ExchangePairCheck(
        val valid: Boolean,
        val normalizedSymbol: String,
        val baseAsset: String,
        val quoteAsset: String,
        val reason: String? = null
    )

    data class EntryValidationResult(
        val approved: Boolean,
        val normalizedSymbol: String = "",
        val quoteAsset: String = "IDR",
        val orderQuantity: Double = 0.0,
        val orderNotionalQuote: Double = 0.0,
        val stopLossPrice: Double = 0.0,
        val takeProfitPrice: Double = 0.0,
        val netTpPct: Double = 0.0,
        val netSlPct: Double = 0.0,
        val netRr: Double = 0.0,
        val takerRoundTripPct: Double = 0.0,
        val rejectReason: String? = null
    )

    fun extractQuoteAsset(symbol: String, defaultQuote: String = "IDR"): String {
        val clean = symbol.trim().uppercase().replace("_", "").replace("/", "")
        return when {
            clean.endsWith("USDT") -> "USDT"
            clean.endsWith("USDC") -> "USDC"
            clean.endsWith("BUSD") -> "BUSD"
            clean.endsWith("IDRT") -> "IDRT"
            clean.endsWith("BIDR") && clean !in agu.analys.model.PairRules.BIDR_KEEP -> "BIDR"
            clean.endsWith("IDR") -> "IDR"
            else -> defaultQuote.uppercase()
        }
    }

    fun extractBaseAsset(symbol: String): String {
        val clean = symbol.trim().uppercase().replace("_", "").replace("/", "")
        val quote = extractQuoteAsset(clean, "")
        return if (quote.isNotEmpty() && clean.endsWith(quote)) {
            clean.removeSuffix(quote)
        } else {
            clean
        }
    }

    fun validateSinglePairForExchange(
        exchange: String,
        rawSymbol: String,
        isSymbolListed: (String) -> Boolean
    ): ExchangePairCheck {
        val trimmed = rawSymbol.trim()
        if (trimmed.isEmpty()) {
            return ExchangePairCheck(false, "", "", "", "Simbol pair kosong.")
        }
        if (trimmed.contains(",") || trimmed.contains(" ") || trimmed.contains(";")) {
            return ExchangePairCheck(
                false, "", "", "",
                "Pilihan Gemini harus maksimal 1 pair, ditemukan beberapa simbol: $trimmed."
            )
        }
        val norm = trimmed.uppercase().replace("_", "").replace("/", "")
        if (norm.length < 4) {
            return ExchangePairCheck(false, norm, "", "", "Format simbol tidak valid: $trimmed.")
        }
        val quote = extractQuoteAsset(norm, "")
        val base = extractBaseAsset(norm)
        if (quote.isBlank() || base.isBlank()) {
            return ExchangePairCheck(false, norm, base, quote, "Kuotasi pair tidak dikenali: $norm.")
        }

        val isIndodax = exchange.trim().equals(MarketDataSource.INDODAX.name, ignoreCase = true)
        if (isIndodax) {
            if (quote != "IDR" && quote != "IDRT") {
                return ExchangePairCheck(
                    false, norm, base, quote,
                    "Bursa aktif INDODAX hanya mengizinkan pair IDR ($norm ditolak)."
                )
            }
        } else {
            // Tokocrypto: USDT + IDR; tolak standalone quote BIDR.
            if (quote == "BIDR" || (quote != "USDT" && quote != "IDR")) {
                return ExchangePairCheck(
                    false, norm, base, quote,
                    "Kuotasi $quote tidak didukung pada auto-trade TOKOCRYPTO."
                )
            }
        }

        if (!isSymbolListed(norm)) {
            return ExchangePairCheck(
                false, norm, base, quote,
                "$norm tidak terdaftar aktif di bursa ${exchange.uppercase()}."
            )
        }

        return ExchangePairCheck(true, norm, base, quote)
    }

    fun takerRoundTripPct(exchange: String, quoteAsset: String, slippagePct: Double): Double =
        FeeSchedule.roundTripPctMultiplicative(
            exchange = exchange,
            quoteAsset = quoteAsset,
            useMaker = false,
            slippagePct = slippagePct
        )

    /**
     * Deskripsi friksi Taker untuk prompt Gemini & UI, menekankan aturan Tokocrypto USDT (maker == taker)
     * vs Tokocrypto IDR dan Indodax IDR (taker != maker).
     */
    fun takerFeePromptRule(exchange: String, slippagePct: Double): String {
        return if (exchange.equals(MarketDataSource.INDODAX.name, ignoreCase = true)) {
            val buyTaker = FeeSchedule.INDODAX_IDR_BUY_TAKER * 100.0
            val sellTaker = FeeSchedule.INDODAX_IDR_SELL_TAKER * 100.0
            val rt = takerRoundTripPct(exchange, "IDR", slippagePct)
            String.format(
                Locale.US,
                "INDODAX IDR memakai order TAKER MARKET instan: beli %.2f%%, jual %.2f%%, slippage 2 sisi %.2f%% -> round-trip Taker %.2f%% (berbeda dari Maker %.2f%%/%.2f%%).",
                buyTaker, sellTaker, slippagePct * 2.0, rt,
                FeeSchedule.INDODAX_IDR_BUY_MAKER * 100.0,
                FeeSchedule.INDODAX_IDR_SELL_MAKER * 100.0
            )
        } else {
            val usdtSide = FeeSchedule.TOKOCRYPTO_USDT_BUY_TAKER * 100.0
            val usdtRt = takerRoundTripPct(exchange, "USDT", slippagePct)
            val idrBuyT = FeeSchedule.TOKOCRYPTO_IDR_BUY_TAKER * 100.0
            val idrSellT = FeeSchedule.TOKOCRYPTO_IDR_SELL_TAKER * 100.0
            val idrRt = takerRoundTripPct(exchange, "IDR", slippagePct)
            String.format(
                Locale.US,
                "TOKOCRYPTO memakai TAKER MARKET instan: pair xxx/USDT memiliki fee Maker == Taker %.4f%% per sisi (round-trip %.2f%% incl. slippage); pair xxx/IDR memakai Taker %.4f%% beli / %.4f%% jual (round-trip %.2f%%, berbeda dari Maker).",
                usdtSide, usdtRt, idrBuyT, idrSellT, idrRt
            )
        }
    }

    fun validateEntryDecision(
        payload: GeminiDecisionPayload,
        exchange: String,
        currentPrice: Double,
        spreadPct: Double,
        availableQuoteBalance: Double,
        usdtIdrRate: Double,
        activeOpenPositionsCount: Int,
        alreadyHoldingSymbol: Boolean,
        lastClosedAtMs: Long,
        nowMs: Long,
        slippagePct: Double,
        config: GeminiAutoTradeConfig,
        isSymbolListed: (String) -> Boolean
    ): EntryValidationResult {
        if (!payload.entryAction.equals("BUY", ignoreCase = true)) {
            return EntryValidationResult(
                approved = false,
                rejectReason = "Aksi Gemini adalah ${payload.entryAction} (bukan BUY)."
            )
        }

        val pairCheck = validateSinglePairForExchange(exchange, payload.selectedPair, isSymbolListed)
        if (!pairCheck.valid) {
            return EntryValidationResult(approved = false, rejectReason = pairCheck.reason)
        }
        val symbol = pairCheck.normalizedSymbol
        val quote = pairCheck.quoteAsset

        if (alreadyHoldingSymbol) {
            return EntryValidationResult(
                approved = false,
                normalizedSymbol = symbol,
                quoteAsset = quote,
                rejectReason = "Posisi $symbol sudah terbuka; cegah beli ganda."
            )
        }

        if (activeOpenPositionsCount >= config.maxConcurrentPositions) {
            return EntryValidationResult(
                approved = false,
                normalizedSymbol = symbol,
                quoteAsset = quote,
                rejectReason = "Batas posisi aktif tercapai ($activeOpenPositionsCount/${config.maxConcurrentPositions})."
            )
        }

        val cooldownMs = config.cooldownMinutes.toLong() * 60_000L
        if (lastClosedAtMs > 0L && nowMs - lastClosedAtMs < cooldownMs) {
            val sisaMenit = ((cooldownMs - (nowMs - lastClosedAtMs)) / 60_000L) + 1L
            return EntryValidationResult(
                approved = false,
                normalizedSymbol = symbol,
                quoteAsset = quote,
                rejectReason = "Jeda entri-ulang $symbol masih aktif (~${sisaMenit}m lagi)."
            )
        }

        if (payload.confidence < config.minConfidence) {
            return EntryValidationResult(
                approved = false,
                normalizedSymbol = symbol,
                quoteAsset = quote,
                rejectReason = "Keyakinan Gemini (${payload.confidence}) di bawah batas minimum (${config.minConfidence})."
            )
        }

        if (currentPrice <= 0.0 || !currentPrice.isFinite()) {
            return EntryValidationResult(
                approved = false,
                normalizedSymbol = symbol,
                quoteAsset = quote,
                rejectReason = "Harga live $symbol belum tersedia."
            )
        }

        if (spreadPct.isFinite() && spreadPct > config.maxSpreadPct) {
            return EntryValidationResult(
                approved = false,
                normalizedSymbol = symbol,
                quoteAsset = quote,
                rejectReason = String.format(
                    Locale.US,
                    "Spread order book %.2f%% melebihi batas %.2f%%.",
                    spreadPct,
                    config.maxSpreadPct
                )
            )
        }

        val effectiveSlPct = payload.stopLossPct.coerceIn(0.8, config.emergencySlPct)
        val rawTpPct = payload.takeProfitPct
        if (rawTpPct <= 0.0 || !rawTpPct.isFinite()) {
            return EntryValidationResult(
                approved = false,
                normalizedSymbol = symbol,
                quoteAsset = quote,
                rejectReason = "Target Take Profit Gemini tidak valid ($rawTpPct%)."
            )
        }

        val slPrice = currentPrice * (1.0 - effectiveSlPct / 100.0)
        val tpPrice = currentPrice * (1.0 + rawTpPct / 100.0)

        // Selalu evaluasi dengan Taker (useMaker = false) karena order dieksekusi MARKET.
        val takerRtPct = takerRoundTripPct(exchange, quote, slippagePct)
        val netTpPct = FeeSchedule.netProfitPctFor(
            entry = currentPrice,
            price = tpPrice,
            exchange = exchange,
            quoteAsset = quote,
            useMaker = false,
            slippagePct = slippagePct
        )
        val netSlPct = FeeSchedule.netProfitPctFor(
            entry = currentPrice,
            price = slPrice,
            exchange = exchange,
            quoteAsset = quote,
            useMaker = false,
            slippagePct = slippagePct
        )
        val netSlRisk = abs(netSlPct).coerceAtLeast(0.1)
        val netRr = netTpPct / netSlRisk

        if (netTpPct <= 0.20) {
            return EntryValidationResult(
                approved = false,
                normalizedSymbol = symbol,
                quoteAsset = quote,
                netTpPct = netTpPct,
                netSlPct = netSlPct,
                netRr = netRr,
                takerRoundTripPct = takerRtPct,
                rejectReason = String.format(
                    Locale.US,
                    "Target TP (%.2f%% bruto) tidak menutup biaya Taker round-trip %.2f%% (net hanya %.2f%%).",
                    rawTpPct, takerRtPct, netTpPct
                )
            )
        }

        if (netRr < config.minNetRr) {
            return EntryValidationResult(
                approved = false,
                normalizedSymbol = symbol,
                quoteAsset = quote,
                netTpPct = netTpPct,
                netSlPct = netSlPct,
                netRr = netRr,
                takerRoundTripPct = takerRtPct,
                rejectReason = String.format(
                    Locale.US,
                    "Net R:R Taker %.2f di bawah ambang minimum %.2f.",
                    netRr, config.minNetRr
                )
            )
        }

        val quoteIsUsdt = FeeSchedule.isUsdtQuote(quote)
        val targetNotionalQuote = when (config.allocationMode) {
            GeminiAllocationMode.FIXED_QUOTE -> {
                if (quoteIsUsdt) {
                    if (usdtIdrRate <= 0.0 || !usdtIdrRate.isFinite()) {
                        return EntryValidationResult(
                            approved = false,
                            normalizedSymbol = symbol,
                            quoteAsset = quote,
                            rejectReason = "Kurs USDT/IDR belum siap untuk konversi nominal IDR ke USDT."
                        )
                    }
                    config.fixedAmountIdr / usdtIdrRate
                } else {
                    config.fixedAmountIdr
                }
            }
            GeminiAllocationMode.BALANCE_PCT -> {
                availableQuoteBalance * (config.allocationPct / 100.0)
            }
        }

        val buyFeePlusSlip = FeeSchedule.buyRate(exchange, quote, useMaker = false) + (slippagePct / 100.0)
        val maxAffordableNotional = availableQuoteBalance / (1.0 + buyFeePlusSlip)
        val finalNotionalQuote = minOf(targetNotionalQuote, maxAffordableNotional) * 0.995
        val minNotional = if (quoteIsUsdt) MIN_ORDER_NOTIONAL_USDT else MIN_ORDER_NOTIONAL_IDR

        if (!finalNotionalQuote.isFinite() || finalNotionalQuote < minNotional) {
            return EntryValidationResult(
                approved = false,
                normalizedSymbol = symbol,
                quoteAsset = quote,
                takerRoundTripPct = takerRtPct,
                rejectReason = String.format(
                    Locale.US,
                    "Saldo %s tersedia (%.4f) belum cukup untuk minimal order Taker (%s).",
                    quote, availableQuoteBalance,
                    if (quoteIsUsdt) "$5.50 USDT" else "Rp 15.000"
                )
            )
        }

        val orderQty = finalNotionalQuote / currentPrice
        if (!orderQty.isFinite() || orderQty <= 0.0) {
            return EntryValidationResult(
                approved = false,
                normalizedSymbol = symbol,
                quoteAsset = quote,
                rejectReason = "Kuantitas order tidak valid."
            )
        }

        return EntryValidationResult(
            approved = true,
            normalizedSymbol = symbol,
            quoteAsset = quote,
            orderQuantity = orderQty,
            orderNotionalQuote = finalNotionalQuote,
            stopLossPrice = slPrice,
            takeProfitPrice = tpPrice,
            netTpPct = netTpPct,
            netSlPct = netSlPct,
            netRr = netRr,
            takerRoundTripPct = takerRtPct
        )
    }
}
