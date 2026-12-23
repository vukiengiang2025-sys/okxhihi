package com.example.okxkelly.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.okxkelly.data.StrategyConfig
import com.example.okxkelly.ui.components.ScannerPanel

@Composable
fun ScanTab(
    state: SimulatorUiState,
    onScan: () -> Unit,
    onSelect: (instId: String, bar: String) -> Unit,
    onToggleWatch: (String) -> Unit,
    onConfigChange: ((StrategyConfig) -> StrategyConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(modifier = modifier.fillMaxSize(), contentPadding = TAB_PADDING) {
        item {
            ScannerPanel(
                bar = state.config.bar,
                regimeFilter = state.config.regimeFilter,
                strategy = state.config.strategy,
                scan = state.scan,
                isScanning = state.isScanning,
                progress = state.scanProgress,
                watchlist = state.config.watchlist,
                scanWatchlist = state.config.scanWatchlist,
                onScan = onScan,
                onSelect = onSelect,
                onToggleWatch = onToggleWatch,
                onScanWatchlistChange = { on -> onConfigChange { it.copy(scanWatchlist = on) } }
            )
        }
    }
}
