@file:Suppress("ApplySharedPref", "UseSharedPreferencesEdit", "SpellCheckingInspection")

package com.baldong.app.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit

/**
 * 📡 법인 가드 단말기 전용 백그라운드 GPS 위치 추적 포그라운드 서비스
 * - 오직 본사 승인을 받은 정식 가드(드라이버) 계정으로 인증된 기기에서만 가동됩니다.
 * - 일반 보호자 또는 미인증 사용자 환경에서는 시작 즉시 자체 종료(stopSelf)하여 배터리 및 개인정보를 보호합니다.
 */
class GuardGpsForegroundService : Service() {

    private var locationManager: LocationManager? = null
    private var locationListener: LocationListener? = null
    private var isTrackingStarted: Boolean = false

    private var isAuthorizedAndRunning: Boolean = false

    override fun onCreate() {
        super.onCreate()
        isAuthorizedAndRunning = ensureForegroundAndTrack()
    }

    private fun ensureForegroundAndTrack(): Boolean {
        try {
            // 🛡️ 승인된 가드 계정 검증: SharedPreferences에 is_guard_authorized_device 플래그 확인
            val pref = getSharedPreferences("BaljagukAppDiskPrefs", MODE_PRIVATE)
            val isGuardAuthorized = pref.getBoolean("is_guard_authorized_device", false)
            val isOnDuty = pref.getBoolean("guard_is_on_duty", true)
            val hasFineLocation = ContextCompat.checkSelfPermission(
                this,
                android.Manifest.permission.ACCESS_FINE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED
            val hasCoarseLocation = ContextCompat.checkSelfPermission(
                this,
                android.Manifest.permission.ACCESS_COARSE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED

            if (!isGuardAuthorized || !isOnDuty || (!hasFineLocation && !hasCoarseLocation)) {
                android.util.Log.w("GuardGpsService", "Unauthorized, off-duty, or missing location permission. Stopping service safely.")
                // Android O+ ForegroundServiceDidNotStartInTimeException 방지:
                // startForegroundService() 호출 후 5초 내 startForeground()를 거친 뒤 즉시 안전 종료
                if (hasFineLocation || hasCoarseLocation || Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    try {
                        startForegroundServiceNotification()
                    } catch (_: Exception) {}
                }
                stopSelf()
                return false
            }

            startForegroundServiceNotification()
            if (!isTrackingStarted) {
                startContinuousGpsTracking()
                isTrackingStarted = true
            }
            return true
        } catch (e: Exception) {
            android.util.Log.e("GuardGpsService", "Service safe error catch: ${e.message}")
            stopSelf()
            return false
        }
    }

    private fun startForegroundServiceNotification() {
        val channelId = "guard_gps_service_channel"
        val notificationManager = getSystemService(NOTIFICATION_SERVICE) as? NotificationManager
        if ((Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) && (notificationManager != null)) {
            val channel = NotificationChannel(
                channelId,
                "발자국동행 가드 법인차량 실시간 GPS 관제",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "가드 법인 단말기 실시간 지도 관제 연동"
            }
            notificationManager.createNotificationChannel(channel)
        }

        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle("📡 [법인 가드 관제] 실시간 GPS 가동 중")
            .setContentText("가드 단말기 GPS 실시간 위치가 관제 센터 지도로 동기화됩니다.")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()

        try {
            val hasFineLocation = ContextCompat.checkSelfPermission(
                this,
                android.Manifest.permission.ACCESS_FINE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED
            val hasCoarseLocation = ContextCompat.checkSelfPermission(
                this,
                android.Manifest.permission.ACCESS_COARSE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED

            if ((Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) && (hasFineLocation || hasCoarseLocation)) {
                startForeground(
                    1002,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
                )
            } else {
                startForeground(1002, notification)
            }
        } catch (e: Exception) {
            android.util.Log.e("GuardGpsService", "startForeground safely caught: ${e.message}")
            stopSelf()
        }
    }

    @Suppress("MissingPermission")
    private fun startContinuousGpsTracking() {
        try {
            val hasFineLocation = ContextCompat.checkSelfPermission(
                this,
                android.Manifest.permission.ACCESS_FINE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED
            val hasCoarseLocation = ContextCompat.checkSelfPermission(
                this,
                android.Manifest.permission.ACCESS_COARSE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED

            if (!hasFineLocation && !hasCoarseLocation) {
                return
            }

            locationManager = getSystemService(LOCATION_SERVICE) as? LocationManager
            locationListener = LocationListener { location ->
                val lat = location.latitude
                val lng = location.longitude
                // 비동기 apply()로 메인 스레드 디스크 블로킹(ANR/버벅임) 방지
                val pref = getSharedPreferences("BaljagukAppDiskPrefs", MODE_PRIVATE)
                val isAuthorized = pref.getBoolean("is_guard_authorized_device", false)
                val isOnDuty = pref.getBoolean("guard_is_on_duty", true)
                if (!isAuthorized || !isOnDuty) {
                    // 퇴근/로그아웃 상태에서 출근(ON)으로 덮어쓰지 않도록 즉시 서비스 종료
                    stopSelf()
                    return@LocationListener
                }
                pref.edit {
                    putString("guard_last_lat", lat.toString())
                    putString("guard_last_lng", lng.toString())
                    putLong("guard_last_gps_time", System.currentTimeMillis())
                }
                val guardName = pref.getString("last_logged_guard_name", null)
                    ?.takeIf { it.isNotBlank() }
                    ?: pref.getString("logged_guard_name", null)?.takeIf { it.isNotBlank() }
                    ?: "전담 가드"
                val carPlate = pref.getString("logged_guard_plate", null)
                    ?.takeIf { it.isNotBlank() }
                    ?: com.baldong.app.util.AuthSecurityHelper.resolveGuardForBooking(guardName, null).plateNumber
                try {
                    com.baldong.app.data.firebase.FirebaseSyncManager.updateGuardLiveGps(
                        lat = lat,
                        lng = lng,
                        guardName = guardName,
                        carPlate = carPlate,
                        isOnline = true
                    )
                } catch (_: Exception) {}
            }

            locationListener?.let { listener ->
                if (locationManager?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true) {
                    locationManager?.requestLocationUpdates(
                        LocationManager.GPS_PROVIDER,
                        2000L,
                        0f,
                        listener,
                    )
                }
                if (locationManager?.isProviderEnabled(LocationManager.NETWORK_PROVIDER) == true) {
                    locationManager?.requestLocationUpdates(
                        LocationManager.NETWORK_PROVIDER,
                        2000L,
                        0f,
                        listener,
                    )
                }
            }
        } catch (_: Exception) {}
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        isAuthorizedAndRunning = ensureForegroundAndTrack()
        return if (isAuthorizedAndRunning) START_STICKY else START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        isTrackingStarted = false
        try {
            locationListener?.let { locationManager?.removeUpdates(it) }
            locationListener = null
        } catch (_: Exception) {}
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {}
    }
}
