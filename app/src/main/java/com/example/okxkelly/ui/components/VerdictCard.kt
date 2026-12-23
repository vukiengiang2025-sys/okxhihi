package com.example.okxkelly.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.okxkelly.domain.Verdict
import com.example.okxkelly.domain.VerdictLevel
import com.example.okxkelly.ui.theme.LimeAccent
import com.example.okxkelly.ui.theme.LossRed
import com.example.okxkelly.ui.theme.WinGreen

/** One-line answer to "should I use this?", above the figures that support it. */
@Composable
fun VerdictCard(verdict: Verdict, strategyLabel: String, modifier: Modifier = Modifier) {
    Panel(modifier) {
        Caption("Kết luận cho $strategyLabel")
        Text(
            verdict.title,
            color = when (verdict.level) {
                VerdictLevel.TRY_ON_PAPER -> WinGreen
                VerdictLevel.INCONCLUSIVE -> LimeAccent
                VerdictLevel.AVOID -> LossRed
            },
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )
        Caption(verdict.reason)
    }
}
