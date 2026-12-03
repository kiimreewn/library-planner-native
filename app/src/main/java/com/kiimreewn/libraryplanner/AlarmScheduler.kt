package com.kiimreewn.libraryplanner

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

object AlarmScheduler {
    const val EXTRA_TYPE = "alarm_type"
    const val EXTRA_BOOKING_ID = "booking_id"
    const val EXTRA_TITLE = "alarm_title"
    const val EXTRA_BODY = "alarm_body"
    const val EXTRA_NOTIF_ID = "notif_id"

    private const val NIGHT_ALARM_CODE = 9992355
    private const val TEST_ALARM_CODE = 9990005

    fun rescheduleAll(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        // Cancel previously scheduled alarms
        val oldCodes = StorageHelper.getScheduledCodes(context)
        for (codeStr in oldCodes) {
            val code = codeStr.toIntOrNull() ?: continue
            val intent = Intent(context, AlarmReceiver::class.java)
            val pi = PendingIntent.getBroadcast(
                context,
                code,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) {
                alarmManager.cancel(pi)
                pi.cancel()
            }
        }

        val newCodes = mutableSetOf<String>()
        val now = System.currentTimeMillis()

        val prefs = try {
            JSONObject(StorageHelper.loadPrefsJson(context))
        } catch (e: Exception) {
            JSONObject()
        }

        val startAlert = prefs.optBoolean("startAlert", true)
        val deadlineAlert = prefs.optBoolean("deadlineAlert", true)
        val endAlert = prefs.optBoolean("endAlert", true)
        val nightAlert = prefs.optBoolean("nightAlert", false)

        val bookings = try {
            JSONArray(StorageHelper.loadBookingsJson(context))
        } catch (e: Exception) {
            JSONArray()
        }

        for (i in 0 until bookings.length()) {
            val b = bookings.optJSONObject(i) ?: continue
            val id = b.optString("id", "bk_$i")
            val category = b.optString("category", "시설")
            val room = b.optString("room", "")
            val dateStr = b.optString("date", "")
            val startTime = b.optString("startTime", "")
            val endTime = b.optString("endTime", "")
            val checkedIn = b.optBoolean("checkedIn", false)

            val startMillis = parseDateTimeMillis(dateStr, startTime) ?: continue
            val endMillis = parseDateTimeMillis(dateStr, endTime) ?: continue
            val deadlineWarnMillis = startMillis + 20L * 60L * 1000L

            val baseHash = (id.hashCode() and 0x0FFFFFFF) % 1000000

            if (startAlert && startMillis > now) {
                val code = baseHash * 3 + 1
                scheduleOne(
                    context = context,
                    alarmManager = alarmManager,
                    requestCode = code,
                    triggerAtMillis = startMillis,
                    type = "start",
                    bookingId = id,
                    title = "도서관 시설 이용 시작",
                    body = "$category $room 이용이 시작되었습니다. 30분 내 현장 인증을 완료하세요!"
                )
                newCodes.add(code.toString())
            }

            if (deadlineAlert && !checkedIn && deadlineWarnMillis > now) {
                val code = baseHash * 3 + 2
                scheduleOne(
                    context = context,
                    alarmManager = alarmManager,
                    requestCode = code,
                    triggerAtMillis = deadlineWarnMillis,
                    type = "deadline",
                    bookingId = id,
                    title = "🚨 현장 인증 마감 10분 전!",
                    body = "$category $room 현장 인증이 곧 마감됩니다. 지금 mY-Seat 2에서 인증하세요!"
                )
                newCodes.add(code.toString())
            }

            if (endAlert && endMillis > now) {
                val code = baseHash * 3 + 3
                scheduleOne(
                    context = context,
                    alarmManager = alarmManager,
                    requestCode = code,
                    triggerAtMillis = endMillis,
                    type = "end",
                    bookingId = id,
                    title = "시설 예약 시간 종료",
                    body = "$category $room 이용 시간이 종료되었습니다."
                )
                newCodes.add(code.toString())
            }
        }

        if (nightAlert) {
            scheduleNightAlarm(context, alarmManager)
            newCodes.add(NIGHT_ALARM_CODE.toString())
        }

        StorageHelper.saveScheduledCodes(context, newCodes)
    }

    fun scheduleNightAlarm(context: Context, manager: AlarmManager? = null) {
        val alarmManager = manager ?: (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager)
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 55)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis() + 5000L) {
                add(Calendar.DAY_OF_MONTH, 1)
            }
        }
        scheduleOne(
            context = context,
            alarmManager = alarmManager,
            requestCode = NIGHT_ALARM_CODE,
            triggerAtMillis = cal.timeInMillis,
            type = "night",
            bookingId = "",
            title = "🌙 자정 시설 예약 오픈 5분 전",
            body = "5분 뒤 7일 후 도서관 시설 예약이 열립니다!"
        )
    }

    fun scheduleTestAlarmIn5Seconds(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerAt = System.currentTimeMillis() + 5000L
        scheduleOne(
            context = context,
            alarmManager = alarmManager,
            requestCode = TEST_ALARM_CODE,
            triggerAtMillis = triggerAt,
            type = "test",
            bookingId = "",
            title = "🚨 백그라운드 알림 테스트 성공!",
            body = "앱을 끈 상태에서도 현장 인증 마감 알림이 정상 작동합니다."
        )
    }

    private fun scheduleOne(
        context: Context,
        alarmManager: AlarmManager,
        requestCode: Int,
        triggerAtMillis: Long,
        type: String,
        bookingId: String,
        title: String,
        body: String
    ) {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(EXTRA_TYPE, type)
            putExtra(EXTRA_BOOKING_ID, bookingId)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_BODY, body)
            putExtra(EXTRA_NOTIF_ID, requestCode)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        }
    }

    private fun parseDateTimeMillis(dateStr: String, timeStr: String): Long? {
        return try {
            val dParts = dateStr.split("-")
            val tParts = timeStr.split(":")
            if (dParts.size != 3 || tParts.size != 2) return null

            val year = dParts[0].toInt()
            val month = dParts[1].toInt() - 1
            val day = dParts[2].toInt()
            val hour = tParts[0].toInt()
            val minute = tParts[1].toInt()

            val cal = Calendar.getInstance().apply {
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, month)
                set(Calendar.DAY_OF_MONTH, day)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (hour == 24 && minute == 0) {
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    add(Calendar.DAY_OF_MONTH, 1)
                } else {
                    set(Calendar.HOUR_OF_DAY, hour)
                    set(Calendar.MINUTE, minute)
                }
            }
            cal.timeInMillis
        } catch (e: Exception) {
            null
        }
    }
}
