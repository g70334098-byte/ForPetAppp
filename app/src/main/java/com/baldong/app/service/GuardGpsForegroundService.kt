@file:Suppress("ApplySharedPref", "UseSharedPreferencesEdit", "SpellCheckingInspection")

package com.baldong.app.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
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
 * - 이동/정차 감지 스마트 스로틀링 적용:
 *   • 이동 중(15m 이상 이동): 최소 8초 간격 송출
 *   • 정차 중(15m 미만): 최소 45초 간격 하트비트 송출
 *   → 배터리 발열 및 Firestore 불필요 쓰기 요금을 대폭 절감합니다.
 */
class GuardGpsForegroundService : Service() {

    companion object {
        private const val MOVING_MIN_DISTANCE_M = 15f
        private const val MOVING_UPLOAD_INTERVAL_MS = 8_000L
        private const val IDLE_HEARTBEAT_INTERVAL_MS = 45_000L
        private const val RECENT_GPS_PRIORITY_WINDOW_MS = 20_000L
        private const val MAX_NETWORK_ACCURACY_M = 120f
    }

    private var locationManager: LocationManager? = null
    private var locationListener: LocationListener? = null
    private var isTrackingStarted: Boolean = false
    private var isAuthorizedAndRunning: Boolean = false

    private var lastUploadedLocation: Location? = null
    private var lastUploadedAtMs: Long = 0L
    private var lastGpsFixAtMs: Long = 0L

    override fun onCreate() {
        super.onCreate()
        isAuthorizedAndRunning = ensureForegroundAndTrack()
    }

    private fun ensureForegroundAndTrack(): Boolean {
        try {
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
                description = "가드 법인 단말기 실시간 지도 관제 연동 (절전 스로틀링 적용)"
            }
            notificationManager.createNotificationChannel(channel)
        }

        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle("📡 [법인 가드 관제] 절전 GPS 가동 중")
            .setContentText("이동 시 8초·정차 시 45초 간격으로 관제 지도에 동기화됩니다.")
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
                val now = System.currentTimeMillis()
                val pref = getSharedPreferences("BaljagukAppDiskPrefs", MODE_PRIVATE)
                val isAuthorized = pref.getBoolean("is_guard_authorized_device", false)
                val isOnDuty = pref.getBoolean("guard_is_on_duty", true)
                if (!isAuthorized || !isOnDuty) {
                    stopSelf()
                    return@LocationListener
                }

                // GPS 최근 수신 직후의 부정확한 네트워크 튐 필터링
                if (location.provider == LocationManager.GPS_PROVIDER) {
                    lastGpsFixAtMs = now
                } else if (
                    location.provider == LocationManager.NETWORK_PROVIDER &&
                    (now - lastGpsFixAtMs) < RECENT_GPS_PRIORITY_WINDOW_MS &&
                    location.hasAccuracy() && location.accuracy > MAX_NETWORK_ACCURACY_M
                ) {
                    return@LocationListener
                }

                val movedMeters = lastUploadedLocation?.distanceTo(location) ?: Float.MAX_VALUE
                val elapsedMs = now - lastUploadedAtMs
                val shouldUpload = when {
                    lastUploadedLocation == null -> true
                    movedMeters >= MOVING_MIN_DISTANCE_M && elapsedMs >= MOVING_UPLOAD_INTERVAL_MS -> true
                    elapsedMs >= IDLE_HEARTBEAT_INTERVAL_MS -> true
                    else -> false
                }

                if (!shouldUpload) return@LocationListener

                val lat = location.latitude
                val lng = location.longitude
                if (!lat.isFinite() || !lng.isFinite() || lat !in 33.0..39.0 || lng !in 124.0..132.0) {
                    return@LocationListener
                }

                lastUploadedLocation = Location(location)
                lastUploadedAtMs = now

                pref.edit {
                    putString("guard_last_lat", lat.toString())
                    putString("guard_last_lng", lng.toString())
                    putLong("guard_last_gps_time", now)
                }

                val guardDocId = pref.getString("logged_guard_id", null).orEmpty()
                val guardName = pref.getString("last_logged_guard_name", null)
                    ?.takeIf { it.isNotBlank() }
                    ?: pref.getString("logged_guard_name", null)?.takeIf { it.isNotBlank() }
                    ?: "전담 가드"
                val carPlate = pref.getString("logged_guard_plate", null)
                    ?.takeIf { it.isNotBlank() }
                    ?: com.baldong.app.util.AuthSecurityHelper.resolveGuardByIdOrName(guardDocId, guardName).plateNumber
                try {
                    // guard_live만 갱신하여 주행 중 8초마다 guard_accounts 트리거(onGuardAccountWritten) 폭주 방지
                    com.baldong.app.data.firebase.FirebaseSyncManager.updateGuardLiveGps(
                        lat = lat,
                        lng = lng,
                        guardName = guardName,
                        carPlate = carPlate,
                        isOnline = true,
                        guardDocId = guardDocId
                    )
                } catch (_: Exception) {}
            }

            locationListener?.let { listener ->
                if (locationManager?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true) {
                    locationManager?.requestLocationUpdates(
                        LocationManager.GPS_PROVIDER,
                        5_000L,
                        10f,
                        listener,
                    )
                }
                if (locationManager?.isProviderEnabled(LocationManager.NETWORK_PROVIDER) == true) {
                    locationManager?.requestLocationUpdates(
                        LocationManager.NETWORK_PROVIDER,
                        15_000L,
                        20f,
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
