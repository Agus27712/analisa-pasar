package agu.analys.ui.components.detail

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CropRotate
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import agu.analys.model.*
import agu.analys.ui.components.SimpleComposeChart
import agu.analys.ui.theme.*

@Composable
fun DetailChartSection(
    candles: List<CandleBar>,
    tick: MarketTick?,
    signal: AISignalState,
    pair: TradingPair,
    selectedTimeframe: Timeframe,
    onOpenLandscapeChart: () -> Unit,
    modifier: Modifier = Modifier
) {
    var chartVisible by remember { mutableStateOf(true) }
    var showVolume by remember { mutableStateOf(true) }
    var showEma by remember { mutableStateOf(false) }
    var showBb by remember { mutableStateOf(false) }
    var showStochRsi by remember { mutableStateOf(false) }

    Column(modifier = modifier) {
        AnimatedVisibility(
            visible = chartVisible,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = TvSurface),
                border = BorderStroke(1.dp, TvBorder)
            ) {
                Column(Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "CANDLESTICK · ${selectedTimeframe.label.uppercase()}",
                            color = TvCyan,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            val chipColors = FilterChipDefaults.filterChipColors(
                                containerColor = Color.Transparent,
                                labelColor = TvTextSecondary,
                                selectedContainerColor = TvCyan.copy(alpha = 0.16f),
                                selectedLabelColor = TvCyan
                            )
                            val chipBorder = FilterChipDefaults.filterChipBorder(
                                borderColor = TvBorder,
                                enabled = true,
                                selected = false
                            )
                            FilterChip(
                                selected = showBb,
                                onClick = { showBb = !showBb },
                                label = { Text("BB", fontSize = 9.5.sp, fontWeight = FontWeight.Bold) },
                                colors = chipColors,
                                border = chipBorder,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.minimumInteractiveComponentSize().height(26.dp)
                            )
                            FilterChip(
                                selected = showStochRsi,
                                onClick = { showStochRsi = !showStochRsi },
                                label = { Text("Stoch", fontSize = 9.5.sp, fontWeight = FontWeight.Bold) },
                                colors = chipColors,
                                border = chipBorder,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.minimumInteractiveComponentSize().height(26.dp)
                            )
                            FilterChip(
                                selected = showEma,
                                onClick = { showEma = !showEma },
                                label = { Text("EMA", fontSize = 9.5.sp, fontWeight = FontWeight.Bold) },
                                colors = chipColors,
                                border = chipBorder,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.minimumInteractiveComponentSize().height(26.dp)
                            )
                            FilterChip(
                                selected = showVolume,
                                onClick = { showVolume = !showVolume },
                                label = { Text("Vol", fontSize = 9.5.sp, fontWeight = FontWeight.Bold) },
                                colors = chipColors,
                                border = chipBorder,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.minimumInteractiveComponentSize().height(26.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    SimpleComposeChart(
                        prices = emptyList(),
                        candles = candles,
                        currentPrice = tick?.price ?: 0.0,
                        isPositiveTrend = (tick?.change24h ?: 0.0) >= 0,
                        showVolume = showVolume,
                        showEma = showEma,
                        showBb = showBb,
                        showStochRsi = showStochRsi,
                        entryPrice = signal.entryPrice,
                        targetPrice1 = signal.targetPrice1,
                        targetPrice2 = signal.targetPrice2,
                        stopLoss = signal.stopLoss,
                        quoteAsset = pair.quoteAsset,
                        modifier = Modifier.fillMaxWidth().height(232.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { chartVisible = !chartVisible },
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().height(38.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = TvTextSecondary),
                border = BorderStroke(1.dp, TvBorder),
                contentPadding = PaddingValues(horizontal = 10.dp)
            ) {
                Icon(Icons.Default.ShowChart, null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                Text(if (chartVisible) "Sembunyikan Grafik" else "Tampilkan Grafik", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                onClick = onOpenLandscapeChart,
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().height(38.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = TvCyan),
                border = BorderStroke(1.dp, TvCyan.copy(alpha = 0.35f)),
                contentPadding = PaddingValues(horizontal = 10.dp)
            ) {
                Icon(Icons.Default.CropRotate, null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                Text("Layar Penuh", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        Spacer(Modifier.height(10.dp))

        CandleCountdownWidget(
            timeframe = selectedTimeframe,
            candles = candles,
            tick = tick
        )
    }
}

