package com.example.okxkelly.domain

import com.example.okxkelly.data.model.Candle
import com.example.okxkelly.data.model.SimMetrics

data class ExitGridRow(val tpRatio: Double, val slRatio: Double, val training: SimMetrics, val validation: SimMetrics)

/** Tries common take-profit and stop-loss pairs with everything else unchanged. */
object ExitGrid {
    const val MIN_TRAINING_TRADES = 10
    private val TAKE_PROFITS = listOf(0.01, 0.02, 0.03, 0.05, 0.08)
    private val STOP_LOSSES = listOf(0.005, 0.01, 0.015, 0.03, 0.05)

    /**
     * Ranked by the training period only, so the validation column stays an honest check of the choice.
     * Pairs with too few training trades are left out. [onRow] runs before each pair and may throw to cancel.
     */
    fun run(
        candles: List<Candle>,
        intervalMillis: Long,
        costPerSide: Double,
        regimeFilter: Boolean,
        strategy: EntryStrategy,
        exits: ExitRules = ExitRules(),
        onRow: () -> Unit = {}
    ): List<ExitGridRow> = TAKE_PROFITS.flatMap { tp -> STOP_LOSSES.map { sl -> tp to sl } }
        .map { (tp, sl) ->
            onRow()
            val result = StrategyEvaluator.evaluate(candles, tp, sl, intervalMillis, costPerSide, regimeFilter, strategy, exits)
            ExitGridRow(tp, sl, result.training, result.validation)
        }
        .filter { it.training.totalTrades >= MIN_TRAINING_TRADES }
        .sortedByDescending { it.training.expectancy }
}
