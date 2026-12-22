package com.example.okxkelly.domain

import com.example.okxkelly.data.model.Trade
import kotlin.random.Random

/** Capital figures are multiples of starting capital; drawdowns and probabilities are in 0..1. */
data class MonteCarloResult(
    val paths: Int,
    val tradesPerPath: Int,
    val sampleSize: Int,
    val medianFinal: Double,
    val p5Final: Double,
    val p95Final: Double,
    val lossProbability: Double,
    val medianMaxDrawdown: Double,
    val p95MaxDrawdown: Double,
    val halfLossProbability: Double
)

/** Resamples actual net backtest trades instead of assuming a win rate or a return distribution. */
object MonteCarlo {
    const val DEFAULT_PATHS = 1_000
    const val DEFAULT_TRADES = 100

    /**
     * [riskFraction] is the capital lost when a trade loses [lossRatio] of its notional, the same
     * sizing rule as the live simulator. Returns null when there is nothing to simulate.
     */
    fun simulate(
        trades: List<Trade>,
        riskFraction: Double,
        lossRatio: Double,
        paths: Int = DEFAULT_PATHS,
        tradesPerPath: Int = DEFAULT_TRADES,
        random: Random = Random(42)
    ): MonteCarloResult? {
        require(paths > 0 && tradesPerPath > 0) { "Paths and trades per path must be positive" }
        val multiples = trades.mapNotNull { it.profitRatio }.map { it / lossRatio }.toDoubleArray()
        if (multiples.isEmpty() || !lossRatio.isFinite() || lossRatio <= 0.0) return null
        if (!riskFraction.isFinite() || riskFraction <= 0.0 || riskFraction > 1.0) return null

        val finals = DoubleArray(paths)
        val drawdowns = DoubleArray(paths)
        var halfLosses = 0
        for (path in 0 until paths) {
            var capital = 1.0
            var peak = 1.0
            var lowest = 1.0
            var maxDrawdown = 0.0
            repeat(tradesPerPath) {
                capital = (capital * (1.0 + riskFraction * multiples[random.nextInt(multiples.size)])).coerceAtLeast(0.0)
                if (capital > peak) peak = capital
                if (capital < lowest) lowest = capital
                maxDrawdown = maxOf(maxDrawdown, 1.0 - capital / peak)
            }
            finals[path] = capital
            drawdowns[path] = maxDrawdown
            if (lowest <= 0.5) halfLosses++
        }
        finals.sort()
        drawdowns.sort()
        return MonteCarloResult(
            paths = paths,
            tradesPerPath = tradesPerPath,
            sampleSize = multiples.size,
            medianFinal = percentile(finals, 0.5),
            p5Final = percentile(finals, 0.05),
            p95Final = percentile(finals, 0.95),
            lossProbability = finals.count { it < 1.0 }.toDouble() / paths,
            medianMaxDrawdown = percentile(drawdowns, 0.5),
            p95MaxDrawdown = percentile(drawdowns, 0.95),
            halfLossProbability = halfLosses.toDouble() / paths
        )
    }

    private fun percentile(sorted: DoubleArray, p: Double): Double = sorted[((sorted.size - 1) * p).toInt()]
}
