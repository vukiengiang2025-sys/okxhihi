package com.example.okxkelly.domain

import com.example.okxkelly.data.model.Candle
import com.example.okxkelly.data.model.Trade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExitRulesTest {
    private val trade = Trade(entryPrice = 100.0, entryTime = 1L)
    private fun candle(low: Double, high: Double, close: Double = low) = Candle(1L, close, high, low, close, 0.0, 0.0, 0.0, true)

    @Test fun defaultRulesMatchTheFixedExits() {
        for (bar in listOf(candle(98.9, 103.0), candle(99.5, 102.0), candle(99.5, 101.0))) {
            val step = ExitRules().advance(trade, bar, 500, 0.02, 0.01)
            assertEquals(KellyStrategy.exitRatioOnCandle(100.0, bar, 0.02, 0.01), step.grossRatio)
            assertEquals(trade, step.trade)
        }
    }

    @Test fun trailingStopFollowsOnlyEarlierHighs() {
        val rules = ExitRules(trailingStop = true)
        // This candle spans more than the stop distance, but its high may have come last.
        val first = rules.advance(trade, candle(99.5, 104.0), 1, 0.10, 0.01)
        assertNull(first.grossRatio)
        val second = rules.advance(first.trade, candle(102.0, 103.5), 2, 0.10, 0.01)
        assertEquals(104.0 * 0.99 / 100.0 - 1.0, second.grossRatio!!, 1e-12)
    }

    @Test fun trailingStopStartsAtTheFixedStop() {
        val step = ExitRules(trailingStop = true).advance(trade, candle(98.0, 100.5), 1, 0.10, 0.01)
        assertEquals(-0.01, step.grossRatio!!, 1e-12)
    }

    @Test fun timeExitSellsAtTheCloseOfTheLastAllowedBar() {
        val rules = ExitRules(maxBars = 3)
        val bar = candle(99.5, 101.0, close = 100.7)
        assertNull(rules.advance(trade, bar, 2, 0.02, 0.01).grossRatio)
        assertEquals(0.007, rules.advance(trade, bar, 3, 0.02, 0.01).grossRatio!!, 1e-12)
        assertEquals("a stop on that bar still comes first", -0.01, rules.advance(trade, candle(98.0, 101.0), 3, 0.02, 0.01).grossRatio!!, 1e-12)
    }

    @Test fun calculatorMatchesTheKellyFormula() {
        val result = KellyCalculator.of(50.0, 2.0, 1.0)!!
        assertEquals(0.25, result.riskShare, 1e-12)
        assertEquals(0.005, result.expectancy, 1e-12)
        assertEquals("spot cannot borrow", 1.0, result.positionShare(1.0), 1e-12)
        assertEquals(0.0, KellyCalculator.of(30.0, 1.0, 1.0)!!.positionShare(1.0), 0.0)
        assertNull(KellyCalculator.of(101.0, 1.0, 1.0))
        assertNull(KellyCalculator.of(50.0, null, 1.0))
    }
}
