package com.example.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R

class BatteryNotifier(private val context: Context) {

    companion object {
        private const val CHANNEL_ID = "cornix_low_battery"
        private const val NOTIF_ID_LEFT = 1001
        private const val NOTIF_ID_RIGHT = 1002
    }

    private var leftAlerted = false
    private var rightAlerted = false

    init {
        createChannelIfNeeded()
    }

    private fun createChannelIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notif_channel_battery_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.notif_channel_battery_desc)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun evaluate(enabled: Boolean, threshold: Int, leftPct: Int?, rightPct: Int?) {
        if (!enabled) return
        val resetAt = (threshold + 5).coerceAtMost(100)

        if (leftPct != null) {
            if (leftPct <= threshold && !leftAlerted) {
                leftAlerted = true
                postNotification(
                    id = NOTIF_ID_LEFT,
                    title = context.getString(R.string.notif_low_battery_title_left),
                    body = context.getString(R.string.notif_low_battery_body_left, leftPct),
                )
            } else if (leftPct >= resetAt) {
                leftAlerted = false
            }
        }

        if (rightPct != null) {
            if (rightPct <= threshold && !rightAlerted) {
                rightAlerted = true
                postNotification(
                    id = NOTIF_ID_RIGHT,
                    title = context.getString(R.string.notif_low_battery_title_right),
                    body = context.getString(R.string.notif_low_battery_body_right, rightPct),
                )
            } else if (rightPct >= resetAt) {
                rightAlerted = false
            }
        }
    }

    private fun postNotification(id: Int, title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        runCatching { NotificationManagerCompat.from(context).notify(id, notif) }
    }
}
