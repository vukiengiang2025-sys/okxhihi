package com.example.okxkelly.domain

import com.example.okxkelly.data.model.Candle
import com.example.okxkelly.data.model.Trade
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StrategyEvaluationTest {
    private fun bar(index: Int, open: Double, close: Double, wick: Double = 0.0) = Candle(
        (index + 1L) * 60_000, open, maxOf(open, close) + wick, minOf(open, close) - wick, close, 0.0, 0.0, 0.0, true
    )

    private fun randomWalk(count: Int, seed: Int = 7, volatility: Double = 0.004): List<Candle> {
        val random = Random(seed)
        var price = 100.0
        return (0 until count).map { index ->
            val open = price
            price *= exp((random.nextDouble() - 0.5) * 2 * volatility)
            bar(index, open, price, wick = open * volatility / 4)
        }
    }

    private fun trade(net: Double) = Trade(entryPrice = 100.0, entryTime = 1L, exitTime = 2L, profitRatio = net, won = net > 0)

    @Test fun costsAreChargedOnBothSides() {
        assertEquals(0.02, KellyStrategy.netRatio(0.02, 0.0), 1e-12)
        assertEquals(1.02 * 0.999 / 1.001 - 1.0, KellyStrategy.netRatio(0.02, 0.001), 1e-12)
        assertTrue(KellyStrategy.netRatio(-0.01, 0.001) < -0.0119)
    }

    @Test fun feesRemoveKellyAtFortyPercentWinRate() {
        fun kelly(cost: Double): Double {
            val trades = List(40) { trade(KellyStrategy.netRatio(0.02, cost)) } + List(60) { trade(KellyStrategy.netRatio(-0.01, cost)) }
            return KellyStrategy.computeMetrics(trades, 0.02, 0.01, cost).rawKellyFraction
        }
        assertEquals(0.10, kelly(0.0), 1e-9)
        assertEquals(0.0, kelly(0.001), 0.002)
    }

    @Test fun takeProfitSmallerThanCostsCountsAsLoss() {
        val closed = KellyStrategy.closeTrade(Trade(entryPrice = 100.0, entryTime = 1L), 0.001, 0.001, 2L)
        assertEquals(false, closed.won)
        assertEquals(0.0, KellyStrategy.computeMetrics(listOf(closed), 0.001, 0.01, 0.001).kellyFraction, 0.0)
    }

    @Test fun kellyShrinkageEqualsBreakEvenPseudoTrades() {
        val trades = List(6) { trade(0.02) } + List(4) { trade(-0.01) }
        val metrics = KellyStrategy.computeMetrics(trades, 0.02, 0.01, 0.0)
        val prior = KellyStrategy.KELLY_PRIOR_TRADES
        val shrunkWinRate = (6 + prior / 3.0) / (10 + prior)
        assertEquals(shrunkWinRate - (1 - shrunkWinRate) / 2.0, metrics.kellyFraction, 1e-12)
        assertTrue(metrics.kellyFraction < metrics.rawKellyFraction)
    }

    @Test fun liveWindowReproducesBacktestSignals() {
        val candles = randomWalk(3_000)
        for (strategy in EntryStrategy.entries) {
            val full = strategy.triggers(candles)
            var signals = 0
            for (index in KellyStrategy.LIVE_CANDLE_LIMIT until candles.size) {
                val window = candles.subList(index - KellyStrategy.LIVE_CANDLE_LIMIT + 1, index + 1)
                val live = strategy.triggers(window)
                for (filter in listOf(false, true)) {
                    val expected = KellyStrategy.isEntrySignal(strategy, candles, full, index, filter)
                    assertEquals(expected, KellyStrategy.isEntrySignal(strategy, window, live, window.lastIndex, filter))
                    if (expected) signals++
                }
            }
            assertTrue("$strategy needs signals in the fixture", signals > 5)
        }
    }

    @Test fun regimeSeparatesTrendFromChopAndNeedsBaseline() {
        val trend = (0..250).map { bar(it, 100.0 + it, 101.0 + it) }
        val chop = (0..250).map { bar(it, 100.0 + sin(it.toDouble()), 100.0 + sin(it + 1.0)) }
        assertEquals(true, RegimeDetector.detect(trend)?.isTrend)
        assertEquals(MarketRegime.QUIET_CHOP, RegimeDetector.detect(chop))
        assertNull(RegimeDetector.detect(chop, RegimeDetector.BASELINE_WINDOW - 1))
        assertNotNull(RegimeDetector.detect(chop, RegimeDetector.BASELINE_WINDOW))
    }

    @Test fun regimeFlagsVolatilityExpansion() {
        val bars = (0..250).map {
            val size = if (it > 200) 3.0 else 0.5
            bar(it, 100.0 + size * sin(it.toDouble()), 100.0 + size * sin(it + 1.0))
        }
        assertEquals(MarketRegime.VIOLENT_CHOP, RegimeDetector.detect(bars))
    }

    @Test fun validationNeverSharesTradesWithTraining() {
        val candles = randomWalk(3_000)
        val result = StrategyEvaluator.evaluate(candles, 0.01, 0.01, 60_000L, 0.001, regimeFilter = false)
        val total = result.closedTrades.size
        assertTrue(result.training.totalTrades > 0 && result.validation.totalTrades > 0)
        assertTrue(total - result.training.totalTrades - result.validation.totalTrades in 0..1)

        // Changing only the validation period must leave the sizing untouched.
        val split = (candles.size * StrategyEvaluator.TRAINING_SHARE).toInt()
        val changed = candles.take(split) + candles.drop(split).map {
            it.copy(open = it.open * 1.5, high = it.high * 1.5, low = it.low * 1.5, close = it.close * 1.5)
        }
        assertEquals(result.training, StrategyEvaluator.evaluate(changed, 0.01, 0.01, 60_000L, 0.001, false).training)
    }

    @Test fun regimeFilterOnlyRemovesTrendEntries() {
        val candles = randomWalk(3_000)
        val filtered = StrategyEvaluator.evaluate(candles, 0.01, 0.01, 60_000L, 0.001, regimeFilter = true)
        val indexByTime = candles.withIndex().associate { it.value.timestamp to it.index }
        assertTrue(filtered.closedTrades.isNotEmpty())
        assertTrue(filtered.closedTrades.all { RegimeDetector.detect(candles, indexByTime.getValue(it.entryTime) - 1)?.isTrend == false })
        val open = StrategyEvaluator.evaluate(candles, 0.01, 0.01, 60_000L, 0.001, regimeFilter = false)
        assertEquals(open.validation, filtered.validationOtherFilter)
    }

    @Test fun monteCarloMatchesClosedFormForCertainOutcomes() {
        val wins = MonteCarlo.simulate(listOf(trade(0.02)), 0.1, 0.01, paths = 10, tradesPerPath = 3)!!
        assertEquals(1.2 * 1.2 * 1.2, wins.medianFinal, 1e-9)
        assertEquals(0.0, wins.p95MaxDrawdown, 0.0)
        val losses = MonteCarlo.simulate(listOf(trade(-0.01)), 0.1, 0.01, paths = 10, tradesPerPath = 10)!!
        assertEquals(1.0, losses.lossProbability, 0.0)
        assertEquals(1.0, losses.halfLossProbability, 0.0)
        assertTrue(abs(1.0 - Math.pow(0.9, 10.0) - losses.medianMaxDrawdown) < 1e-9)
    }

    @Test fun monteCarloIsReproducibleAndRejectsEmptyInput() {
        val trades = List(5) { trade(0.02) } + List(7) { trade(-0.01) }
        assertEquals(MonteCarlo.simulate(trades, 0.05, 0.01), MonteCarlo.simulate(trades, 0.05, 0.01))
        assertNull(MonteCarlo.simulate(emptyList(), 0.05, 0.01))
        assertNull(MonteCarlo.simulate(trades, 0.0, 0.01))
    }
}
