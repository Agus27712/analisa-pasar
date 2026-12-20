package agu.analys.ui.components.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import agu.analys.ui.theme.*

enum class SettingsCategory(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accentColor: Color
) {
    TRADING(
        title = "Strategi & Trading",
        subtitle = "Mode sinyal, sensitivitas scalping, sumber pasar & fee transaksi",
        icon = Icons.Default.TrendingUp,
        accentColor = Color(0xFF3B82F6)
    ),
    WATCHLIST(
        title = "Pair Watchlist & Koin",
        subtitle = "Kustomisasi daftar pantau, cari koin, preset Top 10, Scalping & AI",
        icon = Icons.Default.FormatListBulleted,
        accentColor = Color(0xFF22D3EE)
    ),
    APPEARANCE(
        title = "Tampilan, Tema & Animasi",
        subtitle = "Palet tema, warna aksen, candle & kecepatan animasi",
        icon = Icons.Default.Palette,
        accentColor = Color(0xFFF59E0B)
    ),
    SECURITY(
        title = "Keamanan & Kredensial API",
        subtitle = "Mode Beli Real, PIN keamanan, API Key/Secret & IP Whitelist",
        icon = Icons.Default.Shield,
        accentColor = Color(0xFFEF4444)
    ),
    AI_ASSISTANT(
        title = "Firebase AI Logic & Auto-Trade",
        subtitle = "Konfigurasi Gemini Auto-Trade (Paper/Real) & analisis otomatis",
        icon = Icons.Default.SmartToy,
        accentColor = Color(0xFFA855F7)
    ),
    NOTIFICATIONS(
        title = "Notifikasi & Saluran Peringatan",
        subtitle = "Sakelar utama notifikasi, target harga, sinyal buy, trailing & exit darurat",
        icon = Icons.Default.Notifications,
        accentColor = Color(0xFFFF7043)
    ),
    SYSTEM(
        title = "Sistem, Logcat & Pemeliharaan",
        subtitle = "Logcat diagnostik, pembersihan cache & pembaruan rilis",
        icon = Icons.Default.Settings,
        accentColor = Color(0xFF10B981)
    )
}

enum class PinDialogAction {
    TOGGLE_REAL_BUY,
    UNLOCK_ONLY
}

/**
 * Standar tunggal frame halaman Pengaturan & seluruh sub-halaman.
 * Menghilangkan ketidaksamaan sudut (10/12/14/16/18dp), margin, dan border antar kategori.
 */
object SettingsFrameDefaults {
    val ScreenHorizontalPadding = 16.dp
    val ScreenVerticalPadding = 14.dp
    val SectionSpacing = 16.dp
    val CardCornerRadius = 12.dp
    val CardBorderWidth = 0.8.dp
    val CardContentPadding = 14.dp
    val InnerRowHorizontalPadding = 14.dp
    val InnerRowVerticalPadding = 13.dp
    val DividerInsetStart = 58.dp
    val CardShape get() = RoundedCornerShape(CardCornerRadius)
}

@Composable
fun AndroidSettingsGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            color = TvTextSecondary,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            modifier = Modifier.padding(start = 2.dp, bottom = 8.dp)
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = SettingsFrameDefaults.CardShape,
            colors = CardDefaults.cardColors(containerColor = TvCardBackground),
            border = BorderStroke(SettingsFrameDefaults.CardBorderWidth, TvBorder)
        ) {
            Column(content = content)
        }
    }
}

@Composable
fun SettingsFrameCard(
    modifier: Modifier = Modifier,
    borderColor: Color? = null,
    containerColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = SettingsFrameDefaults.CardShape,
        colors = CardDefaults.cardColors(containerColor = containerColor ?: TvCardBackground),
        border = BorderStroke(SettingsFrameDefaults.CardBorderWidth, borderColor ?: TvBorder)
    ) {
        Column(
            modifier = Modifier.padding(SettingsFrameDefaults.CardContentPadding),
            content = content
        )
    }
}

@Composable
fun AndroidPreferenceItem(
    icon: ImageVector,
    iconTint: Color,
    iconBackground: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    badge: String? = null,
    badgeColor: Color = TvAccent,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .padding(
                horizontal = SettingsFrameDefaults.InnerRowHorizontalPadding,
                vertical = SettingsFrameDefaults.InnerRowVerticalPadding
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconBackground),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = TvTextPrimary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = TvTextSecondary,
                fontSize = 11.5.sp,
                lineHeight = 15.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (!badge.isNullOrBlank()) {
            Spacer(Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = badgeColor.copy(alpha = 0.14f)
            ) {
                Text(
                    text = badge,
                    color = badgeColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = TvTextMuted,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
fun AndroidPreferenceSwitchItem(
    icon: ImageVector,
    iconTint: Color,
    iconBackground: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable { onCheckedChange(!checked) }
            .padding(
                horizontal = SettingsFrameDefaults.InnerRowHorizontalPadding,
                vertical = 11.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconBackground),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = TvTextPrimary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = TvTextSecondary,
                fontSize = 11.5.sp,
                lineHeight = 15.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = TvGreen,
                uncheckedThumbColor = TvTextSecondary,
                uncheckedTrackColor = TvSurfaceVariant
            )
        )
    }
}
