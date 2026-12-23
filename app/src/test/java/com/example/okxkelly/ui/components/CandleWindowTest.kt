package com.example.okxkelly.ui.components

import com.example.okxkelly.data.model.Candle
import com.example.okxkelly.data.model.Trade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CandleWindowTest {
    private val candles = (1L..500L).map { Candle(it * 60_000, 1.0, 1.0, 1.0, 1.0, 0.0, 0.0, 0.0, true) }

    private fun trade(entry: Int, exit: Int?) =
        Trade(entryPrice = 1.0, entryTime = candles[entry].timestamp, exitTime = exit?.let { candles[it].timestamp })

    @Test fun windowStaysInsideTheSeries() {
        assertEquals(CandleWindow(400, 500), CandleWindow.of(500, 100, 0))
        assertEquals(CandleWindow(0, 100), CandleWindow.of(500, 100, 9_999))
        assertEquals(CandleWindow(0, 60), CandleWindow.of(60, 100, 10))
    }

    @Test fun jumpingToATradeMakesItVisible() {
        for ((entry, exit) in listOf(0 to 3, 250 to 260, 490 to 495, 495 to null)) {
            val window = CandleWindow.of(500, 100, CandleWindow.fromEndForTrade(candles, trade(entry, exit), 100)!!)
            assertTrue("$entry in $window", entry in window.start until window.end)
            assertTrue((exit ?: 499) in window.start until window.end)
        }
        assertNull(CandleWindow.fromEndForTrade(candles, Trade(entryPrice = 1.0, entryTime = 5L), 100))
    }
}
