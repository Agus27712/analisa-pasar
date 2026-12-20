package agu.analys.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import agu.analys.config.AiProvider
import agu.analys.config.MarketDataSource
import agu.analys.config.StrategyMode
import agu.analys.engine.intraday.IntradayRuntimeConfig
import agu.analys.engine.intraday.IntradaySensitivityPreset
import agu.analys.engine.scalping.ScalpingRuntimeConfig
import agu.analys.engine.scalping.SensitivityPreset
import agu.analys.engine.swing.SwingRuntimeConfig
import agu.analys.engine.swing.SwingSensitivityPreset
import agu.analys.ui.components.security.SecurityPinDialog
import agu.analys.ui.components.security.SetupRealApiDialog
import agu.analys.ui.components.settings.*
import agu.analys.ui.theme.*
import agu.analys.util.AppPreferences
import agu.analys.viewmodel.*

@Composable
fun SettingsScreen(viewModel: TradingViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = remember { AppPreferences(context) }
    val currentMarketSource by viewModel.marketDataSource.collectAsStateWithLifecycle()
    var selectedSource by remember(currentMarketSource) { mutableStateOf(currentMarketSource) }
    var strategyMode by remember { mutableStateOf(prefs.strategyMode) }
    var buyMakerFee by remember { mutableStateOf(prefs.tradingFees.buyMakerPct.toString()) }
    var buyTakerFee by remember { mutableStateOf(prefs.tradingFees.buyTakerPct.toString()) }
    var sellMakerFee by remember { mutableStateOf(prefs.tradingFees.sellMakerPct.toString()) }
    var sellTakerFee by remember { mutableStateOf(prefs.tradingFees.sellTakerPct.toString()) }
    val geminiAutoState by viewModel.geminiAutoTradeState.collectAsStateWithLifecycle()
    var sweepReport by remember { mutableStateOf<TradingViewModel.FeedFeeSweepReport?>(null) }

    LaunchedEffect(selectedSource) {
        if (!viewModel.hasCustomTradingFees) {
            val def = selectedSource.defaultFeeConfig
            buyMakerFee = def.buyMakerPct.toString()
            buyTakerFee = def.buyTakerPct.toString()
            sellMakerFee = def.sellMakerPct.toString()
            sellTakerFee = def.sellTakerPct.toString()
        }
    }
    val isRealBuyMode by viewModel.isRealBuyMode.collectAsStateWithLifecycle()
    val isPinUnlocked by viewModel.isPinUnlocked.collectAsStateWithLifecycle()
    val userPublicIp by viewModel.userPublicIp.collectAsStateWithLifecycle()
    val failedPinAttempts by viewModel.failedPinAttempts.collectAsState(initial = 0)
    var hasPin by remember { mutableStateOf(viewModel.hasSecurityPin()) }

    val currentThemeStyle by viewModel.themeStyle.collectAsStateWithLifecycle()
    val currentAccentPreset by viewModel.accentColorPreset.collectAsStateWithLifecycle()
    val currentCandleStyle by viewModel.candleColorStyle.collectAsStateWithLifecycle()
    val currentAnimationSpeed by viewModel.animationSpeed.collectAsStateWithLifecycle()
    val currentPriceAnimationMode by viewModel.priceAnimationMode.collectAsStateWithLifecycle()
    val isPriceTickPulseEnabled by viewModel.isPriceTickPulseEnabled.collectAsStateWithLifecycle()
    val isSmoothChartEnabled by viewModel.isSmoothChartEnabled.collectAsStateWithLifecycle()
    val watchlistPairs by viewModel.watchlist.collectAsStateWithLifecycle()
    val dashboardTicks by viewModel.dashboardTicks.collectAsStateWithLifecycle()

    var activeCategory by remember { mutableStateOf<SettingsCategory?>(null) }
    // Slider sensitifitas mode hidup di dalam kartu mode (workplan2.md §89): kartu yang terbuka
    // dihoist ke sini supaya back perangkat menutup kartu dulu sebelum keluar kategori.
    var expandedMode by remember { mutableStateOf<StrategyMode?>(null) }
    val activeScalpingConfig by viewModel.scalpingRuntimeConfig.collectAsStateWithLifecycle()
    val activeScalpingPreset by viewModel.scalpingSensitivityPreset.collectAsStateWithLifecycle()
    var draftScalpingConfig by remember { mutableStateOf(activeScalpingConfig) }
    var draftScalpingPreset by remember { mutableStateOf(activeScalpingPreset) }
    // Slider mode INTRADAY — terpisah dari scalping (aturan §79.1 app/AGENTS.md).
    val activeIntradayConfig by viewModel.intradayRuntimeConfig.collectAsStateWithLifecycle()
    val activeIntradayPreset by viewModel.intradaySensitivityPreset.collectAsStateWithLifecycle()
    var draftIntradayConfig by remember { mutableStateOf(activeIntradayConfig) }
    var draftIntradayPreset by remember { mutableStateOf(activeIntradayPreset) }
    // Slider mode SWING — pattern sama; config & holder-nya sendiri.
    val activeSwingConfig by viewModel.swingRuntimeConfig.collectAsStateWithLifecycle()
    val activeSwingPreset by viewModel.swingSensitivityPreset.collectAsStateWithLifecycle()
    var draftSwingConfig by remember { mutableStateOf(activeSwingConfig) }
    var draftSwingPreset by remember { mutableStateOf(activeSwingPreset) }
    // P2 — draft pengaturan auto-buy / auto-exit paper trade
    var draftPaperAuto by remember { mutableStateOf(viewModel.paperAutoTradeConfig.value) }

    var showSetupRealApiDialog by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var pinDialogAction by remember { mutableStateOf(PinDialogAction.TOGGLE_REAL_BUY) }
    var pinDialogError by remember { mutableStateOf<String?>(null) }
    var pendingRealBuyToggle by remember { mutableStateOf(false) }
    var updateRepo by remember { mutableStateOf(prefs.updateRepo) }
    var updateToken by remember { mutableStateOf(prefs.updateGitHubToken) }
    var priceFeedThrottleMs by remember { mutableStateOf(prefs.priceFeedThrottleMs) }
    var saved by remember { mutableStateOf(false) }
    var cacheCleared by remember { mutableStateOf(false) }

    val completedLessons = remember { prefs.getCompletedLearningLessons() }
    val releaseInfo by viewModel.githubReleaseInfo.collectAsStateWithLifecycle()
    val checkingUpdate by viewModel.isCheckingUpdate.collectAsStateWithLifecycle()
    val updateStatus by viewModel.updateCheckStatus.collectAsStateWithLifecycle()
    val downloadProgress by viewModel.updateDownloadProgress.collectAsStateWithLifecycle()
    val isDarkTheme by viewModel.isDarkTheme.collectAsState()
    val isNotificationsEnabled by viewModel.isNotificationsEnabled.collectAsState()
    val isNotifyCandidateBuyEnabled by viewModel.isNotifyCandidateBuyEnabled.collectAsState()
    val isNotifyPriceAlertsEnabled by viewModel.isNotifyPriceAlertsEnabled.collectAsState()
    val isNotifyTrailingStopEnabled by viewModel.isNotifyTrailingStopEnabled.collectAsState()
    val isNotifyEmergencyExitEnabled by viewModel.isNotifyEmergencyExitEnabled.collectAsState()

    fun saveAllSettings(showToast: Boolean = true) {
        val previousSource = prefs.marketDataSource
        val isSourceChanged = selectedSource != previousSource
        val hadCustomFeesBefore = viewModel.hasCustomTradingFees
        if (isSourceChanged) {
            viewModel.setMarketDataSource(selectedSource, forceHardStop = true)
        }
        prefs.strategyMode = strategyMode
        prefs.isScalpingMode = (strategyMode == StrategyMode.SCALPING)
        prefs.aiProvider = AiProvider.GEMINI
        prefs.updateRepo = updateRepo
        prefs.updateGitHubToken = updateToken
        prefs.priceFeedThrottleMs = priceFeedThrottleMs
        viewModel.setUiPriceThrottleMs(priceFeedThrottleMs)
        val currentFees = prefs.tradingFees
        val updatedFees = currentFees.copy(
            buyMakerPct = buyMakerFee.toDoubleOrNull() ?: currentFees.buyMakerPct,
            buyTakerPct = buyTakerFee.toDoubleOrNull() ?: currentFees.buyTakerPct,
            sellMakerPct = sellMakerFee.toDoubleOrNull() ?: currentFees.sellMakerPct,
            sellTakerPct = sellTakerFee.toDoubleOrNull() ?: currentFees.sellTakerPct
        )
        if (isSourceChanged && !hadCustomFeesBefore) {
            val def = selectedSource.defaultFeeConfig
            buyMakerFee = def.buyMakerPct.toString()
            buyTakerFee = def.buyTakerPct.toString()
            sellMakerFee = def.sellMakerPct.toString()
            sellTakerFee = def.sellTakerPct.toString()
            viewModel.updateTradingFees(def)
        } else {
            viewModel.updateTradingFees(updatedFees)
        }
        viewModel.setStrategyMode(strategyMode)
        saved = true
        if (showToast) {
            val msg = if (isSourceChanged) {
                "Pengaturan disimpan. Jalur koneksi di-reset & cache dibersihkan untuk ${selectedSource.label}."
            } else {
                "Pengaturan berhasil disimpan"
            }
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    fun saveScalpingEngineSettings() {
        // Commit the draft first so the engine receives the exact values shown in the sliders.
        viewModel.updateScalpingRuntimeConfig(draftScalpingConfig, draftScalpingPreset)
        viewModel.updatePaperAutoTradeConfig(draftPaperAuto)
        viewModel.setStrategyMode(StrategyMode.SCALPING)
        strategyMode = StrategyMode.SCALPING
        saved = true
        Toast.makeText(context, "Konfigurasi Engine Scalping disimpan dan diaktifkan.", Toast.LENGTH_SHORT).show()
    }

    fun saveIntradayEngineSettings() {
        viewModel.updateIntradayRuntimeConfig(draftIntradayConfig, draftIntradayPreset)
        viewModel.setStrategyMode(StrategyMode.OFFICE_DAILY)
        strategyMode = StrategyMode.OFFICE_DAILY
        saved = true
        Toast.makeText(context, "Konfigurasi Engine Intraday disimpan dan diaktifkan.", Toast.LENGTH_SHORT).show()
    }

    fun saveSwingEngineSettings() {
        viewModel.updateSwingRuntimeConfig(draftSwingConfig, draftSwingPreset)
        viewModel.setStrategyMode(StrategyMode.SWING)
        strategyMode = StrategyMode.SWING
        saved = true
        Toast.makeText(context, "Konfigurasi Engine Swing disimpan dan diaktifkan.", Toast.LENGTH_SHORT).show()
    }

    BackHandler(enabled = expandedMode != null || activeCategory != null) {
        if (expandedMode != null) expandedMode = null else activeCategory = null
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(TvBackground)
    ) {
        // TOP APP BAR
        Surface(color = TvBackground) {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        IconButton(
                            onClick = {
                                if (expandedMode != null) {
                                    expandedMode = null
                                } else if (activeCategory != null) {
                                    activeCategory = null
                                } else {
                                    onBack()
                                }
                            },
                            modifier = Modifier.testTag("settings_back_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Kembali",
                                tint = TvTextPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        Column {
                            Text(
                                text = activeCategory?.title ?: "Pengaturan",
                                color = TvTextPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (activeCategory != null) "Sub-pengaturan kategori" else "Sistem, strategi, tema & keamanan",
                                color = TvTextSecondary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (activeCategory != null) {
                        Button(
                            onClick = { saveAllSettings(true) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (saved) TvGreen.copy(alpha = 0.18f) else TvGreen
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier
                                .height(38.dp)
                                .testTag("settings_save_top_button")
                        ) {
                            Icon(
                                if (saved) Icons.Default.CheckCircle else Icons.Default.Save,
                                contentDescription = null,
                                tint = if (saved) TvGreen else Color.Black,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (saved) "Tersimpan" else "Simpan",
                                color = if (saved) TvGreen else Color.Black,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                HorizontalDivider(color = TvBorder.copy(alpha = 0.7f), thickness = 1.dp)
            }
        }

        // MAIN CONTENT
        AnimatedContent(
            targetState = activeCategory,
            transitionSpec = {
                if (targetState != null) {
                    slideInHorizontally { width -> width } + fadeIn() togetherWith
                            slideOutHorizontally { width -> -width } + fadeOut()
                } else {
                    slideInHorizontally { width -> -width } + fadeIn() togetherWith
                            slideOutHorizontally { width -> width } + fadeOut()
                }
            },
            modifier = Modifier.weight(1f)
        ) { category ->
            if (category == null) {
                // OVERVIEW PREFERENCE GROUPS
                val activeNotificationChannels = listOf(
                    isNotifyPriceAlertsEnabled,
                    isNotifyCandidateBuyEnabled,
                    isNotifyTrailingStopEnabled,
                    isNotifyEmergencyExitEnabled
                ).count { it }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(
                            horizontal = SettingsFrameDefaults.ScreenHorizontalPadding,
                            vertical = SettingsFrameDefaults.ScreenVerticalPadding
                        )
                ) {
                    // Status Header (2-Column seragam dengan frame SettingsFrameDefaults)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val modeColor = if (isRealBuyMode) TvRed else TvGreen
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            shape = SettingsFrameDefaults.CardShape,
                            color = TvCardBackground,
                            border = BorderStroke(SettingsFrameDefaults.CardBorderWidth, TvBorder)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .padding(SettingsFrameDefaults.CardContentPadding),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = "MODE EKSEKUSI",
                                    color = TvTextSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.7.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .background(modeColor, CircleShape)
                                    )
                                    Spacer(Modifier.width(7.dp))
                                    Text(
                                        text = if (isRealBuyMode) "MODE REAL" else "SIMULASI",
                                        color = modeColor,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = if (isRealBuyMode) "Order langsung ${selectedSource.label}" else "Paper trade tanpa dana riil",
                                    color = TvTextSecondary,
                                    fontSize = 10.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            shape = SettingsFrameDefaults.CardShape,
                            color = TvCardBackground,
                            border = BorderStroke(SettingsFrameDefaults.CardBorderWidth, TvBorder)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .padding(SettingsFrameDefaults.CardContentPadding),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = "BURSA & STRATEGI",
                                    color = TvTextSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.7.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${selectedSource.label} · ${strategyMode.name}",
                                    color = TvAccent,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${watchlistPairs.size} Watchlist · v${agu.analys.BuildConfig.VERSION_NAME}",
                                    style = MonoNumberStyle.copy(
                                        color = TvTextSecondary,
                                        fontSize = 10.5.sp
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(18.dp))

                    // GROUP 1: STRATEGI & TRADING
                    AndroidSettingsGroup(title = "TRADING & PASAR") {
                        AndroidPreferenceItem(
                            icon = Icons.Default.TrendingUp,
                            iconTint = TvBlue,
                            iconBackground = TvBlue.copy(alpha = 0.14f),
                            title = "Strategi & Sumber Pasar",
                            subtitle = "${selectedSource.label} · Mode ${strategyMode.name}",
                            onClick = { activeCategory = SettingsCategory.TRADING }
                        )
                        HorizontalDivider(color = TvBorder.copy(alpha = 0.5f), thickness = 0.5.dp)
                        AndroidPreferenceItem(
                            icon = Icons.Default.FormatListBulleted,
                            iconTint = TvCyan,
                            iconBackground = TvCyan.copy(alpha = 0.14f),
                            title = "Pair Watchlist",
                            subtitle = "${watchlistPairs.size} Pair dipantau · Cari koin & preset cepat",
                            onClick = { activeCategory = SettingsCategory.WATCHLIST }
                        )
                        HorizontalDivider(color = TvBorder.copy(alpha = 0.5f), thickness = 0.5.dp)
                        AndroidPreferenceItem(
                            icon = Icons.Default.ReceiptLong,
                            iconTint = TvAmber,
                            iconBackground = TvAmber.copy(alpha = 0.14f),
                            title = "Biaya Transaksi (Fee)",
                            subtitle = "Maker ${buyMakerFee}% · Taker ${buyTakerFee}%",
                            onClick = { activeCategory = SettingsCategory.TRADING }
                        )
                        HorizontalDivider(color = TvBorder.copy(alpha = 0.5f), thickness = 0.5.dp)
                        AndroidPreferenceItem(
                            icon = Icons.Default.Assessment,
                            iconTint = TvGreen,
                            iconBackground = TvGreen.copy(alpha = 0.14f),
                            title = "Log Sinyal & Reliabilitas",
                            subtitle = "Rekaman sinyal, skor keyakinan & performa nyata",
                            onClick = { viewModel.openSignalLogs() }
                        )
                        HorizontalDivider(color = TvBorder.copy(alpha = 0.5f), thickness = 0.5.dp)
                        AndroidPreferenceItem(
                            icon = Icons.Default.MenuBook,
                            iconTint = TvCyan,
                            iconBackground = TvCyan.copy(alpha = 0.14f),
                            title = "Modul Belajar Analisis",
                            subtitle = "${completedLessons.size}/11 Materi selesai dipelajari",
                            onClick = { viewModel.openLearning() }
                        )
                    }

                    Spacer(Modifier.height(18.dp))

                    // GROUP 2: TAMPILAN & PREFERENSI
                    AndroidSettingsGroup(title = "TAMPILAN & NOTIFIKASI") {
                        AndroidPreferenceItem(
                            icon = Icons.Default.Palette,
                            iconTint = TvAmber,
                            iconBackground = TvAmber.copy(alpha = 0.14f),
                            title = "Tema & Warna",
                            subtitle = "${currentThemeStyle.displayName} · Aksen ${currentAccentPreset.displayName}",
                            onClick = { activeCategory = SettingsCategory.APPEARANCE }
                        )
                        HorizontalDivider(color = TvBorder.copy(alpha = 0.5f), thickness = 0.5.dp)
                        AndroidPreferenceItem(
                            icon = Icons.Default.MotionPhotosAuto,
                            iconTint = TvBlue,
                            iconBackground = TvBlue.copy(alpha = 0.14f),
                            title = "Animasi & Motion",
                            subtitle = "Kecepatan ${currentAnimationSpeed.displayName.substringBefore(" ")} · Pulse & Chart",
                            onClick = { activeCategory = SettingsCategory.APPEARANCE }
                        )
                        HorizontalDivider(color = TvBorder.copy(alpha = 0.5f), thickness = 0.5.dp)
                        AndroidPreferenceItem(
                            icon = if (isNotificationsEnabled) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                            iconTint = Color(0xFFFF7043),
                            iconBackground = Color(0xFFFF7043).copy(alpha = 0.14f),
                            title = "Notifikasi",
                            subtitle = if (isNotificationsEnabled) {
                                "$activeNotificationChannels/4 saluran peringatan aktif"
                            } else {
                                "Nonaktif · Semua push peringatan dijeda"
                            },
                            badge = if (isNotificationsEnabled) "AKTIF" else "MATI",
                            badgeColor = if (isNotificationsEnabled) TvGreen else TvTextSecondary,
                            onClick = { activeCategory = SettingsCategory.NOTIFICATIONS },
                            modifier = Modifier.testTag("settings_row_notifications")
                        )
                    }

                    Spacer(Modifier.height(18.dp))

                    // GROUP 3: KEAMANAN & AKUN
                    AndroidSettingsGroup(title = "KEAMANAN & API ${selectedSource.label.uppercase()}") {
                        AndroidPreferenceItem(
                            icon = Icons.Default.Shield,
                            iconTint = if (isRealBuyMode) TvRed else TvGreen,
                            iconBackground = (if (isRealBuyMode) TvRed else TvGreen).copy(alpha = 0.14f),
                            title = "Mode Beli Real & PIN Keamanan",
                            subtitle = if (isRealBuyMode)
                                "Mode Real ${selectedSource.label} Aktif · PIN Terpasang"
                            else
                                "Mode Simulasi Aktif · ${if (hasPin) "PIN Terproteksi" else "PIN Belum Dibuat"}",
                            badge = if (isRealBuyMode) "REAL" else "AMAN",
                            badgeColor = if (isRealBuyMode) TvRed else TvGreen,
                            onClick = { activeCategory = SettingsCategory.SECURITY }
                        )
                    }

                    Spacer(Modifier.height(18.dp))

                    // GROUP 4: AI ASSISTANT
                    AndroidSettingsGroup(title = "KECERDASAN BUATAN (AI)") {
                        AndroidPreferenceItem(
                            icon = Icons.Default.SmartToy,
                            iconTint = Color(0xFFA855F7),
                            iconBackground = Color(0xFFA855F7).copy(alpha = 0.14f),
                            title = "Firebase AI Logic & Auto-Trade",
                            subtitle = "Gemini (${geminiAutoState.activeModeLabel}) · Auto-Trade ${if (geminiAutoState.config.enabled) "AKTIF" else "Nonaktif"}",
                            badge = if (geminiAutoState.config.enabled) "AKTIF" else null,
                            badgeColor = TvGreen,
                            onClick = { activeCategory = SettingsCategory.AI_ASSISTANT }
                        )
                    }

                    Spacer(Modifier.height(18.dp))

                    // GROUP 5: SISTEM & DIAGNOSTIK
                    AndroidSettingsGroup(title = "SISTEM & PEMELIHARAAN") {
                        AndroidPreferenceItem(
                            icon = Icons.Default.Terminal,
                            iconTint = TvGreen,
                            iconBackground = TvGreen.copy(alpha = 0.14f),
                            title = "Logcat & Diagnostik Sistem",
                            subtitle = "Periksa log trailing, koin, error, filter & ekspor log",
                            onClick = { activeCategory = SettingsCategory.SYSTEM }
                        )
                        HorizontalDivider(color = TvBorder.copy(alpha = 0.5f), thickness = 0.5.dp)
                        AndroidPreferenceItem(
                            icon = Icons.Default.SystemUpdate,
                            iconTint = TvBlue,
                            iconBackground = TvBlue.copy(alpha = 0.14f),
                            title = "Pembaruan & Versi Aplikasi",
                            subtitle = "Versi ${agu.analys.BuildConfig.VERSION_NAME} (Build ${agu.analys.BuildConfig.VERSION_CODE}) · Rilis GitHub & cache",
                            onClick = { activeCategory = SettingsCategory.SYSTEM }
                        )
                    }

                    Spacer(Modifier.height(24.dp))
                }
            } else {
                // SUB-SETTING DETAILED CATEGORY SCREEN (frame seragam dengan halaman utama)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(
                            horizontal = SettingsFrameDefaults.ScreenHorizontalPadding,
                            vertical = SettingsFrameDefaults.ScreenVerticalPadding
                        )
                ) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = SettingsFrameDefaults.CardShape,
                        colors = CardDefaults.cardColors(containerColor = TvCardBackground),
                        border = BorderStroke(SettingsFrameDefaults.CardBorderWidth, TvBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(SettingsFrameDefaults.CardContentPadding),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .background(category.accentColor.copy(alpha = 0.15f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = category.icon,
                                    contentDescription = null,
                                    tint = category.accentColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = category.title,
                                    color = TvTextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = category.subtitle,
                                    color = TvTextSecondary,
                                    fontSize = 10.5.sp,
                                    lineHeight = 14.sp
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    SettingsCategoryDetailContent(
                        category = category,
                        context = context,
                        viewModel = viewModel,
                        strategyMode = strategyMode,
                        onStrategyModeChange = { mode ->
                            // Catatan: sejak slider SWING hidup di dalam kartunya, semua kartu mode
                            // membuka area slider dan baru aktif lewat "Simpan & Aktifkan".
                            // Parameter ini tetap untuk jalur non-kartu (jika ada).
                            strategyMode = mode
                            saved = false
                        },
                        expandedMode = expandedMode,
                        onExpandedChange = { mode ->
                            // Membuka area selalu mengembalikan draft ke config aktif; menutup area
                            // berarti membatalkan (dulu perilaku tombol "Batal" di dialog).
                            when (mode) {
                                StrategyMode.SCALPING -> {
                                    draftScalpingConfig = activeScalpingConfig
                                    draftScalpingPreset = activeScalpingPreset
                                    draftPaperAuto = viewModel.paperAutoTradeConfig.value
                                }
                                StrategyMode.OFFICE_DAILY -> {
                                    draftIntradayConfig = activeIntradayConfig
                                    draftIntradayPreset = activeIntradayPreset
                                }
                                StrategyMode.SWING -> {
                                    draftSwingConfig = activeSwingConfig
                                    draftSwingPreset = activeSwingPreset
                                }
                                else -> Unit
                            }
                            expandedMode = mode
                        },
                        draftScalpingConfig = draftScalpingConfig,
                        draftScalpingPreset = draftScalpingPreset,
                        draftPaperAuto = draftPaperAuto,
                        draftIntradayConfig = draftIntradayConfig,
                        draftIntradayPreset = draftIntradayPreset,
                        onDraftScalpingChange = { cfg, preset ->
                            draftScalpingConfig = cfg
                            draftScalpingPreset = preset
                        },
                        onDraftScalpingPresetChange = { preset ->
                            draftScalpingPreset = preset.name
                            draftScalpingConfig = when (preset) {
                                SensitivityPreset.DEFAULT -> ScalpingRuntimeConfig.DEFAULT
                                SensitivityPreset.STRICT -> ScalpingRuntimeConfig.STRICT
                                SensitivityPreset.LOOSE -> ScalpingRuntimeConfig.LOOSE
                                SensitivityPreset.CUSTOM -> draftScalpingConfig
                            }
                        },
                        onDraftPaperAutoChange = { draftPaperAuto = it },
                        onDraftIntradayChange = { cfg, preset ->
                            draftIntradayConfig = cfg
                            draftIntradayPreset = preset
                        },
                        onDraftIntradayPresetChange = { preset ->
                            draftIntradayPreset = preset.name
                            draftIntradayConfig = when (preset) {
                                IntradaySensitivityPreset.STANDARD -> IntradayRuntimeConfig.DEFAULT
                                IntradaySensitivityPreset.STRICT -> IntradayRuntimeConfig.STRICT
                                IntradaySensitivityPreset.LOOSE -> IntradayRuntimeConfig.LOOSE
                                IntradaySensitivityPreset.CUSTOM -> draftIntradayConfig
                            }
                        },
                        draftSwingConfig = draftSwingConfig,
                        draftSwingPreset = draftSwingPreset,
                        onDraftSwingChange = { cfg, preset ->
                            draftSwingConfig = cfg
                            draftSwingPreset = preset
                        },
                        onDraftSwingPresetChange = { preset ->
                            draftSwingPreset = preset.name
                            draftSwingConfig = when (preset) {
                                SwingSensitivityPreset.STANDARD -> SwingRuntimeConfig.DEFAULT
                                SwingSensitivityPreset.STRICT -> SwingRuntimeConfig.STRICT
                                SwingSensitivityPreset.LOOSE -> SwingRuntimeConfig.LOOSE
                                SwingSensitivityPreset.CUSTOM -> draftSwingConfig
                            }
                        },
                        onSaveScalping = {
                            saveScalpingEngineSettings()
                            expandedMode = null
                        },
                        onSaveIntraday = {
                            saveIntradayEngineSettings()
                            expandedMode = null
                        },
                        onSaveSwing = {
                            saveSwingEngineSettings()
                            expandedMode = null
                        },
                        selectedSource = selectedSource,
                        onSourceChange = { selectedSource = it; saved = false },
                        buyMakerFee = buyMakerFee,
                        onBuyMakerFeeChange = { buyMakerFee = it; saved = false },
                        buyTakerFee = buyTakerFee,
                        onBuyTakerFeeChange = { buyTakerFee = it; saved = false },
                        sellMakerFee = sellMakerFee,
                        onSellMakerFeeChange = { sellMakerFee = it; saved = false },
                        sellTakerFee = sellTakerFee,
                        onSellTakerFeeChange = { sellTakerFee = it; saved = false },
                        completedLessonsCount = completedLessons.size,
                        watchlistPairs = watchlistPairs,
                        dashboardTicks = dashboardTicks,
                        currentThemeStyle = currentThemeStyle,
                        currentAccentPreset = currentAccentPreset,
                        currentCandleStyle = currentCandleStyle,
                        currentAnimationSpeed = currentAnimationSpeed,
                        currentPriceAnimationMode = currentPriceAnimationMode,
                        isPriceTickPulseEnabled = isPriceTickPulseEnabled,
                        isSmoothChartEnabled = isSmoothChartEnabled,
                        priceFeedThrottleMs = priceFeedThrottleMs,
                        isDarkTheme = isDarkTheme,
                        onThrottleChange = { ms ->
                            priceFeedThrottleMs = ms
                            viewModel.setUiPriceThrottleMs(ms)
                            saved = false
                        },
                        isRealBuyMode = isRealBuyMode,
                        hasPin = hasPin,
                        hasApiCredentials = if (selectedSource == MarketDataSource.TOKOCRYPTO) prefs.hasTokocryptoCredentials() else prefs.hasIndodaxCredentials(),
                        isPinUnlocked = isPinUnlocked,
                        userPublicIp = userPublicIp ?: "Detecting...",
                        failedPinAttempts = failedPinAttempts,
                        onToggleRealBuyMode = {
                            val hasCreds = if (selectedSource == MarketDataSource.TOKOCRYPTO) prefs.hasTokocryptoCredentials() else prefs.hasIndodaxCredentials()
                            if (!isRealBuyMode) {
                                if (!hasPin || !hasCreds) {
                                    showSetupRealApiDialog = true
                                } else {
                                    pinDialogAction = PinDialogAction.TOGGLE_REAL_BUY
                                    pinDialogError = null
                                    pendingRealBuyToggle = true
                                    showPinDialog = true
                                }
                            } else {
                                viewModel.setRealBuyMode(false, "")
                                Toast.makeText(context, "Mode beralih ke SIMULASI.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onOpenSetupDialog = { showSetupRealApiDialog = true },
                        onRequirePinUnlock = {
                            pinDialogAction = PinDialogAction.UNLOCK_ONLY
                            pinDialogError = null
                            showPinDialog = true
                        },
                        onWipeCredentials = {
                            viewModel.wipeSecurityCredentials()
                            hasPin = false
                            Toast.makeText(context, "Seluruh Kredensial API & PIN berhasil dihapus.", Toast.LENGTH_SHORT).show()
                        },
                        isNotificationsEnabled = isNotificationsEnabled,
                        onNotificationsEnabledChange = { viewModel.setNotificationsEnabled(it) },
                        isNotifyPriceAlertsEnabled = isNotifyPriceAlertsEnabled,
                        isNotifyCandidateBuyEnabled = isNotifyCandidateBuyEnabled,
                        isNotifyTrailingStopEnabled = isNotifyTrailingStopEnabled,
                        isNotifyEmergencyExitEnabled = isNotifyEmergencyExitEnabled,
                        cacheCleared = cacheCleared,
                        onClearCache = { cacheCleared = true },
                        updateRepo = updateRepo,
                        onUpdateRepoChange = { updateRepo = it; saved = false },
                        updateToken = updateToken,
                        onUpdateTokenChange = { updateToken = it; saved = false },
                        releaseInfo = releaseInfo,
                        checkingUpdate = checkingUpdate,
                        updateStatus = updateStatus,
                        downloadProgress = downloadProgress,
                        sweepReport = sweepReport,
                        onResetFeesAndSweep = {
                            val def = viewModel.resetTradingFeesToDefault()
                            buyMakerFee = def.buyMakerPct.toString()
                            buyTakerFee = def.buyTakerPct.toString()
                            sellMakerFee = def.sellMakerPct.toString()
                            sellTakerFee = def.sellTakerPct.toString()
                            sweepReport = viewModel.runFeedAndFeeSweep(true)
                            Toast.makeText(context, "Tarif fee direset ke standar ${selectedSource.label}.", Toast.LENGTH_SHORT).show()
                        },
                        onRunSweep = {
                            sweepReport = viewModel.runFeedAndFeeSweep(true)
                        }
                    )

                    Spacer(Modifier.height(18.dp))

                    Button(
                        onClick = { saveAllSettings(true) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = TvGreen),
                        shape = SettingsFrameDefaults.CardShape
                    ) {
                        if (saved) Icon(Icons.Default.CheckCircle, null, modifier = Modifier.size(18.dp), tint = Color.Black)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (saved) "Pengaturan Tersimpan" else "Simpan Perubahan",
                            color = Color.Black,
                            fontWeight = FontWeight.Black,
                            fontSize = 13.sp
                        )
                    }

                    Spacer(Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = { expandedMode = null; activeCategory = null },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp),
                        shape = SettingsFrameDefaults.CardShape,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TvTextSecondary),
                        border = BorderStroke(SettingsFrameDefaults.CardBorderWidth, TvBorder)
                    ) {
                        Text("Kembali ke Daftar Pengaturan", color = TvTextSecondary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }

                    Spacer(Modifier.height(18.dp))
                }
            }
        }
    }

    // DIALOGS
    if (showSetupRealApiDialog) {
        SetupRealApiDialog(
            targetExchange = selectedSource,
            initialApiKey = if (selectedSource == MarketDataSource.TOKOCRYPTO) prefs.tokocryptoApiKey else prefs.indodaxApiKey,
            initialSecretKey = if (selectedSource == MarketDataSource.TOKOCRYPTO) prefs.tokocryptoSecretKey else prefs.indodaxSecretKey,
            userPublicIp = userPublicIp ?: "Detecting...",
            onCheckPublicIp = { viewModel.checkPublicIp() },
            onSaveAndActivate = { pin, apiKey, secretKey ->
                viewModel.saveRealCredentialsAndPin(pin, apiKey, secretKey)
                viewModel.setRealBuyMode(true, pin)
                hasPin = true
                showSetupRealApiDialog = false
                Toast.makeText(context, "Kredensial API & PIN berhasil disimpan! Mode REAL aktif.", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showSetupRealApiDialog = false }
        )
    }

    if (showPinDialog) {
        SecurityPinDialog(
            title = if (pinDialogAction == PinDialogAction.TOGGLE_REAL_BUY) "AKTIVASI MODE REAL ${selectedSource.label.uppercase()}" else "BUKA SESI KEAMANAN",
            subtitle = "Masukkan 6-digit PIN Keamanan Anda.",
            errorMessage = pinDialogError,
            failedAttempts = failedPinAttempts,
            onPinSubmitted = { pin ->
                val isValid = viewModel.verifyPin(pin)
                if (isValid) {
                    showPinDialog = false
                    pinDialogError = null
                    if (pinDialogAction == PinDialogAction.TOGGLE_REAL_BUY && pendingRealBuyToggle) {
                        viewModel.setRealBuyMode(true, pin)
                        pendingRealBuyToggle = false
                        Toast.makeText(context, "Mode REAL ${selectedSource.label.uppercase()} AKTIF!", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "PIN Terverifikasi", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    pinDialogError = "PIN Salah (${failedPinAttempts + 1}/5 percobaan)"
                }
            },
            onDismiss = {
                showPinDialog = false
                pendingRealBuyToggle = false
                pinDialogError = null
            }
        )
    }
}
