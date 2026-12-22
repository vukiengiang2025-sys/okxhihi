package com.example.okxkelly.domain

import com.example.okxkelly.data.model.Candle
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.sqrt

enum class MarketRegime(val label: String, val isTrend: Boolean) {
    QUIET_TREND("Xu hướng yên tĩnh", true),
    VIOLENT_TREND("Xu hướng mạnh", true),
    QUIET_CHOP("Đi ngang yên tĩnh", false),
    VIOLENT_CHOP("Đi ngang biến động", false)
}

/**
 * Classifies the market from trailing bars only, so backtest and live agree on the same candle.
 * Trend uses Kaufman's efficiency ratio; volatility is compared with its own recent baseline,
 * which needs no per-timeframe annualization.
 */
object RegimeDetector {
    const val WINDOW = 50
    const val BASELINE_WINDOW = 200
    const val TREND_EFFICIENCY = 0.3
    const val VIOLENT_VOLATILITY_RATIO = 1.25

    /** Returns null until [BASELINE_WINDOW] returns are available up to and including [endIndex]. */
    fun detect(candles: List<Candle>, endIndex: Int = candles.lastIndex): MarketRegime? {
        if (endIndex < BASELINE_WINDOW || endIndex > candles.lastIndex) return null
        var path = 0.0
        for (i in (endIndex - WINDOW + 1)..endIndex) path += abs(candles[i].close - candles[i - 1].close)
        val netMove = abs(candles[endIndex].close - candles[endIndex - WINDOW].close)
        val isTrend = path > 0.0 && netMove / path > TREND_EFFICIENCY

        val baseline = returnDeviation(candles, endIndex, BASELINE_WINDOW)
        val isViolent = baseline > 0.0 && returnDeviation(candles, endIndex, WINDOW) / baseline > VIOLENT_VOLATILITY_RATIO
        return when {
            isTrend && isViolent -> MarketRegime.VIOLENT_TREND
            isTrend -> MarketRegime.QUIET_TREND
            isViolent -> MarketRegime.VIOLENT_CHOP
            else -> MarketRegime.QUIET_CHOP
        }
    }

    private fun returnDeviation(candles: List<Candle>, endIndex: Int, window: Int): Double {
        val returns = DoubleArray(window) { offset ->
            val i = endIndex - window + 1 + offset
            ln(candles[i].close / candles[i - 1].close)
        }
        val mean = returns.average()
        return sqrt(returns.sumOf { (it - mean) * (it - mean) } / window)
    }
}
