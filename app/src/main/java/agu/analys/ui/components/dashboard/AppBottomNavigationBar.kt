package agu.analys.ui.components.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import agu.analys.ui.theme.*

enum class NavTab {
    WATCHLIST, PORTOFOLIO, SIMULASI, SETTINGS
}

@Composable
fun AppBottomNavigationBar(
    currentTab: NavTab,
    onSelectTab: (NavTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(TvSurface)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(
            color = TvBorder.copy(alpha = 0.7f),
            thickness = 0.5.dp
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavItem(
                icon = Icons.AutoMirrored.Filled.FormatListBulleted,
                label = "Pasar",
                isSelected = currentTab == NavTab.WATCHLIST,
                onClick = { onSelectTab(NavTab.WATCHLIST) },
                modifier = Modifier.weight(1f)
            )
            NavItem(
                icon = Icons.Default.AccountBalanceWallet,
                label = "Portofolio",
                isSelected = currentTab == NavTab.PORTOFOLIO,
                onClick = { onSelectTab(NavTab.PORTOFOLIO) },
                modifier = Modifier.weight(1f)
            )
            NavItem(
                icon = Icons.AutoMirrored.Filled.CompareArrows,
                label = "Simulasi",
                isSelected = currentTab == NavTab.SIMULASI,
                onClick = { onSelectTab(NavTab.SIMULASI) },
                modifier = Modifier.weight(1f)
            )
            NavItem(
                icon = Icons.Default.Settings,
                label = "Pengaturan",
                isSelected = currentTab == NavTab.SETTINGS,
                onClick = { onSelectTab(NavTab.SETTINGS) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun NavItem(
    icon: ImageVector,
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeColor = TvAccent
    Column(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable { onClick() }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (isSelected) activeColor else TvTextMuted,
            modifier = Modifier.size(21.dp)
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            color = if (isSelected) TvTextPrimary else TvTextMuted,
            fontSize = 10.5.sp,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
    }
}
