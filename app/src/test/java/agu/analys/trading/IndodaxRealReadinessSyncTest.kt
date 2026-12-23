package agu.analys.trading

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Penjaga sinkronisasi isolasi bursa, fee beli aktual simulasi, dan alur jual otomatis.
 */
class IndodaxRealReadinessSyncTest {

    private fun readSource(relativePath: String): String {
        val base = File(System.getProperty("user.dir"))
        val candidates = listOf(File(base, relativePath), File(base, "app/$relativePath"))
        val file = candidates.firstOrNull { it.exists() }
            ?: error("$relativePath tidak ditemukan dari user.dir=${base.absolutePath}")
        return file.readText()
    }

    @Test
    fun `market buy mencatat tarif fee aktual dan market sell memakainya alih-alih fallback`() {
        val initial = SimulationWallet(idrBalance = 1_000_000.0)
        val buyRes = SimulationOrderEngine.executeMarketBuy(
            wallet = initial,
            symbol = "BTCIDR",
            baseKey = "BTC",
            quote = "IDR",
            execPrice = 100_000.0,
            quantity = 1.0,
            feeRate = 0.0011 // maker rate disimulasikan tersimpan pada posisi
        ).getOrThrow()

        assertEquals(0.0011, buyRes.updatedWallet.coinBuyFeeRates["BTC"] ?: -1.0, 1e-9)

        // Caller sengaja mengirim fallback buyFeeRate berbeda (taker 0,21%)
        val sellRes = SimulationOrderEngine.executeMarketSell(
            wallet = buyRes.updatedWallet,
            symbol = "BTCIDR",
            baseKey = "BTC",
            quote = "IDR",
            execPrice = 100_000.0,
            quantity = 1.0,
            feeRate = 0.0042,
            buyFeeRate = 0.0021
        ).getOrThrow()

        val expectedCost = 100_000.0 * (1.0 + 0.0011)
        val expectedPnl = 100_000.0 - expectedCost - (100_000.0 * 0.0042)
        assertEquals(expectedPnl, sellRes.historyItem.pnlIdr ?: Double.NaN, 1e-4)
        assertNull(sellRes.updatedWallet.coinBuyFeeRates["BTC"])
    }

    @Test
    fun `dca market buy menghitung rata-rata tertimbang coinBuyFeeRates`() {
        val w0 = SimulationWallet(idrBalance = 1_000_000.0)
        val w1 = SimulationOrderEngine.executeMarketBuy(
            wallet = w0,
            symbol = "BTCIDR",
            baseKey = "BTC",
            quote = "IDR",
            execPrice = 100_000.0,
            quantity = 1.0,
            feeRate = 0.0011
        ).getOrThrow().updatedWallet

        val w2 = SimulationOrderEngine.executeMarketBuy(
            wallet = w1,
            symbol = "BTCIDR",
            baseKey = "BTC",
            quote = "IDR",
            execPrice = 100_000.0,
            quantity = 1.0,
            feeRate = 0.0021
        ).getOrThrow().updatedWallet

        assertEquals(0.0016, w2.coinBuyFeeRates["BTC"] ?: -1.0, 1e-9)
    }

    @Test
    fun `json wallet menjaga coinBuyFeeRates dan aman untuk data lama`() {
        val wallet = SimulationWallet(
            idrBalance = 500_000.0,
            coinBalances = mapOf("BTC" to 0.5),
            avgBuyPrices = mapOf("BTC" to 1_000_000.0),
            coinQuoteAssets = mapOf("BTC" to "IDR"),
            coinBuyFeeRates = mapOf("BTC" to 0.0011)
        )
        val restored = SimulationTradeJson.walletFromJson(SimulationTradeJson.walletToJson(wallet).toString())
        assertEquals(0.0011, restored.coinBuyFeeRates["BTC"] ?: -1.0, 1e-9)

        val legacy = SimulationTradeJson.walletFromJson("""{"idrBalance":250000,"coinBalances":{"BTC":1.0}}""")
        assertTrue(legacy.coinBuyFeeRates.isEmpty())
    }

    @Test
    fun `PaperAutoTradeCoordinator tidak memanggil feeConfigFor tanpa bursa eksplisit`() {
        val code = readSource("src/main/java/agu/analys/viewmodel/PaperAutoTradeCoordinator.kt")
        assertFalse(
            "Ditemukan prefs.feeConfigFor(pair.symbol) tanpa parameter exchange eksplisit",
            code.contains("prefs.feeConfigFor(pair.symbol)")
        )
    }

    @Test
    fun `fallback legacy simulasi dan posisi dibatasi hanya untuk TOKOCRYPTO`() {
        val simCode = readSource("src/main/java/agu/analys/trading/SimulationTradeStore.kt")
        assertTrue(simCode.contains("isLegacyFallbackExchange(exchange)"))

        val posCode = readSource("src/main/java/agu/analys/trading/SpotPositionStore.kt")
        assertTrue(posCode.contains("isToko && prefs.contains(\"\${legacyKey}_state\")"))
    }

    @Test
    fun `executeAutoSellOrder simulasi meneruskan exchange eksplisit`() {
        val alertsCode = readSource("src/main/java/agu/analys/viewmodel/TradingViewModelAlerts.kt")
        assertTrue(alertsCode.contains("simCoordinator.getWallet(exchange)"))
        assertTrue(alertsCode.contains("positionCoordinator.setOwnership(symbol, false, price, isReal = false, exchange = exchange)"))
        assertTrue(alertsCode.contains("positionCoordinator.refreshPosition(symbol, exchange = exchange)"))
    }
}
