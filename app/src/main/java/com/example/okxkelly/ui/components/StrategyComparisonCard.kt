package com.example.okxkelly.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.okxkelly.data.model.SimMetrics
import com.example.okxkelly.domain.EntryStrategy
import com.example.okxkelly.domain.StrategyComparison
import com.example.okxkelly.ui.theme.Accent
import com.example.okxkelly.ui.theme.BorderColor
import com.example.okxkelly.ui.theme.LossRed
import com.example.okxkelly.ui.theme.TextPrimary
import com.example.okxkelly.ui.theme.TextSecondary
import com.example.okxkelly.ui.theme.WinGreen

/** Every strategy on the same candles, costs and TP/SL. Tapping a row switches to it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StrategyComparisonCard(
    rows: List<StrategyComparison>,
    selected: EntryStrategy,
    onSelect: (EntryStrategy) -> Unit,
    modifier: Modifier = Modifier
) {
    Panel(modifier) {
        SectionTitle("So sánh chiến lược")
        Caption("Lãi trung bình mỗi lệnh sau phí, cùng dữ liệu và TP/SL. Chạm để đổi chiến lược.")
        rows.forEach { row ->
            val isSelected = row.strategy == selected
            HorizontalDivider(modifier = Modifier.padding(top = 8.dp), color = BorderColor)
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !isSelected, role = Role.Button) { onSelect(row.strategy) }
                    .padding(vertical = 10.dp)
                    .testTag("strategy_${row.strategy.name}"),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.padding(end = 8.dp)) {
                    Text(
                        row.strategy.label,
                        color = if (isSelected) Accent else TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (isSelected) Caption("Đang chọn")
                }
                Column(horizontalAlignment = Alignment.End) {
                    MetricsLine("70% đầu", row.training)
                    MetricsLine("30% sau", row.validation)
                }
            }
        }
        Caption("Chọn chiến lược chỉ vì nó thắng trên phần 30% sau cũng là overfit. Hãy chạy mô phỏng để kiểm tra lại.")
    }
}

@Composable
internal fun MetricsLine(label: String, metrics: SimMetrics) {
    val hasTrades = metrics.totalTrades > 0
    Row {
        Text("$label  ", color = TextSecondary, fontSize = 12.sp)
        Text(
            if (hasTrades) "${signedPercent(metrics.expectancy, 2)} · ${metrics.totalTrades} lệnh" else "0 lệnh",
            color = if (!hasTrades) TextSecondary else if (metrics.expectancy > 0.0) WinGreen else LossRed,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}
