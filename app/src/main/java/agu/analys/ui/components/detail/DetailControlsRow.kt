package agu.analys.ui.components.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import agu.analys.model.PriceAlert
import agu.analys.model.Timeframe
import agu.analys.ui.theme.*

@Composable
fun DetailControlsRow(
    selectedTimeframe: Timeframe,
    onSelectTimeframe: (Timeframe) -> Unit,
    priceAlerts: List<PriceAlert>,
    isFavorite: Boolean,
    onOpenAlerts: () -> Unit,
    onOpenPortfolio: () -> Unit,
    onOpenAiAssistant: () -> Unit,
    onOpenSimulation: () -> Unit,
    onOpenLearning: () -> Unit,
    onOpenSignalLogs: () -> Unit = {},
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Timeframe Chips (Grup Kiri) - STATIS tanpa scroll agar mudah di-tap cepat
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(Timeframe.M1, Timeframe.M15, Timeframe.H1, Timeframe.H4, Timeframe.D1).forEach { tf ->
                val isSelected = selectedTimeframe == tf
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (isSelected) TvCyan.copy(alpha = 0.14f) else TvSurface)
                        .border(1.dp, if (isSelected) TvCyan.copy(alpha = 0.6f) else TvBorder, RoundedCornerShape(9.dp))
                        .clickable { onSelectTimeframe(tf) }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tf.label.uppercase(),
                        color = if (isSelected) TvCyan else TvTextSecondary,
                        style = MonoNumberStyle.copy(
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    )
                }
            }
        }
        
        Spacer(Modifier.weight(1f))

        // Quick Action Icons (Grup Kanan) - SCROLLABLE & RAPI (Tersembunyi via scroll di sebelah kanan)
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .widthIn(max = 140.dp) // Membatasi lebar agar pas menampilkan 4 item terpenting, sisanya tersembunyi lewat scroll
                .horizontalScroll(androidx.compose.foundation.rememberScrollState())
        ) {
            val activeAlertCount = priceAlerts.count { it.isEnabled && !it.isTriggered }

            // 1. Portofolio Shortcut Icon Button
            DetailQuickActionButton(
                icon = Icons.Default.AccountBalanceWallet,
                tint = TvGreen,
                bgColor = TvGreen.copy(alpha = 0.12f),
                borderColor = TvGreen.copy(alpha = 0.4f),
                contentDescription = "Portofolio",
                onClick = onOpenPortfolio
            )

            // 2. Alert Icon Button (Notif)
            DetailQuickActionButton(
                icon = if (activeAlertCount > 0) Icons.Default.Notifications else Icons.Default.NotificationsNone,
                tint = if (activeAlertCount > 0) TvBlue else TvTextSecondary,
                bgColor = if (activeAlertCount > 0) TvBlue.copy(alpha = 0.15f) else TvSurface,
                borderColor = if (activeAlertCount > 0) TvBlue.copy(alpha = 0.5f) else TvBorder,
                contentDescription = "Alert",
                onClick = onOpenAlerts
            )

            // 3. AI Assistant Icon Button (Analisa AI)
            DetailQuickActionButton(
                icon = Icons.Default.AutoAwesome,
                tint = TvBlue,
                bgColor = TvBlue.copy(alpha = 0.12f),
                borderColor = TvBlue.copy(alpha = 0.4f),
                contentDescription = "AI Analisa",
                onClick = onOpenAiAssistant
            )

            // 4. Favorit Icon Button (Bookmark)
            DetailQuickActionButton(
                icon = if (isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                tint = if (isFavorite) TvAmber else TvTextSecondary,
                bgColor = if (isFavorite) TvAmber.copy(alpha = 0.12f) else TvSurface,
                borderColor = if (isFavorite) TvAmber.copy(alpha = 0.4f) else TvBorder,
                contentDescription = "Favorit",
                onClick = onToggleFavorite
            )

            // 5. Simulasi Icon Button (Hidden by scroll)
            DetailQuickActionButton(
                icon = Icons.AutoMirrored.Filled.CompareArrows,
                tint = TvGreen,
                bgColor = TvGreen.copy(alpha = 0.12f),
                borderColor = TvGreen.copy(alpha = 0.4f),
                contentDescription = "Simulasi",
                onClick = onOpenSimulation
            )

            // 6. Belajar / Edukasi Icon Button (Hidden by scroll)
            DetailQuickActionButton(
                icon = Icons.Default.MenuBook,
                tint = TvBlue,
                bgColor = TvBlue.copy(alpha = 0.12f),
                borderColor = TvBlue.copy(alpha = 0.4f),
                contentDescription = "Belajar",
                onClick = onOpenLearning
            )

            // 7. Signal Logs & Evaluasi Reliabilitas (Room DB)
            DetailQuickActionButton(
                icon = Icons.Default.Assessment,
                tint = TvCyan,
                bgColor = TvCyan.copy(alpha = 0.12f),
                borderColor = TvCyan.copy(alpha = 0.4f),
                contentDescription = "Log & Evaluasi Sinyal",
                onClick = onOpenSignalLogs
            )
        }
    }
}

@Composable
fun DetailQuickActionButton(
    icon: ImageVector,
    tint: Color,
    bgColor: Color,
    borderColor: Color,
    contentDescription: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(34.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        shape = RoundedCornerShape(9.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
