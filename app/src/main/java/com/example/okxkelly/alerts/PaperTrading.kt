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
import com.example.okxkelly.data.PaperSessionStore
import com.example.okxkelly.data.api.NetworkClients
import com.example.okxkelly.data.api.OkxIntervals
import com.example.okxkelly.domain.PaperEngine
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.HttpException

private const val PAPER_WORK_NAME = "paper_session"
private const val PAPER_PERIOD_MINUTES = 15L
private const val PAPER_NOTIFICATION_ID = 1

/** Keeps the paper session moving while the app is closed. Late runs are safe because candles are replayed. */
class PaperSessionWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        PaperTrading.advance(applicationContext)
        Result.success()
    } catch (_: IOException) {
        Result.retry()
    } catch (_: HttpException) {
        Result.retry()
    } catch (_: IllegalStateException) {
        Result.retry()
    }
}

object PaperTrading {
    @Volatile
    private var instance: PaperSessionStore? = null

    fun store(context: Context): PaperSessionStore = instance ?: synchronized(this) {
        instance ?: PaperSessionStore(File(context.applicationContext.filesDir, "paper_session.json")).also { instance = it }
    }

    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<PaperSessionWorker>(PAPER_PERIOD_MINUTES, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(PAPER_WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun cancelWork(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(PAPER_WORK_NAME)
    }

    /** Fetches the candles the running session has missed and replays them. */
    suspend fun advance(context: Context) {
        val store = store(context)
        val session = store.session.value?.takeIf { it.isRunning } ?: return cancelWork(context)
        val interval = OkxIntervals.intervalMillis(session.bar) ?: error("Khung nến không hợp lệ")
        val candles = MarketRepository(NetworkClients.okxService).candlesSince(session.instId, session.bar, session.lastCandleTime)
        // No suspension after the update: ending a session cancels the caller, and the notification must still go out.
        withContext(Dispatchers.IO) {
            val (before, after) = store.update(session.id) { PaperEngine.advance(it, candles, interval) } ?: return@withContext
            paperUpdateText(before, after)?.let {
                AppNotifications.post(context, AlertChannel.PAPER, PAPER_NOTIFICATION_ID, "Mô phỏng ${after.instId} · ${after.bar}", it)
            }
            if (!after.isRunning) cancelWork(context)
        }
    }
}
