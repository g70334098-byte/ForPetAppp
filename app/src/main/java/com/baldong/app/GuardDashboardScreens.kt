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

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.content.edit
import androidx.core.net.toUri
import com.baldong.app.data.firebase.FirebaseSyncManager
import com.baldong.app.data.model.BookingItem
import com.baldong.app.data.model.ChatMessage
import com.baldong.app.service.GuardGpsForegroundService
import com.baldong.app.util.AuthSecurityHelper
import com.baldong.app.util.ReportShareHelper
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// =========================================================================
// 🛠️ 가드 워크스페이스 공용 정산/필터/길안내/카메라/알림/스케줄 헬퍼
// =========================================================================

/** 금액 문자열에서 첫 번째 '원' 단위 금액만 안전 파싱 (포인트 문구 합산 폭증 방지) */
internal fun parseGuardOrderWonAmount(priceText: String): Int {
    val match = Regex("""([\d,]+)\s*원""").find(priceText)
    val parsed = match?.groupValues?.getOrNull(1)?.replace(",", "")?.toIntOrNull()
    if (parsed != null && parsed > 0) return parsed
    return priceText.replace("[^0-9]".toRegex(), "").take(7).toIntOrNull()?.takeIf { it > 0 } ?: 33000
}

/** 가드 본인의 정산 대상 유효 콜만 필터링 (환불/취소/거절/타 가드 배정/미완료/기정산 제외 옵션 지원) */
internal fun filterEligibleGuardOrders(
    orders: List<BookingItem>,
    guardName: String,
    completedOnly: Boolean = true,
    unsettledOnly: Boolean = false
): List<BookingItem> {
    val cleanGuard = guardName.replace("가드", "").trim()
    return orders.filter { order ->
        val isRefundOrCancel = order.dispatchStatus.equals("CANCELLED", ignoreCase = true) ||
            order.status.contains("환불") || order.status.contains("취소")
        val isRejected = order.dispatchStatus == "배차 거절" || order.status.contains("거절")
        val isFinished = order.isCompleted || order.status.contains("귀가 완료") || order.status.contains("정산 완료")
        val assigned = order.assignedGuardName.trim()
        val isMineOrAccepted = when {
            assigned.isBlank() -> order.dispatchStatus == "배차 수락" || isFinished
            cleanGuard.isBlank() -> true
            else -> assigned.contains(cleanGuard) || cleanGuard.contains(assigned.replace("가드", "").trim())
        }
        val passesCompletion = !completedOnly || isFinished
        val passesUnsettled = !unsettledOnly || !order.isSettled
        !isRefundOrCancel && !isRejected && isMineOrAccepted && passesCompletion && passesUnsettled
    }
}

/** 예약 시간 문자열(`order.time`)을 정렬/오늘/주간/월간 필터용 Epoch Millis로 안전 파싱 */
internal fun parseOrderDateTimeMillis(order: BookingItem): Long {
    val raw = order.time.trim()
    val nowCal = Calendar.getInstance()
    val year = nowCal.get(Calendar.YEAR)

    // 1) "YYYY-MM-DD HH:mm" 또는 "YYYY.MM.DD HH:mm" 또는 "YYYY/MM/DD HH:mm"
    Regex("""(\d{4})[-./](\d{1,2})[-./](\d{1,2})(?:\D+(\d{1,2}):(\d{2}))?""").find(raw)?.let { m ->
        val y = m.groupValues[1].toIntOrNull() ?: year
        val mo = (m.groupValues[2].toIntOrNull() ?: 1) - 1
        val d = m.groupValues[3].toIntOrNull() ?: 1
        val h = m.groupValues[4].toIntOrNull() ?: 9
        val mi = m.groupValues[5].toIntOrNull() ?: 0
        return Calendar.getInstance().apply {
            set(y, mo, d, h, mi, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    // 2) "MM/DD HH:mm" 또는 "MM월 DD일 HH:mm"
    Regex("""(\d{1,2})\s*[/월.-]\s*(\d{1,2})일?(?:\D+(\d{1,2}):(\d{2}))?""").find(raw)?.let { m ->
        val mo = (m.groupValues[1].toIntOrNull() ?: 1) - 1
        val d = m.groupValues[2].toIntOrNull() ?: 1
        val h = m.groupValues[3].toIntOrNull() ?: 9
        val mi = m.groupValues[4].toIntOrNull() ?: 0
        return Calendar.getInstance().apply {
            set(year, mo, d, h, mi, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    // 3) "오늘 14:30" / "내일 10:00"
    Regex("""(오늘|내일)\D*(\d{1,2}):(\d{2})""").find(raw)?.let { m ->
        val offset = if (m.groupValues[1] == "내일") 1 else 0
        val h = m.groupValues[2].toIntOrNull() ?: 9
        val mi = m.groupValues[3].toIntOrNull() ?: 0
        return Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, offset)
            set(Calendar.HOUR_OF_DAY, h)
            set(Calendar.MINUTE, mi)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    // 4) 오더 ID 앞 14자리(yyyyMMddHHmmss) 또는 createdAt 폴백
    Regex("""^(\d{4})(\d{2})(\d{2})(\d{2})(\d{2})(\d{2})""").find(order.id)?.let { m ->
        return Calendar.getInstance().apply {
            set(
                m.groupValues[1].toIntOrNull() ?: year,
                (m.groupValues[2].toIntOrNull() ?: 1) - 1,
                m.groupValues[3].toIntOrNull() ?: 1,
                m.groupValues[4].toIntOrNull() ?: 0,
                m.groupValues[5].toIntOrNull() ?: 0,
                m.groupValues[6].toIntOrNull() ?: 0
            )
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    return if (order.createdAt > 0L) order.createdAt else System.currentTimeMillis()
}

internal fun isOrderToday(order: BookingItem): Boolean {
    if (order.time.contains("오늘")) return true
    val ts = parseOrderDateTimeMillis(order)
    val orderCal = Calendar.getInstance().apply { timeInMillis = ts }
    val todayCal = Calendar.getInstance()
    return orderCal.get(Calendar.YEAR) == todayCal.get(Calendar.YEAR) &&
        orderCal.get(Calendar.DAY_OF_YEAR) == todayCal.get(Calendar.DAY_OF_YEAR)
}

internal fun isOrderWithinDays(order: BookingItem, days: Int): Boolean {
    val ts = parseOrderDateTimeMillis(order)
    val cutoff = System.currentTimeMillis() - days.toLong() * 24L * 60L * 60L * 1000L
    return ts >= cutoff
}

internal fun isOrderThisMonth(order: BookingItem): Boolean {
    val ts = parseOrderDateTimeMillis(order)
    val orderCal = Calendar.getInstance().apply { timeInMillis = ts }
    val nowCal = Calendar.getInstance()
    return orderCal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR) &&
        orderCal.get(Calendar.MONTH) == nowCal.get(Calendar.MONTH)
}

/** 현재 오더의 1~6단계 번호 판별 (0 = 배차 확정 직후, 1..6 = 진행 단계) */
internal fun extractCurrentStepNumber(order: BookingItem): Int {
    val s = order.status
    return when {
        order.isCompleted || s.contains("6.") || s.contains("안전 귀가 완료") || s.contains("정산 완료") -> 6
        s.contains("5.") || s.contains("귀가 이송") -> 5
        s.contains("4.") || s.contains("진료 완료") || s.contains("리포트 전송") -> 4
        s.contains("3.") || s.contains("병원 도착") -> 3
        s.contains("2.") || s.contains("안심 픽업") || s.contains("자택 도착") -> 2
        s.contains("1.") || s.contains("픽업 출동") -> 1
        else -> 0
    }
}

internal val GUARD_WORKFLOW_STEPS = listOf(
    1 to "1. 픽업 출동 (운행 시작) 🚗",
    2 to "2. 자택 도착 및 아이 안심 픽업 완료 🐶",
    3 to "3. 병원 도착 및 진료 동행 접수 🏥",
    4 to "4. 진료 완료 & 영수증/처방전 등록 🧾",
    5 to "5. 귀가 이송 출발 🏠",
    6 to "6. 안전 귀가 완료 (비번 자동 파기) 🎉"
)

/** 🔔 신규 배차 도착 / 대기시간 임박 시 알림음 + 짧은 진동 피드백 */
internal fun playGuardAlertFeedback(context: Context, strong: Boolean = true) {
    try {
        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        RingtoneManager.getRingtone(context, soundUri)?.play()
    } catch (_: Exception) {}
    try {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (vibrator?.hasVibrator() == true) {
            val pattern = if (strong) longArrayOf(0, 220, 120, 260) else longArrayOf(0, 150)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(pattern, -1)
            }
        }
    } catch (_: Exception) {}
}

internal fun extractOwnerPhoneNumber(text: String): String? {
    val regex = Regex("""0\d{1,2}[- ]?\d{3,4}[- ]?\d{4}""")
    return regex.find(text)?.value?.replace("-", "")?.replace(" ", "")
}

/** 실제 예약 오더에서 보호자 전화번호를 안전하게 추출 (ownerPhone 최우선 -> ownerName -> symptomNote 순) */
internal fun resolveOrderOwnerPhone(order: BookingItem): String {
    val direct = order.ownerPhone.replace("[^0-9+]".toRegex(), "")
    if (direct.length >= 9) return direct
    return extractOwnerPhoneNumber(order.ownerName)
        ?: extractOwnerPhoneNumber(order.symptomNote)
        ?: ""
}

internal fun dialPhoneSafely(context: Context, phone: String) {
    val digits = phone.replace("[^0-9+]".toRegex(), "")
    if (digits.isBlank()) {
        Toast.makeText(context, "연결할 전화번호가 없습니다.", Toast.LENGTH_SHORT).show()
        return
    }
    try {
        context.startActivity(Intent(Intent.ACTION_DIAL, "tel:$digits".toUri()))
    } catch (_: Exception) {
        Toast.makeText(context, "전화 앱을 열 수 없습니다.", Toast.LENGTH_SHORT).show()
    }
}

/** 내비게이션 앱(티맵/카카오맵/네이버지도) 검색 인식률 향상을 위해 선행 우편번호 `[12345]` 및 라벨 제거 */
internal fun sanitizeNavAddress(raw: String): String {
    return raw
        .trim()
        .replace(Regex("^📍\\s*주소:?\\s*"), "")
        .replace(Regex("^\\[\\d{5}]\\s*"), "")
        .replace(Regex("\\s{2,}"), " ")
        .trim()
}

internal fun launchExternalNavApp(context: Context, provider: String, destination: String) {
    val query = sanitizeNavAddress(destination)
    if (query.isBlank()) {
        Toast.makeText(context, "목적지 주소가 비어 있습니다.", Toast.LENGTH_SHORT).show()
        return
    }
    val encoded = Uri.encode(query)
    val uriCandidates = when (provider) {
        "tmap" -> listOf(
            "tmap://search?name=$encoded",
            "https://map.naver.com/p/search/$encoded"
        )
        "kakao" -> listOf(
            "kakaomap://search?q=$encoded",
            "https://map.kakao.com/link/search/$encoded"
        )
        "naver" -> listOf(
            "nmap://search?query=$encoded&appname=com.baldong.app",
            "https://map.naver.com/p/search/$encoded"
        )
        else -> listOf("https://map.naver.com/p/search/$encoded")
    }
    for (u in uriCandidates) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, u.toUri()).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            return
        } catch (_: Exception) {}
    }
    Toast.makeText(context, "설치된 내비게이션 또는 브라우저를 열 수 없습니다.", Toast.LENGTH_SHORT).show()
}

internal fun createGuardCameraImageUri(context: Context, prefix: String): Uri? {
    return try {
        val dir = File(context.cacheDir, "camera").apply { if (!exists()) mkdirs() }
        val file = File(dir, "${prefix}_${System.currentTimeMillis()}.jpg")
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    } catch (_: Exception) {
        null
    }
}

internal fun loadGuardPreviewBitmap(context: Context, uri: Uri?): Bitmap? {
    if (uri == null) return null
    return com.baldong.app.data.firebase.FirebaseSyncManager.decodeSafeOrientedBitmap(
        context = context,
        uri = uri,
        maxDim = 640
    )
}

@Suppress("MissingPermission")
private fun readBestLastLocation(context: Context): Location? {
    val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    if (!hasFine && !hasCoarse) return null
    return try {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val gps = if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) else null
        val net = if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) else null
        when {
            gps != null && net != null -> if (gps.time >= net.time) gps else net
            gps != null -> gps
            else -> net
        }
    } catch (_: Exception) {
        null
    }
}

private fun startOrStopGuardGpsService(context: Context, start: Boolean) {
    val intent = Intent(context, GuardGpsForegroundService::class.java)
    try {
        if (start) {
            context.getSharedPreferences("BaljagukAppDiskPrefs", Context.MODE_PRIVATE).edit {
                putBoolean("is_guard_authorized_device", true)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                context.startService(intent)
            }
        } else {
            context.stopService(intent)
        }
    } catch (_: Exception) {}
}

// =========================================================================
// 👤 1. 가드 전용 마이페이지 & 주간 정산 신청 대시보드 (중복 방지 + 기간 필터 + 관리자 장부 연동)
// =========================================================================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuardMyPageTabScreen(
    guardName: String,
    carPlate: String,
    driverOrders: List<BookingItem>,
    guardDocId: String = "",
    adminNetOverride: Int? = null,
    cloudBankAccount: String = "",
    onOrdersSettledLocally: (List<String>, String) -> Unit = { _, _ -> },
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val pref = remember { context.getSharedPreferences("BaljagukAppDiskPrefs", Context.MODE_PRIVATE) }
    val bankAccountPrefKey = "guard_bank_account_${guardName.trim()}"
    var bankAccountInput by remember(guardName, cloudBankAccount) {
        val savedAccount = pref.getString(bankAccountPrefKey, null)?.takeIf { it.isNotBlank() }
            ?: cloudBankAccount.takeIf { it.isNotBlank() }
            ?: ""
        mutableStateOf(savedAccount)
    }

    // 📅 정산 내역 기간 필터 (0=미정산 완료, 1=이번 주, 2=이번 달, 3=전체 완료)
    var settlementPeriodFilter by remember { mutableIntStateOf(0) }

    val allCompletedOrders = remember(driverOrders, guardName) {
        filterEligibleGuardOrders(driverOrders, guardName, completedOnly = true, unsettledOnly = false)
            .sortedByDescending { parseOrderDateTimeMillis(it) }
    }
    val claimableOrders = remember(allCompletedOrders) {
        allCompletedOrders.filter { !it.isSettled }
    }
    val inProgressOrders = remember(driverOrders, guardName) {
        filterEligibleGuardOrders(driverOrders, guardName, completedOnly = false, unsettledOnly = true)
            .filter { !(it.isCompleted || it.status.contains("귀가 완료") || it.status.contains("정산 완료")) }
    }

    val filteredHistoryOrders = remember(allCompletedOrders, settlementPeriodFilter) {
        when (settlementPeriodFilter) {
            0 -> allCompletedOrders.filter { !it.isSettled }
            1 -> allCompletedOrders.filter { isOrderWithinDays(it, 7) }
            2 -> allCompletedOrders.filter { isOrderThisMonth(it) }
            else -> allCompletedOrders
        }
    }

    val claimableGross = remember(claimableOrders) {
        claimableOrders.sumOf { parseGuardOrderWonAmount(it.estimatedPrice) }
    }
    val claimableNet = (claimableGross * 0.85).toInt()
    val claimableFee = claimableGross - claimableNet
    val filteredNetSum = remember(filteredHistoryOrders) {
        (filteredHistoryOrders.sumOf { parseGuardOrderWonAmount(it.estimatedPrice) } * 0.85).toInt()
    }
    val inProgressNetEst = remember(inProgressOrders) {
        (inProgressOrders.sumOf { parseGuardOrderWonAmount(it.estimatedPrice) } * 0.85).toInt()
    }

    val wonFmt = remember { NumberFormat.getNumberInstance(Locale.KOREA) }
    var isSubmittingSettlement by remember { mutableStateOf(false) }
    val settlementHistory = remember { mutableStateListOf<FirebaseSyncManager.GuardSettlementRequest>() }

    DisposableEffect(guardName) {
        val listener = FirebaseSyncManager.listenToGuardSettlementRequests(guardName) { list ->
            settlementHistory.clear()
            settlementHistory.addAll(list)
        }
        onDispose { listener?.remove() }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. 실제 로그인 가드 프로필 카드 (Cloud guard_accounts 실시간 연동)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(shape = CircleShape, color = Color(0xFF0284C7)) {
                                Text("👨‍✈️", fontSize = 24.sp, modifier = Modifier.padding(10.dp))
                            }
                            Column {
                                Text(guardName, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color.White)
                                Text(carPlate, fontSize = 11.5.sp, color = Color(0xFF38BDF8))
                                if (guardDocId.isNotBlank()) {
                                    Text("☁️ 관리자 DB 연동 계정 ($guardDocId)", fontSize = 10.sp, color = Color(0xFF94A3B8))
                                }
                            }
                        }
                        Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFF166534)) {
                            Text(
                                "✅ 완료 ${allCompletedOrders.size}건",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        // 2. 정산 가능 수입 상자 (완료·미정산 건만 집계하여 중복 신청 원천 방지)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFDCFCE7)),
                border = BorderStroke(1.5.dp, Color(0xFF86EFAC)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("💵", fontSize = 18.sp)
                            Text("정산 가능 실수령액 (완료·미정산 85%)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF166534))
                        }
                        Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFF166534)) {
                            Text("미정산 ${claimableOrders.size}건", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                    }

                    Text(
                        text = "${wonFmt.format(claimableNet)}원",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 28.sp,
                        color = Color(0xFF15803D)
                    )

                    HorizontalDivider(color = Color(0xFFBBF7D0))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("완료·미정산 결제액 (100%):", fontSize = 12.sp, color = Color(0xFF334155))
                        Text("${wonFmt.format(claimableGross)}원", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("회사 수수료 (15% 차감):", fontSize = 12.sp, color = Color(0xFFDC2626))
                        Text("-${wonFmt.format(claimableFee)}원", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626))
                    }
                    if (inProgressOrders.isNotEmpty()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("⏳ 진행 중 예정 수입 (${inProgressOrders.size}건):", fontSize = 11.5.sp, color = Color(0xFF0369A1))
                            Text("+${wonFmt.format(inProgressNetEst)}원 (완료 후 정산)", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF0369A1))
                        }
                    }
                    if (adminNetOverride != null && adminNetOverride > 0) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("☁️ 관리자 장부 반영 적립금:", fontSize = 11.5.sp, color = Color(0xFF4338CA))
                            Text("${wonFmt.format(adminNetOverride)}원", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF4338CA))
                        }
                    }

                    Button(
                        enabled = !isSubmittingSettlement && claimableNet > 0,
                        onClick = {
                            val trimmedAcc = bankAccountInput.trim()
                            if (trimmedAcc.isBlank()) {
                                Toast.makeText(context, "먼저 아래에서 입금 계좌번호를 입력·저장해 주세요.", Toast.LENGTH_LONG).show()
                                return@Button
                            }
                            if (claimableOrders.isEmpty() || claimableNet <= 0) {
                                Toast.makeText(context, "정산 신청할 완료·미정산 운행 건이 없습니다.", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            val targetIds = claimableOrders.map { it.id }
                            isSubmittingSettlement = true
                            FirebaseSyncManager.submitGuardSettlementRequest(
                                guardName = guardName,
                                carPlate = carPlate,
                                bankAccount = trimmedAcc,
                                grossAmount = claimableGross,
                                netAmount = claimableNet,
                                orderCount = claimableOrders.size,
                                orderIds = targetIds
                            ) { ok, msg ->
                                isSubmittingSettlement = false
                                if (ok) {
                                    onOrdersSettledLocally(targetIds, "settle_done")
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF166534))
                    ) {
                        Text(
                            when {
                                isSubmittingSettlement -> "⏳ 클라우드 정산 신청 접수 중..."
                                claimableNet <= 0 -> "정산 신청할 미정산 완료 콜 없음"
                                else -> "💸 미정산 ${claimableOrders.size}건 입금 신청 (${wonFmt.format(claimableNet)}원)"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }

        // 2-1. 실제 Firestore 주간 정산 신청 이력
        if (settlementHistory.isNotEmpty()) {
            item {
                Text("🧾 내 주간 정산 입금 신청 이력 (${settlementHistory.size}건)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
            }
            items(settlementHistory.take(5), key = { it.id }) { req ->
                val dateText = SimpleDateFormat("MM/dd HH:mm", Locale.KOREA).format(Date(req.requestedAt))
                val isPaid = req.status.contains("완료")
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, if (isPaid) Color(0xFF86EFAC) else Color(0xFFFDE68A))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("${wonFmt.format(req.netAmount)}원 (${req.orderCount}건)", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = Color(0xFF0F172A))
                            Text("🏦 ${req.bankAccount}", fontSize = 11.sp, color = Color(0xFF475569), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("🕒 신청: $dateText", fontSize = 10.5.sp, color = Color.Gray)
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isPaid) Color(0xFFDCFCE7) else Color(0xFFFEF3C7)
                        ) {
                            Text(
                                if (isPaid) "✅ ${req.status}" else "⏳ ${req.status}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isPaid) Color(0xFF15803D) else Color(0xFFB45309),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        // 3. 기간별 정산 내역 필터 & 리스트
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("📅 완료 운행 정산 내역 (${filteredHistoryOrders.size}건)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
                    Text("합계 ${wonFmt.format(filteredNetSum)}원", fontWeight = FontWeight.ExtraBold, fontSize = 12.5.sp, color = Color(0xFF15803D))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        0 to "미정산 (${claimableOrders.size})",
                        1 to "최근 7일",
                        2 to "이번 달",
                        3 to "전체 완료 (${allCompletedOrders.size})"
                    ).forEach { (idx, label) ->
                        FilterChip(
                            selected = settlementPeriodFilter == idx,
                            onClick = { settlementPeriodFilter = idx },
                            label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                        )
                    }
                }
            }
        }

        if (filteredHistoryOrders.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("해당 기간의 완료 운행 콜 내역이 없습니다.", fontSize = 13.sp, color = Color.Gray)
                }
            }
        } else {
            items(filteredHistoryOrders, key = { it.id }) { order ->
                val orderPrice = parseGuardOrderWonAmount(order.estimatedPrice)
                val guardEarn = (orderPrice * 0.85).toInt()
                val feeAmt = orderPrice - guardEarn

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, if (order.isSettled) Color(0xFFCBD5E1) else Color(0xFF86EFAC))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(order.serviceType, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = Color(0xFF0284C7), modifier = Modifier.weight(1f))
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = if (order.isSettled) Color(0xFFE2E8F0) else Color(0xFFDCFCE7)
                            ) {
                                Text(
                                    if (order.isSettled) "✓ 정산 신청됨" else "미정산 · 85%",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (order.isSettled) Color(0xFF475569) else Color(0xFF15803D),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text("🐾 ${order.petName} | 🏥 ${order.hospitalName}", fontSize = 12.sp, color = Color(0xFF1E293B), fontWeight = FontWeight.Medium)
                        Text("⏰ 운행 일시: ${order.time}", fontSize = 11.5.sp, color = Color.Gray)
                        HorizontalDivider(color = Color(0xFFF1F5F9))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("결제 ${wonFmt.format(orderPrice)}원 (수수료 -${wonFmt.format(feeAmt)}원)", fontSize = 11.sp, color = Color.Gray)
                            Text("+${wonFmt.format(guardEarn)}원", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = Color(0xFF15803D))
                        }
                    }
                }
            }
        }

        // 4. 정산 계좌 등록 및 로그아웃
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color(0xFFE2E8F0))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("🏦 정산 수입 입금 계좌 설정", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = Color(0xFF0F172A))
                    OutlinedTextField(
                        value = bankAccountInput,
                        onValueChange = { bankAccountInput = it },
                        label = { Text("입금 은행 및 계좌번호 (예금주)") },
                        placeholder = { Text("예: 신한 110-123-456789 (예금주: 홍길동)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Button(
                        onClick = {
                            val trimmedAccount = bankAccountInput.trim()
                            if (trimmedAccount.isBlank()) {
                                Toast.makeText(context, "입금 계좌번호를 입력해 주세요.", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            pref.edit { putString(bankAccountPrefKey, trimmedAccount) }
                            FirebaseSyncManager.saveGuardBankAccountToCloud(
                                guardName = guardName,
                                carPlate = carPlate,
                                bankAccount = trimmedAccount,
                                guardDocId = guardDocId
                            )
                            Toast.makeText(context, "💾 정산 계좌가 기기 및 클라우드에 안전하게 저장되었습니다!", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                    ) {
                        Text("💾 정산 계좌 저장 및 클라우드 동기화", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White)
                    }
                    OutlinedButton(
                        onClick = {
                            startOrStopGuardGpsService(context, false)
                            onLogout()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.Red)
                    ) {
                        Text("🚪 가드 워크스페이스 로그아웃", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

// =========================================================================
// 👨‍✈️ 2. 담당 가드 전용 메인 대시보드 화면
// =========================================================================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DriverMainDashboardScreen(
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val guardPrefs = remember { context.getSharedPreferences("BaljagukAppDiskPrefs", Context.MODE_PRIVATE) }
    val loggedGuardId = remember { guardPrefs.getString("logged_guard_id", null).orEmpty() }

    // ☁️ Cloud `guard_accounts` 실시간 구독 — 웹 관리자 이름·차량·적립금·계좌 수정 즉시 앱 반영
    var cloudGuardDirectoryVersion by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) {
        val reg = FirebaseSyncManager.listenToGuardAccounts {
            cloudGuardDirectoryVersion += 1
        }
        onDispose { reg?.remove() }
    }

    val activeGuardProfile = remember(cloudGuardDirectoryVersion, loggedGuardId) {
        val savedName = guardPrefs.getString("last_logged_guard_name", null)
            ?: guardPrefs.getString("logged_guard_name", null)
        AuthSecurityHelper.resolveGuardByIdOrName(loggedGuardId, savedName, null)
    }
    val activeGuardId = activeGuardProfile.id.ifBlank { loggedGuardId }
    val activeGuardName = activeGuardProfile.name
    val activeRawPlate = activeGuardProfile.plateNumber.ifBlank {
        guardPrefs.getString("logged_guard_plate", null).orEmpty().ifBlank { "발동 케어카" }
    }
    val activeCarPlate = AuthSecurityHelper.buildVehicleLabel(activeRawPlate, activeGuardProfile.vehicleLabel)

    // 최신 가드 프로필이 바뀌면 백그라운드 GPS 서비스도 최신 이름·차량을 쓰도록 prefs 동기화
    LaunchedEffect(activeGuardId, activeGuardName, activeRawPlate) {
        guardPrefs.edit {
            if (activeGuardId.isNotBlank()) putString("logged_guard_id", activeGuardId)
            putString("logged_guard_name", activeGuardName)
            putString("last_logged_guard_name", activeGuardName)
            putString("logged_guard_plate", activeRawPlate)
        }
    }

    // 🟢 출근/운행 가능 ON·OFF 상태 & 단일 소스 절전 GPS UI 상태
    var isOnDuty by remember {
        mutableStateOf(guardPrefs.getBoolean("guard_is_on_duty", true))
    }
    var liveLat by remember { mutableDoubleStateOf(guardPrefs.getString("guard_last_lat", null)?.toDoubleOrNull() ?: 35.0957) }
    var liveLng by remember { mutableDoubleStateOf(guardPrefs.getString("guard_last_lng", null)?.toDoubleOrNull() ?: 128.9182) }
    var liveAreaLabel by remember { mutableStateOf("GPS 위치 확인 중...") }
    var lastGpsSyncText by remember { mutableStateOf("대기 중") }

    // ☑️ 일일 차량 운행 전 안전/위생 체크리스트 상태 (오늘 날짜 기준 1회)
    val todayDateKey = remember { SimpleDateFormat("yyyy-MM-dd", Locale.KOREA).format(Date()) }
    var isVehicleCheckedToday by remember {
        mutableStateOf(guardPrefs.getBoolean("guard_vehicle_checked_$todayDateKey", false))
    }
    var showVehicleChecklistDialog by remember { mutableStateOf(false) }
    var showBodycamBroadcasterDialog by remember { mutableStateOf(false) }

    // 모달/다이얼로그 상태
    var showGuardEarningsDialog by remember { mutableStateOf(false) }
    var showSosDialog by remember { mutableStateOf(false) }
    var navChooserTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var selectedOrderForGpsMap by remember { mutableStateOf<BookingItem?>(null) }
    var selectedOrderForChat by remember { mutableStateOf<BookingItem?>(null) }
    var selectedOrderForReport by remember { mutableStateOf<BookingItem?>(null) }
    var selectedOrderForHandOff by remember { mutableStateOf<BookingItem?>(null) }
    var selectedOrderForPickupPhoto by remember { mutableStateOf<BookingItem?>(null) }
    var proxyCertOrder by remember { mutableStateOf<BookingItem?>(null) }
    var selectedOrderForQuickNotify by remember { mutableStateOf<BookingItem?>(null) }
    var selectedOrderForReject by remember { mutableStateOf<BookingItem?>(null) }
    var orderPendingStep6Confirm by remember { mutableStateOf<BookingItem?>(null) }
    var unlockedDoorlockId by remember { mutableStateOf<String?>(null) }
    var expandedStepsOrderId by remember { mutableStateOf<String?>(null) }
    var acceptingOrderId by remember { mutableStateOf<String?>(null) }

    // 🔔 신규 배차 도착 상단 긴급 배너 상태
    var newlyArrivedOrderBanner by remember { mutableStateOf<BookingItem?>(null) }
    val seenOrderIds = remember { mutableStateOf<Set<String>?>(null) }

    // 📋 오더 상태별 필터 탭 (0=수락 대기, 1=내 진행 중, 2=완료, 3=전체) — 초기 로드 시 진행중/대기 자동 포커스
    var selectedOrderFilter by remember { mutableIntStateOf(1) }
    var hasAutoFocusedTab by remember { mutableStateOf(false) }

    // 위치 권한 요청 런처 (출근 ON 시 권한 없으면 요청)
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted && isOnDuty) {
            startOrStopGuardGpsService(context, true)
            Toast.makeText(context, "📡 위치 권한 허용됨! 절전 실시간 GPS 관제를 시작합니다.", Toast.LENGTH_SHORT).show()
        } else if (!granted) {
            Toast.makeText(context, "위치 권한이 거부되어 실시간 GPS 전송이 제한됩니다.", Toast.LENGTH_LONG).show()
        }
    }

    // 🔔 가드 로그인 시 FCM 토큰 등록 (guardDocId 통일)
    LaunchedEffect(activeGuardName, activeGuardId) {
        try {
            com.google.firebase.messaging.FirebaseMessaging.getInstance().token
                .addOnSuccessListener { token ->
                    if (!token.isNullOrBlank()) {
                        FirebaseSyncManager.saveGuardFcmToken(activeGuardName, token, activeGuardId)
                    }
                }
        } catch (_: Exception) {}
    }

    // 📡 출근 ON/OFF 전환 시 1회 Firestore 상태 반영 + GuardGpsForegroundService 단일 제어
    // (중복 8초 Firestore 쓰기 루프 제거 -> UI는 서비스가 갱신한 prefs 좌표만 가볍게 읽고 80m 이상 이동 시에만 역지오코딩)
    LaunchedEffect(isOnDuty, activeGuardName, activeRawPlate, activeGuardId) {
        guardPrefs.edit { putBoolean("guard_is_on_duty", isOnDuty) }
        if (!isOnDuty) {
            startOrStopGuardGpsService(context, false)
            FirebaseSyncManager.updateGuardDutyStatus(
                guardName = activeGuardName,
                carPlate = activeRawPlate,
                isOnline = false,
                lat = liveLat,
                lng = liveLng,
                guardDocId = activeGuardId
            )
            lastGpsSyncText = "휴식 중 (송출 중단)"
            return@LaunchedEffect
        }

        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (hasFine || hasCoarse) {
            startOrStopGuardGpsService(context, true)
        } else {
            locationPermissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }

        // 출근 즉시 1회 상태 동기화
        val initLoc = readBestLastLocation(context)
        val initLat = initLoc?.latitude ?: guardPrefs.getString("guard_last_lat", null)?.toDoubleOrNull() ?: liveLat
        val initLng = initLoc?.longitude ?: guardPrefs.getString("guard_last_lng", null)?.toDoubleOrNull() ?: liveLng
        if (initLat > 1.0 && initLng > 1.0) {
            liveLat = initLat
            liveLng = initLng
            FirebaseSyncManager.updateGuardDutyStatus(
                guardName = activeGuardName,
                carPlate = activeRawPlate,
                isOnline = true,
                lat = initLat,
                lng = initLng,
                guardDocId = activeGuardId
            )
            lastGpsSyncText = SimpleDateFormat("HH:mm:ss", Locale.KOREA).format(Date())
        }

        var lastGeocodedLat = 0.0
        var lastGeocodedLng = 0.0
        while (isOnDuty) {
            val prefLat = guardPrefs.getString("guard_last_lat", null)?.toDoubleOrNull()
            val prefLng = guardPrefs.getString("guard_last_lng", null)?.toDoubleOrNull()
            val prefTime = guardPrefs.getLong("guard_last_gps_time", 0L)
            val fallbackLoc = if (prefLat == null || prefLng == null) readBestLastLocation(context) else null
            val targetLat = prefLat ?: fallbackLoc?.latitude ?: liveLat
            val targetLng = prefLng ?: fallbackLoc?.longitude ?: liveLng

            if (targetLat > 1.0 && targetLng > 1.0) {
                liveLat = targetLat
                liveLng = targetLng
                if (prefTime > 0L) {
                    lastGpsSyncText = SimpleDateFormat("HH:mm:ss", Locale.KOREA).format(Date(prefTime))
                }
                val distResults = FloatArray(1)
                if (lastGeocodedLat > 1.0 && lastGeocodedLng > 1.0) {
                    Location.distanceBetween(lastGeocodedLat, lastGeocodedLng, targetLat, targetLng, distResults)
                } else {
                    distResults[0] = Float.MAX_VALUE
                }
                if (distResults[0] >= 80f || liveAreaLabel.contains("확인 중")) {
                    lastGeocodedLat = targetLat
                    lastGeocodedLng = targetLng
                    val area = withContext(Dispatchers.IO) {
                        try {
                            val geocoder = Geocoder(context, Locale.KOREA)
                            @Suppress("DEPRECATION")
                            val addrs = geocoder.getFromLocation(targetLat, targetLng, 1)
                            val a = addrs?.firstOrNull()
                            val parts = listOfNotNull(
                                a?.adminArea?.replace("광역시", ""),
                                a?.subLocality ?: a?.locality,
                                a?.thoroughfare
                            ).distinct().filter { it.isNotBlank() }
                            if (parts.isNotEmpty()) parts.joinToString(" ")
                            else String.format(Locale.US, "%.5f, %.5f", targetLat, targetLng)
                        } catch (_: Exception) {
                            String.format(Locale.US, "%.5f, %.5f", targetLat, targetLng)
                        }
                    }
                    liveAreaLabel = area
                }
            }
            delay(6_000L)
        }
    }

    val driverOrders = remember {
        mutableStateListOf<BookingItem>().apply {
            val savedList = PersistentStorageManager.loadBookingList(context, "DRIVER_ALL")
            if (savedList.isNotEmpty()) {
                addAll(savedList)
            }
        }
    }

    val cleanMyGuard = remember(activeGuardName) { activeGuardName.replace("가드", "").trim() }
    val isCancelledOrder: (BookingItem) -> Boolean = { o ->
        o.dispatchStatus.equals("CANCELLED", ignoreCase = true) ||
            o.status.contains("환불") || o.status.contains("취소")
    }
    val isOrderAccepted: (BookingItem) -> Boolean = { o ->
        o.dispatchStatus == "배차 수락" || o.dispatchStatus.equals("ACCEPTED", ignoreCase = true)
    }
    val matchesMyGuardOrUnassigned: (BookingItem) -> Boolean = { o ->
        o.assignedGuardName.isBlank() ||
            o.assignedGuardName.contains(cleanMyGuard) ||
            cleanMyGuard.contains(o.assignedGuardName.replace("가드", "").trim())
    }

    var ordersSyncNonce by remember { mutableIntStateOf(0) }
    var isRefreshingOrders by remember { mutableStateOf(false) }

    fun applyCloudOrders(cloudOrders: List<BookingItem>) {
        val prevIds = seenOrderIds.value
        val currentIds = cloudOrders.map { it.id }.toSet()
        if (prevIds != null) {
            val brandNewPending = cloudOrders.firstOrNull { o ->
                o.id !in prevIds &&
                    !o.isCompleted &&
                    !isCancelledOrder(o) &&
                    !isOrderAccepted(o) &&
                    matchesMyGuardOrUnassigned(o)
            }
            if (brandNewPending != null) {
                newlyArrivedOrderBanner = brandNewPending
                playGuardAlertFeedback(context, strong = true)
                // 진행중/완료 필터에 머물러 있어 새 예약을 놓치는 현상 방지: 즉시 '수락 대기' 필터로 자동 전환
                if (selectedOrderFilter == 1 || selectedOrderFilter == 2) {
                    selectedOrderFilter = 0
                }
            }
        }
        seenOrderIds.value = currentIds

        driverOrders.clear()
        driverOrders.addAll(cloudOrders)
        PersistentStorageManager.saveBookingList(context, cloudOrders, "DRIVER_ALL")

        val hasActive = cloudOrders.any { !it.isCompleted && !isCancelledOrder(it) && isOrderAccepted(it) && matchesMyGuardOrUnassigned(it) }
        val hasPending = cloudOrders.any { !it.isCompleted && !isCancelledOrder(it) && !isOrderAccepted(it) && matchesMyGuardOrUnassigned(it) }
        if (!hasAutoFocusedTab) {
            selectedOrderFilter = when {
                hasPending -> 0
                hasActive -> 1
                else -> 3
            }
            hasAutoFocusedTab = true
        } else if (selectedOrderFilter == 1 && !hasActive && hasPending) {
            // 진행 중인 오더가 없고 대기 오더가 도착한 경우 자동으로 '수락 대기'로 포커스
            selectedOrderFilter = 0
        }
    }

    // ☁️ 실시간 Cloud Firestore 오더 동기화 리스너 + 신규 배차 도착 소리/진동 알림 감지
    // (Auth 세션 확보 + 에러 시 자동 재연결 + 포그라운드 복귀 시 즉시 재동기화)
    DisposableEffect(activeGuardName, ordersSyncNonce) {
        val listener = FirebaseSyncManager.listenToCloudOrders { cloudOrders ->
            isRefreshingOrders = false
            applyCloudOrders(cloudOrders)
        }
        onDispose { listener?.remove() }
    }

    // 🔄 백그라운드 복귀(ON_RESUME)마다 서버 최신 오더 강제 1회 조회 + 리스너 생존 보장
    val guardLifecycleOwner = context as? androidx.lifecycle.LifecycleOwner
    DisposableEffect(guardLifecycleOwner, activeGuardName) {
        if (guardLifecycleOwner == null) {
            onDispose {}
        } else {
            val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                    FirebaseSyncManager.fetchCloudOrdersOnce { freshOrders ->
                        applyCloudOrders(freshOrders)
                    }
                    ordersSyncNonce += 1
                }
            }
            guardLifecycleOwner.lifecycle.addObserver(observer)
            onDispose { guardLifecycleOwner.lifecycle.removeObserver(observer) }
        }
    }

    // 💬 진행 중·대기 오더별 보호자 안 읽은 채팅 뱃지 실시간 감시
    val unreadChatCounts = remember { mutableStateMapOf<String, Int>() }
    val chatReadRevision = remember { mutableIntStateOf(0) }
    val activeWatchOrderIds = remember(driverOrders.toList()) {
        driverOrders
            .filter { !it.isCompleted && !isCancelledOrder(it) }
            .map { it.id }
            .sorted()
    }
    DisposableEffect(activeWatchOrderIds, chatReadRevision.intValue) {
        val regs = mutableListOf<ListenerRegistration>()
        activeWatchOrderIds.forEach { orderId ->
            val reg = FirebaseSyncManager.listenToOrderGuardianChatTimestamps(orderId) { timestamps ->
                val lastRead = guardPrefs.getLong("guard_chat_last_read_$orderId", 0L)
                val unread = timestamps.count { it > lastRead }
                if (unread > 0) unreadChatCounts[orderId] = unread else unreadChatCounts.remove(orderId)
            }
            if (reg != null) regs.add(reg)
        }
        onDispose { regs.forEach { it.remove() } }
    }

    fun markOrderChatRead(orderId: String) {
        guardPrefs.edit { putLong("guard_chat_last_read_$orderId", System.currentTimeMillis()) }
        unreadChatCounts.remove(orderId)
        chatReadRevision.intValue += 1
    }

    // ⏱️ 3단계 병원 대기 타이머 1초 틱 (대기 중인 오더가 있을 때만 가동 + 만료 10분 전 1회 경고)
    val hasWaitingTimerActive = driverOrders.any { o ->
        !o.isCompleted && !isCancelledOrder(o) && extractCurrentStepNumber(o) == 3 && o.hospitalArrivedAt > 0L
    }
    var timerNowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val warnedWaitingOrderIds = remember { mutableStateListOf<String>() }
    LaunchedEffect(hasWaitingTimerActive) {
        while (hasWaitingTimerActive) {
            timerNowMillis = System.currentTimeMillis()
            driverOrders.forEach { o ->
                if (!o.isCompleted && extractCurrentStepNumber(o) == 3 && o.hospitalArrivedAt > 0L && o.id !in warnedWaitingOrderIds) {
                    val allowedMinutes = 30 + (o.waitingPackageHours * 60) + o.extraWaitingMinutes
                    val elapsedMinutes = ((timerNowMillis - o.hospitalArrivedAt) / 60_000L).toInt()
                    val remaining = allowedMinutes - elapsedMinutes
                    if (remaining in 1..10) {
                        warnedWaitingOrderIds.add(o.id)
                        playGuardAlertFeedback(context, strong = false)
                        Toast.makeText(context, "⚠️ [${o.petName}] 병원 대기시간 만료 ${remaining}분 전입니다!", Toast.LENGTH_LONG).show()
                    }
                }
            }
            delay(1_000L)
        }
    }

    var currentGuardTab by remember { mutableIntStateOf(0) }
    var lastGuardBackPressTime by remember { mutableLongStateOf(0L) }

    BackHandler(enabled = (currentGuardTab != 0)) {
        currentGuardTab = 0
    }

    // 🛡️ 현장 실수 로그아웃 방지: 뒤로가기 2번은 로그아웃이 아닌 앱 백그라운드 최소화 (GPS 관제 유지)
    BackHandler(enabled = (currentGuardTab == 0)) {
        val now = System.currentTimeMillis()
        if (now - lastGuardBackPressTime < 2000L) {
            (context as? Activity)?.moveTaskToBack(true)
        } else {
            lastGuardBackPressTime = now
            Toast.makeText(context, "한 번 더 누르면 앱을 백그라운드로 내립니다. (GPS 유지 · 로그아웃은 마이페이지)", Toast.LENGTH_SHORT).show()
        }
    }

    // 💰 정산 가능 금액 계산 (완료 + 미정산 건만 집계하여 중복 신청 방지)
    val myClaimableOrders = remember(driverOrders.toList(), activeGuardName) {
        filterEligibleGuardOrders(driverOrders, activeGuardName, completedOnly = true, unsettledOnly = true)
    }
    val myClaimableNet = remember(myClaimableOrders) {
        (myClaimableOrders.sumOf { parseGuardOrderWonAmount(it.estimatedPrice) } * 0.85).toInt()
    }
    val formattedMyNet = remember(myClaimableNet) {
        NumberFormat.getNumberInstance(Locale.KOREA).format(myClaimableNet)
    }

    // 오더 상태별 분류 & 예약시간순 정렬 (진행/대기는 임박순, 완료는 최신순)
    val pendingOrders = remember(driverOrders.toList(), activeGuardName) {
        driverOrders.filter { o ->
            !o.isCompleted &&
                !isCancelledOrder(o) &&
                !isOrderAccepted(o) &&
                matchesMyGuardOrUnassigned(o)
        }.sortedBy { parseOrderDateTimeMillis(it) }
    }
    val activeMyOrders = remember(driverOrders.toList(), activeGuardName) {
        driverOrders.filter { o ->
            !o.isCompleted &&
                !isCancelledOrder(o) &&
                isOrderAccepted(o) &&
                matchesMyGuardOrUnassigned(o)
        }.sortedBy { parseOrderDateTimeMillis(it) }
    }
    val completedOrders = remember(driverOrders.toList()) {
        driverOrders.filter { o ->
            !isCancelledOrder(o) &&
                (o.isCompleted || o.status.contains("귀가 완료") || o.status.contains("정산 완료"))
        }.sortedByDescending { parseOrderDateTimeMillis(it) }
    }
    val displayedOrders = when (selectedOrderFilter) {
        0 -> pendingOrders
        1 -> activeMyOrders
        2 -> completedOrders
        else -> (activeMyOrders + pendingOrders + driverOrders.filter { it !in activeMyOrders && it !in pendingOrders })
    }

    // 📅 오늘의 운행 스케줄 요약 계산
    val todayPlannedOrders = remember(activeMyOrders, pendingOrders) {
        (activeMyOrders + pendingOrders)
            .filter { isOrderToday(it) }
            .sortedBy { parseOrderDateTimeMillis(it) }
    }
    val nextUpcomingOrder = remember(activeMyOrders, pendingOrders) {
        (activeMyOrders + pendingOrders).minByOrNull { parseOrderDateTimeMillis(it) }
    }

    fun updateOrderInList(updated: BookingItem) {
        val realIdx = driverOrders.indexOfFirst { it.id == updated.id }
        if (realIdx != -1) {
            driverOrders[realIdx] = updated
            PersistentStorageManager.saveBookingList(context, driverOrders, "DRIVER_ALL")
        }
    }

    fun acceptOrderAtomically(order: BookingItem) {
        if (acceptingOrderId != null) return
        acceptingOrderId = order.id
        FirebaseSyncManager.respondToGuardDispatch(
            context = context,
            booking = order,
            accept = true,
            guardName = activeGuardName,
            carPlate = activeCarPlate,
            onResultWithMessage = { ok, msg ->
                acceptingOrderId = null
                if (ok) {
                    val updatedOrder = order.copy(
                        dispatchStatus = "배차 수락",
                        assignedGuardName = activeGuardName,
                        vehicleInfo = "$activeCarPlate ($activeGuardName)",
                        status = "배차 확정 ($activeGuardName 수락)",
                        dispatchRejectReason = ""
                    )
                    updateOrderInList(updatedOrder)
                    if (newlyArrivedOrderBanner?.id == order.id) newlyArrivedOrderBanner = null
                    selectedOrderFilter = 1
                }
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        )
    }

    fun triggerWorkflowStep(order: BookingItem, stepNum: Int, stepLabel: String) {
        when (stepNum) {
            2 -> selectedOrderForHandOff = order
            4 -> selectedOrderForReport = order
            6 -> orderPendingStep6Confirm = order
            3 -> {
                val arrivedAt = if (order.hospitalArrivedAt > 0L) order.hospitalArrivedAt else System.currentTimeMillis()
                val updatedOrder = order.copy(status = stepLabel, hospitalArrivedAt = arrivedAt)
                updateOrderInList(updatedOrder)
                FirebaseSyncManager.syncOrderToCloud(updatedOrder)
                sendSystemPushNotification(context, "🏥 [발자국동행] 동물병원 안전 도착", "[${order.petName}] ${order.hospitalName}에 도착하여 진료 접수 중입니다.")
                Toast.makeText(context, "🏥 병원 도착 처리 완료 · 대기시간 타이머가 시작되었습니다!", Toast.LENGTH_SHORT).show()
            }
            1 -> {
                val updatedOrder = order.copy(status = stepLabel)
                updateOrderInList(updatedOrder)
                FirebaseSyncManager.syncOrderToCloud(updatedOrder)
                sendSystemPushNotification(context, "🚗 [발자국동행] 픽업 출동 출발", "[${order.petName}] 아이를 만나러 발동 케어카가 출발했습니다.")
                Toast.makeText(context, "🚗 픽업 출동 알림 전송 완료", Toast.LENGTH_SHORT).show()
            }
            5 -> {
                val updatedOrder = order.copy(status = stepLabel)
                updateOrderInList(updatedOrder)
                FirebaseSyncManager.syncOrderToCloud(updatedOrder)
                sendSystemPushNotification(context, "🏠 [발자국동행] 귀가 이송 출발", "[${order.petName}] 진료를 마치고 안전하게 자택으로 귀가 중입니다.")
                Toast.makeText(context, "🏠 귀가 이송 출발 알림 전송 완료", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("👨‍✈️ 가드 워크스페이스", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                        Text("$activeGuardName · $activeRawPlate", fontSize = 11.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Medium)
                    }
                },
                actions = {
                    // 🚨 현장 응급 SOS 버튼
                    Surface(
                        modifier = Modifier
                            .clickable { showSosDialog = true }
                            .padding(end = 4.dp),
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFFDC2626)
                    ) {
                        Text(
                            "🚨 SOS",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    // 🔄 실시간 예약 즉시 새로고침 버튼
                    Surface(
                        modifier = Modifier
                            .clickable(enabled = !isRefreshingOrders) {
                                isRefreshingOrders = true
                                FirebaseSyncManager.fetchCloudOrdersOnce { freshOrders ->
                                    isRefreshingOrders = false
                                    applyCloudOrders(freshOrders)
                                    Toast.makeText(context, "🔄 최신 예약 목록을 동기화했습니다.", Toast.LENGTH_SHORT).show()
                                }
                                ordersSyncNonce += 1
                            }
                            .padding(end = 4.dp),
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFFE0F2FE),
                        border = BorderStroke(1.dp, Color(0xFF7DD3FC))
                    ) {
                        Text(
                            if (isRefreshingOrders) "⏳" else "🔄",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF0369A1),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                        )
                    }

                    // 💰 미정산 완료 실수령액 뱃지
                    Surface(
                        modifier = Modifier
                            .clickable { showGuardEarningsDialog = true }
                            .padding(end = 4.dp),
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFFDCFCE7),
                        border = BorderStroke(1.dp, Color(0xFF86EFAC))
                    ) {
                        Text(
                            "💰 ${formattedMyNet}원",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF15803D),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFFEFE5D5))
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = Color(0xFFEFE5D5),
                tonalElevation = 8.dp
            ) {
                NavigationBarItem(
                    selected = (currentGuardTab == 0),
                    onClick = { currentGuardTab = 0 },
                    icon = { Text("📋", fontSize = 18.sp) },
                    label = { Text("오더 관리", fontWeight = if (currentGuardTab == 0) FontWeight.Bold else FontWeight.Normal) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color(0xFF0284C7),
                        selectedTextColor = Color(0xFF0284C7),
                        indicatorColor = Color(0xFFE0F2FE)
                    )
                )
                NavigationBarItem(
                    selected = (currentGuardTab == 1),
                    onClick = { currentGuardTab = 1 },
                    icon = { Text("🗺️", fontSize = 18.sp) },
                    label = { Text("관제 지도", fontWeight = if (currentGuardTab == 1) FontWeight.Bold else FontWeight.Normal) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color(0xFF0284C7),
                        selectedTextColor = Color(0xFF0284C7),
                        indicatorColor = Color(0xFFE0F2FE)
                    )
                )
                NavigationBarItem(
                    selected = (currentGuardTab == 2),
                    onClick = { currentGuardTab = 2 },
                    icon = { Text("👤", fontSize = 18.sp) },
                    label = { Text("마이페이지", fontWeight = if (currentGuardTab == 2) FontWeight.Bold else FontWeight.Normal) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color(0xFF0284C7),
                        selectedTextColor = Color(0xFF0284C7),
                        indicatorColor = Color(0xFFE0F2FE)
                    )
                )
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(Color(0xFFEFE5D5))
        ) {
            // 🚨 0. 신규 배차 도착 상단 긴급 알림 배너 (어느 탭에 있든 1초 만에 즉시 표시)
            AnimatedVisibility(visible = newlyArrivedOrderBanner != null) {
                newlyArrivedOrderBanner?.let { fresh ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
                        border = BorderStroke(1.5.dp, Color(0xFFDC2626))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("🔔 신규 배차 도착! (${fresh.petName})", fontWeight = FontWeight.ExtraBold, fontSize = 13.5.sp, color = Color(0xFFB91C1C))
                                TextButton(
                                    onClick = { newlyArrivedOrderBanner = null },
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Text("닫기", fontSize = 11.sp, color = Color(0xFF64748B))
                                }
                            }
                            Text("🏥 ${fresh.hospitalName} · ⏰ ${fresh.time}", fontSize = 12.sp, color = Color(0xFF1E293B), fontWeight = FontWeight.SemiBold)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    enabled = acceptingOrderId == null,
                                    onClick = {
                                        currentGuardTab = 0
                                        acceptOrderAtomically(fresh)
                                    },
                                    modifier = Modifier.weight(1.2f),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(vertical = 6.dp)
                                ) {
                                    Text(
                                        if (acceptingOrderId == fresh.id) "⏳ 수락 중..." else "✅ 즉시 배차 수락",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        currentGuardTab = 0
                                        selectedOrderFilter = 0
                                        newlyArrivedOrderBanner = null
                                    },
                                    modifier = Modifier.weight(0.8f),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(vertical = 6.dp)
                                ) {
                                    Text("대기목록 보기", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            if (currentGuardTab == 0) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {

                // 1. 🟢 출근/운행 가능 ON·OFF + 절전 GPS 상태 + 차량 안전 체크리스트
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isOnDuty) Color(0xFF0F172A) else Color(0xFF334155)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    if (isOnDuty) "🟢 출근 · 절전 GPS 관제 중" else "⚪ 휴식 · 퇴근 상태 (오프라인)",
                                    fontWeight = FontWeight.Bold,
                                    color = if (isOnDuty) Color(0xFF4ADE80) else Color(0xFFCBD5E1),
                                    fontSize = 13.5.sp
                                )
                                Text(
                                    if (isOnDuty) "📍 $liveAreaLabel · 송출 $lastGpsSyncText"
                                    else "운행 스위치를 켜면 절전 모드로 실시간 위치가 연동됩니다.",
                                    fontSize = 11.sp,
                                    color = Color(0xFF94A3B8),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Switch(
                                checked = isOnDuty,
                                onCheckedChange = { checked ->
                                    isOnDuty = checked
                                    Toast.makeText(
                                        context,
                                        if (checked) "🟢 출근 처리됨! 절전 실시간 GPS 관제를 시작합니다." else "⚪ 휴식 전환됨! 백그라운드 GPS 송출을 중단합니다.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = Color(0xFF16A34A)
                                )
                            )
                        }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.15f))

                        // 운행 전 차량 안전 체크 + 📹 유튜브 RTMPS 바디캠 직접 송출 버튼 + 절전 GPS 표시
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { showVehicleChecklistDialog = true },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isVehicleCheckedToday) Color(0xFF166534) else Color(0xFFB45309)
                            ) {
                                Text(
                                    if (isVehicleCheckedToday) "✅ 차량점검 완료" else "☑️ 운행 전 점검",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                )
                            }
                            Surface(
                                modifier = Modifier
                                    .weight(1.15f)
                                    .clickable { showBodycamBroadcasterDialog = true },
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFDC2626)
                            ) {
                                Text(
                                    "📹 유튜브 바디캠 송출",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                )
                            }
                        }
                        Text(
                            "📡 절전 GPS(이동8초/정차45초) · ${String.format(Locale.US, "%.3f, %.3f", liveLat, liveLng)}",
                            fontSize = 10.sp,
                            color = Color(0xFF38BDF8)
                        )
                    }
                }

                // 1-2. 📅 오늘의 운행 스케줄 요약 바
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFFFBEB),
                    border = BorderStroke(1.dp, Color(0xFFFDE68A))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "📅 오늘 운행 ${todayPlannedOrders.size}건 · 진행 중 ${activeMyOrders.size}건 · 대기 ${pendingOrders.size}건",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF92400E)
                            )
                            Text(
                                if (nextUpcomingOrder != null) {
                                    "▶ 다음 일정: ${nextUpcomingOrder.time} · ${nextUpcomingOrder.petName} (${nextUpcomingOrder.hospitalName})"
                                } else {
                                    "예정된 다음 픽업 일정이 없습니다."
                                },
                                fontSize = 11.sp,
                                color = Color(0xFF78350F),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // 2. 📋 오더 상태별 필터 탭 (🚘 내 진행 중 / 🚨 수락 대기 / ✅ 완료 / 전체)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = (selectedOrderFilter == 1),
                        onClick = { selectedOrderFilter = 1 },
                        label = { Text("🚘 내 진행 중 (${activeMyOrders.size})", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                    )
                    FilterChip(
                        selected = (selectedOrderFilter == 0),
                        onClick = { selectedOrderFilter = 0 },
                        label = { Text("🚨 수락 대기 (${pendingOrders.size})", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                    )
                    FilterChip(
                        selected = (selectedOrderFilter == 2),
                        onClick = { selectedOrderFilter = 2 },
                        label = { Text("✅ 완료 (${completedOrders.size})", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                    )
                    FilterChip(
                        selected = (selectedOrderFilter == 3),
                        onClick = { selectedOrderFilter = 3 },
                        label = { Text("📋 전체 (${driverOrders.size})", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                    )
                }

                // 3. 오더 카드 리스트
                if (displayedOrders.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("📭", fontSize = 32.sp)
                            Text("해당 상태의 배차 오더가 없습니다.", fontSize = 13.5.sp, color = Color(0xFF475569), fontWeight = FontWeight.Medium)
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(displayedOrders, key = { it.id }) { order ->
                            val isDoorlockUnlocked = unlockedDoorlockId == order.id
                            val ownerPhone = remember(order.ownerPhone, order.ownerName, order.symptomNote) {
                                resolveOrderOwnerPhone(order)
                            }
                            val pickupAddrText = order.pickupAddress.trim()
                            val isOrderCancelled = isCancelledOrder(order)
                            val isDispatchAccepted = isOrderAccepted(order)
                            val isDispatchRejected = order.dispatchStatus == "배차 거절" ||
                                order.dispatchStatus.equals("REJECTED", ignoreCase = true)
                            val isMyAcceptedOrder = isDispatchAccepted && !isOrderCancelled && (
                                order.assignedGuardName.isBlank() ||
                                    order.assignedGuardName.contains(cleanMyGuard) ||
                                    cleanMyGuard.contains(order.assignedGuardName.replace("가드", "").trim())
                                )
                            val currentStep = extractCurrentStepNumber(order)
                            val nextStepPair = GUARD_WORKFLOW_STEPS.firstOrNull { it.first == (currentStep + 1) }
                            val isStepsExpanded = expandedStepsOrderId == order.id
                            val unreadChatCount = unreadChatCounts[order.id] ?: 0

                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    // 헤더: 서비스 타입 & 상태
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFE0F2FE)) {
                                            Text(
                                                text = order.serviceType,
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF0284C7),
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = order.status,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = when {
                                                isOrderCancelled || isDispatchRejected -> Color(0xFFDC2626)
                                                order.isCompleted -> Color(0xFF15803D)
                                                else -> Color(0xFF0284C7)
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    HorizontalDivider()

                                    // 취소된 오더 배너 또는 신규 배차 수락/거절 배너 (Transaction 동시 수락 충돌 방지)
                                    if (isOrderCancelled) {
                                        Surface(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(10.dp),
                                            color = Color(0xFFFEF2F2),
                                            border = BorderStroke(1.dp, Color(0xFFFECACA))
                                        ) {
                                            Text(
                                                "❌ 보호자가 취소한 예약입니다. (${order.status})",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.5.sp,
                                                color = Color(0xFFB91C1C),
                                                modifier = Modifier.padding(10.dp)
                                            )
                                        }
                                    } else if (!order.isCompleted && !isDispatchAccepted) {
                                        Surface(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (isDispatchRejected) Color(0xFFFEF2F2) else Color(0xFFFEF3C7),
                                            border = BorderStroke(1.dp, if (isDispatchRejected) Color(0xFFFECACA) else Color(0xFFFDE68A))
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    if (isDispatchRejected) "❌ 배차 거절됨 (재배차 대기)" else "🚨 신규 배차 수락 대기 중 (선착순 트랜잭션 보호)",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp,
                                                    color = if (isDispatchRejected) Color(0xFFB91C1C) else Color(0xFFB45309)
                                                )
                                                Text(
                                                    if (isDispatchRejected) "사유: ${order.dispatchRejectReason.ifBlank { "일정 불가" }} (재수락 가능)"
                                                    else "수락 즉시 고객 앱·가족 추적 링크에 담당 가드($activeGuardName)가 배정됩니다.",
                                                    fontSize = 10.5.sp,
                                                    color = if (isDispatchRejected) Color(0xFF991B1B) else Color(0xFF92400E)
                                                )
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Button(
                                                        enabled = acceptingOrderId == null,
                                                        onClick = { acceptOrderAtomically(order) },
                                                        modifier = Modifier.weight(1f),
                                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                                                        shape = RoundedCornerShape(8.dp),
                                                        contentPadding = PaddingValues(vertical = 8.dp)
                                                    ) {
                                                        Text(
                                                            if (acceptingOrderId == order.id) "⏳ 확인 중..." else "✅ 배차 수락",
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 12.sp,
                                                            color = Color.White
                                                        )
                                                    }
                                                    OutlinedButton(
                                                        enabled = acceptingOrderId == null,
                                                        onClick = { selectedOrderForReject = order },
                                                        modifier = Modifier.weight(1f),
                                                        shape = RoundedCornerShape(8.dp),
                                                        border = BorderStroke(1.dp, Color(0xFFEF4444)),
                                                        contentPadding = PaddingValues(vertical = 8.dp)
                                                    ) {
                                                        Text("❌ 배차 거절", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFFDC2626))
                                                    }
                                                }
                                            }
                                        }
                                    } else if (isDispatchAccepted && !order.isCompleted) {
                                        Surface(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(8.dp),
                                            color = Color(0xFFECFDF5),
                                            border = BorderStroke(1.dp, Color(0xFFA7F3D0))
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    "✅ 배차 확정 · 담당: ${order.assignedGuardName.ifBlank { activeGuardName }}",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF047857)
                                                )
                                                TextButton(
                                                    onClick = { ReportShareHelper.shareFamilyLiveTrackingLink(context, order) },
                                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                                ) {
                                                    Text("🔗 가족추적 링크", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                                                }
                                            }
                                        }
                                    }

                                    // 고객·반려동물·픽업주소·병원·증상메모 정보
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(if (order.species == "강아지") "🐶" else "🐱", fontSize = 24.sp)
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("${order.petName} (보호자: ${order.ownerName})", fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = Color(0xFF0F172A))
                                                Text("⏰ 예약 일시: ${order.time}", fontSize = 11.5.sp, color = Color(0xFF64748B))
                                            }
                                            // 인증 사진 부착 현황 뱃지
                                            val photoCount = listOfNotNull(
                                                order.pickupPhotoUri?.takeIf { it.isNotBlank() },
                                                order.receiptImageUri?.takeIf { it.isNotBlank() },
                                                order.prescriptionImageUri?.takeIf { it.isNotBlank() },
                                                order.returnPhotoUri?.takeIf { it.isNotBlank() }
                                            ).size + order.extraReceiptImageUris.size + order.extraPrescriptionImageUris.size
                                            if (photoCount > 0) {
                                                Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFEDE9FE)) {
                                                    Text(
                                                        "📸 ${photoCount}장",
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color(0xFF6D28D9),
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        if (pickupAddrText.isNotBlank()) {
                                            Text("📍 픽업 자택: $pickupAddrText", fontSize = 12.sp, color = Color(0xFF1E293B), fontWeight = FontWeight.Medium)
                                        }
                                        Text("🏥 목적지 병원: ${order.hospitalName}", fontSize = 12.sp, color = Color(0xFF0369A1), fontWeight = FontWeight.SemiBold)
                                        if (order.symptomNote.isNotBlank()) {
                                            Surface(
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(8.dp),
                                                color = Color(0xFFF8FAFC),
                                                border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                                            ) {
                                                Text(
                                                    "📝 특이사항/요청: ${order.symptomNote}",
                                                    fontSize = 11.5.sp,
                                                    color = Color(0xFF334155),
                                                    modifier = Modifier.padding(8.dp)
                                                )
                                            }
                                        }
                                        if (order.estimatedRoundTripKm > 0.0) {
                                            val distText = if (order.distanceSurcharge > 0) {
                                                "📏 예상 왕복 ${String.format(Locale.US, "%.1f", order.estimatedRoundTripKm)}km (추가 거리요금 +${String.format(Locale.US, "%,d", order.distanceSurcharge)}원)"
                                            } else {
                                                "📏 예상 왕복 ${String.format(Locale.US, "%.1f", order.estimatedRoundTripKm)}km (무료 10km 이내)"
                                            }
                                            Text(distText, fontSize = 11.sp, color = Color(0xFF0F766E), fontWeight = FontWeight.SemiBold)
                                        }
                                        if (order.proxyConsentAgreed || order.vetFeeApprovalLimit.isNotBlank() || order.proxySignatureDataUrl.isNotBlank()) {
                                            Surface(
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(8.dp),
                                                color = Color(0xFFEEF2FF),
                                                border = BorderStroke(1.dp, Color(0xFFC7D2FE))
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            "📋 대리 수속 위임 · 진료비 승인 상한",
                                                            fontSize = 10.5.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = Color(0xFF3730A3)
                                                        )
                                                        Text(
                                                            order.vetFeeApprovalLimit.ifBlank { "보호자 전화 확인 후 진행" },
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            color = Color(0xFF1E1B4B),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    Button(
                                                        onClick = { proxyCertOrder = order },
                                                        shape = RoundedCornerShape(7.dp),
                                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4338CA)),
                                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                                    ) {
                                                        Text("📋 위임장 제시", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                                    }
                                                }
                                            }
                                        }
                                        if (order.pickupSafetyChecklist.isNotBlank()) {
                                            val hasPreWarn = order.pickupSafetyChecklist.contains("⚠️") || order.pickupSafetyNote.isNotBlank()
                                            Surface(
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (hasPreWarn) Color(0xFFFFFBEB) else Color(0xFFF0FDF4),
                                                border = BorderStroke(1.dp, if (hasPreWarn) Color(0xFFFCD34D) else Color(0xFF86EFAC))
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Text(
                                                        if (hasPreWarn) "🛡️ 픽업 사전점검 완료 (⚠️ 특이사항 기록)" else "🛡️ 픽업 사전점검 완료 (이상 없음)",
                                                        fontSize = 10.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (hasPreWarn) Color(0xFF92400E) else Color(0xFF166534)
                                                    )
                                                    Text(
                                                        order.pickupSafetyChecklist,
                                                        fontSize = 10.sp,
                                                        color = Color(0xFF334155)
                                                    )
                                                    if (order.pickupSafetyNote.isNotBlank()) {
                                                        Text(
                                                            "📝 메모: ${order.pickupSafetyNote}",
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = Color(0xFFB45309)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // ⏱️ 3단계 병원 진료 대기 실시간 타이머 & 초과 연장 기록 카드
                                    if (!order.isCompleted && !isOrderCancelled && currentStep == 3 && order.hospitalArrivedAt > 0L) {
                                        val elapsedSec = ((timerNowMillis - order.hospitalArrivedAt).coerceAtLeast(0L) / 1000L).toInt()
                                        val elapsedMin = elapsedSec / 60
                                        val remSec = elapsedSec % 60
                                        val allowedMin = 30 + (order.waitingPackageHours * 60) + order.extraWaitingMinutes
                                        val remainMin = allowedMin - elapsedMin
                                        val isOvertime = remainMin <= 0
                                        val isNearExpiry = remainMin in 1..10

                                        Surface(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(10.dp),
                                            color = when {
                                                isOvertime -> Color(0xFFFEF2F2)
                                                isNearExpiry -> Color(0xFFFFFBEB)
                                                else -> Color(0xFFEFF6FF)
                                            },
                                            border = BorderStroke(
                                                1.dp,
                                                when {
                                                    isOvertime -> Color(0xFFEF4444)
                                                    isNearExpiry -> Color(0xFFF59E0B)
                                                    else -> Color(0xFF93C5FD)
                                                }
                                            )
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        "⏱️ 병원 대기 타이머: ${elapsedMin}분 ${String.format(Locale.US, "%02d", remSec)}초",
                                                        fontWeight = FontWeight.ExtraBold,
                                                        fontSize = 12.5.sp,
                                                        color = if (isOvertime) Color(0xFFB91C1C) else Color(0xFF1E3A8A)
                                                    )
                                                    Text(
                                                        when {
                                                            isOvertime -> "⚠️ 초과 +${-remainMin}분"
                                                            isNearExpiry -> "⚠️ ${remainMin}분 남음"
                                                            else -> "허용 ${allowedMin}분"
                                                        },
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 11.sp,
                                                        color = when {
                                                            isOvertime -> Color(0xFFDC2626)
                                                            isNearExpiry -> Color(0xFFD97706)
                                                            else -> Color(0xFF0284C7)
                                                        }
                                                    )
                                                }
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        "기본 30분" +
                                                            (if (order.waitingPackageHours > 0) " + 패키지 ${order.waitingPackageHours}시간" else "") +
                                                            (if (order.extraWaitingMinutes > 0) " + 연장 ${order.extraWaitingMinutes}분" else ""),
                                                        fontSize = 10.5.sp,
                                                        color = Color(0xFF475569)
                                                    )
                                                    if (isMyAcceptedOrder) {
                                                        TextButton(
                                                            onClick = {
                                                                val updated = order.copy(extraWaitingMinutes = order.extraWaitingMinutes + 30)
                                                                updateOrderInList(updated)
                                                                FirebaseSyncManager.syncOrderToCloud(updated)
                                                                Toast.makeText(context, "⏱️ 병원 대기 +30분 연장이 기록되었습니다. (총 연장 ${updated.extraWaitingMinutes}분)", Toast.LENGTH_SHORT).show()
                                                            },
                                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                                        ) {
                                                            Text("+30분 연장 기록", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // 🧭 원터치 길안내 (픽업지/병원) + 📞 보호자 바로 전화
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                val dest = pickupAddrText.ifBlank { order.hospitalName }
                                                navChooserTarget = "📍 픽업 자택 길안내" to dest
                                            },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, Color(0xFF0284C7)),
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                                        ) {
                                            Text("🧭 픽업 길안내", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7), maxLines = 1)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                navChooserTarget = "🏥 목적지 병원 길안내" to order.hospitalName
                                            },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, Color(0xFF059669)),
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                                        ) {
                                            Text("🏥 병원 길안내", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF059669), maxLines = 1)
                                        }
                                        Button(
                                            onClick = {
                                                if (ownerPhone.isNotBlank()) {
                                                    dialPhoneSafely(context, ownerPhone)
                                                } else {
                                                    Toast.makeText(context, "예약 정보에 보호자 전화번호가 없습니다.", Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            modifier = Modifier.weight(0.95f),
                                            shape = RoundedCornerShape(8.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                                        ) {
                                            Text("📞 보호자 전화", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                                        }
                                    }

                                    // 🔑 자택 도어락/출입키 보안 열람 카드
                                    val isDoorlockPurged = order.doorlockPurged || order.isCompleted || isOrderCancelled || order.status.contains("안전 귀가 완료")
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isDoorlockPurged) Color(0xFFF1F5F9) else if (isDoorlockUnlocked && isMyAcceptedOrder) Color(0xFFFFFBEB) else Color(0xFFF8FAFC),
                                        border = BorderStroke(1.dp, if (isDoorlockPurged) Color(0xFFE2E8F0) else if (isDoorlockUnlocked && isMyAcceptedOrder) Color(0xFFFDE68A) else Color(0xFFE2E8F0))
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Text(if (isDoorlockPurged || !isMyAcceptedOrder) "🔒" else "🔑", fontSize = 14.sp)
                                                    Text(
                                                        if (isDoorlockPurged) "자택 출입키 정보 (영구 파기됨)" else "자택 출입 & 도어락 보안 정보",
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 12.sp,
                                                        color = if (isDoorlockPurged || !isMyAcceptedOrder) Color(0xFF64748B) else Color(0xFF92400E)
                                                    )
                                                }
                                                if (!isDoorlockPurged && isMyAcceptedOrder) {
                                                    TextButton(
                                                        onClick = { unlockedDoorlockId = if (isDoorlockUnlocked) null else order.id },
                                                        contentPadding = PaddingValues(0.dp)
                                                    ) {
                                                        Text(
                                                            if (isDoorlockUnlocked) "🔒 보안 잠금" else "🔓 출입키 암호 해제",
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = Color(0xFFD97706)
                                                        )
                                                    }
                                                }
                                            }

                                            if (isDoorlockPurged) {
                                                Text("✅ 안전 귀가 완료 또는 취소 처리로 비밀번호 및 현관 사진이 DB에서 영구 파기되었습니다.", fontSize = 11.sp, color = Color(0xFF16A34A), fontWeight = FontWeight.Medium)
                                            } else if (!isMyAcceptedOrder) {
                                                Text("🔒 개인정보 보호를 위해 배차 수락 완료 후 담당 가드 본인만 출입키를 열람할 수 있습니다.", fontSize = 11.sp, color = Color(0xFF64748B))
                                            } else if (isDoorlockUnlocked) {
                                                val decryptedPassword = remember(order.encryptedDoorlock) {
                                                    if (!order.encryptedDoorlock.isNullOrBlank()) {
                                                        com.baldong.app.security.DoorlockSecurityManager.decrypt(order.encryptedDoorlock)
                                                    } else null
                                                }
                                                if (!decryptedPassword.isNullOrBlank()) {
                                                    Text("• 복호화된 자택 도어락 비번: $decryptedPassword", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFB45309))
                                                } else {
                                                    Text("• 세대 출입: 보호자 직접 인계 또는 사전 전달된 출입키", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFB45309))
                                                }
                                                if (!order.doorlockPhotoUri.isNullOrBlank()) {
                                                    Text("• 현관 위치 사진 첨부됨 (인계 서명 시 확인 가능)", fontSize = 11.sp, color = Color(0xFF0284C7))
                                                }
                                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                                    TextButton(
                                                        onClick = {
                                                            val updatedOrder = order.copy(encryptedDoorlock = null, doorlockPhotoUri = null, doorlockPurged = true)
                                                            updateOrderInList(updatedOrder)
                                                            FirebaseSyncManager.syncOrderToCloud(updatedOrder)
                                                            Toast.makeText(context, "🗑️ 도어락 정보가 즉시 영구 파기되었습니다.", Toast.LENGTH_SHORT).show()
                                                        },
                                                        contentPadding = PaddingValues(0.dp)
                                                    ) {
                                                        Text("🗑️ 즉시 수동 파기", fontSize = 10.5.sp, color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                            } else {
                                                Text("🔒 AES-256 암호화 보관 중 ('출입키 암호 해제' 클릭 시 확인 가능)", fontSize = 11.sp, color = Color.Gray)
                                            }
                                        }
                                    }

                                    // 📍 컴팩트 6단계 진행 바 + 대형 [다음 단계 진행 ▶] 원버튼 + 단계 직접 선택 접기/펼치기
                                    if (!isOrderCancelled && isMyAcceptedOrder) {
                                        Surface(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(12.dp),
                                            color = Color(0xFFF8FAFC),
                                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        "📍 진행 단계 (${currentStep}/6)",
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 12.sp,
                                                        color = Color(0xFF0F172A)
                                                    )
                                                    TextButton(
                                                        onClick = { expandedStepsOrderId = if (isStepsExpanded) null else order.id },
                                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                                    ) {
                                                        Text(
                                                            if (isStepsExpanded) "단계 접기 ▲" else "단계 직접 선택 ▼",
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = Color(0xFF0284C7)
                                                        )
                                                    }
                                                }

                                                // 6단계 시각 진행 바
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    (1..6).forEach { idx ->
                                                        Box(
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .height(6.dp)
                                                                .clip(RoundedCornerShape(3.dp))
                                                                .background(
                                                                    when {
                                                                        idx <= currentStep -> Color(0xFF16A34A)
                                                                        idx == currentStep + 1 -> Color(0xFF0284C7)
                                                                        else -> Color(0xFFE2E8F0)
                                                                    }
                                                                )
                                                        )
                                                    }
                                                }

                                                // 대형 [다음 단계 진행 ▶] 원버튼
                                                if (!order.isCompleted && nextStepPair != null) {
                                                    Button(
                                                        onClick = { triggerWorkflowStep(order, nextStepPair.first, nextStepPair.second) },
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(44.dp),
                                                        shape = RoundedCornerShape(10.dp),
                                                        colors = ButtonDefaults.buttonColors(
                                                            containerColor = if (nextStepPair.first == 6) Color(0xFF16A34A) else Color(0xFF0284C7)
                                                        )
                                                    ) {
                                                        Text(
                                                            "▶ 다음 단계: ${nextStepPair.second}",
                                                            fontWeight = FontWeight.ExtraBold,
                                                            fontSize = 12.5.sp,
                                                            color = Color.White,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                } else if (order.isCompleted) {
                                                    Text("🎉 6단계 안전 귀가 완료 처리된 운행입니다.", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF15803D))
                                                }

                                                // 접기/펼치기 전체 1~6단계 직접 선택 목록
                                                AnimatedVisibility(visible = isStepsExpanded) {
                                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                        GUARD_WORKFLOW_STEPS.forEach { (stepNum, statusStep) ->
                                                            val isSelected = currentStep == stepNum
                                                            FilterChip(
                                                                selected = isSelected,
                                                                enabled = !order.isCompleted,
                                                                onClick = { triggerWorkflowStep(order, stepNum, statusStep) },
                                                                label = {
                                                                    Text(
                                                                        statusStep,
                                                                        fontSize = 11.sp,
                                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                                                    )
                                                                },
                                                                modifier = Modifier.fillMaxWidth()
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // 2줄 액션 버튼 그리드 (💬 보호자 톡 안 읽은 뱃지 🔴 N + 📸 탑승 사진)
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Button(
                                                onClick = { selectedOrderForPickupPhoto = order },
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(10.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B)),
                                                contentPadding = PaddingValues(vertical = 8.dp)
                                            ) {
                                                Text(
                                                    if (!order.pickupPhotoUri.isNullOrBlank()) "📸 탑승 ✓" else "📸 탑승 사진",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 11.5.sp,
                                                    color = Color.White,
                                                    maxLines = 1
                                                )
                                            }
                                            Button(
                                                onClick = { selectedOrderForGpsMap = order },
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(10.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                                                contentPadding = PaddingValues(vertical = 8.dp)
                                            ) {
                                                Text("🗺️ 이동 지도", fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = Color.White, maxLines = 1)
                                            }
                                            Box(modifier = Modifier.weight(1f)) {
                                                Button(
                                                    onClick = {
                                                        markOrderChatRead(order.id)
                                                        selectedOrderForChat = order
                                                    },
                                                    modifier = Modifier.fillMaxWidth(),
                                                    shape = RoundedCornerShape(10.dp),
                                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                                                    contentPadding = PaddingValues(vertical = 8.dp)
                                                ) {
                                                    Text("💬 보호자 톡", fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = Color.White, maxLines = 1)
                                                }
                                                if (unreadChatCount > 0) {
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = Color(0xFFEF4444),
                                                        border = BorderStroke(1.5.dp, Color.White),
                                                        modifier = Modifier
                                                            .align(Alignment.TopEnd)
                                                            .offset(x = 4.dp, y = (-5).dp)
                                                    ) {
                                                        Text(
                                                            text = if (unreadChatCount > 9) "9+" else "$unreadChatCount",
                                                            fontSize = 9.5.sp,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            color = Color.White,
                                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Button(
                                                onClick = { selectedOrderForQuickNotify = order },
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(10.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6366F1)),
                                                contentPadding = PaddingValues(vertical = 9.dp)
                                            ) {
                                                Text("📱 원터치 알림/문자", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.White, maxLines = 1)
                                            }
                                            Button(
                                                onClick = { selectedOrderForReport = order },
                                                modifier = Modifier.weight(1.15f),
                                                shape = RoundedCornerShape(10.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0369A1)),
                                                contentPadding = PaddingValues(vertical = 9.dp)
                                            ) {
                                                Text("🧾 영수증·처방전/소견", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.White, maxLines = 1)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            } else if (currentGuardTab == 1) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    GuardMapScreen(
                        guardName = activeGuardName,
                        guardLat = liveLat,
                        guardLng = liveLng
                    )
                }
            } else if (currentGuardTab == 2) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    GuardMyPageTabScreen(
                        guardName = activeGuardName,
                        carPlate = activeCarPlate,
                        driverOrders = driverOrders,
                        guardDocId = activeGuardId,
                        adminNetOverride = activeGuardProfile.netEarningsOverride,
                        cloudBankAccount = activeGuardProfile.bankAccount,
                        onOrdersSettledLocally = { settledIds, reqId ->
                            settledIds.forEach { oid ->
                                val idx = driverOrders.indexOfFirst { it.id == oid }
                                if (idx != -1) {
                                    driverOrders[idx] = driverOrders[idx].copy(isSettled = true, settledRequestId = reqId)
                                }
                            }
                            PersistentStorageManager.saveBookingList(context, driverOrders, "DRIVER_ALL")
                        },
                        onLogout = onLogout
                    )
                }
            }
        }
    }

    // ☑️ 일일 차량 운행 전 안전/위생 체크리스트 다이얼로그
    if (showVehicleChecklistDialog) {
        var checkCarseat by remember { mutableStateOf(isVehicleCheckedToday) }
        var checkHarness by remember { mutableStateOf(isVehicleCheckedToday) }
        var checkPad by remember { mutableStateOf(isVehicleCheckedToday) }
        var checkTemp by remember { mutableStateOf(isVehicleCheckedToday) }
        val allChecked = checkCarseat && checkHarness && checkPad && checkTemp

        AlertDialog(
            onDismissRequest = { showVehicleChecklistDialog = false },
            title = { Text("☑️ 운행 전 차량 안전·위생 점검", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("오늘($todayDateKey) 안전한 펫 이송을 위해 4가지 항목을 확인해 주세요.", fontSize = 12.sp, color = Color(0xFF475569))
                    listOf(
                        Triple("🧼 전용 카시트·켄넬 소독 완료", checkCarseat) { v: Boolean -> checkCarseat = v },
                        Triple("🔒 안전벨트·이동장 고정 결속 확인", checkHarness) { v: Boolean -> checkHarness = v },
                        Triple("🧻 배변패드·물티슈·응급키트 비치", checkPad) { v: Boolean -> checkPad = v },
                        Triple("🌡️ 차량 실내 적정 온도(22~24°C) 점검", checkTemp) { v: Boolean -> checkTemp = v }
                    ).forEach { (label, checked, onChange) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onChange(!checked) }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = checked, onCheckedChange = onChange)
                            Text(label, fontSize = 12.5.sp, color = Color(0xFF0F172A))
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = allChecked,
                    onClick = {
                        isVehicleCheckedToday = true
                        guardPrefs.edit { putBoolean("guard_vehicle_checked_$todayDateKey", true) }
                        Toast.makeText(context, "✅ 오늘 차량 안전·위생 점검이 완료되었습니다!", Toast.LENGTH_SHORT).show()
                        showVehicleChecklistDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                ) {
                    Text("점검 완료 저장", fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showVehicleChecklistDialog = false }) { Text("닫기") }
            }
        )
    }

    // 📹 가드 앱 내장 YouTube RTMPS 직접 바디캠 송출 다이얼로그
    if (showBodycamBroadcasterDialog) {
        com.baldong.app.streaming.GuardBodycamBroadcasterDialog(
            guardAccountId = activeGuardId.ifBlank { "guard1" },
            guardName = activeGuardName,
            carPlate = activeCarPlate,
            liveLat = liveLat,
            liveLng = liveLng,
            activeOrders = activeMyOrders,
            onOrderBodycamUrlUpdated = { orderIds, watchUrl ->
                orderIds.forEach { oid ->
                    driverOrders.find { it.id == oid }?.let { target ->
                        updateOrderInList(target.copy(bodycamLiveUrl = watchUrl))
                    }
                }
            },
            onDismiss = { showBodycamBroadcasterDialog = false }
        )
    }

    // 🧭 원터치 길안내 앱 선택 다이얼로그
    navChooserTarget?.let { (title, rawDestQuery) ->
        val cleanDestQuery = sanitizeNavAddress(rawDestQuery)
        AlertDialog(
            onDismissRequest = { navChooserTarget = null },
            title = { Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("목적지: $cleanDestQuery", fontSize = 12.5.sp, color = Color(0xFF0369A1), fontWeight = FontWeight.SemiBold)
                    Button(
                        onClick = {
                            launchExternalNavApp(context, "tmap", cleanDestQuery)
                            navChooserTarget = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("🚙 T-Map (티맵) 바로 길안내", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    Button(
                        onClick = {
                            launchExternalNavApp(context, "kakao", cleanDestQuery)
                            navChooserTarget = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFACC15)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("🚕 카카오맵 / 카카오내비 길안내", fontWeight = FontWeight.Bold, color = Color(0xFF1E293B))
                    }
                    Button(
                        onClick = {
                            launchExternalNavApp(context, "naver", cleanDestQuery)
                            navChooserTarget = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("🗺️ 네이버 지도 길안내", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("destination", cleanDestQuery))
                            Toast.makeText(context, "📋 정제된 도로명 주소가 클립보드에 복사되었습니다.", Toast.LENGTH_SHORT).show()
                            navChooserTarget = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("📋 목적지 주소 복사", fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { navChooserTarget = null }) { Text("닫기") }
            }
        )
    }

    // 🚨 현장 응급 SOS 다이얼로그
    if (showSosDialog) {
        GuardEmergencySosDialog(
            guardName = activeGuardName,
            carPlate = activeCarPlate,
            lat = liveLat,
            lng = liveLng,
            areaLabel = liveAreaLabel,
            onDismiss = { showSosDialog = false }
        )
    }

    // 실시간 GPS 지도 다이얼로그
    selectedOrderForGpsMap?.let { order ->
        LiveGpsMapDialog(booking = order, onDismiss = { selectedOrderForGpsMap = null })
    }

    // 보호자 톡 다이얼로그 (닫을 때도 읽음 타임스탬프 갱신)
    selectedOrderForChat?.let { order ->
        DriverChatDialog(
            booking = order,
            isGuardSide = true,
            onDismiss = {
                markOrderChatRead(order.id)
                selectedOrderForChat = null
            }
        )
    }

    // 📸 2단계 카시트 안전 탑승 인증 사진 촬영/첨부 다이얼로그
    selectedOrderForPickupPhoto?.let { order ->
        var pickupUri by remember(order.id) {
            mutableStateOf(order.pickupPhotoUri?.takeIf { it.isNotBlank() }?.let { try { it.toUri() } catch (_: Exception) { null } })
        }
        var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
        val previewBitmap = remember(pickupUri) { loadGuardPreviewBitmap(context, pickupUri) }

        val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) pickupUri = uri
        }
        val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
            if (ok && pendingCameraUri != null) {
                pickupUri = pendingCameraUri
                Toast.makeText(context, "📸 안전 탑승 사진이 촬영되었습니다!", Toast.LENGTH_SHORT).show()
            }
        }
        val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                val u = createGuardCameraImageUri(context, "pickup")
                if (u != null) {
                    pendingCameraUri = u
                    cameraLauncher.launch(u)
                }
            } else {
                Toast.makeText(context, "카메라 권한을 허용해야 바로 촬영할 수 있습니다.", Toast.LENGTH_SHORT).show()
            }
        }

        AlertDialog(
            onDismissRequest = { selectedOrderForPickupPhoto = null },
            title = { Text("📸 아이 안전 탑승 인증 사진", fontWeight = FontWeight.Bold, fontSize = 15.5.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "'${order.petName}' 아이의 카시트 안전벨트/켄넬 탑승 사진을 등록하면 보호자 안심 타임라인에 즉시 공유됩니다.",
                        fontSize = 12.sp,
                        color = Color(0xFF475569)
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = {
                                if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                                    val u = createGuardCameraImageUri(context, "pickup")
                                    if (u != null) {
                                        pendingCameraUri = u
                                        cameraLauncher.launch(u)
                                    }
                                } else {
                                    permLauncher.launch(Manifest.permission.CAMERA)
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B))
                        ) {
                            Text("📸 바로 촬영", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                        OutlinedButton(
                            onClick = { galleryLauncher.launch("image/*") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("🖼️ 갤러리", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (previewBitmap != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFFF1F5F9))
                        ) {
                            Image(
                                bitmap = previewBitmap.asImageBitmap(),
                                contentDescription = "안전 탑승 인증 사진",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    } else if (pickupUri != null) {
                        Text("✓ 탑승 인증 사진이 이미 등록되어 있습니다.", fontSize = 11.5.sp, color = Color(0xFF16A34A), fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = pickupUri != null,
                    onClick = {
                        val uriStr = pickupUri?.toString() ?: return@Button
                        val updated = order.copy(
                            pickupPhotoUri = uriStr,
                            bodycamPhotoUri = uriStr
                        )
                        updateOrderInList(updated)
                        FirebaseSyncManager.uploadMedicalAssetsToStorageAndSync(context, updated) { synced, _ ->
                            updateOrderInList(synced)
                        }
                        Toast.makeText(context, "📸 안전 탑승 사진이 클라우드에 등록되었습니다!", Toast.LENGTH_SHORT).show()
                        selectedOrderForPickupPhoto = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                ) {
                    Text("탑승 사진 저장", fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedOrderForPickupPhoto = null }) { Text("나중에 하기") }
            }
        )
    }

    // 📋 병원 접수처 제시용 공식 대리 수속 위임장 모달
    proxyCertOrder?.let { order ->
        com.baldong.app.ui.components.ProxyAuthorizationCertificateDialog(
            booking = order,
            onDismiss = { proxyCertOrder = null }
        )
    }

    // 📸 4단계 수의사 진료 소견 및 영수증/처방전 다중 사진 첨부 + 미리보기 팝업
    selectedOrderForReport?.let { order ->
        var doctorNoteText by remember(order.id) { mutableStateOf(order.doctorNote) }
        var prescriptionText by remember(order.id) { mutableStateOf(order.prescription) }

        val receiptUriList = remember(order.id) {
            mutableStateListOf<String>().apply {
                order.receiptImageUri?.takeIf { it.isNotBlank() }?.let { add(it) }
                order.extraReceiptImageUris.filter { it.isNotBlank() && it !in this }.forEach { add(it) }
            }
        }
        val prescriptionUriList = remember(order.id) {
            mutableStateListOf<String>().apply {
                order.prescriptionImageUri?.takeIf { it.isNotBlank() }?.let { add(it) }
                order.extraPrescriptionImageUris.filter { it.isNotBlank() && it !in this }.forEach { add(it) }
            }
        }

        var pendingReceiptCameraUri by remember { mutableStateOf<Uri?>(null) }
        var pendingPrescriptionCameraUri by remember { mutableStateOf<Uri?>(null) }
        var pendingCameraTarget by remember { mutableStateOf<String?>(null) }

        val receiptPickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.GetMultipleContents()
        ) { uris ->
            uris.forEach { u ->
                val s = u.toString()
                if (s !in receiptUriList) receiptUriList.add(s)
            }
        }

        val prescriptionPickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.GetMultipleContents()
        ) { uris ->
            uris.forEach { u ->
                val s = u.toString()
                if (s !in prescriptionUriList) prescriptionUriList.add(s)
            }
        }

        val receiptCameraLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.TakePicture()
        ) { success ->
            if (success && pendingReceiptCameraUri != null) {
                receiptUriList.add(pendingReceiptCameraUri.toString())
                Toast.makeText(context, "📸 영수증 사진이 추가되었습니다! (총 ${receiptUriList.size}장)", Toast.LENGTH_SHORT).show()
            }
        }

        val prescriptionCameraLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.TakePicture()
        ) { success ->
            if (success && pendingPrescriptionCameraUri != null) {
                prescriptionUriList.add(pendingPrescriptionCameraUri.toString())
                Toast.makeText(context, "📸 처방전 사진이 추가되었습니다! (총 ${prescriptionUriList.size}장)", Toast.LENGTH_SHORT).show()
            }
        }

        fun launchCameraFor(target: String) {
            val uri = createGuardCameraImageUri(context, target)
            if (uri == null) {
                Toast.makeText(context, "카메라 임시 파일 생성에 실패했습니다.", Toast.LENGTH_SHORT).show()
                return
            }
            if (target == "receipt") {
                pendingReceiptCameraUri = uri
                receiptCameraLauncher.launch(uri)
            } else {
                pendingPrescriptionCameraUri = uri
                prescriptionCameraLauncher.launch(uri)
            }
        }

        val cameraPermissionLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) { granted ->
            val target = pendingCameraTarget
            pendingCameraTarget = null
            if (granted && target != null) {
                launchCameraFor(target)
            } else {
                Toast.makeText(context, "카메라 권한을 허용해야 바로 촬영할 수 있습니다.", Toast.LENGTH_SHORT).show()
            }
        }

        fun requestCameraOrLaunch(target: String) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                launchCameraFor(target)
            } else {
                pendingCameraTarget = target
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            }
        }

        AlertDialog(
            onDismissRequest = { selectedOrderForReport = null },
            title = {
                Text("📄 수의사 소견 및 영수증/처방전 (다중 첨부)", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 470.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("환묘/환견: ${order.petName} (${order.hospitalName})", fontSize = 12.sp, color = Color(0xFF0369A1), fontWeight = FontWeight.SemiBold)

                    OutlinedTextField(
                        value = doctorNoteText,
                        onValueChange = { doctorNoteText = it },
                        label = { Text("담당 수의사 종합 소견") },
                        placeholder = { Text("예: 슬개골 2기 소견으로 당분간 계단 이용 자제 권장.") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )

                    OutlinedTextField(
                        value = prescriptionText,
                        onValueChange = { prescriptionText = it },
                        label = { Text("처방약 및 홈케어 가이드") },
                        placeholder = { Text("예: 관절 영양제 30일분 처방 완료.") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )

                    HorizontalDivider()

                    // 1. 영수증 다중 촬영 / 갤러리 + 가로 썸네일 스트립
                    Text("🧾 동물병원 정산 영수증 (${receiptUriList.size}장 · 여러 장 가능)", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF0F172A))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(
                            onClick = { requestCameraOrLaunch("receipt") },
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                        ) {
                            Text("📸 추가 촬영", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                        OutlinedButton(
                            onClick = { receiptPickerLauncher.launch("image/*") },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                        ) {
                            Text("🖼️ 갤러리 다중선택", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (receiptUriList.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            receiptUriList.forEachIndexed { idx, uriStr ->
                                val bmp = remember(uriStr) {
                                    loadGuardPreviewBitmap(context, try { uriStr.toUri() } catch (_: Exception) { null })
                                }
                                Box(
                                    modifier = Modifier
                                        .size(92.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFFF1F5F9))
                                ) {
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = "영수증 ${idx + 1}",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Text("🧾 #${idx + 1}", fontSize = 11.sp, color = Color(0xFF16A34A), fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(0xCCDC2626),
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .clickable { receiptUriList.removeAt(idx) }
                                    ) {
                                        Text("✕", fontSize = 10.sp, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                                    }
                                }
                            }
                        }
                    }

                    // 2. 처방전 다중 촬영 / 갤러리 + 가로 썸네일 스트립
                    Text("💊 처방전 / 약 봉투 사진 (${prescriptionUriList.size}장 · 여러 장 가능)", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF0F172A))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(
                            onClick = { requestCameraOrLaunch("prescription") },
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                        ) {
                            Text("📸 추가 촬영", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                        OutlinedButton(
                            onClick = { prescriptionPickerLauncher.launch("image/*") },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                        ) {
                            Text("🖼️ 갤러리 다중선택", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (prescriptionUriList.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            prescriptionUriList.forEachIndexed { idx, uriStr ->
                                val bmp = remember(uriStr) {
                                    loadGuardPreviewBitmap(context, try { uriStr.toUri() } catch (_: Exception) { null })
                                }
                                Box(
                                    modifier = Modifier
                                        .size(92.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFFF1F5F9))
                                ) {
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = "처방전 ${idx + 1}",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Text("💊 #${idx + 1}", fontSize = 11.sp, color = Color(0xFFD97706), fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(0xCCDC2626),
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .clickable { prescriptionUriList.removeAt(idx) }
                                    ) {
                                        Text("✕", fontSize = 10.sp, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                                    }
                                }
                            }
                        }
                    }

                    Text(
                        "※ 4단계 리포트 전송 후에도 귀가 출입을 위해 자택 도어락 비번은 유지되며, 6단계(안전 귀가 완료) 처리 시 영구 파기됩니다.",
                        fontSize = 10.5.sp,
                        color = Color(0xFF64748B)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val currentReportOrder = selectedOrderForReport
                        if (currentReportOrder != null) {
                            val updatedOrder = currentReportOrder.copy(
                                status = "4. 진료 완료 & 수의사 리포트 전송 완료 🧾",
                                doctorNote = doctorNoteText.ifEmpty { "진료 결과 이상 소견 없이 건강한 상태입니다." },
                                prescription = prescriptionText.ifEmpty { "처방약 및 안심 홈케어 안내 전달 완료." },
                                receiptImageUri = receiptUriList.firstOrNull(),
                                extraReceiptImageUris = receiptUriList.drop(1),
                                prescriptionImageUri = prescriptionUriList.firstOrNull(),
                                extraPrescriptionImageUris = prescriptionUriList.drop(1),
                                isCompleted = currentReportOrder.isCompleted
                            )

                            val index = driverOrders.indexOfFirst { it.id == currentReportOrder.id }
                            if (index != -1) {
                                driverOrders[index] = updatedOrder
                            } else {
                                driverOrders.add(0, updatedOrder)
                            }

                            PersistentStorageManager.saveBookingList(context, driverOrders, "DRIVER_ALL")
                            FirebaseSyncManager.uploadMedicalAssetsToStorageAndSync(context, updatedOrder) { syncedOrder, _ ->
                                val idx2 = driverOrders.indexOfFirst { it.id == syncedOrder.id }
                                if (idx2 != -1) driverOrders[idx2] = syncedOrder
                            }

                            Toast.makeText(
                                context,
                                "📤 진료 리포트·영수증(${receiptUriList.size}장)·처방전(${prescriptionUriList.size}장) 전송 완료!",
                                Toast.LENGTH_LONG
                            ).show()
                            selectedOrderForReport = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                ) {
                    Text("리포트 전송 ➔", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedOrderForReport = null }) {
                    Text("취소")
                }
            }
        )
    }

    // ✍️ 2단계 현장 아이 안심 인계 사전 외관·안전 체크리스트 + 전자 서명/OTP/무인픽업 다이얼로그
    selectedOrderForHandOff?.let { order ->
        PetHandOffSignatureDialog(
            booking = order,
            onConfirmWithChecklist = { checklistSummary, checklistNote ->
                val updatedStatus = "2. 자택 도착 및 아이 안심 픽업 완료 (안전점검·인계 완료) 🐶"
                val updatedOrder = order.copy(
                    status = updatedStatus,
                    pickupSafetyChecklist = checklistSummary,
                    pickupSafetyNote = checklistNote,
                    pickupSafetyCheckedAt = System.currentTimeMillis()
                )
                updateOrderInList(updatedOrder)
                FirebaseSyncManager.syncOrderToCloud(updatedOrder)
                Toast.makeText(context, "🛡️ '${order.petName}' 사전 안전점검 및 인계 완료! 탑승 사진을 남겨주세요.", Toast.LENGTH_SHORT).show()
                selectedOrderForHandOff = null
                selectedOrderForPickupPhoto = updatedOrder
            },
            onDismiss = { selectedOrderForHandOff = null }
        )
    }

    // 📱 원터치 안심 문자 / 알림톡 발송 다이얼로그
    selectedOrderForQuickNotify?.let { order ->
        GuardQuickNotificationDialog(
            order = order,
            onDismiss = { selectedOrderForQuickNotify = null }
        )
    }

    // ✅ 6단계 안전 귀가 완료 확인 + 귀가 인증 사진 첨부 다이얼로그
    orderPendingStep6Confirm?.let { step6Order ->
        var returnPhotoUri by remember(step6Order.id) {
            mutableStateOf(step6Order.returnPhotoUri?.takeIf { it.isNotBlank() }?.let { try { it.toUri() } catch (_: Exception) { null } })
        }
        var pendingReturnCamUri by remember { mutableStateOf<Uri?>(null) }
        val returnBitmap = remember(returnPhotoUri) { loadGuardPreviewBitmap(context, returnPhotoUri) }

        val returnGalleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u ->
            if (u != null) returnPhotoUri = u
        }
        val returnCameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
            if (ok && pendingReturnCamUri != null) {
                returnPhotoUri = pendingReturnCamUri
                Toast.makeText(context, "📸 안전 귀가 인증 사진이 촬영되었습니다!", Toast.LENGTH_SHORT).show()
            }
        }
        val returnCamPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                val u = createGuardCameraImageUri(context, "return")
                if (u != null) {
                    pendingReturnCamUri = u
                    returnCameraLauncher.launch(u)
                }
            }
        }

        AlertDialog(
            onDismissRequest = { orderPendingStep6Confirm = null },
            title = { Text("🎉 안전 귀가 완료 & 인증 사진", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF15803D)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "'${step6Order.petName}' 아이가 보호자 자택에 안전하게 귀가·인계 완료되었습니까?",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF0F172A)
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = {
                                if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                                    val u = createGuardCameraImageUri(context, "return")
                                    if (u != null) {
                                        pendingReturnCamUri = u
                                        returnCameraLauncher.launch(u)
                                    }
                                } else {
                                    returnCamPermLauncher.launch(Manifest.permission.CAMERA)
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                            contentPadding = PaddingValues(vertical = 8.dp)
                        ) {
                            Text("📸 귀가 사진 촬영", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                        OutlinedButton(
                            onClick = { returnGalleryLauncher.launch("image/*") },
                            modifier = Modifier.weight(0.9f),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(vertical = 8.dp)
                        ) {
                            Text("🖼️ 갤러리", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (returnBitmap != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(130.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFFF1F5F9))
                        ) {
                            Image(
                                bitmap = returnBitmap.asImageBitmap(),
                                contentDescription = "안전 귀가 인증 사진",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Text(
                        "• 완료 확정 즉시 해당 콜이 마감(정산 가능 반영)되고, 자택 도어락 비밀번호 및 현관 사진이 DB에서 영구 파기됩니다.",
                        fontSize = 11.sp,
                        color = Color(0xFF475569)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val updatedOrder = step6Order.copy(
                            status = "6. 안전 귀가 완료 🎉",
                            isCompleted = true,
                            doorlockPurged = true,
                            encryptedDoorlock = null,
                            doorlockPhotoUri = null,
                            returnPhotoUri = returnPhotoUri?.toString() ?: step6Order.returnPhotoUri
                        )
                        updateOrderInList(updatedOrder)
                        if (returnPhotoUri != null) {
                            FirebaseSyncManager.uploadMedicalAssetsToStorageAndSync(context, updatedOrder) { synced, _ ->
                                updateOrderInList(synced)
                            }
                        } else {
                            FirebaseSyncManager.syncOrderToCloud(updatedOrder)
                        }
                        sendSystemPushNotification(
                            context,
                            "🎉 [발자국동행] 안전 귀가 완료 & 콜 마감",
                            "[${step6Order.petName}] 아이의 안심 이송이 완료되었습니다. 도어락 비번이 영구 파기되었습니다."
                        )
                        Toast.makeText(context, "🔒 6단계 안전 귀가 완료: 인증 사진 저장 및 도어락 비번 영구 파기 완료!", Toast.LENGTH_LONG).show()
                        orderPendingStep6Confirm = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                ) {
                    Text("안전 귀가 완료 확정", fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { orderPendingStep6Confirm = null }) { Text("취소") }
            }
        )
    }

    // ❌ 배차 거절 사유 선택 다이얼로그
    selectedOrderForReject?.let { rejectOrder ->
        val rejectReasons = listOf(
            "타 동행 운행 중 (일정 중복)",
            "차량 점검 / 휴무",
            "원거리 호출 (인근 가드 재배정 요청)",
            "긴급 상황으로 수행 불가"
        )
        var chosenReason by remember(rejectOrder.id) { mutableStateOf(rejectReasons.first()) }
        var customReason by remember(rejectOrder.id) { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { selectedOrderForReject = null },
            title = { Text("❌ 배차 거절 사유 선택", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFFDC2626)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "'${rejectOrder.petName}' (${rejectOrder.hospitalName}) 배차를 거절하면 관리자 관제 포털에 즉시 재배차 요청으로 표시됩니다.",
                        fontSize = 12.sp,
                        color = Color(0xFF475569)
                    )
                    rejectReasons.forEach { reason ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { chosenReason = reason }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RadioButton(selected = (chosenReason == reason), onClick = { chosenReason = reason })
                            Text(reason, fontSize = 12.5.sp, color = Color(0xFF0F172A))
                        }
                    }
                    OutlinedTextField(
                        value = customReason,
                        onValueChange = { customReason = it },
                        label = { Text("기타 사유 직접 입력 (선택)", fontSize = 11.sp) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val finalReason = customReason.trim().ifBlank { chosenReason }
                        val updated = rejectOrder.copy(
                            dispatchStatus = "배차 거절",
                            status = "재배차 대기 (가드 거절)",
                            assignedGuardName = "",
                            dispatchRejectReason = finalReason
                        )
                        updateOrderInList(updated)
                        FirebaseSyncManager.respondToGuardDispatch(
                            context = context,
                            booking = rejectOrder,
                            accept = false,
                            guardName = activeGuardName,
                            carPlate = activeCarPlate,
                            rejectReason = finalReason
                        )
                        Toast.makeText(context, "🔄 배차 거절($finalReason) 처리되어 재배차 대기 상태로 전환되었습니다.", Toast.LENGTH_LONG).show()
                        selectedOrderForReject = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Text("배차 거절 확정", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedOrderForReject = null }) { Text("취소") }
            }
        )
    }

    if (showGuardEarningsDialog) {
        GuardEarningsDialog(
            guardName = activeGuardName,
            carPlate = activeCarPlate,
            driverOrders = driverOrders,
            guardDocId = activeGuardId,
            adminNetOverride = activeGuardProfile.netEarningsOverride,
            cloudBankAccount = activeGuardProfile.bankAccount,
            onDismiss = { showGuardEarningsDialog = false }
        )
    }
}

// =========================================================================
// 🚨 3. 현장 응급 호출 (SOS) 다이얼로그
// =========================================================================
@Composable
fun GuardEmergencySosDialog(
    guardName: String,
    carPlate: String,
    lat: Double,
    lng: Double,
    areaLabel: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var sosReason by remember { mutableStateOf("이송 중 반려동물 응급 증상 발생") }
    var isSendingSos by remember { mutableStateOf(false) }

    val emergencyHospitals = listOf(
        Triple("부산 24시 동행동물의료센터 (북구 덕천)", "0507-1481-7599", "부산 북구 덕천동 561-2"),
        Triple("부산 24시 연산동물의료센터 (연제구)", "051-791-0175", "부산 연제구 연산동 1953-1"),
        Triple("24시 이솔동물의료센터 (사하구 하단)", "051-711-7566", "부산 사하구 하단동 534-7"),
        Triple("해바른동물메디컬센터 24시 (해운대)", "051-998-0075", "부산 해운대구 우동 524-5"),
        Triple("24시 리본동물의료센터 (동래 명륜)", "051-711-0006", "부산 동래구 명륜동 506-13")
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("🚨", fontSize = 22.sp)
                Text("현장 응급 호출 (SOS)", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = Color(0xFFDC2626))
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFFEF2F2),
                    border = BorderStroke(1.dp, Color(0xFFFECACA)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("📍 현재 GPS: $areaLabel", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF991B1B))
                        OutlinedTextField(
                            value = sosReason,
                            onValueChange = { sosReason = it },
                            label = { Text("긴급 상황 내용", fontSize = 11.sp) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        Button(
                            enabled = !isSendingSos,
                            onClick = {
                                isSendingSos = true
                                FirebaseSyncManager.sendGuardSosAlert(
                                    guardName = guardName,
                                    carPlate = carPlate,
                                    lat = lat,
                                    lng = lng,
                                    reason = sosReason.ifBlank { "긴급 호출" }
                                ) { ok ->
                                    isSendingSos = false
                                    Toast.makeText(
                                        context,
                                        if (ok) "🚨 현재 GPS 위치와 함께 본사 관제실에 긴급 SOS가 접수되었습니다!"
                                        else "SOS 클라우드 전송 실패 — 아래 직통 전화로 즉시 연락하세요!",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                if (isSendingSos) "⏳ 긴급 위치 전송 중..." else "📡 본사 관제실 긴급 SOS 알림 전송",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = Color.White
                            )
                        }
                    }
                }

                // 본사 관제실 & 119 직통 전화
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = { dialPhoneSafely(context, AuthSecurityHelper.OFFICIAL_SUPPORT_PHONE) },
                        modifier = Modifier.weight(1.3f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F172A)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("📞 본사 관제실 직통", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    OutlinedButton(
                        onClick = { dialPhoneSafely(context, "119") },
                        modifier = Modifier.weight(0.7f),
                        border = BorderStroke(1.dp, Color(0xFFDC2626)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("🚑 119", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626))
                    }
                }

                Text("🏥 부산 24시 응급 거점 동물병원 즉시 연결", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = Color(0xFF0F172A))

                emergencyHospitals.forEach { (name, phone, addr) ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(name, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = Color(0xFF0F172A))
                                Text(phone, fontSize = 10.5.sp, color = Color(0xFF0284C7))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(
                                    onClick = { dialPhoneSafely(context, phone) },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("📞 전화", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF16A34A))
                                }
                                TextButton(
                                    onClick = { launchExternalNavApp(context, "tmap", addr) },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("🧭 내비", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2563EB))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("닫기", fontWeight = FontWeight.Bold) }
        }
    )
}

// =========================================================================
// 📱 4. 가드 전용 원터치 안심 문자 / 알림톡 발송 팝업
// =========================================================================
@Composable
fun GuardQuickNotificationDialog(
    order: BookingItem,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val phone = remember(order.ownerPhone, order.ownerName, order.symptomNote) {
        resolveOrderOwnerPhone(order)
    }

    val templates = listOf(
        "🚗 픽업 출발" to "[발자국동행] ${order.petName} 아이 픽업을 위해 발동 케어카가 자택으로 출발했습니다. (예상 15분 후 도착)",
        "🐾 픽업 완료" to "[발자국동행] ${order.petName} 아이를 안전하게 인계받아 전용 카시트에 탑승했습니다. ${order.hospitalName}(으)로 이동 중이며 앱에서 실시간 바디캠 라이브를 보실 수 있습니다.",
        "🏥 병원 도착" to "[발자국동행] ${order.hospitalName}에 안전하게 도착하여 수의사 진료 접수를 마쳤습니다. 진료 상황을 세심하게 체크하겠습니다.",
        "🩺 진료 완료" to "[발자국동행] ${order.petName} 아이의 진료 및 처방약 수령이 완료되었습니다. 상세 소견서가 앱에 등록되었으며, 곧 귀가 출발합니다.",
        "🎉 귀가 완료" to "[발자국동행] ${order.petName} 아이가 무사히 자택에 도착하여 안심 인계되었습니다. 오늘 아이와 함께할 수 있어 감사했습니다!"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("📱", fontSize = 20.sp)
                    Text("원터치 안심 문자 / 알림톡", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
                Text(
                    "수신: ${order.ownerName}" + if (phone.isNotBlank()) " ($phone)" else " (전화번호 미등록)",
                    fontSize = 11.sp,
                    color = Color(0xFF0284C7)
                )
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Text("운전 중 타이핑 없이 버튼 한 번으로 보호자에게 상황별 알림을 전송합니다.", fontSize = 11.sp, color = Color.Gray)
                }

                items(templates.size) { idx ->
                    val (stage, text) = templates[idx]
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(stage, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF0F172A))
                            Text(text, fontSize = 11.sp, color = Color(0xFF334155), lineHeight = 15.sp)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Button(
                                    onClick = {
                                        val senderGuardName = context.getSharedPreferences("BaljagukAppDiskPrefs", Context.MODE_PRIVATE)
                                            .getString("last_logged_guard_name", null)
                                            ?.ifBlank { null }
                                            ?: order.assignedGuardName.ifBlank { "전담 가드" }
                                        val chatMsg = ChatMessage(
                                            senderName = senderGuardName,
                                            isDriver = true,
                                            messageText = text,
                                            timestamp = SimpleDateFormat("a hh:mm", Locale.KOREA).format(Date())
                                        )
                                        FirebaseSyncManager.sendChatMessage(order.id, chatMsg)
                                        sendSystemPushNotification(context, "📱 [발자국동행 $stage]", text)
                                        Toast.makeText(context, "💬 보호자 안심 톡으로 자동 발송되었습니다!", Toast.LENGTH_SHORT).show()
                                        onDismiss()
                                    },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                                    shape = RoundedCornerShape(6.dp),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                                ) {
                                    Text("💬 안심 톡 전송", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }

                                Button(
                                    onClick = {
                                        if (phone.isBlank()) {
                                            Toast.makeText(context, "보호자 전화번호가 등록되어 있지 않습니다.", Toast.LENGTH_SHORT).show()
                                            return@Button
                                        }
                                        try {
                                            val smsIntent = Intent(Intent.ACTION_SENDTO).apply {
                                                data = Uri.parse("smsto:$phone")
                                                putExtra("sms_body", text)
                                            }
                                            context.startActivity(smsIntent)
                                        } catch (_: Exception) {
                                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_TEXT, text)
                                            }
                                            context.startActivity(Intent.createChooser(shareIntent, "안심 문자 발송"))
                                        }
                                        onDismiss()
                                    },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                                    shape = RoundedCornerShape(6.dp),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                                ) {
                                    Text("📱 문자(SMS) 발송", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("닫기", fontWeight = FontWeight.Bold)
            }
        }
    )
}

// =========================================================================
// 🗺️ 5. 가드 전용 114개 병원 실시간 관제 지도 (내비 스킴 연동 + 실시간 GPS 반영)
// =========================================================================
@Composable
fun GuardMapScreen(
    guardName: String = "",
    guardLat: Double = 35.0957,
    guardLng: Double = 128.9182
) {
    val context = LocalContext.current
    val pref = remember { context.getSharedPreferences("BaljagukAppDiskPrefs", Context.MODE_PRIVATE) }
    var carLat by remember {
        mutableDoubleStateOf(if (guardLat > 1.0) guardLat else pref.getString("guard_last_lat", null)?.toDoubleOrNull() ?: 35.0830000)
    }
    var carLng by remember {
        mutableDoubleStateOf(if (guardLng > 1.0) guardLng else pref.getString("guard_last_lng", null)?.toDoubleOrNull() ?: 128.8950000)
    }

    var webViewRef by remember { mutableStateOf<android.webkit.WebView?>(null) }
    var selectedLocationKey by remember { mutableStateOf("all") }

    // 실시간 가드 GPS 변경 시 지도 차량 핀 자동 갱신
    LaunchedEffect(guardLat, guardLng) {
        if (guardLat > 1.0 && guardLng > 1.0) {
            carLat = guardLat
            carLng = guardLng
            try {
                webViewRef?.evaluateJavascript("if (typeof updateCarGps === 'function') { updateCarGps($carLat, $carLng); }", null)
            } catch (_: Exception) {}
        }
    }

    // 🛡️ 컴포저블 이탈 시 WebView 메모리 안전 해제 (현재 로그인 가드 전용 GPS 구독)
    DisposableEffect(guardName) {
        val gpsListener = FirebaseSyncManager.listenToGuardGps(guardName = guardName) { lat, lng ->
            if (lat > 1.0 && lng > 1.0) {
                carLat = lat
                carLng = lng
                try {
                    webViewRef?.evaluateJavascript("if (typeof updateCarGps === 'function') { updateCarGps($lat, $lng); }", null)
                } catch (_: Exception) {}
            }
        }
        onDispose {
            gpsListener?.remove()
            try {
                webViewRef?.apply {
                    stopLoading()
                    loadUrl("about:blank")
                    clearHistory()
                    removeAllViews()
                    destroy()
                }
            } catch (_: Exception) {}
            webViewRef = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 관제 헤더 카드 (186개 전체 병원 현행화)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🗺️ 가드 전용 186개 병원 실시간 관제 지도", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 14.5.sp)
                    Surface(shape = RoundedCornerShape(20.dp), color = Color(0xFF10B981)) {
                        Text("🟢 관리자 지도 연동", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                    }
                }
                Text("부산·양산 186개 제휴 병원 정밀 좌표 및 T-Map 길안내가 실시간 GPS와 연동됩니다.", fontSize = 11.sp, color = Color(0xFF94A3B8))
            }
        }

        // 빠른 핀 이동 선택 칩
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                "car" to "🚙 내 케어카",
                "hosp1" to "🏥 덕천 동행",
                "hosp2" to "🏥 연산 연산",
                "hosp3" to "🏥 하단 이솔",
                "hosp4" to "🏥 하단오거리",
                "hosp5" to "🏥 명지 이로운",
                "hosp6" to "🏥 양산 에스",
                "hosp7" to "🏥 양산 힐스",
                "hosp8" to "🏥 동래 리본",
                "hosp86" to "🏥 해운대 해바른",
                "all" to "🗺️ 전체 보기"
            ).forEach { (key, label) ->
                FilterChip(
                    selected = (selectedLocationKey == key),
                    onClick = {
                        selectedLocationKey = key
                        try {
                            webViewRef?.evaluateJavascript("focusLocation('$key');", null)
                        } catch (_: Exception) {}
                    },
                    label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                )
            }
        }

        // 고화질 실시간 관제 지도 뷰어
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Color(0xFFCBD5E1))
        ) {
            @android.annotation.SuppressLint("SetJavaScriptEnabled")
            AndroidView(
                factory = { ctx ->
                    android.webkit.WebView(ctx).apply {
                        layoutParams = android.view.ViewGroup.LayoutParams(
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = true
                        settings.allowContentAccess = false
                        @Suppress("DEPRECATION")
                        settings.allowFileAccessFromFileURLs = false
                        @Suppress("DEPRECATION")
                        settings.allowUniversalAccessFromFileURLs = false
                        settings.setSupportZoom(false)
                        settings.builtInZoomControls = false
                        settings.displayZoomControls = false
                        settings.cacheMode = android.webkit.WebSettings.LOAD_NO_CACHE
                        settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                        webChromeClient = object : android.webkit.WebChromeClient() {
                            override fun onConsoleMessage(consoleMessage: android.webkit.ConsoleMessage?): Boolean {
                                android.util.Log.d("GuardMapWebView", "${consoleMessage?.message()} (Line ${consoleMessage?.lineNumber()})")
                                return true
                            }
                        }
                        webViewClient = object : android.webkit.WebViewClient() {
                            override fun onRenderProcessGone(view: android.webkit.WebView?, detail: android.webkit.RenderProcessGoneDetail?): Boolean {
                                try {
                                    view?.let {
                                        (it.parent as? android.view.ViewGroup)?.removeView(it)
                                        it.destroy()
                                    }
                                } catch (_: Exception) {}
                                return true
                            }

                            override fun onPageFinished(view: android.webkit.WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                try {
                                    view?.evaluateJavascript("if (typeof initMapEngine === 'function') { initMapEngine(); } updateCarGps($carLat, $carLng);", null)
                                } catch (_: Exception) {}
                            }

                            // 🧭 Bug #5 해결: tel:, tmap://, kakaomap://, kakaonavi://, nmap:// 모두 외부 앱/폴백 실행
                            override fun shouldOverrideUrlLoading(view: android.webkit.WebView?, request: android.webkit.WebResourceRequest?): Boolean {
                                val url = request?.url?.toString() ?: return false
                                return when {
                                    url.startsWith("tel:") -> {
                                        dialPhoneSafely(ctx, url.removePrefix("tel:"))
                                        true
                                    }
                                    url.startsWith("tmap://") || url.startsWith("kakaomap://") ||
                                        url.startsWith("kakaonavi://") || url.startsWith("nmap://") -> {
                                        try {
                                            ctx.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).apply {
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            })
                                        } catch (_: Exception) {
                                            val nameParam = request.url.getQueryParameter("name")
                                                ?: request.url.getQueryParameter("q")
                                                ?: request.url.getQueryParameter("query")
                                                ?: ""
                                            if (nameParam.isNotBlank()) {
                                                launchExternalNavApp(ctx, "naver", nameParam)
                                            } else {
                                                Toast.makeText(ctx, "내비게이션 앱이 설치되어 있지 않습니다.", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                        true
                                    }
                                    else -> false
                                }
                            }
                        }
                        loadUrl("file:///android_asset/guard_map.html")
                        webViewRef = this
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
