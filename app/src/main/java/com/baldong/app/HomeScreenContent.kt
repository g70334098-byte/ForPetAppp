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
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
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

// ⭐ 이용 후기 데이터 클래스
data class ReviewItem(
    val id: String = System.currentTimeMillis().toString(),
    val authorName: String,
    val petInfo: String,
    val rating: Int = 5,
    val serviceType: String,
    val content: String,
    val imageUri: Uri? = null,
    val dateText: String = "방금 전"
)

@Composable
private fun VetHospitalVectorIllustration(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // 지붕
        val roofPath = Path().apply {
            moveTo(w * 0.14f, h * 0.30f)
            lineTo(w * 0.50f, h * 0.11f)
            lineTo(w * 0.86f, h * 0.30f)
            close()
        }
        drawPath(roofPath, color = Color(0xFFCCFBF1))

        // 병원 본체
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(w * 0.18f, h * 0.28f),
            size = Size(w * 0.64f, h * 0.58f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f)
        )

        // 상단 중앙 의료 십자가 배지
        drawCircle(
            color = Color(0xFF0D9488),
            radius = w * 0.145f,
            center = Offset(w * 0.50f, h * 0.45f)
        )
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(w * 0.465f, h * 0.365f),
            size = Size(w * 0.07f, h * 0.17f),
            cornerRadius = CornerRadius(3f, 3f)
        )
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(w * 0.415f, h * 0.415f),
            size = Size(w * 0.17f, h * 0.07f),
            cornerRadius = CornerRadius(3f, 3f)
        )

        // 좌우 창문
        drawRoundRect(
            color = Color(0xFF99F6E4),
            topLeft = Offset(w * 0.24f, h * 0.64f),
            size = Size(w * 0.12f, h * 0.12f),
            cornerRadius = CornerRadius(4f, 4f)
        )
        drawRoundRect(
            color = Color(0xFF99F6E4),
            topLeft = Offset(w * 0.64f, h * 0.64f),
            size = Size(w * 0.12f, h * 0.12f),
            cornerRadius = CornerRadius(4f, 4f)
        )

        // 병원 출입문
        drawRoundRect(
            color = Color(0xFF0F766E),
            topLeft = Offset(w * 0.42f, h * 0.66f),
            size = Size(w * 0.16f, h * 0.20f),
            cornerRadius = CornerRadius(5f, 5f)
        )

        // 우하단 반려동물 발바닥 포인트 배지
        drawCircle(
            color = Color(0xFFF59E0B),
            radius = w * 0.14f,
            center = Offset(w * 0.80f, h * 0.78f)
        )
        drawCircle(
            color = Color.White,
            radius = w * 0.048f,
            center = Offset(w * 0.80f, h * 0.805f)
        )
        drawCircle(
            color = Color.White,
            radius = w * 0.023f,
            center = Offset(w * 0.755f, h * 0.75f)
        )
        drawCircle(
            color = Color.White,
            radius = w * 0.024f,
            center = Offset(w * 0.80f, h * 0.732f)
        )
        drawCircle(
            color = Color.White,
            radius = w * 0.023f,
            center = Offset(w * 0.845f, h * 0.75f)
        )
    }
}

@Composable
fun HomeScreenContent(
    isAdminUser: Boolean = false,
    isGuestMode: Boolean = false,
    onRequireLogin: () -> Unit = {},
    userPoints: Int = 1000,
    onUpdatePoints: (Int) -> Unit = {},
    userReferralCode: String = "K7TB94",
    userNickname: String = "발자국동행보호자",
    userPhone: String = "010-1234-5678",
    initialAddress: String = "",
    initialDetailAddress: String = "",
    currentGpsLocation: String = "부산 전 지역",
    quickBookingPrefill: com.baldong.app.data.model.QuickBookingPrefill? = null,
    onConsumeQuickBookingPrefill: () -> Unit = {},
    existingBookings: List<BookingItem> = emptyList(),
    onAddBooking: (BookingItem) -> Unit = {},
    onNavigateToBookingTab: () -> Unit = {}
) {
    val context = LocalContext.current
    val currentUserId = remember { PersistentStorageManager.loadUserId(context) }
    var showBookingDialog by remember { mutableStateOf(false) }
    var pendingPrefillHospital by remember { mutableStateOf("") }
    var pendingPrefillNote by remember { mutableStateOf("") }
    var pendingPrefillBanner by remember { mutableStateOf("") }
    var pendingPrefillWaitingPackage by remember { mutableIntStateOf(0) }
    var showBookingNoticeDialog by remember { mutableStateOf(false) }
    var showPricingDetailDialog by remember { mutableStateOf(false) }
    var isHospitalReserved by remember { mutableStateOf(true) }
    var selectedTrimType by remember { mutableStateOf("📅 예약 진료 (예약 O)") }
    var showEmergencyDialog by remember { mutableStateOf(false) }
    var showFuneralBookingDialog by remember { mutableStateOf(false) }
    var showHospitalListDialog by remember { mutableStateOf(false) }
    var showMedicationVaccineDialog by remember { mutableStateOf(false) }
    var showEmergencyGuideDialog by remember { mutableStateOf(false) }
    var showExpenseDialog by remember { mutableStateOf(false) }
    var showFaqDialog by remember { mutableStateOf(false) }
    var showReviewWriteDialog by remember { mutableStateOf(false) }
    var showAllReviewsDialog by remember { mutableStateOf(false) }

    // 👀 둘러보기(게스트) 모드에서 예약·후기 작성 시도 시 로그인 화면으로 자연스럽게 안내
    LaunchedEffect(isGuestMode, showBookingDialog, showBookingNoticeDialog, showReviewWriteDialog, showFuneralBookingDialog) {
        if (isGuestMode && (showBookingDialog || showBookingNoticeDialog || showReviewWriteDialog || showFuneralBookingDialog)) {
            showBookingDialog = false
            showBookingNoticeDialog = false
            showReviewWriteDialog = false
            showFuneralBookingDialog = false
            Toast.makeText(context, "로그인 후 예약 및 후기 작성을 이용하실 수 있습니다.", Toast.LENGTH_SHORT).show()
            onRequireLogin()
        }
    }
    var showNoticeDialog by remember { mutableStateOf(false) }
    var showEventDialog by remember { mutableStateOf(false) }
    var showHomePointHistoryDialog by remember { mutableStateOf(false) }
    var homePointLogRefreshKey by remember { mutableIntStateOf(0) }
    var showTimeSlotPicker by remember { mutableStateOf(false) }
    var showHospitalTimePicker by remember { mutableStateOf(false) }
    var showPostalCodeSearchDialog by remember { mutableStateOf(false) }
    var userAddress by remember(initialAddress) {
        mutableStateOf(
            initialAddress.ifBlank { PersistentStorageManager.loadLastBookedPickupAddress(context) }
        )
    }
    var userDetailAddress by remember(initialDetailAddress) {
        mutableStateOf(
            initialDetailAddress.ifBlank {
                if (initialAddress.isBlank()) PersistentStorageManager.loadLastBookedPickupDetail(context) else ""
            }
        )
    }
    val allBookingTimeSlots = remember {
        listOf(
            "오전 09:00", "오전 09:30", "오전 10:00", "오전 10:30",
            "오전 11:00", "오전 11:30", "오후 12:00", "오후 12:30",
            "오후 01:00", "오후 01:30", "오후 02:00", "오후 02:30",
            "오후 03:00", "오후 03:30", "오후 04:00", "오후 04:30",
            "오후 05:00", "오후 05:30", "오후 06:00", "오후 06:30"
        )
    }
    var selectedBookingTime by remember { mutableStateOf("오전 10:30") }
    var hospitalReservedTime by remember { mutableStateOf("오전 11:30") }
    var selectedHospital by remember { mutableStateOf<HospitalInfo?>(null) }

    // 🏥 병원 사전 예약 진료 시 가드 픽업 시각이 항상 병원 예약 시각보다 이전이 되도록 자동 보정
    LaunchedEffect(isHospitalReserved, hospitalReservedTime) {
        if (isHospitalReserved) {
            var hospIdx = allBookingTimeSlots.indexOf(hospitalReservedTime)
            if (hospIdx == 0) {
                hospitalReservedTime = allBookingTimeSlots[1]
                hospIdx = 1
            }
            val pickupIdx = allBookingTimeSlots.indexOf(selectedBookingTime)
            if (hospIdx > 0 && (pickupIdx < 0 || pickupIdx >= hospIdx)) {
                selectedBookingTime = allBookingTimeSlots[(hospIdx - 2).coerceAtLeast(0)]
            }
        }
    }

    // ⚡ 1초 재예약 / 캘린더 원터치 동행 예약 요청 자동 수신
    LaunchedEffect(quickBookingPrefill?.id) {
        val prefill = quickBookingPrefill ?: return@LaunchedEffect
        selectedTrimType = prefill.trimType.ifBlank { "📅 예약 진료 (예약 O)" }
        isHospitalReserved = selectedTrimType.contains("예약 O")
        pendingPrefillHospital = prefill.hospitalName
        pendingPrefillNote = prefill.symptomNote
        pendingPrefillBanner = prefill.bannerMessage
        if (prefill.pickupAddress.isNotBlank()) {
            userAddress = prefill.pickupAddress
            if (prefill.pickupDetailAddress.isNotBlank()) {
                userDetailAddress = prefill.pickupDetailAddress
            }
        }
        if (prefill.bookingTime.isNotBlank()) {
            selectedBookingTime = prefill.bookingTime
        }
        showBookingDialog = true
        onConsumeQuickBookingPrefill()
    }

    LaunchedEffect(showBookingDialog) {
        if (!showBookingDialog) {
            pendingPrefillHospital = ""
            pendingPrefillNote = ""
            pendingPrefillBanner = ""
        }
    }

    val reviewsList = remember {
        mutableStateListOf<ReviewItem>().apply {
            addAll(PersistentStorageManager.loadReviewsList(context))
        }
    }

    val remoteHospitalsVersion by com.baldong.app.data.firebase.RemoteHospitalSyncManager.hospitalsVersion.collectAsState()
    val hospitals = remember {
        mutableStateListOf<HospitalInfo>().apply {
            addAll(PersistentStorageManager.loadHospitalList(context))
        }
    }
    LaunchedEffect(remoteHospitalsVersion) {
        if (remoteHospitalsVersion > 0) {
            val refreshed = PersistentStorageManager.loadHospitalList(context)
            hospitals.clear()
            hospitals.addAll(refreshed)
        }
    }

    val petList = remember {
        mutableStateListOf<PetProfile>().apply {
            addAll(PersistentStorageManager.loadMultiPetList(context, includeDemoFallback = isGuestMode))
        }
    }
    var activePetId by remember {
        mutableStateOf(PersistentStorageManager.loadActivePetId(context))
    }
    val activePet = petList.find { it.id == activePetId }
        ?: petList.firstOrNull()
        ?: PetProfile(id = "", name = "", species = "강아지", type = "", weight = "4.5")
    var showAddPetModal by remember { mutableStateOf(false) }

    // 내 반려동물 탭에서 아이 추가/수정/삭제 또는 게스트 전환 시 메인 화면 '우리 아이 선택' 리스트 실시간 연동
    LaunchedEffect(isGuestMode) {
        petList.clear()
        petList.addAll(PersistentStorageManager.loadMultiPetList(context, includeDemoFallback = isGuestMode))
        activePetId = PersistentStorageManager.loadActivePetId(context)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. 📢 공지사항 한줄 카드 (맨 위 배치, 브라운 테두리)
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showNoticeDialog = true },
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color(0xFFB08968))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = Color(0xFF475569)
                        ) {
                            Text("안내", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                        Text(
                            "연중무휴 09:00~19:00 운영 · 긴급출동 지원",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF1E293B),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("더보기 ›", fontSize = 11.sp, color = Color(0xFF64748B))
                }
            }
        }

        // 2. 우리 아이 선택 (다견·다묘 케어 / 신규 회원 빈 상태 안내 / 게스트 체험 예시 표시)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color(0xFFB08968))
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("우리 아이 선택", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF1E293B))
                            if (isGuestMode && petList.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = Color(0xFFFEF3C7)
                                ) {
                                    Text(
                                        "체험 예시",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF92400E),
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        if (petList.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = Color(0xFFF5EFE6)
                            ) {
                                Text(
                                    "대표: ${activePet.name} (${activePet.type.ifBlank { activePet.species }})",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF7C5836),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = Color(0xFFF1F5F9)
                            ) {
                                Text(
                                    "미등록",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF64748B),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    if (petList.isEmpty()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFFAF6F0),
                            border = BorderStroke(1.dp, Color(0xFFE5D8C5))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        "등록된 반려동물이 아직 없어요",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0F172A)
                                    )
                                    Text(
                                        "한 번만 등록해 두면 예약 시 아이 정보가 자동 입력돼요",
                                        fontSize = 10.5.sp,
                                        color = Color(0xFF475569)
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Button(
                                    onClick = { showAddPetModal = true },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8D6748)),
                                    contentPadding = PaddingValues(horizontal = 11.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        "+ 10초 등록",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        softWrap = false,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            petList.forEach { pet ->
                                key(pet.id) {
                                    val isSelected = pet.id == activePetId || (activePetId.isBlank() && pet.id == activePet.id)
                                    val petThumbBitmap = com.baldong.app.util.rememberCloudImageBitmap(pet.imageUriStr)
                                    Surface(
                                        shape = RoundedCornerShape(20.dp),
                                        color = if (isSelected) Color(0xFF8D6748) else Color.White,
                                        border = BorderStroke(1.dp, if (isSelected) Color(0xFF8D6748) else Color(0xFFD6C7B2)),
                                        modifier = Modifier.clickable {
                                            activePetId = pet.id
                                            PersistentStorageManager.saveActivePetId(context, pet.id)
                                            Toast.makeText(context, "대표 반려동물이 [${pet.name}](으)로 변경되었습니다.", Toast.LENGTH_SHORT).show()
                                        }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(start = 7.dp, end = 11.dp, top = 5.dp, bottom = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            if (petThumbBitmap != null) {
                                                Surface(
                                                    shape = CircleShape,
                                                    border = BorderStroke(
                                                        1.dp,
                                                        if (isSelected) Color.White.copy(alpha = 0.9f) else Color(0xFFB08968).copy(alpha = 0.6f)
                                                    ),
                                                    modifier = Modifier.size(20.dp)
                                                ) {
                                                    Image(
                                                        bitmap = petThumbBitmap.asImageBitmap(),
                                                        contentDescription = "${pet.name} 프로필 사진",
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .clip(CircleShape)
                                                    )
                                                }
                                            } else {
                                                Text(if (pet.species == "고양이") "🐱" else "🐶", fontSize = 13.sp)
                                            }
                                            Text(
                                                text = "${pet.name} (${pet.type.ifBlank { pet.species }})",
                                                fontSize = 11.sp,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isSelected) Color.White else Color(0xFF334155)
                                            )
                                        }
                                    }
                                }
                            }
                            if (!isGuestMode) {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = Color(0xFFFAF6F0),
                                    border = BorderStroke(1.dp, Color(0xFFD6C7B2)),
                                    modifier = Modifier.clickable { showAddPetModal = true }
                                ) {
                                    Text(
                                        "+ 추가",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF7C5836),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. 핵심 서비스 히어로 카드 (병원 진료 동행 풀와이드) + 장례식장 오픈 예정 슬림 안내
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showBookingNoticeDialog = true },
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color(0xFF0D9488), Color(0xFF0F766E))
                                )
                            )
                    ) {
                        // 우측 상단 은은한 대형 동물병원 워터마크
                        VetHospitalVectorIllustration(
                            modifier = Modifier
                                .size(124.dp)
                                .align(Alignment.TopEnd)
                                .offset(x = 14.dp, y = (-8).dp)
                        )

                        // 텍스트 가독성을 지켜주는 부드러운 가로 그라데이션 스크림
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            Color(0xFF0D9488),
                                            Color(0xFF0D9488).copy(alpha = 0.88f),
                                            Color(0xFF0D9488).copy(alpha = 0.55f)
                                        )
                                    )
                                )
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.22f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    VetHospitalVectorIllustration(modifier = Modifier.size(38.dp))
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        "부산·양산 1:1 전담 케어",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFCCFBF1)
                                    )
                                    Text(
                                        "병원 진료 동행",
                                        fontSize = 21.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("• 병원 예약자 1:1 안심 케어", fontSize = 12.sp, color = Color.White.copy(alpha = 0.95f))
                                Text("• 실시간 바디캠 라이브 연동", fontSize = 12.sp, color = Color.White.copy(alpha = 0.95f))
                                Text("• 수의사 정밀 진료 리포트", fontSize = 12.sp, color = Color.White.copy(alpha = 0.95f))
                            }

                            Button(
                                onClick = { showBookingNoticeDialog = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = Color(0xFF0F766E)
                                )
                            ) {
                                Text("진료 동행 예약하기 ➔", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                            }
                        }
                    }
                }

                // 장례식장 패키지 오픈 준비 중 슬림 예고 배너
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            Toast.makeText(context, "⏳ 반려동물 장례식장 패키지 서비스는 현재 정식 오픈 준비 중입니다.", Toast.LENGTH_SHORT).show()
                        },
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF475569),
                    border = BorderStroke(1.dp, Color(0xFF334155))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("반려동물 장례식장 패키지", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White)
                                Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFF334155)) {
                                    Text(
                                        "오픈 예정",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFE2E8F0),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                "부산·경남 장례식장 연계 · 전용 추모 운구",
                                fontSize = 10.5.sp,
                                color = Color(0xFFCBD5E1),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // 3-2. 🔁 지난 동행 1초 재예약 퀵 카드 (최근 이용 내역이 있을 때 홈에서 바로 원터치 예약)
        val recentRebookCandidate = existingBookings.firstOrNull {
            !it.status.contains("취소") && !it.status.contains("환불") && it.hospitalName.isNotBlank()
        }
        if (recentRebookCandidate != null && !isGuestMode) {
            item {
                com.baldong.app.ui.components.HomeOneSecondRebookBanner(
                    recentBooking = recentRebookCandidate,
                    onRebookClick = { target ->
                        selectedTrimType = target.serviceTrim.ifBlank { "📅 예약 진료 (예약 O)" }
                        isHospitalReserved = selectedTrimType.contains("예약 O")
                        pendingPrefillHospital = target.hospitalName
                        pendingPrefillNote = target.symptomNote
                        pendingPrefillBanner = "🔁 [${target.hospitalName}] 최근 동행 내역이 1초 자동 입력되었습니다!"
                        if (target.pickupAddress.isNotBlank()) {
                            userAddress = target.pickupAddress
                        }
                        showBookingDialog = true
                    }
                )
            }
        }

        // 3-3. 🧮 2-2 10초 예상 요금 계산기 (출발 지역 + 병원 선택 → 왕복 거리 & 총 예상 요금 즉시 계산)
        item {
            val estimatorWeight = activePet.weight.replace("kg", "", ignoreCase = true).trim().toDoubleOrNull() ?: 4.5
            val defaultEstimatorHospital = remember(activePet.hospital, recentRebookCandidate?.hospitalName) {
                recentRebookCandidate?.hospitalName?.takeIf { it.isNotBlank() }
                    ?: PersistentStorageManager.loadLastBookedHospital(context).takeIf { it.isNotBlank() }
                    ?: activePet.hospital.takeIf { it.isNotBlank() }
                    ?: ""
            }
            com.baldong.app.ui.components.QuickFareEstimatorCard(
                hospitals = hospitals,
                savedPickupAddress = userAddress,
                defaultHospitalName = defaultEstimatorHospital,
                defaultPetWeightKg = estimatorWeight,
                onBookWithEstimate = { originAddr, hospital, trim, waitingPkg ->
                    selectedTrimType = trim
                    isHospitalReserved = trim.contains("예약 O")
                    pendingPrefillHospital = hospital.name
                    pendingPrefillWaitingPackage = waitingPkg
                    pendingPrefillBanner = "🧮 [${hospital.name}] 예상 견적 조건이 자동으로 입력되었습니다!"
                    if (userAddress.isBlank() && originAddr.isNotBlank()) {
                        userAddress = originAddr
                    }
                    showBookingDialog = true
                }
            )
        }

        // 4. 서비스 표준 요금표 카드 (항상 펼쳐진 정찰제 안내, 브라운 테두리)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color(0xFFB08968))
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
                        Text("발자국동행 서비스 표준 요금표", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = Color(0xFFF0FDFA)
                        ) {
                            Text(
                                "투명 정찰제",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F766E),
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp)
                            )
                        }
                    }

                    // 4개 요금 박스 카드 (통일된 56dp 높이 & 라운드 디자인)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // 1번 박스: 예약 진료 동행 (35,000원)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .clickable {
                                    isHospitalReserved = true
                                    selectedTrimType = "📅 예약 진료 (예약 O)"
                                    pendingPrefillWaitingPackage = 0
                                    showBookingDialog = true
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFF0FDFA),
                            border = BorderStroke(1.dp, Color(0xFF99F6E4))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text("예약 진료 동행 · 바로 예약 ›", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F766E))
                                    Text("사전 지정 일시 1:1 수석가드 안심 케어", fontSize = 10.5.sp, color = Color(0xFF64748B))
                                }
                                Text("35,000원", fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0F172A), softWrap = false, maxLines = 1)
                            }
                        }

                        // 2번 박스: 당일 미예약 이동 (42,000원)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .clickable {
                                    isHospitalReserved = false
                                    selectedTrimType = "🚗 당일 이동 (미예약)"
                                    pendingPrefillWaitingPackage = 0
                                    showBookingDialog = true
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFFFFBEB),
                            border = BorderStroke(1.dp, Color(0xFFFDE68A))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text("당일 미예약 이동 · 바로 예약 ›", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFB45309))
                                    Text("당일 즉시 픽업 & 현장 수속 접수 동행", fontSize = 10.5.sp, color = Color(0xFF64748B))
                                }
                                Text("42,000원", fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0F172A), softWrap = false, maxLines = 1)
                            }
                        }

                        // 3번 박스: 긴급출동 (59,000원 - 95% 와이드 풀스크린 예약창으로 100% 동일 연동)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .clickable {
                                    isHospitalReserved = false
                                    selectedTrimType = "🚨 긴급 출동 (응급)"
                                    pendingPrefillWaitingPackage = 0
                                    showBookingDialog = true
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFFEF2F2),
                            border = BorderStroke(1.dp, Color(0xFFFECDD3))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text("긴급출동 · 즉시 출동 ›", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626))
                                    Text("09:00~19:00 운영 · 응급실 연계 최우선 배차", fontSize = 10.5.sp, color = Color(0xFF991B1B))
                                }
                                Text("59,000원", fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFDC2626), softWrap = false, maxLines = 1)
                            }
                        }

                        // 4번 박스: 대기시간 & 상세보기 (최소 56dp 높이 & 12dp 라운드, 줄바꿈 시 잘림 방지)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clickable { showPricingDetailDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text("기본 대기 30분 무료 · 초과 10분 3,000원 / 30분 8,000원", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                                    Text("🚕 카카오내비 기준 왕복 10km 무료 · 초과 1km당 850원 (시내 통행료 0원)", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF92400E))
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFFE2E8F0)
                                ) {
                                    Text("상세보기 ›", fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF334155), modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), softWrap = false, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. 부산 동물병원 리스트 & 자주 묻는 질문 (확대 2분할 탭 카드, 브라운 테두리)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(116.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Card(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { showHospitalListDialog = true },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.2.dp, Color(0xFFB08968)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("🏥", fontSize = 24.sp)
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFFF0FDFA)
                            ) {
                                Text(
                                    "${hospitals.size}곳",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF0F766E),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    softWrap = false,
                                    maxLines = 1
                                )
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                "동물병원 리스트",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.5.sp,
                                color = Color(0xFF0F172A),
                                maxLines = 1
                            )
                            Text(
                                "부산·양산 주차가능 병원 ›",
                                fontSize = 11.5.sp,
                                color = Color(0xFF64748B),
                                maxLines = 1
                            )
                        }
                    }
                }

                Card(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { showFaqDialog = true },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.2.dp, Color(0xFFB08968)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("❓", fontSize = 24.sp)
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFFFEF3C7)
                            ) {
                                Text(
                                    "이용 안내",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF92400E),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    softWrap = false,
                                    maxLines = 1
                                )
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                "자주 묻는 질문",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.5.sp,
                                color = Color(0xFF0F172A),
                                maxLines = 1
                            )
                            Text(
                                "이용 비용 & 바디캠 안내 ›",
                                fontSize = 11.5.sp,
                                color = Color(0xFF64748B),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // 7. 생생 이용 후기 헤더
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("생생 이용 후기 (${reviewsList.size})", fontWeight = FontWeight.Bold, fontSize = 15.5.sp, color = Color(0xFF0F172A))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    TextButton(onClick = { showReviewWriteDialog = true }) {
                        Text("후기작성", fontWeight = FontWeight.Bold, color = Color(0xFF0F766E), fontSize = 12.sp)
                    }
                    TextButton(onClick = { showAllReviewsDialog = true }) {
                        Text("전체보기 ›", fontWeight = FontWeight.Bold, color = Color(0xFF0F766E), fontSize = 12.sp)
                    }
                }
            }
        }

        // 8. 이용 후기 피드 미리보기 (홈 화면에는 최신 3건만 간결하게 표시, 전체보기로 모든 후기 확인)
        val homePreviewReviews = reviewsList.take(3)
        items(homePreviewReviews.size) { index ->
            val review = homePreviewReviews[index]
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color(0xFFB08968)),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFFFEF3C7),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("🐶", fontSize = 18.sp)
                                }
                            }
                            Column {
                                Text(review.authorName, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                Text(review.petInfo, fontSize = 11.sp, color = Color.Gray)
                            }
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Row {
                                repeat(review.rating) {
                                    Text("⭐", fontSize = 11.sp)
                                }
                            }
                            Text(review.dateText, fontSize = 10.sp, color = Color.Gray)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFFF0FDFA)
                        ) {
                            Text(
                                text = review.serviceType,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F766E),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        if (isAdminUser) {
                            TextButton(
                                onClick = {
                                    reviewsList.remove(review)
                                    PersistentStorageManager.saveReviewsList(context, reviewsList)
                                    Toast.makeText(context, "관리자 권한으로 후기가 삭제되었습니다.", Toast.LENGTH_SHORT).show()
                                },
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text("삭제 (관리자)", fontSize = 11.sp, color = Color(0xFFDC2626), fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Text(
                        text = review.content,
                        fontSize = 12.sp,
                        color = Color(0xFF334155),
                        lineHeight = 16.sp
                    )

                    review.imageUri?.let { uri ->
                        val bitmap = com.baldong.app.util.rememberCloudImageBitmap(uri.toString())
                        bitmap?.let {
                            Image(
                                bitmap = it.asImageBitmap(),
                                contentDescription = "후기 첨부 사진",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp)
                                    .clip(RoundedCornerShape(10.dp)),
                                contentScale = ContentScale.Crop
                            )
                        }
                    }
                }
            }
        }

        // 6. 이용후기 더보기 전체보기 하단 버튼
        item {
            OutlinedButton(
                onClick = { showAllReviewsDialog = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, Color(0xFF99F6E4)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF0F766E))
            ) {
                Text("이용 후기 전체보기 (${reviewsList.size}개) & 작성하기 ›", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }

        // 7. 메인 하단 우측 푸터 (대표자 정보 및 사업자 등록 번호 공간)
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFF1F5F9))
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
                        Text("발자국동행 안심 이동 케어 서비스", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Color(0xFF334155))
                        Text("대표: 최지훈, 이선하", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Color(0xFF0F172A))
                    }
                    HorizontalDivider(color = Color(0xFFCBD5E1))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("사업자등록번호: 등록 준비 중", fontSize = 10.sp, color = Color.Gray)
                        Text(
                            "📞 고객센터: 010-3786-5394",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0284C7),
                            modifier = Modifier.clickable {
                                try {
                                    context.startActivity(Intent(Intent.ACTION_DIAL, "tel:01037865394".toUri()))
                                } catch (_: Exception) {
                                    Toast.makeText(context, "고객센터: 010-3786-5394", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }
                    Text("Copyright © 2026 (주)위드파우 발자국동행. All rights reserved.", fontSize = 9.sp, color = Color(0xFF64748B))
                }
            }
        }
    }

    if (showHospitalListDialog) {
        var selectedMainCity by remember { mutableStateOf("전체") }
        var selectedSubDistrict by remember { mutableStateOf("전체") }
        var showAddHospitalModal by remember { mutableStateOf(false) }

        var newHospName by remember { mutableStateOf("") }
        var newHospRegion by remember { mutableStateOf("부산 북구") }
        var newHospType by remember { mutableStateOf("24시 응급") }
        var newHospAddr by remember { mutableStateOf("") }
        var newHospPhone by remember { mutableStateOf("051-") }
        var newHospDepts by remember { mutableStateOf("피부과, 예방의학과, 내과, 이비인후과, 안과, 비뇨기과, 치과, 외과, 임상병리학과, 영상의학과, 정형외과, 산과") }
        var newHospSvcs by remember { mutableStateOf("입원, 미용") }

        val busanDistricts = listOf("전체", "해운대구", "기장군", "금정구", "동래구", "수영구", "남구", "북구", "부산진구", "사상구", "사하구", "연제구", "강서구", "동구", "서구", "영도구")
        val yangsanDistricts = listOf("전체", "덕계/서창/평산", "물금읍", "증산/범어", "사송/동면", "석계/상북", "중부/남양산")

        val filteredHospitals = hospitals.filter { item ->
            val addr = item.address + " " + item.region
            val is24h = item.type.contains("24시") || item.type.contains("23시") || item.businessHours.contains("24시간")

            val mainMatch = when (selectedMainCity) {
                "부산광역시" -> addr.contains("부산")
                "양산시" -> addr.contains("양산") || addr.contains("경남")
                "24시 응급" -> is24h
                else -> true
            }

            val subMatch = if (selectedMainCity == "부산광역시" && selectedSubDistrict != "전체") {
                when (selectedSubDistrict) {
                    "해운대구" -> addr.contains("해운대") || addr.contains("우동") || addr.contains("중동") || addr.contains("좌동") || addr.contains("송정") || addr.contains("재송") || addr.contains("반여") || addr.contains("반송")
                    "기장군" -> addr.contains("기장") || addr.contains("정관") || addr.contains("일광") || addr.contains("장안") || addr.contains("좌천") || addr.contains("대라") || addr.contains("동부")
                    "금정구" -> addr.contains("금정") || addr.contains("장전") || addr.contains("부곡") || addr.contains("구서") || addr.contains("남산") || addr.contains("서동")
                    "동래구" -> addr.contains("동래") || addr.contains("명륜") || addr.contains("온천") || addr.contains("안락") || addr.contains("사직") || addr.contains("수안")
                    "수영구" -> addr.contains("수영") || addr.contains("민락") || addr.contains("광안") || addr.contains("남천") || addr.contains("망미")
                    "남구" -> addr.contains("남구") || addr.contains("대연") || addr.contains("용호") || addr.contains("문현") || addr.contains("용당")
                    "북구" -> addr.contains("북구") || addr.contains("덕천") || addr.contains("화명") || addr.contains("만덕") || addr.contains("구포")
                    "부산진구" -> addr.contains("부산진") || addr.contains("서면") || addr.contains("양정") || addr.contains("전포") || addr.contains("가야") || addr.contains("당감") || addr.contains("부전") || addr.contains("연지") || addr.contains("초읍")
                    "사상구" -> addr.contains("사상") || addr.contains("괘법") || addr.contains("감전") || addr.contains("엄궁") || addr.contains("주례")
                    "사하구" -> addr.contains("사하") || addr.contains("하단") || addr.contains("괴정") || addr.contains("다대") || addr.contains("신평") || addr.contains("장림")
                    "연제구" -> addr.contains("연제") || addr.contains("연산") || addr.contains("거제")
                    "강서구" -> addr.contains("강서") || addr.contains("명지") || addr.contains("지사") || addr.contains("녹산") || addr.contains("대저")
                    "동구" -> addr.contains("부산 동구") || addr.contains("초량") || addr.contains("범일") || addr.contains("수정동")
                    "서구" -> addr.contains("부산 서구") || addr.contains("토성동") || addr.contains("암남동") || addr.contains("송도") || addr.contains("대신동")
                    "영도구" -> addr.contains("영도") || addr.contains("영선동") || addr.contains("청학동")
                    else -> addr.contains(selectedSubDistrict)
                }
            } else if (selectedMainCity == "양산시" && selectedSubDistrict != "전체") {
                when (selectedSubDistrict) {
                    "덕계/서창/평산" -> addr.contains("덕계") || addr.contains("서창") || addr.contains("삼호") || addr.contains("평산") || addr.contains("소주") || addr.contains("명동") || addr.contains("주진")
                    "물금읍" -> addr.contains("물금") || addr.contains("가촌")
                    "증산/범어" -> addr.contains("증산") || addr.contains("범어")
                    "사송/동면" -> addr.contains("사송") || addr.contains("동면") || addr.contains("석산") || addr.contains("내송")
                    "석계/상북" -> addr.contains("석계") || addr.contains("상북") || addr.contains("하북")
                    "중부/남양산" -> addr.contains("중부") || addr.contains("남부") || addr.contains("북부") || addr.contains("남양산") || addr.contains("다방") || addr.contains("신기")
                    else -> true
                }
            } else {
                true
            }

            mainMatch && subMatch
        }

        var currentLat by remember { mutableDoubleStateOf(35.0830) }
        var currentLng by remember { mutableDoubleStateOf(128.8950) }

        LaunchedEffect(Unit) {
            try {
                val locationManager = context.getSystemService(android.content.Context.LOCATION_SERVICE) as? android.location.LocationManager
                val lastLoc = try {
                    locationManager?.getLastKnownLocation(android.location.LocationManager.GPS_PROVIDER)
                        ?: locationManager?.getLastKnownLocation(android.location.LocationManager.NETWORK_PROVIDER)
                } catch (_: SecurityException) { null }
                if (lastLoc != null && lastLoc.latitude > 1.0 && lastLoc.longitude > 1.0) {
                    currentLat = lastLoc.latitude
                    currentLng = lastLoc.longitude
                }
            } catch (_: Exception) {}
        }

        val sortedFilteredHospitals = filteredHospitals.sortedBy { item ->
            val (hLat, hLng) = PersistentStorageManager.getHospitalLatLng(item.name, item.address)
            PersistentStorageManager.calculateDistanceInKm(currentLat, currentLng, hLat, hLng)
        }

        AlertDialog(
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier.fillMaxWidth(0.95f),
            onDismissRequest = { showHospitalListDialog = false },
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("🏥 동물병원 리스트", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color(0xFF0F172A))
                    Text(
                        if (selectedMainCity == "전체") "📍 로그인 계정 GPS 기준 가까운 병원 순 정렬 (${sortedFilteredHospitals.size}곳)" 
                        else "부산, 양산 각 구별 / 24시 응급 전문 동물병원 목록", 
                        fontSize = 11.5.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Bold
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(560.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // 1단계: 주요 지역 및 24시 구분 (Main City / 24H)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("📍 지역 선택 (부산 / 양산 / 24시 응급)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = (selectedMainCity == "전체"),
                                onClick = {
                                    selectedMainCity = "전체"
                                    selectedSubDistrict = "전체"
                                },
                                label = { Text("📍 전체 (가까운순)", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
                                modifier = Modifier.weight(1.1f)
                            )
                            FilterChip(
                                selected = (selectedMainCity == "부산광역시"),
                                onClick = {
                                    selectedMainCity = "부산광역시"
                                    selectedSubDistrict = "전체"
                                },
                                label = { Text("🌊 부산", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
                                modifier = Modifier.weight(0.9f)
                            )
                            FilterChip(
                                selected = (selectedMainCity == "양산시"),
                                onClick = {
                                    selectedMainCity = "양산시"
                                    selectedSubDistrict = "전체"
                                },
                                label = { Text("⛰️ 양산", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
                                modifier = Modifier.weight(0.9f)
                            )
                            FilterChip(
                                selected = (selectedMainCity == "24시 응급"),
                                onClick = {
                                    selectedMainCity = "24시 응급"
                                    selectedSubDistrict = "전체"
                                },
                                label = { Text("🚨 24시", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(0xFFDC2626),
                                    selectedLabelColor = Color.White
                                ),
                                modifier = Modifier.weight(0.9f)
                            )
                        }
                    }

                    // 2단계: 부산 9개 구 / 양산 읍·동 선택 (Sub-District Filter)
                    if (selectedMainCity == "부산광역시") {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("🏙️ 부산광역시 상세 구 선택", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(busanDistricts.size) { index ->
                                    val dist = busanDistricts[index]
                                    FilterChip(
                                        selected = (selectedSubDistrict == dist),
                                        onClick = { selectedSubDistrict = dist },
                                        label = { Text(if (dist == "전체") "부산 전체" else dist, fontSize = 11.sp, fontWeight = if (selectedSubDistrict == dist) FontWeight.Bold else FontWeight.Normal) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = Color(0xFF0284C7),
                                            selectedLabelColor = Color.White
                                        )
                                    )
                                }
                            }
                        }
                    } else if (selectedMainCity == "양산시") {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("🏡 양산시 세부 읍·동 선택", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(yangsanDistricts.size) { index ->
                                    val dist = yangsanDistricts[index]
                                    FilterChip(
                                        selected = (selectedSubDistrict == dist),
                                        onClick = { selectedSubDistrict = dist },
                                        label = { Text(if (dist == "전체") "양산 전체" else dist, fontSize = 11.sp, fontWeight = if (selectedSubDistrict == dist) FontWeight.Bold else FontWeight.Normal) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = Color(0xFF0284C7),
                                            selectedLabelColor = Color.White
                                        )
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider()

                    // 3. 필터링된 동물병원 리스트 (GPS 거리순 정렬)
                    if (sortedFilteredHospitals.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("해당 조건의 등록된 동물병원이 없습니다.", fontSize = 13.sp, color = Color.Gray)
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(sortedFilteredHospitals.size) { index ->
                                val item = sortedFilteredHospitals[index]
                                val (hLat, hLng) = PersistentStorageManager.getHospitalLatLng(item.name, item.address)
                                val distKm = PersistentStorageManager.calculateDistanceInKm(currentLat, currentLng, hLat, hLng)
                                val distStr = PersistentStorageManager.formatDistanceText(distKm)
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(72.dp)
                                        .clickable { selectedHospital = item },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
                                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = item.name,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.5.sp,
                                                    color = Color(0xFF0F172A),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Surface(
                                                    shape = RoundedCornerShape(4.dp),
                                                    color = when {
                                                        item.type.contains("24시") -> Color(0xFFFFE4E6)
                                                        item.type.contains("메디컬") -> Color(0xFFEDE9FE)
                                                        else -> Color(0xFFDCFCE7)
                                                    }
                                                ) {
                                                    Text(
                                                        text = item.type,
                                                        fontSize = 9.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = when {
                                                            item.type.contains("24시") -> Color(0xFFE11D48)
                                                            item.type.contains("메디컬") -> Color(0xFF6D28D9)
                                                            else -> Color(0xFF059669)
                                                        },
                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp),
                                                        softWrap = false,
                                                        maxLines = 1
                                                    )
                                                }
                                                if (distStr.isNotEmpty()) {
                                                    Surface(
                                                        shape = RoundedCornerShape(4.dp),
                                                        color = Color(0xFFE0F2FE)
                                                    ) {
                                                        Text(
                                                            text = "📍 $distStr",
                                                            fontSize = 9.5.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = Color(0xFF0284C7),
                                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp),
                                                            softWrap = false,
                                                            maxLines = 1
                                                        )
                                                    }
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = "📍 ${item.address} (📞 ${item.phone})",
                                                fontSize = 11.sp,
                                                color = Color(0xFF64748B),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text("상세보기 ➔", fontSize = 11.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHospitalListDialog = false }) { Text("닫기", fontWeight = FontWeight.Bold) }
            }
        )

        if (showAddHospitalModal) {
            AlertDialog(
                onDismissRequest = { showAddHospitalModal = false },
                title = { Text("➕ 실시간 부산 동물병원 수동 등록", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = newHospName,
                            onValueChange = { newHospName = it },
                            label = { Text("동물병원 명칭") },
                            placeholder = { Text("예: 부산 24시 동행동물의료센터") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = newHospRegion,
                            onValueChange = { newHospRegion = it },
                            label = { Text("부산 지역(구)") },
                            placeholder = { Text("예: 부산 북구") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = newHospAddr,
                            onValueChange = { newHospAddr = it },
                            label = { Text("도로명 상세 주소") },
                            placeholder = { Text("예: 부산 북구 금곡대로 126 채움센트럴 1동 3층") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = newHospPhone,
                            onValueChange = { newHospPhone = it },
                            label = { Text("전화번호 (터치 통화 자동 연결)") },
                            placeholder = { Text("예: 0507-1481-7599") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = newHospDepts,
                            onValueChange = { newHospDepts = it },
                            label = { Text("진료 과목 (쉼표 구분)") },
                            placeholder = { Text("예: 피부과, 내과, 외과, 안과, 정형외과") },
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = newHospSvcs,
                            onValueChange = { newHospSvcs = it },
                            label = { Text("부가 서비스 (쉼표 구분)") },
                            placeholder = { Text("예: 입원, 미용") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (newHospName.isNotEmpty() && newHospAddr.isNotEmpty()) {
                                val newInfo = HospitalInfo(
                                    name = newHospName.trim(),
                                    region = newHospRegion.trim().ifEmpty { "부산 북구" },
                                    type = newHospType,
                                    address = newHospAddr.trim(),
                                    phone = newHospPhone.trim(),
                                    targetSpecies = listOf("개", "고양이"),
                                    departments = newHospDepts.split(",").map { it.trim() }.filter { it.isNotEmpty() },
                                    additionalServices = newHospSvcs.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                                )
                                hospitals.add(0, newInfo)
                                PersistentStorageManager.saveHospitalList(context, hospitals)
                                Toast.makeText(context, "🎉 [${newInfo.name}] 병원이 수동 등록 완료되어 영구 보존되었습니다!", Toast.LENGTH_SHORT).show()
                                showAddHospitalModal = false
                                newHospName = ""
                                newHospAddr = ""
                                newHospPhone = "051-"
                            } else {
                                Toast.makeText(context, "병원 명칭과 주소를 입력해 주세요.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                    ) {
                        Text("등록 저장", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showAddHospitalModal = false }) { Text("취소") }
                }
            )
        }
    }

    if (showFaqDialog) {
        HomeFaqDialog(onDismiss = { showFaqDialog = false })
    }

    selectedHospital?.let { hospital ->
        HomeHospitalDetailDialog(
            hospital = hospital,
            onDismiss = { selectedHospital = null }
        )
    }

    if (showFuneralBookingDialog) {
        PetFuneralBookingDialog(
            userNickname = userNickname,
            userPhone = userPhone,
            userAddress = userAddress,
            userDetailAddress = userDetailAddress,
            defaultPetSpecies = activePet.species,
            defaultPetName = activePet.name,
            onDismiss = { showFuneralBookingDialog = false },
            onAddBooking = { newBooking ->
                onAddBooking(newBooking)
                onNavigateToBookingTab()
            }
        )
    }

    // 🏷️ 투명 정찰제 상세 요금 & 대기시간 요금 안내 팝업
    if (showPricingDetailDialog) {
        HomePricingDetailDialog(onDismiss = { showPricingDetailDialog = false })
    }

    if (showBookingNoticeDialog) {
        HomeBookingNoticeDialog(
            onSelectTrim = { reserved, trimLabel ->
                isHospitalReserved = reserved
                selectedTrimType = trimLabel
                showBookingNoticeDialog = false
                showBookingDialog = true
            },
            onDismiss = { showBookingNoticeDialog = false }
        )
    }

    if (showBookingDialog) {
        var selectedSpecies by remember(activePet) { mutableStateOf(activePet.species) }
        var bookingPetName by remember(activePet) { mutableStateOf(activePet.name) }
        var bookingOwnerName by remember(userNickname) { mutableStateOf(userNickname) }
        var vetQuestionsInput by remember { mutableStateOf("") }
        var usePointsAmount by remember { mutableIntStateOf(0) }
        val userCoupons = remember {
            mutableStateListOf<CouponItem>().apply {
                addAll(PersistentStorageManager.loadCouponList(context).filter { !it.isUsed })
            }
        }
        var selectedCoupon by remember { mutableStateOf<CouponItem?>(null) }

        LaunchedEffect(showBookingDialog, currentUserId) {
            if (showBookingDialog) {
                val freshCoupons = PersistentStorageManager.loadCouponList(context).filter { !it.isUsed }
                userCoupons.clear()
                userCoupons.addAll(freshCoupons)
                if (selectedCoupon != null && freshCoupons.none { it.id == selectedCoupon?.id }) {
                    selectedCoupon = null
                }
            }
        }

        // 0. 서비스 트림 선택 (3가지 트림: 🚨 긴급 출동 / 📅 예약 진료 / 🚗 미예약 이동)
        var selectedServiceTrim by remember(selectedTrimType) { mutableStateOf(selectedTrimType) }
        var selectedWaitingPackage by remember(pendingPrefillWaitingPackage) { mutableIntStateOf(pendingPrefillWaitingPackage) } // 0: 기본 30분 무료, 2: 총 2시간 패키지(20,000원), 3: 총 3시간 패키지(35,000원)

        // 1. 진료 목적 다중 선택 (중복 체크 가능)
        var isCareSelected by remember { mutableStateOf(true) }
        var isMedicineSelected by remember { mutableStateOf(false) }
        var isSurgerySelected by remember { mutableStateOf(false) }

        // 2. 진료 과목 선택
        var selectedDepartment by remember { mutableStateOf("내과") }
        val departments = listOf("내과", "외과", "안과", "피부과", "치과(스케일링)", "정형외과", "수술(마취)", "암센터(종양)", "기타")

        // 3. 과목별 대표 증상 및 수술/암센터 항목 맵
        val departmentSymptomsMap = mapOf(
            "내과" to listOf("감기/기침", "구토/토함", "식욕부진", "설사/무른변", "기력저하", "예방접종/항체검사"),
            "외과" to listOf("슬개골 탈구", "다리 절뚝거림", "상처/외상", "통증/비명", "탈장/혹 수술"),
            "안과" to listOf("눈곱/눈물고임", "눈 충혈", "눈 못뜸", "백내장/혼탁", "안구 수술 상담"),
            "피부과" to listOf("가려움증/긁음", "탈모/털빠짐", "피부 발진", "각질/비듬", "알러지 검사"),
            "치과(스케일링)" to listOf("스케일링(치석제거)", "발치(유치/동요치)", "입냄새/구취", "잇몸 출혈/통증", "구강 검진"),
            "정형외과" to listOf("슬개골 탈구 2~3기", "십자인대 파열", "골절 의심", "관절염/보행장애"),
            "수술(마취)" to listOf("중성화 수술 (남아/여아)", "전신마취 사전검사", "스케일링&발치 수술", "종양/혹 제거 수술", "슬개골 교정 수술", "복부/외과 수술"),
            "암센터(종양)" to listOf("종양/혹 정밀 조직검사", "유선종양/복부종양 수술", "항암 치료 & 면역 관리", "CT/초음파 정밀 영상의학", "암 통증 완화 케어"),
            "기타" to listOf("진료 과목 잘 모름 (수의사 상담)", "원인 불명/이상 증세", "전반적 건강이상/종합상담", "병원 도착 후 진단 희망", "행동 이상/기력 쇠약")
        )

        val selectedSymptoms = remember { mutableStateListOf<String>() }
        var customSymptomNote by remember(pendingPrefillNote) { mutableStateOf(pendingPrefillNote) }
        var familyPhone by remember { mutableStateOf("") }

        // ⭐ 단골 병원 & 단골 집 주소 즐겨찾기 리스트
        val favoriteHospitals = remember {
            mutableStateListOf<String>().apply {
                addAll(PersistentStorageManager.loadFavoriteHospitals(context))
            }
        }
        val favoriteAddresses = remember {
            mutableStateListOf<Pair<String, String>>().apply {
                addAll(PersistentStorageManager.loadFavoriteAddresses(context))
            }
        }

        // 6. 펫보험 가입 유무 및 진단서 수령 선택
        var hasPetInsurance by remember { mutableStateOf(false) }
        var selectedInsuranceCompany by remember { mutableStateOf("메리츠 펫퍼민트") }
        val insuranceCompanies = listOf("메리츠 펫퍼민트", "DB손해보험 펫", "KB손해보험 펫", "삼성화재 펫", "현대해상 펫", "기타 펫보험")

        // 4. 부산 동물병원 리스트 연계 선택 상태 (2-4: 최근 이용 병원 → 내 반려동물 주 이용 병원 → 단골 병원 순 자동 기억)
        val rememberedHospital = remember(activePet, pendingPrefillHospital) {
            pendingPrefillHospital.ifBlank {
                PersistentStorageManager.loadLastBookedHospital(context).ifBlank {
                    activePet.hospital.trim().ifBlank {
                        favoriteHospitals.firstOrNull().orEmpty()
                    }
                }
            }
        }
        var selectedHospitalName by remember(rememberedHospital) {
            mutableStateOf(rememberedHospital.ifBlank { "명지24시온누리메디컬센터" })
        }
        var isCustomHospital by remember { mutableStateOf(false) }
        var customHospitalName by remember(rememberedHospital) {
            mutableStateOf(rememberedHospital)
        }
        var isHospitalDropdownExpanded by remember { mutableStateOf(false) }
        var showBookingHospitalPicker by remember { mutableStateOf(false) }

        // 5. 자택 안심 출입 설정 (부재 시 도어락 / 스마트키 / 비밀번호 보안)
        var homeEntryType by remember { mutableStateOf("보호자 자택 상주 (직접 배웅)") }
        val entryTypes = listOf("보호자 자택 상주", "🔑 도어락 비밀번호", "📱 스마트키 / 블루투스", "📦 경비실 / 열쇠보관함")
        var lobbyPassword by remember { mutableStateOf("") }
        var isLobbyPasswordVisible by remember { mutableStateOf(false) }
        var doorlockPassword by remember { mutableStateOf("") }
        var isPasswordVisible by remember { mutableStateOf(false) }
        var doorlockLiabilityAgreed by remember { mutableStateOf(false) }
        var doorlockSignatureDataUrl by remember { mutableStateOf("") }
        var doorlockSignedAt by remember { mutableLongStateOf(0L) }
        var showDoorlockAgreementDialog by remember { mutableStateOf(false) }
        var homeEntryNote by remember { mutableStateOf("") }
        var doorlockPhotoUri by remember { mutableStateOf<android.net.Uri?>(null) }
        val doorlockPhotoLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.GetContent()
        ) { uri ->
            doorlockPhotoUri = uri
        }

        // 💳 간편결제 수단 선택 (네이버페이 / 카카오페이 / 토스페이 / 일반 신용카드)
        var selectedPaymentMethod by remember { mutableStateOf("토스페이") }
        var bookingStep by remember { mutableIntStateOf(1) }
        var showTrimSelector by remember { mutableStateOf(false) }
        val selectedTagsList = remember { mutableStateListOf<String>() }
        var showIdentityVerificationDialog by remember { mutableStateOf(false) }
        var pendingVerificationAction by remember { mutableStateOf<((String, String) -> Unit)?>(null) }
        var showTossSandboxDialog by remember { mutableStateOf(false) }
        var pendingTossOrderName by remember { mutableStateOf("") }
        var pendingTossAmount by remember { mutableIntStateOf(0) }
        var pendingTossCustomerName by remember { mutableStateOf("") }
        var pendingTossSuccessAction by remember { mutableStateOf<((com.baldong.app.ui.payment.TossPaymentResult?) -> Unit)?>(null) }
        var isMultiPetSelected by remember { mutableStateOf(false) }
        var multiPetCount by remember { mutableIntStateOf(2) }
        var bookingDistanceEstimate by remember {
            mutableStateOf<com.baldong.app.domain.HospitalDistanceEngine.RoundTripEstimate?>(null)
        }
        var vetFeeApprovalLimit by remember {
            mutableStateOf(com.baldong.app.ui.components.VET_FEE_APPROVAL_OPTIONS.first())
        }
        var proxyConsentAgreed by remember { mutableStateOf(false) }
        var proxySignatureDataUrl by remember { mutableStateOf("") }

        val targetBookingHospitalForDist = customHospitalName.trim().ifEmpty {
            if (isHospitalReserved) "명지24시온누리메디컬센터" else "명지 인근 24시 추천 병원"
        }
        LaunchedEffect(userAddress, targetBookingHospitalForDist) {
            bookingDistanceEstimate = com.baldong.app.ui.components.resolvePickupToHospitalEstimate(
                context = context,
                pickupAddress = userAddress,
                hospitalName = targetBookingHospitalForDist
            )
        }

        // 📅 A-1 예약 날짜(오늘~+13일) + 병원 휴무·점심·접수마감 & 동시간대 배차 정원 실시간 검증
        val bookingDateOptions = remember {
            com.baldong.app.domain.BookingScheduleValidator.buildUpcomingDateOptions(14)
        }
        var selectedBookingDateOpt by remember { mutableStateOf(bookingDateOptions.first()) }
        var cloudOrdersForCapacity by remember { mutableStateOf<List<BookingItem>>(emptyList()) }
        DisposableEffect(showBookingDialog) {
            val reg = com.baldong.app.data.firebase.FirebaseSyncManager.listenToCloudOrders { orders ->
                cloudOrdersForCapacity = orders
            }
            onDispose { reg?.remove() }
        }
        val mergedOrdersForCapacity = remember(existingBookings, cloudOrdersForCapacity) {
            val map = LinkedHashMap<String, BookingItem>()
            existingBookings.forEach { map[it.id] = it }
            cloudOrdersForCapacity.forEach { map[it.id] = it }
            map.values.toList()
        }
        val matchedBookingHospitalObj = remember(customHospitalName, hospitals.size) {
            val q = customHospitalName.trim()
            if (q.isBlank()) null
            else hospitals.firstOrNull { it.name.equals(q, ignoreCase = true) }
                ?: hospitals.firstOrNull { q.contains(it.name, ignoreCase = true) || it.name.contains(q, ignoreCase = true) }
        }
        val formattedBookingDateTime = remember(selectedBookingDateOpt, selectedBookingTime) {
            com.baldong.app.domain.BookingScheduleValidator.formatBookingTimeLabel(
                selectedBookingDateOpt,
                selectedBookingTime
            )
        }
        val bookingHoursResult = remember(matchedBookingHospitalObj, customHospitalName, selectedBookingDateOpt, selectedBookingTime) {
            com.baldong.app.domain.BookingScheduleValidator.validateHospitalHours(
                hospitalName = matchedBookingHospitalObj?.name ?: customHospitalName.trim().ifBlank { "선택 병원" },
                businessHours = matchedBookingHospitalObj?.businessHours.orEmpty(),
                additionalServices = matchedBookingHospitalObj?.additionalServices.orEmpty(),
                dateOption = selectedBookingDateOpt,
                selectedTimeSlot = selectedBookingTime
            )
        }
        val bookingSlotResult = remember(mergedOrdersForCapacity, selectedBookingDateOpt, selectedBookingTime) {
            com.baldong.app.domain.BookingScheduleValidator.checkSlotCapacity(
                existingBookings = mergedOrdersForCapacity,
                targetDateYmd = selectedBookingDateOpt.ymd,
                targetTimeSlot = selectedBookingTime,
                maxCapacity = com.baldong.app.domain.BookingScheduleValidator.DEFAULT_SLOT_CAPACITY
            )
        }

        val bookingDistanceSurcharge = bookingDistanceEstimate?.distanceSurcharge ?: 0
        val activePetWeightNum = activePet.weight.replace("[^0-9.]".toRegex(), "").toDoubleOrNull() ?: 4.0
        val preCouponGross = com.baldong.app.domain.BookingPricingEngine.calculatePrice(
            serviceTrim = selectedServiceTrim,
            isMultiPet = isMultiPetSelected,
            petCount = multiPetCount,
            waitingPackageHours = selectedWaitingPackage,
            couponDiscount = 0,
            requestedPoints = 0,
            availableUserPoints = 0,
            petWeightKg = activePetWeightNum,
            distanceSurcharge = bookingDistanceSurcharge
        ).grossTotal
        val validSelectedCoupon = selectedCoupon?.takeIf { !it.isUsed && preCouponGross >= it.minOrderAmount }
        val bookingBreakdown = com.baldong.app.domain.BookingPricingEngine.calculatePrice(
            serviceTrim = selectedServiceTrim,
            isMultiPet = isMultiPetSelected,
            petCount = multiPetCount,
            waitingPackageHours = selectedWaitingPackage,
            couponDiscount = validSelectedCoupon?.discountAmount ?: 0,
            requestedPoints = usePointsAmount,
            availableUserPoints = userPoints,
            petWeightKg = activePetWeightNum,
            distanceSurcharge = bookingDistanceSurcharge
        )
        val bookingMaxUsablePoints = kotlin.math.min(
            userPoints,
            (bookingBreakdown.grossTotal - bookingBreakdown.couponDiscount).coerceAtLeast(0)
        )

        var showPetAddressEditor by remember(showBookingDialog) {
            mutableStateOf(userAddress.trim().isBlank() || bookingPetName.trim().isBlank())
        }
        var expandMedicalAccordion by remember(showBookingDialog, pendingPrefillNote) {
            mutableStateOf(pendingPrefillNote.isNotBlank())
        }
        var expandInsuranceAccordion by remember(showBookingDialog) { mutableStateOf(false) }
        var expandPersonalityAccordion by remember(showBookingDialog) { mutableStateOf(false) }

        val wonFormatter = remember { java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA) }
        val stickyTotalFormatted = wonFormatter.format(bookingBreakdown.finalPayableAmount)
        val stickyBreakdownParts = buildList {
            add("기본 ${wonFormatter.format(bookingBreakdown.basePrice)}")
            if (bookingBreakdown.multiPetAddOn > 0) add("다둥이 +${wonFormatter.format(bookingBreakdown.multiPetAddOn)}")
            if (bookingDistanceSurcharge > 0) add("거리 +${wonFormatter.format(bookingDistanceSurcharge)}")
            if (bookingBreakdown.waitingPackagePrice > 0) add("대기 +${wonFormatter.format(bookingBreakdown.waitingPackagePrice)}")
            if (bookingBreakdown.weightSurcharge > 0) add("체중 +${wonFormatter.format(bookingBreakdown.weightSurcharge)}")
            val totalDiscount = bookingBreakdown.couponDiscount + bookingBreakdown.appliedPoints
            if (totalDiscount > 0) add("할인 -${wonFormatter.format(totalDiscount)}")
        }
        val stickyBreakdownSummary = stickyBreakdownParts.joinToString(" · ")

        val closeBookingDialog = {
            showBookingDialog = false
            bookingStep = 1
            pendingPrefillHospital = ""
            pendingPrefillNote = ""
            pendingPrefillBanner = ""
            pendingPrefillWaitingPackage = 0
        }

        val step1ValidateAndNext = {
            if (bookingPetName.trim().isBlank()) {
                Toast.makeText(context, "🐾 동행할 반려동물 이름을 입력해 주세요.", Toast.LENGTH_SHORT).show()
                showPetAddressEditor = true
            } else if (userAddress.trim().isBlank()) {
                Toast.makeText(context, "📍 픽업 자택 도로명 주소를 먼저 검색해 주세요!", Toast.LENGTH_SHORT).show()
                showPetAddressEditor = true
                showPostalCodeSearchDialog = true
            } else if (customHospitalName.isBlank()) {
                Toast.makeText(context, "방문하실 동물병원을 부산 동물병원 리스트에서 선택해 주세요.", Toast.LENGTH_SHORT).show()
                showBookingHospitalPicker = true
            } else if (bookingHoursResult.severity == com.baldong.app.domain.BookingScheduleValidator.ScheduleSeverity.BLOCKED) {
                Toast.makeText(context, "${bookingHoursResult.title} — 다른 날짜 또는 시간을 선택해 주세요.", Toast.LENGTH_LONG).show()
            } else if (bookingSlotResult.severity == com.baldong.app.domain.BookingScheduleValidator.ScheduleSeverity.BLOCKED) {
                Toast.makeText(context, "${bookingSlotResult.title} — 추천 빈 시간대를 선택해 주세요.", Toast.LENGTH_LONG).show()
            } else if (isHospitalReserved && allBookingTimeSlots.indexOf(hospitalReservedTime) > 0 && allBookingTimeSlots.indexOf(selectedBookingTime) >= allBookingTimeSlots.indexOf(hospitalReservedTime)) {
                Toast.makeText(context, "🕒 가드 픽업 시각($selectedBookingTime)은 병원 예약 시각($hospitalReservedTime)보다 이전이어야 합니다.", Toast.LENGTH_LONG).show()
                showTimeSlotPicker = true
            } else {
                bookingStep = 2
            }
        }

        val step2ValidateAndNext = {
            if (homeEntryType.contains("도어락") && (!doorlockLiabilityAgreed || doorlockSignatureDataUrl.isBlank())) {
                Toast.makeText(context, "🔐 도어락 출입 보안 유의사항 동의 및 전자 서명을 완료해 주세요.", Toast.LENGTH_LONG).show()
                showDoorlockAgreementDialog = true
            } else if (homeEntryType.contains("도어락") && doorlockPassword.trim().isBlank()) {
                Toast.makeText(context, "🔑 자택 도어락 비밀번호를 입력해 주세요.", Toast.LENGTH_SHORT).show()
            } else {
                bookingStep = 3
            }
        }

        androidx.compose.ui.window.Dialog(
            onDismissRequest = closeBookingDialog,
            properties = androidx.compose.ui.window.DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnClickOutside = false
            )
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .fillMaxHeight(0.92f),
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFFF8FAFC),
                shadowElevation = 12.dp
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // ═══ 상단 3단계 프로그레스 헤더 ═══
                    Surface(
                        color = Color.White,
                        shadowElevation = 2.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = when (bookingStep) {
                                            1 -> "🚗 병원 동행 예약"
                                            2 -> "🔑 출입 방식 · 케어 옵션"
                                            else -> "💳 최종 확인 · 서명 · 결제"
                                        },
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 17.sp,
                                        color = if (selectedServiceTrim.contains("긴급") && bookingStep == 1) Color(0xFFDC2626) else Color(0xFF0F172A)
                                    )
                                    Text(
                                        text = when (bookingStep) {
                                            1 -> "필수 정보 4가지만 확인하면 30초 만에 예약됩니다"
                                            2 -> "자택 출입 방식과 필요한 케어 옵션만 선택하세요"
                                            else -> "대리 위임 서명과 최종 금액을 확인하고 접수하세요"
                                        },
                                        fontSize = 11.sp,
                                        color = Color(0xFF64748B)
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color(0xFFE0F2FE)
                                    ) {
                                        Text(
                                            text = "$bookingStep / 3 단계",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFF0284C7),
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                        )
                                    }
                                    Surface(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clickable { closeBookingDialog() },
                                        shape = CircleShape,
                                        color = Color(0xFFF1F5F9)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text("✕", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF475569))
                                        }
                                    }
                                }
                            }

                            if (pendingPrefillBanner.isNotBlank() && bookingStep == 1) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFFECFDF5),
                                    border = BorderStroke(1.dp, Color(0xFFA7F3D0)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        pendingPrefillBanner,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0F766E),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }

                            // 3단계 프로그레스 세그먼트 바 (이전 단계 클릭 이동 지원)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val stepLabels = listOf("1. 기본 예약", "2. 출입·옵션", "3. 서명·결제")
                                stepLabels.forEachIndexed { idx, label ->
                                    val stepNum = idx + 1
                                    val isCurrent = bookingStep == stepNum
                                    val isPassed = bookingStep > stepNum
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable(enabled = stepNum < bookingStep) { bookingStep = stepNum },
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(4.dp)
                                                .background(
                                                    when {
                                                        isCurrent -> Color(0xFF0284C7)
                                                        isPassed -> Color(0xFF10B981)
                                                        else -> Color(0xFFE2E8F0)
                                                    },
                                                    RoundedCornerShape(999.dp)
                                                )
                                        )
                                        Text(
                                            text = if (isPassed) "✓ $label" else label,
                                            fontSize = 10.sp,
                                            fontWeight = if (isCurrent || isPassed) FontWeight.Bold else FontWeight.Medium,
                                            color = when {
                                                isCurrent -> Color(0xFF0284C7)
                                                isPassed -> Color(0xFF059669)
                                                else -> Color(0xFF94A3B8)
                                            },
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.fillMaxWidth(),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // ═══ 중앙 스크롤 컨텐츠 (Step 1 / 2 / 3) ═══
                    if (bookingStep == 1) {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentPadding = PaddingValues(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // 1) 서비스 유형 3분할 칩
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text("1. 서비스 유형 선택", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                        val isTrim1 = !(selectedServiceTrim.contains("미예약") || selectedServiceTrim.contains("당일") || selectedServiceTrim.contains("긴급") || selectedServiceTrim.contains("응급"))
                                        val isTrim2 = selectedServiceTrim.contains("미예약") || selectedServiceTrim.contains("당일")
                                        val isTrim3 = selectedServiceTrim.contains("긴급") || selectedServiceTrim.contains("응급")

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Surface(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clickable {
                                                        isHospitalReserved = true
                                                        selectedServiceTrim = "📅 예약 진료 (예약 O)"
                                                        selectedTrimType = "📅 예약 진료 (예약 O)"
                                                    },
                                                shape = RoundedCornerShape(11.dp),
                                                color = if (isTrim1) Color(0xFFEFF6FF) else Color(0xFFF8FAFC),
                                                border = BorderStroke(if (isTrim1) 1.8.dp else 1.dp, if (isTrim1) Color(0xFF0284C7) else Color(0xFFE2E8F0))
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(vertical = 9.dp, horizontal = 6.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Text("📅 예약 진료", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = if (isTrim1) Color(0xFF0369A1) else Color(0xFF334155), maxLines = 1)
                                                    Text("35,000원", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = if (isTrim1) Color(0xFF0284C7) else Color(0xFF64748B))
                                                }
                                            }
                                            Surface(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clickable {
                                                        isHospitalReserved = false
                                                        selectedServiceTrim = "🚗 당일 이동 (미예약)"
                                                        selectedTrimType = "🚗 당일 이동 (미예약)"
                                                    },
                                                shape = RoundedCornerShape(11.dp),
                                                color = if (isTrim2) Color(0xFFFFFBEB) else Color(0xFFF8FAFC),
                                                border = BorderStroke(if (isTrim2) 1.8.dp else 1.dp, if (isTrim2) Color(0xFFD97706) else Color(0xFFE2E8F0))
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(vertical = 9.dp, horizontal = 6.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Text("🚗 당일 미예약", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = if (isTrim2) Color(0xFFB45309) else Color(0xFF334155), maxLines = 1)
                                                    Text("42,000원", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = if (isTrim2) Color(0xFFD97706) else Color(0xFF64748B))
                                                }
                                            }
                                            Surface(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clickable {
                                                        isHospitalReserved = false
                                                        selectedServiceTrim = "🚨 긴급 출동 (응급)"
                                                        selectedTrimType = "🚨 긴급 출동 (응급)"
                                                    },
                                                shape = RoundedCornerShape(11.dp),
                                                color = if (isTrim3) Color(0xFFFEF2F2) else Color(0xFFF8FAFC),
                                                border = BorderStroke(if (isTrim3) 1.8.dp else 1.dp, if (isTrim3) Color(0xFFDC2626) else Color(0xFFE2E8F0))
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(vertical = 9.dp, horizontal = 6.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Text("🚨 긴급 출동", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = if (isTrim3) Color(0xFFB91C1C) else Color(0xFF334155), maxLines = 1)
                                                    Text("59,000원", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = if (isTrim3) Color(0xFFDC2626) else Color(0xFF64748B))
                                                }
                                            }
                                        }
                                        Text(
                                            text = when {
                                                isTrim3 -> "🚨 운영시간(09:00~19:00) 내 최우선 속응 케어카 즉시 배차"
                                                isTrim1 -> "📅 병원 예약 완료 건 · 왕복 10km & 기본 대기 30분 무료 포함"
                                                else -> "🚗 당일 미예약 현장 접수 대행 · 왕복 10km & 기본 대기 30분 무료 포함"
                                            },
                                            fontSize = 10.5.sp,
                                            color = Color(0xFF64748B)
                                        )
                                    }
                                }
                            }

                            // 2) 아이 & 픽업 주소 자동완성 요약 카드 (클릭 시 상세 편집 펼침)
                            item {
                                val isCurrentAddrFav = favoriteAddresses.any {
                                    it.first == userAddress.trim() && it.second == userDetailAddress.trim()
                                }
                                val activeSummaryPet = petList.firstOrNull { !isMultiPetSelected && it.name == bookingPetName } ?: activePet
                                val extraPetFeeLabel = if (selectedServiceTrim.contains("긴급")) "+25,000원" else "+15,000원"

                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(1.dp, if (userAddress.isBlank()) Color(0xFFF59E0B) else Color(0xFFE2E8F0))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(9.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text("2. 아이 & 픽업 주소", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                                Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFECFDF5)) {
                                                    Text(
                                                        "자동 완성",
                                                        fontSize = 9.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color(0xFF059669),
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = if (showPetAddressEditor) "접기 ▴" else "변경 ›",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF0284C7),
                                                modifier = Modifier
                                                    .clickable { showPetAddressEditor = !showPetAddressEditor }
                                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                                            )
                                        }

                                        // 요약 박스 (항상 간결하게 핵심 표시 + 원터치 2마리 동반 토글)
                                        Surface(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { showPetAddressEditor = !showPetAddressEditor },
                                            shape = RoundedCornerShape(11.dp),
                                            color = Color(0xFFF8FAFC),
                                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(11.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    val petEmoji = if (selectedSpecies.contains("고양이")) "🐱" else "🐶"
                                                    val petSubInfo = listOfNotNull(
                                                        activeSummaryPet.type.takeIf { it.isNotBlank() },
                                                        activeSummaryPet.weight.takeIf { it.isNotBlank() }
                                                    ).joinToString(" · ")
                                                    Text(
                                                        text = "$petEmoji ${bookingPetName.ifBlank { "이름 미입력" }}" + if (petSubInfo.isNotBlank() && !isMultiPetSelected) " ($petSubInfo)" else "",
                                                        fontWeight = FontWeight.ExtraBold,
                                                        fontSize = 13.sp,
                                                        color = Color(0xFF0F172A),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Surface(
                                                        modifier = Modifier.clickable {
                                                            if (isMultiPetSelected) {
                                                                isMultiPetSelected = false
                                                                multiPetCount = 1
                                                                bookingPetName = activePet.name
                                                                selectedSpecies = activePet.species
                                                            } else {
                                                                isMultiPetSelected = true
                                                                multiPetCount = 2
                                                                bookingPetName = if (petList.size >= 2) {
                                                                    "${petList[0].name} + ${petList[1].name} (동반)"
                                                                } else {
                                                                    "${activePet.name.ifBlank { "우리 아이" }} 외 1마리 (2마리 동반)"
                                                                }
                                                                selectedSpecies = if (selectedSpecies.contains("고양이")) "고양이 2마리" else "강아지 2마리"
                                                            }
                                                        },
                                                        shape = RoundedCornerShape(999.dp),
                                                        color = if (isMultiPetSelected) Color(0xFF0D9488) else Color(0xFFE0F2FE),
                                                        border = if (isMultiPetSelected) null else BorderStroke(1.dp, Color(0xFF7DD3FC))
                                                    ) {
                                                        Text(
                                                            text = if (isMultiPetSelected) "✓ 2마리 동반 ($extraPetFeeLabel)" else "+ 2마리 동반",
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (isMultiPetSelected) Color.White else Color(0xFF0369A1),
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = "📍 ${("$userAddress $userDetailAddress").trim().ifBlank { "자택 픽업 주소를 입력해 주세요 (터치)" }}",
                                                    fontSize = 12.sp,
                                                    color = if (userAddress.isBlank()) Color(0xFFD97706) else Color(0xFF334155),
                                                    fontWeight = if (userAddress.isBlank()) FontWeight.Bold else FontWeight.Medium,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "👤 ${bookingOwnerName.ifBlank { "보호자" }} · ${userPhone.ifBlank { "연락처 미등록" }}",
                                                    fontSize = 11.sp,
                                                    color = Color(0xFF64748B)
                                                )
                                            }
                                        }

                                        if (showPetAddressEditor) {
                                            HorizontalDivider(color = Color(0xFFF1F5F9))
                                            // 아이 원터치 선택 칩
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                petList.forEach { pet ->
                                                    val isPetSel = (!isMultiPetSelected && bookingPetName == pet.name)
                                                    FilterChip(
                                                        selected = isPetSel,
                                                        onClick = {
                                                            isMultiPetSelected = false
                                                            multiPetCount = 1
                                                            bookingPetName = pet.name
                                                            selectedSpecies = pet.species
                                                            if (pet.hospital.isNotBlank()) {
                                                                customHospitalName = pet.hospital.trim()
                                                                selectedHospitalName = pet.hospital.trim()
                                                            }
                                                        },
                                                        label = { Text("${if (pet.species == "고양이") "🐱" else "🐶"} ${pet.name} (${pet.type})", fontSize = 11.sp) },
                                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFF0284C7), selectedLabelColor = Color.White)
                                                    )
                                                }
                                            }

                                            // 강아지 / 고양이 구분
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                FilterChip(
                                                    selected = (selectedSpecies.contains("강아지") && !selectedSpecies.contains("고양이")),
                                                    onClick = { selectedSpecies = if (isMultiPetSelected) "강아지 ${multiPetCount}마리" else "강아지" },
                                                    label = { Text(if (isMultiPetSelected) "🐶 강아지만" else "🐶 강아지", fontWeight = FontWeight.Bold, fontSize = 11.5.sp) },
                                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFF0284C7), selectedLabelColor = Color.White),
                                                    modifier = Modifier.weight(1f)
                                                )
                                                FilterChip(
                                                    selected = (selectedSpecies.contains("고양이") && !selectedSpecies.contains("강아지")),
                                                    onClick = { selectedSpecies = if (isMultiPetSelected) "고양이 ${multiPetCount}마리" else "고양이" },
                                                    label = { Text(if (isMultiPetSelected) "🐱 고양이만" else "🐱 고양이", fontWeight = FontWeight.Bold, fontSize = 11.5.sp) },
                                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFF0284C7), selectedLabelColor = Color.White),
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }

                                            OutlinedTextField(
                                                value = bookingPetName,
                                                onValueChange = { bookingPetName = it },
                                                label = { Text("반려동물 이름") },
                                                modifier = Modifier.fillMaxWidth(),
                                                singleLine = true
                                            )

                                            // 단골 주소 즐겨찾기 바
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text("📍 자택 픽업 주소", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF334155))
                                                Surface(
                                                    modifier = Modifier.clickable {
                                                        if (userAddress.isBlank()) {
                                                            Toast.makeText(context, "주소를 먼저 입력해 주세요.", Toast.LENGTH_SHORT).show()
                                                        } else {
                                                            val updated = PersistentStorageManager.toggleFavoriteAddress(context, userAddress, userDetailAddress)
                                                            favoriteAddresses.clear()
                                                            favoriteAddresses.addAll(updated)
                                                            Toast.makeText(
                                                                context,
                                                                if (!isCurrentAddrFav) "⭐ 단골 픽업 주소에 등록되었습니다!" else "단골 주소 즐겨찾기가 해제되었습니다.",
                                                                Toast.LENGTH_SHORT
                                                            ).show()
                                                        }
                                                    },
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = if (isCurrentAddrFav) Color(0xFFFEF3C7) else Color(0xFFE0F2FE)
                                                ) {
                                                    Text(
                                                        if (isCurrentAddrFav) "★ 단골 해제" else "⭐ 단골 저장",
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (isCurrentAddrFav) Color(0xFFB45309) else Color(0xFF0284C7),
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                    )
                                                }
                                            }

                                            if (favoriteAddresses.isNotEmpty()) {
                                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                                    items(favoriteAddresses.size) { idx ->
                                                        val (favAddr, favDetail) = favoriteAddresses[idx]
                                                        val isSelected = (userAddress.trim() == favAddr && userDetailAddress.trim() == favDetail)
                                                        FilterChip(
                                                            selected = isSelected,
                                                            onClick = {
                                                                userAddress = favAddr
                                                                userDetailAddress = favDetail
                                                                PersistentStorageManager.saveUserProfile(context, userNickname, userPhone, favAddr, favDetail, PersistentStorageManager.loadRegisteredCard(context))
                                                                val realName = PersistentStorageManager.loadOwnerRealName(context, userNickname).ifBlank { userNickname }
                                                                com.baldong.app.data.firebase.FirebaseSyncManager.syncUserProfileToCloud(
                                                                    userId = PersistentStorageManager.loadUserId(context),
                                                                    name = realName,
                                                                    ownerRealName = realName,
                                                                    phone = userPhone,
                                                                    email = PersistentStorageManager.loadUserEmail(context),
                                                                    provider = PersistentStorageManager.loadUserProvider(context),
                                                                    address = favAddr,
                                                                    detailAddress = favDetail,
                                                                    points = -1,
                                                                    syncAddressFields = true
                                                                )
                                                                Toast.makeText(context, "📍 단골 주소가 선택되었습니다!", Toast.LENGTH_SHORT).show()
                                                            },
                                                            label = { Text("⭐ ${favAddr.take(16)}${if (favAddr.length > 16) "…" else ""}", fontSize = 11.sp) },
                                                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFFFEF3C7), selectedLabelColor = Color(0xFF92400E))
                                                        )
                                                    }
                                                }
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                OutlinedTextField(
                                                    value = userAddress,
                                                    onValueChange = {
                                                        userAddress = it
                                                        PersistentStorageManager.saveUserProfile(context, userNickname, userPhone, it, userDetailAddress, PersistentStorageManager.loadRegisteredCard(context))
                                                    },
                                                    label = { Text("자택 도로명 / 아파트 주소") },
                                                    placeholder = { Text("예: 부산 강서구 명지국제8로 150") },
                                                    modifier = Modifier.weight(1f),
                                                    maxLines = 2
                                                )
                                                Button(
                                                    onClick = { showPostalCodeSearchDialog = true },
                                                    shape = RoundedCornerShape(10.dp),
                                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                                    modifier = Modifier.height(54.dp)
                                                ) {
                                                    Text("🔍\n주소검색", fontSize = 10.5.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                                                }
                                            }

                                            OutlinedTextField(
                                                value = userDetailAddress,
                                                onValueChange = {
                                                    userDetailAddress = it
                                                    PersistentStorageManager.saveUserProfile(context, userNickname, userPhone, userAddress, it, PersistentStorageManager.loadRegisteredCard(context))
                                                },
                                                label = { Text("동/호수 및 건물 상세 주소 (예: 101동 1502호)") },
                                                modifier = Modifier.fillMaxWidth(),
                                                singleLine = true
                                            )
                                        }
                                    }
                                }
                            }

                            // 3) 방문할 동물병원 & 예상 왕복 거리 카드 (10km 초과 시 오렌지 하이라이트 자동 전환)
                            item {
                                val currentBookingPet = petList.firstOrNull { !isMultiPetSelected && it.name == bookingPetName } ?: activePet
                                val primaryPetHospital = currentBookingPet.hospital.trim()
                                val selectedHospitalObj = hospitals.firstOrNull { it.name == customHospitalName }
                                val isCurrentHospitalFav = customHospitalName.isNotBlank() && favoriteHospitals.contains(customHospitalName.trim())
                                val otherFavoriteHospitals = favoriteHospitals.filter { fav ->
                                    fav.isNotBlank() && !fav.equals(primaryPetHospital, ignoreCase = true)
                                }
                                val isOver10Km = bookingDistanceSurcharge > 0
                                val estKm = bookingDistanceEstimate?.roundTripRoadKm ?: 0.0
                                val excessKm = (estKm - 10.0).coerceAtLeast(0.0)

                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(
                                        width = if (isOver10Km) 1.8.dp else 1.2.dp,
                                        color = if (isOver10Km) Color(0xFFFB923C) else Color(0xFFBAE6FD)
                                    )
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
                                            Text("3. 방문할 동물병원", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                if (bookingDistanceEstimate != null) {
                                                    Surface(
                                                        shape = RoundedCornerShape(999.dp),
                                                        color = if (isOver10Km) Color(0xFFFFEDD5) else Color(0xFFDCFCE7)
                                                    ) {
                                                        Text(
                                                            text = if (isOver10Km) {
                                                                "거리 +${wonFormatter.format(bookingDistanceSurcharge)}원"
                                                            } else {
                                                                "왕복 ${String.format(java.util.Locale.US, "%.1f", estKm)}km · 무료"
                                                            },
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            color = if (isOver10Km) Color(0xFFC2410C) else Color(0xFF15803D),
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                        )
                                                    }
                                                }
                                                if (customHospitalName.isNotBlank()) {
                                                    Text(
                                                        text = if (isCurrentHospitalFav) "★" else "☆",
                                                        fontSize = 15.sp,
                                                        color = if (isCurrentHospitalFav) Color(0xFFF59E0B) else Color(0xFF94A3B8),
                                                        modifier = Modifier.clickable {
                                                            val updated = PersistentStorageManager.toggleFavoriteHospital(context, customHospitalName)
                                                            favoriteHospitals.clear()
                                                            favoriteHospitals.addAll(updated)
                                                            Toast.makeText(
                                                                context,
                                                                if (!isCurrentHospitalFav) "⭐ [$customHospitalName] 단골 병원 등록됨" else "단골 병원 해제됨",
                                                                Toast.LENGTH_SHORT
                                                            ).show()
                                                        }
                                                    )
                                                }
                                            }
                                        }

                                        // 선택 병원 메인 박스
                                        Surface(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { showBookingHospitalPicker = true },
                                            shape = RoundedCornerShape(11.dp),
                                            color = when {
                                                isOver10Km -> Color(0xFFFFF7ED)
                                                customHospitalName.isNotBlank() -> Color(0xFFF0F9FF)
                                                else -> Color(0xFFF8FAFC)
                                            },
                                            border = BorderStroke(
                                                1.dp,
                                                when {
                                                    isOver10Km -> Color(0xFFFDBA74)
                                                    customHospitalName.isNotBlank() -> Color(0xFF7DD3FC)
                                                    else -> Color(0xFFCBD5E1)
                                                }
                                            )
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 11.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                    if (customHospitalName.isNotBlank()) {
                                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                                            Text(
                                                                text = "🏥 $customHospitalName",
                                                                fontSize = 13.5.sp,
                                                                fontWeight = FontWeight.ExtraBold,
                                                                color = if (isOver10Km) Color(0xFF9A3412) else Color(0xFF0369A1),
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                                modifier = Modifier.weight(1f, fill = false)
                                                            )
                                                            if (selectedHospitalObj != null) {
                                                                Surface(
                                                                    shape = RoundedCornerShape(4.dp),
                                                                    color = if (selectedHospitalObj.type.contains("24시")) Color(0xFFFFE4E6) else Color(0xFFDCFCE7)
                                                                ) {
                                                                    Text(
                                                                        selectedHospitalObj.type,
                                                                        fontSize = 9.sp,
                                                                        fontWeight = FontWeight.Bold,
                                                                        color = if (selectedHospitalObj.type.contains("24시")) Color(0xFFE11D48) else Color(0xFF059669),
                                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                                                        maxLines = 1
                                                                    )
                                                                }
                                                            }
                                                        }
                                                        Text(
                                                            text = selectedHospitalObj?.let { "📍 ${it.region} · ${it.address}" }
                                                                ?: "카카오내비 기준 왕복 10km 무료 · 초과 1km당 850원 사전 확정",
                                                            fontSize = 11.sp,
                                                            color = Color(0xFF64748B),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    } else {
                                                        Text("🏥 동물병원 리스트에서 선택 (필수)", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                                                        Text("터치하여 부산·양산 동물병원을 선택해 주세요", fontSize = 11.sp, color = Color(0xFF64748B))
                                                    }
                                                }
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = if (customHospitalName.isNotBlank()) "병원 변경 ›" else "선택 ›",
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = if (isOver10Km) Color(0xFFEA580C) else Color(0xFF0284C7)
                                                )
                                            }
                                        }

                                        // 10km 초과 시 거리요금 산정 공식 안내 박스 (카카오내비 웜 앰버 강조)
                                        if (isOver10Km && bookingDistanceEstimate != null) {
                                            Surface(
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(9.dp),
                                                color = Color(0xFFFFFBEB),
                                                border = BorderStroke(1.2.dp, Color(0xFFF59E0B))
                                            ) {
                                                val routeTag = bookingDistanceEstimate?.sourceLabel ?: "카카오내비 추천 경로 기준"
                                                Text(
                                                    text = "🚕 $routeTag · 왕복 ${String.format(java.util.Locale.US, "%.1f", estKm)}km · 초과 ${String.format(java.util.Locale.US, "%.1f", excessKm)}km × 850원 = +${wonFormatter.format(bookingDistanceSurcharge)}원 사전 확정 (운행 중 추가요금·시내 통행료 0원)",
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF92400E),
                                                    lineHeight = 14.5.sp,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                                )
                                            }
                                        } else {
                                            Text(
                                                text = "🚕 카카오내비 기준 왕복 10km 무료 포함 · 초과 시 1km당 850원 사전 확정 (시내 통행료 0원 · 회사 부담)",
                                                fontSize = 10.5.sp,
                                                color = Color(0xFF059669)
                                            )
                                        }

                                        // 주 이용 병원 & 단골 병원 원터치 칩
                                        if (primaryPetHospital.isNotBlank() || otherFavoriteHospitals.isNotEmpty()) {
                                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                                if (primaryPetHospital.isNotBlank()) {
                                                    item {
                                                        val isPrimarySel = customHospitalName.trim().equals(primaryPetHospital, ignoreCase = true)
                                                        FilterChip(
                                                            selected = isPrimarySel,
                                                            onClick = {
                                                                customHospitalName = primaryPetHospital
                                                                selectedHospitalName = primaryPetHospital
                                                            },
                                                            label = { Text("⭐ 주 이용: $primaryPetHospital", fontSize = 10.5.sp, fontWeight = FontWeight.Bold) },
                                                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFFFEF3C7), selectedLabelColor = Color(0xFF92400E))
                                                        )
                                                    }
                                                }
                                                items(otherFavoriteHospitals.size) { idx ->
                                                    val favHosp = otherFavoriteHospitals[idx]
                                                    val isPicked = customHospitalName == favHosp
                                                    FilterChip(
                                                        selected = isPicked,
                                                        onClick = {
                                                            customHospitalName = favHosp
                                                            selectedHospitalName = favHosp
                                                        },
                                                        label = { Text("⭐ $favHosp", fontSize = 10.5.sp) },
                                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFFE0F2FE), selectedLabelColor = Color(0xFF0369A1))
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // 4) 예약 날짜 & 픽업 시각 카드
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(9.dp)
                                    ) {
                                        Text(
                                            text = if (selectedServiceTrim.contains("긴급")) "4. 출동 날짜 & 픽업 시각" else "4. 예약 날짜 & 픽업 시각",
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 13.sp,
                                            color = Color(0xFF0F172A)
                                        )

                                        com.baldong.app.ui.components.BookingDateChipRow(
                                            dateOptions = bookingDateOptions,
                                            selectedYmd = selectedBookingDateOpt.ymd,
                                            hospitalName = matchedBookingHospitalObj?.name ?: customHospitalName,
                                            hospitalBusinessHours = matchedBookingHospitalObj?.businessHours.orEmpty(),
                                            hospitalTags = matchedBookingHospitalObj?.additionalServices.orEmpty(),
                                            onSelectDate = { selectedBookingDateOpt = it }
                                        )

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            if (isHospitalReserved) {
                                                Surface(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clickable { showHospitalTimePicker = true },
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = Color(0xFFF0F9FF),
                                                    border = BorderStroke(1.dp, Color(0xFF7DD3FC))
                                                ) {
                                                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                        Text("🏥 병원 예약 시각", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0369A1))
                                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                            Text(hospitalReservedTime, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0F172A))
                                                            Text("변경", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                                                        }
                                                    }
                                                }
                                            }
                                            Surface(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clickable { showTimeSlotPicker = true },
                                                shape = RoundedCornerShape(10.dp),
                                                color = Color(0xFFF8FAFC),
                                                border = BorderStroke(1.dp, Color(0xFFCBD5E1))
                                            ) {
                                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Text("🚙 가드 자택 픽업", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF475569))
                                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                        Text(selectedBookingTime, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0F172A))
                                                        Text("변경", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                                                    }
                                                }
                                            }
                                        }

                                        if (isHospitalReserved) {
                                            Text(
                                                text = "※ 가드 픽업 시각은 병원 예약 시각($hospitalReservedTime) 이전으로 선택해 주세요.",
                                                fontSize = 10.sp,
                                                color = Color(0xFF0284C7)
                                            )
                                        }

                                        com.baldong.app.ui.components.ScheduleValidationBanner(
                                            hoursResult = bookingHoursResult,
                                            slotResult = bookingSlotResult,
                                            onPickSuggestedSlot = { suggestedSlot ->
                                                val hospIdx = allBookingTimeSlots.indexOf(hospitalReservedTime)
                                                val suggIdx = allBookingTimeSlots.indexOf(suggestedSlot)
                                                if (isHospitalReserved && hospIdx > 0 && suggIdx >= hospIdx) {
                                                    Toast.makeText(
                                                        context,
                                                        "🏥 병원 예약 시각($hospitalReservedTime) 이전 시간만 선택 가능합니다.",
                                                        Toast.LENGTH_LONG
                                                    ).show()
                                                } else {
                                                    selectedBookingTime = suggestedSlot
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    } else if (bookingStep == 2) {
                        // ═══ STEP 2: 출입 방식 & 케어 옵션 (동적 펼침 + 아코디언 3종) ═══
                        val purposeLabels = buildList {
                            if (isCareSelected) add("진찰")
                            if (isMedicineSelected) add("처방약")
                            if (isSurgerySelected) add("수술/마취")
                        }
                        val medicalAccordionSummary = (if (purposeLabels.isEmpty()) "일반 진료" else purposeLabels.joinToString("·")) +
                            " · $selectedDepartment" +
                            (if (selectedSymptoms.isNotEmpty()) " (${selectedSymptoms.size}증상)" else "") +
                            (if (vetQuestionsInput.isNotBlank()) " · 질문있음" else "")

                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentPadding = PaddingValues(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // 10km 초과 시 상단 요약 스트립
                            if (bookingDistanceSurcharge > 0 && bookingDistanceEstimate != null) {
                                item {
                                    val kmStr = String.format(java.util.Locale.US, "%.1f", bookingDistanceEstimate!!.roundTripRoadKm)
                                    val excessStr = String.format(java.util.Locale.US, "%.1f", (bookingDistanceEstimate!!.roundTripRoadKm - 10.0).coerceAtLeast(0.0))
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFFFFF7ED),
                                        border = BorderStroke(1.dp, Color(0xFFFB923C))
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "📏 $targetBookingHospitalForDist · 왕복 ${kmStr}km (초과 ${excessStr}km)",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF9A3412),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "+${wonFormatter.format(bookingDistanceSurcharge)}원",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color(0xFFEA580C)
                                            )
                                        }
                                    }
                                }
                            }

                            // 1. 자택 출입 방식 (선택 시에만 해당 보안 입력란 동적 노출)
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(9.dp)
                                    ) {
                                        Text("1. 자택 출입 방식 (필수)", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                        val entryGrid = listOf(
                                            Pair("보호자 자택 상주 (직접 배웅)", "🏠 직접 배웅"),
                                            Pair("🔑 도어락 비밀번호", "🔑 도어락 비번"),
                                            Pair("📱 스마트키 / 블루투스", "📱 스마트키"),
                                            Pair("📦 경비실 / 열쇠보관함", "📦 경비실")
                                        )
                                        entryGrid.chunked(2).forEach { pairRow ->
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                pairRow.forEach { (entryValue, shortLabel) ->
                                                    val isSel = (entryValue.contains("상주") && homeEntryType.contains("상주")) ||
                                                        (entryValue.contains("도어락") && homeEntryType.contains("도어락")) ||
                                                        (entryValue.contains("스마트키") && (homeEntryType.contains("스마트키") || homeEntryType.contains("블루투스"))) ||
                                                        (entryValue.contains("경비실") && (homeEntryType.contains("경비실") || homeEntryType.contains("보관함")))
                                                    Surface(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .clickable {
                                                                if (entryValue.contains("도어락")) {
                                                                    if (!doorlockLiabilityAgreed || doorlockSignatureDataUrl.isBlank()) {
                                                                        showDoorlockAgreementDialog = true
                                                                    } else {
                                                                        homeEntryType = entryValue
                                                                    }
                                                                } else {
                                                                    homeEntryType = entryValue
                                                                }
                                                            },
                                                        shape = RoundedCornerShape(10.dp),
                                                        color = if (isSel) Color(0xFFEFF6FF) else Color(0xFFF8FAFC),
                                                        border = BorderStroke(if (isSel) 1.6.dp else 1.dp, if (isSel) Color(0xFF0284C7) else Color(0xFFE2E8F0))
                                                    ) {
                                                        Text(
                                                            text = if (isSel) "$shortLabel ✓" else shortLabel,
                                                            fontSize = 12.sp,
                                                            fontWeight = if (isSel) FontWeight.ExtraBold else FontWeight.Medium,
                                                            color = if (isSel) Color(0xFF0369A1) else Color(0xFF334155),
                                                            textAlign = TextAlign.Center,
                                                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        if (homeEntryType.contains("상주")) {
                                            Text(
                                                text = "✅ 보호자님께서 현관에서 직접 아이를 배웅해 주시는 안심 방식입니다.",
                                                fontSize = 11.sp,
                                                color = Color(0xFF059669),
                                                fontWeight = FontWeight.Medium
                                            )
                                        } else if (homeEntryType.contains("도어락")) {
                                            Surface(
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(10.dp),
                                                color = if (doorlockLiabilityAgreed && doorlockSignatureDataUrl.isNotBlank()) Color(0xFFF0FDF4) else Color(0xFFFEF2F2),
                                                border = BorderStroke(
                                                    1.dp,
                                                    if (doorlockLiabilityAgreed && doorlockSignatureDataUrl.isNotBlank()) Color(0xFF86EFAC) else Color(0xFFFCA5A5)
                                                )
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = if (doorlockLiabilityAgreed && doorlockSignatureDataUrl.isNotBlank())
                                                            "✅ 도어락 보안 유의사항 동의 · 전자서명 완료"
                                                        else
                                                            "⚠️ 도어락 보안 유의사항 동의 및 전자서명 필요",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (doorlockLiabilityAgreed && doorlockSignatureDataUrl.isNotBlank()) Color(0xFF15803D) else Color(0xFFB91C1C),
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    TextButton(
                                                        onClick = { showDoorlockAgreementDialog = true },
                                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                                    ) {
                                                        Text(
                                                            text = if (doorlockLiabilityAgreed && doorlockSignatureDataUrl.isNotBlank()) "서명 확인" else "동의·서명",
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            color = Color(0xFF0284C7)
                                                        )
                                                    }
                                                }
                                            }

                                            OutlinedTextField(
                                                value = lobbyPassword,
                                                onValueChange = { lobbyPassword = it },
                                                label = { Text("🏢 공동현관 비밀번호 (선택)") },
                                                placeholder = { Text("예: #1234* 또는 경비실 호출") },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth(),
                                                visualTransformation = if (isLobbyPasswordVisible) androidx.compose.ui.text.input.VisualTransformation.None else PasswordVisualTransformation(),
                                                trailingIcon = {
                                                    IconButton(onClick = { isLobbyPasswordVisible = !isLobbyPasswordVisible }) {
                                                        Text(if (isLobbyPasswordVisible) "👁️" else "🔒", fontSize = 16.sp)
                                                    }
                                                }
                                            )

                                            OutlinedTextField(
                                                value = doorlockPassword,
                                                onValueChange = { doorlockPassword = it },
                                                label = { Text("🔑 세대 도어락 비밀번호 (필수)") },
                                                placeholder = { Text("예: 5678* (일회용 임시 비밀번호 권장)") },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth(),
                                                visualTransformation = if (isPasswordVisible) androidx.compose.ui.text.input.VisualTransformation.None else PasswordVisualTransformation(),
                                                trailingIcon = {
                                                    IconButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
                                                        Text(if (isPasswordVisible) "👁️" else "🔒", fontSize = 16.sp)
                                                    }
                                                }
                                            )

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text("📸 현관/도어락 위치 사진 (선택)", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF334155))
                                                OutlinedButton(
                                                    onClick = { doorlockPhotoLauncher.launch("image/*") },
                                                    shape = RoundedCornerShape(8.dp)
                                                ) {
                                                    Text(if (doorlockPhotoUri != null) "사진 첨부됨 ✓" else "사진 첨부 📷", fontSize = 11.sp)
                                                }
                                            }
                                            if (doorlockPhotoUri != null) {
                                                Text("첨부된 사진: ${doorlockPhotoUri.toString().takeLast(25)}", fontSize = 10.sp, color = Color(0xFF0284C7))
                                            }

                                            Surface(
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(8.dp),
                                                color = Color(0xFFF0FDF4),
                                                border = BorderStroke(1.dp, Color(0xFFBBF7D0))
                                            ) {
                                                Text(
                                                    text = "🔒 AES-256 암호화 보관 · 동행 완료 즉시 자동 영구 파기됩니다. 배차 종료 후 비밀번호를 꼭 변경해 주세요. 아파트 차단기는 배차 후 가드 차량번호로 등록해 주세요.",
                                                    fontSize = 10.sp,
                                                    color = Color(0xFF15803D),
                                                    lineHeight = 14.sp,
                                                    modifier = Modifier.padding(9.dp)
                                                )
                                            }
                                        } else {
                                            OutlinedTextField(
                                                value = homeEntryNote,
                                                onValueChange = { homeEntryNote = it },
                                                label = {
                                                    Text(
                                                        if (homeEntryType.contains("스마트키") || homeEntryType.contains("블루투스"))
                                                            "📱 블루투스 / 스마트키 출입 안내"
                                                        else
                                                            "📦 경비실 / 열쇠 보관함 위치 및 비번"
                                                    )
                                                },
                                                placeholder = {
                                                    Text(
                                                        if (homeEntryType.contains("스마트키") || homeEntryType.contains("블루투스"))
                                                            "예: 아파트 스마트원패스 임시 출입권 공유"
                                                        else
                                                            "예: 101동 경비실에 '발자국동행' 맡겨둠"
                                                    )
                                                },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text("📸 현관/보관함 위치 사진 (선택)", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF334155))
                                                OutlinedButton(
                                                    onClick = { doorlockPhotoLauncher.launch("image/*") },
                                                    shape = RoundedCornerShape(8.dp)
                                                ) {
                                                    Text(if (doorlockPhotoUri != null) "사진 첨부됨 ✓" else "사진 첨부 📷", fontSize = 11.sp)
                                                }
                                            }
                                            Text(
                                                text = "🏢 아파트 차단기 출입이 필요하면 배차 수락 후 수신되는 가드 차량번호를 방문차량으로 등록해 주세요.",
                                                fontSize = 10.sp,
                                                color = Color(0xFF1E40AF),
                                                lineHeight = 14.sp
                                            )
                                        }
                                    }
                                }
                            }

                            // 2. 병원 대기시간 옵션 (조합 B: 기본 30분 무료 / 총 2시간 +20,000원 / 총 3시간 +35,000원)
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(1.dp, Color(0xFFBAE6FD))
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
                                            Text("2. 병원 대기시간 옵션", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                            Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFE0F2FE)) {
                                                Text("사전할인 최대 5,000원", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0369A1), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                            }
                                        }

                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            val waitOpts = listOf(
                                                Triple(0, "기본 30분", "무료 포함"),
                                                Triple(2, "총 2시간", "+20,000원"),
                                                Triple(3, "총 3시간", "+35,000원")
                                            )
                                            waitOpts.forEach { (hours, title, priceLabel) ->
                                                val isSel = selectedWaitingPackage == hours
                                                Surface(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clickable { selectedWaitingPackage = hours },
                                                    shape = RoundedCornerShape(11.dp),
                                                    color = if (isSel) Color(0xFFEFF6FF) else Color(0xFFF8FAFC),
                                                    border = BorderStroke(if (isSel) 1.8.dp else 1.dp, if (isSel) Color(0xFF0284C7) else Color(0xFFE2E8F0))
                                                ) {
                                                    Column(
                                                        modifier = Modifier.padding(vertical = 9.dp, horizontal = 4.dp),
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                                    ) {
                                                        Text(title, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = if (isSel) Color(0xFF0369A1) else Color(0xFF334155))
                                                        Text(
                                                            priceLabel,
                                                            fontSize = 11.5.sp,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            color = if (hours == 0) Color(0xFF059669) else if (isSel) Color(0xFF0284C7) else Color(0xFF64748B)
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        Text(
                                            text = when (selectedWaitingPackage) {
                                                2 -> "✨ 기본 30분 포함 총 2시간 · 30분 현장 정산 대비 4,000원 절약!"
                                                3 -> "✨ 기본 30분 포함 총 3시간 · 30분 현장 정산 대비 5,000원 절약!"
                                                else -> "💡 기본 30분 무료 · 초과 시 10분 3,000원 / 30분 8,000원 (공정 상한제 · 앱 팝업 간편결제)"
                                            },
                                            fontSize = 10.5.sp,
                                            color = if (selectedWaitingPackage > 0) Color(0xFF0369A1) else Color(0xFF64748B)
                                        )

                                        if (selectedWaitingPackage > 0) {
                                            Surface(
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(8.dp),
                                                color = Color(0xFFFFFBEB),
                                                border = BorderStroke(1.dp, Color(0xFFFDE68A))
                                            ) {
                                                Text(
                                                    text = "⚠️ 대기 패키지는 할인 선결제 상품으로, 진료가 일찍 끝나도 잔여 시간 차액은 환불되지 않습니다.",
                                                    fontSize = 10.sp,
                                                    color = Color(0xFF92400E),
                                                    lineHeight = 13.5.sp,
                                                    modifier = Modifier.padding(8.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // 3. 세부 케어 요청 아코디언 3종 (필요할 때만 펼쳐 입력)
                            item {
                                Text("3. 세부 케어 요청 (필요한 항목만 터치)", fontWeight = FontWeight.ExtraBold, fontSize = 12.5.sp, color = Color(0xFF475569))
                            }

                            // 아코디언 A: 진료 목적 · 증상 · 수의사 질문
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(1.dp, if (expandMedicalAccordion) Color(0xFF0284C7) else Color(0xFFE2E8F0))
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { expandMedicalAccordion = !expandMedicalAccordion },
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text("🩺 진료 목적 · 증상 · 수의사 질문", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                                Text(medicalAccordionSummary, fontSize = 11.sp, color = Color(0xFF0284C7), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            Text(if (expandMedicalAccordion) "접기 ▴" else "펼치기 ▾", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF64748B))
                                        }

                                        if (expandMedicalAccordion) {
                                            HorizontalDivider(color = Color(0xFFF1F5F9))
                                            // 이용 목적 다중 선택
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                FilterChip(
                                                    selected = isCareSelected,
                                                    onClick = { isCareSelected = !isCareSelected },
                                                    label = { Text("🩺 진찰", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
                                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFF0284C7), selectedLabelColor = Color.White),
                                                    modifier = Modifier.weight(1f)
                                                )
                                                FilterChip(
                                                    selected = isMedicineSelected,
                                                    onClick = { isMedicineSelected = !isMedicineSelected },
                                                    label = { Text("💊 처방약", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
                                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFF0284C7), selectedLabelColor = Color.White),
                                                    modifier = Modifier.weight(1f)
                                                )
                                                FilterChip(
                                                    selected = isSurgerySelected,
                                                    onClick = { isSurgerySelected = !isSurgerySelected },
                                                    label = { Text("💉 수술", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
                                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFF0284C7), selectedLabelColor = Color.White),
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }

                                            // 진료 과목
                                            Text("희망 진료 과목", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF334155))
                                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                                items(departments.size) { index ->
                                                    val dept = departments[index]
                                                    val isDeptSel = (selectedDepartment == dept)
                                                    FilterChip(
                                                        selected = isDeptSel,
                                                        onClick = {
                                                            selectedDepartment = dept
                                                            selectedSymptoms.clear()
                                                        },
                                                        label = { Text(dept, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
                                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFF0284C7), selectedLabelColor = Color.White)
                                                    )
                                                }
                                            }

                                            // 세부 증상
                                            val currentDepartmentSymptoms = departmentSymptomsMap[selectedDepartment] ?: emptyList()
                                            Text("[$selectedDepartment] 대표 세부 증상 (다중 선택)", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF334155))
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                currentDepartmentSymptoms.chunked(2).forEach { rowSymptoms ->
                                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        rowSymptoms.forEach { symptom ->
                                                            val isChecked = selectedSymptoms.contains(symptom)
                                                            Surface(
                                                                modifier = Modifier
                                                                    .weight(1f)
                                                                    .clickable {
                                                                        if (isChecked) selectedSymptoms.remove(symptom) else selectedSymptoms.add(symptom)
                                                                    },
                                                                shape = RoundedCornerShape(8.dp),
                                                                color = if (isChecked) Color(0xFFFEF08A) else Color(0xFFF8FAFC),
                                                                border = BorderStroke(1.dp, if (isChecked) Color(0xFFD97706) else Color(0xFFE2E8F0))
                                                            ) {
                                                                Text(
                                                                    text = (if (isChecked) "✓ " else "") + symptom,
                                                                    fontSize = 11.sp,
                                                                    fontWeight = if (isChecked) FontWeight.Bold else FontWeight.Medium,
                                                                    color = if (isChecked) Color(0xFF78350F) else Color(0xFF334155),
                                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
                                                                )
                                                            }
                                                        }
                                                        if (rowSymptoms.size == 1) Spacer(modifier = Modifier.weight(1f))
                                                    }
                                                }
                                            }

                                            OutlinedTextField(
                                                value = customSymptomNote,
                                                onValueChange = { customSymptomNote = it },
                                                label = { Text("상세 증상 및 요청사항") },
                                                placeholder = { Text("예: 기침이 3일째 계속돼서 청진 부탁드려요.") },
                                                modifier = Modifier.fillMaxWidth(),
                                                minLines = 2
                                            )

                                            // 수의사 사전 질문
                                            Text("📝 수의사 사전 질문 (추천 칩 터치 가능)", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF334155))
                                            val quickVetQuestions = listOf(
                                                "귀를 자주 긁는데 외이도염 검진 부탁드려요",
                                                "슬개골 X-Ray 촬영 비용 문의해 주세요",
                                                "식욕 부진 및 구토 원인 검사 부탁드려요",
                                                "스케일링 및 구강 검진 가능 여부 확인해 주세요"
                                            )
                                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                                items(quickVetQuestions.size) { qIdx ->
                                                    val qText = quickVetQuestions[qIdx]
                                                    SuggestionChip(
                                                        onClick = {
                                                            vetQuestionsInput = if (vetQuestionsInput.isBlank()) qText else "$vetQuestionsInput\n• $qText"
                                                        },
                                                        label = { Text(qText, fontSize = 10.5.sp) }
                                                    )
                                                }
                                            }
                                            OutlinedTextField(
                                                value = vetQuestionsInput,
                                                onValueChange = { vetQuestionsInput = it },
                                                label = { Text("수의사 선생님께 전달할 질문") },
                                                placeholder = { Text("예: 귀 염증 유무 확인, 약 복용 기간 등") },
                                                modifier = Modifier.fillMaxWidth(),
                                                minLines = 2
                                            )
                                        }
                                    }
                                }
                            }

                            // 아코디언 B: 펫보험 서류 발급 요청
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = if (hasPetInsurance) Color(0xFFFFFBEB) else Color.White),
                                    border = BorderStroke(1.dp, if (hasPetInsurance) Color(0xFFF59E0B) else Color(0xFFE2E8F0))
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { expandInsuranceAccordion = !expandInsuranceAccordion },
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text("🛡️ 펫보험 서류 발급 요청", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                                Text(
                                                    if (hasPetInsurance) "요청 ON · $selectedInsuranceCompany (진단서·영수증 발급)" else "선택 안 함 (진단서·세부영수증 필요 시 켜기)",
                                                    fontSize = 11.sp,
                                                    color = if (hasPetInsurance) Color(0xFFB45309) else Color(0xFF64748B)
                                                )
                                            }
                                            Switch(
                                                checked = hasPetInsurance,
                                                onCheckedChange = {
                                                    hasPetInsurance = it
                                                    if (it) expandInsuranceAccordion = true
                                                }
                                            )
                                        }
                                        if (expandInsuranceAccordion && hasPetInsurance) {
                                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                                items(insuranceCompanies.size) { iIdx ->
                                                    val company = insuranceCompanies[iIdx]
                                                    val isCompSel = selectedInsuranceCompany == company
                                                    FilterChip(
                                                        selected = isCompSel,
                                                        onClick = { selectedInsuranceCompany = company },
                                                        label = { Text(company, fontSize = 11.sp, fontWeight = if (isCompSel) FontWeight.Bold else FontWeight.Medium) },
                                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFFD97706), selectedLabelColor = Color.White)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // 아코디언 C: 아이 성격 태그 · 가족 알림 연락처
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(1.dp, if (expandPersonalityAccordion) Color(0xFF0D9488) else Color(0xFFE2E8F0))
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { expandPersonalityAccordion = !expandPersonalityAccordion },
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text("🏷️ 아이 성격 태그 · 가족 알림 연락처", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                                val tagHint = when {
                                                    selectedTagsList.isNotEmpty() -> selectedTagsList.joinToString(", ")
                                                    familyPhone.isNotBlank() -> "가족 알림: $familyPhone"
                                                    else -> "겁이 많음·멀미 등 주의사항 & 가족 공유 연락처"
                                                }
                                                Text(tagHint, fontSize = 11.sp, color = Color(0xFF0D9488), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            Text(if (expandPersonalityAccordion) "접기 ▴" else "펼치기 ▾", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF64748B))
                                        }

                                        if (expandPersonalityAccordion) {
                                            HorizontalDivider(color = Color(0xFFF1F5F9))
                                            val availablePetTags = listOf("겁이 많음 🥺", "차 멀미 있음 🤢", "간식 좋아함 🦴", "낯선 사람 안 짖음 🐶", "관절/슬개골 주의 🦵", "소리에 예민함 🔊")
                                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                                items(availablePetTags.size) { idx ->
                                                    val tag = availablePetTags[idx]
                                                    val isSel = selectedTagsList.contains(tag)
                                                    FilterChip(
                                                        selected = isSel,
                                                        onClick = { if (isSel) selectedTagsList.remove(tag) else selectedTagsList.add(tag) },
                                                        label = { Text(tag + if (isSel) " ✓" else "", fontSize = 11.sp) },
                                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFF0D9488), selectedLabelColor = Color.White)
                                                    )
                                                }
                                            }
                                            OutlinedTextField(
                                                value = familyPhone,
                                                onValueChange = { familyPhone = it },
                                                label = { Text("👨‍👩‍👧‍👦 가족 소식 알림 연락처 (선택)") },
                                                placeholder = { Text("예: 010-1234-5678") },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // ═══ STEP 3: 최종 확인 · 대리 위임 서명 · 할인 & 결제 ═══
                        val purposeList = buildList {
                            if (isCareSelected) add("병원 진찰")
                            if (isMedicineSelected) add("처방약 수령")
                            if (isSurgerySelected) add("수술/마취 검사")
                        }
                        val purposeStr = if (purposeList.isNotEmpty()) purposeList.joinToString(", ") else "일반 진료"
                        val entrySummary = when {
                            homeEntryType.contains("도어락") && (doorlockPassword.isNotBlank() || lobbyPassword.isNotBlank()) -> "도어락 비번 암호화 (서명 완료)"
                            homeEntryType.contains("블루투스") || homeEntryType.contains("스마트키") -> "스마트키 ($homeEntryNote)"
                            homeEntryType.contains("경비실") || homeEntryType.contains("보관함") -> "경비실/보관함 ($homeEntryNote)"
                            else -> "보호자 직접 배웅"
                        }
                        val symptomStr = if (selectedSymptoms.isNotEmpty()) selectedSymptoms.joinToString(", ") else "상세상담"
                        val finalHospital = customHospitalName.trim().ifEmpty { if (isHospitalReserved) "명지24시온누리메디컬센터" else "명지 인근 24시 추천 병원" }
                        val currentPickupAddr = ("$userAddress $userDetailAddress").trim().ifEmpty { "보호자 자택" }

                        val basePrice = bookingBreakdown.basePrice
                        val multiPetAddOn = bookingBreakdown.multiPetAddOn
                        val waitingPackagePrice = bookingBreakdown.waitingPackagePrice
                        val weightSurcharge = bookingBreakdown.weightSurcharge
                        val couponDiscount = bookingBreakdown.couponDiscount
                        val appliedPointsStep3 = bookingBreakdown.appliedPoints
                        val finalPrice = bookingBreakdown.finalPayableAmount
                        val formattedPriceStr = wonFormatter.format(finalPrice)
                        val maxUsablePoints = bookingMaxUsablePoints

                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentPadding = PaddingValues(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // 1. 📋 예약 요약 카드
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                                ) {
                                    Column(modifier = Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("📋 예약 요약", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                        HorizontalDivider(color = Color(0xFFF1F5F9))
                                        Text("• 서비스: $selectedServiceTrim", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                                        Text("• 아이: $bookingPetName ($selectedSpecies) · 보호자: $bookingOwnerName", fontSize = 12.sp, color = Color(0xFF1E293B))
                                        Text("• 병원: $finalHospital" + (bookingDistanceEstimate?.let { " (왕복 약 ${String.format(java.util.Locale.US, "%.1f", it.roundTripRoadKm)}km)" } ?: ""), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                                        Text("• 일시: $formattedBookingDateTime", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                                        Text("• 픽업지: $currentPickupAddr", fontSize = 11.5.sp, color = Color(0xFF475569))
                                        Text("• 출입: $entrySummary · 대기: ${if (selectedWaitingPackage > 0) "총 ${selectedWaitingPackage}시간 패키지" else "기본 30분 무료"}", fontSize = 11.5.sp, color = Color(0xFF334155))
                                        Text("• 진료: $purposeStr · $selectedDepartment ($symptomStr)", fontSize = 11.5.sp, color = Color(0xFF475569))
                                        if (hasPetInsurance) {
                                            Text("• 🛡️ 펫보험 서류 요청: $selectedInsuranceCompany", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF059669))
                                        }
                                    }
                                }
                            }

                            // 2. ✍️ 병원 대리 수속 위임 & 자필 전자서명 + 진료비 직접 수납 안내
                            item {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFFEFF6FF),
                                    border = BorderStroke(1.dp, Color(0xFFBFDBFE))
                                ) {
                                    Text(
                                        text = "💡 병원 진료비 수납 원칙: 가드 사비·회사 대납 불가. 진료 후 동물병원 데스크에서 보호자님께 직접 결제 진행 후 안전 귀가합니다.",
                                        fontSize = 10.5.sp,
                                        color = Color(0xFF1E3A8A),
                                        lineHeight = 14.5.sp,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                            item {
                                com.baldong.app.ui.components.ProxyAuthorizationConsentCard(
                                    ownerName = bookingOwnerName,
                                    petName = bookingPetName,
                                    hospitalName = finalHospital,
                                    vetFeeApprovalLimit = vetFeeApprovalLimit,
                                    onVetFeeApprovalLimitChange = { vetFeeApprovalLimit = it },
                                    proxyConsentAgreed = proxyConsentAgreed,
                                    onProxyConsentAgreedChange = { proxyConsentAgreed = it },
                                    signatureDataUrl = proxySignatureDataUrl,
                                    onSignatureChanged = { proxySignatureDataUrl = it }
                                )
                            }

                            // 3. 💰 최종 결제 금액 & 쿠폰/포인트 할인 카드
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFBEB)),
                                    border = BorderStroke(1.dp, Color(0xFFFDE68A))
                                ) {
                                    Column(modifier = Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                        Text("💰 최종 결제 금액 & 할인", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = Color(0xFF92400E))
                                        HorizontalDivider(color = Color(0xFFFDE68A))
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("기본 케어 이동 요금", fontSize = 12.sp, color = Color(0xFF78350F))
                                            Text("${wonFormatter.format(basePrice)}원", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                        if (multiPetAddOn > 0) {
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("🐾 다둥이 추가 동행 (${multiPetCount}마리)", fontSize = 12.sp, color = Color(0xFF7C3AED), fontWeight = FontWeight.Bold)
                                                Text("+${wonFormatter.format(multiPetAddOn)}원", fontSize = 12.sp, color = Color(0xFF7C3AED), fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        bookingDistanceEstimate?.let { est ->
                                            if (est.distanceSurcharge > 0) {
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = Color(0xFFFFEDD5),
                                                    border = BorderStroke(1.dp, Color(0xFFFB923C)),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(horizontal = 9.dp, vertical = 6.dp),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(
                                                            "📏 거리 초과 (왕복 ${String.format(java.util.Locale.US, "%.1f", est.roundTripRoadKm)}km · 초과 ${String.format(java.util.Locale.US, "%.1f", (est.roundTripRoadKm - 10.0).coerceAtLeast(0.0))}km)",
                                                            fontSize = 11.5.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = Color(0xFF9A3412),
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        Text("+${wonFormatter.format(est.distanceSurcharge)}원", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFEA580C))
                                                    }
                                                }
                                            } else {
                                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                    Text("📏 왕복 이동거리 (약 ${String.format(java.util.Locale.US, "%.1f", est.roundTripRoadKm)}km)", fontSize = 11.5.sp, color = Color(0xFF047857))
                                                    Text("무료 (10km 이내)", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF047857))
                                                }
                                            }
                                        }
                                        if (waitingPackagePrice > 0) {
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("⏱️ 대기시간 안심 패키지 (총 ${selectedWaitingPackage}시간)", fontSize = 12.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Bold)
                                                Text("+${wonFormatter.format(waitingPackagePrice)}원", fontSize = 12.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        if (weightSurcharge > 0) {
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("⚖️ 체중 추가 (${com.baldong.app.domain.BookingPricingEngine.weightRangeLabel(activePetWeightNum)})", fontSize = 12.sp, color = Color(0xFFD97706), fontWeight = FontWeight.Bold)
                                                Text("+${wonFormatter.format(weightSurcharge)}원", fontSize = 12.sp, color = Color(0xFFD97706), fontWeight = FontWeight.Bold)
                                            }
                                        }

                                        if (userCoupons.isNotEmpty()) {
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text("🎟️ 보유 쿠폰 (${userCoupons.size}장)", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF065F46))
                                                userCoupons.forEach { coupon ->
                                                    val isEligible = bookingBreakdown.grossTotal >= coupon.minOrderAmount
                                                    val isSelected = validSelectedCoupon?.id == coupon.id
                                                    Surface(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clickable(enabled = isEligible) {
                                                                selectedCoupon = if (isSelected) null else coupon
                                                                val maxPtsAfter = kotlin.math.min(
                                                                    userPoints,
                                                                    (bookingBreakdown.grossTotal - (if (isSelected) 0 else coupon.discountAmount)).coerceAtLeast(0)
                                                                )
                                                                if (usePointsAmount > maxPtsAfter) usePointsAmount = maxPtsAfter
                                                            },
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = if (isSelected) Color(0xFFD1FAE5) else if (isEligible) Color.White else Color(0xFFF1F5F9),
                                                        border = BorderStroke(1.dp, if (isSelected) Color(0xFF059669) else Color(0xFFA7F3D0))
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                                            horizontalArrangement = Arrangement.SpaceBetween,
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Column(modifier = Modifier.weight(1f)) {
                                                                Text(coupon.title, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (isEligible) Color(0xFF064E3B) else Color(0xFF94A3B8))
                                                                Text(
                                                                    if (isEligible) "${wonFormatter.format(coupon.discountAmount)}원 할인 · ~${coupon.validUntil}" else "최소 ${wonFormatter.format(coupon.minOrderAmount)}원 이상",
                                                                    fontSize = 10.sp,
                                                                    color = if (isEligible) Color(0xFF047857) else Color(0xFF94A3B8)
                                                                )
                                                            }
                                                            Text(if (isSelected) "✅ 적용됨" else if (isEligible) "적용" else "불가", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = if (isSelected) Color(0xFF059669) else Color(0xFF0284C7))
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        if (couponDiscount > 0) {
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("🎟️ 쿠폰 할인", fontSize = 12.sp, color = Color(0xFF059669), fontWeight = FontWeight.Bold)
                                                Text("-${wonFormatter.format(couponDiscount)}원", fontSize = 12.sp, color = Color(0xFF059669), fontWeight = FontWeight.Bold)
                                            }
                                        }

                                        // 포인트 차감
                                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("💰 보유 포인트 (${wonFormatter.format(userPoints)}P)", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF92400E))
                                                if (appliedPointsStep3 > 0) {
                                                    Text("-${wonFormatter.format(appliedPointsStep3)}원", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFDC2626))
                                                }
                                            }
                                            if (maxUsablePoints > 0) {
                                                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    FilterChip(selected = appliedPointsStep3 == 0, onClick = { usePointsAmount = 0 }, label = { Text("미사용", fontSize = 11.sp) })
                                                    listOf(1000, 2000, 3000).forEach { pt ->
                                                        if (userPoints >= pt && maxUsablePoints >= pt) {
                                                            FilterChip(
                                                                selected = appliedPointsStep3 == pt,
                                                                onClick = { usePointsAmount = pt },
                                                                label = { Text("${wonFormatter.format(pt)}P", fontSize = 11.sp) }
                                                            )
                                                        }
                                                    }
                                                    FilterChip(
                                                        selected = appliedPointsStep3 == maxUsablePoints && appliedPointsStep3 !in listOf(0, 1000, 2000, 3000),
                                                        onClick = { usePointsAmount = maxUsablePoints },
                                                        label = { Text("전액 (${wonFormatter.format(maxUsablePoints)}P)", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                                    )
                                                }
                                            }
                                        }

                                        HorizontalDivider(color = Color(0xFFFDE68A))
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text("최종 가결제 승인액", fontWeight = FontWeight.ExtraBold, fontSize = 13.5.sp, color = Color(0xFF92400E))
                                            Text("${formattedPriceStr}원", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = Color(0xFFD97706))
                                        }
                                    }
                                }
                            }

                            // 4. 💳 결제 수단 선택 + 무료 취소 보장
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                                ) {
                                    Column(modifier = Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("💳 결제 수단 선택", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            listOf(
                                                Triple("네이버페이", "N pay", Color(0xFF03C75A) to Color.White),
                                                Triple("카카오페이", "카카오페이", Color(0xFFFFEB00) to Color(0xFF381E1F)),
                                                Triple("토스페이", "toss pay", Color(0xFF0064FF) to Color.White),
                                                Triple("신용/체크카드", "일반카드", Color(0xFF0F172A) to Color.White)
                                            ).forEach { (method, label, colors) ->
                                                val isSel = selectedPaymentMethod == method
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = if (isSel) colors.first else Color(0xFFF1F5F9),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clickable { selectedPaymentMethod = method }
                                                ) {
                                                    Text(
                                                        label,
                                                        modifier = Modifier.padding(vertical = 10.dp),
                                                        textAlign = TextAlign.Center,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 11.5.sp,
                                                        color = if (isSel) colors.second else Color(0xFF475569)
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = "🛡️ 배차 수락 전까지 [예약 내역]에서 100% 무료 취소 및 가승인 자동 취소가 가능합니다.",
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFF15803D)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // ═══ 하단 고정 Sticky 바 (실시간 예상금액 + 단계별 버튼) ═══
                    Surface(
                        color = Color.White,
                        shadowElevation = 10.dp,
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stickyBreakdownSummary,
                                    fontSize = 10.5.sp,
                                    color = if (bookingDistanceSurcharge > 0) Color(0xFFC2410C) else Color(0xFF64748B),
                                    fontWeight = if (bookingDistanceSurcharge > 0) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${stickyTotalFormatted}원",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF0F172A),
                                    softWrap = false
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (bookingStep == 1) {
                                    OutlinedButton(
                                        onClick = closeBookingDialog,
                                        modifier = Modifier
                                            .weight(0.55f)
                                            .height(46.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, Color(0xFFCBD5E1))
                                    ) {
                                        Text("취소", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF64748B))
                                    }
                                    Button(
                                        onClick = step1ValidateAndNext,
                                        modifier = Modifier
                                            .weight(1.45f)
                                            .height(46.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                                    ) {
                                        Text("다음: 출입·옵션 ➔", fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                                    }
                                } else if (bookingStep == 2) {
                                    OutlinedButton(
                                        onClick = { bookingStep = 1 },
                                        modifier = Modifier
                                            .weight(0.6f)
                                            .height(46.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, Color(0xFFCBD5E1))
                                    ) {
                                        Text("← 이전", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF475569))
                                    }
                                    Button(
                                        onClick = step2ValidateAndNext,
                                        modifier = Modifier
                                            .weight(1.4f)
                                            .height(46.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                                    ) {
                                        Text("다음: 서명·결제 ➔", fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                                    }
                                } else {
                                    val appliedPoints = bookingBreakdown.appliedPoints
                                    val finalPrice = bookingBreakdown.finalPayableAmount
                                    val formattedPriceStr = wonFormatter.format(finalPrice)
                                    val activeProvider = com.baldong.app.ui.payment.PaymentGatewayProvider.fromSelectedMethod(selectedPaymentMethod)
                                    val isActiveSandbox = com.baldong.app.ui.payment.TossPaymentsConfig.isProviderSandbox(activeProvider)

                                    OutlinedButton(
                                        onClick = { bookingStep = 2 },
                                        modifier = Modifier
                                            .weight(0.55f)
                                            .height(46.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, Color(0xFFCBD5E1))
                                    ) {
                                        Text("← 이전", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF475569))
                                    }
                                    Button(
                                        onClick = {
                                            if (userAddress.trim().isBlank()) {
                                                Toast.makeText(context, "📍 픽업 자택 도로명 주소를 먼저 검색해 주세요!", Toast.LENGTH_SHORT).show()
                                                bookingStep = 1
                                                showPetAddressEditor = true
                                                showPostalCodeSearchDialog = true
                                                return@Button
                                            }
                                            if (homeEntryType.contains("도어락") && (!doorlockLiabilityAgreed || doorlockSignatureDataUrl.isBlank())) {
                                                Toast.makeText(context, "🔐 도어락 출입 보안 유의사항 동의 및 전자 서명을 완료해 주세요.", Toast.LENGTH_LONG).show()
                                                showDoorlockAgreementDialog = true
                                                return@Button
                                            }
                                            if (!proxyConsentAgreed) {
                                                Toast.makeText(context, "📋 동물병원 대리 수속·진료 동행 위임에 체크 동의해 주세요!", Toast.LENGTH_SHORT).show()
                                                return@Button
                                            }
                                            if (proxySignatureDataUrl.isBlank()) {
                                                Toast.makeText(context, "✍️ 병원 데스크 제시용 보호자 자필 전자서명을 입력해 주세요!", Toast.LENGTH_SHORT).show()
                                                return@Button
                                            }
                                            val purposeList = buildList {
                                                if (isCareSelected) add("병원 진찰")
                                                if (isMedicineSelected) add("처방약 수령")
                                                if (isSurgerySelected) add("수술/마취 검사")
                                            }
                                            val purposeStr = if (purposeList.isNotEmpty()) purposeList.joinToString(", ") else "일반 진료"

                                            val combinedDoorlockText = listOfNotNull(
                                                lobbyPassword.trim().takeIf { it.isNotBlank() }?.let { "공동현관: $it" },
                                                doorlockPassword.trim().takeIf { it.isNotBlank() }?.let { "도어락: $it" }
                                            ).joinToString(" / ")

                                            val entrySummary = when {
                                                homeEntryType.contains("도어락") && combinedDoorlockText.isNotBlank() -> "출입: 도어락 비밀번호 암호화 (보안유의사항 전자서명 완료)"
                                                homeEntryType.contains("블루투스") || homeEntryType.contains("스마트키") -> "출입: 블루투스 스마트키 ($homeEntryNote)"
                                                homeEntryType.contains("경비실") || homeEntryType.contains("보관함") -> "출입: 경비실/보관함 ($homeEntryNote)"
                                                else -> "출입: 보호자 직접 배웅"
                                            }

                                            val symptomStr = if (selectedSymptoms.isNotEmpty()) selectedSymptoms.joinToString(", ") else "상세상담"
                                            val addressSummary = "📍 주소: $userAddress $userDetailAddress"
                                            val insuranceNote = if (hasPetInsurance) " | 🐾 펫보험: $selectedInsuranceCompany (진단서/영수증 첨부 필수)" else ""
                                            val weightNote = if (bookingBreakdown.weightSurcharge > 0) " | ⚖️ 체중구간(${com.baldong.app.domain.BookingPricingEngine.weightSurchargeLabel(activePetWeightNum)}): +${wonFormatter.format(bookingBreakdown.weightSurcharge)}원" else ""
                                            val distNote = bookingDistanceEstimate?.let { est ->
                                                val kmStr = String.format(java.util.Locale.US, "%.1f", est.roundTripRoadKm)
                                                if (est.distanceSurcharge > 0) " | 📏 예상거리(왕복 ${kmStr}km): +${wonFormatter.format(est.distanceSurcharge)}원"
                                                else " | 📏 예상거리(왕복 ${kmStr}km 무료)"
                                            }.orEmpty()
                                            val proxyNote = " | 📋 대리위임서명완료($vetFeeApprovalLimit)"
                                            val pointNote = if (appliedPoints > 0) " | 💰 포인트 ${wonFormatter.format(appliedPoints)}P 차감 결제 적용 (가결제 승인액: ${formattedPriceStr}원)" else ""
                                            val tagNote = if (selectedTagsList.isNotEmpty()) " | 🏷️ 성격: ${selectedTagsList.joinToString(",")}" else ""
                                            val famNote = if (familyPhone.isNotBlank()) " | 👨‍👩‍👧‍👦 가족알림: $familyPhone" else ""
                                            val combinedNote = ("$addressSummary | 목적: $purposeStr | 과목: $selectedDepartment ($symptomStr) | $entrySummary" +
                                                (if (customSymptomNote.isNotEmpty()) " | 메모: $customSymptomNote" else "") + tagNote + famNote + insuranceNote + weightNote + distNote + proxyNote + pointNote).take(950)

                                            val finalHospital = customHospitalName.trim().ifEmpty { if (isHospitalReserved) "명지24시온누리메디컬센터" else "명지 인근 24시 추천 병원" }
                                            val currentPickupAddr = ("$userAddress $userDetailAddress").trim().ifEmpty { "보호자 자택 (픽업 주소)" }
                                            val currentUserId = PersistentStorageManager.loadUserId(context)
                                            val currentUserEmail = PersistentStorageManager.loadUserEmail(context)

                                            val encryptedDoorlock = if (homeEntryType.contains("도어락") && combinedDoorlockText.isNotBlank()) {
                                                com.baldong.app.security.DoorlockSecurityManager.encrypt(combinedDoorlockText)
                                            } else null

                                            val processBookingSubmission = { verifiedName: String, verifiedPhone: String, pgResult: com.baldong.app.ui.payment.TossPaymentResult? ->
                                                val finalOwnerName = if (verifiedName.isNotBlank()) verifiedName else bookingOwnerName
                                                val finalPhone = if (verifiedPhone.isNotBlank()) verifiedPhone else userPhone
                                                val (aiGuardName, aiVehicleInfo) = PersistentStorageManager.determineAiBestGuard(currentPickupAddr)
                                                val pgAuditNote = pgResult?.let { res ->
                                                    val modeTag = if (res.isSandbox) "선예약접수" else "실결제승인"
                                                    val detailSuffix = if (res.detailLabel.isNotBlank()) " · ${res.detailLabel}" else ""
                                                    " | 💳 ${res.providerDisplayName}$detailSuffix $modeTag [${res.orderId}]"
                                                }.orEmpty()

                                                val newBooking = BookingItem(
                                                    userId = currentUserId,
                                                    userEmail = currentUserEmail,
                                                    serviceTrim = selectedServiceTrim,
                                                    serviceType = if (selectedServiceTrim.contains("긴급")) "🚨 긴급 응급 출동" else if (selectedServiceTrim.contains("미예약")) "🚗 당일 미예약 이동" else "📅 병원 예약 진료 동행",
                                                    species = selectedSpecies,
                                                    petName = bookingPetName,
                                                    ownerName = "$finalOwnerName ($finalPhone)",
                                                    ownerPhone = finalPhone,
                                                    pickupAddress = currentPickupAddr,
                                                    hospitalName = finalHospital,
                                                    time = formattedBookingDateTime,
                                                    status = "접수 대기 (AI 배차 추천: $aiGuardName)",
                                                    vehicleInfo = "$aiVehicleInfo | 담당: $aiGuardName",
                                                    dispatchStatus = "배차 대기",
                                                    assignedGuardName = aiGuardName,
                                                    symptomNote = (combinedNote + pgAuditNote).take(990),
                                                    estimatedPrice = if (pgResult?.isSandbox == true) {
                                                        "[$selectedPaymentMethod · 배차후결제] ${formattedPriceStr}원"
                                                    } else {
                                                        "[$selectedPaymentMethod] ${formattedPriceStr}원"
                                                    },
                                                    waitingPackageHours = selectedWaitingPackage,
                                                    doorlockPhotoUri = doorlockPhotoUri?.toString(),
                                                    encryptedDoorlock = encryptedDoorlock,
                                                    doorlockPurged = false,
                                                    usedPoints = appliedPoints,
                                                    couponId = validSelectedCoupon?.id,
                                                    multiPetDiscountAmount = bookingBreakdown.multiPetAddOn,
                                                    vetQuestions = vetQuestionsInput.trim(),
                                                    estimatedRoundTripKm = bookingDistanceEstimate?.roundTripRoadKm ?: 0.0,
                                                    distanceSurcharge = bookingDistanceSurcharge,
                                                    proxyConsentAgreed = proxyConsentAgreed,
                                                    vetFeeApprovalLimit = vetFeeApprovalLimit,
                                                    proxySignatureDataUrl = proxySignatureDataUrl,
                                                    proxySignedAt = System.currentTimeMillis(),
                                                    doorlockLiabilityAgreed = homeEntryType.contains("도어락") && doorlockLiabilityAgreed,
                                                    doorlockSignatureDataUrl = if (homeEntryType.contains("도어락")) doorlockSignatureDataUrl else "",
                                                    doorlockSignedAt = if (homeEntryType.contains("도어락")) doorlockSignedAt else 0L
                                                )
                                                Toast.makeText(context, "🤖 [AI 최단거리 스마트 배차 완료] 고객님 픽업지 최단거리 가드($aiGuardName) 배차가 완료되었습니다!", Toast.LENGTH_LONG).show()
                                                if (appliedPoints > 0) {
                                                    val remainingPoints = (userPoints - appliedPoints).coerceAtLeast(0)
                                                    PersistentStorageManager.recordPointTransaction(
                                                        context = context,
                                                        title = "🚙 [${newBooking.serviceType}] 예약 결제 차감 ($bookingPetName / $finalHospital)",
                                                        amount = -appliedPoints,
                                                        isEarned = false,
                                                        customStatusText = "예약 결제 사용 차감 완료 (잔여: ${wonFormatter.format(remainingPoints)}P)",
                                                        userId = currentUserId
                                                    )
                                                    onUpdatePoints(remainingPoints)
                                                    homePointLogRefreshKey++
                                                }
                                                validSelectedCoupon?.let { sel ->
                                                    val allCoupons = PersistentStorageManager.loadCouponList(context)
                                                    val updatedCoupons = allCoupons.map { c ->
                                                        if (c.id == sel.id) c.copy(isUsed = true) else c
                                                    }
                                                    PersistentStorageManager.saveCouponList(context, updatedCoupons)
                                                    userCoupons.removeAll { it.id == sel.id }
                                                }
                                                PersistentStorageManager.saveLastBookingDefaults(
                                                    context = context,
                                                    hospitalName = finalHospital,
                                                    pickupAddress = userAddress,
                                                    pickupDetailAddress = userDetailAddress
                                                )
                                                onAddBooking(newBooking)

                                                com.baldong.app.data.firebase.FirebaseSyncManager.syncOrderToCloud(newBooking, context) { synced ->
                                                    if (synced && pgResult != null) {
                                                        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                                                            try {
                                                                com.baldong.app.data.firebase.BaldongCloudFunctionsClient.confirmPgPayment(
                                                                    orderId = newBooking.id,
                                                                    paymentKey = pgResult.paymentKey,
                                                                    amount = pgResult.amount,
                                                                    provider = pgResult.provider.name,
                                                                    isExtraFee = false
                                                                )
                                                            } catch (_: Exception) {}
                                                        }
                                                    }
                                                }
                                                com.baldong.app.service.BaldongFirebaseMessagingService.sendLocalNotification(
                                                    context,
                                                    "🚗 [예약 접수 완료] $bookingPetName",
                                                    "가드 배차 승낙 대기 중입니다. 가드가 승낙하기 전까지 무료 취소 가능합니다."
                                                )

                                                val pointToastStr = if (appliedPoints > 0) " (포인트 ${wonFormatter.format(appliedPoints)}P 차감)" else ""
                                                Toast.makeText(
                                                    context,
                                                    "[$selectedSpecies] '$bookingPetName' 아이의 예약이 접수되었습니다!$pointToastStr 가드 승낙 전까지 무료 취소 가능합니다.",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                                usePointsAmount = 0
                                                selectedCoupon = null
                                                closeBookingDialog()
                                                onNavigateToBookingTab()
                                            }

                                            val launchPgThenSubmit = { verifiedName: String, verifiedPhone: String ->
                                                if (finalPrice <= 0) {
                                                    processBookingSubmission(verifiedName, verifiedPhone, null)
                                                } else {
                                                    pendingTossOrderName = "발자국동행 ($bookingPetName · $finalHospital)"
                                                    pendingTossAmount = finalPrice
                                                    pendingTossCustomerName = verifiedName.ifBlank { bookingOwnerName }
                                                    pendingTossSuccessAction = { result ->
                                                        showTossSandboxDialog = false
                                                        processBookingSubmission(verifiedName, verifiedPhone, result)
                                                    }
                                                    showTossSandboxDialog = true
                                                }
                                            }

                                            val isVerified = PersistentStorageManager.isUserIdentityVerified(context, currentUserId)
                                            if (!isVerified) {
                                                pendingVerificationAction = launchPgThenSubmit
                                                showIdentityVerificationDialog = true
                                            } else {
                                                launchPgThenSubmit(bookingOwnerName, userPhone)
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1.45f)
                                            .height(46.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(activeProvider.brandColor),
                                            contentColor = Color(activeProvider.onBrandColor)
                                        )
                                    ) {
                                        Text(
                                            text = if (isActiveSandbox)
                                                "${activeProvider.icon} 예약 접수 (${formattedPriceStr}원)"
                                            else
                                                "${activeProvider.icon} ${formattedPriceStr}원 결제 확정",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showTossSandboxDialog) {
            com.baldong.app.ui.payment.TossSandboxPaymentDialog(
                orderName = pendingTossOrderName,
                amount = pendingTossAmount,
                customerName = pendingTossCustomerName,
                selectedMethod = selectedPaymentMethod,
                onPaymentSuccess = { pgResult ->
                    val action = pendingTossSuccessAction
                    pendingTossSuccessAction = null
                    action?.invoke(pgResult)
                },
                onPaymentFail = { errMsg ->
                    showTossSandboxDialog = false
                    pendingTossSuccessAction = null
                    Toast.makeText(context, "결제가 취소/실패되었습니다: $errMsg", Toast.LENGTH_LONG).show()
                },
                onDismiss = {
                    showTossSandboxDialog = false
                    pendingTossSuccessAction = null
                }
            )
        }

        if (showIdentityVerificationDialog) {
            IdentityVerificationDialog(
                initialName = bookingOwnerName,
                initialPhone = userPhone,
                onVerified = { realName, phone ->
                    val currentUserId = PersistentStorageManager.loadUserId(context)
                    PersistentStorageManager.setUserIdentityVerified(context, currentUserId, realName, phone)
                    showIdentityVerificationDialog = false
                    pendingVerificationAction?.invoke(realName, phone)
                    pendingVerificationAction = null
                },
                onDismiss = {
                    showIdentityVerificationDialog = false
                    pendingVerificationAction = null
                }
            )
        }

        if (showDoorlockAgreementDialog) {
            com.baldong.app.ui.components.DoorlockSecurityAgreementDialog(
                ownerName = bookingOwnerName,
                initialAgreed = doorlockLiabilityAgreed,
                initialSignatureDataUrl = doorlockSignatureDataUrl,
                onCancel = { showDoorlockAgreementDialog = false },
                onConfirm = { signatureUrl ->
                    doorlockLiabilityAgreed = true
                    doorlockSignatureDataUrl = signatureUrl
                    doorlockSignedAt = System.currentTimeMillis()
                    homeEntryType = "🔑 도어락 비밀번호"
                    showDoorlockAgreementDialog = false
                }
            )
        }

        if (showBookingHospitalPicker) {
            val currentBookingPetForPicker = petList.firstOrNull { !isMultiPetSelected && it.name == bookingPetName } ?: activePet
            BusanHospitalPickerDialog(
                hospitals = hospitals,
                selectedHospitalName = customHospitalName,
                initialTypeFilter = if (selectedServiceTrim.contains("긴급")) "24시 응급" else "전체",
                accentColor = when {
                    selectedServiceTrim.contains("긴급") -> Color(0xFFDC2626)
                    selectedServiceTrim.contains("미예약") -> Color(0xFFD97706)
                    else -> Color(0xFF0284C7)
                },
                primaryHospitalName = currentBookingPetForPicker.hospital.trim(),
                onSelect = { picked ->
                    customHospitalName = picked.name
                    selectedHospitalName = picked.name
                    showBookingHospitalPicker = false
                },
                onDismiss = { showBookingHospitalPicker = false }
            )
        }
    }

    if (showTimeSlotPicker) {
        val hospIdx = if (isHospitalReserved) allBookingTimeSlots.indexOf(hospitalReservedTime) else -1
        AlertDialog(
            onDismissRequest = { showTimeSlotPicker = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("⏰", fontSize = 20.sp)
                    Text("가드 자택 픽업 시각 선택", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isHospitalReserved && hospIdx > 0) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFE0F2FE),
                            border = BorderStroke(1.dp, Color(0xFFBAE6FD))
                        ) {
                            Text(
                                text = "🏥 병원 예약 시각($hospitalReservedTime) 이전 시간대만 선택할 수 있습니다.",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0369A1),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val rows = allBookingTimeSlots.withIndex().toList().chunked(2)
                        items(rows.size) { idx ->
                            val pair = rows[idx]
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                pair.forEach { (slotIdx, slot) ->
                                    val isAllowed = !isHospitalReserved || hospIdx < 0 || slotIdx < hospIdx
                                    FilterChip(
                                        selected = (selectedBookingTime == slot),
                                        enabled = isAllowed,
                                        onClick = {
                                            if (isAllowed) {
                                                selectedBookingTime = slot
                                                showTimeSlotPicker = false
                                            }
                                        },
                                        label = {
                                            Text(
                                                text = slot,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                color = if (isAllowed) Color.Unspecified else Color(0xFF94A3B8)
                                            )
                                        },
                                        modifier = Modifier.weight(1f),
                                        colors = FilterChipDefaults.filterChipColors(
                                            disabledContainerColor = Color(0xFFF1F5F9),
                                            disabledLabelColor = Color(0xFF94A3B8)
                                        )
                                    )
                                }
                                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTimeSlotPicker = false }) { Text("취소") }
            }
        )
    }

    if (showHospitalTimePicker) {
        val hospitalTimeSlots = allBookingTimeSlots.drop(1) // 오전 09:30 ~ 오후 06:30 (최소 1개 이상 사전 픽업 슬롯 보장)
        AlertDialog(
            onDismissRequest = { showHospitalTimePicker = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("🏥", fontSize = 20.sp)
                    Text("병원 진료 예약 시각 선택 (09:30 ~ 18:30)", fontWeight = FontWeight.Bold, fontSize = 15.5.sp)
                }
            },
            text = {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val rows = hospitalTimeSlots.chunked(2)
                    items(rows.size) { idx ->
                        val pair = rows[idx]
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { slot ->
                                FilterChip(
                                    selected = (hospitalReservedTime == slot),
                                    onClick = {
                                        hospitalReservedTime = slot
                                        val newHospIdx = allBookingTimeSlots.indexOf(slot)
                                        val curPickupIdx = allBookingTimeSlots.indexOf(selectedBookingTime)
                                        if (newHospIdx > 0 && (curPickupIdx < 0 || curPickupIdx >= newHospIdx)) {
                                            val adjustedSlot = allBookingTimeSlots[(newHospIdx - 2).coerceAtLeast(0)]
                                            selectedBookingTime = adjustedSlot
                                            Toast.makeText(
                                                context,
                                                "🚙 가드 픽업 시각이 병원 예약 전($adjustedSlot)으로 자동 조정되었습니다.",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                        showHospitalTimePicker = false
                                    },
                                    label = { Text(slot, fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHospitalTimePicker = false }) { Text("취소") }
            }
        )
    }

    if (showPostalCodeSearchDialog) {
        PostalCodeSearchDialog(
            onDismiss = { showPostalCodeSearchDialog = false },
            onAddressSelected = { zip, addr ->
                val formatted = if (zip.isNotBlank()) "[$zip] $addr" else addr
                userAddress = formatted
                PersistentStorageManager.saveUserProfile(context, userNickname, userPhone, formatted, userDetailAddress, PersistentStorageManager.loadRegisteredCard(context))
                val realName = PersistentStorageManager.loadOwnerRealName(context, userNickname).ifBlank { userNickname }
                com.baldong.app.data.firebase.FirebaseSyncManager.syncUserProfileToCloud(
                    userId = PersistentStorageManager.loadUserId(context),
                    name = realName,
                    ownerRealName = realName,
                    phone = userPhone,
                    email = PersistentStorageManager.loadUserEmail(context),
                    provider = PersistentStorageManager.loadUserProvider(context),
                    address = formatted,
                    detailAddress = userDetailAddress,
                    points = -1,
                    syncAddressFields = true
                )
                Toast.makeText(context, "📮 도로명 주소가 입력 및 클라우드 저장되었습니다!", Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (showEmergencyDialog) {
        var emergencySpecies by remember(activePet) { mutableStateOf(activePet.species) }
        var emergencyPetName by remember(activePet) { mutableStateOf(activePet.name) }
        var emergencyOwnerName by remember(userNickname) { mutableStateOf(userNickname) }
        var emergencyPhone by remember(userPhone) { mutableStateOf(userPhone) }
        var hasEmergencyPetInsurance by remember { mutableStateOf(false) }
        var selectedEmergencyInsuranceCompany by remember { mutableStateOf("메리츠 펫퍼민트") }
        val insuranceCompanies = listOf("메리츠 펫퍼민트", "DB손해보험 펫", "KB손해보험 펫", "삼성화재 펫", "현대해상 펫", "기타 펫보험")

        val emergencySymptomsList = listOf(
            "🚨 호흡곤란 / 응급상황",
            "🚨 심한 출혈 / 외상",
            "🚨 경련 / 발작 / 의식불명",
            "🚨 급성 복부팽만 / 구토",
            "🚨 사고 / 낙상 / 골절 의심",
            "🚨 야간 급성 통증 / 비명"
        )
        val selectedEmergencySymptoms = remember { mutableStateListOf<String>() }

        var selectedEmergencyHospital by remember(activePet) { mutableStateOf(activePet.hospital.trim()) }
        var showEmergencyHospitalPicker by remember { mutableStateOf(false) }

        var selectedDispatchTime by remember { mutableStateOf("🚨 즉시 긴급 출동") }
        var customEmergencyNote by remember { mutableStateOf("") }
        var selectedEmergencyPaymentMethod by remember { mutableStateOf("토스페이") }
        var showEmergencyPaymentDialog by remember { mutableStateOf(false) }
        var pendingEmergencySubmit by remember { mutableStateOf<((com.baldong.app.ui.payment.TossPaymentResult?) -> Unit)?>(null) }
        var useEmergencyPoints by remember { mutableIntStateOf(0) }
        var emergencyDistanceEstimate by remember {
            mutableStateOf<com.baldong.app.domain.HospitalDistanceEngine.RoundTripEstimate?>(null)
        }
        var emergencyVetFeeLimit by remember {
            mutableStateOf(com.baldong.app.ui.components.VET_FEE_APPROVAL_OPTIONS.first())
        }
        var emergencyProxyAgreed by remember { mutableStateOf(false) }
        var emergencyProxySignature by remember { mutableStateOf("") }

        LaunchedEffect(userAddress, selectedEmergencyHospital) {
            emergencyDistanceEstimate = com.baldong.app.ui.components.resolvePickupToHospitalEstimate(
                context = context,
                pickupAddress = userAddress,
                hospitalName = selectedEmergencyHospital
            )
        }

        val emergencyDistanceSurcharge = emergencyDistanceEstimate?.distanceSurcharge ?: 0
        val emergencyPetWeightNum = activePet.weight.replace("[^0-9.]".toRegex(), "").toDoubleOrNull() ?: 4.0
        val emergencyBreakdown = com.baldong.app.domain.BookingPricingEngine.calculatePrice(
            serviceTrim = "🚨 긴급출동",
            petWeightKg = emergencyPetWeightNum,
            requestedPoints = useEmergencyPoints,
            availableUserPoints = userPoints,
            distanceSurcharge = emergencyDistanceSurcharge
        )
        val emergencyMaxUsablePoints = kotlin.math.min(userPoints, emergencyBreakdown.grossTotal)
        val formattedEmergencyPrice = java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(emergencyBreakdown.finalPayableAmount)

        AlertDialog(
            onDismissRequest = { showEmergencyDialog = false },
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("🚨", fontSize = 20.sp)
                        Text("긴급출동 신청 (운영시간 내: 09:00~19:00)", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color(0xFFD32F2F))
                    }
                    Text("발자국동행 운영시간 내 최우선 속응 케어카가 배차됩니다. (※ 19시 이후 심야 출동 불가)", fontSize = 11.sp, color = Color(0xFFD32F2F))
                }
            },
            text = {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(460.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // 반려동물 구분 선택 (강아지 / 고양이)
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("🐾 반려동물 구분", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = (emergencySpecies == "강아지"),
                                    onClick = { emergencySpecies = "강아지" },
                                    label = { Text("🐶 강아지", fontWeight = FontWeight.Bold, fontSize = 13.sp) },
                                    modifier = Modifier.weight(1f)
                                )
                                FilterChip(
                                    selected = (emergencySpecies == "고양이"),
                                    onClick = { emergencySpecies = "고양이" },
                                    label = { Text("🐱 고양이", fontWeight = FontWeight.Bold, fontSize = 13.sp) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // 기본 정보 및 비상 연락처
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("📝 아이 이름 & 비상 연락처", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                            OutlinedTextField(
                                value = emergencyPetName,
                                onValueChange = { emergencyPetName = it },
                                label = { Text("반려동물 이름") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = emergencyPhone,
                                onValueChange = { emergencyPhone = it },
                                label = { Text("비상 연락처 (기사 직접 연락)") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                        }
                    }

                    // 2-2. 🐾 펫보험 가입 유무 체크
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = if (hasEmergencyPetInsurance) Color(0xFFFEF3C7) else Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, if (hasEmergencyPetInsurance) Color(0xFFFDE68A) else Color(0xFFE2E8F0))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("🐾", fontSize = 16.sp)
                                    Text("펫보험 가입 유무 체크", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                }
                                Checkbox(
                                    checked = hasEmergencyPetInsurance,
                                    onCheckedChange = { hasEmergencyPetInsurance = it }
                                )
                            }
                        }
                    }

                    // 2-2-2. 🏥 이송 희망 동물병원 선택 (필수) — 펫보험 체크 바로 아래 배치 + 주 이용 병원 우선 선택
                    item {
                        val emergencyPrimaryHosp = activePet.hospital.trim()
                        val pickedEmergencyHospObj = hospitals.firstOrNull { it.name == selectedEmergencyHospital }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("🏥 이송 희망 동물병원 선택 (필수)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))

                            if (emergencyPrimaryHosp.isNotBlank()) {
                                val isEmergencyPrimarySel = selectedEmergencyHospital.trim().equals(emergencyPrimaryHosp, ignoreCase = true)
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedEmergencyHospital = emergencyPrimaryHosp
                                            Toast.makeText(context, "⭐ 주 이용 병원 [$emergencyPrimaryHosp] 선택 완료!", Toast.LENGTH_SHORT).show()
                                        },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isEmergencyPrimarySel) Color(0xFFFEF3C7) else Color(0xFFFFFBEB),
                                    border = BorderStroke(
                                        width = if (isEmergencyPrimarySel) 1.8.dp else 1.dp,
                                        color = if (isEmergencyPrimarySel) Color(0xFFD97706) else Color(0xFFFCD34D)
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 9.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text("⭐ 내 반려동물 주 이용 병원", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFB45309))
                                            Text(
                                                emergencyPrimaryHosp,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color(0xFF78350F),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = if (isEmergencyPrimarySel) Color(0xFFD97706) else Color.White,
                                            border = if (isEmergencyPrimarySel) null else BorderStroke(1.dp, Color(0xFFD97706))
                                        ) {
                                            Text(
                                                if (isEmergencyPrimarySel) "선택됨 ✓" else "바로 선택",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isEmergencyPrimarySel) Color.White else Color(0xFFB45309),
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showEmergencyHospitalPicker = true },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selectedEmergencyHospital.isNotBlank()) Color(0xFFFFF1F2) else Color(0xFFF8FAFC),
                                border = BorderStroke(
                                    width = if (selectedEmergencyHospital.isNotBlank()) 1.5.dp else 1.dp,
                                    color = if (selectedEmergencyHospital.isNotBlank()) Color(0xFFDC2626) else Color(0xFFCBD5E1)
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        if (selectedEmergencyHospital.isNotBlank()) {
                                            Text(
                                                "✅ $selectedEmergencyHospital",
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color(0xFFBE123C),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (pickedEmergencyHospObj != null) {
                                                Text(
                                                    "📍 ${pickedEmergencyHospObj.region} · ${pickedEmergencyHospObj.address}",
                                                    fontSize = 11.sp,
                                                    color = Color(0xFF475569),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        } else {
                                            Text(
                                                "🏥 동물병원 리스트에서 병원 선택 (필수)",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF0F172A)
                                            )
                                            Text(
                                                "터치하여 각 지역별 동물병원 리스트에서 체크해 주세요",
                                                fontSize = 11.sp,
                                                color = Color(0xFF64748B)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = Color(0xFFDC2626)
                                    ) {
                                        Text(
                                            if (selectedEmergencyHospital.isNotBlank()) "변경 ➔" else "병원 선택 ➔",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 2-3. 📍 자택 주소 직접 입력 및 자동 주소록 저장
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("📍 자택 주소 직접 입력 (자동 주소록 저장)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFFE0F2FE)) {
                                    Text("자동 저장됨 💾", fontSize = 10.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = userAddress,
                                    onValueChange = {
                                        userAddress = it
                                        PersistentStorageManager.saveUserProfile(context, userNickname, userPhone, it, userDetailAddress, PersistentStorageManager.loadRegisteredCard(context))
                                    },
                                    label = { Text("자택 도로명 / 아파트 주소") },
                                    placeholder = { Text("예: 부산 강서구 명지국제8로 150") },
                                    modifier = Modifier.weight(1f),
                                    maxLines = 2
                                )
                                Button(
                                    onClick = { showPostalCodeSearchDialog = true },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    modifier = Modifier.height(54.dp)
                                ) {
                                    Text("🔍\n주소검색", fontSize = 10.5.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                                }
                            }

                            OutlinedTextField(
                                value = userDetailAddress,
                                onValueChange = {
                                    userDetailAddress = it
                                    PersistentStorageManager.saveUserProfile(context, userNickname, userPhone, userAddress, it, PersistentStorageManager.loadRegisteredCard(context))
                                },
                                label = { Text("동/호수 및 건물 상세 주소 (예: 101동 1502호)") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                        }
                    }

                    // 긴급 응급 상황 및 증상 선택 (다중 선택)
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("🚨 긴급 응급 상황 (다중 선택)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFFD32F2F))
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                emergencySymptomsList.chunked(2).forEach { rowSymptoms ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        rowSymptoms.forEach { symptom ->
                                            val isChecked = selectedEmergencySymptoms.contains(symptom)
                                            Surface(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clickable {
                                                        if (isChecked) selectedEmergencySymptoms.remove(symptom)
                                                        else selectedEmergencySymptoms.add(symptom)
                                                    },
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (isChecked) Color(0xFFFFE4E6) else Color(0xFFF8FAFC),
                                                border = BorderStroke(1.dp, if (isChecked) Color(0xFFE11D48) else Color(0xFFE2E8F0))
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Checkbox(
                                                        checked = isChecked,
                                                        onCheckedChange = { checked ->
                                                            if (checked) selectedEmergencySymptoms.add(symptom)
                                                            else selectedEmergencySymptoms.remove(symptom)
                                                        }
                                                    )
                                                    Text(symptom, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (isChecked) Color(0xFFBE123C) else Color(0xFF0F172A))
                                                }
                                            }
                                        }
                                        if (rowSymptoms.size == 1) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 4. 출동 희망 시간 (24시 최우선 즉시 긴급 출동 전용)
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFFFF1F2),
                            border = BorderStroke(1.dp, Color(0xFFFECDD3))
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("🚨", fontSize = 20.sp)
                                Column {
                                    Text("출동 시각: 즉시 긴급 출동 (최우선 배차)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFFBE123C))
                                    Text("긴급 오더 접수 즉시 담당 가드가 최단거리로 직통 출동합니다.", fontSize = 10.sp, color = Color(0xFFE11D48))
                                }
                            }
                        }
                    }

                    // 기타 전달사항
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("✍️ 기타 비상 응급 전달사항", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                            OutlinedTextField(
                                value = customEmergencyNote,
                                onValueChange = { customEmergencyNote = it },
                                placeholder = { Text("예: 아이가 움직이기 힘들어해서 이동 바스켓 준비 부탁드립니다.") },
                                modifier = Modifier.fillMaxWidth(),
                                minLines = 2
                            )
                        }
                    }

                    // 7. 응급차 안내 배너
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFFFF1F2),
                            border = BorderStroke(1.dp, Color(0xFFFECDD3))
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("🚑", fontSize = 22.sp)
                                Column {
                                    Text("발자국동행 24H 최우선 긴급 응급 출동차 배차", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFFBE123C))
                                    Text("안심 긴급 출동 (상황 및 거리에 따라 더 빠른 긴급차 배차 가능)", fontSize = 10.sp, color = Color(0xFFE11D48))
                                }
                            }
                        }
                    }

                    // 8. 긴급 간편결제 수단 선택
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFFECDD3))
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("⚡", fontSize = 15.sp)
                                    Text("긴급 출동 결제 수단 선택", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (selectedEmergencyPaymentMethod == "토스페이") Color(0xFF0064FF) else Color(0xFFF1F5F9),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { selectedEmergencyPaymentMethod = "토스페이" }
                                    ) {
                                        Text(
                                            "toss pay",
                                            modifier = Modifier.padding(vertical = 10.dp),
                                            textAlign = TextAlign.Center,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            color = if (selectedEmergencyPaymentMethod == "토스페이") Color.White else Color(0xFF475569)
                                        )
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (selectedEmergencyPaymentMethod == "네이버페이") Color(0xFF03C75A) else Color(0xFFF1F5F9),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { selectedEmergencyPaymentMethod = "네이버페이" }
                                    ) {
                                        Text(
                                            "N pay",
                                            modifier = Modifier.padding(vertical = 10.dp),
                                            textAlign = TextAlign.Center,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            color = if (selectedEmergencyPaymentMethod == "네이버페이") Color.White else Color(0xFF475569)
                                        )
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (selectedEmergencyPaymentMethod == "카카오페이") Color(0xFFFFEB00) else Color(0xFFF1F5F9),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { selectedEmergencyPaymentMethod = "카카오페이" }
                                    ) {
                                        Text(
                                            "카카오페이",
                                            modifier = Modifier.padding(vertical = 10.dp),
                                            textAlign = TextAlign.Center,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            color = if (selectedEmergencyPaymentMethod == "카카오페이") Color(0xFF381E1F) else Color(0xFF475569)
                                        )
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (selectedEmergencyPaymentMethod == "신용/체크카드") Color(0xFF0F172A) else Color(0xFFF1F5F9),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { selectedEmergencyPaymentMethod = "신용/체크카드" }
                                    ) {
                                        Text(
                                            "일반카드",
                                            modifier = Modifier.padding(vertical = 10.dp),
                                            textAlign = TextAlign.Center,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            color = if (selectedEmergencyPaymentMethod == "신용/체크카드") Color.White else Color(0xFF475569)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 9. 응급 출동 가결제 금액 및 환불 안내
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFFFE4E6),
                            border = BorderStroke(1.dp, Color(0xFFFECDD3))
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (emergencyBreakdown.weightSurcharge > 0) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(
                                            "⚖️ 체중 구간 추가금 (${com.baldong.app.domain.BookingPricingEngine.weightSurchargeLabel(emergencyPetWeightNum)})",
                                            fontSize = 11.5.sp,
                                            color = Color(0xFF9F1239),
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            "+${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(emergencyBreakdown.weightSurcharge)}원",
                                            fontSize = 11.5.sp,
                                            color = Color(0xFFE11D48),
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                if (emergencyMaxUsablePoints > 0) {
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                useEmergencyPoints = if (useEmergencyPoints > 0) 0 else emergencyMaxUsablePoints
                                            },
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (useEmergencyPoints > 0) Color(0xFFFEE2E2) else Color.White,
                                        border = BorderStroke(1.dp, Color(0xFFFDA4AF))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                if (useEmergencyPoints > 0) {
                                                    "💰 포인트 -${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(emergencyBreakdown.appliedPoints)}P 적용됨"
                                                } else {
                                                    "💰 보유 포인트 ${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(emergencyMaxUsablePoints)}P 차감 사용"
                                                },
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF9F1239)
                                            )
                                            Text(
                                                if (useEmergencyPoints > 0) "해제" else "적용 >",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color(0xFFE11D48)
                                            )
                                        }
                                    }
                                }
                                emergencyDistanceEstimate?.let { est ->
                                    if (est.distanceSurcharge > 0) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(
                                                "📏 예상 거리 추가금 (왕복 약 ${String.format(java.util.Locale.US, "%.1f", est.roundTripRoadKm)}km)",
                                                fontSize = 11.5.sp,
                                                color = Color(0xFFEA580C),
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                "+${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(est.distanceSurcharge)}원",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFEA580C)
                                            )
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("💳 긴급 출동 가결제 예정 금액", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF9F1239), modifier = Modifier.weight(1f))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Row(
                                        verticalAlignment = Alignment.Bottom,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(formattedEmergencyPrice, fontWeight = FontWeight.ExtraBold, fontSize = 19.sp, color = Color(0xFFE11D48), softWrap = false, maxLines = 1)
                                        Text("원", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = Color(0xFF9F1239), modifier = Modifier.padding(bottom = 2.dp), softWrap = false, maxLines = 1)
                                    }
                                }
                                Text(
                                    text = "🚕 이동 거리: 카카오내비 기준 왕복 총 10km 무료 · 초과 1km당 850원 (사전 확정 · 시내 통행료 0원)",
                                    fontSize = 10.sp,
                                    color = Color(0xFF9F1239),
                                    lineHeight = 14.sp
                                )
                                HorizontalDivider(color = Color(0xFFFECDD3))
                                Text("• [$selectedEmergencyPaymentMethod] 운영시간 내 최우선 긴급 케어 가결제 금액이며, 응급실 수속 및 진료 완료 후 최종 케어 항목에 맞춰 자동 정산됩니다.", fontSize = 11.sp, color = Color(0xFFBE123C), lineHeight = 15.sp)
                                Text("• ℹ️ 차량 출동 전 취소 시 100% 즉시 환불됩니다.", fontSize = 11.sp, color = Color(0xFFBE123C), fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // 9.5 예상 이동거리 & 거리요금 미리보기 (긴급출동)
                    item {
                        com.baldong.app.ui.components.DistanceFarePreviewCard(
                            estimate = emergencyDistanceEstimate,
                            pickupAddress = userAddress,
                            hospitalName = selectedEmergencyHospital
                        )
                    }

                    // 10. 응급실 대리 수속 위임장 · 진료비 승인 상한 · 자필 전자서명
                    item {
                        com.baldong.app.ui.components.ProxyAuthorizationConsentCard(
                            ownerName = emergencyOwnerName,
                            petName = emergencyPetName,
                            hospitalName = selectedEmergencyHospital.ifBlank { "응급 동물병원" },
                            vetFeeApprovalLimit = emergencyVetFeeLimit,
                            onVetFeeApprovalLimitChange = { emergencyVetFeeLimit = it },
                            proxyConsentAgreed = emergencyProxyAgreed,
                            onProxyConsentAgreedChange = { emergencyProxyAgreed = it },
                            signatureDataUrl = emergencyProxySignature,
                            onSignatureChanged = { emergencyProxySignature = it }
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (userAddress.trim().isBlank()) {
                            Toast.makeText(context, "📍 긴급 출동 픽업 주소를 먼저 검색해 주세요!", Toast.LENGTH_SHORT).show()
                            showPostalCodeSearchDialog = true
                            return@Button
                        }
                        if (selectedEmergencyHospital.isBlank()) {
                            Toast.makeText(context, "이송할 동물병원을 부산 동물병원 리스트에서 선택해 주세요.", Toast.LENGTH_SHORT).show()
                            showEmergencyHospitalPicker = true
                            return@Button
                        }
                        if (!emergencyProxyAgreed) {
                            Toast.makeText(context, "📋 응급실 대리 수속·진료 동행 위임에 체크 동의해 주세요!", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        if (emergencyProxySignature.isBlank()) {
                            Toast.makeText(context, "✍️ 병원 데스크 제시용 보호자 자필 전자서명을 입력해 주세요!", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val finalEmergencyHospital = selectedEmergencyHospital
                        val symptomsStr = if (selectedEmergencySymptoms.isNotEmpty()) selectedEmergencySymptoms.joinToString(", ") else "급성 응급 증상"
                        val emergencyAddressSummary = "📍 주소: $userAddress $userDetailAddress"
                        val insuranceEmergencyNote = if (hasEmergencyPetInsurance) " | 🐾 펫보험 가입 유무 체크됨" else ""
                        val weightEmergencyNote = if (emergencyBreakdown.weightSurcharge > 0) " | ⚖️ 체중구간(${com.baldong.app.domain.BookingPricingEngine.weightSurchargeLabel(emergencyPetWeightNum)}): +${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(emergencyBreakdown.weightSurcharge)}원" else ""
                        val distEmergencyNote = emergencyDistanceEstimate?.let { est ->
                            val kmStr = String.format(java.util.Locale.US, "%.1f", est.roundTripRoadKm)
                            if (est.distanceSurcharge > 0) " | 📏 예상거리(왕복 ${kmStr}km): +${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(est.distanceSurcharge)}원"
                            else " | 📏 예상거리(왕복 ${kmStr}km 무료)"
                        }.orEmpty()
                        val proxyEmergencyNote = " | 📋 대리위임서명완료($emergencyVetFeeLimit)"
                        val appliedEmergencyPts = emergencyBreakdown.appliedPoints
                        val pointEmergencyNote = if (appliedEmergencyPts > 0) " | 💰 포인트 ${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(appliedEmergencyPts)}P 차감 결제 적용 (가결제 승인액: ${formattedEmergencyPrice}원)" else ""
                        val combinedEmergencyNote = ("$emergencyAddressSummary | 증상: $symptomsStr | 비상연락: $emergencyPhone" +
                                (if (customEmergencyNote.isNotEmpty()) " | 메모: $customEmergencyNote" else "") + insuranceEmergencyNote + weightEmergencyNote + distEmergencyNote + proxyEmergencyNote + pointEmergencyNote).take(950)

                        val currentEmergencyPickup = ("$userAddress $userDetailAddress").trim().ifEmpty { "응급 픽업지 (부산 전역)" }
                        val currentUserId = PersistentStorageManager.loadUserId(context)
                        val currentUserEmail = PersistentStorageManager.loadUserEmail(context)

                        val submitEmergencyBooking: (com.baldong.app.ui.payment.TossPaymentResult?) -> Unit = { pgRes ->
                            val (aiGuardName, aiVehicleInfo) = PersistentStorageManager.determineAiBestGuard(currentEmergencyPickup)
                            val pgAuditNote = pgRes?.let { res ->
                                val modeTag = if (res.isSandbox) "선예약접수" else "실결제승인"
                                val detailSuffix = if (res.detailLabel.isNotBlank()) " · ${res.detailLabel}" else ""
                                " | 💳 ${res.providerDisplayName}$detailSuffix $modeTag [${res.orderId}]"
                            }.orEmpty()
                            val newEmergencyBooking = BookingItem(
                                userId = currentUserId,
                                userEmail = currentUserEmail,
                                serviceTrim = "🚨 긴급출동 (운영시간 내 09:00~19:00)",
                                serviceType = "긴급출동 (운영시간 내)",
                                species = emergencySpecies,
                                petName = emergencyPetName,
                                ownerName = emergencyOwnerName,
                                ownerPhone = emergencyPhone.ifEmpty { userPhone },
                                pickupAddress = currentEmergencyPickup,
                                hospitalName = finalEmergencyHospital,
                                time = selectedDispatchTime,
                                status = "🚨 긴급 배차 대기 (AI 배차 추천: $aiGuardName)",
                                vehicleInfo = "$aiVehicleInfo | 담당: $aiGuardName",
                                dispatchStatus = "배차 대기",
                                assignedGuardName = aiGuardName,
                                symptomNote = (combinedEmergencyNote + pgAuditNote).take(990),
                                estimatedPrice = if (pgRes?.isSandbox == true) {
                                    "[$selectedEmergencyPaymentMethod · 배차후결제] ${formattedEmergencyPrice}원"
                                } else {
                                    "[$selectedEmergencyPaymentMethod] ${formattedEmergencyPrice}원"
                                },
                                usedPoints = appliedEmergencyPts,
                                estimatedRoundTripKm = emergencyDistanceEstimate?.roundTripRoadKm ?: 0.0,
                                distanceSurcharge = emergencyDistanceSurcharge,
                                proxyConsentAgreed = emergencyProxyAgreed,
                                vetFeeApprovalLimit = emergencyVetFeeLimit,
                                proxySignatureDataUrl = emergencyProxySignature,
                                proxySignedAt = System.currentTimeMillis()
                            )
                            if (appliedEmergencyPts > 0) {
                                val remainingPoints = (userPoints - appliedEmergencyPts).coerceAtLeast(0)
                                PersistentStorageManager.recordPointTransaction(
                                    context = context,
                                    title = "🚨 [긴급출동] 예약 결제 차감 ($emergencyPetName / $finalEmergencyHospital)",
                                    amount = -appliedEmergencyPts,
                                    isEarned = false,
                                    customStatusText = "예약 결제 사용 차감 완료 (잔여: ${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(remainingPoints)}P)",
                                    userId = currentUserId
                                )
                                onUpdatePoints(remainingPoints)
                                homePointLogRefreshKey++
                            }
                            if (pgRes != null) {
                                val pgDoneLabel = if (pgRes.isSandbox) "긴급 선예약 접수" else "긴급출동 결제 승인"
                                Toast.makeText(context, "⚡ ${pgRes.providerDisplayName} ${pgDoneLabel}가 완료되었습니다!", Toast.LENGTH_SHORT).show()
                            }
                            PersistentStorageManager.saveLastBookingDefaults(
                                context = context,
                                hospitalName = finalEmergencyHospital,
                                pickupAddress = userAddress,
                                pickupDetailAddress = userDetailAddress
                            )
                            onAddBooking(newEmergencyBooking)
                            com.baldong.app.data.firebase.FirebaseSyncManager.syncOrderToCloud(newEmergencyBooking, context) { synced ->
                                if (synced && pgRes != null) {
                                    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                                        try {
                                            com.baldong.app.data.firebase.BaldongCloudFunctionsClient.confirmPgPayment(
                                                orderId = newEmergencyBooking.id,
                                                paymentKey = pgRes.paymentKey,
                                                amount = pgRes.amount,
                                                provider = pgRes.provider.name,
                                                isExtraFee = false
                                            )
                                        } catch (_: Exception) {}
                                    }
                                }
                            }
                            Toast.makeText(context, "🚨 [$emergencySpecies] '$emergencyPetName' 아이의 긴급출동($aiGuardName 배차)이 접수되었습니다! (출동 전 무료 취소 가능)", Toast.LENGTH_LONG).show()
                            useEmergencyPoints = 0
                            showEmergencyPaymentDialog = false
                            showEmergencyDialog = false
                            onNavigateToBookingTab()
                        }

                        if (emergencyBreakdown.finalPayableAmount <= 0) {
                            submitEmergencyBooking(null)
                        } else {
                            pendingEmergencySubmit = submitEmergencyBooking
                            showEmergencyPaymentDialog = true
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F))
                ) {
                    val emergencyProvider = com.baldong.app.ui.payment.PaymentGatewayProvider.fromSelectedMethod(selectedEmergencyPaymentMethod)
                    val isEmergencySandbox = com.baldong.app.ui.payment.TossPaymentsConfig.isProviderSandbox(emergencyProvider)
                    Text(
                        if (isEmergencySandbox)
                            "🚨 $selectedEmergencyPaymentMethod 긴급출동 선예약 (${formattedEmergencyPrice}원)"
                        else
                            "🚨 $selectedEmergencyPaymentMethod ${formattedEmergencyPrice}원 긴급출동 예약",
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showEmergencyDialog = false }) {
                    Text("취소")
                }
            }
        )

        if (showEmergencyPaymentDialog) {
            com.baldong.app.ui.payment.TossSandboxPaymentDialog(
                orderName = "발자국동행 긴급출동 ($emergencyPetName · ${selectedEmergencyHospital.ifBlank { "응급 동물병원" }})",
                amount = emergencyBreakdown.finalPayableAmount,
                customerName = emergencyOwnerName,
                selectedMethod = selectedEmergencyPaymentMethod,
                onPaymentSuccess = { pgResult ->
                    val action = pendingEmergencySubmit
                    pendingEmergencySubmit = null
                    action?.invoke(pgResult)
                },
                onPaymentFail = { errMsg ->
                    showEmergencyPaymentDialog = false
                    pendingEmergencySubmit = null
                    Toast.makeText(context, "결제가 취소/실패되었습니다: $errMsg", Toast.LENGTH_LONG).show()
                },
                onDismiss = {
                    showEmergencyPaymentDialog = false
                    pendingEmergencySubmit = null
                }
            )
        }

        if (showEmergencyHospitalPicker) {
            BusanHospitalPickerDialog(
                hospitals = hospitals,
                selectedHospitalName = selectedEmergencyHospital,
                initialTypeFilter = "24시 응급",
                accentColor = Color(0xFFDC2626),
                primaryHospitalName = activePet.hospital.trim(),
                onSelect = { picked ->
                    selectedEmergencyHospital = picked.name
                    showEmergencyHospitalPicker = false
                },
                onDismiss = { showEmergencyHospitalPicker = false }
            )
        }
    }

    if (showReviewWriteDialog) {
        PhotoReviewWriteDialog(
            authorName = userNickname,
            petInfo = petList.firstOrNull()?.let { "${it.type} (${it.name})" } ?: "내 반려동물",
            onReviewSubmitted = { newReview, hasPhoto ->
                reviewsList.add(0, newReview)
                PersistentStorageManager.saveReviewsList(context, reviewsList)
                if (hasPhoto) {
                    val pendingStatus = "검토 대기중 (관리자 확인 후 3,000P 지급 예정)"
                    PersistentStorageManager.savePhotoReviewSubmission(context, newReview.content, pendingStatus, currentUserId)
                    com.baldong.app.data.firebase.FirebaseSyncManager.submitPhotoReviewEventToCloud(
                        userId = currentUserId,
                        userName = userNickname,
                        userPhone = userPhone,
                        petInfo = newReview.petInfo,
                        reviewContent = newReview.content
                    )
                    homePointLogRefreshKey++
                    Toast.makeText(context, "📸 사진 + 생생후기가 등록되었습니다! 관리자 검토 후 +3,000 P가 지급됩니다.", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(context, "✅ 소중한 이용 후기가 등록되었습니다! (사진 첨부 작성 시 관리자 검토 후 +3,000P가 지급됩니다)", Toast.LENGTH_LONG).show()
                }
                showReviewWriteDialog = false
            },
            onDismiss = { showReviewWriteDialog = false }
        )
    }

    // 이용 후기 전체보기 및 작성 팝업 다이얼로그
    if (showAllReviewsDialog) {
        AlertDialog(
            onDismissRequest = { showAllReviewsDialog = false },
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
                        Text("⭐", fontSize = 20.sp)
                        Text("발자국동행 이용 후기 전체보기 (${reviewsList.size}개)", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            showReviewWriteDialog = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706))
                    ) {
                        Text("📸 사진 + 생생후기 작성하고 +3,000P 검토 신청 ➔", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }

                    HorizontalDivider()

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(380.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(reviewsList.size) { index ->
                            val review = reviewsList[index]
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC))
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
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text("🐶", fontSize = 16.sp)
                                            Text(review.authorName, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF0F172A))
                                            Text("(${review.petInfo})", fontSize = 11.sp, color = Color.Gray)
                                        }

                                        Row {
                                            repeat(review.rating) {
                                                Text("⭐", fontSize = 10.sp)
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = Color(0xFFE0F2FE)
                                        ) {
                                            Text(
                                                text = review.serviceType,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF0284C7),
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }

                                        if (isAdminUser) {
                                            TextButton(
                                                onClick = {
                                                    reviewsList.remove(review)
                                                    PersistentStorageManager.saveReviewsList(context, reviewsList)
                                                    Toast.makeText(context, "🗑️ 관리자 권한으로 후기가 영구 삭제되었습니다.", Toast.LENGTH_SHORT).show()
                                                },
                                                contentPadding = PaddingValues(0.dp)
                                            ) {
                                                Text("🗑️ 삭제 (관리자)", fontSize = 10.sp, color = Color.Red, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }

                                    Text(
                                        text = review.content,
                                        fontSize = 12.sp,
                                        color = Color(0xFF334155),
                                        lineHeight = 16.sp
                                    )

                                    review.imageUri?.let { uri ->
                                        val bitmap = com.baldong.app.util.rememberCloudImageBitmap(uri.toString())
                                        bitmap?.let {
                                            Image(
                                                bitmap = it.asImageBitmap(),
                                                contentDescription = "후기 첨부 사진",
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(140.dp)
                                                    .clip(RoundedCornerShape(8.dp)),
                                                contentScale = ContentScale.Crop
                                            )
                                        }
                                    }

                                    Text(review.dateText, fontSize = 9.sp, color = Color.Gray)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAllReviewsDialog = false }) {
                    Text("닫기", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showNoticeDialog) {
        HomeNoticeDialog(onDismiss = { showNoticeDialog = false })
    }

    if (showEventDialog) {
        EventAndPointRewardsDialog(
            isAdminUser = isAdminUser,
            userPoints = userPoints,
            userReferralCode = userReferralCode,
            userNickname = userNickname,
            userPhone = userPhone,
            onUpdatePoints = { newPts ->
                onUpdatePoints(newPts)
                homePointLogRefreshKey++
            },
            onOpenPointHistory = {
                showEventDialog = false
                showHomePointHistoryDialog = true
            },
            onOpenPhotoReviewWrite = {
                showEventDialog = false
                showReviewWriteDialog = true
            },
            onDismiss = { showEventDialog = false }
        )
    }

    if (showHomePointHistoryDialog) {
        val currentPointLogs = remember(homePointLogRefreshKey, userPoints, showHomePointHistoryDialog) {
            PersistentStorageManager.loadPointLogs(context, currentUserId)
        }
        PointHistoryDetailDialog(
            userId = currentUserId.ifBlank { userNickname },
            userPoints = userPoints,
            pointLogs = currentPointLogs,
            onDismiss = { showHomePointHistoryDialog = false }
        )
    }

    if (showMedicationVaccineDialog) {
        MedicationVaccineCalendarDialog(
            onDismiss = { showMedicationVaccineDialog = false },
            onNavigateToBooking = {
                showMedicationVaccineDialog = false
                showBookingNoticeDialog = true
            },
            onQuickBookSchedule = { hospitalName, scheduleNote ->
                showMedicationVaccineDialog = false
                selectedTrimType = "📅 예약 진료 (예약 O)"
                isHospitalReserved = true
                pendingPrefillHospital = hospitalName
                pendingPrefillNote = scheduleNote
                pendingPrefillBanner = "📅 투약·예방접종 캘린더 일정이 예약서에 자동 입력되었습니다!"
                showBookingDialog = true
            }
        )
    }

    if (showEmergencyGuideDialog) {
        EmergencyHotlineGuideDialog(
            onDismiss = { showEmergencyGuideDialog = false },
            onNavigateToEmergencyBooking = {
                showEmergencyGuideDialog = false
                selectedTrimType = "🚨 긴급 진료 (당일 출동)"
                showEmergencyDialog = true
            }
        )
    }

    if (showExpenseDialog) {
        PetMedicalExpenseDialog(
            onDismiss = { showExpenseDialog = false },
            onNavigateToBooking = {
                showExpenseDialog = false
                showBookingNoticeDialog = true
            }
        )
    }

    if (showAddPetModal) {
        var newPetName by remember { mutableStateOf("") }
        var newPetSpecies by remember { mutableStateOf("강아지") }
        var newPetType by remember { mutableStateOf("") }
        var newPetGender by remember { mutableStateOf("남아") }
        var newPetWeight by remember { mutableStateOf("4.0") }
        var newPetNote by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddPetModal = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("🐾", fontSize = 20.sp)
                    Text("새로운 반려동물 등록", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = newPetName,
                        onValueChange = { newPetName = it },
                        label = { Text("아이 이름 (예: 보리)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = newPetSpecies == "강아지",
                            onClick = { newPetSpecies = "강아지" },
                            label = { Text("🐶 강아지") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF8D6748),
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = newPetSpecies == "고양이",
                            onClick = { newPetSpecies = "고양이" },
                            label = { Text("🐱 고양이") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF8D6748),
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = newPetType,
                        onValueChange = { newPetType = it },
                        label = { Text("품종 (예: 말티즈, 코숏, 푸들)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = newPetGender == "남아",
                            onClick = { newPetGender = "남아" },
                            label = { Text("남아 ♂") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF8D6748),
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = newPetGender == "여아",
                            onClick = { newPetGender = "여아" },
                            label = { Text("여아 ♀") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF8D6748),
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = newPetWeight,
                        onValueChange = { newPetWeight = it },
                        label = { Text("몸무게 (kg)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = newPetNote,
                        onValueChange = { newPetNote = it },
                        label = { Text("특이사항 및 진료 주의사항 (선택)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newPetName.isBlank() || newPetType.isBlank()) {
                            Toast.makeText(context, "아이 이름과 품종을 입력해주세요.", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val newPet = PetProfile(
                            id = System.currentTimeMillis().toString(),
                            name = newPetName.trim(),
                            species = newPetSpecies,
                            type = newPetType.trim(),
                            gender = newPetGender,
                            weight = newPetWeight.trim().ifEmpty { "4.0" },
                            symptoms = newPetNote.trim()
                        )
                        petList.add(newPet)
                        PersistentStorageManager.saveMultiPetList(context, petList)
                        activePetId = newPet.id
                        PersistentStorageManager.saveActivePetId(context, newPet.id)
                        Toast.makeText(context, "[${newPet.name}] 아이 프로필이 등록되었습니다!", Toast.LENGTH_SHORT).show()
                        showAddPetModal = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8D6748))
                ) {
                    Text("등록 완료", fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddPetModal = false }) {
                    Text("취소")
                }
            }
        )
    }
}
