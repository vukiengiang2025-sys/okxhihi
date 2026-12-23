package com.example.okxkelly.data

import com.example.okxkelly.data.api.OkxApiService
import com.example.okxkelly.data.model.OkxBook
import com.example.okxkelly.data.model.OkxBookResponse
import com.example.okxkelly.data.model.OkxCandleResponse
import com.example.okxkelly.data.model.OkxFundingResponse
import com.example.okxkelly.data.model.OkxTicker
import com.example.okxkelly.data.model.OkxTickerResponse
import com.example.okxkelly.domain.SignalState
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MarketRepositoryTest {
    private fun rows(closes: List<Double>) = closes.mapIndexed { i, close ->
        val open = closes.getOrElse(i - 1) { close }
        listOf("${(i + 1L) * 60_000}", "$open", "${maxOf(open, close)}", "${minOf(open, close)}", "$close", "1", "1", "1", "1")
    }.asReversed()

    private val falling = (0..149).map { 200.0 - it * 0.5 }

    private inner class FakeApi : OkxApiService {
        override suspend fun getCandles(instId: String, bar: String, limit: Int) = when (instId) {
            "BUY-USDT" -> OkxCandleResponse("0", data = rows(falling + (falling.last() + 8.0)))
            "LOW-USDT" -> OkxCandleResponse("0", data = rows(falling))
            else -> throw IOException("offline")
        }
        val history = (1L..1_000L).map { listOf("${it * 60_000}", "1", "1", "1", "1", "1", "1", "1", "1") }.asReversed()
        override suspend fun getHistoryCandles(instId: String, bar: String, limit: Int, after: String?) =
            OkxCandleResponse("0", data = history.filter { after == null || it[0].toLong() < after.toLong() }.take(limit))
        override suspend fun getTickers(instType: String) = OkxTickerResponse(
            "0",
            data = listOf(
                OkxTicker("LOW-USDT", "100", "200", "50"),
                OkxTicker("BUY-USDT", "110", "100", "10"),
                OkxTicker("BAD-USDT", "1", "1", "20"),
                OkxTicker("USDC-USDT", "1", "1", "999"),
                OkxTicker("BTC-EUR", "1", "1", "999")
            )
        )
        override suspend fun getBook(instId: String, size: Int) =
            OkxBookResponse("0", data = listOf(OkxBook(asks = listOf(listOf("101", "2", "0", "1")), bids = listOf(listOf("bad", "2")))))
        override suspend fun getFundingRate(instId: String): OkxFundingResponse = OkxFundingResponse("51001", "no swap")
    }

    @Test fun scanPutsSignalsFirstAndReportsUnreadablePairs() = runBlocking {
        val result = MarketRepository(FakeApi()).scan("1H", regimeFilter = false)
        assertEquals(listOf("BUY-USDT", "LOW-USDT"), result.rows.map { it.instId })
        assertEquals(SignalState.BUY, result.rows.first().reading.state)
        assertEquals(0.1, result.rows.first().change24h!!, 1e-9)
        assertEquals(listOf("BAD-USDT"), result.failedPairs)
    }

    @Test fun scanCanBeLimitedToTheWatchlist() = runBlocking {
        val result = MarketRepository(FakeApi()).scan("1H", regimeFilter = false, watchlist = setOf("LOW-USDT"))
        assertEquals(listOf("LOW-USDT"), result.rows.map { it.instId })
        assertEquals(emptyList<String>(), result.failedPairs)
    }

    @Test fun longAbsenceLoadsHistoryBackToTheLastSeenCandle() = runBlocking {
        val repository = MarketRepository(FakeApi())
        val now = 1_001L * 60_000
        val caughtUp = repository.candlesSince("LOW-USDT", "1m", since = 600L * 60_000, now = now)
        assertEquals(1_000L * 60_000, caughtUp.last().timestamp)
        // 401 missed bars plus the 300-bar warm-up.
        assertEquals(701, caughtUp.size)
        assertEquals(150, repository.candlesSince("LOW-USDT", "1m", since = now - 90 * 60_000, now = now).size)
        assertEquals(150, repository.candlesSince("LOW-USDT", "1m", since = null, now = now).size)
    }

    @Test fun snapshotKeepsMissingFundingNull() = runBlocking {
        val snapshot = MarketRepository(FakeApi()).snapshot("LOW-USDT", "1H", regimeFilter = false)
        assertNull(snapshot.fundingRate)
        assertEquals(101.0, snapshot.asks!!.single().price, 0.0)
        assertEquals(0, snapshot.bids!!.size)
    }
}
