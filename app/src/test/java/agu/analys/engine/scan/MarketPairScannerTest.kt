package agu.analys.engine.scan

import agu.analys.model.MarketTick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarketPairScannerTest {

    @Test
    fun `normalizeSymbol menolak kuotasi asing dan mempertahankan pair valid`() {
        assertEquals("BTCUSDT", EngineAnalysisMapper.normalizeSymbol("btc/usdt"))
        assertEquals("ETHIDR", EngineAnalysisMapper.normalizeSymbol("eth_idr"))
        assertNull(EngineAnalysisMapper.normalizeSymbol("BTCBUSD"))
        assertNull(EngineAnalysisMapper.normalizeSymbol(""))
    }

    @Test
    fun `scoreAllPairs menyaring stablecoin dan menjaga isolasi IDR Indodax`() {
        val ticks = listOf(
            MarketTick(symbol = "USDCUSDT", price = 1.0, high24h = 1.01, low24h = 0.99, volume24h = 5_000_000.0, change24h = 0.01),
            MarketTick(symbol = "BTCUSDT", price = 65_000.0, high24h = 66_000.0, low24h = 63_000.0, volume24h = 2_000_000.0, change24h = 4.5),
            MarketTick(symbol = "ETHIDR", price = 42_000_000.0, high24h = 43_000_000.0, low24h = 40_000_000.0, volume24h = 5_000_000_000.0, change24h = 3.2)
        )

        val indodax = MarketPairScanner.scoreAllPairs("INDODAX", ticks, usdtIdrRate = 16_000.0)
        assertEquals(listOf("ETHIDR"), indodax.map { it.symbol })

        val toko = MarketPairScanner.scoreAllPairs("TOKOCRYPTO", ticks, usdtIdrRate = 16_000.0)
        assertFalse(toko.any { it.symbol == "USDCUSDT" })
        assertTrue(toko.any { it.symbol == "BTCUSDT" })
        assertTrue(toko.any { it.symbol == "ETHIDR" })
    }

    @Test
    fun `overallBias menghitung konfluensi tanpa menganggap null sebagai netral`() {
        assertEquals("BULLISH_CONFLUENCE", EngineAnalysisMapper.overallBias(listOf("BUY", "BUY", "HOLD")))
        assertEquals("LEAN_BULLISH", EngineAnalysisMapper.overallBias(listOf("BUY", "HOLD")))
        assertEquals("BEARISH_CONFLUENCE", EngineAnalysisMapper.overallBias(listOf("SELL", "SELL")))
        assertEquals("NEUTRAL_MIXED", EngineAnalysisMapper.overallBias(listOf("BUY", "SELL")))
    }
}
