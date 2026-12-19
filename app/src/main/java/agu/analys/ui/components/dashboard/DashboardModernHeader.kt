package agu.analys.ui.components.dashboard

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import agu.analys.config.MarketDataSource
import agu.analys.ui.theme.*

/**
 * Header Dashboard Dark Minimalis:
 * - Kiri: Ikon squircle + Identitas Bursa aktif (Tokocrypto SSOT / Indodax)
 * - Kanan: Pil status Live/Offline + tombol Refresh, Log Sinyal, dan Diagnostik Log
 */
@Composable
fun DashboardModernHeader(
    marketDataSource: MarketDataSource = MarketDataSource.TOKOCRYPTO,
    isConnected: Boolean,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    onOpenLogcat: () -> Unit,
    onOpenSignalLogs: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val statusColor = if (isConnected) TvGreen else TvRed
    val statusText = if (isConnected) "Live" else "Offline"
    val exchangeAccent = if (marketDataSource == MarketDataSource.TOKOCRYPTO) TvCyan else TvBlue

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

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(TvBackground)
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(exchangeAccent.copy(alpha = 0.12f))
                    .border(1.dp, exchangeAccent.copy(alpha = 0.30f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.ElectricBolt,
                    contentDescription = null,
                    tint = exchangeAccent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = marketDataSource.label,
                    color = TvTextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.2).sp
                )
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = if (marketDataSource == MarketDataSource.TOKOCRYPTO) "Pasar Spot · IDR / USDT" else "Pasar Spot · IDR",
                    color = TvTextSecondary,
                    fontSize = 11.sp
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(statusColor.copy(alpha = 0.10f))
                    .border(1.dp, statusColor.copy(alpha = 0.28f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = statusText,
                    color = statusColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            IconButton(
                onClick = onRefresh,
                enabled = !isRefreshing,
                modifier = Modifier.testTag("btn_header_refresh")
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Refresh Data Pasar",
                    tint = if (isRefreshing) TvCyan else TvTextPrimary,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer(rotationZ = if (isRefreshing) spinningRotation else 0f)
                )
            }

            IconButton(
                onClick = onOpenSignalLogs,
                modifier = Modifier.testTag("btn_header_signal_logs")
            ) {
                Icon(
                    imageVector = Icons.Default.Assessment,
                    contentDescription = "Buka Log & Evaluasi Sinyal Room DB",
                    tint = TvCyan,
                    modifier = Modifier.size(19.dp)
                )
            }

            IconButton(
                onClick = onOpenLogcat,
                modifier = Modifier.testTag("btn_header_logcat")
            ) {
                Icon(
                    imageVector = Icons.Default.Terminal,
                    contentDescription = "Buka Diagnostik Log",
                    tint = TvTextSecondary,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

