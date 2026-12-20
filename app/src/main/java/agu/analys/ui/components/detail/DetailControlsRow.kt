package agu.analys.ui.components.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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

/**
 * Baris tunggal kompak TF & shortcut (kembali ke susunan awal sebelum refaktorisasi).
 * Tanpa inflation lebar minimumInteractiveComponentSize agar tidak saling bertabrakan di layar HP.
 */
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
        // Grup Kiri: Timeframe ringkas statis 1 baris
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(Timeframe.M1, Timeframe.M15, Timeframe.H1, Timeframe.H4, Timeframe.D1).forEach { tf ->
                val isSelected = selectedTimeframe == tf
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isSelected) TvAccent.copy(alpha = 0.16f) else Color.Transparent)
                        .border(
                            width = 0.8.dp,
                            color = if (isSelected) TvAccent.copy(alpha = 0.65f) else Color.Transparent,
                            shape = RoundedCornerShape(6.dp)
                        )
                        .clickable { onSelectTimeframe(tf) }
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tf.label.uppercase(),
                        color = if (isSelected) TvAccent else TvTextSecondary,
                        style = MonoNumberStyle.copy(
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(Modifier.width(6.dp))

        // Grup Kanan: Shortcut ikon ringkas scrollable dalam 1 baris
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .widthIn(max = 152.dp)
                .horizontalScroll(rememberScrollState())
        ) {
            val activeAlertCount = priceAlerts.count { it.isEnabled && !it.isTriggered }

            DetailQuickActionButton(
                icon = Icons.Default.AccountBalanceWallet,
                tint = TvGreen,
                bgColor = TvGreen.copy(alpha = 0.10f),
                borderColor = TvGreen.copy(alpha = 0.30f),
                contentDescription = "Portofolio",
                onClick = onOpenPortfolio
            )

            DetailQuickActionButton(
                icon = if (activeAlertCount > 0) Icons.Default.Notifications else Icons.Default.NotificationsNone,
                tint = if (activeAlertCount > 0) TvAccent else TvTextSecondary,
                bgColor = if (activeAlertCount > 0) TvAccent.copy(alpha = 0.12f) else TvSurface,
                borderColor = if (activeAlertCount > 0) TvAccent.copy(alpha = 0.40f) else TvBorder,
                contentDescription = "Alert",
                onClick = onOpenAlerts
            )

            DetailQuickActionButton(
                icon = Icons.Default.AutoAwesome,
                tint = TvAccent,
                bgColor = TvAccent.copy(alpha = 0.10f),
                borderColor = TvAccent.copy(alpha = 0.30f),
                contentDescription = "AI Analisa",
                onClick = onOpenAiAssistant
            )

            DetailQuickActionButton(
                icon = if (isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                tint = if (isFavorite) TvAmber else TvTextSecondary,
                bgColor = if (isFavorite) TvAmber.copy(alpha = 0.12f) else TvSurface,
                borderColor = if (isFavorite) TvAmber.copy(alpha = 0.35f) else TvBorder,
                contentDescription = "Favorit",
                onClick = onToggleFavorite
            )

            DetailQuickActionButton(
                icon = Icons.AutoMirrored.Filled.CompareArrows,
                tint = TvGreen,
                bgColor = TvGreen.copy(alpha = 0.10f),
                borderColor = TvGreen.copy(alpha = 0.30f),
                contentDescription = "Simulasi",
                onClick = onOpenSimulation
            )

            DetailQuickActionButton(
                icon = Icons.Default.MenuBook,
                tint = TvBlue,
                bgColor = TvBlue.copy(alpha = 0.10f),
                borderColor = TvBlue.copy(alpha = 0.30f),
                contentDescription = "Belajar",
                onClick = onOpenLearning
            )

            DetailQuickActionButton(
                icon = Icons.Default.Assessment,
                tint = TvAccent,
                bgColor = TvAccent.copy(alpha = 0.10f),
                borderColor = TvAccent.copy(alpha = 0.30f),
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
        modifier = Modifier.size(30.dp),
        color = bgColor,
        border = BorderStroke(0.8.dp, borderColor),
        shape = RoundedCornerShape(7.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}
