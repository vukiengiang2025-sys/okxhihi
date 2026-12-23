package com.example.okxkelly.ui

import com.example.okxkelly.domain.PaperSession
import java.util.Locale

internal fun geminiPrompt(session: PaperSession): String {
    fun percent(ratio: Double) = String.format(Locale.US, "%.2f%%", ratio * 100)
    fun money(value: Double) = String.format(Locale.US, "$%.2f", value)
    return """
        Bạn là chuyên gia phân tích định lượng. Hãy đánh giá một phiên giao dịch mô phỏng trên spot, mức cược tính theo Kelly.

        - Cặp: ${session.instId}, khung ${session.bar}
        - Chiến lược vào lệnh: ${session.strategy.label} (${session.strategy.rule})
        - Take profit / stop loss: ${percent(session.tpRatio)} / ${percent(session.slRatio)}
        - Vốn dùng mỗi lệnh: ${percent(session.positionShare)}
        - Phí và trượt giá mỗi chiều: ${percent(session.costPerSide)} (lãi/lỗ đã trừ)
        - Vốn ban đầu / hiện tại: ${money(session.startCapital)} / ${money(session.capital)}
        - Lệnh thắng / thua: ${session.winCount} / ${session.closedCount - session.winCount}
        - Tỷ lệ thắng, mô phỏng so với backtest: ${percent(session.winRate ?: 0.0)} so với ${percent(session.backtestWinRate)}
        - Lãi trung bình mỗi lệnh, mô phỏng so với backtest: ${percent(session.expectancy ?: 0.0)} so với ${percent(session.backtestExpectancy)}

        Yêu cầu:
        1. Kết quả mô phỏng có khớp với backtest không, và số lệnh đã đủ để kết luận chưa?
        2. Nhận xét tỷ lệ thắng và mức rủi ro.
        3. Nên thử thay đổi gì (khung thời gian, TP/SL, mức Kelly, chiến lược)?
        Trả lời bằng tiếng Việt, ngắn gọn, 3 đoạn. Không khuyên dùng tiền thật nếu số liệu chưa chứng minh.
    """.trimIndent()
}
