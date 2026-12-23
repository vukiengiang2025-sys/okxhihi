package com.example.okxkelly.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.okxkelly.alerts.BackgroundMonitor
import com.example.okxkelly.alerts.scanScope
import com.example.okxkelly.data.SCAN_PAIR_COUNT
import com.example.okxkelly.ui.components.Caption
import com.example.okxkelly.ui.components.Panel
import com.example.okxkelly.ui.components.PriceAlertsPanel
import com.example.okxkelly.ui.components.SectionTitle
import com.example.okxkelly.ui.components.SwitchRow

@Composable
fun AlertsTab(
    state: SimulatorUiState,
    priceAlertPair: String,
    onPickPair: () -> Unit,
    onSignalAlertsChange: (Boolean) -> Unit,
    onWeeklyReportChange: (Boolean) -> Unit,
    onAddPriceAlert: (instId: String, price: String) -> Unit,
    onDeletePriceAlert: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val config = state.config
    LazyColumn(modifier = modifier.fillMaxSize(), contentPadding = TAB_PADDING, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Panel {
                SectionTitle("Thông báo tự động")
                val supported = BackgroundMonitor.supportsSignals(config.bar)
                val scope = config.scanScope?.let { "${it.size} cặp theo dõi" } ?: "$SCAN_PAIR_COUNT cặp lớn nhất"
                SwitchRow(
                    title = "Khi có tín hiệu mua",
                    caption = if (supported) "$scope · ${config.bar} · ${config.strategy.label}" else "Cần khung nến từ 15m trở lên, đang chọn ${config.bar}",
                    checked = config.alertsEnabled,
                    onChange = onSignalAlertsChange,
                    tag = "alerts_switch",
                    enabled = supported || config.alertsEnabled
                )
                SwitchRow(
                    title = "Báo cáo tuần",
                    caption = "Mỗi 7 ngày, tóm tắt các phiên mô phỏng",
                    checked = config.weeklyReport,
                    onChange = onWeeklyReportChange,
                    tag = "weekly_switch"
                )
                Caption("Android có thể gửi thông báo trễ khi máy tiết kiệm pin. Kết quả mô phỏng không bị ảnh hưởng.")
            }
        }
        item {
            PriceAlertsPanel(
                instId = priceAlertPair,
                currentPrice = state.pairs.firstOrNull { it.instId == priceAlertPair }?.last?.toDoubleOrNull(),
                alerts = state.priceAlerts,
                onPickPair = onPickPair,
                onAdd = { onAddPriceAlert(priceAlertPair, it) },
                onDelete = onDeletePriceAlert
            )
        }
    }
}
