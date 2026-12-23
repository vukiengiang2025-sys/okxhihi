package com.example.okxkelly.ui.components

import com.example.okxkelly.data.model.Candle
import com.example.okxkelly.data.model.Trade

/** Bars [start] until [end] of a longer series. */
internal data class CandleWindow(val start: Int, val end: Int) {
    val size: Int get() = end - start

    companion object {
        /** Window of [size] bars that ends [fromEnd] bars before the latest one, kept inside the series. */
        fun of(total: Int, size: Int, fromEnd: Int): CandleWindow {
            val visible = minOf(size, total)
            val end = (total - fromEnd).coerceIn(visible, total)
            return CandleWindow(end - visible, end)
        }

        /** The `fromEnd` that puts [trade] in the middle of the window. Null when its entry is not in [candles]. */
        fun fromEndForTrade(candles: List<Candle>, trade: Trade, size: Int): Int? {
            val entry = candles.binarySearchBy(trade.entryTime) { it.timestamp }
            if (entry < 0) return null
            val exit = trade.exitTime?.let { time -> candles.binarySearchBy(time) { it.timestamp } }?.takeIf { it >= 0 } ?: candles.lastIndex
            val visible = minOf(size, candles.size)
            return (candles.size - (entry + exit) / 2 - visible / 2).coerceIn(0, candles.size - visible)
        }
    }
}
