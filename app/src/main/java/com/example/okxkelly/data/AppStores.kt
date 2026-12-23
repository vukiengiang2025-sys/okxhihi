package com.example.okxkelly.data

import android.content.Context
import androidx.annotation.VisibleForTesting
import com.example.okxkelly.data.model.Candle
import java.io.File
import kotlinx.serialization.Serializable

/** Candles of the last backtest, so reopening the app shows it without a download. */
@Serializable
data class CachedCandles(val instId: String, val bar: String, val historyLimit: Int, val candles: List<Candle>)

/** One instance per process, because the app and the background worker change the same files. */
class AppStores private constructor(context: Context) {
    private val directory = context.filesDir
    val config = StrategyConfigStore(context)
    val paper by lazy { PaperSessionStore(File(directory, "paper_sessions.json")) }
    val priceAlerts by lazy { PriceAlertStore(File(directory, "price_alerts.json")) }
    val candles by lazy { JsonFile(File(directory, "last_backtest.json"), CachedCandles.serializer()) }

    companion object {
        @Volatile
        private var instance: AppStores? = null

        fun get(context: Context): AppStores = instance ?: synchronized(this) {
            instance ?: AppStores(context.applicationContext).also { instance = it }
        }

        /** Tests start a new process for every case, in effect; the singleton must follow. */
        @VisibleForTesting
        internal fun resetForTest() {
            instance = null
        }
    }
}
