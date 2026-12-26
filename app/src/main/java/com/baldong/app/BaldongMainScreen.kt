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
import com.baldong.app.service.BaldongFirebaseMessagingService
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
    var savedPetWeight by remember { mutableStateOf(PersistentStorageManager.loadPetWeight(context, "")) }
    var savedPetHospital by remember { mutableStateOf(PersistentStorageManager.loadPetHospital(context, "")) }
    var savedPetSymptoms by remember { mutableStateOf(PersistentStorageManager.loadPetSymptoms(context, "")) }
    var savedBirthMillis by remember { mutableStateOf(PersistentStorageManager.loadPetBirthMillis(context)) }
    val userReferralCode = remember(currentUserId) {
        PersistentStorageManager.getOrCreateUserReferralCode(context, currentUserId)
    }

    // 스마트 업그레이드 다이얼로그 상태 (#4 예약수정, #8 안심톡)
    var editingBooking by remember { mutableStateOf<BookingItem?>(null) }
    var activeChatBooking by remember { mutableStateOf<BookingItem?>(null) }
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
                if (restoredNick.isNotBlank()) userNickname = restoredNick
                if (restoredRealName.isNotBlank()) savedOwnerRealName = restoredRealName
                if (restoredPhone.isNotBlank()) userPhone = restoredPhone
                if (restoredAddr.isNotBlank()) userAddress = restoredAddr
                if (restoredDetail.isNotBlank() || restoredAddr.isNotBlank()) userDetailAddress = restoredDetail
                val restoredPets = PersistentStorageManager.loadMultiPetList(context)
                val activeId = PersistentStorageManager.loadActivePetId(context)
                val restoredActivePet = restoredPets.firstOrNull { it.id == activeId } ?: restoredPets.firstOrNull()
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

            // 🚨 운행/이송 중 실시간 가드 직통 긴급 통화 배너 (예약 내역 탭에서는 카드 내 가드 프로필에 직통 버튼이 있으므로 중복 노출 방지)
            if (activeOrder != null && selectedTab != 1) {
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
                    cloudSyncRevision = petCloudSyncRevision,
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

                        // ☁️ Cloud Firestore 및 홈페이지(관리자 포털)에 반려동물 프로필·보호자 실명 즉시 동기화
                        val resolvedOwner = owner.trim().ifBlank { userNickname }
                        if (resolvedOwner.isNotBlank()) {
                            userNickname = resolvedOwner
                            PersistentStorageManager.saveOwnerRealName(context, resolvedOwner)
                            PersistentStorageManager.saveUserProfile(context, resolvedOwner, userPhone, userAddress, userDetailAddress, savedRegisteredCard, userProfileImage)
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
                            syncAddressFields = true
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
                        val cleanRealName = newNick.trim().ifBlank {
                            PersistentStorageManager.loadOwnerRealName(context, "").trim().ifBlank { userNickname }
                        }
                        val cleanPhone = newPhone.trim()
                        val cleanAddress = newAddress.trim()
                        val cleanDetailAddress = newDetailAddress.trim()

                        userNickname = cleanRealName
                        savedOwnerRealName = cleanRealName
                        userPhone = cleanPhone
                        userAddress = cleanAddress
                        userDetailAddress = cleanDetailAddress
                        if (newProfileImage != null) {
                            userProfileImage = newProfileImage
                        }

                        // 디스크 파일(SharedPreferences)에 영구 보존
                        PersistentStorageManager.saveOwnerRealName(context, cleanRealName)
                        PersistentStorageManager.saveUserProfile(context, cleanRealName, cleanPhone, cleanAddress, cleanDetailAddress, savedRegisteredCard, userProfileImage)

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
                            syncAddressFields = true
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
