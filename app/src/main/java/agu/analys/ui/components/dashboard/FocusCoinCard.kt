package agu.analys.ui.components.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
    val high24h = tick?.high24h ?: 0.0
    val low24h = tick?.low24h ?: 0.0

    val (signalType, confidence, _) = remember(data) {
        evaluateSignalReal(data)
    }

    val timestampText = remember(tick?.timestamp) {
        val ts = tick?.timestamp ?: 0L
        if (ts <= 0L) "Baru saja" else formatTimeAgo(ts)
    }

    val isStrongSignal = signalType == FocusSignalType.BUY && confidence >= 60

    val cardBorder = if (isStrongSignal || data.isTopPicked) {
        BorderStroke(1.dp, TvCyan.copy(alpha = 0.45f))
    } else {
        BorderStroke(1.dp, TvBorder)
    }

    val changeColor = when {
        change24h > 0.0 -> TvGreen
        change24h < 0.0 -> TvRed
        else -> TvTextSecondary
    }

    val changeSign = when {
        change24h > 0.0 -> "▲"
        change24h < 0.0 -> "▼"
        else -> ""
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = TvCardBackground,
        border = cardBorder,
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("focus_card_${data.pair.symbol}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            // Baris 1: Avatar + Nama Pair | Harga + Change 24H + Favorit
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    AssetAvatar(baseAsset = data.pair.baseAsset, iconUrl = data.pair.iconUrl, size = 36.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${data.pair.baseAsset.uppercase()}/${data.pair.quoteAsset.uppercase()}",
                                color = TvTextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            if (isStrongSignal) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(TvCyan.copy(alpha = 0.14f))
                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                ) {
                                    Text(
                                        text = "BUY",
                                        color = TvCyan,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = data.pair.displayName.ifBlank { data.pair.baseAsset.uppercase() },
                            color = TvTextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = if (price > 0.0) PriceFormatter.formatPrice(price, quoteAsset = data.pair.quoteAsset) else "—",
                            color = TvTextPrimary,
                            style = MonoNumberStyle.copy(fontSize = 15.5.sp, fontWeight = FontWeight.Bold),
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(changeColor.copy(alpha = 0.12f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "$changeSign ${String.format(Locale.US, "%.2f", abs(change24h))}%",
                                color = changeColor,
                                style = MonoNumberStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                                maxLines = 1
                            )
                        }
                    }

                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            imageVector = if (data.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                            contentDescription = "Favorit ${data.pair.baseAsset}",
                            tint = if (data.isFavorite) TvAmber else TvTextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Baris 2: Strip Metrik Minimalis (High/Low 24H | Volume | Update)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(TvSurfaceVariant.copy(alpha = 0.45f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1.25f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("H ", color = TvTextMuted, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
                        Text(
                            text = if (high24h > 0.0) PriceFormatter.formatPrice(high24h, quoteAsset = data.pair.quoteAsset) else "—",
                            color = TvGreen,
                            style = MonoNumberStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("L ", color = TvTextMuted, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
                        Text(
                            text = if (low24h > 0.0) PriceFormatter.formatPrice(low24h, quoteAsset = data.pair.quoteAsset) else "—",
                            color = TvRed,
                            style = MonoNumberStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier.weight(0.95f)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Vol ", color = TvTextMuted, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
                        Text(
                            text = formatCardVolume(volume),
                            color = TvTextPrimary,
                            style = MonoNumberStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                            maxLines = 1
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End
                    ) {
                        Text(
                            text = timestampText,
                            color = TvTextMuted,
                            fontSize = 10.5.sp
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Outlined.Schedule,
                            contentDescription = null,
                            tint = TvTextMuted,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
            }
        }
    }
}

