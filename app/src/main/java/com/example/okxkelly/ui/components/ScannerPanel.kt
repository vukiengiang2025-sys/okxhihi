package com.example.okxkelly.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.okxkelly.data.SCAN_PAIR_COUNT
import com.example.okxkelly.data.ScanResult
import com.example.okxkelly.data.ScanRow
import com.example.okxkelly.domain.EntryStrategy
import com.example.okxkelly.domain.SignalState
import com.example.okxkelly.ui.theme.Accent
import com.example.okxkelly.ui.theme.BorderColor
import com.example.okxkelly.ui.theme.LossRed
import com.example.okxkelly.ui.theme.TextPrimary
import com.example.okxkelly.ui.theme.TextSecondary
import com.example.okxkelly.ui.theme.WinGreen
import java.util.Locale

/** Scans the most traded pairs, or the watchlist, with the current strategy settings. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScannerPanel(
    bar: String,
    regimeFilter: Boolean,
    strategy: EntryStrategy,
    scan: ScanResult?,
    isScanning: Boolean,
    progress: String?,
    watchlist: Set<String>,
    scanWatchlist: Boolean,
    onScan: () -> Unit,
    onSelect: (instId: String, bar: String) -> Unit,
    onToggleWatch: (String) -> Unit,
    onScanWatchlistChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Panel(modifier) {
        SectionTitle("Quét tín hiệu mua · $bar")
        Caption(
            (if (scanWatchlist && watchlist.isNotEmpty()) "Danh sách theo dõi" else "$SCAN_PAIR_COUNT cặp USDT giao dịch nhiều nhất trên OKX") + ", chiến lược ${strategy.label}" +
                if (!regimeFilter) "." else if (strategy.followsTrend) ", chỉ khi có xu hướng." else ", chỉ khi đi ngang."
        )
        Spacer(modifier = Modifier.height(10.dp))
        PrimaryButton(
            if (isScanning) "Đang quét ${progress.orEmpty()}" else "Quét ngay",
            onClick = onScan,
            enabled = !isScanning,
            modifier = Modifier.fillMaxWidth().testTag("scan_button")
        )
        SwitchRow(
            title = "Chỉ quét danh sách theo dõi",
            caption = if (watchlist.isEmpty()) "Nhấn ngôi sao cạnh một cặp để thêm vào danh sách." else "${watchlist.size} cặp đang theo dõi",
            checked = scanWatchlist,
            onChange = onScanWatchlistChange,
            tag = "scan_watchlist_switch",
            enabled = watchlist.isNotEmpty() || scanWatchlist
        )

        if (scan != null) {
            val signals = scan.rows.count { it.reading.state == SignalState.BUY }
            Text(
                if (signals > 0) "$signals cặp có tín hiệu mua (${scan.bar})" else "Chưa cặp nào có tín hiệu mua (${scan.bar})",
                color = TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            Caption("Chạm vào một cặp để backtest và tính khối lượng.")
            var order by rememberSaveable { mutableStateOf(ScanOrder.SIGNAL) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ScanOrder.entries.forEach { option ->
                    FilterChip(selected = order == option, onClick = { order = option }, label = { Text(option.label) })
                }
            }
            order.sort(scan.rows).forEach { row ->
                HorizontalDivider(modifier = Modifier.padding(top = 8.dp), color = BorderColor)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ScanRowItem(row, Modifier.weight(1f)) { onSelect(row.instId, scan.bar) }
                    WatchButton(row.instId, row.instId in watchlist) { onToggleWatch(row.instId) }
                }
            }
            if (scan.failedPairs.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Caption("Không đọc được: ${scan.failedPairs.joinToString()}")
            }
        }
    }
}

/** [SIGNAL] keeps the order of the scan itself. */
internal enum class ScanOrder(val label: String) {
    SIGNAL("Tín hiệu"), CHANGE("Tăng 24h"), VOLUME("Khối lượng");

    fun sort(rows: List<ScanRow>): List<ScanRow> = when (this) {
        SIGNAL -> rows
        CHANGE -> rows.sortedByDescending { it.change24h ?: Double.NEGATIVE_INFINITY }
        VOLUME -> rows.sortedByDescending { it.quoteVolume24h }
    }
}

@Composable
private fun ScanRowItem(row: ScanRow, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier = modifier.clickable(onClick = onClick).padding(top = 10.dp, bottom = 2.dp),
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
                SignalState.OVERSOLD -> "Quá bán" to Accent
                SignalState.FILTERED -> "Bị lọc" to TextSecondary
                SignalState.NONE -> "Chưa có" to TextSecondary
            }
            Text(label, color = color, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(String.format(Locale.US, "RSI %.1f", row.reading.rsi), color = TextSecondary, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
        }
    }
}
