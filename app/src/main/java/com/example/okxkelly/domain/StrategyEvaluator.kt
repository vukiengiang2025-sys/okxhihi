package com.example.okxkelly.domain

import com.example.okxkelly.data.model.Candle
import com.example.okxkelly.data.model.SimMetrics
import com.example.okxkelly.data.model.Trade

/**
 * [training] sizes the bets, [validation] judges them on later candles Kelly has never seen.
 * [validationBuyAndHold] is the net return of buying at the first validation open and selling at the last close.
 * [validationOtherFilter] is the same validation period with the regime filter flipped.
 */
data class StrategyEvaluation(
    val training: SimMetrics,
    val validation: SimMetrics,
    val validationOtherFilter: SimMetrics,
    val strategy: EntryStrategy,
    val tpRatio: Double,
    val slRatio: Double,
    val regimeFilter: Boolean,
    val closedTrades: List<Trade>,
    val validationTrades: List<Trade>,
    val validationBuyAndHold: Double,
    val openTrade: Trade?,
    val currentRegime: MarketRegime?
)

/** Results of one strategy on the split used by [StrategyEvaluation]. */
data class StrategyComparison(val strategy: EntryStrategy, val training: SimMetrics, val validation: SimMetrics)

object StrategyEvaluator {
    const val TRAINING_SHARE = 0.7

    fun evaluate(
        candles: List<Candle>,
        tpPercent: Double,
        slPercent: Double,
        expectedIntervalMillis: Long,
        costPerSide: Double,
        regimeFilter: Boolean,
        strategy: EntryStrategy = EntryStrategy.RSI_REVERSAL,
        exits: ExitRules = ExitRules()
    ): StrategyEvaluation {
        val bars = KellyStrategy.normalizeCandles(candles.filter { it.confirm })
        require(bars.size >= 2) { "Not enough candles to split into training and validation" }
        val firstValidationBar = bars[(bars.size * TRAINING_SHARE).toInt()]
        val splitTime = firstValidationBar.timestamp

        fun run(filter: Boolean) =
            KellyStrategy.backtestDetailed(bars, tpPercent, slPercent, expectedIntervalMillis, costPerSide, filter, strategy, exits)
        fun metrics(trades: List<Trade>) = KellyStrategy.computeMetrics(trades, tpPercent, slPercent, costPerSide)
        fun validationTradesOf(result: BacktestResult) = result.closedTrades.filter { it.entryTime >= splitTime }

        val selected = run(regimeFilter)
        return StrategyEvaluation(
            // A trade still open at the split belongs to neither side: its exit is in the validation period.
            training = metrics(selected.closedTrades.filter { (it.exitTime ?: Long.MAX_VALUE) < splitTime }),
            validation = metrics(validationTradesOf(selected)),
            validationOtherFilter = metrics(validationTradesOf(run(!regimeFilter))),
            strategy = strategy,
            tpRatio = tpPercent,
            slRatio = slPercent,
            regimeFilter = regimeFilter,
            closedTrades = selected.closedTrades,
            validationTrades = validationTradesOf(selected),
            validationBuyAndHold = KellyStrategy.netRatio(bars.last().close / firstValidationBar.open - 1.0, costPerSide),
            openTrade = selected.openTrade,
            currentRegime = RegimeDetector.detect(bars)
        )
    }

    /** Evaluates every strategy with the same settings, so only the entry rule differs. */
    fun compare(
        candles: List<Candle>,
        tpPercent: Double,
        slPercent: Double,
        expectedIntervalMillis: Long,
        costPerSide: Double,
        regimeFilter: Boolean,
        exits: ExitRules = ExitRules()
    ): List<StrategyComparison> = EntryStrategy.entries.map { strategy ->
        val result = evaluate(candles, tpPercent, slPercent, expectedIntervalMillis, costPerSide, regimeFilter, strategy, exits)
        StrategyComparison(strategy, result.training, result.validation)
    }
}
