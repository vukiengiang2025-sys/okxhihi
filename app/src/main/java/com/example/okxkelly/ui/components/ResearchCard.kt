package com.example.okxkelly.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.okxkelly.domain.ExitGrid
import com.example.okxkelly.domain.ExitGridRow
import com.example.okxkelly.ui.PairCheck
import com.example.okxkelly.ui.theme.BorderColor
import com.example.okxkelly.ui.theme.LossRed
import com.example.okxkelly.ui.theme.TextPrimary
import com.example.okxkelly.ui.theme.WinGreen

private const val GRID_ROWS = 5

/** Tries other TP/SL pairs on the same candles. Tapping a row uses it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExitGridCard(rows: List<ExitGridRow>?, isRunning: Boolean, onRun: () -> Unit, onUse: (ExitGridRow) -> Unit, modifier: Modifier = Modifier) {
    Panel(modifier) {
        SectionTitle("Thử TP/SL khác")
        Caption("Thử 25 cặp TP/SL trên cùng dữ liệu, xếp hạng chỉ theo 70% đầu.")
        Spacer(modifier = Modifier.height(8.dp))
        SecondaryButton(
            if (isRunning) "Đang thử…" else "Thử 25 cặp TP/SL", onClick = onRun, enabled = !isRunning,
            modifier = Modifier.fillMaxWidth().testTag("exit_grid_button")
        )
        if (rows == null) return@Panel
        if (rows.isEmpty()) {
            Caption("Không cặp nào có đủ ${ExitGrid.MIN_TRAINING_TRADES} lệnh ở 70% đầu. Hãy tăng số nến.", Modifier.padding(top = 8.dp))
            return@Panel
        }
        rows.take(GRID_ROWS).forEach { row ->
            HorizontalDivider(modifier = Modifier.padding(top = 8.dp), color = BorderColor)
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = "Dùng TP/SL này", role = Role.Button) { onUse(row) }
                    .padding(vertical = 8.dp)
                    .testTag("exit_row"),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "TP ${percent(row.tpRatio, 1)} · SL ${percent(row.slRatio, 1)}",
                    color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 8.dp)
                )
                Column(horizontalAlignment = Alignment.End) {
                    MetricsLine("70% đầu", row.training)
                    MetricsLine("30% sau", row.validation)
                }
            }
        }
        Caption("Chạm một dòng để dùng. Thử nhiều cặp thì luôn có cặp trông đẹp nhờ may rủi; chỉ tin khi 30% sau cũng có lãi.")
    }
}

/** Runs the same settings on other pairs: an edge that exists on one pair only is probably luck. */
@Composable
fun PairCheckCard(check: PairCheck?, progress: String?, onRun: () -> Unit, modifier: Modifier = Modifier) {
    Panel(modifier) {
        SectionTitle("Thử trên cặp khác")
        Caption("Chạy đúng thông số này trên 8 cặp giao dịch nhiều nhất khác. Lợi thế thật thường có ở nhiều cặp.")
        Spacer(modifier = Modifier.height(8.dp))
        SecondaryButton(
            if (progress != null) "Đang thử $progress" else "Thử trên 8 cặp", onClick = onRun, enabled = progress == null,
            modifier = Modifier.fillMaxWidth().testTag("pair_check_button")
        )
        if (check == null) return@Panel
        val traded = check.rows.filter { it.metrics.totalTrades > 0 }
        val winning = traded.count { it.metrics.expectancy > 0.0 }
        Text(
            "$winning/${traded.size} cặp có lãi sau phí",
            color = if (winning * 2 > traded.size) WinGreen else LossRed,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 10.dp)
        )
        check.rows.forEach { (instId, metrics) ->
            StatRow(
                instId,
                if (metrics.totalTrades > 0) "${signedPercent(metrics.expectancy, 2)} · ${metrics.totalTrades} lệnh" else "0 lệnh",
                if (metrics.totalTrades == 0) TextPrimary else if (metrics.expectancy > 0.0) WinGreen else LossRed
            )
        }
        if (check.failedPairs.isNotEmpty()) Caption("Không đủ dữ liệu: ${check.failedPairs.joinToString()}", Modifier.padding(top = 8.dp))
        Caption("Các cặp crypto thường đi cùng nhau, nên 8 cặp không phải 8 bằng chứng độc lập.", Modifier.padding(top = 8.dp))
    }
}
