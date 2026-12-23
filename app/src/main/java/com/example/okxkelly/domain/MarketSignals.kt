package com.example.okxkelly.domain

import com.example.okxkelly.data.model.Candle

enum class SignalState { BUY, OVERSOLD, FILTERED, NONE }

data class SignalReading(
    val candleTime: Long,
    val close: Double,
    val rsi: Double,
    val regime: MarketRegime?,
    val state: SignalState
)

data class BookLevel(val price: Double, val quantity: Double)

object MarketSignals {
    /** Reads the last closed candle with the backtest's own entry rule. Null when history is too short. */
    fun read(candles: List<Candle>, regimeFilter: Boolean, strategy: EntryStrategy = EntryStrategy.RSI_REVERSAL): SignalReading? {
        val bars = KellyStrategy.normalizeCandles(candles.filter { it.confirm })
        if (bars.size < KellyStrategy.MIN_LIVE_CANDLES) return null
        val rsi = KellyStrategy.calculateRSI(bars)
        val triggers = strategy.triggers(bars)
        val last = bars.lastIndex
        val state = when {
            KellyStrategy.isEntrySignal(strategy, bars, triggers, last, regimeFilter) -> SignalState.BUY
            triggers[last] -> SignalState.FILTERED
            strategy == EntryStrategy.RSI_REVERSAL && rsi[last] < KellyStrategy.OVERSOLD_LEVEL -> SignalState.OVERSOLD
            else -> SignalState.NONE
        }
        return SignalReading(bars[last].timestamp, bars[last].close, rsi[last], RegimeDetector.detect(bars), state)
    }

    /**
     * Average fill of a market buy worth [spend] against the best ask, as a ratio.
     * Null when the visible book is too thin to fill it.
     */
    fun buySlippage(asks: List<BookLevel>, spend: Double): Double? {
        val best = asks.firstOrNull()?.price ?: return null
        if (spend <= 0.0 || best <= 0.0) return null
        var remaining = spend
        var quantity = 0.0
        for (level in asks) {
            val used = minOf(remaining, level.price * level.quantity)
            quantity += used / level.price
            remaining -= used
            if (remaining <= spend * 1e-9) return (spend - remaining) / quantity / best - 1.0
        }
        return null
    }

    /** Spread as a ratio of the mid price. */
    fun spread(bids: List<BookLevel>, asks: List<BookLevel>): Double? {
        val bid = bids.firstOrNull()?.price ?: return null
        val ask = asks.firstOrNull()?.price ?: return null
        return if (bid > 0.0 && ask >= bid) (ask - bid) / ((ask + bid) / 2.0) else null
    }

    /** Resting bid minus ask value over their sum, from -1 to 1. */
    fun imbalance(bids: List<BookLevel>, asks: List<BookLevel>): Double? {
        val bidValue = bids.sumOf { it.price * it.quantity }
        val askValue = asks.sumOf { it.price * it.quantity }
        return if (bidValue + askValue > 0.0) (bidValue - askValue) / (bidValue + askValue) else null
    }
}
