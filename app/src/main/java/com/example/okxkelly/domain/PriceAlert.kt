package com.example.okxkelly.domain

import com.example.okxkelly.data.model.Candle
import kotlinx.serialization.Serializable

/** Fires once when the price reaches [price] from the side it was on at creation. Pending while [triggeredAt] is null. */
@Serializable
data class PriceAlert(
    val id: Long,
    val instId: String,
    val price: Double,
    val above: Boolean,
    val checkedUntil: Long = id,
    val triggeredAt: Long? = null
) {
    val isPending: Boolean get() = triggeredAt == null

    /**
     * Looks at every candle since the last check, so a spike between two checks still counts.
     * [candles] may end with the forming candle. One that began before the last check contributes only its latest price.
     */
    fun check(candles: List<Candle>, now: Long): PriceAlert {
        if (!isPending || candles.isEmpty()) return this
        val last = candles.last()
        val reached = candles.any { it.timestamp >= checkedUntil && if (above) it.high >= price else it.low <= price } ||
            if (above) last.close >= price else last.close <= price
        return if (reached) copy(triggeredAt = now) else copy(checkedUntil = maxOf(checkedUntil, last.timestamp))
    }
}
