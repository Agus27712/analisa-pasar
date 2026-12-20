package agu.analys.ui.components.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import agu.analys.ui.theme.*

enum class DashboardQuickFilter {
    ALL,
    STRONG_SIGNAL,
    HOLDING,
    WATCHLIST
}

/**
 * Tab filter underline gaya bursa (Binance / Bybit) — satu baris bersih tanpa pill warna-warni.
 */
@Composable
fun QuickFilterChips(
    selectedFilter: DashboardQuickFilter,
    onSelectFilter: (DashboardQuickFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(TvBackground)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExchangeFilterTab(
                label = "Semua",
                isSelected = selectedFilter == DashboardQuickFilter.ALL,
                onClick = { onSelectFilter(DashboardQuickFilter.ALL) },
                testTag = "filter_all"
            )
            ExchangeFilterTab(
                label = "Sinyal",
                isSelected = selectedFilter == DashboardQuickFilter.STRONG_SIGNAL,
                onClick = { onSelectFilter(DashboardQuickFilter.STRONG_SIGNAL) },
                testTag = "filter_strong_signal"
            )
            ExchangeFilterTab(
                label = "Holding",
                isSelected = selectedFilter == DashboardQuickFilter.HOLDING,
                onClick = { onSelectFilter(DashboardQuickFilter.HOLDING) },
                testTag = "filter_holding"
            )
            ExchangeFilterTab(
                label = "Watchlist",
                isSelected = selectedFilter == DashboardQuickFilter.WATCHLIST,
                onClick = { onSelectFilter(DashboardQuickFilter.WATCHLIST) },
                testTag = "filter_watchlist"
            )
        }
        HorizontalDivider(color = TvBorder.copy(alpha = 0.7f), thickness = 0.5.dp)
    }
}

@Composable
private fun ExchangeFilterTab(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Column(
        modifier = Modifier
            .heightIn(min = 42.dp)
            .clickable(onClick = onClick)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = label,
            color = if (isSelected) TvTextPrimary else TvTextSecondary,
            fontSize = 13.5.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .width(if (isSelected) 22.dp else 0.dp)
                .height(2.5.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(if (isSelected) TvAccent else Color.Transparent)
        )
    }
}
