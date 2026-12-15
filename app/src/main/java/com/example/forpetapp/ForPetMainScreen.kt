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
import com.example.forpetapp.data.PetHealthExtrasStore
import com.example.forpetapp.data.firebase.AdminOpsSyncManager
import com.example.forpetapp.data.firebase.FirebaseSyncManager
import com.example.forpetapp.data.model.*
import com.example.forpetapp.service.ForPetFirebaseMessagingService
import com.example.forpetapp.ui.components.BookingQuickActionsBar
import com.example.forpetapp.ui.components.NearbyHospitalsDistanceDialog
import com.example.forpetapp.ui.components.PetWeightChartAndTimelineDialog
import com.example.forpetapp.ui.components.PreDispatchBookingEditDialog
import com.example.forpetapp.util.AuthSecurityHelper
import com.example.forpetapp.util.ReportShareHelper
import com.example.forpetapp.widget.ForPetAppWidgetProvider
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForPetMainScreen(
    isAdminUser: Boolean = false,
    isLargeFontMode: Boolean = false,
    showPetSetupOnSignUp: Boolean = false,
    initialTab: Int = 0,
    widgetLaunchNonce: Int = 0,
    onToggleLargeFontMode: (Boolean) -> Unit = {},
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(initialTab) }
    var backPressedTime by remember { mutableLongStateOf(0L) }
    var showWelcomePetSetupDialog by remember(showPetSetupOnSignUp) { mutableStateOf(showPetSetupOnSignUp) }
    var quickBookingPrefill by remember { mutableStateOf<com.example.forpetapp.data.model.QuickBookingPrefill?>(null) }

    // 📱 #9 홈 화면 위젯 탭 시 즉시 [예약/실시간 추적] 탭으로 이동
    LaunchedEffect(widgetLaunchNonce) {
        if (widgetLaunchNonce > 0) {
            selectedTab = 1
        }
    }

    // 🗺️ 관리자가 수동 수정한 동물병원 핀 좌표 Firestore 실시간 클라우드 수신
    DisposableEffect(Unit) {
        val pinListener = com.example.forpetapp.data.firebase.FirebaseSyncManager.listenToHospitalPinCoords { coords ->
            PersistentStorageManager.updateCustomPinCoords(coords)
        }
        onDispose {
            pinListener?.remove()
        }
    }

    // 🔙 서브 탭(1: 예약, 2: 케어기록, 3: 마이페이지)에서 뒤로가기 누르면 홈 탭(0)으로 복귀
    BackHandler(enabled = (selectedTab != 0)) {
        selectedTab = 0
    }

    // 🚪 홈 탭(0)에서 뒤로가기 누르면 2초 이내 2회 터치 시 앱 정상 종료 안내
    BackHandler(enabled = (selectedTab == 0)) {
        val now = System.currentTimeMillis()
        if (now - backPressedTime < 2000L) {
            (context as? Activity)?.finish()
        } else {
            backPressedTime = now
            Toast.makeText(context, "뒤로가기 버튼을 한 번 더 누르면 종료됩니다.", Toast.LENGTH_SHORT).show()
        }
    }

    val currentUserId = remember { PersistentStorageManager.loadUserId(context) }
    val currentUserEmail = remember { PersistentStorageManager.loadUserEmail(context) }
    var userPoints by remember(currentUserId) { mutableIntStateOf(PersistentStorageManager.loadUserPoints(context, 1000, currentUserId)) }

    // 디스크 파일(SharedPreferences)에서 영구 정보 초기화 로드 (샘플 하드코딩 기본값 제거)
    var userNickname by remember { mutableStateOf(PersistentStorageManager.loadUserNickname(context, "발자국동행보호자")) }
    var userPhone by remember { mutableStateOf(PersistentStorageManager.loadUserPhone(context, "")) }
    var userAddress by remember { mutableStateOf(PersistentStorageManager.loadUserAddress(context, "")) }
    var userDetailAddress by remember { mutableStateOf(PersistentStorageManager.loadUserDetailAddress(context, "")) }
    var savedRegisteredCard by remember { mutableStateOf(PersistentStorageManager.loadRegisteredCard(context)) }
    var userProfileImage by remember { mutableStateOf(PersistentStorageManager.loadUserProfileImage(context)) }

    // 반려동물 프로필 정보 디스크 파일 초기화 로드
    val initialPetUri: Uri? = PersistentStorageManager.loadPetImageUri(context)?.let { try { it.toUri() } catch (_: Exception) { null } }
    var savedPetImageUri by remember { mutableStateOf(initialPetUri) }
    var savedPetSpecies by remember { mutableStateOf(PersistentStorageManager.loadPetSpecies(context, "강아지")) }
    var savedPetName by remember { mutableStateOf(PersistentStorageManager.loadPetName(context, "초코")) }
    var savedOwnerRealName by remember { mutableStateOf(PersistentStorageManager.loadOwnerRealName(context, "")) }
    var savedPetType by remember { mutableStateOf(PersistentStorageManager.loadPetType(context, "말티즈")) }
    var savedGender by remember { mutableStateOf(PersistentStorageManager.loadPetGender(context, "남아")) }
    var savedIsNeutered by remember { mutableStateOf(PersistentStorageManager.loadPetNeutered(context, true)) }
    var savedPetWeight by remember { mutableStateOf(PersistentStorageManager.loadPetWeight(context, "4.5")) }
    var savedPetHospital by remember { mutableStateOf(PersistentStorageManager.loadPetHospital(context, "명지24시온누리메디컬센터")) }
    var savedPetSymptoms by remember { mutableStateOf(PersistentStorageManager.loadPetSymptoms(context, "")) }
    var savedBirthMillis by remember { mutableStateOf(PersistentStorageManager.loadPetBirthMillis(context)) }
    val userReferralCode = remember { "K7TB94" }

    // 스마트 업그레이드 다이얼로그 상태 (#4 예약수정, #6 주변병원, #7 체중그래프/타임라인, #8 안심톡)
    var editingBooking by remember { mutableStateOf<BookingItem?>(null) }
    var showNearbyHospitalsDialog by remember { mutableStateOf(false) }
    var showWeightTimelineDialog by remember { mutableStateOf(false) }
    var activeChatBooking by remember { mutableStateOf<BookingItem?>(null) }
    var unreadChatCountByOrder by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var driverMsgCountByOrder by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var latestUnreadBanner by remember { mutableStateOf<Pair<BookingItem, ChatMessage>?>(null) }

    if (showWelcomePetSetupDialog) {
        AlertDialog(
            onDismissRequest = { showWelcomePetSetupDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("🎉", fontSize = 22.sp)
                    Text("회원가입을 환영합니다!", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color(0xFF0F172A))
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("🎁 신규 가입 웰컴 1,000 포인트 적립 완료!", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFFD97706))
                    Text("원활한 1:1 방문 케어 서비스 이용 및 맞춤 혜택을 위해 [마이페이지 ➔ 내 반려동물 설정]에서 우리 아이의 프로필을 등록해 보세요 🐾", fontSize = 12.5.sp, color = Color(0xFF334155), lineHeight = 18.sp)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showWelcomePetSetupDialog = false
                        selectedTab = 3
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("🐾 내 반려동물 설정하러 가기", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { showWelcomePetSetupDialog = false }) {
                    Text("나중에 하기", color = Color.Gray, fontSize = 12.sp)
                }
            }
        )
    }

    val bookingList = remember(currentUserId) {
        mutableStateListOf<BookingItem>().apply {
            addAll(PersistentStorageManager.loadBookingList(context, currentUserId))
        }
    }

    val activeOrder = bookingList.firstOrNull { order ->
        !order.isCompleted && (
            order.status.contains("출동") ||
            order.status.contains("이동") ||
            order.status.contains("픽업") ||
            order.status.contains("병원") ||
            order.status.contains("진료") ||
            order.status.contains("운행") ||
            order.status.contains("배차 완료")
        )
    }

    // ☁️ 실시간 Cloud Firestore 오더 동기화 리스너 (보호자 화면 실시간 연동 - 본인 계정 오더만 필터링 + #9 홈 위젯 자동 갱신)
    DisposableEffect(currentUserId) {
        val listenerReg = com.example.forpetapp.data.firebase.FirebaseSyncManager.listenToCloudOrders { cloudOrders ->
            val myOrders = cloudOrders.filter { order ->
                val matchesUserId = currentUserId.isNotBlank() && order.userId.isNotBlank() && order.userId == currentUserId
                val matchesEmail = currentUserEmail.isNotBlank() && order.userEmail.isNotBlank() && order.userEmail.equals(currentUserEmail, ignoreCase = true)
                val matchesPhone = userPhone.isNotBlank() && order.ownerPhone.isNotBlank() && order.ownerPhone == userPhone

                if (order.userId.isNotBlank() || order.userEmail.isNotBlank()) {
                    matchesUserId || matchesEmail
                } else if (order.ownerPhone.isNotBlank() && userPhone.isNotBlank()) {
                    matchesPhone
                } else {
                    val matchesNick = userNickname.isNotBlank() && order.ownerName.isNotBlank() &&
                            userNickname != "발자국동행보호자" && userNickname != "보호자" && userNickname != "홍길동" &&
                            order.ownerName == userNickname
                    matchesPhone || matchesNick
                }
            }

            // 이전 상태와 비교하여 가드가 상태를 변경했으면 보호자에게 실시간 상단 푸시 알림 트리거
            myOrders.forEach { newOrder ->
                val prevOrder = bookingList.firstOrNull { it.id == newOrder.id }
                if (prevOrder != null && prevOrder.status != newOrder.status) {
                    sendSystemPushNotification(
                        context,
                        "🐾 [발자국동행 케어 현황] ${newOrder.petName}",
                        newOrder.status
                    )
                }
            }

            bookingList.clear()
            bookingList.addAll(myOrders)
            PersistentStorageManager.saveBookingList(context, myOrders, currentUserId)
            // 📱 #9 Firestore 실시간 오더 변동 시 스마트폰 홈 화면 위젯 자동 갱신
            try {
                ForPetAppWidgetProvider.updateAllWidgets(context)
            } catch (_: Exception) {}
        }
        onDispose {
            listenerReg?.remove()
        }
    }

    // 💬 #8 1:1 안심톡 실시간 안 읽은 메시지 카운트 & 상단 인앱 배너 감시
    val monitoredOrderIdsKey = bookingList
        .filter { !it.isCompleted }
        .ifEmpty { bookingList.take(3) }
        .joinToString(",") { it.id }

    DisposableEffect(monitoredOrderIdsKey) {
        val ids = monitoredOrderIdsKey.split(",").filter { it.isNotBlank() }
        val regs = AdminOpsSyncManager.listenToMultipleOrderChats(ids) { orderId, msgs ->
            val driverMsgs = msgs.filter { it.isDriver }
            val currentCount = driverMsgs.size
            driverMsgCountByOrder = driverMsgCountByOrder + (orderId to currentCount)

            if (activeChatBooking?.id == orderId) {
                PetHealthExtrasStore.markOrderChatRead(context, orderId, currentCount)
                unreadChatCountByOrder = unreadChatCountByOrder + (orderId to 0)
            } else {
                val lastRead = PetHealthExtrasStore.getLastReadDriverMsgCount(context, orderId)
                val unread = PetHealthExtrasStore.computeUnreadCount(lastRead, currentCount)
                val prevUnread = unreadChatCountByOrder[orderId] ?: 0
                unreadChatCountByOrder = unreadChatCountByOrder + (orderId to unread)

                if (unread > 0 && unread > prevUnread) {
                    val lastMsg = driverMsgs.lastOrNull()
                    val order = bookingList.firstOrNull { it.id == orderId }
                    if (lastMsg != null && order != null) {
                        latestUnreadBanner = order to lastMsg
                    }
                }
            }
        }
        onDispose {
            regs.forEach { it.remove() }
        }
    }

    val totalUnreadChats = unreadChatCountByOrder.values.sum()

    fun openOrderChat(booking: BookingItem) {
        val cnt = driverMsgCountByOrder[booking.id] ?: 0
        PetHealthExtrasStore.markOrderChatRead(context, booking.id, cnt)
        unreadChatCountByOrder = unreadChatCountByOrder + (booking.id to 0)
        if (latestUnreadBanner?.first?.id == booking.id) {
            latestUnreadBanner = null
        }
        activeChatBooking = booking
    }

    var locationStatusText by remember { mutableStateOf("📍 실제 GPS 위치 확인 중...") }
    var showNotificationCenter by remember { mutableStateOf(false) }
    var showDisplaySettingsDialog by remember { mutableStateOf(false) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val fineGranted = permissions[android.Manifest.permission.ACCESS_FINE_LOCATION] ?: false
        val coarseGranted = permissions[android.Manifest.permission.ACCESS_COARSE_LOCATION] ?: false
        if (fineGranted || coarseGranted) {
            fetchRealDeviceLocation(context) { realAddr ->
                locationStatusText = realAddr
            }
            Toast.makeText(context, "📍 실제 스마트폰 GPS 위치 연결이 완료되었습니다!", Toast.LENGTH_SHORT).show()
        } else {
            locationStatusText = "📍 위치 권한 미허용 (GPS 꺼짐)"
            Toast.makeText(context, "위치 권한을 허용하시면 실제 위치 기반 제휴병원 안내 및 발동 케어카 배차가 원활합니다.", Toast.LENGTH_LONG).show()
        }
    }

    DisposableEffect(currentUserId) {
        val pointListener = if (currentUserId.isNotBlank()) {
            com.example.forpetapp.data.firebase.FirebaseSyncManager.listenToCurrentUserPointsRealtime(context, currentUserId) { updatedCloudPts ->
                userPoints = updatedCloudPts
            }
        } else null
        onDispose {
            pointListener?.remove()
        }
    }

    LaunchedEffect(Unit) {
        if (currentUserId.isNotBlank()) {
            com.example.forpetapp.data.firebase.FirebaseSyncManager.restoreUserExtendedDataFromCloud(context, currentUserId) {
                userPoints = PersistentStorageManager.loadUserPoints(context, 1000, currentUserId)
            }
            AdminOpsSyncManager.restoreWeightRecordsFromCloud(context, currentUserId)
        }
        Toast.makeText(context, "📍 [발자국동행] 어플 실행 - 필수 스마트폰 GPS 위치 권한 확인 중...", Toast.LENGTH_SHORT).show()
        locationPermissionLauncher.launch(
            arrayOf(
                android.Manifest.permission.ACCESS_FINE_LOCATION,
                android.Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
        fetchRealDeviceLocation(context) { realAddr ->
            locationStatusText = realAddr
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (selectedTab == 0) {
                                AdaptiveAppIcon(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                )
                                Column {
                                    Text(
                                        "발자국동행",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 17.sp,
                                        color = Color(0xFF0F172A)
                                    )
                                    Text(
                                        "반려동물과 함께 걷는 따뜻한 길 🐾",
                                        fontSize = 10.5.sp,
                                        color = Color(0xFFEA580C),
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                }
                            } else {
                                Text(
                                    when(selectedTab) {
                                        1 -> "📅 예약 내역"
                                        2 -> "🐾 내 반려동물"
                                        else -> "👤 마이페이지"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    color = Color(0xFF0F172A)
                                )
                            }
                        }
                        Text(
                            text = locationStatusText,
                            fontSize = 10.sp,
                            color = Color(0xFF0284C7),
                            fontWeight = FontWeight.Medium
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showDisplaySettingsDialog = true }) {
                        Text("🔤", fontSize = 16.sp)
                    }
                    IconButton(onClick = { showNotificationCenter = true }) {
                        Text("🔔", fontSize = 16.sp)
                    }
                    TextButton(onClick = onLogout) {
                        Text("로그아웃", color = Color.Red, fontSize = 13.sp)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFFEFE5D5)
                )
            )
        },
        bottomBar = {
            Surface(
                color = Color(0xFFEFE5D5),
                shadowElevation = 8.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .height(60.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.clickable { selectedTab = 0 }.padding(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("🏠", fontSize = 18.sp)
                        Text(
                            "홈",
                            fontSize = 11.sp,
                            color = if (selectedTab == 0) Color(0xFF0284C7) else Color(0xFF64748B),
                            fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                    Column(
                        modifier = Modifier.clickable { selectedTab = 1 }.padding(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(contentAlignment = Alignment.TopEnd) {
                            Text("📅", fontSize = 18.sp, modifier = Modifier.padding(horizontal = 6.dp))
                            if (totalUnreadChats > 0) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0xFFDC2626),
                                    modifier = Modifier.defaultMinSize(minWidth = 16.dp, minHeight = 16.dp)
                                ) {
                                    Text(
                                        text = if (totalUnreadChats > 9) "9+" else totalUnreadChats.toString(),
                                        color = Color.White,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(horizontal = 3.dp, vertical = 0.5.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            "예약",
                            fontSize = 11.sp,
                            color = if (selectedTab == 1) Color(0xFF0284C7) else Color(0xFF64748B),
                            fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                    Column(
                        modifier = Modifier.clickable { selectedTab = 2 }.padding(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("🐾", fontSize = 18.sp)
                        Text(
                            "내 반려동물",
                            fontSize = 11.sp,
                            color = if (selectedTab == 2) Color(0xFF0284C7) else Color(0xFF64748B),
                            fontWeight = if (selectedTab == 2) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                    Column(
                        modifier = Modifier.clickable { selectedTab = 3 }.padding(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("👤", fontSize = 18.sp)
                        Text(
                            "마이페이지",
                            fontSize = 11.sp,
                            color = if (selectedTab == 3) Color(0xFF0284C7) else Color(0xFF64748B),
                            fontWeight = if (selectedTab == 3) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(Color(0xFFEFE5D5))
        ) {
            // 💬 #8 실시간 1:1 안심톡 새 메시지 인앱 알림 배너 (터치 시 즉시 안심톡 열기)
            latestUnreadBanner?.let { (bannerOrder, bannerMsg) ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .clickable { openOrderChat(bannerOrder) },
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF0F172A),
                    border = BorderStroke(1.2.dp, Color(0xFF38BDF8)),
                    shadowElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("💬", fontSize = 18.sp)
                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    "${bannerMsg.senderName} • 새 안심톡 도착",
                                    color = Color(0xFF38BDF8),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 11.5.sp
                                )
                                Text(
                                    bannerMsg.messageText.ifBlank { "📷 새로운 현장 케어 사진을 보냈습니다." },
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        TextButton(onClick = { latestUnreadBanner = null }) {
                            Text("닫기", color = Color(0xFF94A3B8), fontSize = 11.sp)
                        }
                    }
                }
            }

            // 🚨 운행/이송 중 실시간 가드 직통 긴급 통화 배너 (#10 동적 담당 가드 연락처 매칭)
            if (activeOrder != null) {
                val assignedGuardProfile = remember(activeOrder.assignedGuardName, activeOrder.vehicleInfo) {
                    AuthSecurityHelper.resolveGuardForBooking(activeOrder.assignedGuardName, activeOrder.vehicleInfo)
                }
                val dialDigits = assignedGuardProfile.phone.filter { it.isDigit() }.ifBlank {
                    AuthSecurityHelper.OFFICIAL_SUPPORT_PHONE.filter { it.isDigit() }
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .clickable {
                            try {
                                val intent = Intent(Intent.ACTION_DIAL, "tel:$dialDigits".toUri())
                                context.startActivity(intent)
                            } catch (_: Exception) {
                                Toast.makeText(context, "전화 앱을 열 수 없습니다. (${assignedGuardProfile.phone})", Toast.LENGTH_SHORT).show()
                            }
                        },
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFEF2F2),
                    border = BorderStroke(1.2.dp, Color(0xFFEF4444)),
                    shadowElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("🚗", fontSize = 20.sp)
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text("아이 안심 이송 • 케어 진행 중", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = Color(0xFF991B1B))
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = Color(0xFFDC2626)
                                    ) {
                                        Text(
                                            activeOrder.status,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                Text(
                                    "${activeOrder.petName} • ${assignedGuardProfile.name} 직통 전화 연결",
                                    fontSize = 11.sp,
                                    color = Color(0xFFB91C1C),
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                LivePickupCountdownTimer()
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFDC2626)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("📞", fontSize = 12.sp)
                                Text("가드 직통", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                    }
                }
            }

            // 📍 #6 & ⚖️ #7 홈/반려동물 탭 상단 스마트 퀵 바
            if (selectedTab == 0 || selectedTab == 2) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        modifier = Modifier.clickable { showNearbyHospitalsDialog = true },
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFFFFF7ED),
                        border = BorderStroke(1.dp, Color(0xFFFDBA74))
                    ) {
                        Text(
                            "📍 내 주변 114 병원 거리순",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFC2410C),
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                        )
                    }
                    Surface(
                        modifier = Modifier.clickable { showWeightTimelineDialog = true },
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFFE0F2FE),
                        border = BorderStroke(1.dp, Color(0xFF7DD3FC))
                    ) {
                        Text(
                            "⚖️ ${savedPetName} 체중 그래프 & 진료 타임라인",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0369A1),
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // ⚡ #4/#5/#8 예약 탭 상단 빠른 실행 허브 (배차 전 예약 수정 · 펫보험 원클릭 묶음 · 1:1 안심톡)
            if (selectedTab == 1 && bookingList.isNotEmpty()) {
                BookingQuickActionsBar(
                    bookingList = bookingList,
                    unreadChatCountByOrder = unreadChatCountByOrder,
                    onEditBooking = { editingBooking = it },
                    onOpenChat = { openOrderChat(it) },
                    onOpenNearbyHospitals = { showNearbyHospitalsDialog = true }
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (selectedTab) {
                0 -> HomeScreenContent(
                    isAdminUser = isAdminUser,
                    userPoints = userPoints,
                    onUpdatePoints = {
                        userPoints = it
                        PersistentStorageManager.saveUserPoints(context, it, currentUserId)
                        com.example.forpetapp.data.firebase.FirebaseSyncManager.syncUserProfileToCloud(
                            userId = currentUserId,
                            name = userNickname,
                            phone = userPhone,
                            email = currentUserEmail,
                            provider = PersistentStorageManager.loadUserProvider(context),
                            address = userAddress,
                            detailAddress = userDetailAddress,
                            points = it,
                            petSummary = "$savedPetName ($savedPetType, ${savedPetWeight}kg)"
                        )
                    },
                    userReferralCode = userReferralCode,
                    userNickname = userNickname,
                    userPhone = userPhone,
                    initialAddress = userAddress,
                    initialDetailAddress = userDetailAddress,
                    currentGpsLocation = locationStatusText,
                    quickBookingPrefill = quickBookingPrefill,
                    onConsumeQuickBookingPrefill = { quickBookingPrefill = null },
                    onAddBooking = { newBooking ->
                        bookingList.add(0, newBooking)
                        PersistentStorageManager.saveBookingList(context, bookingList, currentUserId)
                        try {
                            ForPetAppWidgetProvider.updateAllWidgets(context)
                        } catch (_: Exception) {}
                    },
                    onNavigateToBookingTab = { selectedTab = 1 }
                )
                1 -> BookingHistoryScreen(
                    bookingList = bookingList,
                    onNavigateToHome = { selectedTab = 0 },
                    onOneSecondRebook = { booking ->
                        quickBookingPrefill = com.example.forpetapp.data.model.QuickBookingPrefill(
                            hospitalName = booking.hospitalName,
                            pickupAddress = booking.pickupAddress.ifBlank { userAddress },
                            pickupDetailAddress = if (booking.pickupAddress.isBlank()) userDetailAddress else "",
                            symptomNote = booking.symptomNote,
                            trimType = "📅 예약 진료 (예약 O)",
                            bannerMessage = "⚡ [${booking.hospitalName}] 이전 예약 정보로 1초 자동 입력되었습니다!"
                        )
                        selectedTab = 0
                    },
                    onRebookTwoWeeksLater = { booking ->
                        val cal = java.util.Calendar.getInstance()
                        cal.add(java.util.Calendar.DAY_OF_YEAR, 14)
                        val twoWeeksLaterStr = java.text.SimpleDateFormat("yyyy년 MM월 dd일", java.util.Locale.KOREAN).format(cal.time)
                        quickBookingPrefill = com.example.forpetapp.data.model.QuickBookingPrefill(
                            hospitalName = booking.hospitalName,
                            pickupAddress = booking.pickupAddress.ifBlank { userAddress },
                            pickupDetailAddress = if (booking.pickupAddress.isBlank()) userDetailAddress else "",
                            symptomNote = "📅 [2주 뒤 재진 예약: $twoWeeksLaterStr] ${booking.symptomNote}",
                            trimType = "📅 예약 진료 (예약 O)",
                            bannerMessage = "📅 2주 뒤($twoWeeksLaterStr) [${booking.hospitalName}] 재진 예약 정보 자동 세팅 완료!"
                        )
                        selectedTab = 0
                    },
                    onDeleteBooking = { targetBooking ->
                        bookingList.removeAll { it.id == targetBooking.id }
                        PersistentStorageManager.saveBookingList(context, bookingList, currentUserId)
                        com.example.forpetapp.data.firebase.FirebaseSyncManager.deleteOrderFromCloud(targetBooking.id)
                        try {
                            ForPetAppWidgetProvider.updateAllWidgets(context)
                        } catch (_: Exception) {}

                        // 💰 포인트 자동 환불 처리 (예약 시 차감된 포인트 전액 즉시 복원)
                        val refundPoints = com.example.forpetapp.domain.BookingPricingEngine.calculateRefundPoints(
                            usedPoints = targetBooking.usedPoints,
                            symptomNote = targetBooking.symptomNote
                        )

                        if (refundPoints > 0) {
                            val restoredPoints = userPoints + refundPoints
                            userPoints = restoredPoints
                            PersistentStorageManager.saveUserPoints(context, restoredPoints, currentUserId)
                            PersistentStorageManager.recordPointTransaction(
                                context = context,
                                title = "🔄 [예약 취소 환불] ${targetBooking.petName} 예약 사용 포인트 전액 환원",
                                amount = refundPoints,
                                isEarned = true,
                                customStatusText = "예약 취소 환불 완료 (복원 후: ${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(restoredPoints)}P)",
                                userId = currentUserId
                            )
                            com.example.forpetapp.data.firebase.FirebaseSyncManager.syncUserProfileToCloud(
                                userId = currentUserId,
                                name = userNickname,
                                phone = userPhone,
                                email = currentUserEmail,
                                provider = PersistentStorageManager.loadUserProvider(context),
                                address = userAddress,
                                detailAddress = userDetailAddress,
                                points = restoredPoints
                            )
                        }

                        // 🎟️ 사용된 쿠폰 복원 (다시 사용할 수 있도록 isUsed = false)
                        if (!targetBooking.couponId.isNullOrBlank()) {
                            try {
                                val allCoupons = PersistentStorageManager.loadCouponList(context)
                                val restoredCoupons = allCoupons.map { c ->
                                    if (c.id == targetBooking.couponId) c.copy(isUsed = false) else c
                                }
                                PersistentStorageManager.saveCouponList(context, restoredCoupons)
                            } catch (_: Exception) {}
                        }

                        val pointMsg = if (refundPoints > 0) " (사용 포인트 ${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(refundPoints)}P 즉시 전액 환원)" else ""
                        Toast.makeText(context, "🗑️ [${targetBooking.petName}] 예약이 취소되었습니다. (가결제 자동 승인 취소)$pointMsg", Toast.LENGTH_LONG).show()
                    }
                )
                2 -> MyPetDetailScreen(
                    savedImageUri = savedPetImageUri,
                    savedPetSpecies = savedPetSpecies,
                    savedPetName = savedPetName,
                    savedOwnerRealName = savedOwnerRealName,
                    savedPetType = savedPetType,
                    savedGender = savedGender,
                    savedIsNeutered = savedIsNeutered,
                    savedPetWeight = savedPetWeight,
                    savedPetHospital = savedPetHospital,
                    savedPetSymptoms = savedPetSymptoms,
                    savedBirthMillis = savedBirthMillis,
                    onSavePetProfile = { imageUri, species, name, owner, type, gender, neutered, weight, hospital, symptoms, birthMillis ->
                        savedPetImageUri = imageUri
                        savedPetSpecies = species
                        savedPetName = name
                        savedOwnerRealName = owner
                        savedPetType = type
                        savedGender = gender
                        savedIsNeutered = neutered
                        savedPetWeight = weight
                        savedPetHospital = hospital
                        savedPetSymptoms = symptoms
                        savedBirthMillis = birthMillis

                        // 디스크 파일(SharedPreferences)에 영구 보존
                        PersistentStorageManager.savePetProfile(
                            context = context,
                            imageUriStr = imageUri?.toString(),
                            species = species,
                            name = name,
                            owner = owner,
                            type = type,
                            gender = gender,
                            neutered = neutered,
                            weight = weight,
                            hospital = hospital,
                            symptoms = symptoms,
                            birthMillis = birthMillis
                        )

                        // ☁️ Cloud Firestore 및 홈페이지(관리자 포털)에 반려동물 프로필 즉시 동기화
                        com.example.forpetapp.data.firebase.FirebaseSyncManager.syncUserProfileToCloud(
                            userId = currentUserId,
                            name = userNickname,
                            phone = userPhone,
                            email = currentUserEmail,
                            provider = PersistentStorageManager.loadUserProvider(context),
                            address = userAddress,
                            detailAddress = userDetailAddress,
                            points = userPoints,
                            petSummary = "$name ($type, ${weight}kg)"
                        )
                    }
                )
                3 -> MyPageScreen(
                    isAdminUser = isAdminUser,
                    userPoints = userPoints,
                    onUpdatePoints = {
                        userPoints = it
                        PersistentStorageManager.saveUserPoints(context, it, currentUserId)
                        com.example.forpetapp.data.firebase.FirebaseSyncManager.syncUserProfileToCloud(
                            userId = currentUserId,
                            name = userNickname,
                            phone = userPhone,
                            email = currentUserEmail,
                            provider = PersistentStorageManager.loadUserProvider(context),
                            address = userAddress,
                            detailAddress = userDetailAddress,
                            points = it,
                            petSummary = "$savedPetName ($savedPetType, ${savedPetWeight}kg)"
                        )
                    },
                    userReferralCode = userReferralCode,
                    userNickname = userNickname,
                    userPhone = userPhone,
                    userAddress = userAddress,
                    userDetailAddress = userDetailAddress,
                    initialCard = savedRegisteredCard,
                    userProfileImage = userProfileImage,
                    onUpdateCard = { newCard ->
                        savedRegisteredCard = newCard
                        PersistentStorageManager.saveUserProfile(context, userNickname, userPhone, userAddress, userDetailAddress, newCard, userProfileImage)
                    },
                    onUpdateProfile = { newNick, newPhone, newAddress, newDetailAddress, newProfileImage ->
                        userNickname = newNick
                        userPhone = newPhone
                        userAddress = newAddress
                        userDetailAddress = newDetailAddress
                        if (newProfileImage != null) {
                            userProfileImage = newProfileImage
                        }

                        // 디스크 파일(SharedPreferences)에 영구 보존
                        PersistentStorageManager.saveUserProfile(context, newNick, newPhone, newAddress, newDetailAddress, savedRegisteredCard, userProfileImage)

                        // ☁️ Cloud Firestore 및 홈페이지(관리자 포털)에 변경된 회원 프로필 즉시 동기화 (실명 우선 반영)
                        val realName = PersistentStorageManager.loadOwnerRealName(context, "")
                        val finalName = if (realName.isNotBlank() && realName != "홍길동") realName else newNick

                        com.example.forpetapp.data.firebase.FirebaseSyncManager.syncUserProfileToCloud(
                            userId = currentUserId,
                            name = finalName,
                            phone = newPhone,
                            email = currentUserEmail,
                            provider = PersistentStorageManager.loadUserProvider(context),
                            address = newAddress,
                            detailAddress = newDetailAddress,
                            points = userPoints,
                            petSummary = "$savedPetName ($savedPetType, ${savedPetWeight}kg)",
                            profileImageUrl = userProfileImage
                        )
                    },
                    onDeleteAccount = onLogout
                )
            }
        }
        }
    }

    // ✏️ #4 배차 수락 전 예약 정보 수정 다이얼로그
    editingBooking?.let { target ->
        PreDispatchBookingEditDialog(
            booking = target,
            onDismiss = { editingBooking = null },
            onUpdated = { updated ->
                val idx = bookingList.indexOfFirst { it.id == updated.id }
                if (idx >= 0) {
                    bookingList[idx] = updated
                    PersistentStorageManager.saveBookingList(context, bookingList, currentUserId)
                    try {
                        ForPetAppWidgetProvider.updateAllWidgets(context)
                    } catch (_: Exception) {}
                }
                editingBooking = null
            }
        )
    }

    // 📍 #6 내 주변 114개 제휴 동물병원 GPS 거리순 정렬 다이얼로그
    if (showNearbyHospitalsDialog) {
        NearbyHospitalsDistanceDialog(
            onDismiss = { showNearbyHospitalsDialog = false },
            onSelectForBooking = { hospital ->
                quickBookingPrefill = QuickBookingPrefill(
                    hospitalName = hospital.name,
                    pickupAddress = userAddress,
                    pickupDetailAddress = userDetailAddress,
                    trimType = if (hospital.businessHours.contains("24시") || hospital.type.contains("응급")) {
                        "🚨 긴급 진료 (당일 출동)"
                    } else {
                        "📅 예약 진료 (예약 O)"
                    },
                    bannerMessage = "📍 [${hospital.name}] 가까운 제휴 병원으로 자동 설정되었습니다!"
                )
                selectedTab = 0
            }
        )
    }

    // ⚖️ #7 반려동물 체중 변화 그래프 & 진료 타임라인 다이얼로그
    if (showWeightTimelineDialog) {
        PetWeightChartAndTimelineDialog(
            petName = savedPetName,
            currentWeightStr = savedPetWeight,
            bookingList = bookingList,
            onDismiss = { showWeightTimelineDialog = false }
        )
    }

    // 💬 #8 1:1 안심톡 다이얼로그 (배너/빠른실행에서 바로 오픈)
    activeChatBooking?.let { chatBooking ->
        DriverChatDialog(
            booking = chatBooking,
            isGuardSide = false,
            onDismiss = {
                val cnt = driverMsgCountByOrder[chatBooking.id] ?: 0
                PetHealthExtrasStore.markOrderChatRead(context, chatBooking.id, cnt)
                unreadChatCountByOrder = unreadChatCountByOrder + (chatBooking.id to 0)
                activeChatBooking = null
            }
        )
    }

    if (showNotificationCenter) {
        NotificationCenterDialog(
            bookingList = bookingList,
            userPoints = userPoints,
            petName = savedPetName,
            onDismiss = { showNotificationCenter = false }
        )
    }
    if (showDisplaySettingsDialog) {
        DisplaySettingsDialog(
            isLargeFontMode = isLargeFontMode,
            onToggleLargeFontMode = onToggleLargeFontMode,
            onDismiss = { showDisplaySettingsDialog = false }
        )
    }
}
