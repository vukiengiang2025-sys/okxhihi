package com.example.okxkelly.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.okxkelly.data.MarketSnapshot
import com.example.okxkelly.domain.MarketSignals
import com.example.okxkelly.domain.SignalReading
import com.example.okxkelly.domain.SignalState
import com.example.okxkelly.domain.TradePlan
import com.example.okxkelly.ui.theme.BorderDark
import com.example.okxkelly.ui.theme.LimeAccent
import com.example.okxkelly.ui.theme.LossRed
import com.example.okxkelly.ui.theme.TextPrimary
import com.example.okxkelly.ui.theme.WinGreen
import java.util.Locale

/** Current signal, order book conditions and a ready-to-use position size for the selected pair. */
@Composable
fun TradePlanCard(
    instId: String,
    market: MarketSnapshot?,
    plan: TradePlan?,
    hasBacktest: Boolean,
    validationExpectancy: Double?,
    assumedSlippage: Double?,
    isLoading: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    Panel(modifier) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "KẾ HOẠCH LỆNH · $instId",
                color = LimeAccent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onRefresh, enabled = !isLoading, modifier = Modifier.testTag("refresh_market_button")) {
                Text(if (isLoading) "Đang tải…" else "Làm mới", color = if (isLoading) TextPrimary else LimeAccent, fontSize = 13.sp)
            }
        }
        if (market == null) {
            Caption("Nhấn Làm mới để xem tín hiệu hiện tại, hoặc chạy Backtest OKX để có luôn khối lượng vào lệnh.")
            return@Panel
        }

        Text(
            signalText(market.reading),
            color = if (market.reading.state == SignalState.BUY) WinGreen else TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
        StatRow("RSI 14 nến vừa đóng", String.format(Locale.US, "%.1f", market.reading.rsi))
        StatRow("Regime", market.reading.regime?.label ?: "Chưa đủ nến")
        StatRow("Funding hợp đồng swap", market.fundingRate?.let { signedPercent(it, 4) } ?: "Không có")
        val bids = market.bids
        val asks = market.asks
        if (bids != null && asks != null) {
            StatRow("Spread", MarketSignals.spread(bids, asks)?.let { percent(it, 3) } ?: "Không có")
            StatRow("Lệch orderbook (mua − bán)", MarketSignals.imbalance(bids, asks)?.let { signedPercent(it) } ?: "Không có")
        } else {
            StatRow("Orderbook", "Không tải được")
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = BorderDark)
        when {
            !hasBacktest -> Caption("Chạy Backtest OKX để tính khối lượng vào lệnh.")
            plan == null -> Text(
                "Không nên vào lệnh: sau phí, backtest không cho thấy lợi thế (Kelly = 0).",
                color = LossRed,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
            else -> PlanRows(plan, instId, asks?.let { MarketSignals.buySlippage(it, plan.spend) }, asks != null, assumedSlippage, validationExpectancy)
        }
    }
}

@Composable
private fun PlanRows(
    plan: TradePlan,
    instId: String,
    slippage: Double?,
    hasBook: Boolean,
    assumedSlippage: Double?,
    validationExpectancy: Double?
) {
    if (validationExpectancy == null || validationExpectancy <= 0.0) {
        Text(
            if (validationExpectancy == null) "Chưa có lệnh kiểm chứng, đừng dùng tiền thật theo kế hoạch này."
            else "Chiến lược lỗ trên phần kiểm chứng, không nên vào lệnh thật.",
            color = LossRed,
            fontSize = 13.sp,
            lineHeight = 18.sp
        )
    }
    StatRow("Giá vào", price(plan.entryPrice))
    StatRow("Take profit", price(plan.takeProfitPrice), WinGreen)
    StatRow("Stop loss", price(plan.stopLossPrice), LossRed)
    StatRow("Số tiền vào lệnh", money(plan.spend))
    StatRow("Khối lượng", "${price(plan.quantity)} ${instId.substringBefore('-')}")
    StatRow("Nếu chạm TP", "+${money(plan.profitAtTarget)}", WinGreen)
    StatRow("Nếu chạm SL", "−${money(plan.lossAtStop)}", LossRed)
    if (hasBook) {
        val tooHigh = slippage == null || (assumedSlippage != null && slippage > assumedSlippage)
        StatRow("Trượt giá ước tính lúc này", slippage?.let { percent(it, 3) } ?: "Orderbook quá mỏng", if (tooHigh) LossRed else TextPrimary)
        if (tooHigh) Caption("Trượt giá thực tế cao hơn mức backtest đang giả định.")
    }
    Spacer(modifier = Modifier.height(8.dp))
    Caption("Lãi/lỗ đã gồm phí và trượt giá giả định. App không gửi lệnh, bạn tự đặt trên OKX.")
}

private fun signalText(reading: SignalReading): String = when (reading.state) {
    SignalState.BUY -> "Có tín hiệu mua ở nến vừa đóng"
    SignalState.FILTERED -> "RSI có tín hiệu nhưng bộ lọc regime đã loại"
    SignalState.OVERSOLD -> "RSI dưới 30, chờ cắt lên lại"
    SignalState.NONE -> "Chưa có tín hiệu"
}
