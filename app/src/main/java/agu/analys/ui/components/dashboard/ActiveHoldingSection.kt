package agu.analys.ui.components.dashboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import agu.analys.model.CandleBar
import agu.analys.model.CoinHoldingStatus
import agu.analys.model.MarketTick
import agu.analys.model.TradingPair
import agu.analys.trading.SpotPosition
import agu.analys.ui.theme.*
import agu.analys.util.PriceFormatter
import java.util.Locale
import kotlin.math.abs

data class ActiveHoldingItemData(
    val pair: TradingPair,
    val holding: CoinHoldingStatus,
    val position: SpotPosition?,
    val tick: MarketTick?,
    val candles1h: List<CandleBar> = emptyList()
)

/**
 * Section HOLDING AKTIF ringkas & modern di Dashboard:
 * - Header "● HOLDING AKTIF (N)" yang bisa di-collapse
 * - Kartu horizontal ringkas 2 baris (Avatar + Symbol + PnL% | Harga Live + TSL%)
 *   agar posisi yang dibeli tidak membuat bagian atas Dashboard terlalu tinggi.
 */
@Composable
fun ActiveHoldingSection(
    items: List<ActiveHoldingItemData>,
    onCoinClick: (TradingPair) -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return

    var isExpanded by remember { mutableStateOf(true) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(TvBackground)
            .padding(top = 2.dp, bottom = 6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { isExpanded = !isExpanded }
                    .padding(horizontal = 4.dp, vertical = 6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(TvAccent)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "HOLDING AKTIF (${items.size})",
                    color = TvTextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
            }

            IconButton(
                onClick = { isExpanded = !isExpanded }
            ) {
                Icon(
                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (isExpanded) "Sembunyikan Holding" else "Tampilkan Holding",
                    tint = TvTextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        AnimatedVisibility(
            visible = isExpanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(items, key = { "active_holding_${it.pair.symbol}" }) { item ->
                    ActiveHoldingCard(
                        item = item,
                        onClick = { onCoinClick(item.pair) }
                    )
                }
            }
        }
    }
}

/**
 * Kartu Tunggal Posisi Holding Ringkas (2 baris modern).
 */
@Composable
fun ActiveHoldingCard(
    item: ActiveHoldingItemData,
    onClick: () -> Unit
) {
    val currentPrice = item.tick?.price ?: 0.0
    val entryPrice = when {
        item.holding.entryPrice > 0.0 && item.position != null && item.position.entryPrice > 0.0 -> {
            if (item.pair.quoteAsset.equals("IDR", ignoreCase = true) && item.holding.entryPrice < 1.0 && item.position.entryPrice >= 1.0) item.position.entryPrice
            else item.holding.entryPrice
        }
        item.holding.entryPrice > 0.0 -> item.holding.entryPrice
        item.position != null && item.position.entryPrice > 0.0 -> item.position.entryPrice
        else -> 0.0
    }
    val change24h = item.tick?.change24h ?: 0.0
    val exchangeName = item.position?.exchange?.takeIf { it.isNotBlank() } ?: "TOKOCRYPTO"
    val pnlPct = if (entryPrice > 0.0 && currentPrice > 0.0) {
        val net = agu.analys.config.FeeSchedule.netProfitPctFor(
            entry = entryPrice,
            price = currentPrice,
            exchange = exchangeName,
            quoteAsset = item.pair.quoteAsset
        )
        if (net.isFinite() && abs(net) < 100000.0) net else change24h
    } else change24h

    val isProfit = pnlPct >= 0.0
    val accentColor = if (isProfit) TvGreen else TvRed
    val pnlSign = if (isProfit) "▲" else "▼"

    val pos = item.position
    val trailingPercent = when {
        pos != null && pos.isTrailingEnabled -> {
            if (pos.activeTrailingPercent > 0.0) pos.activeTrailingPercent else pos.trailingPercent
        }
        item.holding.isTrailingEnabled -> 3.0
        else -> 3.0
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = TvCardBackground,
        border = BorderStroke(0.8.dp, TvBorder),
        modifier = Modifier
            .widthIn(min = 160.dp, max = 188.dp)
            .wrapContentHeight()
            .clickable(onClick = onClick)
            .testTag("holding_card_${item.pair.symbol}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    AssetAvatar(baseAsset = item.pair.baseAsset, size = 24.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = item.pair.baseAsset.uppercase(),
                        color = TvTextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(accentColor.copy(alpha = 0.14f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "$pnlSign ${String.format(Locale.US, "%.2f", abs(pnlPct))}%",
                        color = accentColor,
                        style = MonoNumberStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (currentPrice > 0.0) PriceFormatter.formatPrice(currentPrice, quoteAsset = item.pair.quoteAsset) else "...",
                    color = TvTextPrimary,
                    style = MonoNumberStyle.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = "TSL ${String.format(Locale.US, "%.0f", trailingPercent)}%",
                    color = TvTextSecondary,
                    style = MonoNumberStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium),
                    maxLines = 1
                )
            }
        }
    }
}
