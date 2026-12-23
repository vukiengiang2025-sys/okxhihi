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
        parts += "Mở lệnh mua giả lập ở giá ${plainPrice(open.entryPrice)}."
    }
    when (after.end.takeIf { before.isRunning }) {
        PaperEnd.LIMIT_REACHED -> parts += "Phiên đã đủ số lệnh."
        PaperEnd.DATA_GAP -> parts += "Phiên đã dừng vì thiếu nến dữ liệu."
        PaperEnd.LOSS_LIMIT -> parts += "Phiên đã dừng vì chạm mức lỗ tối đa."
        PaperEnd.STOPPED, null -> Unit
    }
    return parts.joinToString(" ").ifEmpty { null }
}

/** Trades closed since [since], one sentence per session. Null when no session existed in that period. */
internal fun weeklyReportText(sessions: List<PaperSession>, since: Long): String? {
    val lines = sessions.mapNotNull { session ->
        val ratios = session.trades.filter { (it.exitTime ?: 0L) >= since }.mapNotNull { it.profitRatio }
        if (ratios.isEmpty() && !session.isRunning) return@mapNotNull null
        val name = "${session.instId} ${session.bar} (${session.strategy.label})"
        if (ratios.isEmpty()) return@mapNotNull "$name: chưa đóng lệnh nào."
        val change = ratios.fold(1.0) { capital, ratio -> capital * (1.0 + session.positionShare * ratio) } - 1.0
        String.format(
            Locale.US, "%s: %d lệnh, vốn %+.2f%%, lãi TB %+.2f%% (backtest %+.2f%%).",
            name, ratios.size, change * 100, ratios.average() * 100, session.backtestExpectancy * 100
        )
    }
    return lines.joinToString("\n").ifEmpty { null }
}

internal fun plainPrice(price: Double): String =
    BigDecimal(price).round(MathContext(7)).stripTrailingZeros().toPlainString()
