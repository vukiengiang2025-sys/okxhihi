package com.example.okxkelly.data

import com.example.okxkelly.data.api.OkxIntervals
import com.example.okxkelly.domain.PaperSession
import com.example.okxkelly.domain.PriceAlert
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Everything worth moving to another phone. The Gemini key is left out because the file is not encrypted. */
@Serializable
data class Backup(val config: StrategyConfig, val sessions: List<PaperSession>, val priceAlerts: List<PriceAlert>) {
    fun toJson(): String = FORMAT.encodeToString(serializer(), this)

    companion object {
        private val FORMAT = Json { ignoreUnknownKeys = true }
        private val PAIR = Regex("[A-Z0-9]{1,20}-[A-Z0-9]{1,10}")

        /** Throws [IllegalArgumentException] for anything that is not a usable backup. */
        fun parse(text: String): Backup {
            val backup = FORMAT.decodeFromString(serializer(), text)
            require(PAIR.matches(backup.config.instId) && backup.config.watchlist.all(PAIR::matches))
            require(backup.priceAlerts.all { PAIR.matches(it.instId) && it.price > 0.0 })
            require(backup.sessions.all {
                PAIR.matches(it.instId) && it.bar in OkxIntervals.supportedBars && it.startCapital > 0.0 && it.capital > 0.0 &&
                    it.tpRatio > 0.0 && it.slRatio > 0.0 && it.positionShare in 0.0..1.0 && it.equity.isNotEmpty()
            })
            return backup
        }
    }
}
