package com.example.okxkelly.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.example.okxkelly.data.api.OkxIntervals
import com.example.okxkelly.domain.EntryStrategy

enum class AppTab(val label: String) { ANALYSIS("Phân tích"), SCAN("Quét"), PAPER("Mô phỏng"), ALERTS("Cảnh báo") }

private const val EXTRA_TAB = "tab"
private const val EXTRA_INST = "instId"
private const val EXTRA_BAR = "bar"
private const val EXTRA_STRATEGY = "strategy"
private const val EXTRA_SESSION = "session"

/** Where a notification or the widget leads inside the app. */
data class AppLink(
    val tab: AppTab,
    val instId: String? = null,
    val bar: String? = null,
    val strategy: EntryStrategy? = null,
    val sessionId: Long? = null
) {
    fun toIntent(context: Context, activity: Class<out Activity>): Intent = Intent(context, activity)
        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        .putExtra(EXTRA_TAB, tab.name)
        .putExtra(EXTRA_INST, instId)
        .putExtra(EXTRA_BAR, bar)
        .putExtra(EXTRA_STRATEGY, strategy?.name)
        .putExtra(EXTRA_SESSION, sessionId ?: 0L)

    companion object {
        private val PAIR = Regex("[A-Z0-9]{1,20}-[A-Z0-9]{1,10}")

        /** Null when the intent carries no destination. Other apps can start the activity, so every value is checked. */
        fun from(intent: Intent?): AppLink? {
            val tab = AppTab.entries.firstOrNull { it.name == intent?.getStringExtra(EXTRA_TAB) } ?: return null
            return AppLink(
                tab = tab,
                instId = intent?.getStringExtra(EXTRA_INST)?.takeIf(PAIR::matches),
                bar = intent?.getStringExtra(EXTRA_BAR)?.takeIf { it in OkxIntervals.supportedBars },
                strategy = EntryStrategy.entries.firstOrNull { it.name == intent?.getStringExtra(EXTRA_STRATEGY) },
                sessionId = intent?.getLongExtra(EXTRA_SESSION, 0L)?.takeIf { it > 0L }
            )
        }
    }
}
