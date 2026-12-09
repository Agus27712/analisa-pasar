package agu.analys.service

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Uji gerbang jeda 429 untuk endpoint publik Indodax (/api/, /tradingview/).
 * Pastikan endpoint order privat (/tapi, /api/v2/) tidak diblokir gerbang publik.
 */
class IndodaxRateGateTest {

    private val t0 = 1_750_000_000_000L

    @After
    fun bersihkan() {
        IndodaxRateGate.reset()
    }

    @Test
    fun `appliesTo hanya menyasar endpoint pasar publik indodax`() {
        assertTrue(IndodaxRateGate.appliesTo("https://indodax.com/api/summaries"))
        assertTrue(IndodaxRateGate.appliesTo("https://indodax.com/api/depth/btcidr"))
        assertTrue(IndodaxRateGate.appliesTo("https://indodax.com/tradingview/history_v2"))
        assertFalse(IndodaxRateGate.appliesTo("https://indodax.com/tapi"))
        assertFalse(IndodaxRateGate.appliesTo("https://indodax.com/api/v2/order/create"))
        assertFalse(IndodaxRateGate.appliesTo("https://www.tokocrypto.site/api/v3/ticker/24hr"))
    }

    @Test
    fun `trip dan cooldown bekerja serta tidak diperpendek`() {
        assertFalse(IndodaxRateGate.shouldBlock(t0))

        val until1 = IndodaxRateGate.trip("90", t0)
        assertEquals(t0 + 90_000L, until1)
        assertTrue(IndodaxRateGate.shouldBlock(t0))
        assertTrue(IndodaxRateGate.shouldBlock(t0 + 89_999L))
        assertFalse(IndodaxRateGate.shouldBlock(t0 + 90_000L))
        assertEquals(45L, IndodaxRateGate.remainingCooldownSec(t0 + 45_000L))

        val until2 = IndodaxRateGate.trip("10", t0 + 1_000L)
        assertEquals(t0 + 90_000L, until2)
    }

    @Test
    fun `plafon cooldown dibatasi MAX_COOLDOWN_MS`() {
        val until = IndodaxRateGate.trip("999999", t0)
        assertEquals(t0 + IndodaxRateGate.MAX_COOLDOWN_MS, until)
    }
}
