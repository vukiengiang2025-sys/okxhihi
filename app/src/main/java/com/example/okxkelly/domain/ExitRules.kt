package com.example.okxkelly.domain

import com.example.okxkelly.data.model.Candle
import com.example.okxkelly.data.model.Trade
import kotlinx.serialization.Serializable

/** Optional exits on top of the fixed take profit and stop loss. */
@Serializable
data class ExitRules(
    /** Raises the stop so it stays the stop-loss distance below the highest price of earlier candles. */
    val trailingStop: Boolean = false,
    /** Sells at the close of this many candles, counting the entry candle. Null holds until TP or SL. */
    val maxBars: Int? = null
) {
    /** The trade after one more candle. [grossRatio] is set when the candle closed it. */
    data class Step(val trade: Trade, val grossRatio: Double?)

    /** Shared by backtest and live simulation. [barsHeld] counts [candle] too. */
    fun advance(trade: Trade, candle: Candle, barsHeld: Long, tpRatio: Double, slRatio: Double): Step {
        val peak = trade.peakPrice ?: trade.entryPrice
        // The order of prices inside a candle is unknown, so its own high never helps the stop that same candle.
        val trailedStop = peak * (1.0 - slRatio)
        val exit = if (trailingStop && candle.low <= trailedStop) {
            trailedStop / trade.entryPrice - 1.0
        } else {
            KellyStrategy.exitRatioOnCandle(trade.entryPrice, candle, tpRatio, slRatio)
                ?: if (maxBars != null && barsHeld >= maxBars) candle.close / trade.entryPrice - 1.0 else null
        }
        return Step(if (trailingStop) trade.copy(peakPrice = maxOf(peak, candle.high)) else trade, exit)
    }
}
