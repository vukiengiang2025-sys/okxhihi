package com.example.okxkelly.ui.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.okxkelly.data.ScanResult
import com.example.okxkelly.data.ScanRow
import com.example.okxkelly.domain.EntryStrategy
import com.example.okxkelly.domain.SignalState
import com.example.okxkelly.ui.theme.BorderDark
import com.example.okxkelly.ui.theme.LimeAccent
import com.example.okxkelly.ui.theme.LossRed
import com.example.okxkelly.ui.theme.TextPrimary
import com.example.okxkelly.ui.theme.TextSecondary
import com.example.okxkelly.ui.theme.WinGreen
import java.util.Locale

/** Scans the most traded pairs with the current strategy settings and controls background alerts. */
@Composable
fun ScannerPanel(
    bar: String,
    regimeFilter: Boolean,
    strategy: EntryStrategy,
    scan: ScanResult?,
    isScanning: Boolean,
    progress: String?,
    alertsEnabled: Boolean,
    alertsSupported: Boolean,
    onScan: () -> Unit,
    onSelect: (instId: String, bar: String) -> Unit,
    onAlertsChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onAlertsChange(true) }
    Panel(modifier) {
        SectionTitle("QUÉT TÍN HIỆU · $bar")
        Caption(
            "15 cặp USDT giao dịch nhiều nhất trên OKX, theo chiến lược ${strategy.label}" +
                if (!regimeFilter) "." else if (strategy.followsTrend) ", chỉ khi có xu hướng." else ", chỉ khi đi ngang."
        )
        Spacer(modifier = Modifier.height(10.dp))
        Button(
            onClick = onScan,
            enabled = !isScanning,
            colors = ButtonDefaults.buttonColors(containerColor = LimeAccent, contentColor = Color.Black),
            modifier = Modifier.fillMaxWidth().testTag("scan_button")
        ) {
            Text(if (isScanning) "Đang quét ${progress.orEmpty()}" else "Quét ngay", fontWeight = FontWeight.Bold)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(value = alertsEnabled, enabled = alertsSupported || alertsEnabled, role = Role.Switch) { enable ->
                    if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        onAlertsChange(enable)
                    }
                }
                .padding(vertical = 12.dp)
                .testTag("alerts_switch"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Cảnh báo khi có tín hiệu", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Caption(
                    if (alertsSupported) "Tự quét khoảng 15 phút một lần, kể cả khi đóng app."
                    else "Cần khung nến từ 15m trở lên."
                )
            }
            Switch(checked = alertsEnabled, onCheckedChange = null, enabled = alertsSupported || alertsEnabled)
        }

        if (scan != null) {
            val signals = scan.rows.count { it.reading.state == SignalState.BUY }
            Text(
                if (signals > 0) "$signals cặp có tín hiệu mua (${scan.bar})" else "Chưa cặp nào có tín hiệu mua (${scan.bar})",
                color = TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            Caption("Chạm vào một cặp để backtest và tính khối lượng.")
            scan.rows.forEach { row ->
                HorizontalDivider(modifier = Modifier.padding(top = 8.dp), color = BorderDark)
                ScanRowItem(row) { onSelect(row.instId, scan.bar) }
            }
            if (scan.failedPairs.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Caption("Không đọc được: ${scan.failedPairs.joinToString()}")
            }
        }
    }
}

@Composable
private fun ScanRowItem(row: ScanRow, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(top = 10.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(row.instId, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Row {
                Text(price(row.price), color = TextSecondary, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                row.change24h?.let {
                    Text("  ${signedPercent(it)}", color = if (it >= 0.0) WinGreen else LossRed, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                }
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            val (label, color) = when (row.reading.state) {
                SignalState.BUY -> "Tín hiệu mua" to WinGreen
                SignalState.OVERSOLD -> "Quá bán" to LimeAccent
                SignalState.FILTERED -> "Bị lọc" to TextSecondary
                SignalState.NONE -> "Chưa có" to TextSecondary
            }
            Text(label, color = color, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(String.format(Locale.US, "RSI %.1f", row.reading.rsi), color = TextSecondary, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
        }
    }
}
