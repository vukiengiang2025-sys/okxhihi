package com.example.okxkelly.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import com.example.okxkelly.alerts.SignalAlerts
import com.example.okxkelly.data.api.OkxIntervals
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.okxkelly.ui.components.EquityChart
import com.example.okxkelly.ui.components.EvaluationCard
import com.example.okxkelly.ui.components.PaperSessionCard
import com.example.okxkelly.ui.components.ScannerPanel
import com.example.okxkelly.ui.components.SettingsDialog
import com.example.okxkelly.ui.components.TradeLogItem
import com.example.okxkelly.ui.components.TradePlanCard
import com.example.okxkelly.ui.components.price
import com.example.okxkelly.ui.components.signedPercent
import com.example.okxkelly.ui.theme.BgDark
import com.example.okxkelly.ui.theme.BorderDark
import com.example.okxkelly.ui.theme.LimeAccent
import com.example.okxkelly.ui.theme.LossRed
import com.example.okxkelly.ui.theme.SurfaceDark
import com.example.okxkelly.ui.theme.SurfaceVariantDark
import com.example.okxkelly.ui.theme.TextMuted
import com.example.okxkelly.ui.theme.TextPrimary
import com.example.okxkelly.ui.theme.TextSecondary
import com.example.okxkelly.ui.theme.WinGreen
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private const val TAB_ANALYSIS = 0
private const val TAB_SCAN = 1
private const val TAB_SIMULATION = 2

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SimulatorScreen(
    viewModel: SimulatorViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedBottomTab by remember { mutableIntStateOf(0) }
    var mainTab by rememberSaveable { mutableIntStateOf(TAB_ANALYSIS) }
    var confirmReplace by rememberSaveable { mutableStateOf(false) }
    var confirmStop by rememberSaveable { mutableStateOf(false) }
    val session = state.session
    val isRunning = session?.isRunning == true
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { viewModel.startSimulation() }
    val start = {
        confirmStop = false
        // The session runs either way; permission only decides whether its trades are announced.
        if (state.metrics != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.startSimulation()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = BgDark,
        contentWindowInsets = WindowInsets.statusBars
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            // Header Section
            item {
                HeaderSection(
                    isRunning = isRunning,
                    isCalibrating = state.isCalibrating,
                    onOpenSettings = { viewModel.setShowSettings(true) },
                    onAutoCalibrate = { viewModel.autoCalibrate() },
                    onStartSimulation = {
                        if (state.metrics != null && (state.session?.closedCount ?: 0) > 0) confirmReplace = true else start()
                    },
                    onStopSimulation = { confirmStop = true }
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            // User Notice Banner (Toast / alert equivalent)
            item {
                AnimatedVisibility(
                    visible = state.userNotice != null,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    state.userNotice?.let { notice ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                                .background(SurfaceVariantDark, RoundedCornerShape(8.dp))
                                .border(1.dp, LimeAccent.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = LimeAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = notice,
                                color = TextPrimary,
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }
                            )
                            IconButton(
                                onClick = { viewModel.clearNotice() },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Đóng",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            item {
                TabRow(selectedTabIndex = mainTab, containerColor = SurfaceDark, contentColor = LimeAccent) {
                    listOf("Phân tích", "Quét", "Mô phỏng").forEachIndexed { index, title ->
                        Tab(
                            selected = mainTab == index,
                            onClick = { mainTab = index },
                            modifier = Modifier.testTag("main_tab_$index"),
                            text = { Text(title, fontWeight = FontWeight.Bold, color = if (mainTab == index) LimeAccent else TextSecondary) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            if (mainTab == TAB_SCAN) {
                item {
                    ScannerPanel(
                        bar = state.bar,
                        regimeFilter = state.regimeFilter,
                        scan = state.scan,
                        isScanning = state.isScanning,
                        progress = state.scanProgress,
                        alertsEnabled = state.alertsEnabled,
                        alertsSupported = SignalAlerts.supports(state.bar),
                        onScan = { viewModel.scanMarket() },
                        onSelect = { instId, bar ->
                            viewModel.analyzePair(instId, bar)
                            mainTab = TAB_ANALYSIS
                        },
                        onAlertsChange = { viewModel.setAlertsEnabled(it) }
                    )
                }
            }

            if (mainTab == TAB_ANALYSIS) {
                // Parameters Card
                item {
                    ParametersCard(
                        state = state,
                        onInstIdChange = { viewModel.updateInstId(it) },
                        onBarChange = { viewModel.updateBar(it) },
                        onHistoryLimitChange = { viewModel.updateHistoryLimit(it) },
                        onCapitalChange = { viewModel.updateStartCapital(it) },
                        onTpChange = { viewModel.updateTpPercent(it) },
                        onSlChange = { viewModel.updateSlPercent(it) },
                        onFeeChange = { viewModel.updateFeePercent(it) },
                        onSlippageChange = { viewModel.updateSlippagePercent(it) },
                        onRegimeFilterChange = { viewModel.updateRegimeFilter(it) },
                        onKellyMultiplierChange = { viewModel.updateKellyMultiplier(it) },
                        onSimModeChange = { viewModel.updateSimMode(it) },
                        onMaxTradesChange = { viewModel.updateMaxTrades(it) }
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }

                item {
                    TradePlanCard(
                        instId = state.instId,
                        market = state.market,
                        plan = state.tradePlan,
                        hasBacktest = state.metrics != null,
                        validationExpectancy = state.evaluation?.validation?.takeIf { it.totalTrades > 0 }?.expectancy,
                        assumedSlippage = state.slippagePercentStr.toDoubleOrNull()?.div(100.0),
                        isLoading = state.isLoadingMarket,
                        onRefresh = { viewModel.refreshMarket() }
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }

                // Kelly Metrics Stats Row
                item {
                    KellyMetricsRow(metrics = state.metrics)
                    Spacer(modifier = Modifier.height(16.dp))
                }

                state.evaluation?.let { evaluation ->
                    item {
                        EvaluationCard(
                            evaluation = evaluation,
                            monteCarlo = state.monteCarlo,
                            report = state.report,
                            impliedLeverage = state.impliedLeverage
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }

                item {
                    MarketCandlesCard(
                        candles = state.liveCandles,
                        instId = state.instId,
                        bar = state.bar,
                        isLoading = state.isCalibrating
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }

            if (mainTab == TAB_SIMULATION) {
                item {
                    PaperSessionCard(session)
                    Spacer(modifier = Modifier.height(16.dp))
                }

                // Interactive Equity Chart
                item {
                    EquityChart(
                        history = session?.equity.orEmpty(),
                        currentCapital = session?.capital ?: state.startCapital,
                        startCapital = session?.startCapital ?: state.startCapital,
                        modifier = Modifier.height(300.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }

                // Bottom Section Tabs: Trade Log vs Gemini AI Evaluation
                item {
                    ScrollableTabRow(
                        selectedTabIndex = selectedBottomTab,
                        containerColor = SurfaceDark,
                        contentColor = LimeAccent,
                        edgePadding = 0.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                            .border(1.dp, BorderDark, RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                    ) {
                        Tab(
                            selected = selectedBottomTab == 0,
                            onClick = { selectedBottomTab = 0 },
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "NHẬT KÝ LỆNH",
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.sp,
                                        fontSize = 12.sp,
                                        color = if (selectedBottomTab == 0) LimeAccent else TextSecondary
                                    )
                                    if (session?.openTrade != null) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .background(LimeAccent, CircleShape)
                                        )
                                    }
                                }
                            }
                        )
                        Tab(
                            selected = selectedBottomTab == 1,
                            onClick = { selectedBottomTab = 1 },
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        tint = if (selectedBottomTab == 1) LimeAccent else TextSecondary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "GEMINI AI EVALUATION",
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.sp,
                                        fontSize = 12.sp,
                                        color = if (selectedBottomTab == 1) LimeAccent else TextSecondary
                                    )
                                }
                            }
                        )
                    }
                }

                if (selectedBottomTab == 0) {
                    // Trade Log Tab
                    item {
                        TradeLogTabContent(
                            openTrade = session?.openTrade,
                            liveTrades = session?.trades.orEmpty()
                        )
                    }
                } else {
                    // Gemini AI Evaluation Tab
                    item {
                        AiEvaluationTabContent(
                            isAnalyzing = state.isAnalyzing,
                            analysisText = state.aiAnalysis,
                            hasTrades = session?.trades?.isNotEmpty() == true,
                            onRunAnalysis = { viewModel.runAIAnalysis() }
                        )
                    }
                }

            }

            item {
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (confirmReplace) {
        ConfirmDialog(
            title = "Bắt đầu phiên mới?",
            text = "Nhật ký ${session?.closedCount ?: 0} lệnh của phiên cũ sẽ bị xóa.",
            confirmLabel = "Bắt đầu",
            onConfirm = start,
            onDismiss = { confirmReplace = false }
        )
    }
    if (confirmStop && isRunning) {
        ConfirmDialog(
            title = "Dừng phiên mô phỏng?",
            text = "Phiên đã dừng không chạy tiếp được. Kết quả vẫn xem được cho đến khi bạn bắt đầu phiên mới.",
            confirmLabel = "Dừng",
            onConfirm = { viewModel.stopSimulation() },
            onDismiss = { confirmStop = false }
        )
    }

    if (state.showSettings) {
        SettingsDialog(
            initialGeminiApiKey = state.geminiApiKey,
            onDismiss = { viewModel.setShowSettings(false) },
            onSave = { geminiKey -> viewModel.saveSettings(geminiKey) }
        )
    }
}

@Composable
private fun ConfirmDialog(title: String, text: String, confirmLabel: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = { Text(title, color = TextPrimary) },
        text = { Text(text, color = TextSecondary) },
        confirmButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    onConfirm()
                },
                modifier = Modifier.testTag("confirm_button")
            ) { Text(confirmLabel, color = LimeAccent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy", color = TextSecondary) } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeaderSection(
    isRunning: Boolean,
    isCalibrating: Boolean,
    onOpenSettings: () -> Unit,
    onAutoCalibrate: () -> Unit,
    onStartSimulation: () -> Unit,
    onStopSimulation: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
            .background(SurfaceDark, RoundedCornerShape(12.dp))
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "CÔNG CỤ RỦI RO SPOT OKX",
                    color = TextMuted,
                    fontSize = 10.sp,
                    letterSpacing = 2.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Kelly ",
                        color = TextPrimary,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Black,
                        fontStyle = FontStyle.Italic
                    )
                    Text(
                        text = "Quant",
                        color = LimeAccent,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Black,
                        fontStyle = FontStyle.Italic
                    )
                }
            }

            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .size(44.dp)
                    .background(SurfaceVariantDark, RoundedCornerShape(8.dp))
                    .border(1.dp, BorderDark, RoundedCornerShape(8.dp))
                    .testTag("settings_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Cài đặt API",
                    tint = TextSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onAutoCalibrate,
                enabled = !isCalibrating,
                shape = RoundedCornerShape(8.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, BorderDark),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .testTag("backtest_button")
            ) {
                if (isCalibrating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = LimeAccent,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Đang tính...", fontSize = 11.sp)
                } else {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = LimeAccent
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Backtest OKX", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (!isRunning) {
                Button(
                    onClick = onStartSimulation,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LimeAccent,
                        contentColor = Color(0xFF000000)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("start_sim_button")
                ) {
                    Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Bắt đầu", fontSize = 12.sp, fontWeight = FontWeight.Black)
                }
            } else {
                Button(
                    onClick = onStopSimulation,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LossRed,
                        contentColor = Color(0xFFFFFFFF)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("stop_sim_button")
                ) {
                    Icon(imageVector = Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Dừng Giả Lập", fontSize = 12.sp, fontWeight = FontWeight.Black)
                }
            }
        }
    }
}

@Composable
private fun ParametersCard(
    state: SimulatorUiState,
    onInstIdChange: (String) -> Unit,
    onBarChange: (String) -> Unit,
    onHistoryLimitChange: (Int) -> Unit,
    onCapitalChange: (Double) -> Unit,
    onTpChange: (String) -> Unit,
    onSlChange: (String) -> Unit,
    onFeeChange: (String) -> Unit,
    onSlippageChange: (String) -> Unit,
    onRegimeFilterChange: (Boolean) -> Unit,
    onKellyMultiplierChange: (Double) -> Unit,
    onSimModeChange: (String) -> Unit,
    onMaxTradesChange: (Int) -> Unit
) {
    var expandedBar by remember { mutableStateOf(false) }
    var expandedHistoryLimit by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
            .background(SurfaceDark, RoundedCornerShape(12.dp))
            .padding(16.dp)
    ) {
        Text(
            text = "THAM SỐ CHIẾN LƯỢC",
            color = TextMuted,
            fontSize = 10.sp,
            letterSpacing = 1.5.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(12.dp))

        // Cặp & Khung thời gian
        Row(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = state.instId,
                onValueChange = onInstIdChange,
                label = { Text("Cặp Giao Dịch", fontSize = 11.sp) },
                singleLine = true,
                modifier = Modifier
                    .weight(1.2f)
                    .testTag("input_inst_id"),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = LimeAccent,
                    unfocusedBorderColor = BorderDark,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                )
            )
            Spacer(modifier = Modifier.width(10.dp))
            Box(modifier = Modifier.weight(0.8f)) {
                OutlinedButton(
                    onClick = { expandedBar = true },
                    shape = RoundedCornerShape(8.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, BorderDark),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("bar_dropdown_button")
                ) {
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                        Text("KHUNG NẾN", color = TextSecondary, fontSize = 9.sp)
                        Text(state.bar, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                    Icon(Icons.Default.ArrowDropDown, contentDescription = "Chọn khung nến", tint = LimeAccent)
                }
                DropdownMenu(
                    expanded = expandedBar,
                    onDismissRequest = { expandedBar = false },
                    modifier = Modifier.background(SurfaceDark)
                ) {
                    OkxIntervals.supportedBars.forEach { b ->
                        DropdownMenuItem(
                            modifier = Modifier.testTag("bar_option_$b"),
                            text = { Text(b, color = TextPrimary) },
                            onClick = {
                                onBarChange(b)
                                expandedBar = false
                            }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Box(modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { expandedHistoryLimit = true },
                shape = RoundedCornerShape(8.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, BorderDark),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
                modifier = Modifier.fillMaxWidth().height(56.dp).testTag("history_limit_dropdown_button")
            ) {
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                    Text("SỐ NẾN BACKTEST", color = TextSecondary, fontSize = 9.sp)
                    Text("${state.historyLimit} nến", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                Icon(Icons.Default.ArrowDropDown, contentDescription = "Chọn số nến lịch sử", tint = LimeAccent)
            }
            DropdownMenu(
                expanded = expandedHistoryLimit,
                onDismissRequest = { expandedHistoryLimit = false },
                modifier = Modifier.background(SurfaceDark)
            ) {
                HISTORY_LIMIT_OPTIONS.forEach { count ->
                    DropdownMenuItem(
                        modifier = Modifier.testTag("history_limit_option_$count"),
                        text = { Text("${count} nến", color = TextPrimary) },
                        onClick = {
                            onHistoryLimitChange(count)
                            expandedHistoryLimit = false
                        }
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))

        // Vốn ban đầu (USD)
        OutlinedTextField(
            value = if (state.startCapital > 0) state.startCapital.toInt().toString() else "",
            onValueChange = { str -> onCapitalChange(str.toDoubleOrNull() ?: 0.0) },
            label = { Text("Vốn Ban Đầu (A - USD)", fontSize = 11.sp) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("input_start_capital"),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = LimeAccent,
                unfocusedBorderColor = BorderDark,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary
            )
        )

        Spacer(modifier = Modifier.height(10.dp))

        // TP & SL
        Row(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = state.tpPercentStr,
                onValueChange = onTpChange,
                label = { Text("Take Profit (%)", fontSize = 11.sp) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("input_tp"),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = LimeAccent,
                    unfocusedBorderColor = BorderDark,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                )
            )
            Spacer(modifier = Modifier.width(10.dp))
            OutlinedTextField(
                value = state.slPercentStr,
                onValueChange = onSlChange,
                label = { Text("Stop Loss (%)", fontSize = 11.sp) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("input_sl"),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = LimeAccent,
                    unfocusedBorderColor = BorderDark,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                )
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Chi phí giao dịch
        Row(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = state.feePercentStr,
                onValueChange = onFeeChange,
                label = { Text("Phí mỗi chiều (%)", fontSize = 11.sp) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("input_fee"),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = LimeAccent,
                    unfocusedBorderColor = BorderDark,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                )
            )
            Spacer(modifier = Modifier.width(10.dp))
            OutlinedTextField(
                value = state.slippagePercentStr,
                onValueChange = onSlippageChange,
                label = { Text("Trượt giá mỗi chiều (%)", fontSize = 11.sp) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("input_slippage"),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = LimeAccent,
                    unfocusedBorderColor = BorderDark,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                )
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(
                    value = state.regimeFilter,
                    role = Role.Switch,
                    onValueChange = onRegimeFilterChange
                )
                .testTag("regime_filter_switch"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Lọc theo regime", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text("Chỉ vào lệnh khi thị trường đi ngang; cần hơn 200 nến", color = TextSecondary, fontSize = 11.sp)
            }
            Switch(checked = state.regimeFilter, onCheckedChange = null)
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Chế độ chạy & N lệnh
        Row(modifier = Modifier.fillMaxWidth()) {
            DropdownField(
                label = "CHẾ ĐỘ CHẠY",
                selected = state.simMode,
                options = listOf("continuous" to "Liên tục", "single" to "1 lệnh", "limited" to "N lệnh"),
                onSelect = onSimModeChange,
                modifier = Modifier.weight(1.2f).testTag("sim_mode_dropdown")
            )

            Spacer(modifier = Modifier.width(10.dp))

            OutlinedTextField(
                value = state.maxTrades.toString(),
                onValueChange = { onMaxTradesChange(it.toIntOrNull() ?: 1) },
                label = { Text("Số Lệnh (N)", fontSize = 11.sp) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                enabled = state.simMode == "limited",
                singleLine = true,
                modifier = Modifier
                    .weight(0.8f)
                    .testTag("input_max_trades"),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = LimeAccent,
                    unfocusedBorderColor = BorderDark,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                )
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Mức độ Kelly Multiplier
        DropdownField(
            label = "MỨC KELLY",
            selected = state.kellyMultiplier,
            options = listOf(0.25 to "0.25x (thận trọng)", 0.5 to "0.5x (Half Kelly)", 1.0 to "1.0x (Full Kelly, rủi ro cao)"),
            onSelect = onKellyMultiplierChange,
            modifier = Modifier.fillMaxWidth().testTag("kelly_multiplier_dropdown")
        )
    }
}

@Composable
private fun <T> DropdownField(
    label: String,
    selected: T,
    options: List<Pair<T, String>>,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        OutlinedButton(
            onClick = { expanded = true },
            shape = RoundedCornerShape(8.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, BorderDark),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) {
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                Text(label, color = TextSecondary, fontSize = 9.sp)
                Text(
                    options.firstOrNull { it.first == selected }?.second ?: selected.toString(),
                    color = TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = LimeAccent)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, modifier = Modifier.background(SurfaceDark)) {
            options.forEach { (value, text) ->
                DropdownMenuItem(
                    text = { Text(text, color = TextPrimary) },
                    onClick = {
                        onSelect(value)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun MarketCandlesCard(
    candles: List<com.example.okxkelly.data.model.Candle>,
    instId: String,
    bar: String,
    isLoading: Boolean
) {
    val utcFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm 'UTC'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") } }
    val priceFormat = remember { DecimalFormat("0.########", DecimalFormatSymbols(Locale.US)) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
            .background(SurfaceDark, RoundedCornerShape(12.dp))
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("DỮ LIỆU NẾN OKX", color = LimeAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.weight(1f))
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp).semantics { contentDescription = "Đang tải nến OKX" },
                    color = LimeAccent,
                    strokeWidth = 2.dp
                )
            } else if (candles.isNotEmpty()) {
                Text("${candles.size} nến đóng", color = TextSecondary, fontSize = 10.sp)
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        if (candles.isEmpty()) {
            Text(
                text = if (isLoading) "Đang yêu cầu dữ liệu công khai $instId · $bar…" else "Chưa có dữ liệu. Nhấn Backtest OKX để tải nến; không cần nhập OKX API key/secret.",
                color = TextSecondary,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
        } else {
            Text("$instId · $bar · ${candles.size} nến xác nhận", color = TextSecondary, fontSize = 10.sp)
            Spacer(modifier = Modifier.height(6.dp))
            candles.asReversed().take(5).forEach { candle ->
                Text(
                    text = utcFormat.format(Date(candle.timestamp)),
                    color = TextMuted,
                    fontSize = 11.sp
                )
                Text(
                    text = "Mở ${priceFormat.format(candle.open)}  Cao ${priceFormat.format(candle.high)}\nThấp ${priceFormat.format(candle.low)}  Đóng ${priceFormat.format(candle.close)}",
                    color = TextPrimary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(modifier = Modifier.height(5.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KellyMetricsRow(metrics: com.example.okxkelly.data.model.SimMetrics?) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
            .background(SurfaceDark, RoundedCornerShape(12.dp))
            .padding(16.dp)
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            maxItemsInEachRow = 2,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = metrics?.let { "Tỷ lệ thắng · ${it.totalTrades} lệnh" } ?: "Tỷ lệ thắng", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = metrics?.let { String.format(Locale.US, "%.1f%%", it.winRate * 100) } ?: "--", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "R:R · lãi/lỗ", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = metrics?.let { String.format(Locale.US, "%.2f", it.b) } ?: "--", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "Kelly co theo mẫu", color = LimeAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = metrics?.let { String.format(Locale.US, "%.2f%%", it.kellyFraction * 100) } ?: "--", color = LimeAccent, fontSize = 20.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "Lãi TB mỗi lệnh", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = metrics?.let { signedPercent(it.expectancy, 2) } ?: "--",
                    color = metrics?.let { if (it.expectancy > 0.0) WinGreen else LossRed } ?: TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
private fun TradeLogTabContent(
    openTrade: com.example.okxkelly.data.model.Trade?,
    liveTrades: List<com.example.okxkelly.data.model.Trade>
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, BorderDark, RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp))
            .background(SurfaceDark, RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp))
            .padding(16.dp)
    ) {
        if (openTrade != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(LimeAccent.copy(alpha = 0.12f), RoundedCornerShape(8.dp))
                    .border(1.dp, LimeAccent.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(LimeAccent, CircleShape)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Đang mở lệnh mua giả lập ở giá ${price(openTrade.entryPrice)}",
                    color = LimeAccent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        if (liveTrades.isEmpty() && openTrade == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "CHƯA CÓ LỆNH NÀO ĐƯỢC THỰC HIỆN",
                    color = TextMuted,
                    fontSize = 11.sp,
                    letterSpacing = 1.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                liveTrades.forEach { trade ->
                    TradeLogItem(trade = trade)
                }
            }
        }
    }
}

@Composable
private fun AiEvaluationTabContent(
    isAnalyzing: Boolean,
    analysisText: String?,
    hasTrades: Boolean,
    onRunAnalysis: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, BorderDark, RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp))
            .background(SurfaceDark, RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp))
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "GEMINI AI ANALYSIS",
                color = LimeAccent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )

            Button(
                onClick = onRunAnalysis,
                enabled = !isAnalyzing,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = LimeAccent,
                    contentColor = Color(0xFF000000),
                    disabledContainerColor = SurfaceVariantDark,
                    disabledContentColor = TextMuted
                ),
                modifier = Modifier.testTag("ai_analyze_button")
            ) {
                if (isAnalyzing) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), color = Color.Black, strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Đang phân tích...", fontSize = 11.sp)
                } else {
                    Icon(imageVector = Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Phân tích Kết quả", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (!hasTrades && !isAnalyzing) {
            Text(
                text = "Gemini chỉ phân tích các lệnh đã đóng. Hãy backtest, bắt đầu mô phỏng và chờ có ít nhất 1 lệnh đóng; Gemini key không cần cho backtest OKX.",
                color = TextSecondary,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
            Spacer(modifier = Modifier.height(10.dp))
        }
        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(color = BorderDark)
        Spacer(modifier = Modifier.height(14.dp))

        if (analysisText.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 32.dp, horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (hasTrades) "Nhấn 'Phân tích Kết quả' để Gemini nhận xét các giao dịch đã đóng." else "Chưa có giao dịch đã đóng. Backtest OKX không cần API key; Gemini chỉ chạy sau khi có kết quả mô phỏng.",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        } else {
            Surface(
                color = SurfaceVariantDark.copy(alpha = 0.6f),
                shape = RoundedCornerShape(8.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, BorderDark)
            ) {
                Text(
                    text = analysisText,
                    color = TextPrimary,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    }
}
