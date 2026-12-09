package agu.analys.viewmodel

import agu.analys.ai.GeminiAutoTradeValidator
import agu.analys.config.FeeSchedule
import agu.analys.config.MarketDataSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifikasi aturan tarif Taker vs Maker pada Tokocrypto USDT, Tokocrypto IDR, dan Indodax IDR,
 * serta akurasi round-trip friction & net profit Taker untuk auto-trading.
 */
class FeeSweepAndTakerMathTest {

    @Test
    fun `tokocrypto usdt memiliki maker sama dengan taker sedangkan idr dan indodax berbeda`() {
        val tokoUsdt = FeeSchedule.configFor("TOKOCRYPTO", "USDT")
        assertEquals(tokoUsdt.buyMakerPct, tokoUsdt.buyTakerPct, 1e-6)
        assertEquals(tokoUsdt.sellMakerPct, tokoUsdt.sellTakerPct, 1e-6)
        assertEquals(0.4044, tokoUsdt.buyTakerPct, 1e-4)

        val tokoIdr = FeeSchedule.configFor("TOKOCRYPTO", "IDR")
        assertTrue(tokoIdr.buyTakerPct > tokoIdr.buyMakerPct)
        assertTrue(tokoIdr.sellTakerPct > tokoIdr.sellMakerPct)

        val indodaxIdr = FeeSchedule.configFor("INDODAX", "IDR")
        assertTrue(indodaxIdr.buyTakerPct > indodaxIdr.buyMakerPct)
        assertTrue(indodaxIdr.sellTakerPct > indodaxIdr.sellMakerPct)
    }

    @Test
    fun `taker round trip friction konsisten dengan market data source dan netProfitPctFor`() {
        val slip = 0.08
        val rtTokoUsdt = GeminiAutoTradeValidator.takerRoundTripPct("TOKOCRYPTO", "USDT", slip)
        val expectedTokoUsdt = FeeSchedule.roundTripPctMultiplicative("TOKOCRYPTO", "USDT", useMaker = false, slippagePct = slip)
        assertEquals(expectedTokoUsdt, rtTokoUsdt, 1e-6)
        assertTrue(rtTokoUsdt > 0.90)

        val rtIndodax = GeminiAutoTradeValidator.takerRoundTripPct("INDODAX", "IDR", slip)
        val expectedIndodax = FeeSchedule.roundTripPctMultiplicative("INDODAX", "IDR", useMaker = false, slippagePct = slip)
        assertEquals(expectedIndodax, rtIndodax, 1e-6)
        assertTrue(rtIndodax < rtTokoUsdt)

        val defToko = MarketDataSource.TOKOCRYPTO.defaultFeeConfig
        val defIndodax = MarketDataSource.INDODAX.defaultFeeConfig
        assertEquals(FeeSchedule.TOKOCRYPTO_USDT_BUY_TAKER * 100.0, defToko.buyTakerPct, 1e-4)
        assertEquals(FeeSchedule.INDODAX_IDR_BUY_TAKER * 100.0, defIndodax.buyTakerPct, 1e-4)
    }
}
