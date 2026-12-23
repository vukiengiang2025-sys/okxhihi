package com.example.okxkelly.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.okxkelly.alerts.BackgroundMonitor
import com.example.okxkelly.alerts.scanScope
import com.example.okxkelly.data.SCAN_PAIR_COUNT
import com.example.okxkelly.ui.components.Caption
import com.example.okxkelly.ui.components.Panel
import com.example.okxkelly.ui.components.PriceAlertsPanel
import com.example.okxkelly.ui.components.SecondaryButton
import com.example.okxkelly.ui.components.SectionTitle
import com.example.okxkelly.ui.components.SwitchRow

@Composable
fun AlertsTab(
    state: SimulatorUiState,
    priceAlertPair: String,
    onPickPair: () -> Unit,
    onSignalAlertsChange: (Boolean) -> Unit,
    onWeeklyReportChange: (Boolean) -> Unit,
    onAddPriceAlert: (instId: String, price: String, repeats: Boolean) -> Unit,
    onQuietNightsChange: (Boolean) -> Unit,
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
                SwitchRow(
                    title = "Yên lặng ban đêm",
                    caption = "Từ 22:00 đến 7:00 thông báo vẫn đến nhưng không kêu, không rung",
                    checked = config.quietNights,
                    onChange = onQuietNightsChange,
                    tag = "quiet_switch"
                )
                Caption("Android có thể gửi thông báo trễ khi máy tiết kiệm pin. Kết quả mô phỏng không bị ảnh hưởng.")
                BatteryButton()
            }
        }
        item {
            PriceAlertsPanel(
                instId = priceAlertPair,
                currentPrice = state.pairs.firstOrNull { it.instId == priceAlertPair }?.last?.toDoubleOrNull(),
                alerts = state.priceAlerts,
                onPickPair = onPickPair,
                onAdd = { price, repeats -> onAddPriceAlert(priceAlertPair, price, repeats) },
                onDelete = onDeletePriceAlert
            )
        }
    }
}

/** Leads to the system list where the user can exempt the app. Hidden once that is done. */
@Composable
private fun BatteryButton() {
    val context = LocalContext.current
    var isExempt by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        isExempt = context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
        onPauseOrDispose { }
    }
    if (isExempt) return
    Spacer(modifier = Modifier.height(8.dp))
    SecondaryButton(
        "Cho app chạy nền đúng giờ hơn",
        onClick = {
            try {
                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (_: ActivityNotFoundException) {
                context.startActivity(Intent(Settings.ACTION_SETTINGS))
            }
        },
        modifier = Modifier.fillMaxWidth()
    )
    Caption("Trong danh sách mở ra, tìm app này và chọn không tối ưu hóa pin.")
}
