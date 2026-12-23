package com.example.okxkelly.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.widget.RemoteViews
import com.example.okxkelly.R
import com.example.okxkelly.alerts.AppNotifications
import com.example.okxkelly.data.AppStores
import com.example.okxkelly.domain.PaperSession
import com.example.okxkelly.ui.AppLink
import com.example.okxkelly.ui.AppTab
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Home screen summary of the running paper sessions. */
class PaperWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = draw(context, manager, ids)

    companion object {
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, PaperWidget::class.java))
            if (ids.isNotEmpty()) draw(context, manager, ids)
        }

        private fun draw(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val summary = WidgetSummary.of(AppStores.get(context).paper.sessions.value)
            val views = RemoteViews(context.packageName, R.layout.widget_paper).apply {
                setTextViewText(R.id.widget_title, summary.title)
                setTextViewText(R.id.widget_value, summary.value)
                setTextViewText(
                    R.id.widget_detail,
                    "${summary.detail} · ${SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())}"
                )
                setOnClickPendingIntent(R.id.widget_root, AppNotifications.openApp(context, AppLink(AppTab.PAPER)))
            }
            manager.updateAppWidget(ids, views)
        }
    }
}

internal data class WidgetSummary(val title: String, val value: String, val detail: String) {
    companion object {
        fun of(sessions: List<PaperSession>): WidgetSummary {
            val running = sessions.filter { it.isRunning }
            if (running.isEmpty()) return WidgetSummary("Mô phỏng OKX", "Chưa chạy", "Chạm để mở app")
            val capital = running.sumOf { it.capital }
            val change = capital / running.sumOf { it.startCapital } - 1.0
            return WidgetSummary(
                title = "Mô phỏng · ${running.size} phiên",
                value = String.format(Locale.US, "$%,.2f (%+.1f%%)", capital, change * 100),
                detail = "${running.count { it.openTrade != null }} lệnh đang mở"
            )
        }
    }
}
