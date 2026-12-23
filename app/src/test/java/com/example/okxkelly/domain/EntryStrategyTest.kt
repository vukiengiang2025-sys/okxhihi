package com.example.okxkelly.domain

import com.example.okxkelly.data.model.Candle
import com.example.okxkelly.data.model.SimMetrics
import com.example.okxkelly.data.model.Trade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EntryStrategyTest {
    private fun series(closes: List<Double>) = closes.mapIndexed { i, close ->
        Candle((i + 1L) * 60_000, close, close, close, close, 0.0, 0.0, 0.0, true)
    }

    private fun signals(strategy: EntryStrategy, closes: List<Double>) =
        strategy.triggers(series(closes)).withIndex().filter { it.value }.map { it.index }

    @Test fun breakoutFiresOnlyOnTheFirstCloseAboveTheChannel() {
        assertEquals(listOf(30), signals(EntryStrategy.BREAKOUT, List(30) { 100.0 } + listOf(101.0, 102.0, 103.0)))
        assertEquals(emptyList<Int>(), signals(EntryStrategy.BREAKOUT, List(40) { 100.0 }))
    }

    @Test fun emaCrossFiresOnceWhenAFallTurnsIntoARise() {
        val closes = List(60) { 200.0 - it } + List(40) { 141.0 + 2 * it }
        val found = signals(EntryStrategy.EMA_CROSS, closes)
        assertEquals(1, found.size)
        assertTrue(found.single() > 60)
    }

    @Test fun bollingerFiresWhenPriceReturnsInsideTheBand() {
        val calm = List(40) { if (it % 2 == 0) 100.0 else 101.0 }
        assertEquals(listOf(41), signals(EntryStrategy.BOLLINGER_REVERSAL, calm + listOf(90.0, 100.0)))
        assertEquals(emptyList<Int>(), signals(EntryStrategy.BOLLINGER_REVERSAL, calm))
    }

    @Test fun shortHistoryNeverTriggers() {
        for (strategy in EntryStrategy.entries) {
            assertFalse(strategy.triggers(series(List(12) { 100.0 + it })).any { it })
            assertEquals(0, strategy.triggers(emptyList()).size)
        }
    }

    @Test fun regimeFilterKeepsTrendsForTrendStrategies() {
        val bars = series(List(260) { 100.0 + it })
        val triggers = BooleanArray(bars.size) { true }
        assertTrue(KellyStrategy.isEntrySignal(EntryStrategy.BREAKOUT, bars, triggers, 250, regimeFilter = true))
        assertFalse(KellyStrategy.isEntrySignal(EntryStrategy.RSI_REVERSAL, bars, triggers, 250, regimeFilter = true))
        // The regime is unknown this early, so no filtered strategy may trade.
        assertFalse(KellyStrategy.isEntrySignal(EntryStrategy.BREAKOUT, bars, triggers, 100, regimeFilter = true))
    }

    private fun evaluation(training: List<Double>, validation: List<Double>, buyAndHold: Double = 0.0): StrategyEvaluation {
        fun trades(ratios: List<Double>) = ratios.map { Trade(entryPrice = 1.0, entryTime = 1L, exitTime = 2L, profitRatio = it, won = it > 0) }
        fun metrics(ratios: List<Double>): SimMetrics = KellyStrategy.computeMetrics(trades(ratios), 0.02, 0.01, 0.0)
        return StrategyEvaluation(
            training = metrics(training), validation = metrics(validation), validationOtherFilter = metrics(validation),
            strategy = EntryStrategy.BREAKOUT, tpRatio = 0.02, slRatio = 0.01, regimeFilter = false,
            closedTrades = trades(training + validation), validationTrades = trades(validation),
            validationBuyAndHold = buyAndHold, openTrade = null, currentRegime = null
        )
    }

    private fun mix(wins: Int, losses: Int) = List(wins) { 0.02 } + List(losses) { -0.01 }

    @Test fun verdictNeedsEnoughProfitableAndConsistentTrades() {
        fun level(training: List<Double>, validation: List<Double>) = Verdict.of(evaluation(training, validation), null).level
        assertEquals(VerdictLevel.INCONCLUSIVE, level(mix(15, 5), mix(3, 1)))
        assertEquals(VerdictLevel.AVOID, level(mix(10, 40), mix(10, 10)))
        assertEquals(VerdictLevel.AVOID, level(mix(30, 20), mix(3, 17)))
        // Profitable on both sides, but well within what luck produces.
        assertEquals(VerdictLevel.INCONCLUSIVE, level(mix(9, 16), mix(4, 7)))
        assertEquals(VerdictLevel.TRY_ON_PAPER, level(mix(30, 20), mix(12, 8)))
    }

    @Test fun verdictMentionsLosingToBuyAndHold() {
        val result = evaluation(mix(30, 20), mix(12, 8), buyAndHold = 0.5)
        assertTrue(Verdict.of(result, validationReturn = 0.1).reason.contains("mua và giữ"))
        assertFalse(Verdict.of(result, validationReturn = 0.6).reason.contains("mua và giữ"))
    }
}
