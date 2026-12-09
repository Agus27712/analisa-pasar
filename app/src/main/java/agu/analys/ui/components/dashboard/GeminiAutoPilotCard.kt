package agu.analys.ui.components.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import agu.analys.R
import agu.analys.ai.GeminiAutoTradeUiState
import agu.analys.ui.theme.*

/**
 * Kartu ringkas Gemini Auto-Pilot di Dashboard.
 * Menampilkan status aktif (PAPER/REAL), pilihan pair terbaru Gemini,
 * peringatan blocker mode Real bila ada, serta kontrol cepat tanpa memindah layar Detail Coin.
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
    val accent = when {
        state.blockerReason != null -> TvRed
        isEnabled -> TvCyan
        else -> TvBorder
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = TvCardBackground),
        border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.65f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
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
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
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
                            .background(modeColor.copy(alpha = 0.16f), RoundedCornerShape(4.dp))
                            .border(1.dp, modeColor.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = "${state.activeModeLabel} · ${state.activeExchange}",
                            color = modeColor,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Switch(
                    checked = isEnabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier.testTag("gemini_dashboard_toggle")
                )
            }

            if (state.blockerReason != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(TvRed.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.WarningAmber,
                        contentDescription = "Peringatan Gemini",
                        tint = TvRed,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = state.blockerReason,
                        color = TvRed,
                        fontSize = 10.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                val infoLine = buildString {
                    append(state.statusMessage)
                    if (!state.selectedPair.isNullOrBlank()) {
                        append(" · Pair: ${state.selectedPair}")
                    }
                    if (state.managedPositionCount > 0) {
                        append(" · ${state.managedPositionCount} posisi")
                    }
                }
                Text(
                    text = infoLine,
                    color = TvTextSecondary,
                    fontSize = 10.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!state.lastActionSummary.isNullOrBlank()) {
                Text(
                    text = state.lastActionSummary,
                    color = TvTextPrimary,
                    fontSize = 10.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = state.lastModelUsed ?: "gemini-4-hydrogen · MEDIUM",
                    color = TvTextSecondary,
                    fontSize = 9.5.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("gemini_dashboard_settings_btn"),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = stringResource(R.string.dashboard_gemini_settings),
                            tint = TvTextSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.dashboard_gemini_settings),
                            color = TvTextSecondary,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Button(
                        onClick = onTriggerNow,
                        enabled = isEnabled && !state.isEvaluating,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("gemini_eval_now_btn"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = TvCyan)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bolt,
                            contentDescription = stringResource(R.string.dashboard_gemini_eval),
                            tint = Color.Black,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (state.isEvaluating) "..." else stringResource(R.string.dashboard_gemini_eval),
                            color = Color.Black,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }
        }
    }
}
