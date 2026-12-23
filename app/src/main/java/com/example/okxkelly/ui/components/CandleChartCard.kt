package com.example.okxkelly.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.okxkelly.data.model.Candle
import com.example.okxkelly.data.model.Trade
import com.example.okxkelly.domain.EntryStrategy
import com.example.okxkelly.ui.theme.Accent
import com.example.okxkelly.ui.theme.BorderColor
import com.example.okxkelly.ui.theme.LossRed
import com.example.okxkelly.ui.theme.TextPrimary
import com.example.okxkelly.ui.theme.TextSecondary
import com.example.okxkelly.ui.theme.WinGreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val WINDOW_SIZES = listOf(50, 100, 200)

/** Candles with each backtest trade drawn as its take-profit and stop-loss zones. Drag sideways to see older bars. */
@Composable
fun CandleChartCard(
    candles: List<Candle>,
    trades: List<Trade>,
    tpRatio: Double,
    slRatio: Double,
    instId: String,
    bar: String,
    strategy: EntryStrategy,
    isLoading: Boolean,
    modifier: Modifier = Modifier
) {
    Panel(modifier) {
        SectionTitle("Biểu đồ $instId · $bar")
        if (candles.isEmpty()) {
            Caption(if (isLoading) "Đang tải nến…" else "Nhấn Backtest để tải nến.")
            return@Panel
        }

        var size by rememberSaveable { mutableIntStateOf(WINDOW_SIZES[1]) }
        var fromEnd by remember(candles) { mutableIntStateOf(0) }
        var selected by remember(candles, trades) { mutableIntStateOf(-1) }
        var width by remember { mutableIntStateOf(1) }
        var dragged by remember { mutableFloatStateOf(0f) }
        val window = CandleWindow.of(candles.size, size, fromEnd)
        val levels = remember(candles, strategy) { strategy.levels(candles) }
        val measurer = rememberTextMeasurer()
        val timeFormat = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }

        fun show(index: Int) {
            val trade = trades.getOrNull(index) ?: return
            fromEnd = CandleWindow.fromEndForTrade(candles, trade, size) ?: return
            selected = index
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            WINDOW_SIZES.forEach { option ->
                TextButton(onClick = { size = option }) {
                    Text("$option nến", color = if (option == size) Accent else TextSecondary, fontSize = 13.sp)
                }
            }
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp)
                .onSizeChanged { width = it.width.coerceAtLeast(1) }
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        dragged += delta * window.size / width
                        val bars = dragged.toInt()
                        dragged -= bars
                        fromEnd = (fromEnd + bars).coerceIn(0, candles.size - window.size)
                    }
                )
                .testTag("candle_chart")
                .semantics {
                    contentDescription = "Biểu đồ $instId từ ${timeFormat.format(Date(candles[window.start].timestamp))} đến " +
                        "${timeFormat.format(Date(candles[window.end - 1].timestamp))}, giá đóng cửa cuối ${price(candles[window.end - 1].close)}"
                }
        ) {
            drawCandles(candles, window, levels, trades, selected, tpRatio, slRatio, measurer)
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(timeFormat.format(Date(candles[window.start].timestamp)), color = TextSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text(timeFormat.format(Date(candles[window.end - 1].timestamp)), color = TextSecondary, fontSize = 12.sp)
        }

        if (trades.isEmpty()) {
            Caption("Không có lệnh backtest nào để hiển thị.")
            return@Panel
        }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val previous = if (selected < 0) trades.lastIndex else selected - 1
            TextButton(onClick = { show(previous) }, enabled = previous >= 0, modifier = Modifier.testTag("previous_trade")) {
                Text("Lệnh trước", fontSize = 13.sp)
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(if (selected < 0) "${trades.size} lệnh" else "Lệnh ${selected + 1}/${trades.size}", color = TextPrimary, fontSize = 13.sp)
            Spacer(modifier = Modifier.weight(1f))
            TextButton(onClick = { show(selected + 1) }, enabled = selected in 0 until trades.lastIndex, modifier = Modifier.testTag("next_trade")) {
                Text("Lệnh sau", fontSize = 13.sp)
            }
        }
        trades.getOrNull(selected)?.let { trade ->
            StatRow("Vào", "${price(trade.entryPrice)} · ${timeFormat.format(Date(trade.entryTime))}")
            StatRow("Ra", trade.exitPrice?.let { "${price(it)} · ${timeFormat.format(Date(trade.exitTime ?: 0L))}" } ?: "Chưa đóng")
            trade.profitRatio?.let { StatRow("Lãi/lỗ sau phí", signedPercent(it, 2), if (it > 0.0) WinGreen else LossRed) }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Caption(
            "Vùng xanh đến TP, vùng đỏ đến SL. " + when (strategy) {
                EntryStrategy.RSI_REVERSAL -> ""
                EntryStrategy.BOLLINGER_REVERSAL -> "Đường kẻ là dải Bollinger dưới. "
                EntryStrategy.EMA_CROSS -> "Hai đường là EMA 12 (đậm màu) và EMA 26 (xám). "
                EntryStrategy.BREAKOUT -> "Đường kẻ là đỉnh 20 nến trước. "
            } + "Kéo ngang để xem nến cũ."
        )
    }
}

private fun DrawScope.drawCandles(
    candles: List<Candle>,
    window: CandleWindow,
    levels: List<DoubleArray>,
    trades: List<Trade>,
    selected: Int,
    tpRatio: Double,
    slRatio: Double,
    measurer: TextMeasurer
) {
    val visible = candles.subList(window.start, window.end)
    val firstTime = visible.first().timestamp
    val lastTime = visible.last().timestamp
    val shown = trades.withIndex().filter { (_, trade) -> trade.entryTime <= lastTime && (trade.exitTime ?: Long.MAX_VALUE) >= firstTime }
    val high = maxOf(visible.maxOf { it.high }, shown.maxOfOrNull { it.value.entryPrice * (1.0 + tpRatio) } ?: 0.0)
    val low = minOf(visible.minOf { it.low }, shown.minOfOrNull { it.value.entryPrice * (1.0 - slRatio) } ?: Double.MAX_VALUE)
    val range = (high - low).takeIf { it > 0.0 } ?: (high * 0.01)
    val labelStyle = TextStyle(color = TextSecondary, fontSize = 11.sp)
    val labels = (0..4).map { step -> measurer.measure(price(high - range * step / 4), labelStyle) }
    val chartWidth = size.width - labels.maxOf { it.size.width } - 6.dp.toPx()
    val top = 8.dp.toPx()
    val chartHeight = size.height - 2 * top
    val slot = chartWidth / visible.size
    fun y(value: Double) = top + ((high - value) / range).toFloat() * chartHeight
    fun x(index: Int) = (index + 0.5f) * slot

    labels.forEachIndexed { step, label ->
        val lineY = top + chartHeight * step / 4
        drawLine(BorderColor, Offset(0f, lineY), Offset(chartWidth, lineY))
        drawText(label, topLeft = Offset(size.width - label.size.width, lineY - label.size.height / 2f))
    }

    clipRect(right = chartWidth) {
        shown.forEach { (index, trade) ->
            val from = visible.binarySearchBy(trade.entryTime) { it.timestamp }.let { if (it < 0) 0 else it }
            val to = trade.exitTime?.let { time -> visible.binarySearchBy(time) { it.timestamp }.takeIf { it >= 0 } } ?: visible.lastIndex
            val left = from * slot
            val zoneWidth = (to + 1) * slot - left
            val entryY = y(trade.entryPrice)
            val targetY = y(trade.entryPrice * (1.0 + tpRatio))
            val stopY = y(trade.entryPrice * (1.0 - slRatio))
            val alpha = if (index == selected) 0.35f else 0.15f
            drawRect(WinGreen.copy(alpha = alpha), Offset(left, targetY), Size(zoneWidth, entryY - targetY))
            drawRect(LossRed.copy(alpha = alpha), Offset(left, entryY), Size(zoneWidth, stopY - entryY))
            drawLine(TextPrimary, Offset(left, entryY), Offset(left + zoneWidth, entryY), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
        }

        levels.forEachIndexed { line, values ->
            val path = Path()
            var drawing = false
            for (index in visible.indices) {
                val value = values[window.start + index]
                if (value.isNaN()) continue
                if (drawing) path.lineTo(x(index), y(value)) else path.moveTo(x(index), y(value))
                drawing = true
            }
            drawPath(path, if (line == 0) Accent else TextSecondary, style = Stroke(1.5.dp.toPx()))
        }

        val bodyWidth = (slot * 0.7f).coerceAtLeast(1f)
        visible.forEachIndexed { index, candle ->
            val color = if (candle.close >= candle.open) WinGreen else LossRed
            drawLine(color, Offset(x(index), y(candle.high)), Offset(x(index), y(candle.low)), 1.dp.toPx())
            val bodyTop = y(maxOf(candle.open, candle.close))
            val bodyHeight = (y(minOf(candle.open, candle.close)) - bodyTop).coerceAtLeast(1f)
            drawRect(color, Offset(x(index) - bodyWidth / 2, bodyTop), Size(bodyWidth, bodyHeight))
        }

        shown.forEach { (_, trade) ->
            visible.binarySearchBy(trade.entryTime) { it.timestamp }.takeIf { it >= 0 }?.let { entry ->
                drawEntryMarker(Offset(x(entry), y(visible[entry].low) + 3.dp.toPx()))
            }
            val exit = trade.exitTime?.let { time -> visible.binarySearchBy(time) { it.timestamp } } ?: -1
            val exitPrice = trade.exitPrice
            if (exit >= 0 && exitPrice != null) {
                drawCircle(Color.Black, 5.dp.toPx(), Offset(x(exit), y(exitPrice)))
                drawCircle(if (trade.won == true) WinGreen else LossRed, 3.5.dp.toPx(), Offset(x(exit), y(exitPrice)))
            }
        }
    }
}

private fun DrawScope.drawEntryMarker(tip: Offset) {
    val half = 5.dp.toPx()
    val path = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(tip.x - half, tip.y + half * 1.6f)
        lineTo(tip.x + half, tip.y + half * 1.6f)
        close()
    }
    drawPath(path, Accent)
}
