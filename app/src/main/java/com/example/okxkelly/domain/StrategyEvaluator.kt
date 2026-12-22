package com.example.okxkelly.domain

import com.example.okxkelly.data.model.Candle
import com.example.okxkelly.data.model.SimMetrics
import com.example.okxkelly.data.model.Trade

/**
 * [training] sizes the bets, [validation] judges them on later candles Kelly has never seen.
 * [validationOtherFilter] is the same validation period with the regime filter flipped.
 */
data class StrategyEvaluation(
    val training: SimMetrics,
    val validation: SimMetrics,
    val validationOtherFilter: SimMetrics,
    val regimeFilter: Boolean,
    val closedTrades: List<Trade>,
    val openTrade: Trade?,
    val currentRegime: MarketRegime?
)

object StrategyEvaluator {
    const val TRAINING_SHARE = 0.7

    fun evaluate(
        candles: List<Candle>,
        tpPercent: Double,
        slPercent: Double,
        expectedIntervalMillis: Long,
        costPerSide: Double,
        regimeFilter: Boolean
    ): StrategyEvaluation {
        val bars = KellyStrategy.normalizeCandles(candles.filter { it.confirm })
        require(bars.size >= 2) { "Not enough candles to split into training and validation" }
        val splitTime = bars[(bars.size * TRAINING_SHARE).toInt()].timestamp

        fun run(filter: Boolean) =
            KellyStrategy.backtestDetailed(bars, tpPercent, slPercent, expectedIntervalMillis, costPerSide, filter)
        fun metrics(trades: List<Trade>) = KellyStrategy.computeMetrics(trades, tpPercent, slPercent, costPerSide)
        fun validationOf(result: BacktestResult) = metrics(result.closedTrades.filter { it.entryTime >= splitTime })

        val selected = run(regimeFilter)
        return StrategyEvaluation(
            // A trade still open at the split belongs to neither side: its exit is in the validation period.
            training = metrics(selected.closedTrades.filter { (it.exitTime ?: Long.MAX_VALUE) < splitTime }),
            validation = validationOf(selected),
            validationOtherFilter = validationOf(run(!regimeFilter)),
            regimeFilter = regimeFilter,
            closedTrades = selected.closedTrades,
            openTrade = selected.openTrade,
            currentRegime = RegimeDetector.detect(bars)
        )
    }
}
