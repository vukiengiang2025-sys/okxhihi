package com.example.okxkelly.data

import com.example.okxkelly.data.api.MAX_BACKTEST_CANDLES
import com.example.okxkelly.data.api.OkxApiService
import com.example.okxkelly.data.api.OkxIntervals
import com.example.okxkelly.data.api.loadOkxCandleHistory
import com.example.okxkelly.data.api.parseOkxCandle
import com.example.okxkelly.data.model.Candle
import com.example.okxkelly.data.model.OkxTicker
import com.example.okxkelly.domain.BookLevel
import com.example.okxkelly.domain.EntryStrategy
import com.example.okxkelly.domain.KellyStrategy
import com.example.okxkelly.domain.MarketSignals
import com.example.okxkelly.domain.SignalReading
import com.example.okxkelly.domain.SignalState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** Order book and funding are null when OKX did not provide them; they are never replaced by a guess. */
data class MarketSnapshot(
    val reading: SignalReading,
    val asks: List<BookLevel>?,
    val bids: List<BookLevel>?,
    val fundingRate: Double?
)

data class ScanRow(
    val instId: String,
    val price: Double,
    val change24h: Double?,
    val quoteVolume24h: Double,
    val reading: SignalReading
)

/** [failedPairs] had no usable candles, so their signals are unknown rather than absent. */
data class ScanResult(val bar: String, val rows: List<ScanRow>, val failedPairs: List<String>)

const val SCAN_PAIR_COUNT = 15
private const val SCAN_PAUSE_MS = 100L

/** One live page still leaves over 201 warm-up bars, enough for RSI and the regime filter, before this many new ones. */
private const val MAX_MISSED_IN_LIVE_PAGE = 90L
private val STABLE_BASES = setOf("USDC", "DAI", "TUSD", "FDUSD", "USDE", "PYUSD", "USDG", "USD1", "RLUSD", "EURT")

/** Most traded USDT spot pairs, without stablecoin pairs whose RSI carries no trading information. */
fun topPairs(tickers: List<OkxTicker>): List<OkxTicker> = tickers
    .filter { it.instId.endsWith("-USDT") && it.instId.substringBefore('-') !in STABLE_BASES }
    .filter { (it.last.toDoubleOrNull() ?: 0.0) > 0.0 }
    .sortedByDescending { it.volCcy24h.toDoubleOrNull() ?: 0.0 }

fun parseBookLevels(rows: List<List<String>>): List<BookLevel> = rows.mapNotNull { row ->
    val price = row.getOrNull(0)?.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 } ?: return@mapNotNull null
    val quantity = row.getOrNull(1)?.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 } ?: return@mapNotNull null
    BookLevel(price, quantity)
}

class MarketRepository(private val api: OkxApiService) {
    suspend fun recentCandles(instId: String, bar: String): List<Candle> {
        val response = api.getCandles(instId, bar, KellyStrategy.LIVE_CANDLE_LIMIT)
        if (response.code != "0") error(response.msg?.takeIf { it.isNotBlank() } ?: "OKX API error (${response.code})")
        return KellyStrategy.normalizeCandles(response.data.mapNotNull(::parseOkxCandle).filter { it.confirm })
    }

    /**
     * Closed candles covering everything after [since] plus the warm-up the indicators need.
     * A longer absence than the history limit leaves a gap, which the caller must detect.
     */
    suspend fun candlesSince(instId: String, bar: String, since: Long?, now: Long = System.currentTimeMillis()): List<Candle> {
        val interval = OkxIntervals.intervalMillis(bar) ?: error("Khung nến không hợp lệ")
        val missed = if (since == null) 0L else (now - since) / interval
        if (missed <= MAX_MISSED_IN_LIVE_PAGE) return recentCandles(instId, bar)
        val count = (missed + KellyStrategy.LIVE_CANDLE_LIMIT).coerceAtMost(MAX_BACKTEST_CANDLES.toLong()).toInt()
        return loadOkxCandleHistory(count, { limit, after -> api.getHistoryCandles(instId, bar, limit, after) }).candles
    }

    suspend fun snapshot(instId: String, bar: String, regimeFilter: Boolean, strategy: EntryStrategy = EntryStrategy.RSI_REVERSAL): MarketSnapshot {
        val reading = MarketSignals.read(recentCandles(instId, bar), regimeFilter, strategy)
            ?: error("$instId chưa đủ ${KellyStrategy.MIN_LIVE_CANDLES} nến $bar")
        val book = orNull { api.getBook(instId).takeIf { it.code == "0" }?.data?.firstOrNull() }
        val funding = orNull { api.getFundingRate("$instId-SWAP").takeIf { it.code == "0" }?.data?.firstOrNull() }
        return MarketSnapshot(
            reading = reading,
            asks = book?.let { parseBookLevels(it.asks) },
            bids = book?.let { parseBookLevels(it.bids) },
            fundingRate = funding?.fundingRate?.toDoubleOrNull()
        )
    }

    /** USDT spot pairs, most traded first. */
    suspend fun pairs(): List<OkxTicker> {
        val response = api.getTickers()
        if (response.code != "0") error(response.msg?.takeIf { it.isNotBlank() } ?: "OKX API error (${response.code})")
        return topPairs(response.data)
    }

    /** Candles since [since] including the forming one, on the finest timeframe that covers the period in one page. */
    suspend fun priceHistory(instId: String, since: Long, now: Long = System.currentTimeMillis()): List<Candle> {
        val bar = listOf("1m", "15m", "1H", "4H").firstOrNull {
            (now - since) / OkxIntervals.intervalMillis(it)!! < KellyStrategy.LIVE_CANDLE_LIMIT - 1
        } ?: "1D"
        val response = api.getCandles(instId, bar, KellyStrategy.LIVE_CANDLE_LIMIT)
        if (response.code != "0") error(response.msg?.takeIf { it.isNotBlank() } ?: "OKX API error (${response.code})")
        return KellyStrategy.normalizeCandles(response.data.mapNotNull(::parseOkxCandle))
    }

    /** Scans the most traded pairs, or only [watchlist] when given. */
    suspend fun scan(
        bar: String,
        regimeFilter: Boolean,
        strategy: EntryStrategy = EntryStrategy.RSI_REVERSAL,
        watchlist: Set<String>? = null,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): ScanResult {
        val all = pairs()
        val pairs = if (watchlist == null) all.take(SCAN_PAIR_COUNT) else all.filter { it.instId in watchlist }
        val failed = mutableListOf<String>()
        val rows = pairs.mapIndexedNotNull { index, ticker ->
            if (index > 0) delay(SCAN_PAUSE_MS)
            val reading = orNull { MarketSignals.read(recentCandles(ticker.instId, bar), regimeFilter, strategy) }
            onProgress(index + 1, pairs.size)
            if (reading == null) {
                failed += ticker.instId
                return@mapIndexedNotNull null
            }
            val last = ticker.last.toDouble()
            val open = ticker.open24h.toDoubleOrNull()?.takeIf { it > 0.0 }
            ScanRow(ticker.instId, last, open?.let { last / it - 1.0 }, ticker.volCcy24h.toDoubleOrNull() ?: 0.0, reading)
        }
        return ScanResult(bar, rows.sortedWith(compareBy({ it.reading.state.order }, { it.reading.rsi })), failed)
    }

    private suspend fun <T> orNull(block: suspend () -> T?): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}

private val SignalState.order: Int
    get() = when (this) {
        SignalState.BUY -> 0
        SignalState.OVERSOLD -> 1
        SignalState.FILTERED -> 2
        SignalState.NONE -> 3
    }
