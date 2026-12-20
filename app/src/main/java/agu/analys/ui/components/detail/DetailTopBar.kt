package agu.analys.ui.components.detail

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.*
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import agu.analys.config.MarketDataSource
import agu.analys.config.StrategyMode
import agu.analys.engine.global.GlobalMarketContext
import agu.analys.model.TradingPair
import agu.analys.model.OrderBookItem
import agu.analys.ui.animation.AnimatedPercentageBadge
import agu.analys.ui.animation.FlipCardPriceText
import agu.analys.ui.components.dashboard.AssetAvatar
import agu.analys.ui.theme.*
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DetailTopBar(
    pair: TradingPair,
    onNavigateToDashboard: () -> Unit,
    isConnected: Boolean = true,
    onOpenLogcat: () -> Unit = {},
    strategyMode: StrategyMode? = null,
    currentPrice: Double = 0.0,
    modifier: Modifier = Modifier
) {
    // Waktu realtime server/aplikasi berjalan terus setiap detik saat terhubung (LIVE).
    // Jika koneksi terputus/lama tidak tersambung, waktu berhenti dan mencatat jam berapa terputusnya.
    var currentTimeString by remember {
        mutableStateOf(SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date()))
    }
    var lastDisconnectTime by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(isConnected) {
        if (!isConnected && lastDisconnectTime == null) {
            lastDisconnectTime = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        } else if (isConnected) {
            lastDisconnectTime = null
        }
    }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(isConnected, lifecycleOwner) {
        if (isConnected) {
            lifecycleOwner.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
                val sdf = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
                while (isActive) {
                    currentTimeString = sdf.format(Date())
                    delay(1000L)
                }
            }
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onNavigateToDashboard) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Kembali",
                tint = TvTextPrimary,
                modifier = Modifier.size(22.dp)
            )
        }

        Spacer(Modifier.width(4.dp))
        AssetAvatar(baseAsset = pair.baseAsset, iconUrl = pair.iconUrl, size = 36.dp)
        Spacer(Modifier.width(10.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 6.dp)
        ) {
            val baseUpper = pair.baseAsset.uppercase()
            val displayBase = if (baseUpper.length > 6) "${baseUpper.take(3)}..." else baseUpper
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "$displayBase/${pair.quoteAsset.uppercase()}",
                    color = TvTextPrimary,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (strategyMode != null) {
                    val modeColor = when (strategyMode) {
                        StrategyMode.SCALPING -> TvGreen
                        StrategyMode.SWING -> TvBlue
                        StrategyMode.OFFICE_DAILY -> TvCyan
                    }
                    Box(
                        modifier = Modifier
                            .wrapContentWidth()
                            .background(modeColor.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                            .border(0.8.dp, modeColor.copy(alpha = 0.4f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = when (strategyMode) {
                                StrategyMode.SCALPING -> "SCALP"
                                StrategyMode.SWING -> "SWING"
                                StrategyMode.OFFICE_DAILY -> "INTRADAY"
                            },
                            color = modeColor,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
            Text(
                text = getCoinFullName(pair.baseAsset),
                color = TvTextSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false
            )
            val isUsdtQuote = agu.analys.util.PriceFormatter.isUsdtQuote(pair.quoteAsset)
            if (isUsdtQuote && currentPrice > 0.0) {
                val liveRate by agu.analys.util.ExchangeRateManager.usdtIdrRate.collectAsState()
                val idrEq = agu.analys.util.PriceFormatter.formatIdrEquivalent(currentPrice, liveRate)
                if (idrEq != null) {
                    Text(
                        text = idrEq,
                        color = TvGreen,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // Widget Waktu dengan Dot LED Merah/Hijau yang Kaku
        val isLight = LocalAppColors.current == LightAppColors
        val ledColor = if (isConnected) TvGreen else (if (isLight) Color(0xFFD32F2F) else Color(0xFFFF3B30))
        val displayTime = if (isConnected) currentTimeString else (lastDisconnectTime ?: currentTimeString)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .background(TvSurface, RoundedCornerShape(10.dp))
                .border(0.8.dp, if (isConnected) TvBorder else (if (isLight) Color(0xFFFFCDD2) else Color(0xFF4A1A1A)), RoundedCornerShape(10.dp))
                .padding(horizontal = 9.dp, vertical = 6.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .background(ledColor.copy(alpha = 0.28f), CircleShape)
                )
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(ledColor, CircleShape)
                )
            }
            Spacer(Modifier.width(6.dp))

            Text(
                text = displayTime,
                color = if (isConnected) TvTextPrimary else (if (isLight) Color(0xFFC62828) else Color(0xFFFF6B6B)),
                style = MonoNumberStyle.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.4.sp
                )
            )
        }

        Spacer(Modifier.width(4.dp))

        androidx.compose.material3.Surface(
            onClick = onOpenLogcat,
            shape = RoundedCornerShape(8.dp),
            color = TvSurface,
            border = androidx.compose.foundation.BorderStroke(0.8.dp, TvBorder),
            modifier = Modifier.size(34.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Terminal,
                    contentDescription = "Buka Logcat & Diagnostik Lengkap",
                    tint = TvGreen,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
fun DetailPriceHeader(
    price: Double,
    change24h: Double,
    activityText: String,
    activityColor: Color,
    quoteAsset: String = "IDR",
    baseAsset: String = "",
    symbol: String = "",
    isFavorite: Boolean = false,
    /**
     * Kurs USDT→IDR real-time. Nilai `0.0` (default) berarti "ambil sendiri dari
     * [agu.analys.util.ExchangeRateManager]" — sehingga pemanggil tidak pernah
     * perlu mengoper konstanta hardcode.
     */
    usdtIdrRate: Double = 0.0,
    globalContext: GlobalMarketContext? = null,
    orderBookBids: List<OrderBookItem> = emptyList(),
    orderBookAsks: List<OrderBookItem> = emptyList(),
    strategyMode: StrategyMode = StrategyMode.SCALPING,
    onOpenShieldInfo: (() -> Unit)? = null
) {
    val textPrimaryColor = TvTextPrimary
    val greenColor = TvGreen
    val redColor = TvRed

    // Rate real-time dari ExchangeRateManager (satu-satunya sumber kurs).
    // Dipakai bila pemanggil tidak mengoper [usdtIdrRate] secara eksplisit.
    val liveRate by agu.analys.util.ExchangeRateManager.usdtIdrRate.collectAsState()
    val effectiveRate = if (usdtIdrRate > 0.0) usdtIdrRate else liveRate
    val isUsdtQuote = agu.analys.util.PriceFormatter.isUsdtQuote(quoteAsset)
    val idrEquivalentText = if (isUsdtQuote) {
        agu.analys.util.PriceFormatter.formatIdrEquivalent(price, effectiveRate)
    } else {
        null
    }

    var previousPrice by remember { mutableStateOf(price) }
    var priceTickColor by remember(textPrimaryColor) { mutableStateOf(textPrimaryColor) }

    LaunchedEffect(price) {
        if (!price.isFinite() || price <= 0.0) return@LaunchedEffect
        if (previousPrice > 0.0 && price != previousPrice) {
            priceTickColor = if (price > previousPrice) greenColor else redColor
            kotlinx.coroutines.delay(1000L)
            priceTickColor = textPrimaryColor
        }
        previousPrice = price
    }

    val animatedColor by androidx.compose.animation.animateColorAsState(
        targetValue = priceTickColor,
        animationSpec = androidx.compose.animation.core.tween(durationMillis = 300),
        label = "price_color_anim"
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f, fill = false)
            ) {
                if (price > 0) {
                    FlipCardPriceText(
                        price = price,
                        color = animatedColor,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Black,
                        quoteAsset = quoteAsset
                    )
                } else {
                    val placeholder = if (quoteAsset.equals("USDT", true) || quoteAsset.equals("USD", true)) "$ —" else "Rp —"
                    Text(placeholder, color = TvTextPrimary, fontSize = 26.sp, fontWeight = FontWeight.Black)
                }

                AnimatedPercentageBadge(
                    percentage = change24h,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Dual price: pair berkuotasi USDT menampilkan ekuivalen Rupiah di bawah harga $.
        // Nilai Rp dihitung dari kurs real-time; bila rate belum tersedia baris disembunyikan
        // (bukan ditampilkan dengan kurs tebakan).
        if (idrEquivalentText != null) {
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = idrEquivalentText,
                    color = TvTextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "kurs ${agu.analys.util.PriceFormatter.formatPrice(effectiveRate, showSymbol = true, quoteAsset = "IDR", decimals = 0)}/USDT",
                    color = TvTextSecondary.copy(alpha = 0.65f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .background(activityColor.copy(alpha = 0.15f), RoundedCornerShape(6.dp))
                    .border(1.dp, activityColor.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = activityText,
                    color = activityColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

fun getCoinFullName(symbol: String): String = when (symbol.uppercase()) {
    "BTC" -> "Bitcoin"
    "ETH" -> "Ethereum"
    "SOL" -> "Solana"
    "XRP" -> "Ripple"
    "DOGE" -> "Dogecoin"
    "ADA" -> "Cardano"
    "BNB" -> "BNB"
    "USDT" -> "Tether"
    "BIDR" -> "Rupiah Token"
    "PEPE" -> "Pepe"
    "SHIB" -> "Shiba Inu"
    "SUI" -> "Sui Network"
    "AVAX" -> "Avalanche"
    "DOT" -> "Polkadot"
    "NEAR" -> "Near Protocol"
    "LINK" -> "Chainlink"
    "TRX" -> "TRON"
    "RED" -> "RedStone"
    "EDEN" -> "OpenEden"
    "GPS" -> "GoPlus Security"
    "CARV" -> "CARV"
    "COMP" -> "Compound"
    "POL" -> "Polygon Ecosystem"
    "EGLD" -> "MultiversX"
    "HEMI" -> "Hemi Network"
    "SOON" -> "SOON"
    "KOM" -> "Kommunitas"
    "MORPHO" -> "Morpho"
    "IO" -> "io.net"
    "ONDO" -> "Ondo Finance"
    "TIA" -> "Celestia"
    "SEI" -> "Sei Network"
    "RENDER" -> "Render"
    "FET" -> "Artificial Superintelligence"
    "INJ" -> "Injective"
    "TAO" -> "Bittensor"
    "WIF" -> "dogwifhat"
    "BONK" -> "Bonk"
    "FLOKI" -> "Floki"
    "JUP" -> "Jupiter"
    "PYTH" -> "Pyth Network"
    "STRK" -> "Starknet"
    "ARB" -> "Arbitrum"
    "OP" -> "Optimism"
    "KAS" -> "Kaspa"
    "PENDLE" -> "Pendle"
    "JTO" -> "Jito"
    "ENA" -> "Ethena"
    "W" -> "Wormhole"
    else -> symbol
}

fun openExchange(context: Context, source: MarketDataSource = MarketDataSource.TOKOCRYPTO) {
    val packageCandidates = if (source == MarketDataSource.TOKOCRYPTO) {
        listOf("com.tokocrypto.mobile")
    } else {
        listOf("id.co.bitcoin")
    }
    val appName = source.label

    var launchIntent: Intent? = null
    for (pkg in packageCandidates) {
        val intent = context.packageManager.getLaunchIntentForPackage(pkg)
        if (intent != null) {
            launchIntent = intent
            break
        }
    }

    if (launchIntent != null) {
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launchIntent)
    } else {
        val primaryPackage = packageCandidates.first()
        val playStoreUri = Uri.parse("market://details?id=$primaryPackage")
        val webStoreUri = Uri.parse("https://play.google.com/store/apps/details?id=$primaryPackage")
        try {
            val marketIntent = Intent(Intent.ACTION_VIEW, playStoreUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(marketIntent)
        } catch (_: Exception) {
            try {
                val webIntent = Intent(Intent.ACTION_VIEW, webStoreUri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(webIntent)
            } catch (_: Exception) {
                Toast.makeText(context, "Aplikasi $appName belum terpasang di HP ini.", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

fun openIndodax(context: Context) = openExchange(context, MarketDataSource.INDODAX)
