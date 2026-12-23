package com.example.okxkelly.domain

import com.example.okxkelly.data.model.Trade

/** Compounded result of a list of net trades. Ratios are relative to starting capital. */
data class PerformanceReport(
    val trades: Int,
    val totalReturn: Double,
    val maxDrawdown: Double,
    val profitFactor: Double?,
    val longestLosingStreak: Int,
    /** Capital after each trade, starting from 1. */
    val curve: List<Double>
) {
    companion object {
        /** [profitFactor] is null when no trade lost, because the ratio is then undefined. */
        fun of(trades: List<Trade>, riskFraction: Double, lossRatio: Double): PerformanceReport {
            require(lossRatio > 0.0) { "Loss ratio must be positive" }
            val ratios = trades.mapNotNull { it.profitRatio }
            var capital = 1.0
            var peak = 1.0
            val curve = mutableListOf(capital)
            var maxDrawdown = 0.0
            var streak = 0
            var longestStreak = 0
            for (ratio in ratios) {
                capital = (capital * (1.0 + riskFraction * ratio / lossRatio)).coerceAtLeast(0.0)
                curve += capital
                peak = maxOf(peak, capital)
                maxDrawdown = maxOf(maxDrawdown, 1.0 - capital / peak)
                streak = if (ratio <= 0.0) streak + 1 else 0
                longestStreak = maxOf(longestStreak, streak)
            }
            val lost = -ratios.filter { it < 0.0 }.sum()
            return PerformanceReport(
                trades = ratios.size,
                totalReturn = capital - 1.0,
                maxDrawdown = maxDrawdown,
                profitFactor = if (lost > 0.0) ratios.filter { it > 0.0 }.sum() / lost else null,
                longestLosingStreak = longestStreak,
                curve = curve
            )
        }
    }
}
