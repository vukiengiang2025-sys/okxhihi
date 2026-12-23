package com.example.okxkelly.data

import com.example.okxkelly.domain.PriceAlert
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.builtins.ListSerializer

/** Pending and triggered price alerts, newest first. */
class PriceAlertStore(file: File) {
    private val storage = JsonFile(file, ListSerializer(PriceAlert.serializer()))
    private val _alerts = MutableStateFlow(storage.read().orEmpty())
    val alerts: StateFlow<List<PriceAlert>> = _alerts.asStateFlow()

    @Synchronized
    fun add(alert: PriceAlert): Boolean {
        if (_alerts.value.size >= MAX_ALERTS) return false
        write(listOf(alert) + _alerts.value)
        return true
    }

    /** Adds alerts from a backup, skipping known ones and those beyond the limit. */
    @Synchronized
    fun restore(alerts: List<PriceAlert>) = write((_alerts.value + alerts).distinctBy { it.id }.take(MAX_ALERTS))

    @Synchronized
    fun delete(id: Long) = write(_alerts.value.filterNot { it.id == id })

    /** Applies [transform] to a pending alert. Returns the result only when this call made it fire. */
    @Synchronized
    fun update(id: Long, transform: (PriceAlert) -> PriceAlert): PriceAlert? {
        val before = _alerts.value.firstOrNull { it.id == id && it.isPending } ?: return null
        val after = transform(before)
        if (after != before) write(_alerts.value.map { if (it.id == id) after else it })
        return after.takeIf { it.triggeredAt != before.triggeredAt }
    }

    private fun write(alerts: List<PriceAlert>) {
        storage.write(alerts)
        _alerts.value = alerts
    }

    companion object {
        const val MAX_ALERTS = 30
    }
}
