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

@Composable
fun BookingHistoryScreen(
    bookingList: List<BookingItem>,
    onNavigateToHome: () -> Unit,
    onRebookTwoWeeksLater: (BookingItem) -> Unit = {},
    onOneSecondRebook: (BookingItem) -> Unit = {},
    onEditBooking: (BookingItem) -> Unit = {},
    onDeleteBooking: (BookingItem, String) -> Unit = { _, _ -> },
    onExtraFeePaid: (BookingItem, String, Long) -> Unit = { _, _, _ -> }
) {
    val context = LocalContext.current
    var historyTab by remember { mutableIntStateOf(0) } // 0: 진행 중, 1: 이전 예약 내역
    var selectedBookingForDetail by remember { mutableStateOf<BookingItem?>(null) }
    var selectedReportBooking by remember { mutableStateOf<BookingItem?>(null) }
    var showInsuranceClaimForBooking by remember { mutableStateOf<BookingItem?>(null) }
    var bookingToCancel by remember { mutableStateOf<BookingItem?>(null) }

    var showGpsMapForBooking by remember { mutableStateOf<BookingItem?>(null) }
    var showBodycamForBooking by remember { mutableStateOf<BookingItem?>(null) }
    var showTimelineForBooking by remember { mutableStateOf<BookingItem?>(null) }
    var showChatForBooking by remember { mutableStateOf<BookingItem?>(null) }
    var showAlbumForBooking by remember { mutableStateOf<BookingItem?>(null) }
    var showReceiptForBooking by remember { mutableStateOf<BookingItem?>(null) }
    var showTransparentReceiptForBooking by remember { mutableStateOf<BookingItem?>(null) }
    var showProxyCertForBooking by remember { mutableStateOf<BookingItem?>(null) }
    var extraFeePaymentBooking by remember { mutableStateOf<BookingItem?>(null) }
    var previewImageBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }

    val activeList = bookingList.filter { !it.isCompleted }
    val pastList = bookingList.filter { it.isCompleted }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 상단 진행중 vs 이전예약 탭 필터
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = (historyTab == 0),
                onClick = { historyTab = 0 },
                label = { Text("🟢 진행 중인 예약 (${activeList.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                modifier = Modifier.weight(1f)
            )

            FilterChip(
                selected = (historyTab == 1),
                onClick = { historyTab = 1 },
                label = { Text("📋 이전 예약 / 진료 리포트 (${pastList.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                modifier = Modifier.weight(1f)
            )
        }

        if (historyTab == 0) {
            // 🟢 1. 진행 중인 예약
            if (activeList.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, Color(0xFFB08968))
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("📅", fontSize = 48.sp)
                            Text("진행 중인 예약 내역이 없습니다.", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                            Text(
                                "홈 화면에서 '병원 진료 동행' 또는 '긴급출동'을 신청하시면 이곳에서 담당 가드 정보와 실시간 이동 위치를 확인하실 수 있습니다.",
                                fontSize = 12.sp,
                                color = Color.Gray,
                                textAlign = TextAlign.Center,
                                lineHeight = 16.sp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Button(
                                onClick = onNavigateToHome,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                            ) {
                                Text("🏥 진료 동행 예약하러 가기", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(count = activeList.size, key = { idx -> "${activeList[idx].id}_$idx" }) { index ->
                        val booking = activeList[index]
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedBookingForDetail = booking },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFB08968)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (booking.serviceType.contains("응급")) Color(0xFFFFE4E6) else Color(0xFFE0F2FE)
                                    ) {
                                        Text(
                                            text = booking.serviceType,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (booking.serviceType.contains("응급")) Color(0xFFE11D48) else Color(0xFF0284C7),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }

                                    Text(
                                        text = booking.status,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF059669)
                                    )
                                }

                                HorizontalDivider()

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(if (booking.species == "강아지") "🐶" else "🐱", fontSize = 22.sp)
                                    Column {
                                        Text(
                                            text = "${booking.petName} (보호자: ${booking.ownerName})",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = Color(0xFF0F172A)
                                        )
                                        Text(
                                            text = "방문병원: ${booking.hospitalName}",
                                            fontSize = 13.sp,
                                            color = Color(0xFF334155),
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }

                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFFF8FAFC)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text("⏰ 예약 시간: ${booking.time}", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF475569))
                                        Text("🚙 배차 차량: ${booking.vehicleInfo}", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF0284C7))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("💳 결제 금액", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF475569))
                                            Text(
                                                text = booking.estimatedPrice,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color(0xFFD97706),
                                                softWrap = false,
                                                maxLines = 1
                                            )
                                        }
                                        if (booking.symptomNote.isNotEmpty()) {
                                            Text("📋 전달 사항: ${booking.symptomNote}", fontSize = 12.sp, color = Color.Gray)
                                        }
                                    }
                                }

                                // ⏱️ 3단계 병원 도착 실시간 대기 카운트다운 (보호자·가드 동일 시계 동기화)
                                val isInHospitalWaiting = !booking.isCompleted &&
                                    booking.hospitalArrivedAt > 0L &&
                                    (booking.status.startsWith("3.") || booking.status.contains("병원 도착") || booking.status.contains("진료 동행"))
                                if (isInHospitalWaiting) {
                                    val waitTickMillis by produceState(initialValue = System.currentTimeMillis(), key1 = booking.id, key2 = booking.hospitalArrivedAt) {
                                        while (true) {
                                            value = System.currentTimeMillis()
                                            kotlinx.coroutines.delay(15_000L)
                                        }
                                    }
                                    val allowedMin = com.baldong.app.domain.BookingPricingEngine.includedWaitingMinutes(booking.waitingPackageHours) + booking.extraWaitingMinutes
                                    val elapsedMin = ((waitTickMillis - booking.hospitalArrivedAt).coerceAtLeast(0L) / 60_000L).toInt()
                                    val remainMin = allowedMin - elapsedMin
                                    val isOver = remainMin <= 0
                                    val isNear = remainMin in 1..5
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp),
                                        color = when {
                                            isOver -> Color(0xFFFEF2F2)
                                            isNear -> Color(0xFFFFFBEB)
                                            else -> Color(0xFFEFF6FF)
                                        },
                                        border = BorderStroke(
                                            1.dp,
                                            when {
                                                isOver -> Color(0xFFFCA5A5)
                                                isNear -> Color(0xFFFCD34D)
                                                else -> Color(0xFFBFDBFE)
                                            }
                                        )
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = when {
                                                        isOver -> "🚨 병원 무료 대기 초과 (+${-remainMin}분)"
                                                        isNear -> "⚠️ 무료 대기 종료 ${remainMin}분 전"
                                                        else -> "⏱️ 병원 진료 대기 중 (경과 ${elapsedMin}분)"
                                                    },
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = when {
                                                        isOver -> Color(0xFFB91C1C)
                                                        isNear -> Color(0xFFB45309)
                                                        else -> Color(0xFF1D4ED8)
                                                    }
                                                )
                                                Text(
                                                    text = if (isOver) "허용 ${allowedMin}분" else "남은 무료 ${remainMin}분",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isOver) Color(0xFFDC2626) else Color(0xFF0F766E)
                                                )
                                            }
                                            Text(
                                                text = "기본 허용 ${allowedMin}분 무료 · 종료 5분 전 알림 후 초과 시 10분당 3,000원(30분당 8,000원)",
                                                fontSize = 10.sp,
                                                color = Color(0xFF64748B)
                                            )
                                        }
                                    }
                                }

                                HorizontalDivider()

                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    // 🚘 지정된 담당 가드 실시간 위치 확인 메인 버튼
                                    Button(
                                        onClick = { showGpsMapForBooking = booking },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(42.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFF2DD4BF),
                                            contentColor = Color(0xFF0F172A)
                                        )
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text("🚘", fontSize = 15.sp)
                                            Text("담당 가드 실시간 위치 확인", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { showBodycamForBooking = booking },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                                        ) {
                                            Text("📹 바디캠", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7), maxLines = 1)
                                        }

                                        OutlinedButton(
                                            onClick = { showChatForBooking = booking },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                                        ) {
                                            Text("💬 안심톡", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7), maxLines = 1)
                                        }

                                        OutlinedButton(
                                            onClick = { ReportShareHelper.shareFamilyLiveTrackingLink(context, booking) },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, Color(0xFF0F766E)),
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                                        ) {
                                            Text("👨‍👩‍👧‍👦 가족공유", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F766E), maxLines = 1)
                                        }
                                    }

                                    // 👨‍👩‍👧‍👦 앱 미설치 가족용 실시간 위치 공유 웹 링크 + 배차 상태 안내
                                    val isAcceptedDispatch = booking.dispatchStatus.equals("ACCEPTED", ignoreCase = true) ||
                                        booking.dispatchStatus.contains("수락") ||
                                        booking.assignedGuardName.isNotBlank()
                                    val isRejectedDispatch = booking.dispatchStatus.equals("REJECTED", ignoreCase = true) ||
                                        booking.dispatchStatus.contains("거절")
                                    if (isAcceptedDispatch) {
                                        Surface(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(8.dp),
                                            color = Color(0xFFECFDF5),
                                            border = BorderStroke(1.dp, Color(0xFFA7F3D0))
                                        ) {
                                            Text(
                                                "✅ 배차 수락 완료 · 담당 가드: ${booking.assignedGuardName.ifBlank { "박찬헌 가드" }}",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF047857),
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                            )
                                        }
                                    } else if (isRejectedDispatch) {
                                        Surface(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(8.dp),
                                            color = Color(0xFFFEF3C7),
                                            border = BorderStroke(1.dp, Color(0xFFFDE68A))
                                        ) {
                                            Text(
                                                "🔄 재배차 진행 중${if (booking.dispatchRejectReason.isNotBlank()) " (${booking.dispatchRejectReason})" else ""}",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFB45309),
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                            )
                                        }
                                    }

                                    if (booking.pickupSafetyChecklist.isNotBlank()) {
                                        val hasPreWarn = booking.pickupSafetyChecklist.contains("⚠️") || booking.pickupSafetyNote.isNotBlank()
                                        Surface(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (hasPreWarn) Color(0xFFFFFBEB) else Color(0xFFF0FDF4),
                                            border = BorderStroke(1.dp, if (hasPreWarn) Color(0xFFF59E0B) else Color(0xFF86EFAC))
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    if (hasPreWarn) "🛡️ 픽업 전 외관·안전 점검 완료 (특이사항 기록)" else "🛡️ 픽업 전 외관·안전 점검 완료 (이상 없음)",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (hasPreWarn) Color(0xFF92400E) else Color(0xFF166534)
                                                )
                                                Text(booking.pickupSafetyChecklist, fontSize = 10.sp, color = Color(0xFF334155))
                                                if (booking.pickupSafetyNote.isNotBlank()) {
                                                    Text("📝 가드 메모: ${booking.pickupSafetyNote}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFB45309))
                                                }
                                            }
                                        }
                                    }

                                    if (booking.proxyConsentAgreed || booking.vetFeeApprovalLimit.isNotBlank() || booking.proxySignatureDataUrl.isNotBlank()) {
                                        OutlinedButton(
                                            onClick = { showProxyCertForBooking = booking },
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, Color(0xFF4338CA)),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = Color(0xFFEEF2FF),
                                                contentColor = Color(0xFF3730A3)
                                            ),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                "📋 동물병원 대리 수속 위임장 · 진료비 승인서 확인",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    // 👨‍✈️ 담당 가드 신뢰 프로필 카드 (인증 뱃지 · 누적 완료 건수 · 평점 · 직통 통화)
                                    com.baldong.app.ui.components.GuardTrustProfileCard(
                                        booking = booking,
                                        allBookings = bookingList,
                                        onCallGuard = { phone ->
                                            try {
                                                val digits = phone.filter { it.isDigit() }
                                                if (digits.isNotBlank()) {
                                                    context.startActivity(Intent(Intent.ACTION_DIAL, "tel:$digits".toUri()))
                                                }
                                            } catch (_: Exception) {}
                                        }
                                    )

                                    // 💳 현장 초과 대기·거리 추가 요금 인앱 결제 요청 배너
                                    com.baldong.app.ui.components.GuardianExtraFeePaymentBanner(
                                        booking = booking,
                                        onPayExtraFeeClick = { target ->
                                            extraFeePaymentBooking = target
                                        }
                                    )
                                }

                                val isCancellable = com.baldong.app.domain.BookingPricingEngine.isFreeCancellationAllowed(
                                    status = booking.status,
                                    isCompleted = booking.isCompleted,
                                    dispatchStatus = booking.dispatchStatus
                                )

                                if (isCancellable) {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFFFEF2F2),
                                        border = BorderStroke(1.dp, Color(0xFFFECACA))
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Column {
                                                Text("⏳ 가드 배차 승낙 대기 중", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626))
                                                Text("배차 확정 전까지 시간·병원 변경 및 100% 무료 취소 가능", fontSize = 10.sp, color = Color(0xFF991B1B))
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                OutlinedButton(
                                                    onClick = { onEditBooking(booking) },
                                                    modifier = Modifier.weight(1f),
                                                    colors = ButtonDefaults.outlinedButtonColors(
                                                        containerColor = Color.White,
                                                        contentColor = Color(0xFF0284C7)
                                                    ),
                                                    border = BorderStroke(1.dp, Color(0xFF0284C7)),
                                                    shape = RoundedCornerShape(6.dp),
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                                ) {
                                                    Text("✏️ 시간·병원 변경", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                                }
                                                OutlinedButton(
                                                    onClick = { bookingToCancel = booking },
                                                    modifier = Modifier.weight(1f),
                                                    colors = ButtonDefaults.outlinedButtonColors(
                                                        containerColor = Color.White,
                                                        contentColor = Color(0xFFDC2626)
                                                    ),
                                                    border = BorderStroke(1.dp, Color(0xFFEF4444)),
                                                    shape = RoundedCornerShape(6.dp),
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                                ) {
                                                    Text("🗑️ 예약 취소/삭제", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFFF0FDF4),
                                        border = BorderStroke(1.dp, Color(0xFFBBF7D0))
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text("🔒", fontSize = 11.sp)
                                            Text(
                                                "가드가 승낙하여 배차 완료/운행 중입니다. (취소 문의: 고객센터 ${com.baldong.app.util.AuthSecurityHelper.OFFICIAL_SUPPORT_PHONE})",
                                                fontSize = 10.sp,
                                                color = Color(0xFF166534),
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // 📋 2. 이전 예약 및 수의사 진료 리포트
            if (pastList.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, Color(0xFFB08968))
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("📋", fontSize = 48.sp)
                            Text("이전 예약 및 진료 리포트 내역이 없습니다.", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                            Text(
                                "서비스 이용이 완료되면 이곳에 수의사 진료 리포트와 영수증이 보관됩니다.",
                                fontSize = 12.sp,
                                color = Color.Gray,
                                textAlign = TextAlign.Center,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(count = pastList.size, key = { idx -> "${pastList[idx].id}_$idx" }) { index ->
                        val booking = pastList[index]
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFB08968)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = Color(0xFFDCFCE7)
                                    ) {
                                        Text(
                                            text = booking.status,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF15803D),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }

                                    Text(
                                        text = booking.time,
                                        fontSize = 12.sp,
                                        color = Color.Gray
                                    )
                                }

                                HorizontalDivider()

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(if (booking.species == "강아지") "🐶" else "🐱", fontSize = 22.sp)
                                    Column {
                                        Text(
                                            text = "${booking.petName} (보호자: ${booking.ownerName})",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = Color(0xFF0F172A)
                                        )
                                        Text(
                                            text = "진료병원: ${booking.hospitalName}",
                                            fontSize = 13.sp,
                                            color = Color(0xFF334155),
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }

                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFFF8FAFC)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text("🚙 이송 차량: ${booking.vehicleInfo}", fontSize = 12.sp, color = Color(0xFF0284C7))
                                        Text("💳 최종 결제: ${booking.estimatedPrice}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFD97706))
                                        if (booking.estimatedRoundTripKm > 0.0) {
                                            Text(
                                                "📏 예상 왕복 ${String.format(Locale.US, "%.1f", booking.estimatedRoundTripKm)}km" +
                                                    if (booking.distanceSurcharge > 0) " (거리요금 +${String.format(Locale.US, "%,d", booking.distanceSurcharge)}원)" else " (무료 구간)",
                                                fontSize = 11.sp,
                                                color = Color(0xFF0F766E)
                                            )
                                        }
                                    }
                                }

                                if (booking.pickupSafetyChecklist.isNotBlank()) {
                                    val hasPreWarn = booking.pickupSafetyChecklist.contains("⚠️") || booking.pickupSafetyNote.isNotBlank()
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (hasPreWarn) Color(0xFFFFFBEB) else Color(0xFFF0FDF4),
                                        border = BorderStroke(1.dp, if (hasPreWarn) Color(0xFFF59E0B) else Color(0xFF86EFAC))
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                if (hasPreWarn) "🛡️ 픽업 전 외관·안전 점검 기록 (특이사항 있음)" else "🛡️ 픽업 전 외관·안전 점검 완료 (이상 없음)",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (hasPreWarn) Color(0xFF92400E) else Color(0xFF166534)
                                            )
                                            Text(booking.pickupSafetyChecklist, fontSize = 10.sp, color = Color(0xFF334155))
                                            if (booking.pickupSafetyNote.isNotBlank()) {
                                                Text("📝 가드 메모: ${booking.pickupSafetyNote}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFB45309))
                                            }
                                        }
                                    }
                                }

                                if (booking.proxyConsentAgreed || booking.vetFeeApprovalLimit.isNotBlank() || booking.proxySignatureDataUrl.isNotBlank()) {
                                    OutlinedButton(
                                        onClick = { showProxyCertForBooking = booking },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, Color(0xFF4338CA)),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = Color(0xFFEEF2FF),
                                            contentColor = Color(0xFF3730A3)
                                        ),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text("📋 제출한 대리 수속 위임장 · 서명 내역 보기", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }

                                Button(
                                    onClick = { selectedReportBooking = booking },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                                ) {
                                    Text("📄 수의사 진료 리포트 보기", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { showChatForBooking = booking },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                                    ) {
                                        Text("💬 안심톡", fontWeight = FontWeight.Bold, fontSize = 11.5.sp, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = { showAlbumForBooking = booking },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, Color(0xFF059669)),
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                                    ) {
                                        Text("📸 앨범", fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = Color(0xFF059669), maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = { ReportShareHelper.sharePetInsuranceBundle(context, booking) },
                                        modifier = Modifier.weight(1.2f),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, Color(0xFF047857)),
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                                    ) {
                                        Text("🧾 보험서류", fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = Color(0xFF047857), maxLines = 1)
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Button(
                                        onClick = { onOneSecondRebook(booking) },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEA580C))
                                    ) {
                                        Text("⚡ 1초 바로 재예약", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, maxLines = 1)
                                    }
                                    Button(
                                        onClick = { onRebookTwoWeeksLater(booking) },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706))
                                    ) {
                                        Text("📅 2주 뒤 재진 예약", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 1. 드라이버 및 차량 정보 팝업 다이얼로그 (실제 배차 가드 정보 동적 바인딩)
    selectedBookingForDetail?.let { booking ->
        val guardProfile = com.baldong.app.util.AuthSecurityHelper.resolveGuardForBooking(
            booking.assignedGuardName,
            booking.vehicleInfo
        )
        val driverName = booking.assignedGuardName.ifBlank { guardProfile.name }
        val driverTitle = guardProfile.title
        val driverPhone = guardProfile.phone
        val vehicleNumber = guardProfile.plateNumber
        val vehicleNumberCompact = vehicleNumber.replace(" ", "")
        val driverGpsLocation = booking.pickupAddress.ifBlank { "부산 전 지역 실시간 관제 중" }
        val driverStatusMessage = "🚙 현재 상태: ${booking.status}"

        AlertDialog(
            onDismissRequest = { selectedBookingForDetail = null },
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("👨‍✈️", fontSize = 22.sp)
                        Text("담당 가드 및 차량 정보", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    }
                    Text("안심 이동 케어를 담당하는 배차 가드 정보입니다.", fontSize = 11.sp, color = Color(0xFF0284C7))
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // 드라이버 프로필 카드
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF1F5F9)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFFE0F2FE),
                                modifier = Modifier.size(56.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("👨‍✈️", fontSize = 28.sp)
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(driverName, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                                Text(driverTitle, fontSize = 12.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Medium)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text("📞 $driverPhone", fontSize = 13.sp, color = Color(0xFF334155), fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // 배차 차량 및 결제 정보
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("🚘 배차 차량 및 결제 정산 정보", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                            HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("차종", fontSize = 12.sp, color = Color.Gray)
                                Text(booking.vehicleInfo, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("담당 가드 차량 번호판", fontSize = 11.sp, color = Color.Gray)
                                    Text(vehicleNumber, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2563EB))
                                }
                                Button(
                                    onClick = {
                                        try {
                                            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                            val clip = android.content.ClipData.newPlainText("차량번호", vehicleNumberCompact)
                                            @Suppress("UsePropertyAccessSyntax")
                                            clipboard.setPrimaryClip(clip)
                                            Toast.makeText(context, "📋 담당 가드 차량번호 [$vehicleNumber]이 클립보드에 복사되었습니다! 아파트 앱/월패드에 사전 등록해 주세요.", Toast.LENGTH_LONG).show()
                                        } catch (_: Exception) {}
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    shape = RoundedCornerShape(6.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                                ) {
                                    Text("📋 차번 [$vehicleNumberCompact] 복사", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Text("※ 아파트 차단기 통과를 위해 아파트 앱/월패드에 [$vehicleNumber]을 방문차량으로 사전 등록해 주시면 더 빠른 무인 픽업이 가능합니다.", fontSize = 10.sp, color = Color(0xFF1E40AF), lineHeight = 14.sp)
                            HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("가결제 금액", fontSize = 12.sp, color = Color.Gray)
                                Text(booking.estimatedPrice, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFFD97706))
                            }
                            Text("• ℹ️ 픽업 출동 전 취소 시 100% 즉시 환불되며, 진료 완료 후 케어 서비스 내역에 맞춰 안전하게 자동 최종 정산됩니다.", fontSize = 10.sp, color = Color.Gray, lineHeight = 14.sp)
                        }
                    }

                    // 📸 담당 가드가 등록한 탑승·귀가·영수증·처방전(다중) 실물 사진 카드
                    GuardianAttachedPhotosCard(
                        booking = booking,
                        title = "가드 현장 인증샷 & 영수증·처방전",
                        accentColor = Color(0xFF15803D),
                        containerColor = Color(0xFFF0FDF4),
                        borderColor = Color(0xFFBBF7D0),
                        onPreviewBitmap = { previewImageBitmap = it }
                    )

                    // 드라이버 현재 위치 GPS
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF0F9FF),
                        border = BorderStroke(1.dp, Color(0xFFBAE6FD))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("📍", fontSize = 16.sp)
                                Text("담당 가드 실시간 GPS 위치", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0369A1))
                            }
                            Text(driverGpsLocation, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                            Text(driverStatusMessage, fontSize = 12.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Medium)
                        }
                    }

                    // 담당 가드 직통 연락 (전화 및 안심 문자 소통)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                try {
                                    val intent = Intent(Intent.ACTION_DIAL, "tel:${driverPhone.replace("-", "")}".toUri())
                                    context.startActivity(intent)
                                } catch (_: Exception) {
                                    Toast.makeText(context, "전화 앱을 열 수 없습니다.", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                        ) {
                            Text("📞 안심 통화", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }

                        Button(
                            onClick = {
                                try {
                                    val cleanPhone = driverPhone.replace("-", "")
                                    val defaultMsg = "안녕하세요 가드님! 발자국동행 [${booking.petName}] 보호자입니다. (오더: ${booking.id})"
                                    val intent = Intent(Intent.ACTION_SENDTO, "smsto:$cleanPhone".toUri()).apply {
                                        putExtra("sms_body", defaultMsg)
                                    }
                                    context.startActivity(intent)
                                } catch (_: Exception) {
                                    Toast.makeText(context, "메시지 앱을 열 수 없습니다.", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                        ) {
                            Text("💬 1:1 메시지", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            },
            confirmButton = {
                val isCancellable = com.baldong.app.domain.BookingPricingEngine.isFreeCancellationAllowed(
                    status = booking.status,
                    isCompleted = booking.isCompleted,
                    dispatchStatus = booking.dispatchStatus
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (isCancellable) {
                        OutlinedButton(
                            onClick = {
                                selectedBookingForDetail = null
                                onEditBooking(booking)
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF0284C7)),
                            border = BorderStroke(1.dp, Color(0xFF0284C7)),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text("✏️ 변경", fontWeight = FontWeight.Bold, color = Color(0xFF0284C7), fontSize = 11.5.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                bookingToCancel = booking
                                selectedBookingForDetail = null
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626)),
                            border = BorderStroke(1.dp, Color(0xFFEF4444)),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text("🗑️ 취소", fontWeight = FontWeight.Bold, color = Color(0xFFDC2626), fontSize = 11.5.sp)
                        }
                    }
                    Button(
                        onClick = { selectedBookingForDetail = null },
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                    ) {
                        Text("확인 닫기", fontWeight = FontWeight.Bold)
                    }
                }
            }
        )
    }

    // 2. 수의사 진료 리포트 팝업 다이얼로그
    selectedReportBooking?.let { report ->
        val petNames = remember(report.petName) {
            val raw = report.petName.replace("(동반)", "").replace("(2마리 동시 케어)", "").trim()
            val list = raw.split("+", "&", ",").map { it.trim() }.filter { it.isNotBlank() }
            if (list.size >= 2) list else listOf(report.petName)
        }
        var selectedReportPetName by remember(report.petName) { mutableStateOf(petNames.first()) }

        AlertDialog(
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier.fillMaxWidth(0.95f),
            onDismissRequest = { selectedReportBooking = null },
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("📄", fontSize = 22.sp)
                        Text("발자국동행 수의사 진료 리포트", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    }
                    Text("${report.petName} 아이의 제휴 병원 진료 상세 결과 리포트입니다.", fontSize = 11.sp, color = Color(0xFF0284C7))
                }
            },
            text = {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(580.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFF8FAFC)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("🏥 진료 병원: ${report.hospitalName}", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                Text("📅 진료 일시: ${report.time}", fontSize = 12.sp, color = Color.Gray)
                                Text("🐾 환묘/환견: ${report.petName} (${report.species}, 보호자: ${report.ownerName})", fontSize = 12.sp, color = Color(0xFF334155))
                                if (report.symptomNote.contains("펫보험")) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = Color(0xFFFEF3C7),
                                        border = BorderStroke(1.dp, Color(0xFFFDE68A)),
                                        modifier = Modifier.padding(top = 4.dp)
                                    ) {
                                        Text("🐾 펫보험 청구용 수의사 정밀 진단서 & 치료 영수증 수령 첨부 완료", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF92400E), modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp))
                                    }
                                }
                            }
                        }
                    }

                    if (petNames.size >= 2) {
                        item {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFEFF6FF),
                                border = BorderStroke(1.dp, Color(0xFFBFDBFE))
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("🐾 다견·다묘 개별 아이 리포트 선택", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF1E40AF))
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        petNames.forEach { pName ->
                                            val isSel = selectedReportPetName == pName
                                            FilterChip(
                                                selected = isSel,
                                                onClick = { selectedReportPetName = pName },
                                                label = { Text("🐾 $pName 리포트", fontSize = 11.5.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = Color(0xFF0284C7),
                                                    selectedLabelColor = Color.White
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFF0F9FF)),
                            border = BorderStroke(1.dp, Color(0xFFBAE6FD))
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
                                    Text("👨‍⚕️ [$selectedReportPetName] 담당 수의사 종합 소견", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0369A1))
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = Color(0xFFE0F2FE)
                                    ) {
                                        Text("🔊 Voice AI", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                    }
                                }
                                HorizontalDivider(color = Color(0xFFBAE6FD))
                                Text(
                                    report.doctorNote.ifEmpty { "진료 결과 이상 소견 없이 건강한 상태입니다." },
                                    fontSize = 12.sp,
                                    color = Color(0xFF0F172A),
                                    lineHeight = 16.sp
                                )

                                OutlinedButton(
                                    onClick = {
                                        val speechText = "${selectedReportPetName} 아이의 수의사 정밀 진료 소견입니다. ${report.doctorNote.ifEmpty { "특별한 이상 소견 없이 건강한 상태입니다." }} 처방약 지침: ${report.prescription.ifEmpty { "특별 처방 내역 없습니다." }}"
                                        Toast.makeText(context, "🔊 [Voice AI 리포트] $speechText", Toast.LENGTH_LONG).show()
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("🔊", fontSize = 16.sp)
                                        Text("수의사 소견 AI 음성으로 듣기 (Voice Report)", fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = Color(0xFF0284C7))
                                    }
                                }
                            }
                        }
                    }

                    if (report.prescription.isNotEmpty()) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF3C7)),
                                border = BorderStroke(1.dp, Color(0xFFFDE68A))
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text("💊 처방약 및 홈케어 지침", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF92400E))
                                    HorizontalDivider(color = Color(0xFFFDE68A))
                                    Text(report.prescription, fontSize = 12.sp, color = Color(0xFF78350F), lineHeight = 16.sp)
                                }
                            }
                        }
                    }

                    // 📸 가드가 업로드한 탑승·귀가 인증샷 & 병원 영수증·처방전 다중 사진 렌더링
                    val hasAnyReportPhotos = !report.pickupPhotoUri.isNullOrBlank() ||
                        !report.returnPhotoUri.isNullOrBlank() ||
                        !report.receiptImageUri.isNullOrBlank() ||
                        report.extraReceiptImageUris.any { it.isNotBlank() } ||
                        !report.prescriptionImageUri.isNullOrBlank() ||
                        report.extraPrescriptionImageUris.any { it.isNotBlank() }
                    if (hasAnyReportPhotos) {
                        item {
                            GuardianAttachedPhotosCard(
                                booking = report,
                                title = "첨부된 현장 인증샷 & 영수증·처방전 실물 사진",
                                accentColor = Color(0xFF0284C7),
                                containerColor = Color.White,
                                borderColor = Color(0xFFBAE6FD),
                                onPreviewBitmap = { previewImageBitmap = it }
                            )
                        }
                    }

                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFF1F5F9)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                val assignedGuardName = ReportShareHelper.extractAssignedGuardName(report.vehicleInfo)
                                Text("🚙 안심 이송 담당: $assignedGuardName (${report.vehicleInfo})", fontSize = 11.sp, color = Color(0xFF475569), fontWeight = FontWeight.Medium)
                                Text("💳 최종 정산 금액: ${report.estimatedPrice}", fontSize = 11.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Bold)
                                Text("📹 바디캠 안전 보관: 픽업 및 진료 이동 영상 30일간 안심 보관", fontSize = 10.sp, color = Color.Gray)
                            }
                        }
                    }

                    // 📄 정식 PDF 저장 & 카카오톡 가족 공유 버튼
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Button(
                                onClick = {
                                    com.baldong.app.util.ReportShareHelper.generateAndSavePdfReport(context, report)
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                            ) {
                                Text("📄 PDF 저장", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }

                            Button(
                                onClick = {
                                    com.baldong.app.util.ReportShareHelper.shareReportViaKakaoOrSms(context, report)
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFACC15))
                            ) {
                                Text("💬 카톡 공유", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF713F12))
                            }

                            Button(
                                onClick = {
                                    com.baldong.app.util.ReportShareHelper.shareReportToInstagramOrSns(context, report)
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE11D48))
                            ) {
                                Text("📸 SNS 자랑하기", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    item {
                        Button(
                            onClick = {
                                showTransparentReceiptForBooking = report
                            },
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF191919))
                        ) {
                            Text("🧾 카카오내비 투명 정산 영수증 (항목별 상세)", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFEE500))
                        }
                    }

                    item {
                        Button(
                            onClick = {
                                showInsuranceClaimForBooking = report
                            },
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF166534))
                        ) {
                            Text("🏥 펫보험 간편 청구서 원터치 생성", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            },
            confirmButton = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            showReceiptForBooking = report
                        },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("🧾 전자 영수증 보기", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF0284C7))
                    }

                    Button(
                        onClick = { selectedReportBooking = null },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                    ) {
                        Text("확인 완료", fontWeight = FontWeight.Bold)
                    }
                }
            }
        )
    }

    showInsuranceClaimForBooking?.let { claimBooking ->
        PetInsuranceClaimDialog(
            booking = claimBooking,
            onDismiss = { showInsuranceClaimForBooking = null }
        )
    }

    // 🗑️ 예약 취소 사유 선택 및 확인 팝업
    bookingToCancel?.let { target ->
        val cancelReasonPresets = listOf(
            "일정 변경",
            "병원 변경 / 직접 방문",
            "요금·결제 수단 변경",
            "입력 착오 / 재예약",
            "직접 입력"
        )
        var selectedCancelReason by remember(target.id) { mutableStateOf(cancelReasonPresets.first()) }
        var customCancelReason by remember(target.id) { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { bookingToCancel = null },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("🗑️", fontSize = 20.sp)
                    Text("예약 취소 사유 선택", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFFDC2626))
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFF8FAFC),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("• 반려동물: ${target.petName} (${target.species})", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text("• 방문병원: ${target.hospitalName}", fontSize = 12.sp)
                            Text("• 예약시간: ${target.time}", fontSize = 12.sp)
                            Text("• 가결제액: ${target.estimatedPrice}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFD97706))
                        }
                    }

                    Text("취소 사유를 선택해 주세요 (운영 개선에 반영됩니다)", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = Color(0xFF0F172A))

                    cancelReasonPresets.forEach { reason ->
                        val isSelected = selectedCancelReason == reason
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSelected) Color(0xFFFEF2F2) else Color.White,
                            border = BorderStroke(1.dp, if (isSelected) Color(0xFFDC2626) else Color(0xFFE2E8F0)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedCancelReason = reason }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (isSelected) "●" else "○",
                                    fontSize = 13.sp,
                                    color = if (isSelected) Color(0xFFDC2626) else Color(0xFF94A3B8),
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = reason,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) Color(0xFF991B1B) else Color(0xFF334155)
                                )
                            }
                        }
                    }

                    if (selectedCancelReason == "직접 입력") {
                        OutlinedTextField(
                            value = customCancelReason,
                            onValueChange = { customCancelReason = it },
                            label = { Text("취소 사유 직접 입력", fontSize = 12.sp) },
                            placeholder = { Text("예: 아이 컨디션 회복으로 다음 주 방문 예정", fontSize = 11.5.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Text("• 가드 배차 승낙 전이므로 별도 위약금 없이 즉시 100% 무료 취소됩니다.", fontSize = 11.sp, color = Color(0xFF475569))
                    Text("• 사전 가결제 금액과 사용 포인트·쿠폰도 즉시 안전하게 원상 복원됩니다.", fontSize = 11.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Medium)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val finalReason = if (selectedCancelReason == "직접 입력") {
                            customCancelReason.trim().ifBlank { "보호자 직접 취소" }
                        } else {
                            selectedCancelReason
                        }
                        bookingToCancel = null
                        onDeleteBooking(target, finalReason)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Text("예약 취소 확정", fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { bookingToCancel = null }) {
                    Text("예약 유지", color = Color.Gray)
                }
            }
        )
    }

    // 3. 🗺️ GPS지도, 📹 바디캠, 📍 타임라인, 💬 1:1 안심 톡, 🧾 전자 영수증 다이얼로그 호출
    showGpsMapForBooking?.let { booking ->
        LiveGpsMapDialog(booking = booking, onDismiss = { showGpsMapForBooking = null })
    }

    showBodycamForBooking?.let { booking ->
        val liveBooking = bookingList.firstOrNull { it.id == booking.id } ?: booking
        BodycamStreamDialog(booking = liveBooking, onDismiss = { showBodycamForBooking = null })
    }

    showTimelineForBooking?.let { booking ->
        TimelineProgressDialog(booking = booking, onDismiss = { showTimelineForBooking = null })
    }

    showChatForBooking?.let { booking ->
        DriverChatDialog(booking = booking, onDismiss = { showChatForBooking = null })
    }

    showAlbumForBooking?.let { booking ->
        CareAlbumShareDialog(booking = booking, onDismiss = { showAlbumForBooking = null })
    }

    showReceiptForBooking?.let { booking ->
        DigitalReceiptDialog(booking = booking, onDismiss = { showReceiptForBooking = null })
    }

    showTransparentReceiptForBooking?.let { booking ->
        com.baldong.app.ui.components.TransparentSettlementReceiptDialog(
            booking = booking,
            onDismiss = { showTransparentReceiptForBooking = null }
        )
    }

    showProxyCertForBooking?.let { booking ->
        com.baldong.app.ui.components.ProxyAuthorizationCertificateDialog(
            booking = booking,
            onDismiss = { showProxyCertForBooking = null }
        )
    }

    // 💳 보호자 추가 요금(초과 대기·거리) 인앱 결제 다이얼로그
    extraFeePaymentBooking?.let { feeBooking ->
        com.baldong.app.ui.payment.TossSandboxPaymentDialog(
            orderName = "발자국동행 추가 요금 (${feeBooking.petName} · ${feeBooking.extraFeeReason.ifBlank { "현장 초과 정산" }})",
            amount = feeBooking.extraFeeAmount,
            customerName = feeBooking.ownerName.ifBlank { "보호자님" },
            selectedMethod = "💙 토스페이",
            onPaymentSuccess = { pgResult ->
                val paidNow = System.currentTimeMillis()
                onExtraFeePaid(feeBooking, pgResult.paymentKey, paidNow)
                com.baldong.app.data.firebase.FirebaseSyncManager.markExtraFeePaidToCloud(
                    orderId = feeBooking.id,
                    paymentKey = pgResult.paymentKey,
                    amount = feeBooking.extraFeeAmount
                ) { ok ->
                    Toast.makeText(
                        context,
                        if (ok) "✅ 추가 요금 ${java.text.NumberFormat.getNumberInstance(Locale.KOREA).format(feeBooking.extraFeeAmount)}원 결제가 완료되었습니다!"
                        else "⚠️ 결제가 접수되었으나 서버 반영을 재시도 중입니다.",
                        Toast.LENGTH_LONG
                    ).show()
                }
                extraFeePaymentBooking = null
            },
            onPaymentFail = { errMsg ->
                extraFeePaymentBooking = null
                Toast.makeText(context, "추가 요금 결제가 취소/실패되었습니다: $errMsg", Toast.LENGTH_LONG).show()
            },
            onDismiss = { extraFeePaymentBooking = null }
        )
    }

    // 🔍 영수증 / 처방전 원본 고화질 확대 모달 팝업
    previewImageBitmap?.let { bmp ->
        androidx.compose.ui.window.Dialog(onDismissRequest = { previewImageBitmap = null }) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A))
            ) {
                Column(
                    modifier = Modifier
                        .padding(14.dp)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("🔍 영수증 / 처방전 원본 확대", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        IconButton(onClick = { previewImageBitmap = null }) {
                            Text("✕", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "확대 영수증",
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 480.dp),
                        contentScale = ContentScale.Fit
                    )
                    Button(
                        onClick = { previewImageBitmap = null },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("닫기", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }
    }
}

// 🎨 화면 및 시각 안심 설정 다이얼로그 (고대비 큰 글씨 안심 모드)
@Composable
fun DisplaySettingsDialog(
    isLargeFontMode: Boolean,
    onToggleLargeFontMode: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("🔤", fontSize = 22.sp)
                Column {
                    Text("글자 크기 안심 설정", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                    Text("시각 및 가독성 최적화 모드", fontSize = 11.sp, color = Color.Gray)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 고대비 큰 글씨 모드 카드
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFEFE9DE))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("🔍", fontSize = 24.sp)
                            Column {
                                Text("고대비 큰 글씨 안심 모드", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                Text("글자 크기를 125% 확대하여 보호자 및 가드님의 시인성을 높입니다.", fontSize = 10.sp, color = Color.Gray, lineHeight = 14.sp)
                            }
                        }
                        Switch(
                            checked = isLargeFontMode,
                            onCheckedChange = onToggleLargeFontMode
                        )
                    }
                }

                // 안내 팁
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFEFE5D5),
                    border = BorderStroke(1.dp, Color(0xFFDFD4C2))
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("🐾", fontSize = 14.sp)
                        Text("발자국동행은 아이들의 편안함과 보호자님의 시인성을 위해 눈이 편안한 웜 베이지 테마를 제공합니다.", fontSize = 10.sp, color = Color(0xFF0284C7), lineHeight = 14.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
            ) {
                Text("설정 완료", fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    )
}

// 2번: 🔔 보듬펫 실시간 안심 알림 센터 다이얼로그 (실제 오더 상태 및 회원 포인트/예방접종 데이터 실시간 연동)
@Composable
fun NotificationCenterDialog(
    bookingList: List<BookingItem> = emptyList(),
    userPoints: Int = 0,
    petName: String = "초코",
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val notifications = remember(bookingList, userPoints, petName) {
        val list = mutableListOf<Pair<String, String>>()
        // 1. 실제 예약 오더 진행 상태 알림
        bookingList.forEach { order ->
            val tag = if (order.isCompleted) "📄 [진료 리포트 도착]" else "🚗 [실시간 예약/이송 현황]"
            val desc = "'${order.petName}' (${order.hospitalName}) - 현재 상태: ${order.status} (${order.time})"
            list.add(tag to desc)
        }
        // 2. 실제 보유 포인트 안내
        if (userPoints > 0) {
            val formattedP = java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(userPoints)
            list.add("🎁 [보유 포인트 현황]" to "현재 사용 가능한 안심 케어 포인트가 ${formattedP} P 적립되어 있습니다.")
        }
        // 3. 실제 예방접종 D-Day 알림 연동
        val vaccines = PersistentStorageManager.loadVaccineList(context).filter { !it.isCompleted }
        vaccines.take(2).forEach { vac ->
            list.add("💉 [예방접종 D-${vac.dDay}]" to "'$petName' 아이의 [${vac.vaccineName}] 예정일(${vac.targetDate})이 ${vac.dDay}일 남았습니다.")
        }
        if (list.isEmpty()) {
            list.add("🐾 [발자국동행 안심 알림]" to "현재 새로운 진행 예약 알림이 없습니다. 홈 화면에서 진료 동행을 예약하시면 실시간 이동 알림이 표시됩니다.")
        }
        list
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("🔔", fontSize = 20.sp)
                Text("발자국동행 실시간 알림 센터", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(320.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(notifications.size) { index ->
                    val (tag, desc) = notifications[index]
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(tag, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF0284C7))
                            Text(desc, fontSize = 11.sp, color = Color(0xFF0F172A), lineHeight = 15.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))) {
                Text("확인", fontWeight = FontWeight.Bold)
            }
        }
    )
}

// 🔔 안드로이드 상단 시스템 푸시 알림 (FCM 시스템 연동)
@android.annotation.SuppressLint("MissingPermission")
fun sendSystemPushNotification(context: android.content.Context, title: String, message: String) {
    try {
        val channelId = "baljaguk_push_channel"
        val notificationManager = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager
        if (notificationManager != null && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val channel = android.app.NotificationChannel(
                channelId,
                "발자국동행 안심 실시간 알림",
                android.app.NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "가드 배차, 픽업 상태, 수의사 진료 리포트 전송 알림"
                enableVibration(true)
            }
            notificationManager.createNotificationChannel(channel)
        }

        val builder = androidx.core.app.NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(androidx.core.app.NotificationCompat.PRIORITY_HIGH)
            .setDefaults(androidx.core.app.NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)

        notificationManager?.notify((System.currentTimeMillis() % 10000).toInt(), builder.build())
    } catch (_: Exception) {}
}

// 📸 실시간 아이 안심 사진/영상 갤러리 화면 컴포저블
@Composable
fun PetSafetyGalleryScreen(
    petName: String = "초코",
    onNavigateToHome: () -> Unit
) {
    val context = LocalContext.current
    val sampleGalleryItems = remember {
        mutableStateListOf(
            Triple("📸 [케어카 탑승 현장]", "22.5℃ 쾌적한 발동 케어카 전용 수송 공간에서 $petName 아이가 편안하게 안정을 취하고 있습니다.", "오늘 오전 10:35 (가드 촬영)"),
            Triple("📸 [명지24시병원 대기실]", "명지24시온누리메디컬센터 접수처 도착 후 수석 가드가 1:1 수속 케어 중입니다.", "오늘 오전 11:10 (가드 촬영)"),
            Triple("📸 [귀가 이송 완료]", "진료 및 영양제 처방 수령 후 자택 안심 귀가가 안전하게 완료되었습니다.", "오늘 오후 01:20 (가드 촬영)")
        )
    }

    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var inputCaption by remember { mutableStateOf("") }
    var showAddPhotoDialog by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            selectedImageUri = uri
            showAddPhotoDialog = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = Color.White,
            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
            shadowElevation = 2.dp
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("📸 [$petName] 아이 안심 갤러리", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color(0xFF0F172A))
                    Text("가드가 실시간 촬영한 현장 사진 & 바디캠 컷을 확인할 수 있습니다.", fontSize = 11.sp, color = Color(0xFF0284C7))
                }

                Button(
                    onClick = { photoPickerLauncher.launch("image/*") },
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                ) {
                    Text("📷 사진 추가", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(sampleGalleryItems.size) { index ->
                val (title, desc, time) = sampleGalleryItems[index]
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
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
                            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0284C7))
                            Text(time, fontSize = 10.sp, color = Color.Gray)
                        }

                        // 로고/갤러리 비주얼 화보 이미지
                        Image(
                            painter = painterResource(id = R.drawable.official_logo),
                            contentDescription = "안심 갤러리 현장 사진",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Crop
                        )

                        Text(desc, fontSize = 12.sp, color = Color(0xFF1E293B), lineHeight = 16.sp, fontWeight = FontWeight.Medium)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val bmp = android.graphics.BitmapFactory.decodeResource(context.resources, R.drawable.official_logo)
                                    if (bmp != null) {
                                        com.baldong.app.util.ReportShareHelper.saveBitmapToGallery(context, bmp)
                                    }
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("📥 고화질 갤러리 다운로드", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddPhotoDialog && selectedImageUri != null) {
        AlertDialog(
            onDismissRequest = { showAddPhotoDialog = false },
            title = { Text("📷 안심 현장 사진 등록", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("선택한 현장 사진에 짧은 안심 멘트를 적어주세요.", fontSize = 12.sp, color = Color.Gray)

                    OutlinedTextField(
                        value = inputCaption,
                        onValueChange = { inputCaption = it },
                        label = { Text("안심 현장 설명 문구") },
                        placeholder = { Text("예: 차내 온도 22.5℃ 쾌적 유지 중입니다.") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val captionStr = inputCaption.ifEmpty { "가드 안심 현장 사진이 정상 등록되었습니다." }
                        sampleGalleryItems.add(0, Triple("📸 [실시간 안심 현장 컷]", captionStr, "방금 전 (가드/보호자 등록)"))
                        Toast.makeText(context, "🎉 안심 현장 사진이 성공적으로 갤러리에 추가되었습니다!", Toast.LENGTH_SHORT).show()
                        showAddPhotoDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                ) {
                    Text("등록 완료", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddPhotoDialog = false }) { Text("취소") }
            }
        )
    }
}
@Composable
fun DigitalReceiptDialog(
    booking: BookingItem,
    onDismiss: () -> Unit
) {
    AlertDialog(
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.95f),
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("🧾", fontSize = 22.sp)
                Text("발자국동행 전자 정산 영수증", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("상호명", fontSize = 12.sp, color = Color.Gray)
                            Text("발자국동행 안심 이동 케어", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("사업자등록번호", fontSize = 11.5.sp, color = Color.Gray)
                            Text("251-16-02759", fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("대표자", fontSize = 12.sp, color = Color.Gray)
                            Text("최지훈, 이선하", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("이용 일시", fontSize = 12.sp, color = Color.Gray)
                            Text(booking.time, fontSize = 12.sp)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("케어 대상 반려동물", fontSize = 12.sp, color = Color.Gray)
                            Text("${booking.petName} (${booking.species})", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("목적지 제휴병원", fontSize = 12.sp, color = Color.Gray)
                            Text(booking.hospitalName, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF0284C7))
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("배차 전용차량", fontSize = 12.sp, color = Color.Gray)
                            Text(booking.vehicleInfo, fontSize = 11.5.sp)
                        }

                        HorizontalDivider()

                        Text("💰 요금 정산 세부 명세", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))

                        val trimSource = booking.serviceTrim.ifBlank { booking.serviceType }
                        val receiptBaseFare = com.baldong.app.domain.BookingPricingEngine.calculatePrice(serviceTrim = trimSource).basePrice
                        val receiptBaseLabel = when {
                            trimSource.contains("긴급") -> "발자국동행 긴급출동 기본료"
                            trimSource.contains("미예약") -> "발자국동행 당일 미예약 기본료"
                            else -> "발자국동행 예약 진료 동행 기본료"
                        }
                        val receiptWaitingFee = com.baldong.app.domain.BookingPricingEngine.waitingPackagePrice(booking.waitingPackageHours)
                        val weightSurchargeMatch = Regex("""체중구간\(([^)]*)\):\s*\+([\d,]+)원""").find(booking.symptomNote)
                        val numFmt = java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA)

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(receiptBaseLabel, fontSize = 12.sp)
                            Text("${numFmt.format(receiptBaseFare)} 원", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        if (booking.multiPetDiscountAmount > 0) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("다둥이 추가 동행 요금", fontSize = 12.sp, color = Color(0xFF7C3AED))
                                Text("+ ${numFmt.format(booking.multiPetDiscountAmount)} 원", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF7C3AED))
                            }
                        }
                        if (receiptWaitingFee > 0) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("대기시간 안심 패키지 (총 ${booking.waitingPackageHours}시간)", fontSize = 12.sp, color = Color(0xFF0284C7))
                                Text("+ ${numFmt.format(receiptWaitingFee)} 원", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                            }
                        }
                        if (weightSurchargeMatch != null) {
                            val weightLabel = weightSurchargeMatch.groupValues[1]
                            val weightFeeStr = weightSurchargeMatch.groupValues[2]
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("체중 구간 추가금 ($weightLabel)", fontSize = 12.sp, color = Color(0xFFD97706))
                                Text("+ $weightFeeStr 원", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFD97706))
                            }
                        }
                        if (booking.distanceSurcharge > 0) {
                            val kmText = if (booking.estimatedRoundTripKm > 0.0) {
                                " (왕복 약 ${String.format(java.util.Locale.US, "%.1f", booking.estimatedRoundTripKm)}km)"
                            } else ""
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("이동 거리 초과 요금$kmText", fontSize = 12.sp, color = Color(0xFFEA580C))
                                Text("+ ${numFmt.format(booking.distanceSurcharge)} 원", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFEA580C))
                            }
                        }
                        if (booking.usedPoints > 0) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("보유 포인트 차감 할인", fontSize = 12.sp, color = Color(0xFFD97706))
                                Text("- ${numFmt.format(booking.usedPoints)} 원", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFD97706))
                            }
                        }
                        if (!booking.couponId.isNullOrBlank()) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("이벤트 할인 쿠폰 적용", fontSize = 12.sp, color = Color(0xFF0284C7))
                                Text("쿠폰 적용됨", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                            }
                        }

                        HorizontalDivider()

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column {
                                Text("가결제 승인 금액", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                Text("예약 확정 시 대표 카드 승인", fontSize = 10.sp, color = Color.Gray)
                            }
                            Text(booking.estimatedPrice, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0284C7))
                        }

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFF1F5F9)
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("🏥 병원비 실비 및 차액 정산", fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = Color(0xFF1E293B))
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = if (booking.isCompleted) Color(0xFF0284C7) else Color(0xFFF59E0B)
                                    ) {
                                        Text(
                                            if (booking.isCompleted) "최종 정산 완료" else "진료 후 정산 예정",
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                Text(
                                    "• 병원 진료비 실비(진료비/약제비)는 수납 영수증 확인 후 투명하게 청구됩니다.\n• 가결제 승인액과의 차액(환불 또는 추가 승인)은 대표 카드로 자동 정산 완료됩니다.",
                                    fontSize = 10.5.sp,
                                    color = Color(0xFF475569),
                                    lineHeight = 14.5.sp
                                )
                                val receiptCount = (listOfNotNull(booking.receiptImageUri) + booking.extraReceiptImageUris)
                                    .filter { it.isNotBlank() }.distinct().size
                                if (receiptCount > 0) {
                                    Text(
                                        "📸 병원비 실비 수납 영수증 원본 ${receiptCount}장 첨부 완료",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0284C7)
                                    )
                                }
                            }
                        }

                        Text("결제 수단: 대표 등록 카드 (무서명 가결제)", fontSize = 10.5.sp, color = Color.Gray)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))) {
                Text("확인 완료", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun GuardianAttachedPhotosCard(
    booking: BookingItem,
    title: String,
    accentColor: Color,
    containerColor: Color,
    borderColor: Color,
    onPreviewBitmap: (android.graphics.Bitmap) -> Unit
) {
    val pickupUri = booking.pickupPhotoUri?.takeIf { it.isNotBlank() }
    val returnUri = booking.returnPhotoUri?.takeIf { it.isNotBlank() }
    val receiptUris = remember(booking.receiptImageUri, booking.extraReceiptImageUris) {
        (listOfNotNull(booking.receiptImageUri) + booking.extraReceiptImageUris)
            .filter { it.isNotBlank() }
            .distinct()
    }
    val prescriptionUris = remember(booking.prescriptionImageUri, booking.extraPrescriptionImageUris) {
        (listOfNotNull(booking.prescriptionImageUri) + booking.extraPrescriptionImageUris)
            .filter { it.isNotBlank() }
            .distinct()
    }

    val totalCount = (if (pickupUri != null) 1 else 0) +
        (if (returnUri != null) 1 else 0) +
        receiptUris.size +
        prescriptionUris.size

    if (totalCount == 0 && booking.extraWaitingMinutes <= 0) return

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("📸", fontSize = 15.sp)
                    Text(
                        if (totalCount > 0) "$title (${totalCount}장)" else title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = accentColor
                    )
                }
                if (totalCount > 0) {
                    Text("터치 시 확대", fontSize = 10.sp, color = accentColor.copy(alpha = 0.8f), softWrap = false)
                }
            }

            if (booking.extraWaitingMinutes > 0) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFFFFBEB),
                    border = BorderStroke(1.dp, Color(0xFFFDE68A))
                ) {
                    Text(
                        "⏱️ 병원 진료 대기 연장 기록: +${booking.extraWaitingMinutes}분",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFB45309),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            if (pickupUri != null || returnUri != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (pickupUri != null) {
                        val bmp = com.baldong.app.util.rememberCloudImageBitmap(pickupUri)
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("🚗 안전 탑승 인증샷", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0369A1))
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "안전 탑승 인증샷",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(125.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onPreviewBitmap(bmp) },
                                    contentScale = ContentScale.Crop
                                )
                            }
                        }
                    }
                    if (returnUri != null) {
                        val bmp = com.baldong.app.util.rememberCloudImageBitmap(returnUri)
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("🏠 안전 귀가 인증샷", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF15803D))
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "안전 귀가 인증샷",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(125.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onPreviewBitmap(bmp) },
                                    contentScale = ContentScale.Crop
                                )
                            }
                        }
                    }
                }
            }

            if (receiptUris.isNotEmpty()) {
                GuardianPhotoStripSection(
                    label = "🧾 병원 진료비 영수증 (${receiptUris.size}장)",
                    uris = receiptUris,
                    labelColor = Color(0xFF166534),
                    onPreviewBitmap = onPreviewBitmap
                )
            }

            if (prescriptionUris.isNotEmpty()) {
                GuardianPhotoStripSection(
                    label = "💊 처방전 및 약 봉투 (${prescriptionUris.size}장)",
                    uris = prescriptionUris,
                    labelColor = Color(0xFF334155),
                    onPreviewBitmap = onPreviewBitmap
                )
            }
        }
    }
}

@Composable
private fun GuardianPhotoStripSection(
    label: String,
    uris: List<String>,
    labelColor: Color,
    onPreviewBitmap: (android.graphics.Bitmap) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = labelColor)
        if (uris.size == 1) {
            val bmp = com.baldong.app.util.rememberCloudImageBitmap(uris.first())
            bmp?.let {
                Image(
                    bitmap = it.asImageBitmap(),
                    contentDescription = label,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(145.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onPreviewBitmap(it) },
                    contentScale = ContentScale.Crop
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                uris.forEachIndexed { idx, uri ->
                    val bmp = com.baldong.app.util.rememberCloudImageBitmap(uri)
                    bmp?.let {
                        Box(
                            modifier = Modifier
                                .width(170.dp)
                                .height(135.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onPreviewBitmap(it) }
                        ) {
                            Image(
                                bitmap = it.asImageBitmap(),
                                contentDescription = "$label ${idx + 1}",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(6.dp),
                                shape = RoundedCornerShape(6.dp),
                                color = Color.Black.copy(alpha = 0.65f)
                            ) {
                                Text(
                                    "${idx + 1}/${uris.size}",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
