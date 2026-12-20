package agu.analys.ui.components.dashboard

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import agu.analys.config.MarketDataSource
import agu.analys.ui.theme.*

/**
 * Header Dashboard gaya bursa modern (Binance / Bybit):
 * - Kiri: Ikon bursa ringkas + nama bursa + status live inline
 * - Kanan: Ikon AI Screener, ikon Auto-Pilot (dengan dot status), Refresh, dan menu lainnya
 */
@Composable
fun DashboardModernHeader(
    marketDataSource: MarketDataSource = MarketDataSource.TOKOCRYPTO,
    isConnected: Boolean,
    isRefreshing: Boolean = false,
    isAutoPilotEnabled: Boolean = false,
    hasAutoPilotBlocker: Boolean = false,
    onRefresh: () -> Unit = {},
    onOpenAiScreener: () -> Unit = {},
    onOpenAutoPilot: () -> Unit = {},
    onOpenLogcat: () -> Unit,
    onOpenSignalLogs: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val statusColor = if (isConnected) TvGreen else TvRed
    val statusText = if (isConnected) "Live" else "Offline"
    val autoPilotDotColor = when {
        hasAutoPilotBlocker -> TvRed
        isAutoPilotEnabled -> TvGreen
        else -> null
    }

    var menuExpanded by remember { mutableStateOf(false) }

    val infiniteTransition = rememberInfiniteTransition(label = "header_refresh_spin")
    val spinningRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(850, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "header_spin_angle"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(TvBackground)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(TvAccent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.ElectricBolt,
                        contentDescription = null,
                        tint = TvAccent,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = marketDataSource.label,
                        color = TvTextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        Text(
                            text = if (marketDataSource == MarketDataSource.TOKOCRYPTO) "$statusText · Spot" else "$statusText · IDR",
                            color = TvTextSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onOpenAiScreener,
                    modifier = Modifier.testTag("floating_ai_screener_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = "AI Screener",
                        tint = TvAccent,
                        modifier = Modifier.size(20.dp)
                    )
                }

                IconButton(
                    onClick = onOpenAutoPilot,
                    modifier = Modifier.testTag("btn_header_autopilot")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.SmartToy,
                            contentDescription = "Gemini Auto-Pilot",
                            tint = if (isAutoPilotEnabled) TvAccent else TvTextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                        if (autoPilotDotColor != null) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 3.dp, y = (-2).dp)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(autoPilotDotColor)
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onRefresh,
                    enabled = !isRefreshing,
                    modifier = Modifier.testTag("btn_header_refresh")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Refresh Data Pasar",
                        tint = if (isRefreshing) TvAccent else TvTextSecondary,
                        modifier = Modifier
                            .size(20.dp)
                            .graphicsLayer(rotationZ = if (isRefreshing) spinningRotation else 0f)
                    )
                }

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.testTag("btn_header_more")
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "Menu Lainnya",
                            tint = TvTextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = TvSurfaceVariant
                    ) {
                        DropdownMenuItem(
                            text = { Text("Log & Evaluasi Sinyal", color = TvTextPrimary, fontSize = 13.sp) },
                            leadingIcon = {
                                Icon(Icons.Default.Assessment, contentDescription = null, tint = TvAccent, modifier = Modifier.size(18.dp))
                            },
                            onClick = {
                                menuExpanded = false
                                onOpenSignalLogs()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Diagnostik Logcat", color = TvTextPrimary, fontSize = 13.sp) },
                            leadingIcon = {
                                Icon(Icons.Default.Terminal, contentDescription = null, tint = TvGreen, modifier = Modifier.size(18.dp))
                            },
                            onClick = {
                                menuExpanded = false
                                onOpenLogcat()
                            }
                        )
                    }
                }
            }
        }
    }
}
