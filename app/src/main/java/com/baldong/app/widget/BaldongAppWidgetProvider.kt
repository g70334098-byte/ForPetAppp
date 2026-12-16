package com.baldong.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.baldong.app.MainActivity
import com.baldong.app.PersistentStorageManager
import com.baldong.app.R

/**
 * 🐾 발자국동행 스마트폰 홈 화면 실시간 안심 케어 관제 위젯
 */
class BaldongAppWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId)
        }
    }

    companion object {
        const val EXTRA_OPEN_BOOKING_TAB = "extra_open_booking_tab"

        fun updateAppWidget(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_baldong_care)

            val uid = PersistentStorageManager.loadUserId(context)
            val bookingList = PersistentStorageManager.loadBookingList(context, uid)
                .ifEmpty { PersistentStorageManager.loadBookingList(context) }
                .filterNot { item ->
                    item.dispatchStatus.equals("CANCELLED", ignoreCase = true) ||
                        item.dispatchStatus.equals("REFUNDED", ignoreCase = true) ||
                        item.status.contains("취소") ||
                        item.status.contains("환불")
                }
            val latestBooking = bookingList.firstOrNull { !it.isCompleted } ?: bookingList.firstOrNull()

            if (latestBooking != null) {
                views.setTextViewText(R.id.widget_tv_status, "${latestBooking.petName} · ${latestBooking.status}")
                views.setTextViewText(R.id.widget_tv_destination, "목적지: ${latestBooking.hospitalName}")
                views.setTextViewText(R.id.widget_tv_vehicle, "🚗 ${latestBooking.vehicleInfo}")
                val badgeText = when {
                    latestBooking.isCompleted -> "✅ 진료 완료"
                    latestBooking.dispatchStatus.equals("ACCEPTED", ignoreCase = true) ||
                        latestBooking.dispatchStatus.contains("수락") ||
                        latestBooking.status.contains("출동") ||
                        latestBooking.status.contains("이동") ||
                        latestBooking.status.contains("픽업") ||
                        latestBooking.status.contains("진료") -> "🟢 LIVE GPS"
                    else -> "🕒 배차 대기"
                }
                views.setTextViewText(R.id.widget_tv_badge, badgeText)
            } else {
                views.setTextViewText(R.id.widget_tv_status, "예약된 안심 동행 일정이 없습니다.")
                views.setTextViewText(R.id.widget_tv_destination, "발자국동행 앱에서 안심 케어카를 예약하세요.")
                views.setTextViewText(R.id.widget_tv_vehicle, "🚗 연중무휴 09:00~19:00 안심 케어 대기 중")
                views.setTextViewText(R.id.widget_tv_badge, "대기 중")
            }

            // 위젯 탭 시 앱 [예약/실시간 추적] 탭으로 바로 이동
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_OPEN_BOOKING_TAB, latestBooking != null)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                appWidgetId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        fun updateAllWidgets(context: Context) {
            try {
                val appWidgetManager = AppWidgetManager.getInstance(context)
                val ids = appWidgetManager.getAppWidgetIds(
                    ComponentName(context, BaldongAppWidgetProvider::class.java),
                )
                if (ids.isNotEmpty()) {
                    for (id in ids) {
                        updateAppWidget(context, appWidgetManager, id)
                    }
                }
            } catch (_: Exception) {}
        }
    }
}
