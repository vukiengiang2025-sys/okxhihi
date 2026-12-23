package com.example.okxkelly.domain

/** [riskShare] is the share of capital Kelly would lose per losing trade. */
data class KellyCalculator(val expectancy: Double, val riskShare: Double, private val lossRatio: Double) {
    /** Share of capital to buy with at [multiplier] times Kelly, at most everything because spot cannot borrow. */
    fun positionShare(multiplier: Double): Double = PositionSizer.affordableRisk(riskShare * multiplier, lossRatio) / lossRatio

    companion object {
        /** All arguments are percentages. Null when one is missing or impossible. */
        fun of(winPercent: Double?, gainPercent: Double?, lossPercent: Double?): KellyCalculator? {
            val winRate = winPercent?.div(100)?.takeIf { it in 0.0..1.0 } ?: return null
            val gain = gainPercent?.div(100)?.takeIf { it > 0.0 } ?: return null
            val loss = lossPercent?.div(100)?.takeIf { it > 0.0 && it <= 1.0 } ?: return null
            return KellyCalculator(
                expectancy = winRate * gain - (1.0 - winRate) * loss,
                riskShare = (winRate - (1.0 - winRate) * loss / gain).coerceAtLeast(0.0),
                lossRatio = loss
            )
        }
    }
}
