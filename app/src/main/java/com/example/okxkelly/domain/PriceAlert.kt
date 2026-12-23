package com.example.okxkelly.domain

import com.example.okxkelly.data.model.Candle
import kotlinx.serialization.Serializable

/**
 * Fires when the price reaches [price] from the side it was on at creation. [triggeredAt] is the latest time it fired.
 * A [repeats] alert fires again only after the price has moved [REARM_DISTANCE] back, so hovering at the level stays quiet.
 */
@Serializable
data class PriceAlert(
    val id: Long,
    val instId: String,
    val price: Double,
    val above: Boolean,
    val checkedUntil: Long = id,
    val triggeredAt: Long? = null,
    val repeats: Boolean = false,
    val armed: Boolean = true
) {
    val isPending: Boolean get() = triggeredAt == null || repeats

    /**
     * Looks at every candle since the last check, so a spike between two checks still counts.
     * [candles] may end with the forming candle. One that began before the last check contributes only its latest price.
     */
    fun check(candles: List<Candle>, now: Long): PriceAlert {
        if (!isPending || candles.isEmpty()) return this
        val last = candles.last()
        val prices = candles.filter { it.timestamp >= checkedUntil }.map { it.low to it.high } + (last.close to last.close)
        var isArmed = armed
        var fired = false
        for ((low, high) in prices) {
            if (isArmed && if (above) high >= price else low <= price) {
                fired = true
                isArmed = false
            } else if (!isArmed && if (above) low <= price * (1.0 - REARM_DISTANCE) else high >= price * (1.0 + REARM_DISTANCE)) {
                isArmed = true
            }
        }
        return copy(
            triggeredAt = if (fired) now else triggeredAt,
            armed = isArmed,
            // The forming candle keeps its high and low, so reading it again would fire twice for one move.
            checkedUntil = maxOf(checkedUntil, if (fired) last.timestamp + 1 else last.timestamp)
        )
    }

    companion object {
        const val REARM_DISTANCE = 0.01
    }
}
