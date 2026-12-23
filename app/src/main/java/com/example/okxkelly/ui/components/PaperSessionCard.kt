package com.example.okxkelly.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.okxkelly.domain.PaperEnd
import com.example.okxkelly.domain.PaperSession
import com.example.okxkelly.ui.theme.LimeAccent
import com.example.okxkelly.ui.theme.LossRed
import com.example.okxkelly.ui.theme.TextPrimary
import com.example.okxkelly.ui.theme.WinGreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val MIN_CONCLUSIVE_TRADES = 30

/** Settings and progress of the paper session, compared with the backtest it was started from. */
@Composable
fun PaperSessionCard(session: PaperSession?, modifier: Modifier = Modifier) {
    val timeFormat = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }
    Panel(modifier) {
        if (session == null) {
            SectionTitle("PHIÊN MÔ PHỎNG")
            Caption("Chạy Backtest OKX rồi nhấn Bắt đầu. Phiên tiếp tục khi đóng app và không gửi lệnh thật.")
            return@Panel
        }
        SectionTitle("PHIÊN MÔ PHỎNG · ${session.instId} · ${session.bar}")
        Text(
            when (session.end) {
                null -> "Đang chạy, kể cả khi đóng app"
                PaperEnd.STOPPED -> "Đã dừng"
                PaperEnd.LIMIT_REACHED -> "Đã đủ số lệnh"
                PaperEnd.DATA_GAP -> "Đã dừng vì thiếu nến dữ liệu"
            },
            color = when (session.end) {
                null -> LimeAccent
                PaperEnd.DATA_GAP -> LossRed
                else -> TextPrimary
            },
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
        StatRow("Bắt đầu", timeFormat.format(Date(session.id)))
        StatRow("Nến cuối đã xử lý", session.lastCandleTime?.let { timeFormat.format(Date(it)) } ?: "Đang chờ")
        StatRow("Chiến lược", session.strategy.label)
        StatRow("TP / SL", "${percent(session.tpRatio, 2)} / ${percent(session.slRatio, 2)}")
        StatRow("Vốn dùng mỗi lệnh", percent(session.positionShare))
        StatRow("Lọc theo regime", if (session.regimeFilter) "Bật" else "Tắt")
        StatRow("Lệnh đã đóng", session.closedCount.toString() + (session.tradeLimit?.let { "/$it" } ?: ""))
        StatRow("Thắng (backtest)", "${session.winRate?.let { percent(it) } ?: "--"} (${percent(session.backtestWinRate)})")
        StatRow(
            "Lãi TB mỗi lệnh (backtest)",
            "${session.expectancy?.let { signedPercent(it, 2) } ?: "--"} (${signedPercent(session.backtestExpectancy, 2)})",
            session.expectancy?.let { if (it > 0.0) WinGreen else LossRed } ?: TextPrimary
        )
        session.openTrade?.let { trade ->
            StatRow("Lệnh đang mở", price(trade.entryPrice))
            StatRow("TP / SL của lệnh", "${price(trade.entryPrice * (1.0 + session.tpRatio))} / ${price(trade.entryPrice * (1.0 - session.slRatio))}")
            session.openNetRatio?.let { StatRow("Tạm tính sau phí", signedPercent(it, 2), if (it > 0.0) WinGreen else LossRed) }
        }
        if (session.closedCount < MIN_CONCLUSIVE_TRADES) {
            Spacer(modifier = Modifier.height(8.dp))
            Caption("Dưới $MIN_CONCLUSIVE_TRADES lệnh thì chưa đủ để kết luận chiến lược có lợi thế hay không.")
        }
    }
}
