package com.example.okxkelly.domain

/** Prices, size and outcomes of one spot buy. Money figures are in the quote currency and include costs. */
data class TradePlan(
    val entryPrice: Double,
    val takeProfitPrice: Double,
    val stopLossPrice: Double,
    val spend: Double,
    val quantity: Double,
    val lossAtStop: Double,
    val profitAtTarget: Double,
    val cappedByCapital: Boolean
)

object PositionSizer {
    /**
     * Capital share lost at the stop. Spot cannot spend more than the account holds, so the loss
     * can never exceed [lossRatio] of capital, however large the Kelly fraction is.
     */
    fun affordableRisk(riskFraction: Double, lossRatio: Double): Double = minOf(riskFraction, lossRatio)

    /** Returns null when there is no edge to size, or the inputs cannot describe a trade. */
    fun plan(
        capital: Double,
        entryPrice: Double,
        tpPercent: Double,
        slPercent: Double,
        costPerSide: Double,
        riskFraction: Double
    ): TradePlan? {
        if (!capital.isFinite() || capital <= 0.0 || !entryPrice.isFinite() || entryPrice <= 0.0) return null
        if (!riskFraction.isFinite() || riskFraction <= 0.0) return null
        val lossRatio = -KellyStrategy.netRatio(-slPercent, costPerSide)
        if (lossRatio <= 0.0) return null
        val spend = capital * affordableRisk(riskFraction, lossRatio) / lossRatio
        return TradePlan(
            entryPrice = entryPrice,
            takeProfitPrice = entryPrice * (1.0 + tpPercent),
            stopLossPrice = entryPrice * (1.0 - slPercent),
            spend = spend,
            quantity = spend / (entryPrice * (1.0 + costPerSide)),
            lossAtStop = spend * lossRatio,
            profitAtTarget = spend * KellyStrategy.netRatio(tpPercent, costPerSide),
            cappedByCapital = riskFraction > lossRatio
        )
    }
}
