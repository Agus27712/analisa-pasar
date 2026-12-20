package agu.analys.ui.components.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import agu.analys.R
import agu.analys.config.FeeSchedule
import agu.analys.config.MarketDataSource
import agu.analys.ui.theme.*
import agu.analys.viewmodel.TradingViewModel
import java.util.Locale

@Composable
fun TradingFeeSettings(
    buyMaker: String,
    buyTaker: String,
    sellMaker: String,
    sellTaker: String,
    onBuyMakerChange: (String) -> Unit,
    onBuyTakerChange: (String) -> Unit,
    onSellMakerChange: (String) -> Unit,
    onSellTakerChange: (String) -> Unit,
    selectedSource: MarketDataSource = MarketDataSource.TOKOCRYPTO,
    hasCustomFees: Boolean = false,
    sweepReport: TradingViewModel.FeedFeeSweepReport? = null,
    onResetToDefaultAndSweep: (() -> Unit)? = null
) {
    SectionHeader(stringResource(R.string.settings_fee_header))
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = SettingsFrameDefaults.CardShape,
        colors = CardDefaults.cardColors(containerColor = TvCardBackground),
        border = androidx.compose.foundation.BorderStroke(SettingsFrameDefaults.CardBorderWidth, TvBorder)
    ) {
        Column(Modifier.padding(SettingsFrameDefaults.CardContentPadding)) {
            Text(
                "Eksekusi otomatis memakai Taker Market agar fill langsung di bursa. Tarif default menyesuaikan bursa dan kuotasi pair aktif.",
                color = TvTextSecondary,
                fontSize = 11.sp,
                lineHeight = 15.sp
            )
            Spacer(Modifier.height(8.dp))

            val exchangeRuleText = if (selectedSource == MarketDataSource.TOKOCRYPTO) {
                String.format(
                    Locale.US,
                    "Tokocrypto xxx/USDT: Maker = Taker (%.4f%%/sisi) · xxx/IDR: Taker %.4f%% beli / %.4f%% jual (berbeda dari Maker %.4f%%/%.4f%%)",
                    FeeSchedule.TOKOCRYPTO_USDT_BUY_TAKER * 100.0,
                    FeeSchedule.TOKOCRYPTO_IDR_BUY_TAKER * 100.0,
                    FeeSchedule.TOKOCRYPTO_IDR_SELL_TAKER * 100.0,
                    FeeSchedule.TOKOCRYPTO_IDR_BUY_MAKER * 100.0,
                    FeeSchedule.TOKOCRYPTO_IDR_SELL_MAKER * 100.0
                )
            } else {
                String.format(
                    Locale.US,
                    "Indodax xxx/IDR: Taker %.2f%% beli / %.2f%% jual (berbeda dari Maker %.2f%%/%.2f%%)",
                    FeeSchedule.INDODAX_IDR_BUY_TAKER * 100.0,
                    FeeSchedule.INDODAX_IDR_SELL_TAKER * 100.0,
                    FeeSchedule.INDODAX_IDR_BUY_MAKER * 100.0,
                    FeeSchedule.INDODAX_IDR_SELL_MAKER * 100.0
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TvBlue.copy(alpha = 0.10f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Text(
                    text = exchangeRuleText + if (hasCustomFees) "\nStatus: Tarif Kustom Aktif" else "\nStatus: Standar Resmi Bursa",
                    color = TvTextPrimary,
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp
                )
            }

            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FeeInputField("Beli Maker (%) - Limit", buyMaker, onBuyMakerChange, Modifier.weight(1f))
                FeeInputField("Beli Taker (%) - Market", buyTaker, onBuyTakerChange, Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FeeInputField("Jual Maker (%) - Limit", sellMaker, onSellMakerChange, Modifier.weight(1f))
                FeeInputField("Jual Taker (%) - Market", sellTaker, onSellTakerChange, Modifier.weight(1f))
            }

            if (onResetToDefaultAndSweep != null) {
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onResetToDefaultAndSweep,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_reset_fees_sweep"),
                    shape = RoundedCornerShape(8.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, TvCyan.copy(alpha = 0.6f))
                ) {
                    Icon(
                        imageVector = Icons.Default.CleaningServices,
                        contentDescription = stringResource(R.string.settings_fee_reset_sweep),
                        tint = TvCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.settings_fee_reset_sweep),
                        color = TvCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (sweepReport != null) {
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(TvGreen.copy(alpha = 0.10f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = sweepReport.summary,
                        color = TvGreen,
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun FeeInputField(label: String, value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, color = TvTextSecondary, fontSize = 10.sp)
        Spacer(Modifier.height(3.dp))
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = TvGreen,
                unfocusedBorderColor = TvBorder,
                focusedTextColor = TvTextPrimary,
                unfocusedTextColor = TvTextPrimary
            )
        )
    }
}
