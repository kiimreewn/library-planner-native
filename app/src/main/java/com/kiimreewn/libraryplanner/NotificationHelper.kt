package com.kiimreewn.libraryplanner

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

object NotificationHelper {
    const val CHANNEL_URGENT = "library_urgent_alerts"
    const val CHANNEL_GENERAL = "library_general_alerts"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            val urgentChannel = NotificationChannel(
                CHANNEL_URGENT,
                "현장 인증 긴급 알림",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "도서관 시설 현장 인증 마감 경고 알림"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 350, 150, 350, 150, 500)
            }

            val generalChannel = NotificationChannel(
                CHANNEL_GENERAL,
                "예약 시작·종료·오픈 알림",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "도서관 시설 예약 시작, 종료 및 자정 오픈 알림"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 250, 120, 250)
            }

            manager.createNotificationChannel(urgentChannel)
            manager.createNotificationChannel(generalChannel)
        }
    }

    fun showNotification(
        context: Context,
        notificationId: Int,
        title: String,
        body: String,
        isUrgent: Boolean,
        includeLibraryAppAction: Boolean
    ) {
        ensureChannels(context)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val channelId = if (isUrgent) CHANNEL_URGENT else CHANNEL_GENERAL
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(if (isUrgent) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setContentIntent(contentPendingIntent)

        if (isUrgent) {
            builder.setColor(0xFFE11D48.toInt())
        } else {
            builder.setColor(0xFF7469B6.toInt())
        }

        if (includeLibraryAppAction) {
            val targetPkg = StorageHelper.getTargetLibraryPackage(context)
            val launchIntent = context.packageManager.getLaunchIntentForPackage(targetPkg)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val libPendingIntent = PendingIntent.getActivity(
                    context,
                    notificationId + 50000,
                    launchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.addAction(0, "mY-Seat 2 열기", libPendingIntent)
            }
        }

        try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        } catch (_: SecurityException) {
        }
    }
}
