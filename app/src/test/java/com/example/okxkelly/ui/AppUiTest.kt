package com.example.okxkelly.ui

import android.Manifest
import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.okxkelly.MainActivity
import com.example.okxkelly.data.AppStores
import com.example.okxkelly.data.CachedCandles
import com.example.okxkelly.data.StrategyConfig
import com.example.okxkelly.data.model.Candle
import com.example.okxkelly.domain.EntryStrategy
import kotlin.math.exp
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Opens the real activity. Candles come from the cache, so no test needs the network. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class AppUiTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val stores get() = AppStores.get(context)

    /** Drifts upwards, so at least one strategy earns a positive Kelly fraction. */
    private fun candles(): List<Candle> {
        val random = Random(11)
        var price = 100.0
        val end = System.currentTimeMillis() / HOUR * HOUR - HOUR
        return (0 until 1_000).map { index ->
            val open = price
            price *= exp((random.nextDouble() - 0.47) * 0.02)
            Candle(end - (999 - index) * HOUR, open, maxOf(open, price) * 1.002, minOf(open, price) * 0.998, price, 1.0, 1.0, 1.0, true)
        }
    }

    @Before fun seed() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        AppStores.resetForTest()
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        stores.config.save(StrategyConfig(strategy = EntryStrategy.BREAKOUT, onboarded = true))
        stores.candles.write(CachedCandles("BTC-USDT", "1H", 1_000, candles()))
    }

    private fun launch() = ActivityScenario.launch(MainActivity::class.java)

    private fun waitForText(text: String) = compose.waitUntil(10_000) {
        compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    }

    @Test fun reopeningShowsTheLastBacktestAndStartsASession() {
        launch().use {
            waitForText("Kết luận cho Phá đỉnh")
            compose.onNodeWithTag("analysis_list").performScrollToNode(hasTestTag("start_session"))
            compose.onNodeWithTag("start_session").performClick()
            compose.waitUntil(10_000) { stores.paper.sessions.value.size == 1 }
            waitForText("Đang chạy, kể cả khi đóng app")
            assertEquals("BTC-USDT", stores.paper.sessions.value.single().instId)
            assertTrue(stores.paper.sessions.value.single().positionShare in 0.0..1.0)

            compose.onNodeWithTag("paper_list").performScrollToNode(hasTestTag("end_session"))
            compose.onNodeWithTag("end_session").performClick()
            compose.onNodeWithTag("confirm_button").performClick()
            compose.waitUntil(10_000) { !stores.paper.sessions.value.single().isRunning }
        }
    }

    @Test fun choosingAnotherStrategyUpdatesTheResultWithoutADownload() {
        launch().use {
            waitForText("Kết luận cho Phá đỉnh")
            compose.onNodeWithTag("analysis_list").performScrollToNode(hasTestTag("strategy_EMA_CROSS"))
            compose.onNodeWithTag("strategy_EMA_CROSS").performClick()
            compose.waitUntil(10_000) { stores.config.load().strategy == EntryStrategy.EMA_CROSS }
            compose.waitForIdle()
            compose.onNodeWithTag("analysis_list").performScrollToNode(hasText("Kết luận cho", substring = true))
            waitForText("Kết luận cho EMA cắt lên")
        }
    }

    @Test fun pickingAnExitPairKeepsTheGridOpen() {
        stores.config.save(stores.config.load().copy(advanced = true, tpPercent = "7"))
        launch().use {
            // The list builds only what is near the screen, so look for the button until the backtest is there.
            compose.waitUntil(10_000) {
                runCatching { compose.onNodeWithTag("analysis_list").performScrollToNode(hasTestTag("exit_grid_button")) }.isSuccess
            }
            compose.onNodeWithTag("exit_grid_button").performClick()
            waitForText("Chạm một dòng để dùng")
            compose.onAllNodes(hasTestTag("exit_row")).onFirst().performScrollTo().performClick()
            compose.waitUntil(10_000) { stores.config.load().tpPercent != "7" }
            waitForText("Chạm một dòng để dùng")
        }
    }

    @Test fun firstLaunchShowsTheGuideOnce() {
        stores.config.save(StrategyConfig())
        launch().use {
            repeat(3) { compose.onNodeWithTag("onboarding_next").performClick() }
            compose.waitUntil(10_000) { stores.config.load().onboarded }
            compose.onNodeWithTag("onboarding_next").assertDoesNotExist()
        }
    }

    @Test fun everyTabOpens() {
        launch().use {
            for (tab in AppTab.entries.reversed()) {
                compose.onNodeWithTag("tab_${tab.name}").performClick()
                compose.onNodeWithTag("tab_${tab.name}").assertIsSelected()
            }
        }
    }

    @Test fun notificationOpensItsPair() {
        val link = AppLink(AppTab.ANALYSIS, "ETH-USDT", "4H", EntryStrategy.EMA_CROSS)
        ActivityScenario.launch<MainActivity>(link.toIntent(context, MainActivity::class.java)).use {
            compose.waitUntil(10_000) { stores.config.load().instId == "ETH-USDT" }
            assertEquals("4H", stores.config.load().bar)
            assertEquals(EntryStrategy.EMA_CROSS, stores.config.load().strategy)
        }
        val forged = link.copy(instId = "../../evil").toIntent(context, MainActivity::class.java)
        assertEquals(null, AppLink.from(forged)?.instId)
    }

    private companion object {
        const val HOUR = 3_600_000L
    }
}
