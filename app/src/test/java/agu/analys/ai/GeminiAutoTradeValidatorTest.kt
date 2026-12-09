package agu.analys.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifikasi seluruh guardrail murni pada [GeminiAutoTradeValidator]:
 * - maksimal 1 simbol pair,
 * - isolasi bursa (Indodax hanya IDR, tolak USDT/BIDR; Tokocrypto tolak kuotasi asing/BIDR),
 * - penolakan TP di bawah biaya round-trip Taker, R:R rendah, spread lebar, cooldown, batas posisi,
 * - persetujuan order lengkap + ukuran kuantitas yang benar saat seluruh syarat terpenuhi.
 */
class GeminiAutoTradeValidatorTest {

    private val defaultConfig = GeminiAutoTradeConfig(
        enabled = true,
        intervalSeconds = 60,
        allocationMode = GeminiAllocationMode.FIXED_QUOTE,
        fixedAmountIdr = 200_000.0,
        maxConcurrentPositions = 2,
        minConfidence = 70,
        maxSpreadPct = 0.60,
        minNetRr = 1.30,
        cooldownMinutes = 15,
        emergencySlPct = 3.5
    )

    private fun baseBuyPayload(
        pair: String = "BTCUSDT",
        confidence: Int = 82,
        slPct: Double = 2.0,
        tpPct: Double = 4.5
    ) = GeminiDecisionPayload(
        marketRegime = "Momentum naik bersih",
        selectedPair = pair,
        selectedReason = "Konfluensi engine bullish dan volume sehat",
        entryAction = "BUY",
        confidence = confidence,
        entryReason = "Breakout valid dengan ruang TP memadai",
        stopLossPct = slPct,
        takeProfitPct = tpPct,
        exitDecisions = emptyList(),
        modelUsed = FirebaseGeminiClient.PRIMARY_MODEL,
        thinkingLevel = "MEDIUM"
    )

    @Test
    fun `tolak multi pair dan isolasi pair USDT di Indodax`() {
        val multi = GeminiAutoTradeValidator.validateSinglePairForExchange(
            exchange = "TOKOCRYPTO",
            rawSymbol = "BTCUSDT, ETHUSDT",
            isSymbolListed = { true }
        )
        assertFalse(multi.valid)

        val usdtOnIndodax = GeminiAutoTradeValidator.validateSinglePairForExchange(
            exchange = "INDODAX",
            rawSymbol = "BTCUSDT",
            isSymbolListed = { true }
        )
        assertFalse(usdtOnIndodax.valid)
        assertTrue(usdtOnIndodax.reason.orEmpty().contains("INDODAX"))

        val bidrOnToko = GeminiAutoTradeValidator.validateSinglePairForExchange(
            exchange = "TOKOCRYPTO",
            rawSymbol = "BTCBIDR",
            isSymbolListed = { true }
        )
        assertFalse(bidrOnToko.valid)
    }

    @Test
    fun `tolak BUY jika TP tidak menutup biaya Taker atau R_R di bawah ambang`() {
        val lowTp = GeminiAutoTradeValidator.validateEntryDecision(
            payload = baseBuyPayload(pair = "BTCUSDT", tpPct = 0.70, slPct = 1.5),
            exchange = "TOKOCRYPTO",
            currentPrice = 90_000.0,
            spreadPct = 0.10,
            availableQuoteBalance = 50.0,
            usdtIdrRate = 16_000.0,
            activeOpenPositionsCount = 0,
            alreadyHoldingSymbol = false,
            lastClosedAtMs = 0L,
            nowMs = 1_750_000_000_000L,
            slippagePct = 0.08,
            config = defaultConfig,
            isSymbolListed = { true }
        )
        assertFalse(lowTp.approved)
        assertTrue(lowTp.rejectReason.orEmpty().contains("biaya Taker", ignoreCase = true))

        val lowRr = GeminiAutoTradeValidator.validateEntryDecision(
            payload = baseBuyPayload(pair = "BTCUSDT", tpPct = 2.0, slPct = 3.0),
            exchange = "TOKOCRYPTO",
            currentPrice = 90_000.0,
            spreadPct = 0.10,
            availableQuoteBalance = 50.0,
            usdtIdrRate = 16_000.0,
            activeOpenPositionsCount = 0,
            alreadyHoldingSymbol = false,
            lastClosedAtMs = 0L,
            nowMs = 1_750_000_000_000L,
            slippagePct = 0.08,
            config = defaultConfig,
            isSymbolListed = { true }
        )
        assertFalse(lowRr.approved)
        assertTrue(lowRr.rejectReason.orEmpty().contains("R:R", ignoreCase = true))
    }

    @Test
    fun `tolak BUY jika spread terlalu lebar atau dalam jeda cooldown`() {
        val now = 1_750_000_000_000L
        val wideSpread = GeminiAutoTradeValidator.validateEntryDecision(
            payload = baseBuyPayload(pair = "ETHIDR", tpPct = 4.5, slPct = 2.0),
            exchange = "INDODAX",
            currentPrice = 45_000_000.0,
            spreadPct = 0.95,
            availableQuoteBalance = 500_000.0,
            usdtIdrRate = 16_000.0,
            activeOpenPositionsCount = 0,
            alreadyHoldingSymbol = false,
            lastClosedAtMs = 0L,
            nowMs = now,
            slippagePct = 0.08,
            config = defaultConfig,
            isSymbolListed = { true }
        )
        assertFalse(wideSpread.approved)

        val inCooldown = GeminiAutoTradeValidator.validateEntryDecision(
            payload = baseBuyPayload(pair = "ETHIDR", tpPct = 4.5, slPct = 2.0),
            exchange = "INDODAX",
            currentPrice = 45_000_000.0,
            spreadPct = 0.15,
            availableQuoteBalance = 500_000.0,
            usdtIdrRate = 16_000.0,
            activeOpenPositionsCount = 0,
            alreadyHoldingSymbol = false,
            lastClosedAtMs = now - 5 * 60_000L,
            nowMs = now,
            slippagePct = 0.08,
            config = defaultConfig,
            isSymbolListed = { true }
        )
        assertFalse(inCooldown.approved)
    }

    @Test
    fun `setujui BUY ketika semua guardrail Taker terpenuhi`() {
        val now = 1_750_000_000_000L
        val res = GeminiAutoTradeValidator.validateEntryDecision(
            payload = baseBuyPayload(pair = "SOLUSDT", confidence = 85, slPct = 1.8, tpPct = 5.0),
            exchange = "TOKOCRYPTO",
            currentPrice = 200.0,
            spreadPct = 0.12,
            availableQuoteBalance = 100.0,
            usdtIdrRate = 16_000.0,
            activeOpenPositionsCount = 0,
            alreadyHoldingSymbol = false,
            lastClosedAtMs = now - 30 * 60_000L,
            nowMs = now,
            slippagePct = 0.08,
            config = defaultConfig,
            isSymbolListed = { it == "SOLUSDT" }
        )
        assertTrue(res.approved)
        assertEquals("SOLUSDT", res.normalizedSymbol)
        assertEquals("USDT", res.quoteAsset)
        assertTrue(res.orderNotionalQuote >= 10.0 && res.orderNotionalQuote <= 13.0)
        assertTrue(res.orderQuantity > 0.05)
        assertTrue(res.netRr >= defaultConfig.minNetRr)
        assertTrue(res.stopLossPrice < 200.0 && res.takeProfitPrice > 200.0)
    }
}
