package agu.analys.ui.components.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import agu.analys.R
import agu.analys.ai.FirebaseGeminiClient
import agu.analys.ai.GeminiAutoTradeUiState
import agu.analys.ui.theme.*

/**
 * Bilah ticker minimalis Gemini Auto-Pilot di Dashboard.
 * Menampilkan kontrol cepat (mode, evaluasi, pengaturan, switch) di baris atas
 * dan ticker berjalan otomatis (marquee) di baris bawah agar output panjang tetap terbaca
 * tanpa memakan ruang vertikal Dashboard.
 */
@Composable
fun GeminiAutoPilotCard(
    state: GeminiAutoTradeUiState,
    onToggleEnabled: (Boolean) -> Unit,
    onTriggerNow: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isEnabled = state.config.enabled
    val hasBlocker = state.blockerReason != null
    val accent = when {
        hasBlocker -> TvRed
        isEnabled -> TvCyan
        else -> TvBorder
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        shape = RoundedCornerShape(12.dp),
        color = TvCardBackground,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            // Baris 1: Judul + Mode pill + Kontrol cepat ringkas
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.SmartToy,
                        contentDescription = stringResource(R.string.dashboard_gemini_title),
                        tint = if (isEnabled) TvCyan else TvTextSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.dashboard_gemini_title),
                        color = if (isEnabled) TvCyan else TvTextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(6.dp))
                    val modeColor = if (state.activeModeLabel == "REAL") TvRed else TvGreen
                    Box(
                        modifier = Modifier
                            .background(modeColor.copy(alpha = 0.14f), RoundedCornerShape(4.dp))
                            .border(0.8.dp, modeColor.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = "${state.activeModeLabel} · ${state.activeExchange}",
                            color = modeColor,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilledTonalButton(
                        onClick = onTriggerNow,
                        enabled = isEnabled && !state.isEvaluating,
                        modifier = Modifier
                            .height(28.dp)
                            .testTag("gemini_eval_now_btn"),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        shape = RoundedCornerShape(7.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = TvCyan,
                            contentColor = Color.Black,
                            disabledContainerColor = TvSurfaceVariant,
                            disabledContentColor = TvTextSecondary
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bolt,
                            contentDescription = stringResource(R.string.dashboard_gemini_eval),
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(Modifier.width(2.dp))
                        Text(
                            text = if (state.isEvaluating) "..." else stringResource(R.string.dashboard_gemini_eval),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1
                        )
                    }

                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .size(28.dp)
                            .testTag("gemini_dashboard_settings_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = stringResource(R.string.dashboard_gemini_settings),
                            tint = TvTextSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                    }

                    Switch(
                        checked = isEnabled,
                        onCheckedChange = onToggleEnabled,
                        modifier = Modifier
                            .scale(0.76f)
                            .height(26.dp)
                            .testTag("gemini_dashboard_toggle")
                    )
                }
            }

            // Baris 2: Ticker berjalan otomatis (marquee) untuk output & status Auto-Pilot
            val tickerText = buildString {
                if (hasBlocker) {
                    append(state.blockerReason)
                } else {
                    append(state.statusMessage)
                    if (!state.selectedPair.isNullOrBlank()) {
                        append("  •  Pair: ${state.selectedPair}")
                    }
                    if (state.managedPositionCount > 0) {
                        append("  •  ${state.managedPositionCount} posisi aktif")
                    }
                    if (!state.lastActionSummary.isNullOrBlank()) {
                        append("  •  ${state.lastActionSummary}")
                    }
                    append("  •  ${state.lastModelUsed ?: FirebaseGeminiClient.PRIMARY_MODEL}")
                }
            }

            val tickerBg = if (hasBlocker) TvRed.copy(alpha = 0.12f) else TvSurfaceVariant.copy(alpha = 0.75f)
            val tickerColor = when {
                hasBlocker -> TvRed
                isEnabled -> TvTextPrimary
                else -> TvTextSecondary
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(7.dp))
                    .background(tickerBg)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                if (hasBlocker) {
                    Icon(
                        imageVector = Icons.Default.WarningAmber,
                        contentDescription = "Peringatan Gemini",
                        tint = TvRed,
                        modifier = Modifier.size(12.dp)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (isEnabled) TvGreen else TvTextSecondary)
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = tickerText,
                    color = tickerColor,
                    fontSize = 10.sp,
                    fontWeight = if (hasBlocker) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .weight(1f)
                        .basicMarquee(
                            iterations = Int.MAX_VALUE,
                            velocity = 36.dp
                        )
                )
            }
        }
    }
}
