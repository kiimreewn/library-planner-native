package com.kiimreewn.libraryplanner

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import org.json.JSONObject

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val type = intent.getStringExtra(AlarmScheduler.EXTRA_TYPE) ?: return
        val bookingId = intent.getStringExtra(AlarmScheduler.EXTRA_BOOKING_ID) ?: ""
        val title = intent.getStringExtra(AlarmScheduler.EXTRA_TITLE) ?: "도서관 시설 예약 알림"
        val body = intent.getStringExtra(AlarmScheduler.EXTRA_BODY) ?: ""
        val notifId = intent.getIntExtra(AlarmScheduler.EXTRA_NOTIF_ID, (System.currentTimeMillis() % 100000).toInt())

        if (type == "deadline" && bookingId.isNotEmpty()) {
            // 이미 현장 인증 완료했거나 삭제된 예약이면 울리지 않음
            if (!StorageHelper.isBookingStillUnchecked(context, bookingId)) {
                return
            }
        }

        val isUrgent = (type == "deadline" || type == "test")
        val includeLibAction = (type == "start" || type == "deadline" || type == "night" || type == "test")

        NotificationHelper.showNotification(
            context = context,
            notificationId = notifId,
            title = title,
            body = body,
            isUrgent = isUrgent,
            includeLibraryAppAction = includeLibAction
        )

        if (type == "night") {
            val prefs = try {
                JSONObject(StorageHelper.loadPrefsJson(context))
            } catch (e: Exception) {
                JSONObject()
            }
            if (prefs.optBoolean("nightAlert", false)) {
                AlarmScheduler.scheduleNightAlarm(context)
            }
        }
    }
}
