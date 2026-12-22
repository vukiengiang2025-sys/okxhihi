package com.example.okxkelly.domain

import com.example.okxkelly.data.model.Candle
import com.example.okxkelly.data.model.Trade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TradingToolsTest {
    private fun trade(net: Double) = Trade(entryPrice = 100.0, entryTime = 1L, exitTime = 2L, profitRatio = net, won = net > 0)

    private fun series(closes: List<Double>) = closes.mapIndexed { i, close ->
        val open = closes.getOrElse(i - 1) { close }
        Candle((i + 1L) * 60_000, open, maxOf(open, close), minOf(open, close), close, 0.0, 0.0, 0.0, true)
    }

    @Test fun planLosesExactlyTheKellyRiskAtTheStop() {
        val plan = PositionSizer.plan(1_000.0, 50.0, 0.02, 0.01, 0.001, riskFraction = 0.005)!!
        assertEquals(5.0, plan.lossAtStop, 1e-9)
        assertFalse(plan.cappedByCapital)
        assertEquals(49.5, plan.stopLossPrice, 1e-9)
        // Selling at the stop and paying the exit cost must reproduce the promised loss.
        assertEquals(plan.spend - plan.lossAtStop, plan.quantity * plan.stopLossPrice * 0.999, 1e-9)
        assertEquals(plan.spend + plan.profitAtTarget, plan.quantity * plan.takeProfitPrice * 0.999, 1e-9)
    }

    @Test fun planNeverSpendsMoreThanCapital() {
        val plan = PositionSizer.plan(1_000.0, 50.0, 0.02, 0.01, 0.001, riskFraction = 0.2)!!
        assertEquals(1_000.0, plan.spend, 1e-9)
        assertTrue(plan.cappedByCapital)
        assertNull(PositionSizer.plan(1_000.0, 50.0, 0.02, 0.01, 0.001, riskFraction = 0.0))
    }

    @Test fun reportCompoundsTradesAndTracksDrawdownAndStreak() {
        val report = PerformanceReport.of(listOf(trade(0.02), trade(-0.01), trade(-0.01), trade(0.02)), 0.1, 0.01)
        assertEquals(1.2 * 0.9 * 0.9 * 1.2 - 1.0, report.totalReturn, 1e-9)
        assertEquals(1.0 - 0.81, report.maxDrawdown, 1e-9)
        assertEquals(2.0, report.profitFactor!!, 1e-9)
        assertEquals(2, report.longestLosingStreak)
        assertNull(PerformanceReport.of(listOf(trade(0.02)), 0.1, 0.01).profitFactor)
    }

    @Test fun readingReportsOversoldThenBuyOnTheCrossingBar() {
        val falling = (0..149).map { 200.0 - it * 0.5 }
        assertEquals(SignalState.OVERSOLD, MarketSignals.read(series(falling), false)?.state)
        val crossed = MarketSignals.read(series(falling + (falling.last() + 8.0)), false)
        assertEquals(SignalState.BUY, crossed?.state)
        // Fewer than 201 bars: the regime is unknown, so a filtered strategy must not trade.
        assertEquals(SignalState.FILTERED, MarketSignals.read(series(falling + (falling.last() + 8.0)), true)?.state)
        assertNull(MarketSignals.read(series(falling.take(50)), false))
    }

    @Test fun readingIgnoresTheUnfinishedCandle() {
        val falling = series((0..149).map { 200.0 - it * 0.5 })
        val unfinished = series(listOf(300.0)).single().copy(timestamp = falling.last().timestamp + 60_000, confirm = false)
        assertEquals(SignalState.OVERSOLD, MarketSignals.read(falling + unfinished, false)?.state)
    }

    @Test fun slippageWalksTheBook() {
        val asks = listOf(BookLevel(100.0, 1.0), BookLevel(110.0, 1.0))
        assertEquals(0.0, MarketSignals.buySlippage(asks, 100.0)!!, 1e-9)
        assertEquals(0.05, MarketSignals.buySlippage(asks, 210.0)!!, 1e-9)
        assertNull(MarketSignals.buySlippage(asks, 211.0))
    }

    @Test fun spreadAndImbalanceUseBothSides() {
        val bids = listOf(BookLevel(99.0, 3.0))
        val asks = listOf(BookLevel(101.0, 1.0))
        assertEquals(0.02, MarketSignals.spread(bids, asks)!!, 1e-9)
        assertEquals((297.0 - 101.0) / 398.0, MarketSignals.imbalance(bids, asks)!!, 1e-9)
        assertNull(MarketSignals.spread(emptyList(), asks))
    }
}
