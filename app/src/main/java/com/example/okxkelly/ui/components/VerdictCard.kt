package com.example.okxkelly.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.okxkelly.domain.Verdict
import com.example.okxkelly.domain.VerdictLevel
import com.example.okxkelly.ui.theme.Accent
import com.example.okxkelly.ui.theme.LossRed
import com.example.okxkelly.ui.theme.WinGreen

/** One-line answer to "should I use this?", above the figures that support it. */
@Composable
fun VerdictCard(verdict: Verdict, strategyLabel: String, canStart: Boolean, onStart: () -> Unit, modifier: Modifier = Modifier) {
    Panel(modifier) {
        Caption("Kết luận cho $strategyLabel")
        Text(
            verdict.title,
            color = when (verdict.level) {
                VerdictLevel.TRY_ON_PAPER -> WinGreen
                VerdictLevel.INCONCLUSIVE -> Accent
                VerdictLevel.AVOID -> LossRed
            },
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )
        Caption(verdict.reason)
        Spacer(modifier = Modifier.height(10.dp))
        if (canStart) {
            // Paper trading is how doubts get settled, so it stays available whatever the verdict.
            PrimaryButton("Chạy mô phỏng", onClick = onStart, modifier = Modifier.fillMaxWidth().testTag("start_session"))
        } else {
            Caption("Kelly = 0 nên không có số vốn nào để mô phỏng. Hãy thử chiến lược khác trong bảng so sánh.")
        }
    }
}
