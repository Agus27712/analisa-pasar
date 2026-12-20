package agu.analys.ui.components.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import agu.analys.R
import agu.analys.ai.FirebaseGeminiClient
import agu.analys.ai.GeminiAllocationMode
import agu.analys.ai.GeminiAutoTradeConfig
import agu.analys.ai.GeminiAutoTradeUiState
import agu.analys.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AiAssistantSettings(
    geminiAutoState: GeminiAutoTradeUiState,
    geminiApiKey: String = "",
    onSaveGeminiApiKey: (String) -> Unit = {},
    onToggleEnabled: (Boolean) -> Unit,
    onUpdateConfig: (GeminiAutoTradeConfig) -> Unit,
    onTriggerNow: () -> Unit,
    onRunSweep: () -> Unit,
    sweepSummary: String? = null
) {
    val cfg = geminiAutoState.config

    SectionHeader(stringResource(R.string.gemini_ai_title))
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = SettingsFrameDefaults.CardShape,
        colors = CardDefaults.cardColors(containerColor = TvCardBackground),
        border = androidx.compose.foundation.BorderStroke(SettingsFrameDefaults.CardBorderWidth, TvBorder)
    ) {
        Column(Modifier.padding(SettingsFrameDefaults.CardContentPadding)) {
            var keyInput by remember(geminiApiKey) { mutableStateOf(geminiApiKey) }
            var showKey by remember { mutableStateOf(false) }
            var savedNotice by remember { mutableStateOf(false) }
            val hasKey = geminiApiKey.isNotBlank()

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.SmartToy,
                    contentDescription = "Gemini API",
                    tint = if (hasKey) TvGreen else TvAmber,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (hasKey) "GEMINI API KEY AKTIF" else "GEMINI API KEY BELUM DIATUR",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    color = if (hasKey) TvGreen else TvAmber
                )
            }
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TvBlue.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
                    .border(1.dp, TvBlue.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "Model Utama: ${FirebaseGeminiClient.PRIMARY_MODEL}",
                        color = TvTextPrimary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Failover Transien: ${FirebaseGeminiClient.FALLBACK_MODEL}",
                        color = TvTextSecondary,
                        fontSize = 10.5.sp
                    )
                    Text(
                        text = "Terhubung langsung ke Gemini API (Google AI Studio) tanpa Firebase App Check.",
                        color = TvCyan,
                        fontSize = 10.5.sp
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = keyInput,
                onValueChange = {
                    keyInput = it
                    savedNotice = false
                },
                label = { Text("Gemini API Key (Google AI Studio)", fontSize = 11.sp) },
                singleLine = true,
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showKey = !showKey }) {
                        Icon(
                            imageVector = if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (showKey) "Sembunyikan" else "Tampilkan",
                            tint = TvTextSecondary
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        onSaveGeminiApiKey(keyInput.trim())
                        savedNotice = true
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = TvCyan)
                ) {
                    Text("Simpan API Key", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                }
                if (keyInput.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            keyInput = ""
                            onSaveGeminiApiKey("")
                            savedNotice = false
                        },
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Hapus", color = TvRed, fontSize = 11.5.sp)
                    }
                }
            }
            if (savedNotice) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "API Key tersimpan. Siap digunakan oleh Auto-Pilot & AI Screener.",
                    color = TvGreen,
                    fontSize = 10.5.sp
                )
            }
        }
    }

    Spacer(Modifier.height(14.dp))

    SectionHeader(stringResource(R.string.gemini_auto_title))
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = TvCardBackground),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (cfg.enabled) TvGreen.copy(alpha = 0.6f) else TvBorder
        )
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Eksekusi Otonom Gemini",
                        color = TvTextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Mengikuti mode aktif (${geminiAutoState.activeModeLabel} · ${geminiAutoState.activeExchange}) dengan order Taker Market.",
                        color = TvTextSecondary,
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp
                    )
                }
                Switch(
                    checked = cfg.enabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier.testTag("gemini_auto_switch")
                )
            }

            if (geminiAutoState.blockerReason != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(TvRed.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
                        .border(1.dp, TvRed.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.WarningAmber,
                        contentDescription = "Peringatan Gate Real",
                        tint = TvRed,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = geminiAutoState.blockerReason,
                        color = TvRed,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }
            }

            Text(
                text = "Status: ${geminiAutoState.statusMessage}",
                color = if (cfg.enabled) TvCyan else TvTextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )

            HorizontalDivider(color = TvBorder.copy(alpha = 0.5f))

            // Mode alokasi modal
            Text("ALOKASI MODAL PER ORDER", color = TvTextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val fixedSelected = cfg.allocationMode == GeminiAllocationMode.FIXED_QUOTE
                OutlinedButton(
                    onClick = { onUpdateConfig(cfg.copy(allocationMode = GeminiAllocationMode.FIXED_QUOTE)) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_gemini_alloc_fixed"),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (fixedSelected) TvBlue.copy(alpha = 0.2f) else Color.Transparent,
                        contentColor = if (fixedSelected) TvBlue else TvTextSecondary
                    ),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (fixedSelected) TvBlue else TvBorder
                    )
                ) {
                    Text("Nominal (IDR)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = { onUpdateConfig(cfg.copy(allocationMode = GeminiAllocationMode.BALANCE_PCT)) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_gemini_alloc_pct"),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (!fixedSelected) TvBlue.copy(alpha = 0.2f) else Color.Transparent,
                        contentColor = if (!fixedSelected) TvBlue else TvTextSecondary
                    ),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (!fixedSelected) TvBlue else TvBorder
                    )
                ) {
                    Text("% Saldo", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (cfg.allocationMode == GeminiAllocationMode.FIXED_QUOTE) {
                StepperRow(
                    label = "Nominal per Transaksi",
                    valueText = String.format(Locale.US, "Rp %,d", cfg.fixedAmountIdr.toLong()),
                    decTag = "btn_gemini_amount_dec",
                    incTag = "btn_gemini_amount_inc",
                    onDecrement = {
                        onUpdateConfig(cfg.copy(fixedAmountIdr = (cfg.fixedAmountIdr - 25_000.0).coerceAtLeast(20_000.0)))
                    },
                    onIncrement = {
                        onUpdateConfig(cfg.copy(fixedAmountIdr = (cfg.fixedAmountIdr + 25_000.0).coerceAtMost(50_000_000.0)))
                    }
                )
            } else {
                StepperRow(
                    label = "Persentase Saldo Bebas",
                    valueText = String.format(Locale.US, "%.0f%%", cfg.allocationPct),
                    decTag = "btn_gemini_amount_dec",
                    incTag = "btn_gemini_amount_inc",
                    onDecrement = {
                        onUpdateConfig(cfg.copy(allocationPct = (cfg.allocationPct - 5.0).coerceAtLeast(5.0)))
                    },
                    onIncrement = {
                        onUpdateConfig(cfg.copy(allocationPct = (cfg.allocationPct + 5.0).coerceAtMost(50.0)))
                    }
                )
            }

            StepperRow(
                label = "Interval Evaluasi Gemini",
                valueText = "${cfg.intervalSeconds} detik",
                decTag = "btn_gemini_interval_dec",
                incTag = "btn_gemini_interval_inc",
                onDecrement = {
                    onUpdateConfig(cfg.copy(intervalSeconds = (cfg.intervalSeconds - 15).coerceAtLeast(30)))
                },
                onIncrement = {
                    onUpdateConfig(cfg.copy(intervalSeconds = (cfg.intervalSeconds + 15).coerceAtMost(300)))
                }
            )

            StepperRow(
                label = "Batas Posisi Terbuka Maks",
                valueText = "${cfg.maxConcurrentPositions} pair",
                decTag = "btn_gemini_maxpos_dec",
                incTag = "btn_gemini_maxpos_inc",
                onDecrement = {
                    onUpdateConfig(cfg.copy(maxConcurrentPositions = (cfg.maxConcurrentPositions - 1).coerceAtLeast(1)))
                },
                onIncrement = {
                    onUpdateConfig(cfg.copy(maxConcurrentPositions = (cfg.maxConcurrentPositions + 1).coerceAtMost(5)))
                }
            )

            StepperRow(
                label = "Minimum Confidence Entry",
                valueText = "${cfg.minConfidence}%",
                decTag = "btn_gemini_conf_dec",
                incTag = "btn_gemini_conf_inc",
                onDecrement = {
                    onUpdateConfig(cfg.copy(minConfidence = (cfg.minConfidence - 5).coerceAtLeast(55)))
                },
                onIncrement = {
                    onUpdateConfig(cfg.copy(minConfidence = (cfg.minConfidence + 5).coerceAtMost(95)))
                }
            )

            StepperRow(
                label = "Minimum Net R:R (Setelah Fee Taker)",
                valueText = String.format(Locale.US, "%.2f", cfg.minNetRr),
                decTag = "btn_gemini_rr_dec",
                incTag = "btn_gemini_rr_inc",
                onDecrement = {
                    onUpdateConfig(cfg.copy(minNetRr = (cfg.minNetRr - 0.1).coerceAtLeast(1.0)))
                },
                onIncrement = {
                    onUpdateConfig(cfg.copy(minNetRr = (cfg.minNetRr + 0.1).coerceAtMost(3.5)))
                }
            )

            StepperRow(
                label = "Batas Maks Spread Order Book",
                valueText = String.format(Locale.US, "%.2f%%", cfg.maxSpreadPct),
                decTag = "btn_gemini_spread_dec",
                incTag = "btn_gemini_spread_inc",
                onDecrement = {
                    onUpdateConfig(cfg.copy(maxSpreadPct = (cfg.maxSpreadPct - 0.1).coerceAtLeast(0.15)))
                },
                onIncrement = {
                    onUpdateConfig(cfg.copy(maxSpreadPct = (cfg.maxSpreadPct + 0.1).coerceAtMost(2.5)))
                }
            )

            StepperRow(
                label = "Stop-Loss Darurat Keras",
                valueText = String.format(Locale.US, "%.1f%%", cfg.emergencySlPct),
                decTag = "btn_gemini_sl_dec",
                incTag = "btn_gemini_sl_inc",
                onDecrement = {
                    onUpdateConfig(cfg.copy(emergencySlPct = (cfg.emergencySlPct - 0.5).coerceAtLeast(1.0)))
                },
                onIncrement = {
                    onUpdateConfig(cfg.copy(emergencySlPct = (cfg.emergencySlPct + 0.5).coerceAtMost(12.0)))
                }
            )

            StepperRow(
                label = "Cooldown Entri Ulang",
                valueText = "${cfg.cooldownMinutes} menit",
                decTag = "btn_gemini_cd_dec",
                incTag = "btn_gemini_cd_inc",
                onDecrement = {
                    onUpdateConfig(cfg.copy(cooldownMinutes = (cfg.cooldownMinutes - 5).coerceAtLeast(5)))
                },
                onIncrement = {
                    onUpdateConfig(cfg.copy(cooldownMinutes = (cfg.cooldownMinutes + 5).coerceAtMost(180)))
                }
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onRunSweep,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_gemini_run_sweep"),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CleaningServices,
                        contentDescription = stringResource(R.string.gemini_auto_sweep_now),
                        tint = TvCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.gemini_auto_sweep_now),
                        color = TvCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Button(
                    onClick = onTriggerNow,
                    enabled = cfg.enabled && !geminiAutoState.isEvaluating,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_gemini_eval_now"),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = TvGreen)
                ) {
                    Icon(
                        imageVector = Icons.Default.Bolt,
                        contentDescription = stringResource(R.string.gemini_auto_eval_now),
                        tint = Color.Black,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (geminiAutoState.isEvaluating) "Menganalisis..." else stringResource(R.string.gemini_auto_eval_now),
                        color = Color.Black,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }

            if (!sweepSummary.isNullOrBlank()) {
                Text(
                    text = sweepSummary,
                    color = TvGreen,
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp
                )
            }

            if (geminiAutoState.logs.isNotEmpty()) {
                HorizontalDivider(color = TvBorder.copy(alpha = 0.5f))
                Text(
                    "RIWAYAT KEPUTUSAN GEMINI TERAKHIR",
                    color = TvTextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
                val fmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
                geminiAutoState.logs.take(4).forEach { log ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(TvSurfaceVariant, RoundedCornerShape(6.dp))
                            .padding(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${fmt.format(Date(log.timestampMs))} · ${log.selectedPair.ifBlank { "-" }} (${log.action})",
                                color = if (log.executed) TvGreen else TvCyan,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${log.executionMode} · ${log.confidence}%",
                                color = TvTextSecondary,
                                fontSize = 10.sp
                            )
                        }
                        if (!log.rejectReason.isNullOrBlank()) {
                            Text(log.rejectReason, color = TvRed, fontSize = 10.sp, lineHeight = 13.sp)
                        } else if (log.summary.isNotBlank()) {
                            Text(log.summary, color = TvTextPrimary, fontSize = 10.sp, lineHeight = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepperRow(
    label: String,
    valueText: String,
    decTag: String,
    incTag: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, color = TvTextSecondary, fontSize = 10.5.sp)
            Text(valueText, color = TvTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onDecrement,
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag(decTag)
            ) {
                Icon(Icons.Default.Remove, contentDescription = "Kurangi $label", tint = TvTextPrimary)
            }
            IconButton(
                onClick = onIncrement,
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag(incTag)
            ) {
                Icon(Icons.Default.Add, contentDescription = "Tambah $label", tint = TvCyan)
            }
        }
    }
}
