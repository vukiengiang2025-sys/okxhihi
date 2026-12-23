package com.example.okxkelly.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.okxkelly.data.model.SimMetrics
import com.example.okxkelly.ui.theme.LossRed
import com.example.okxkelly.ui.theme.WinGreen
import java.util.Locale

/** The figures that decide the bet size, from the training part of the backtest. */
@Composable
fun MetricsCard(metrics: SimMetrics, modifier: Modifier = Modifier) {
    Panel(modifier) {
        SectionTitle("Chỉ số chính")
        StatRow("Số lệnh ở 70% đầu", metrics.totalTrades.toString(), term = Term.VALIDATION)
        StatRow("Tỷ lệ thắng", percent(metrics.winRate))
        StatRow("Lãi/lỗ (R:R)", String.format(Locale.US, "%.2f", metrics.b), term = Term.REWARD_RISK)
        StatRow("Lãi TB mỗi lệnh", signedPercent(metrics.expectancy, 2), if (metrics.expectancy > 0.0) WinGreen else LossRed, Term.EXPECTANCY)
        StatRow("Kelly", percent(metrics.kellyFraction, 2), term = Term.KELLY)
    }
}
