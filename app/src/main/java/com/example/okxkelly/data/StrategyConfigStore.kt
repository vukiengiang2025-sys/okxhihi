package com.example.okxkelly.data

import android.content.Context
import androidx.core.content.edit
import com.example.okxkelly.domain.EntryStrategy

/** Strategy settings that survive a restart. Numeric inputs stay as typed; they are validated when used. */
data class StrategyConfig(
    val instId: String = "BTC-USDT",
    val strategy: EntryStrategy = EntryStrategy.RSI_REVERSAL,
    val bar: String = "1H",
    val historyLimit: Int = 1_000,
    val startCapital: Double = 1000.0,
    val tpPercent: String = "2.0",
    val slPercent: String = "1.0",
    val feePercent: String = "0.10",
    val slippagePercent: String = "0.02",
    val regimeFilter: Boolean = false,
    val kellyMultiplier: Double = 0.5,
    val simMode: String = "continuous",
    val maxTrades: Int = 5,
    val alertsEnabled: Boolean = false
)

class StrategyConfigStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("okx_kelly_config", Context.MODE_PRIVATE)

    fun load(): StrategyConfig {
        val default = StrategyConfig()
        return StrategyConfig(
            instId = prefs.getString("instId", null) ?: default.instId,
            strategy = EntryStrategy.entries.firstOrNull { it.name == prefs.getString("strategy", null) } ?: default.strategy,
            bar = prefs.getString("bar", null) ?: default.bar,
            historyLimit = prefs.getInt("historyLimit", default.historyLimit),
            startCapital = prefs.getString("startCapital", null)?.toDoubleOrNull() ?: default.startCapital,
            tpPercent = prefs.getString("tpPercent", null) ?: default.tpPercent,
            slPercent = prefs.getString("slPercent", null) ?: default.slPercent,
            feePercent = prefs.getString("feePercent", null) ?: default.feePercent,
            slippagePercent = prefs.getString("slippagePercent", null) ?: default.slippagePercent,
            regimeFilter = prefs.getBoolean("regimeFilter", default.regimeFilter),
            kellyMultiplier = prefs.getString("kellyMultiplier", null)?.toDoubleOrNull() ?: default.kellyMultiplier,
            simMode = prefs.getString("simMode", null) ?: default.simMode,
            maxTrades = prefs.getInt("maxTrades", default.maxTrades),
            alertsEnabled = prefs.getBoolean("alertsEnabled", default.alertsEnabled)
        )
    }

    fun save(config: StrategyConfig) = prefs.edit {
        putString("instId", config.instId)
        putString("strategy", config.strategy.name)
        putString("bar", config.bar)
        putInt("historyLimit", config.historyLimit)
        putString("startCapital", config.startCapital.toString())
        putString("tpPercent", config.tpPercent)
        putString("slPercent", config.slPercent)
        putString("feePercent", config.feePercent)
        putString("slippagePercent", config.slippagePercent)
        putBoolean("regimeFilter", config.regimeFilter)
        putString("kellyMultiplier", config.kellyMultiplier.toString())
        putString("simMode", config.simMode)
        putInt("maxTrades", config.maxTrades)
        putBoolean("alertsEnabled", config.alertsEnabled)
    }

    /** True the first time a pair signals on a given candle, so one signal produces one notification. */
    fun markNotified(instId: String, bar: String, strategy: EntryStrategy, candleTime: Long): Boolean {
        val key = "notified_${instId}_${bar}_${strategy.name}"
        if (prefs.getLong(key, 0L) >= candleTime) return false
        prefs.edit { putLong(key, candleTime) }
        return true
    }
}
