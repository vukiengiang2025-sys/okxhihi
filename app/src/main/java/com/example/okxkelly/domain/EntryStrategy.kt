package com.example.okxkelly.domain

import com.example.okxkelly.data.model.Candle
import kotlin.math.sqrt

/**
 * Entry rules that share the same execution, exits and sizing. [rule] is shown to the user.
 * [followsTrend] decides which markets the regime filter keeps: trends, or sideways ones.
 */
enum class EntryStrategy(val label: String, val rule: String, val followsTrend: Boolean) {
    RSI_REVERSAL("RSI bật đáy", "RSI 14 cắt lên 30", false),
    BOLLINGER_REVERSAL("Bollinger bật đáy", "Giá đóng cửa quay lại trên dải Bollinger dưới (20, 2)", false),
    EMA_CROSS("EMA cắt lên", "EMA 12 cắt lên EMA 26", true),
    BREAKOUT("Phá đỉnh", "Giá đóng cửa vượt đỉnh 20 nến trước", true);

    /** The price levels the rule watches, for drawing over candles. NaN where there is not enough history. */
    fun levels(bars: List<Candle>): List<DoubleArray> = when (this) {
        RSI_REVERSAL -> emptyList()
        BOLLINGER_REVERSAL -> listOf(bars.lowerBand())
        EMA_CROSS -> listOf(bars.ema(EMA_FAST), bars.ema(EMA_SLOW))
        BREAKOUT -> listOf(bars.channelHigh())
    }

    /** True at each bar whose close completes the rule. Bars without enough history are false. */
    fun triggers(bars: List<Candle>): BooleanArray = when (this) {
        RSI_REVERSAL -> KellyStrategy.calculateRSI(bars).let { rsi ->
            BooleanArray(bars.size) { KellyStrategy.crossedAboveOversold(rsi, it) }
        }
        BOLLINGER_REVERSAL -> bars.lowerBand().let { band ->
            BooleanArray(bars.size) { it > 0 && bars[it - 1].close < band[it - 1] && bars[it].close >= band[it] }
        }
        EMA_CROSS -> {
            val fast = bars.ema(EMA_FAST)
            val slow = bars.ema(EMA_SLOW)
            BooleanArray(bars.size) { it > EMA_SLOW && fast[it - 1] <= slow[it - 1] && fast[it] > slow[it] }
        }
        BREAKOUT -> {
            val high = bars.channelHigh()
            // Only the first close above the channel counts, not every bar of the run that follows.
            BooleanArray(bars.size) { it > 0 && bars[it - 1].close <= high[it - 1] && bars[it].close > high[it] }
        }
    }

    private companion object {
        const val EMA_FAST = 12
        const val EMA_SLOW = 26
        const val CHANNEL = 20
        const val BAND_WIDTH = 2.0

        fun List<Candle>.ema(period: Int): DoubleArray {
            val weight = 2.0 / (period + 1)
            val result = DoubleArray(size)
            for (i in indices) result[i] = if (i == 0) this[0].close else result[i - 1] + weight * (this[i].close - result[i - 1])
            return result
        }

        /** Highest high of the [CHANNEL] bars before each bar. */
        fun List<Candle>.channelHigh() = DoubleArray(size) { i ->
            if (i < CHANNEL) Double.NaN else (i - CHANNEL until i).maxOf { this[it].high }
        }

        fun List<Candle>.lowerBand() = DoubleArray(size) { end ->
            if (end < CHANNEL - 1) return@DoubleArray Double.NaN
            val window = subList(end - CHANNEL + 1, end + 1)
            val mean = window.sumOf { it.close } / CHANNEL
            mean - BAND_WIDTH * sqrt(window.sumOf { (it.close - mean) * (it.close - mean) } / CHANNEL)
        }
    }
}
