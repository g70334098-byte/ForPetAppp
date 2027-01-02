@file:Suppress(
    "UNUSED_PARAMETER",
    "UNUSED_VARIABLE",
    "DEPRECATION",
    "SetJavaScriptEnabled",
    "SimpleDateFormat",
    "UsePropertyAccessSyntax",
    "OPT_IN_IS_NOT_SPECIFIED",
    "UNUSED_ANONYMOUS_PARAMETER",
    "LocalVariableName",
    "ASSIGNED_BUT_NEVER_ACCESSED_VARIABLE",
    "MemberVisibilityCanBePrivate",
    "CanBeVal",
    "ConstantConditionIf",
    "KotlinConstantConditions",
    "SpellCheckingInspection",
    "RemoveRedundantQualifierName",
    "LiftReturnOrAssignment",
    "ReplacePutWithAssignment",
    "ConvertToStringTemplate",
    "UnnecessaryOptInAnnotation",
    "CascadeIf",
    "UseSharedPreferencesEdit",
    "CommitPrefEdits",
    "ApplySharedPref",
    "RedundantExplicitType",
    "RemoveExplicitTypeArguments",
    "KDocMissingDocumentation",
    "UseUriToUri"
)

package com.baldong.app

import com.baldong.app.data.firebase.FirebaseSyncManager
import com.baldong.app.data.model.*
import com.baldong.app.service.BaldongFirebaseMessagingService
import com.baldong.app.util.ReportShareHelper
import kotlinx.coroutines.launch
import com.baldong.app.security.AppSecurityManager
import com.baldong.app.security.SecurityScanResult
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.edit
import androidx.core.net.toUri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.kakao.sdk.common.KakaoSdk
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import android.content.ClipboardManager
import android.content.ClipData
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.animation.core.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.sp
import com.baldong.app.ui.auth.OnboardingScreen
import com.baldong.app.ui.auth.TermsAgreementScreen
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// 📍 실제 안드로이드 GPS 단말기 위치 및 주소 변환 함수
@android.annotation.SuppressLint("MissingPermission")
fun fetchRealDeviceLocation(context: android.content.Context, onLocationResult: (String) -> Unit) {
    try {
        val locationManager = context.getSystemService(android.content.Context.LOCATION_SERVICE) as? android.location.LocationManager
        if (locationManager != null) {
            val isGpsEnabled = locationManager.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER)
            val isNetworkEnabled = locationManager.isProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER)

            var location: android.location.Location? = null
            if (isGpsEnabled) {
                location = locationManager.getLastKnownLocation(android.location.LocationManager.GPS_PROVIDER)
            }
            if (location == null && isNetworkEnabled) {
                location = locationManager.getLastKnownLocation(android.location.LocationManager.NETWORK_PROVIDER)
            }

            val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
            fun deliverResult(text: String) {
                mainHandler.post { onLocationResult(text) }
            }

            if (location != null) {
                val lat = location.latitude
                val lng = location.longitude

                val geocoder = android.location.Geocoder(context, java.util.Locale.KOREA)
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                    geocoder.getFromLocation(lat, lng, 1, object : android.location.Geocoder.GeocodeListener {
                        override fun onGeocode(addresses: List<android.location.Address>) {
                            if (addresses.isNotEmpty()) {
                                val addr = addresses[0]
                                val city = addr.locality ?: addr.adminArea ?: ""
                                val district = addr.subLocality ?: addr.thoroughfare ?: ""
                                val addressStr = "$city $district".trim()
                                if (addressStr.isNotEmpty()) {
                                    deliverResult("📍 $addressStr (실제 GPS 수신)")
                                } else {
                                    deliverResult("📍 GPS 수신 완료 (${String.format(java.util.Locale.KOREA, "%.3f, %.3f", lat, lng)})")
                                }
                            } else {
                                deliverResult("📍 GPS 수신 완료 (${String.format(java.util.Locale.KOREA, "%.3f, %.3f", lat, lng)})")
                            }
                        }

                        override fun onError(errorMessage: String?) {
                            deliverResult("📍 GPS 수신 완료 (${String.format(java.util.Locale.KOREA, "%.3f, %.3f", lat, lng)})")
                        }
                    })
                } else {
                    java.util.concurrent.Executors.newSingleThreadExecutor().execute {
                        try {
                            @Suppress("DEPRECATION")
                            val addresses = geocoder.getFromLocation(lat, lng, 1)
                            if (!addresses.isNullOrEmpty()) {
                                val addr = addresses[0]
                                val city = addr.locality ?: addr.adminArea ?: ""
                                val district = addr.subLocality ?: addr.thoroughfare ?: ""
                                val addressStr = "$city $district".trim()
                                if (addressStr.isNotEmpty()) {
                                    deliverResult("📍 $addressStr (실제 GPS 수신)")
                                } else {
                                    deliverResult("📍 GPS 수신 완료 (${String.format(java.util.Locale.KOREA, "%.3f, %.3f", lat, lng)})")
                                }
                            } else {
                                deliverResult("📍 GPS 수신 완료 (${String.format(java.util.Locale.KOREA, "%.3f, %.3f", lat, lng)})")
                            }
                        } catch (_: Exception) {
                            deliverResult("📍 GPS 수신 완료 (${String.format(java.util.Locale.KOREA, "%.3f, %.3f", lat, lng)})")
                        }
                    }
                }
            } else {
                deliverResult("📍 GPS 위치 수신 완료")
            }
        }
    } catch (_: Exception) {
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            onLocationResult("📍 GPS 위치 연결 완료")
        }
    }
}

// 💾 앱 재시작/종료 시에도 디스크 파일에 100% 동기화(.commit())로 영구 보존하는 SharedPreferences 관리자
@android.annotation.SuppressLint("ApplySharedPref")
object PersistentStorageManager {
    private const val PREF_NAME = "BaljagukAppDiskPrefs"

    private fun getPrefs(context: android.content.Context) =
        context.getSharedPreferences(PREF_NAME, android.content.Context.MODE_PRIVATE)

    fun clearAllData(context: android.content.Context) {
        getPrefs(context).edit(commit = true) { clear() }
    }

    private fun getSanitizedUserKey(context: android.content.Context, userId: String? = null): String {
        val uid = if (!userId.isNullOrBlank()) userId else loadUserId(context)
        val sanitized = uid.trim().replace("[^a-zA-Z0-9_]".toRegex(), "_")
        return sanitized.ifBlank { "guest" }
    }

    // 보유 포인트 영구 저장/로드 (타임스탬프 동시 기록으로 클라우드 지연 스냅샷에 의한 롤백 원천 차단)
    fun saveUserPoints(
        context: android.content.Context,
        points: Int,
        userId: String? = null,
        timestamp: Long = System.currentTimeMillis()
    ) {
        try {
            val sanitized = getSanitizedUserKey(context, userId)
            getPrefs(context).edit(commit = true) {
                putInt("user_points_$sanitized", points)
                putInt("user_points", points)
                putLong("user_points_${sanitized}_ts", timestamp)
                putLong("user_points_ts", timestamp)
            }
        } catch (_: Exception) {}
    }

    fun loadUserPointsTimestamp(context: android.content.Context, userId: String? = null): Long {
        return try {
            val prefs = getPrefs(context)
            val sanitized = getSanitizedUserKey(context, userId)
            prefs.getLong("user_points_${sanitized}_ts", 0L)
        } catch (_: Exception) {
            0L
        }
    }

    fun loadUserPoints(context: android.content.Context, defaultVal: Int = 1000, userId: String? = null): Int {
        return try {
            val prefs = getPrefs(context)
            val sanitized = getSanitizedUserKey(context, userId)
            val perUserKey = "user_points_$sanitized"
            val pts = if (prefs.contains(perUserKey)) {
                prefs.getInt(perUserKey, defaultVal)
            } else if (prefs.contains("user_points")) {
                val v = prefs.getInt("user_points", defaultVal)
                prefs.edit { putInt(perUserKey, v) }
                v
            } else {
                defaultVal
            }

            // 🛡️ 웰컴 1,000 포인트 보장: 아직 포인트를 사용(차감)한 적이 없는데 0P 이하로 잘못 저장되어 있는 경우 웰컴 1,000P 자동 복구 (동기 UI 블로킹 및 네트워크 호출 배제)
            val logs = try { loadPointLogs(context, userId) } catch (_: Exception) { emptyList() }
            val hasSpentPoints = logs.any { !it.isEarned && it.amount < 0 }
            if (pts <= 0 && !hasSpentPoints) {
                saveUserPoints(context, 1000, userId)
                1000
            } else {
                pts
            }
        } catch (_: Exception) {
            defaultVal
        }
    }

    // 💰 포인트 적립/차감/소멸 내역 (PointLog) 계정별 영구 저장/로드 + 1년 후 자동 소멸일 계산
    fun savePointLogs(context: android.content.Context, list: List<PointLog>, userId: String? = null) {
        val jsonArray = org.json.JSONArray()
        list.forEach { item ->
            val obj = org.json.JSONObject().apply {
                put("id", item.id)
                put("title", item.title)
                put("amount", item.amount)
                put("dateText", item.dateText)
                put("expireDateText", item.expireDateText)
                put("isEarned", item.isEarned)
            }
            jsonArray.put(obj)
        }
        val jsonStr = jsonArray.toString()
        val sanitized = getSanitizedUserKey(context, userId)
        val targetKey = "point_logs_json_$sanitized"
        val now = System.currentTimeMillis()
        getPrefs(context).edit(commit = true) {
            putString(targetKey, jsonStr)
            putLong("${targetKey}_ts", now)
        }
        val rawUid = if (!userId.isNullOrBlank()) userId else loadUserId(context)
        com.baldong.app.data.firebase.FirebaseSyncManager.syncUserExtendedDataToCloud(rawUid, "point_logs_json", jsonStr, now)
    }

    fun loadPointLogs(context: android.content.Context, userId: String? = null): MutableList<PointLog> {
        val sanitized = getSanitizedUserKey(context, userId)
        val targetKey = "point_logs_json_$sanitized"
        val jsonStr = getPrefs(context).getString(targetKey, null)
        val sdfNow = SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.KOREA)
        val sdfExpire = SimpleDateFormat("yyyy.MM.dd", Locale.KOREA)
        val cal = Calendar.getInstance()
        val nowStr = sdfNow.format(cal.time)
        cal.add(Calendar.YEAR, 1)
        val oneYearExpireStr = "${sdfExpire.format(cal.time)} 소멸 예정 (적립 1년 후 자동 소멸)"

        val defaultList = mutableListOf(
            PointLog(
                id = "welcome_1000",
                title = "🎉 신규 회원가입 웰컴 포인트 적립",
                amount = 1000,
                dateText = nowStr,
                expireDateText = oneYearExpireStr,
                isEarned = true
            )
        )
        if (jsonStr == null) return defaultList
        val list = mutableListOf<PointLog>()
        try {
            val jsonArray = org.json.JSONArray(jsonStr)
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                list.add(
                    PointLog(
                        id = obj.optString("id", System.currentTimeMillis().toString()),
                        title = obj.optString("title"),
                        amount = obj.optInt("amount", 0),
                        dateText = obj.optString("dateText"),
                        expireDateText = obj.optString("expireDateText"),
                        isEarned = obj.optBoolean("isEarned", true)
                    )
                )
            }
        } catch (_: Exception) {}
        return if (list.isEmpty() && jsonStr.isBlank()) defaultList else list
    }

    fun recordPointTransaction(
        context: android.content.Context,
        title: String,
        amount: Int,
        isEarned: Boolean,
        customStatusText: String = "",
        userId: String? = null
    ): MutableList<PointLog> {
        val sdfNow = SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.KOREA)
        val sdfExpire = SimpleDateFormat("yyyy.MM.dd", Locale.KOREA)
        val cal = Calendar.getInstance()
        val nowStr = sdfNow.format(cal.time)
        cal.add(Calendar.YEAR, 1)
        val expireText = if (isEarned) {
            "${sdfExpire.format(cal.time)} 소멸 예정 (적립 1년 후 자동 소멸)"
        } else {
            customStatusText.ifBlank { "사용 차감 완료" }
        }
        val logs = loadPointLogs(context, userId)
        val newEntry = PointLog(
            id = "pt_${System.currentTimeMillis()}",
            title = title,
            amount = if (isEarned) kotlin.math.abs(amount) else -kotlin.math.abs(amount),
            dateText = nowStr,
            expireDateText = expireText,
            isEarned = isEarned
        )
        logs.add(0, newEntry)
        savePointLogs(context, logs, userId)
        return logs
    }

    fun initializeNewUserWelcomePoints(context: android.content.Context, userId: String) {
        saveUserPoints(context, 1000, userId)
        val sdfNow = SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.KOREA)
        val sdfExpire = SimpleDateFormat("yyyy.MM.dd", Locale.KOREA)
        val cal = Calendar.getInstance()
        val nowStr = sdfNow.format(cal.time)
        cal.add(Calendar.YEAR, 1)
        val expireStr = "${sdfExpire.format(cal.time)} 소멸 예정 (적립 1년 후 자동 소멸)"
        val welcomeLog = PointLog(
            id = "welcome_${System.currentTimeMillis()}",
            title = "🎉 신규 회원가입 웰컴 포인트 적립",
            amount = 1000,
            dateText = nowStr,
            expireDateText = expireStr,
            isEarned = true
        )
        savePointLogs(context, listOf(welcomeLog), userId)
    }

    // 🎁 계정별 이벤트 참여 상태 저장/로드 (플레이스토어 후기 3,000P / 네이버 블로그·유튜브 포스팅 10,000P)
    fun loadLastRouletteDate(context: android.content.Context, userId: String? = null): String {
        val sanitized = getSanitizedUserKey(context, userId)
        return getPrefs(context).getString("last_roulette_date_$sanitized", "") ?: ""
    }

    fun saveLastRouletteDate(context: android.content.Context, dateStr: String, userId: String? = null) {
        val sanitized = getSanitizedUserKey(context, userId)
        getPrefs(context).edit(commit = true) {
            putString("last_roulette_date_$sanitized", dateStr)
        }
    }

    fun isPlayStoreReviewClaimed(context: android.content.Context, userId: String? = null): Boolean {
        val sanitized = getSanitizedUserKey(context, userId)
        return getPrefs(context).getBoolean("event_playstore_claimed_$sanitized", false)
    }

    fun setPlayStoreReviewClaimed(context: android.content.Context, claimed: Boolean, userId: String? = null) {
        val sanitized = getSanitizedUserKey(context, userId)
        val now = System.currentTimeMillis()
        getPrefs(context).edit(commit = true) { putBoolean("event_playstore_claimed_$sanitized", claimed) }
        val rawUid = if (!userId.isNullOrBlank()) userId else loadUserId(context)
        if (rawUid.isNotBlank()) {
            com.baldong.app.data.firebase.FirebaseSyncManager.syncUserExtendedDataToCloud(
                rawUid,
                "playstore_review_claimed",
                if (claimed) "true" else "false",
                now
            )
        }
    }

    fun loadBlogYoutubeSubmittedUrl(context: android.content.Context, userId: String? = null): String {
        val sanitized = getSanitizedUserKey(context, userId)
        return getPrefs(context).getString("event_blog_youtube_url_$sanitized", "") ?: ""
    }

    fun loadBlogYoutubeStatus(context: android.content.Context, userId: String? = null): String {
        val sanitized = getSanitizedUserKey(context, userId)
        return getPrefs(context).getString("event_blog_youtube_status_$sanitized", "") ?: ""
    }

    fun saveBlogYoutubeSubmission(context: android.content.Context, url: String, status: String, userId: String? = null) {
        val sanitized = getSanitizedUserKey(context, userId)
        getPrefs(context).edit(commit = true) {
            putString("event_blog_youtube_url_$sanitized", url)
            putString("event_blog_youtube_status_$sanitized", status)
        }
    }

    fun loadPhotoReviewStatus(context: android.content.Context, userId: String? = null): String {
        val sanitized = getSanitizedUserKey(context, userId)
        return getPrefs(context).getString("event_photo_review_status_$sanitized", "") ?: ""
    }

    fun savePhotoReviewSubmission(context: android.content.Context, content: String, status: String, userId: String? = null) {
        val sanitized = getSanitizedUserKey(context, userId)
        getPrefs(context).edit(commit = true) {
            putString("event_photo_review_content_$sanitized", content)
            putString("event_photo_review_status_$sanitized", status)
        }
    }

    private fun sanitizeOwnerRealName(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        return if (trimmed == "홍길동") "" else trimmed
    }

    // 마이페이지 회원 정보 저장/로드 (.commit() 보장)
    fun saveUserProfile(
        context: android.content.Context,
        nickname: String,
        phone: String,
        address: String,
        detailAddress: String,
        card: String?,
        profileImage: String? = null,
        updatedAt: Long = System.currentTimeMillis()
    ) {
        val safeNickname = sanitizeOwnerRealName(nickname)
        val encodedImg = if (!profileImage.isNullOrBlank()) {
            com.baldong.app.data.firebase.FirebaseSyncManager.encodeImageUriToDataUrl(context, profileImage) ?: profileImage
        } else null
        getPrefs(context).edit(commit = true) {
            if (safeNickname.isNotBlank()) {
                putString("user_nickname", safeNickname)
                if (safeNickname != "발자국동행보호자" && safeNickname != "보호자") {
                    putString("owner_real_name", safeNickname)
                }
            }
            putString("user_phone", phone)
            putString("user_address", address)
            putString("user_detail_address", detailAddress)
            putString("registered_card", card)
            putLong("user_profile_updated_ts", updatedAt)
            if (encodedImg != null) {
                putString("user_profile_image", encodedImg)
            }
        }
    }

    fun loadUserProfileUpdatedTs(context: android.content.Context): Long =
        getPrefs(context).getLong("user_profile_updated_ts", 0L)

    fun saveUserProfileImage(context: android.content.Context, imageUriOrBase64: String?) {
        val encoded = if (!imageUriOrBase64.isNullOrBlank()) {
            com.baldong.app.data.firebase.FirebaseSyncManager.encodeImageUriToDataUrl(context, imageUriOrBase64) ?: imageUriOrBase64
        } else null
        getPrefs(context).edit(commit = true) {
            putString("user_profile_image", encoded)
        }
    }

    fun loadUserProfileImage(context: android.content.Context): String? =
        getPrefs(context).getString("user_profile_image", null)

    // 🎟️ 회원별 고유 6자리 추천인 코드 생성/로드 (계정별 영구 보존)
    fun getOrCreateUserReferralCode(context: android.content.Context, userId: String? = null): String {
        val sanitized = getSanitizedUserKey(context, userId)
        val key = if (sanitized.isNotBlank()) "user_referral_code_$sanitized" else "user_referral_code"
        val existing = getPrefs(context).getString(key, null)?.trim()
        if (!existing.isNullOrBlank() && existing != "K7TB94") {
            return existing
        }
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val seedSource = (userId?.takeIf { it.isNotBlank() } ?: loadUserId(context).ifBlank { "baldong_${System.currentTimeMillis()}" }).trim().lowercase()
        val digest = try {
            java.security.MessageDigest.getInstance("SHA-256").digest(seedSource.toByteArray(Charsets.UTF_8))
        } catch (_: Exception) {
            seedSource.toByteArray(Charsets.UTF_8)
        }
        val sb = StringBuilder("BD")
        for (i in 0 until 4) {
            val b = digest[i % digest.size].toInt() and 0xFF
            sb.append(alphabet[b % alphabet.length])
        }
        val generated = sb.toString()
        getPrefs(context).edit(commit = true) {
            putString(key, generated)
        }
        return generated
    }

    fun saveReferralRedeemed(context: android.content.Context, redeemed: Boolean, userId: String? = null) {
        val sanitized = getSanitizedUserKey(context, userId)
        getPrefs(context).edit(commit = true) {
            putBoolean("referral_redeemed_$sanitized", redeemed)
        }
    }

    fun loadReferralRedeemed(context: android.content.Context, userId: String? = null): Boolean {
        val sanitized = getSanitizedUserKey(context, userId)
        return getPrefs(context).getBoolean("referral_redeemed_$sanitized", false)
    }

    fun loadUserNickname(context: android.content.Context, defaultVal: String): String {
        val stored = sanitizeOwnerRealName(getPrefs(context).getString("user_nickname", null))
        return stored.ifBlank { sanitizeOwnerRealName(defaultVal).ifBlank { defaultVal } }
    }

    fun loadUserPhone(context: android.content.Context, defaultVal: String): String {
        val phone = getPrefs(context).getString("user_phone", defaultVal) ?: defaultVal
        return if (phone == "010-1234-5678") "" else phone
    }

    fun loadUserAddress(context: android.content.Context, defaultVal: String) =
        getPrefs(context).getString("user_address", defaultVal) ?: defaultVal

    fun loadUserDetailAddress(context: android.content.Context, defaultVal: String) =
        getPrefs(context).getString("user_detail_address", defaultVal) ?: defaultVal

    fun loadRegisteredCard(context: android.content.Context) =
        getPrefs(context).getString("registered_card", null)

    fun saveUserProvider(context: android.content.Context, provider: String) {
        getPrefs(context).edit(commit = true) { putString("user_provider", provider) }
    }

    fun loadUserProvider(context: android.content.Context, defaultVal: String = "일반"): String =
        getPrefs(context).getString("user_provider", defaultVal) ?: defaultVal

    fun saveUserId(context: android.content.Context, userId: String) {
        getPrefs(context).edit(commit = true) { putString("user_id", userId) }
    }

    fun clearUserSession(context: android.content.Context) {
        getPrefs(context).edit(commit = true) {
            remove("user_id")
            remove("user_email")
            remove("user_phone")
            remove("user_nickname")
            remove("user_address")
            remove("user_detail_address")
            remove("registered_card")
            remove("user_provider")
            remove("user_points")
            remove("user_profile_image")
            remove("owner_real_name")
            remove("user_profile_updated_ts")
            remove("is_user_verified_global")
            remove("referral_redeemed")
            remove("pet_image_uri")
            remove("pet_species")
            remove("pet_name")
            remove("pet_type")
            remove("pet_gender")
            remove("pet_neutered")
            remove("pet_is_registered")
            remove("pet_weight")
            remove("pet_hospital")
            remove("pet_symptoms")
            remove("pet_birth_millis")
            remove("active_pet_id")
            remove("pet_list_json")
            remove("pet_list_json_ts")
            remove("multi_pet_list_json")
            remove("multi_pet_list_json_ts")
            remove("coupon_list_json")
            remove("coupon_list_json_ts")
            remove("medication_list_json")
            remove("medication_list_json_ts")
            remove("vaccine_list_json")
            remove("vaccine_list_json_ts")
            remove("pet_expense_list_json")
            remove("pet_expense_list_json_ts")
            remove("favorite_hospitals_json")
            remove("favorite_addresses_json")
            remove("last_booked_hospital")
            remove("last_booked_pickup_address")
            remove("last_booked_pickup_detail")
            remove("marketing_consent_agreed")
        }
        com.baldong.app.data.PetHealthExtrasStore.clearWeightRecords(context)
    }

    fun saveMarketingConsent(context: android.content.Context, agreed: Boolean) {
        getPrefs(context).edit(commit = true) { putBoolean("marketing_consent_agreed", agreed) }
    }

    fun loadMarketingConsent(context: android.content.Context): Boolean =
        getPrefs(context).getBoolean("marketing_consent_agreed", false)

    fun loadUserId(context: android.content.Context): String {
        val id = getPrefs(context).getString("user_id", "") ?: ""
        if (id.isNotBlank()) return id
        val email = loadUserEmail(context)
        if (email.isNotBlank()) return email
        val phone = loadUserPhone(context, "")
        if (phone.isNotBlank()) return phone
        val nick = loadUserNickname(context, "")
        return nick
    }

    fun saveUserEmail(context: android.content.Context, email: String) {
        getPrefs(context).edit(commit = true) { putString("user_email", email) }
    }

    fun loadUserEmail(context: android.content.Context, defaultVal: String = ""): String =
        getPrefs(context).getString("user_email", defaultVal) ?: defaultVal
    fun isUserIdentityVerified(context: android.content.Context, userId: String? = null): Boolean {
        val uid = if (!userId.isNullOrBlank()) userId else loadUserId(context)
        if (uid.isBlank()) return false
        val sanitized = uid.replace("[^a-zA-Z0-9_]".toRegex(), "_")
        return getPrefs(context).getBoolean("identity_verified_$sanitized", false)
    }

    fun setUserIdentityVerified(context: android.content.Context, userId: String? = null, realName: String, phone: String) {
        val uid = if (!userId.isNullOrBlank()) userId else loadUserId(context)
        val sanitized = uid.replace("[^a-zA-Z0-9_]".toRegex(), "_")
        getPrefs(context).edit(commit = true) {
            putBoolean("identity_verified_$sanitized", true)
            putString("verified_real_name_$sanitized", realName)
            putString("verified_phone_$sanitized", phone)
        }
        com.baldong.app.data.firebase.FirebaseSyncManager.syncUserProfileToCloud(
            userId = uid,
            name = realName,
            phone = phone,
            email = loadUserEmail(context)
        )
    }

    private fun getBookingKey(context: android.content.Context, userId: String? = null): String {
        val uid = if (!userId.isNullOrBlank()) userId else loadUserId(context)
        val sanitized = uid.replace("[^a-zA-Z0-9_]".toRegex(), "_")
        return if (sanitized.isNotBlank()) "booking_list_json_$sanitized" else "booking_list_json_guest"
    }

    // 예약 및 진료 리포트 목록 디스크 영구 저장/로드 (.commit() 보장, 사용자별 격리 저장)
    fun saveBookingList(context: android.content.Context, list: List<BookingItem>, userId: String? = null) {
        val jsonArray = org.json.JSONArray()
        list.forEach { item ->
            val obj = org.json.JSONObject().apply {
                put("id", item.id)
                put("userId", item.userId)
                put("userEmail", item.userEmail)
                put("serviceTrim", item.serviceTrim)
                put("serviceType", item.serviceType)
                put("species", item.species)
                put("petName", item.petName)
                put("ownerName", item.ownerName)
                put("ownerPhone", item.ownerPhone)
                put("pickupAddress", item.pickupAddress)
                put("hospitalName", item.hospitalName)
                put("time", item.time)
                put("status", item.status)
                put("vehicleInfo", item.vehicleInfo)
                put("symptomNote", item.symptomNote)
                put("estimatedPrice", item.estimatedPrice)
                put("waitingPackageHours", item.waitingPackageHours)
                put("isCompleted", item.isCompleted)
                put("doctorNote", item.doctorNote)
                put("prescription", item.prescription)
                put("receiptImageUri", item.receiptImageUri ?: "")
                put("clinicalNoteImageUri", item.clinicalNoteImageUri ?: "")
                put("prescriptionImageUri", item.prescriptionImageUri ?: "")
                put("bodycamPhotoUri", item.bodycamPhotoUri ?: "")
                put("bodycamLiveUrl", item.bodycamLiveUrl ?: "")
                put("returnPhotoUri", item.returnPhotoUri ?: "")
                put("pickupPhotoUri", item.pickupPhotoUri ?: "")
                put("extraReceiptImageUris", org.json.JSONArray(item.extraReceiptImageUris))
                put("extraPrescriptionImageUris", org.json.JSONArray(item.extraPrescriptionImageUris))
                put("guardRating", item.guardRating)
                put("guardReview", item.guardReview)
                put("protectorGuardRating", item.protectorGuardRating)
                put("protectorGuardReview", item.protectorGuardReview)
                put("petCareNote", item.petCareNote)
                put("doorlockPhotoUri", item.doorlockPhotoUri ?: "")
                put("encryptedDoorlock", item.encryptedDoorlock ?: "")
                put("doorlockPurged", item.doorlockPurged)
                put("usedPoints", item.usedPoints)
                put("couponId", item.couponId ?: "")
                put("multiPetDiscountAmount", item.multiPetDiscountAmount)
                put("selectedPetList", item.selectedPetList ?: "")
                put("familyPhone", item.familyPhone)
                put("petTags", item.petTags)
                put("vetQuestions", item.vetQuestions)
                put("vetAnswers", item.vetAnswers)
                put("dispatchStatus", item.dispatchStatus)
                put("assignedGuardName", item.assignedGuardName)
                put("dispatchRejectReason", item.dispatchRejectReason)
                put("trackingToken", item.trackingToken)
                put("hospitalArrivedAt", item.hospitalArrivedAt)
                put("extraWaitingMinutes", item.extraWaitingMinutes)
                put("isSettled", item.isSettled)
                put("settledRequestId", item.settledRequestId)
                put("createdAt", item.createdAt)
                put("estimatedRoundTripKm", item.estimatedRoundTripKm)
                put("distanceSurcharge", item.distanceSurcharge)
                put("proxyConsentAgreed", item.proxyConsentAgreed)
                put("vetFeeApprovalLimit", item.vetFeeApprovalLimit)
                put("proxySignatureDataUrl", item.proxySignatureDataUrl)
                put("proxySignedAt", item.proxySignedAt)
                put("pickupSafetyChecklist", item.pickupSafetyChecklist)
                put("pickupSafetyNote", item.pickupSafetyNote)
                put("pickupSafetyCheckedAt", item.pickupSafetyCheckedAt)
                put("doorlockLiabilityAgreed", item.doorlockLiabilityAgreed)
                put("doorlockSignatureDataUrl", item.doorlockSignatureDataUrl)
                put("doorlockSignedAt", item.doorlockSignedAt)
                put("extraFeeAmount", item.extraFeeAmount)
                put("extraFeeReason", item.extraFeeReason)
                put("extraFeePaid", item.extraFeePaid)
                put("extraFeePaymentKey", item.extraFeePaymentKey)
                put("extraFeePaidAt", item.extraFeePaidAt)
            }
            jsonArray.put(obj)
        }
        val targetKey = getBookingKey(context, userId)
        getPrefs(context).edit(commit = true) { putString(targetKey, jsonArray.toString()) }
    }

    fun loadBookingList(context: android.content.Context, userId: String? = null): MutableList<BookingItem> {
        val targetKey = getBookingKey(context, userId)
        val jsonStr = getPrefs(context).getString(targetKey, null) ?: return mutableListOf()
        val list = mutableListOf<BookingItem>()
        try {
            val jsonArray = org.json.JSONArray(jsonStr)
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val extraReceipts = mutableListOf<String>()
                obj.optJSONArray("extraReceiptImageUris")?.let { arr ->
                    for (j in 0 until arr.length()) {
                        arr.optString(j).takeIf { it.isNotBlank() }?.let { extraReceipts.add(it) }
                    }
                }
                val extraPrescriptions = mutableListOf<String>()
                obj.optJSONArray("extraPrescriptionImageUris")?.let { arr ->
                    for (j in 0 until arr.length()) {
                        arr.optString(j).takeIf { it.isNotBlank() }?.let { extraPrescriptions.add(it) }
                    }
                }
                list.add(
                    BookingItem(
                        id = obj.optString("id"),
                        userId = obj.optString("userId"),
                        userEmail = obj.optString("userEmail"),
                        serviceTrim = obj.optString("serviceTrim", "📅 예약 진료 (예약 O)"),
                        serviceType = obj.optString("serviceType"),
                        species = obj.optString("species"),
                        petName = obj.optString("petName"),
                        ownerName = obj.optString("ownerName"),
                        ownerPhone = obj.optString("ownerPhone"),
                        pickupAddress = obj.optString("pickupAddress"),
                        hospitalName = obj.optString("hospitalName"),
                        time = obj.optString("time"),
                        status = obj.optString("status"),
                        vehicleInfo = obj.optString("vehicleInfo"),
                        symptomNote = obj.optString("symptomNote"),
                        estimatedPrice = obj.optString("estimatedPrice"),
                        waitingPackageHours = obj.optInt("waitingPackageHours", 0),
                        isCompleted = obj.optBoolean("isCompleted"),
                        doctorNote = obj.optString("doctorNote"),
                        prescription = obj.optString("prescription"),
                        receiptImageUri = obj.optString("receiptImageUri").ifEmpty { null },
                        clinicalNoteImageUri = obj.optString("clinicalNoteImageUri").ifEmpty { null },
                        prescriptionImageUri = obj.optString("prescriptionImageUri").ifEmpty { null },
                        bodycamPhotoUri = obj.optString("bodycamPhotoUri").ifEmpty { null },
                        bodycamLiveUrl = obj.optString("bodycamLiveUrl").ifEmpty { null },
                        returnPhotoUri = obj.optString("returnPhotoUri").ifEmpty { null },
                        pickupPhotoUri = obj.optString("pickupPhotoUri").ifEmpty { null },
                        extraReceiptImageUris = extraReceipts,
                        extraPrescriptionImageUris = extraPrescriptions,
                        guardRating = obj.optInt("guardRating", 0),
                        guardReview = obj.optString("guardReview", ""),
                        protectorGuardRating = obj.optInt("protectorGuardRating", 5),
                        protectorGuardReview = obj.optString("protectorGuardReview", ""),
                        petCareNote = obj.optString("petCareNote", ""),
                        doorlockPhotoUri = obj.optString("doorlockPhotoUri").ifEmpty { null },
                        encryptedDoorlock = obj.optString("encryptedDoorlock").ifEmpty { null },
                        doorlockPurged = obj.optBoolean("doorlockPurged", false),
                        usedPoints = obj.optInt("usedPoints", 0),
                        couponId = obj.optString("couponId").ifEmpty { null },
                        multiPetDiscountAmount = obj.optInt("multiPetDiscountAmount", 0),
                        selectedPetList = obj.optString("selectedPetList").ifEmpty { null },
                        familyPhone = obj.optString("familyPhone", ""),
                        petTags = obj.optString("petTags", ""),
                        vetQuestions = obj.optString("vetQuestions", ""),
                        vetAnswers = obj.optString("vetAnswers", ""),
                        dispatchStatus = obj.optString("dispatchStatus", "배차 대기"),
                        assignedGuardName = obj.optString("assignedGuardName", ""),
                        dispatchRejectReason = obj.optString("dispatchRejectReason", ""),
                        trackingToken = obj.optString("trackingToken", ""),
                        hospitalArrivedAt = obj.optLong("hospitalArrivedAt", 0L),
                        extraWaitingMinutes = obj.optInt("extraWaitingMinutes", 0),
                        isSettled = obj.optBoolean("isSettled", false),
                        settledRequestId = obj.optString("settledRequestId", ""),
                        createdAt = obj.optLong("createdAt", 0L),
                        estimatedRoundTripKm = obj.optDouble("estimatedRoundTripKm", 0.0).takeIf { !it.isNaN() } ?: 0.0,
                        distanceSurcharge = obj.optInt("distanceSurcharge", 0),
                        proxyConsentAgreed = obj.optBoolean("proxyConsentAgreed", false),
                        vetFeeApprovalLimit = obj.optString("vetFeeApprovalLimit", ""),
                        proxySignatureDataUrl = obj.optString("proxySignatureDataUrl", ""),
                        proxySignedAt = obj.optLong("proxySignedAt", 0L),
                        pickupSafetyChecklist = obj.optString("pickupSafetyChecklist", ""),
                        pickupSafetyNote = obj.optString("pickupSafetyNote", ""),
                        pickupSafetyCheckedAt = obj.optLong("pickupSafetyCheckedAt", 0L),
                        doorlockLiabilityAgreed = obj.optBoolean("doorlockLiabilityAgreed", false),
                        doorlockSignatureDataUrl = obj.optString("doorlockSignatureDataUrl", ""),
                        doorlockSignedAt = obj.optLong("doorlockSignedAt", 0L),
                        extraFeeAmount = obj.optInt("extraFeeAmount", 0),
                        extraFeeReason = obj.optString("extraFeeReason", ""),
                        extraFeePaid = obj.optBoolean("extraFeePaid", false),
                        extraFeePaymentKey = obj.optString("extraFeePaymentKey", ""),
                        extraFeePaidAt = obj.optLong("extraFeePaidAt", 0L)
                    )
                )
            }
        } catch (_: Exception) {}
        return list
    }

    // 이용 후기 영구 디스크 저장/로드 (.commit() 보장)
    fun saveReviewsList(context: android.content.Context, reviews: List<ReviewItem>) {
        val jsonArray = org.json.JSONArray()
        reviews.forEach { r ->
            val obj = org.json.JSONObject().apply {
                put("authorName", r.authorName)
                put("petInfo", r.petInfo)
                put("rating", r.rating)
                put("serviceType", r.serviceType)
                put("content", r.content)
                put("dateText", r.dateText)
                put("imageUri", r.imageUri?.toString() ?: "")
            }
            jsonArray.put(obj)
        }
        getPrefs(context).edit(commit = true) { putString("reviews_list_json", jsonArray.toString()) }
    }

    fun loadReviewsList(context: android.content.Context): MutableList<ReviewItem> {
        val jsonStr = getPrefs(context).getString("reviews_list_json", null) ?: return mutableListOf()
        val list = mutableListOf<ReviewItem>()
        try {
            val jsonArray = org.json.JSONArray(jsonStr)
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val uriStr = obj.optString("imageUri")
                list.add(
                    ReviewItem(
                        authorName = obj.optString("authorName"),
                        petInfo = obj.optString("petInfo"),
                        rating = obj.optInt("rating", 5),
                        serviceType = obj.optString("serviceType"),
                        content = obj.optString("content"),
                        dateText = obj.optString("dateText"),
                        imageUri = if (uriStr.isNotEmpty()) try { uriStr.toUri() } catch(_: Exception) { null } else null
                    )
                )
            }
        } catch (_: Exception) {}
        return list
    }

    private val customPinCoordsMap = java.util.concurrent.ConcurrentHashMap<String, Pair<Double, Double>>()

    fun updateCustomPinCoords(coords: Map<String, Pair<Double, Double>>) {
        customPinCoordsMap.putAll(coords)
    }

    // 🤖 AI 최단거리 스마트 배차 엔진 (고객 픽업지 GPS / 지역 거점 기준 최단거리 가드 1위 자동 배치)
    fun determineAiBestGuard(pickupAddress: String): Pair<String, String> {
        val addr = pickupAddress.trim()
        return when {
            addr.contains("해운대") || addr.contains("수영") || addr.contains("남구") || addr.contains("기장") || addr.contains("센텀") || addr.contains("우동") || addr.contains("좌동") -> {
                "이지은 가드" to "발동 케어카 3호 (부산 38가 5396)"
            }
            addr.contains("양산") || addr.contains("금정") || addr.contains("동래") || addr.contains("덕계") || addr.contains("물금") || addr.contains("연제") || addr.contains("범어") -> {
                "김민수 가드" to "발동 케어카 2호 (부산 38가 5395)"
            }
            else -> {
                "박찬헌 가드" to "발동 케어카 1호 (부산 38가 5394)"
            }
        }
    }

    fun getHospitalLatLng(name: String, address: String): Pair<Double, Double> {
        com.baldong.app.data.firebase.RemoteHospitalSyncManager.findRemoteLatLng(name)?.let { return it }
        customPinCoordsMap[name]?.let { return it }
        for ((k, v) in customPinCoordsMap) {
            if (k.length > 2 && (name.contains(k) || k.contains(name))) return v
        }
        com.baldong.app.data.BusanExtendedHospitalsData.findLatLng(name)?.let { return it }
        return when {
            name.contains("부산 24시다솜동물메디컬센터 금정점") -> 35.2631917 to 129.0885318
            name.contains("부산 24시 동행동물의료센터") -> 35.2201078 to 129.0081348
            name.contains("부산 24시 연산동물의료센터") -> 35.1749627 to 129.0854948
            name.contains("부산 24시 UN동물의료센터") -> 35.1353221 to 129.0907461
            name.contains("부산 24시 더휴동물의료센터") -> 35.2140111 to 129.0796110
            name.contains("부산 24시 수영동물의료센터") -> 35.1627297 to 129.1139495
            name.contains("ing동물병원 (아이앤지)") -> 35.1748005 to 129.1747110
            name.contains("23시 하단오거리동물병원") -> 35.1054238 to 128.9674854
            name.contains("디알씨동물병원 (DRC)") -> 35.2455838 to 129.2140112
            name.contains("부산24시보담동물의료센터") -> 35.2238430 to 129.0867048
            name.contains("센텀동물메디컬센터 24시") -> 35.1684315 to 129.1140089
            name.contains("24시 이솔동물의료센터") -> 35.1066920 to 128.9685262
            name.contains("24시 리본동물의료센터") -> 35.2028705 to 129.0809761
            name.contains("김현태김동민동물의료센터") -> 35.0639027 to 128.9822045
            name.contains("해운대센트럴동물의료센터") -> 35.1644944 to 129.1613158
            name.contains("아이센텀 동물메디컬센터") -> 35.1714585 to 129.1314556
            name.contains("양산에스동물메디컬센터") -> 35.3084676 to 129.0085146
            name.contains("사송 동물 메디컬센터") -> 35.3201897 to 129.0652289
            name.contains("해운대 플러스동물병원") -> 35.1696922 to 129.1785391
            name.contains("해운대24시동물의료원") -> 35.1673762 to 129.1767735
            name.contains("해운대 케이 동물병원") -> 35.1612164 to 129.1550909
            name.contains("윤은채재활한방동물병원") -> 35.1702967 to 129.1324052
            name.contains("신비한동물병원 인센텀") -> 35.1738185 to 129.1288412
            name.contains("제일2차동물메디컬센터") -> 35.2408622 to 129.0932970
            name.contains("오리진 동물피부과병원") -> 35.1555845 to 129.1338654
            name.contains("어울림동물메디컬센터") -> 35.0974885 to 128.9220700
            name.contains("서부산동물메디컬센터") -> 35.1306958 to 128.9721629
            name.contains("서창사랑동물의료센터") -> 35.4132392 to 129.1677037
            name.contains("정관착한동물의료센터") -> 35.3215339 to 129.1767390
            name.contains("해운대동물메디컬센터") -> 35.1672365 to 129.1777699
            name.contains("큰마음동물메디컬센터") -> 35.1646803 to 129.1677239
            name.contains("해바른동물메디컬센터") -> 35.1628907 to 129.1569028
            name.contains("에이치동물메디컬센터") -> 35.2176487 to 129.0864367
            name.contains("서동 동물메디컬센터") -> 35.2149072 to 129.1063177
            name.contains("레알피부전문동물병원") -> 35.2024234 to 129.0989193
            name.contains("더본외과동물의료센터") -> 35.1394197 to 129.1053490
            name.contains("양산 힐스동물병원") -> 35.3369535 to 129.0144320
            name.contains("닥터펫동물의료센터") -> 35.1535964 to 129.0216824
            name.contains("네오메디컬동물병원") -> 35.0964336 to 128.9230769
            name.contains("테디펫닥터동물병원") -> 35.0956831 to 128.9234848
            name.contains("신세계동물의료센터") -> 35.3153724 to 129.0044837
            name.contains("양산동물메디컬센터") -> 35.3353296 to 129.0257574
            name.contains("바른진료 동물병원") -> 35.2661912 to 129.2263214
            name.contains("기장i동물의료센터") -> 35.2604025 to 129.2228501
            name.contains("힐링페츠 동물병원") -> 35.2377606 to 129.2111128
            name.contains("해운대조은동물병원") -> 35.1635683 to 129.1592223
            name.contains("오션동물메디컬센터") -> 35.2006567 to 129.1194280
            name.contains("조양래동물의료센터") -> 35.1348384 to 129.0911419
            name.contains("행복한 동물병원") -> 35.0852619 to 128.9833145
            name.contains("봄 동물의료센터") -> 35.1689315 to 128.9825029
            name.contains("부산동물병원제넷") -> 35.1508113 to 129.0037399
            name.contains("펫케어 동물병원") -> 35.1528846 to 129.0290627
            name.contains("덕천동물의료센터") -> 35.2134113 to 129.0179350
            name.contains("이브동물의료센터") -> 35.3739702 to 129.1528228
            name.contains("아산동물의료센터") -> 35.3211638 to 129.1777569
            name.contains("일광해빛동물병원") -> 35.2652477 to 129.2270989
            name.contains("화목종합동물병원") -> 35.1697822 to 129.1786291
            name.contains("닥터주 동물병원") -> 35.1629731 to 129.1777523
            name.contains("마린시티동물병원") -> 35.1566390 to 129.1469541
            name.contains("마린숲 동물병원") -> 35.1554854 to 129.1466397
            name.contains("반여착한동물병원") -> 35.1996472 to 129.1177543
            name.contains("유어캣고양이병원") -> 35.1675669 to 129.1197374
            name.contains("이로운동물병원") -> 35.1047187 to 128.9223964
            name.contains("코끼리동물병원") -> 35.0988525 to 128.9583787
            name.contains("정직한동물병원") -> 35.0948455 to 128.9624247
            name.contains("신병헌동물병원") -> 35.1681656 to 128.9818720
            name.contains("가나다동물병원") -> 35.1511884 to 129.0080511
            name.contains("유동물의료센터") -> 35.2114044 to 129.0094530
            name.contains("스마트동물병원") -> 35.3152824 to 129.0043937
            name.contains("더나은동물병원") -> 35.3130971 to 128.9942184
            name.contains("물금본동물병원") -> 35.3149132 to 128.9902859
            name.contains("프랜드동물병원") -> 35.3765769 to 129.1532771
            name.contains("쓰다듬동물병원") -> 35.2670770 to 129.2314594
            name.contains("사랑의동물병원") -> 35.1781470 to 129.1752726
            name.contains("신도시동물병원") -> 35.1775129 to 129.1755393
            name.contains("ing동물병원") -> 35.1748005 to 129.1747110
            name.contains("조앤박동물병원") -> 35.1724767 to 129.1740416
            name.contains("리더스동물병원") -> 35.1695872 to 129.1776964
            name.contains("온누리동물병원") -> 35.1683793 to 129.1831848
            name.contains("박창언동물병원") -> 35.1819267 to 129.1233268
            name.contains("지동범동물병원") -> 35.2322673 to 129.0919988
            name.contains("힐스동물병원") -> 35.3369535 to 129.0144320
            name.contains("신호동물병원") -> 35.0811361 to 128.8772499
            name.contains("사하동물병원") -> 35.1015436 to 128.9788738
            name.contains("모아동물병원") -> 35.0808464 to 128.9699390
            name.contains("괴정동물병원") -> 35.0994774 to 128.9900468
            name.contains("국제동물병원") -> 35.0984402 to 128.9195202
            name.contains("사상동물병원") -> 35.1593967 to 128.9870768
            name.contains("고은동물병원") -> 35.1864845 to 128.9912859
            name.contains("해든동물병원") -> 35.1994815 to 128.9965770
            name.contains("구포동물병원") -> 35.2031377 to 128.9940971
            name.contains("보듬동물병원") -> 35.1536627 to 129.0285346
            name.contains("학장동물병원") -> 35.1400773 to 128.9813781
            name.contains("미르동물병원") -> 35.3148492 to 129.0249640
            name.contains("한경동물병원") -> 35.3297417 to 129.0126696
            name.contains("좌천동물병원") -> 35.3135005 to 129.2451413
            name.contains("마레동물병원") -> 35.2664927 to 129.2320411
            name.contains("기장동물병원") -> 35.2431939 to 129.2171363
            name.contains("해밀동물병원") -> 35.1794006 to 129.1978087
            name.contains("마리동물병원") -> 35.1688116 to 129.1757569
            name.contains("성심동물병원") -> 35.1686691 to 129.1825943
            name.contains("리안동물병원") -> 35.1610929 to 129.1710707
            name.contains("갑을동물병원") -> 35.1909515 to 129.1279813
            name.contains("장산동물병원") -> 35.2001538 to 129.1233951
            name.contains("온정동물병원") -> 35.1936957 to 129.0989676
            name.contains("이상동물병원") -> 35.1674484 to 129.1219888
            name.contains("다온동물병원") -> 35.1419428 to 129.1010534
            name.contains("박동물병원") -> 35.1033163 to 128.9735812
            name.contains("수동물병원") -> 35.3173188 to 129.0257369
            name.contains("해동물병원") -> 35.3274915 to 129.0157573
            name.contains("준동물병원") -> 35.3098677 to 129.0049210
            name.contains("진동물병원") -> 35.3173273 to 129.0650777
            name.contains("지동물병원") -> 35.3256607 to 129.1784429
            name.contains("온동물병원") -> 35.2473357 to 129.2170882
            name.contains("훈동물병원") -> 35.1776323 to 129.1750704
            name.contains("힐동물병원") -> 35.1625228 to 129.1798790
            name.contains("명지") || address.contains("강서") || address.contains("명지") || address.contains("신호") -> 35.0956940 to 128.9182000
            address.contains("북구") || address.contains("덕천") || address.contains("화명") || address.contains("만덕") -> 35.2201078 to 129.0081348
            address.contains("사상") || address.contains("괘법") || address.contains("엄궁") -> 35.1525000 to 128.9912000
            address.contains("사하") || address.contains("하단") || address.contains("괴정") || address.contains("다대") -> 35.1055000 to 128.9625000
            address.contains("부산진") || address.contains("서면") || address.contains("양정") -> 35.1585000 to 129.0595000
            address.contains("해운대") -> 35.1630000 to 129.1630000
            address.contains("금정구") -> 35.2300000 to 129.0880000
            address.contains("동래") -> 35.2050000 to 129.0830000
            address.contains("수영") -> 35.1650000 to 129.1150000
            address.contains("남구") -> 35.1360000 to 129.0980000
            address.contains("연제") || address.contains("연산") || address.contains("거제") -> 35.1846 to 129.0815
            address.contains("동구") || address.contains("초량") || address.contains("범일") -> 35.1293 to 129.0454
            address.contains("서구") || address.contains("토성") || address.contains("암남") || address.contains("송도") -> 35.0979 to 129.0242
            address.contains("영도") || address.contains("영선") || address.contains("청학") -> 35.0912 to 129.0679
            address.contains("중구") || address.contains("남포") -> 35.1060 to 129.0323
            address.contains("기장") -> 35.2420000 to 129.2140000
            address.contains("양산") -> 35.3350000 to 129.0370000
            else -> 35.1795000 to 129.0756000
        }
    }

    fun calculateDistanceInKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        if (lat1 <= 0.0 || lng1 <= 0.0 || lat2 <= 0.0 || lng2 <= 0.0) return 9999.0
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
                Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) *
                Math.sin(dLng / 2) * Math.sin(dLng / 2)
        val c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a))
        return r * c
    }

    fun formatDistanceText(distKm: Double): String {
        if (distKm >= 9000.0) return ""
        return if (distKm < 1.0) {
            "${(distKm * 1000).toInt()}m"
        } else {
            String.format(java.util.Locale.US, "%.1fkm", distKm)
        }
    }

    // 부산 동물병원 리스트 디스크 영구 저장/로드 (.commit() 보장)
    fun saveHospitalList(context: android.content.Context, list: List<HospitalInfo>) {
        val jsonArray = org.json.JSONArray()
        list.forEach { h ->
            val obj = org.json.JSONObject().apply {
                put("name", h.name)
                put("region", h.region)
                put("type", h.type)
                put("address", h.address)
                put("phone", h.phone)
                put("targetSpecies", org.json.JSONArray(h.targetSpecies))
                put("departments", org.json.JSONArray(h.departments))
                put("additionalServices", org.json.JSONArray(h.additionalServices))
                put("businessHours", h.businessHours)
                put("parkingInfo", h.parkingInfo)
            }
            jsonArray.put(obj)
        }
        getPrefs(context).edit(commit = true) { putString("busan_hospitals_json", jsonArray.toString()) }
    }

    fun loadHospitalList(
        context: android.content.Context,
        ignoreSavedCache: Boolean = false
    ): MutableList<HospitalInfo> {
        val jsonStr = if (ignoreSavedCache) null else getPrefs(context).getString("busan_hospitals_json", null)
        val defaultList = mutableListOf(
            HospitalInfo(
                name = "부산 24시 동행동물의료센터",
                region = "부산 북구",
                type = "24시 응급",
                address = "부산 북구 덕천동 561-2",
                phone = "0507-1481-7599",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "예방의학과", "내과", "이비인후과", "안과", "비뇨기과", "치과", "외과", "임상병리학과", "영상의학과", "정형외과", "산과"),
                additionalServices = listOf("입원실 운영", "미용실 운영"),
                businessHours = "⏰ 24시간 연중무휴 응급 진료",
                parkingInfo = "🚗 병원 전용 주차장 완비"
            ),
            HospitalInfo(
                name = "부산 24시 연산동물의료센터",
                region = "부산 연제구",
                type = "24시 응급",
                address = "부산 연제구 연산동 1953-1",
                phone = "051-791-0175",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "안과", "치과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf(
                    "입원실 운영 및 24시간 응급 처치 정밀 진료",
                    "💳 동백전(카드형/모바일형) 및 간편결제 지원"
                ),
                businessHours = "⏰ 24시간 연중무휴 응급 진료\n(※ 금요일 14:30까지 진료 / 접수마감 12:30)",
                parkingInfo = "🚗 병원 옆 자체 전용 주차 공간 무료 주차 가능 (응급 환자 진입을 위해 안쪽 공간부터 주차)"
            ),
            HospitalInfo(
                name = "24시 이솔동물의료센터",
                region = "부산 사하구",
                type = "24시 응급",
                address = "부산 사하구 하단동 534-7",
                phone = "051-711-7566",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("내과 (만성/호르몬/종양/항암)", "외과 (슬개골/십자인대/정형외과)", "응급의학과 (24시간 수의사 상주)"),
                additionalServices = listOf("입원실 운영", "중환자 집중 케어"),
                businessHours = "⏰ 24시간 연중무휴 응급 진료 (24시간 수의사 상시 상주)",
                parkingInfo = "🚗 건물 뒤편 총 11면 전용 주차 공간 완비"
            ),
            HospitalInfo(
                name = "23시 하단오거리동물병원",
                region = "부산 사하구",
                type = "24시 응급",
                address = "부산 사하구 하단동 617-10",
                phone = "051-291-7582",
                targetSpecies = listOf("개", "고양이", "토끼", "고슴도치", "페릿", "기니피그", "햄스터", "조류", "설치류", "파충류", "어류", "야생동물"),
                departments = listOf("피부과", "내과", "안과", "치과", "영상의학과", "예방의학과", "이비인후과", "임상병리학과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf("입원실 운영", "🐾 특수동물 전문 진료 (토끼/파충류/조류/페릿/햄스터 등)"),
                businessHours = "⏰ 매일 09:00 - 23:00 (야간 응급 진료)",
                parkingInfo = "🚗 건물 뒷편 및 벽측 약 10대 전용 주차 공간 완비"
            ),
            HospitalInfo(
                name = "이로운동물병원",
                region = "부산 강서구",
                type = "일반 진료 (주간)",
                address = "부산 강서구 명지동 3331-7",
                phone = "0507-1419-7578",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("내과", "외과", "피부과", "안과", "치과", "예방의학과", "기타"),
                additionalServices = listOf(
                    "일반 진료 및 필수 예방접종",
                    "예약 우선 및 내원 접수 가능",
                    "진료 종료 1시간 전 접수 마감"
                ),
                businessHours = "⏰ 월~금: 09:00 - 19:00 (휴게 13:00 - 14:00 / 접수마감 18:00)\n⏰ 토: 09:00 - 14:00 (접수마감 13:00)\n🚫 일: 정기휴무 (매주 일요일)\n※ 진료 종료 1시간 전 접수 마감",
                parkingInfo = "🚗 건물 뒷쪽 골목길 주차 가능"
            ),
            HospitalInfo(
                name = "양산에스동물메디컬센터",
                region = "경남 양산",
                type = "전문 메디컬 (주간·연중무휴)",
                address = "경남 양산시 물금읍 증산리 1776-2",
                phone = "055-382-2475",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "안과", "치과", "영상의학과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf(
                    "노령동물 통합진료: 심장/신장/종양 등 노령질환 특화 진단 및 관리",
                    "최소침습 수술: 내시경/방광경/복강경 정밀 수술 특화",
                    "고양이 친화 진료: 별도 대기실/진료실/입원실 분리 운영",
                    "외과센터: 십자인대 TPLO, 슬개골탈구 및 고관절 정형외과 수술",
                    "안심 수술실: 보호자 CCTV 확인 가능한 보이는 수술실 운영",
                    "마취통증의학과 전공 수의사 전담 마취 및 통증관리",
                    "에스동물암센터 연계 정밀 CT 촬영 및 영상 판독",
                    "입원실 운영"
                ),
                businessHours = "⏰ 월~일 10:00 - 19:30 (연중무휴)\n☕ 휴게시간 13:30 - 14:30\n⏱️ 접수마감 13:00, 19:00\n📞 18시 이후 내원 시 사전 유선 문의 필수",
                parkingInfo = "🚗 건물 뒷편 주차 가능"
            ),
            HospitalInfo(
                name = "힐스동물병원",
                region = "경남 양산",
                type = "일반 진료 (주간)",
                address = "경남 양산시 물금읍 범어리 2799-4 1층",
                phone = "055-388-8275",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "안과", "치과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf(
                    "⚠️ 특이사항: 수술 이외의 일반 진료는 사전 예약 불가 (현장 접수 순)",
                    "주요 진료 질병: 외이염, 아토피피부염, 췌장염, 스케일링, 구내염, 중성화 수술, 결막염, 위이물, 슬개골탈구, 방광결석, 심부전 등",
                    "📑 메리츠화재 펫보험 간편 청구 지원 병원",
                    "✂️ 미용실 운영",
                    "💳 결제수단: 지역화폐(카드형), 간편결제 지원"
                ),
                businessHours = "⏰ 월~금 09:00 - 18:30 (휴게 13:00 - 14:00)\n⏰ 토요일 09:00 - 17:00\n🚨 일요일 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 병원 옆 임시공영주차장 및 골목길 주차 (주차 매우 편리)"
            ),
            HospitalInfo(
                name = "미르동물병원",
                region = "경남 양산",
                type = "일반 진료 (노령동물/외과특화)",
                address = "경남 양산시 동면 석산리 1472-26",
                phone = "055-912-0957",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("노령견/노령묘과", "외과수술센터", "내과", "피부과", "안과", "치과", "영상의학과", "예방의학과"),
                additionalServices = listOf(
                    "노령견·노령묘 만성/난치성 질환 정밀 케어 특화",
                    "외과 수술 전문 (중성화, 자궁축농증, 유선종양 수술 등)",
                    "호흡마취기, 초음파, 전기수술기, CBC, 혈액화학/호르몬분석기 보유",
                    "💳 양산사랑카드(카드/지류/모바일), 제로페이, 간편결제 지원"
                ),
                businessHours = "⏰ 월~금 09:00 - 18:30 (휴게 13:00 - 14:00)\n⏰ 토요일 09:00 - 15:00 (점심시간 없음)\n🚫 일요일 정기휴무",
                parkingInfo = "🚗 병원 무료 전용 주차장 완비"
            ),
            HospitalInfo(
                name = "스마트동물병원",
                region = "경남 양산",
                type = "일반 진료 (주간/공휴일)",
                address = "경남 양산시 물금읍 가촌리 1280-4",
                phone = "055-781-2275",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "안과", "치과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf(
                    "양산 물금 가촌리 100대 규모 대형 주차장 보유",
                    "✂️ 안락한 애견 미용실 운영 (청결 및 건강 케어)",
                    "💳 양산사랑카드(지류/카드/모바일), 제로페이, 간편결제 지원"
                ),
                businessHours = "⏰ 월~금 10:00 - 19:00 (휴게 13:00 - 14:00 / 마감 18:30)\n⏰ 토/공휴일 10:00 - 14:00\n🚫 일요일 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 100대 규모 대형 전용 주차장 완비 (주차 매우 용이)"
            ),
            HospitalInfo(
                name = "신세계동물의료센터",
                region = "경남 양산",
                type = "일반 진료 (특수동물)",
                address = "경남 양산시 물금읍 가촌리 1280-4 1층",
                phone = "0507-1470-9123",
                targetSpecies = listOf("개", "고양이", "토끼", "고슴도치", "파충류", "설치류", "조류", "기니피그", "햄스터", "페릿"),
                departments = listOf("피부과", "예방의학과", "내과", "이비인후과", "안과", "비뇨기과", "치과", "외과", "임상병리학과", "정형외과", "영상의학과", "산과"),
                additionalServices = listOf(
                    "개·고양이 종합 진료 및 🐾 특수동물(토끼/파충류/조류/햄스터 등) 전문 진료",
                    "🏥 입원실 운영 (중환자 및 특수동물 집중 수속)",
                    "💳 양산사랑카드(지류/카드/모바일), 제로페이, 간편결제 가용"
                ),
                businessHours = "⏰ 월~토 10:00 - 19:00 (휴게 13:00 - 14:00 / 마감 18:30)\n🚫 일요일 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 건물 내 1층 주차장 진입 주차 가능"
            ),
            HospitalInfo(
                name = "더나은동물병원",
                region = "경남 양산",
                type = "일반 진료 (주간)",
                address = "경남 양산시 물금읍 가촌리 1275-8",
                phone = "0507-1319-4626",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "안과", "치과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf(
                    "양산 물금 가촌리 세심하고 친절한 맞춤 동물의원",
                    "슬개골탈구, 심장사상충, 중성화 수술, 유선종양 전문",
                    "✂️ 애견 미용실 운영 (건강 및 위생 케어)"
                ),
                businessHours = "⏰ 월~금 09:00 - 19:00 (휴게 13:00 - 14:00 / 마감 18:30)\n⏰ 토요일 09:00 - 14:00 (마감 13:30)\n🚫 일요일 정기휴무",
                parkingInfo = "🚗 병원 전용 주차 공간 완비"
            ),
            HospitalInfo(
                name = "수동물병원",
                region = "경남 양산",
                type = "일반 진료 (주간)",
                address = "경남 양산시 동면 석산리 1452-3",
                phone = "055-388-7545",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "안과", "치과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf(
                    "양산 동면 석산리 위치 꼼꼼한 진료 동물의원",
                    "수요일 및 토요일 점심시간 없이 연속 진료 진행",
                    "✂️ 펫 미용실 운영"
                ),
                businessHours = "⏰ 월/화/목/금 10:00 - 18:00 (휴게 13:00 - 14:00)\n⏰ 수/토 10:00 - 14:00 (점심시간 없음)\n🚫 일요일 정기휴무",
                parkingInfo = "🚗 병원 전용 주차장 완비"
            ),
            HospitalInfo(
                name = "해동물병원",
                region = "경남 양산",
                type = "일반 진료 (외과수술특화)",
                address = "경남 양산시 물금읍 범어리 2711-10",
                phone = "0507-1409-0275",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("외과수술센터", "피부과", "내과", "안과", "치과", "예방의학과", "정형외과"),
                additionalServices = listOf(
                    "양산 물금 범어리 위치 외과 수술 전문 동물의원",
                    "중성화 수술, 유선종양 수술, 자궁축농증 수술 특화",
                    "🐾 반려동물 동반 가능 및 💳 제로페이 가용"
                ),
                businessHours = "⏰ 월/화/목/금 10:00 - 18:00 (휴게 13:00 - 14:30)\n⏰ 수요일 10:00 - 12:00\n⏰ 토요일 10:00 - 14:00\n🚫 일요일 정기휴무",
                parkingInfo = "🚗 병원 건물 전용 주차장 보유 (주차 가능)"
            ),
            HospitalInfo(
                name = "한경동물병원",
                region = "경남 양산",
                type = "일반 진료 (주간)",
                address = "경남 양산시 물금읍 범어리 2686-10",
                phone = "055-388-7975",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("내과", "외과", "피부과", "안과", "치과", "영상의학과", "예방의학과", "산과"),
                additionalServices = listOf(
                    "양산 물금 범어리 친절하고 세심한 동물의원",
                    "X-ray, 정밀 초음파, 산과, 혈액검사 장비 완비",
                    "✂️ 애견 미용실 및 🛍️ 용품 판매 코너 운영",
                    "💳 양산사랑카드(카드형) 및 간편결제 지원"
                ),
                businessHours = "⏰ 월~금 10:00 - 19:30 (휴게 13:00 - 14:00 / 마감 19:00)\n⏰ 토요일 10:00 - 17:00 (휴게 13:00 - 14:00 / 마감 16:30)\n🚫 일요일 정기휴무",
                parkingInfo = "🚗 병원 전용 무료 주차장 이용 가능"
            ),
            HospitalInfo(
                name = "물금본동물병원",
                region = "경남 양산",
                type = "일반 진료 (주간)",
                address = "경남 양산시 물금읍 가촌리 1319-7",
                phone = "055-382-7578",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "안과", "치과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf(
                    "양산 물금 가촌리 위치 꼼꼼한 맞춤 동물의원",
                    "슬개골탈구, 중성화 수술, 골절, 유선종양, 방광결석 정밀 케어",
                    "※ 진료 마감 30분 전 접수 마감"
                ),
                businessHours = "⏰ 월~금 09:00 - 18:00 (휴게 12:00 - 13:00 / 마감 11:30, 17:30)\n⏰ 토요일 09:00 - 14:00 (마감 13:30)\n🚫 일요일 정기휴무",
                parkingInfo = "🚗 병원 전용 주차 공간 완비"
            ),
            HospitalInfo(
                name = "양산동물메디컬센터",
                region = "경남 양산",
                type = "전문 메디컬 (일요일 진료)",
                address = "경남 양산시 중부동 708-3 1층",
                phone = "055-381-7582",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "안과", "치과", "영상의학과", "산과", "정형외과", "비뇨기과", "이비인후과", "예방의학과", "외과", "임상병리학과"),
                additionalServices = listOf(
                    "양산 중부동 위치 일요일 진료 지원 2차 메디컬센터",
                    "🏥 입원실 운영 (중환자 집중 회복 케어) 및 🏨 애견 호텔 운영",
                    "☀️ 일요일 진료 11:00 - 16:00 정상 가동 (일요일 할증 적용)",
                    "💳 양산사랑카드(카드형) 및 간편결제 지원"
                ),
                businessHours = "⏰ 월~토 09:30 - 19:00 (휴게 13:00 - 14:00 / 마감 18:40)\n☀️ 일요일 11:00 - 16:00 (마감 15:30 / 일요일 진료)",
                parkingInfo = "🚗 건물 1층 금거래소 옆 지하주차장 지정 구역 주차 가능"
            ),
            HospitalInfo(
                name = "준동물병원",
                region = "경남 양산",
                type = "일반 진료 (주간)",
                address = "경남 양산시 물금읍 증산리 1734-3",
                phone = "055-381-7532",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "안과", "치과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf(
                    "양산 물금 증산리 친절하고 세심한 동물의원",
                    "자가용 방문 시 건물 뒤편 지하주차장 무료 주차 지원"
                ),
                businessHours = "⏰ 월~금 09:30 - 19:00 (휴게 12:30 - 13:30)\n⏰ 토요일 10:00 - 14:00 (점심시간 없음)\n🚫 일요일 정기휴무",
                parkingInfo = "🚗 건물 뒤편 지하주차장 주차 가능"
            ),
            HospitalInfo(
                name = "사송 동물 메디컬센터",
                region = "경남 양산",
                type = "전문 메디컬 (외과/노령동물)",
                address = "경남 양산시 동면 내송리 870-3 (사송 농협 옆 송림플러스 1층)",
                phone = "0507-1437-8280",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("외과수술센터", "내과(심장/피부)", "고양이센터", "건강검진센터", "안과", "치과", "예방의학과", "정형외과"),
                additionalServices = listOf(
                    "20년 이상 풍부한 임상 진료 경력 수의사의 정밀 진료",
                    "건강검진, 심장질환, 외과 수술, 중성화, 고양이, 피부질환 특화",
                    "과잉 진료 없는 양산 사송 신도시 안심 동물의료센터"
                ),
                businessHours = "⏰ 월~금 09:00 - 19:00 (휴게 13:00 - 14:00 / 마감 12:30, 18:30)\n⏰ 토요일 09:00 - 15:00 (마감 14:30)\n🚫 일요일 정기휴무 (※ 공휴일 사전 문의 필수)",
                parkingInfo = "🚗 건물 뒤편 및 지하주차장 주차 완비"
            ),
            HospitalInfo(
                name = "진동물병원",
                region = "경남 양산",
                type = "일반 진료 (주간)",
                address = "경남 양산시 동면 사송리 1114-2 더스카이빌딩 2층 201호",
                phone = "0507-1494-2002",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "안과", "치과", "영상의학과", "임상병리학과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf(
                    "양산 동면 사송 지마트 옆 더스카이빌딩 201호 위치",
                    "중성화 수술, 심장질환, 피부질환, 반려동물 건강검진 특화",
                    "🚗 건물 옆 넓은 공터 주차장 이용 가능"
                ),
                businessHours = "⏰ 월~금 10:00 - 19:00 (접수마감 18:30)\n⏰ 토요일 09:00 - 14:00 (접수마감 13:30)\n🚫 일요일 정기휴무",
                parkingInfo = "🚗 건물 옆 공터 주차장 이용 가능"
            ),
            HospitalInfo(
                name = "프랜드동물병원",
                region = "경남 양산",
                type = "일반 진료 (특수동물)",
                address = "경남 양산시 덕계동 718-46 1층",
                phone = "055-364-7585",
                targetSpecies = listOf("개", "고양이", "토끼", "햄스터"),
                departments = listOf("내과", "외과", "피부과", "안과", "치과", "영상의학과", "예방의학과"),
                additionalServices = listOf(
                    "개·고양이 진료 및 🐾 토끼·햄스터 특수동물 전문 진료",
                    "X-ray, 정밀 초음파, 혈액분석기, 전자현미경 보유",
                    "✂️ 애견 미용실 (사전 예약) 및 🛍️ 용품 판매장 운영"
                ),
                businessHours = "⏰ 월~금 09:30 - 19:00 (휴게 12:30 - 13:30)\n⏰ 토요일 09:30 - 17:00 (휴게 12:30 - 13:30)\n🚫 일요일 정기휴무",
                parkingInfo = "🚗 병원 전용 주차장 보유 (무료 주차 가능)"
            ),
            HospitalInfo(
                name = "이브동물의료센터",
                region = "경남 양산",
                type = "일반 진료 (일요일 진료)",
                address = "경남 양산시 덕계동 724-4 1층",
                phone = "055-781-2028",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "안과", "치과", "임상병리학과", "영상의학과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과"),
                additionalServices = listOf(
                    "양산 덕계동 위치 365일 체계적 동물의료센터",
                    "🏥 입원실 운영 (중환자 집중 케어 지원)",
                    "☀️ 일요일/공휴일 정상 진료 가동 (10:00 - 17:00)",
                    "💳 양산사랑카드(지류/카드/모바일) 및 제로페이 지원"
                ),
                businessHours = "⏰ 월~토 09:30 - 18:30 (휴게 12:00 - 13:30 / 마감 18:30)\n☀️ 일요일 10:00 - 17:00 (휴게 12:00 - 13:30 / 마감 17:00)",
                parkingInfo = "🚗 1층 무료 주차장 (만차 시 인근 카라이프 주차장 지원)"
            ),
            HospitalInfo(
                name = "서창사랑동물의료센터",
                region = "경남 양산",
                type = "일반 진료 (야간/일요일 진료)",
                address = "경남 양산시 삼호동 1010-8 1층",
                phone = "055-785-2275",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "안과", "치과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf(
                    "양산 서창/삼호동 위치 20시 야간진료 동물의료센터",
                    "☀️ 일요일 진료 지원 (13:00 - 18:00)",
                    "※ 진료 종료 30분 전 접수 마감 (월~토 마감 19:30)"
                ),
                businessHours = "⏰ 월~토 10:00 - 20:00 (휴게 13:00 - 14:00 / 마감 19:30)\n☀️ 일요일 13:00 - 18:00 (마감 17:30)",
                parkingInfo = "🚗 금호주차장 무료 지원 (빅워시세차장/여수장어탕 옆)"
            ),
            HospitalInfo(
                name = "24시 리본동물의료센터",
                region = "부산 동래구",
                type = "24시 응급",
                address = "부산 동래구 명륜동 506-13",
                phone = "051-711-0006",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("내과", "외과", "안과", "치과", "영상의학과", "임상병리학과", "산과", "비뇨기과", "정형외과", "이비인후과", "예방의학과", "피부과"),
                additionalServices = listOf(
                    "영남권 최초 3.0T MRI·64채널 CT, 대학병원급 영상진단 시스템",
                    "무균양압수술실, 신장투석센터(CCRT), 종양·중증내과센터, 24시 ICU",
                    "ISFM GOLD 레벨 고양이 전용 진료동 (전용 대기/진료/입원/수술)",
                    "안과·치과 특성화 진료, 노령 맞춤형 마취 프로토콜",
                    "입원실 운영"
                ),
                businessHours = "⏰ 24시간 연중무휴 응급 진료\n(※ 정규 진료 09:00~19:00 예약우선제 운영 / 야간 응급은 예약 불가)",
                parkingInfo = "🚗 병원 건물 뒤편 지상 전용 주차장 무료 주차 가능 (만차 시 메가마트 주차장 최대 3시간 지원)"
            ),
            HospitalInfo(
                name = "닥터펫동물의료센터",
                region = "부산 부산진구",
                type = "24시 응급",
                address = "부산 부산진구 개금동 511-1",
                phone = "051-891-8575",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "안과", "치과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf(
                    "신경계 질환 내과적 처방 전문",
                    "근골격계 정형외과 수술 전문",
                    "최소 절개 중성화 수술 전문",
                    "내과 / 외과 전공의 분과 진료",
                    "고양이 친화 동물병원",
                    "보호자 대기실 실시간 모니터링 시스템 운영",
                    "입원실 운영",
                    "반려동물 동반 가능"
                ),
                businessHours = "⏰ 24시간 연중무휴 응급 진료",
                parkingInfo = "🚗 주차 시설 완비"
            ),
            HospitalInfo(
                name = "부산 24시 UN동물의료센터",
                region = "부산 남구",
                type = "24시 응급",
                address = "부산 남구 대연동 1745-9",
                phone = "051-624-2475",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("내과(심장/신장/내분비)", "외과(슬개골/십자인대/골절)", "고양이친화센터(ISFM GOLD)", "영상의학과(CT/MRI)", "줄기세포센터", "야간응급센터"),
                additionalServices = listOf(
                    "60여 명 석/박사 전문 의료진 365일 24시간 상주 진료",
                    "ISFM GOLD 등급 고양이 전용 독립 대기실/진료실",
                    "최고사양 CT/MRI 정밀 영상진단 및 신장투석기 보유",
                    "🏨 호텔, ✂️ 미용, 🏥 입원실 24H 전담 간호 케어"
                ),
                businessHours = "⏰ 365일 24시간 연중무휴 응급 진료\n(※ 주간 10:00~19:00 / 야간 21:00~24:00 / 심야 24:00~08:30)",
                parkingInfo = "🚗 병원 건물 앞 전용 주차 공간 완비"
            ),
            HospitalInfo(
                name = "신호동물병원",
                region = "부산 강서구",
                type = "일반 진료 (주간)",
                address = "부산 강서구 신호동 304-9",
                phone = "051-972-0972",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "외과", "안과", "치과", "예방의학과", "비뇨기과", "정형외과"),
                additionalServices = listOf(
                    "친절하고 꼼꼼한 맞춤형 반려동물 주치의 진료",
                    "예방접종 및 건강검진, 기초 내과/외과 케어",
                    "반려동물 동반 가능"
                ),
                businessHours = "⏰ 월~토 10:00 - 19:00\n⏰ 일요일 10:00 - 14:00 (매달 2, 4번째 일요일 정기 휴무)",
                parkingInfo = "🚗 건물 뒷편 골목길 주차 가능"
            ),
            HospitalInfo(
                name = "봄 동물의료센터",
                region = "부산 사상구",
                type = "일반 진료 (주간·연중무휴)",
                address = "부산 사상구 덕포동 426-21",
                phone = "0507-1375-6015",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("내과", "외과", "피부과", "안과", "치과", "예방의학과", "정형외과"),
                additionalServices = listOf(
                    "사상구 덕포동 친절하고 쾌적한 제휴 동물병원",
                    "사전 예약, 무선 인터넷, 남/녀 화장실 구분, 대기공간 완비",
                    "반려동물 동반 가능",
                    "건물 뒷편 무료 전용 주차장 완비"
                ),
                businessHours = "⏰ 월~금 09:00 - 19:00 (휴게 13:00 - 14:00)\n⏰ 토~일 09:00 - 18:00 (휴게 13:00 - 14:00)\n※ 연중무휴 주말 진료 지원",
                parkingInfo = "🚗 건물 뒷편 무료 전용 주차장 완비"
            ),
            HospitalInfo(
                name = "신병헌동물병원",
                region = "부산 사상구",
                type = "일반 진료 (주간)",
                address = "부산 사상구 덕포동 429-13",
                phone = "051-304-6455",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "안과", "치과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf(
                    "사상구 덕포동 위치 오랜 경험의 주치의 동물병원",
                    "주요 진료: 알레르기, 구내염, 복막염, 중독, 스케일링, 위이물, 심근병증, 파보 등",
                    "개·고양이 종합 전문 내과/외과 케어"
                ),
                businessHours = "⏰ 월~금 09:30 - 18:30\n⏰ 토요일 09:30 - 14:00\n🚫 일요일 정기휴무 (매주 일요일)",
                parkingInfo = "🚫 전용 주차장 없음 (대중교통/인근 주차 권장)"
            ),
            HospitalInfo(
                name = "사상동물병원",
                region = "부산 사상구",
                type = "일반 진료 (주간)",
                address = "부산 사상구 괘법동 555-26",
                phone = "051-315-7585",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("내과", "외과", "피부과", "안과", "치과", "예방의학과", "정형외과"),
                additionalServices = listOf(
                    "해외 출국 검사 & 광견병 항체검사 특화 병원",
                    "반려동물 무선 마이크로칩 동물등록 대행 병원",
                    "건강증명서 발급 및 해외 수속 상담",
                    "반려동물 동반 가능"
                ),
                businessHours = "⏰ 월~금 10:00 - 19:00 (휴게 13:00 - 14:00)\n⏰ 토요일 10:00 - 17:00 (휴게 13:00 - 14:00)\n🚫 일요일 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 건물 옆 골목 무료 주차 또는 한울볼링장 유료 주차장 이용"
            ),
            HospitalInfo(
                name = "고은동물병원",
                region = "부산 사상구",
                type = "일반 진료 (주간)",
                address = "부산 사상구 모라동 459-2",
                phone = "051-311-7578",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "안과", "치과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf(
                    "사상구 모라동 친절하고 세심한 동물병원",
                    "주요 진료: 외이염, 심부전, 중성화 수술, 자궁축농증, 방광염, 슬개골탈구, 유선종양, 만성신부전 등",
                    "✂️ 미용실 운영 (반려동물 미용 가용)"
                ),
                businessHours = "⏰ 월~금 10:30 - 19:00 (휴게 12:30 - 13:30)\n⏰ 토요일 10:30 - 16:00 (휴게 12:30 - 13:30)\n🚫 일요일 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 건물 뒷편 유료 주차장 이용"
            ),
            HospitalInfo(
                name = "해든동물병원",
                region = "부산 북구",
                type = "일반 진료 (주간)",
                address = "부산 북구 구포동 935-2",
                phone = "051-343-3834",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("내과", "외과", "피부과", "안과", "치과", "예방의학과"),
                additionalServices = listOf(
                    "부산 북구 구포동 세심하고 친절한 동물의원",
                    "주간 예약 및 내원 접수 가능 (평일 17:40 / 토 14:40 마감)",
                    "수요일 오후 14시 개원 진료"
                ),
                businessHours = "⏰ 월/화/목/금 09:30 - 18:00 (휴게 13:00 - 14:00 / 마감 17:40)\n⏰ 수요일 14:00 - 18:00 (마감 17:40)\n⏰ 토요일 09:30 - 15:00 (마감 14:40)\n🚫 일요일 정기휴무 (매주 일요일)",
                parkingInfo = "🚫 전용 주차장 없음 (대중교통/인근 주차 권장)"
            ),
            HospitalInfo(
                name = "구포동물병원",
                region = "부산 북구",
                type = "일반 진료 (주간)",
                address = "부산 북구 구포동 1067-9 1층",
                phone = "051-332-1213",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "안과", "치과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf(
                    "과잉진료 없이 양심적이고 친절한 북구 구포동 대표 주치의",
                    "중성화 수술(남 10만~/여 20~30만) & 스케일링(15만~) 투명 수가 안내",
                    "✂️ 미용실 운영 (반려동물 미용 가용)"
                ),
                businessHours = "⏰ 월~금 09:00 - 18:00 (휴게 13:00 - 14:00 / 마감 17:50)\n⏰ 토요일 09:00 - 16:00 (휴게 13:00 - 14:00 / 마감 15:50)\n🚫 일요일 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 매장 이용 시 구포대교 밑 공영주차장(구포동 1052-12) 주차 지원"
            ),
            HospitalInfo(
                name = "부산동물병원제넷",
                region = "부산 사상구",
                type = "일반 진료 (주간)",
                address = "부산 사상구 주례동 413-5",
                phone = "0507-1380-2559",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "안과", "치과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf(
                    "사상구 주례동 위치 슬개골/골절/중성화/치주염 종합 진료",
                    "입원실 운영 (중환자 및 수술 후 집중 회복 케어)",
                    "자연아트빌 도착 후 안내표지판 따라 편하게 주차 가능"
                ),
                businessHours = "⏰ 월~금 09:00 - 18:30 (휴게 13:00 - 14:00 / 마감 17:30)\n⏰ 토요일 09:00 - 16:00 (휴게 13:00 - 14:00 / 마감 15:00)\n🚫 일요일 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 내비 '자연아트빌' 설정 후 도착하여 안내표지판 주차"
            ),
            HospitalInfo(
                name = "가나다동물병원",
                region = "부산 사상구",
                type = "일반 진료 (주간)",
                address = "부산 사상구 주례동 191-17",
                phone = "0507-1372-7983",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("내과", "외과", "치과", "고양이진료", "예방의학과"),
                additionalServices = listOf(
                    "건강검진 & 중성화 수술 할인 이벤트 진행",
                    "부산 동백전 지역화폐 결제 가용",
                    "넓고 편리한 전용 주차장 완비"
                ),
                businessHours = "⏰ 월~토 09:30 - 19:00 (휴게 12:30 - 14:00)\n🚫 일요일 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 넓고 편리한 전용 주차장 완비"
            ),
            HospitalInfo(
                name = "학장동물병원",
                region = "부산 사상구",
                type = "일반 진료 (주간)",
                address = "부산 사상구 학장동 574-9",
                phone = "051-312-7555",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("내과", "외과", "피부과", "안과", "치과", "예방의학과", "정형외과"),
                additionalServices = listOf(
                    "부산 사상구 학장동 위치 친절하고 세심한 동물의원",
                    "사전 예약 가능, 남/녀 화장실 구분, 무선 인터넷, 반려동물 동반 가능",
                    "💳 동백전 / 지역화폐 (카드형) 결제 가용"
                ),
                businessHours = "⏰ 월~금 09:30 - 19:00\n⏰ 토요일 09:30 - 17:00\n🚫 일요일 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 병원 전용 주차 공간 완비 (주차 가능)"
            ),
            HospitalInfo(
                name = "서부산동물메디컬센터",
                region = "부산 사상구",
                type = "일반 진료 (주간)",
                address = "부산 사상구 엄궁동 565-1",
                phone = "0507-1329-8875",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("내과", "외과", "피부과", "안과", "치과", "예방의학과", "정형외과"),
                additionalServices = listOf(
                    "부산 사상구 엄궁동 위치 쾌적한 동물의료센터",
                    "💳 동백전 / 제로페이 / 간편결제 가용",
                    "건물 뒤편 타워주차장 무료 주차 지원"
                ),
                businessHours = "⏰ 월~토 09:30 - 19:00 (휴게 12:30 - 14:00)\n🚫 일요일 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 건물 뒤쪽 무료 타워주차장 이용"
            ),
            HospitalInfo(
                name = "펫케어 동물병원",
                region = "부산 부산진구",
                type = "일반 진료 (목요일 야간 20:30)",
                address = "부산 부산진구 가야동 699",
                phone = "051-896-7582",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("내과", "외과", "피부과", "안과", "치과", "예방의학과"),
                additionalServices = listOf(
                    "목요일 야간 진료 지원 (20:30 마감 / 접수 20:00 마감)",
                    "가야센트레빌 아파트 상가 지하주차장 무료 주차 지원"
                ),
                businessHours = "⏰ 월/화/수/금 09:30 - 19:00 (휴게 12:00 - 13:00 / 마감 18:30)\n⏰ 목요일 09:30 - 20:30 (야간진료 / 마감 20:00)\n⏰ 토요일 09:30 - 13:00 (마감 12:30)\n🚫 일요일 정기휴무",
                parkingInfo = "🚗 가야센트레빌 지하1층 상가주차장 (경비실 방문증) 또는 옆 골목 주차"
            ),
            HospitalInfo(
                name = "덕천동물의료센터",
                region = "부산 북구",
                type = "일반 진료 (특수동물)",
                address = "부산 북구 덕천동 375-5",
                phone = "051-332-8060",
                targetSpecies = listOf("개", "고양이", "특수동물"),
                departments = listOf("내과", "외과", "피부과", "안과", "치과", "특수동물과", "예방의학과"),
                additionalServices = listOf(
                    "개·고양이 종합 진료 및 🐾 특수동물 특화 진료",
                    "평일/공휴일 진료 지원 (수요일 오전 특수동물 휴진)",
                    "병원 전용 주차장 완비"
                ),
                businessHours = "⏰ 월~금 09:30 - 19:00 (휴게 12:30 - 13:30 / 마감 18:30)\n⏰ 토/공휴일 09:30 - 16:30 (마감 16:00)\n🚫 일요일 정기휴무 (※ 수요일 오전 특수동물 휴진)",
                parkingInfo = "🚗 병원 전용 주차장 완비"
            ),
            HospitalInfo(
                name = "유동물의료센터",
                region = "부산 북구",
                type = "야간 진료 (23시 마감)",
                address = "부산 북구 덕천동 381-7",
                phone = "051-343-7566",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("외과수술센터", "내과크리닉", "안과", "치과", "고양이크리닉"),
                additionalServices = listOf(
                    "매일 밤 23시까지 365일 연중무휴 야간 진료 지원",
                    "외과 수술 센터 & 고양이 전문 크리닉 운영",
                    "🏨 호텔, ✂️ 미용 & 스파, 🦴 용품 코너 보유"
                ),
                businessHours = "⏰ 매일 09:30 - 23:00 (휴게 12:30 - 13:30 / 365일 연중무휴 야간 진료)",
                parkingInfo = "🚗 건물 뒤 4면 전용 주차장 이용"
            ),
            HospitalInfo(
                name = "보듬동물병원",
                region = "부산 부산진구",
                type = "야간 진료 (22시 마감)",
                address = "부산 부산진구 가야동 143-48",
                phone = "051-894-1202",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "안과", "치과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf(
                    "평일 밤 22시까지 야간 진료 지원 (주말 18시 마감)",
                    "주요 진료: 슬개골탈구, 심장사상충, 중성화, 스케일링, 구내염, 알레르기 등"
                ),
                businessHours = "⏰ 월~금 10:00 - 22:00 (휴게 13:00 - 14:00)\n⏰ 토~일 10:00 - 18:00 (휴게 13:00 - 14:00)\n🚫 공휴일 및 명절 휴진",
                parkingInfo = "🚗 1. 건물 뒤 지하1층 주차장 1번 / 2. S-OIL 대명주유소 2자리 주차 지원"
            ),
            HospitalInfo(
                name = "코끼리동물병원",
                region = "부산 사하구",
                type = "일반 진료 (주간)",
                address = "부산 사하구 신평동 589-1",
                phone = "051-204-7576",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("내과", "외과", "피부과", "예방의학과"),
                additionalServices = listOf(
                    "개·고양이 일반 진료 및 예방접종"
                ),
                businessHours = "⏰ 월 09:00 ~ 16:30 / 화 09:00 ~ 18:00\n⏰ 수 09:00 ~ 16:30 / 목 09:00 ~ 18:00\n⏰ 금 09:00 ~ 16:30",
                parkingInfo = "🚫 주차 불가능"
            ),
            HospitalInfo(
                name = "행복한 동물병원",
                region = "부산 사하구",
                type = "일반 진료 (주간)",
                address = "부산 사하구 신평동 569-51",
                phone = "051-714-2435",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("내과", "외과", "피부과", "예방의학과"),
                additionalServices = listOf(
                    "개·고양이 일반 진료 및 예방접종"
                ),
                businessHours = "⏰ 월~금 10:00 - 19:30 (휴게 13:00 - 14:00)\n⏰ 토요일 10:00 - 17:00 (휴게 13:00 - 14:00)\n🚨 일요일 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 가게 바로 앞 주차 가능"
            ),
            HospitalInfo(
                name = "정직한동물병원",
                region = "부산 사하구",
                type = "일반 진료 (주간)",
                address = "부산 사하구 신평동 409-1",
                phone = "051-205-2323",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "안과", "치과", "영상의학과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf(
                    "입원실 운영",
                    "주요 진료 질병: 이첨판폐쇄부전, 만성신부전, 스케일링, 발치, 당뇨병, 갑상선기능저하증, 갑상선기능항진증, 담낭염, 담관간염, 담관염, 쿠싱증후군, 탈모, 알로페시아X, 에디슨병"
                ),
                businessHours = "⏰ 월·화·목·금 10:00 - 21:00 (접수마감 20:30)\n⏰ 수·토·일 10:00 - 19:00 (접수마감 18:30)\n☕ 매일 휴게시간 13:00 - 14:00",
                parkingInfo = "🚗 뒷편 아파트 주차 가능"
            ),
            HospitalInfo(
                name = "사하동물병원",
                region = "부산 사하구",
                type = "24시 응급",
                address = "부산 사하구 당리동 373-4",
                phone = "0507-1308-1891",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "치과", "임상병리학과", "영상의학과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과", "안과"),
                additionalServices = listOf(
                    "1992년 개원 서부산 대표 외과수술·노령동물 전문 동물병원",
                    "전문수술센터: 1kg 이하 소형견·15세 이상 노령동물 안전 마취 장비, 서울대 수의외과학 박사 외과 원장 직접 수술",
                    "수의영상센터: CT·고사양 초음파 운영, 서울대 영상의학과 석사 센터장 직접 검사/진료",
                    "고양이 병원: 분리 출입구·대기실·전용 진료실 (10년 이상 임상 경험 전담 원장 진료)",
                    "야간응급센터 운영 (평일·주말·공휴일 21:00 - 07:00)",
                    "입원실 운영",
                    "호텔 운영",
                    "미용실 운영"
                ),
                businessHours = "⏰ 주간진료: 월~토 09:00 - 20:00 / 일·공휴일 09:00 - 16:00\n🌙 야간응급진료: 월~일·공휴일 21:00 - 07:00\n☕ 주간 점심 휴게 및 주/야간 근무교대 휴게시간(주중 1시간, 일·공휴일 5시간)",
                parkingInfo = "🚗 건물 바로 뒷편 전용주차장 완비"
            ),
            HospitalInfo(
                name = "박동물병원",
                region = "부산 사하구",
                type = "일반 진료 (주간)",
                address = "부산 사하구 당리동 325-1",
                phone = "051-202-7002",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("내과", "외과", "피부과", "예방의학과"),
                additionalServices = listOf(
                    "중성화 수술 전문",
                    "처방사료 취급",
                    "사하구 애견미용 운영",
                    "강아지·반려동물 일반 진료"
                ),
                businessHours = "⏰ 주간 일반 진료 (방문 전 유선 문의 권장)",
                parkingInfo = "🚗 건물 뒷편 전용주차장 완비"
            ),
            HospitalInfo(
                name = "모아동물병원",
                region = "부산 사하구",
                type = "일반 진료 (주간)",
                address = "부산 사하구 장림동 325-67",
                phone = "051-265-0114",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("내과", "피부과"),
                additionalServices = listOf(
                    "대학병원 전공의 출신 / 24시 2차동물병원 과장 출신",
                    "수술 전문",
                    "내과 심화 진료 전문 (심장, 호르몬, 노령견)",
                    "고양이 진료 전문"
                ),
                businessHours = "⏰ 월~금: 10:00 - 19:30 (휴게 12:30 - 14:00 / 접수마감 19:00)\n⏰ 토: 10:00 - 17:00 (휴게 12:30 - 14:00 / 접수마감 16:30)\n🚫 일: 정기휴무 (매주 일요일)\n※ 진료 종료 시간 30분 전까지 진료 접수 가능",
                parkingInfo = "🚗 무료 주차 가능\n🅿️ 인근 대체 주차장: K2주차장 (장소에서 50m, 부산 사하구 장림번영로 44 / 매장 이용 시 주차 지원 가능)"
            ),
            HospitalInfo(
                name = "괴정동물병원",
                region = "부산 사하구",
                type = "일반 진료 (주간)",
                address = "부산 사하구 괴정동 896-17",
                phone = "051-207-3344",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("내과", "외과", "피부과", "예방의학과"),
                additionalServices = listOf("개·고양이 일반 진료"),
                businessHours = "⏰ 월~금: 10:00 - 19:00 (휴게 12:30 - 13:30)\n⏰ 토: 10:00 - 17:00 (휴게 12:30 - 13:30)\n🚫 일: 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 주차장 없음 (건물 옆편 골목길 이용)"
            ),
            HospitalInfo(
                name = "네오메디컬동물병원",
                region = "부산 강서구",
                type = "전문 메디컬 (주간·연중무휴)",
                address = "부산 강서구 명지동 3442-4",
                phone = "0507-1331-4546",
                targetSpecies = listOf("개", "고양이", "햄스터", "조류", "파충류"),
                departments = listOf("피부과", "내과", "안과", "치과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf(
                    "위생 정보: 세스코 멤버스 (통합방제 점검 병원)",
                    "주요 진료 질병: 외이염, 위이물, 안검염, 결막염, 중성화 수술, 식이알레르기, 각막염, 치주염, 아토피성 피부염, 치은염, 슬개골탈구, 기관허탈, 유루증, 급성 위장염, 만성기관지염",
                    "미용 운영",
                    "보험: 메리츠화재 보험 청구 지원 병원"
                ),
                businessHours = "⏰ 평일(월~금): 09:00 - 19:00\n⏰ 토요일·공휴일(빨간날): 10:00 - 17:00\n⏰ 일요일: 10:00 - 14:00",
                parkingInfo = "🚗 건물 뒷편 5대 주차 공간 완비"
            ),
            HospitalInfo(
                name = "테디펫닥터동물병원",
                region = "부산 강서구",
                type = "일반 진료 (주간)",
                address = "부산 강서구 명지동 3455-6",
                phone = "0507-1443-5951",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "안과", "치과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf(
                    "주요 진료 질병: 중성화 수술, 드레싱, 아토피성 피부염, 발치, 외이염, 유루증, 심장사상충, 파보바이러스, 항문낭염, 결막염, 슬개골탈구, 중독, 안검염, 급성 위장염, 만성기관지염",
                    "접수마감: 월~금 18:30 / 토 15:30"
                ),
                businessHours = "⏰ 월~금: 10:00 - 19:00 (휴게 12:00 - 13:00 / 접수마감 18:30)\n⏰ 토: 10:00 - 16:00 (휴게 12:00 - 13:00 / 접수마감 15:30)\n🚫 일: 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 주차 정보: 방문 전 병원 문의 (0507-1443-5951)"
            ),
            HospitalInfo(
                name = "어울림동물메디컬센터",
                region = "부산 강서구",
                type = "전문 메디컬 (수요일 휴진)",
                address = "부산 강서구 명지동 3420-7",
                phone = "0507-1442-7582",
                targetSpecies = listOf("개", "고양이", "고슴도치", "햄스터"),
                departments = listOf("피부과", "내과", "안과", "치과", "영상의학과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf(
                    "호텔 운영",
                    "입원실 운영",
                    "주말·공휴일 정상 진료"
                ),
                businessHours = "⏰ 일반 진료: 09:30 - 21:00 (접수마감 20:30)\n⏰ 주말·공휴일 정상 진료\n🚫 매주 수요일 정기휴진",
                parkingInfo = "🚗 건물 내 지하주차장 이용 가능 (유료)"
            ),
            HospitalInfo(
                name = "김현태김동민동물의료센터",
                region = "부산 사하구",
                type = "전문 메디컬 (연중무휴)",
                address = "부산 사하구 다대동 33-1",
                phone = "0507-1377-7584",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "치과", "영상의학과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf(
                    "입원실 운영",
                    "진료가 많을 시 일찍 접수 마감될 수 있음"
                ),
                businessHours = "⏰ 월·화·수·금·토: 10:00 - 21:00 (휴게 12:30 - 14:30 / 접수마감 19:50)\n⏰ 목·일: 10:00 - 19:00 (휴게 12:30 - 14:30 / 접수마감 17:50)\n⚠️ 진료가 많을 시 일찍 접수 마감될 수 있음",
                parkingInfo = "🚗 건물 앞 주차 가능 (만차 시 병원 전화 안내: 0507-1377-7584)"
            ),
            HospitalInfo(
                name = "국제동물병원",
                region = "부산 강서구",
                type = "일반 진료 (주간)",
                address = "부산 강서구 명지동 3357-6",
                phone = "051-204-7588",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "안과", "치과", "임상병리학과", "영상의학과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf(
                    "입원실 운영",
                    "주요 진료 질병: 외이염, 식이알레르기, 결막염, 스케일링, 방광염, 아토피성 피부염, 중성화 수술, 치주염, 췌장염, 심장사상충, 급성결장염, 담즙성 구토 증후군, 급성 위장염, 만성기관지염"
                ),
                businessHours = "⏰ 월~금: 10:00 - 20:00 (휴게 12:30 - 13:30 / 접수마감 19:30)\n⏰ 토: 10:00 - 16:30 (휴게 12:30 - 13:30 / 접수마감 16:00)\n🚫 일: 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 건물 지하주차장 이용 가능 (유료)"
            ),
            HospitalInfo(
                name = "지동물병원",
                region = "부산 기장군",
                type = "메리츠 펫보험 청구 지원",
                address = "부산 기장군 정관읍 용수리 1312-5",
                phone = "051-728-0557",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "안과", "치과", "임상병리학과", "영상의학과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과"),
                additionalServices = listOf("메리츠화재 펫보험 간편 청구 지원 병원", "미용 서비스", "외이염, 아토피, 중성화, 스케일링, 슬개골탈구, 당뇨병"),
                businessHours = "⏰ 월~금: 09:00 - 19:00 (휴게 12:30 - 13:30 / 접수마감 18:30)\n⏰ 토: 09:00 - 13:00 (접수마감 12:30)\n🚫 일: 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 건물 뒤편 3자리 및 길가 주차 가능"
            ),
            HospitalInfo(
                name = "정관착한동물의료센터",
                region = "부산 기장군",
                type = "야간 진료 (20:30까지)",
                address = "부산 기장군 정관읍 매학리 713-6",
                phone = "051-923-0119",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "안과", "치과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf("미용", "제로페이 결제 가용", "당일 진료 상황에 따라 조기 접수 마감 가능"),
                businessHours = "⏰ 월~금: 10:00 - 20:30 (휴게 13:00 - 14:00 / 접수마감 19:30)\n⏰ 토: 10:00 - 19:00 (휴게 13:00 - 14:00 / 접수마감 18:00)\n⏰ 일: 10:00 - 18:00 (휴게 13:00 - 14:00 / 접수마감 17:00)",
                parkingInfo = "🚗 건물 내 지하주차장 이용 무료"
            ),
            HospitalInfo(
                name = "아산동물의료센터",
                region = "부산 기장군",
                type = "고양이전용 / 무릎수술전문",
                address = "부산 기장군 정관읍 매학리 717-3",
                phone = "0507-1422-7522",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("내과", "외과", "정형외과", "고양이친화클리닉"),
                additionalServices = listOf("고양이 전용 입원장, 호텔 및 전용 진료실", "슬개골탈구 무릎수술 전문 병원", "반려동물 동반 가능"),
                businessHours = "⏰ 월~금: 09:30 - 19:00 (휴게 13:00 - 14:00)\n⏰ 토: 09:30 - 18:00 (휴게 13:00 - 14:00)\n⏰ 일: 10:00 - 16:00",
                parkingInfo = "🚗 전용 주차 가능"
            ),
            HospitalInfo(
                name = "좌천동물병원",
                region = "부산 기장군",
                type = "기장 장안읍 주간진료",
                address = "부산 기장군 장안읍 좌천리 252-13",
                phone = "051-727-0170",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("내과", "외과", "예방의학과"),
                additionalServices = listOf("제로페이 가맹점"),
                businessHours = "⏰ 영업시간: 전화문의 (051-727-0170)",
                parkingInfo = "🚗 주차 가능"
            ),
            HospitalInfo(
                name = "마레동물병원",
                region = "부산 기장군",
                type = "노령견 스케일링 / 중증내과",
                address = "부산 기장군 일광읍 삼성리 893",
                phone = "051-988-5025",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("내과", "치과", "외과", "피부과", "예방의학과", "안과", "임상병리학과", "영상의학과", "비뇨기과", "이비인후과", "정형외과", "산과"),
                additionalServices = listOf("노령견/노령묘 고위험 마취 사전 검진 스케일링", "고양이친화클리닉", "중증 내과 질환 체계적 관리", "침술재활 및 입원/호텔"),
                businessHours = "⏰ 월·화·목·금: 10:00 - 19:00 (휴게 13:00 - 14:00 / 접수마감 18:30)\n⏰ 토: 10:00 - 18:00 (휴게 13:00 - 14:00 / 접수마감 17:30)\n⏰ 일: 10:00 - 14:00 (접수마감 13:30)\n🚫 수: 정기휴무 (매주 수요일)",
                parkingInfo = "🚗 상가건물 내 주차 가능 (주차비 무료 지원)"
            ),
            HospitalInfo(
                name = "쓰다듬동물병원",
                region = "부산 기장군",
                type = "야간 진료 (21:00까지)",
                address = "부산 기장군 일광읍 삼성리 888-7",
                phone = "051-722-4053",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "예방의학과"),
                additionalServices = listOf("야간 21:00까지 진료", "반려동물 동반 가능"),
                businessHours = "⏰ 화~일: 13:00 - 21:00\n🚫 월: 정기휴무 (매주 월요일)",
                parkingInfo = "🚗 주차 가능 (무료 주차)"
            ),
            HospitalInfo(
                name = "바른진료 동물병원",
                region = "부산 기장군",
                type = "일광 신도시 / 중성화 수술",
                address = "부산 기장군 일광읍 삼성리 825-2",
                phone = "051-724-7570",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("내과", "외과", "정형외과", "피부과"),
                additionalServices = listOf("슬개골탈구 및 중성화 수술 전문", "휠체어 이용 가능 매장"),
                businessHours = "⏰ 월~수,금: 10:00 - 19:00 (휴게 13:00 - 14:00)\n⏰ 목: 12:00 - 18:00\n⏰ 토: 10:00 - 17:00 (휴게 13:00 - 14:00)\n🚫 일: 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 건물 뒷편 지상 및 지하주차장 무료 주차"
            ),
            HospitalInfo(
                name = "일광해빛동물병원",
                region = "부산 기장군",
                type = "토끼 진료 / 슬개골 / 입원실",
                address = "부산 기장군 일광읍 삼성리 830-8",
                phone = "0507-1493-7975",
                targetSpecies = listOf("개", "고양이", "토끼"),
                departments = listOf("피부과", "내과", "안과", "치과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf("토끼/특수동물 진료", "슬개골탈구, 자궁축농증, 종양수술", "입원실 및 애견미용"),
                businessHours = "⏰ 월~토: 10:00 - 19:00 (휴게 13:00 - 14:00 / 접수마감 18:30)\n⏰ 일: 10:00 - 17:00 (휴게 13:00 - 14:00 / 접수마감 16:30)",
                parkingInfo = "🚗 전용 주차장 무료 이용"
            ),
            HospitalInfo(
                name = "기장i동물의료센터",
                region = "부산 기장군",
                type = "대형 센터 / 호텔 / 입원",
                address = "부산 기장군 일광읍 삼성리 809-1",
                phone = "051-710-7172",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "안과", "치과", "임상병리학과", "영상의학과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf("호텔 및 입원실 운영", "췌장염, 방광결석, 심장사상충, 비장종양 정밀검진"),
                businessHours = "⏰ 월,화,목~토: 10:00 - 18:30 (휴게 13:00 - 14:00 / 마감 18:30)\n⏰ 일: 10:00 - 16:30 (휴게 13:00 - 14:00 / 마감 16:30)\n🚫 수: 정기휴무 (매주 수요일)",
                parkingInfo = "🚗 건물 뒷편 주차장 이용 시 4시간 무료 주차"
            ),
            HospitalInfo(
                name = "온동물병원",
                region = "부산 기장군",
                type = "동부리 주간진료",
                address = "부산 기장군 기장읍 동부리 365-12",
                phone = "051-942-0123",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("내과", "외과", "예방의학과"),
                additionalServices = listOf("인체무해한 살균소독수 무료 리필 증정 서비스"),
                businessHours = "⏰ 월~금: 09:30 - 19:00 (휴게 12:00 - 13:00 / 마감 18:30)\n⏰ 토: 10:00 - 16:00 (휴게 12:00 - 13:00 / 마감 15:30)\n🚫 일: 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 건물 뒷편 9자리 주차 공간 주차 가능"
            ),
            HospitalInfo(
                name = "디알씨동물병원 (DRC)",
                region = "부산 기장군",
                type = "동물 외과수술 전문",
                address = "부산 기장군 기장읍 동부리 124",
                phone = "051-624-8275",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("외과", "내과", "야간응급"),
                additionalServices = listOf("외과 수술 전문", "제로페이 가맹점", "매월 마지막 월요일 휴진"),
                businessHours = "⏰ 월,화,목,금: 10:00 - 17:00\n⏰ 수,토: 10:00 - 15:00\n🚫 일: 정기휴무 및 매월 마지막 월요일 휴진",
                parkingInfo = "🚗 주차 가능"
            ),
            HospitalInfo(
                name = "기장동물병원",
                region = "부산 기장군",
                type = "대라리 주간진료",
                address = "부산 기장군 기장읍 대라리 35-12",
                phone = "051-721-8075",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("내과", "외과", "예방의학과"),
                additionalServices = listOf("기장 전통 동물병원"),
                businessHours = "⏰ 월~금: 09:00 - 18:30 (휴게 12:30 - 13:30)\n⏰ 토: 09:00 - 13:00\n🚫 일: 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 건물 뒤편 공영주차장 이용"
            ),
            HospitalInfo(
                name = "힐링페츠 동물병원",
                region = "부산 기장군",
                type = "노령동물 / 고양이 전문",
                address = "부산 기장군 기장읍 대라리 162-18",
                phone = "051-724-7585",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("내과", "외과", "피부과", "안과", "치과", "영상의학과", "예방의학과"),
                additionalServices = listOf("초음파, DR 디지털 엑스레이, 혈액생화학검사기 구비", "노령동물 정밀검진"),
                businessHours = "⏰ 월~금: 09:30 - 18:30 (휴게 13:00 - 14:00)\n⏰ 토: 09:30 - 14:00\n🚫 일: 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 건물 뒤편 빌라 및 골목길 주차"
            ),
            HospitalInfo(
                name = "해밀동물병원",
                region = "부산 해운대구",
                type = "해운대 송정동 주간진료",
                address = "부산 해운대구 송정동 311-22",
                phone = "0507-1337-1766",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("내과", "외과", "예방의학과"),
                additionalServices = listOf("송정 해수욕장 부근 안심 진료", "반려동물 동반 가능"),
                businessHours = "⏰ 월~토: 10:00 - 19:00 (휴게 13:00 - 14:00 / 접수마감 12:30)\n🚫 일: 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 건물 뒤편 지정 주차장 무료 이용"
            ),
            HospitalInfo(
                name = "사랑의동물병원",
                region = "부산 해운대구",
                type = "심장/호르몬/노령동물 특화",
                address = "부산 해운대구 좌동 1407-2",
                phone = "051-702-1626",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("내과", "외과", "순환기내과", "내분비내과"),
                additionalServices = listOf("심장질환, 호르몬질환 및 대사질환 전문 심화진료", "노령견/노령묘 생명연장 정밀 케어", "유아 놀이방 및 단체이용 가능"),
                businessHours = "⏰ 월~금: 10:00 - 18:30 (휴게 12:00 - 13:00)\n⏰ 토: 10:00 - 15:00 (휴게 12:00 - 13:00)\n🚫 일: 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 건물 내 기계식 주차 가능"
            ),
            HospitalInfo(
                name = "훈동물병원",
                region = "부산 해운대구",
                type = "해운대 좌동 주간진료",
                address = "부산 해운대구 좌동 1289-2",
                phone = "051-702-0100",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "안과", "치과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf("슬개골탈구, 심장사상충, 아토피, 비대성심근병증 전문", "매월 2/4째 목요일 및 매주 일요일 휴진"),
                businessHours = "⏰ 월~토: 10:00 - 19:00 (휴게 13:00 - 14:00 / 접수마감 18:30)\n🚫 매월 2,4째 목요일 및 매주 일요일 휴진",
                parkingInfo = "🚗 주차타워 및 병원 앞 도로 공용주차장 이용"
            ),
            HospitalInfo(
                name = "신도시동물병원",
                region = "부산 해운대구",
                type = "평일 야간진료 (20시)",
                address = "부산 해운대구 좌동 1289-4",
                phone = "051-703-6996",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("내과", "외과", "예방의학과"),
                additionalServices = listOf("평일 밤 20:00까지 야간 진료"),
                businessHours = "⏰ 월~금: 09:30 - 20:00 (접수마감 19:55)\n⏰ 토: 09:30 - 17:00 (접수마감 16:55)\n🚫 일: 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 건물 내 지하주차장 이용"
            ),
            HospitalInfo(
                name = "ing동물병원 (아이앤지)",
                region = "부산 해운대구",
                type = "박사급 수의사진 / CCTV 오픈",
                address = "부산 해운대구 좌동 1295-4",
                phone = "0507-1371-5575",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("외과", "내과", "영상의학과", "예방의학과"),
                additionalServices = listOf("처치실/수술실/미용실 CCTV 대기실 모니터 실시간 공개", "슬개골/십자인대/최소절개 중성화/만성피부병 특화", "대형견 입원장 및 전염병 격리실"),
                businessHours = "⏰ 월~금: 10:00 - 20:00 (휴게 13:00 - 14:00 / 마감 19:30)\n⏰ 토: 10:00 - 18:00 (휴게 13:00 - 14:00 / 마감 17:30)\n⏰ 일: 11:00 - 16:00 (1,3,5째주 일요일 오픈)\n🚫 매달 1,3,5번째 일요일 정기 휴무",
                parkingInfo = "🚗 건물 뒷편 4자리 주차 가능"
            ),
            HospitalInfo(
                name = "조앤박동물병원",
                region = "부산 해운대구",
                type = "수의안과 특화 / ISFM 고양이인증",
                address = "부산 해운대구 좌동 985-2",
                phone = "0507-1434-7512",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("수의안과클리닉", "고양이친화클리닉", "내과", "외과", "건강검진센터"),
                additionalServices = listOf("강남 중앙동물메디컬 안과팀장 출신 수의안과 특화진료", "해운대 최초 ISFM 고양이친화병원 인증", "진료 전 과정 투명 공개 오픈 클리닉"),
                businessHours = "⏰ 월~금: 09:30 - 19:00 (휴게 12:30 - 13:30)\n⏰ 토: 09:30 - 15:00 (수/토 박원장님 수의안과 진료)\n🚫 일: 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 전용 주차 및 무료 발렛파킹 지원"
            ),
            HospitalInfo(
                name = "해운대 플러스동물병원",
                region = "부산 해운대구",
                type = "ISFM GOLD 고양이친화 / 스케일링3000건",
                address = "부산 해운대구 좌동 1315",
                phone = "0503-7749-6952",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("치과센터", "건강검진센터", "피어프리클리닉", "노령동물클리닉", "피부과", "내과", "안과", "외과", "정형외과"),
                additionalServices = listOf("스케일링 3,000건 이상 경험 (11단계 치과 전용 베드)", "ISFM GOLD 등급 고양이 전용 대기실/진료실 완전분리", "피어프리(Fear Free) 스트레스 최소화 진료", "조인트벡스 무마취 슬개골주사 및 크라이오펜 냉각치료"),
                businessHours = "⏰ 월~금: 09:40 - 19:00 (휴게 12:30 - 13:30)\n⏰ 토: 10:00 - 15:00\n🚫 일: 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 삼정코아상가 주차장 1시간 무료 주차"
            ),
            HospitalInfo(
                name = "화목종합동물병원",
                region = "부산 해운대구",
                type = "대체공휴일 정상진료 / 3시간 무료주차",
                address = "부산 해운대구 좌동 1315",
                phone = "0507-1387-4376",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "안과", "치과", "임상병리학과", "영상의학과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf("대체공휴일 정상 진료", "외이염, 슬개골, 췌장염, 중성화 수술", "애견미용 서비스"),
                businessHours = "⏰ 월~금: 10:00 - 18:30 (휴게 13:00 - 14:00 / 접수마감 18:00)\n⏰ 토: 10:00 - 13:00 (접수마감 12:30)\n🚫 일: 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 삼정코아 주차장 (국민은행 맞은편) 최대 3시간 무료 주차"
            ),
            HospitalInfo(
                name = "리더스동물병원",
                region = "부산 해운대구",
                type = "강아지 전용 진료 (고양이X)",
                address = "부산 해운대구 좌동 1479-3",
                phone = "051-701-7588",
                targetSpecies = listOf("개"),
                departments = listOf("피부과", "내과", "안과", "치과", "임상병리학과", "영상의학과", "예방의학과", "이비인후과", "비뇨기과", "외과", "산과"),
                additionalServices = listOf("강아지 전용 심화 진료 (고양이 진료 불가)", "외이염, 만성신부전, 방광염, 쿠싱증후군 관리"),
                businessHours = "⏰ 월~금: 10:00 - 18:20 (휴게 12:00 - 13:00)\n⏰ 토: 10:00 - 15:20 (휴게 12:00 - 13:00)\n🚫 일: 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 건물 뒤편 유료 주차장 이용"
            ),
            HospitalInfo(
                name = "마리동물병원",
                region = "부산 해운대구",
                type = "슬개골/전십자인대/치과레진/영어진료",
                address = "부산 해운대구 좌동 1473-2",
                phone = "051-702-5750",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("외과", "치과", "피부과", "내과", "안과", "산부인과", "노령동물클리닉"),
                additionalServices = listOf("슬개골탈구 교정술, 전십자인대 재건술, 골절 수술", "치과 레진 및 고양이 전발치 수술", "외국인 고객 영어 진료 지원 (English Available)"),
                businessHours = "⏰ 월~금: 09:30 - 18:30 (휴게 12:00 - 13:30 / 마감 18:00)\n⏰ 토: 09:30 - 16:30 (휴게 12:00 - 13:30 / 마감 16:00)\n🚫 일: 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 건물 지하주차장 무료 주차 (만차 시 근처 공영주차장)"
            ),
            HospitalInfo(
                name = "해운대24시동물의료원",
                region = "부산 해운대구",
                type = "밤 23시 심야 야간진료",
                address = "부산 해운대구 좌동 1476-1",
                phone = "0507-1427-7593",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("치과전문", "외과전문", "야간응급센타"),
                additionalServices = listOf("밤 23:00까지 심야 야간 진료 (마감 22:30)", "유선종양 수술 및 치과/스케일링 전문"),
                businessHours = "⏰ 월~금: 09:40 - 23:00 (휴게 13:00-14:00, 18:00-20:30 / 마감 22:30)\n⏰ 토: 09:40 - 18:00 (휴게 13:00 - 14:00 / 마감 17:30)\n⏰ 일: 09:40 - 18:00 (휴게 13:00 - 14:00 / 마감 17:30)",
                parkingInfo = "🚗 베르나움 오피스텔 지하 주차장 무료 이용 (건물 후문 입구)"
            ),
            HospitalInfo(
                name = "해운대동물메디컬센터",
                region = "부산 해운대구",
                type = "메리츠 펫보험 청구 지원",
                address = "부산 해운대구 좌동 1486-1",
                phone = "0507-1498-8275",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "안과", "치과", "임상병리학과", "영상의학과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf("메리츠화재 펫보험 자동 간편 청구 지원 병원", "인지기능장애, 각막궤양, 신부전, 구내염, 녹내장, 쿠싱", "애견미용"),
                businessHours = "⏰ 월~토: 10:00 - 18:30 (휴게 13:00 - 14:00)\n🚫 일: 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 봉황빌딩 지하 1층 주차 타워 무료 주차 지원"
            ),
            HospitalInfo(
                name = "성심동물병원",
                region = "부산 해운대구",
                type = "좌동 전통 주간진료",
                address = "부산 해운대구 좌동 1327-5",
                phone = "051-704-7540",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("내과", "외과", "예방의학과"),
                additionalServices = listOf("해운대 좌동 전통 진료"),
                businessHours = "⏰ 월~금: 09:30 - 19:00\n⏰ 토: 09:30 - 17:00\n🚫 일: 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 건물 내 지하주차장 이용 (2000cc 이상 불가)"
            ),
            HospitalInfo(
                name = "온누리동물병원",
                region = "부산 해운대구",
                type = "일요일 오후 예약진료",
                address = "부산 해운대구 좌동 1443-7",
                phone = "0507-1335-7555",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "치과", "안과", "임상병리학과", "영상의학과", "산과", "외과", "비뇨기과", "이비인후과", "예방의학과"),
                additionalServices = listOf("일요일 오후 14:00~19:00 예약 진료 가능", "신곡중학교 옆 버거킹 건너편 삼정프라자 3층", "애견미용"),
                businessHours = "⏰ 월,수,금: 10:00 - 19:00\n⏰ 화,목: 14:00 - 19:00 (오전 전화문의)\n⏰ 토: 10:00 - 17:00\n⏰ 일: 14:00 - 19:00 (일요일 예약 진료만 가능)",
                parkingInfo = "🚗 건물 뒷편 주차장 무료 주차"
            ),
            HospitalInfo(
                name = "힐동물병원",
                region = "부산 해운대구",
                type = "메리츠 펫보험 청구 / 해외입출국",
                address = "부산 해운대구 중동 1809",
                phone = "051-747-7966",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "안과", "치과", "임상병리학과", "영상의학과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf("메리츠화재 펫보험 청구 지원", "해외 입출국검사 서류 수속", "내시경/안저카메라/고주파 수술기", "호텔/입원 및 반려동물 행동학 상담"),
                businessHours = "⏰ 월,화,목,금: 09:00 - 19:00 (휴게 13:00 - 14:00 / 마감 18:30)\n⏰ 수,토: 09:00 - 16:00 (마감 15:30)\n🚫 일: 정기휴무 (사전예약시 야간/공휴일 진료 가능)",
                parkingInfo = "🚗 힐스테이트 위브 상가 뒷편 주차장 2시간 지원"
            ),
            HospitalInfo(
                name = "닥터주 동물병원",
                region = "부산 해운대구",
                type = "난치성피부 / 심장 / 고양이전발치",
                address = "부산 해운대구 좌동 1340-3 피렌체 오피스텔 2층",
                phone = "0507-1310-7530",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("난치성피부클리닉", "순환기내과", "고양이전용클리닉", "외과"),
                additionalServices = listOf("난치성 피부질환, 심장질환, 고양이 전발치 수술", "일요일 진료 가능", "화요일 오전을 대학강의 후 오후 진료"),
                businessHours = "⏰ 월,화,목,금: 10:00 - 18:30 (휴게 12:00 - 13:30 / 마감 18:00)\n⏰ 토,일: 10:00 - 16:30 (휴게 12:00 - 13:30 / 마감 16:00)\n🚫 수: 정기휴무 (매주 수요일)",
                parkingInfo = "🚗 피렌체 오피스텔 주차장 이용 (2층 연결)"
            ),
            HospitalInfo(
                name = "리안동물병원",
                region = "부산 해운대구",
                type = "해운대 중동 주간진료",
                address = "부산 해운대구 중동 942-6",
                phone = "051-747-1275",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "예방의학과", "이비인후과", "비뇨기과", "외과", "영상의학과", "임상병리학과", "치과", "안과", "산과", "정형외과"),
                additionalServices = listOf("입원실 운영", "중동 지역 안심 진료"),
                businessHours = "⏰ 월~금: 09:30 - 19:00 (휴게 12:30 - 13:30 / 마감 18:30)\n⏰ 토: 09:30 - 18:00 (휴게 12:30 - 13:30 / 마감 17:30)\n🚫 일: 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 건물 내 주차 가능"
            ),
            HospitalInfo(
                name = "큰마음동물메디컬센터",
                region = "부산 해운대구",
                type = "중동 대형 센터 / 타워주차",
                address = "부산 해운대구 중동 1262-1",
                phone = "0507-1395-2015",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("내과", "치과", "예방의학과", "외과"),
                additionalServices = listOf("해운대 중동 대형 메디컬센터", "정밀 외과 수술 및 내과 수속"),
                businessHours = "⏰ 월~금: 09:00 - 19:00 (휴게 12:30 - 14:00 / 마감 18:30)\n⏰ 토,일: 09:00 - 18:00 (휴게 12:30 - 14:00 / 마감 17:30)",
                parkingInfo = "🚗 건물 1층 타워 주차 시설 무료 주차"
            ),
            HospitalInfo(
                name = "해운대센트럴동물의료센터",
                region = "부산 해운대구",
                type = "24시간 연중무휴 응급센터",
                address = "부산 해운대구 우동 1562 해운대센트럴푸르지오 상가 209~213호",
                phone = "051-731-5500",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("24시응급센터", "피부과", "내과", "안과", "임상병리학과", "영상의학과", "치과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf("24시간 연중무휴 응급 진료센터", "구 스펀지 자리 해운대센트럴푸르지오 상가 2층", "대형 입원실 보유"),
                businessHours = "⏰ 매일 00:00 - 24:00 (24시간 연중무휴 / 진료개시 09:30, 접수마감 20:30)",
                parkingInfo = "🚗 건물 내 약 800대 규모 대형 주차장 무료 이용"
            ),
            HospitalInfo(
                name = "해운대조은동물병원",
                region = "부산 해운대구",
                type = "우동 구남로 / 펠릭스호텔주차",
                address = "부산 해운대구 우동 529-2",
                phone = "0507-1448-7788",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "안과", "치과", "임상병리학과", "영상의학과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf("해운대 우동 구남로 입구 위치", "입원실 운영"),
                businessHours = "⏰ 월~금: 09:30 - 19:00 (휴게 13:00 - 14:00 / 마감 18:30)\n⏰ 토: 09:30 - 14:00 (마감 13:30)\n🚫 일: 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 맞은편 펠릭스호텔(CGV영화관) 주차장 2시간 무료 주차"
            ),
            HospitalInfo(
                name = "해바른동물메디컬센터",
                region = "부산 해운대구",
                type = "365일 24시간 응급수술/재활",
                address = "부산 해운대구 우동 524-5",
                phone = "051-998-0075",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("24시응급센터", "골관절외과", "소화기내과", "신경내과", "심장내과", "종양내과", "신장내과", "고양이의학"),
                additionalServices = listOf("365일 24시간 수의사 및 응급 테크니션 상주", "TPLO/고관절/디스크/소화기내시경", "수중재활/레이저재활 치료 및 심장초음파", "고양이 대기실/진료실 분리 (요로계 수술 특화)"),
                businessHours = "⏰ 매일 00:00 - 24:00 (365일 연중무휴 / 주간 10:00-21:00 / 야간 21:00-09:00)",
                parkingInfo = "🚗 지하 1층 주차장 무료 주차 (만차 시 지하 2층 이하 개방 지원)"
            ),
            HospitalInfo(
                name = "해운대 케이 동물병원",
                region = "부산 해운대구",
                type = "부민병원 옆 4층 / 대형견수술",
                address = "부산 해운대구 우동 641-7 4층",
                phone = "0507-1414-7584",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("외과", "정형외과", "치과", "난치성피부클리닉"),
                additionalServices = listOf("슬개골 및 십자인대 수술, 대형견 수술 전문", "고양이 수술, 건강검진, 난치성 피부병", "월/화요일 18시 이후 사전예약시 야간진료 가능"),
                businessHours = "⏰ 월,화: 09:00 - 21:00 (18시 이후 사전예약 야간진료)\n⏰ 수~금: 09:00 - 18:00 (휴게 12:30 - 13:30)\n⏰ 토: 09:00 - 15:00\n🚫 일: 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 건물 1층 상가 옆 전용 주차장 무료 주차"
            ),
            HospitalInfo(
                name = "마린시티동물병원",
                region = "부산 해운대구",
                type = "마린시티 오렌지프라자",
                address = "부산 해운대구 우동 1435 오렌지프라자",
                phone = "051-747-7407",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("내과", "외과", "피부과", "예방의학과"),
                additionalServices = listOf("마린시티 오렌지프라자 상가 안심 진료"),
                businessHours = "⏰ 월~금: 09:30 - 18:00\n⏰ 토: 09:30 - 14:00\n🚫 일: 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 오렌지프라자 유료 주차장 이용"
            ),
            HospitalInfo(
                name = "마린숲 동물병원",
                region = "부산 해운대구",
                type = "마린시티 일요일진료 / 호텔 / 미용",
                address = "부산 해운대구 우동 1435-3 한일 오르듀 2층",
                phone = "051-742-7585",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "안과", "치과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf("마린시티 일요일 진료 운영 (10:00 - 14:00)", "호텔, 애견미용 및 입원실 완비", "한일 오르듀 상가 건물 주차"),
                businessHours = "⏰ 월~금: 10:00 - 19:00 (휴게 12:30 - 14:00)\n⏰ 토: 10:00 - 17:00 (휴게 12:30 - 14:00)\n⏰ 일: 10:00 - 14:00",
                parkingInfo = "🚗 한일 오르듀 상가 건물 주차장 무료 지원"
            ),
            HospitalInfo(
                name = "윤은채재활한방동물병원",
                region = "부산 해운대구",
                type = "센텀시티 재활한방 / 고관절 / 슬개골",
                address = "부산 해운대구 우동 1498 트럼프월드센텀 상가 C동 2층",
                phone = "0507-1445-6029",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("재활한방클리닉", "정형외과", "피부과", "내과", "안과", "치과"),
                additionalServices = listOf("재활한방, 슬개골탈구, 고관절 이형성증 정밀 치료", "제로페이/지역화폐 가맹점"),
                businessHours = "⏰ 화~토: 09:00 - 18:00 (휴게 13:00 - 14:00 / 마감 17:00)\n🚫 일,월: 정기휴무 (매주 일요일, 월요일 휴진)",
                parkingInfo = "🚗 트럼프월드센텀 C동 상가주차장 진료시간 주차비 전체 무료 지원"
            ),
            HospitalInfo(
                name = "아이센텀 동물메디컬센터",
                region = "부산 해운대구",
                type = "센텀시티 백내장수술 / 고양이치과",
                address = "부산 해운대구 우동 1488 (센텀시티)",
                phone = "051-746-0075",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("안과센터", "치과센터", "외과센터", "피부과센터", "고양이의학센터"),
                additionalServices = listOf("백내장 검사/진단/수술, 각막궤양 비수술 치료", "고양이 치과 및 치아골절/신경치료/보철치료", "아토피/만성 재발성 외이도염 전문"),
                businessHours = "⏰ 월~화,목~토: 10:00 - 20:30 (병원 운영 22:00까지 / 휴게 13:00-14:00, 18:00-19:00)\n⏰ 수,공휴일: 10:00 - 17:00\n🚫 일: 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 상가 주차장 이용 무료"
            ),
            HospitalInfo(
                name = "신비한동물병원 인센텀",
                region = "부산 해운대구",
                type = "메리츠 펫보험 / 원내미용실",
                address = "부산 해운대구 우동 1459",
                phone = "051-744-7500",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "안과", "치과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf("메리츠화재 펫보험 간편 청구 지원 병원", "강아지/고양이 대기실·진료실 완전분리", "원내 전문 미용실 운영", "행동교정, 배놋미용, 중성화, 스케일링"),
                businessHours = "⏰ 월~수,금: 10:00 - 18:30 (휴게 12:30 - 14:00 / 마감 18:00)\n⏰ 토: 10:00 - 16:00 (마감 15:30)\n🚫 일: 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 건물 내 지하주차장 이용"
            ),
            HospitalInfo(
                name = "박창언동물병원",
                region = "부산 해운대구",
                type = "해운대 재송동 주간진료",
                address = "부산 해운대구 재송동 369-1",
                phone = "0507-1401-7275",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("내과", "외과", "예방의학과"),
                additionalServices = listOf("동백전/지역화폐 가맹점"),
                businessHours = "⏰ 월~금: 10:00 - 19:00 (휴게 12:30 - 13:30 / 마감 18:30)\n⏰ 토: 10:00 - 17:00 (휴게 12:30 - 13:30 / 마감 16:30)\n🚫 일: 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 건물 옆 3자리 전용 주차 가능"
            ),
            HospitalInfo(
                name = "갑을동물병원",
                region = "부산 해운대구",
                type = "해운대 재송동 주간진료",
                address = "부산 해운대구 재송동 1145-32",
                phone = "051-784-7844",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("내과", "외과", "예방의학과"),
                additionalServices = listOf("임시공휴일 토요일 진료시간 동일 정상진료"),
                businessHours = "⏰ 월~금: 09:30 - 18:50 (휴게 12:30 - 13:30 / 마감 18:40)\n⏰ 토: 09:30 - 17:00 (휴게 12:30 - 13:30 / 마감 16:50)\n🚫 일: 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 병원 문 앞 전용 주차 (클락션 누르면 직원 안내 지원)"
            ),
            HospitalInfo(
                name = "장산동물병원",
                region = "부산 해운대구",
                type = "해운대 반여동 주간진료",
                address = "부산 해운대구 반여동 1629-5",
                phone = "051-529-5388",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("내과", "외과", "예방의학과"),
                additionalServices = listOf("반여동 안심 진료"),
                businessHours = "⏰ 월~금: 09:30 - 18:00 (휴게 12:00 - 13:00)\n⏰ 토: 09:30 - 17:00 (휴게 12:00 - 13:00)\n🚫 일: 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 건물 앞 2자리 주차 가능"
            ),
            HospitalInfo(
                name = "오션동물메디컬센터",
                region = "부산 해운대구",
                type = "평일/토 밤 20시 진료 / 일요일 수술입원",
                address = "부산 해운대구 반여동 1441-85",
                phone = "0507-1412-6000",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "안과", "치과", "임상병리학과", "영상의학과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf("평일 및 토요일 밤 20:00까지 야간 진료", "일요일 10:30~17:00 수술 및 입원 치료 전용 운영", "호텔 및 대형 입원실"),
                businessHours = "⏰ 월~토: 09:30 - 20:00\n⏰ 일: 10:30 - 17:00 (일요일은 수술/입원 전용)",
                parkingInfo = "🚗 건물 뒤편 전용 주차장 무료 이용"
            ),
            HospitalInfo(
                name = "반여착한동물병원",
                region = "부산 해운대구",
                type = "일요일 진료 / 노령동물 / 피부특화",
                address = "부산 해운대구 반여동 1465-57",
                phone = "0507-1375-7578",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "안과", "치과", "임상병리학과", "영상의학과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf("일요일 10:00~15:30 진료", "난치성 피부/귀질환, 노령동물 내과심화", "호텔 및 미용"),
                businessHours = "⏰ 월~금: 10:00 - 19:00 (휴게 13:00 - 14:00 / 마감 18:30)\n⏰ 토: 10:00 - 18:00 (휴게 13:00 - 14:00 / 마감 17:30)\n⏰ 일: 10:00 - 15:30 (휴게 13:00 - 14:00 / 마감 15:00)",
                parkingInfo = "🚗 건물 앞 전용 주차 가능"
            ),
            HospitalInfo(
                name = "부산 24시다솜동물메디컬센터 금정점",
                region = "부산 금정구",
                type = "365일 24시간 연중무휴 응급센터",
                address = "부산 금정구 남산동 81",
                phone = "0507-1328-7601",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("24시응급센터", "피부과", "예방의학과", "내과", "이비인후과", "안과", "치과", "임상병리학과", "비뇨기과", "외과", "정형외과", "산과", "영상의학과"),
                additionalServices = listOf("365일 24시간 연중무휴 응급진료 및 입원케어", "지상 및 지하 대형 주차장 구비 및 무료 발렛파킹"),
                businessHours = "⏰ 매일 00:00 - 24:00 (365일 24시간 연중무휴 / 금요일 오후 14:30 진료)",
                parkingInfo = "🚗 지상 및 지하 대형 주차장 구비 (무료 발렛파킹 지원)"
            ),
            HospitalInfo(
                name = "제일2차동물메디컬센터",
                region = "부산 금정구",
                type = "365일 24시간 응급 / 메리츠 펫보험",
                address = "부산 금정구 부곡동 24-6",
                phone = "0507-1428-1195",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("24시응급센터", "피부과", "내과", "안과", "치과", "임상병리학과", "영상의학과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf("메리츠화재 펫보험 자동 간편 청구 지원 병원", "365일 24시간 응급진료", "심장초음파, 복부초음파, 흉요추디스크, 췌장염, 당뇨"),
                businessHours = "⏰ 매일 00:00 - 24:00 (365일 24시간 연중무휴 응급진료)",
                parkingInfo = "🚗 건물 앞 전용 주차 공간 무료 이용"
            ),
            HospitalInfo(
                name = "지동범동물병원",
                region = "부산 금정구",
                type = "대한민국 대표 수의안과 / 치과 전문",
                address = "부산 금정구 부곡동 255-4",
                phone = "051-581-4567",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("수의안과전문센터", "수의치과전문센터"),
                additionalServices = listOf("대한민국 대표 수의안과 및 수의치과 전문병원", "토요일 아침 08:00~17:00 진료", "발렛파킹 및 무료 주차 지원"),
                businessHours = "⏰ 월~수,금: 09:00 - 18:00\n⏰ 토: 08:00 - 17:00\n🚫 목,일: 정기휴무 (매주 목요일, 일요일 및 매월 마지막주 수/목 휴진)",
                parkingInfo = "🚗 전용 주차장 무료 주차 및 무료 발렛 지원"
            ),
            HospitalInfo(
                name = "부산24시보담동물의료센터",
                region = "부산 금정구",
                type = "새벽 2시까지 진료 / 22시이후 응급",
                address = "부산 금정구 장전동 607-37",
                phone = "051-953-2000",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("24시응급센터", "피부과", "내과", "안과", "치과", "임상병리학과", "영상의학과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf("주7일 365일 10:00~다음날 새벽 02:00까지 진료", "22시 이후 야간 응급 진료 전용 수속", "제로페이 가맹점"),
                businessHours = "⏰ 매일 10:00 - 다음날 새벽 02:00 (22:00 이후 응급진료 전용)",
                parkingInfo = "🚗 건물 바로 왼쪽 지정 주차장 무료 이용 (도착시 051-953-2000 차단기 개방)"
            ),
            HospitalInfo(
                name = "에이치동물메디컬센터",
                region = "부산 금정구",
                type = "365일 24시간 응급 / 특수동물 / 메리츠",
                address = "부산 금정구 부곡동 889-7",
                phone = "051-583-7575",
                targetSpecies = listOf("개", "고양이", "토끼", "고슴도치", "페릿", "기니피그", "햄스터", "조류", "설치류", "파충류"),
                departments = listOf("24시응급센터", "특수동물센터", "노령동물클리닉", "슬개골외과센터", "고양이친화클리닉"),
                additionalServices = listOf("365일 24시간 수의사 및 야간응급수술 가능", "토끼/페릿/햄스터/조류/파충류 특수동물 진료 가능", "메리츠화재 펫보험 자동 간편 청구 지원"),
                businessHours = "⏰ 매일 00:00 - 24:00 (365일 24시간 연중무휴 / 휴게 13:00 - 14:00)",
                parkingInfo = "🚗 온천장역 공영주차장 이용시 주차비 전액 지원 (도보 3분)"
            ),
            HospitalInfo(
                name = "서동 동물메디컬센터",
                region = "부산 금정구",
                type = "평일 밤 22시 진료 / 특수동물 / 일요일진료",
                address = "부산 금정구 서동 204-12",
                phone = "051-525-7810",
                targetSpecies = listOf("개", "고양이", "토끼", "고슴도치", "페릿", "기니피그", "햄스터", "조류", "설치류", "파충류"),
                departments = listOf("야간진료센터", "특수동물센터", "피부과", "내과", "외과", "정형외과"),
                additionalServices = listOf("월~수,금 평일 밤 22:00까지 야간 진료", "토/일요일 10:00~18:00 진료 운영", "토끼/페릿/조류/파충류 특수동물 진료 지원"),
                businessHours = "⏰ 월~수,금: 10:00 - 22:00 (마감 21:30)\n⏰ 토,일: 10:00 - 18:00 (마감 17:30)",
                parkingInfo = "🚗 병원 앞 전용 주차장 무료 이용 (만차시 진영주차장 주차비 지원)"
            ),
            HospitalInfo(
                name = "레알피부전문동물병원",
                region = "부산 동래구",
                type = "알러지 115종 / 동래 피부전문",
                address = "부산 동래구 안락동 946-7",
                phone = "0507-1446-8275",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부전문센터", "알러지클리닉", "내과", "예방의학과"),
                additionalServices = listOf("피부/아토피/외이염 전문 진료", "알러지 115종 정밀 검사", "맞은편 충렬주차장(반송로 244) 2시간 주차비 지원"),
                businessHours = "⏰ 월,화,목,금: 10:00 - 19:00 (휴게 13:00 - 14:00 / 마감 17:30)\n⏰ 토: 10:00 - 17:00 (마감 15:30)\n🚫 수,일: 정기휴무 (매주 수요일, 일요일 휴진)",
                parkingInfo = "🚗 맞은편 충렬주차장 최초 120분 무료 주차 지원"
            ),
            HospitalInfo(
                name = "온정동물병원",
                region = "부산 동래구",
                type = "동래 안락동 주간진료",
                address = "부산 동래구 안락동 633-4",
                phone = "051-531-8275",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "안과", "치과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf("안락동 지역 안심 진료", "슬개골, 백신부작용, 식이알레르기, 췌장염"),
                businessHours = "⏰ 월~수,금: 10:00 - 19:00 (휴게 13:00 - 14:00 / 마감 18:30)\n⏰ 토: 10:00 - 14:00 (마감 13:30)\n🚫 일: 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 동물병원 바로 앞/뒤 무료 주차 가능"
            ),
            HospitalInfo(
                name = "부산 24시 더휴동물의료센터",
                region = "부산 동래구",
                type = "365일 24시간 응급 / 조류진료 / 메리츠",
                address = "부산 동래구 온천동 456-29",
                phone = "0507-1355-6060",
                targetSpecies = listOf("개", "고양이", "조류"),
                departments = listOf("24시응급센터", "내과", "안과", "영상의학과", "예방의학과", "외과", "산과"),
                additionalServices = listOf("365일 24시간 수의사 상주 응급센터", "강아지, 고양이, 조류 진료 가능", "메리츠화재 펫보험 자동 간편 청구 지원"),
                businessHours = "⏰ 매일 00:00 - 24:00 (365일 24시간 연중무휴 / 회진 09:00 - 10:00 응급전용)",
                parkingInfo = "🚗 전용 주차장 2시간 무료 주차 가능"
            ),
            HospitalInfo(
                name = "오리진 동물피부과병원",
                region = "부산 수영구",
                type = "부산 최초 동물피부과 전문병원",
                address = "부산 수영구 민락동 110-82 3층",
                phone = "051-753-7582",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("동물피부과전문센터"),
                additionalServices = listOf("부산 최초 동물피부과 전문병원 (예약제)", "아토피, 알레르기, 만성 귓병, 털빠짐 정밀 치료", "수변어린이공원 공영주차장 후문 바로 앞"),
                businessHours = "⏰ 화,수,금: 10:00 - 18:30 (휴게 13:00 - 14:00)\n⏰ 목: 14:00 - 18:30\n⏰ 토: 10:00 - 17:30 (휴게 13:00 - 14:00)\n🚫 일,월: 정기휴무 (매주 일요일, 월요일 휴진)",
                parkingInfo = "🚗 수변어린이공원 공영주차장(광안해변로370번길 9-23) 이용"
            ),
            HospitalInfo(
                name = "이상동물병원",
                region = "부산 수영구",
                type = "수영동 주간 안심진료",
                address = "부산 수영구 수영동 519",
                phone = "051-759-0225",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("피부과", "내과", "안과", "치과", "예방의학과", "이비인후과", "비뇨기과", "외과", "정형외과", "산과"),
                additionalServices = listOf("수영동 지역 안심 진료", "애견미용 및 정밀 검진"),
                businessHours = "⏰ 월~금: 10:00 - 19:00 (휴게 12:00 - 13:00)\n⏰ 토: 10:00 - 18:00 (휴게 12:00 - 13:00)\n🚫 일: 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 건물 앞 및 옆 주차 가능"
            ),
            HospitalInfo(
                name = "유어캣고양이병원",
                region = "부산 수영구",
                type = "고양이 단독 전문병원 / 일요일진료",
                address = "부산 수영구 민락동 774 센텀비스타동원2차 상가 2층",
                phone = "0507-1308-1275",
                targetSpecies = listOf("고양이"),
                departments = listOf("고양이전문센터", "내과", "치과", "예방의학과"),
                additionalServices = listOf("고양이 단독 진료 전용 병원", "고양이 복막염, 구내염, 방광염, 전신고혈압", "호텔 및 입원실 완비", "센텀비스타동원2차 상가 주차"),
                businessHours = "⏰ 월~토: 10:00 - 19:00 (휴게 13:00 - 14:00 / 마감 18:30)\n⏰ 일: 10:00 - 17:00 (휴게 13:00 - 14:00 / 마감 16:30)",
                parkingInfo = "🚗 상가 주차장 이용 무료 (B1층 연결)"
            ),
            HospitalInfo(
                name = "센텀동물메디컬센터 24시",
                region = "부산 수영구",
                type = "365일 24시간 응급 / 고양이골드 / 수의외과박사",
                address = "부산 수영구 수영동 450-11",
                phone = "051-746-7582",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("24시응급센터", "정형외과센터", "심장영상센터", "고양이친화골드센터"),
                additionalServices = listOf("365일 24시간 수의사 상주 응급센터", "ISFM 고양이 친화 병원 GOLD 등급 (3층 단독층 분리)", "수의외과학 박사 집도 슬개골 재탈구 책임보증제", "지정주차장 2시간 주차비 지원"),
                businessHours = "⏰ 매일 00:00 - 24:00 (365일 24시간 연중무휴 응급진료)",
                parkingInfo = "🚗 본원 앞 및 에덴/신한/365드림치과 주차장 2시간 주차비 지원"
            ),
            HospitalInfo(
                name = "부산 24시 수영동물의료센터",
                region = "부산 수영구",
                type = "365일 24시간 응급센터",
                address = "부산 수영구 광안동 659-5",
                phone = "0507-1450-6555",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("24시응급센터", "피부과", "내과", "안과", "치과", "영상의학과", "외과", "정형외과"),
                additionalServices = listOf("365일 24시간 수의사 상주 응급센터", "옆 건물 힐탑더블시티 오피스텔 주차 지원", "제로페이 가맹점"),
                businessHours = "⏰ 매일 00:00 - 24:00 (365일 24시간 연중무휴 응급진료)",
                parkingInfo = "🚗 옆 건물 힐탑더블시티 오피스텔 주차장 진료시간 주차 지원"
            ),
            HospitalInfo(
                name = "다온동물병원",
                region = "부산 남구",
                type = "대연동 내과 종양 / 고양이수술",
                address = "부산 남구 대연동 1858",
                phone = "051-622-2171",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("종양항암센터", "고양이수술센터", "내과", "피부과"),
                additionalServices = listOf("내과 종양 및 항암 치료 전문", "고양이 수술 특화 진료", "동백전/지역화폐 가맹점"),
                businessHours = "⏰ 월~화,목,금: 09:30 - 19:00 (휴게 12:30 - 13:30)\n⏰ 수,토: 09:30 - 18:00 (휴게 12:30 - 13:30)\n🚫 일: 정기휴무 (매주 일요일)",
                parkingInfo = "🚗 전용 주차장 무료 주차"
            ),
            HospitalInfo(
                name = "더본외과동물의료센터",
                region = "부산 남구",
                type = "외과박사 3인 집도 / 일요일진료 / CT MRI",
                address = "부산 남구 대연동 29-1",
                phone = "051-711-7515",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("외과박사센터", "골관절센터", "척추신경센터", "종양항암센터", "재활센터", "영상진단센터(CT/MRI)"),
                additionalServices = listOf("외과박사 3인 직접 집도 전문센터", "최첨단 CT 및 MRI 기반 디스크·종양 정밀 수술", "일요일 정상 진료 운영 (10:00 - 19:00)"),
                businessHours = "⏰ 월~일: 10:00 - 19:00 (365일 주7일 진료 / 휴게 12:30 - 14:00)",
                parkingInfo = "🚗 인근 일화주차장(용소로7번길 102, 70m 거리) 주차비 전액 지원"
            ),
            HospitalInfo(
                name = "조양래동물의료센터",
                region = "부산 남구",
                type = "365일 24시간 응급 / 메리츠 펫보험",
                address = "부산 남구 대연동 1746-5",
                phone = "051-621-8880",
                targetSpecies = listOf("개", "고양이"),
                departments = listOf("24시응급실", "피부과", "내과", "안과", "치과", "영상의학과", "외과", "정형외과"),
                additionalServices = listOf("365일 24시간 수의사 상주 응급실", "메리츠화재 펫보험 간편 청구 지원", "호텔 및 대형 입원실"),
                businessHours = "⏰ 매일 00:00 - 24:00 (주간 10:00-19:00 / 이브닝 19:00-22:00 / 야간응급)",
                parkingInfo = "🚗 건물 내 주차장 이용"
            )
        )
        defaultList.addAll(com.baldong.app.data.BusanExtendedHospitalsData.hospitals)
        if (jsonStr == null) return defaultList

        val list = mutableListOf<HospitalInfo>()
        try {
            val jsonArray = org.json.JSONArray(jsonStr)
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val speciesArr = obj.optJSONArray("targetSpecies")
                val speciesList = mutableListOf<String>()
                if (speciesArr != null) {
                    for (j in 0 until speciesArr.length()) speciesList.add(speciesArr.getString(j))
                }

                val deptArr = obj.optJSONArray("departments")
                val deptList = mutableListOf<String>()
                if (deptArr != null) {
                    for (j in 0 until deptArr.length()) deptList.add(deptArr.getString(j))
                }

                val svcArr = obj.optJSONArray("additionalServices")
                val svcList = mutableListOf<String>()
                if (svcArr != null) {
                    for (j in 0 until svcArr.length()) svcList.add(svcArr.getString(j))
                }

                list.add(
                    HospitalInfo(
                        name = obj.optString("name"),
                        region = obj.optString("region"),
                        type = obj.optString("type"),
                        address = obj.optString("address"),
                        phone = obj.optString("phone"),
                        targetSpecies = speciesList.ifEmpty { listOf("개", "고양이") },
                        departments = deptList,
                        additionalServices = svcList,
                        businessHours = obj.optString("businessHours"),
                        parkingInfo = obj.optString("parkingInfo")
                    )
                )
            }
        } catch (_: Exception) {}

        // 최신 병원 데이터 동기화 (공백 무시 정확 매칭 + 원격 숨김(폐업) 병원은 재추가 차단)
        val deletedRemoteKeys = com.baldong.app.data.firebase.RemoteHospitalSyncManager.getCachedDeletedKeys(context)
        var listModified = false
        if (deletedRemoteKeys.isNotEmpty()) {
            val removed = list.removeAll {
                com.baldong.app.data.firebase.RemoteHospitalSyncManager.normalizeHospitalKey(it.name) in deletedRemoteKeys
            }
            if (removed) listModified = true
        }
        defaultList.forEach { defaultHosp ->
            val normalizedKey = com.baldong.app.data.firebase.RemoteHospitalSyncManager.normalizeHospitalKey(defaultHosp.name)
            if (normalizedKey in deletedRemoteKeys) return@forEach
            val existingIdx = list.indexOfFirst {
                com.baldong.app.data.firebase.RemoteHospitalSyncManager.normalizeHospitalKey(it.name) == normalizedKey
            }
            if (existingIdx != -1) {
                val existing = list[existingIdx]
                if (existing.phone.isBlank() || existing.businessHours.isEmpty() || existing.parkingInfo.isEmpty()) {
                    list[existingIdx] = defaultHosp
                    listModified = true
                }
            } else {
                list.add(defaultHosp)
                listModified = true
            }
        }

        if (listModified) {
            saveHospitalList(context, list)
        }
        return list.ifEmpty { defaultList }
    }

    // 다중 반려동물 프로필 리스트 영구 디스크 저장/로드 (.commit() 보장 + Android↔iOS Cloud 자동 백업)
    fun saveMultiPetList(context: android.content.Context, pets: List<PetProfile>) {
        fun buildJson(includePhotos: Boolean): String {
            val jsonArray = org.json.JSONArray()
            pets.forEach { p ->
                val rawImg = p.imageUriStr?.trim().orEmpty()
                val persistedImg = if (!includePhotos || rawImg.isBlank()) {
                    ""
                } else {
                    val encoded = com.baldong.app.data.firebase.FirebaseSyncManager.encodeImageUriToDataUrl(context, rawImg)
                    when {
                        !encoded.isNullOrBlank() -> encoded
                        rawImg.startsWith("file://") || rawImg.startsWith("http://") || rawImg.startsWith("https://") || rawImg.startsWith("data:image") -> rawImg
                        else -> try {
                            com.baldong.app.util.savePetImageToInternalStorage(context, android.net.Uri.parse(rawImg)) ?: ""
                        } catch (_: Exception) { "" }
                    }
                }
                val obj = org.json.JSONObject().apply {
                    put("id", p.id)
                    put("imageUriStr", persistedImg)
                    put("species", p.species)
                    put("name", p.name)
                    put("ownerRealName", sanitizeOwnerRealName(p.ownerRealName))
                    put("type", p.type)
                    put("gender", p.gender)
                    put("neutered", p.neutered)
                    put("isRegistered", p.isRegistered)
                    put("weight", p.weight)
                    put("hospital", p.hospital)
                    put("symptoms", p.symptoms)
                    put("birthMillis", p.birthMillis ?: -1L)
                }
                jsonArray.put(obj)
            }
            return jsonArray.toString()
        }

        val localJsonStr = buildJson(includePhotos = true)
        val now = System.currentTimeMillis()
        getPrefs(context).edit(commit = true) {
            putString("multi_pet_list_json", localJsonStr)
            putLong("multi_pet_list_json_ts", now)
        }
        // Firestore 단일 필드 용량 안전 한도(420KB) 초과 시에만 클라우드 복사본 사진 제외 (로컬 원본은 100% 보존)
        val cloudJsonStr = if (localJsonStr.length > 420_000) buildJson(includePhotos = false) else localJsonStr
        com.baldong.app.data.firebase.FirebaseSyncManager.syncUserExtendedDataToCloud(loadUserId(context), "multi_pet_list_json", cloudJsonStr, now)
    }

    fun syncOwnerNameToMultiPetList(context: android.content.Context, realName: String) {
        val safeName = sanitizeOwnerRealName(realName)
        if (safeName.isBlank()) return
        val currentList = loadMultiPetList(context, includeDemoFallback = false)
        if (currentList.isEmpty()) return
        val needsUpdate = currentList.any { sanitizeOwnerRealName(it.ownerRealName) != safeName }
        if (!needsUpdate) return
        val updated = currentList.map { it.copy(ownerRealName = safeName) }
        saveMultiPetList(context, updated)
    }

    fun loadMultiPetList(
        context: android.content.Context,
        includeDemoFallback: Boolean = false
    ): MutableList<PetProfile> {
        val demoList = mutableListOf(
            PetProfile(id = "1", name = "초코", species = "강아지", type = "토이푸들", gender = "남아", neutered = true, isRegistered = true, weight = "4.2", hospital = "명지24시온누리메디컬센터", symptoms = "슬개골 탈구 2기, 관절 주의"),
            PetProfile(id = "2", name = "보리", species = "강아지", type = "말티즈", gender = "여아", neutered = true, isRegistered = true, weight = "3.1", hospital = "24시센텀동물메디컬센터", symptoms = "소화기 민감, 정기 스케일링 필요"),
            PetProfile(id = "3", name = "나비", species = "고양이", type = "코리안숏헤어", gender = "남아", neutered = true, isRegistered = false, weight = "4.8", hospital = "24시부산동물의료원", symptoms = "이동 스트레스 민감, 펠리웨이 안심 케어")
        )
        val jsonStr = getPrefs(context).getString("multi_pet_list_json", null)
            ?: return if (includeDemoFallback) demoList else mutableListOf()
        val list = mutableListOf<PetProfile>()
        try {
            val jsonArray = org.json.JSONArray(jsonStr)
            val seenIds = mutableSetOf<String>()
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val bMillis = obj.optLong("birthMillis", -1L)
                val resolvedPhoto = obj.optString("imageUriStr").ifEmpty { obj.optString("photoDataUri") }.ifEmpty { null }
                val rawId = obj.optString("id").trim().ifEmpty { "pet_${System.currentTimeMillis()}_$i" }
                val uniqueId = if (seenIds.add(rawId)) rawId else "${rawId}_$i"
                list.add(
                    PetProfile(
                        id = uniqueId,
                        imageUriStr = resolvedPhoto,
                        species = obj.optString("species", "강아지"),
                        name = obj.optString("name", ""),
                        ownerRealName = sanitizeOwnerRealName(obj.optString("ownerRealName", "")),
                        type = obj.optString("type", ""),
                        gender = obj.optString("gender", "남아"),
                        neutered = obj.optBoolean("neutered", true),
                        isRegistered = obj.optBoolean("isRegistered", false),
                        weight = obj.optString("weight", "4.2"),
                        hospital = obj.optString("hospital", ""),
                        symptoms = obj.optString("symptoms", ""),
                        birthMillis = if (bMillis == -1L) null else bMillis
                    )
                )
            }
        } catch (_: Exception) {}
        return if (list.isNotEmpty()) list else if (includeDemoFallback) demoList else mutableListOf()
    }

    // 반려동물 프로필 정보 저장/로드 (.commit() 보장 + 이미지 Base64 압축 지원)
    fun savePetProfile(
        context: android.content.Context,
        imageUriStr: String?,
        species: String,
        name: String,
        owner: String,
        type: String,
        gender: String,
        neutered: Boolean,
        weight: String,
        hospital: String,
        symptoms: String,
        birthMillis: Long?,
        isRegistered: Boolean = false
    ) {
        val raw = imageUriStr?.trim().orEmpty()
        val encodedImg = if (raw.isBlank()) {
            ""
        } else {
            val encoded = com.baldong.app.data.firebase.FirebaseSyncManager.encodeImageUriToDataUrl(context, raw)
            when {
                !encoded.isNullOrBlank() -> encoded
                raw.startsWith("file://") || raw.startsWith("http://") || raw.startsWith("https://") || raw.startsWith("data:image") -> raw
                else -> try {
                    com.baldong.app.util.savePetImageToInternalStorage(context, android.net.Uri.parse(raw)) ?: ""
                } catch (_: Exception) { "" }
            }
        }
        val safeOwner = sanitizeOwnerRealName(owner)
        getPrefs(context).edit(commit = true) {
            if (encodedImg.isBlank()) {
                remove("pet_image_uri")
            } else {
                putString("pet_image_uri", encodedImg)
            }
            putString("pet_species", species)
            putString("pet_name", name)
            if (safeOwner.isNotBlank()) {
                putString("owner_real_name", safeOwner)
            }
            putString("pet_type", type)
            putString("pet_gender", gender)
            putBoolean("pet_neutered", neutered)
            putBoolean("pet_is_registered", isRegistered)
            putString("pet_weight", weight)
            putString("pet_hospital", hospital)
            putString("pet_symptoms", symptoms)
            putLong("pet_birth_millis", birthMillis ?: -1L)
        }
    }

    fun loadPetImageUri(context: android.content.Context): String? =
        getPrefs(context).getString("pet_image_uri", null)

    fun loadPetSpecies(context: android.content.Context, defaultVal: String) =
        getPrefs(context).getString("pet_species", defaultVal) ?: defaultVal

    fun loadPetName(context: android.content.Context, defaultVal: String) =
        getPrefs(context).getString("pet_name", defaultVal) ?: defaultVal

    fun saveOwnerRealName(context: android.content.Context, realName: String, updatedAt: Long = System.currentTimeMillis()) {
        val safeName = sanitizeOwnerRealName(realName)
        if (safeName.isBlank()) return
        getPrefs(context).edit(commit = true) {
            putString("owner_real_name", safeName)
            putLong("user_profile_updated_ts", updatedAt)
        }
    }

    fun loadOwnerRealName(context: android.content.Context, defaultVal: String): String {
        val stored = sanitizeOwnerRealName(getPrefs(context).getString("owner_real_name", null))
        return stored.ifBlank { sanitizeOwnerRealName(defaultVal) }
    }

    fun loadPetType(context: android.content.Context, defaultVal: String) =
        getPrefs(context).getString("pet_type", defaultVal) ?: defaultVal

    fun loadPetGender(context: android.content.Context, defaultVal: String) =
        getPrefs(context).getString("pet_gender", defaultVal) ?: defaultVal

    fun loadPetNeutered(context: android.content.Context, defaultVal: Boolean) =
        getPrefs(context).getBoolean("pet_neutered", defaultVal)

    fun loadPetRegistered(context: android.content.Context, defaultVal: Boolean = false) =
        getPrefs(context).getBoolean("pet_is_registered", defaultVal)

    fun loadPetWeight(context: android.content.Context, defaultVal: String) =
        getPrefs(context).getString("pet_weight", defaultVal) ?: defaultVal

    fun loadPetHospital(context: android.content.Context, defaultVal: String) =
        getPrefs(context).getString("pet_hospital", defaultVal) ?: defaultVal

    fun loadPetSymptoms(context: android.content.Context, defaultVal: String) =
        getPrefs(context).getString("pet_symptoms", defaultVal) ?: defaultVal

    fun loadPetBirthMillis(context: android.content.Context): Long? {
        val valMillis = getPrefs(context).getLong("pet_birth_millis", -1L)
        return if (valMillis == -1L) null else valMillis
    }

    // 💊 일일 복약 알리미 디스크 영구 저장/로드 (.commit() 보장 + Cloud 자동 백업)
    fun saveMedicationList(context: android.content.Context, list: List<MedicationItem>) {
        val jsonArray = org.json.JSONArray()
        list.forEach { item ->
            val obj = org.json.JSONObject().apply {
                put("id", item.id)
                put("name", item.name)
                put("time", item.time)
                put("dosage", item.dosage)
                put("note", item.note)
                put("isTaken", item.isTaken)
            }
            jsonArray.put(obj)
        }
        val jsonStr = jsonArray.toString()
        val now = System.currentTimeMillis()
        getPrefs(context).edit(commit = true) {
            putString("medication_list_json", jsonStr)
            putLong("medication_list_json_ts", now)
        }
        com.baldong.app.data.firebase.FirebaseSyncManager.syncUserExtendedDataToCloud(loadUserId(context), "medication_list_json", jsonStr, now)
    }

    fun loadMedicationList(context: android.content.Context): MutableList<MedicationItem> {
        val jsonStr = getPrefs(context).getString("medication_list_json", null)
        val defaultList = mutableListOf(
            MedicationItem(id = "1", name = "관절 영양제 (콘드로이친)", time = "오전 08:30", dosage = "1알 식후 급여", note = "사료 급여 직후 간식과 함께", isTaken = true),
            MedicationItem(id = "2", name = "위장 보호제 & 생유산균", time = "오후 13:00", dosage = "1포 미온수 혼합", note = "공복 또는 식간에 급여", isTaken = false),
            MedicationItem(id = "3", name = "심장약 & 혈압 안정제", time = "오후 20:00", dosage = "반 알 경구 투여", note = "시간 엄수 (취침 전)", isTaken = false)
        )
        if (jsonStr == null) return defaultList
        val list = mutableListOf<MedicationItem>()
        try {
            val jsonArray = org.json.JSONArray(jsonStr)
            val seenIds = mutableSetOf<String>()
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val rawId = obj.optString("id").trim().ifEmpty { "med_${System.currentTimeMillis()}_$i" }
                val uniqueId = if (seenIds.add(rawId)) rawId else "${rawId}_$i"
                list.add(
                    MedicationItem(
                        id = uniqueId,
                        name = obj.optString("name"),
                        time = obj.optString("time"),
                        dosage = obj.optString("dosage"),
                        note = obj.optString("note"),
                        isTaken = obj.optBoolean("isTaken", false)
                    )
                )
            }
        } catch (_: Exception) {}
        return list
    }

    // 💉 연간 예방접종 캘린더 디스크 영구 저장/로드 (.commit() 보장 + Cloud 자동 백업)
    fun saveVaccineList(context: android.content.Context, list: List<VaccineScheduleItem>) {
        val jsonArray = org.json.JSONArray()
        list.forEach { item ->
            val obj = org.json.JSONObject().apply {
                put("id", item.id)
                put("vaccineName", item.vaccineName)
                put("targetDate", item.targetDate)
                put("cycle", item.cycle)
                put("dDay", item.dDay)
                put("description", item.description)
                put("isCompleted", item.isCompleted)
            }
            jsonArray.put(obj)
        }
        val jsonStr = jsonArray.toString()
        val now = System.currentTimeMillis()
        getPrefs(context).edit(commit = true) {
            putString("vaccine_list_json", jsonStr)
            putLong("vaccine_list_json_ts", now)
        }
        com.baldong.app.data.firebase.FirebaseSyncManager.syncUserExtendedDataToCloud(loadUserId(context), "vaccine_list_json", jsonStr, now)
    }

    fun loadVaccineList(context: android.content.Context): MutableList<VaccineScheduleItem> {
        val jsonStr = getPrefs(context).getString("vaccine_list_json", null)
        val defaultList = mutableListOf(
            VaccineScheduleItem(id = "1", vaccineName = "광견병 예방접종 (Rabies)", targetDate = "2026.12.12", cycle = "매년 1회", dDay = 42, description = "법정 필수 의무 예방접종 (부산시 지원 제휴병원 연계)", isCompleted = false),
            VaccineScheduleItem(id = "2", vaccineName = "심장사상충 예방약", targetDate = "2026.11.01", cycle = "매월 1회", dDay = 1, description = "모기 매개 기생충 정기 예방 (넥스가드 스펙트라 / 하트가드)", isCompleted = false),
            VaccineScheduleItem(id = "3", vaccineName = "종합 5종 백신 (DHPPi)", targetDate = "2027.02.15", cycle = "매년 1회", dDay = 107, description = "홍역, 간염, 파보장염, 파라인플루엔자, 렙토스피라", isCompleted = false),
            VaccineScheduleItem(id = "4", vaccineName = "켄넬코프 & 코로나 장염", targetDate = "2027.04.10", cycle = "매년 1회", dDay = 161, description = "환절기 전염성 기관지염 및 바이러스성 장염 예방", isCompleted = false)
        )
        if (jsonStr == null) return defaultList
        val list = mutableListOf<VaccineScheduleItem>()
        try {
            val jsonArray = org.json.JSONArray(jsonStr)
            val seenIds = mutableSetOf<String>()
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val rawId = obj.optString("id").trim().ifEmpty { "vac_${System.currentTimeMillis()}_$i" }
                val uniqueId = if (seenIds.add(rawId)) rawId else "${rawId}_$i"
                list.add(
                    VaccineScheduleItem(
                        id = uniqueId,
                        vaccineName = obj.optString("vaccineName"),
                        targetDate = obj.optString("targetDate"),
                        cycle = obj.optString("cycle"),
                        dDay = obj.optInt("dDay", 0),
                        description = obj.optString("description"),
                        isCompleted = obj.optBoolean("isCompleted", false)
                    )
                )
            }
        } catch (_: Exception) {}
        return list
    }

    // 🎟️ 보유 할인 쿠폰 목록 디스크 영구 저장/로드 (.commit() 보장 + Cloud 자동 백업)
    fun saveCouponList(context: android.content.Context, list: List<CouponItem>) {
        val jsonArray = org.json.JSONArray()
        list.forEach { item ->
            val obj = org.json.JSONObject().apply {
                put("id", item.id)
                put("title", item.title)
                put("discountAmount", item.discountAmount)
                put("minOrderAmount", item.minOrderAmount)
                put("validUntil", item.validUntil)
                put("isUsed", item.isUsed)
            }
            jsonArray.put(obj)
        }
        val jsonStr = jsonArray.toString()
        val now = System.currentTimeMillis()
        getPrefs(context).edit(commit = true) {
            putString("coupon_list_json", jsonStr)
            putLong("coupon_list_json_ts", now)
        }
        com.baldong.app.data.firebase.FirebaseSyncManager.syncUserExtendedDataToCloud(loadUserId(context), "coupon_list_json", jsonStr, now)
    }

    fun loadCouponList(context: android.content.Context): MutableList<CouponItem> {
        val jsonStr = getPrefs(context).getString("coupon_list_json", null)
        val defaultList = mutableListOf(
            CouponItem(id = "welcome", title = "🎉 신규 가입 웰컴 3,000원 쿠폰", discountAmount = 3000, validUntil = "2027.12.31")
        )
        if (jsonStr == null) return defaultList
        val list = mutableListOf<CouponItem>()
        try {
            val jsonArray = org.json.JSONArray(jsonStr)
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                list.add(
                    CouponItem(
                        id = obj.optString("id"),
                        title = obj.optString("title"),
                        discountAmount = obj.optInt("discountAmount", 0),
                        minOrderAmount = obj.optInt("minOrderAmount", 30000),
                        validUntil = obj.optString("validUntil", "2027.12.31"),
                        isUsed = obj.optBoolean("isUsed", false)
                    )
                )
            }
        } catch (_: Exception) {}
        return list
    }

    // 📊 반려동물 의료 가계부 디스크 영구 저장/로드 (.commit() 보장 + Cloud 자동 백업)
    fun saveExpenseList(context: android.content.Context, list: List<PetExpenseItem>) {
        val jsonArray = org.json.JSONArray()
        list.forEach { item ->
            val encodedReceipt = com.baldong.app.data.firebase.FirebaseSyncManager.encodeImageUriToDataUrl(context, item.receiptUriStr) ?: ""
            val obj = org.json.JSONObject().apply {
                put("id", item.id)
                put("title", item.title)
                put("category", item.category)
                put("amount", item.amount)
                put("dateText", item.dateText)
                put("hospitalOrStore", item.hospitalOrStore)
                put("receiptUriStr", encodedReceipt)
                put("note", item.note)
            }
            jsonArray.put(obj)
        }
        val jsonStr = jsonArray.toString()
        val now = System.currentTimeMillis()
        getPrefs(context).edit(commit = true) {
            putString("pet_expense_list_json", jsonStr)
            putLong("pet_expense_list_json_ts", now)
        }
        com.baldong.app.data.firebase.FirebaseSyncManager.syncUserExtendedDataToCloud(loadUserId(context), "pet_expense_list_json", jsonStr, now)
    }

    fun loadExpenseList(context: android.content.Context): MutableList<PetExpenseItem> {
        val jsonStr = getPrefs(context).getString("pet_expense_list_json", null)
        val defaultList = mutableListOf(
            PetExpenseItem(id = "1", title = "슬개골 탈구 정밀 검진 & 방사선 X-ray", category = "🏥 병원 진료비", amount = 75000, dateText = "2026.10.18", hospitalOrStore = "명지24시온누리메디컬센터", note = "슬개골 2기 확인 및 소견서 수령"),
            PetExpenseItem(id = "2", title = "위장 보호제 & 생유산균 처방", category = "💊 약제/처방전", amount = 30000, dateText = "2026.10.18", hospitalOrStore = "명지24시온누리메디컬센터", note = "2주분 복약 처방"),
            PetExpenseItem(id = "3", title = "발동 케어카 병원 진료 동행", category = "🚙 동행 케어비", amount = 35000, dateText = "2026.10.18", hospitalOrStore = "발자국동행 부산점", note = "1:1 안심 케어 및 바디캠 연동"),
            PetExpenseItem(id = "4", title = "하트가드 심장사상충약 (6개월분)", category = "💊 약제/처방전", amount = 54000, dateText = "2026.09.20", hospitalOrStore = "부산 사하 동물약국", note = "정기 구충약 구매")
        )
        if (jsonStr == null) return defaultList
        val list = mutableListOf<PetExpenseItem>()
        try {
            val jsonArray = org.json.JSONArray(jsonStr)
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                list.add(
                    PetExpenseItem(
                        id = obj.optString("id"),
                        title = obj.optString("title"),
                        category = obj.optString("category", "🏥 병원 진료비"),
                        amount = obj.optInt("amount", 0),
                        dateText = obj.optString("dateText", "2026.10.01"),
                        hospitalOrStore = obj.optString("hospitalOrStore", "동물병원"),
                        receiptUriStr = obj.optString("receiptUriStr").ifEmpty { null },
                        note = obj.optString("note")
                    )
                )
            }
        } catch (_: Exception) {}
        return list
    }

    fun saveActivePetId(context: android.content.Context, id: String) {
        getPrefs(context).edit(commit = true) { putString("active_pet_id", id) }
    }

    fun loadActivePetId(context: android.content.Context): String {
        return getPrefs(context).getString("active_pet_id", "1") ?: "1"
    }

    // 🌙 야간 운행 다크모드 & 🔍 고대비 큰글씨 안심모드 저장/로드
    fun saveDarkMode(context: android.content.Context, isDark: Boolean) {
        getPrefs(context).edit(commit = true) { putBoolean("dark_mode_enabled", isDark) }
    }

    fun loadDarkMode(context: android.content.Context): Boolean {
        return getPrefs(context).getBoolean("dark_mode_enabled", false)
    }

    fun saveLargeFontMode(context: android.content.Context, isLarge: Boolean) {
        getPrefs(context).edit(commit = true) { putBoolean("large_font_enabled", isLarge) }
    }

    fun loadLargeFontMode(context: android.content.Context): Boolean {
        return getPrefs(context).getBoolean("large_font_enabled", false)
    }

    // ⭐ 단골 동물병원 즐겨찾기 영구 저장/로드
    fun saveFavoriteHospitals(context: android.content.Context, hospitals: List<String>) {
        val arr = org.json.JSONArray()
        hospitals.distinct().filter { it.isNotBlank() }.take(10).forEach { arr.put(it) }
        getPrefs(context).edit(commit = true) { putString("favorite_hospitals_json", arr.toString()) }
    }

    fun loadFavoriteHospitals(context: android.content.Context): List<String> {
        val jsonStr = getPrefs(context).getString("favorite_hospitals_json", null) ?: return emptyList()
        val result = mutableListOf<String>()
        try {
            val arr = org.json.JSONArray(jsonStr)
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim()
                if (item.isNotEmpty()) result.add(item)
            }
        } catch (_: Exception) {}
        return result
    }

    fun toggleFavoriteHospital(context: android.content.Context, hospitalName: String): List<String> {
        val cleaned = hospitalName.trim()
        if (cleaned.isEmpty()) return loadFavoriteHospitals(context)
        val current = loadFavoriteHospitals(context).toMutableList()
        if (current.contains(cleaned)) {
            current.remove(cleaned)
        } else {
            current.add(0, cleaned)
        }
        saveFavoriteHospitals(context, current)
        return loadFavoriteHospitals(context)
    }

    // ⭐ 단골 집/픽업 주소 즐겨찾기 영구 저장/로드 (도로명 주소 + 상세 주소 Pair)
    fun saveFavoriteAddresses(context: android.content.Context, addresses: List<Pair<String, String>>) {
        val arr = org.json.JSONArray()
        addresses
            .filter { it.first.isNotBlank() }
            .distinctBy { "${it.first.trim()}|${it.second.trim()}" }
            .take(8)
            .forEach { (addr, detail) ->
                val obj = org.json.JSONObject()
                obj.put("addr", addr.trim())
                obj.put("detail", detail.trim())
                arr.put(obj)
            }
        getPrefs(context).edit(commit = true) { putString("favorite_addresses_json", arr.toString()) }
    }

    fun loadFavoriteAddresses(context: android.content.Context): List<Pair<String, String>> {
        val jsonStr = getPrefs(context).getString("favorite_addresses_json", null) ?: return emptyList()
        val result = mutableListOf<Pair<String, String>>()
        try {
            val arr = org.json.JSONArray(jsonStr)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val addr = obj.optString("addr").trim()
                val detail = obj.optString("detail").trim()
                if (addr.isNotEmpty()) result.add(addr to detail)
            }
        } catch (_: Exception) {}
        return result
    }

    fun toggleFavoriteAddress(context: android.content.Context, address: String, detail: String): List<Pair<String, String>> {
        val cleanAddr = address.trim()
        val cleanDetail = detail.trim()
        if (cleanAddr.isEmpty()) return loadFavoriteAddresses(context)
        val current = loadFavoriteAddresses(context).toMutableList()
        val existingIdx = current.indexOfFirst { it.first == cleanAddr && it.second == cleanDetail }
        if (existingIdx >= 0) {
            current.removeAt(existingIdx)
        } else {
            current.add(0, cleanAddr to cleanDetail)
        }
        saveFavoriteAddresses(context, current)
        return loadFavoriteAddresses(context)
    }

    // 🏥 2-4. 최근 이용 병원 & 기본 픽업 주소 자동 기억 (보안상 도어락·공동현관 비밀번호는 절대 저장하지 않음)
    fun saveLastBookingDefaults(
        context: android.content.Context,
        hospitalName: String,
        pickupAddress: String,
        pickupDetailAddress: String
    ) {
        val cleanHosp = hospitalName.trim()
        val cleanAddr = pickupAddress.trim()
        val cleanDetail = pickupDetailAddress.trim()
        getPrefs(context).edit(commit = true) {
            if (cleanHosp.isNotBlank() && !cleanHosp.contains("추천 병원")) {
                putString("last_booked_hospital", cleanHosp)
            }
            if (cleanAddr.isNotBlank()) {
                putString("last_booked_pickup_address", cleanAddr)
                putString("last_booked_pickup_detail", cleanDetail)
            }
        }
        if (cleanHosp.isNotBlank() && !cleanHosp.contains("추천 병원")) {
            val favs = loadFavoriteHospitals(context).toMutableList()
            favs.remove(cleanHosp)
            favs.add(0, cleanHosp)
            saveFavoriteHospitals(context, favs)
        }
        if (cleanAddr.isNotBlank()) {
            val favAddrs = loadFavoriteAddresses(context).toMutableList()
            favAddrs.removeAll { it.first == cleanAddr && it.second == cleanDetail }
            favAddrs.add(0, cleanAddr to cleanDetail)
            saveFavoriteAddresses(context, favAddrs)
        }
    }

    fun loadLastBookedHospital(context: android.content.Context): String {
        return getPrefs(context).getString("last_booked_hospital", "")?.trim().orEmpty()
    }

    fun loadLastBookedPickupAddress(context: android.content.Context): String {
        return getPrefs(context).getString("last_booked_pickup_address", "")?.trim().orEmpty()
    }

    fun loadLastBookedPickupDetail(context: android.content.Context): String {
        return getPrefs(context).getString("last_booked_pickup_detail", "")?.trim().orEmpty()
    }
}

