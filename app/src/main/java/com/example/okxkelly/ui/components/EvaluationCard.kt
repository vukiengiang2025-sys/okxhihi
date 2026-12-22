package com.example.okxkelly.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.okxkelly.data.model.SimMetrics
import com.example.okxkelly.domain.MonteCarloResult
import com.example.okxkelly.domain.StrategyEvaluation
import com.example.okxkelly.ui.theme.BorderDark
import com.example.okxkelly.ui.theme.LimeAccent
import com.example.okxkelly.ui.theme.LossRed
import com.example.okxkelly.ui.theme.SurfaceDark
import com.example.okxkelly.ui.theme.TextPrimary
import com.example.okxkelly.ui.theme.TextSecondary
import com.example.okxkelly.ui.theme.WinGreen
import java.util.Locale

/** Out-of-sample check, regime comparison and Monte Carlo risk for the latest backtest. */
@Composable
fun EvaluationCard(
    evaluation: StrategyEvaluation,
    monteCarlo: MonteCarloResult?,
    impliedLeverage: Double?,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
            .background(SurfaceDark, RoundedCornerShape(12.dp))
            .padding(16.dp)
    ) {
        SectionTitle("KIỂM CHỨNG CHIẾN LƯỢC")
        Text("Lãi/lỗ trung bình mỗi lệnh, đã trừ phí", color = TextSecondary, fontSize = 11.sp)
        ExpectancyRow("70% đầu (tính Kelly)", evaluation.training)
        ExpectancyRow("30% sau (kiểm chứng)", evaluation.validation)
        ExpectancyRow(
            if (evaluation.regimeFilter) "30% sau, nếu tắt lọc regime" else "30% sau, nếu bật lọc regime",
            evaluation.validationOtherFilter
        )
        StatRow("Regime hiện tại", evaluation.currentRegime?.label ?: "Chưa đủ nến")
        StatRow("Kelly gốc, chưa co", percent(evaluation.training.rawKellyFraction))
        if (impliedLeverage != null && impliedLeverage > 1.0) {
            StatRow("Đòn bẩy ngầm định", String.format(Locale.US, "%.1fx", impliedLeverage), LossRed)
            Text(
                "Mức Kelly này cần vị thế lớn hơn vốn, không thực hiện được trên spot không vay.",
                color = TextSecondary,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
        }

        if (monteCarlo != null) {
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = BorderDark)
            Spacer(modifier = Modifier.height(12.dp))
            SectionTitle("MONTE CARLO")
            Text(
                "${monteCarlo.paths} kịch bản, mỗi kịch bản ${monteCarlo.tradesPerPath} lệnh, rút ngẫu nhiên từ ${monteCarlo.sampleSize} lệnh backtest",
                color = TextSecondary,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
            StatRow("Vốn cuối, trung vị", multiple(monteCarlo.medianFinal))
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
private fun SectionTitle(text: String) {
    Text(text, color = LimeAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    Spacer(modifier = Modifier.height(4.dp))
}

@Composable
private fun ExpectancyRow(label: String, metrics: SimMetrics) {
    if (metrics.totalTrades == 0) {
        StatRow(label, "0 lệnh")
    } else {
        StatRow(
            label,
            String.format(Locale.US, "%+.3f%% · %d lệnh", metrics.expectancy * 100, metrics.totalTrades),
            if (metrics.expectancy > 0.0) WinGreen else LossRed
        )
    }
}

@Composable
private fun StatRow(label: String, value: String, valueColor: Color = TextPrimary) {
    Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text(label, color = TextSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Text(value, color = valueColor, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
    }
}

private fun percent(ratio: Double): String = String.format(Locale.US, "%.1f%%", ratio * 100)

private fun multiple(value: Double): String = String.format(Locale.US, "%.2fx vốn", value)
