package com.example.okxkelly.data

import android.content.Context
import androidx.core.content.edit
import com.example.okxkelly.data.api.OkxIntervals
import com.example.okxkelly.domain.EntryStrategy
import com.example.okxkelly.domain.ExitRules
import com.example.okxkelly.domain.KellyStrategy
import kotlinx.serialization.Serializable

enum class ThemeMode(val label: String) { SYSTEM("Theo máy"), LIGHT("Sáng"), DARK("Tối") }

enum class SimMode(val label: String) { CONTINUOUS("Liên tục"), SINGLE("1 lệnh"), LIMITED("N lệnh") }

/** TP, SL and holding rules that suit one appetite for risk. */
enum class RiskPreset(val label: String, val tpPercent: String, val slPercent: String, val kellyMultiplier: Double) {
    CAREFUL("Thận trọng", "2.0", "1.0", 0.25),
    BALANCED("Cân bằng", "3.0", "1.5", 0.5),
    BOLD("Mạo hiểm", "6.0", "3.0", 1.0)
}

val HISTORY_LIMIT_OPTIONS = listOf(100, 300, 1_000, 5_000, 10_000)
val KELLY_OPTIONS = listOf(0.25, 0.5, 1.0)
val MAX_HOLD_OPTIONS = listOf(0, 10, 20, 50, 100, 200)
val MAX_LOSS_OPTIONS = listOf(0, 5, 10, 20, 30)

/** Validated numbers behind the text fields. Ratios, not percentages. */
data class StrategyInputs(val tpRatio: Double, val slRatio: Double, val costPerSide: Double, val capital: Double)

/** Settings that survive a restart. Numeric inputs stay as typed; they are validated when used. */
@Serializable
data class StrategyConfig(
    val instId: String = "BTC-USDT",
    val strategy: EntryStrategy = EntryStrategy.RSI_REVERSAL,
    val bar: String = "1H",
    val historyLimit: Int = 1_000,
    val startCapital: String = "1000",
    val tpPercent: String = "2.0",
    val slPercent: String = "1.0",
    val feePercent: String = "0.10",
    val slippagePercent: String = "0.02",
    val regimeFilter: Boolean = false,
    val kellyMultiplier: Double = 0.25,
    val simMode: SimMode = SimMode.CONTINUOUS,
    val maxTrades: Int = 5,
    /** Percent of the starting capital a paper session may lose before it stops. 0 never stops it. */
    val maxLossPercent: Int = 0,
    val trailingStop: Boolean = false,
    /** Candles a trade may stay open. 0 waits for TP or SL. */
    val maxHoldBars: Int = 0,
    /** Notifications make no sound between 22:00 and 7:00. */
    val quietNights: Boolean = false,
    val alertsEnabled: Boolean = false,
    val weeklyReport: Boolean = false,
    val watchlist: Set<String> = emptySet(),
    val scanWatchlist: Boolean = false,
    val advanced: Boolean = false,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val onboarded: Boolean = false
) {
    val slippageRatio: Double? get() = slippagePercent.ratioIn(0.0, 100.0)

    val exits: ExitRules get() = ExitRules(trailingStop, maxHoldBars.takeIf { it > 0 })

    /** Null when a field is empty or out of range. */
    val inputs: StrategyInputs?
        get() {
            val cost = (feePercent.ratioIn(0.0, 100.0) ?: return null) + (slippageRatio ?: return null)
            return StrategyInputs(
                tpRatio = tpPercent.ratioIn(0.01, 50.0) ?: return null,
                slRatio = slPercent.ratioIn(0.01, 50.0) ?: return null,
                costPerSide = cost.takeIf { it <= KellyStrategy.MAX_COST_PER_SIDE } ?: return null,
                capital = startCapital.number()?.takeIf { it > 0.0 } ?: return null
            )
        }

    /** The preset whose values are in the fields now, if any. */
    val preset: RiskPreset?
        get() = RiskPreset.entries.firstOrNull {
            it.tpPercent.number() == tpPercent.number() && it.slPercent.number() == slPercent.number() && it.kellyMultiplier == kellyMultiplier
        }

    fun with(preset: RiskPreset) =
        copy(tpPercent = preset.tpPercent, slPercent = preset.slPercent, kellyMultiplier = preset.kellyMultiplier)

    fun needsSameCandlesAs(other: StrategyConfig) =
        instId == other.instId && bar == other.bar && historyLimit == other.historyLimit

    fun givesSameBacktestAs(other: StrategyConfig) = needsSameCandlesAs(other) && strategy == other.strategy &&
        tpPercent == other.tpPercent && slPercent == other.slPercent && feePercent == other.feePercent &&
        slippagePercent == other.slippagePercent && regimeFilter == other.regimeFilter && exits == other.exits
}

/** Accepts a decimal comma, which Vietnamese keyboards produce. */
fun String.number(): Double? = trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

private fun String.ratioIn(min: Double, max: Double): Double? = number()?.takeIf { it in min..max }?.div(100.0)

class StrategyConfigStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("okx_kelly_config", Context.MODE_PRIVATE)

    fun load(): StrategyConfig {
        val default = StrategyConfig()
        return StrategyConfig(
            instId = prefs.getString("instId", null) ?: default.instId,
            strategy = enum("strategy", default.strategy),
            bar = prefs.getString("bar", null)?.takeIf { it in OkxIntervals.supportedBars } ?: default.bar,
            historyLimit = prefs.getInt("historyLimit", 0).takeIf { it in HISTORY_LIMIT_OPTIONS } ?: default.historyLimit,
            startCapital = prefs.getString("startCapital", null)?.removeSuffix(".0") ?: default.startCapital,
            tpPercent = prefs.getString("tpPercent", null) ?: default.tpPercent,
            slPercent = prefs.getString("slPercent", null) ?: default.slPercent,
            feePercent = prefs.getString("feePercent", null) ?: default.feePercent,
            slippagePercent = prefs.getString("slippagePercent", null) ?: default.slippagePercent,
            regimeFilter = prefs.getBoolean("regimeFilter", default.regimeFilter),
            kellyMultiplier = prefs.getString("kellyMultiplier", null)?.toDoubleOrNull()?.takeIf { it in KELLY_OPTIONS } ?: default.kellyMultiplier,
            simMode = enum("simMode", default.simMode),
            maxTrades = prefs.getInt("maxTrades", default.maxTrades),
            maxLossPercent = prefs.getInt("maxLossPercent", 0).takeIf { it in MAX_LOSS_OPTIONS } ?: 0,
            trailingStop = prefs.getBoolean("trailingStop", default.trailingStop),
            maxHoldBars = prefs.getInt("maxHoldBars", 0).takeIf { it in MAX_HOLD_OPTIONS } ?: 0,
            quietNights = prefs.getBoolean("quietNights", default.quietNights),
            alertsEnabled = prefs.getBoolean("alertsEnabled", default.alertsEnabled),
            weeklyReport = prefs.getBoolean("weeklyReport", default.weeklyReport),
            // The returned set must not be modified, and a later edit would otherwise share it.
            watchlist = prefs.getStringSet("watchlist", null)?.toSet() ?: default.watchlist,
            scanWatchlist = prefs.getBoolean("scanWatchlist", default.scanWatchlist),
            advanced = prefs.getBoolean("advanced", default.advanced),
            theme = enum("theme", default.theme),
            onboarded = prefs.getBoolean("onboarded", default.onboarded)
        )
    }

    fun save(config: StrategyConfig) = prefs.edit {
        putString("instId", config.instId)
        putString("strategy", config.strategy.name)
        putString("bar", config.bar)
        putInt("historyLimit", config.historyLimit)
        putString("startCapital", config.startCapital)
        putString("tpPercent", config.tpPercent)
        putString("slPercent", config.slPercent)
        putString("feePercent", config.feePercent)
        putString("slippagePercent", config.slippagePercent)
        putBoolean("regimeFilter", config.regimeFilter)
        putString("kellyMultiplier", config.kellyMultiplier.toString())
        putString("simMode", config.simMode.name)
        putInt("maxTrades", config.maxTrades)
        putInt("maxLossPercent", config.maxLossPercent)
        putBoolean("trailingStop", config.trailingStop)
        putInt("maxHoldBars", config.maxHoldBars)
        putBoolean("quietNights", config.quietNights)
        putBoolean("alertsEnabled", config.alertsEnabled)
        putBoolean("weeklyReport", config.weeklyReport)
        putStringSet("watchlist", config.watchlist)
        putBoolean("scanWatchlist", config.scanWatchlist)
        putBoolean("advanced", config.advanced)
        putString("theme", config.theme.name)
        putBoolean("onboarded", config.onboarded)
    }

    /** True the first time a pair signals on a given candle, so one signal produces one notification. */
    fun markNotified(instId: String, bar: String, strategy: EntryStrategy, candleTime: Long): Boolean {
        val key = "notified_${instId}_${bar}_${strategy.name}"
        if (prefs.getLong(key, 0L) >= candleTime) return false
        prefs.edit { putLong(key, candleTime) }
        return true
    }

    /** When the last weekly report was sent, or when reports were switched on. */
    var lastReportAt: Long
        get() = prefs.getLong("lastReportAt", 0L)
        set(value) = prefs.edit { putLong("lastReportAt", value) }

    private inline fun <reified E : Enum<E>> enum(key: String, default: E): E =
        enumValues<E>().firstOrNull { it.name.equals(prefs.getString(key, null), ignoreCase = true) } ?: default
}
