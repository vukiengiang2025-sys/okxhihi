package com.example.okxkelly.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.okxkelly.ui.components.OnboardingDialog
import com.example.okxkelly.ui.components.PairPickerDialog
import com.example.okxkelly.ui.components.SettingsDialog
import com.example.okxkelly.ui.theme.BgColor
import com.example.okxkelly.ui.theme.SurfaceColor
import com.example.okxkelly.ui.theme.TextPrimary
import com.example.okxkelly.ui.theme.TextSecondary

private val AppTab.icon
    get() = when (this) {
        AppTab.ANALYSIS -> Icons.Default.Analytics
        AppTab.SCAN -> Icons.Default.Search
        AppTab.PAPER -> Icons.Default.PlayCircle
        AppTab.ALERTS -> Icons.Default.Notifications
    }

private enum class PairTarget { ANALYSIS, PRICE_ALERT }

@Composable
fun SimulatorScreen(viewModel: SimulatorViewModel, state: SimulatorUiState, link: AppLink?, onLinkFollowed: () -> Unit) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(AppTab.ANALYSIS) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showGuide by rememberSaveable { mutableStateOf(false) }
    var pickingPairFor by rememberSaveable { mutableStateOf<PairTarget?>(null) }
    var alertPair by rememberSaveable { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(viewModel::restoreBackup) }
    val askToNotify = rememberNotificationPermission()
    val shareRequest by viewModel.shareRequest.collectAsStateWithLifecycle()

    LaunchedEffect(link) {
        if (link != null) {
            tab = link.tab
            viewModel.open(link)
            onLinkFollowed()
        }
    }
    LaunchedEffect(state.userNotice) {
        state.userNotice?.let {
            snackbar.showSnackbar(it, withDismissAction = true, duration = SnackbarDuration.Long)
            viewModel.clearNotice()
        }
    }
    LaunchedEffect(shareRequest) {
        shareRequest?.let {
            Sharing.open(context, it.file, it.mimeType)
            viewModel.shareHandled()
        }
    }
    LaunchedEffect(tab, pickingPairFor) {
        // Alerts compare the target with the current price, and the picker lists prices.
        if (tab == AppTab.ALERTS || pickingPairFor != null) viewModel.loadPairs()
    }

    Scaffold(
        containerColor = BgColor,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Row(modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Kelly Quant", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                IconButton(onClick = { showSettings = true }, modifier = Modifier.testTag("settings_button")) {
                    Icon(Icons.Default.Settings, contentDescription = "Cài đặt", tint = TextSecondary)
                }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = SurfaceColor) {
                AppTab.entries.forEach { item ->
                    NavigationBarItem(
                        selected = tab == item,
                        onClick = { tab = item },
                        icon = { Icon(item.icon, contentDescription = null) },
                        label = { Text(item.label) },
                        modifier = Modifier.testTag("tab_${item.name}")
                    )
                }
            }
        }
    ) { padding ->
        val content = Modifier.padding(padding).consumeWindowInsets(padding).imePadding()
        when (tab) {
            AppTab.ANALYSIS -> AnalysisTab(
                state = state,
                onConfigChange = viewModel::updateConfig,
                onPickPair = { pickingPairFor = PairTarget.ANALYSIS },
                onRunBacktest = viewModel::runBacktest,
                onRefreshMarket = viewModel::refreshMarket,
                onStartSession = {
                    // The session runs either way; permission only decides whether its trades are announced.
                    viewModel.startSession()
                    askToNotify { }
                    tab = AppTab.PAPER
                },
                onTryExits = viewModel::tryExits,
                onUseExits = viewModel::useExits,
                onCheckPairs = viewModel::checkOtherPairs,
                modifier = content
            )
            AppTab.SCAN -> ScanTab(
                state = state,
                onScan = viewModel::scanMarket,
                onSelect = { instId, bar ->
                    viewModel.analyze(instId, bar)
                    tab = AppTab.ANALYSIS
                },
                onToggleWatch = viewModel::toggleWatch,
                onConfigChange = viewModel::updateConfig,
                modifier = content
            )
            AppTab.PAPER -> PaperTab(
                state = state,
                onSelect = viewModel::selectSession,
                onStop = viewModel::stopSession,
                onDelete = viewModel::deleteSession,
                onShareCsv = viewModel::shareCsv,
                onShareImage = viewModel::shareImage,
                onSaveNote = viewModel::saveNote,
                onReuse = { session ->
                    viewModel.reuseSettings(session)
                    tab = AppTab.ANALYSIS
                },
                onAnalyze = { session -> if (state.geminiApiKey.isBlank()) showSettings = true else viewModel.analyzeWithGemini(session) },
                modifier = content
            )
            AppTab.ALERTS -> AlertsTab(
                state = state,
                priceAlertPair = alertPair ?: state.config.instId,
                onPickPair = { pickingPairFor = PairTarget.PRICE_ALERT },
                onSignalAlertsChange = { on -> if (on) askToNotify { viewModel.setAlertsEnabled(true) } else viewModel.setAlertsEnabled(false) },
                onWeeklyReportChange = { on -> if (on) askToNotify { viewModel.setWeeklyReport(true) } else viewModel.setWeeklyReport(false) },
                onAddPriceAlert = { instId, price, repeats -> askToNotify { viewModel.addPriceAlert(instId, price, repeats) } },
                onQuietNightsChange = { on -> viewModel.updateConfig { it.copy(quietNights = on) } },
                onDeletePriceAlert = viewModel::deletePriceAlert,
                modifier = content
            )
        }
    }

    pickingPairFor?.let { target ->
        PairPickerDialog(
            pairs = state.pairs,
            watchlist = state.config.watchlist,
            onSelect = { instId ->
                pickingPairFor = null
                if (target == PairTarget.ANALYSIS) viewModel.updateConfig { it.copy(instId = instId) } else alertPair = instId
            },
            onToggleWatch = viewModel::toggleWatch,
            onDismiss = { pickingPairFor = null }
        )
    }
    if (showSettings) {
        SettingsDialog(
            theme = state.config.theme,
            geminiApiKey = state.geminiApiKey,
            onThemeChange = { theme -> viewModel.updateConfig { it.copy(theme = theme) } },
            onSaveGeminiKey = viewModel::saveGeminiKey,
            onShowGuide = {
                showSettings = false
                showGuide = true
            },
            onBackup = {
                showSettings = false
                viewModel.shareBackup()
            },
            onRestore = {
                showSettings = false
                // Some file managers report JSON as plain or binary data.
                openBackup.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
            },
            onDismiss = { showSettings = false }
        )
    }
    if (showGuide || !state.config.onboarded) {
        OnboardingDialog(
            onDone = {
                showGuide = false
                viewModel.updateConfig { it.copy(onboarded = true) }
            }
        )
    }
}

/** Returns a function that asks for the notification permission where Android needs it, then runs the action either way. */
@Composable
private fun rememberNotificationPermission(): (() -> Unit) -> Unit {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        pending?.invoke()
        pending = null
    }
    return { action ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pending = action
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            action()
        }
    }
}
