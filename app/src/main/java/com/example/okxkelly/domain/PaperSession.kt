package com.example.okxkelly.domain

import com.example.okxkelly.data.model.Candle
import com.example.okxkelly.data.model.Trade
import kotlinx.serialization.Serializable

private const val MAX_RECENT_TRADES = 500
private const val MAX_EQUITY_POINTS = 2_000

enum class PaperEnd { STOPPED, LIMIT_REACHED, DATA_GAP, LOSS_LIMIT }

/**
 * A forward test with its strategy frozen at the start, so later edits in the app cannot change it.
 * [positionShare] is the share of capital spent per trade. [trades] is newest first and trimmed;
 * the counters cover the whole session. The session is running while [end] is null.
 */
@Serializable
data class PaperSession(
    val id: Long,
    val instId: String,
    val bar: String,
    val tpRatio: Double,
    val slRatio: Double,
    val costPerSide: Double,
    val regimeFilter: Boolean,
    val positionShare: Double,
    val tradeLimit: Int?,
    val startCapital: Double,
    val backtestWinRate: Double,
    val backtestExpectancy: Double,
    val strategy: EntryStrategy = EntryStrategy.RSI_REVERSAL,
    /** The session ends once this share of the starting capital is lost. */
    val maxLossRatio: Double? = null,
    val exits: ExitRules = ExitRules(),
    /** Free text from the user. */
    val note: String = "",
    val capital: Double = startCapital,
    val lastCandleTime: Long? = null,
    val lastClose: Double? = null,
    val openTrade: Trade? = null,
    val trades: List<Trade> = emptyList(),
    val equity: List<Double> = listOf(startCapital),
    val closedCount: Int = 0,
    val winCount: Int = 0,
    val netRatioSum: Double = 0.0,
    val end: PaperEnd? = null
) {
    val isRunning: Boolean get() = end == null
    val winRate: Double? get() = if (closedCount > 0) winCount.toDouble() / closedCount else null
    val expectancy: Double? get() = if (closedCount > 0) netRatioSum / closedCount else null

    /** Net result of the open trade if it were sold at the last processed close. */
    val openNetRatio: Double?
        get() {
            val entry = openTrade?.entryPrice ?: return null
            val close = lastClose ?: return null
            return KellyStrategy.netRatio(close / entry - 1.0, costPerSide)
        }
}

object PaperEngine {
    /**
     * Replays every closed candle the session has not seen, using the backtest's execution rules.
     * The result depends only on the candles, so a session that was asleep catches up to the same state.
     * [candles] must reach far enough back for the indicators to settle before the first unseen candle.
     */
    fun advance(session: PaperSession, candles: List<Candle>, intervalMillis: Long): PaperSession {
        if (!session.isRunning) return session
        val bars = KellyStrategy.normalizeCandles(candles.filter { it.confirm })
        if (bars.size < KellyStrategy.MIN_LIVE_CANDLES) {
            error("Cần ít nhất ${KellyStrategy.MIN_LIVE_CANDLES} nến đã đóng để chỉ báo khớp với backtest (nhận ${bars.size})")
        }
        // The first call only sets the baseline; history from before the session never opens a trade.
        val since = session.lastCandleTime
            ?: return session.copy(lastCandleTime = bars.last().timestamp, lastClose = bars.last().close)
        val firstUnseen = bars.indexOfFirst { it.timestamp > since }
        if (firstUnseen < 0) return session
        if (KellyStrategy.hasCandleGap(since, bars.subList(firstUnseen, bars.size), intervalMillis)) {
            return session.copy(end = PaperEnd.DATA_GAP)
        }

        val triggers = session.strategy.triggers(bars)
        var current = session
        for (index in firstUnseen until bars.size) {
            val candle = bars[index]
            val trade = current.openTrade
                ?: if (index >= KellyStrategy.MIN_ENTRY_INDEX && KellyStrategy.isEntrySignal(session.strategy, bars, triggers, index - 1, session.regimeFilter)) {
                    Trade(entryPrice = candle.open, entryTime = candle.timestamp)
                } else {
                    null
                }
            val step = trade?.let {
                session.exits.advance(it, candle, (candle.timestamp - it.entryTime) / intervalMillis + 1, session.tpRatio, session.slRatio)
            }
            current = current.copy(openTrade = step?.trade, lastCandleTime = candle.timestamp, lastClose = candle.close)
            val grossRatio = step?.grossRatio
            if (step != null && grossRatio != null) {
                current = close(current, KellyStrategy.closeTrade(step.trade, grossRatio, session.costPerSide, candle.timestamp))
                if (!current.isRunning) break
            }
        }
        return current
    }

    private fun close(session: PaperSession, trade: Trade): PaperSession {
        val net = trade.profitRatio ?: error("Closed trade has no result")
        val capital = session.capital * (1.0 + session.positionShare * net)
        val closedCount = session.closedCount + 1
        return session.copy(
            capital = capital,
            openTrade = null,
            trades = (listOf(trade) + session.trades).take(MAX_RECENT_TRADES),
            equity = (session.equity + capital).takeLast(MAX_EQUITY_POINTS),
            closedCount = closedCount,
            winCount = session.winCount + if (net > 0.0) 1 else 0,
            netRatioSum = session.netRatioSum + net,
            end = when {
                session.maxLossRatio != null && capital <= session.startCapital * (1.0 - session.maxLossRatio) -> PaperEnd.LOSS_LIMIT
                session.tradeLimit != null && closedCount >= session.tradeLimit -> PaperEnd.LIMIT_REACHED
                else -> null
            }
        )
    }
}
