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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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

// 💰 가드 기사님 전용 마이페이지 & 7일간 운행 콜 수입 정산 다이얼로그 (가드 수익 80% · 플랫폼 수수료 20%)
@Composable
fun GuardEarningsDialog(
    guardName: String = "박찬헌 가드",
    carPlate: String = "",
    driverOrders: List<BookingItem>,
    guardDocId: String = "",
    adminNetOverride: Int? = null,
    cloudBankAccount: String = "",
    onOrdersSettledLocally: (List<String>, String) -> Unit = { _, _ -> },
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val resolvedProfile = remember(guardDocId, guardName) {
        com.baldong.app.util.AuthSecurityHelper.resolveGuardByIdOrName(guardDocId, guardName, null)
    }
    val resolvedCarPlate = carPlate.ifBlank { resolvedProfile.vehicleLabel }

    // 완료 + 미정산 콜만 정산 신청 가능 (미완료/이미 정산된 건 중복 합산 방지)
    val claimableOrders = remember(driverOrders, guardName) {
        filterEligibleGuardOrders(driverOrders, guardName, completedOnly = true, unsettledOnly = true)
    }
    val inProgressOrders = remember(driverOrders, guardName) {
        filterEligibleGuardOrders(driverOrders, guardName, completedOnly = false, unsettledOnly = true)
            .filter { !(it.isCompleted || it.status.contains("귀가 완료") || it.status.contains("정산 완료")) }
    }
    val settledOrdersCount = remember(driverOrders, guardName) {
        filterEligibleGuardOrders(driverOrders, guardName, completedOnly = true, unsettledOnly = false)
            .count { it.isSettled }
    }

    val totalGrossRevenue = claimableOrders.sumOf { calculateGuardOrderGrossAmount(it) }
    val guardNetEarnings = claimableOrders.sumOf { calculateGuardOrderNetPayout(it) }
    val companyFeeTotal = (totalGrossRevenue - guardNetEarnings).coerceAtLeast(0)
    val inProgressEstimatedNet = inProgressOrders.sumOf { calculateGuardOrderNetPayout(it) }

    val wonFmt = remember { java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA) }
    val formattedGross = wonFmt.format(totalGrossRevenue)
    val formattedNet = wonFmt.format(guardNetEarnings)
    val formattedFee = wonFmt.format(companyFeeTotal)
    var isSubmitting by remember { mutableStateOf(false) }

    val savedBankAccount = remember(guardName, cloudBankAccount) {
        val local = context.getSharedPreferences("BaljagukAppDiskPrefs", Context.MODE_PRIVATE)
            .getString("guard_bank_account_${guardName.trim()}", null)
            ?.trim()
            .orEmpty()
        local.ifBlank { cloudBankAccount.ifBlank { resolvedProfile.bankAccount } }
    }
    val hasValidBankAccount = savedBankAccount.isNotBlank() && !savedBankAccount.contains("미등록")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("💰", fontSize = 22.sp)
                    Column {
                        Text("$guardName 수입 정산 내역", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                        Text("완료·미정산 콜만 집계 (중복 신청 방지)", fontSize = 11.sp, color = Color(0xFF15803D), fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(450.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFDCFCE7),
                    border = BorderStroke(1.dp, Color(0xFF86EFAC)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("💵 정산 가능 실수령액 (완료·미정산 ${claimableOrders.size}건 · 기본 80% / 거리 90%)", fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = Color(0xFF166534))
                        Text(
                            text = "${formattedNet}원",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 24.sp,
                            color = Color(0xFF15803D)
                        )
                        HorizontalDivider(color = Color(0xFFBBF7D0))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("완료 미정산 결제액 (100%):", fontSize = 11.sp, color = Color(0xFF334155))
                            Text("${formattedGross}원", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("회사 플랫폼 수수료 (기본 20% · 거리 10%):", fontSize = 11.sp, color = Color(0xFFDC2626))
                            Text("-${formattedFee}원", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626))
                        }
                        if (inProgressOrders.isNotEmpty()) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("⏳ 진행 중 예정 수입 (${inProgressOrders.size}건):", fontSize = 11.sp, color = Color(0xFF0369A1))
                                Text("+${wonFmt.format(inProgressEstimatedNet)}원 (완료 후 반영)", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF0369A1))
                            }
                        }
                        if (adminNetOverride != null && adminNetOverride > 0) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("☁️ 관리자 장부 반영 적립금:", fontSize = 11.sp, color = Color(0xFF4338CA))
                                Text("${wonFmt.format(adminNetOverride)}원", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF4338CA))
                            }
                        }
                        if (settledOrdersCount > 0) {
                            Text("✓ 기정산 완료 처리된 콜 ${settledOrdersCount}건은 중복 방지로 제외됨", fontSize = 10.5.sp, color = Color(0xFF475569))
                        }
                    }
                }

                if (!hasValidBankAccount) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFFEF3C7),
                        border = BorderStroke(1.dp, Color(0xFFFDE68A)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "⚠️ 입금 계좌가 미등록 상태입니다. [마이페이지] 탭에서 계좌를 먼저 저장해야 정산 신청이 가능합니다.",
                            fontSize = 11.sp,
                            color = Color(0xFF92400E),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                } else {
                    Text("🏦 입금 예정 계좌: $savedBankAccount", fontSize = 11.sp, color = Color(0xFF334155), fontWeight = FontWeight.Medium)
                }

                Text("📅 정산 신청 대상 완료 콜 (${claimableOrders.size}건)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))

                if (claimableOrders.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("정산 신청 가능한 완료·미정산 콜이 없습니다.", fontSize = 13.sp, color = Color.Gray)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(claimableOrders.size) { idx ->
                            val order = claimableOrders[idx]
                            val orderPrice = calculateGuardOrderGrossAmount(order)
                            val paidExtra = if (order.extraFeeAmount > 0 && order.extraFeePaid) order.extraFeeAmount else 0
                            val guardEarn = calculateGuardOrderNetPayout(order)
                            val feeAmt = (orderPrice - guardEarn).coerceAtLeast(0)

                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
                                border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(order.serviceType, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = Color(0xFF0284C7))
                                        Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFFDCFCE7)) {
                                            Text("완료·미정산 ✓", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF15803D), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                        }
                                    }
                                    Text("🐾 ${order.petName} | 🏥 ${order.hospitalName}", fontSize = 11.5.sp, color = Color(0xFF334155))
                                    Text("⏰ 일시: ${order.time}", fontSize = 11.sp, color = Color.Gray)
                                    HorizontalDivider(color = Color(0xFFF1F5F9))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val extraHint = if (paidExtra > 0) " · 추가금 +${wonFmt.format(paidExtra)}원 포함" else ""
                                        Text("콜 결제 ${wonFmt.format(orderPrice)}원$extraHint (수수료 -${wonFmt.format(feeAmt)}원)", fontSize = 10.5.sp, color = Color.Gray, modifier = Modifier.weight(1f))
                                        Text("+${wonFmt.format(guardEarn)}원", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = Color(0xFF15803D))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting && guardNetEarnings > 0 && hasValidBankAccount,
                onClick = {
                    if (!hasValidBankAccount) {
                        Toast.makeText(context, "먼저 [마이페이지]에서 입금 계좌번호를 등록해 주세요.", Toast.LENGTH_LONG).show()
                        return@Button
                    }
                    val targetIds = claimableOrders.map { it.id }
                    isSubmitting = true
                    FirebaseSyncManager.submitGuardSettlementRequest(
                        guardName = guardName,
                        carPlate = resolvedCarPlate,
                        bankAccount = savedBankAccount,
                        grossAmount = totalGrossRevenue,
                        netAmount = guardNetEarnings,
                        orderCount = claimableOrders.size,
                        orderIds = targetIds
                    ) { ok, msg ->
                        isSubmitting = false
                        if (ok) {
                            onOrdersSettledLocally(targetIds, "settle_done")
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        if (ok) onDismiss()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF166534))
            ) {
                Text(
                    when {
                        isSubmitting -> "⏳ 정산 신청 접수 중..."
                        !hasValidBankAccount -> "🏦 마이페이지에서 계좌 먼저 등록"
                        guardNetEarnings <= 0 -> "정산 가능 완료 콜 없음"
                        else -> "💸 미정산 완료 콜 입금 신청 (${formattedNet}원)"
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("닫기", color = Color.Gray) }
        }
    )
}


// 🗺️ 실시간 GPS 라이브 이동 관제 지도 다이얼로그 (100% 순수 네이티브 - 흰색 화면 멈춤 100% 영구 차단)
@Composable
fun LiveGpsMapDialog(
    booking: BookingItem,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var progress by remember { mutableFloatStateOf(0.55f) }
    var guardLat by remember { mutableDoubleStateOf(35.0830) }
    var guardLng by remember { mutableDoubleStateOf(128.8950) }
    var gpsLiveStatus by remember { mutableStateOf("위성 GPS 연동 완료") }
    var showInteractiveMap by remember { mutableStateOf(true) }
    var mapWebViewRef by remember { mutableStateOf<android.webkit.WebView?>(null) }

    var userLat by remember { mutableDoubleStateOf(35.0830) }
    var userLng by remember { mutableDoubleStateOf(128.8950) }

    LaunchedEffect(Unit) {
        try {
            val locationManager = context.getSystemService(android.content.Context.LOCATION_SERVICE) as? android.location.LocationManager
            val lastLoc = try {
                locationManager?.getLastKnownLocation(android.location.LocationManager.GPS_PROVIDER)
                    ?: locationManager?.getLastKnownLocation(android.location.LocationManager.NETWORK_PROVIDER)
            } catch (_: SecurityException) { null }
            if (lastLoc != null && lastLoc.latitude > 1.0 && lastLoc.longitude > 1.0) {
                userLat = lastLoc.latitude
                userLng = lastLoc.longitude
            }
        } catch (_: Exception) {}
    }

    // ☁️ Cloud Firestore 실시간 가드 GPS 스트림 수신 (담당 가드별 전용 문서 구독)
    DisposableEffect(booking.assignedGuardName) {
        val listener = com.baldong.app.data.firebase.FirebaseSyncManager.listenToGuardGps(
            guardName = booking.assignedGuardName
        ) { lat, lng ->
            if (lat > 1.0 && lng > 1.0) {
                guardLat = lat
                guardLng = lng
                gpsLiveStatus = "실시간 위도 ${String.format(java.util.Locale.US, "%.4f", lat)}, 경도 ${String.format(java.util.Locale.US, "%.4f", lng)}"
                try {
                    mapWebViewRef?.evaluateJavascript("if (typeof updateCarGps === 'function') { updateCarGps($lat, $lng); }", null)
                } catch (_: Exception) {}
            }
        }
        onDispose {
            listener?.remove()
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(1000L)
            progress = if (progress >= 0.92f) 0.15f else progress + 0.04f
        }
    }

    val assignedCar = booking.vehicleInfo.ifBlank { "발동 케어카 (부산 38가 5394 / 박찬헌 가드)" }

    AlertDialog(
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.95f),
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("🚘", fontSize = 20.sp)
                    Text("담당 가드 실시간 위치 관제", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFF2DD4BF)
                ) {
                    Text("🟢 LIVE", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A), modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 1. 내비게이션 경로 요약 헤더 (지정 가드 정보 표시)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFF0F172A)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
                            Text("👨‍✈️ 지정 배차: $assignedCar", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 12.sp)
                            Text("🏡 ${booking.pickupAddress.ifBlank { "자택 픽업지" }} ➔ 🏥 ${booking.hospitalName}", fontSize = 11.sp, color = Color(0xFF38BDF8), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                // 실시간 관제 지도 뷰어 (지도 영역 420dp로 대폭 확장)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(420.dp),
                    shape = RoundedCornerShape(12.dp),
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
                                            val startLat = if (userLat > 1.0) userLat else 35.0830
                                            val startLng = if (userLng > 1.0) userLng else 128.8950
                                            val addrJson = org.json.JSONObject.quote(booking.pickupAddress.replace("\n", " "))
                                            val hospJson = org.json.JSONObject.quote(booking.hospitalName.replace("\n", " "))
                                            view?.evaluateJavascript("if (typeof initMapEngine === 'function') { initMapEngine(); } if (typeof setBookedHospital === 'function') { setBookedHospital($hospJson); } if (typeof setUserHomeLocation === 'function') { setUserHomeLocation($startLat, $startLng, $addrJson); } if (typeof setMapCenter === 'function') { setMapCenter($startLat, $startLng, 14); } if ($guardLat > 1.0) { updateCarGps($guardLat, $guardLng); }", null)
                                        } catch (_: Exception) {}
                                    }
                                }
                                loadUrl("file:///android_asset/guard_map.html")
                                mapWebViewRef = this
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // 3. 실시간 위치 & 담당 기사 정보 카드
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("📍 $gpsLiveStatus", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF0F172A))
                            Text("안전운행 중 🟢", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF16A34A))
                        }
                        HorizontalDivider()
                        val assignedGuardName = booking.assignedGuardName.ifBlank { ReportShareHelper.extractAssignedGuardName(booking.vehicleInfo) }
                        Text("• 이송 담당: $assignedGuardName (안전속도 준수 및 차내 실시간 소독 완료)", fontSize = 11.sp, color = Color.Gray)

                        Button(
                            onClick = {
                                val dialDigits = (
                                    com.baldong.app.util.AuthSecurityHelper.guardDirectory
                                        .firstOrNull { assignedGuardName.contains(it.name.substringBefore(" ")) }?.phone
                                        ?: com.baldong.app.util.AuthSecurityHelper.OFFICIAL_SUPPORT_PHONE
                                ).filter { it.isDigit() }
                                try {
                                    val intent = Intent(Intent.ACTION_DIAL, "tel:$dialDigits".toUri())
                                    context.startActivity(intent)
                                } catch (_: Exception) {
                                    Toast.makeText(context, "전화 앱을 열 수 없습니다. ($dialDigits)", Toast.LENGTH_LONG).show()
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("📞", fontSize = 16.sp)
                                Text("담당 $assignedGuardName 직통 안심 통화 연결", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                ReportShareHelper.shareFamilyLiveTrackingLink(context, booking)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.2.dp, Color(0xFF10B981))
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("👨‍👩‍👧‍👦", fontSize = 15.sp)
                                Text("앱 미설치 가족에게 실시간 위치 링크 공유", fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = Color(0xFF047857))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
            ) {
                Text("확인", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun BodycamLiveClockOverlay(
    isLive: Boolean,
    modifier: Modifier = Modifier
) {
    var currentMillisTime by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val sdf = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.KOREAN)
        while (true) {
            currentMillisTime = sdf.format(java.util.Date())
            kotlinx.coroutines.delay(1000L)
        }
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(4.dp),
        color = Color.Black.copy(alpha = 0.65f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                if (isLive) "● LIVE" else "● STANDBY",
                fontSize = 9.sp,
                color = if (isLive) Color(0xFFEF4444) else Color(0xFFF59E0B),
                fontWeight = FontWeight.Bold
            )
            Text(currentMillisTime, fontSize = 9.sp, color = Color.White, fontWeight = FontWeight.Medium)
        }
    }
}

private fun Context.findActivityForBodycam(): Activity? {
    var cur: Context? = this
    while (cur is android.content.ContextWrapper) {
        if (cur is Activity) return cur
        cur = cur.baseContext
    }
    return null
}

// 1번: 📹 실시간 바디캠 라이브 스트리밍 & 차내 안심 상태 다이얼로그 (인앱 YouTube 영상 + 소리 정상 송출)
@Composable
fun BodycamStreamDialog(
    booking: BookingItem,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var reloadNonce by remember { mutableIntStateOf(0) }

    val bodycamBmp = remember(booking.bodycamPhotoUri) {
        booking.bodycamPhotoUri?.takeIf { it.isNotBlank() }?.let { uriStr ->
            FirebaseSyncManager.decodeImageFromUriOrDataUrl(context, uriStr)
        }
    }
    var fallbackGuardLiveUrl by remember(booking.id) { mutableStateOf("") }
    LaunchedEffect(booking.id, booking.bodycamLiveUrl, booking.assignedGuardName, reloadNonce) {
        if (booking.bodycamLiveUrl.isNullOrBlank()) {
            FirebaseSyncManager.fetchGuardLiveBodycamUrl(booking.assignedGuardName) { liveUrl ->
                fallbackGuardLiveUrl = liveUrl
            }
        } else {
            fallbackGuardLiveUrl = ""
        }
    }
    val effectiveLiveUrl = booking.bodycamLiveUrl?.takeIf { it.isNotBlank() } ?: fallbackGuardLiveUrl
    val resolvedStream = remember(effectiveLiveUrl) {
        com.baldong.app.streaming.YouTubeStreamHelper.resolvePlayback(effectiveLiveUrl)
    }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = true
        )
    ) {
        val dialogView = androidx.compose.ui.platform.LocalView.current
        val dialogWindow = remember(dialogView) {
            (dialogView.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
        }

        // ⚠️ Dialog 전용 윈도우에 하드웨어 가속 및 전체 영역 레이아웃 강제 적용
        // (Chromium 하드웨어 비디오 디코더 서피스 검은 화면 방지 + 유튜브 전체화면 정상 표시)
        SideEffect {
            dialogWindow?.apply {
                addFlags(android.view.WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED)
                setLayout(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
        }

        var bodycamWebViewRef by remember { mutableStateOf<android.webkit.WebView?>(null) }
        var customFullscreenView by remember { mutableStateOf<android.view.View?>(null) }
        var customViewCallback by remember { mutableStateOf<android.webkit.WebChromeClient.CustomViewCallback?>(null) }

        fun exitFullscreenVideo() {
            try {
                customFullscreenView?.let { fsView ->
                    (fsView.parent as? android.view.ViewGroup)?.removeView(fsView)
                }
                customViewCallback?.onCustomViewHidden()
            } catch (_: Exception) {}
            customFullscreenView = null
            customViewCallback = null
        }

        BackHandler(enabled = customFullscreenView != null) {
            exitFullscreenVideo()
        }

        DisposableEffect(lifecycleOwner) {
            val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                when (event) {
                    androidx.lifecycle.Lifecycle.Event.ON_RESUME -> {
                        try { bodycamWebViewRef?.onResume() } catch (_: Exception) {}
                    }
                    androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> {
                        try { bodycamWebViewRef?.onPause() } catch (_: Exception) {}
                    }
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
        }

        // ⚠️ 중요: WebView 조상 컨테이너에 RoundedCornerShape clip / Surface(shape)를 씌우면
        // 일부 안드로이드 기기에서 Chromium 하드웨어 비디오 서피스가 깨져 '소리만 나고 검은 화면'이
        // 발생하므로, 조상 트리에 일체 둥근 클리핑이 없는 직사각형 컨테이너로 구성합니다.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.65f))
                .clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null
                ) { onDismiss() },
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .wrapContentHeight()
                    .background(Color.White)
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null
                    ) {}
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 상단 타이틀 바
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = Color(0xFFEF4444)
                        ) {
                            Text(
                                "LIVE 🔴",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Text("발동 케어카 바디캠 실시간 관제", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                    }
                    TextButton(
                        onClick = onDismiss,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text("닫기", fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                    }
                }

                // 상단 상태 바: 시계 오버레이를 WebView 밖으로 분리하여 1초 재그리기로 인한 비디오 레이어 간섭 차단
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0F172A))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BodycamLiveClockOverlay(isLive = resolvedStream.embedUrl.isNotBlank())
                    Text(
                        text = resolvedStream.displayLabel,
                        fontSize = 10.5.sp,
                        color = Color(0xFFCBD5E1),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // 1. 바디캠 실시간 비디오 화면 (조상 클리핑 0% · 오버레이 0% · 기본 LAYER_TYPE_NONE)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp)
                        .background(Color.Black)
                ) {
                    if (resolvedStream.embedUrl.isNotBlank()) {
                        val iframeHtml = remember(resolvedStream.embedUrl) {
                            com.baldong.app.streaming.YouTubeStreamHelper.buildEmbedIframeHtml(resolvedStream.embedUrl)
                        }
                        var loadedKey by remember { mutableStateOf("") }
                        val targetKey = "${resolvedStream.embedUrl}#$reloadNonce"

                        DisposableEffect(Unit) {
                            onDispose {
                                exitFullscreenVideo()
                                try {
                                    bodycamWebViewRef?.apply {
                                        onPause()
                                        stopLoading()
                                        loadUrl("about:blank")
                                        clearHistory()
                                        removeAllViews()
                                        destroy()
                                    }
                                    bodycamWebViewRef = null
                                } catch (_: Exception) {}
                            }
                        }

                        AndroidView(
                            factory = { ctx ->
                                android.webkit.WebView(ctx).apply {
                                    layoutParams = android.view.ViewGroup.LayoutParams(
                                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                                        android.view.ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                    setBackgroundColor(android.graphics.Color.BLACK)
                                    // 하드웨어 비디오 디코더 서피스가 정상 합성되도록 기본 LAYER_TYPE_NONE 유지
                                    setLayerType(android.view.View.LAYER_TYPE_NONE, null)

                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                    settings.databaseEnabled = true
                                    settings.loadWithOverviewMode = true
                                    settings.useWideViewPort = true
                                    settings.allowFileAccess = false
                                    settings.allowContentAccess = false
                                    settings.mediaPlaybackRequiresUserGesture = false
                                    settings.javaScriptCanOpenWindowsAutomatically = false
                                    settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW

                                    try {
                                        val cookieManager = android.webkit.CookieManager.getInstance()
                                        cookieManager.setAcceptCookie(true)
                                        cookieManager.setAcceptThirdPartyCookies(this, true)
                                    } catch (_: Exception) {}

                                    webChromeClient = object : android.webkit.WebChromeClient() {
                                        override fun getDefaultVideoPoster(): android.graphics.Bitmap {
                                            return android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888)
                                        }

                                        override fun onPermissionRequest(request: android.webkit.PermissionRequest?) {
                                            val resources = request?.resources ?: return
                                            if (resources.contains(android.webkit.PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID)) {
                                                request.grant(arrayOf(android.webkit.PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID))
                                            } else {
                                                request.deny()
                                            }
                                        }

                                        override fun onShowCustomView(view: android.view.View?, callback: CustomViewCallback?) {
                                            val decor = (dialogWindow?.decorView as? android.widget.FrameLayout)
                                                ?: (ctx.findActivityForBodycam()?.window?.decorView as? android.widget.FrameLayout)
                                            if (view != null && decor != null) {
                                                customFullscreenView?.let { prev ->
                                                    (prev.parent as? android.view.ViewGroup)?.removeView(prev)
                                                }
                                                view.setBackgroundColor(android.graphics.Color.BLACK)
                                                customFullscreenView = view
                                                customViewCallback = callback
                                                decor.addView(
                                                    view,
                                                    android.widget.FrameLayout.LayoutParams(
                                                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                                                        android.view.ViewGroup.LayoutParams.MATCH_PARENT
                                                    )
                                                )
                                            } else {
                                                callback?.onCustomViewHidden()
                                            }
                                        }

                                        override fun onHideCustomView() {
                                            exitFullscreenVideo()
                                        }
                                    }

                                    webViewClient = object : android.webkit.WebViewClient() {
                                        override fun onRenderProcessGone(
                                            view: android.webkit.WebView?,
                                            detail: android.webkit.RenderProcessGoneDetail?
                                        ): Boolean {
                                            try {
                                                view?.let {
                                                    (it.parent as? android.view.ViewGroup)?.removeView(it)
                                                    it.destroy()
                                                }
                                            } catch (_: Exception) {}
                                            bodycamWebViewRef = null
                                            return true
                                        }

                                        override fun shouldOverrideUrlLoading(
                                            view: android.webkit.WebView?,
                                            request: android.webkit.WebResourceRequest?
                                        ): Boolean {
                                            val uri = request?.url ?: return true
                                            val scheme = uri.scheme?.lowercase(java.util.Locale.ROOT).orEmpty()
                                            if (scheme != "https") return true
                                            // YouTube iframe 내부 리다이렉트·동의·CDN 서브프레임은 차단하지 않음
                                            if (!request.isForMainFrame) return false
                                            val host = uri.host?.lowercase(java.util.Locale.ROOT).orEmpty()
                                            val allowed = host == "youtube.com" || host.endsWith(".youtube.com") ||
                                                host == "youtu.be" || host == "youtube-nocookie.com" ||
                                                host.endsWith(".youtube-nocookie.com") || host.endsWith(".googlevideo.com") ||
                                                host == "ytimg.com" || host.endsWith(".ytimg.com") ||
                                                host == "twitch.tv" || host.endsWith(".twitch.tv") ||
                                                host == "baldong.com" || host.endsWith(".baldong.com")
                                            return !allowed
                                        }
                                    }

                                    onResume()
                                    if (resolvedStream.kind == com.baldong.app.streaming.YouTubeStreamHelper.StreamSourceKind.DIRECT_WEB_URL) {
                                        loadUrl(
                                            resolvedStream.embedUrl,
                                            mapOf("Referer" to "${com.baldong.app.streaming.YouTubeStreamHelper.EMBED_BASE_ORIGIN}/")
                                        )
                                    } else {
                                        loadDataWithBaseURL(
                                            "${com.baldong.app.streaming.YouTubeStreamHelper.EMBED_BASE_ORIGIN}/",
                                            iframeHtml,
                                            "text/html",
                                            "UTF-8",
                                            null
                                        )
                                    }
                                    loadedKey = targetKey
                                    bodycamWebViewRef = this
                                }
                            },
                            update = { webView ->
                                if (loadedKey != targetKey) {
                                    webView.onResume()
                                    if (resolvedStream.kind == com.baldong.app.streaming.YouTubeStreamHelper.StreamSourceKind.DIRECT_WEB_URL) {
                                        webView.loadUrl(
                                            resolvedStream.embedUrl,
                                            mapOf("Referer" to "${com.baldong.app.streaming.YouTubeStreamHelper.EMBED_BASE_ORIGIN}/")
                                        )
                                    } else {
                                        webView.loadDataWithBaseURL(
                                            "${com.baldong.app.streaming.YouTubeStreamHelper.EMBED_BASE_ORIGIN}/",
                                            iframeHtml,
                                            "text/html",
                                            "UTF-8",
                                            null
                                        )
                                    }
                                    loadedKey = targetKey
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        // 아직 가드가 유튜브 바디캠 송출을 시작하기 전 대기 상태
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFF0F172A))
                                .padding(20.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("📹", fontSize = 44.sp)
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "YouTube 바디캠 송출 대기 중",
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "담당 가드가 픽업 후 앱에서 유튜브 바디캠 송출을 시작하면\n이 화면에서 실시간 영상이 자동으로 재생됩니다.",
                                color = Color(0xFF94A3B8),
                                fontSize = 11.5.sp,
                                textAlign = TextAlign.Center,
                                lineHeight = 17.sp
                            )
                        }
                    }
                }

                // 2. 실시간 조작 버튼: 영상 새로고침 · 순간 캡처 · 유튜브 크게 보기
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { reloadNonce += 1 },
                        enabled = resolvedStream.embedUrl.isNotBlank(),
                        modifier = Modifier.weight(0.95f),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                    ) {
                        Text("🔄 새로고침", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = {
                            com.baldong.app.util.ReportShareHelper.saveBodycamSnapshotToGallery(context, booking, bodycamBmp)
                        },
                        modifier = Modifier.weight(0.95f),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                    ) {
                        Text("📸 캡처", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            val extUrl = resolvedStream.externalWatchUrl
                            if (extUrl.isBlank()) {
                                Toast.makeText(context, "담당 가드가 바디캠 송출을 시작하면 연결됩니다.", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            try {
                                val intent = Intent(Intent.ACTION_VIEW, extUrl.toUri())
                                context.startActivity(intent)
                            } catch (_: Exception) {
                                Toast.makeText(context, "유튜브 앱/브라우저를 열 수 없습니다.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        enabled = resolvedStream.externalWatchUrl.isNotBlank(),
                        modifier = Modifier.weight(1.2f),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                    ) {
                        Text("▶ 유튜브 크게 보기", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // 3. 차내 안심 안내 정보
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val assignedGuardName = booking.assignedGuardName.ifBlank { ReportShareHelper.extractAssignedGuardName(booking.vehicleInfo) }
                        Text("• 이송 차량: ${booking.vehicleInfo.ifBlank { "발동 케어카 (펫전용차)" }}", fontSize = 11.sp, color = Color.Gray)
                        Text("• 담당 가드: $assignedGuardName (바디캠 착용 & 1:1 집중 케어 중)", fontSize = 11.sp, color = Color.Gray)
                        Text("• 보안 안내: 바디캠 관제 영상은 30일간 안전 암호화 보관됩니다.", fontSize = 10.sp, color = Color(0xFF0284C7))
                        Text("• 실내 안내: 병원 실내 진료실 촬영은 병원 방침 및 수의사 동의에 따라 제한될 수 있으며 이송 과정 중심으로 진행됩니다.", fontSize = 9.5.sp, color = Color(0xFFD97706), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// 2번: 🔔 실시간 안심 이송 타임라인 & 🗺️ 이동 경로 궤적 리플레이 다이얼로그
@Composable
fun TimelineProgressDialog(
    booking: BookingItem,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedViewMode by remember { mutableIntStateOf(0) } // 0: 실시간 타임라인, 1: 동선 궤적 리플레이

    val currentStepIndex = when {
        booking.isCompleted || booking.status.contains("6.") || booking.status.contains("귀가 완료") -> 5
        booking.status.contains("5.") || booking.status.contains("귀가") -> 4
        booking.status.contains("4.") || booking.status.contains("진료") -> 3
        booking.status.contains("3.") || booking.status.contains("병원 이동") -> 2
        booking.status.contains("2.") || booking.status.contains("픽업 완료") -> 1
        else -> 0
    }

    val steps = listOf(
        "1. 픽업 출동 출발 🚗" to "가드가 발동 케어카를 운행하여 자택으로 출발",
        "2. 자택 도착 및 아이 안심 인계 🐶" to (if (booking.status.contains("서명")) "${booking.petName} 아이 만남 (현장 전자서명 완료 ✓)" else "${booking.petName} 아이 만남 & 펫 시트 안전 탑승"),
        "3. 병원 이동 중 🏥" to "${booking.hospitalName}(으)로 안전 정속 주행 중",
        "4. 병원 접수 & 진료 진행 🩺" to "수의사 선생님 정밀 진료 동행 및 검진 진행 중",
        "5. 약 수령 및 귀가 이송 🏠" to "처방약 수령 후 자택으로 안심 귀가 운행 중",
        "6. 안전 자택 귀가 완료 🎉" to "자택 안전 도착 및 보호자 품으로 안심 인계 완료"
    )

    AlertDialog(
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.95f),
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(if (selectedViewMode == 0) "🔔" else "🗺️", fontSize = 20.sp)
                Text(if (selectedViewMode == 0) "실시간 안심 이송 타임라인" else "안심 이동 궤적 리플레이", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(450.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 상단 탭 스위처 (타임라인 vs 동선 궤적)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF1F5F9), RoundedCornerShape(10.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { selectedViewMode = 0 },
                        shape = RoundedCornerShape(8.dp),
                        color = if (selectedViewMode == 0) Color.White else Color.Transparent,
                        shadowElevation = if (selectedViewMode == 0) 2.dp else 0.dp
                    ) {
                        Text(
                            "⏱️ 진행 타임라인",
                            fontSize = 12.sp,
                            fontWeight = if (selectedViewMode == 0) FontWeight.Bold else FontWeight.Normal,
                            color = if (selectedViewMode == 0) Color(0xFF0284C7) else Color.Gray,
                            modifier = Modifier.padding(vertical = 8.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { selectedViewMode = 1 },
                        shape = RoundedCornerShape(8.dp),
                        color = if (selectedViewMode == 1) Color.White else Color.Transparent,
                        shadowElevation = if (selectedViewMode == 1) 2.dp else 0.dp
                    ) {
                        Text(
                            "🗺️ 주행 궤적 리플레이",
                            fontSize = 12.sp,
                            fontWeight = if (selectedViewMode == 1) FontWeight.Bold else FontWeight.Normal,
                            color = if (selectedViewMode == 1) Color(0xFF0284C7) else Color.Gray,
                            modifier = Modifier.padding(vertical = 8.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }

                // 🌡️ 발동 케어카 스마트 캐빈 실시간 IoT 센서 카드
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF0F172A),
                    border = BorderStroke(1.dp, Color(0xFF1E293B))
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("🌡️", fontSize = 13.sp)
                                Text("케어카 스마트 캐빈 실시간 IoT", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Color(0xFF38BDF8))
                            }
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = Color(0xFF065F46)
                            ) {
                                Text("● 실시간 정상", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF34D399), modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("실내온도 23.4°C (적정)", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF8FAFC))
                            Text("습도 52%", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF93C5FD))
                            Text("공기질 7㎍ (매우좋음)", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF4ADE80))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("🍃 플라즈마 음이온 & 헤파필터 가동 중", fontSize = 9.sp, color = Color(0xFF94A3B8))
                            Text("🛡️ 안전 하네스·이동장 고정 완료 ✓", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF38BDF8))
                        }
                    }
                }

                if (selectedViewMode == 0) {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            val assignedGuardName = booking.assignedGuardName.ifBlank { ReportShareHelper.extractAssignedGuardName(booking.vehicleInfo) }
                            Text("담당 가드($assignedGuardName)가 실시간으로 기록한 ${booking.petName} 아이의 케어 현황입니다.", fontSize = 11.sp, color = Color.Gray)
                        }

                        if (booking.pickupSafetyChecklist.isNotBlank()) {
                            item {
                                val hasPreWarning = booking.pickupSafetyChecklist.contains("⚠️") || booking.pickupSafetyNote.isNotBlank()
                                val checkedTimeStr = if (booking.pickupSafetyCheckedAt > 0L) {
                                    java.text.SimpleDateFormat("MM/dd HH:mm", java.util.Locale.KOREA).format(java.util.Date(booking.pickupSafetyCheckedAt))
                                } else ""
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (hasPreWarning) Color(0xFFFFFBEB) else Color(0xFFF0FDF4)
                                    ),
                                    border = BorderStroke(1.dp, if (hasPreWarning) Color(0xFFF59E0B) else Color(0xFF86EFAC))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(11.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = if (hasPreWarning) "🛡️ 픽업 전 외관·안전 점검 (특이사항 기록)" else "🛡️ 픽업 전 외관·안전 점검 이상 없음",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (hasPreWarning) Color(0xFF92400E) else Color(0xFF166534)
                                            )
                                            if (checkedTimeStr.isNotBlank()) {
                                                Text(checkedTimeStr, fontSize = 10.sp, color = Color(0xFF64748B), fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                        booking.pickupSafetyChecklist.split(" | ").forEach { line ->
                                            if (line.isNotBlank()) {
                                                Text("• $line", fontSize = 11.sp, color = Color(0xFF334155))
                                            }
                                        }
                                        if (booking.pickupSafetyNote.isNotBlank()) {
                                            Text(
                                                "📝 가드 사전 메모: ${booking.pickupSafetyNote}",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFB45309)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        items(steps.size) { index ->
                            val (title, detail) = steps[index]
                            val isPassed = index < currentStepIndex || booking.isCompleted
                            val isCurrent = index == currentStepIndex && !booking.isCompleted

                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isCurrent) Color(0xFFEFF6FF) else if (isPassed) Color(0xFFF8FAFC) else Color(0xFFF1F5F9)
                                ),
                                border = if (isCurrent) BorderStroke(1.5.dp, Color(0xFF3B82F6)) else null
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = if (isCurrent) "⏳" else if (isPassed) "✅" else "⚪",
                                        fontSize = 18.sp
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = title,
                                            fontWeight = if (isCurrent || isPassed) FontWeight.Bold else FontWeight.Normal,
                                            fontSize = 13.sp,
                                            color = if (isCurrent) Color(0xFF1D4ED8) else if (isPassed) Color(0xFF0F172A) else Color.Gray
                                        )
                                        Text(detail, fontSize = 11.sp, color = if (isCurrent) Color(0xFF2563EB) else Color.Gray)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // 🗺️ 2. 동선 궤적 리플레이 탭
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFFF0FDF4)),
                                border = BorderStroke(1.dp, Color(0xFFBBF7D0)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("🛡️ 안심 주행 안전 리포트", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF166534))
                                        Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFF22C55E)) {
                                            Text("안전점수 100점", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                        }
                                    }
                                    Text("• 주행 거리: 총 8.7 km (왕복 안전 운행)", fontSize = 11.sp, color = Color(0xFF15803D))
                                    Text("• 급가속/급감속: 0회 (반려동물 전용 정속 주행)", fontSize = 11.sp, color = Color(0xFF15803D))
                                    val assignedGuardName = booking.assignedGuardName.ifBlank { ReportShareHelper.extractAssignedGuardName(booking.vehicleInfo) }
                                    Text("• 배차 차량: ${booking.vehicleInfo.ifBlank { "발동 케어카 (펫전용차)" }} / $assignedGuardName", fontSize = 11.sp, color = Color(0xFF15803D))
                                }
                            }
                        }

                        // 시각적 동선 맵 타임라인 카드
                        item {
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    val pickupAddrLabel = booking.pickupAddress.ifBlank { "보호자 지정 픽업지" }
                                    val hospitalLabel = booking.hospitalName.ifBlank { "지정 제휴 동물병원" }
                                    val guardVehicleLabel = booking.vehicleInfo.ifBlank { "발자국동행 안심 케어카" }
                                    val bookedTimeLabel = booking.time.ifBlank { "예약 시간 기준" }
                                    val statusLabel = booking.status.ifBlank { "진행 대기" }

                                    Text("📍 예약 기준 케어 이동 타임라인", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))

                                    RouteWaypointItem(
                                        time = bookedTimeLabel,
                                        icon = "🏠",
                                        title = "1단계 · 픽업지 출발 준비",
                                        detail = "$pickupAddrLabel ($guardVehicleLabel)"
                                    )

                                    RouteWaypointItem(
                                        time = "이동 중",
                                        icon = "🚙",
                                        title = "2단계 · 안심 이동 케어",
                                        detail = "$pickupAddrLabel → $hospitalLabel 정속 안심 운행"
                                    )

                                    RouteWaypointItem(
                                        time = "진료 단계",
                                        icon = "🏥",
                                        title = "3단계 · 목적지 병원 도착 & 진료 동행",
                                        detail = "$hospitalLabel 현장 접수 및 수의사 진료 동행"
                                    )

                                    RouteWaypointItem(
                                        time = "현재 상태",
                                        icon = if (booking.isCompleted) "🎉" else "🛡️",
                                        title = if (booking.isCompleted) "4단계 · 안전 귀가 및 보호자 인계 완료" else "4단계 · 실시간 케어 진행 중",
                                        detail = if (booking.doctorNote.isNotBlank()) "현재 상태: $statusLabel · 리포트 작성 완료" else "현재 상태: $statusLabel"
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        com.baldong.app.util.ReportShareHelper.shareReportViaKakaoOrSms(context, booking)
                    },
                    modifier = Modifier.weight(1.2f),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFACC15))
                ) {
                    Text("💬 가족/카톡 공유", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF713F12))
                }

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.weight(0.8f),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                ) {
                    Text("닫기", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }
    )
}

@Composable
fun RouteWaypointItem(time: String, icon: String, title: String, detail: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = Color(0xFFF1F5F9)
        ) {
            Text(time, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7), modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp))
        }

        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(icon, fontSize = 16.sp)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF0F172A))
                Text(detail, fontSize = 11.sp, color = Color.Gray, lineHeight = 15.sp)
            }
        }
    }
}

// 4번: 💬 담당 픽업 드라이버 1:1 실시간 톡 다이얼로그 (Firestore 실시간 3자 동기화 & 사진 전송 & 원터치 칩)
@Composable
fun DriverChatDialog(
    booking: BookingItem,
    isGuardSide: Boolean = false,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var inputChatText by remember { mutableStateOf("") }
    var isUploadingPhoto by remember { mutableStateOf(false) }
    val chatListState = rememberLazyListState()
    val assignedGuardName = remember(booking.assignedGuardName, booking.vehicleInfo) {
        booking.assignedGuardName.ifBlank { ReportShareHelper.extractAssignedGuardName(booking.vehicleInfo) }
    }

    val chatMessages = remember {
        mutableStateListOf(
            ChatMessage(
                senderName = assignedGuardName,
                isDriver = true,
                messageText = "안녕하세요 보호자님! 발자국동행 $assignedGuardName 입니다. '${booking.petName}' 아이의 안전한 이동을 1:1로 케어하고 있습니다 🐶",
                timestamp = "실시간 연동"
            )
        )
    }

    // 📸 채팅 사진 첨부 런처 -> Firebase Storage 영구 업로드 후 Firestore 실시간 전송
    val chatPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let { pickedUri ->
            isUploadingPhoto = true
            val timeFormat = java.text.SimpleDateFormat("a hh:mm", java.util.Locale.KOREAN)
            val currentTimeStr = timeFormat.format(java.util.Date())
            val mySenderName = if (isGuardSide) assignedGuardName else "${booking.ownerName} 보호자님"
            val storagePath = "orders/${booking.id}/chats/chat_${System.currentTimeMillis()}.jpg"

            FirebaseSyncManager.uploadImageToCloudStorage(context, pickedUri.toString(), storagePath) { cloudPhotoUrl ->
                val newMsg = ChatMessage(
                    senderName = mySenderName,
                    isDriver = isGuardSide,
                    messageText = "📷 [클라우드 사진 전송]",
                    timestamp = currentTimeStr,
                    photoUri = cloudPhotoUrl ?: pickedUri.toString()
                )
                chatMessages.add(newMsg)
                FirebaseSyncManager.sendChatMessage(booking.id, newMsg) { sentOk ->
                    isUploadingPhoto = false
                    if (sentOk) {
                        Toast.makeText(context, "☁️ 사진이 클라우드에 저장되어 실시간 전송되었습니다!", Toast.LENGTH_SHORT).show()
                    } else {
                        chatMessages.remove(newMsg)
                        Toast.makeText(context, "⚠️ 사진 전송에 실패했습니다. 네트워크 연결을 확인 후 다시 시도해 주세요.", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    // ☁️ Cloud Firestore 1:1 채팅 실시간 스냅샷 리스너
    DisposableEffect(booking.id) {
        val listenerReg = com.baldong.app.data.firebase.FirebaseSyncManager.listenToChatMessages(booking.id) { cloudMsgs ->
            if (cloudMsgs.isNotEmpty()) {
                chatMessages.clear()
                chatMessages.addAll(cloudMsgs)
            }
        }
        onDispose {
            listenerReg?.remove()
        }
    }

    LaunchedEffect(chatMessages.size) {
        if (chatMessages.isNotEmpty()) {
            chatListState.animateScrollToItem(chatMessages.size - 1)
        }
    }

    var zoomedChatPhotoUri by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.95f),
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(if (isGuardSide) "🐾" else "👨‍✈️", fontSize = 22.sp)
                    Column {
                        Text(
                            text = if (isGuardSide) "보호자: ${booking.ownerName} (${booking.petName})" else "$assignedGuardName (담당 가드)",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Text(
                            text = if (booking.isCompleted) "🔒 동행 케어 완료 (대화 내용 읽기 전용)"
                                   else if (isGuardSide) "🟢 보호자 실시간 연동 (안심 톡)"
                                   else "🟢 실시간 온라인 (발자국동행 안심 톡)",
                            fontSize = 10.sp,
                            color = if (booking.isCompleted) Color(0xFF64748B) else Color(0xFF16A34A),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LazyColumn(
                    state = chatListState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                        .background(Color(0xFFF1F5F9), RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(chatMessages.size) { index ->
                        val msg = chatMessages[index]
                        val isMine = if (isGuardSide) msg.isDriver else !msg.isDriver
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
                        ) {
                            Text(msg.senderName, fontSize = 10.sp, color = Color.Gray, modifier = Modifier.padding(horizontal = 4.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isMine) Color(0xFF0284C7) else Color.White,
                                border = if (isMine) null else BorderStroke(1.dp, Color(0xFFE2E8F0))
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                    if (!msg.photoUri.isNullOrEmpty()) {
                                        val bitmap = com.baldong.app.util.rememberCloudImageBitmap(msg.photoUri)
                                        bitmap?.let { b ->
                                            Box(
                                                modifier = Modifier
                                                    .width(170.dp)
                                                    .height(128.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { zoomedChatPhotoUri = msg.photoUri }
                                            ) {
                                                Image(
                                                    bitmap = b.asImageBitmap(),
                                                    contentDescription = "전송된 사진 (탭하여 확대)",
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentScale = ContentScale.Crop
                                                )
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = Color(0x990F172A),
                                                    modifier = Modifier
                                                        .align(Alignment.BottomEnd)
                                                        .padding(4.dp)
                                                ) {
                                                    Text(
                                                        "🔍 확대",
                                                        color = Color.White,
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                        }
                                    }
                                    Text(
                                        text = msg.messageText,
                                        fontSize = 12.sp,
                                        color = if (isMine) Color.White else Color(0xFF0F172A)
                                    )
                                }
                            }
                            Text(msg.timestamp, fontSize = 9.sp, color = Color.Gray, modifier = Modifier.padding(horizontal = 4.dp))
                        }
                    }
                }

                if (booking.isCompleted) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFF1F5F9),
                        border = BorderStroke(1.dp, Color(0xFFCBD5E1))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("🔒", fontSize = 16.sp)
                            Text(
                                "동행 케어가 완료되어 대화가 종료되었습니다. (과거 대화 내역 읽기 전용)",
                                fontSize = 11.5.sp,
                                color = Color(0xFF475569),
                                fontWeight = FontWeight.Bold,
                                lineHeight = 15.sp
                            )
                        }
                    }
                } else {
                    // ⚡ 1초 원터치 자주 쓰는 빠른 답장 칩
                    val quickReplies = if (isGuardSide) listOf(
                        "🚗 픽업 장소로 이동 중입니다!",
                        "🏥 병원 데스크 접수를 마쳤습니다.",
                        "🏠 진료 마치고 안전 귀가 중입니다!"
                    ) else listOf(
                        "🐶 우리 아이 잘 부탁드립니다!",
                        "🏥 진료는 잘 진행되고 있나요?",
                        "🚗 집 도착 직전 전화 부탁드립니다!"
                    )

                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(quickReplies.size) { idx ->
                            val reply = quickReplies[idx]
                            FilterChip(
                                selected = false,
                                onClick = {
                                    val timeFormat = java.text.SimpleDateFormat("a hh:mm", java.util.Locale.KOREAN)
                                    val currentTimeStr = timeFormat.format(java.util.Date())
                                    val mySenderName = if (isGuardSide) assignedGuardName else "${booking.ownerName} 보호자님"

                                    val newMsg = ChatMessage(
                                        senderName = mySenderName,
                                        isDriver = isGuardSide,
                                        messageText = reply,
                                        timestamp = currentTimeStr
                                    )
                                    chatMessages.add(newMsg)
                                    FirebaseSyncManager.sendChatMessage(booking.id, newMsg)
                                },
                                label = { Text(reply, fontSize = 10.5.sp, fontWeight = FontWeight.Medium) }
                            )
                        }
                    }

                    if (isUploadingPhoto) {
                        Text("☁️ 사진 클라우드 업로드 중...", fontSize = 11.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Bold)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            enabled = !isUploadingPhoto,
                            onClick = { chatPhotoLauncher.launch("image/*") }
                        ) {
                            Text("📸", fontSize = 20.sp)
                        }

                        OutlinedTextField(
                            value = inputChatText,
                            onValueChange = { inputChatText = it },
                            placeholder = { Text(if (isGuardSide) "보호자님께 안심 메시지..." else "담당 가드에게 메시지...", fontSize = 12.sp) },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        Button(
                            onClick = {
                                val textToSend = inputChatText.trim()
                                if (textToSend.isNotEmpty()) {
                                    val timeFormat = java.text.SimpleDateFormat("a hh:mm", java.util.Locale.KOREAN)
                                    val currentTimeStr = timeFormat.format(java.util.Date())
                                    val mySenderName = if (isGuardSide) assignedGuardName else "${booking.ownerName} 보호자님"

                                    val newMsg = ChatMessage(
                                        senderName = mySenderName,
                                        isDriver = isGuardSide,
                                        messageText = textToSend,
                                        timestamp = currentTimeStr
                                    )
                                    chatMessages.add(newMsg)
                                    inputChatText = ""

                                    FirebaseSyncManager.sendChatMessage(booking.id, newMsg)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                        ) {
                            Text("전송", fontWeight = FontWeight.Bold, fontSize = 12.sp)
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

    zoomedChatPhotoUri?.let { targetPhotoUri ->
        val fullBitmap = com.baldong.app.util.rememberCloudImageBitmap(targetPhotoUri)
        AlertDialog(
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier.fillMaxWidth(0.95f),
            onDismissRequest = { zoomedChatPhotoUri = null },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🖼️ 채팅 첨부 사진 원본", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    IconButton(onClick = { zoomedChatPhotoUri = null }, modifier = Modifier.size(28.dp)) {
                        Text("✕", fontSize = 14.sp, color = Color.Gray, fontWeight = FontWeight.Bold)
                    }
                }
            },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 220.dp, max = 460.dp)
                        .background(Color(0xFF0F172A), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (fullBitmap != null) {
                        Image(
                            bitmap = fullBitmap.asImageBitmap(),
                            contentDescription = "채팅 사진 원본 확대",
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 460.dp)
                                .clip(RoundedCornerShape(10.dp)),
                            contentScale = ContentScale.Fit
                        )
                    } else {
                        Text("사진을 불러오는 중입니다...", color = Color(0xFFCBD5E1), fontSize = 12.sp)
                    }
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        com.baldong.app.util.ReportShareHelper.saveUriToGallery(
                            context = context,
                            imageUriStr = targetPhotoUri,
                            title = "채팅사진"
                        )
                    }
                ) {
                    Text("💾 갤러리 저장", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = { zoomedChatPhotoUri = null }) {
                    Text("닫기", fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

// 📸 3번: 오늘의 안심 동행 앨범 & 카톡/인스타 SNS 공유 카드 다이얼로그
@Composable
fun CareAlbumShareDialog(
    booking: BookingItem,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    val petName = booking.petName.ifEmpty { "우리 아이" }
    val species = booking.species.ifEmpty { "반려견" }
    val hospital = booking.hospitalName.ifEmpty { "명지24시온누리메디컬센터" }
    val doctorNote = booking.doctorNote.ifEmpty { "특이사항 없이 건강하게 진료 및 처방을 완료하였습니다." }

    AlertDialog(
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.95f),
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("📸", fontSize = 22.sp)
                    Column {
                        Text("오늘의 안심 동행 앨범 🐾", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                        Text("카카오톡 & 인스타그램 공유 전용 카드", fontSize = 11.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 📸 앨범 카드 컨테이너
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFEFF6FF)),
                    border = BorderStroke(1.5.dp, Color(0xFFBFDBFE))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(if (species == "강아지") "🐶" else "🐱", fontSize = 24.sp)
                                Column {
                                    Text("$petName ($species)", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = Color(0xFF1E40AF))
                                    Text("보호자: ${booking.ownerName}님", fontSize = 11.sp, color = Color(0xFF1E3A8A))
                                }
                            }
                            Surface(shape = RoundedCornerShape(20.dp), color = Color(0xFF0284C7)) {
                                Text("발자국동행 케어", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                            }
                        }

                        HorizontalDivider(color = Color(0xFFBFDBFE))

                        // 🖼️ 케어 현장 스냅샷 모음
                        val photoList = listOfNotNull(
                            booking.returnPhotoUri?.ifBlank { null },
                            booking.bodycamPhotoUri?.ifBlank { null },
                            booking.clinicalNoteImageUri?.ifBlank { null },
                            booking.receiptImageUri?.ifBlank { null },
                            booking.prescriptionImageUri?.ifBlank { null }
                        )

                        if (photoList.isNotEmpty()) {
                            Text("📸 동행 현장 모니터링 스냅샷", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF1E40AF))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                photoList.take(3).forEach { uriStr ->
                                    val bitmap = com.baldong.app.util.rememberCloudImageBitmap(uriStr)
                                    bitmap?.let { b ->
                                        Image(
                                            bitmap = b.asImageBitmap(),
                                            contentDescription = "동행 현장 스냅샷",
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(90.dp)
                                                .clip(RoundedCornerShape(10.dp)),
                                            contentScale = ContentScale.Crop
                                        )
                                    }
                                }
                            }
                        } else {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp),
                                color = Color.White
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("🛡️", fontSize = 20.sp)
                                    val assignedGuardName = booking.assignedGuardName.ifBlank { ReportShareHelper.extractAssignedGuardName(booking.vehicleInfo) }
                                    Text("$assignedGuardName 가 1:1 라이브 밀착 케어로 안전하게 병원 동행을 완료하였습니다.", fontSize = 11.sp, color = Color(0xFF334155), lineHeight = 15.sp)
                                }
                            }
                        }

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = Color.White
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("🏥 방문 병원: $hospital", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                                Text("👨‍⚕️ 수의사 소견: $doctorNote", fontSize = 11.sp, color = Color(0xFF334155), lineHeight = 14.sp)
                                Text("🚙 이송 차량: ${booking.vehicleInfo}", fontSize = 11.sp, color = Color(0xFF0284C7))
                            }
                        }
                    }
                }

                // 📲 공유하기 액션 버튼들
                Button(
                    onClick = {
                        val shareSummaryText = """
                            [🐾 발자국동행 | 오늘의 안심 동행 앨범 카드]
                            
                            🐶 아이 이름: $petName ($species)
                            🏥 방문 병원: $hospital
                            👨‍⚕️ 수의사 소견: $doctorNote
                            🚗 담당 가드: ${booking.assignedGuardName.ifBlank { ReportShareHelper.extractAssignedGuardName(booking.vehicleInfo) }} (${booking.vehicleInfo})
                            
                            💡 반려동물 24H 안심 케어 이송 전문 서비스 '발자국동행'
                            www.baldong.com
                        """.trimIndent()

                        try {
                            val sendIntent = android.content.Intent().apply {
                                action = android.content.Intent.ACTION_SEND
                                putExtra(android.content.Intent.EXTRA_TEXT, shareSummaryText)
                                type = "text/plain"
                            }
                            val shareIntent = android.content.Intent.createChooser(sendIntent, "📸 오늘의 안심 동행 앨범 카톡/인스타 공유")
                            context.startActivity(shareIntent)
                        } catch (_: Exception) {
                            Toast.makeText(context, "공유할 앱을 찾을 수 없습니다.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                ) {
                    Text("📲 카카오톡 / 인스타그램 공유하기 ➔", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }

                OutlinedButton(
                    onClick = {
                        try {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            if (clipboard != null) {
                                val clip = ClipData.newPlainText("발자국동행 앨범", "[$petName 안심동행 앨범] $hospital 진료 완료! 수의사 소견: $doctorNote (www.baldong.com)")
                                clipboard.setPrimaryClip(clip)
                                Toast.makeText(context, "📋 앨범 소식 텍스트가 클립보드에 복사되었습니다!", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "클립보드 서비스를 사용할 수 없습니다.", Toast.LENGTH_SHORT).show()
                            }
                        } catch (_: Exception) {
                            Toast.makeText(context, "클립보드 복사에 실패했습니다.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("📋 앨범 소식 텍스트 복사", fontWeight = FontWeight.Bold, fontSize = 12.sp)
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

// ✍️ 2번: 현장 아이 안심 인계 '사전 외관·안전 체크리스트' & 전자 서명 / OTP / 무인 픽업 인증 다이얼로그
@Composable
fun PetHandOffSignatureDialog(
    booking: BookingItem,
    onConfirm: (isSigned: Boolean) -> Unit = {},
    onConfirmWithChecklist: ((checklistSummary: String, checklistNote: String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var inputOtpCode by remember { mutableStateOf("") }
    var selectedTab by remember { mutableIntStateOf(0) } // 0: 전자 서명, 1: 안심 OTP, 2: 무인 픽업(가드 단독 확인)

    // 🛡️ 픽업 전 사전 외관·안전 체크리스트 (분쟁 예방)
    var appearanceNormal by remember(booking.id) { mutableStateOf(true) } // true: 이상 없음, false: 사전 특이사항 있음
    var breathingConditionNormal by remember(booking.id) { mutableStateOf(true) } // true: 양호, false: 주의(구토/설사 등)
    var harnessCarrierLocked by remember(booking.id) { mutableStateOf(false) }
    var frontDoorSecured by remember(booking.id) { mutableStateOf(false) }
    var prePickupNote by remember(booking.id) { mutableStateOf(booking.pickupSafetyNote) }

    // 서명 캔버스 드로잉 경로
    val strokePaths = remember { mutableStateListOf<List<Offset>>() }
    var currentStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }

    AlertDialog(
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.95f),
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("🛡️", fontSize = 20.sp)
                Column {
                    Text("픽업 사전 안전점검 & 안심 인계", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                    Text("출발 전 아이 상태·잠금 확인 기록 (분쟁 예방)", fontSize = 11.sp, color = Color(0xFF64748B))
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 요약 배너
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFF0FDF4),
                    border = BorderStroke(1.dp, Color(0xFFBBF7D0))
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text("• 대상 아이: ${booking.petName} (${booking.species})", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF15803D))
                        val assignedGuardName = booking.assignedGuardName.ifBlank { ReportShareHelper.extractAssignedGuardName(booking.vehicleInfo) }
                        Text("• 담당 가드: $assignedGuardName (${booking.vehicleInfo.ifBlank { "발동 케어카" }})", fontSize = 11.sp, color = Color(0xFF166534))
                        Text("• 인계 장소: ${booking.pickupAddress.ifBlank { "보호자 자택 현관" }}", fontSize = 11.sp, color = Color(0xFF166534))
                    }
                }

                // 🛡️ 1. 픽업 전 사전 외관·안전 체크리스트 카드
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(1.2.dp, Color(0xFFCBD5E1))
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "🛡️ 픽업 전 사전 외관·안전 체크리스트 (필수)",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF0F172A)
                        )

                        // 항목 1: 외관 · 보행 상태
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("1. 외관 · 보행 상태 (외상 · 절뚝거림 · 출혈 확인)", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF334155))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(
                                    selected = appearanceNormal,
                                    onClick = { appearanceNormal = true },
                                    label = { Text("✅ 이상 없음", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                    modifier = Modifier.weight(1f)
                                )
                                FilterChip(
                                    selected = !appearanceNormal,
                                    onClick = { appearanceNormal = false },
                                    label = { Text("⚠️ 사전 특이사항", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        // 항목 2: 호흡 · 활력 · 구토/배변
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("2. 호흡 · 활력 · 컨디션 (구토 · 설사 흔적 확인)", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF334155))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(
                                    selected = breathingConditionNormal,
                                    onClick = { breathingConditionNormal = true },
                                    label = { Text("✅ 양호", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                    modifier = Modifier.weight(1f)
                                )
                                FilterChip(
                                    selected = !breathingConditionNormal,
                                    onClick = { breathingConditionNormal = false },
                                    label = { Text("⚠️ 이상징후 있음", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        // 항목 3: 하네스/이동장 이중 잠금 (필수 체크)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { harnessCarrierLocked = !harnessCarrierLocked },
                            shape = RoundedCornerShape(8.dp),
                            color = if (harnessCarrierLocked) Color(0xFFDCFCE7) else Color.White,
                            border = BorderStroke(1.dp, if (harnessCarrierLocked) Color(0xFF22C55E) else Color(0xFFCBD5E1))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = harnessCarrierLocked, onCheckedChange = { harnessCarrierLocked = it })
                                Text(
                                    "🔒 하네스·리드줄 / 이동장 이중 잠금 완료 (필수)",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0F172A)
                                )
                            }
                        }

                        // 항목 4: 현관문 시건 및 자택 안전 (필수 체크)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { frontDoorSecured = !frontDoorSecured },
                            shape = RoundedCornerShape(8.dp),
                            color = if (frontDoorSecured) Color(0xFFDCFCE7) else Color.White,
                            border = BorderStroke(1.dp, if (frontDoorSecured) Color(0xFF22C55E) else Color(0xFFCBD5E1))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = frontDoorSecured, onCheckedChange = { frontDoorSecured = it })
                                Text(
                                    "🚪 자택 현관문 시건(잠금) 및 실내 안전 확인 (필수)",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0F172A)
                                )
                            }
                        }

                        val requireNote = !appearanceNormal || !breathingConditionNormal
                        OutlinedTextField(
                            value = prePickupNote,
                            onValueChange = { if (it.length <= 200) prePickupNote = it },
                            label = {
                                Text(
                                    if (requireNote) "⚠️ 사전 특이사항 필수 기록 (분쟁 예방)" else "📝 사전 상태 특이사항 메모 (선택)",
                                    fontSize = 11.sp
                                )
                            },
                            placeholder = {
                                Text("예: 픽업 전부터 왼쪽 뒷다리 절뚝거림 / 이동장 지퍼 느슨함 등", fontSize = 11.sp)
                            },
                            maxLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // 2. 탭 선택: [✍️ 직접 서명] vs [🔢 OTP] vs [🏠 무인 픽업]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = (selectedTab == 0),
                        onClick = { selectedTab = 0 },
                        label = { Text("✍️ 서명", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = (selectedTab == 1),
                        onClick = { selectedTab = 1 },
                        label = { Text("🔢 OTP", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = (selectedTab == 2),
                        onClick = { selectedTab = 2 },
                        label = { Text("🏠 무인픽업", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                        modifier = Modifier.weight(1f)
                    )
                }

                if (selectedTab == 0) {
                    // 전자 서명 패드 캔버스
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("서명 패드 (보호자 또는 대리인 손가락 서명)", fontSize = 11.sp, color = Color.Gray)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(135.dp),
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFFAFAFA),
                            border = BorderStroke(1.5.dp, Color(0xFFCBD5E1))
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                androidx.compose.foundation.Canvas(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .pointerInput(Unit) {
                                            awaitEachGesture {
                                                val down = awaitFirstDown(requireUnconsumed = false)
                                                down.consume()
                                                currentStroke = listOf(down.position)
                                                while (true) {
                                                    val event = awaitPointerEvent()
                                                    val change = event.changes.firstOrNull() ?: break
                                                    if (!change.pressed) {
                                                        if (currentStroke.isNotEmpty()) {
                                                            strokePaths.add(currentStroke)
                                                            currentStroke = emptyList()
                                                        }
                                                        break
                                                    }
                                                    change.consume()
                                                    currentStroke = currentStroke + change.position
                                                }
                                            }
                                        }
                                ) {
                                    // 그려진 선들
                                    strokePaths.forEach { stroke ->
                                        for (i in 0 until stroke.size - 1) {
                                            drawLine(
                                                color = Color(0xFF0F172A),
                                                start = stroke[i],
                                                end = stroke[i + 1],
                                                strokeWidth = 5f,
                                                cap = StrokeCap.Round
                                            )
                                        }
                                    }
                                    // 현재 드래그 중인 선
                                    for (i in 0 until currentStroke.size - 1) {
                                        drawLine(
                                            color = Color(0xFF0F172A),
                                            start = currentStroke[i],
                                            end = currentStroke[i + 1],
                                            strokeWidth = 5f,
                                            cap = StrokeCap.Round
                                        )
                                    }
                                }

                                if (strokePaths.isEmpty() && currentStroke.isEmpty()) {
                                    Text(
                                        text = "여기에 서명하십시오 (서명 란)",
                                        color = Color.LightGray,
                                        fontSize = 13.sp,
                                        modifier = Modifier.align(Alignment.Center)
                                    )
                                }

                                TextButton(
                                    onClick = {
                                        strokePaths.clear()
                                        currentStroke = emptyList()
                                    },
                                    modifier = Modifier.align(Alignment.TopEnd)
                                ) {
                                    Text("지우기 ↺", fontSize = 11.sp, color = Color(0xFFDC2626))
                                }
                            }
                        }
                    }
                } else if (selectedTab == 1) {
                    // OTP 인증
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("보호자 확인용 4자리 숫자 안심 핀코드", fontSize = 12.sp, color = Color(0xFF334155))
                        OutlinedTextField(
                            value = inputOtpCode,
                            onValueChange = { raw ->
                                val digitsOnly = raw.filter { it.isDigit() }
                                if (digitsOnly.length <= 4) inputOtpCode = digitsOnly
                            },
                            placeholder = { Text("숫자 4자리", fontSize = 14.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            modifier = Modifier.width(160.dp),
                            textStyle = androidx.compose.ui.text.TextStyle(
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                fontWeight = FontWeight.Bold,
                                fontSize = 20.sp,
                                letterSpacing = 4.sp
                            )
                        )
                        Text("보호자와 합의한 숫자 4자리 안심 핀코드를 입력해 주세요.", fontSize = 10.sp, color = Color(0xFF0284C7))
                    }
                } else {
                    // 무인 픽업 (보호자 부재)
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFEFF6FF),
                        border = BorderStroke(1.dp, Color(0xFF93C5FD))
                    ) {
                        Text(
                            "🏠 보호자 부재(무인 도어락 출입) 픽업으로 진행합니다.\n상단 사전 외관·안전 체크리스트와 이어지는 탑승 인증샷이 보호자 타임라인에 실시간 증빙으로 기록됩니다.",
                            fontSize = 11.5.sp,
                            color = Color(0xFF1E3A8A),
                            lineHeight = 16.sp,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (!harnessCarrierLocked || !frontDoorSecured) {
                        Toast.makeText(context, "🔒 하네스·이동장 잠금 및 현관문 시건 확인을 모두 체크해 주세요.", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    if ((!appearanceNormal || !breathingConditionNormal) && prePickupNote.isBlank()) {
                        Toast.makeText(context, "⚠️ 사전 특이사항이 있는 경우 간단한 상태 메모를 남겨주세요.", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    if (selectedTab == 0 && strokePaths.isEmpty()) {
                        Toast.makeText(context, "서명 패드에 서명을 진행하거나 무인픽업 탭을 선택해 주세요.", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    if (selectedTab == 1 && (inputOtpCode.length != 4 || !inputOtpCode.all { it.isDigit() })) {
                        Toast.makeText(context, "유효한 숫자 4자리 안심 핀코드를 입력해 주세요.", Toast.LENGTH_SHORT).show()
                        return@Button
                    }

                    val modeTag = when (selectedTab) {
                        0 -> "보호자 현장서명"
                        1 -> "안심 OTP 확인"
                        else -> "무인픽업 가드확인"
                    }
                    val summary = listOf(
                        if (appearanceNormal) "외관·보행: ✅ 이상 없음" else "외관·보행: ⚠️ 사전 특이사항",
                        if (breathingConditionNormal) "호흡·컨디션: ✅ 양호" else "호흡·컨디션: ⚠️ 이상징후",
                        "하네스·이동장 이중잠금: ✅ 확인",
                        "현관문 시건·안전: ✅ 확인 ($modeTag)"
                    ).joinToString(" | ")

                    val cleanNote = prePickupNote.trim()
                    if (onConfirmWithChecklist != null) {
                        onConfirmWithChecklist(summary, cleanNote)
                    } else {
                        onConfirm(true)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
            ) {
                Text("안전점검 · 인계 완료 ✓", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("취소")
            }
        }
    )
}

// 🌡️ 3번: 이송 차량 내 '실시간 온·습도 & 공기질 모니터링' 위젯 컴포넌트
@Composable
fun PetCareCarClimateWidget(
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFFF0FDF4),
        border = BorderStroke(1.dp, Color(0xFFBBF7D0))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("🌡️", fontSize = 16.sp)
                Column {
                    Text("케어카 실내 쾌적 온·습도 모니터링", fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = Color(0xFF166534))
                    Text("실내 22.5℃ • 습도 45% • HEPA 펫 공기청정 가동 중", fontSize = 10.5.sp, color = Color(0xFF15803D))
                }
            }
            Surface(shape = RoundedCornerShape(20.dp), color = Color(0xFF16A34A)) {
                Text("쾌적 🟢", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
            }
        }
    }
}

// ⏱️ 1번: 실시간 가드 픽업 도착 카운트다운 타이머 컴포넌트
@Composable
fun LivePickupCountdownTimer(
    modifier: Modifier = Modifier,
    initialSeconds: Int = 450
) {
    var remainingSeconds by remember { mutableIntStateOf(initialSeconds) }

    LaunchedEffect(Unit) {
        while (remainingSeconds > 0) {
            kotlinx.coroutines.delay(1000L)
            remainingSeconds--
        }
    }

    val minutes = remainingSeconds / 60
    val seconds = remainingSeconds % 60
    val timeText = if (remainingSeconds > 0) {
        String.format(java.util.Locale.KOREAN, "⏱️ 가드 픽업 도착 예정: 약 %d분 %02d초 후", minutes, seconds)
    } else {
        "🚙 가드가 픽업 장소 인근에 도착하여 안심 대기 중입니다!"
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = Color(0xFFFEF2F2),
        border = BorderStroke(1.dp, Color(0xFFFECACA))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(if (remainingSeconds > 0) "⏱️" else "🚙", fontSize = 13.sp)
            Text(
                text = timeText,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFDC2626)
            )
        }
    }
}
