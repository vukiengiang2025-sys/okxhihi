package com.example.okxkelly.alerts

import com.example.okxkelly.domain.PaperEnd
import com.example.okxkelly.domain.PaperSession
import java.math.BigDecimal
import java.math.MathContext
import java.util.Locale

/** Describes what changed between two states of a session, or null when nothing is worth reporting. */
internal fun paperUpdateText(before: PaperSession, after: PaperSession): String? {
    val parts = mutableListOf<String>()
    val closed = after.closedCount - before.closedCount
    if (closed > 0) {
        val change = after.capital / before.capital - 1.0
        parts += String.format(Locale.US, "Đóng %d lệnh giả lập, vốn %+.2f%%, còn $%,.2f.", closed, change * 100, after.capital)
    }
    val open = after.openTrade
    if (open != null && open.entryTime != before.openTrade?.entryTime) {
        val price = BigDecimal(open.entryPrice).round(MathContext(7)).stripTrailingZeros().toPlainString()
        parts += "Mở lệnh mua giả lập ở giá $price."
    }
    when (after.end.takeIf { before.isRunning }) {
        PaperEnd.LIMIT_REACHED -> parts += "Phiên đã đủ số lệnh."
        PaperEnd.DATA_GAP -> parts += "Phiên đã dừng vì thiếu nến dữ liệu."
        PaperEnd.STOPPED, null -> Unit
    }
    return parts.joinToString(" ").ifEmpty { null }
}
