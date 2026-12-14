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

package com.example.forpetapp

import com.example.forpetapp.ui.auth.LoginScreen
import com.example.forpetapp.ui.auth.SignUpScreen
import com.example.forpetapp.ai.GeminiAiManager
import com.example.forpetapp.data.firebase.FirebaseSyncManager
import com.example.forpetapp.data.model.*
import com.example.forpetapp.service.ForPetFirebaseMessagingService
import com.example.forpetapp.util.ReportShareHelper
import kotlinx.coroutines.launch
import com.example.forpetapp.security.AppSecurityManager
import com.example.forpetapp.security.SecurityScanResult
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
import com.example.forpetapp.ui.auth.OnboardingScreen
import com.example.forpetapp.ui.auth.TermsAgreementScreen
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// 👤 가드 전용 쿠팡이츠 배달파트너 스타일 마이페이지 & 수입 정산 대시보드 화면
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuardMyPageTabScreen(
    guardName: String = "박찬헌 가드",
    driverOrders: List<BookingItem>,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val bankAccountPrefKey = "guard_bank_account_${guardName.trim()}"
    var bankAccountInput by remember(guardName) {
        val savedAccount = context.getSharedPreferences("BaljagukAppDiskPrefs", Context.MODE_PRIVATE)
            .getString(bankAccountPrefKey, null)
            ?.takeIf { it.isNotBlank() }
            ?: "신한 110-384-539401 (예금주: 박찬헌)"
        mutableStateOf(savedAccount)
    }

    val totalGrossRevenue = driverOrders.sumOf { order ->
        order.estimatedPrice.replace("[^0-9]".toRegex(), "").toIntOrNull() ?: 33000
    }
    val guardNetEarnings = (totalGrossRevenue * 0.85).toInt()
    val companyFeeTotal = totalGrossRevenue - guardNetEarnings

    val formattedGross = java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(totalGrossRevenue)
    val formattedNet = java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(guardNetEarnings)
    val formattedFee = java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(companyFeeTotal)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. 가드 프로필 카드 (쿠팡이츠 파트너 스타일)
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
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Surface(shape = CircleShape, color = Color(0xFF0284C7)) {
                                Text("👨‍✈️", fontSize = 24.sp, modifier = Modifier.padding(10.dp))
                            }
                            Column {
                                Text(guardName, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color.White)
                                Text("발동 케어카 1호 (부산 38가 5394 / 레이)", fontSize = 11.5.sp, color = Color(0xFF38BDF8))
                            }
                        }
                        Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFF166534)) {
                            Text("⭐ 4.95 (128건)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                        }
                    }
                }
            }
        }

        // 2. 이번 주 수입 정산 상자 (85% 가드 적립)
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
                            Text("이번 주 누적 정산 수입 (85% 적립)", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = Color(0xFF166534))
                        }
                        Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFF166534)) {
                            Text("주간 정산 85%", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                    }

                    Text(
                        text = "${formattedNet}원",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 28.sp,
                        color = Color(0xFF15803D)
                    )

                    HorizontalDivider(color = Color(0xFFBBF7D0))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("총 콜 결제액 (100%):", fontSize = 12.sp, color = Color(0xFF334155))
                        Text("${formattedGross}원", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("회사 수수료 (15% 차감):", fontSize = 12.sp, color = Color(0xFFDC2626))
                        Text("-${formattedFee}원", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626))
                    }

                    Button(
                        onClick = {
                            Toast.makeText(context, "💸 주간 정산 입금 신청이 접수되었습니다! (매주 월요일 등록된 계좌로 정기 입금됩니다)", Toast.LENGTH_LONG).show()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF166534))
                    ) {
                        Text("💸 주간 정산 계좌 입금 신청", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                    }
                }
            }
        }

        // 3. 7일간 콜 내역 & 건별 수입 리스트
        item {
            Text("📅 최근 7일간 운행 콜 내역 & 건별 정산 (총 ${driverOrders.size}건)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
        }

        if (driverOrders.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                    Text("최근 7일간 운행한 콜 내역이 없습니다.", fontSize = 13.sp, color = Color.Gray)
                }
            }
        } else {
            items(driverOrders.size) { idx ->
                val order = driverOrders[idx]
                val orderPrice = order.estimatedPrice.replace("[^0-9]".toRegex(), "").toIntOrNull() ?: 33000
                val guardEarn = (orderPrice * 0.85).toInt()
                val feeAmt = orderPrice - guardEarn

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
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
                            Text(order.serviceType, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0284C7))
                            Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFFDCFCE7)) {
                                Text("85% 적립 ✓", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF15803D), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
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
                            Text("콜 결제 ${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(orderPrice)}원 (수수료 15% -${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(feeAmt)}원)", fontSize = 11.sp, color = Color.Gray)
                            Text("+${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(guardEarn)}원", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = Color(0xFF15803D))
                        }
                    }
                }
            }
        }

        // 4. 정산 계좌 등록 및 관리자 로그아웃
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
                            context.getSharedPreferences("BaljagukAppDiskPrefs", Context.MODE_PRIVATE).edit {
                                putString(bankAccountPrefKey, trimmedAccount)
                            }
                            FirebaseSyncManager.saveGuardBankAccountToCloud(
                                guardName = guardName,
                                carPlate = "발동 케어카 1호 (부산 38가 5394)",
                                bankAccount = trimmedAccount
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
                        onClick = onLogout,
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

// 👨‍✈️ 담당 가드 전용 메인 대시보드 화면
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DriverMainDashboardScreen(
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val guardPrefs = remember { context.getSharedPreferences("BaljagukAppDiskPrefs", Context.MODE_PRIVATE) }
    val activeGuardProfile = remember {
        val savedName = guardPrefs.getString("last_logged_guard_name", null)
            ?: guardPrefs.getString("logged_guard_name", null)
        com.example.forpetapp.util.AuthSecurityHelper.resolveGuardForBooking(savedName, null)
    }
    val activeGuardName = activeGuardProfile.name
    val activeCarPlate = remember {
        guardPrefs.getString("logged_guard_plate", null)?.takeIf { it.isNotBlank() }?.let { "발동 케어카 ($it)" }
            ?: activeGuardProfile.vehicleLabel
    }
    var isBodycamActive by remember { mutableStateOf(true) }
    var showGuardEarningsDialog by remember { mutableStateOf(false) }
    var selectedOrderForGpsMap by remember { mutableStateOf<BookingItem?>(null) }
    var selectedOrderForChat by remember { mutableStateOf<BookingItem?>(null) }
    var selectedOrderForReport by remember { mutableStateOf<BookingItem?>(null) }
    var selectedOrderForHandOff by remember { mutableStateOf<BookingItem?>(null) }
    var selectedOrderForQuickNotify by remember { mutableStateOf<BookingItem?>(null) }
    var selectedOrderForReject by remember { mutableStateOf<BookingItem?>(null) }
    var unlockedDoorlockId by remember { mutableStateOf<String?>(null) }

    // 🔔 가드 로그인 시 FCM 토큰 및 guards 토픽 자동 등록 (신규 배차 원격 푸시 수신용)
    LaunchedEffect(activeGuardName) {
        try {
            com.google.firebase.messaging.FirebaseMessaging.getInstance().token
                .addOnSuccessListener { token ->
                    if (!token.isNullOrBlank()) {
                        FirebaseSyncManager.saveGuardFcmToken(activeGuardName, token)
                    }
                }
        } catch (_: Exception) {}
    }

    val driverOrders = remember {
        mutableStateListOf<BookingItem>().apply {
            val savedList = PersistentStorageManager.loadBookingList(context, "DRIVER_ALL")
            if (savedList.isNotEmpty()) {
                addAll(savedList)
            } else {
                add(
                    BookingItem(
                        id = "order_01",
                        serviceType = "🏥 병원 진료 동행 (병원 예약 완료건)",
                        species = "강아지",
                        petName = "초코",
                        ownerName = "홍길동 (010-1234-5678)",
                        hospitalName = "명지24시온누리메디컬센터",
                        time = "오늘 오전 10:00",
                        status = "2. 자택 도착 및 아이 안심 픽업 완료 🐶",
                        vehicleInfo = "발동 케어카 펫전용차 (부산 38가 5394)",
                        symptomNote = "슬개골 검진 및 귀 세정 처방 요청 / 출입: 도어락 비밀번호",
                        estimatedPrice = "35,000원 (가결제)"
                    )
                )
            }
        }
    }

    // ☁️ 실시간 Cloud Firestore 오더 동기화 리스너 (가드 워크스페이스)
    DisposableEffect(Unit) {
        val listener = FirebaseSyncManager.listenToCloudOrders { cloudOrders ->
            if (cloudOrders.isNotEmpty()) {
                driverOrders.clear()
                driverOrders.addAll(cloudOrders)
                PersistentStorageManager.saveBookingList(context, cloudOrders, "DRIVER_ALL")
            }
        }
        onDispose {
            listener?.remove()
        }
    }

    var currentGuardTab by remember { mutableIntStateOf(0) }
    var lastGuardBackPressTime by remember { mutableLongStateOf(0L) }

    // 뒤로가기 제스처 방어: 관제 지도 탭에서 뒤로가기 누르면 오더 관리로 복귀 (앱 종료/튕김 방지)
    BackHandler(enabled = (currentGuardTab != 0)) {
        currentGuardTab = 0
    }

    // 오더 관리 탭에서 뒤로가기 누르면 2초 내 재입력 시 안전하게 로그아웃
    BackHandler(enabled = (currentGuardTab == 0)) {
        val now = System.currentTimeMillis()
        if (now - lastGuardBackPressTime < 2000L) {
            onLogout()
        } else {
            lastGuardBackPressTime = now
            Toast.makeText(context, "한 번 더 누르면 로그아웃됩니다.", Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("👨‍✈️ 담당 가드 워크스페이스", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color(0xFF0F172A))
                        Text("$activeGuardName ($activeCarPlate)", fontSize = 11.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Medium)
                    }
                },
                actions = {
                    val totalGrossRevenue = driverOrders.sumOf { order ->
                        order.estimatedPrice.replace("[^0-9]".toRegex(), "").toIntOrNull() ?: 33000
                    }
                    val guardNetEarnings = (totalGrossRevenue * 0.85).toInt()
                    val formattedNet = java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(guardNetEarnings)

                    Surface(
                        modifier = Modifier
                            .clickable { showGuardEarningsDialog = true }
                            .padding(end = 6.dp),
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFFDCFCE7),
                        border = BorderStroke(1.dp, Color(0xFF86EFAC))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("💰", fontSize = 12.sp)
                            Text("수입 ${formattedNet}원 ➔", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF15803D))
                        }
                    }

                    TextButton(onClick = onLogout) {
                        Text("로그아웃", color = Color.Red, fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
        if (currentGuardTab == 0) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .background(Color(0xFFEFE5D5))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
            // 1. 드라이버 상태 및 바디캠 스위치 컨트롤 배너
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A))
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("📹", fontSize = 20.sp)
                            Text("바디캠 라이브 스트리밍", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 14.sp)
                        }

                        Switch(
                            checked = isBodycamActive,
                            onCheckedChange = {
                                isBodycamActive = it
                                Toast.makeText(context, if (it) "📹 바디캠 송출이 시작되었습니다." else "📹 바디캠 송출이 일시 정지되었습니다.", Toast.LENGTH_SHORT).show()
                            }
                        )
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.2f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("📍 실시간 GPS: 정상 (부산 강서구 명지동)", fontSize = 11.sp, color = Color(0xFF38BDF8))
                        Text("🌡️ 차내 온도: 22.5℃", fontSize = 11.sp, color = Color(0xFF38BDF8))
                    }
                }
            }

            Text("🚘 담당 배차 오더 및 동선 관리 (${driverOrders.size}건)", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(driverOrders.size) { index ->
                    val order = driverOrders[index]
                    val isDoorlockUnlocked = unlockedDoorlockId == order.id

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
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
                                    color = Color(0xFFE0F2FE)
                                ) {
                                    Text(
                                        text = order.serviceType,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0284C7),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }

                                Text(
                                    text = order.status,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0284C7)
                                )
                            }

                            HorizontalDivider()

                            val isDispatchAccepted = order.dispatchStatus == "배차 수락" || order.assignedGuardName.isNotBlank()
                            val isDispatchRejected = order.dispatchStatus == "배차 거절"

                            if (!order.isCompleted && !isDispatchAccepted) {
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
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    if (isDispatchRejected) "❌ 배차 거절됨 (재배차 대기)" else "🚨 신규 배차 수락 대기 중",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp,
                                                    color = if (isDispatchRejected) Color(0xFFB91C1C) else Color(0xFFB45309)
                                                )
                                                Text(
                                                    if (isDispatchRejected) "사유: ${order.dispatchRejectReason.ifBlank { "일정 불가" }} (재수락 가능)"
                                                    else "수락 즉시 고객 앱·가족 추적 링크에 담당 가드($activeGuardName)가 배정됩니다.",
                                                    fontSize = 10.sp,
                                                    color = if (isDispatchRejected) Color(0xFF991B1B) else Color(0xFF92400E)
                                                )
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Button(
                                                onClick = {
                                                    val updatedOrder = order.copy(
                                                        dispatchStatus = "배차 수락",
                                                        assignedGuardName = activeGuardName,
                                                        vehicleInfo = "$activeCarPlate ($activeGuardName)",
                                                        status = "배차 확정 ($activeGuardName 수락)",
                                                        dispatchRejectReason = ""
                                                    )
                                                    driverOrders[index] = updatedOrder
                                                    PersistentStorageManager.saveBookingList(context, driverOrders, "DRIVER_ALL")
                                                    FirebaseSyncManager.respondToGuardDispatch(
                                                        context = context,
                                                        booking = updatedOrder,
                                                        accept = true,
                                                        guardName = activeGuardName,
                                                        carPlate = activeCarPlate
                                                    )
                                                    Toast.makeText(context, "✅ [${order.petName}] 배차를 수락했습니다! 고객에게 알림이 전송됩니다.", Toast.LENGTH_SHORT).show()
                                                },
                                                modifier = Modifier.weight(1f),
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(vertical = 8.dp)
                                            ) {
                                                Text("✅ 배차 수락", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.White)
                                            }
                                            OutlinedButton(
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
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "✅ 배차 수락 확정 · 담당: ${order.assignedGuardName.ifBlank { activeGuardName }}",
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

                            // 고객 및 환묘/환견 정보
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(if (order.species == "강아지") "🐶" else "🐱", fontSize = 24.sp)
                                Column {
                                    Text("${order.petName} (보호자: ${order.ownerName})", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                                    Text("🏥 목적지: ${order.hospitalName}", fontSize = 12.sp, color = Color(0xFF334155))
                                    Text("⏰ 예약 시간: ${order.time}", fontSize = 12.sp, color = Color.Gray)
                                }
                            }

                            // 🔑 자택 도어락/출입키 보안 열람 카드
                            val isDoorlockPurged = order.doorlockPurged || order.isCompleted || order.status.contains("안전 귀가 완료")
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                color = if (isDoorlockPurged) Color(0xFFF1F5F9) else if (isDoorlockUnlocked) Color(0xFFFFFBEB) else Color(0xFFF8FAFC),
                                border = BorderStroke(1.dp, if (isDoorlockPurged) Color(0xFFE2E8F0) else if (isDoorlockUnlocked) Color(0xFFFDE68A) else Color(0xFFE2E8F0))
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
                                            Text(if (isDoorlockPurged) "🔒" else "🔑", fontSize = 14.sp)
                                            Text(
                                                if (isDoorlockPurged) "자택 출입키 정보 (영구 파기됨)" else "자택 출입 & 도어락 보안 정보",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                color = if (isDoorlockPurged) Color(0xFF64748B) else Color(0xFF92400E)
                                            )
                                        }
                                        if (!isDoorlockPurged) {
                                            TextButton(
                                                onClick = {
                                                    unlockedDoorlockId = if (isDoorlockUnlocked) null else order.id
                                                },
                                                contentPadding = PaddingValues(0.dp)
                                            ) {
                                                Text(if (isDoorlockUnlocked) "🔒 보안 잠금" else "🔓 출입키 암호 해제", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFD97706))
                                            }
                                        }
                                    }

                                    if (isDoorlockPurged) {
                                        Text("✅ 케어 완료로 비밀번호 및 현관 사진이 DB에서 영구 파기(삭제)되었습니다. (개인정보보호법 준수)", fontSize = 11.sp, color = Color(0xFF16A34A), fontWeight = FontWeight.Medium)
                                    } else if (isDoorlockUnlocked) {
                                        val decryptedPassword = remember(order.encryptedDoorlock) {
                                            if (!order.encryptedDoorlock.isNullOrBlank()) {
                                                com.example.forpetapp.security.DoorlockSecurityManager.decrypt(order.encryptedDoorlock)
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
                                        Text("※ 출동 중에만 암호 해제되며 안심 귀가 완료 시 클라우드에서 즉시 영구 파기(삭제)됩니다.", fontSize = 10.sp, color = Color.Gray)

                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                            TextButton(
                                                onClick = {
                                                    val updatedOrder = order.copy(encryptedDoorlock = null, doorlockPhotoUri = null, doorlockPurged = true)
                                                    driverOrders[index] = updatedOrder
                                                    PersistentStorageManager.saveBookingList(context, driverOrders, "DRIVER_ALL")
                                                    FirebaseSyncManager.purgeDoorlockFromCloud(order.id)
                                                    FirebaseSyncManager.syncOrderToCloud(updatedOrder)
                                                    Toast.makeText(context, "🗑️ 고객님의 자택 도어락 정보가 즉시 영구 파기(삭제)되었습니다.", Toast.LENGTH_SHORT).show()
                                                },
                                                contentPadding = PaddingValues(0.dp)
                                            ) {
                                                Text("🗑️ 도어락 정보 즉시 수동 파기", fontSize = 10.5.sp, color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    } else {
                                        Text("🔒 AES-256 금융급 암호화 보관 중 ('출입키 암호 해제' 클릭 시 확인 가능)", fontSize = 11.sp, color = Color.Gray)
                                    }
                                }
                            }

                            // 📍 동선 단계 실시간 업데이트 버튼
                            Text("📍 실시간 동선 상태 변경 스위치", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF0F172A))

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                listOf(
                                    "1. 픽업 출동 (운행 시작) 🚗",
                                    "2. 자택 도착 및 아이 안심 픽업 완료 🐶",
                                    "3. 병원 도착 및 진료 동행 접수 🏥",
                                    "4. 진료 완료 & 영수증/처방전 등록 🧾",
                                    "5. 귀가 이송 출발 🏠",
                                    "6. 안전 귀가 완료 (비번 자동 파기) 🎉"
                                ).forEach { statusStep ->
                                    val isSelected = order.status.contains(statusStep.take(2))
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = {
                                            if (statusStep.contains("2. 자택 도착")) {
                                                selectedOrderForHandOff = order
                                            } else if (statusStep.contains("4. 진료 완료 & 영수증")) {
                                                selectedOrderForReport = order
                                            } else if (statusStep.contains("6. 안전 귀가 완료")) {
                                                val updatedOrder = order.copy(
                                                    status = "6. 안전 귀가 완료 🎉",
                                                    isCompleted = true,
                                                    doorlockPurged = true,
                                                    encryptedDoorlock = null,
                                                    doorlockPhotoUri = null
                                                )
                                                driverOrders[index] = updatedOrder
                                                PersistentStorageManager.saveBookingList(context, driverOrders, "DRIVER_ALL")
                                                FirebaseSyncManager.updateOrderStatus(context, order.id, "6. 안전 귀가 완료 🎉", order.petName)
                                                FirebaseSyncManager.purgeDoorlockFromCloud(order.id)
                                                FirebaseSyncManager.syncOrderToCloud(updatedOrder)
                                                sendSystemPushNotification(context, "🎉 [발자국동행] 안전 귀가 완료 & 콜 마감", "[${order.petName}] 아이의 안심 이송이 완료되었습니다. 도어락 비번 등 개인정보가 100% 영구 파기되었으며 가드 바디캠이 종료되었습니다.")
                                                Toast.makeText(context, "🔒 안심 귀가 완료: 도어락 비번이 영구 파기되었으며 가드 바디캠이 자동 OFF 종료되었습니다.", Toast.LENGTH_LONG).show()
                                            } else {
                                                val updatedOrder = order.copy(status = statusStep)
                                                driverOrders[index] = updatedOrder
                                                PersistentStorageManager.saveBookingList(context, driverOrders, "DRIVER_ALL")
                                                FirebaseSyncManager.updateOrderStatus(context, order.id, statusStep, order.petName)
                                                FirebaseSyncManager.syncOrderToCloud(updatedOrder)

                                                if (statusStep.contains("1. 픽업 출동")) {
                                                    sendSystemPushNotification(context, "🚗 [발자국동행] 픽업 출동 출발 / 운행 시작", "[${order.petName}] 아이를 만나러 보호자님 댁으로 안심 발동 케어카가 출발했습니다.")
                                                    Toast.makeText(context, "🚗 픽업 출동 및 운행 시작 알림이 보호자님께 전송되었습니다.", Toast.LENGTH_SHORT).show()
                                                } else if (statusStep.contains("3. 병원 도착")) {
                                                    sendSystemPushNotification(context, "🏥 [발자국동행] 동물병원 안전 도착", "[${order.petName}] ${order.hospitalName}에 안전하게 도착하여 진료 동행 접수 중입니다.")
                                                    Toast.makeText(context, "🏥 병원 도착 알림이 보호자님께 전송되었습니다.", Toast.LENGTH_SHORT).show()
                                                } else if (statusStep.contains("5. 귀가 이송")) {
                                                    sendSystemPushNotification(context, "🏠 [발자국동행] 귀가 이송 출발", "[${order.petName}] 진료 및 처방약 수령을 마치고 안전하게 자택으로 귀가 이동 중입니다.")
                                                    Toast.makeText(context, "🏠 귀가 이송 출발 알림이 보호자님께 전송되었습니다.", Toast.LENGTH_SHORT).show()
                                                } else {
                                                    sendSystemPushNotification(context, "📹 [발자국동행] 바디캠 자동 가동 ON", "[${order.petName}] 아이 이송 중: 가드 바디캠 라이브 송출 가동 ON")
                                                    Toast.makeText(context, "📹 오더 수행 중: 바디캠 라이브 송출 가동 ON", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        },
                                        label = { Text(statusStep, fontSize = 11.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }

                            // ✍️ 안심 서명, 🗺️ 이동 지도, 💬 톡, 🧾 영수증/소견 버튼
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Button(
                                    onClick = { selectedOrderForHandOff = order },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B))
                                ) {
                                    Text("✍️ 서명", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Color.White)
                                }

                                Button(
                                    onClick = { selectedOrderForGpsMap = order },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                                ) {
                                    Text("🗺️ 지도", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                }

                                Button(
                                    onClick = { selectedOrderForChat = order },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                                ) {
                                    Text("💬 톡", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                }

                                Button(
                                    onClick = { selectedOrderForQuickNotify = order },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6366F1))
                                ) {
                                    Text("📱 알림", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Color.White)
                                }

                                Button(
                                    onClick = { selectedOrderForReport = order },
                                    modifier = Modifier.weight(1.3f),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                                ) {
                                    Text("🧾 영수증/소견", fontWeight = FontWeight.Bold, fontSize = 10.5.sp, color = Color.White)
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
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            GuardMapScreen()
        }
    } else if (currentGuardTab == 2) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            GuardMyPageTabScreen(
                guardName = "박찬헌 가드",
                driverOrders = driverOrders,
                onLogout = onLogout
            )
        }
    }
}

    // 실시간 GPS 지도 다이얼로그
    selectedOrderForGpsMap?.let { order ->
        LiveGpsMapDialog(booking = order, onDismiss = { selectedOrderForGpsMap = null })
    }

    // 보호자 톡 다이얼로그 (가드 화면)
    selectedOrderForChat?.let { order ->
        DriverChatDialog(booking = order, isGuardSide = true, onDismiss = { selectedOrderForChat = null })
    }

    // 수의사 진료 소견 및 정산 영수증/처방전 작성 팝업 (가드 전용)
    selectedOrderForReport?.let { order ->
        var doctorNoteText by remember { mutableStateOf(order.doctorNote) }
        var prescriptionText by remember { mutableStateOf(order.prescription) }

        val initialReceiptUri: Uri? = order.receiptImageUri?.let { try { it.toUri() } catch(_: Exception) { null } }
        var uploadedReceiptUri by remember { mutableStateOf(initialReceiptUri) }
        val initialPrescriptionUri: Uri? = order.prescriptionImageUri?.let { try { it.toUri() } catch(_: Exception) { null } }
        var uploadedPrescriptionUri by remember { mutableStateOf(initialPrescriptionUri) }

        val receiptPickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.GetContent()
        ) { uri -> if (uri != null) uploadedReceiptUri = uri }

        val prescriptionPickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.GetContent()
        ) { uri -> if (uri != null) uploadedPrescriptionUri = uri }

        AlertDialog(
            onDismissRequest = { selectedOrderForReport = null },
            title = {
                Text("📄 수의사 소견 및 영수증/처방전 업로드", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("환묘/환견: ${order.petName} (${order.hospitalName})", fontSize = 12.sp, color = Color.Gray)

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

                    // 1. 동물병원 영수증 촬영/첨부 버튼
                    Text("🧾 동물병원 정산 영수증 첨부 (보호자 펫보험 청구용)", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF0F172A))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { receiptPickerLauncher.launch("image/*") },
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("🧾 영수증 사진 촬영/선택", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        if (uploadedReceiptUri != null) {
                            Text("✓ 영수증 첨부됨", fontSize = 11.sp, color = Color(0xFF16A34A), fontWeight = FontWeight.Bold)
                        }
                    }

                    // 2. 처방전 / 약 봉투 촬영/첨부 버튼
                    Text("💊 처방전 / 약 사진 첨부", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF0F172A))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { prescriptionPickerLauncher.launch("image/*") },
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("💊 처방전 사진 촬영/선택", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        if (uploadedPrescriptionUri != null) {
                            Text("✓ 처방전 첨부됨", fontSize = 11.sp, color = Color(0xFF16A34A), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val currentReportOrder = selectedOrderForReport
                        if (currentReportOrder != null) {
                            val updatedOrder = currentReportOrder.copy(
                                status = "4. 진료 완료 & 수의사 리포트 전송 완료 🎉",
                                doctorNote = doctorNoteText.ifEmpty { "진료 결과 이상 소견 없이 건강한 상태입니다." },
                                prescription = prescriptionText.ifEmpty { "처방약 및 안심 홈케어 안내 전달 완료." },
                                receiptImageUri = uploadedReceiptUri?.toString() ?: currentReportOrder.receiptImageUri,
                                prescriptionImageUri = uploadedPrescriptionUri?.toString() ?: currentReportOrder.prescriptionImageUri,
                                isCompleted = true
                            )

                            // 1. 가드 대시보드 리스트 업데이트
                            val index = driverOrders.indexOfFirst { it.id == currentReportOrder.id }
                            if (index != -1) {
                                driverOrders[index] = updatedOrder
                            } else {
                                driverOrders.add(0, updatedOrder)
                            }

                            // 2. 디스크 저장소 저장 + 영수증/처방전 Firebase Storage 영구 업로드 및 Firestore 동기화!
                            PersistentStorageManager.saveBookingList(context, driverOrders, "DRIVER_ALL")
                            FirebaseSyncManager.uploadMedicalAssetsToStorageAndSync(context, updatedOrder) { syncedOrder, _ ->
                                val idx2 = driverOrders.indexOfFirst { it.id == syncedOrder.id }
                                if (idx2 != -1) driverOrders[idx2] = syncedOrder
                            }

                            // 3. 실시간 푸시 알림 발송
                            ForPetFirebaseMessagingService.sendLocalNotification(
                                context,
                                "📄 [발자국동행] 수의사 진료 리포트 & 영수증 도착!",
                                "[${currentReportOrder.petName}] 아이의 진료 리포트 및 영수증 사진이 전송되었습니다."
                            )

                            Toast.makeText(context, "📤 수의사 진료 리포트 및 영수증/처방전 사진이 클라우드에 영구 저장되었으며 보호자 앱으로 즉시 전송되었습니다!", Toast.LENGTH_LONG).show()
                            selectedOrderForReport = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                ) {
                    Text("리포트 전송 및 영구 저장 ➔", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedOrderForReport = null }) {
                    Text("취소")
                }
            }
        )
    }

    // ✍️ 2번: 현장 아이 안심 인계 '전자 서명' & OTP 안심 핀코드 인증 다이얼로그 호출
    selectedOrderForHandOff?.let { order ->
        PetHandOffSignatureDialog(
            booking = order,
            onConfirm = {
                val updatedStatus = "2. 자택 도착 및 아이 안심 픽업 완료 (서명 인증 됨) 🐶"
                val updatedOrder = order.copy(status = updatedStatus)
                val idx = driverOrders.indexOfFirst { it.id == order.id }
                if (idx != -1) {
                    driverOrders[idx] = updatedOrder
                }
                PersistentStorageManager.saveBookingList(context, driverOrders, "DRIVER_ALL")
                FirebaseSyncManager.updateOrderStatus(context, order.id, updatedStatus, order.petName)
                FirebaseSyncManager.syncOrderToCloud(updatedOrder)
                ForPetFirebaseMessagingService.sendLocalNotification(
                    context,
                    "✍️ [안심 인계 서명 완료] ${order.petName}",
                    "현장 전자 서명 인증이 완료되어 발동 케어카로 안전하게 탑승했습니다."
                )
                Toast.makeText(context, "✍️ '${order.petName}' 아이의 안심 인계 서명이 정상 등록되었습니다!", Toast.LENGTH_SHORT).show()
                selectedOrderForHandOff = null
            },
            onDismiss = { selectedOrderForHandOff = null }
        )
    }

    // 📱 5번: 가드 전용 '원터치 안심 문자 / 알림톡' 발송 다이얼로그 호출
    selectedOrderForQuickNotify?.let { order ->
        GuardQuickNotificationDialog(
            order = order,
            onDismiss = { selectedOrderForQuickNotify = null }
        )
    }

    // ❌ 배차 거절 사유 선택 다이얼로그 (거절 시 관리자 포털로 즉시 재배차 요청 동기화)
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
                            RadioButton(
                                selected = (chosenReason == reason),
                                onClick = { chosenReason = reason }
                            )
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
                        val idx = driverOrders.indexOfFirst { it.id == rejectOrder.id }
                        val updated = rejectOrder.copy(
                            dispatchStatus = "배차 거절",
                            status = "재배차 대기 (가드 거절)",
                            assignedGuardName = "",
                            dispatchRejectReason = finalReason
                        )
                        if (idx != -1) driverOrders[idx] = updated
                        PersistentStorageManager.saveBookingList(context, driverOrders, "DRIVER_ALL")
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
                TextButton(onClick = { selectedOrderForReject = null }) {
                    Text("취소")
                }
            }
        )
    }

    if (showGuardEarningsDialog) {
        GuardEarningsDialog(
            guardName = activeGuardName,
            driverOrders = driverOrders,
            onDismiss = { showGuardEarningsDialog = false }
        )
    }
}

// 📱 가드 전용 '원터치 안심 문자 / 알림톡' 발송 팝업
@Composable
fun GuardQuickNotificationDialog(
    order: BookingItem,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val phone = remember(order.ownerName) {
        val regex = Regex("""010[- ]?\d{4}[- ]?\d{4}""")
        regex.find(order.ownerName)?.value?.replace("-", "")?.replace(" ", "") ?: "01012345678"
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
                Text("수신: ${order.ownerName} ($phone)", fontSize = 11.sp, color = Color(0xFF0284C7))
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
                                            timestamp = java.text.SimpleDateFormat("a hh:mm", java.util.Locale.KOREA).format(java.util.Date())
                                        )
                                        com.example.forpetapp.data.firebase.FirebaseSyncManager.sendChatMessage(order.id, chatMsg)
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

@Composable
fun GuardMapScreen() {
    val context = LocalContext.current
    val pref = remember { context.getSharedPreferences("BaljagukAppDiskPrefs", android.content.Context.MODE_PRIVATE) }
    val carLat = remember {
        pref.getString("guard_last_lat", null)?.toDoubleOrNull() ?: 35.0830000
    }
    val carLng = remember {
        pref.getString("guard_last_lng", null)?.toDoubleOrNull() ?: 128.8950000
    }

    var webViewRef by remember { mutableStateOf<android.webkit.WebView?>(null) }
    var selectedLocationKey by remember { mutableStateOf("all") }

    // 🛡️ 컴포저블 이탈 시 WebView 메모리 해제 및 백그라운드 렌더러 크래시 100% 방지
    DisposableEffect(Unit) {
        onDispose {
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
        // 관제 헤더 카드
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
                    Text("🗺️ 가드 전용 4대 병원 실시간 관제 지도", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 15.sp)
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFF10B981)
                    ) {
                        Text("🟢 관리자 지도 100% 연동", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                    }
                }
                Text("관리자 PC 관제 포털과 동일한 Google Maps HD 타일 및 4대 거점 동물병원 실시간 좌표가 동기화됩니다.", fontSize = 11.sp, color = Color(0xFF94A3B8))
            }
        }

        // 빠른 핀 이동 선택 칩
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = (selectedLocationKey == "car"),
                onClick = {
                    selectedLocationKey = "car"
                    try {
                        webViewRef?.evaluateJavascript("focusLocation('car');", null)
                    } catch (_: Exception) {}
                },
                label = { Text("🚙 발동 케어카", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            )
            FilterChip(
                selected = (selectedLocationKey == "hosp1"),
                onClick = {
                    selectedLocationKey = "hosp1"
                    try {
                        webViewRef?.evaluateJavascript("focusLocation('hosp1');", null)
                    } catch (_: Exception) {}
                },
                label = { Text("🏥 덕천 동행", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            )
            FilterChip(
                selected = (selectedLocationKey == "hosp2"),
                onClick = {
                    selectedLocationKey = "hosp2"
                    try {
                        webViewRef?.evaluateJavascript("focusLocation('hosp2');", null)
                    } catch (_: Exception) {}
                },
                label = { Text("🏥 연산 연산", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            )
            FilterChip(
                selected = (selectedLocationKey == "hosp3"),
                onClick = {
                    selectedLocationKey = "hosp3"
                    try {
                        webViewRef?.evaluateJavascript("focusLocation('hosp3');", null)
                    } catch (_: Exception) {}
                },
                label = { Text("🏥 하단 이솔", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            )
            FilterChip(
                selected = (selectedLocationKey == "hosp4"),
                onClick = {
                    selectedLocationKey = "hosp4"
                    try {
                        webViewRef?.evaluateJavascript("focusLocation('hosp4');", null)
                    } catch (_: Exception) {}
                },
                label = { Text("🏥 하단오거리", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            )
            FilterChip(
                selected = (selectedLocationKey == "hosp5"),
                onClick = {
                    selectedLocationKey = "hosp5"
                    try {
                        webViewRef?.evaluateJavascript("focusLocation('hosp5');", null)
                    } catch (_: Exception) {}
                },
                label = { Text("🏥 명지 이로운", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            )
            FilterChip(
                selected = (selectedLocationKey == "hosp6"),
                onClick = {
                    selectedLocationKey = "hosp6"
                    try {
                        webViewRef?.evaluateJavascript("focusLocation('hosp6');", null)
                    } catch (_: Exception) {}
                },
                label = { Text("🏥 양산 에스", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            )
            FilterChip(
                selected = (selectedLocationKey == "hosp7"),
                onClick = {
                    selectedLocationKey = "hosp7"
                    try {
                        webViewRef?.evaluateJavascript("focusLocation('hosp7');", null)
                    } catch (_: Exception) {}
                },
                label = { Text("🏥 양산 힐스", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            )
            FilterChip(
                selected = (selectedLocationKey == "hosp8"),
                onClick = {
                    selectedLocationKey = "hosp8"
                    try {
                        webViewRef?.evaluateJavascript("focusLocation('hosp8');", null)
                    } catch (_: Exception) {}
                },
                label = { Text("🏥 동래 리본", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            )
            FilterChip(
                selected = (selectedLocationKey == "all"),
                onClick = {
                    selectedLocationKey = "all"
                    try {
                        webViewRef?.evaluateJavascript("focusLocation('all');", null)
                    } catch (_: Exception) {}
                },
                label = { Text("🗺️ 전체 보기", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            )
        }

        // 고화질 실시간 관제 구글 지도 뷰어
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
                        settings.allowContentAccess = true
                        @Suppress("DEPRECATION")
                        settings.allowFileAccessFromFileURLs = true
                        @Suppress("DEPRECATION")
                        settings.allowUniversalAccessFromFileURLs = true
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
                            // 🛡️ 크로미움 렌더러 프로세스 비정상 종료 시 앱 전체 튕김 100% 방어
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

                            override fun shouldOverrideUrlLoading(view: android.webkit.WebView?, request: android.webkit.WebResourceRequest?): Boolean {
                                val url = request?.url?.toString() ?: return false
                                if (url.startsWith("tel:")) {
                                    try {
                                        val dialIntent = Intent(Intent.ACTION_DIAL, url.toUri())
                                        ctx.startActivity(dialIntent)
                                    } catch (_: Exception) {
                                        Toast.makeText(ctx, "전화 앱을 열 수 없습니다.", Toast.LENGTH_SHORT).show()
                                    }
                                    return true
                                }
                                return false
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
