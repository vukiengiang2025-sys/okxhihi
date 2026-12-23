package com.example.okxkelly.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.okxkelly.domain.PaperEnd
import com.example.okxkelly.domain.PaperSession
import com.example.okxkelly.domain.Verdict
import com.example.okxkelly.ui.theme.Accent
import com.example.okxkelly.ui.theme.LossRed
import com.example.okxkelly.ui.theme.TextPrimary
import com.example.okxkelly.ui.theme.WinGreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Settings and progress of the paper session, compared with the backtest it was started from. */
@Composable
fun PaperSessionCard(session: PaperSession, modifier: Modifier = Modifier) {
    val timeFormat = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }
    Panel(modifier) {
        SectionTitle("${session.instId} · ${session.bar} · ${session.strategy.label}")
        Text(
            when (session.end) {
                null -> "Đang chạy, kể cả khi đóng app"
                PaperEnd.STOPPED -> "Đã dừng"
                PaperEnd.LIMIT_REACHED -> "Đã đủ số lệnh"
                PaperEnd.LOSS_LIMIT -> "Đã dừng vì chạm mức lỗ tối đa"
                PaperEnd.DATA_GAP -> "Đã dừng vì thiếu nến dữ liệu"
            },
            color = when (session.end) {
                null -> Accent
                PaperEnd.DATA_GAP, PaperEnd.LOSS_LIMIT -> LossRed
                else -> TextPrimary
            },
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
        StatRow("Bắt đầu", timeFormat.format(Date(session.id)))
        StatRow("Nến cuối đã xử lý", session.lastCandleTime?.let { timeFormat.format(Date(it)) } ?: "Đang chờ")
        StatRow("TP / SL", "${percent(session.tpRatio, 2)} / ${percent(session.slRatio, 2)}")
        StatRow("Vốn dùng mỗi lệnh", percent(session.positionShare), term = Term.POSITION_SHARE)
        StatRow("Lọc theo regime", if (session.regimeFilter) "Bật" else "Tắt", term = Term.REGIME)
        if (session.exits.trailingStop) StatRow("Trailing stop", "Bật")
        session.exits.maxBars?.let { StatRow("Thoát lệnh sau", "$it nến") }
        session.maxLossRatio?.let { StatRow("Tự dừng khi lỗ", percent(it, 0)) }
        StatRow("Lệnh đã đóng", session.closedCount.toString() + (session.tradeLimit?.let { "/$it" } ?: ""))
        StatRow("Thắng (backtest)", "${session.winRate?.let { percent(it) } ?: "--"} (${percent(session.backtestWinRate)})")
        StatRow(
            "Lãi TB (backtest)",
            "${session.expectancy?.let { signedPercent(it, 2) } ?: "--"} (${signedPercent(session.backtestExpectancy, 2)})",
            session.expectancy?.let { if (it > 0.0) WinGreen else LossRed } ?: TextPrimary,
            Term.EXPECTANCY
        )
        session.openTrade?.let { trade ->
            StatRow(if (session.isRunning) "Lệnh đang mở" else "Lệnh chưa đóng khi dừng", price(trade.entryPrice))
            val stop = (trade.peakPrice ?: trade.entryPrice) * (1.0 - session.slRatio)
            StatRow("TP / SL của lệnh", "${price(trade.entryPrice * (1.0 + session.tpRatio))} / ${price(stop)}")
            session.openNetRatio?.let { StatRow("Tạm tính sau phí", signedPercent(it, 2), if (it > 0.0) WinGreen else LossRed) }
        }
        if (session.closedCount < Verdict.MIN_TRADES) {
            Spacer(modifier = Modifier.height(8.dp))
            Caption("Dưới ${Verdict.MIN_TRADES} lệnh thì chưa đủ để kết luận chiến lược có lợi thế hay không.")
        }
        if (session.note.isNotEmpty()) Caption("Ghi chú: ${session.note}", Modifier.padding(top = 8.dp))
    }
}
