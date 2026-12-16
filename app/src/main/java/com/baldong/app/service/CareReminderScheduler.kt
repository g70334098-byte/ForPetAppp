package com.baldong.app.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.baldong.app.PersistentStorageManager
import com.baldong.app.data.model.MedicationItem
import com.baldong.app.data.model.VaccineScheduleItem
import java.util.Calendar

/**
 * ⏰ 투약·예방접종 실제 휴대폰 로컬 푸시 알림 스케줄러
 * - Play Store 제한 권한(SCHEDULE_EXACT_ALARM) 없이도 Android 7~16 전 기기에서 안전하게 동작하는
 *   AlarmManager.setAndAllowWhileIdle 방식을 사용합니다.
 */
object CareReminderScheduler {

    /**
     * 한국어 시간 표기("오전 08:30", "오후 7시", "저녁 20:00", "09:15" 등)를 (시, 분) 24시간 형식으로 파싱
     */
    fun parseKoreanTime(timeText: String): Pair<Int, Int> {
        val raw = timeText.trim()
        val isPmHint = raw.contains("오후") || raw.contains("저녁") || raw.contains("밤")
        val isAmHint = raw.contains("오전") || raw.contains("아침") || raw.contains("새벽")

        val colonMatch = Regex("""(\d{1,2})\s*:\s*(\d{1,2})""").find(raw)
        if (colonMatch != null) {
            var hour = colonMatch.groupValues[1].toIntOrNull() ?: 9
            val minute = (colonMatch.groupValues[2].toIntOrNull() ?: 0).coerceIn(0, 59)
            if (isPmHint && hour in 1..11) hour += 12
            if (isAmHint && hour == 12) hour = 0
            return hour.coerceIn(0, 23) to minute
        }

        val hourOnlyMatch = Regex("""(\d{1,2})\s*시""").find(raw)
        if (hourOnlyMatch != null) {
            var hour = hourOnlyMatch.groupValues[1].toIntOrNull() ?: 9
            if (isPmHint && hour in 1..11) hour += 12
            if (isAmHint && hour == 12) hour = 0
            return hour.coerceIn(0, 23) to 0
        }

        return when {
            raw.contains("아침") -> 8 to 30
            raw.contains("점심") -> 12 to 30
            raw.contains("저녁") -> 19 to 30
            raw.contains("취침") || raw.contains("밤") -> 21 to 30
            else -> 9 to 0
        }
    }

    fun scheduleDailyAlarm(
        context: Context,
        requestCode: Int,
        hour: Int,
        minute: Int,
        title: String,
        body: String,
        forceNextDay: Boolean = false
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (forceNextDay || timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }

        val intent = Intent(context, CareReminderReceiver::class.java).apply {
            putExtra(CareReminderReceiver.EXTRA_TITLE, title)
            putExtra(CareReminderReceiver.EXTRA_BODY, body)
            putExtra(CareReminderReceiver.EXTRA_NOTIFICATION_ID, requestCode)
            putExtra(CareReminderReceiver.EXTRA_DAILY_REPEAT, true)
            putExtra(CareReminderReceiver.EXTRA_HOUR, hour)
            putExtra(CareReminderReceiver.EXTRA_MINUTE, minute)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerCal.timeInMillis,
                    pendingIntent
                )
            } else {
                alarmManager.set(
                    AlarmManager.RTC_WAKEUP,
                    triggerCal.timeInMillis,
                    pendingIntent
                )
            }
        } catch (_: Exception) {}
    }

    private fun medicationRequestCode(medId: String): Int =
        5100 + ((medId.hashCode() and 0x7FFFFFFF) % 1000)

    private fun vaccineRequestCode(vacId: String): Int =
        6200 + ((vacId.hashCode() and 0x7FFFFFFF) % 1000)

    private fun cancelAlarmByRequestCode(context: Context, requestCode: Int) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, CareReminderReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            try {
                alarmManager.cancel(pendingIntent)
                pendingIntent.cancel()
            } catch (_: Exception) {}
        }
    }

    fun cancelMedicationReminder(context: Context, medId: String) {
        cancelAlarmByRequestCode(context, medicationRequestCode(medId))
    }

    fun cancelVaccineReminder(context: Context, vacId: String) {
        cancelAlarmByRequestCode(context, vaccineRequestCode(vacId))
    }

    fun scheduleMedicationReminders(context: Context, medications: List<MedicationItem>) {
        medications.take(15).forEach { med ->
            val (hour, minute) = parseKoreanTime(med.time)
            val reqCode = medicationRequestCode(med.id)
            val title = "💊 [${med.name}] 투약 시간입니다!"
            val body = "${med.dosage}${if (med.note.isNotBlank()) " · ${med.note}" else ""} (발자국동행 복약 알리미)"
            // 오늘 투약 완료 체크된 약은 내일 같은 시각으로 이월 예약
            scheduleDailyAlarm(
                context = context,
                requestCode = reqCode,
                hour = hour,
                minute = minute,
                title = title,
                body = body,
                forceNextDay = med.isTaken
            )
        }
    }

    fun scheduleVaccineReminders(context: Context, vaccines: List<VaccineScheduleItem>) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        vaccines.filter { it.isCompleted }.forEach { vac ->
            cancelVaccineReminder(context, vac.id)
        }
        vaccines.filter { !it.isCompleted && it.dDay in 0..7 }.take(10).forEach { vac ->
            val triggerCal = Calendar.getInstance().apply {
                // D-2 이상 남은 일정은 D-1 오전 9시 알림, D-1/D-0은 당일(지났으면 익일) 오전 9시 알림
                val daysUntilAlert = if (vac.dDay >= 2) vac.dDay - 1 else 0
                add(Calendar.DAY_OF_YEAR, daysUntilAlert)
                set(Calendar.HOUR_OF_DAY, 9)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= System.currentTimeMillis()) {
                    add(Calendar.DAY_OF_YEAR, 1)
                }
            }

            val reqCode = vaccineRequestCode(vac.id)
            val dDayLabel = if (vac.dDay <= 0) "D-Day" else "D-${vac.dDay}"
            val intent = Intent(context, CareReminderReceiver::class.java).apply {
                putExtra(CareReminderReceiver.EXTRA_TITLE, "💉 예방접종 알림 [$dDayLabel]: ${vac.vaccineName}")
                putExtra(
                    CareReminderReceiver.EXTRA_BODY,
                    "예정일 ${vac.targetDate} · 발자국동행 앱에서 1초 만에 병원 동행 예약을 진행해 보세요!"
                )
                putExtra(CareReminderReceiver.EXTRA_NOTIFICATION_ID, reqCode)
                putExtra(CareReminderReceiver.EXTRA_DAILY_REPEAT, false)
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerCal.timeInMillis,
                        pendingIntent
                    )
                } else {
                    alarmManager.set(
                        AlarmManager.RTC_WAKEUP,
                        triggerCal.timeInMillis,
                        pendingIntent
                    )
                }
            } catch (_: Exception) {}
        }
    }

    fun scheduleAllCareReminders(context: Context) {
        try {
            val meds = PersistentStorageManager.loadMedicationList(context)
            val vaccines = PersistentStorageManager.loadVaccineList(context)
            scheduleMedicationReminders(context, meds)
            scheduleVaccineReminders(context, vaccines)
        } catch (_: Exception) {}
    }
}
