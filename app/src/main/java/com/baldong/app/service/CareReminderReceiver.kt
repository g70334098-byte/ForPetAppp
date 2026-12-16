package com.baldong.app.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.baldong.app.MainActivity
import com.baldong.app.R

/**
 * 💊 투약 알리미 & 💉 예방접종 D-Day 정시 휴대폰 알림 리시버
 */
class CareReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "🐾 발자국동행 케어 알림"
        val body = intent.getStringExtra(EXTRA_BODY) ?: "등록된 반려동물 건강 일정을 확인해 주세요."
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, 4001)
        val isDailyRepeat = intent.getBooleanExtra(EXTRA_DAILY_REPEAT, false)
        val repeatHour = intent.getIntExtra(EXTRA_HOUR, -1)
        val repeatMinute = intent.getIntExtra(EXTRA_MINUTE, -1)

        showCareNotification(context, notificationId, title, body)

        // 🔁 일일 복약 알림인 경우 다음 날 같은 시각으로 자동 재예약
        if (isDailyRepeat && repeatHour in 0..23 && repeatMinute in 0..59) {
            CareReminderScheduler.scheduleDailyAlarm(
                context = context,
                requestCode = notificationId,
                hour = repeatHour,
                minute = repeatMinute,
                title = title,
                body = body,
                forceNextDay = true
            )
        }
    }

    companion object {
        const val CHANNEL_ID = "baldong_care_reminders"
        const val EXTRA_TITLE = "care_title"
        const val EXTRA_BODY = "care_body"
        const val EXTRA_NOTIFICATION_ID = "care_notif_id"
        const val EXTRA_DAILY_REPEAT = "care_daily_repeat"
        const val EXTRA_HOUR = "care_hour"
        const val EXTRA_MINUTE = "care_minute"

        fun showCareNotification(context: Context, notificationId: Int, title: String, body: String) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return
            }

            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "투약·예방접종 케어 알리미",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "반려동물 일일 복약 시각 및 예방접종 D-Day 알림"
                    enableVibration(true)
                }
                manager.createNotificationChannel(channel)
            }

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("open_care_calendar", true)
            }
            val contentPendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(contentPendingIntent)
                .build()

            manager.notify(notificationId, notification)
        }
    }
}

/**
 * 🔁 기기 재부팅 / 앱 업데이트 후 투약·예방접종 알람 자동 복구 리시버
 */
class CareReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            try {
                CareReminderScheduler.scheduleAllCareReminders(context.applicationContext)
            } catch (_: Exception) {}
        }
    }
}
