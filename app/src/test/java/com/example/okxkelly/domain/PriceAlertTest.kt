package com.example.okxkelly.domain

import com.example.okxkelly.alerts.AppNotifications
import com.example.okxkelly.data.PriceAlertStore
import com.example.okxkelly.data.RiskPreset
import com.example.okxkelly.data.StrategyConfig
import com.example.okxkelly.data.model.Candle
import com.example.okxkelly.data.model.OkxTicker
import com.example.okxkelly.data.number
import com.example.okxkelly.ui.components.matchingPairs
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PriceAlertTest {
    @get:Rule val folder = TemporaryFolder()

    private val minute = 60_000L
    private fun candle(index: Int, low: Double, high: Double, close: Double = (low + high) / 2, confirm: Boolean = true) =
        Candle(index * minute, close, high, low, close, 0.0, 0.0, 0.0, confirm)

    /** Created halfway through the candle that opened at minute 10. */
    private val rise = PriceAlert(id = 10 * minute + 30_000, instId = "BTC-USDT", price = 110.0, above = true)

    @Test fun spikeBetweenTwoChecksTriggers() {
        val result = rise.check(listOf(candle(11, 99.0, 111.0), candle(12, 99.0, 101.0)), now = 5L)
        assertEquals(5L, result.triggeredAt)
    }

    @Test fun pricesFromBeforeTheAlertDoNotTrigger() {
        val result = rise.check(listOf(candle(9, 99.0, 120.0), candle(10, 99.0, 115.0, close = 100.0, confirm = false)), now = 5L)
        assertTrue(result.isPending)
        assertEquals("nothing is skipped before the alert's own start", rise.checkedUntil, result.checkedUntil)
    }

    @Test fun formingCandleIsReadAgainOnTheNextCheck() {
        val first = rise.check(listOf(candle(11, 99.0, 101.0, confirm = false)), now = 5L)
        assertTrue(first.isPending)
        assertFalse(first.check(listOf(candle(11, 99.0, 112.0, close = 100.0)), now = 6L).isPending)
    }

    @Test fun fallTriggersAtOrBelowTheTarget() {
        val fall = rise.copy(price = 90.0, above = false)
        assertTrue(fall.check(listOf(candle(11, 90.1, 95.0)), 5L).isPending)
        assertFalse(fall.check(listOf(candle(11, 90.0, 95.0)), 5L).isPending)
        assertTrue(fall.check(emptyList(), 5L).isPending)
    }

    @Test fun repeatingAlertWaitsUntilThePriceHasLeft() {
        var alert = rise.copy(repeats = true).check(listOf(candle(11, 105.0, 111.0, close = 110.5)), 1L)
        assertEquals(1L, alert.triggeredAt)
        assertTrue(alert.isPending)
        alert = alert.check(listOf(candle(12, 109.5, 111.0)), 2L)
        assertEquals("hovering at the level stays quiet", 1L, alert.triggeredAt)
        alert = alert.check(listOf(candle(13, 108.0, 109.0), candle(14, 109.0, 110.5)), 3L)
        assertEquals(3L, alert.triggeredAt)

        // One spike inside a candle that is still forming must not be reported again by the next check.
        val forming = candle(20, 105.0, 111.0, close = 105.0, confirm = false)
        val once = rise.copy(repeats = true).check(listOf(forming), 4L)
        assertEquals(4L, once.check(listOf(forming), 5L).triggeredAt)
    }

    @Test fun nightIsFrom22To7() {
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 6, 22, 23), (0..23).filter(AppNotifications::isNight))
    }

    @Test fun storeReportsATriggerOnce() {
        val file = File(folder.root, "alerts.json")
        val store = PriceAlertStore(file)
        assertTrue(store.add(rise))
        assertNull(store.update(rise.id) { it.copy(checkedUntil = 1L) })
        assertNotNull(store.update(rise.id) { it.copy(triggeredAt = 7L) })
        assertNull(store.update(rise.id) { it.copy(triggeredAt = 8L) })
        assertEquals(7L, PriceAlertStore(file).alerts.value.single().triggeredAt)
        store.delete(rise.id)
        assertEquals(0, store.alerts.value.size)
    }

    @Test fun pairSearchPutsPrefixAndWatchedFirst() {
        val pairs = listOf("BTC-USDT", "ETH-USDT", "WBTC-USDT", "BTT-USDT").map { OkxTicker(it) }
        assertEquals(listOf("BTC-USDT", "WBTC-USDT"), matchingPairs(pairs, "btc", setOf("WBTC-USDT")).map { it.instId })
        assertEquals("BTT-USDT", matchingPairs(pairs, "", setOf("BTT-USDT")).first().instId)
        assertEquals(1, matchingPairs(pairs, " eth/usdt ", emptySet()).size)
    }

    @Test fun typedNumbersAcceptACommaAndRejectNonsense() {
        assertEquals(1.5, "1,5".number()!!, 0.0)
        assertNull("abc".number())
        assertNull("NaN".number())
        val config = StrategyConfig(tpPercent = "2,5")
        assertEquals(0.025, config.inputs!!.tpRatio, 1e-12)
        assertNull(config.copy(startCapital = "").inputs)
        assertNull(config.copy(slPercent = "0").inputs)
        assertNull(config.copy(feePercent = "4", slippagePercent = "2").inputs)
        assertEquals(RiskPreset.CAREFUL, StrategyConfig().preset)
        assertNull(config.preset)
    }
}
