package agu.analys.ui.components.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import agu.analys.model.AISignalState
import agu.analys.model.CoinBadge
import agu.analys.model.MarketTick
import agu.analys.model.TradingPair
import agu.analys.model.WorthCoinInfo
import agu.analys.ui.theme.*
import agu.analys.util.PriceFormatter
import java.util.Locale
import kotlin.math.abs

enum class FocusSignalType {
    BUY,
    HOLD,
    WATCH,
    SCANNING
}

data class FocusCoinCardData(
    val pair: TradingPair,
    val tick: MarketTick?,
    val worth: WorthCoinInfo?,
    val aiSignal: AISignalState?,
    val badges: List<CoinBadge>,
    val isFavorite: Boolean,
    val maxVolume: Double = 1.0,
    val isTopPicked: Boolean = false
)

/**
 * Header kolom tabel harga ala Binance / Bybit.
 */
@Composable
fun ExchangeTableHeader(
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(TvBackground)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Pair / Vol",
            color = TvTextMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1.25f)
        )
        Text(
            text = "Harga Terakhir",
            color = TvTextMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1.1f)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = "24j %",
            color = TvTextMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            modifier = Modifier.width(74.dp)
        )
    }
}

/**
 * Baris tabel harga bursa bersih tanpa kotak border (gaya Binance / Bybit).
 * Proporsional di layar HP 360dp+, 7–9 koin langsung terlihat di layar pertama.
 */
@Composable
fun FocusCoinCard(
    data: FocusCoinCardData,
    onToggleFavorite: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tick = data.tick
    val price = tick?.price ?: 0.0
    val change24h = tick?.change24h ?: 0.0
    val volume = tick?.volume24h ?: 0.0

    val (signalType, confidence, _) = remember(data) {
        evaluateSignalReal(data)
    }

    val isStrongSignal = signalType == FocusSignalType.BUY && confidence >= 60

    val changeColor = when {
        change24h > 0.0 -> TvGreen
        change24h < 0.0 -> TvRed
        else -> TvTextSecondary
    }
    val changePrefix = if (change24h > 0.0) "+" else if (change24h < 0.0) "-" else ""
    val badgeBg = when {
        change24h > 0.0 -> TvGreen
        change24h < 0.0 -> TvRed
        else -> TvSurfaceVariant
    }
    val badgeTextColor = if (change24h == 0.0) TvTextSecondary else Color.White

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(TvBackground)
            .clickable(onClick = onClick)
            .testTag("focus_card_${data.pair.symbol}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Kolom 1: Pair + Vol + tag BUY / bintang favorit
            Column(
                modifier = Modifier.weight(1.25f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = data.pair.baseAsset.uppercase(),
                        color = TvTextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Text(
                        text = "/${data.pair.quoteAsset.uppercase()}",
                        color = TvTextMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                    if (isStrongSignal) {
                        Spacer(modifier = Modifier.width(3.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(3.dp))
                                .background(TvAccent.copy(alpha = 0.16f))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "BUY",
                                color = TvAccent,
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (data.isFavorite) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = "Favorit ${data.pair.baseAsset}",
                            tint = TvAccent,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
                Text(
                    text = "Vol ${formatCardVolume(volume)}",
                    color = TvTextSecondary,
                    style = MonoNumberStyle.copy(fontSize = 11.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Kolom 2: Harga Terakhir + sub-range H/L ringkas (tabular rata kanan)
            Column(
                modifier = Modifier.weight(1.1f),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = if (price > 0.0) PriceFormatter.formatPrice(price, quoteAsset = data.pair.quoteAsset) else "—",
                    color = TvTextPrimary,
                    style = MonoNumberStyle.copy(fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if ((tick?.high24h ?: 0.0) > 0.0 && (tick?.low24h ?: 0.0) > 0.0) {
                        val h = PriceFormatter.formatPrice(tick!!.high24h, showSymbol = false, quoteAsset = data.pair.quoteAsset)
                        val l = PriceFormatter.formatPrice(tick.low24h, showSymbol = false, quoteAsset = data.pair.quoteAsset)
                        "$l–$h"
                    } else {
                        data.pair.displayName.ifBlank { data.pair.baseAsset.uppercase() }
                    },
                    color = TvTextMuted,
                    style = MonoNumberStyle.copy(fontSize = 10.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Kolom 3: Badge 24j % solid gaya Binance / Bybit
            Box(
                modifier = Modifier
                    .width(74.dp)
                    .height(32.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(badgeBg),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "$changePrefix${String.format(Locale.US, "%.2f", abs(change24h))}%",
                    color = badgeTextColor,
                    style = MonoNumberStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
            }
        }
        HorizontalDivider(
            color = TvBorder.copy(alpha = 0.45f),
            thickness = 0.5.dp,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
    }
}
