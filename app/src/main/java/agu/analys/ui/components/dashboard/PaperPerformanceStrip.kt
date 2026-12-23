package agu.analys.ui.components.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import agu.analys.trading.SimulationOrderSide
import agu.analys.trading.SimulationTradeHistoryItem
import agu.analys.ui.theme.*
import agu.analys.util.PriceFormatter
import java.util.Locale
import kotlin.math.abs

/**
 * Strip ringkas performa paper trade di Dashboard — hanya membaca angka riil dari
 * snapshot posisi paper aktif dan riwayat order simulasi terselesaikan.
 * Win-rate hanya dihitung bila sampel trade terselesaikan > 0.
 */
@Composable
fun PaperPerformanceStrip(
    activePaperCount: Int,
    simulationHistory: List<SimulationTradeHistoryItem>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val summary = remember(simulationHistory) {
        val closedSells = simulationHistory.filter {
            it.side == SimulationOrderSide.SELL && !it.isRealMirror && it.pnlIdr != null
        }
        val wins = closedSells.count { (it.pnlIdr ?: 0.0) > 0.0 }
        val losses = closedSells.count { (it.pnlIdr ?: 0.0) < 0.0 }
        val resolved = wins + losses
        val winRate = if (resolved > 0) (wins.toDouble() / resolved.toDouble()) * 100.0 else null

        val idrPnl = closedSells
            .filter { !PriceFormatter.isUsdtQuote(it.quoteAsset) }
            .sumOf { it.pnlIdr ?: 0.0 }
        val usdtPnl = closedSells
            .filter { PriceFormatter.isUsdtQuote(it.quoteAsset) }
            .sumOf { it.pnlIdr ?: 0.0 }

        PaperSummaryMetrics(
            resolved = resolved,
            wins = wins,
            losses = losses,
            winRatePct = winRate,
            realizedIdr = idrPnl,
            realizedUsdt = usdtPnl,
            hasIdrTrades = closedSells.any { !PriceFormatter.isUsdtQuote(it.quoteAsset) },
            hasUsdtTrades = closedSells.any { PriceFormatter.isUsdtQuote(it.quoteAsset) }
        )
    }

    val pnlDisplay = when {
        summary.hasIdrTrades -> {
            val sign = if (summary.realizedIdr > 0) "+" else if (summary.realizedIdr < 0) "-" else ""
            "$sign${PriceFormatter.formatPrice(abs(summary.realizedIdr), quoteAsset = "IDR")}"
        }
        summary.hasUsdtTrades -> {
            val sign = if (summary.realizedUsdt > 0) "+" else if (summary.realizedUsdt < 0) "-" else ""
            "$sign${PriceFormatter.formatPrice(abs(summary.realizedUsdt), quoteAsset = "USDT")}"
        }
        else -> "Belum ada close"
    }

    val pnlColor = when {
        summary.hasIdrTrades -> when {
            summary.realizedIdr > 0.0 -> TvGreen
            summary.realizedIdr < 0.0 -> TvRed
            else -> TvTextSecondary
        }
        summary.hasUsdtTrades -> when {
            summary.realizedUsdt > 0.0 -> TvGreen
            summary.realizedUsdt < 0.0 -> TvRed
            else -> TvTextSecondary
        }
        else -> TvTextMuted
    }

    val wlText = if (summary.resolved > 0) {
        "${summary.wins}W/${summary.losses}L · ${String.format(Locale.US, "%.0f", summary.winRatePct ?: 0.0)}%"
    } else {
        "0/0 · —"
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = TvCardBackground,
        border = BorderStroke(0.8.dp, TvBorder),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clickable(onClick = onClick)
            .testTag("paper_performance_strip")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (activePaperCount > 0) TvGreen else TvAccent)
                )
                Text(
                    text = "PAPER",
                    color = TvTextPrimary,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
                Text(
                    text = "$activePaperCount aktif · $wlText",
                    color = TvTextSecondary,
                    style = MonoNumberStyle.copy(fontSize = 11.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = pnlDisplay,
                    color = pnlColor,
                    style = MonoNumberStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                    maxLines = 1
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Buka Portofolio Paper",
                    tint = TvTextMuted,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

private data class PaperSummaryMetrics(
    val resolved: Int,
    val wins: Int,
    val losses: Int,
    val winRatePct: Double?,
    val realizedIdr: Double,
    val realizedUsdt: Double,
    val hasIdrTrades: Boolean,
    val hasUsdtTrades: Boolean
)
