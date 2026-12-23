package com.example.okxkelly.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.okxkelly.ui.theme.TextSecondary

private val STEPS = listOf(
    "Chọn cặp và backtest" to "Ở tab Phân tích, chọn một cặp rồi nhấn Backtest. App thử chiến lược trên dữ liệu cũ của OKX, có trừ phí, rồi cho kết luận một dòng.",
    "Chạy mô phỏng" to "Kết quả đáng thử thì nhấn Chạy mô phỏng. App theo dõi giá thật và ghi lệnh giả lập, kể cả khi bạn đóng app.",
    "So với backtest" to "Tab Mô phỏng cho biết kết quả thật có giống backtest không. Nên đợi ít nhất 30 lệnh. App không bao giờ gửi lệnh thật và không cần tài khoản OKX."
)

@Composable
fun OnboardingDialog(onDone: () -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val isLast = step == STEPS.lastIndex
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(STEPS[step].first) },
        text = {
            Column {
                Text(STEPS[step].second)
                Spacer(modifier = Modifier.height(12.dp))
                Text("Bước ${step + 1}/${STEPS.size}", color = TextSecondary)
            }
        },
        confirmButton = {
            TextButton(onClick = { if (isLast) onDone() else step++ }, modifier = Modifier.testTag("onboarding_next")) {
                Text(if (isLast) "Bắt đầu" else "Tiếp")
            }
        },
        dismissButton = { if (!isLast) TextButton(onClick = onDone) { Text("Bỏ qua", color = TextSecondary) } }
    )
}
