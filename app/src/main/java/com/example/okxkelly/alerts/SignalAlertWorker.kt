package com.example.okxkelly.alerts

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.okxkelly.data.MarketRepository
import com.example.okxkelly.data.ScanRow
import com.example.okxkelly.data.StrategyConfigStore
import com.example.okxkelly.data.api.NetworkClients
import com.example.okxkelly.data.api.OkxIntervals
import com.example.okxkelly.domain.EntryStrategy
import com.example.okxkelly.domain.SignalState
import java.io.IOException
import java.math.BigDecimal
import java.util.concurrent.TimeUnit
import retrofit2.HttpException

private const val WORK_NAME = "signal_alerts"
private const val PERIOD_MINUTES = 15L

/** Periodically scans the most traded pairs with the saved timeframe and filter, and reports new signals. */
class SignalAlertWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val store = StrategyConfigStore(applicationContext)
        val config = store.load()
        if (!config.alertsEnabled || !SignalAlerts.supports(config.bar) || !AppNotifications.canNotify(applicationContext)) {
            return Result.success()
        }
        return try {
            MarketRepository(NetworkClients.okxService).scan(config.bar, config.regimeFilter, config.strategy).rows
                .filter { it.reading.state == SignalState.BUY }
                .filter { store.markNotified(it.instId, config.bar, config.strategy, it.reading.candleTime) }
                .forEach { SignalAlerts.notify(applicationContext, it, config.bar, config.strategy) }
            Result.success()
        } catch (_: IOException) {
            Result.retry()
        } catch (_: HttpException) {
            Result.retry()
        } catch (_: IllegalStateException) {
            Result.retry()
        }
    }
}

object SignalAlerts {
    /** Android runs periodic work at most every 15 minutes, so shorter candles would be missed. */
    fun supports(bar: String): Boolean =
        (OkxIntervals.intervalMillis(bar) ?: 0L) >= TimeUnit.MINUTES.toMillis(PERIOD_MINUTES)

    fun setEnabled(context: Context, enabled: Boolean) {
        val workManager = WorkManager.getInstance(context)
        if (!enabled) {
            workManager.cancelUniqueWork(WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<SignalAlertWorker>(PERIOD_MINUTES, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        workManager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun notify(context: Context, row: ScanRow, bar: String, strategy: EntryStrategy) {
        val price = BigDecimal.valueOf(row.price).stripTrailingZeros().toPlainString()
        AppNotifications.post(
            context,
            AlertChannel.SIGNALS,
            row.instId.hashCode(),
            "${row.instId} · $bar: ${strategy.label}",
            "${strategy.rule}. Giá $price. Kiểm tra backtest của cặp này trước khi vào lệnh."
        )
    }
}
