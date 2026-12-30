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

import com.baldong.app.data.PetHealthExtrasStore
import com.baldong.app.data.firebase.AdminOpsSyncManager
import com.baldong.app.data.model.*
import com.baldong.app.ui.components.BookingQuickActionsBar
import com.baldong.app.ui.components.PreDispatchBookingEditDialog
import com.baldong.app.util.AuthSecurityHelper
import com.baldong.app.util.ReportShareHelper
import com.baldong.app.widget.BaldongAppWidgetProvider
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
import com.baldong.app.ui.components.BaldongIcons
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BaldongMainScreen(
    isAdminUser: Boolean = false,
    isGuestMode: Boolean = false,
    isLargeFontMode: Boolean = false,
    showPetSetupOnSignUp: Boolean = false,
    initialTab: Int = 0,
    widgetLaunchNonce: Int = 0,
    careCalendarLaunchNonce: Int = 0,
    onToggleLargeFontMode: (Boolean) -> Unit = {},
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(initialTab) }
    var backPressedTime by remember { mutableLongStateOf(0L) }
    var showWelcomePetSetupDialog by remember(showPetSetupOnSignUp) { mutableStateOf(showPetSetupOnSignUp) }
    var quickBookingPrefill by remember { mutableStateOf<com.baldong.app.data.model.QuickBookingPrefill?>(null) }

    // 📱 #9 홈 화면 위젯 탭 시 즉시 [예약/실시간 추적] 탭으로 이동
    LaunchedEffect(widgetLaunchNonce) {
        if (widgetLaunchNonce > 0) {
            selectedTab = 1
        }
    }

    // 💊 투약·예방접종 케어 알리미 탭 시 즉시 [내 아이] 탭으로 이동
    LaunchedEffect(careCalendarLaunchNonce) {
        if (careCalendarLaunchNonce > 0) {
            selectedTab = 2
        }
    }

    // 🗺️ 관리자가 수동 수정한 동물병원 핀 좌표 Firestore 실시간 클라우드 수신
    DisposableEffect(Unit) {
        val pinListener = com.baldong.app.data.firebase.FirebaseSyncManager.listenToHospitalPinCoords { coords ->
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
    var petCloudSyncRevision by remember { mutableIntStateOf(0) }
    var savedPetSpecies by remember { mutableStateOf(PersistentStorageManager.loadPetSpecies(context, "강아지")) }
    var savedPetName by remember { mutableStateOf(PersistentStorageManager.loadPetName(context, "")) }
    var savedOwnerRealName by remember { mutableStateOf(PersistentStorageManager.loadOwnerRealName(context, "")) }
    var savedPetType by remember { mutableStateOf(PersistentStorageManager.loadPetType(context, "")) }
    var savedGender by remember { mutableStateOf(PersistentStorageManager.loadPetGender(context, "남아")) }
    var savedIsNeutered by remember { mutableStateOf(PersistentStorageManager.loadPetNeutered(context, true)) }
    var savedIsRegistered by remember { mutableStateOf(PersistentStorageManager.loadPetRegistered(context, false)) }
    var savedPetWeight by remember { mutableStateOf(PersistentStorageManager.loadPetWeight(context, "")) }
    var savedPetHospital by remember { mutableStateOf(PersistentStorageManager.loadPetHospital(context, "")) }
    var savedPetSymptoms by remember { mutableStateOf(PersistentStorageManager.loadPetSymptoms(context, "")) }
    var savedBirthMillis by remember { mutableStateOf(PersistentStorageManager.loadPetBirthMillis(context)) }
    val userReferralCode = remember(currentUserId) {
        PersistentStorageManager.getOrCreateUserReferralCode(context, currentUserId)
    }

    // 스마트 업그레이드 다이얼로그 상태 (#4 예약수정, #8 안심톡, 2-1 홈 라이브 카드)
    var editingBooking by remember { mutableStateOf<BookingItem?>(null) }
    var activeChatBooking by remember { mutableStateOf<BookingItem?>(null) }
    var liveCardBodycamBooking by remember { mutableStateOf<BookingItem?>(null) }
    var liveCardGpsBooking by remember { mutableStateOf<BookingItem?>(null) }
    var unreadChatCountByOrder by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var driverMsgCountByOrder by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var latestUnreadBanner by remember { mutableStateOf<Pair<BookingItem, ChatMessage>?>(null) }

    // 🆕 최초 회원가입 온보딩 다이얼로그 (보호자 실명·연락처·카카오 도로명 주소 즉시 입력 + Firebase DB 연동)
    if (showWelcomePetSetupDialog) {
        var onboardName by remember {
            mutableStateOf(
                savedOwnerRealName.ifBlank {
                    if (userNickname != "발자국동행보호자" && userNickname != "보호자") userNickname else ""
                }
            )
        }
        var onboardPhone by remember { mutableStateOf(userPhone) }
        var onboardAddress by remember { mutableStateOf(userAddress) }
        var onboardDetailAddress by remember { mutableStateOf(userDetailAddress) }
        var showOnboardPostalDialog by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showWelcomePetSetupDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("🎉", fontSize = 22.sp)
                    Text("회원가입을 환영합니다!", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color(0xFF0F172A))
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFFFFBEB),
                        border = BorderStroke(1.dp, Color(0xFFFDE68A)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("🎁 신규 가입 웰컴 1,000P 적립 완료!", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = Color(0xFFB45309))
                            Text("픽업 주소와 보호자 실명을 지금 등록해 두시면 바로 1초 예약이 가능합니다.", fontSize = 11.5.sp, color = Color(0xFF78350F), lineHeight = 16.sp)
                        }
                    }

                    OutlinedTextField(
                        value = onboardName,
                        onValueChange = { onboardName = it },
                        label = { Text("보호자 실명 (필수)", fontSize = 12.sp) },
                        placeholder = { Text("예: 홍길동", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = onboardPhone,
                        onValueChange = { onboardPhone = it },
                        label = { Text("비상 연락처 (휴대폰)", fontSize = 12.sp) },
                        placeholder = { Text("예: 010-1234-5678", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = onboardAddress,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("자택 도로명 주소", fontSize = 12.sp) },
                            placeholder = { Text("주소 검색을 눌러주세요", fontSize = 11.5.sp) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { showOnboardPostalDialog = true }
                        )
                        Button(
                            onClick = { showOnboardPostalDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp)
                        ) {
                            Text("🔍 검색", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }

                    OutlinedTextField(
                        value = onboardDetailAddress,
                        onValueChange = { onboardDetailAddress = it },
                        label = { Text("상세 주소 (동·호수)", fontSize = 12.sp) },
                        placeholder = { Text("예: 101동 1204호", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleanName = onboardName.trim().ifBlank { userNickname }
                        val cleanPhone = onboardPhone.trim()
                        val cleanAddr = onboardAddress.trim()
                        val cleanDetail = onboardDetailAddress.trim()

                        userNickname = cleanName
                        savedOwnerRealName = cleanName
                        userPhone = cleanPhone
                        userAddress = cleanAddr
                        userDetailAddress = cleanDetail

                        PersistentStorageManager.saveOwnerRealName(context, cleanName)
                        PersistentStorageManager.saveUserProfile(
                            context,
                            cleanName,
                            cleanPhone,
                            cleanAddr,
                            cleanDetail,
                            savedRegisteredCard,
                            userProfileImage
                        )
                        com.baldong.app.data.firebase.FirebaseSyncManager.syncUserProfileToCloud(
                            userId = currentUserId,
                            name = cleanName,
                            ownerRealName = cleanName,
                            phone = cleanPhone,
                            email = currentUserEmail,
                            provider = PersistentStorageManager.loadUserProvider(context),
                            address = cleanAddr,
                            detailAddress = cleanDetail,
                            points = -1,
                            petSummary = if (savedPetName.isNotBlank()) {
                                val detailParts = listOfNotNull(
                                    savedPetType.takeIf { it.isNotBlank() },
                                    savedPetWeight.takeIf { it.isNotBlank() }?.let { "${it}kg" }
                                ).joinToString(", ")
                                if (detailParts.isNotBlank()) "$savedPetName ($detailParts)" else savedPetName
                            } else {
                                null
                            },
                            profileImageUrl = userProfileImage,
                            referralCode = userReferralCode,
                            syncAddressFields = true
                        )
                        Toast.makeText(context, "✅ 보호자 프로필과 도로명 주소가 저장되었습니다!", Toast.LENGTH_SHORT).show()
                        showWelcomePetSetupDialog = false
                        selectedTab = 2
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("💾 저장 후 아이 등록", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { showWelcomePetSetupDialog = false }) {
                    Text("나중에 하기", color = Color.Gray, fontSize = 12.sp)
                }
            }
        )

        if (showOnboardPostalDialog) {
            PostalCodeSearchDialog(
                onDismiss = { showOnboardPostalDialog = false },
                onAddressSelected = { zip, addr ->
                    onboardAddress = if (zip.isNotBlank()) "[$zip] $addr" else addr
                    showOnboardPostalDialog = false
                }
            )
        }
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
        val listenerReg = com.baldong.app.data.firebase.FirebaseSyncManager.listenToCloudOrders { cloudOrders ->
            val myOrders = cloudOrders.filter { order ->
                val isCancelledOrder = order.dispatchStatus.equals("CANCELLED", ignoreCase = true) ||
                        order.status.contains("예약 취소")
                if (isCancelledOrder) return@filter false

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

            // 🔔 2-5. 5단계 상태별 자동 푸시 알림 (가드 출발 → 픽업 완료·바디캠 ON → 병원 도착 → 귀가 출발 → 안전 귀가)
            myOrders.forEach { newOrder ->
                val prevOrder = bookingList.firstOrNull { it.id == newOrder.id }
                if (prevOrder != null && (prevOrder.status != newOrder.status || prevOrder.isCompleted != newOrder.isCompleted)) {
                    val s = newOrder.status
                    val pet = newOrder.petName.ifBlank { "반려동물" }
                    val hosp = newOrder.hospitalName.ifBlank { "동물병원" }
                    val guard = newOrder.assignedGuardName.ifBlank { "담당 가드" }
                    val (stageKey, notifTitle, notifBody) = when {
                        newOrder.isCompleted || s.contains("동행 완료") || s.contains("안전 귀가") || s.contains("귀가 완료") -> Triple(
                            "STAGE_5",
                            "✅ [$pet] 안전 귀가 완료!",
                            "$hosp 동행이 안전하게 마무리되었습니다. 디지털 진료 리포트와 영수증을 확인해 주세요."
                        )
                        s.contains("귀가") || s.contains("복귀") || s.contains("진료 완료") -> Triple(
                            "STAGE_4",
                            "🏠 [$pet] 진료 완료 · 안전 귀가 출발",
                            "진료와 처방약·영수증 수령을 마치고 $guard 가드와 집으로 출발했습니다."
                        )
                        s.contains("병원 도착") || s.contains("진료 중") || s.contains("진료") || s.contains("병원") -> Triple(
                            "STAGE_3",
                            "🏥 [$pet] $hosp 도착 · 진료 동행 중",
                            "$guard 가드가 수의사 진료 과정을 꼼꼼히 동행하며 기록하고 있습니다."
                        )
                        s.contains("픽업") || s.contains("탑승") || s.contains("바디캠") -> Triple(
                            "STAGE_2",
                            "🔴 [$pet] 픽업 완료 · 바디캠 중계 시작",
                            "$pet 아이가 안전하게 탑승해 ${hosp}(으)로 이동합니다. 앱에서 바디캠을 바로 보실 수 있어요."
                        )
                        s.contains("출발") || s.contains("출동") || s.contains("배차 완료") || s.contains("이동") -> Triple(
                            "STAGE_1",
                            "🛡️ [$pet] 담당 가드가 출발했습니다 ($guard)",
                            "$guard 가드가 픽업지로 이동 중입니다. 실시간 위치와 도착 예정 시간을 확인해 보세요."
                        )
                        else -> Triple(
                            "OTHER_${s.hashCode()}",
                            "🐾 [$pet] 동행 상태 업데이트",
                            "$s · $hosp ($guard)"
                        )
                    }
                    val dedupeKey = "${newOrder.id}_$stageKey"
                    val prefs = context.getSharedPreferences("baldong_stage_push_dedupe", Context.MODE_PRIVATE)
                    if (!prefs.getBoolean(dedupeKey, false)) {
                        prefs.edit { putBoolean(dedupeKey, true) }
                        sendSystemPushNotification(context, notifTitle, notifBody)
                    }
                }
            }

            bookingList.clear()
            bookingList.addAll(myOrders)
            PersistentStorageManager.saveBookingList(context, myOrders, currentUserId)
            // 📱 #9 Firestore 실시간 오더 변동 시 스마트폰 홈 화면 위젯 자동 갱신
            try {
                BaldongAppWidgetProvider.updateAllWidgets(context)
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
            com.baldong.app.data.firebase.FirebaseSyncManager.listenToCurrentUserPointsRealtime(context, currentUserId) { updatedCloudPts ->
                userPoints = updatedCloudPts
            }
        } else null
        onDispose {
            pointListener?.remove()
        }
    }

    LaunchedEffect(Unit) {
        if (currentUserId.isNotBlank()) {
            com.baldong.app.data.firebase.FirebaseSyncManager.restoreUserExtendedDataFromCloud(context, currentUserId) {
                userPoints = PersistentStorageManager.loadUserPoints(context, 1000, currentUserId)
                val restoredNick = PersistentStorageManager.loadUserNickname(context, userNickname)
                val restoredRealName = PersistentStorageManager.loadOwnerRealName(context, savedOwnerRealName)
                val restoredPhone = PersistentStorageManager.loadUserPhone(context, userPhone)
                val restoredAddr = PersistentStorageManager.loadUserAddress(context, userAddress)
                val restoredDetail = PersistentStorageManager.loadUserDetailAddress(context, userDetailAddress)
                if (restoredNick.isNotBlank() && restoredNick != "홍길동") userNickname = restoredNick
                if (restoredRealName.isNotBlank() && restoredRealName != "홍길동") savedOwnerRealName = restoredRealName
                if (restoredPhone.isNotBlank()) userPhone = restoredPhone
                if (restoredAddr.isNotBlank()) userAddress = restoredAddr
                if (restoredDetail.isNotBlank() || restoredAddr.isNotBlank()) userDetailAddress = restoredDetail
                val restoredPets = PersistentStorageManager.loadMultiPetList(context, includeDemoFallback = isGuestMode)
                val activeId = PersistentStorageManager.loadActivePetId(context)
                val restoredActivePet = restoredPets.firstOrNull { it.id == activeId } ?: restoredPets.firstOrNull()
                if (restoredActivePet != null) {
                    savedIsRegistered = restoredActivePet.isRegistered
                }
                val restoredPetImg = restoredActivePet?.imageUriStr?.takeIf { it.isNotBlank() }
                    ?: PersistentStorageManager.loadPetImageUri(context)?.takeIf { it.isNotBlank() }
                if (!restoredPetImg.isNullOrBlank()) {
                    savedPetImageUri = try { restoredPetImg.toUri() } catch (_: Exception) { savedPetImageUri }
                }
                petCloudSyncRevision++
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
                                        1 -> "이용내역"
                                        2 -> "내 반려동물"
                                        else -> "마이페이지"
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
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.65f),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = BaldongIcons.FontSize,
                                    contentDescription = "글씨 크기 설정",
                                    tint = Color(0xFF0F172A),
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                    IconButton(onClick = { showNotificationCenter = true }) {
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.65f),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = BaldongIcons.Bell,
                                    contentDescription = "알림 센터",
                                    tint = Color(0xFF0F172A),
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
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
                        .height(62.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val activeTint = Color(0xFF0284C7)
                    val inactiveTint = Color(0xFF64748B)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { selectedTab = 0 }
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = BaldongIcons.Home,
                            contentDescription = "홈",
                            tint = if (selectedTab == 0) activeTint else inactiveTint,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            "홈",
                            fontSize = 11.sp,
                            color = if (selectedTab == 0) activeTint else inactiveTint,
                            fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                if (isGuestMode) {
                                    Toast.makeText(context, "로그인 후 이용내역을 확인하실 수 있습니다.", Toast.LENGTH_SHORT).show()
                                    onLogout()
                                } else {
                                    selectedTab = 1
                                }
                            }
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Box(contentAlignment = Alignment.TopEnd) {
                            Icon(
                                imageVector = BaldongIcons.History,
                                contentDescription = "이용내역",
                                tint = if (selectedTab == 1) activeTint else inactiveTint,
                                modifier = Modifier
                                    .padding(horizontal = 6.dp)
                                    .size(22.dp)
                            )
                            if (totalUnreadChats > 0 && !isGuestMode) {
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
                            "이용내역",
                            fontSize = 11.sp,
                            color = if (selectedTab == 1) activeTint else inactiveTint,
                            fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                if (isGuestMode) {
                                    Toast.makeText(context, "로그인 후 내 반려동물 정보를 등록하실 수 있습니다.", Toast.LENGTH_SHORT).show()
                                    onLogout()
                                } else {
                                    selectedTab = 2
                                }
                            }
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = BaldongIcons.Paw,
                            contentDescription = "내 반려동물",
                            tint = if (selectedTab == 2) activeTint else inactiveTint,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            "내 반려동물",
                            fontSize = 11.sp,
                            color = if (selectedTab == 2) activeTint else inactiveTint,
                            fontWeight = if (selectedTab == 2) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                if (isGuestMode) {
                                    Toast.makeText(context, "로그인 후 마이페이지를 이용하실 수 있습니다.", Toast.LENGTH_SHORT).show()
                                    onLogout()
                                } else {
                                    selectedTab = 3
                                }
                            }
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = BaldongIcons.Person,
                            contentDescription = "마이페이지",
                            tint = if (selectedTab == 3) activeTint else inactiveTint,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            "마이페이지",
                            fontSize = 11.sp,
                            color = if (selectedTab == 3) activeTint else inactiveTint,
                            fontWeight = if (selectedTab == 3) FontWeight.Bold else FontWeight.Medium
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
            // 👀 둘러보기(게스트) 모드 슬림 안내 배너
            if (isGuestMode) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color(0xFFE0F2FE)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "둘러보기 모드 · 요금과 제휴병원을 자유롭게 확인하세요",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF0369A1),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF0284C7),
                            modifier = Modifier.clickable { onLogout() }
                        ) {
                            Text(
                                "로그인/가입",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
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

            // 🔴 2-1. 운행/이송 중 홈 상단 실시간 동행 라이브 카드 (바디캠·위치·가드톡·직통전화 원터치)
            if (activeOrder != null && selectedTab != 1 && !isGuestMode) {
                val assignedGuardProfile = remember(activeOrder.assignedGuardName, activeOrder.vehicleInfo) {
                    AuthSecurityHelper.resolveGuardForBooking(activeOrder.assignedGuardName, activeOrder.vehicleInfo)
                }
                val dialDigits = assignedGuardProfile.phone.filter { it.isDigit() }.ifBlank {
                    AuthSecurityHelper.OFFICIAL_SUPPORT_PHONE.filter { it.isDigit() }
                }
                val stageIdx = remember(activeOrder.status, activeOrder.isCompleted) {
                    val s = activeOrder.status
                    when {
                        activeOrder.isCompleted || s.contains("동행 완료") || s.contains("안전 귀가") || s.contains("귀가 완료") -> 4
                        s.contains("귀가") || s.contains("복귀") || s.contains("진료 완료") -> 3
                        s.contains("병원 도착") || s.contains("진료 중") || s.contains("병원") || s.contains("진료") -> 2
                        s.contains("픽업") || s.contains("탑승") || s.contains("바디캠") -> 1
                        else -> 0
                    }
                }
                val stageLabels = remember { listOf("가드 출발", "픽업 완료", "병원 도착", "귀가 출발", "안전 귀가") }
                val isBodycamLive = !activeOrder.bodycamLiveUrl.isNullOrBlank() || stageIdx in 1..3
                val activeUnread = unreadChatCountByOrder[activeOrder.id] ?: 0

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF0F172A),
                    border = BorderStroke(1.2.dp, if (isBodycamLive) Color(0xFFEF4444) else Color(0xFF38BDF8)),
                    shadowElevation = 6.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 13.dp, vertical = 11.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // 상단: LIVE 배지 + 아이·병원명 + 현재 상태 배지
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (isBodycamLive) Color(0xFFDC2626) else Color(0xFF0284C7)
                                ) {
                                    Text(
                                        text = if (isBodycamLive) "LIVE" else "진행중",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = "${activeOrder.petName} · ${activeOrder.hospitalName.ifBlank { "병원 진료 동행" }}",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.sp,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFF1E293B),
                                border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.5f))
                            ) {
                                Text(
                                    text = activeOrder.status,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF7DD3FC),
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }

                        // 중단: 가드·차량 정보 + 실시간 ETA 카운트다운
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${assignedGuardProfile.name} · ${activeOrder.vehicleInfo.ifBlank { "발자국 안심케어카" }}",
                                fontSize = 11.sp,
                                color = Color(0xFFCBD5E1),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            LivePickupCountdownTimer()
                        }

                        // 5단계 미니 진행 바
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                stageLabels.indices.forEach { idx ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(
                                                when {
                                                    idx < stageIdx -> Color(0xFF10B981)
                                                    idx == stageIdx -> Color(0xFF38BDF8)
                                                    else -> Color(0xFF334155)
                                                }
                                            )
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                stageLabels.forEachIndexed { idx, label ->
                                    Text(
                                        text = label,
                                        fontSize = 9.sp,
                                        fontWeight = if (idx == stageIdx) FontWeight.Bold else FontWeight.Normal,
                                        color = if (idx <= stageIdx) Color(0xFFE2E8F0) else Color(0xFF64748B),
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        // 하단: 원터치 4종 빠른 실행 버튼 (바디캠 / 위치 / 가드톡 / 직통전화)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFDC2626),
                                modifier = Modifier
                                    .weight(1.15f)
                                    .clickable { liveCardBodycamBooking = activeOrder }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = BaldongIcons.VideoCam,
                                        contentDescription = "바디캠",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("바디캠", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 1)
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF0284C7),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { liveCardGpsBooking = activeOrder }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = BaldongIcons.LocationPin,
                                        contentDescription = "가드 위치",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text("위치", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF0F766E),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { openOrderChat(activeOrder) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = BaldongIcons.ChatBubble,
                                        contentDescription = "가드 톡",
                                        tint = Color.White,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = if (activeUnread > 0) "톡($activeUnread)" else "가드 톡",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF334155),
                                modifier = Modifier
                                    .weight(0.95f)
                                    .clickable {
                                        try {
                                            val intent = Intent(Intent.ACTION_DIAL, "tel:$dialDigits".toUri())
                                            context.startActivity(intent)
                                        } catch (_: Exception) {
                                            Toast.makeText(context, "전화 앱을 열 수 없습니다. (${assignedGuardProfile.phone})", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = BaldongIcons.Phone,
                                        contentDescription = "직통 전화",
                                        tint = Color.White,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text("전화", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (selectedTab) {
                0 -> HomeScreenContent(
                    isAdminUser = isAdminUser,
                    isGuestMode = isGuestMode,
                    onRequireLogin = onLogout,
                    userPoints = userPoints,
                    onUpdatePoints = {
                        val nowTs = System.currentTimeMillis()
                        userPoints = it
                        PersistentStorageManager.saveUserPoints(context, it, currentUserId, nowTs)
                        com.baldong.app.data.firebase.FirebaseSyncManager.syncUserPointsAtomicallyToCloud(
                            context = context,
                            userId = currentUserId,
                            newPoints = it,
                            timestamp = nowTs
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
                    existingBookings = bookingList,
                    onAddBooking = { newBooking ->
                        bookingList.add(0, newBooking)
                        PersistentStorageManager.saveBookingList(context, bookingList, currentUserId)
                        try {
                            BaldongAppWidgetProvider.updateAllWidgets(context)
                        } catch (_: Exception) {}
                    },
                    onNavigateToBookingTab = { selectedTab = 1 }
                )
                1 -> BookingHistoryScreen(
                    bookingList = bookingList,
                    onNavigateToHome = { selectedTab = 0 },
                    onEditBooking = { editingBooking = it },
                    onOneSecondRebook = { booking ->
                        quickBookingPrefill = com.baldong.app.data.model.QuickBookingPrefill(
                            hospitalName = booking.hospitalName,
                            pickupAddress = booking.pickupAddress.ifBlank { userAddress },
                            pickupDetailAddress = if (booking.pickupAddress.isBlank()) userDetailAddress else "",
                            symptomNote = booking.symptomNote,
                            trimType = booking.serviceTrim.ifBlank { "📅 예약 진료 (예약 O)" },
                            bannerMessage = "⚡ [${booking.hospitalName}] 이전 예약 정보로 1초 자동 입력되었습니다!"
                        )
                        selectedTab = 0
                    },
                    onRebookTwoWeeksLater = { booking ->
                        val cal = java.util.Calendar.getInstance()
                        cal.add(java.util.Calendar.DAY_OF_YEAR, 14)
                        val twoWeeksLaterStr = java.text.SimpleDateFormat("yyyy년 MM월 dd일", java.util.Locale.KOREAN).format(cal.time)
                        quickBookingPrefill = com.baldong.app.data.model.QuickBookingPrefill(
                            hospitalName = booking.hospitalName,
                            pickupAddress = booking.pickupAddress.ifBlank { userAddress },
                            pickupDetailAddress = if (booking.pickupAddress.isBlank()) userDetailAddress else "",
                            symptomNote = "📅 [2주 뒤 재진 예약: $twoWeeksLaterStr] ${booking.symptomNote}",
                            trimType = "📅 예약 진료 (예약 O)",
                            bannerMessage = "📅 2주 뒤($twoWeeksLaterStr) [${booking.hospitalName}] 재진 예약 정보 자동 세팅 완료!"
                        )
                        selectedTab = 0
                    },
                    onDeleteBooking = { targetBooking, cancelReason ->
                        com.baldong.app.data.firebase.FirebaseSyncManager.cancelOrderWithReasonToCloud(
                            orderId = targetBooking.id,
                            cancelReason = cancelReason,
                            booking = targetBooking,
                            onResultWithMessage = { ok, resultMsg ->
                                if (!ok) {
                                    Toast.makeText(context, "⚠️ $resultMsg", Toast.LENGTH_LONG).show()
                                    return@cancelOrderWithReasonToCloud
                                }
                                val removed = bookingList.removeAll { it.id == targetBooking.id }
                                if (removed) {
                                    PersistentStorageManager.saveBookingList(context, bookingList, currentUserId)
                                    try {
                                        BaldongAppWidgetProvider.updateAllWidgets(context)
                                    } catch (_: Exception) {}

                                    // 💰 포인트 자동 환불 처리 (서버 취소 확정 후에만 1회 안전 복원)
                                    val refundPoints = com.baldong.app.domain.BookingPricingEngine.calculateRefundPoints(
                                        usedPoints = targetBooking.usedPoints,
                                        symptomNote = targetBooking.symptomNote
                                    )

                                    if (refundPoints > 0) {
                                        val nowTs = System.currentTimeMillis()
                                        val restoredPoints = userPoints + refundPoints
                                        userPoints = restoredPoints
                                        PersistentStorageManager.recordPointTransaction(
                                            context = context,
                                            title = "🔄 [예약 취소 환불] ${targetBooking.petName} 예약 사용 포인트 전액 환원",
                                            amount = refundPoints,
                                            isEarned = true,
                                            customStatusText = "예약 취소 환불 완료 (복원 후: ${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(restoredPoints)}P)",
                                            userId = currentUserId
                                        )
                                        PersistentStorageManager.saveUserPoints(context, restoredPoints, currentUserId, nowTs)
                                        com.baldong.app.data.firebase.FirebaseSyncManager.syncUserPointsAtomicallyToCloud(
                                            context = context,
                                            userId = currentUserId,
                                            newPoints = restoredPoints,
                                            timestamp = nowTs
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
                            }
                        )
                    },
                    onExtraFeePaid = { feeBooking, paymentKey, paidAt ->
                        val idx = bookingList.indexOfFirst { it.id == feeBooking.id }
                        if (idx >= 0) {
                            bookingList[idx] = bookingList[idx].copy(
                                extraFeePaid = true,
                                extraFeePaymentKey = paymentKey,
                                extraFeePaidAt = paidAt
                            )
                            PersistentStorageManager.saveBookingList(context, bookingList, currentUserId)
                        }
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
                    savedIsRegistered = savedIsRegistered,
                    savedPetWeight = savedPetWeight,
                    savedPetHospital = savedPetHospital,
                    savedPetSymptoms = savedPetSymptoms,
                    savedBirthMillis = savedBirthMillis,
                    cloudSyncRevision = petCloudSyncRevision,
                    isGuestMode = isGuestMode,
                    onSavePetProfile = { imageUri, species, name, owner, type, gender, neutered, registered, weight, hospital, symptoms, birthMillis ->
                        val canonicalOwner = savedOwnerRealName.trim().takeUnless { it.isBlank() || it == "홍길동" }
                            ?: PersistentStorageManager.loadOwnerRealName(context, "").trim().takeUnless { it.isBlank() || it == "홍길동" }
                            ?: userNickname.trim().takeUnless { it.isBlank() || it == "홍길동" || it == "발자국동행보호자" }
                            ?: owner.trim().takeUnless { it.isBlank() || it == "홍길동" }
                            ?: ""

                        savedPetImageUri = imageUri
                        savedPetSpecies = species
                        savedPetName = name
                        if (canonicalOwner.isNotBlank()) {
                            savedOwnerRealName = canonicalOwner
                        }
                        savedPetType = type
                        savedGender = gender
                        savedIsNeutered = neutered
                        savedIsRegistered = registered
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
                            owner = canonicalOwner,
                            type = type,
                            gender = gender,
                            neutered = neutered,
                            weight = weight,
                            hospital = hospital,
                            symptoms = symptoms,
                            birthMillis = birthMillis,
                            isRegistered = registered
                        )

                        // ☁️ Cloud Firestore 및 홈페이지(관리자 포털)에 반려동물 프로필·보호자 실명 즉시 동기화
                        val resolvedOwner = canonicalOwner.ifBlank { userNickname.takeUnless { it == "홍길동" } ?: "" }
                        val nowTs = System.currentTimeMillis()
                        if (resolvedOwner.isNotBlank() && resolvedOwner != "홍길동") {
                            userNickname = resolvedOwner
                            savedOwnerRealName = resolvedOwner
                            PersistentStorageManager.saveOwnerRealName(context, resolvedOwner, nowTs)
                            PersistentStorageManager.saveUserProfile(context, resolvedOwner, userPhone, userAddress, userDetailAddress, savedRegisteredCard, userProfileImage, updatedAt = nowTs)
                        }
                        com.baldong.app.data.firebase.FirebaseSyncManager.syncUserProfileToCloud(
                            userId = currentUserId,
                            name = resolvedOwner,
                            ownerRealName = resolvedOwner,
                            phone = userPhone,
                            email = currentUserEmail,
                            provider = PersistentStorageManager.loadUserProvider(context),
                            address = userAddress,
                            detailAddress = userDetailAddress,
                            points = -1,
                            petSummary = "$name ($type, ${weight}kg)",
                            syncAddressFields = true,
                            updatedAt = nowTs
                        )
                    }
                )
                3 -> MyPageScreen(
                    isAdminUser = isAdminUser,
                    userPoints = userPoints,
                    onUpdatePoints = {
                        val nowTs = System.currentTimeMillis()
                        userPoints = it
                        PersistentStorageManager.saveUserPoints(context, it, currentUserId, nowTs)
                        com.baldong.app.data.firebase.FirebaseSyncManager.syncUserPointsAtomicallyToCloud(
                            context = context,
                            userId = currentUserId,
                            newPoints = it,
                            timestamp = nowTs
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
                        val cleanRealName = newNick.trim().takeUnless { it.isBlank() || it == "홍길동" }
                            ?: PersistentStorageManager.loadOwnerRealName(context, "").trim().takeUnless { it.isBlank() || it == "홍길동" }
                            ?: userNickname.trim().takeUnless { it.isBlank() || it == "홍길동" }
                            ?: ""
                        val cleanPhone = newPhone.trim()
                        val cleanAddress = newAddress.trim()
                        val cleanDetailAddress = newDetailAddress.trim()
                        val nowTs = System.currentTimeMillis()

                        if (cleanRealName.isNotBlank()) {
                            userNickname = cleanRealName
                            savedOwnerRealName = cleanRealName
                        }
                        userPhone = cleanPhone
                        userAddress = cleanAddress
                        userDetailAddress = cleanDetailAddress
                        if (newProfileImage != null) {
                            userProfileImage = newProfileImage
                        }

                        // 디스크 파일(SharedPreferences)에 영구 보존 + 다중 반려동물 프로필 내 보호자 실명 일괄 동기화
                        if (cleanRealName.isNotBlank()) {
                            PersistentStorageManager.saveOwnerRealName(context, cleanRealName, nowTs)
                            PersistentStorageManager.syncOwnerNameToMultiPetList(context, cleanRealName)
                        }
                        PersistentStorageManager.saveUserProfile(
                            context = context,
                            nickname = cleanRealName.ifBlank { userNickname },
                            phone = cleanPhone,
                            address = cleanAddress,
                            detailAddress = cleanDetailAddress,
                            card = savedRegisteredCard,
                            profileImage = userProfileImage,
                            updatedAt = nowTs
                        )

                        // ☁️ Cloud Firestore 및 관리자 포털(gate96)에 보호자 실명·도로명 주소·상세 주소 즉시 동기화
                        com.baldong.app.data.firebase.FirebaseSyncManager.syncUserProfileToCloud(
                            userId = currentUserId,
                            name = cleanRealName,
                            ownerRealName = cleanRealName,
                            phone = cleanPhone,
                            email = currentUserEmail,
                            provider = PersistentStorageManager.loadUserProvider(context),
                            address = cleanAddress,
                            detailAddress = cleanDetailAddress,
                            points = -1,
                            petSummary = "$savedPetName ($savedPetType, ${savedPetWeight}kg)",
                            profileImageUrl = userProfileImage,
                            referralCode = userReferralCode,
                            syncAddressFields = true,
                            updatedAt = nowTs
                        )
                    },
                    onLogout = onLogout,
                    onDeleteAccount = onLogout
                )
            }
        }
        }
    }

    // ✏️ #4 / A-3 배차 수락 전 예약 정보(날짜·시간·병원) 수정 다이얼로그
    editingBooking?.let { target ->
        PreDispatchBookingEditDialog(
            booking = target,
            existingBookings = bookingList,
            onDismiss = { editingBooking = null },
            onUpdated = { updated ->
                val idx = bookingList.indexOfFirst { it.id == updated.id }
                if (idx >= 0) {
                    bookingList[idx] = updated
                    PersistentStorageManager.saveBookingList(context, bookingList, currentUserId)
                    try {
                        BaldongAppWidgetProvider.updateAllWidgets(context)
                    } catch (_: Exception) {}
                }
                editingBooking = null
            }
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

    // 🔴 2-1 홈 라이브 카드 → 바디캠 실시간 뷰어 즉시 오픈
    liveCardBodycamBooking?.let { target ->
        val liveBooking = bookingList.firstOrNull { it.id == target.id } ?: target
        BodycamStreamDialog(
            booking = liveBooking,
            onDismiss = { liveCardBodycamBooking = null }
        )
    }

    // 📍 2-1 홈 라이브 카드 → 가드 실시간 GPS 위치 지도 즉시 오픈
    liveCardGpsBooking?.let { target ->
        val liveBooking = bookingList.firstOrNull { it.id == target.id } ?: target
        LiveGpsMapDialog(
            booking = liveBooking,
            onDismiss = { liveCardGpsBooking = null }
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

    // 💳 전역 보호자 추가 요금(초과 대기·거리) 중앙 결제 팝업 (어느 탭/화면에서든 즉시 노출)
    var dismissedExtraFeeRequestKey by remember(currentUserId) { mutableStateOf("") }
    var globalExtraFeePaymentBooking by remember { mutableStateOf<BookingItem?>(null) }

    val pendingGlobalExtraFeeOrder = remember(bookingList.toList(), dismissedExtraFeeRequestKey, isGuestMode) {
        if (isGuestMode) {
            null
        } else {
            bookingList.firstOrNull { order ->
                val cancelled = order.status.contains("취소") || order.status.contains("환불")
                val reqKey = "${order.id}_${order.extraFeeAmount}"
                !cancelled &&
                    order.extraFeeAmount > 0 &&
                    !order.extraFeePaid &&
                    reqKey != dismissedExtraFeeRequestKey
            }
        }
    }

    if (globalExtraFeePaymentBooking == null && pendingGlobalExtraFeeOrder != null) {
        val targetOrder = pendingGlobalExtraFeeOrder
        val reqKey = "${targetOrder.id}_${targetOrder.extraFeeAmount}"
        com.baldong.app.ui.components.GuardianExtraFeeGlobalModalDialog(
            booking = targetOrder,
            onPayNow = { selected ->
                dismissedExtraFeeRequestKey = reqKey
                globalExtraFeePaymentBooking = selected
            },
            onLater = {
                dismissedExtraFeeRequestKey = reqKey
            }
        )
    }

    globalExtraFeePaymentBooking?.let { feeBooking ->
        com.baldong.app.ui.payment.TossSandboxPaymentDialog(
            orderName = "발자국동행 추가 요금 (${feeBooking.petName} · ${feeBooking.extraFeeReason.ifBlank { "현장 초과 정산" }})",
            amount = feeBooking.extraFeeAmount,
            customerName = feeBooking.ownerName.ifBlank { "보호자님" },
            selectedMethod = "💙 토스페이",
            onPaymentSuccess = { pgResult ->
                val paidNow = System.currentTimeMillis()
                val idx = bookingList.indexOfFirst { it.id == feeBooking.id }
                if (idx >= 0) {
                    bookingList[idx] = bookingList[idx].copy(
                        extraFeePaid = true,
                        extraFeePaymentKey = pgResult.paymentKey,
                        extraFeePaidAt = paidNow
                    )
                    PersistentStorageManager.saveBookingList(context, bookingList, currentUserId)
                }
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
                globalExtraFeePaymentBooking = null
            },
            onPaymentFail = { errMsg ->
                globalExtraFeePaymentBooking = null
                Toast.makeText(context, "추가 요금 결제가 취소/실패되었습니다: $errMsg", Toast.LENGTH_LONG).show()
            },
            onDismiss = { globalExtraFeePaymentBooking = null }
        )
    }
}

