package agu.analys.service

import java.util.concurrent.atomic.AtomicLong

/**
 * Gerbang jeda global untuk endpoint data pasar publik Indodax (`/api/`, `/tradingview/`).
 *
 * Saat Indodax membalas HTTP `429 Too Many Requests`, mengulang permintaan dalam loop
 * justru memperpanjang penolakan rate-limit. Gerbang ini menahan seluruh panggilan data
 * pasar publik selama jendela jeda (`Retry-After` atau bawaan 60 detik, maksimal 5 menit).
 *
 * Endpoint order/akun privat (`/tapi`, `/api/v2/`) memiliki pembatas lajunya sendiri di
 * `RealTradeCoordinator` dan tidak diblokir oleh [appliesTo].
 */
object IndodaxRateGate {

    /** Jeda bawaan bila respons 429 tidak menyertakan header `Retry-After`. */
    const val DEFAULT_COOLDOWN_MS = 60_000L

    /** Plafon jeda maksimal 5 menit agar aplikasi tidak terkunci terlalu lama. */
    const val MAX_COOLDOWN_MS = 5 * 60_000L

    private val blockedUntil = AtomicLong(0L)

    /** True untuk URL data pasar publik Indodax (`/api/` selain `/api/v2/`, serta `/tradingview/`). */
    fun appliesTo(url: String): Boolean {
        val lower = url.lowercase()
        if (!lower.contains("indodax.com")) return false
        if (lower.contains("/api/v2/") || lower.contains("/tapi")) return false
        return lower.contains("/api/") || lower.contains("/tradingview/")
    }

    /** Apakah endpoint data pasar Indodax sedang dalam masa jeda pada waktu [nowMs]. */
    fun shouldBlock(nowMs: Long = System.currentTimeMillis()): Boolean = nowMs < blockedUntil.get()

    /** Waktu berakhir jeda dalam epoch ms (`0` berarti tidak diblokir). */
    fun blockedUntilMs(): Long = blockedUntil.get()

    /** Sisa durasi jeda dalam detik (`0` bila sudah terbuka). */
    fun remainingCooldownSec(nowMs: Long = System.currentTimeMillis()): Long {
        val diff = blockedUntil.get() - nowMs
        return if (diff > 0L) ((diff + 999L) / 1000L) else 0L
    }

    /** Aktifkan jeda karena HTTP 429 tanpa memperpendek jeda yang sedang berjalan. */
    fun trip(retryAfterHeader: String?, nowMs: Long = System.currentTimeMillis()): Long {
        val cooldown = parseRetryAfterMs(retryAfterHeader, nowMs)
        val until = nowMs + cooldown
        var previous = blockedUntil.get()
        while (until > previous && !blockedUntil.compareAndSet(previous, until)) {
            previous = blockedUntil.get()
        }
        return maxOf(until, blockedUntil.get())
    }

    /** Buka gerbang segera (untuk unit test atau reset manual). */
    fun reset() {
        blockedUntil.set(0L)
    }

    fun parseRetryAfterMs(
        header: String?,
        nowMs: Long,
        defaultCooldownMs: Long = DEFAULT_COOLDOWN_MS
    ): Long = TokocryptoRateGate.parseRetryAfterMs(header, nowMs, defaultCooldownMs)
}
