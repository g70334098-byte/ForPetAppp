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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.baldong.app.ui.auth.OnboardingScreen
import com.baldong.app.ui.auth.TermsAgreementScreen
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// 💰 포인트 내역 데이터 클래스
data class PointLog(
    val id: String = System.currentTimeMillis().toString(),
    val title: String,
    val amount: Int,
    val dateText: String,
    val expireDateText: String = "",
    val isEarned: Boolean = true
)

@Composable
fun MyPageScreen(
    isAdminUser: Boolean = false,
    userPoints: Int = 1000,
    onUpdatePoints: (Int) -> Unit = {},
    userReferralCode: String = "K7TB94",
    userNickname: String = "발자국동행보호자",
    userPhone: String = "010-1234-5678",
    userAddress: String = "",
    userDetailAddress: String = "",
    initialCard: String? = null,
    userProfileImage: String? = null,
    onUpdateCard: (String?) -> Unit = {},
    onUpdateProfile: (String, String, String, String, String?) -> Unit = { _, _, _, _, _ -> },
    onLogout: () -> Unit = {},
    onDeleteAccount: () -> Unit = {}
) {
    val context = LocalContext.current
    val currentUserId = remember { PersistentStorageManager.loadUserId(context) }
    val currentUserEmail = remember { PersistentStorageManager.loadUserEmail(context) }
    var showPointHistoryDialog by remember { mutableStateOf(false) }
    var showCouponDialog by remember { mutableStateOf(false) }
    var showEventDialog by remember { mutableStateOf(false) }
    var showMyPageReviewWriteDialog by remember { mutableStateOf(false) }
    var showLogoutConfirmDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var pointLogRefreshKey by remember { mutableIntStateOf(0) }

    val pointLogs = remember(currentUserId, userPoints, pointLogRefreshKey, showPointHistoryDialog, showEventDialog) {
        PersistentStorageManager.loadPointLogs(context, currentUserId)
    }
    val couponList = remember(showCouponDialog, showEventDialog) {
        PersistentStorageManager.loadCouponList(context)
    }
    val availableCoupons = remember(couponList) {
        couponList.filter { !it.isUsed }
    }

    // State for Nickname, Owner Real Name, Phone Number & Address (Bound to user profile)
    val initialSafeOwnerName = remember(userNickname) {
        PersistentStorageManager.loadOwnerRealName(context, "")
            .takeIf { it.isNotBlank() && it != "홍길동" }
            ?: userNickname.takeIf { it.isNotBlank() && it != "홍길동" && it != "발자국동행보호자" }
            ?: ""
    }
    var nickname by remember { mutableStateOf(initialSafeOwnerName.ifBlank { userNickname.takeUnless { it == "홍길동" } ?: "" }) }
    var ownerRealNameState by remember { mutableStateOf(initialSafeOwnerName) }
    var userPhoneState by remember(userPhone) { mutableStateOf(userPhone) }
    var addressState by remember(userAddress) { mutableStateOf(userAddress) }
    var detailAddressState by remember(userDetailAddress) { mutableStateOf(userDetailAddress) }
    var profileImageState by remember(userProfileImage) { mutableStateOf(userProfileImage) }
    var isEditingProfile by remember {
        mutableStateOf(userPhone.isBlank() || userAddress.isBlank())
    }
    val myPageCoroutineScope = rememberCoroutineScope()

    LaunchedEffect(userNickname) {
        val syncedName = PersistentStorageManager.loadOwnerRealName(context, "")
            .takeIf { it.isNotBlank() && it != "홍길동" }
            ?: userNickname.takeIf { it.isNotBlank() && it != "홍길동" && it != "발자국동행보호자" }
            ?: ""
        if (!isEditingProfile && syncedName.isNotBlank()) {
            ownerRealNameState = syncedName
            nickname = syncedName
        }
    }

    val latestOwnerDraft = rememberUpdatedState(ownerRealNameState)
    val latestPhoneDraft = rememberUpdatedState(userPhoneState)
    val latestAddrDraft = rememberUpdatedState(addressState)
    val latestDetailDraft = rememberUpdatedState(detailAddressState)
    val latestProfileImgDraft = rememberUpdatedState(profileImageState)
    val latestOnUpdateProfile = rememberUpdatedState(onUpdateProfile)
    val latestSavedNick = rememberUpdatedState(userNickname)
    val latestSavedPhone = rememberUpdatedState(userPhone)
    val latestSavedAddr = rememberUpdatedState(userAddress)
    val latestSavedDetail = rememberUpdatedState(userDetailAddress)

    DisposableEffect(Unit) {
        onDispose {
            val draftName = latestOwnerDraft.value.trim().takeUnless { it == "홍길동" }.orEmpty()
            val draftPhone = latestPhoneDraft.value.trim()
            val draftAddr = latestAddrDraft.value.trim()
            val draftDetail = latestDetailDraft.value.trim()
            val changed = (draftName.isNotBlank() && draftName != latestSavedNick.value.trim()) ||
                draftPhone != latestSavedPhone.value.trim() ||
                draftAddr != latestSavedAddr.value.trim() ||
                draftDetail != latestSavedDetail.value.trim()
            if (changed) {
                val resolvedName = draftName.ifBlank {
                    PersistentStorageManager.loadOwnerRealName(context, "").trim().takeUnless { it == "홍길동" }.orEmpty()
                }
                val nowTs = System.currentTimeMillis()
                if (resolvedName.isNotBlank()) {
                    PersistentStorageManager.saveOwnerRealName(context, resolvedName, nowTs)
                    PersistentStorageManager.syncOwnerNameToMultiPetList(context, resolvedName)
                }
                PersistentStorageManager.saveUserProfile(
                    context = context,
                    nickname = resolvedName.ifBlank { latestSavedNick.value.trim() },
                    phone = draftPhone,
                    address = draftAddr,
                    detailAddress = draftDetail,
                    card = PersistentStorageManager.loadRegisteredCard(context),
                    profileImage = latestProfileImgDraft.value,
                    updatedAt = nowTs
                )
                latestOnUpdateProfile.value(
                    resolvedName.ifBlank { latestSavedNick.value.trim() },
                    draftPhone,
                    draftAddr,
                    draftDetail,
                    latestProfileImgDraft.value
                )
            }
        }
    }

    val profilePhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            myPageCoroutineScope.launch {
                val persisted = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val encoded = com.baldong.app.data.firebase.FirebaseSyncManager.encodeImageUriToDataUrl(context, uri.toString())
                    if (!encoded.isNullOrBlank() && encoded.startsWith("data:image")) {
                        encoded
                    } else {
                        com.baldong.app.util.saveImageToInternalStorage(context, uri, prefix = "user_profile")
                    }
                }
                if (!persisted.isNullOrBlank()) {
                    com.baldong.app.util.CloudBitmapCache.remove(persisted)
                    profileImageState = persisted
                    val safeName = ownerRealNameState.trim().takeUnless { it.isBlank() || it == "홍길동" }
                        ?: nickname.trim().takeUnless { it.isBlank() || it == "홍길동" }
                        ?: ""
                    onUpdateProfile(safeName, userPhoneState, addressState, detailAddressState, persisted)
                    Toast.makeText(context, "📸 프로필 사진이 정방향으로 저장되었습니다!", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "⚠️ 사진을 불러오지 못했습니다. 다른 사진을 선택해 주세요.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // State for Payment Card (null by default so no card is pre-registered)
    var registeredCard by remember(initialCard) { mutableStateOf(initialCard) }
    var showAddCardDialog by remember { mutableStateOf(false) }
    var newCardNumber by remember { mutableStateOf("") }
    var newCardExpiry by remember { mutableStateOf("") }

    // State for Push Notification & Terms Dialog
    val pushPrefs = remember(context) { context.getSharedPreferences("BaljagukAppDiskPrefs", android.content.Context.MODE_PRIVATE) }
    var pushEnabled by remember { mutableStateOf(pushPrefs.getBoolean("push_notifications_enabled", true)) }
    var showTermsDialog by remember { mutableStateOf(false) }
    var showAddressSearchDialog by remember { mutableStateOf(false) }
    val detailAddressFocusRequester = remember { FocusRequester() }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. 내 프로필 요약 + 접기/펼치기 회원 정보 수정 카드
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color(0xFFB08968))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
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
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFFE0F2FE),
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("👤", fontSize = 20.sp)
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = ownerRealNameState.ifBlank { "보호자님" },
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 16.sp,
                                    color = Color(0xFF0F172A),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = userPhoneState.ifBlank { "연락처 미등록" },
                                    fontSize = 12.sp,
                                    color = Color(0xFF475569),
                                    maxLines = 1
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { isEditingProfile = !isEditingProfile },
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, Color(0xFF0284C7)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Text(
                                text = if (isEditingProfile) "접기 ▲" else "✏️ 정보 수정",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0284C7)
                            )
                        }
                    }

                    // 요약 주소 줄 (접혀 있을 때도 한눈에 확인)
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                    ) {
                        val fullAddressSummary = listOf(addressState.trim(), detailAddressState.trim())
                            .filter { it.isNotBlank() }
                            .joinToString(" ")
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("📍", fontSize = 13.sp)
                            Text(
                                text = fullAddressSummary.ifBlank { "자택 주소를 등록하면 예약 시 자동 입력됩니다." },
                                fontSize = 12.sp,
                                color = if (fullAddressSummary.isNotBlank()) Color(0xFF334155) else Color(0xFF94A3B8),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (isEditingProfile) {
                        HorizontalDivider(color = Color(0xFFE2E8F0))

                        OutlinedTextField(
                            value = ownerRealNameState,
                            onValueChange = {
                                ownerRealNameState = it
                                nickname = it
                            },
                            label = { Text("보호자 실명") },
                            placeholder = { Text("예: 홍길동") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = userPhoneState,
                            onValueChange = { userPhoneState = it },
                            label = { Text("보호자 휴대폰 번호") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "📍 보호자 자택 주소 (도로명)",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF334155)
                                )
                                Button(
                                    onClick = { showAddressSearchDialog = true },
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Text("🔍 우편번호 · 주소 검색", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }

                            OutlinedTextField(
                                value = addressState,
                                onValueChange = { addressState = it },
                                placeholder = { Text("위 [주소 검색] 버튼으로 도로명 주소를 검색해 주세요", fontSize = 12.sp) },
                                maxLines = 2,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        OutlinedTextField(
                            value = detailAddressState,
                            onValueChange = { detailAddressState = it },
                            label = { Text("🏢 자택 상세 주소 (동/호수)") },
                            placeholder = { Text("예: 101동 1502호") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(detailAddressFocusRequester)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = {
                                    val cleanRealName = ownerRealNameState.trim()
                                        .takeUnless { it.isBlank() || it == "홍길동" }
                                        ?: nickname.trim().takeUnless { it.isBlank() || it == "홍길동" }
                                        ?: ""
                                    val cleanPhone = userPhoneState.trim()
                                    val cleanAddress = addressState.trim()
                                    val cleanDetail = detailAddressState.trim()
                                    val nowTs = System.currentTimeMillis()
                                    ownerRealNameState = cleanRealName
                                    nickname = cleanRealName
                                    userPhoneState = cleanPhone
                                    addressState = cleanAddress
                                    detailAddressState = cleanDetail

                                    PersistentStorageManager.saveOwnerRealName(context, cleanRealName, nowTs)
                                    PersistentStorageManager.saveUserProfile(
                                        context = context,
                                        nickname = cleanRealName,
                                        phone = cleanPhone,
                                        address = cleanAddress,
                                        detailAddress = cleanDetail,
                                        card = PersistentStorageManager.loadRegisteredCard(context),
                                        profileImage = profileImageState,
                                        updatedAt = nowTs
                                    )
                                    PersistentStorageManager.syncOwnerNameToMultiPetList(context, cleanRealName)
                                    val existingPetName = PersistentStorageManager.loadPetName(context, "")
                                    if (existingPetName.isNotBlank()) {
                                        PersistentStorageManager.savePetProfile(
                                            context = context,
                                            imageUriStr = PersistentStorageManager.loadPetImageUri(context),
                                            species = PersistentStorageManager.loadPetSpecies(context, "강아지"),
                                            name = existingPetName,
                                            owner = cleanRealName,
                                            type = PersistentStorageManager.loadPetType(context, ""),
                                            gender = PersistentStorageManager.loadPetGender(context, "남아"),
                                            neutered = PersistentStorageManager.loadPetNeutered(context, true),
                                            weight = PersistentStorageManager.loadPetWeight(context, ""),
                                            hospital = PersistentStorageManager.loadPetHospital(context, ""),
                                            symptoms = PersistentStorageManager.loadPetSymptoms(context, ""),
                                            birthMillis = PersistentStorageManager.loadPetBirthMillis(context),
                                            isRegistered = PersistentStorageManager.loadPetRegistered(context, false)
                                        )
                                    }
                                    onUpdateProfile(cleanRealName, cleanPhone, cleanAddress, cleanDetail, profileImageState)
                                    isEditingProfile = false
                                    Toast.makeText(context, "💾 보호자 프로필 및 주소가 안전하게 저장되었습니다.", Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                            ) {
                                Text("프로필 정보 변경 저장", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // 2. 안심 결제 수단 세팅 안내 카드 (전자금융거래법 준수: 카드번호 직접 수집 및 저장 100% 금지)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color(0xFFE2E8F0))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("💳", fontSize = 18.sp)
                            Text("안심 결제 수단 안내", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                        }
                        Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFDCFCE7)) {
                            Text("🔒 보안 준수", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF15803D), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                    }
                    Text(
                        "• 전자금융거래법 준수: 카드번호 및 금융 정보는 어플에 일체 직접 수집/저장되지 않으며, 예약 시 정식 PG사를 통해 사전 가결제 승인이 진행됩니다.\n" +
                        "• 지원 결제 수단: 네이버페이, 카카오페이, 토스페이, 신용/체크카드 사전 가승인.",
                        fontSize = 11.sp,
                        color = Color(0xFF475569),
                        lineHeight = 15.sp
                    )
                }
            }
        }

        // 2-2. 💰 내 계정 적립 포인트 탭 (프로필 설정 & 결제 카드 바로 아래 배치)
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showPointHistoryDialog = true },
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.5.dp, Color(0xFFD97706))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // 상단 헤더: 타이틀 & 계정 태그
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "💰 내 포인트 · 보유 쿠폰",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = Color(0xFF0F172A),
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFE0F2FE)) {
                            Text(
                                text = "계정: ${(currentUserEmail.ifBlank { currentUserId }).ifBlank { userNickname }}",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0284C7),
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                    .widthIn(max = 140.dp)
                            )
                        }
                    }

                    // 🌟 가로로 깔끔하고 큼직하게 보이는 메인 포인트 현황 배너
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFFEF3C7),
                        border = BorderStroke(1.dp, Color(0xFFF59E0B))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    "현재 보유 포인트",
                                    fontSize = 12.sp,
                                    color = Color(0xFF92400E),
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "1P = 1원 예약 시 즉시 차감",
                                    fontSize = 11.sp,
                                    color = Color(0xFFB45309)
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(userPoints),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 22.sp,
                                    color = Color(0xFFD97706),
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = "P",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = Color(0xFFB45309),
                                    modifier = Modifier.padding(bottom = 2.dp),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    // 🎟️ 보유 할인 쿠폰 요약 배너 (터치 시 쿠폰함 팝업)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showCouponDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFEEF2FF),
                        border = BorderStroke(1.dp, Color(0xFFC7D2FE))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    "🎟️ 보유 할인 쿠폰",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF3730A3)
                                )
                                Text(
                                    if (availableCoupons.isNotEmpty()) "예약 시 터치 한 번으로 즉시 할인 적용" else "현재 사용 가능한 쿠폰이 없습니다",
                                    fontSize = 10.5.sp,
                                    color = Color(0xFF4F46E5)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFF4F46E5)
                            ) {
                                Text(
                                    "${availableCoupons.size}장 보기 ➔",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    // ⏳ 1년 뒤 소멸 고지 배너
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFFFFBEB),
                        border = BorderStroke(1.dp, Color(0xFFFDE68A))
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                "⚠️ 미사용 포인트 자동 소멸 안내 (유효기간 1년)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.5.sp,
                                color = Color(0xFFB45309)
                            )
                            Text(
                                "• 적립된 모든 포인트는 적립일로부터 1년(365일) 동안 사용 가능하며, 사용하지 않은 포인트는 1년 뒤 자동 소멸됩니다.",
                                fontSize = 10.5.sp,
                                color = Color(0xFF92400E),
                                lineHeight = 14.sp
                            )
                            Text(
                                "• 어디서 적립되었고 어느 예약에서 차감 사용했는지 아래 내역보기에서 실시간 확인 가능합니다.",
                                fontSize = 10.5.sp,
                                color = Color(0xFF92400E),
                                lineHeight = 14.sp
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showPointHistoryDialog = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color(0xFF0284C7))
                        ) {
                            Text("📋 적립/차감/소멸 내역", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF0284C7))
                        }

                        Button(
                            onClick = { showEventDialog = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706))
                        ) {
                            Text("🎁 이벤트 탭 열기", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.White)
                        }
                    }
                }
            }
        }

        // 3. 고객센터 전화번호 및 안내
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color(0xFFB08968))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("🎧 발자국동행 고객센터", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                    
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF8FAFC)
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
                                Text("📞 대표 전화번호", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text("010-3786-5394", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0284C7))
                            }
                            HorizontalDivider()
                            Text("• 운영시간: 연중무휴 09:00 ~ 19:00", fontSize = 11.sp, color = Color.Gray)
                            Text("• 🚨 긴급출동: 운영시간(09:00~19:00) 내 최우선 배차 (19시 이후 심야 출동 불가)", fontSize = 11.sp, color = Color(0xFFD32F2F), fontWeight = FontWeight.Medium)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                try {
                                    val intent = Intent(Intent.ACTION_DIAL, "tel:01037865394".toUri())
                                    context.startActivity(intent)
                                } catch (_: Exception) {
                                    Toast.makeText(context, "전화 앱을 열 수 없습니다.", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                        ) {
                            Text("📞 고객센터 전화걸기", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }

                        OutlinedButton(
                            onClick = {
                                try {
                                    val emailIntent = Intent(Intent.ACTION_SENDTO).apply {
                                        data = "mailto:k7turbo@naver.com".toUri()
                                        putExtra(Intent.EXTRA_SUBJECT, "[발자국동행] 1:1 고객 문의 접수")
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            "회원명: $userNickname\n연락처: $userPhone\n\n[문의 내용]:\n"
                                        )
                                    }
                                    context.startActivity(Intent.createChooser(emailIntent, "관리자에게 문의 이메일 발송"))
                                } catch (_: Exception) {
                                    Toast.makeText(context, "이메일 앱을 열 수 없습니다. (k7turbo@naver.com)", Toast.LENGTH_LONG).show()
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("✉️ 대표 1:1 문의", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                        }
                    }
                }
            }
        }

        // 4. 서비스 설정 및 안내
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color(0xFFB08968))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("⚙️ 서비스 설정 및 안내", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("응급 출동 및 상태 알림 수신", fontSize = 14.sp)
                        Switch(
                            checked = pushEnabled,
                            onCheckedChange = { enabled ->
                                pushEnabled = enabled
                                pushPrefs.edit().putBoolean("push_notifications_enabled", enabled).apply()
                                try {
                                    val fcm = com.google.firebase.messaging.FirebaseMessaging.getInstance()
                                    if (enabled) fcm.subscribeToTopic("all_users") else fcm.unsubscribeFromTopic("all_users")
                                } catch (_: Exception) {}
                                Toast.makeText(
                                    context,
                                    if (enabled) "🔔 푸시 알림 수신이 켜졌습니다." else "🔕 푸시 알림 수신이 꺼졌습니다.",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        )
                    }

                    HorizontalDivider()

                    TextButton(
                        onClick = {
                            showEventDialog = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("⭐", fontSize = 14.sp)
                                Text("구글 플레이스토어 앱 평가 및 리뷰 작성 (+3,000P)", color = Color(0xFFD97706), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                            Text("➔", color = Color(0xFFD97706), fontSize = 13.sp)
                        }
                    }

                    HorizontalDivider()

                    TextButton(
                        onClick = { showTermsDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("서비스 이용약관 및 개인정보 처리방침", color = Color(0xFF475569), fontSize = 13.sp)
                            Text("➔", color = Color.Gray, fontSize = 13.sp)
                        }
                    }

                    HorizontalDivider()

                    TextButton(
                        onClick = { showLogoutConfirmDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("🚪 로그아웃", color = Color(0xFF475569), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text("➔", color = Color.Gray, fontSize = 13.sp)
                        }
                    }

                    HorizontalDivider()

                    TextButton(
                        onClick = { showDeleteAccountDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("회원 탈퇴 (계정 및 데이터 영구 파기)", color = Color(0xFFEF4444), fontSize = 13.sp)
                            Text("➔", color = Color(0xFFEF4444), fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        // 4-2. 🔒 AES-256 금융급 보안 및 DB 보호 시스템 가동 안내 카드 (하단 배치)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFF0FDF4)),
                border = BorderStroke(1.dp, Color(0xFFBBF7D0))
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("🔒", fontSize = 24.sp)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("AES-256 금융급 데이터베이스 암호화 적용 중", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF15803D))
                        Text("보호자 개인정보 및 자택 도어락 출입 정보는 시한부 암호화 처리되며 이송 완료 즉시 시스템에서 영구 파기됩니다.", fontSize = 10.sp, color = Color(0xFF166534), lineHeight = 14.sp)
                    }
                }
            }
        }

        // 5. 🏢 사업자 정보 및 법적 고지 (전자상거래 등에서의 소비자보호법 준수)
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 12.dp),
                color = Color.Transparent
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        "(주)위드파우 | 대표자: 최지훈, 이선하",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A)
                    )
                    Text(
                        "브랜드: 발자국동행 (반려동물 안심 이동 케어 & 병원 진료 동행)",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF334155)
                    )
                    Text(
                        "사업장 소재지: 부산광역시 (정식 사업자 등록 후 공시 예정)",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF334155)
                    )
                    Text(
                        "고객센터: 010-3786-5394 (발자국동행 관제센터 | 운영시간: 연중무휴 09:00~19:00)",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1E293B)
                    )
                    Text(
                        "사업자등록번호: 등록 준비 중 | 통신판매업신고: 등록 준비 중",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF334155)
                    )
                    Text(
                        "공식 웹사이트: www.baldong.com | 이메일: k7turbo@naver.com",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF334155)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "(주)위드파우의 '발자국동행'은 동물병원 진료 동행 및 반려동물 안심 케어 중개 서비스를 제공하며, 고객 보호를 위한 안전결제 정책을 준수합니다.",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF475569),
                        lineHeight = 13.sp
                    )
                    Text(
                        "Copyright © 2026 WithPaw Inc. All rights reserved.",
                        fontSize = 9.sp,
                        color = Color(0xFF64748B),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    // 🎟️ 보유 쿠폰함 팝업 다이얼로그
    if (showCouponDialog) {
        AlertDialog(
            onDismissRequest = { showCouponDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("🎟️", fontSize = 18.sp)
                    Text("내 보유 쿠폰함 (${availableCoupons.size}장 사용 가능)", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            },
            text = {
                if (couponList.isEmpty()) {
                    Text("현재 보유 중인 쿠폰이 없습니다.", fontSize = 13.sp, color = Color.Gray)
                } else {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    ) {
                        couponList.forEach { c ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                color = if (c.isUsed) Color(0xFFF1F5F9) else Color(0xFFEEF2FF),
                                border = BorderStroke(1.dp, if (c.isUsed) Color(0xFFCBD5E1) else Color(0xFFA5B4FC))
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
                                        Text(
                                            text = "${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(c.discountAmount)}원 할인",
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 15.sp,
                                            color = if (c.isUsed) Color(0xFF94A3B8) else Color(0xFF4338CA)
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = if (c.isUsed) Color(0xFFE2E8F0) else Color(0xFFDCFCE7)
                                        ) {
                                            Text(
                                                text = if (c.isUsed) "사용 완료" else "사용 가능",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (c.isUsed) Color(0xFF64748B) else Color(0xFF15803D),
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(c.title, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                                    if (c.validUntil.isNotBlank()) {
                                        Text(
                                            "유효기간: ~${c.validUntil} · 최소 주문 ${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(c.minOrderAmount)}원",
                                            fontSize = 11.sp,
                                            color = Color(0xFF64748B)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showCouponDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                ) {
                    Text("확인", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // 🚪 로그아웃 확인 다이얼로그
    if (showLogoutConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirmDialog = false },
            title = { Text("로그아웃", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = { Text("발자국동행 계정에서 로그아웃하시겠습니까?", fontSize = 13.5.sp, color = Color(0xFF334155)) },
            confirmButton = {
                Button(
                    onClick = {
                        showLogoutConfirmDialog = false
                        onLogout()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Text("로그아웃", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutConfirmDialog = false }) {
                    Text("취소")
                }
            }
        )
    }

    // 📮 보호자 자택 우편번호 · 도로명 주소 검색 다이얼로그 (카카오 우편번호 서비스)
    if (showAddressSearchDialog) {
        PostalCodeSearchDialog(
            onDismiss = { showAddressSearchDialog = false },
            onAddressSelected = { zip, roadAddr ->
                val formattedAddr = if (zip.isNotBlank()) "[$zip] $roadAddr" else roadAddr
                val cleanRealName = ownerRealNameState.trim().ifBlank { nickname.trim() }
                addressState = formattedAddr
                PersistentStorageManager.saveOwnerRealName(context, cleanRealName)
                onUpdateProfile(cleanRealName, userPhoneState.trim(), formattedAddr, detailAddressState.trim(), profileImageState)
                Toast.makeText(
                    context,
                    "📮 도로명 주소가 자동 저장되었습니다. 상세 주소(동/호수)를 입력 후 변경 저장해 주세요!",
                    Toast.LENGTH_SHORT
                ).show()
                try {
                    detailAddressFocusRequester.requestFocus()
                } catch (_: Exception) {}
            }
        )
    }

    // 서비스 이용약관 및 개인정보 처리방침 팝업 다이얼로그
    if (showTermsDialog) {
        AlertDialog(
            onDismissRequest = { showTermsDialog = false },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("📜", fontSize = 20.sp)
                    Text("서비스 이용약관 & 개인정보 처리방침", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            },
            text = {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(380.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Text("제 1 조 (목적 및 서비스 개요)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                        Text(
                            "본 약관은 '발자국동행'이 제공하는 반려동물 안심 이동 케어, 병원 진료 동행, 긴급 출동 서비스 및 이에 수반되는 제반 서비스의 이용 조건 및 절차를 규정함을 목적으로 합니다.",
                            fontSize = 11.sp,
                            color = Color(0xFF475569),
                            lineHeight = 15.sp
                        )
                    }

                    item {
                        HorizontalDivider()
                        Text("제 2 조 (수집하는 개인정보 항목 및 목적)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                        Text(
                            "• 수집 항목: 보호자 실명, 비상 연락처, 닉네임, GPS 위치 정보, 반려동물 정보(이름, 품종, 생년월일, 기저질환 및 진료 내역), 결제 카드 정보.\n" +
                            "• 이용 목적: 픽업 드라이버 최단거리 배차, 응급센터 최우선 이송, 제휴 동물병원 진료 동행 및 리포트 전달.",
                            fontSize = 11.sp,
                            color = Color(0xFF475569),
                            lineHeight = 15.sp
                        )
                    }

                    item {
                        HorizontalDivider()
                        Text("제 3 조 (위치 기반 서비스 이용)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                        Text(
                            "회사는 보호자와 반려동물의 안전한 이송 및 최우선 드라이버 배차를 위해 스마트폰의 GPS 위치 정보를 수집 및 활용합니다. 위치 정보는 서비스 제공 목적 외에 타 용도로 이용되지 않습니다.",
                            fontSize = 11.sp,
                            color = Color(0xFF475569),
                            lineHeight = 15.sp
                        )
                    }

                    item {
                        HorizontalDivider()
                        Text("제 4 조 (실시간 바디캠 연동 및 안전 동행)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                        Text(
                            "보호자 미동승 진료 동행 시 아이의 안전 확보 및 이동 과정을 확인하실 수 있도록 픽업 및 이동 구간에서 실시간 바디캠 촬영 및 스트리밍이 수행될 수 있습니다.",
                            fontSize = 11.sp,
                            color = Color(0xFF475569),
                            lineHeight = 15.sp
                        )
                    }

                    item {
                        HorizontalDivider()
                        Text("제 5 조 (개인정보의 보유 및 파기 기간)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                        Text(
                            "회원의 개인정보는 회원 탈퇴 시 즉시 파기합니다. 단, 전자상거래 등에서의 소비자보호에 관한 법률 등 관계 법령에 따라 거래 내역 및 결제 기록은 5년간 안전하게 보관될 수 있습니다.",
                            fontSize = 11.sp,
                            color = Color(0xFF475569),
                            lineHeight = 15.sp
                        )
                    }
                }
            },
            confirmButton = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            try {
                                val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://baldong.com/privacy.html"))
                                context.startActivity(intent)
                            } catch (_: Exception) {}
                        }
                    ) {
                        Text("🌐 웹 약관 전문 보기", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                    }

                    Button(
                        onClick = { showTermsDialog = false },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                    ) {
                        Text("확인 및 동의", fontWeight = FontWeight.Bold)
                    }
                }
            }
        )
    }

    // ⚠️ 회원 탈퇴 및 계정/데이터 영구 삭제 다이얼로그 (구글 플레이 정책 필수 준수)
    if (showDeleteAccountDialog) {
        var isDeletingAccount by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { if (!isDeletingAccount) showDeleteAccountDialog = false },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("⚠️", fontSize = 20.sp)
                    Text("회원 탈퇴 및 계정 영구 삭제", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFFDC2626))
                }
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    Text(
                        "회원 탈퇴를 진행하시면 Google Play 데이터 보호 정책 및 개인정보 처리방침에 따라 모든 개인 데이터가 복구 불가능하도록 즉시 영구 파기됩니다.",
                        fontSize = 12.5.sp,
                        color = Color(0xFF334155),
                        lineHeight = 17.sp
                    )

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFFEF2F2),
                        border = BorderStroke(1.dp, Color(0xFFFECACA)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("🗑️ 영구 파기되는 데이터 항목 (복구 불가)", fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = Color(0xFF991B1B))
                            Text("• 회원 프로필 (이름, 닉네임, 연락처, 자택 주소)", fontSize = 11.sp, color = Color(0xFF7F1D1D))
                            Text("• 등록된 모든 반려동물 정보 (사진, 품종, 병력, 복약 기록)", fontSize = 11.sp, color = Color(0xFF7F1D1D))
                            Text("• 전체 예약 내역 및 실시간 이동 동행 기록", fontSize = 11.sp, color = Color(0xFF7F1D1D))
                            Text("• 암호화 저장된 현관 도어락 비밀번호 및 출입 메모", fontSize = 11.sp, color = Color(0xFF7F1D1D))
                            Text("• 보유 포인트(${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(userPoints)} P) 및 보유 쿠폰 전액 즉시 소멸", fontSize = 11.sp, color = Color(0xFF7F1D1D), fontWeight = FontWeight.Bold)
                            Text("• Cloud Firestore 서버 및 디바이스 로컬 저장소 동시 영구 삭제", fontSize = 11.sp, color = Color(0xFF7F1D1D))
                        }
                    }

                    Text(
                        "탈퇴 후에는 동일 계정으로 재가입하더라도 이전 데이터를 복구할 수 없습니다. 정말로 탈퇴하시겠습니까?",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp,
                        color = Color(0xFFDC2626),
                        lineHeight = 17.sp
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !isDeletingAccount,
                    onClick = {
                        if (isDeletingAccount) return@Button
                        isDeletingAccount = true
                        val uid = PersistentStorageManager.loadUserId(context)
                        val uEmail = PersistentStorageManager.loadUserEmail(context)
                        val uPhone = userPhone.takeIf { it != "010-1234-5678" } ?: PersistentStorageManager.loadUserPhone(context, "")

                        val completedFlag = java.util.concurrent.atomic.AtomicBoolean(false)
                        val finishAccountDeletion = {
                            if (completedFlag.compareAndSet(false, true)) {
                                // 2. Google Sign-In 계정 연동 해제 (토큰 및 권한 철회하여 재로그인 시 신규 가입 유도)
                                try {
                                    val gso = com.google.android.gms.auth.api.signin.GoogleSignInOptions.Builder(
                                        com.google.android.gms.auth.api.signin.GoogleSignInOptions.DEFAULT_SIGN_IN
                                    ).build()
                                    val googleClient = com.google.android.gms.auth.api.signin.GoogleSignIn.getClient(context, gso)
                                    googleClient.revokeAccess()
                                    googleClient.signOut()
                                } catch (_: Exception) {}

                                // 3. 카카오 계정 연동 해제 (앱 연결 해제)
                                try {
                                    com.kakao.sdk.user.UserApiClient.instance.unlink { }
                                } catch (_: Exception) {}

                                // 4. Firebase Auth 계정 삭제 시도 및 로그아웃 (Cloud Firestore 삭제 완료 후 실행)
                                try {
                                    val firebaseAuth = com.google.firebase.auth.FirebaseAuth.getInstance()
                                    val fbUser = firebaseAuth.currentUser
                                    if (fbUser != null) {
                                        fbUser.delete().addOnCompleteListener {
                                            try { firebaseAuth.signOut() } catch (_: Exception) {}
                                        }
                                    } else {
                                        firebaseAuth.signOut()
                                    }
                                } catch (_: Exception) {}

                                // 5. 로컬 SharedPreferences 모든 세션/데이터 완전 초기화
                                try {
                                    PersistentStorageManager.clearAllData(context)
                                } catch (_: Exception) {}

                                Toast.makeText(context, "회원 탈퇴가 완료되어 모든 데이터가 안전하게 파기되었습니다.", Toast.LENGTH_LONG).show()
                                isDeletingAccount = false
                                showDeleteAccountDialog = false
                                onDeleteAccount()
                            }
                        }

                        // 오프라인/지연 상황에서도 탈퇴 흐름이 멈추지 않도록 3초 안전 타임아웃 보장
                        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                            finishAccountDeletion()
                        }, 3000L)

                        // 1. Cloud Firestore users / orders 컬렉션에서 해당 회원 정보 영구 삭제 완료 후 로그아웃 진행
                        FirebaseSyncManager.deleteUserProfileFromCloud(
                            userId = uid,
                            email = uEmail,
                            phone = uPhone,
                            onComplete = {
                                android.os.Handler(android.os.Looper.getMainLooper()).post {
                                    finishAccountDeletion()
                                }
                            }
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Text(if (isDeletingAccount) "데이터 파기 중..." else "탈퇴 및 데이터 파기", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    enabled = !isDeletingAccount,
                    onClick = { showDeleteAccountDialog = false }
                ) {
                    Text("취소")
                }
            }
        )
    }

    // 5. 포인트 적립 / 사용처 차감 / 1년 소멸 상세 내역 팝업 다이얼로그
    if (showPointHistoryDialog) {
        PointHistoryDetailDialog(
            userId = (currentUserEmail.ifBlank { currentUserId }).ifBlank { userNickname },
            userPoints = userPoints,
            pointLogs = pointLogs,
            onDismiss = { showPointHistoryDialog = false }
        )
    }

    // 6. 마이페이지 내 이벤트 탭 다이얼로그
    if (showEventDialog) {
        EventAndPointRewardsDialog(
            isAdminUser = isAdminUser,
            userPoints = userPoints,
            userReferralCode = userReferralCode,
            userNickname = userNickname,
            userPhone = userPhone,
            onUpdatePoints = { newPts ->
                onUpdatePoints(newPts)
                pointLogRefreshKey++
            },
            onOpenPointHistory = {
                showEventDialog = false
                showPointHistoryDialog = true
            },
            onOpenPhotoReviewWrite = {
                showEventDialog = false
                showMyPageReviewWriteDialog = true
            },
            onDismiss = { showEventDialog = false }
        )
    }

    // 7. 마이페이지에서 사진+생생후기 작성하고 관리자 검토 후 3,000P 지급받는 다이얼로그
    if (showMyPageReviewWriteDialog) {
        PhotoReviewWriteDialog(
            authorName = "${userNickname.ifBlank { "발자국동행" }} 보호자님",
            petInfo = "내 반려동물",
            onReviewSubmitted = { newReview, hasPhoto ->
                val saved = PersistentStorageManager.loadReviewsList(context)
                saved.add(0, newReview)
                PersistentStorageManager.saveReviewsList(context, saved)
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
                    Toast.makeText(context, "📸 사진+생생후기 등록 완료! 관리자 검토 후 +3,000 포인트가 지급됩니다.", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(context, "소중한 이용 후기가 등록되었습니다! (사진 첨부 작성 시 관리자 검토 후 3,000P가 지급됩니다)", Toast.LENGTH_LONG).show()
                }
                showMyPageReviewWriteDialog = false
            },
            onDismiss = { showMyPageReviewWriteDialog = false }
        )
    }
}

// 💰 계정별 포인트 적립 / 사용처 차감 / 1년 후 자동 소멸 상세 내역 다이얼로그
@Composable
fun PointHistoryDetailDialog(
    userId: String,
    userPoints: Int,
    pointLogs: List<PointLog>,
    onDismiss: () -> Unit
) {
    var selectedFilter by remember { mutableIntStateOf(0) } // 0: 전체, 1: 적립(+), 2: 사용/차감(-)
    val filteredLogs = remember(pointLogs, selectedFilter) {
        when (selectedFilter) {
            1 -> pointLogs.filter { it.isEarned }
            2 -> pointLogs.filter { !it.isEarned }
            else -> pointLogs
        }
    }
    val totalEarned = remember(pointLogs) { pointLogs.filter { it.isEarned }.sumOf { kotlin.math.abs(it.amount) } }
    val totalUsed = remember(pointLogs) { pointLogs.filter { !it.isEarned }.sumOf { kotlin.math.abs(it.amount) } }
    val numFormat = remember { java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("💰", fontSize = 20.sp)
                    Text("내 계정 포인트 적립 • 사용 • 소멸 내역", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
                Text("계정: $userId", fontSize = 11.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(430.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFEF3C7),
                    border = BorderStroke(1.dp, Color(0xFFFDE68A))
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
                            Text("💰 현재 사용 가능 포인트", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF92400E))
                            Text(
                                "${numFormat.format(userPoints)} P",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 18.sp,
                                color = Color(0xFFD97706),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        HorizontalDivider(color = Color(0xFFFDE68A))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("➕ 총 누적 적립: +${numFormat.format(totalEarned)} P", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF16A34A))
                            Text("➖ 총 사용 차감: -${numFormat.format(totalUsed)} P", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626))
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            color = Color.White.copy(alpha = 0.85f)
                        ) {
                            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    "⚠️ 미사용 포인트 1년 뒤 소멸 고지",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.5.sp,
                                    color = Color(0xFFB45309)
                                )
                                Text(
                                    "적립된 모든 포인트는 적립일로부터 1년(365일)간 유효하며, 1년 동안 사용하지 않은 포인트는 적립 1년 뒤 자동 소멸됩니다.",
                                    fontSize = 10.sp,
                                    color = Color(0xFF78350F),
                                    lineHeight = 13.sp
                                )
                            }
                        }
                    }
                }

                // 필터 버튼 (전체 / 적립 내역 / 어디서 사용했는지 차감 내역)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        Pair(0, "전체 (${pointLogs.size})"),
                        Pair(1, "적립 (+)"),
                        Pair(2, "사용/차감 (-)")
                    ).forEach { (idx, label) ->
                        val selected = selectedFilter == idx
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) Color(0xFF0284C7) else Color(0xFFF1F5F9),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { selectedFilter = idx }
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) Color.White else Color(0xFF475569),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 6.dp)
                            )
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (filteredLogs.isEmpty()) {
                        item {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFF8FAFC)
                            ) {
                                Text(
                                    text = if (selectedFilter == 2) "아직 포인트를 차감 사용한 예약 내역이 없습니다." else "포인트 내역이 없습니다.",
                                    fontSize = 12.sp,
                                    color = Color.Gray,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(24.dp)
                                )
                            }
                        }
                    } else {
                        items(count = filteredLogs.size, key = { idx -> "${filteredLogs[idx].id}_$idx" }) { index ->
                            val log = filteredLogs[index]
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = if (log.isEarned) Color(0xFFF8FAFC) else Color(0xFFFEF2F2)),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (log.isEarned) Color(0xFFE2E8F0) else Color(0xFFFECACA))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(log.title, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = Color(0xFF0F172A))
                                        Text("일시: ${log.dateText}", fontSize = 10.5.sp, color = Color.Gray)
                                        if (log.expireDateText.isNotEmpty()) {
                                            Text(
                                                text = if (log.isEarned) "⏳ ${log.expireDateText}" else "💳 사용처/상태: ${log.expireDateText}",
                                                fontSize = 10.sp,
                                                color = if (log.isEarned) Color(0xFFD97706) else Color(0xFFDC2626),
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }

                                    Text(
                                        text = if (log.isEarned) "+${numFormat.format( kotlin.math.abs(log.amount) )} P" else "-${numFormat.format( kotlin.math.abs(log.amount) )} P",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 14.sp,
                                        color = if (log.isEarned) Color(0xFF16A34A) else Color(0xFFDC2626)
                                    )
                                }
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

// ⭐ 3번 업데이트: 구글 플레이스토어 리뷰 작성 팝업 및 +3,000P 자동 지급 다이얼로그
@Composable
fun GooglePlayReviewRewardDialog(
    currentUserId: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var isAwarded by remember(currentUserId) {
        mutableStateOf(PersistentStorageManager.isPlayStoreReviewClaimed(context, currentUserId))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("⭐", fontSize = 22.sp)
                    Text("구글 플레이스토어 리뷰 작성 이벤트", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                }
                Text("소중한 5점 리뷰 남기시고 +3,000P 받으세요!", fontSize = 11.5.sp, color = Color(0xFFD97706), fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "오늘 발자국동행 1:1 안심 케어 서비스에 만족하셨나요?\n" +
                    "구글 플레이스토어에 응원의 5점 리뷰를 남겨주시면, 감사 포인트 3,000P를 즉시 선물해 드립니다! 🎁",
                    fontSize = 12.5.sp,
                    color = Color(0xFF334155),
                    lineHeight = 18.sp
                )

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFFEF3C7),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("🎁", fontSize = 20.sp)
                        Column {
                            Text("리뷰 작성 참여시 계정당 1회 지급", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF92400E))
                            Text("현금처럼 즉시 차감 가능한 +3,000P 적립", fontSize = 11.sp, color = Color(0xFFB45309))
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val pkg = context.packageName
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        })
                    } catch (_: Exception) {
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg")).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            })
                        } catch (_: Exception) {
                            Toast.makeText(context, "스토어나 브라우저를 열 수 없습니다. Play 스토어에서 직접 검색해 주세요.", Toast.LENGTH_SHORT).show()
                        }
                    }

                    if (!isAwarded && !PersistentStorageManager.isPlayStoreReviewClaimed(context, currentUserId)) {
                        isAwarded = true
                        PersistentStorageManager.setPlayStoreReviewClaimed(context, true, currentUserId)
                        com.baldong.app.data.firebase.FirebaseSyncManager.adminAdjustUserPointsInCloud(
                            targetDocId = currentUserId,
                            deltaPoints = 3000,
                            reasonTitle = "⭐ [구글 플레이스토어] 5점 리뷰 작성 이벤트 +3,000P 적립"
                        ) { _, _ ->
                            Toast.makeText(context, "🎉 구글 플레이스토어 리뷰 참여 감사 선물! +3,000P가 적립되었습니다!", Toast.LENGTH_LONG).show()
                            onDismiss()
                        }
                    } else {
                        Toast.makeText(context, "이미 플레이스토어 리뷰 3,000P를 지급받으셨습니다.", Toast.LENGTH_SHORT).show()
                        onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706))
            ) {
                Text(if (isAwarded) "✅ 이미 지급 완료 (스토어 열기)" else "⭐ 5점 리뷰 남기기 (+3천P)", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("나중에 하기", color = Color.Gray)
            }
        }
    )
}

// 📸 사진+생생후기 작성 공용 다이얼로그 (사진 첨부 + 후기 작성 시 3,000P 즉시 지급)
@Composable
fun PhotoReviewWriteDialog(
    authorName: String,
    petInfo: String,
    onReviewSubmitted: (ReviewItem, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var reviewRating by remember { mutableIntStateOf(5) }
    var reviewText by remember { mutableStateOf("") }
    var reviewImageUri by remember { mutableStateOf<Uri?>(null) }

    val reviewPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let { picked ->
            val copied = com.baldong.app.util.saveImageToInternalStorage(context, picked, "photo_review")
            reviewImageUri = copied?.toUri() ?: picked
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("📸", fontSize = 20.sp)
                Text("생생 포토후기 작성 (+3,000P)", fontWeight = FontWeight.Bold, fontSize = 17.sp)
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
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFFEF3C7),
                    border = BorderStroke(1.dp, Color(0xFFF59E0B))
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("🎁 사진 + 생생후기 작성 시 관리자 검토 후 3,000P 지급!", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFFB45309))
                        Text("• 사진 1장 첨부 + 후기 글 작성 시 관리자 검토 완료 후 3,000 포인트가 적립됩니다.", fontSize = 10.5.sp, color = Color(0xFF92400E))
                        Text("• 지급된 포인트는 안 쓸 경우 적립일로부터 1년 뒤 자동 소멸됩니다.", fontSize = 10.sp, color = Color(0xFF78350F))
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("만족도 별점 선택", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        (1..5).forEach { star ->
                            Text(
                                text = if (star <= reviewRating) "⭐" else "☆",
                                fontSize = 28.sp,
                                modifier = Modifier.clickable { reviewRating = star }
                            )
                        }
                        Text("${reviewRating}.0 점", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFFF59E0B))
                    }
                }

                OutlinedTextField(
                    value = reviewText,
                    onValueChange = { reviewText = it },
                    label = { Text("생생 이용 후기 내용 작성") },
                    placeholder = { Text("발자국동행 안심 이동 케어 이용 소감을 남겨주세요.") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { reviewPhotoLauncher.launch("image/*") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, if (reviewImageUri != null) Color(0xFF16A34A) else Color(0xFF0284C7))
                    ) {
                        Text(
                            text = if (reviewImageUri != null) "✅ 사진 첨부 완료 (관리자 검토 후 +3,000P 지급 대상)" else "📷 사진 필수 첨부하기 (갤러리 선택 - 검토 후 +3,000P)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (reviewImageUri != null) Color(0xFF16A34A) else Color(0xFF0284C7)
                        )
                    }

                    reviewImageUri?.let { uri ->
                        val bitmap = com.baldong.app.util.rememberCloudImageBitmap(uri.toString())
                        bitmap?.let {
                            Image(
                                bitmap = it.asImageBitmap(),
                                contentDescription = "첨부 사진 미리보기",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(120.dp)
                                    .clip(RoundedCornerShape(8.dp)),
                                contentScale = ContentScale.Crop
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (reviewText.trim().isNotEmpty()) {
                        val sdf = SimpleDateFormat("yyyy.MM.dd", Locale.KOREA)
                        val newReview = ReviewItem(
                            authorName = authorName,
                            petInfo = petInfo,
                            rating = reviewRating,
                            serviceType = "🐾 발자국동행 안심 이동 서비스",
                            content = reviewText.trim(),
                            imageUri = reviewImageUri,
                            dateText = sdf.format(Date())
                        )
                        onReviewSubmitted(newReview, reviewImageUri != null)
                    } else {
                        Toast.makeText(context, "후기 내용을 입력해 주세요.", Toast.LENGTH_SHORT).show()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
            ) {
                Text(if (reviewImageUri != null) "후기 등록 및 3,000P 검토 신청" else "후기 등록하기", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("취소")
            }
        }
    )
}

// 🏥 펫보험 간편 청구서 자동 생성 다이얼로그 (메리츠, DB, KB, 현대해상 등 원터치 연동)
@Composable
fun PetInsuranceClaimDialog(
    booking: BookingItem,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("🏥", fontSize = 20.sp)
                Text("펫보험 원터치 간편 청구서", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().height(420.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFEFF6FF),
                        border = BorderStroke(1.dp, Color(0xFFBFDBFE))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("💡 펫보험금 청구 안내", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF1E40AF))
                            Text("가드가 수령해 온 병원 영수증과 수의사 정밀 소견서가 통합 정리되었습니다. 주요 펫보험사(메리츠, DB, KB 등) 팩스 및 앱 접수용으로 즉시 사용 가능합니다.", fontSize = 11.sp, color = Color(0xFF1E3A8A), lineHeight = 15.sp)
                        }
                    }
                }

                // 1. 피보험자 및 청구 대상 동물 정보
                item {
                    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White), border = BorderStroke(1.dp, Color(0xFFE2E8F0))) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("📋 1. 피보험자 및 반려동물 정보", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF0F172A))
                            Text("• 피보험자(보호자): ${booking.ownerName}", fontSize = 11.sp, color = Color(0xFF334155))
                            Text("• 청구 대상: ${booking.petName} (${booking.species})", fontSize = 11.sp, color = Color(0xFF334155))
                            Text("• 진료 동물병원: ${booking.hospitalName}", fontSize = 11.sp, color = Color(0xFF334155))
                            Text("• 진료 일시: ${booking.time}", fontSize = 11.sp, color = Color(0xFF334155))
                        }
                    }
                }

                // 2. 진단 소견 및 처방 내역
                item {
                    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White), border = BorderStroke(1.dp, Color(0xFFE2E8F0))) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("🩺 2. 수의사 진단 소견 & 처방", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF0F172A))
                            Text(booking.doctorNote.ifEmpty { "슬개골/내과/피부 등 정밀 검진 및 처방 수속 완료" }, fontSize = 11.sp, color = Color(0xFF334155), lineHeight = 15.sp)
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            Text("💊 처방 내역: ${booking.prescription.ifEmpty { "병원 처방약 수령 완료" }}", fontSize = 11.sp, color = Color(0xFF0284C7))
                        }
                    }
                }

                // 3. 주요 펫보험사 팩스/앱 바로가기 안내
                item {
                    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White), border = BorderStroke(1.dp, Color(0xFFCBD5E1))) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("🏢 3. 대표 펫보험사 팩스 청구 번호", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF0F172A))
                            Text("• 메리츠 펫퍼민트: 팩스 1688-0012", fontSize = 11.sp, color = Color(0xFFD97706), fontWeight = FontWeight.Bold)
                            Text("• DB손해보험 프로미펫: 팩스 0505-180-0012", fontSize = 11.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Bold)
                            Text("• KB손해보험 펫보험: 팩스 0505-060-0012", fontSize = 11.sp, color = Color(0xFF166534), fontWeight = FontWeight.Bold)
                            Text("• 현대해상 굿앤굿 펫: 팩스 0505-080-0012", fontSize = 11.sp, color = Color(0xFF7C3AED), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    com.baldong.app.util.ReportShareHelper.shareInsuranceClaimReport(context, booking)
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF166534))
            ) {
                Text("💬 보험사 청구서 공유/발송", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Button(
                onClick = {
                    com.baldong.app.util.ReportShareHelper.generateAndSavePdfReport(context, booking)
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
            ) {
                Text("📄 정식 PDF 서류 저장", fontWeight = FontWeight.Bold)
            }
        }
    )
}

// 🛡️ 최초 1회 본인 실명 & 휴대폰 안심 인증 다이얼로그
@Composable
fun IdentityVerificationDialog(
    initialName: String,
    initialPhone: String,
    onVerified: (realName: String, phone: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var realName by remember { mutableStateOf(initialName) }
    var phoneNum by remember { mutableStateOf(initialPhone) }
    var otpCode by remember { mutableStateOf("") }
    var generatedOtp by remember { mutableStateOf<String?>(null) }
    var isServerManagedOtp by remember { mutableStateOf(false) }
    var isSendingOtp by remember { mutableStateOf(false) }
    var isVerifyingOtp by remember { mutableStateOf(false) }
    var isCodeSent by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("🛡️", fontSize = 20.sp)
                Text("최초 1회 본인 실명 안심 인증", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("무인 픽업 및 긴급 케어의 안전을 위해 최초 1회 본인 실명 및 휴대폰 안심 인증이 필요합니다. (인증 후 평생 자동 패스)", fontSize = 11.5.sp, color = Color(0xFF475569))

                OutlinedTextField(
                    value = realName,
                    onValueChange = { realName = it },
                    label = { Text("보호자 실명 (성함)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                OutlinedTextField(
                    value = phoneNum,
                    onValueChange = { phoneNum = it },
                    label = { Text("휴대폰 번호 (010-XXXX-XXXX)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                if (!isCodeSent) {
                    Button(
                        enabled = !isSendingOtp,
                        onClick = {
                            if (realName.isBlank() || phoneNum.isBlank()) {
                                errorMessage = "실명과 휴대폰 번호를 모두 입력해 주세요."
                                return@Button
                            }
                            val digits = phoneNum.filter { it.isDigit() }
                            if (digits.length < 10) {
                                errorMessage = "올바른 휴대폰 번호(10~11자리)를 입력해 주세요."
                                return@Button
                            }
                            errorMessage = ""
                            isSendingOtp = true
                            val fallbackCode = (100000..999999).random().toString()
                            coroutineScope.launch {
                                val res = com.baldong.app.util.SmsGatewayManager.sendAuthCodeSms(
                                    context = context,
                                    receiverPhone = digits,
                                    code = fallbackCode
                                )
                                isSendingOtp = false
                                if (res.isSuccess) {
                                    isServerManagedOtp = res.isServerManaged
                                    generatedOtp = res.verificationCode.ifBlank { null }
                                    if (res.isSandbox && res.verificationCode.isNotBlank()) {
                                        otpCode = res.verificationCode
                                    }
                                    isCodeSent = true
                                    Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
                                } else {
                                    errorMessage = res.message.ifBlank { "인증번호 발송에 실패했습니다." }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(if (isSendingOtp) "⏳ 인증번호 발송 중..." else "📱 안심 인증번호 발송", fontWeight = FontWeight.Bold)
                    }
                } else {
                    OutlinedTextField(
                        value = otpCode,
                        onValueChange = { otpCode = it },
                        label = { Text(if (!generatedOtp.isNullOrBlank()) "SMS 6자리 안심 인증번호 (자동 입력됨)" else "문자로 받은 6자리 인증번호 입력") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    if (!generatedOtp.isNullOrBlank()) {
                        Text("✨ 테스트 안심 인증번호 [$generatedOtp]가 자동 입력되었습니다. 아래 [인증 완료]를 눌러주세요.", fontSize = 11.sp, color = Color(0xFF166534), fontWeight = FontWeight.Bold)
                    } else {
                        Text("📩 휴대폰 문자로 발송된 6자리 인증번호를 입력해 주세요.", fontSize = 11.sp, color = Color(0xFF0369A1), fontWeight = FontWeight.Bold)
                    }
                }

                if (errorMessage.isNotEmpty()) {
                    Text(errorMessage, fontSize = 11.sp, color = Color(0xFFDC2626), fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {
            if (isCodeSent) {
                Button(
                    enabled = !isVerifyingOtp,
                    onClick = {
                        val trimmedCode = otpCode.trim()
                        if (trimmedCode.length != 6) {
                            errorMessage = "❌ 6자리 인증번호를 입력해 주세요."
                            return@Button
                        }
                        if (isServerManagedOtp) {
                            isVerifyingOtp = true
                            errorMessage = ""
                            val digits = phoneNum.filter { it.isDigit() }
                            coroutineScope.launch {
                                val verifyRes = com.baldong.app.data.firebase.BaldongCloudFunctionsClient
                                    .verifySmsCode(digits, trimmedCode)
                                isVerifyingOtp = false
                                if (verifyRes.ok && verifyRes.result != null) {
                                    val verified = verifyRes.result.optBoolean("verified", false)
                                    if (verified) {
                                        Toast.makeText(context, "✅ 본인 실명 인증이 정상 완료되었습니다!", Toast.LENGTH_SHORT).show()
                                        onVerified(realName.trim(), phoneNum.trim())
                                    } else {
                                        errorMessage = verifyRes.result.optString("reason").ifBlank { "❌ 인증번호가 일치하지 않습니다." }
                                    }
                                } else if (!generatedOtp.isNullOrBlank() && trimmedCode == generatedOtp) {
                                    Toast.makeText(context, "✅ 본인 실명 인증이 정상 완료되었습니다!", Toast.LENGTH_SHORT).show()
                                    onVerified(realName.trim(), phoneNum.trim())
                                } else {
                                    errorMessage = "❌ 인증번호 확인에 실패했습니다. 다시 시도해 주세요."
                                }
                            }
                        } else if (!generatedOtp.isNullOrBlank() && trimmedCode == generatedOtp) {
                            Toast.makeText(context, "✅ 본인 실명 인증이 정상 완료되었습니다!", Toast.LENGTH_SHORT).show()
                            onVerified(realName.trim(), phoneNum.trim())
                        } else {
                            errorMessage = "❌ 인증번호가 일치하지 않습니다."
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF166534))
                ) {
                    Text(if (isVerifyingOtp) "⏳ 확인 중..." else "인증 완료 & 예약 진행", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("취소", color = Color.Gray)
            }
        }
    )
}

// 🎯 3번: 매일 100% 당첨 출석체크 룰렛 모달 다이얼로그 (아름다운 캔버스 룰렛 디자인 & 500P 5% 확률 반영)
@Composable
fun AttendanceRouletteModal(
    todayYyyyMmDd: String,
    userPoints: Int,
    currentUserId: String,
    onPointEarned: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var isSpinning by remember { mutableStateOf(false) }
    var wonAmount by remember { mutableIntStateOf(0) }
    var winningSliceIndex by remember { mutableIntStateOf(-1) }
    var rotationAngle by remember { mutableFloatStateOf(0f) }

    val spinAnim = animateFloatAsState(
        targetValue = rotationAngle,
        animationSpec = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
        finishedListener = {
            if (wonAmount <= 0) return@animateFloatAsState
            isSpinning = false
            Toast.makeText(context, "🎉 축하합니다! 출석체크 룰렛에서 +${wonAmount}P 당첨되었습니다!", Toast.LENGTH_LONG).show()
            onPointEarned(wonAmount)
            onDismiss()
        }
    )

    data class SliceData(val label: String, val amount: Int, val color: Color)
    val sliceList = listOf(
        SliceData("500P (5%)", 500, Color(0xFFE11D48)), // Imperial Red
        SliceData("300P", 300, Color(0xFFF59E0B)),      // Amber Gold
        SliceData("200P", 200, Color(0xFF0284C7)),      // Sky Blue
        SliceData("100P", 100, Color(0xFF059669)),      // Emerald Green
        SliceData("50P", 50, Color(0xFF7C3AED))         // Royal Purple
    )

    AlertDialog(
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.9f),
        onDismissRequest = { if (!isSpinning) onDismiss() },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("🎯", fontSize = 22.sp)
                    Text("매일 100% 당첨 출석 룰렛", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = Color(0xFF0F172A))
                }
                Text("자정(00:00) 초기화 | 50P ~ 500P 무작위 당첨", fontSize = 11.5.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 🎰 아름다운 캔버스 룰렛 휠 Container
                Box(
                    modifier = Modifier.size(240.dp),
                    contentAlignment = Alignment.Center
                ) {
                    // 회전하는 룰렛 바퀴 (Canvas)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(rotationZ = spinAnim.value),
                        contentAlignment = Alignment.Center
                    ) {
                        androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val radius = size.width / 2f - 8.dp.toPx()
                            val sweepAngle = 360f / sliceList.size

                            // 1. 5가지 색상의 룰렛 조각 (Arc)
                            sliceList.forEachIndexed { idx, slice ->
                                val startAngle = -90f + (idx * sweepAngle)
                                drawArc(
                                    color = slice.color,
                                    startAngle = startAngle,
                                    sweepAngle = sweepAngle,
                                    useCenter = true,
                                    topLeft = Offset(center.x - radius, center.y - radius),
                                    size = androidx.compose.ui.geometry.Size(radius * 2, radius * 2)
                                )
                            }

                            // 2. 조각 경계선 (Separator Lines)
                            sliceList.forEachIndexed { idx, _ ->
                                val startAngleRad = Math.toRadians((-90f + idx * sweepAngle).toDouble())
                                val lineEnd = Offset(
                                    x = center.x + radius * kotlin.math.cos(startAngleRad).toFloat(),
                                    y = center.y + radius * kotlin.math.sin(startAngleRad).toFloat()
                                )
                                drawLine(
                                    color = Color.White.copy(alpha = 0.8f),
                                    start = center,
                                    end = lineEnd,
                                    strokeWidth = 3.dp.toPx()
                                )
                            }

                            // 3. 황금 테두리 외곽 링
                            drawCircle(
                                color = Color(0xFFF59E0B),
                                radius = radius,
                                center = center,
                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 6.dp.toPx())
                            )

                            // 4. LED 테두리 전구 라이트 10개
                            val ledCount = 10
                            for (l in 0 until ledCount) {
                                val ledAngleRad = Math.toRadians((l * (360f / ledCount)).toDouble())
                                val ledPos = Offset(
                                    x = center.x + radius * kotlin.math.cos(ledAngleRad).toFloat(),
                                    y = center.y + radius * kotlin.math.sin(ledAngleRad).toFloat()
                                )
                                drawCircle(
                                    color = if (l % 2 == 0) Color.White else Color(0xFFFEF08A),
                                    radius = 4.dp.toPx(),
                                    center = ledPos
                                )
                            }
                        }

                        // 5. 각 조각 중앙의 포인트 금액 텍스트 배치
                        sliceList.forEachIndexed { idx, slice ->
                            val midAngle = -90f + (idx * 72f) + 36f
                            val midRad = Math.toRadians(midAngle.toDouble())
                            val textDist = 72.dp
                            val textX = (textDist.value * kotlin.math.cos(midRad)).dp
                            val textY = (textDist.value * kotlin.math.sin(midRad)).dp

                            Box(
                                modifier = Modifier
                                    .offset(x = textX, y = textY)
                                    .graphicsLayer(rotationZ = midAngle + 90f),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = slice.label,
                                    color = Color.White,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }

                    // 🎯 상단 12시 방향 화살표 포인터 (Fixed)
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .offset(y = (-4).dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFFE11D48),
                            border = BorderStroke(2.dp, Color(0xFFF59E0B)),
                            modifier = Modifier.size(24.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("▼", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // 🎯 중앙 캡 (Center GO! Cap)
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF0F172A),
                        border = BorderStroke(3.dp, Color(0xFFF59E0B)),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(if (isSpinning) "🎰" else "GO!", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }

                if (wonAmount > 0 && !isSpinning) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFFEF3C7),
                        border = BorderStroke(1.5.dp, Color(0xFFF59E0B))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("🎉", fontSize = 20.sp)
                            Text("당첨 금액: +${wonAmount}P 즉시 적립!", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = Color(0xFF92400E))
                        }
                    }
                } else {
                    Text("버튼을 누르면 룰렛이 신나게 회전하여 당첨됩니다!", fontSize = 11.5.sp, color = Color.Gray, fontWeight = FontWeight.Medium)
                }

                Button(
                    onClick = {
                        if (!isSpinning) {
                            isSpinning = true
                            // 🎯 당첨 확률 계산 (1~100): 500P (5%), 300P (10%), 200P (15%), 100P (30%), 50P (40%)
                            val rand = (1..100).random()
                            val targetIndex = when {
                                rand <= 5 -> 0       // 500P (5% 확률)
                                rand <= 15 -> 1      // 300P (10% 확률)
                                rand <= 30 -> 2      // 200P (15% 확률)
                                rand <= 60 -> 3      // 100P (30% 확률)
                                else -> 4            // 50P (40% 확률)
                            }
                            winningSliceIndex = targetIndex
                            wonAmount = sliceList[targetIndex].amount

                            // 🎯 정확한 스핀 각도 계산: 5바퀴 + 12시 방향 정밀 스톱
                            val centerAngle = -90f + (targetIndex * 72f) + 36f
                            val stopOffset = 270f - centerAngle
                            rotationAngle += 1800f + stopOffset
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    enabled = !isSpinning,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706))
                ) {
                    Text(if (isSpinning) "🎰 룰렛이 돌고 있습니다..." else "🎰 START! 룰렛 돌리고 포인트 받기 ➔", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                }
            }
        },
        confirmButton = {}
    )
}

// 🎁 마이페이지 & 메인화면 하단 공용 [발자국동행 이벤트 & 포인트 혜택 탭] 다이얼로그
@Composable
fun EventAndPointRewardsDialog(
    isAdminUser: Boolean = false,
    userPoints: Int,
    userReferralCode: String,
    userNickname: String,
    userPhone: String,
    onUpdatePoints: (Int) -> Unit,
    onOpenPointHistory: () -> Unit,
    onOpenPhotoReviewWrite: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val currentUserId = remember { PersistentStorageManager.loadUserId(context) }
    val currentUserEmail = remember { PersistentStorageManager.loadUserEmail(context) }
    val accountLabel = remember(currentUserId, currentUserEmail, userNickname) {
        (currentUserEmail.ifBlank { currentUserId }).ifBlank { userNickname }
    }
    val numFormat = remember { java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA) }

    var photoReviewStatus by remember { mutableStateOf(PersistentStorageManager.loadPhotoReviewStatus(context, currentUserId)) }
    var isPlayStoreClaimed by remember { mutableStateOf(PersistentStorageManager.isPlayStoreReviewClaimed(context, currentUserId)) }
    var hasVisitedPlayStore by remember { mutableStateOf(false) }

    var blogYoutubeUrl by remember { mutableStateOf(PersistentStorageManager.loadBlogYoutubeSubmittedUrl(context, currentUserId)) }
    var blogYoutubeStatus by remember { mutableStateOf(PersistentStorageManager.loadBlogYoutubeStatus(context, currentUserId)) }

    var inputFriendCode by remember { mutableStateOf("") }
    var isReferralRedeemed by remember { mutableStateOf(PersistentStorageManager.loadReferralRedeemed(context, currentUserId)) }
    val userCoupons = remember {
        mutableStateListOf<CouponItem>().apply {
            addAll(PersistentStorageManager.loadCouponList(context))
        }
    }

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
                    Text("🎁", fontSize = 20.sp)
                    Text("발자국동행 이벤트 & 포인트 탭", fontWeight = FontWeight.ExtraBold, fontSize = 16.5.sp)
                }
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(580.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 상단: 내 계정 보유 포인트 & 1년 소멸 안내 요약
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF0F172A)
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
                                Column {
                                    Text("👤 계정: $accountLabel", fontSize = 11.sp, color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold)
                                    Text("내 보유 포인트 (1P = 1원)", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Medium)
                                }
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = Color(0xFFF59E0B)
                                ) {
                                    Text(
                                        "${numFormat.format(userPoints)} P",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 15.sp,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                            Text(
                                "⚠️ 안쓴 포인트는 적립일로부터 1년(365일) 뒤 자동 소멸됩니다.",
                                fontSize = 10.5.sp,
                                color = Color(0xFFFDE68A),
                                fontWeight = FontWeight.Bold
                            )
                            OutlinedButton(
                                onClick = onOpenPointHistory,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, Color(0xFF38BDF8))
                            ) {
                                Text("📋 내 포인트 적립 • 사용처 차감 • 소멸 내역 보기", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF38BDF8))
                            }
                        }
                    }
                }

                // 🎯 매일 100% 당첨 출석체크 룰렛 이벤트 카드 (자정 00:00 초기화 & 500P 5% 확률 반영)
                item {
                    val todayYyyyMmDd = remember { java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.KOREAN).format(java.util.Date()) }
                    var lastRouletteDate by remember { mutableStateOf(PersistentStorageManager.loadLastRouletteDate(context, currentUserId)) }
                    val isCheckedToday = (lastRouletteDate == todayYyyyMmDd)
                    var showRouletteWheelModal by remember { mutableStateOf(false) }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFBEB)),
                        border = BorderStroke(1.dp, Color(0xFFFDE68A))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("🎯", fontSize = 18.sp)
                                    Text("매일 100% 당첨 출석 룰렛", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = Color(0xFF92400E))
                                }
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = if (isCheckedToday) Color(0xFF94A3B8) else Color(0xFFD97706)
                                ) {
                                    Text(
                                        if (isCheckedToday) "오늘 출석 완료 ✓" else "🎁 룰렛 돌리기",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Text("• 자정(00:00) 기준 매일 1회 참여 가능! 50P ~ 최대 500P 100% 당첨 🎯", fontSize = 11.sp, color = Color(0xFF78350F))
                            Text("• 💡 당첨 확률: 500P (5%), 300P (10%), 200P (15%), 100P (30%), 50P (40%)", fontSize = 10.sp, color = Color(0xFFB45309), fontWeight = FontWeight.Medium)

                            Button(
                                onClick = {
                                    if (isCheckedToday) {
                                        Toast.makeText(context, "✅ 오늘은 이미 출석 룰렛을 완료하셨습니다! 내일 자정(00:00) 이후 다시 참여해 주세요.", Toast.LENGTH_SHORT).show()
                                    } else {
                                        showRouletteWheelModal = true
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = if (isCheckedToday) Color(0xFF94A3B8) else Color(0xFFD97706))
                            ) {
                                Text(if (isCheckedToday) "오늘 출석 완료 (내일 00:00 참여 가능)" else "🎰 룰렛 돌리고 포인트 받기 ➔", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                            }
                        }
                    }

                    if (showRouletteWheelModal) {
                        AttendanceRouletteModal(
                            todayYyyyMmDd = todayYyyyMmDd,
                            userPoints = userPoints,
                            currentUserId = currentUserId,
                            onPointEarned = { wonAmount ->
                                val latestBasePoints = PersistentStorageManager.loadUserPoints(context, userPoints, currentUserId)
                                val newPoints = latestBasePoints + wonAmount
                                PersistentStorageManager.saveLastRouletteDate(context, todayYyyyMmDd, currentUserId)
                                lastRouletteDate = todayYyyyMmDd
                                PersistentStorageManager.recordPointTransaction(
                                    context = context,
                                    title = "🎯 매일 출석체크 룰렛 당첨 (+${wonAmount}P)",
                                    amount = wonAmount,
                                    isEarned = true,
                                    userId = currentUserId
                                )
                                onUpdatePoints(newPoints)
                                onOpenPointHistory()
                            },
                            onDismiss = { showRouletteWheelModal = false }
                        )
                    }
                }

                // 이벤트 1: 신규 회원가입 1,000P 지급
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFF0FDF4)),
                        border = BorderStroke(1.dp, Color(0xFF86EFAC))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("1️⃣ 신규 회원가입 웰컴 포인트", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF166534))
                                Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFF16A34A)) {
                                    Text("+1,000 P 지급", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                            }
                            Text("• 신규 회원가입 즉시 모든 계정마다 1,000 포인트가 기본 적립됩니다.", fontSize = 11.sp, color = Color(0xFF15803D))
                            Text("• 미사용 포인트는 적립일로부터 1년 후 자동 소멸됩니다.", fontSize = 10.sp, color = Color(0xFF64748B))
                        }
                    }
                }

                // 이벤트 2: 어플 내 생생후기 (사진 + 글 작성) 관리자 검토 후 3,000P 지급
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFF0F9FF)),
                        border = BorderStroke(1.dp, Color(0xFF7DD3FC))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("2️⃣ 어플 내 생생후기 (사진+작성)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0369A1))
                                Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFF0284C7)) {
                                    Text("검토 후 +3,000 P 지급", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                            }
                            Text("• 어플 내 이용 후기에서 [사진 첨부 + 후기 글 작성] 등록 시 관리자 검토 후 3,000 포인트가 지급됩니다.", fontSize = 11.sp, color = Color(0xFF0F172A))
                            if (photoReviewStatus.isNotBlank()) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color.White
                                ) {
                                    Text(
                                        text = "📌 내 생생후기 검수 상태: $photoReviewStatus",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (photoReviewStatus.contains("완료")) Color(0xFF16A34A) else Color(0xFF0284C7),
                                        modifier = Modifier.padding(8.dp)
                                    )
                                }
                            }
                            Button(
                                onClick = onOpenPhotoReviewWrite,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                            ) {
                                Text("📸 사진+생생후기 작성하고 3,000P 검토 신청", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                            if (isAdminUser && photoReviewStatus != "✅ 관리자 검토 완료 (3,000P 지급 완료)") {
                                OutlinedButton(
                                    onClick = {
                                        val doneStatus = "✅ 관리자 검토 완료 (3,000P 지급 완료)"
                                        PersistentStorageManager.savePhotoReviewSubmission(context, "관리자 검토 완료", doneStatus, currentUserId)
                                        photoReviewStatus = doneStatus
                                        val latestBase = PersistentStorageManager.loadUserPoints(context, userPoints, currentUserId)
                                        val updated = latestBase + 3000
                                        PersistentStorageManager.recordPointTransaction(
                                            context = context,
                                            title = "📸 [관리자 검토 승인] 어플 내 생생후기(사진+글) 3,000P 지급",
                                            amount = 3000,
                                            isEarned = true,
                                            userId = currentUserId
                                        )
                                        onUpdatePoints(updated)
                                        Toast.makeText(context, "✅ [관리자 승인] 생생후기 검토 완료! 3,000P가 지급되었습니다.", Toast.LENGTH_LONG).show()
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, Color(0xFF0284C7))
                                ) {
                                    Text("👑 [관리자 전용] 생생후기 검토 승인 • 3,000P 즉시 지급", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                                }
                            }
                        }
                    }
                }

                // 이벤트 3: 구글 플레이스토어 후기 3,000P 지급
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFBEB)),
                        border = BorderStroke(1.dp, Color(0xFFFCD34D))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("3️⃣ 구글 플레이스토어 후기 이벤트", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFFB45309))
                                Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFD97706)) {
                                    Text("+3,000 P 지급", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                            }
                            Text("• 구글 플레이스토어에 발자국동행 별점과 응원 후기를 작성하시면 계정당 1회 3,000 포인트를 지급해 드립니다.", fontSize = 11.sp, color = Color(0xFF78350F))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        hasVisitedPlayStore = true
                                        val pkg = context.packageName
                                        try {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).apply {
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            })
                                        } catch (_: Exception) {
                                            try {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg")).apply {
                                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                })
                                            } catch (_: Exception) {
                                                Toast.makeText(context, "스토어나 브라우저를 열 수 없습니다. Play 스토어에서 직접 검색해 주세요.", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("⭐ 리뷰 쓰러 가기", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFB45309))
                                }

                                Button(
                                    onClick = {
                                        if (isPlayStoreClaimed) {
                                            Toast.makeText(context, "이미 플레이스토어 후기 3,000P를 지급받으셨습니다.", Toast.LENGTH_SHORT).show()
                                        } else if (!hasVisitedPlayStore) {
                                            Toast.makeText(context, "먼저 [⭐ 리뷰 쓰러 가기] 버튼을 눌러 플레이스토어에 후기를 남겨주세요!", Toast.LENGTH_LONG).show()
                                        } else {
                                            val latestBase = PersistentStorageManager.loadUserPoints(context, userPoints, currentUserId)
                                            val newPts = latestBase + 3000
                                            PersistentStorageManager.setPlayStoreReviewClaimed(context, true, currentUserId)
                                            isPlayStoreClaimed = true
                                            PersistentStorageManager.recordPointTransaction(
                                                context = context,
                                                title = "⭐ 구글 플레이스토어 후기 작성 적립",
                                                amount = 3000,
                                                isEarned = true,
                                                userId = currentUserId
                                            )
                                            onUpdatePoints(newPts)
                                            Toast.makeText(context, "🎉 플레이스토어 후기 감사 3,000 포인트가 지급되었습니다! (1년 후 자동 소멸)", Toast.LENGTH_LONG).show()
                                        }
                                    },
                                    enabled = !isPlayStoreClaimed,
                                    modifier = Modifier.weight(1.2f),
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706))
                                ) {
                                    Text(if (isPlayStoreClaimed) "✅ 3,000P 지급완료" else "작성완료 • 3,000P 받기", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // 이벤트 4: 네이버 블로그 • 유튜브 포스팅 확인 후 10,000P 지급
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFAF5FF)),
                        border = BorderStroke(1.dp, Color(0xFFD8B4FE))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("4️⃣ 네이버 블로그 • 유튜브 포스팅", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF6B21A8))
                                Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFF7E22CE)) {
                                    Text("확인 후 +10,000 P", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                            }
                            Text("• 네이버 블로그 또는 유튜브에 발자국동행 이용 후기 포스팅 작성 후 링크(URL)를 남겨주시면 확인 후 10,000 포인트를 지급해 드립니다!", fontSize = 11.sp, color = Color(0xFF4C1D95))

                            OutlinedTextField(
                                value = blogYoutubeUrl,
                                onValueChange = { blogYoutubeUrl = it },
                                placeholder = { Text("https://blog.naver.com/... 또는 유튜브 링크", fontSize = 11.sp) },
                                label = { Text("포스팅 URL 주소 입력") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            if (blogYoutubeStatus.isNotEmpty()) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFFF3E8FF)
                                ) {
                                    Text(
                                        text = "📌 현재 상태: $blogYoutubeStatus",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF6B21A8),
                                        modifier = Modifier.padding(8.dp)
                                    )
                                }
                            }

                            Button(
                                onClick = {
                                    val trimmed = blogYoutubeUrl.trim()
                                    if (trimmed.length < 8) {
                                        Toast.makeText(context, "네이버 블로그 또는 유튜브 포스팅 URL 주소를 정확히 입력해 주세요.", Toast.LENGTH_SHORT).show()
                                    } else {
                                        val statusMsg = "검수 신청 완료 (관리자 확인 후 10,000P 지급 예정)"
                                        blogYoutubeStatus = statusMsg
                                        PersistentStorageManager.saveBlogYoutubeSubmission(context, trimmed, statusMsg, currentUserId)
                                        com.baldong.app.data.firebase.FirebaseSyncManager.submitBlogYoutubeEventToCloud(
                                            userId = currentUserId,
                                            userName = userNickname,
                                            userPhone = userPhone,
                                            postUrl = trimmed
                                        )
                                        Toast.makeText(context, "📝 블로그/유튜브 포스팅 검수 신청이 접수되었습니다! 관리자 확인 후 10,000P가 지급됩니다.", Toast.LENGTH_LONG).show()
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7E22CE))
                            ) {
                                Text("📝 포스팅 URL 등록 및 10,000P 지급 신청", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }

                            if (isAdminUser && blogYoutubeStatus != "✅ 관리자 확인 완료 (10,000P 지급 완료)") {
                                OutlinedButton(
                                    onClick = {
                                        val latestBase = PersistentStorageManager.loadUserPoints(context, userPoints, currentUserId)
                                        val newPts = latestBase + 10000
                                        val doneStatus = "✅ 관리자 확인 완료 (10,000P 지급 완료)"
                                        blogYoutubeStatus = doneStatus
                                        PersistentStorageManager.saveBlogYoutubeSubmission(context, blogYoutubeUrl, doneStatus, currentUserId)
                                        PersistentStorageManager.recordPointTransaction(
                                            context = context,
                                            title = "📝 네이버 블로그/유튜브 포스팅 확인 완료 적립",
                                            amount = 10000,
                                            isEarned = true,
                                            userId = currentUserId
                                        )
                                        onUpdatePoints(newPts)
                                        Toast.makeText(context, "✅ [관리자 승인] 블로그/유튜브 포스팅 확인 완료! 10,000P가 지급되었습니다.", Toast.LENGTH_LONG).show()
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("👑 [관리자 전용] 포스팅 확인 승인 • 10,000P 즉시 지급", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF7E22CE))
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
fun DetailedServiceCard(
    modifier: Modifier = Modifier,
    badgeText: String,
    title: String,
    carModelText: String,
    features: List<String>,
    buttonText: String,
    cardBgColor: Color,
    badgeBgColor: Color,
    buttonTextColor: Color,
    enabled: Boolean = true,
    onButtonClick: () -> Unit
) {
    Card(
        modifier = modifier.fillMaxHeight(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = cardBgColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // 상단 태그 배지
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = badgeBgColor
                ) {
                    Text(
                        text = badgeText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                // 서비스 타이틀
                Text(
                    text = title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = Color.White
                )

                // 차량 태그 (비어있지 않을 경우에만 표시)
                if (carModelText.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color.White.copy(alpha = 0.22f)
                    ) {
                        Text(
                            text = carModelText,
                            fontSize = 10.sp,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                // 세부 특징 리스트
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    features.forEach { feature ->
                        Text(
                            text = feature,
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.95f),
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Button(
                onClick = onButtonClick,
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (enabled) Color.White else Color(0xFF64748B),
                    contentColor = if (enabled) buttonTextColor else Color.White,
                    disabledContainerColor = Color(0xFF64748B),
                    disabledContentColor = Color.White
                )
            ) {
                Text(text = buttonText, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
    }
}

// 📮 카카오 공식 우편번호/도로명 주소 검색 브릿지 (R8 keep 규칙 적용)
private class BaldongPostcodeBridge(
    private val onResult: (zonecode: String, roadAddress: String) -> Unit,
    private val onLoaded: () -> Unit,
    private val onFailed: (String) -> Unit
) {
    @JavascriptInterface
    fun onComplete(zonecode: String, roadAddress: String) {
        onResult(zonecode, roadAddress)
    }

    @JavascriptInterface
    fun onReady() {
        onLoaded()
    }

    @JavascriptInterface
    fun onError(message: String) {
        onFailed(message)
    }
}

// 📮 대한민국 전국 도로명/우편번호 실시간 검색 다이얼로그 (카카오 공식 Postcode v2 임베드)
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun PostalCodeSearchDialog(
    onDismiss: () -> Unit,
    onAddressSelected: (String, String) -> Unit
) {
    val context = LocalContext.current
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val postcodeHtml = remember {
        """
        <!DOCTYPE html>
        <html lang="ko">
        <head>
            <meta charset="UTF-8">
            <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
            <style>
                * { box-sizing: border-box; }
                html, body, #postcode-layer {
                    margin: 0;
                    padding: 0;
                    width: 100%;
                    height: 100%;
                    background: #ffffff;
                    overflow: hidden;
                }
            </style>
        </head>
        <body>
            <div id="postcode-layer"></div>
            <script src="https://t1.kakaocdn.net/mapjsapi/bundle/postcode/prod/postcode.v2.js"
                    onerror="if(window.BaldongPostcodeBridge){window.BaldongPostcodeBridge.onError('주소 검색 서버에 연결할 수 없습니다. 인터넷 연결을 확인해 주세요.');}"></script>
            <script>
                (function() {
                    var layer = document.getElementById('postcode-layer');
                    var PostcodeCtor = (window.kakao && window.kakao.Postcode)
                        ? window.kakao.Postcode
                        : ((window.daum && window.daum.Postcode) ? window.daum.Postcode : null);

                    if (!PostcodeCtor) {
                        if (window.BaldongPostcodeBridge) {
                            window.BaldongPostcodeBridge.onError('우편번호 검색 모듈을 불러오지 못했습니다. 다시 시도해 주세요.');
                        }
                        return;
                    }

                    new PostcodeCtor({
                        oncomplete: function(data) {
                            var roadAddr = data.roadAddress || data.autoRoadAddress || '';
                            var jibunAddr = data.jibunAddress || data.autoJibunAddress || '';
                            var extraRoadAddr = '';

                            if (data.bname && /[동|로|가]$/g.test(data.bname)) {
                                extraRoadAddr += data.bname;
                            }
                            if (data.buildingName && data.apartment === 'Y') {
                                extraRoadAddr += (extraRoadAddr !== '' ? ', ' + data.buildingName : data.buildingName);
                            }
                            if (extraRoadAddr !== '') {
                                extraRoadAddr = ' (' + extraRoadAddr + ')';
                            }

                            var finalAddr = roadAddr !== '' ? (roadAddr + extraRoadAddr) : jibunAddr;
                            if (window.BaldongPostcodeBridge) {
                                window.BaldongPostcodeBridge.onComplete(data.zonecode || '', finalAddr);
                            }
                        },
                        width: '100%',
                        height: '100%',
                        maxSuggestItems: 5
                    }).embed(layer, { autoClose: false });

                    if (window.BaldongPostcodeBridge) {
                        window.BaldongPostcodeBridge.onReady();
                    }
                })();
            </script>
        </body>
        </html>
        """.trimIndent()
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                webViewRef?.apply {
                    stopLoading()
                    removeJavascriptInterface("BaldongPostcodeBridge")
                    destroy()
                }
            } catch (_: Exception) {}
            webViewRef = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = true
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.86f),
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            shadowElevation = 8.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // 상단 헤더
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0F172A))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "📮 우편번호 · 도로명 주소 검색",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = Color.White
                        )
                        Text(
                            "지번·도로명·아파트명으로 검색하면 도로명 주소가 자동 입력됩니다",
                            fontSize = 10.5.sp,
                            color = Color(0xFFCBD5E1)
                        )
                    }
                    TextButton(
                        onClick = onDismiss,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("닫기 ✕", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }

                // 카카오 우편번호 WebView 영역
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(Color.White)
                ) {
                    if (loadError != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text("📡", fontSize = 36.sp)
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                loadError ?: "주소 검색기를 불러오지 못했습니다.",
                                fontSize = 13.sp,
                                color = Color(0xFF334155),
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Button(
                                onClick = {
                                    loadError = null
                                    isLoading = true
                                    reloadNonce += 1
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("🔄 다시 시도", fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        key(reloadNonce) {
                            AndroidView(
                                modifier = Modifier.fillMaxSize(),
                                factory = { ctx ->
                                    WebView(ctx).apply {
                                        layoutParams = ViewGroup.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT
                                        )
                                        setBackgroundColor(android.graphics.Color.WHITE)
                                        isFocusable = true
                                        isFocusableInTouchMode = true
                                        setOnTouchListener { view, _ ->
                                            view.requestFocus()
                                            false
                                        }
                                        settings.apply {
                                            javaScriptEnabled = true
                                            domStorageEnabled = true
                                            allowFileAccess = false
                                            allowContentAccess = false
                                            javaScriptCanOpenWindowsAutomatically = true
                                            setSupportMultipleWindows(false)
                                            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                            useWideViewPort = true
                                            loadWithOverviewMode = true
                                            cacheMode = WebSettings.LOAD_DEFAULT
                                        }
                                        webChromeClient = WebChromeClient()
                                        webViewClient = object : WebViewClient() {
                                            override fun onRenderProcessGone(
                                                view: WebView?,
                                                detail: android.webkit.RenderProcessGoneDetail?
                                            ): Boolean {
                                                try {
                                                    view?.let {
                                                        (it.parent as? ViewGroup)?.removeView(it)
                                                        it.destroy()
                                                    }
                                                } catch (_: Exception) {}
                                                webViewRef = null
                                                loadError = "주소 검색 화면이 재시작되었습니다. 다시 시도해 주세요."
                                                return true
                                            }

                                            override fun shouldOverrideUrlLoading(
                                                view: WebView?,
                                                request: WebResourceRequest?
                                            ): Boolean {
                                                val uri = request?.url ?: return true
                                                val scheme = uri.scheme?.lowercase(java.util.Locale.ROOT).orEmpty()
                                                if (scheme != "https") return true
                                                val host = uri.host?.lowercase(java.util.Locale.ROOT).orEmpty()
                                                val allowed = host == "postcode.map.kakao.com" ||
                                                    host.endsWith(".kakao.com") ||
                                                    host.endsWith(".daum.net") ||
                                                    host.endsWith(".kakaocdn.net")
                                                return !allowed
                                            }

                                            override fun onPageFinished(view: WebView?, url: String?) {
                                                super.onPageFinished(view, url)
                                                isLoading = false
                                            }

                                            override fun onReceivedError(
                                                view: WebView?,
                                                request: WebResourceRequest?,
                                                error: WebResourceError?
                                            ) {
                                                super.onReceivedError(view, request, error)
                                                if (request?.isForMainFrame == true) {
                                                    isLoading = false
                                                    loadError = "주소 검색 페이지를 불러오지 못했습니다. 네트워크 상태를 확인해 주세요."
                                                }
                                            }
                                        }
                                        addJavascriptInterface(
                                            BaldongPostcodeBridge(
                                                onResult = { zonecode, roadAddr ->
                                                    post {
                                                        onAddressSelected(zonecode, roadAddr)
                                                        onDismiss()
                                                    }
                                                },
                                                onLoaded = {
                                                    post { isLoading = false }
                                                },
                                                onFailed = { errMsg ->
                                                    post {
                                                        isLoading = false
                                                        loadError = errMsg
                                                    }
                                                }
                                            ),
                                            "BaldongPostcodeBridge"
                                        )
                                        loadDataWithBaseURL(
                                            "https://postcode.map.kakao.com/",
                                            postcodeHtml,
                                            "text/html",
                                            "UTF-8",
                                            null
                                        )
                                        webViewRef = this
                                    }
                                }
                            )
                        }

                        if (isLoading) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.White.copy(alpha = 0.92f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(color = Color(0xFF0284C7))
                                    Text(
                                        "전국 도로명 주소 검색기를 불러오는 중...",
                                        fontSize = 12.5.sp,
                                        color = Color(0xFF475569),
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
}

// 🕊️ 반려동물 장례식장 연계 및 안심 운구 신청 다이얼로그
@Composable
fun PetFuneralBookingDialog(
    userNickname: String,
    userPhone: String,
    userAddress: String,
    userDetailAddress: String,
    defaultPetSpecies: String = "강아지",
    defaultPetName: String = "",
    onDismiss: () -> Unit,
    onAddBooking: (BookingItem) -> Unit
) {
    val context = LocalContext.current

    var petSpecies by remember(defaultPetSpecies) { mutableStateOf(defaultPetSpecies) }
    var petName by remember(defaultPetName) { mutableStateOf(defaultPetName) }
    var ownerName by remember(userNickname) { mutableStateOf(userNickname) }
    var ownerPhone by remember(userPhone) { mutableStateOf(userPhone) }

    var funeralAddress by remember(userAddress) { mutableStateOf(userAddress) }
    var funeralDetailAddress by remember(userDetailAddress) { mutableStateOf(userDetailAddress) }
    var showAddressSearch by remember { mutableStateOf(false) }

    // 선택 옵션
    var selectedProcType by remember { mutableStateOf("🕯️ 단독 개별 화장 & 추모예식") }
    val procTypes = listOf("🕯️ 단독 개별 화장 & 추모예식", "💎 메모리얼 스톤 (영구보관)", "🌳 수목장 / 자연장 연계", "🚗 장례식장 왕복 이동 동승")

    var customFuneralHomeName by remember { mutableStateOf("") }
    var customNote by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("🕊️", fontSize = 20.sp)
                    Text("반려동물 장례식장 패키지 & 안심 운구 신청", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color(0xFF1E293B))
                }
                Text("아이의 마지막 길, 정성과 존엄을 다해 경건하고 따뜻하게 함께합니다.", fontSize = 11.sp, color = Color(0xFF475569))
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(460.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. 반려동물 구분 및 기본 정보
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("1. 반려동물 & 보호자 연락처 🐾", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = (petSpecies == "강아지"),
                                onClick = { petSpecies = "강아지" },
                                label = { Text("🐶 강아지", fontWeight = FontWeight.Bold) },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = (petSpecies == "고양이"),
                                onClick = { petSpecies = "고양이" },
                                label = { Text("🐱 고양이", fontWeight = FontWeight.Bold) },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        OutlinedTextField(
                            value = petName,
                            onValueChange = { petName = it },
                            label = { Text("아이 이름 (필수)") },
                            placeholder = { Text("예: 초코") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        OutlinedTextField(
                            value = ownerPhone,
                            onValueChange = { ownerPhone = it },
                            label = { Text("보호자 연락처 (필수)") },
                            placeholder = { Text("예: 010-1234-5678") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }
                }

                // 2. 자택 주소 입력
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("📍 픽업/운구 고객 자택 주소 (필수)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                            TextButton(
                                onClick = { showAddressSearch = true },
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text("📮 우편번호/주소 검색", fontSize = 11.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Bold)
                            }
                        }

                        OutlinedTextField(
                            value = funeralAddress,
                            onValueChange = { funeralAddress = it },
                            label = { Text("도로명 / 지번 주소") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        OutlinedTextField(
                            value = funeralDetailAddress,
                            onValueChange = { funeralDetailAddress = it },
                            label = { Text("동/호수 및 건물 상세 주소") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }
                }

                // 3. 희망 장례 절차 선택
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("3. 희망 장례 추모 절차 선택 🕯️", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                        procTypes.forEach { proc ->
                            FilterChip(
                                selected = (selectedProcType == proc),
                                onClick = { selectedProcType = proc },
                                label = { Text(proc, fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                // 4. 이용하실 장례식장 명칭 직접 입력
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("4. 이용/이동하실 장례식장 명칭 직접 입력 🏛️", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                        OutlinedTextField(
                            value = customFuneralHomeName,
                            onValueChange = { customFuneralHomeName = it },
                            label = { Text("이용하실 장례식장 이름 입력") },
                            placeholder = { Text("예: 부산 기장 메모리얼파크, 김해 펫장례식장 등") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }
                }

                // 5. 메모 및 요청사항
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("5. 기타 전달 및 추모 메모 ✍️", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                        OutlinedTextField(
                            value = customNote,
                            onValueChange = { customNote = it },
                            placeholder = { Text("예: 보호자 2명 동승하여 함께 이동 예정입니다. 조심히 와주세요.") },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 2
                        )
                    }
                }

                // 6. 안심 운구 정찰제 요금 안내
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("💳 장례 안심 운구 기본료", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF0F172A))
                                Text("50,000원 (가결제)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0284C7))
                            }
                            Text("※ 개별 화장 및 메모리얼 스톤 비용은 장례식장 현장에서 절차 선택 후 최종 정산됩니다.", fontSize = 10.sp, color = Color.Gray, lineHeight = 14.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedPetName = petName.trim()
                    val trimmedPhone = ownerPhone.trim()
                    val trimmedAddr = funeralAddress.trim()
                    if (trimmedPetName.isEmpty()) {
                        Toast.makeText(context, "아이 이름을 입력해 주세요.", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    if (trimmedPhone.length < 9) {
                        Toast.makeText(context, "연락받으실 보호자 전화번호를 정확히 입력해 주세요.", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    if (trimmedAddr.isEmpty()) {
                        Toast.makeText(context, "픽업/운구 출발 주소를 입력해 주세요.", Toast.LENGTH_SHORT).show()
                        return@Button
                    }

                    val finalFuneralHome = customFuneralHomeName.trim().ifEmpty { "이용 희망 장례식장 (상담 후 결정)" }
                    val noteSummary = "📍 주소: $trimmedAddr $funeralDetailAddress | 절차: $selectedProcType | $finalFuneralHome" +
                            if (customNote.isNotEmpty()) " | 메모: $customNote" else ""

                    val currentFuneralAddr = ("$trimmedAddr $funeralDetailAddress").trim()
                    val currentUserId = PersistentStorageManager.loadUserId(context)
                    val currentUserEmail = PersistentStorageManager.loadUserEmail(context)

                    val newFuneralBooking = BookingItem(
                        userId = currentUserId,
                        userEmail = currentUserEmail,
                        serviceTrim = "🕊️ 장례 안심 운구",
                        serviceType = "🕊️ 장례 안심 운구 서비스",
                        species = petSpecies,
                        petName = trimmedPetName,
                        ownerName = ownerName.trim().ifBlank { userNickname },
                        ownerPhone = trimmedPhone,
                        pickupAddress = currentFuneralAddr,
                        hospitalName = finalFuneralHome,
                        time = "장례 안심 운구 접수완료",
                        status = "🕊️ 운구 준비 중 (상담사 곧 연락 예정)",
                        vehicleInfo = "발자국동행 안심 추모 운구차",
                        symptomNote = noteSummary,
                        estimatedPrice = "50,000원 (가결제)"
                    )
                    onAddBooking(newFuneralBooking)
                    com.baldong.app.data.firebase.FirebaseSyncManager.syncOrderToCloud(newFuneralBooking, context)
                    Toast.makeText(context, "🕊️ '$trimmedPetName' 아이의 장례 안심 운구 예약이 접수되었습니다. 전문 상담사가 확인 후 곧 연락드릴 예정입니다.", Toast.LENGTH_LONG).show()
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF334155))
            ) {
                Text("🕊️ 장례 운구 접수하기", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("취소") }
        }
    )

    if (showAddressSearch) {
        PostalCodeSearchDialog(
            onDismiss = { showAddressSearch = false },
            onAddressSelected = { zip, addr -> funeralAddress = "[$zip] $addr" }
        )
    }
}
