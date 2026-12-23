package com.example.okxkelly.alerts

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.okxkelly.data.AppStores
import com.example.okxkelly.data.MarketRepository
import com.example.okxkelly.data.StrategyConfig
import com.example.okxkelly.data.api.NetworkClients
import com.example.okxkelly.data.api.OkxIntervals
import com.example.okxkelly.domain.PaperEngine
import com.example.okxkelly.domain.PaperSession
import com.example.okxkelly.domain.SignalState
import com.example.okxkelly.ui.AppLink
import com.example.okxkelly.ui.AppTab
import com.example.okxkelly.widget.PaperWidget
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val WORK_NAME = "monitor"
private const val PERIOD_MINUTES = 15L
private const val MAX_RETRIES = 2

/** Runs everything that must continue while the app is closed. Late runs are safe because candles are replayed. */
class MonitorWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val monitor = BackgroundMonitor(applicationContext)
        val failures = listOf<suspend () -> Unit>(
            monitor::advanceSessions, monitor::checkPriceAlerts, monitor::scanSignals, monitor::reportWeek
        ).count { step -> !succeeds(step) }
        BackgroundMonitor.sync(applicationContext)
        // Each retry waits longer, so a pair that always fails must not hold back everything else.
        return if (failures == 0 || runAttemptCount >= MAX_RETRIES) Result.success() else Result.retry()
    }

    /** One failing step must not keep the others from running. */
    private suspend fun succeeds(step: suspend () -> Unit): Boolean = try {
        step()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }
}

class BackgroundMonitor(private val context: Context) {
    private val stores = AppStores.get(context)
    private val repository = MarketRepository(NetworkClients.okxService)

    /** Replays missed candles of every running session. Rethrows the first failure after trying all of them. */
    suspend fun advanceSessions() =
        tryEach(stores.paper.sessions.value.filter { it.isRunning && it.mayHaveNewCandle(System.currentTimeMillis()) }, ::advance)

    private suspend fun <T> tryEach(items: Collection<T>, step: suspend (T) -> Unit) {
        var failure: Exception? = null
        for (item in items) {
            try {
                step(item)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failure = failure ?: e
            }
        }
        failure?.let { throw it }
    }

    private suspend fun advance(session: PaperSession) {
        val interval = OkxIntervals.intervalMillis(session.bar) ?: error("Khung nến không hợp lệ")
        val candles = repository.candlesSince(session.instId, session.bar, session.lastCandleTime)
        // No suspension after the update, so a cancelled caller cannot lose the notification.
        withContext(Dispatchers.IO) {
            val (before, after) = stores.paper.update(session.id) { PaperEngine.advance(it, candles, interval) } ?: return@withContext
            if (before == after) return@withContext
            paperUpdateText(before, after)?.let {
                AppNotifications.post(
                    context, AlertChannel.PAPER, session.id.toString(), "Mô phỏng ${after.instId} · ${after.bar}", it,
                    AppLink(AppTab.PAPER, sessionId = session.id)
                )
            }
            PaperWidget.refresh(context)
        }
    }

    suspend fun checkPriceAlerts() {
        val pending = stores.priceAlerts.alerts.value.filter { it.isPending }
        tryEach(pending.groupBy { it.instId }.entries) { (instId, alerts) ->
            val candles = repository.priceHistory(instId, alerts.minOf { it.checkedUntil })
            withContext(Dispatchers.IO) {
                for (alert in alerts) {
                    val triggered = stores.priceAlerts.update(alert.id) { it.check(candles, System.currentTimeMillis()) } ?: continue
                    AppNotifications.post(
                        context, AlertChannel.PRICE, alert.id.toString(),
                        "$instId ${if (triggered.above) "đã lên" else "đã xuống"} ${plainPrice(triggered.price)}",
                        "Giá mới nhất ${plainPrice(candles.last().close)}.",
                        AppLink(AppTab.ANALYSIS, instId = instId)
                    )
                }
            }
        }
    }

    suspend fun scanSignals() {
        val config = stores.config.load()
        if (!config.alertsEnabled || !supportsSignals(config.bar) || !AppNotifications.canNotify(context)) return
        repository.scan(config.bar, config.regimeFilter, config.strategy, config.scanScope).rows
            .filter { it.reading.state == SignalState.BUY }
            .filter { stores.config.markNotified(it.instId, config.bar, config.strategy, it.reading.candleTime) }
            .forEach { row ->
                AppNotifications.post(
                    context, AlertChannel.SIGNALS, row.instId,
                    "${row.instId} · ${config.bar}: ${config.strategy.label}",
                    "${config.strategy.rule}. Giá ${plainPrice(row.price)}. Chạm để xem backtest của cặp này.",
                    AppLink(AppTab.ANALYSIS, row.instId, config.bar, config.strategy)
                )
            }
    }

    @Suppress("RedundantSuspendModifier") // Same shape as the other steps of the worker.
    suspend fun reportWeek() {
        val now = System.currentTimeMillis()
        if (!stores.config.load().weeklyReport || now - stores.config.lastReportAt < WEEK_MILLIS) return
        weeklyReportText(stores.paper.sessions.value, now - WEEK_MILLIS)?.let {
            AppNotifications.post(context, AlertChannel.REPORT, "week", "Tuần mô phỏng vừa qua", it, AppLink(AppTab.PAPER))
        }
        stores.config.lastReportAt = now
    }

    companion object {
        val WEEK_MILLIS = TimeUnit.DAYS.toMillis(7)

        /** Android runs periodic work at most every 15 minutes, so shorter candles would be missed. */
        fun supportsSignals(bar: String): Boolean =
            (OkxIntervals.intervalMillis(bar) ?: 0L) >= TimeUnit.MINUTES.toMillis(PERIOD_MINUTES)

        /** Schedules the worker while anything needs it and removes it otherwise. */
        fun sync(context: Context) {
            val stores = AppStores.get(context)
            val config = stores.config.load()
            val needed = config.alertsEnabled || config.weeklyReport || stores.paper.sessions.value.any { it.isRunning } ||
                stores.priceAlerts.alerts.value.any { it.isPending }
            val workManager = WorkManager.getInstance(context)
            if (!needed) {
                workManager.cancelUniqueWork(WORK_NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<MonitorWorker>(PERIOD_MINUTES, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            workManager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}

/** The pairs to scan: the watchlist when it is selected and not empty, otherwise null for the most traded pairs. */
val StrategyConfig.scanScope: Set<String>? get() = watchlist.takeIf { scanWatchlist && it.isNotEmpty() }

/** A new candle closes two intervals after the last processed one opened, so earlier polls need no request. */
internal fun PaperSession.mayHaveNewCandle(now: Long): Boolean {
    val last = lastCandleTime ?: return true
    val interval = OkxIntervals.intervalMillis(bar) ?: return true
    return now >= last + 2 * interval
}
