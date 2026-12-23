package com.example.okxkelly.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.okxkelly.MainActivity
import com.example.okxkelly.R
import com.example.okxkelly.data.AppStores
import com.example.okxkelly.ui.AppLink
import java.time.LocalTime

enum class AlertChannel(val id: String, val label: String) {
    SIGNALS("signals", "Tín hiệu mua"),
    PAPER("paper", "Phiên mô phỏng"),
    PRICE("price", "Mức giá"),
    REPORT("report", "Báo cáo tuần")
}

object AppNotifications {
    fun canNotify(context: Context): Boolean =
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED) && NotificationManagerCompat.from(context).areNotificationsEnabled()

    /**
     * [key] names what the notification is about: a newer one with the same key and channel replaces it.
     * Tapping opens [link]. Does nothing when the user has not allowed notifications.
     */
    fun post(context: Context, channel: AlertChannel, key: String, title: String, text: String, link: AppLink) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(channel.id, channel.label, NotificationManager.IMPORTANCE_DEFAULT)
        )
        val notification = NotificationCompat.Builder(context, channel.id)
            .setSmallIcon(R.drawable.ic_stat_signal)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openApp(context, link))
            .setAutoCancel(true)
            .setSilent(AppStores.get(context).config.load().quietNights && isNight(LocalTime.now().hour))
            .build()
        NotificationManagerCompat.from(context).notify(channel.id, key.hashCode(), notification)
    }

    internal fun isNight(hour: Int) = hour >= 22 || hour < 7

    fun openApp(context: Context, link: AppLink): PendingIntent = PendingIntent.getActivity(
        context,
        link.hashCode(),
        link.toIntent(context, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )
}
