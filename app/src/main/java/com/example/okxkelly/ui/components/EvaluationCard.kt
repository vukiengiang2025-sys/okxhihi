package com.example.okxkelly.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.okxkelly.data.model.SimMetrics
import com.example.okxkelly.domain.MonteCarloResult
import com.example.okxkelly.domain.PerformanceReport
import com.example.okxkelly.domain.StrategyEvaluation
import com.example.okxkelly.ui.theme.BorderColor
import com.example.okxkelly.ui.theme.LossRed
import com.example.okxkelly.ui.theme.WinGreen
import java.util.Locale

/** Out-of-sample check, regime comparison and Monte Carlo risk for the latest backtest. */
@Composable
fun EvaluationCard(
    evaluation: StrategyEvaluation,
    monteCarlo: MonteCarloResult?,
    report: PerformanceReport?,
    impliedLeverage: Double?,
    modifier: Modifier = Modifier
) {
    Panel(modifier) {
        SectionTitle("Kiểm chứng chiến lược")
        Caption("Lãi/lỗ trung bình mỗi lệnh, đã trừ phí")
        ExpectancyRow("70% đầu (tính Kelly)", evaluation.training)
        ExpectancyRow("30% sau (kiểm chứng)", evaluation.validation)
        ExpectancyRow(
            if (evaluation.regimeFilter) "30% sau, tắt lọc regime" else "30% sau, có lọc regime",
            evaluation.validationOtherFilter
        )
        StatRow("Regime hiện tại", evaluation.currentRegime?.label ?: "Chưa đủ nến", term = Term.REGIME)
        StatRow("Kelly gốc, chưa co", percent(evaluation.training.rawKellyFraction), term = Term.KELLY)
        if (impliedLeverage != null && impliedLeverage > 1.0) {
            Spacer(modifier = Modifier.height(8.dp))
            Caption(String.format(Locale.US, "Kelly đòi vị thế gấp %.1f lần vốn. App giới hạn ở 100%% vốn vì spot không vay.", impliedLeverage))
        }

        if (report != null && report.trades > 0) {
            Divider()
            SectionTitle("Kết quả trên 30% sau")
            StatRow("Chiến lược", signedPercent(report.totalReturn), if (report.totalReturn > 0.0) WinGreen else LossRed)
            StatRow(
                "Mua và giữ cùng kỳ",
                signedPercent(evaluation.validationBuyAndHold),
                if (evaluation.validationBuyAndHold > 0.0) WinGreen else LossRed,
                Term.BUY_AND_HOLD
            )
            StatRow("Sụt giảm tối đa", percent(report.maxDrawdown), term = Term.DRAWDOWN)
            StatRow("Profit factor", report.profitFactor?.let { String.format(Locale.US, "%.2f", it) } ?: "Chưa có lệnh lỗ", term = Term.PROFIT_FACTOR)
            StatRow("Chuỗi thua dài nhất", "${report.longestLosingStreak} lệnh")
        }

        if (monteCarlo != null) {
            Divider()
            SectionTitle("Monte Carlo")
            Caption(
                "${monteCarlo.paths} kịch bản, mỗi kịch bản ${monteCarlo.tradesPerPath} lệnh, rút ngẫu nhiên từ ${monteCarlo.sampleSize} lệnh backtest"
            )
            StatRow("Vốn cuối, trung vị", multiple(monteCarlo.medianFinal), term = Term.MONTE_CARLO)
            StatRow("Vốn cuối, 5% xấu nhất", "≤ ${multiple(monteCarlo.p5Final)}")
            StatRow("Vốn cuối, 5% tốt nhất", "≥ ${multiple(monteCarlo.p95Final)}")
            StatRow("Xác suất lỗ", percent(monteCarlo.lossProbability))
            StatRow("Sụt giảm tối đa, trung vị", percent(monteCarlo.medianMaxDrawdown))
            StatRow("Sụt giảm tối đa, 5% xấu nhất", "≥ ${percent(monteCarlo.p95MaxDrawdown)}")
            StatRow("Xác suất từng mất nửa vốn", percent(monteCarlo.halfLossProbability))
        }
    }
}

@Composable
private fun Divider() {
    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = BorderColor)
}

@Composable
private fun ExpectancyRow(label: String, metrics: SimMetrics) {
    if (metrics.totalTrades == 0) {
        StatRow(label, "0 lệnh", term = Term.VALIDATION)
    } else {
        StatRow(
            label,
            String.format(Locale.US, "%+.3f%% · %d lệnh", metrics.expectancy * 100, metrics.totalTrades),
            if (metrics.expectancy > 0.0) WinGreen else LossRed,
            Term.VALIDATION
        )
    }
}

private fun multiple(value: Double): String = String.format(Locale.US, "%.2fx vốn", value)
