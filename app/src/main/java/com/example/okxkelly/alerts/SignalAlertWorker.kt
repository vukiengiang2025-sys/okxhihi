package com.example.okxkelly.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.okxkelly.MainActivity
import com.example.okxkelly.R
import com.example.okxkelly.data.MarketRepository
import com.example.okxkelly.data.ScanRow
import com.example.okxkelly.data.StrategyConfigStore
import com.example.okxkelly.data.api.NetworkClients
import com.example.okxkelly.data.api.OkxIntervals
import com.example.okxkelly.domain.SignalState
import java.io.IOException
import java.math.BigDecimal
import java.util.concurrent.TimeUnit
import retrofit2.HttpException

private const val WORK_NAME = "signal_alerts"
private const val CHANNEL_ID = "signals"
private const val PERIOD_MINUTES = 15L

/** Periodically scans the most traded pairs with the saved timeframe and filter, and reports new signals. */
class SignalAlertWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val store = StrategyConfigStore(applicationContext)
        val config = store.load()
        if (!config.alertsEnabled || !SignalAlerts.supports(config.bar) || !SignalAlerts.canNotify(applicationContext)) {
            return Result.success()
        }
        return try {
            MarketRepository(NetworkClients.okxService).scan(config.bar, config.regimeFilter).rows
                .filter { it.reading.state == SignalState.BUY }
                .filter { store.markNotified(it.instId, config.bar, it.reading.candleTime) }
                .forEach { SignalAlerts.notify(applicationContext, it, config.bar) }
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

    fun canNotify(context: Context): Boolean =
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED) && NotificationManagerCompat.from(context).areNotificationsEnabled()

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

    fun notify(context: Context, row: ScanRow, bar: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Tín hiệu RSI", NotificationManager.IMPORTANCE_DEFAULT)
        )
        val openApp = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val price = BigDecimal.valueOf(row.price).stripTrailingZeros().toPlainString()
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_signal)
            .setContentTitle("${row.instId} · $bar: RSI cắt lên 30")
            .setContentText("Giá $price. Kiểm tra backtest của cặp này trước khi vào lệnh.")
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(row.instId.hashCode(), notification)
    }
}
