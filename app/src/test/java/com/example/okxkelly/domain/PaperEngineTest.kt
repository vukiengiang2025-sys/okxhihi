package com.example.okxkelly.domain

import com.example.okxkelly.alerts.mayHaveNewCandle
import com.example.okxkelly.alerts.paperUpdateText
import com.example.okxkelly.alerts.weeklyReportText
import com.example.okxkelly.data.Backup
import com.example.okxkelly.data.PaperSessionStore
import com.example.okxkelly.data.StrategyConfig
import com.example.okxkelly.data.model.Candle
import com.example.okxkelly.ui.asPercentText
import com.example.okxkelly.ui.tradesCsv
import java.io.File
import kotlin.math.exp
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PaperEngineTest {
    @get:Rule val folder = TemporaryFolder()

    private val interval = 60_000L

    private fun randomWalk(count: Int, seed: Int = 7): List<Candle> {
        val random = Random(seed)
        var price = 100.0
        return (0 until count).map { index ->
            val open = price
            price *= exp((random.nextDouble() - 0.5) * 0.008)
            Candle((index + 1L) * interval, open, maxOf(open, price) + 0.1, minOf(open, price) - 0.1, price, 0.0, 0.0, 0.0, true)
        }
    }

    private fun session(limit: Int? = null, filter: Boolean = false, lastCandleTime: Long? = null) = PaperSession(
        id = 1L, instId = "BTC-USDT", bar = "1m", tpRatio = 0.01, slRatio = 0.01, costPerSide = 0.001, regimeFilter = filter,
        positionShare = 0.5, tradeLimit = limit, startCapital = 1_000.0, backtestWinRate = 0.5, backtestExpectancy = 0.001,
        lastCandleTime = lastCandleTime
    )

    @Test fun replayMatchesTheBacktest() {
        val candles = randomWalk(3_000)
        for ((filter, exits) in listOf(false to ExitRules(), true to ExitRules(), false to ExitRules(true), false to ExitRules(true, 5))) {
            val backtest = KellyStrategy.backtestDetailed(candles, 0.01, 0.01, interval, 0.001, filter, exits = exits)
            val start = session(filter = filter, lastCandleTime = candles[KellyStrategy.MIN_ENTRY_INDEX - 1].timestamp).copy(exits = exits)
            val result = PaperEngine.advance(start, candles, interval)
            assertTrue(backtest.closedTrades.size > 5)
            assertEquals(backtest.closedTrades, result.trades.reversed())
            assertEquals(backtest.openTrade, result.openTrade)
            assertEquals(backtest.metrics.winRate, result.winRate!!, 1e-12)
            assertEquals(backtest.metrics.expectancy, result.expectancy!!, 1e-12)
            assertEquals(1_000.0 * backtest.closedTrades.fold(1.0) { c, t -> c * (1 + 0.5 * t.profitRatio!!) }, result.capital, 1e-6)
        }
    }

    /** The app may poll every bar or wake after hours; both must reach the same state from their own candle windows. */
    @Test fun sleepingSessionCatchesUpToTheSameState() {
        val candles = randomWalk(3_000)
        fun run(filter: Boolean, step: () -> Int): PaperSession {
            var end = KellyStrategy.LIVE_CANDLE_LIMIT
            var current = PaperEngine.advance(session(filter = filter).copy(exits = ExitRules(trailingStop = true, maxBars = 12)), candles.take(end), interval)
            while (end < candles.size) {
                end = minOf(end + step(), candles.size)
                // A live page holds 300 bars, so up to 90 of them are new.
                current = PaperEngine.advance(current, candles.subList(end - KellyStrategy.LIVE_CANDLE_LIMIT, end), interval)
            }
            return current
        }
        for (filter in listOf(false, true)) {
            val everyBar = run(filter) { 1 }
            val random = Random(3)
            assertTrue(everyBar.closedCount > 5)
            assertEquals(everyBar, run(filter) { random.nextInt(1, 91) })
        }
    }

    @Test fun firstRunOnlySetsTheBaseline() {
        val candles = randomWalk(300)
        val result = PaperEngine.advance(session(), candles, interval)
        assertEquals(candles.last().timestamp, result.lastCandleTime)
        assertNull(result.openTrade)
        assertEquals(0, result.closedCount)
        assertEquals(result, PaperEngine.advance(result, candles, interval))
    }

    @Test fun missingCandlesEndTheSessionWithoutTrading() {
        val candles = randomWalk(400)
        val baseline = PaperEngine.advance(session(), candles.take(300), interval)
        val result = PaperEngine.advance(baseline, candles.filterIndexed { i, _ -> i != 310 }, interval)
        assertEquals(PaperEnd.DATA_GAP, result.end)
        assertEquals(baseline.copy(end = PaperEnd.DATA_GAP), result)
        assertEquals(result, PaperEngine.advance(result, candles, interval))
    }

    @Test fun tradeLimitEndsTheSession() {
        val candles = randomWalk(3_000)
        val result = PaperEngine.advance(session(limit = 2, lastCandleTime = candles[200].timestamp), candles, interval)
        assertEquals(2, result.closedCount)
        assertEquals(PaperEnd.LIMIT_REACHED, result.end)
        assertEquals(result.trades.first().exitTime, result.lastCandleTime)
    }

    @Test fun storeSurvivesRestartAndGuardsEndedSessions() {
        val file = File(folder.root, "paper.json")
        val store = PaperSessionStore(file)
        assertTrue(store.start(session()))
        assertTrue(store.start(session().copy(id = 2L, instId = "ETH-USDT")))
        assertFalse("ids must stay unique", store.start(session().copy(id = 2L)))
        val candles = randomWalk(3_000)
        store.update(1L) { PaperEngine.advance(it.copy(lastCandleTime = candles[200].timestamp), candles, interval) }
        assertTrue(store.sessions.value.last().closedCount > 0)
        assertEquals(store.sessions.value, PaperSessionStore(file).sessions.value)

        assertNull(store.update(9L) { it.copy(capital = 0.0) })
        assertNotNull(store.update(1L) { it.copy(end = PaperEnd.STOPPED) })
        // A download that finishes after the stop must not revive the session.
        assertNull(store.update(1L) { it.copy(end = null) })
        store.delete(2L)
        assertEquals("a running session cannot be deleted", 2, store.sessions.value.size)
        store.delete(1L)
        assertEquals(listOf(2L), store.sessions.value.map { it.id })
    }

    @Test fun storeLimitsRunningAndEndedSessions() {
        val store = PaperSessionStore(File(folder.root, "paper.json"))
        for (id in 1L..PaperSessionStore.MAX_RUNNING) assertTrue(store.start(session().copy(id = id)))
        assertFalse(store.start(session().copy(id = 99L)))
        for (id in 100L..160L) {
            store.update(if (id == 100L) 1L else id - 1) { it.copy(end = PaperEnd.STOPPED) }
            assertTrue(store.start(session().copy(id = id)))
        }
        assertEquals(PaperSessionStore.MAX_RUNNING, store.sessions.value.count { it.isRunning })
        assertEquals(PaperSessionStore.MAX_ENDED, store.sessions.value.count { !it.isRunning })
        assertTrue("the newest ended session is kept", store.sessions.value.any { it.id == 159L })
    }

    @Test fun unreadableFileIsSetAside() {
        val file = File(folder.root, "paper.json").apply { writeText("{broken") }
        assertEquals(emptyList<PaperSession>(), PaperSessionStore(file).sessions.value)
        assertEquals("{broken", File(folder.root, "paper.json.bad").readText())
    }

    @Test fun pollsOnlyWhenACandleCanHaveClosed() {
        val waiting = session(lastCandleTime = 10 * interval)
        assertFalse(waiting.mayHaveNewCandle(12 * interval - 1))
        assertTrue(waiting.mayHaveNewCandle(12 * interval))
        assertTrue(session().mayHaveNewCandle(0L))
    }

    @Test fun lossLimitEndsTheSessionAtTheTradeThatReachesIt() {
        val candles = randomWalk(3_000)
        val start = session(lastCandleTime = candles[200].timestamp)
        val free = PaperEngine.advance(start, candles, interval)
        val lowest = free.equity.min() / start.startCapital
        assertTrue("the walk must lose money at some point", lowest < 1.0)
        val limited = PaperEngine.advance(start.copy(maxLossRatio = 1.0 - lowest), candles, interval)
        assertEquals(PaperEnd.LOSS_LIMIT, limited.end)
        assertEquals(free.equity.take(limited.equity.size), limited.equity)
        assertEquals(free.equity.min(), limited.capital, 1e-9)
        assertNotNull(paperUpdateText(start, limited))
    }

    @Test fun backupMovesSessionsToAnotherStore() {
        val candles = randomWalk(3_000)
        val run = PaperEngine.advance(session(lastCandleTime = candles[200].timestamp), candles, interval)
        val backup = Backup(StrategyConfig(tpPercent = "2,5", watchlist = setOf("ETH-USDT")), listOf(run), emptyList())
        val read = Backup.parse(backup.toJson())
        assertEquals(backup, read)

        val store = PaperSessionStore(File(folder.root, "paper.json"))
        assertTrue(store.start(session().copy(id = 5L)))
        assertEquals(1, store.restore(read.sessions))
        store.annotate(run.id, "sau tin CPI")
        assertEquals("sau tin CPI", store.sessions.value.last().note)
        assertEquals("a second restore changes nothing", 0, store.restore(read.sessions))
        assertEquals(listOf(5L, run.id), store.sessions.value.map { it.id })
    }

    @Test fun damagedBackupIsRejected() {
        fun rejects(text: String) = assertThrows(IllegalArgumentException::class.java) { Backup.parse(text) }
        rejects("hello")
        rejects("{}")
        val bad = Backup(StrategyConfig(), listOf(session().copy(bar = "7m")), emptyList())
        rejects(bad.toJson())
        rejects(Backup(StrategyConfig(instId = "../x"), emptyList(), emptyList()).toJson())
    }

    @Test fun exitGridRanksByTrainingAndMatchesASingleBacktest() {
        val candles = randomWalk(3_000)
        val rows = ExitGrid.run(candles, interval, 0.001, false, EntryStrategy.EMA_CROSS)
        assertTrue(rows.size > 5)
        assertEquals(rows.map { it.training.expectancy }.sortedDescending(), rows.map { it.training.expectancy })
        assertTrue(rows.all { it.training.totalTrades >= ExitGrid.MIN_TRAINING_TRADES })
        val best = rows.first()
        val single = StrategyEvaluator.evaluate(candles, best.tpRatio, best.slRatio, interval, 0.001, false, EntryStrategy.EMA_CROSS)
        assertEquals(single.validation, best.validation)
        assertEquals("1.5", 0.015.asPercentText())
        assertEquals("0.01", 0.0001.asPercentText())
    }

    @Test fun weeklyReportCountsOnlyRecentTrades() {
        val candles = randomWalk(3_000)
        val run = PaperEngine.advance(session(lastCandleTime = candles[200].timestamp), candles, interval)
        val recent = run.trades.first()
        val text = weeklyReportText(listOf(run), since = recent.exitTime!!)!!
        assertTrue(text, text.contains(": 1 lệnh"))
        assertNull(weeklyReportText(listOf(run.copy(end = PaperEnd.STOPPED)), since = Long.MAX_VALUE))
        assertTrue(weeklyReportText(listOf(session()), since = 0L)!!.contains("chưa đóng lệnh nào"))
    }

    @Test fun csvHasOneLinePerTradeOldestFirst() {
        val candles = randomWalk(3_000)
        val run = PaperEngine.advance(session(lastCandleTime = candles[200].timestamp), candles, interval)
        val lines = tradesCsv(run).trim().lines()
        assertEquals(run.closedCount + 1, lines.size)
        assertEquals(lines.first().split(",").size, lines[1].split(",").size)
        assertTrue(lines[1].contains(run.trades.last().entryPrice.toString()))
    }

    @Test fun updateTextReportsOnlyChanges() {
        val candles = randomWalk(3_000)
        val before = session(limit = 1, lastCandleTime = candles[200].timestamp)
        val after = PaperEngine.advance(before, candles, interval)
        val text = paperUpdateText(before, after)!!
        assertTrue(text, text.contains("Đóng 1 lệnh giả lập") && text.contains("đủ số lệnh"))
        assertNull(paperUpdateText(before, before.copy(lastCandleTime = 5L)))
        assertNull(paperUpdateText(after, after))
    }
}
