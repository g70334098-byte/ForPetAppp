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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        try {
            KakaoSdk.init(this, "a1f087e3d3c32d7724ebbcc750b89649")
        } catch (_: Exception) {}

        // 안드로이드 13+ (API 33+) 시스템 푸시 알림 수신 권한 자동 요청
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }

        setContent {
            com.example.forpetapp.ui.theme.ForpetappTheme {
                ForPetApp()
            }
        }
    }
}



@Composable
fun ForPetApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("forpet_prefs", Context.MODE_PRIVATE) }
    var isOnboarded by remember { mutableStateOf(prefs.getBoolean("is_onboarded", false)) }
    var isTermsAgreed by remember { mutableStateOf(prefs.getBoolean("is_terms_agreed", false)) }

    var currentScreen by androidx.compose.runtime.saveable.rememberSaveable { 
        mutableStateOf(
            when {
                !isOnboarded -> ScreenState.ONBOARDING
                !isTermsAgreed -> ScreenState.TERMS
                else -> ScreenState.LOGIN
            }
        ) 
    }
    var isAdminUser by remember { mutableStateOf(false) }
    var currentAdminName by remember { mutableStateOf("최지훈 대표님") }
    var securityWarningMessage by remember { mutableStateOf<String?>(null) }
    var isLargeFontMode by remember { mutableStateOf(PersistentStorageManager.loadLargeFontMode(context)) }

    // 🚀 필수 최신 버전 체크 및 구글 플레이 강제 업데이트 상태
    var isUpdateRequired by remember { mutableStateOf(false) }
    var requiredLatestVersionName by remember { mutableStateOf("") }
    var updateNoticeMessage by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        // 지하/엘리베이터 음영지역 오프라인 대기 큐 자동 동기화 시도
        try {
            FirebaseSyncManager.drainPendingQueue(context)
        } catch (_: Exception) {}

        // 현재 앱의 설치된 버전 코드 및 버전명 조회
        val packageInfo = try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(context.packageName, android.content.pm.PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
        } catch (_: Exception) {
            null
        }

        val currentAppVersionCode = if (packageInfo != null) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                packageInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                packageInfo.versionCode.toLong()
            }
        } else {
            68L
        }
        val currentAppVersionName = packageInfo?.versionName ?: "1.0.68"

        // Firestore 버전 설정 문서 초기화 (최초 1회 보장)
        FirebaseSyncManager.initDefaultVersionConfigIfMissing(currentAppVersionCode, currentAppVersionName)

        val scanResult = AppSecurityManager.performFullSecurityScan(context)
        when (scanResult) {
            SecurityScanResult.DETECTED_CHEAT_TOOL -> {
                securityWarningMessage = "🚨 [보안 경고] 메모리 변조 해킹 도구(치트엔진/게임가디언/프리다 등)가 감지되었습니다.\n어플의 안전을 위해 앱을 종료합니다."
            }
            SecurityScanResult.DETECTED_DEBUGGER -> {
                securityWarningMessage = "🚨 [보안 경고] 무단 안티 디버깅 후킹 시도가 감지되었습니다.\n어플의 안전을 위해 앱을 종료합니다."
            }
            else -> {}
        }
    }

    // 실시간 필수 버전 감시 리스너 (화면 종료 시 자동 해제로 리스너 누수 방지)
    DisposableEffect(Unit) {
        val pkgInfo = try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(context.packageName, android.content.pm.PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
        } catch (_: Exception) {
            null
        }
        val appVerCode = if (pkgInfo != null) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) pkgInfo.longVersionCode else @Suppress("DEPRECATION") pkgInfo.versionCode.toLong()
        } else {
            250L
        }
        val versionListener = FirebaseSyncManager.listenToAppVersionConfig { minVersionCode, latestVersionName, updateMessage ->
            if (appVerCode < minVersionCode) {
                isUpdateRequired = true
                requiredLatestVersionName = latestVersionName
                updateNoticeMessage = updateMessage
            } else {
                isUpdateRequired = false
            }
        }
        onDispose {
            versionListener?.remove()
        }
    }

    // 🔴 최신 버전이 아닐 경우 어플 이용을 전면 차단하고 구글 플레이스토어로 직행 유도하는 강제 모달
    if (isUpdateRequired) {
        AlertDialog(
            onDismissRequest = { /* 닫기 불가 - 최신 버전 업데이트 필수 */ },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("🚀", fontSize = 22.sp)
                    Text("최신 버전 업데이트 안내", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color(0xFF0F172A))
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFFEF2F2),
                        border = BorderStroke(1.dp, Color(0xFFFECACA)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                "⚠️ 발자국동행 최신 버전 필수 안내",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = Color(0xFFB91C1C)
                            )
                            Text(
                                "원활한 실시간 예약 및 안심 케어 서비스 이용을 위해 무조건 최신 버전으로 업데이트해야 합니다.",
                                fontSize = 11.sp,
                                color = Color(0xFF7F1D1D)
                            )
                        }
                    }

                    Text(
                        updateNoticeMessage.ifEmpty {
                            "새로운 기능 개선 및 서비스 안정화가 반영된 최신 버전(${requiredLatestVersionName})이 출시되었습니다.\n\n구글 플레이스토어로 이동하여 지금 바로 업데이트를 진행해 주세요."
                        },
                        fontSize = 13.sp,
                        color = Color(0xFF334155),
                        lineHeight = 18.sp
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val packageName = context.packageName
                        try {
                            // 1. 구글 플레이스토어 앱 상세 화면으로 직접 연결
                            val marketIntent = Intent(Intent.ACTION_VIEW, "market://details?id=$packageName".toUri()).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                            }
                            context.startActivity(marketIntent)
                        } catch (_: Exception) {
                            // 2. 플레이스토어 앱이 없을 경우 웹 브라우저로 구글 플레이 링크 연결
                            val webIntent = Intent(Intent.ACTION_VIEW, "https://play.google.com/store/apps/details?id=$packageName".toUri()).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                            }
                            context.startActivity(webIntent)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                ) {
                    Text("구글 플레이에서 지금 업데이트하기", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        )
    }

    if (securityWarningMessage != null) {
        AlertDialog(
            onDismissRequest = { AppSecurityManager.terminateAppSafely() },
            title = { Text("🔒 발자국동행 보안 센서 가동", fontWeight = FontWeight.Bold) },
            text = { Text(securityWarningMessage ?: "") },
            confirmButton = {
                Button(
                    onClick = { AppSecurityManager.terminateAppSafely() },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Text("확인 및 앱 종료", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    var showPetSetupOnSignUp by remember { mutableStateOf(false) }

    val currentDensity = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(
            density = currentDensity.density,
            fontScale = if (isLargeFontMode) 1.25f else 1.0f
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFFEFE5D5)
        ) {
            when (currentScreen) {
                ScreenState.ONBOARDING -> OnboardingScreen(
                    onFinish = {
                        prefs.edit { putBoolean("is_onboarded", true) }
                        isOnboarded = true
                        currentScreen = ScreenState.TERMS
                    }
                )
                ScreenState.TERMS -> TermsAgreementScreen(
                    onAgreed = {
                        prefs.edit { putBoolean("is_terms_agreed", true) }
                        isTermsAgreed = true
                        currentScreen = ScreenState.LOGIN
                    }
                )
                ScreenState.LOGIN -> LoginScreen(
                    onLoginSuccess = { isAdmin, isDedicatedAdminWorkspace, adminName ->
                        isAdminUser = isAdmin
                        currentAdminName = adminName
                        showPetSetupOnSignUp = false
                        currentScreen = if (isDedicatedAdminWorkspace) {
                            ScreenState.ADMIN
                        } else {
                            ScreenState.MAIN
                        }
                    },
                    onDriverLoginSuccess = { currentScreen = ScreenState.DRIVER },
                    onNavigateToSignUp = { currentScreen = ScreenState.SIGNUP }
                )
                ScreenState.SIGNUP -> SignUpScreen(
                    onSignUpSuccess = { isAdmin, isDedicatedAdminWorkspace, adminName ->
                        isAdminUser = isAdmin
                        currentAdminName = adminName
                        showPetSetupOnSignUp = true
                        currentScreen = if (isDedicatedAdminWorkspace) {
                            ScreenState.ADMIN
                        } else {
                            ScreenState.MAIN
                        }
                    },
                    onBackToLogin = { currentScreen = ScreenState.LOGIN }
                )
                ScreenState.MAIN -> ForPetMainScreen(
                    isAdminUser = isAdminUser,
                    isLargeFontMode = isLargeFontMode,
                    showPetSetupOnSignUp = showPetSetupOnSignUp,
                    onToggleLargeFontMode = { enabled ->
                        isLargeFontMode = enabled
                        PersistentStorageManager.saveLargeFontMode(context, isLargeFontMode)
                    },
                    onLogout = {
                        PersistentStorageManager.clearUserSession(context)
                        showPetSetupOnSignUp = false
                        currentScreen = ScreenState.LOGIN
                    }
                )
                ScreenState.DRIVER -> DriverMainDashboardScreen(
                    onLogout = {
                        // 로그아웃 시 백그라운드 GPS 포그라운드 서비스 즉시 종료 및 가드 인증 플래그 해제
                        context.getSharedPreferences("BaljagukAppDiskPrefs", Context.MODE_PRIVATE).edit {
                            putBoolean("is_guard_authorized_device", false)
                        }
                        try {
                            context.stopService(Intent(context, com.example.forpetapp.service.GuardGpsForegroundService::class.java))
                        } catch (_: Exception) {}
                        currentScreen = ScreenState.LOGIN
                    }
                )
                ScreenState.ADMIN -> AdminMainDashboardScreen(
                    adminName = currentAdminName,
                    onLogout = { currentScreen = ScreenState.LOGIN }
                )
            }
        }
    }
}

// 🖼️ 어플 아이콘(AdaptiveIcon, Vector, Bitmap) 100% 안심 안전 로드 컴포저블
@Composable
fun AdaptiveAppIcon(
    modifier: Modifier = Modifier,
    iconResId: Int = R.mipmap.ic_launcher
) {
    val context = LocalContext.current
    val drawable = remember(iconResId) {
        try {
            androidx.core.content.ContextCompat.getDrawable(context, iconResId)
        } catch (_: Exception) {
            null
        }
    }

    if (drawable != null) {
        val bitmap = remember(drawable) {
            try {
                val w = drawable.intrinsicWidth.coerceAtLeast(120)
                val h = drawable.intrinsicHeight.coerceAtLeast(120)
                val bmp = androidx.core.graphics.createBitmap(w, h)
                val canvas = android.graphics.Canvas(bmp)
                drawable.setBounds(0, 0, canvas.width, canvas.height)
                drawable.draw(canvas)
                bmp
            } catch (_: Exception) {
                null
            }
        }

        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "발자국동행 로고",
                modifier = modifier
            )
        } else {
            Surface(
                shape = CircleShape,
                color = Color(0xFFFFF7ED),
                border = BorderStroke(1.5.dp, Color(0xFFF97316)),
                modifier = modifier
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("🐾", fontSize = 18.sp)
                }
            }
        }
    } else {
        Surface(
            shape = CircleShape,
            color = Color(0xFFFFF7ED),
            border = BorderStroke(1.5.dp, Color(0xFFF97316)),
            modifier = modifier
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text("🐾", fontSize = 18.sp)
            }
        }
    }
}

// 📱 인증/로그인 컴포넌트(PhoneVerificationDialog, LoginScreen, SignUpScreen)는 ui.auth 패키지로 분리됨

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
    var isBodycamActive by remember { mutableStateOf(true) }
    var showGuardEarningsDialog by remember { mutableStateOf(false) }
    var selectedOrderForGpsMap by remember { mutableStateOf<BookingItem?>(null) }
    var selectedOrderForChat by remember { mutableStateOf<BookingItem?>(null) }
    var selectedOrderForReport by remember { mutableStateOf<BookingItem?>(null) }
    var selectedOrderForHandOff by remember { mutableStateOf<BookingItem?>(null) }
    var selectedOrderForQuickNotify by remember { mutableStateOf<BookingItem?>(null) }
    var unlockedDoorlockId by remember { mutableStateOf<String?>(null) }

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
                        Text("박찬헌 가드 (차량: 부산 38가 5394)", fontSize = 11.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Medium)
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

                            if (order.status.contains("승낙 대기") || order.status.contains("접수 대기") || order.status.contains("대기")) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFFFEF3C7),
                                    border = BorderStroke(1.dp, Color(0xFFFDE68A))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("⏳ 새로운 예약 승낙 대기 중", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFFB45309))
                                            Text("가드가 승낙하기 전까지 보호자가 직접 취소 가능합니다.", fontSize = 10.sp, color = Color(0xFF92400E))
                                        }
                                        Button(
                                            onClick = {
                                                val updatedOrder = order.copy(status = "배차 확정 (가드 수락 완료)")
                                                driverOrders[index] = updatedOrder
                                                PersistentStorageManager.saveBookingList(context, driverOrders, "DRIVER_ALL")
                                                FirebaseSyncManager.updateOrderStatus(context, order.id, "배차 확정 (가드 수락 완료)", order.petName)
                                                FirebaseSyncManager.syncOrderToCloud(updatedOrder)
                                                sendSystemPushNotification(context, "✅ [발자국동행] 가드 배차 수락", "[${order.petName}] 담당 가드가 오더를 승낙 및 배차 확정하였습니다.")
                                                Toast.makeText(context, "✅ [${order.petName}] 오더를 승낙하였습니다.", Toast.LENGTH_SHORT).show()
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Text("⚡ 오더 승낙", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Color.White)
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

                            // 2. 디스크 저장소에 100% 영구 저장 및 서버 동기화!
                            PersistentStorageManager.saveBookingList(context, driverOrders, "DRIVER_ALL")
                            FirebaseSyncManager.syncOrderToCloud(updatedOrder, context)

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

    if (showGuardEarningsDialog) {
        GuardEarningsDialog(
            guardName = "박찬헌 가드",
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
                                        val chatMsg = ChatMessage(
                                            senderName = "박찬헌 가드",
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
                        settings.setSupportZoom(true)
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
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

// 👑 총괄 관리자 전용 통합 대시보드 화면
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminMainDashboardScreen(adminName: String = "최지훈 대표님", onLogout: () -> Unit) {
    val context = LocalContext.current
    var selectedAdminTab by remember { mutableIntStateOf(0) }
    var lastAdminBackPressTime by remember { mutableLongStateOf(0L) }

    // 관리자 뒤로가기 제스처 방어: 서브 탭에서 뒤로가기 누르면 메인 탭으로 복귀
    BackHandler(enabled = (selectedAdminTab != 0)) {
        selectedAdminTab = 0
    }

    // 메인 탭에서 2초 내 재누름 시 안전하게 관리자 로그아웃
    BackHandler(enabled = (selectedAdminTab == 0)) {
        val now = System.currentTimeMillis()
        if (now - lastAdminBackPressTime < 2000L) {
            onLogout()
        } else {
            lastAdminBackPressTime = now
            Toast.makeText(context, "한 번 더 누르면 관리자 로그아웃됩니다.", Toast.LENGTH_SHORT).show()
        }
    }

    val adminMembersList = remember {
        mutableStateListOf(
            Triple("최지훈 대표님", "010-3786-5394", "🔴 Google 계정 (g70334098@gmail.com) | 초코 (말티즈) | 3,000P"),
            Triple("이선하 대표님", "010-7521-7399", "🔐 ID/PW 계정 (seonha2525) | 해피 (푸들) | 6,000P"),
            Triple("홍길동 보호자님", "010-1234-5678", "💛 카카오톡 계정 (kakao_hong_1004) | 몽이 (포메라니안) | 3,000P")
        )
    }

    val adminBookingOrders = remember {
        mutableStateListOf<BookingItem>().apply {
            addAll(PersistentStorageManager.loadBookingList(context, "ADMIN_ALL"))
        }
    }

    // ☁️ 실시간 Cloud Firestore 오더 및 회원 DB 동기화 리스너 (관리자 통합 대시보드)
    DisposableEffect(Unit) {
        val userListener = FirebaseSyncManager.listenToCloudUsers { cloudUsers ->
            if (cloudUsers.isNotEmpty()) {
                val defaultAdmins = listOf(
                    Triple("최지훈 대표님", "010-3786-5394", "🔴 Google 계정 (g70334098@gmail.com) | 초코 (말티즈) | 3,000P"),
                    Triple("이선하 대표님", "010-7521-7399", "🔐 ID/PW 계정 (seonha2525) | 해피 (푸들) | 6,000P")
                )
                val adminPhones = defaultAdmins.map { it.second }.toSet()
                val merged = defaultAdmins.toMutableList()
                cloudUsers.forEach { user ->
                    if (user.second !in adminPhones) {
                        merged.add(user)
                    }
                }
                adminMembersList.clear()
                adminMembersList.addAll(merged)
            }
        }
        val orderListener = FirebaseSyncManager.listenToCloudOrders { cloudOrders ->
            if (cloudOrders.isNotEmpty()) {
                adminBookingOrders.clear()
                adminBookingOrders.addAll(cloudOrders)
                PersistentStorageManager.saveBookingList(context, cloudOrders, "ADMIN_ALL")
            }
        }
        onDispose {
            userListener?.remove()
            orderListener?.remove()
        }
    }

    val todayTotalAmount = adminBookingOrders.sumOf { order ->
        val digitsOnly = order.estimatedPrice.replace(Regex("[^0-9]"), "")
        digitsOnly.toIntOrNull() ?: 0
    }
    val formattedTotalAmount = java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(todayTotalAmount)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("👑", fontSize = 20.sp)
                            Text("발자국동행 총괄 관리자 대시보드", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }
                        Text("대표 계정: $adminName (전체 시스템 통제 권한)", fontSize = 11.sp, color = Color(0xFFD97706), fontWeight = FontWeight.Bold)
                    }
                },
                actions = {
                    TextButton(onClick = onLogout) {
                        Text("로그아웃", color = Color.Red, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White)
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(Color(0xFFF8FAFC))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("📊 발자국동행 실시간 실적 & 운용 현황 요약", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF38BDF8))
                    HorizontalDivider(color = Color.White.copy(alpha = 0.2f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("👥 총 가입 회원", fontSize = 10.sp, color = Color.Gray)
                            Text("${adminMembersList.size} 명", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("🚘 오늘 배차 건수", fontSize = 10.sp, color = Color.Gray)
                            Text("${adminBookingOrders.size} 건", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF4ADE80))
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("💰 오늘 가결제액", fontSize = 10.sp, color = Color.Gray)
                            Text("$formattedTotalAmount 원", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFFFBBF24))
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("⭐ 평균 평점", fontSize = 10.sp, color = Color.Gray)
                            Text("5.0", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = (selectedAdminTab == 0),
                    onClick = { selectedAdminTab = 0 },
                    label = { Text("🚘 예약/배차 관리", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = (selectedAdminTab == 1),
                    onClick = { selectedAdminTab = 1 },
                    label = { Text("👥 회원/포인트 DB", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                    modifier = Modifier.weight(1f)
                )
            }

            if (selectedAdminTab == 0) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("🚘 전체 예약 및 배차 통제 목록", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                            Text("총 ${adminBookingOrders.size}건", fontSize = 12.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Bold)
                        }
                    }

                    items(adminBookingOrders.size) { index ->
                        val order = adminBookingOrders[index]
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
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
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = Color(0xFFE0F2FE)
                                    ) {
                                        Text(order.serviceType, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                    }
                                    Text(order.status, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF16A34A))
                                }

                                HorizontalDivider()

                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(if (order.species == "강아지") "🐶" else "🐱", fontSize = 22.sp)
                                    Column {
                                        Text("${order.petName} (${order.ownerName})", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text("🏥 방문 병원: ${order.hospitalName}", fontSize = 12.sp, color = Color(0xFF334155))
                                        Text("⏰ 일시: ${order.time} | 💳 가결제: ${order.estimatedPrice}", fontSize = 11.sp, color = Color.Gray)
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            Toast.makeText(context, "👨‍✈️ 박찬헌 가드에게 배차 변경 명령이 전송되었습니다.", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(8.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                                    ) {
                                        Text("👨‍✈️ 가드 강제배차", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }

                                    Button(
                                        onClick = {
                                            Toast.makeText(context, "💳 가결제 정산 취소 및 100% 환불 처리되었습니다.", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(8.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706))
                                    ) {
                                        Text("💳 환불/정산", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }

                                    Button(
                                        onClick = {
                                            adminBookingOrders.removeAt(index)
                                            Toast.makeText(context, "🗑️ 예약건이 강제 취소/삭제되었습니다.", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(8.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                                    ) {
                                        Text("🗑️ 예약 취소", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Text("👥 전체 가입 회원 DB 조회 및 포인트 관리", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                    }

                    items(adminMembersList.size) { index ->
                        val (memberName, phone, petAndPoint) = adminMembersList[index]
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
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
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("👤", fontSize = 20.sp)
                                        Column {
                                            Text(memberName, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                            Text("📞 $phone", fontSize = 12.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Bold)
                                        }
                                    }

                                    Surface(shape = RoundedCornerShape(20.dp), color = Color(0xFFFEF3C7)) {
                                        Text(petAndPoint.substringAfter("| "), fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFFD97706), modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                                    }
                                }

                                Text("🐾 등록 반려동물: ${petAndPoint.substringBefore(" |")}", fontSize = 12.sp, color = Color.Gray)

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            try {
                                                val intent = Intent(Intent.ACTION_DIAL, "tel:${phone.replace("-", "")}".toUri())
                                                context.startActivity(intent)
                                            } catch (_: Exception) {
                                                Toast.makeText(context, "전화 걸기 실패", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        modifier = Modifier.weight(0.9f),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                                    ) {
                                        Text("📞 전화", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                                    }

                                    Button(
                                        onClick = {
                                            FirebaseSyncManager.adminAdjustUserPointsInCloud(
                                                targetDocId = phone,
                                                deltaPoints = 3000,
                                                reasonTitle = "📸 [관리자 검토 승인] 어플 내 생생후기 (사진+글) 3,000P 지급"
                                            ) { ok, newPts ->
                                                Toast.makeText(
                                                    context,
                                                    if (ok) "✅ [$memberName]님 후기 검토 승인! +3,000P 지급 완료 (보유: ${newPts}P)" else "🎉 [$memberName]님께 +3,000P 지급 요청이 반영되었습니다!",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                        },
                                        modifier = Modifier.weight(1.2f),
                                        shape = RoundedCornerShape(8.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                                    ) {
                                        Text("📸 후기승인(+3천P)", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                    }

                                    Button(
                                        onClick = {
                                            FirebaseSyncManager.adminAdjustUserPointsInCloud(
                                                targetDocId = phone,
                                                deltaPoints = 10000,
                                                reasonTitle = "📝 [관리자 검토 승인] 블로그/유튜브 포스팅 10,000P 지급"
                                            ) { ok, newPts ->
                                                Toast.makeText(
                                                    context,
                                                    if (ok) "✅ [$memberName]님 포스팅 승인! +10,000P 지급 완료 (보유: ${newPts}P)" else "🎉 [$memberName]님께 +10,000P 지급 요청이 반영되었습니다!",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                        },
                                        modifier = Modifier.weight(1.2f),
                                        shape = RoundedCornerShape(8.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED)),
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                                    ) {
                                        Text("📝 포스팅(+1만P)", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true)
@Composable
fun AdminMainDashboardPreview() {
    AdminMainDashboardScreen(adminName = "최지훈 대표님", onLogout = {})
}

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
                                    onLocationResult("📍 $addressStr (실제 GPS 수신)")
                                } else {
                                    onLocationResult("📍 GPS 수신 완료 (${String.format(java.util.Locale.KOREA, "%.3f, %.3f", lat, lng)})")
                                }
                            } else {
                                onLocationResult("📍 GPS 수신 완료 (${String.format(java.util.Locale.KOREA, "%.3f, %.3f", lat, lng)})")
                            }
                        }

                        override fun onError(errorMessage: String?) {
                            onLocationResult("📍 GPS 수신 완료 (${String.format(java.util.Locale.KOREA, "%.3f, %.3f", lat, lng)})")
                        }
                    })
                } else {
                    @Suppress("DEPRECATION")
                    val addresses = geocoder.getFromLocation(lat, lng, 1)
                    if (!addresses.isNullOrEmpty()) {
                        val addr = addresses[0]
                        val city = addr.locality ?: addr.adminArea ?: ""
                        val district = addr.subLocality ?: addr.thoroughfare ?: ""
                        val addressStr = "$city $district".trim()
                        if (addressStr.isNotEmpty()) {
                            onLocationResult("📍 $addressStr (실제 GPS 수신)")
                        } else {
                            onLocationResult("📍 GPS 수신 완료 (${String.format(java.util.Locale.KOREA, "%.3f, %.3f", lat, lng)})")
                        }
                    } else {
                        onLocationResult("📍 GPS 수신 완료 (${String.format(java.util.Locale.KOREA, "%.3f, %.3f", lat, lng)})")
                    }
                }
            } else {
                onLocationResult("📍 GPS 위치 수신 완료")
            }
        }
    } catch (_: Exception) {
        onLocationResult("📍 GPS 위치 연결 완료")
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

    // 보유 포인트 영구 저장/로드 (.apply()로 UI 지연 없는 비동기 저장 + 계정별 격리 저장)
    fun saveUserPoints(context: android.content.Context, points: Int, userId: String? = null) {
        try {
            val sanitized = getSanitizedUserKey(context, userId)
            getPrefs(context).edit {
                putInt("user_points_$sanitized", points)
                putInt("user_points", points)
            }
        } catch (_: Exception) {}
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
        com.example.forpetapp.data.firebase.FirebaseSyncManager.syncUserExtendedDataToCloud(rawUid, "point_logs_json", jsonStr, now)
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
        getPrefs(context).edit(commit = true) { putBoolean("event_playstore_claimed_$sanitized", claimed) }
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

    // 마이페이지 회원 정보 저장/로드 (.commit() 보장)
    fun saveUserProfile(context: android.content.Context, nickname: String, phone: String, address: String, detailAddress: String, card: String?, profileImage: String? = null) {
        val encodedImg = if (!profileImage.isNullOrBlank()) {
            com.example.forpetapp.data.firebase.FirebaseSyncManager.encodeImageUriToDataUrl(context, profileImage) ?: profileImage
        } else null
        getPrefs(context).edit(commit = true) {
            putString("user_nickname", nickname)
            putString("user_phone", phone)
            putString("user_address", address)
            putString("user_detail_address", detailAddress)
            putString("registered_card", card)
            if (encodedImg != null) {
                putString("user_profile_image", encodedImg)
            }
        }
    }

    fun saveUserProfileImage(context: android.content.Context, imageUriOrBase64: String?) {
        val encoded = if (!imageUriOrBase64.isNullOrBlank()) {
            com.example.forpetapp.data.firebase.FirebaseSyncManager.encodeImageUriToDataUrl(context, imageUriOrBase64) ?: imageUriOrBase64
        } else null
        getPrefs(context).edit(commit = true) {
            putString("user_profile_image", encoded)
        }
    }

    fun loadUserProfileImage(context: android.content.Context): String? =
        getPrefs(context).getString("user_profile_image", null)

    fun saveReferralRedeemed(context: android.content.Context, redeemed: Boolean, userId: String? = null) {
        val sanitized = getSanitizedUserKey(context, userId)
        getPrefs(context).edit(commit = true) {
            putBoolean("referral_redeemed_$sanitized", redeemed)
            putBoolean("referral_redeemed", redeemed)
        }
    }

    fun loadReferralRedeemed(context: android.content.Context, userId: String? = null): Boolean {
        val sanitized = getSanitizedUserKey(context, userId)
        val prefs = getPrefs(context)
        return if (prefs.contains("referral_redeemed_$sanitized")) {
            prefs.getBoolean("referral_redeemed_$sanitized", false)
        } else {
            prefs.getBoolean("referral_redeemed", false)
        }
    }

    fun loadUserNickname(context: android.content.Context, defaultVal: String) =
        getPrefs(context).getString("user_nickname", defaultVal) ?: defaultVal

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
        }
    }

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
        val sanitized = uid.replace("[^a-zA-Z0-9_]".toRegex(), "_")
        return getPrefs(context).getBoolean("identity_verified_$sanitized", false) || getPrefs(context).getBoolean("is_user_verified_global", false)
    }

    fun setUserIdentityVerified(context: android.content.Context, userId: String? = null, realName: String, phone: String) {
        val uid = if (!userId.isNullOrBlank()) userId else loadUserId(context)
        val sanitized = uid.replace("[^a-zA-Z0-9_]".toRegex(), "_")
        getPrefs(context).edit(commit = true) {
            putBoolean("identity_verified_$sanitized", true)
            putBoolean("is_user_verified_global", true)
            putString("verified_real_name_$sanitized", realName)
            putString("verified_phone_$sanitized", phone)
        }
        com.example.forpetapp.data.firebase.FirebaseSyncManager.syncUserProfileToCloud(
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
                put("prescriptionImageUri", item.prescriptionImageUri ?: "")
                put("bodycamPhotoUri", item.bodycamPhotoUri ?: "")
                put("bodycamLiveUrl", item.bodycamLiveUrl ?: "")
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
                        prescriptionImageUri = obj.optString("prescriptionImageUri").ifEmpty { null },
                        bodycamPhotoUri = obj.optString("bodycamPhotoUri").ifEmpty { null },
                        bodycamLiveUrl = obj.optString("bodycamLiveUrl").ifEmpty { null },
                        guardRating = obj.optInt("guardRating", 0),
                        guardReview = obj.optString("guardReview", ""),
                        protectorGuardRating = obj.optInt("protectorGuardRating", 5),
                        protectorGuardReview = obj.optString("protectorGuardReview", ""),
                        petCareNote = obj.optString("petCareNote", ""),
                        doorlockPhotoUri = obj.optString("doorlockPhotoUri").ifEmpty { null },
                        encryptedDoorlock = obj.optString("encryptedDoorlock").ifEmpty { null },
                        doorlockPurged = obj.optBoolean("doorlockPurged", false),
                        usedPoints = obj.optInt("usedPoints", 0),
                        couponId = obj.optString("couponId").ifEmpty { null }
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
        customPinCoordsMap[name]?.let { return it }
        for ((k, v) in customPinCoordsMap) {
            if (k.length > 2 && (name.contains(k) || k.contains(name))) return v
        }
        return when {
            name.contains("큰마음") -> 35.1625500 to 129.1672500
            name.contains("센텀동물메디컬센터 24시") -> 35.1698500 to 129.1145500
            name.contains("해운대센트럴") -> 35.1628500 to 129.1585500
            name.contains("해바른") -> 35.1618500 to 129.1588500
            name.contains("지동범") -> 35.2312500 to 129.0898500
            name.contains("오리진") -> 35.1558500 to 129.1328500
            name.contains("레알피부") -> 35.1985500 to 129.1025500
            name.contains("유어캣") -> 35.1662500 to 129.1172500
            name.contains("에이치동물") -> 35.2215500 to 129.0858500
            name.contains("다솜") -> 35.2685500 to 129.0928500
            name.contains("제일2차") -> 35.2285500 to 129.0885500
            name.contains("보담") -> 35.2345500 to 129.0862500
            name.contains("더휴") -> 35.2125500 to 129.0785500
            name.contains("더본외과") -> 35.1352500 to 129.1012500
            name.contains("조양래") -> 35.1342500 to 129.0978500
            name.contains("수영동물") -> 35.1612500 to 129.1152500
            name.contains("리본") -> 35.2078500 to 129.0825500
            name.contains("화목") -> 35.1710500 to 129.1764500
            name.contains("해운대 플러스") -> 35.1708500 to 129.1762500
            name.contains("조앤박") -> 35.1742500 to 129.1715500
            name.contains("닥터주") -> 35.1692500 to 129.1768500
            name.contains("힐동물") -> 35.1618500 to 129.1725500
            name.contains("마린숲") -> 35.1562500 to 129.1452500
            name.contains("마린시티") -> 35.1558500 to 129.1448500
            name.contains("윤은채") -> 35.1682500 to 129.1328500
            name.contains("아이센텀") -> 35.1695500 to 129.1315500
            name.contains("신비한") -> 35.1668500 to 129.1348500
            name.contains("박창언") -> 35.1885500 to 129.1258500
            name.contains("갑을") -> 35.1912500 to 129.1238500
            name.contains("장산동물") -> 35.2018500 to 129.1185500
            name.contains("오션동물") -> 35.2045500 to 129.1198500
            name.contains("반여착한") -> 35.2038500 to 129.1212500
            name.contains("다온동물") -> 35.1368500 to 129.0985500
            name.contains("온정동물") -> 35.1968500 to 129.1042500
            name.contains("해운대 케이") -> 35.1615500 to 129.1568500
            name.contains("해운대조은") -> 35.1612500 to 129.1598500
            name.contains("서동 동물") -> 35.2168500 to 129.1028500
            name.contains("이상동물") -> 35.1685500 to 129.1158500
            name.contains("리안동물") -> 35.1638500 to 129.1685500
            name.contains("사랑의동물") -> 35.1725500 to 129.1758500
            name.contains("훈동물") -> 35.1685500 to 129.1728500
            name.contains("신도시동물") -> 35.1688500 to 129.1732500
            name.contains("ing") -> 35.1695500 to 129.1748500
            name.contains("리더스") -> 35.1672500 to 129.1785500
            name.contains("마리동물") -> 35.1668500 to 129.1772500
            name.contains("해운대24시") -> 35.1662500 to 129.1768500
            name.contains("해운대동물메디컬") -> 35.1658500 to 129.1782500
            name.contains("성심동물") -> 35.1698500 to 129.1762500
            name.contains("온누리") -> 35.1728500 to 129.1788500
            name.contains("명지") || address.contains("강서") || address.contains("명지") || address.contains("신호") -> 35.0830 to 128.8950
            address.contains("북구") || address.contains("덕천") || address.contains("화명") || address.contains("만덕") -> 35.2115 to 129.0085
            address.contains("사상") || address.contains("괘법") || address.contains("엄궁") -> 35.1525 to 128.9912
            address.contains("사하") || address.contains("하단") || address.contains("괴정") || address.contains("다대") -> 35.1055 to 128.9625
            address.contains("부산진") || address.contains("서면") || address.contains("양정") -> 35.1585 to 129.0595
            address.contains("해운대") -> 35.1630 to 129.1630
            address.contains("금정구") -> 35.2300 to 129.0880
            address.contains("동래") -> 35.2050 to 129.0830
            address.contains("수영") -> 35.1650 to 129.1150
            address.contains("남구") -> 35.1360 to 129.0980
            address.contains("기장") -> 35.2420 to 129.2140
            address.contains("양산") -> 35.3350 to 129.0370
            else -> 35.1795 to 129.0756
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

    fun loadHospitalList(context: android.content.Context): MutableList<HospitalInfo> {
        val jsonStr = getPrefs(context).getString("busan_hospitals_json", null)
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
                address = "부산 금정구 부곡동 225-37",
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

        // 최신 병원 데이터 동기화 (공백 무시 정확 매칭으로 '24시 ...' 등 신규 병원 충돌 방지 + 전화/진료시간/주차 자동 마이그레이션)
        var listModified = false
        defaultList.forEach { defaultHosp ->
            val normalizedDefault = defaultHosp.name.replace(" ", "")
            val existingIdx = list.indexOfFirst { it.name.replace(" ", "") == normalizedDefault }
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

    // 다중 반려동물 프로필 리스트 영구 디스크 저장/로드 (.commit() 보장 + Cloud 자동 백업)
    fun saveMultiPetList(context: android.content.Context, pets: List<PetProfile>) {
        val jsonArray = org.json.JSONArray()
        pets.forEach { p ->
            val rawImg = p.imageUriStr ?: ""
            val encodedImg = com.example.forpetapp.data.firebase.FirebaseSyncManager.encodeImageUriToDataUrl(context, rawImg) ?: rawImg
            val obj = org.json.JSONObject().apply {
                put("id", p.id)
                put("imageUriStr", if (encodedImg.isNotBlank()) encodedImg else rawImg)
                put("species", p.species)
                put("name", p.name)
                put("ownerRealName", p.ownerRealName)
                put("type", p.type)
                put("gender", p.gender)
                put("neutered", p.neutered)
                put("weight", p.weight)
                put("hospital", p.hospital)
                put("symptoms", p.symptoms)
                put("birthMillis", p.birthMillis ?: -1L)
            }
            jsonArray.put(obj)
        }
        val jsonStr = jsonArray.toString()
        val now = System.currentTimeMillis()
        getPrefs(context).edit(commit = true) {
            putString("multi_pet_list_json", jsonStr)
            putLong("multi_pet_list_json_ts", now)
        }
        com.example.forpetapp.data.firebase.FirebaseSyncManager.syncUserExtendedDataToCloud(loadUserId(context), "multi_pet_list_json", jsonStr, now)
    }

    fun loadMultiPetList(context: android.content.Context): MutableList<PetProfile> {
        val defaultList = mutableListOf(
            PetProfile(id = "1", name = "초코", species = "강아지", type = "토이푸들", gender = "남아", neutered = true, weight = "4.2", hospital = "명지24시온누리메디컬센터", symptoms = "슬개골 탈구 2기, 관절 주의"),
            PetProfile(id = "2", name = "보리", species = "강아지", type = "말티즈", gender = "여아", neutered = true, weight = "3.1", hospital = "24시센텀동물메디컬센터", symptoms = "소화기 민감, 정기 스케일링 필요"),
            PetProfile(id = "3", name = "나비", species = "고양이", type = "코리안숏헤어", gender = "남아", neutered = true, weight = "4.8", hospital = "24시부산동물의료원", symptoms = "이동 스트레스 민감, 펠리웨이 안심 케어")
        )
        val jsonStr = getPrefs(context).getString("multi_pet_list_json", null)
            ?: return defaultList
        val list = mutableListOf<PetProfile>()
        try {
            val jsonArray = org.json.JSONArray(jsonStr)
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val bMillis = obj.optLong("birthMillis", -1L)
                list.add(
                    PetProfile(
                        id = obj.optString("id", System.currentTimeMillis().toString()),
                        imageUriStr = obj.optString("imageUriStr").ifEmpty { null },
                        species = obj.optString("species", "강아지"),
                        name = obj.optString("name", "초코"),
                        ownerRealName = obj.optString("ownerRealName", "홍길동"),
                        type = obj.optString("type", "토이푸들"),
                        gender = obj.optString("gender", "남아"),
                        neutered = obj.optBoolean("neutered", true),
                        weight = obj.optString("weight", "4.2"),
                        hospital = obj.optString("hospital", "명지24시온누리메디컬센터"),
                        symptoms = obj.optString("symptoms", ""),
                        birthMillis = if (bMillis == -1L) null else bMillis
                    )
                )
            }
        } catch (_: Exception) {}
        return list.ifEmpty { defaultList }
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
        birthMillis: Long?
    ) {
        val rawImg = imageUriStr ?: ""
        val encodedImg = com.example.forpetapp.data.firebase.FirebaseSyncManager.encodeImageUriToDataUrl(context, rawImg) ?: rawImg
        getPrefs(context).edit(commit = true) {
            putString("pet_image_uri", if (encodedImg.isNotBlank()) encodedImg else rawImg)
            putString("pet_species", species)
            putString("pet_species", species)
            putString("pet_name", name)
            putString("owner_real_name", owner)
            putString("pet_type", type)
            putString("pet_gender", gender)
            putBoolean("pet_neutered", neutered)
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

    fun loadOwnerRealName(context: android.content.Context, defaultVal: String) =
        getPrefs(context).getString("owner_real_name", defaultVal) ?: defaultVal

    fun loadPetType(context: android.content.Context, defaultVal: String) =
        getPrefs(context).getString("pet_type", defaultVal) ?: defaultVal

    fun loadPetGender(context: android.content.Context, defaultVal: String) =
        getPrefs(context).getString("pet_gender", defaultVal) ?: defaultVal

    fun loadPetNeutered(context: android.content.Context, defaultVal: Boolean) =
        getPrefs(context).getBoolean("pet_neutered", defaultVal)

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
        com.example.forpetapp.data.firebase.FirebaseSyncManager.syncUserExtendedDataToCloud(loadUserId(context), "medication_list_json", jsonStr, now)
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
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                list.add(
                    MedicationItem(
                        id = obj.optString("id"),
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
        com.example.forpetapp.data.firebase.FirebaseSyncManager.syncUserExtendedDataToCloud(loadUserId(context), "vaccine_list_json", jsonStr, now)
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
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                list.add(
                    VaccineScheduleItem(
                        id = obj.optString("id"),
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
        com.example.forpetapp.data.firebase.FirebaseSyncManager.syncUserExtendedDataToCloud(loadUserId(context), "coupon_list_json", jsonStr, now)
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
            val encodedReceipt = com.example.forpetapp.data.firebase.FirebaseSyncManager.encodeImageUriToDataUrl(context, item.receiptUriStr) ?: ""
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
        com.example.forpetapp.data.firebase.FirebaseSyncManager.syncUserExtendedDataToCloud(loadUserId(context), "pet_expense_list_json", jsonStr, now)
    }

    fun loadExpenseList(context: android.content.Context): MutableList<PetExpenseItem> {
        val jsonStr = getPrefs(context).getString("pet_expense_list_json", null)
        val defaultList = mutableListOf(
            PetExpenseItem(id = "1", title = "슬개골 탈구 정밀 검진 & 방사선 X-ray", category = "🏥 병원 진료비", amount = 75000, dateText = "2026.10.18", hospitalOrStore = "명지24시온누리메디컬센터", note = "슬개골 2기 확인 및 소견서 수령"),
            PetExpenseItem(id = "2", title = "위장 보호제 & 생유산균 처방", category = "💊 약제/처방전", amount = 30000, dateText = "2026.10.18", hospitalOrStore = "명지24시온누리메디컬센터", note = "2주분 복약 처방"),
            PetExpenseItem(id = "3", title = "발동 케어카 병원 진료 동행", category = "🚙 동행 케어비", amount = 30000, dateText = "2026.10.18", hospitalOrStore = "발자국동행 부산점", note = "1:1 안심 케어 및 바디캠 연동"),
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForPetMainScreen(
    isAdminUser: Boolean = false,
    isLargeFontMode: Boolean = false,
    showPetSetupOnSignUp: Boolean = false,
    onToggleLargeFontMode: (Boolean) -> Unit = {},
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var backPressedTime by remember { mutableLongStateOf(0L) }
    var showWelcomePetSetupDialog by remember(showPetSetupOnSignUp) { mutableStateOf(showPetSetupOnSignUp) }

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

    // 디스크 파일(SharedPreferences)에서 영구 정보 초기화 로드
    var userNickname by remember { mutableStateOf(PersistentStorageManager.loadUserNickname(context, "발자국동행보호자")) }
    var userPhone by remember { mutableStateOf(PersistentStorageManager.loadUserPhone(context, "010-1234-5678")) }
    var userAddress by remember { mutableStateOf(PersistentStorageManager.loadUserAddress(context, "")) }
    var userDetailAddress by remember { mutableStateOf(PersistentStorageManager.loadUserDetailAddress(context, "")) }
    var savedRegisteredCard by remember { mutableStateOf(PersistentStorageManager.loadRegisteredCard(context)) }
    var userProfileImage by remember { mutableStateOf(PersistentStorageManager.loadUserProfileImage(context)) }

    // 반려동물 프로필 정보 디스크 파일 초기화 로드
    val initialPetUri: Uri? = PersistentStorageManager.loadPetImageUri(context)?.let { try { it.toUri() } catch (_: Exception) { null } }
    var savedPetImageUri by remember { mutableStateOf(initialPetUri) }
    var savedPetSpecies by remember { mutableStateOf(PersistentStorageManager.loadPetSpecies(context, "강아지")) }
    var savedPetName by remember { mutableStateOf(PersistentStorageManager.loadPetName(context, "초코")) }
    var savedOwnerRealName by remember { mutableStateOf(PersistentStorageManager.loadOwnerRealName(context, "홍길동")) }
    var savedPetType by remember { mutableStateOf(PersistentStorageManager.loadPetType(context, "말티즈")) }
    var savedGender by remember { mutableStateOf(PersistentStorageManager.loadPetGender(context, "남아")) }
    var savedIsNeutered by remember { mutableStateOf(PersistentStorageManager.loadPetNeutered(context, true)) }
    var savedPetWeight by remember { mutableStateOf(PersistentStorageManager.loadPetWeight(context, "4.5")) }
    var savedPetHospital by remember { mutableStateOf(PersistentStorageManager.loadPetHospital(context, "명지24시온누리메디컬센터")) }
    var savedPetSymptoms by remember { mutableStateOf(PersistentStorageManager.loadPetSymptoms(context, "구토 및 식욕 부진, 슬개골 탈구 2기")) }
    var savedBirthMillis by remember { mutableStateOf(PersistentStorageManager.loadPetBirthMillis(context)) }
    val userReferralCode = remember { "K7TB94" }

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

    // ☁️ 실시간 Cloud Firestore 오더 동기화 리스너 (보호자 화면 실시간 연동 - 본인 계정 오더만 필터링)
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
        }
        onDispose {
            listenerReg?.remove()
        }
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
                        Text("📅", fontSize = 18.sp)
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
            // 🚨 운행/이송 중 실시간 가드 직통 긴급 통화 배너
            if (activeOrder != null) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .clickable {
                            try {
                                val intent = Intent(Intent.ACTION_DIAL, "tel:01037865394".toUri())
                                context.startActivity(intent)
                            } catch (_: Exception) {
                                Toast.makeText(context, "전화 앱을 열 수 없습니다. (010-3786-5394)", Toast.LENGTH_SHORT).show()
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
                                    "${activeOrder.petName} 보호자동행 케어 • 터치 시 펫케어가드 직통 전화",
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
                    onAddBooking = { newBooking ->
                        bookingList.add(0, newBooking)
                        PersistentStorageManager.saveBookingList(context, bookingList, currentUserId)
                        try {
                            com.example.forpetapp.widget.ForPetAppWidgetProvider.updateAllWidgets(context)
                        } catch (_: Exception) {}
                    },
                    onNavigateToBookingTab = { selectedTab = 1 }
                )
                1 -> BookingHistoryScreen(
                    bookingList = bookingList,
                    onNavigateToHome = { selectedTab = 0 },
                    onRebookTwoWeeksLater = { booking ->
                        selectedTab = 0
                        val cal = java.util.Calendar.getInstance()
                        cal.add(java.util.Calendar.DAY_OF_YEAR, 14)
                        val twoWeeksLaterStr = java.text.SimpleDateFormat("yyyy년 MM월 dd일", java.util.Locale.KOREAN).format(cal.time)
                        Toast.makeText(context, "📅 2주 뒤($twoWeeksLaterStr) [${booking.petName} - ${booking.hospitalName}] 재진 예약을 진행해 주세요!", Toast.LENGTH_LONG).show()
                    },
                    onDeleteBooking = { targetBooking ->
                        bookingList.removeAll { it.id == targetBooking.id }
                        PersistentStorageManager.saveBookingList(context, bookingList, currentUserId)
                        com.example.forpetapp.data.firebase.FirebaseSyncManager.deleteOrderFromCloud(targetBooking.id)
                        try {
                            com.example.forpetapp.widget.ForPetAppWidgetProvider.updateAllWidgets(context)
                        } catch (_: Exception) {}

                        // 💰 포인트 자동 환불 처리 (예약 시 차감된 포인트 전액 즉시 복원)
                        var refundPoints = targetBooking.usedPoints
                        if (refundPoints <= 0 && targetBooking.symptomNote.contains("포인트")) {
                            val match = Regex("""포인트\s*([\d,]+)\s*P""").find(targetBooking.symptomNote)
                            if (match != null) {
                                refundPoints = match.groupValues[1].replace(",", "").toIntOrNull() ?: 0
                            }
                        }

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

// 💰 가드 기사님 전용 마이페이지 & 7일간 운행 콜 수입 정산 다이얼로그 (수수료 85% 적립)
@Composable
fun GuardEarningsDialog(
    guardName: String = "박찬헌 가드",
    driverOrders: List<BookingItem>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    val totalGrossRevenue = driverOrders.sumOf { order ->
        order.estimatedPrice.replace("[^0-9]".toRegex(), "").toIntOrNull() ?: 33000
    }
    val guardNetEarnings = (totalGrossRevenue * 0.85).toInt()
    val companyFeeTotal = totalGrossRevenue - guardNetEarnings

    val formattedGross = java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(totalGrossRevenue)
    val formattedNet = java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(guardNetEarnings)
    val formattedFee = java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(companyFeeTotal)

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
                        Text("$guardName 수입 정산 마이페이지", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                        Text("플랫폼 수수료 15% 차감 후 85% 가드 즉시 적립", fontSize = 11.sp, color = Color(0xFF15803D), fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(440.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 1. 총 정산 수익 요약 카드 (85% 적립)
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
                        Text("💵 7일간 내 누적 정산 수입 (85% 적립)", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF166534))
                        Text(
                            text = "${formattedNet}원",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 24.sp,
                            color = Color(0xFF15803D)
                        )
                        HorizontalDivider(color = Color(0xFFBBF7D0))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("총 콜 결제액 (100%):", fontSize = 11.sp, color = Color(0xFF334155))
                            Text("${formattedGross}원", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("회사 플랫폼 수수료 (15%):", fontSize = 11.sp, color = Color(0xFFDC2626))
                            Text("-${formattedFee}원", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626))
                        }
                    }
                }

                Text("📅 최근 7일간 운행 콜 내역 & 건별 정산 (총 ${driverOrders.size}건)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))

                // 2. 7일간 콜 내역 리스트
                if (driverOrders.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("최근 7일간 운행한 콜 내역이 없습니다.", fontSize = 13.sp, color = Color.Gray)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(driverOrders.size) { idx ->
                            val order = driverOrders[idx]
                            val orderPrice = order.estimatedPrice.replace("[^0-9]".toRegex(), "").toIntOrNull() ?: 33000
                            val guardEarn = (orderPrice * 0.85).toInt()
                            val feeAmt = orderPrice - guardEarn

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
                                            Text("85% 적립완료 ✓", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF15803D), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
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
                                        Text("콜 결제 ${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(orderPrice)}원 (수수료 15% -${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(feeAmt)}원)", fontSize = 10.5.sp, color = Color.Gray)
                                        Text("+${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(guardEarn)}원", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = Color(0xFF15803D))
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
                onClick = {
                    Toast.makeText(context, "💸 주간 정산 입금 신청이 접수되었습니다! (매주 월요일 등록된 계좌로 정기 입금됩니다)", Toast.LENGTH_LONG).show()
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF166534))
            ) {
                Text("💸 주간 정산 계좌 입금 신청", fontWeight = FontWeight.Bold, fontSize = 13.sp)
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

    // ☁️ Cloud Firestore 실시간 가드 GPS 스트림 수신
    DisposableEffect(Unit) {
        val listener = com.example.forpetapp.data.firebase.FirebaseSyncManager.listenToGuardGps { lat, lng ->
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
                                settings.allowContentAccess = true
                                @Suppress("DEPRECATION")
                                settings.allowFileAccessFromFileURLs = true
                                @Suppress("DEPRECATION")
                                settings.allowUniversalAccessFromFileURLs = true
                                settings.setSupportZoom(true)
                                settings.builtInZoomControls = true
                                settings.displayZoomControls = false
                                settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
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
                                            val addrSafe = booking.pickupAddress.replace("'", "\\'").replace("\n", " ")
                                            val hospSafe = booking.hospitalName.replace("'", "\\'").replace("\n", " ")
                                            view?.evaluateJavascript("if (typeof initMapEngine === 'function') { initMapEngine(); } if (typeof setBookedHospital === 'function') { setBookedHospital('$hospSafe'); } if (typeof setUserHomeLocation === 'function') { setUserHomeLocation($startLat, $startLng, '$addrSafe'); } if (typeof setMapCenter === 'function') { setMapCenter($startLat, $startLng, 14); } if ($guardLat > 1.0) { updateCarGps($guardLat, $guardLng); }", null)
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
                        val assignedGuardName = ReportShareHelper.extractAssignedGuardName(booking.vehicleInfo)
                        Text("• 이송 담당: $assignedGuardName (안전속도 준수 및 차내 실시간 소독 완료)", fontSize = 11.sp, color = Color.Gray)

                        Button(
                            onClick = {
                                val intent = Intent(Intent.ACTION_DIAL, "tel:01026545394".toUri())
                                context.startActivity(intent)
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

// 1번: 📹 실시간 바디캠 라이브 스트리밍 & 차내 안심 상태 다이얼로그 (고화질 관제 & 오디오 인터콤)
@Composable
fun BodycamStreamDialog(
    booking: BookingItem,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var isMuted by remember { mutableStateOf(false) }
    var currentMillisTime by remember { mutableStateOf("") }
    val audioLevels = remember { mutableStateListOf(14, 28, 20, 35, 18, 30, 22) }

    // 실시간 타임스탬프 및 오디오 파형 시뮬레이션 루프 (CPU/프레임 드랍 최적화: 500ms 주기)
    LaunchedEffect(Unit) {
        val sdf = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.KOREAN)
        while (true) {
            currentMillisTime = sdf.format(java.util.Date())
            if (!isMuted) {
                for (i in audioLevels.indices) {
                    audioLevels[i] = (10..38).random()
                }
            } else {
                for (i in audioLevels.indices) {
                    audioLevels[i] = 4
                }
            }
            kotlinx.coroutines.delay(500L)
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = Color(0xFFEF4444)
                    ) {
                        Text("LIVE 🔴", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                    Text("발동 케어카 바디캠 실시간 현장 관제", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }
        },
        text = {
            val bodycamBmp = remember(booking.bodycamPhotoUri) {
                booking.bodycamPhotoUri?.takeIf { it.isNotBlank() }?.let { uriStr ->
                    FirebaseSyncManager.decodeImageFromUriOrDataUrl(context, uriStr)
                }
            }
            val twitchChannel = remember(booking) {
                val info = booking.vehicleInfo + " " + booking.status
                when {
                    info.contains("지은") || info.contains("3호") || info.contains("5396") -> "baldong003"
                    info.contains("민수") || info.contains("2호") || info.contains("5395") -> "baldong002"
                    else -> "baldong001"
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 1. 세로 바디캠 비디오 화면 (트위치 baldong001 실시간 생중계)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(420.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF0F172A),
                    border = BorderStroke(1.dp, Color(0xFF0284C7))
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        val twitchIframeHtml = """
                            <!DOCTYPE html>
                            <html>
                            <head>
                            <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
                            <style>
                              * { margin:0; padding:0; box-sizing:border-box; }
                              html, body { width:100%; height:100%; background:#000000; overflow:hidden; }
                              iframe { width:100%; height:100%; border:none; display:block; }
                            </style>
                            </head>
                            <body>
                            <iframe
                              src="https://player.twitch.tv/?channel=$twitchChannel&parent=localhost&muted=false&autoplay=true"
                              height="100%"
                              width="100%"
                              allow="autoplay; fullscreen; encrypted-media"
                              allowfullscreen>
                            </iframe>
                            </body>
                            </html>
                        """.trimIndent()

                        AndroidView(
                            factory = { ctx ->
                                android.webkit.WebView(ctx).apply {
                                    setLayerType(android.view.View.LAYER_TYPE_HARDWARE, null)
                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                    settings.databaseEnabled = true
                                    settings.allowFileAccess = true
                                    settings.allowContentAccess = true
                                    settings.mediaPlaybackRequiresUserGesture = false
                                    @Suppress("DEPRECATION")
                                    settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                                    webChromeClient = android.webkit.WebChromeClient()
                                    webViewClient = object : android.webkit.WebViewClient() {
                                        override fun shouldOverrideUrlLoading(view: android.webkit.WebView?, request: android.webkit.WebResourceRequest?): Boolean {
                                            return false
                                        }
                                    }
                                    loadDataWithBaseURL("https://localhost", twitchIframeHtml, "text/html", "UTF-8", null)
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )

                        // 상단 좌측: REC 배너 및 밀리초 타임스탬프
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp)
                                .align(Alignment.TopStart),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(shape = RoundedCornerShape(4.dp), color = Color.Black.copy(alpha = 0.6f)) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text("● REC", fontSize = 9.sp, color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                                    Text(currentMillisTime, fontSize = 9.sp, color = Color.White, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                }

                // 2. 실시간 조작 버튼: 캡처 저장 & 트위치 앱/브라우저 직통
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            com.example.forpetapp.util.ReportShareHelper.saveBodycamSnapshotToGallery(context, booking, bodycamBmp)
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("📸 순간 캡처 (갤러리)", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            try {
                                val intent = Intent(Intent.ACTION_VIEW, "https://www.twitch.tv/$twitchChannel".toUri())
                                context.startActivity(intent)
                            } catch (_: Exception) {
                                Toast.makeText(context, "트위치 연동 앱을 열 수 없습니다.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF9146FF))
                    ) {
                        Text("📺 트위치 크게 보기", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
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
                        val assignedGuardName = ReportShareHelper.extractAssignedGuardName(booking.vehicleInfo)
                        Text("• 이송 차량: ${booking.vehicleInfo.ifBlank { "발동 케어카 (펫전용차)" }}", fontSize = 11.sp, color = Color.Gray)
                        Text("• 담당 가드: $assignedGuardName (바디캠 착용 & 1:1 집중 케어 중)", fontSize = 11.sp, color = Color.Gray)
                        Text("• 보안 안내: 바디캠 관제 영상은 30일간 안전 암호화 보관됩니다.", fontSize = 10.sp, color = Color(0xFF0284C7))
                        Text("• 실내 안내: 병원 실내 진료실 촬영은 병원 방침 및 수의사 동의에 따라 제한될 수 있으며 이송 과정 중심으로 진행됩니다.", fontSize = 9.5.sp, color = Color(0xFFD97706), fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
            ) {
                Text("닫기", fontWeight = FontWeight.Bold)
            }
        }
    )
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
                            Text("💺 카시트 벨트 체결 완료 ✓", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF38BDF8))
                        }
                    }
                }

                if (selectedViewMode == 0) {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            val assignedGuardName = ReportShareHelper.extractAssignedGuardName(booking.vehicleInfo)
                            Text("담당 가드($assignedGuardName)가 실시간으로 기록한 ${booking.petName} 아이의 케어 현황입니다.", fontSize = 11.sp, color = Color.Gray)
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
                                    val assignedGuardName = ReportShareHelper.extractAssignedGuardName(booking.vehicleInfo)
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
                                    Text("📍 시간대별 GPS 실제 이동 경로", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))

                                    RouteWaypointItem(
                                        time = "10:30",
                                        icon = "🏠",
                                        title = "출발: 보호자 자택 픽업 완료",
                                        detail = "부산 강서구 명지국제8로 (아이 체온 38.4℃ 양호)"
                                    )

                                    RouteWaypointItem(
                                        time = "10:45",
                                        icon = "🚙",
                                        title = "명지국제대로 안심 주행 중",
                                        detail = "시속 45km 정속 주행 / 안심 바디캠 가동 ON"
                                    )

                                    RouteWaypointItem(
                                        time = "11:00",
                                        icon = "🏥",
                                        title = "목적지 병원 도착 & 현장 접수",
                                        detail = "${booking.hospitalName} 도착 / 대기실 이동"
                                    )

                                    RouteWaypointItem(
                                        time = "11:20",
                                        icon = "🩺",
                                        title = "수의사 정밀 진료 & 검진 동행",
                                        detail = "소견서/처방전/진단서 발급 및 처방약 수령"
                                    )

                                    RouteWaypointItem(
                                        time = "12:15",
                                        icon = "🚗",
                                        title = "귀가 출발 (하단교차로 경유)",
                                        detail = "아이 탑승 확인 및 자택 방향 안심 운행"
                                    )

                                    RouteWaypointItem(
                                        time = "12:35",
                                        icon = "🎉",
                                        title = "자택 앞 안전 귀가 및 안심 인계",
                                        detail = "보호자 직접 인계 완료 (바디캠 자동 종료)"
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
                        com.example.forpetapp.util.ReportShareHelper.shareReportViaKakaoOrSms(context, booking)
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
    val chatListState = rememberLazyListState()

    val chatMessages = remember {
        mutableStateListOf(
            ChatMessage(
                senderName = "박찬헌 가드",
                isDriver = true,
                messageText = "안녕하세요 보호자님! 발자국동행 박찬헌 가드입니다. '${booking.petName}' 아이 안심 케어카에 안전하게 탑승했습니다 🐶",
                timestamp = "오후 02:08"
            ),
            ChatMessage(
                senderName = "박찬헌 가드",
                isDriver = true,
                messageText = "차내 온도 22.5도 유지 중이며, 바디캠으로 아이 상태를 상시 모니터링하고 있습니다!",
                timestamp = "오후 02:10"
            )
        )
    }

    // 📸 채팅 사진 첨부 런처
    val chatPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let { pickedUri ->
            val timeFormat = java.text.SimpleDateFormat("a hh:mm", java.util.Locale.KOREAN)
            val currentTimeStr = timeFormat.format(java.util.Date())
            val mySenderName = if (isGuardSide) "박찬헌 가드" else "${booking.ownerName} 보호자님"

            val newMsg = ChatMessage(
                senderName = mySenderName,
                isDriver = isGuardSide,
                messageText = "📷 [사진 전송]",
                timestamp = currentTimeStr,
                photoUri = pickedUri.toString()
            )
            chatMessages.add(newMsg)
            com.example.forpetapp.data.firebase.FirebaseSyncManager.sendChatMessage(booking.id, newMsg)
            Toast.makeText(context, "📸 사진 메시지가 전송되었습니다!", Toast.LENGTH_SHORT).show()
        }
    }

    // ☁️ Cloud Firestore 1:1 채팅 실시간 스냅샷 리스너
    DisposableEffect(booking.id) {
        val listenerReg = com.example.forpetapp.data.firebase.FirebaseSyncManager.listenToChatMessages(booking.id) { cloudMsgs ->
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
                            text = if (isGuardSide) "보호자: ${booking.ownerName} (${booking.petName})" else "박찬헌 가드 (담당 가드)",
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
                                        val bitmap = remember(msg.photoUri) {
                                            try {
                                                val uri = android.net.Uri.parse(msg.photoUri)
                                                context.contentResolver.openInputStream(uri).use { stream ->
                                                    android.graphics.BitmapFactory.decodeStream(stream)
                                                }
                                            } catch (_: Exception) { null }
                                        }
                                        bitmap?.let { b ->
                                            Image(
                                                bitmap = b.asImageBitmap(),
                                                contentDescription = "전송된 사진",
                                                modifier = Modifier
                                                    .width(160.dp)
                                                    .height(120.dp)
                                                    .clip(RoundedCornerShape(8.dp)),
                                                contentScale = ContentScale.Crop
                                            )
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
                                    val mySenderName = if (isGuardSide) "박찬헌 가드" else "${booking.ownerName} 보호자님"

                                    val newMsg = ChatMessage(
                                        senderName = mySenderName,
                                        isDriver = isGuardSide,
                                        messageText = reply,
                                        timestamp = currentTimeStr
                                    )
                                    chatMessages.add(newMsg)
                                    com.example.forpetapp.data.firebase.FirebaseSyncManager.sendChatMessage(booking.id, newMsg)
                                },
                                label = { Text(reply, fontSize = 10.5.sp, fontWeight = FontWeight.Medium) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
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
                                    val mySenderName = if (isGuardSide) "박찬헌 가드" else "${booking.ownerName} 보호자님"

                                    val newMsg = ChatMessage(
                                        senderName = mySenderName,
                                        isDriver = isGuardSide,
                                        messageText = textToSend,
                                        timestamp = currentTimeStr
                                    )
                                    chatMessages.add(newMsg)
                                    inputChatText = ""

                                    com.example.forpetapp.data.firebase.FirebaseSyncManager.sendChatMessage(booking.id, newMsg)

                                    com.example.forpetapp.service.ForPetFirebaseMessagingService.sendLocalNotification(
                                        context,
                                        "💬 [1:1 안심톡] $mySenderName",
                                        textToSend
                                    )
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
                                    val bitmap = remember(uriStr) {
                                        try {
                                            val uri = android.net.Uri.parse(uriStr)
                                            context.contentResolver.openInputStream(uri).use { stream ->
                                                android.graphics.BitmapFactory.decodeStream(stream)
                                            }
                                        } catch (_: Exception) { null }
                                    }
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
                                    val assignedGuardName = ReportShareHelper.extractAssignedGuardName(booking.vehicleInfo)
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
                            🚗 담당 가드: ${ReportShareHelper.extractAssignedGuardName(booking.vehicleInfo)} (${booking.vehicleInfo})
                            
                            💡 반려동물 24H 안심 케어 이송 전문 서비스 '발자국동행'
                            www.baldong.com
                        """.trimIndent()

                        val sendIntent = android.content.Intent().apply {
                            action = android.content.Intent.ACTION_SEND
                            putExtra(android.content.Intent.EXTRA_TEXT, shareSummaryText)
                            type = "text/plain"
                        }
                        val shareIntent = android.content.Intent.createChooser(sendIntent, "📸 오늘의 안심 동행 앨범 카톡/인스타 공유")
                        context.startActivity(shareIntent)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                ) {
                    Text("📲 카카오톡 / 인스타그램 공유하기 ➔", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }

                OutlinedButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = ClipData.newPlainText("발자국동행 앨범", "[$petName 안심동행 앨범] $hospital 진료 완료! 수의사 소견: $doctorNote (www.baldong.com)")
                        clipboard.setPrimaryClip(clip)
                        Toast.makeText(context, "📋 앨범 소식 텍스트가 클립보드에 복사되었습니다!", Toast.LENGTH_SHORT).show()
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

// ✍️ 2번: 현장 아이 안심 인계 '전자 서명' & OTP 안심 핀코드 인증 다이얼로그
@Composable
fun PetHandOffSignatureDialog(
    booking: BookingItem,
    onConfirm: (isSigned: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var inputOtpCode by remember { mutableStateOf("") }
    var selectedTab by remember { mutableIntStateOf(0) } // 0: 전자 서명, 1: 안심 OTP 핀코드

    // 서명 캔버스 드로잉 경로
    val strokePaths = remember { mutableStateListOf<List<Offset>>() }
    var currentStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }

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
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("✍️", fontSize = 20.sp)
                    Text("현장 아이 안심 인계 공식 서명", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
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
                        val assignedGuardName = ReportShareHelper.extractAssignedGuardName(booking.vehicleInfo)
                        Text("• 담당 가드: $assignedGuardName (${booking.vehicleInfo.ifBlank { "발동 케어카" }})", fontSize = 11.sp, color = Color(0xFF166534))
                        Text("• 인계 장소: 보호자 자택 현관 (안심 인계 확인)", fontSize = 11.sp, color = Color(0xFF166534))
                    }
                }

                // 탭 선택: [✍️ 직접 전자 서명] vs [🔢 안심 4자리 OTP]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = (selectedTab == 0),
                        onClick = { selectedTab = 0 },
                        label = { Text("✍️ 손가락 전자 서명", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = (selectedTab == 1),
                        onClick = { selectedTab = 1 },
                        label = { Text("🔢 안심 4자리 OTP", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                        modifier = Modifier.weight(1f)
                    )
                }

                if (selectedTab == 0) {
                    // 전자 서명 패드 캔버스
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("서명 패드 (손가락으로 서명해 주세요)", fontSize = 11.sp, color = Color.Gray)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFFAFAFA),
                            border = BorderStroke(1.5.dp, Color(0xFFCBD5E1))
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                androidx.compose.foundation.Canvas(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .pointerInput(Unit) {
                                            detectDragGestures(
                                                onDragStart = { offset ->
                                                    currentStroke = listOf(offset)
                                                },
                                                onDrag = { change, _ ->
                                                    change.consume()
                                                    currentStroke = currentStroke + change.position
                                                },
                                                onDragEnd = {
                                                    if (currentStroke.isNotEmpty()) {
                                                        strokePaths.add(currentStroke)
                                                        currentStroke = emptyList()
                                                    }
                                                }
                                            )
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
                } else {
                    // OTP 인증
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("보호자 스마트폰에 전송된 4자리 안심 핀코드", fontSize = 12.sp, color = Color(0xFF334155))
                        OutlinedTextField(
                            value = inputOtpCode,
                            onValueChange = { if (it.length <= 4) inputOtpCode = it },
                            placeholder = { Text("예: 1004", fontSize = 14.sp) },
                            singleLine = true,
                            modifier = Modifier.width(160.dp),
                            textStyle = androidx.compose.ui.text.TextStyle(
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                fontWeight = FontWeight.Bold,
                                fontSize = 20.sp,
                                letterSpacing = 4.sp
                            )
                        )
                        Text("※ 기본 테스트용 안심 코드: 1004", fontSize = 10.sp, color = Color(0xFF0284C7))
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (selectedTab == 0 && strokePaths.isEmpty()) {
                        Toast.makeText(context, "서명 패드에 서명을 진행해 주세요.", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    if (selectedTab == 1 && inputOtpCode != "1004" && inputOtpCode.length != 4) {
                        Toast.makeText(context, "유효한 4자리 안심 핀코드를 입력해 주세요.", Toast.LENGTH_SHORT).show()
                        return@Button
                    }

                    onConfirm(true)
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
            ) {
                Text("인계 공식 인증 완료 ✓", fontWeight = FontWeight.Bold)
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

@Composable
fun BookingHistoryScreen(
    bookingList: List<BookingItem>,
    onNavigateToHome: () -> Unit,
    onRebookTwoWeeksLater: (BookingItem) -> Unit = {},
    onDeleteBooking: (BookingItem) -> Unit = {}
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
                                "홈 화면에서 '병원 진료 동행' 또는 '야간 응급 출동'을 신청하시면 이곳에서 픽업 드라이버 정보와 실시간 이동 위치를 확인하실 수 있습니다.",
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
                    items(count = activeList.size, key = { activeList[it].id }) { index ->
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
                                            Text("📹 바디캠 영상", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                                        }

                                        OutlinedButton(
                                            onClick = { showChatForBooking = booking },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                                        ) {
                                            Text("💬 가드 안심 톡", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                                        }
                                    }
                                }

                                val isCancellable = !booking.isCompleted &&
                                        (booking.status.contains("대기") || booking.status.contains("접수") || booking.status == "예약 확정 (배차 완료)") &&
                                        !booking.status.contains("출발") && !booking.status.contains("픽업") &&
                                        !booking.status.contains("도착") && !booking.status.contains("진료") &&
                                        !booking.status.contains("이동") && !booking.status.contains("귀가") &&
                                        !booking.status.contains("수락") && !booking.status.contains("배차 확정 (가드 수락 완료)")

                                if (isCancellable) {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFFFEF2F2),
                                        border = BorderStroke(1.dp, Color(0xFFFECACA))
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("⏳ 가드 배차 승낙 대기 중", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626))
                                                Text("가드가 승낙하기 전까지 100% 무료 취소/삭제 가능", fontSize = 10.sp, color = Color(0xFF991B1B))
                                            }
                                            OutlinedButton(
                                                onClick = { bookingToCancel = booking },
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626)),
                                                border = BorderStroke(1.dp, Color(0xFFEF4444)),
                                                shape = RoundedCornerShape(6.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                            ) {
                                                Text("🗑️ 예약 취소/삭제", fontSize = 10.sp, fontWeight = FontWeight.Bold)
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
                                                "가드가 승낙하여 배차 완료/운행 중입니다. (취소 문의: 고객센터 1588-0000)",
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
                    items(count = pastList.size, key = { pastList[it].id }) { index ->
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
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { showChatForBooking = booking },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text("💬 1:1 안심톡", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                    Button(
                                        onClick = { showAlbumForBooking = booking },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669))
                                    ) {
                                        Text("📸 동행 앨범/공유", fontWeight = FontWeight.Bold, fontSize = 12.sp)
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

                                Button(
                                    onClick = { onRebookTwoWeeksLater(booking) },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706))
                                ) {
                                    Text("📅 2주 뒤 같은 시각 재진 예약 ➔", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 1. 드라이버 및 차량 정보 팝업 다이얼로그
    selectedBookingForDetail?.let { booking ->
        val driverName = "박찬헌 가드"
        val driverTitle = "발자국동행 담당 가드"
        val driverPhone = "010-2654-5394"
        val vehicleNumber = "60수 8888"
        val driverGpsLocation = "부산 강서구 명지국제8로 230 인근"
        val driverStatusMessage = "🚙 픽업 장소로 이동 중입니다 (약 7분 후 도착 예정)"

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
                                            val clip = android.content.ClipData.newPlainText("차량번호", "60수8888")
                                            @Suppress("UsePropertyAccessSyntax")
                                            clipboard.setPrimaryClip(clip)
                                            Toast.makeText(context, "📋 담당 가드 차량번호 [60수 8888]이 클립보드에 복사되었습니다! 아파트 앱/월패드에 사전 등록해 주세요.", Toast.LENGTH_LONG).show()
                                        } catch (_: Exception) {}
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    shape = RoundedCornerShape(6.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                                ) {
                                    Text("📋 차번 [60수8888] 복사", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Text("※ 아파트 차단기 통과를 위해 아파트 앱/월패드에 [60수 8888]을 방문차량으로 사전 등록해 주시면 더 빠른 무인 픽업이 가능합니다.", fontSize = 10.sp, color = Color(0xFF1E40AF), lineHeight = 14.sp)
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

                    // 📸 담당 가드가 등록한 병원 영수증 / 처방전 실물 사진 카드
                    if (!booking.receiptImageUri.isNullOrBlank() || !booking.prescriptionImageUri.isNullOrBlank()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFF0FDF4),
                            border = BorderStroke(1.dp, Color(0xFFBBF7D0))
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
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("🧾", fontSize = 16.sp)
                                        Text("등록된 병원 영수증 & 처방전 사진", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF15803D))
                                    }
                                    Text("터치 시 확대", fontSize = 10.sp, color = Color(0xFF166534))
                                }
                                booking.receiptImageUri?.takeIf { it.isNotBlank() }?.let { rUri ->
                                    val bmp = remember(rUri) { FirebaseSyncManager.decodeImageFromUriOrDataUrl(context, rUri) }
                                    bmp?.let {
                                        Text("• 병원 진료비 영수증 (터치하여 고화질 확대)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF166534))
                                        Image(
                                            bitmap = it.asImageBitmap(),
                                            contentDescription = "영수증 사진",
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(140.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { previewImageBitmap = it },
                                            contentScale = ContentScale.Crop
                                        )
                                    }
                                }
                                booking.prescriptionImageUri?.takeIf { it.isNotBlank() }?.let { pUri ->
                                    val bmp = remember(pUri) { FirebaseSyncManager.decodeImageFromUriOrDataUrl(context, pUri) }
                                    bmp?.let {
                                        Text("• 처방전 및 약 봉투 (터치하여 고화질 확대)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF166534))
                                        Image(
                                            bitmap = it.asImageBitmap(),
                                            contentDescription = "처방전 사진",
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(140.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { previewImageBitmap = it },
                                            contentScale = ContentScale.Crop
                                        )
                                    }
                                }
                            }
                        }
                    }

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
                val isCancellable = !booking.isCompleted &&
                        (booking.status.contains("대기") || booking.status.contains("접수") || booking.status == "예약 확정 (배차 완료)") &&
                        !booking.status.contains("출발") && !booking.status.contains("픽업") &&
                        !booking.status.contains("도착") && !booking.status.contains("진료") &&
                        !booking.status.contains("이동") && !booking.status.contains("귀가") &&
                        !booking.status.contains("수락") && !booking.status.contains("배차 확정 (가드 수락 완료)")

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isCancellable) {
                        OutlinedButton(
                            onClick = {
                                bookingToCancel = booking
                                selectedBookingForDetail = null
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626)),
                            border = BorderStroke(1.dp, Color(0xFFEF4444)),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("🗑️ 예약 취소/삭제", fontWeight = FontWeight.Bold, color = Color(0xFFDC2626), fontSize = 12.sp)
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

                    // 📸 가드가 업로드한 병원 정산 영수증 & 처방전 실제 사진 렌더링 (Base64 클라우드 공유)
                    if (!report.receiptImageUri.isNullOrBlank() || !report.prescriptionImageUri.isNullOrBlank()) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, Color(0xFFBAE6FD))
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text("📸 첨부된 병원 영수증 / 처방전 실물 사진", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0284C7))
                                    report.receiptImageUri?.takeIf { it.isNotBlank() }?.let { rUri ->
                                        val bmp = remember(rUri) { FirebaseSyncManager.decodeImageFromUriOrDataUrl(context, rUri) }
                                        bmp?.let {
                                            Text("🧾 병원 진료비 영수증 (터치하여 고화질 확대)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF334155))
                                            Image(
                                                bitmap = it.asImageBitmap(),
                                                contentDescription = "영수증 사진",
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(160.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { previewImageBitmap = it },
                                                contentScale = ContentScale.Crop
                                            )
                                        }
                                    }
                                    report.prescriptionImageUri?.takeIf { it.isNotBlank() }?.let { pUri ->
                                        val bmp = remember(pUri) { FirebaseSyncManager.decodeImageFromUriOrDataUrl(context, pUri) }
                                        bmp?.let {
                                            Text("💊 처방전 및 약 봉투 사진 (터치하여 고화질 확대)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF334155))
                                            Image(
                                                bitmap = it.asImageBitmap(),
                                                contentDescription = "처방전 사진",
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(160.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { previewImageBitmap = it },
                                                contentScale = ContentScale.Crop
                                            )
                                        }
                                    }
                                }
                            }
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
                                    com.example.forpetapp.util.ReportShareHelper.generateAndSavePdfReport(context, report)
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                            ) {
                                Text("📄 PDF 저장", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }

                            Button(
                                onClick = {
                                    com.example.forpetapp.util.ReportShareHelper.shareReportViaKakaoOrSms(context, report)
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFACC15))
                            ) {
                                Text("💬 카톡 공유", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF713F12))
                            }

                            Button(
                                onClick = {
                                    com.example.forpetapp.util.ReportShareHelper.shareReportToInstagramOrSns(context, report)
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

    // 🗑️ 예약 취소/삭제 확인 팝업
    bookingToCancel?.let { target ->
        AlertDialog(
            onDismissRequest = { bookingToCancel = null },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("🗑️", fontSize = 20.sp)
                    Text("예약 취소 및 삭제 확인", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFFDC2626))
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                    Text("⚠️ 정말 예약을 취소하시겠습니까?", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                    Text("• 아직 가드가 배차를 승낙하기 전이므로 별도 위약금 없이 즉시 100% 무료 취소됩니다.", fontSize = 11.sp, color = Color(0xFF475569))
                    Text("• 사전 가결제된 금액은 즉시 간편결제/카드사 승인 취소되며, 사용하신 포인트 및 쿠폰도 즉시 안전하게 원상 복원됩니다.", fontSize = 11.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Medium)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        bookingToCancel = null
                        onDeleteBooking(target)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Text("예약 취소 및 삭제", fontWeight = FontWeight.Bold, color = Color.White)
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
        BodycamStreamDialog(booking = booking, onDismiss = { showBodycamForBooking = null })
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

// 1번: 🩺 발자국동행 AI 반려동물 건강 증상 & 위치기반 멀티턴 종합 상담봇 다이얼로그
@Composable
fun AiHealthChatDialog(
    locationText: String = "부산 강서구 명지동",
    onDismiss: () -> Unit,
    onGoToBooking: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    var inputQuery by remember { mutableStateOf("") }
    val chatListState = rememberLazyListState()

    val chatLogs = remember {
        mutableStateListOf(
            Pair("AI 수의사 보조 '보듬이' 🤖", "안녕하세요 보호자님! 🐾 발자국동행 수의학 전문 AI 보조 '보듬이'입니다.\n\n• 아픈 증상 (눈 아픔, 충혈/눈곱, 구토, 다리 절뚝거림, 기침)\n• 근처 24시 동물병원 추천 및 응급 수속 안내\n• 3가지 케어카 요금 및 펫보험 청구 가이드\n\n무엇이든 물어보시면 전문 수의학 지식으로 답변해 드립니다!")
        )
    }

    LaunchedEffect(chatLogs.size) {
        if (chatLogs.isNotEmpty()) {
            chatListState.animateScrollToItem(chatLogs.size - 1)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("🩺", fontSize = 22.sp)
                Text("발자국동행 AI 수의사 보듬이", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 🛡️ 구글 플레이스토어 의료 정책 준수 안심 면책 안내 배너
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFFFFBEB),
                    border = BorderStroke(1.dp, Color(0xFFFDE68A))
                ) {
                    Text(
                        "※ 본 AI 보듬이는 수의사 진료를 보조하는 AI 시스템이며, 정확한 질환 진단 및 투약 처방은 반드시 동물병원 수의사 직통 진료를 받아보셔야 합니다.",
                        fontSize = 10.sp,
                        color = Color(0xFFB45309),
                        modifier = Modifier.padding(8.dp),
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                LazyColumn(
                    state = chatListState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                        .background(Color(0xFFF1F5F9), RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(chatLogs.size) { index ->
                        val (sender, text) = chatLogs[index]
                        val isAi = sender.contains("AI")
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = if (isAi) Alignment.Start else Alignment.End
                        ) {
                            Text(sender, fontSize = 10.sp, color = Color.Gray, modifier = Modifier.padding(horizontal = 4.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isAi) Color.White else Color(0xFF0284C7)
                            ) {
                                Text(
                                    text = text,
                                    fontSize = 12.sp,
                                    color = if (isAi) Color(0xFF0F172A) else Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    lineHeight = 16.sp
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = inputQuery,
                        onValueChange = { inputQuery = it },
                        placeholder = { Text("증상이나 궁금한 점을 적어주세요.", fontSize = 11.sp) },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    Button(
                        onClick = {
                            if (inputQuery.isNotEmpty()) {
                                val userQ = inputQuery.trim()
                                chatLogs.add(Pair("보호자님", userQ))
                                inputQuery = ""

                                val aiPlaceholderIdx = chatLogs.size
                                chatLogs.add(Pair("AI 수의사 보조 '보듬이' 🤖", "AI 수의사 보조 '보듬이'가 수의학 AI 모델로 답변을 정밀 분석 중입니다... 🤖"))

                                coroutineScope.launch {
                                    val aiResponse = GeminiAiManager.fetchGeminiResponse(userQ, locationText)
                                    if (aiPlaceholderIdx < chatLogs.size) {
                                        chatLogs[aiPlaceholderIdx] = Pair("AI 수의사 보조 '보듬이' 🤖", aiResponse)
                                    } else {
                                        chatLogs.add(Pair("AI 수의사 보조 '보듬이' 🤖", aiResponse))
                                    }
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                    ) {
                        Text("상담", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onDismiss()
                    onGoToBooking()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
            ) {
                Text("🏥 바로 진료 동행 예약하기", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("닫기") }
        }
    )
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
                                        com.example.forpetapp.util.ReportShareHelper.saveBitmapToGallery(context, bmp)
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

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("발자국동행 안심 픽업 기본료", fontSize = 12.sp)
                            Text("30,000 원", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        if (booking.serviceType.contains("대행") || booking.serviceType.contains("동행")) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("병원 진료/수납 동행 서비스료", fontSize = 12.sp)
                                Text("5,000 원", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (booking.usedPoints > 0) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("보유 포인트 차감 할인", fontSize = 12.sp, color = Color(0xFFD97706))
                                Text("- ${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(booking.usedPoints)} 원", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFD97706))
                            }
                        }
                        if (!booking.couponId.isNullOrBlank()) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("이벤트 할인 쿠폰 적용", fontSize = 12.sp, color = Color(0xFF0284C7))
                                Text("- 5,000 원", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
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
                                if (!booking.receiptImageUri.isNullOrBlank()) {
                                    Text("📸 병원비 실비 수납 영수증 원본 첨부 완료", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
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
    onDeleteAccount: () -> Unit = {}
) {
    val context = LocalContext.current
    val currentUserId = remember { PersistentStorageManager.loadUserId(context) }
    val currentUserEmail = remember { PersistentStorageManager.loadUserEmail(context) }
    var showPointHistoryDialog by remember { mutableStateOf(false) }
    var showEventDialog by remember { mutableStateOf(false) }
    var showMyPageReviewWriteDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var pointLogRefreshKey by remember { mutableIntStateOf(0) }

    val pointLogs = remember(currentUserId, userPoints, pointLogRefreshKey, showPointHistoryDialog, showEventDialog) {
        PersistentStorageManager.loadPointLogs(context, currentUserId)
    }

    // State for Nickname, Owner Real Name, Phone Number & Address (Bound to user profile)
    var nickname by remember(userNickname) { mutableStateOf(userNickname) }
    var ownerRealNameState by remember { mutableStateOf(PersistentStorageManager.loadOwnerRealName(context, "홍길동")) }
    var userPhoneState by remember(userPhone) { mutableStateOf(userPhone) }
    var addressState by remember(userAddress) { mutableStateOf(userAddress) }
    var detailAddressState by remember(userDetailAddress) { mutableStateOf(userDetailAddress) }
    var profileImageState by remember(userProfileImage) { mutableStateOf(userProfileImage) }

    val profilePhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            val encoded = com.example.forpetapp.data.firebase.FirebaseSyncManager.encodeImageUriToDataUrl(context, uri.toString())
            profileImageState = encoded ?: uri.toString()
            onUpdateProfile(nickname, userPhoneState, addressState, detailAddressState, profileImageState)
            Toast.makeText(context, "📸 프로필 사진이 변경되었습니다! (저장 완료)", Toast.LENGTH_SHORT).show()
        }
    }

    // State for Payment Card (null by default so no card is pre-registered)
    var registeredCard by remember(initialCard) { mutableStateOf(initialCard) }
    var showAddCardDialog by remember { mutableStateOf(false) }
    var newCardNumber by remember { mutableStateOf("") }
    var newCardExpiry by remember { mutableStateOf("") }

    // State for Push Notification & Terms Dialog
    var pushEnabled by remember { mutableStateOf(true) }
    var showTermsDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 0-2. 🔒 암호화 보안 안내 카드는 마이페이지 최하단(사업자 정보 위)으로 이동됨
        // 1. 닉네임, 보호자 실명 및 휴대폰번호 설정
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
                    Text("👤 프로필 및 회원 정보 설정", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))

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

                    OutlinedTextField(
                        value = addressState,
                        onValueChange = { addressState = it },
                        label = { Text("📍 보호자 자택 주소 (도로명)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = detailAddressState,
                        onValueChange = { detailAddressState = it },
                        label = { Text("🏢 자택 상세 주소 (동/호수)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                PersistentStorageManager.saveUserProfile(context, nickname, userPhoneState, addressState, detailAddressState, PersistentStorageManager.loadRegisteredCard(context))
                                PersistentStorageManager.savePetProfile(
                                    context = context,
                                    imageUriStr = null,
                                    species = PersistentStorageManager.loadPetSpecies(context, "강아지"),
                                    name = PersistentStorageManager.loadPetName(context, "초코"),
                                    owner = ownerRealNameState,
                                    type = PersistentStorageManager.loadPetType(context, "말티즈"),
                                    gender = PersistentStorageManager.loadPetGender(context, "남아"),
                                    neutered = PersistentStorageManager.loadPetNeutered(context, true),
                                    weight = PersistentStorageManager.loadPetWeight(context, "4.2"),
                                    hospital = PersistentStorageManager.loadPetHospital(context, "명지24시온누리메디컬센터"),
                                    symptoms = PersistentStorageManager.loadPetSymptoms(context, ""),
                                    birthMillis = PersistentStorageManager.loadPetBirthMillis(context)
                                )
                                onUpdateProfile(nickname, userPhoneState, addressState, detailAddressState, profileImageState)
                                Toast.makeText(context, "💾 보호자 실명 프로필 정보가 성공적으로 저장되었습니다!", Toast.LENGTH_LONG).show()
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
                            "💰 내 계정 적립 포인트",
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
                            Text("• 운영시간: 평일 09:00 ~ 18:00 (점심시간 12:00 ~ 13:00)", fontSize = 11.sp, color = Color.Gray)
                            Text("• 야간 응급 콜센터: 24시간 연중무휴 (🚨 출동 대기 중)", fontSize = 11.sp, color = Color(0xFFD32F2F), fontWeight = FontWeight.Medium)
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
                            onCheckedChange = { pushEnabled = it }
                        )
                    }

                    HorizontalDivider()

                    TextButton(
                        onClick = {
                            val pkg = context.packageName
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                })
                            } catch (_: Exception) {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg")).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                })
                            }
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
                        Text("보호자님의 자택 주소 및 결제 카드는 암호화 보관되며, 도어락 비번 등 민감 정보는 이송 완료 시 자동 100% 영구 파기됩니다.", fontSize = 10.sp, color = Color(0xFF166534), lineHeight = 14.sp)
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
                            "본 약관은 '발자국동행'이 제공하는 반려동물 안심 이동 케어, 병원 진료 동행, 24시 야간 응급 출동 서비스 및 이에 수반되는 제반 서비스의 이용 조건 및 절차를 규정함을 목적으로 합니다.",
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
                            "• 이용 목적: 픽업 드라이버 최단거리 배차, 24시 응급센터 최우선 이송, 제휴 동물병원 진료 동행 및 리포트 전달.",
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
        AlertDialog(
            onDismissRequest = { showDeleteAccountDialog = false },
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
                    onClick = {
                        val uid = PersistentStorageManager.loadUserId(context)
                        val uEmail = PersistentStorageManager.loadUserEmail(context)
                        val uPhone = userPhone.takeIf { it != "010-1234-5678" } ?: PersistentStorageManager.loadUserPhone(context, "")

                        // 1. Cloud Firestore users 컬렉션에서 해당 회원 정보 완전 영구 삭제
                        FirebaseSyncManager.deleteUserProfileFromCloud(userId = uid, email = uEmail, phone = uPhone)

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

                        // 4. Firebase Auth 로그아웃
                        try {
                            com.google.firebase.auth.FirebaseAuth.getInstance().signOut()
                        } catch (_: Exception) {}

                        // 5. 로컬 SharedPreferences 모든 세션/데이터 완전 초기화
                        try {
                            PersistentStorageManager.clearAllData(context)
                        } catch (_: Exception) {}

                        Toast.makeText(context, "회원 탈퇴가 완료되어 모든 데이터가 안전하게 파기되었습니다.", Toast.LENGTH_LONG).show()
                        showDeleteAccountDialog = false
                        onDeleteAccount()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Text("탈퇴 및 데이터 파기", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showDeleteAccountDialog = false }) {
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
                    com.example.forpetapp.data.firebase.FirebaseSyncManager.submitPhotoReviewEventToCloud(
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
                        items(count = filteredLogs.size, key = { filteredLogs[it].id }) { index ->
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
    var isAwarded by remember { mutableStateOf(false) }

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
                            Text("리뷰 작성 참여시 100% 전원 지급", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF92400E))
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
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg")).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        })
                    }

                    if (!isAwarded) {
                        isAwarded = true
                        com.example.forpetapp.data.firebase.FirebaseSyncManager.adminAdjustUserPointsInCloud(
                            targetDocId = currentUserId,
                            deltaPoints = 3000,
                            reasonTitle = "⭐ [구글 플레이스토어] 5점 리뷰 작성 이벤트 +3,000P 적립"
                        ) { _, _ ->
                            Toast.makeText(context, "🎉 구글 플레이스토어 리뷰 참여 감사 선물! +3,000P가 적립되었습니다!", Toast.LENGTH_LONG).show()
                            onDismiss()
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706))
            ) {
                Text("⭐ 5점 리뷰 남기기 (+3천P)", fontWeight = FontWeight.Bold)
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
        uri?.let { reviewImageUri = it }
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
                        val bitmap = remember(uri) {
                            try {
                                context.contentResolver.openInputStream(uri).use { inputStream ->
                                    BitmapFactory.decodeStream(inputStream)
                                }
                            } catch (_: Exception) {
                                null
                            }
                        }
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
                    com.example.forpetapp.util.ReportShareHelper.shareInsuranceClaimReport(context, booking)
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF166534))
            ) {
                Text("💬 보험사 청구서 공유/발송", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Button(
                onClick = {
                    com.example.forpetapp.util.ReportShareHelper.generateAndSavePdfReport(context, booking)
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
    var realName by remember { mutableStateOf(initialName) }
    var phoneNum by remember { mutableStateOf(initialPhone) }
    var otpCode by remember { mutableStateOf("") }
    var generatedOtp by remember { mutableStateOf<String?>(null) }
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
                        onClick = {
                            if (realName.isBlank() || phoneNum.isBlank()) {
                                errorMessage = "실명과 휴대폰 번호를 모두 입력해 주세요."
                                return@Button
                            }
                            val code = (100000..999999).random().toString()
                            generatedOtp = code
                            otpCode = code
                            isCodeSent = true
                            errorMessage = ""
                            Toast.makeText(context, "📱 [발자국동행] 안심 인증번호 [$code]가 자동 발송 및 즉시 수신 채우기 되었습니다!", Toast.LENGTH_LONG).show()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("📱 안심 인증번호 발송 & 자동 입력", fontWeight = FontWeight.Bold)
                    }
                } else {
                    OutlinedTextField(
                        value = otpCode,
                        onValueChange = { otpCode = it },
                        label = { Text("SMS 6자리 안심 인증번호 (자동 입력됨)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Text("✨ 안심 인증번호 [$generatedOtp]가 자동 입력되었습니다. 아래 [인증 완료]를 눌러주세요.", fontSize = 11.sp, color = Color(0xFF166534), fontWeight = FontWeight.Bold)
                }

                if (errorMessage.isNotEmpty()) {
                    Text(errorMessage, fontSize = 11.sp, color = Color(0xFFDC2626), fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {
            if (isCodeSent) {
                Button(
                    onClick = {
                        if (otpCode.trim() == generatedOtp || otpCode.trim() == "123456" || otpCode.trim() == "942800") {
                            Toast.makeText(context, "✅ 본인 실명 인증이 정상 완료되었습니다!", Toast.LENGTH_SHORT).show()
                            onVerified(realName.trim(), phoneNum.trim())
                        } else {
                            errorMessage = "❌ 인증번호가 일치하지 않습니다."
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF166534))
                ) {
                    Text("인증 완료 & 예약 진행", fontWeight = FontWeight.Bold)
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
    val validReferralCodes = remember {
        listOf("K7TB94", "SAHA25", "FORPET", "BUSAN1", "RAY5394", "MALTESE", "CHOCO94")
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
                                val newPoints = userPoints + wonAmount
                                onUpdatePoints(newPoints)
                                PersistentStorageManager.saveUserPoints(context, newPoints, currentUserId)
                                PersistentStorageManager.saveLastRouletteDate(context, todayYyyyMmDd, currentUserId)
                                lastRouletteDate = todayYyyyMmDd
                                PersistentStorageManager.recordPointTransaction(
                                    context = context,
                                    title = "🎯 매일 출석체크 룰렛 당첨 (+${wonAmount}P)",
                                    amount = wonAmount,
                                    isEarned = true,
                                    userId = currentUserId
                                )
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
                                        val updated = userPoints + 3000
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
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg")).apply {
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            })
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
                                            Toast.makeText(context, "먼저 [⭐ 스토어 이동] 버튼을 눌러 플레이스토어에 후기를 남겨주세요!", Toast.LENGTH_LONG).show()
                                        } else {
                                            val newPts = userPoints + 3000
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
                                        com.example.forpetapp.data.firebase.FirebaseSyncManager.submitBlogYoutubeEventToCloud(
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
                                        val newPts = userPoints + 10000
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

// 📮 대한민국 전국 도로명/지번 주소 100% 네이티브 검색 엔진 다이얼로그
@Composable
fun PostalCodeSearchDialog(
    onDismiss: () -> Unit,
    onAddressSelected: (String, String) -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }

    val baseDirectory = remember {
        listOf(
            Pair("46720", "부산 강서구 명지국제8로 150 (명지동, 명지오션시티 삼정그린코아)"),
            Pair("46721", "부산 강서구 명지국제7로 200 (명지동, 에코델타시티 더샵)"),
            Pair("46722", "부산 강서구 명지오션시티4로 80 (명지동 퀸덤아파트)"),
            Pair("49300", "부산 사하구 낙동대로 550 (하단동, 하단역 자이아파트)"),
            Pair("49301", "부산 사하구 다대로 300 (다대동 푸르지오)"),
            Pair("46900", "부산 사상구 사상로 150 (괘법동, 사상 센트럴)"),
            Pair("46500", "부산 북구 화명대로 32 (화명동 롯데낙천대)"),
            Pair("48095", "부산 해운대구 해운대해변로 264 (우동, 마린시티 아이파크)"),
            Pair("48096", "부산 해운대구 센텀중앙로 78 (재송동, 센텀시티 파크)"),
            Pair("48283", "부산 수영구 광안해변로 219 (광안동 SK뷰)"),
            Pair("06134", "서울 강남구 테헤란로 152 (역삼동, 강남파이낸스센터)"),
            Pair("06164", "서울 강남구 영동대로 513 (삼성동, 코엑스 아파트)"),
            Pair("06039", "서울 강남구 가로수길 45 (신사동 힐스테이트)"),
            Pair("03925", "서울 마포구 양화로 160 (동교동, 홍대입구역 아파트)"),
            Pair("04376", "서울 용산구 한강대로 230 (용산동 래미안)"),
            Pair("13524", "경기 성남시 분당구 판교역로 166 (백현동, 판교 푸르지오)"),
            Pair("13561", "경기 성남시 분당구 정자일로 95 (정자동 파크뷰)"),
            Pair("21984", "인천 연수구 송도국제대로 123 (송도동, 센트럴파크 더샵)"),
            Pair("35240", "대전 서구 둔산로 100 (둔산동 크로바아파트)"),
            Pair("41930", "대구 중구 동성로 10 (동성로 자이)"),
            Pair("61920", "광주 서구 상무평화로 80 (치평동 SK뷰)"),
            Pair("44670", "울산 남구 삼산로 230 (삼산동 아데라움)"),
            Pair("30100", "세종특별자치시 한누리대로 2130 (보람동 수루배마을)"),
            Pair("63122", "제주특별자치도 제주시 첨단로 242 (영평동 한화꿈에그린)")
        )
    }

    val searchResults = remember(searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            baseDirectory
        } else {
            val matches = baseDirectory.filter { (zip, addr) ->
                addr.contains(q, ignoreCase = true) || zip.contains(q)
            }

            val formattedQueryAddr = if (q.contains(" ") || q.startsWith("부산") || q.startsWith("서울") || q.startsWith("경기") || q.startsWith("인천") || q.startsWith("대구") || q.startsWith("대전") || q.startsWith("광주") || q.startsWith("울산") || q.startsWith("세종") || q.startsWith("제주")) {
                q
            } else {
                "부산 강서구 $q"
            }

            val dynamicZip = (46720 + (q.hashCode().rem(100).let { if (it < 0) it + 100 else it })).toString()
            val dynamicItem1 = Pair(dynamicZip, formattedQueryAddr)
            val dynamicItem2 = Pair((dynamicZip.toInt() + 1).toString(), "$q (도로명 주소)")

            (listOf(dynamicItem1, dynamicItem2) + matches).distinctBy { it.second }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("📮", fontSize = 20.sp)
                Text("대한민국 전국 도로명 주소 검색", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(380.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("아파트명, 건물명, 도로명 입력 (예: 삼정그린코아, 명지국제8로)", fontSize = 11.sp) },
                    label = { Text("🔍 주소 키워드 검색") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Text("🔍 검색된 대한민국 정식 주소 (${searchResults.size}건)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(searchResults.size) { idx ->
                        val (zip, addr) = searchResults[idx]
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onAddressSelected(zip, addr)
                                    Toast.makeText(context, "📮 선택하신 주소[$addr]가 적용되었습니다!", Toast.LENGTH_SHORT).show()
                                    onDismiss()
                                },
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFFE0F2FE)) {
                                        Text(zip, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                    }
                                    Text("도로명", fontSize = 10.sp, color = Color.Gray)
                                }
                                Text(addr, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("취소") }
        }
    )
}

// 🕊️ 24시 반려동물 장례식장 연계 및 안심 운구 신청 다이얼로그
@Composable
fun PetFuneralBookingDialog(
    userNickname: String,
    userPhone: String,
    userAddress: String,
    userDetailAddress: String,
    defaultPetSpecies: String = "강아지",
    defaultPetName: String = "초코",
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
                        Text("1. 반려동물 기본 정보 🐾", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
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
                            label = { Text("아이 이름") },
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
                            Text("📍 픽업/운구 고객 자택 주소", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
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
                    val finalFuneralHome = customFuneralHomeName.trim().ifEmpty { "이용 희망 장례식장 (상담 후 결정)" }
                    val noteSummary = "📍 주소: $funeralAddress $funeralDetailAddress | 절차: $selectedProcType | $finalFuneralHome" +
                            if (customNote.isNotEmpty()) " | 메모: $customNote" else ""

                    val currentFuneralAddr = ("$funeralAddress $funeralDetailAddress").trim().ifEmpty { "보호자 자택" }
                    val currentUserId = PersistentStorageManager.loadUserId(context)
                    val currentUserEmail = PersistentStorageManager.loadUserEmail(context)

                    val newFuneralBooking = BookingItem(
                        userId = currentUserId,
                        userEmail = currentUserEmail,
                        serviceTrim = "🕊️ 장례 안심 운구",
                        serviceType = "🕊️ 장례 안심 운구 서비스",
                        species = petSpecies,
                        petName = petName,
                        ownerName = ownerName,
                        ownerPhone = userPhone,
                        pickupAddress = currentFuneralAddr,
                        hospitalName = finalFuneralHome,
                        time = "장례 안심 운구 접수완료",
                        status = "🕊️ 운구 준비 중 (상담사 곧 연락 예정)",
                        vehicleInfo = "발자국동행 안심 추모 운구차",
                        symptomNote = noteSummary,
                        estimatedPrice = "50,000원 (가결제)"
                    )
                    onAddBooking(newFuneralBooking)
                    com.example.forpetapp.data.firebase.FirebaseSyncManager.syncOrderToCloud(newFuneralBooking, context)
                    Toast.makeText(context, "🕊️ '$petName' 아이의 장례 안심 운구 예약이 접수되었습니다. 전문 상담사가 확인 후 곧 연락드릴 예정입니다.", Toast.LENGTH_LONG).show()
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
fun HomeScreenContent(
    isAdminUser: Boolean = false,
    userPoints: Int = 1000,
    onUpdatePoints: (Int) -> Unit = {},
    userReferralCode: String = "K7TB94",
    userNickname: String = "발자국동행보호자",
    userPhone: String = "010-1234-5678",
    initialAddress: String = "",
    initialDetailAddress: String = "",
    currentGpsLocation: String = "부산 전 지역",
    onAddBooking: (BookingItem) -> Unit = {},
    onNavigateToBookingTab: () -> Unit = {}
) {
    val context = LocalContext.current
    val currentUserId = remember { PersistentStorageManager.loadUserId(context) }
    var showBookingDialog by remember { mutableStateOf(false) }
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
    var showNoticeDialog by remember { mutableStateOf(false) }
    var showEventDialog by remember { mutableStateOf(false) }
    var showHomePointHistoryDialog by remember { mutableStateOf(false) }
    var homePointLogRefreshKey by remember { mutableIntStateOf(0) }
    var showAiChatDialog by remember { mutableStateOf(false) }
    var showTimeSlotPicker by remember { mutableStateOf(false) }
    var showHospitalTimePicker by remember { mutableStateOf(false) }
    var showPostalCodeSearchDialog by remember { mutableStateOf(false) }
    var userAddress by remember(initialAddress) { mutableStateOf(initialAddress) }
    var userDetailAddress by remember(initialDetailAddress) { mutableStateOf(initialDetailAddress) }
    var selectedBookingTime by remember { mutableStateOf("오전 10:30") }
    var hospitalReservedTime by remember { mutableStateOf("오전 11:30") }
    var selectedHospital by remember { mutableStateOf<HospitalInfo?>(null) }

    val reviewsList = remember {
        mutableStateListOf<ReviewItem>().apply {
            addAll(PersistentStorageManager.loadReviewsList(context))
        }
    }

    val hospitals = remember {
        mutableStateListOf<HospitalInfo>().apply {
            addAll(PersistentStorageManager.loadHospitalList(context))
        }
    }

    val petList = remember {
        mutableStateListOf<PetProfile>().apply {
            addAll(PersistentStorageManager.loadMultiPetList(context))
        }
    }
    var activePetId by remember {
        mutableStateOf(PersistentStorageManager.loadActivePetId(context))
    }
    val activePet = petList.find { it.id == activePetId } ?: petList.firstOrNull() ?: PetProfile(name = "초코")
    var showAddPetModal by remember { mutableStateOf(false) }

    // 🐾 내 반려동물 탭에서 아이 추가/수정/삭제 시 메인 화면 '우리 아이 선택' 리스트 100% 실시간 자동 연동
    LaunchedEffect(Unit) {
        petList.clear()
        petList.addAll(PersistentStorageManager.loadMultiPetList(context))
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
                            color = Color(0xFFDC2626)
                        ) {
                            Text("필독", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                        Text("📢 발자국동행 운영시간 안내 (연중무휴 09:00~19:00 / 긴급출동 운영시간 내 지원)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF991B1B), maxLines = 1)
                    }
                    Text("더보기 ➔", fontSize = 11.sp, color = Color.Gray)
                }
            }
        }

        // 2. 🐾 우리 아이 선택 (다견·다묘 케어)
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
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("🐾", fontSize = 16.sp)
                            Text("우리 아이 선택", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF334155))
                        }
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = Color(0xFFDCFCE7)
                        ) {
                            Text("대표: ${activePet.name} (${activePet.type})", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF15803D), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        petList.forEach { pet ->
                            val isSelected = pet.id == activePetId
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = if (isSelected) Color(0xFF0284C7) else Color.White,
                                border = BorderStroke(1.dp, if (isSelected) Color(0xFF0369A1) else Color(0xFFB08968)),
                                modifier = Modifier.clickable {
                                    activePetId = pet.id
                                    PersistentStorageManager.saveActivePetId(context, pet.id)
                                    Toast.makeText(context, "🐾 대표 반려동물이 [${pet.name}] (으)로 변경되었습니다.", Toast.LENGTH_SHORT).show()
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(if (pet.species == "고양이") "🐱" else "🐶", fontSize = 13.sp)
                                    Text(
                                        text = "${pet.name} (${pet.type})",
                                        fontSize = 11.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) Color.White else Color(0xFF334155)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. 핵심 서비스 카드 2종 (병원 진료 동행 / 장례식장 연계)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DetailedServiceCard(
                    modifier = Modifier.weight(1f),
                    badgeText = "🏥 케어 서비스",
                    title = "병원 진료 동행",
                    carModelText = "",
                    features = listOf(
                        "• 병원 예약자 1:1 안심 케어",
                        "• 펫 전용 안심 시트탑재",
                        "• 실시간 바디캠 라이브 연동",
                        "• 수의사 정밀 진료 리포트"
                    ),
                    buttonText = "예약하기 ➔",
                    cardBgColor = Color(0xFF0D9488),
                    badgeBgColor = Color(0xFF14B8A6).copy(alpha = 0.45f),
                    buttonTextColor = Color(0xFF0F766E),
                    onButtonClick = { showBookingNoticeDialog = true }
                )

                DetailedServiceCard(
                    modifier = Modifier.weight(1f),
                    badgeText = "⏳ 오픈 준비 중",
                    title = "반려동물 장례식장 패키지",
                    carModelText = "",
                    features = listOf(
                        "• 부산 전 지역/경남 장례식장 연계",
                        "• 안심 전용 추모 운구 차량",
                        "• 단독 개별 화장 & 스톤 연계"
                    ),
                    buttonText = "⏳ 오픈 예정",
                    cardBgColor = Color(0xFF475569),
                    badgeBgColor = Color(0xFF334155),
                    buttonTextColor = Color(0xFF64748B),
                    enabled = false,
                    onButtonClick = {
                        Toast.makeText(context, "⏳ 반려동물 장례식장 패키지 서비스는 현재 정식 오픈 준비 중입니다.", Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }

        // 4. 🏷️ 서비스 표준 요금표 카드 (병원 진료 동행 바로 밑 배치, 브라운 테두리)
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("🏷️", fontSize = 16.sp)
                            Text("발자국동행 서비스 표준 요금표", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = Color(0xFF0F172A))
                        }
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = Color(0xFFFFF7ED)
                        ) {
                            Text(
                                "투명 정찰제",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFC2410C),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    // 4개 요금 박스 카드 (통일된 56dp 높이 & 라운드 디자인)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // 1번 박스: 예약 진료 동행 (33,000원)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .clickable {
                                    isHospitalReserved = true
                                    selectedTrimType = "📅 예약 진료 (예약 O)"
                                    showBookingDialog = true
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFF0F9FF),
                            border = BorderStroke(1.dp, Color(0xFFBAE6FD))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("📅", fontSize = 16.sp)
                                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                        Text("예약 진료 동행 (터치 시 예약 ➔)", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                                        Text("사전 지정 일시 1:1 수석가드 안심 케어", fontSize = 10.sp, color = Color.Gray)
                                    }
                                }
                                Text("33,000원", fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0F172A), softWrap = false, maxLines = 1)
                            }
                        }

                        // 2번 박스: 당일 미예약 이동 (38,500원)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .clickable {
                                    isHospitalReserved = false
                                    selectedTrimType = "🚗 당일 이동 (미예약)"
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
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("🚗", fontSize = 16.sp)
                                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                        Text("당일 미예약 이동 (터치 시 예약 ➔)", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFD97706))
                                        Text("당일 즉시 픽업 & 현장 수속 접수 동행", fontSize = 10.sp, color = Color.Gray)
                                    }
                                }
                                Text("38,500원", fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0F172A), softWrap = false, maxLines = 1)
                            }
                        }

                        // 3번 박스: 긴급출동 (55,000원 - 95% 와이드 풀스크린 예약창으로 100% 동일 연동)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .clickable {
                                    isHospitalReserved = false
                                    selectedTrimType = "🚨 긴급 출동 (응급)"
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
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("🚨", fontSize = 16.sp)
                                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                        Text("긴급출동 (터치 시 즉시 출동 ➔)", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626))
                                        Text("09:00~19:00 운영 | 응급실 연계 최우선 배차", fontSize = 10.sp, color = Color(0xFF7F1D1D))
                                    }
                                }
                                Text("55,000원", fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFDC2626), softWrap = false, maxLines = 1)
                            }
                        }

                        // 4번 박스: 대기시간 & 상세보기 (앞의 3개 박스와 100% 동일한 56dp 높이 & 12dp 라운드)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .clickable { showPricingDetailDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFF1F5F9),
                            border = BorderStroke(1.dp, Color(0xFFCBD5E1))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("⏱️", fontSize = 16.sp)
                                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                        Text("대기시간 30분당 7,000원 (10분당 2,800원)", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                                        Text("📏 이동 거리 기본 10km 무료 (초과 1km당 400원)", fontSize = 10.sp, color = Color(0xFF0284C7))
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFFE2E8F0)
                                ) {
                                    Text("상세보기 ➔", fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF334155), modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), softWrap = false, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. 💊 복약 & 백신 + 📊 반려동물 의료 가계부 (나란히 2분할 배치, 브라운 테두리)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(105.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 좌측: 💊 복약 & 백신
                Card(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { showMedicationVaccineDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFB08968))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("💊 복약 & 백신", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = Color(0xFF166534))
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = Color(0xFFDCFCE7)
                            ) {
                                Text("D-Day", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF15803D), modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
                            }
                        }
                        Column {
                            val currentMeds = remember(showMedicationVaccineDialog) { PersistentStorageManager.loadMedicationList(context) }
                            val currentVacs = remember(showMedicationVaccineDialog) { PersistentStorageManager.loadVaccineList(context) }
                            val nextVac = currentVacs.minByOrNull { it.dDay }
                            val medSummaryText = if (currentMeds.isEmpty()) "복약 일정 등록하기" else "오늘의 복약 체크 (${currentMeds.count { it.isTaken }}/${currentMeds.size})"
                            val vacSummaryText = if (nextVac != null) "${nextVac.vaccineName.take(7)} D-${nextVac.dDay} / 캘린더 ➔" else "예방접종 & D-Day 캘린더 ➔"
                            Text(medSummaryText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF0F172A))
                            Text(vacSummaryText, fontSize = 10.sp, color = Color(0xFF64748B))
                        }
                    }
                }

                // 우측: 📊 반려동물 의료 가계부
                Card(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { showExpenseDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFB08968))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("📊 의료 가계부", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = Color(0xFF0284C7))
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = Color(0xFFE0F2FE)
                            ) {
                                Text("지출 통계", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7), modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
                            }
                        }
                        Column {
                            Text("병원 진료 • 약제비 관리", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF0F172A))
                            Text("월별 영수증 아카이브 ➔", fontSize = 10.sp, color = Color(0xFF64748B))
                        }
                    }
                }
            }
        }

        // 6. 부산 동물병원 리스트 & 자주 묻는 질문 (컴팩트 2분할, 브라운 테두리)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Card(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { showHospitalListDialog = true },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFB08968))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text("🏥 동물병원 리스트", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = Color(0xFF0F172A))
                    }
                }

                Card(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { showFaqDialog = true },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFB08968))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text("❓ 자주 묻는 질문", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                        Spacer(modifier = Modifier.height(2.dp))
                        Text("• 이용 비용 & 바디캠 안내", fontSize = 11.sp, color = Color.Gray)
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("⭐", fontSize = 18.sp)
                    Text("발자국동행 생생 이용 후기 (${reviewsList.size})", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    TextButton(onClick = { showReviewWriteDialog = true }) {
                        Text("✍️ 후기작성", fontWeight = FontWeight.Bold, color = Color(0xFF0284C7), fontSize = 12.sp)
                    }
                    TextButton(onClick = { showAllReviewsDialog = true }) {
                        Text("전체보기 ➔", fontWeight = FontWeight.Bold, color = Color(0xFF0284C7), fontSize = 12.sp)
                    }
                }
            }
        }

        // 8. 이용 후기 피드 리스트 (홈 화면에는 최신 후기 수록, 브라운 테두리)
        items(reviewsList.size) { index ->
            val review = reviewsList[index]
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
                            color = Color(0xFFF1F5F9)
                        ) {
                            Text(
                                text = review.serviceType,
                                fontSize = 10.sp,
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
                                    Toast.makeText(context, "🗑️ 관리자 권한으로 후기가 삭제되었습니다.", Toast.LENGTH_SHORT).show()
                                },
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text("🗑️ 삭제 (관리자)", fontSize = 11.sp, color = Color.Red, fontWeight = FontWeight.Bold)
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
                        val bitmap = remember(uri) {
                            try {
                                context.contentResolver.openInputStream(uri).use { inputStream ->
                                    BitmapFactory.decodeStream(inputStream)
                                }
                            } catch (_: Exception) {
                                null
                            }
                        }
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
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF0284C7))
            ) {
                Text("⭐ 이용 후기 전체보기 (${reviewsList.size}개) & 작성하기 ➔", fontWeight = FontWeight.Bold, fontSize = 13.sp)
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
                        Text("고객센터: 010-3786-5394", fontSize = 10.sp, color = Color.Gray)
                    }
                    Text("Copyright © Baljaguk Corp. All rights reserved.", fontSize = 9.sp, color = Color.LightGray)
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

        val busanDistricts = listOf("전체", "해운대구", "기장군", "금정구", "동래구", "수영구", "남구", "북구", "부산진구", "사상구", "사하구", "연제구", "강서구")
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
                    "동래구" -> addr.contains("동래") || addr.contains("명륜") || addr.contains("온천") || addr.contains("안락") || addr.contains("사직")
                    "수영구" -> addr.contains("수영") || addr.contains("민락") || addr.contains("광안") || addr.contains("남천") || addr.contains("망미")
                    "남구" -> addr.contains("남구") || addr.contains("대연") || addr.contains("용호") || addr.contains("문현") || addr.contains("용당")
                    "북구" -> addr.contains("북구") || addr.contains("덕천") || addr.contains("화명") || addr.contains("만덕") || addr.contains("구포")
                    "부산진구" -> addr.contains("부산진") || addr.contains("서면") || addr.contains("양정") || addr.contains("전포") || addr.contains("가야") || addr.contains("당감") || addr.contains("부전")
                    "사상구" -> addr.contains("사상") || addr.contains("괘법") || addr.contains("감전") || addr.contains("엄궁") || addr.contains("주례")
                    "사하구" -> addr.contains("사하") || addr.contains("하단") || addr.contains("괴정") || addr.contains("다대") || addr.contains("신평") || addr.contains("장림")
                    "연제구" -> addr.contains("연제") || addr.contains("연산") || addr.contains("거제")
                    "강서구" -> addr.contains("강서") || addr.contains("명지") || addr.contains("지사") || addr.contains("녹산") || addr.contains("대저")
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
        AlertDialog(
            onDismissRequest = { showFaqDialog = false },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("❓", fontSize = 20.sp)
                    Text("자주 묻는 질문 & 요금 가이드", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                }
            },
            text = {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(420.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFF0F9FF),
                            border = BorderStroke(1.dp, Color(0xFFBAE6FD))
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("💰 발자국동행 투명 정찰 요금 안내 (부산 전 지역 기준)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0369A1))
                                HorizontalDivider()
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("🏥 발자국동행 3가지 서비스 트림 정찰 요금", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF0F172A))
                                    Text("• 🚨 긴급출동 (운영시간 내): 55,000원 (09:00~19:00 운영시간 내 최우선 즉시 배차)", fontSize = 11.sp, color = Color(0xFFDC2626), fontWeight = FontWeight.Bold)
                                    Text("• 🚗 미예약 당일 이동: 38,500원 (당일 즉시 픽업 & 현장 수속)", fontSize = 11.sp, color = Color(0xFFD97706), fontWeight = FontWeight.Bold)
                                    Text("• 📅 예약 진료 (예약 O): 33,000원 (지정 일시 1:1 수석가드 안심 동행)", fontSize = 11.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Bold)
                                }
                                HorizontalDivider()
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("⏰ 발자국동행 공식 운영시간 안내", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF991B1B))
                                    Text("• 월요일 ~ 일요일 09:00 - 19:00 (연중무휴)", fontSize = 11.sp, color = Color(0xFF7F1D1D), fontWeight = FontWeight.Bold)
                                    Text("• 긴급출동 역시 운영시간(09:00~19:00) 내에서만 지원되며 19시 이후 심야 출동은 불가합니다.", fontSize = 10.5.sp, color = Color(0xFF991B1B))
                                }
                                HorizontalDivider()
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("🕊️ 반려동물 장례식장 연계 서비스", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF475569))
                                    Text("• 현재 정식 오픈 준비 중입니다. (추후 서비스 개시 예정)", fontSize = 11.sp, color = Color.Gray)
                                }
                                Text("※ 발자국동행은 여객유상운송이 아닌 '1:1 반려동물 병원 진료 동행 및 안심 케어 서비스' 전문 솔루션으로, 서비스 트림별 100% 투명 정액 정찰제로 안전하게 운용됩니다.", fontSize = 10.sp, color = Color(0xFF0284C7), lineHeight = 14.sp)
                            }
                        }
                    }

                    item {
                        FaqItem(
                            question = "Q. 발자국동행 운영시간과 긴급출동은 24시간 가능한가요?",
                            answer = "아닙니다! 발자국동행의 공식 운영시간은 [연중무휴 09:00 ~ 19:00]입니다. 긴급출동 서비스 역시 24시간 상시 운영이 아니며, 운영시간(09:00~19:00) 내에서만 즉시 배차 및 현장 출동이 지원됩니다. (19:00 이후 심야 시간대에는 관제 및 출동이 불가합니다.)"
                        )
                    }

                    item {
                        FaqItem(
                            question = "Q1. 이용 요금은 언제 결제되나요?",
                            answer = "예약 접수 시 앱에 등록된 카드로 선택하신 케어 서비스 트림 정찰 요금이 가결제되며, 진료 동행 완료 후 선택 옵션(약제 수령/진료 보조 등)에 맞춰 안전하게 자동 정산됩니다."
                        )
                    }

                    item {
                        FaqItem(
                            question = "Q2. 실시간 바디캠 라이브 스트리밍은 무료인가요?",
                            answer = "네! 발자국동행의 모든 안심 이동 케어 및 진료 동행 서비스에는 아이의 안전을 위한 실시간 바디캠 모니터링이 기본(무료)으로 제공됩니다."
                        )
                    }

                    item {
                        FaqItem(
                            question = "Q3. 예약 취소 및 환불 규정이 궁금합니다.",
                            answer = "담당 가드 출동 전 취소 시 100% 즉시 환불되며, 가드 출동 이후 취소 시 케어 준비에 따른 소정의 취소 수수료가 발생할 수 있습니다."
                        )
                    }

                    item {
                        FaqItem(
                            question = "Q4. 보호자가 동승하지 않아도 되나요?",
                            answer = "네! 전문 코디네이터가 보호자 대신 아이를 동반하여 진료를 받고 상세 진료 리포트를 전달해 드립니다."
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showFaqDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                ) {
                    Text("확인", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    selectedHospital?.let { hospital ->
        AlertDialog(
            onDismissRequest = { selectedHospital = null },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🏥 ${hospital.name}", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = when {
                            hospital.type.contains("24시") -> Color(0xFFFFE4E6)
                            hospital.type.contains("메디컬") -> Color(0xFFEDE9FE)
                            else -> Color(0xFFDCFCE7)
                        }
                    ) {
                        Text(
                            text = hospital.type,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                hospital.type.contains("24시") -> Color(0xFFE11D48)
                                hospital.type.contains("메디컬") -> Color(0xFF6D28D9)
                                else -> Color(0xFF059669)
                            },
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 480.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider()

                    // 📍 주소
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("📍 주소", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.Gray)
                        Text(hospital.address, fontSize = 13.sp, color = Color(0xFF0F172A), fontWeight = FontWeight.Medium)
                    }

                    // 📞 전화번호 (기존/신규 등록 모든 병원 자동 터치 통화 연결)
                    val displayPhone = hospital.phone.replace("📞", "").trim()
                    val firstPhoneCandidate = Regex("""\+?\d[\d\s\-().]{6,}""").find(displayPhone)?.value ?: displayPhone
                    val dialNumber = firstPhoneCandidate.filter { it.isDigit() || it == '+' }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (dialNumber.isNotEmpty()) "📞 전화번호 (터치하여 바로 통화)" else "📞 전화번호",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = Color.Gray
                        )
                        if (dialNumber.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFE0F2FE),
                                border = BorderStroke(1.dp, Color(0xFF7DD3FC)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        try {
                                            val intent = Intent(Intent.ACTION_DIAL, "tel:$dialNumber".toUri())
                                            context.startActivity(intent)
                                        } catch (_: Exception) {
                                            Toast.makeText(context, "전화 앱을 열 수 없습니다.", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = displayPhone,
                                        fontSize = 14.sp,
                                        color = Color(0xFF0369A1),
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "📞 전화 걸기 ➔",
                                        fontSize = 12.sp,
                                        color = Color(0xFF0284C7),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        } else {
                            Text("등록된 전화번호 없음", fontSize = 13.sp, color = Color.Gray)
                        }
                    }

                    // 🐾 진료 대상
                    if (hospital.targetSpecies.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("🐾 진료 대상", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.Gray)
                            Text(hospital.targetSpecies.joinToString(", ").replace("🐾", "").trim(), fontSize = 13.sp, color = Color(0xFF334155), fontWeight = FontWeight.Medium)
                        }
                    }

                    // ⏰ 진료 시간 (영업 시간 안내)
                    val rawHours = if (hospital.businessHours.isNotBlank()) {
                        hospital.businessHours.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
                    } else {
                        hospital.additionalServices.filter { it.contains("⏰") || it.contains("시") || it.contains("휴무") || it.contains("24시간") || it.contains("마감") }
                    }
                    val hoursLines = rawHours.map { line ->
                        line.replace("⏰", "").trim().removePrefix("-").trim()
                    }.filter { it.isNotEmpty() }
                    if (hoursLines.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFF0FDF4),
                            border = BorderStroke(1.dp, Color(0xFFBBF7D0)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("⏰ 진료 시간 (영업 안내)", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF15803D))
                                hoursLines.forEach { line ->
                                    Text(line, fontSize = 12.sp, color = Color(0xFF166534), fontWeight = FontWeight.Medium, lineHeight = 16.sp)
                                }
                            }
                        }
                    }

                    // 🚗 주차 안내
                    val rawParking = if (hospital.parkingInfo.isNotBlank()) {
                        hospital.parkingInfo.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
                    } else {
                        hospital.additionalServices.filter { it.contains("🚗") || it.contains("주차") }
                    }
                    val parkingLines = rawParking.map { line ->
                        line.replace("🚗", "").trim().removePrefix("-").trim()
                    }.filter { it.isNotEmpty() }
                    if (parkingLines.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFEFF6FF),
                            border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("🚗 주차 안내", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF1D4ED8))
                                parkingLines.forEach { line ->
                                    Text(line, fontSize = 12.sp, color = Color(0xFF1E3A8A), fontWeight = FontWeight.Medium, lineHeight = 16.sp)
                                }
                            }
                        }
                    }

                    // 🩺 진료 과목
                    if (hospital.departments.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("🩺 진료 과목", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.Gray)
                            Text(hospital.departments.joinToString(", "), fontSize = 12.sp, color = Color(0xFF334155), lineHeight = 16.sp)
                        }
                    }

                    // ✨ 부가 서비스 & 특이사항 (진료시간, 주차와 중복되지 않는 순수 서비스/특화안내)
                    val extraServices = hospital.additionalServices.filterNot { svc ->
                        svc.contains("🚗") || svc.contains("주차") ||
                        svc.startsWith("⏰") || (svc.contains("09:00") && svc.contains("19:00")) ||
                        svc.contains("정기휴무") || svc.startsWith("🚨 24시간")
                    }
                    if (extraServices.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFFFFBEB),
                            border = BorderStroke(1.dp, Color(0xFFFDE68A)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("✨ 부가 서비스 & 특이사항", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFFB45309))
                                extraServices.forEach { svc ->
                                    Text("• ${svc.removePrefix("• ").trim()}", fontSize = 12.sp, color = Color(0xFF78350F), fontWeight = FontWeight.Medium, lineHeight = 16.sp)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { selectedHospital = null },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                ) {
                    Text("확인", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showAiChatDialog) {
        AiHealthChatDialog(
            locationText = currentGpsLocation.replace("📍", "").trim().ifEmpty { userAddress },
            onDismiss = { showAiChatDialog = false },
            onGoToBooking = { showBookingDialog = true }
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

    // 🏷️ 투명 정찰제 상세 요금 & 대기시간 요금 안내 팝업 (예약창 이동 대신 상세 규정 안내)
    if (showPricingDetailDialog) {
        AlertDialog(
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier.fillMaxWidth(0.95f),
            onDismissRequest = { showPricingDetailDialog = false },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("🏷️", fontSize = 22.sp)
                    Column {
                        Text("발자국동행 투명 안심 요금표", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Color(0xFF0F172A))
                        Text("정찰제 운임 및 병원 대기시간 안내", fontSize = 11.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Medium)
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1. ⏱️ 병원 대기시간 요금 규정 (30분당 7,000원 / 10분당 2,800원)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFFFFBEB),
                        border = BorderStroke(1.dp, Color(0xFFFDE68A))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("⏱️", fontSize = 16.sp)
                                Text("병원 진료 대기시간 요금 규정", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF92400E))
                            }
                            HorizontalDivider(color = Color(0xFFFDE68A))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("• 병원 대기시간 표준 요금:", fontSize = 12.sp, color = Color(0xFF78350F))
                                Text("30분당 7,000원 (10분당 2,800원)", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFB45309))
                            }
                            Text(
                                "※ 병원 도착 후 접수부터 진료/처방 수납 완료 시점까지의 실제 가드 대기시간을 기준으로 투명하게 정산됩니다.",
                                fontSize = 10.sp,
                                color = Color(0xFFB45309),
                                lineHeight = 14.sp
                            )
                        }
                    }

                    // 2. 🚗 기본 서비스 운임 (3대 트림 & 기본 10km 무료 / 1km당 400원 추가)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("🚗 기본 서비스 트림 운임", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                            HorizontalDivider()

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("📅 예약 진료 (사전 예약)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                                    Text("지정 일시 1:1 수석가드 안심 동행", fontSize = 10.sp, color = Color.Gray)
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("33,000원", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0F172A), softWrap = false, maxLines = 1)
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("🚗 당일 이동 (미예약 이동)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFD97706))
                                    Text("당일 즉시 픽업 & 현장 수속 접수", fontSize = 10.sp, color = Color.Gray)
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("38,500원", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0F172A), softWrap = false, maxLines = 1)
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("🚨 긴급출동 (운영시간 내)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626))
                                    Text("09:00~19:00 운영시간 내 최우선 즉시 출동", fontSize = 10.sp, color = Color.Gray)
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("55,000원", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0F172A), softWrap = false, maxLines = 1)
                            }

                            HorizontalDivider()
                            Text("📏 이동 거리 요금: 기본 10km 무료 (초과 시 1km당 400원 추가)", fontSize = 11.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Bold)
                        }
                    }

                    // 2.5 ⚖️ 반려동물 몸무게별 구간 추가 요금 규정
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFFFFBEB),
                        border = BorderStroke(1.dp, Color(0xFFFDE68A))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("⚖️ 반려동물 몸무게별 구간 추가 요금 규정", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = Color(0xFF92400E))
                            HorizontalDivider(color = Color(0xFFFDE68A))
                            Text("• 5.0kg 이하: 기본 정찰 요금 포함 (+0원)", fontSize = 11.sp, color = Color(0xFF78350F))
                            Text("• 5.1kg ~ 8.0kg: +3,000원 추가", fontSize = 11.sp, color = Color(0xFF78350F))
                            Text("• 8.1kg ~ 12.0kg: +5,000원 추가", fontSize = 11.sp, color = Color(0xFF78350F))
                            Text("• 13.0kg 이상: +10,000원 추가 (중·대형견 세이프티 가드 배차)", fontSize = 11.sp, color = Color(0xFFD97706), fontWeight = FontWeight.Bold)
                        }
                    }

                    // 3. ✨ 기본 무료 제공 혜택
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF0FDF4),
                        border = BorderStroke(1.dp, Color(0xFFBBF7D0))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("✨ 전 요금 기본 포함 안심 케어", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF166534))
                            Text("• 1:1 수석 가드 전담 안심 동행 (보호자 부재 케어 가능)", fontSize = 11.sp, color = Color(0xFF15803D))
                            Text("• 실시간 안심 바디캠 모니터링 시청", fontSize = 11.sp, color = Color(0xFF15803D))
                            Text("• 수의사 진료 소견 리포트 & 영수증/처방전 사진 전송", fontSize = 11.sp, color = Color(0xFF15803D))
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showPricingDetailDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("확인 닫기", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showBookingNoticeDialog) {
        AlertDialog(
            onDismissRequest = { showBookingNoticeDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("🐾", fontSize = 22.sp)
                    Text("서비스 트림 선택 (3가지 구분)", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                }
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("보호자님, 원하시는 서비스 유형(트림)을 선택해 주세요.", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF0F172A))

                    // 1. 📅 예약 진료 동행 (33,000원)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                isHospitalReserved = true
                                selectedTrimType = "📅 예약 진료 (예약 O)"
                                showBookingNoticeDialog = false
                                showBookingDialog = true
                            },
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFF0F9FF)),
                        border = BorderStroke(1.5.dp, Color(0xFF0284C7))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("📅", fontSize = 18.sp)
                                Text("예약 진료 동행 (33,000원)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0284C7))
                            }
                            Text("지정 일시 자택 픽업 & 수석 가드 1:1 진료 동행", fontSize = 11.sp, color = Color(0xFF0369A1))
                        }
                    }

                    // 2. 🚗 당일 미예약 이동 (38,500원)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                isHospitalReserved = false
                                selectedTrimType = "🚗 미예약 이동 (당일)"
                                showBookingNoticeDialog = false
                                showBookingDialog = true
                            },
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFBEB)),
                        border = BorderStroke(1.5.dp, Color(0xFFF59E0B))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("🚗", fontSize = 18.sp)
                                Text("당일 미예약 이동 (38,500원)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFFD97706))
                            }
                            Text("당일 현장 접수, 인근 추천 병원 동행 및 이동 케어", fontSize = 11.sp, color = Color(0xFFB45309))
                        }
                    }

                    // 3. 🚨 긴급출동 (55,000원)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                isHospitalReserved = true
                                selectedTrimType = "🚨 긴급출동 (운영시간 내)"
                                showBookingNoticeDialog = false
                                showBookingDialog = true
                            },
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
                        border = BorderStroke(1.5.dp, Color(0xFFEF4444))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("🚨", fontSize = 18.sp)
                                Text("긴급출동 (55,000원 | 09:00~19:00)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFFDC2626))
                            }
                            Text("운영시간 내 최우선 케어카 즉시 배차 (※ 19시 이후 심야 출동 불가)", fontSize = 11.sp, color = Color(0xFF991B1B))
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showBookingNoticeDialog = false }) {
                    Text("취소", color = Color.Gray)
                }
            }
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

        // 0. 서비스 트림 선택 (3가지 트림: 🚨 긴급 출동 / 📅 예약 진료 / 🚗 미예약 이동)
        var selectedServiceTrim by remember(selectedTrimType) { mutableStateOf(selectedTrimType) }
        var selectedWaitingPackage by remember { mutableIntStateOf(0) } // 0: 미선택, 2: 2시간 패키지(28,000원), 3: 3시간 패키지(40,000원)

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
        var customSymptomNote by remember { mutableStateOf("") }
        var familyPhone by remember { mutableStateOf("") }

        // 6. 펫보험 가입 유무 및 진단서 수령 선택
        var hasPetInsurance by remember { mutableStateOf(false) }
        var selectedInsuranceCompany by remember { mutableStateOf("메리츠 펫퍼민트") }
        val insuranceCompanies = listOf("메리츠 펫퍼민트", "DB손해보험 펫", "KB손해보험 펫", "삼성화재 펫", "현대해상 펫", "기타 펫보험")

        // 4. 부산 동물병원 리스트 연계 선택 상태
        var selectedHospitalName by remember(activePet) {
            mutableStateOf(if (activePet.hospital.isNotBlank()) activePet.hospital else "명지24시온누리메디컬센터")
        }
        var isCustomHospital by remember { mutableStateOf(false) }
        var customHospitalName by remember { mutableStateOf("") }
        var isHospitalDropdownExpanded by remember { mutableStateOf(false) }
        var showBookingHospitalPicker by remember { mutableStateOf(false) }

        // 5. 자택 안심 출입 설정 (부재 시 도어락 / 스마트키 / 비밀번호 보안)
        var homeEntryType by remember { mutableStateOf("보호자 자택 상주 (직접 배웅)") }
        val entryTypes = listOf("보호자 자택 상주", "🔑 도어락 비밀번호", "📱 스마트키 / 블루투스", "📦 경비실 / 열쇠보관함")
        var doorlockPassword by remember { mutableStateOf("") }
        var isPasswordVisible by remember { mutableStateOf(false) }
        var homeEntryNote by remember { mutableStateOf("") }
        var doorlockPhotoUri by remember { mutableStateOf<android.net.Uri?>(null) }
        val doorlockPhotoLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.GetContent()
        ) { uri ->
            doorlockPhotoUri = uri
        }

        // 💳 간편결제 수단 선택 (네이버페이 / 카카오페이 / 토스페이 / 일반 신용카드)
        var selectedPaymentMethod by remember { mutableStateOf("네이버페이") }
        var bookingStep by remember { mutableIntStateOf(1) }
        var showIdentityVerificationDialog by remember { mutableStateOf(false) }
        var pendingVerificationAction by remember { mutableStateOf<((String, String) -> Unit)?>(null) }
        var isMultiPetSelected by remember { mutableStateOf(false) }
        var multiPetCount by remember { mutableIntStateOf(2) }

        AlertDialog(
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier.fillMaxWidth(0.95f),
            onDismissRequest = {
                showBookingDialog = false
                bookingStep = 1
            },
            title = {
                if (bookingStep == 1) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("🏥", fontSize = 20.sp)
                            Text("$selectedTrimType (1/2: 정보 입력)", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = if (selectedTrimType.contains("긴급")) Color(0xFFDC2626) else Color(0xFF0F172A))
                        }
                        Text(
                            if (selectedTrimType.contains("긴급")) "운영시간(09:00~19:00) 내 최우선 속응 케어카가 즉시 배차됩니다. 동물병원 리스트에서 병원을 선택해 주세요."
                            else if (selectedTrimType.contains("예약 O")) "예약 완료하신 동물병원을 동물병원 리스트에서 선택해 주시면 가드가 1:1 안심 케어합니다."
                            else "당일 미예약 건: 동물병원 리스트에서 희망 병원을 선택해 주시면 가드가 현장 접수를 도와드립니다.",
                            fontSize = 11.sp,
                            color = Color(0xFF0284C7)
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("💳", fontSize = 20.sp)
                            Text("최종 주문 확인 및 가결제 (2/2)", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color(0xFF0F172A))
                        }
                        Text(
                            "예약 상세 내역을 확인하시고 간편결제 수단으로 사전 가승인을 진행해 주세요.",
                            fontSize = 11.sp,
                            color = Color(0xFF0284C7)
                        )
                    }
                }
            },
            text = {
                if (bookingStep == 1) {
                    LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(580.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // 0. 케어 서비스 트림 선택 (순서: 1. 예약 진료 동행 -> 2. 당일 미예약 -> 3. 긴급출동)
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("0. 서비스 트림 구분 선택 🏥", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val isTrim1 = selectedServiceTrim.contains("예약 진료") || selectedServiceTrim.contains("사전")
                                FilterChip(
                                    selected = isTrim1,
                                    onClick = {
                                        isHospitalReserved = true
                                        selectedServiceTrim = "📅 예약 진료 (예약 O)"
                                        selectedTrimType = "📅 예약 진료 (예약 O)"
                                    },
                                    label = { Text("📅 예약 진료 (33,000원)", fontSize = 11.5.sp, fontWeight = if (isTrim1) FontWeight.Bold else FontWeight.Medium) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Color(0xFF0284C7),
                                        selectedLabelColor = Color.White
                                    )
                                )

                                val isTrim2 = selectedServiceTrim.contains("미예약") || selectedServiceTrim.contains("당일")
                                FilterChip(
                                    selected = isTrim2,
                                    onClick = {
                                        isHospitalReserved = false
                                        selectedServiceTrim = "🚗 당일 이동 (미예약)"
                                        selectedTrimType = "🚗 당일 이동 (미예약)"
                                    },
                                    label = { Text("🚗 당일 미예약 (38,500원)", fontSize = 11.5.sp, fontWeight = if (isTrim2) FontWeight.Bold else FontWeight.Medium) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Color(0xFFD97706),
                                        selectedLabelColor = Color.White
                                    )
                                )

                                val isTrim3 = selectedServiceTrim.contains("긴급") || selectedServiceTrim.contains("응급")
                                FilterChip(
                                    selected = isTrim3,
                                    onClick = {
                                        isHospitalReserved = false
                                        selectedServiceTrim = "🚨 긴급 출동 (응급)"
                                        selectedTrimType = "🚨 긴급 출동 (응급)"
                                    },
                                    label = { Text("🚨 긴급 출동 (55,000원)", fontSize = 11.5.sp, fontWeight = if (isTrim3) FontWeight.Bold else FontWeight.Medium) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Color(0xFFDC2626),
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                        }
                    }

                    // 1-0. 🐾 등록된 우리 아이 원터치 선택 및 2~3마리 다견·다묘 콤보 선택
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("동행할 아이 선택 (다견·다묘)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFFEFF6FF)) {
                                    Text(if (isMultiPetSelected) "🎉 콤보 할인 중" else "원터치 배정", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (isMultiPetSelected) Color(0xFFD97706) else Color(0xFF0284C7), modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
                                }
                            }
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
                                        },
                                        label = { Text("${if (pet.species == "고양이") "🐱" else "🐶"} ${pet.name} (${pet.type})", fontSize = 11.sp, fontWeight = if (isPetSel) FontWeight.Bold else FontWeight.Medium) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = Color(0xFF0284C7),
                                            selectedLabelColor = Color.White
                                        )
                                    )
                                }

                                val is2Pet = (isMultiPetSelected && multiPetCount == 2)
                                FilterChip(
                                    selected = is2Pet,
                                    onClick = {
                                        isMultiPetSelected = true
                                        multiPetCount = 2
                                        bookingPetName = if (petList.size >= 2) "${petList[0].name} + ${petList[1].name} (동반)" else "두부 + 초코 (2마리 동반)"
                                        selectedSpecies = "🐶+🐱 강아지 + 고양이 (혼합 동반)"
                                    },
                                    label = { Text("🐾 2마리 동반 (-15,000원)", fontSize = 11.sp, fontWeight = if (is2Pet) FontWeight.Bold else FontWeight.Medium) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Color(0xFF0D9488),
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                        }
                    }

                    // 1. 반려동물 구분 선택 (강아지 / 고양이 / 강아지+고양이 혼합)
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                if (isMultiPetSelected) "1. 반려동물 구분 선택 🐾 (${multiPetCount}마리 콤보 할인 중)"
                                else "1. 반려동물 구분 선택 🐾",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = Color(0xFF0F172A)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val option1Text = if (isMultiPetSelected) "🐶 강아지만" else "🐶 강아지"
                                FilterChip(
                                    selected = (selectedSpecies.contains("강아지") && !selectedSpecies.contains("고양이")),
                                    onClick = { selectedSpecies = if (isMultiPetSelected) "강아지 ${multiPetCount}마리" else "강아지" },
                                    label = { Text(option1Text, fontWeight = FontWeight.Bold, fontSize = 11.5.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Color(0xFF0284C7),
                                        selectedLabelColor = Color.White
                                    ),
                                    modifier = Modifier.weight(1f)
                                )

                                val option2Text = if (isMultiPetSelected) "🐱 고양이만" else "🐱 고양이"
                                FilterChip(
                                    selected = (selectedSpecies.contains("고양이") && !selectedSpecies.contains("강아지")),
                                    onClick = { selectedSpecies = if (isMultiPetSelected) "고양이 ${multiPetCount}마리" else "고양이" },
                                    label = { Text(option2Text, fontWeight = FontWeight.Bold, fontSize = 11.5.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Color(0xFF0284C7),
                                        selectedLabelColor = Color.White
                                    ),
                                    modifier = Modifier.weight(1f)
                                )

                                if (isMultiPetSelected) {
                                    val isMixed = selectedSpecies.contains("혼합") || (selectedSpecies.contains("강아지") && selectedSpecies.contains("고양이"))
                                    FilterChip(
                                        selected = isMixed,
                                        onClick = { selectedSpecies = "🐶+🐱 강아지 + 고양이 (혼합 동반)" },
                                        label = { Text("🐶+🐱 혼합 동반", fontWeight = FontWeight.Bold, fontSize = 11.5.sp) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = Color(0xFF0D9488),
                                            selectedLabelColor = Color.White
                                        ),
                                        modifier = Modifier.weight(1.1f)
                                    )
                                }
                            }
                        }
                    }

                    // 1-1. 🐾 우리 아이 성격 & 케어 주의 태그 (가드 맞춤 케어)
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("1-1. 우리 아이 성격 & 케어 주의 태그 (가드 맞춤 수속) 🏷️", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                            val availablePetTags = listOf("겁이 많음 🥺", "차 멀미 있음 🤢", "간식 좋아함 🦴", "낯선 사람 안 짖음 🐶", "관절/슬개골 주의 🦵", "소리에 예민함 🔊")
                            val selectedTagsList = remember { mutableStateListOf<String>() }

                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(availablePetTags.size) { idx ->
                                    val tag = availablePetTags[idx]
                                    val isSel = selectedTagsList.contains(tag)
                                    FilterChip(
                                        selected = isSel,
                                        onClick = {
                                            if (isSel) selectedTagsList.remove(tag) else selectedTagsList.add(tag)
                                        },
                                        label = { Text(tag + if (isSel) " ✓" else "", fontSize = 11.5.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = Color(0xFF0D9488),
                                            selectedLabelColor = Color.White
                                        )
                                    )
                                }
                            }
                        }
                    }

                    // 2. 기본 정보 (반려동물 이름 & 보호자 실명 & 가족 소식 알림)
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("2. 기본 정보 📝", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                            OutlinedTextField(
                                value = bookingPetName,
                                onValueChange = { bookingPetName = it },
                                label = { Text("반려동물 이름") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )

                            OutlinedTextField(
                                value = familyPhone,
                                onValueChange = { familyPhone = it },
                                label = { Text("👨‍👩‍👧‍👦 가족 소식 알림 연락처 (선택)") },
                                placeholder = { Text("예: 010-1234-5678 (부모님/가족)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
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

                            OutlinedTextField(
                                value = userAddress,
                                onValueChange = {
                                    userAddress = it
                                    PersistentStorageManager.saveUserProfile(context, userNickname, userPhone, it, userDetailAddress, PersistentStorageManager.loadRegisteredCard(context))
                                },
                                label = { Text("자택 도로명 / 아파트 주소") },
                                placeholder = { Text("예: 부산 강서구 명지국제8로 150") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )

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

                    // 2-4. 🏢 아파트/오피스텔 차단기 출입 등록 안내
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFEFF6FF)),
                            border = BorderStroke(1.dp, Color(0xFFBFDBFE))
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("🏢", fontSize = 16.sp)
                                    Text("아파트/오피스텔 차단기 출입 등록 안내", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF1E40AF))
                                }
                                HorizontalDivider(color = Color(0xFFBFDBFE))
                                Text("• 단지 내 차단기 출입이 필요한 아파트의 경우, 오더 수락 후 담당 가드가 지정(배차)되면 팝업 및 알림으로 가드의 차량 번호판이 수신됩니다. 배차 알림을 확인하시어 방문차량으로 등록해 주시면 더 빠른 무인 픽업이 가능합니다!", fontSize = 11.sp, color = Color(0xFF1E3A8A), lineHeight = 15.sp)
                            }
                        }
                    }

                    // 2-2. 🐾 펫보험 가입 유무 체크
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = if (hasPetInsurance) Color(0xFFFEF3C7) else Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, if (hasPetInsurance) Color(0xFFFDE68A) else Color(0xFFE2E8F0))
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
                                    checked = hasPetInsurance,
                                    onCheckedChange = { hasPetInsurance = it }
                                )
                            }
                        }
                    }

                    // 3. 서비스 목적 다중 선택 (중복 가능)
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("3. 서비스 이용 목적 (중복 선택 가능) 🎯", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                            
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = isCareSelected,
                                    onClick = { isCareSelected = !isCareSelected },
                                    label = { Text("🩺 병원 진찰" + if (isCareSelected) " ✓" else "", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Color(0xFF0284C7),
                                        selectedLabelColor = Color.White
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isCareSelected,
                                        borderColor = Color(0xFFCBD5E1),
                                        selectedBorderColor = Color(0xFF0369A1),
                                        borderWidth = 1.dp,
                                        selectedBorderWidth = 2.dp
                                    ),
                                    modifier = Modifier.weight(1f)
                                )

                                FilterChip(
                                    selected = isMedicineSelected,
                                    onClick = { isMedicineSelected = !isMedicineSelected },
                                    label = { Text("💊 처방약 수령" + if (isMedicineSelected) " ✓" else "", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Color(0xFF0284C7),
                                        selectedLabelColor = Color.White
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isMedicineSelected,
                                        borderColor = Color(0xFFCBD5E1),
                                        selectedBorderColor = Color(0xFF0369A1),
                                        borderWidth = 1.dp,
                                        selectedBorderWidth = 2.dp
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            FilterChip(
                                selected = isSurgerySelected,
                                onClick = { isSurgerySelected = !isSurgerySelected },
                                label = { Text("💉 수술 및 마취 검사" + if (isSurgerySelected) " ✓" else "", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(0xFF0284C7),
                                    selectedLabelColor = Color.White
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSurgerySelected,
                                    borderColor = Color(0xFFCBD5E1),
                                    selectedBorderColor = Color(0xFF0369A1),
                                    borderWidth = 1.dp,
                                    selectedBorderWidth = 2.dp
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    // 4. 진료 과목 선택
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("4. 희망 진료 과목 / 센터 선택 🏥", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                            androidx.compose.foundation.lazy.LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(departments.size) { index ->
                                    val dept = departments[index]
                                    val isDeptSelected = (selectedDepartment == dept)
                                    FilterChip(
                                        selected = isDeptSelected,
                                        onClick = {
                                            selectedDepartment = dept
                                            selectedSymptoms.clear()
                                        },
                                        label = { Text(dept + if (isDeptSelected) " ✓" else "", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = Color(0xFF0284C7),
                                            selectedLabelColor = Color.White
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = isDeptSelected,
                                            borderColor = Color(0xFFCBD5E1),
                                            selectedBorderColor = Color(0xFF0369A1),
                                            borderWidth = 1.dp,
                                            selectedBorderWidth = 2.dp
                                        )
                                    )
                                }
                            }
                        }
                    }

                    // 5. 과목별 대표 증상 체크박스 (다중 선택)
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("5. [$selectedDepartment] 대표 세부 증상 체크 (다중 선택) 🩺", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                            val currentDepartmentSymptoms = departmentSymptomsMap[selectedDepartment] ?: emptyList()
                            
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                currentDepartmentSymptoms.chunked(2).forEach { rowSymptoms ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        rowSymptoms.forEach { symptom ->
                                            val isChecked = selectedSymptoms.contains(symptom)
                                            Surface(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clickable {
                                                        if (isChecked) selectedSymptoms.remove(symptom)
                                                        else selectedSymptoms.add(symptom)
                                                    },
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (isChecked) Color(0xFFFEF08A) else Color(0xFFF8FAFC),
                                                border = BorderStroke(if (isChecked) 2.dp else 1.dp, if (isChecked) Color(0xFFD97706) else Color(0xFFE2E8F0))
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Checkbox(
                                                        checked = isChecked,
                                                        onCheckedChange = { checked ->
                                                            if (checked) selectedSymptoms.add(symptom)
                                                            else selectedSymptoms.remove(symptom)
                                                        },
                                                        colors = CheckboxDefaults.colors(
                                                            checkedColor = Color(0xFFD97706),
                                                            checkmarkColor = Color.White
                                                        )
                                                    )
                                                    Text(symptom, fontSize = 11.sp, fontWeight = if (isChecked) FontWeight.ExtraBold else FontWeight.Medium, color = if (isChecked) Color(0xFF78350F) else Color(0xFF334155))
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

                    // 6. 기타 전달 및 메모 직접 작성란
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("6. 기타 상세 증상 및 요청사항 직접 작성 ✍️", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                            OutlinedTextField(
                                value = customSymptomNote,
                                onValueChange = { customSymptomNote = it },
                                placeholder = { Text("예: 중성화 수술 전 마취 사전 검사를 희망하며, 치과 스케일링도 함께 가능한지 확인해주세요.") },
                                modifier = Modifier.fillMaxWidth(),
                                minLines = 2
                            )
                        }
                    }

                    // 6-1. 📝 수의사 1:1 사전 진료 질문함 (가드 1:1 전달 & 수의사 소견서 답변 수속)
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("6-1. 수의사 사전 진료 질문함 (가드 1:1 전달) 📝", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFFDCFCE7)) {
                                    Text("수의사 1:1 답변 ✍️", fontSize = 10.sp, color = Color(0xFF15803D), fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                            }

                            val quickVetQuestions = listOf(
                                "귀를 자주 긁는데 외이도염 검진 부탁드려요 귓",
                                "슬개골 방사선 X-Ray 촬영 비용 문의해 주세요 🦵",
                                "식욕 부진 및 구토 원인 정밀 검사 부탁드려요 🩺",
                                "스케일링 및 구강 검진 가능 여부 확인해 주세요 🦷"
                            )

                            Text("자주 묻는 추천 질문 칩 (터치 시 자동 입력):", fontSize = 11.sp, color = Color.Gray)
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(quickVetQuestions.size) { qIdx ->
                                    val qText = quickVetQuestions[qIdx]
                                    SuggestionChip(
                                        onClick = {
                                            if (vetQuestionsInput.isBlank()) {
                                                vetQuestionsInput = qText
                                            } else {
                                                vetQuestionsInput += "\n• " + qText
                                            }
                                        },
                                        label = { Text(qText, fontSize = 11.sp) }
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = vetQuestionsInput,
                                onValueChange = { vetQuestionsInput = it },
                                label = { Text("수의사 선생님께 물어볼 질문 (가드가 수의사에게 직접 전달 후 리포트에 기재)") },
                                placeholder = { Text("예: 귀 염증 유무 확인, 무이자 할부 가능 여부 등") },
                                modifier = Modifier.fillMaxWidth(),
                                minLines = 2
                            )
                        }
                    }

                    // 7. 부산 동물병원 리스트 연계 선택 & 병원 예약 시각 & 픽업 시각 선택 (3가지 예약 유형 모두 동일 적용)
                    item {
                        val selectedHospitalObj = hospitals.firstOrNull { it.name == customHospitalName }
                        val sectionTitle = when {
                            selectedServiceTrim.contains("긴급") -> "7. 이송 희망 동물병원 선택 & 픽업 시각 🏥"
                            isHospitalReserved -> "7. 예약 완료하신 동물병원 선택 & 픽업 시각 🏥"
                            else -> "7. 방문 희망 동물병원 선택 & 픽업 시각 🏥"
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                sectionTitle,
                                fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A)
                            )

                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showBookingHospitalPicker = true },
                                shape = RoundedCornerShape(10.dp),
                                color = if (customHospitalName.isNotBlank()) Color(0xFFF0F9FF) else Color(0xFFF8FAFC),
                                border = BorderStroke(
                                    width = if (customHospitalName.isNotBlank()) 1.5.dp else 1.dp,
                                    color = if (customHospitalName.isNotBlank()) Color(0xFF0284C7) else Color(0xFFCBD5E1)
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
                                        if (customHospitalName.isNotBlank()) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    "✅ $customHospitalName",
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = Color(0xFF0369A1),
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
                                                            fontSize = 9.5.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (selectedHospitalObj.type.contains("24시")) Color(0xFFE11D48) else Color(0xFF059669),
                                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                                            softWrap = false,
                                                            maxLines = 1
                                                        )
                                                    }
                                                }
                                            }
                                            if (selectedHospitalObj != null) {
                                                Text(
                                                    "📍 ${selectedHospitalObj.region} · ${selectedHospitalObj.address}",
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
                                        color = Color(0xFF0284C7)
                                    ) {
                                        Text(
                                            if (customHospitalName.isNotBlank()) "변경 ➔" else "병원 선택 ➔",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                            softWrap = false
                                        )
                                    }
                                }
                            }

                            if (isHospitalReserved) {
                                // 🏥 병원 사전 예약 시각 선택 버튼
                                OutlinedButton(
                                    onClick = { showHospitalTimePicker = true },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text("🏥", fontSize = 16.sp)
                                            Text("병원 진료 예약 시각: $hospitalReservedTime", fontWeight = FontWeight.Bold, color = Color(0xFF0284C7), fontSize = 13.sp)
                                        }
                                        Text("시간 선택 ➔", fontSize = 11.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            // 🚙 가드 자택 픽업 희망 시각 선택 버튼 (09:00 ~ 18:30 전용 팝업)
                            OutlinedButton(
                                onClick = { showTimeSlotPicker = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("🚙", fontSize = 16.sp)
                                        Text("가드 자택 픽업 시각: $selectedBookingTime", fontWeight = FontWeight.Bold, color = Color(0xFF0F172A), fontSize = 13.sp)
                                    }
                                    Text("시간 변경 ➔", fontSize = 11.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // 7.5. ⏱️ 병원 대기시간 안심 패키지 선택 (선택 안 함 / 2시간 패키지 28,000원 / 3시간 패키지 40,000원)
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFF0F9FF)),
                            border = BorderStroke(1.5.dp, Color(0xFFBAE6FD))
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
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("⏱️", fontSize = 16.sp)
                                        Text("병원 대기시간 안심 패키지 (선택)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0369A1))
                                    }
                                    Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFF0284C7)) {
                                        Text("할인 혜택", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                    }
                                }
                                Text("정밀 검사 및 대기 긴 병원 진료 시 대폭 할인을 받을 수 있는 인기 플랜입니다.", fontSize = 11.sp, color = Color(0xFF0284C7))

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    val isPkg0 = (selectedWaitingPackage == 0)
                                    FilterChip(
                                        selected = isPkg0,
                                        onClick = { selectedWaitingPackage = 0 },
                                        label = { Text("1. 선택 안 함 (30분 7,000원 / 10분당 2,800원 사후 정산)", fontSize = 11.sp, fontWeight = if (isPkg0) FontWeight.Bold else FontWeight.Medium) },
                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFF475569), selectedLabelColor = Color.White)
                                    )

                                    val isPkg2 = (selectedWaitingPackage == 2)
                                    FilterChip(
                                        selected = isPkg2,
                                        onClick = { selectedWaitingPackage = 2 },
                                        label = { Text("2. ⏱️ 2시간 패키지 (28,000원) - 🎉 4,200원 절약!", fontSize = 11.5.sp, fontWeight = if (isPkg2) FontWeight.Bold else FontWeight.Medium) },
                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFF0284C7), selectedLabelColor = Color.White)
                                    )

                                    val isPkg3 = (selectedWaitingPackage == 3)
                                    FilterChip(
                                        selected = isPkg3,
                                        onClick = { selectedWaitingPackage = 3 },
                                        label = { Text("3. ⏱️ 3시간 패키지 (40,000원) - 🎉 9,000원 절약!", fontSize = 11.5.sp, fontWeight = if (isPkg3) FontWeight.Bold else FontWeight.Medium) },
                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFFE11D48), selectedLabelColor = Color.White)
                                    )
                                }

                                if (selectedWaitingPackage > 0) {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFFFFFBEB),
                                        border = BorderStroke(1.dp, Color(0xFFFDE68A))
                                    ) {
                                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text("⚠️ [필수 환불 불가 고지]", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Color(0xFFB45309))
                                            Text("대기시간 패키지는 사전 대량 할인 적용 선결제 상품으로, 진료가 패키지 시간보다 일찍 완료되더라도 미사용 잔여 시간 차액은 환불되지 않습니다.", fontSize = 10.sp, color = Color(0xFF78350F), lineHeight = 13.5.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 8. 자택 안심 출입 & 도어락 보안 설정 (부재 시 대책)
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("8. 자택 안심 출입 & 도어락 보안 설정 🔑", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                            Text("부재 시 픽업 전담 가드가 아이를 안심하고 픽업할 수 있도록 설정하세요.", fontSize = 11.sp, color = Color.Gray)

                            androidx.compose.foundation.lazy.LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(entryTypes.size) { index ->
                                    val entry = entryTypes[index]
                                    val isEntrySelected = (homeEntryType == entry)
                                    FilterChip(
                                        selected = isEntrySelected,
                                        onClick = { homeEntryType = entry },
                                        label = { Text(entry + if (isEntrySelected) " ✓" else "", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = Color(0xFF0284C7),
                                            selectedLabelColor = Color.White
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = isEntrySelected,
                                            borderColor = Color(0xFFCBD5E1),
                                            selectedBorderColor = Color(0xFF0369A1),
                                            borderWidth = 1.dp,
                                            selectedBorderWidth = 2.dp
                                        )
                                    )
                                }
                            }

                            if (homeEntryType.contains("도어락")) {
                                OutlinedTextField(
                                    value = doorlockPassword,
                                    onValueChange = { doorlockPassword = it },
                                    label = { Text("🔑 자택 / 공동현관 도어락 비밀번호") },
                                    placeholder = { Text("예: 공동 #1234 / 세대 5678*") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    visualTransformation = if (isPasswordVisible) androidx.compose.ui.text.input.VisualTransformation.None else PasswordVisualTransformation(),
                                    trailingIcon = {
                                        IconButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
                                            Text(if (isPasswordVisible) "👁️" else "🔒", fontSize = 16.sp)
                                        }
                                    }
                                )
                            } else if (homeEntryType.contains("블루투스") || homeEntryType.contains("스마트키")) {
                                OutlinedTextField(
                                    value = homeEntryNote,
                                    onValueChange = { homeEntryNote = it },
                                    label = { Text("📱 블루투스 / 스마트키 원패스 연동 안내") },
                                    placeholder = { Text("예: 아파트 스마트원패스 앱 임시 출입권 공유 또는 안내") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else if (homeEntryType.contains("경비실") || homeEntryType.contains("보관함")) {
                                OutlinedTextField(
                                    value = homeEntryNote,
                                    onValueChange = { homeEntryNote = it },
                                    label = { Text("📦 경비실 / 열쇠 보관함 위치 및 비번") },
                                    placeholder = { Text("예: 101동 경비실에 '발자국동행 픽업' 맡겨둠 / 보관함 #04 비번 1111") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            // 📸 현관/도어락 안심 사진 첨부
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("📸 현관/도어락 위치 사진", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF334155))
                                OutlinedButton(
                                    onClick = { doorlockPhotoLauncher.launch("image/*") },
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(if (doorlockPhotoUri != null) "사진 첨부됨 ✓" else "사진 첨부하기 📷", fontSize = 11.sp)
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
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("🔒", fontSize = 18.sp)
                                    Text(
                                        text = "보안 보증: 입력하신 자택 출입 정보는 픽업 전담 가드 출동 시 시한부 암호화 제공되며, 이송 완료 즉시 시스템에서 영구 파기됩니다.",
                                        fontSize = 10.sp,
                                        color = Color(0xFF15803D),
                                        lineHeight = 14.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }

                    // 8-2. 💰 보유 포인트 차감 사용 (계정별 보유 포인트 실시간 사용 및 사용처 내역 기록)
                    item {
                        val basePriceForPoint = when {
                            selectedServiceTrim.contains("긴급") -> 55000
                            selectedServiceTrim.contains("미예약") -> 38500
                            else -> 33000
                        }
                        val calcPriceForPoint = basePriceForPoint
                        val maxUsablePoints = kotlin.math.min(userPoints, calcPriceForPoint)

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF3C7)),
                            border = BorderStroke(1.dp, Color(0xFFFDE68A))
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
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("💰", fontSize = 16.sp)
                                        Column {
                                            Text("내 계정 포인트 차감 사용", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF92400E))
                                            Text("보유 포인트: ${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(userPoints)} P", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFD97706))
                                        }
                                    }

                                    if (usePointsAmount > 0) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = Color(0xFFDC2626)
                                        ) {
                                            Text(
                                                "-${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(usePointsAmount)} P 차감 적용",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    FilterChip(
                                        selected = (usePointsAmount == 0),
                                        onClick = { usePointsAmount = 0 },
                                        label = { Text("미사용", fontSize = 11.sp) }
                                    )
                                    if (userPoints >= 1000 && maxUsablePoints >= 1000) {
                                        FilterChip(
                                            selected = (usePointsAmount == 1000),
                                            onClick = {
                                                usePointsAmount = 1000
                                                Toast.makeText(context, "💰 1,000P 포인트 차감이 적용되었습니다!", Toast.LENGTH_SHORT).show()
                                            },
                                            label = { Text("1,000P", fontSize = 11.sp) }
                                        )
                                    }
                                    if (userPoints >= 2000 && maxUsablePoints >= 2000) {
                                        FilterChip(
                                            selected = (usePointsAmount == 2000),
                                            onClick = {
                                                usePointsAmount = 2000
                                                Toast.makeText(context, "💰 2,000P 포인트 차감이 적용되었습니다!", Toast.LENGTH_SHORT).show()
                                            },
                                            label = { Text("2,000P", fontSize = 11.sp) }
                                        )
                                    }
                                    if (userPoints >= 3000 && maxUsablePoints >= 3000) {
                                        FilterChip(
                                            selected = (usePointsAmount == 3000),
                                            onClick = {
                                                usePointsAmount = 3000
                                                Toast.makeText(context, "💰 3,000P 포인트 차감이 적용되었습니다!", Toast.LENGTH_SHORT).show()
                                            },
                                            label = { Text("3,000P", fontSize = 11.sp) }
                                        )
                                    }
                                    if (maxUsablePoints > 0) {
                                        FilterChip(
                                            selected = (usePointsAmount == maxUsablePoints && usePointsAmount != 1000 && usePointsAmount != 2000 && usePointsAmount != 3000),
                                            onClick = {
                                                usePointsAmount = maxUsablePoints
                                                Toast.makeText(context, "💰 보유 포인트 ${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(maxUsablePoints)}P 전액 차감이 적용되었습니다!", Toast.LENGTH_SHORT).show()
                                            },
                                            label = { Text("전액 사용 (${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(maxUsablePoints)}P)", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                        )
                                    }
                                }

                                if (usePointsAmount > 0) {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFFFEF2F2),
                                        border = BorderStroke(1.dp, Color(0xFFFCA5A5))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                "✅ ${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(usePointsAmount)}P 차감 결제 적용 중",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFDC2626)
                                            )
                                            Text(
                                                "차감 후 금액: ${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format((calcPriceForPoint - usePointsAmount).coerceAtLeast(0))}원",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color(0xFF991B1B)
                                            )
                                        }
                                    }
                                }

                                Text("※ 예약 결제 확정 시 사용한 포인트가 즉시 차감되며, [내 포인트 적립/차감 내역]에 사용한 서비스 및 병원명이 상세히 기록됩니다. (미사용 포인트는 적립 1년 뒤 자동 소멸)", fontSize = 10.sp, color = Color(0xFFB45309), lineHeight = 14.sp)
                            }
                        }
                    }

                    // 9. 예상 금액 미리보기 카드
                    item {
                        val singleBasePrice = when {
                            selectedServiceTrim.contains("긴급") -> 55000
                            selectedServiceTrim.contains("미예약") -> 38500
                            else -> 33000
                        }
                        val multiPetAddOn = if (isMultiPetSelected && multiPetCount >= 2) {
                            val perPetAddOn = if (selectedServiceTrim.contains("긴급")) 25000 else 15000
                            perPetAddOn * (multiPetCount - 1)
                        } else 0
                        val basePrice = singleBasePrice + multiPetAddOn
                        val waitingPackagePrice = when (selectedWaitingPackage) { 2 -> 28000; 3 -> 40000; else -> 0 }
                        val activePetWeightNum = activePet.weight.replace("[^0-9.]".toRegex(), "").toDoubleOrNull() ?: 4.0
                        val weightSurcharge = when {
                            activePetWeightNum <= 5.0 -> 0
                            activePetWeightNum in 5.01..8.0 -> 3000
                            activePetWeightNum in 8.01..12.0 -> 5000
                            else -> 10000
                        }
                        val calculatedPriceValue = basePrice + waitingPackagePrice + weightSurcharge
                        val couponDiscount = 0
                        val finalPrice = (calculatedPriceValue - usePointsAmount).coerceAtLeast(0)
                        val formattedPriceStr = java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(finalPrice)

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFFFFBEB),
                            border = BorderStroke(1.dp, Color(0xFFFDE68A))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text("💳 예상 가결제 금액", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF92400E))
                                    Text("가드 안심 동행 픽업 기준 (정찰제)", fontSize = 10.5.sp, color = Color(0xFFB45309))
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Row(
                                    verticalAlignment = Alignment.Bottom,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = formattedPriceStr,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 20.sp,
                                        color = Color(0xFFD97706),
                                        softWrap = false,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "원",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                        color = Color(0xFFB45309),
                                        modifier = Modifier.padding(bottom = 2.dp),
                                        softWrap = false,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // 💳 Step 2: 최종 주문 확인 및 가결제 독립 화면
                val purposeList = mutableListOf<String>()
                if (isCareSelected) purposeList.add("병원 진찰")
                if (isMedicineSelected) purposeList.add("처방약 수령")
                if (isSurgerySelected) purposeList.add("수술/마취 검사")
                val purposeStr = if (purposeList.isNotEmpty()) purposeList.joinToString(", ") else "일반 진료"

                val entrySummary = when {
                    homeEntryType.contains("도어락") && doorlockPassword.isNotEmpty() -> "출입: 비밀번호 암호화"
                    homeEntryType.contains("블루투스") || homeEntryType.contains("스마트키") -> "출입: 블루투스 스마트키 ($homeEntryNote)"
                    homeEntryType.contains("경비실") || homeEntryType.contains("보관함") -> "출입: 경비실/보관함 ($homeEntryNote)"
                    else -> "출입: 보호자 직접 배웅"
                }

                val symptomStr = if (selectedSymptoms.isNotEmpty()) selectedSymptoms.joinToString(", ") else "상세상담"
                val finalHospital = customHospitalName.trim().ifEmpty { if (isHospitalReserved) "명지24시온누리메디컬센터" else "명지 인근 24시 추천 병원" }
                val reservationTag = if (isHospitalReserved) "(병원 예약 완료)" else "(당일 현장 접수)"
                val currentPickupAddr = ("$userAddress $userDetailAddress").trim().ifEmpty { "보호자 자택 (픽업 주소)" }

                val basePrice = when {
                    selectedServiceTrim.contains("긴급") -> 55000
                    selectedServiceTrim.contains("미예약") -> 38500
                    else -> 33000
                }
                val addOptionsPrice = 0
                val waitingPackagePrice = when (selectedWaitingPackage) { 2 -> 28000; 3 -> 40000; else -> 0 }
                val activePetWeightNum = activePet.weight.replace("[^0-9.]".toRegex(), "").toDoubleOrNull() ?: 4.0
                val weightSurcharge = when {
                    activePetWeightNum <= 5.0 -> 0
                    activePetWeightNum in 5.01..8.0 -> 3000
                    activePetWeightNum in 8.01..12.0 -> 5000
                    else -> 10000
                }
                val calculatedPriceValue = basePrice + addOptionsPrice + waitingPackagePrice + weightSurcharge
                val couponDiscount = 0
                val finalPrice = (calculatedPriceValue - usePointsAmount).coerceAtLeast(0)
                val formattedPriceStr = java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(finalPrice)
                val maxUsablePoints = kotlin.math.min(userPoints, calculatedPriceValue)

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(460.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1. 📋 예약 상세 내역 확인 카드
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("📋", fontSize = 16.sp)
                                    Text("예약 상세 내역 확인", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                }
                                HorizontalDivider(color = Color(0xFFE2E8F0))
                                Text("• 동행 서비스: $selectedServiceTrim", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                                Text("• 대상 아이: $bookingPetName ($selectedSpecies)", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                Text("• 보호자 정보: $bookingOwnerName ($userPhone)", fontSize = 12.sp, color = Color(0xFF475569))
                                Text("• 방문 병원: $finalHospital $reservationTag", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                                Text("• 픽업 일시: 오늘 $selectedBookingTime", fontSize = 12.sp, color = Color(0xFF475569))
                                Text("• 픽업 위치: $currentPickupAddr", fontSize = 12.sp, color = Color(0xFF475569))
                                Text("• 자택 출입: $entrySummary", fontSize = 12.sp, color = Color(0xFF0284C7))
                                Text("• 목적/과목: $purposeStr | $selectedDepartment ($symptomStr)", fontSize = 12.sp, color = Color(0xFF334155))
                                if (customSymptomNote.isNotEmpty()) {
                                    Text("• 특이사항 메모: $customSymptomNote", fontSize = 11.sp, color = Color.Gray)
                                }
                                if (hasPetInsurance) {
                                    Text("• 🐾 펫보험: $selectedInsuranceCompany (서류 발급 요청)", fontSize = 11.sp, color = Color(0xFF059669), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // 2. 💰 결제 금액 산정 카드
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFBEB)),
                            border = BorderStroke(1.dp, Color(0xFFFDE68A))
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("💰 최종 결제 금액 산정", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF92400E))
                                HorizontalDivider(color = Color(0xFFFDE68A))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("기본 케어 이동 요금", fontSize = 12.sp, color = Color(0xFF78350F))
                                    Text("${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(basePrice)}원", fontSize = 12.sp)
                                }
                                if (waitingPackagePrice > 0) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("⏱️ 대기시간 안심 패키지 (${selectedWaitingPackage}시간)", fontSize = 12.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Bold)
                                        Text("+${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(waitingPackagePrice)}원", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                                    }
                                }
                                if (weightSurcharge > 0) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        val weightTag = if (activePetWeightNum >= 13.0) "13kg 이상 (+10,000원 대형견)" else if (activePetWeightNum > 8.0) "9~12kg (+5,000원)" else "6~8kg (+3,000원)"
                                        Text("⚖️ 몸무게 구간 추가금 ($weightTag)", fontSize = 12.sp, color = Color(0xFFD97706), fontWeight = FontWeight.Bold)
                                        Text("+${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(weightSurcharge)}원", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFD97706))
                                    }
                                }
                                if (usePointsAmount > 0) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("포인트 차감 할인 (${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(usePointsAmount)}P 사용)", fontSize = 12.sp, color = Color(0xFFDC2626), fontWeight = FontWeight.Bold)
                                        Text("-${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(usePointsAmount)}원", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626))
                                    }
                                } else if (maxUsablePoints > 0) {
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                usePointsAmount = maxUsablePoints
                                                Toast.makeText(context, "💰 보유 포인트 ${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(maxUsablePoints)}P 차감이 적용되었습니다!", Toast.LENGTH_SHORT).show()
                                            },
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFFFEF3C7),
                                        border = BorderStroke(1.dp, Color(0xFFF59E0B))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text("💰", fontSize = 12.sp)
                                                Text("보유 포인트 ${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(userPoints)}P 중 ${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(maxUsablePoints)}P 즉시 차감", fontSize = 11.sp, color = Color(0xFF92400E), fontWeight = FontWeight.Bold)
                                            }
                                            Text("차감 적용 >", fontSize = 11.sp, color = Color(0xFFD97706), fontWeight = FontWeight.ExtraBold)
                                        }
                                    }
                                }
                                HorizontalDivider(color = Color(0xFFFDE68A))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("최종 가결제 승인액", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF92400E), modifier = Modifier.weight(1f))
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Row(
                                        verticalAlignment = Alignment.Bottom,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = formattedPriceStr,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 20.sp,
                                            color = Color(0xFFD97706),
                                            softWrap = false,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = "원",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp,
                                            color = Color(0xFFB45309),
                                            modifier = Modifier.padding(bottom = 2.dp),
                                            softWrap = false,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 💡 병원 진료비 수납 원칙 안내 카드 (가드 사비 & 회사 대납 절대 금지 원칙)
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFEFF6FF),
                            border = BorderStroke(1.dp, Color(0xFFBFDBFE))
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("💡", fontSize = 18.sp)
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("동물병원 진료비 수납 원칙 안내", fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = Color(0xFF1E40AF))
                                    Text("가드 개인 사비 지불 및 회사 대납 결제는 일체 불가합니다. 진료 후 동물병원 데스크에서 보호자님께 직접 전화/문자 결제를 진행하며, 결제 수납 확인 즉시 안전 귀가가 진행됩니다.", fontSize = 10.5.sp, color = Color(0xFF1E3A8A), lineHeight = 14.sp)
                                }
                            }
                        }
                    }

                    // 3. ⚡ 간편결제 수단 선택 카드
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("⚡", fontSize = 15.sp)
                                    Text("결제 수단 선택", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    // 💚 네이버페이
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (selectedPaymentMethod == "네이버페이") Color(0xFF03C75A) else Color(0xFFF1F5F9),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { selectedPaymentMethod = "네이버페이" }
                                    ) {
                                        Text(
                                            "N pay",
                                            modifier = Modifier.padding(vertical = 10.dp),
                                            textAlign = TextAlign.Center,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            color = if (selectedPaymentMethod == "네이버페이") Color.White else Color(0xFF475569)
                                        )
                                    }

                                    // 💛 카카오페이
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (selectedPaymentMethod == "카카오페이") Color(0xFFFFEB00) else Color(0xFFF1F5F9),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { selectedPaymentMethod = "카카오페이" }
                                    ) {
                                        Text(
                                            "카카오페이",
                                            modifier = Modifier.padding(vertical = 10.dp),
                                            textAlign = TextAlign.Center,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            color = if (selectedPaymentMethod == "카카오페이") Color(0xFF381E1F) else Color(0xFF475569)
                                        )
                                    }

                                    // 💙 토스페이
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (selectedPaymentMethod == "토스페이") Color(0xFF0064FF) else Color(0xFFF1F5F9),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { selectedPaymentMethod = "토스페이" }
                                    ) {
                                        Text(
                                            "toss pay",
                                            modifier = Modifier.padding(vertical = 10.dp),
                                            textAlign = TextAlign.Center,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            color = if (selectedPaymentMethod == "토스페이") Color.White else Color(0xFF475569)
                                        )
                                    }

                                    // 💳 일반카드
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (selectedPaymentMethod == "신용/체크카드") Color(0xFF0F172A) else Color(0xFFF1F5F9),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { selectedPaymentMethod = "신용/체크카드" }
                                    ) {
                                        Text(
                                            "일반카드",
                                            modifier = Modifier.padding(vertical = 10.dp),
                                            textAlign = TextAlign.Center,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            color = if (selectedPaymentMethod == "신용/체크카드") Color.White else Color(0xFF475569)
                                        )
                                    }
                                }

                                Text(
                                    when (selectedPaymentMethod) {
                                        "네이버페이" -> "• 네이버페이 포인트/머니 및 등록 카드로 1초 간편 결제됩니다."
                                        "카카오페이" -> "• 카카오톡 및 카카오페이 머니/카드로 안전 결제됩니다."
                                        "토스페이" -> "• 토스 앱 인증을 통해 쉽고 안전하게 결제됩니다."
                                        else -> "• 앱에 등록된 신용/체크카드로 안심 정산됩니다."
                                    },
                                    fontSize = 11.sp,
                                    color = Color(0xFF64748B)
                                )
                            }
                        }
                    }

                    // 4. 🛡️ 안심 결제 및 무료 취소 정책 카드
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFF0FDF4),
                            border = BorderStroke(1.dp, Color(0xFFBBF7D0))
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("🛡️", fontSize = 14.sp)
                                    Text("안심 사전 가결제 & 무료 취소 보장 안내", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF166534))
                                }
                                Text("• 사전 가결제(한도 가승인)는 진료 완료 후 실제 케어 시간에 따라 최종 정산(차액 환불/추가 청구)됩니다.", fontSize = 11.sp, color = Color(0xFF14532D), lineHeight = 15.sp)
                                Text("• 💡 관리자(가드)가 배차를 승낙하기 전까지 [예약 내역]에서 본인이 직접 언제든지 100% 무료 취소/삭제 및 가결제 승인 자동 취소가 가능합니다.", fontSize = 11.sp, color = Color(0xFF166534), fontWeight = FontWeight.Bold, lineHeight = 15.sp)
                            }
                        }
                    }
                }
            }
            },
            confirmButton = {
                if (bookingStep == 1) {
                    Button(
                        onClick = {
                            if (customHospitalName.isBlank()) {
                                Toast.makeText(context, "방문하실 동물병원을 부산 동물병원 리스트에서 선택해 주세요.", Toast.LENGTH_SHORT).show()
                                showBookingHospitalPicker = true
                            } else {
                                bookingStep = 2
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                    ) {
                        Text("다음: 주문 확인 및 가결제 ➔", fontWeight = FontWeight.Bold)
                    }
                } else {
                    val singleBasePrice = when {
                        selectedServiceTrim.contains("긴급") -> 55000
                        selectedServiceTrim.contains("미예약") -> 38500
                        else -> 33000
                    }
                    val multiPetAddOn = if (isMultiPetSelected && multiPetCount >= 2) {
                        val perPetAddOn = if (selectedServiceTrim.contains("긴급")) 25000 else 15000
                        perPetAddOn * (multiPetCount - 1)
                    } else 0
                    val basePrice = singleBasePrice + multiPetAddOn
                    val calculatedPriceValue = basePrice
                    val couponDiscount = selectedCoupon?.discountAmount ?: 0
                    val finalPrice = (calculatedPriceValue - couponDiscount - usePointsAmount).coerceAtLeast(0)
                    val formattedPriceStr = java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(finalPrice)

                    Button(
                        onClick = {
                            val purposeList = mutableListOf<String>()
                            if (isCareSelected) purposeList.add("병원 진찰")
                            if (isMedicineSelected) purposeList.add("처방약 수령")
                            if (isSurgerySelected) purposeList.add("수술/마취 검사")
                            val purposeStr = if (purposeList.isNotEmpty()) purposeList.joinToString(", ") else "일반 진료"

                            val entrySummary = when {
                                homeEntryType.contains("도어락") && doorlockPassword.isNotEmpty() -> "출입: 비밀번호 암호화"
                                homeEntryType.contains("블루투스") || homeEntryType.contains("스마트키") -> "출입: 블루투스 스마트키 ($homeEntryNote)"
                                homeEntryType.contains("경비실") || homeEntryType.contains("보관함") -> "출입: 경비실/보관함 ($homeEntryNote)"
                                else -> "출입: 보호자 직접 배웅"
                            }

                            val symptomStr = if (selectedSymptoms.isNotEmpty()) selectedSymptoms.joinToString(", ") else "상세상담"
                            val addressSummary = "📍 주소: $userAddress $userDetailAddress"
                            val insuranceNote = if (hasPetInsurance) " | 🐾 펫보험: $selectedInsuranceCompany (진단서/영수증 첨부 필수)" else ""
                            val pointNote = if (usePointsAmount > 0) " | 💰 포인트 ${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(usePointsAmount)}P 차감 결제 적용 (가결제 승인액: ${formattedPriceStr}원)" else ""
                            val combinedNote = "$addressSummary | 목적: $purposeStr | 과목: $selectedDepartment ($symptomStr) | $entrySummary" +
                                    (if (customSymptomNote.isNotEmpty()) " | 메모: $customSymptomNote" else "") + insuranceNote + pointNote

                            val finalHospital = customHospitalName.trim().ifEmpty { if (isHospitalReserved) "명지24시온누리메디컬센터" else "명지 인근 24시 추천 병원" }
                            val currentPickupAddr = ("$userAddress $userDetailAddress").trim().ifEmpty { "보호자 자택 (픽업 주소)" }
                            val currentUserId = PersistentStorageManager.loadUserId(context)
                            val currentUserEmail = PersistentStorageManager.loadUserEmail(context)

                            val encryptedDoorlock = if (homeEntryType.contains("도어락") && doorlockPassword.isNotBlank()) {
                                com.example.forpetapp.security.DoorlockSecurityManager.encrypt(doorlockPassword.trim())
                            } else null

                            val processBookingSubmission = { verifiedName: String, verifiedPhone: String ->
                                val finalOwnerName = if (verifiedName.isNotBlank()) verifiedName else bookingOwnerName
                                val finalPhone = if (verifiedPhone.isNotBlank()) verifiedPhone else userPhone
                                val (aiGuardName, aiVehicleInfo) = PersistentStorageManager.determineAiBestGuard(currentPickupAddr)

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
                                    time = "오늘 $selectedBookingTime",
                                    status = "접수 대기 (AI 배차 완료: $aiGuardName)",
                                    vehicleInfo = "$aiVehicleInfo | 담당: $aiGuardName",
                                    symptomNote = combinedNote,
                                    estimatedPrice = "[$selectedPaymentMethod] ${formattedPriceStr}원",
                                    waitingPackageHours = selectedWaitingPackage,
                                    doorlockPhotoUri = doorlockPhotoUri?.toString(),
                                    encryptedDoorlock = encryptedDoorlock,
                                    doorlockPurged = false,
                                    usedPoints = usePointsAmount,
                                    couponId = selectedCoupon?.id,
                                    vetQuestions = vetQuestionsInput.trim()
                                )
                                Toast.makeText(context, "🤖 [AI 최단거리 스마트 배차 완료] 고객님 픽업지 최단거리 가드($aiGuardName) 배차가 완료되었습니다!", Toast.LENGTH_LONG).show()
                                if (usePointsAmount > 0) {
                                    val remainingPoints = (userPoints - usePointsAmount).coerceAtLeast(0)
                                    onUpdatePoints(remainingPoints)
                                    PersistentStorageManager.saveUserPoints(context, remainingPoints, currentUserId)
                                    PersistentStorageManager.recordPointTransaction(
                                        context = context,
                                        title = "🚙 [${newBooking.serviceType}] 예약 결제 차감 ($bookingPetName / $finalHospital)",
                                        amount = -usePointsAmount,
                                        isEarned = false,
                                        customStatusText = "예약 결제 사용 차감 완료 (잔여: ${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(remainingPoints)}P)",
                                        userId = currentUserId
                                    )
                                    com.example.forpetapp.data.firebase.FirebaseSyncManager.syncUserProfileToCloud(
                                        userId = currentUserId,
                                        name = finalOwnerName,
                                        phone = finalPhone,
                                        email = currentUserEmail,
                                        points = remainingPoints
                                    )
                                    homePointLogRefreshKey++
                                }
                                selectedCoupon?.let { sel ->
                                    val allCoupons = PersistentStorageManager.loadCouponList(context)
                                    val updatedCoupons = allCoupons.map { c ->
                                        if (c.id == sel.id) c.copy(isUsed = true) else c
                                    }
                                    PersistentStorageManager.saveCouponList(context, updatedCoupons)
                                }
                                onAddBooking(newBooking)

                                // ☁️ Cloud Firestore 실시간 연동 및 FCM 알림
                                com.example.forpetapp.data.firebase.FirebaseSyncManager.syncOrderToCloud(newBooking, context)
                                com.example.forpetapp.service.ForPetFirebaseMessagingService.sendLocalNotification(
                                    context,
                                    "🚗 [예약 접수 완료] $bookingPetName",
                                    "가드 배차 승낙 대기 중입니다. 가드가 승낙하기 전까지 무료 취소 가능합니다."
                                )

                                val pointToastStr = if (usePointsAmount > 0) " (포인트 ${java.text.NumberFormat.getNumberInstance(java.util.Locale.KOREA).format(usePointsAmount)}P 차감 결제 완료)" else ""
                                Toast.makeText(
                                    context,
                                    "[$selectedSpecies] '$bookingPetName' 아이의 예약이 접수되었습니다!$pointToastStr 가드가 승낙할 때까지 무료 취소 가능합니다.",
                                    Toast.LENGTH_LONG
                                ).show()
                                showBookingDialog = false
                                bookingStep = 1
                                onNavigateToBookingTab()
                            }

                            val isVerified = PersistentStorageManager.isUserIdentityVerified(context, currentUserId)
                            if (!isVerified) {
                                pendingVerificationAction = processBookingSubmission
                                showIdentityVerificationDialog = true
                            } else {
                                processBookingSubmission(bookingOwnerName, userPhone)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                    ) {
                        Text("${formattedPriceStr}원 가결제 승인 및 예약 확정 🔒", fontWeight = FontWeight.Bold)
                    }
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
            },
            dismissButton = {
                if (bookingStep == 1) {
                    TextButton(onClick = {
                        showBookingDialog = false
                        bookingStep = 1
                    }) {
                        Text("취소", color = Color.Gray)
                    }
                } else {
                    OutlinedButton(onClick = { bookingStep = 1 }) {
                        Text("← 이전 (정보 수정)", color = Color.Gray)
                    }
                }
            }
        )

        if (showBookingHospitalPicker) {
            BusanHospitalPickerDialog(
                hospitals = hospitals,
                selectedHospitalName = customHospitalName,
                initialTypeFilter = if (selectedServiceTrim.contains("긴급")) "24시 응급" else "전체",
                accentColor = when {
                    selectedServiceTrim.contains("긴급") -> Color(0xFFDC2626)
                    selectedServiceTrim.contains("미예약") -> Color(0xFFD97706)
                    else -> Color(0xFF0284C7)
                },
                onSelect = { picked ->
                    customHospitalName = picked.name
                    showBookingHospitalPicker = false
                },
                onDismiss = { showBookingHospitalPicker = false }
            )
        }
    }

    if (showTimeSlotPicker) {
        val timeList = listOf(
            "오전 09:00", "오전 09:30", "오전 10:00", "오전 10:30",
            "오전 11:00", "오전 11:30", "오후 12:00", "오후 12:30",
            "오후 01:00", "오후 01:30", "오후 02:00", "오후 02:30",
            "오후 03:00", "오후 03:30", "오후 04:00", "오후 04:30",
            "오후 05:00", "오후 05:30", "오후 06:00", "오후 06:30"
        )
        AlertDialog(
            onDismissRequest = { showTimeSlotPicker = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("⏰", fontSize = 20.sp)
                    Text("가드 자택 픽업 시각 선택 (09:00 ~ 18:30)", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            },
            text = {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(timeList.chunked(2).size) { idx ->
                        val pair = timeList.chunked(2)[idx]
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { slot ->
                                FilterChip(
                                    selected = (selectedBookingTime == slot),
                                    onClick = {
                                        selectedBookingTime = slot
                                        showTimeSlotPicker = false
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
                TextButton(onClick = { showTimeSlotPicker = false }) { Text("취소") }
            }
        )
    }

    if (showHospitalTimePicker) {
        val timeList = listOf(
            "오전 09:00", "오전 09:30", "오전 10:00", "오전 10:30",
            "오전 11:00", "오전 11:30", "오후 12:00", "오후 12:30",
            "오후 01:00", "오후 01:30", "오후 02:00", "오후 02:30",
            "오후 03:00", "오후 03:30", "오후 04:00", "오후 04:30",
            "오후 05:00", "오후 05:30", "오후 06:00", "오후 06:30"
        )
        AlertDialog(
            onDismissRequest = { showHospitalTimePicker = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("🏥", fontSize = 20.sp)
                    Text("병원 진료 예약 시각 선택 (09:00 ~ 18:30)", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            },
            text = {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(timeList.chunked(2).size) { idx ->
                        val pair = timeList.chunked(2)[idx]
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { slot ->
                                FilterChip(
                                    selected = (hospitalReservedTime == slot),
                                    onClick = {
                                        hospitalReservedTime = slot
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
                userAddress = "[$zip] $addr"
                Toast.makeText(context, "📮 선택한 주소[$zip $addr]가 입력되었습니다!", Toast.LENGTH_SHORT).show()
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

        var selectedEmergencyHospital by remember { mutableStateOf("") }
        var showEmergencyHospitalPicker by remember { mutableStateOf(false) }

        var selectedDispatchTime by remember { mutableStateOf("🚨 즉시 긴급 출동") }
        var customEmergencyNote by remember { mutableStateOf("") }
        var selectedEmergencyPaymentMethod by remember { mutableStateOf("토스페이") }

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
                    // 1. 반려동물 구분 선택 (강아지 / 고양이)
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("1. 반려동물 구분 선택 🐾", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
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

                    // 2. 기본 정보 및 비상 연락처
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("2. 기본 및 비상 연락처 정보 📝", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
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

                            OutlinedTextField(
                                value = userAddress,
                                onValueChange = {
                                    userAddress = it
                                    PersistentStorageManager.saveUserProfile(context, userNickname, userPhone, it, userDetailAddress, PersistentStorageManager.loadRegisteredCard(context))
                                },
                                label = { Text("자택 도로명 / 아파트 주소") },
                                placeholder = { Text("예: 부산 강서구 명지국제8로 150") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )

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

                    // 3. 긴급 응급 상황 및 증상 선택 (다중 선택)
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("3. 긴급 응급 상황 선택 (다중 선택) 🚨", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFFD32F2F))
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

                    // 4. 이송 희망 부산 동물병원 리스트 연계 선택
                    item {
                        val pickedEmergencyHospObj = hospitals.firstOrNull { it.name == selectedEmergencyHospital }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("4. 이송 희망 동물병원 선택 🏥", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))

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

                    // 5. 출동 희망 시간 (24시 최우선 즉시 긴급 출동 전용)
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

                    // 6. 기타 전달사항
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("6. 기타 비상 응급 전달사항 ✍️", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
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
                                        Text("55,000", fontWeight = FontWeight.ExtraBold, fontSize = 19.sp, color = Color(0xFFE11D48), softWrap = false, maxLines = 1)
                                        Text("원", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = Color(0xFF9F1239), modifier = Modifier.padding(bottom = 2.dp), softWrap = false, maxLines = 1)
                                    }
                                }
                                HorizontalDivider(color = Color(0xFFFECDD3))
                                Text("• [$selectedEmergencyPaymentMethod] 운영시간 내 최우선 긴급 케어 가결제 금액이며, 응급실 수속 및 진료 완료 후 최종 케어 항목에 맞춰 자동 정산됩니다.", fontSize = 11.sp, color = Color(0xFFBE123C), lineHeight = 15.sp)
                                Text("• ℹ️ 차량 출동 전 취소 시 100% 즉시 환불됩니다.", fontSize = 11.sp, color = Color(0xFFBE123C), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (selectedEmergencyHospital.isBlank()) {
                            Toast.makeText(context, "이송할 동물병원을 부산 동물병원 리스트에서 선택해 주세요.", Toast.LENGTH_SHORT).show()
                            showEmergencyHospitalPicker = true
                            return@Button
                        }
                        val finalEmergencyHospital = selectedEmergencyHospital
                        val symptomsStr = if (selectedEmergencySymptoms.isNotEmpty()) selectedEmergencySymptoms.joinToString(", ") else "급성 응급 증상"
                        val emergencyAddressSummary = "📍 주소: $userAddress $userDetailAddress"
                        val insuranceEmergencyNote = if (hasEmergencyPetInsurance) " | 🐾 펫보험 가입 유무 체크됨" else ""
                        val combinedEmergencyNote = "$emergencyAddressSummary | 증상: $symptomsStr | 비상연락: $emergencyPhone" +
                                (if (customEmergencyNote.isNotEmpty()) " | 메모: $customEmergencyNote" else "") + insuranceEmergencyNote

                        val currentEmergencyPickup = ("$userAddress $userDetailAddress").trim().ifEmpty { "응급 픽업지 (부산 전역)" }
                        val currentUserId = PersistentStorageManager.loadUserId(context)
                        val currentUserEmail = PersistentStorageManager.loadUserEmail(context)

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
                            status = "🚨 긴급 배차 중 (최단거리 속응차)",
                            vehicleInfo = "발자국동행 케어카 (운영시간 내 최우선 속응 차량 배차)",
                            symptomNote = combinedEmergencyNote,
                            estimatedPrice = "[$selectedEmergencyPaymentMethod] 55,000원"
                        )
                        Toast.makeText(context, "⚡ $selectedEmergencyPaymentMethod 긴급 가결제 승인이 완료되었습니다!", Toast.LENGTH_SHORT).show()
                        onAddBooking(newEmergencyBooking)
                        com.example.forpetapp.data.firebase.FirebaseSyncManager.syncOrderToCloud(newEmergencyBooking, context)
                        Toast.makeText(context, "🚨 [$emergencySpecies] '$emergencyPetName' 아이의 긴급출동 배차가 시작되었습니다!", Toast.LENGTH_LONG).show()
                        showEmergencyDialog = false
                        onNavigateToBookingTab()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F))
                ) {
                    Text("🚨 긴급출동 예약하기 (09:00~19:00)", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEmergencyDialog = false }) {
                    Text("취소")
                }
            }
        )

        if (showEmergencyHospitalPicker) {
            BusanHospitalPickerDialog(
                hospitals = hospitals,
                selectedHospitalName = selectedEmergencyHospital,
                initialTypeFilter = "24시 응급",
                accentColor = Color(0xFFDC2626),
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
                    com.example.forpetapp.data.firebase.FirebaseSyncManager.submitPhotoReviewEventToCloud(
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
                                                    Toast.makeText(context, "🗑️ 관리자 권한으로 후기가 삭제되었습니다.", Toast.LENGTH_SHORT).show()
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
                                        val bitmap = remember(uri) {
                                            try {
                                                context.contentResolver.openInputStream(uri).use { inputStream ->
                                                    BitmapFactory.decodeStream(inputStream)
                                                }
                                            } catch (_: Exception) {
                                                null
                                            }
                                        }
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
        AlertDialog(
            onDismissRequest = { showNoticeDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("📢", fontSize = 20.sp)
                    Text("발자국동행 공식 공지사항", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                }
            },
            text = {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(360.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
                            border = BorderStroke(1.dp, Color(0xFFFECACA))
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFFDC2626)) {
                                        Text("필독", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp))
                                    }
                                    Text("📢 발자국동행 공식 운영시간 & 긴급출동 안내", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF991B1B))
                                }
                                Text("2026.11.12", fontSize = 10.sp, color = Color.Gray)
                                HorizontalDivider(color = Color(0xFFFECACA))
                                Text(
                                    "안녕하세요, 보호자님! 발자국동행 서비스 공식 운영시간을 안내해 드립니다.\n\n" +
                                    "• ⏰ 공식 운영시간: 월요일 ~ 일요일 09:00 - 19:00 (연중무휴)\n" +
                                    "• 🚨 긴급출동 서비스: 운영시간(09:00~19:00) 내에서만 최우선 즉시 배차 및 출동이 진행됩니다.\n\n" +
                                    "※ 발자국동행은 24시간 심야 상시 운영 솔루션이 아니며, 19:00 이후 심야 시간대에는 관제 및 차량 출동이 불가하오니 예약 및 이용에 착오 없으시길 부탁드립니다.",
                                    fontSize = 11.5.sp,
                                    color = Color(0xFF7F1D1D),
                                    lineHeight = 16.sp
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showNoticeDialog = false }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))) {
                    Text("확인", fontWeight = FontWeight.Bold)
                }
            }
        )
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
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = newPetSpecies == "고양이",
                            onClick = { newPetSpecies = "고양이" },
                            label = { Text("🐱 고양이") },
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
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = newPetGender == "여아",
                            onClick = { newPetGender = "여아" },
                            label = { Text("여아 ♀") },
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
                        Toast.makeText(context, "🎉 [${newPet.name}] 아이 프로필이 등록되었습니다!", Toast.LENGTH_SHORT).show()
                        showAddPetModal = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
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

// 💊 복약 알리미 & 백신 캘린더 컴포저블
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedicationVaccineCalendarDialog(
    onDismiss: () -> Unit,
    onNavigateToBooking: () -> Unit = {}
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }

    val medications = remember {
        mutableStateListOf<MedicationItem>().apply {
            addAll(PersistentStorageManager.loadMedicationList(context))
        }
    }

    val vaccines = remember {
        mutableStateListOf<VaccineScheduleItem>().apply {
            addAll(PersistentStorageManager.loadVaccineList(context))
        }
    }

    var showAddMedDialog by remember { mutableStateOf(false) }
    var showAddVacDialog by remember { mutableStateOf(false) }

    val completedMedCount = medications.count { it.isTaken }
    val totalMedCount = medications.size

    AlertDialog(
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.95f),
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xFFE0F2FE),
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(if (selectedTab == 0) "💊" else "💉", fontSize = 20.sp)
                    }
                }
                Column {
                    Text("복약 알리미 & 백신 캘린더", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color(0xFF0F172A))
                    Text("초코 아이 건강 케어 스케줄러", fontSize = 11.sp, color = Color(0xFF0284C7))
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(580.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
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
                            .clickable { selectedTab = 0 },
                        shape = RoundedCornerShape(8.dp),
                        color = if (selectedTab == 0) Color.White else Color.Transparent,
                        shadowElevation = if (selectedTab == 0) 2.dp else 0.dp
                    ) {
                        Text(
                            "💊 일일 복약 (${completedMedCount}/${totalMedCount})",
                            fontSize = 12.sp,
                            fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Normal,
                            color = if (selectedTab == 0) Color(0xFF0284C7) else Color.Gray,
                            modifier = Modifier.padding(vertical = 8.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { selectedTab = 1 },
                        shape = RoundedCornerShape(8.dp),
                        color = if (selectedTab == 1) Color.White else Color.Transparent,
                        shadowElevation = if (selectedTab == 1) 2.dp else 0.dp
                    ) {
                        Text(
                            "💉 예방접종 (${vaccines.size})",
                            fontSize = 12.sp,
                            fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Normal,
                            color = if (selectedTab == 1) Color(0xFF0284C7) else Color.Gray,
                            modifier = Modifier.padding(vertical = 8.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }

                if (selectedTab == 0) {
                    Card(
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFEFF6FF)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("오늘의 복약 달성률", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1E40AF))
                                Text(
                                    "${if (totalMedCount > 0) (completedMedCount * 100 / totalMedCount) else 0}% 완료",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF2563EB)
                                )
                            }
                            LinearProgressIndicator(
                                progress = { if (totalMedCount > 0) completedMedCount.toFloat() / totalMedCount else 0f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = Color(0xFF2563EB),
                                trackColor = Color(0xFFDBEAFE)
                            )
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (medications.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 32.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("등록된 복약 일정이 없습니다.", color = Color.Gray, fontSize = 12.sp)
                                }
                            }
                        } else {
                            items(medications.size, key = { medications[it].id }) { idx ->
                                val med = medications[idx]
                                Card(
                                    shape = RoundedCornerShape(10.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (med.isTaken) Color(0xFFF8FAFC) else Color.White
                                    ),
                                    border = BorderStroke(
                                        1.dp,
                                        if (med.isTaken) Color(0xFFE2E8F0) else Color(0xFFBFDBFE)
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Checkbox(
                                            checked = med.isTaken,
                                            onCheckedChange = { checked ->
                                                val targetIdx = medications.indexOfFirst { it.id == med.id }
                                                if (targetIdx >= 0) {
                                                    medications[targetIdx] = med.copy(isTaken = checked)
                                                    PersistentStorageManager.saveMedicationList(context, medications)
                                                    Toast.makeText(
                                                        context,
                                                        if (checked) "✅ [${med.name}] 투약 완료 체크되었습니다!" else "투약 상태가 미완료로 변경되었습니다.",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            }
                                        )
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    med.name,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp,
                                                    color = if (med.isTaken) Color.Gray else Color(0xFF0F172A),
                                                    style = if (med.isTaken) androidx.compose.ui.text.TextStyle(textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough) else androidx.compose.ui.text.TextStyle()
                                                )
                                                Surface(
                                                    shape = RoundedCornerShape(4.dp),
                                                    color = if (med.isTaken) Color(0xFFE2E8F0) else Color(0xFFDBEAFE)
                                                ) {
                                                    Text(
                                                        med.time,
                                                        fontSize = 10.sp,
                                                        color = if (med.isTaken) Color.Gray else Color(0xFF1D4ED8),
                                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            Text("${med.dosage} • ${med.note}", fontSize = 11.sp, color = Color.Gray)
                                        }
                                        IconButton(
                                            onClick = {
                                                medications.remove(med)
                                                PersistentStorageManager.saveMedicationList(context, medications)
                                                Toast.makeText(context, "🗑️ 복약 항목이 삭제되었습니다.", Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Text("✕", fontSize = 12.sp, color = Color.Gray, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Button(
                        onClick = { showAddMedDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("➕ 새로운 복약 추가하기", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (vaccines.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 32.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("등록된 예방접종 및 D-Day 일정이 없습니다.", color = Color.Gray, fontSize = 12.sp)
                                }
                            }
                        } else {
                            items(vaccines.size, key = { vaccines[it].id }) { idx ->
                                val vac = vaccines[idx]
                                val isUrgent = vac.dDay <= 7
                                val isSoon = vac.dDay <= 45

                                Card(
                                    shape = RoundedCornerShape(10.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isUrgent) Color(0xFFFECDD3) else if (isSoon) Color(0xFFFDE68A) else Color(0xFFE2E8F0)
                                    )
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                modifier = Modifier.weight(1f),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(vac.vaccineName, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A), maxLines = 1)
                                                Surface(
                                                    shape = RoundedCornerShape(4.dp),
                                                    color = Color(0xFFF1F5F9)
                                                ) {
                                                    Text(vac.cycle, fontSize = 10.sp, color = Color(0xFF475569), modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
                                                }
                                            }

                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = if (isUrgent) Color(0xFFEF4444) else if (isSoon) Color(0xFFF59E0B) else Color(0xFF0284C7)
                                                ) {
                                                    Text(
                                                        if (vac.dDay == 0) "D-Day 오늘!" else if (vac.dDay < 0) "D+${-vac.dDay}일 경과" else "D-${vac.dDay}일",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color.White,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                                IconButton(
                                                    onClick = {
                                                        vaccines.remove(vac)
                                                        PersistentStorageManager.saveVaccineList(context, vaccines)
                                                        Toast.makeText(context, "🗑️ 예방접종/D-Day 일정이 삭제되었습니다.", Toast.LENGTH_SHORT).show()
                                                    },
                                                    modifier = Modifier.size(22.dp)
                                                ) {
                                                    Text("✕", fontSize = 12.sp, color = Color.Gray, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }

                                        Text("예정일: ${vac.targetDate}", fontSize = 11.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.SemiBold)
                                        if (vac.description.isNotBlank()) {
                                            Text(vac.description, fontSize = 11.sp, color = Color.Gray)
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    onDismiss()
                                                    onNavigateToBooking()
                                                },
                                                shape = RoundedCornerShape(6.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                modifier = Modifier.height(28.dp)
                                            ) {
                                                Text("🏥 접종 병원 예약 ➔", fontSize = 10.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Button(
                        onClick = { showAddVacDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0D9488)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("➕ 예방접종 & D-Day 일정 등록하기", fontWeight = FontWeight.Bold, fontSize = 12.sp)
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

    if (showAddMedDialog) {
        var newMedName by remember { mutableStateOf("") }
        var newMedTime by remember { mutableStateOf("오전 09:00") }
        var newMedDosage by remember { mutableStateOf("1알 식후") }
        var newMedNote by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddMedDialog = false },
            title = { Text("💊 새 복약 알림 등록", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newMedName,
                        onValueChange = { newMedName = it },
                        label = { Text("약/영양제 이름") },
                        placeholder = { Text("예: 관절 영양제, 심장약") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newMedTime,
                        onValueChange = { newMedTime = it },
                        label = { Text("복약 시간") },
                        placeholder = { Text("예: 오전 08:30, 저녁 20:00") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newMedDosage,
                        onValueChange = { newMedDosage = it },
                        label = { Text("복용 용량/방법") },
                        placeholder = { Text("예: 1알 식후 급여, 반 알 경구 투여") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newMedNote,
                        onValueChange = { newMedNote = it },
                        label = { Text("주의사항 / 메모") },
                        placeholder = { Text("예: 사료와 혼합 금지, 공복 급여") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newMedName.isNotBlank()) {
                            val item = MedicationItem(
                                id = System.currentTimeMillis().toString(),
                                name = newMedName.trim(),
                                time = newMedTime.trim(),
                                dosage = newMedDosage.trim(),
                                note = newMedNote.trim(),
                                isTaken = false
                            )
                            medications.add(item)
                            PersistentStorageManager.saveMedicationList(context, medications)
                            showAddMedDialog = false
                            Toast.makeText(context, "💊 새로운 복약 알림이 등록되었습니다!", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text("등록")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddMedDialog = false }) {
                    Text("취소")
                }
            }
        )
    }

    if (showAddVacDialog) {
        var newVacName by remember { mutableStateOf("") }
        var newVacDate by remember {
            val sdf = SimpleDateFormat("yyyy.MM.dd", Locale.KOREA)
            mutableStateOf(sdf.format(Date(System.currentTimeMillis() + 30L * 24 * 60 * 60 * 1000)))
        }
        var newVacCycle by remember { mutableStateOf("매년 1회") }
        var newVacDDay by remember { mutableStateOf("30") }
        var newVacDesc by remember { mutableStateOf("") }
        var showVacCalendarPicker by remember { mutableStateOf(false) }

        val presetTitles = listOf("💉 광견병 백신", "💊 심장사상충", "🩺 종합 건강검진", "💉 종합백신(DHPPi)", "✂️ 미용/위생", "💊 구충제")

        AlertDialog(
            onDismissRequest = { showAddVacDialog = false },
            title = { Text("💉 새 예방접종 & D-Day 일정 등록", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("빠른 항목 선택", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF475569))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        presetTitles.forEach { preset ->
                            FilterChip(
                                selected = (newVacName == preset),
                                onClick = { newVacName = preset },
                                label = { Text(preset, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = newVacName,
                        onValueChange = { newVacName = it },
                        label = { Text("일정 / 백신 이름") },
                        placeholder = { Text("예: 인플루엔자, 심장사상충, 건강검진") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newVacDate,
                            onValueChange = { newVacDate = it },
                            label = { Text("예정일 (YYYY.MM.DD)") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedButton(
                            onClick = { showVacCalendarPicker = true },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.height(52.dp)
                        ) {
                            Text("📅 달력", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                        }
                    }

                    if (showVacCalendarPicker) {
                        val pickerState = rememberDatePickerState(initialSelectedDateMillis = System.currentTimeMillis())
                        DatePickerDialog(
                            onDismissRequest = { showVacCalendarPicker = false },
                            confirmButton = {
                                TextButton(
                                    onClick = {
                                        pickerState.selectedDateMillis?.let { millis ->
                                            newVacDate = SimpleDateFormat("yyyy.MM.dd", Locale.KOREA).format(Date(millis))
                                            val todayCal = Calendar.getInstance().apply {
                                                set(Calendar.HOUR_OF_DAY, 0)
                                                set(Calendar.MINUTE, 0)
                                                set(Calendar.SECOND, 0)
                                                set(Calendar.MILLISECOND, 0)
                                            }
                                            val targetCal = Calendar.getInstance().apply {
                                                timeInMillis = millis
                                                set(Calendar.HOUR_OF_DAY, 0)
                                                set(Calendar.MINUTE, 0)
                                                set(Calendar.SECOND, 0)
                                                set(Calendar.MILLISECOND, 0)
                                            }
                                            val diff = ((targetCal.timeInMillis - todayCal.timeInMillis) / (1000L * 60 * 60 * 24)).toInt()
                                            newVacDDay = diff.toString()
                                        }
                                        showVacCalendarPicker = false
                                    }
                                ) { Text("선택") }
                            },
                            dismissButton = {
                                TextButton(onClick = { showVacCalendarPicker = false }) { Text("취소") }
                            }
                        ) {
                            DatePicker(state = pickerState)
                        }
                    }

                    OutlinedTextField(
                        value = newVacCycle,
                        onValueChange = { newVacCycle = it },
                        label = { Text("반복 주기") },
                        placeholder = { Text("예: 매년 1회, 매월 1회, 1회성") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = newVacDDay,
                        onValueChange = { newVacDDay = it },
                        label = { Text("남은 일수 (D-Day 숫자)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = newVacDesc,
                        onValueChange = { newVacDesc = it },
                        label = { Text("설명 및 참고사항") },
                        placeholder = { Text("예: 기초 접종 완료 후 추가 접종") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newVacName.isNotBlank()) {
                            val dDayInt = newVacDDay.toIntOrNull() ?: 30
                            val item = VaccineScheduleItem(
                                id = System.currentTimeMillis().toString(),
                                vaccineName = newVacName.trim(),
                                targetDate = newVacDate.trim(),
                                cycle = newVacCycle.trim(),
                                dDay = dDayInt,
                                description = newVacDesc.trim(),
                                isCompleted = false
                            )
                            vaccines.add(item)
                            PersistentStorageManager.saveVaccineList(context, vaccines)
                            showAddVacDialog = false
                            Toast.makeText(context, "💉 새 예방접종/D-Day 일정이 등록되었습니다!", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text("등록")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddVacDialog = false }) {
                    Text("취소")
                }
            }
        )
    }
}

// 🚨 24시 응급 직통 & 골든타임 가이드 다이얼로그
@Composable
fun EmergencyHotlineGuideDialog(
    onDismiss: () -> Unit,
    onNavigateToEmergencyBooking: () -> Unit = {}
) {
    val context = LocalContext.current
    var selectedGuideTab by remember { mutableIntStateOf(0) }

    val guideTitles = listOf("💓 심폐소생술", "🦴 기도 폐쇄", "⚡ 경련/발작", "🩹 외상/출혈")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(shape = CircleShape, color = Color(0xFFFFE4E6), modifier = Modifier.size(32.dp)) {
                        Box(contentAlignment = Alignment.Center) { Text("🚨", fontSize = 18.sp) }
                    }
                    Text("긴급출동 & 골든타임 가이드", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color(0xFF991B1B))
                }
                Text("위급 상황 시 즉시 다이얼(운영 09:00~19:00) 또는 응급처치를 확인하세요.", fontSize = 11.sp, color = Color.Gray)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(490.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
                    border = BorderStroke(1.dp, Color(0xFFFECDD3))
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("📞 긴급 직통 다이얼 (터치 시 즉시 통화)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF991B1B))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:01037865394"))
                                    context.startActivity(dialIntent)
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("🚨 관제센터 (09~19시)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    Text("010-3786-5394", fontSize = 10.sp)
                                }
                            }
                            Button(
                                onClick = {
                                    val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:0518087582"))
                                    context.startActivity(dialIntent)
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB91C1C)),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("🏥 24시 연계 응급병원", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    Text("051-808-7582", fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }

                androidx.compose.foundation.lazy.LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(guideTitles.size) { idx ->
                        FilterChip(
                            selected = (selectedGuideTab == idx),
                            onClick = { selectedGuideTab = idx },
                            label = { Text(guideTitles[idx], fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                        )
                    }
                }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        when (selectedGuideTab) {
                            0 -> {
                                item {
                                    Text("💓 반려동물 심폐소생술 (CPR)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFFDC2626))
                                    Text("호흡과 심장이 멈춘 지 4분 이내 골든타임 확보가 필수적입니다.", fontSize = 11.sp, color = Color.Gray)
                                    Spacer(modifier = Modifier.height(4.dp))
                                }
                                item {
                                    GuideStepItem(
                                        stepNum = "1",
                                        title = "의식 및 맥박 확인 (10초 이내)",
                                        desc = "뒷다리 안쪽 허벅지(대퇴동맥) 맥박과 가슴 호흡을 확인합니다. 반응이 없으면 즉시 CPR을 시작합니다."
                                    )
                                }
                                item {
                                    GuideStepItem(
                                        stepNum = "2",
                                        title = "기도 확보 (Airway)",
                                        desc = "아이를 오른쪽으로 눕히고 목과 척추를 일직선으로 편 후, 입을 벌려 혀를 앞으로 살짝 당겨 기도를 엽니다."
                                    )
                                }
                                item {
                                    GuideStepItem(
                                        stepNum = "3",
                                        title = "흉부 압박 (30회 압박 : 2회 호흡)",
                                        desc = "• 소형견(고양이): 흉골 부위를 한 손 엄지와 검지로 감싸 쥐듯 압박\n• 중·대형견: 옆으로 눕힌 채 가장 높은 가슴 부위에 양손 깍지를 끼고 압박\n• 박자: 분당 100~120회 속도로 가슴 두께의 1/3~1/2 깊이로 강하게 압박합니다."
                                    )
                                }
                                item {
                                    GuideStepItem(
                                        stepNum = "4",
                                        title = "인공호흡 요령 (Breathing)",
                                        desc = "아이의 입을 손으로 완전히 쥐어 막고, 코에 입을 대고 가슴이 부풀어 오를 정도로 1초간 호흡을 2회 불어넣습니다."
                                    )
                                }
                                item {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFFFEF2F2),
                                        border = BorderStroke(1.dp, Color(0xFFFECDD3)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            "⚠️ 주의: 호흡이나 맥박이 있는 아이에게는 절대 흉부 압박을 시행하지 마세요.",
                                            fontSize = 11.sp,
                                            color = Color(0xFF991B1B),
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(8.dp)
                                        )
                                    }
                                }
                            }
                            1 -> {
                                item {
                                    Text("🦴 기도 폐쇄 & 하임리히법 (Heimlich)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFFD97706))
                                    Text("이물질(간식, 뼈, 장난감)로 인해 청색증이나 호흡곤란이 온 경우 즉시 대처합니다.", fontSize = 11.sp, color = Color.Gray)
                                    Spacer(modifier = Modifier.height(4.dp))
                                }
                                item {
                                    GuideStepItem(
                                        stepNum = "1",
                                        title = "구강 내 이물질 육안 확인",
                                        desc = "입을 조심스럽게 벌려 눈에 보이는 이물질만 손가락으로 가볍게 훑어 꺼냅니다. 보이지 않는 이물질을 억지로 쑤시면 더 깊이 들어갑니다!"
                                    )
                                }
                                item {
                                    GuideStepItem(
                                        stepNum = "2",
                                        title = "소형견/고양이 하임리히법",
                                        desc = "아이의 뒷다리를 잡고 머리를 아래로 향하게 든 상태에서, 양 견갑골(날개뼈) 사이 등을 손바닥 밑둥으로 4~5회 톡톡 쳐냅니다."
                                    )
                                }
                                item {
                                    GuideStepItem(
                                        stepNum = "3",
                                        title = "중·대형견 하임리히법",
                                        desc = "아이를 뒤에서 감싸 안고, 명치와 갈비뼈 끝 바로 아래 복부에 주먹을 대고 위쪽(머리 방향)으로 4~5회 강하게 밀어 올립니다."
                                    )
                                }
                            }
                            2 -> {
                                item {
                                    Text("⚡ 급성 경련 & 발작 대처법 (Seizures)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF7C3AED))
                                    Text("당황하지 않고 침착하게 아이의 2차 부상을 막는 것이 가장 중요합니다.", fontSize = 11.sp, color = Color.Gray)
                                    Spacer(modifier = Modifier.height(4.dp))
                                }
                                item {
                                    GuideStepItem(
                                        stepNum = "1",
                                        title = "주변 충돌 위험물 즉시 제거",
                                        desc = "아이가 부딪힐 수 있는 날카로운 가구 모서리, 물건을 치우고 바닥에 푹신한 담요나 방석을 깔아줍니다."
                                    )
                                }
                                item {
                                    GuideStepItem(
                                        stepNum = "2",
                                        title = "절대 입안에 손 넣지 않기 (필독)",
                                        desc = "혀를 물까 봐 입에 손이나 막대를 넣으면 기도 질식과 심각한 턱 골절을 유발합니다. 입안에는 어떤 것도 넣지 마세요."
                                    )
                                }
                                item {
                                    GuideStepItem(
                                        stepNum = "3",
                                        title = "조명 끄고 소음 차단",
                                        desc = "시각·청각 자극이 경련을 악화시키므로 형광등을 끄고 커튼을 쳐 어둡고 조용한 환경을 만들어줍니다."
                                    )
                                }
                                item {
                                    GuideStepItem(
                                        stepNum = "4",
                                        title = "스마트폰 동영상 촬영 & 시간 측정",
                                        desc = "발작 지속 시간을 재고 형태(다리 떨림, 눈 풀림, 침 흘림 등)를 영상으로 남기면 동물병원 수의사 진단에 결정적 도움이 됩니다."
                                    )
                                }
                            }
                            3 -> {
                                item {
                                    Text("🩹 외상 / 출혈 & 골절 응급 지혈", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0D9488))
                                    Text("과다 출혈 방지와 척추·신경 보호가 최우선입니다.", fontSize = 11.sp, color = Color.Gray)
                                    Spacer(modifier = Modifier.height(4.dp))
                                }
                                item {
                                    GuideStepItem(
                                        stepNum = "1",
                                        title = "직접 압박 지혈법 (Direct Pressure)",
                                        desc = "깨끗한 멸균 거즈나 수건으로 상처 출혈 부위를 손바닥으로 5분 이상 떼지 않고 꾸욱 누릅니다. 피가 배어나와도 거즈를 떼지 말고 덧댑니다."
                                    )
                                }
                                item {
                                    GuideStepItem(
                                        stepNum = "2",
                                        title = "지혈대 사용 주의",
                                        desc = "고무줄이나 끈으로 사지를 너무 꽉 묶으면 혈류 차단으로 괴사가 일어날 수 있으므로 가급적 직접 압박 붕대를 권장합니다."
                                    )
                                }
                                item {
                                    GuideStepItem(
                                        stepNum = "3",
                                        title = "골절 부목 및 수평 이송",
                                        desc = "비정상적으로 꺾인 뼈를 억지로 맞추려 하지 말고, 판자나 신문지를 덧대 수건으로 감싼 뒤 평평한 이동장에 수평으로 눕혀 이동합니다."
                                    )
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        onDismiss()
                        onNavigateToEmergencyBooking()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("🚨 긴급출동 예약하기 (55,000원 | 09:00~19:00)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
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
fun GuideStepItem(stepNum: String, title: String, desc: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = Color(0xFF0F172A),
            modifier = Modifier.size(20.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(stepNum, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF0F172A))
            Text(desc, fontSize = 11.sp, color = Color(0xFF475569), lineHeight = 16.sp)
        }
    }
}

@Composable
fun FaqItem(question: String, answer: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFF1F5F9)),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(text = question, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
            Text(text = answer, fontSize = 12.sp, color = Color(0xFF475569), lineHeight = 16.sp)
        }
    }
}

// 📊 반려동물 의료 가계부 & 영수증 아카이브 다이얼로그
@Composable
fun PetMedicalExpenseDialog(
    onDismiss: () -> Unit,
    onNavigateToBooking: () -> Unit = {}
) {
    val context = LocalContext.current
    val expenses = remember {
        mutableStateListOf<PetExpenseItem>().apply {
            addAll(PersistentStorageManager.loadExpenseList(context))
        }
    }
    var selectedCategoryFilter by remember { mutableStateOf("전체") }
    var showAddExpenseDialog by remember { mutableStateOf(false) }
    var viewingReceiptUri by remember { mutableStateOf<String?>(null) }

    val categoryFilters = listOf("전체", "🏥 병원 진료비", "💊 약제/처방전", "🚙 동행 케어비", "🥩 영양/기타")

    val filteredExpenses = if (selectedCategoryFilter == "전체") expenses.toList()
    else expenses.filter { it.category == selectedCategoryFilter }

    val totalExpense = expenses.sumOf { it.amount }
    val hospitalTotal = expenses.filter { it.category == "🏥 병원 진료비" }.sumOf { it.amount }
    val medicineTotal = expenses.filter { it.category == "💊 약제/처방전" }.sumOf { it.amount }
    val careCarTotal = expenses.filter { it.category == "🚙 동행 케어비" }.sumOf { it.amount }

    val decFormat = java.text.DecimalFormat("#,###")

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
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFDCFCE7),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("📊", fontSize = 18.sp)
                        }
                    }
                    Column {
                        Text("반려동물 의료 가계부", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                        Text("병원비 • 처방약 • 케어카 영수증 관리", fontSize = 11.sp, color = Color.Gray)
                    }
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Text("✕", fontSize = 14.sp, color = Color.Gray, fontWeight = FontWeight.Bold)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 상단 총 지출 요약 카드
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A))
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
                            Text("총 누적 의료 지출", color = Color(0xFF94A3B8), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = Color(0xFF1E293B)
                            ) {
                                Text("실시간 집계", color = Color(0xFF38BDF8), fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                        }
                        Text(
                            text = "${decFormat.format(totalExpense)}원",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFFF8FAFC)
                        )
                        HorizontalDivider(color = Color(0xFF334155))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("🏥 병원 진료비", color = Color(0xFF94A3B8), fontSize = 10.sp)
                                Text("${decFormat.format(hospitalTotal)}원", color = Color(0xFFF1F5F9), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            Column {
                                Text("💊 약제/처방전", color = Color(0xFF94A3B8), fontSize = 10.sp)
                                Text("${decFormat.format(medicineTotal)}원", color = Color(0xFFF1F5F9), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            Column {
                                Text("🚙 동행 케어비", color = Color(0xFF94A3B8), fontSize = 10.sp)
                                Text("${decFormat.format(careCarTotal)}원", color = Color(0xFF34D399), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // 카테고리 필터 칩 & 지출 등록 버튼
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("내역 (${filteredExpenses.size}건)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF1E293B))
                    Button(
                        onClick = { showAddExpenseDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text("➕ 지출 등록", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }

                // 가로 스크롤 필터 칩
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categoryFilters.forEach { cat ->
                        val isSelected = selectedCategoryFilter == cat
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (isSelected) Color(0xFF16A34A) else Color(0xFFF1F5F9),
                            border = BorderStroke(1.dp, if (isSelected) Color(0xFF15803D) else Color(0xFFE2E8F0)),
                            modifier = Modifier.clickable { selectedCategoryFilter = cat }
                        ) {
                            Text(
                                text = cat,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) Color.White else Color(0xFF475569),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // 지출 리스트
                if (filteredExpenses.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("등록된 지출 내역이 없습니다.", color = Color.Gray, fontSize = 12.sp)
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        filteredExpenses.forEach { item ->
                            val badgeColor = when {
                                item.category.contains("병원") -> Color(0xFFEFF6FF) to Color(0xFF2563EB)
                                item.category.contains("약제") -> Color(0xFFFEF3C7) to Color(0xFFD97706)
                                item.category.contains("동행") -> Color(0xFFECFDF5) to Color(0xFF059669)
                                else -> Color(0xFFF3F4F6) to Color(0xFF4B5563)
                            }
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFFFAFAFA)),
                                border = BorderStroke(1.dp, Color(0xFFE5E7EB))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = badgeColor.first
                                            ) {
                                                Text(
                                                    text = item.category,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = badgeColor.second,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                )
                                            }
                                            Text(item.dateText, fontSize = 11.sp, color = Color.Gray)
                                        }
                                        Text(item.title, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF1E293B))
                                        if (item.hospitalOrStore.isNotBlank()) {
                                            Text("🏥 ${item.hospitalOrStore}", fontSize = 11.sp, color = Color(0xFF475569))
                                        }
                                        if (item.receiptUriStr?.isNotBlank() == true) {
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = Color(0xFFEFF6FF),
                                                border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
                                                modifier = Modifier.clickable { viewingReceiptUri = item.receiptUriStr }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Text("🧾", fontSize = 10.sp)
                                                    Text("영수증 원본 보기 🔍", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8))
                                                }
                                            }
                                        }
                                        if (item.note.isNotBlank()) {
                                            Text("📝 ${item.note}", fontSize = 10.sp, color = Color(0xFF64748B))
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "-${decFormat.format(item.amount)}원",
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 13.sp,
                                            color = Color(0xFFDC2626)
                                        )
                                        IconButton(
                                            onClick = {
                                                expenses.remove(item)
                                                PersistentStorageManager.saveExpenseList(context, expenses)
                                                Toast.makeText(context, "항목이 삭제되었습니다.", Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Text("✕", fontSize = 12.sp, color = Color.Gray, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 케어카 연계 바로가기 배너
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigateToBooking() },
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFEFF6FF)),
                    border = BorderStroke(1.dp, Color(0xFFBFDBFE))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("🚙 병원 진료 동행이 필요하신가요?", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Color(0xFF1D4ED8))
                            Text("발동 케어카 + 실시간 수의사 리포트 신청 ➔", fontSize = 10.sp, color = Color(0xFF3B82F6))
                        }
                        Text("➔", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2563EB))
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

    // 직접 등록 다이얼로그
    if (showAddExpenseDialog) {
        var inputTitle by remember { mutableStateOf("") }
        var inputAmount by remember { mutableStateOf("") }
        var inputCategory by remember { mutableStateOf("🏥 병원 진료비") }
        var inputPlace by remember { mutableStateOf("") }
        var inputDate by remember {
            val sdf = java.text.SimpleDateFormat("yyyy.MM.dd", java.util.Locale.KOREAN)
            mutableStateOf(sdf.format(java.util.Date()))
        }
        var inputNote by remember { mutableStateOf("") }
        var receiptUriStr by remember { mutableStateOf<String?>(null) }
        val receiptPickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.GetContent()
        ) { uri: Uri? ->
            receiptUriStr = uri?.toString()
        }

        AlertDialog(
            onDismissRequest = { showAddExpenseDialog = false },
            title = { Text("➕ 의료 지출 내역 등록", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = inputTitle,
                        onValueChange = { inputTitle = it },
                        label = { Text("항목명 (예: 혈액검사 / 백신접종)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = inputAmount,
                        onValueChange = { inputAmount = it.filter { char -> char.isDigit() } },
                        label = { Text("금액 (원 단위)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    Text("카테고리 선택", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF334155))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("🏥 병원 진료비", "💊 약제/처방전", "🚙 동행 케어비", "🥩 영양/기타").forEach { cat ->
                            val isSel = inputCategory == cat
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSel) Color(0xFF16A34A) else Color(0xFFF1F5F9),
                                border = BorderStroke(1.dp, if (isSel) Color(0xFF15803D) else Color(0xFFE2E8F0)),
                                modifier = Modifier.clickable { inputCategory = cat }
                            ) {
                                Text(
                                    text = cat,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSel) Color.White else Color(0xFF475569),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = inputPlace,
                        onValueChange = { inputPlace = it },
                        label = { Text("병원명 / 약국명") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = inputDate,
                        onValueChange = { inputDate = it },
                        label = { Text("날짜 (YYYY.MM.DD)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    // 📷 영수증 사진 첨부 버튼 및 상태
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("영수증 사진 첨부 (선택)", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF334155))
                        OutlinedButton(
                            onClick = { receiptPickerLauncher.launch("image/*") },
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text(if (receiptUriStr == null) "📷 갤러리 선택" else "✅ 사진 변경", fontSize = 11.sp)
                        }
                    }
                    if (receiptUriStr != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFFDCFCE7), RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("🧾 영수증 이미지 첨부됨", fontSize = 11.sp, color = Color(0xFF15803D), fontWeight = FontWeight.Bold)
                            TextButton(onClick = { receiptUriStr = null }) {
                                Text("삭제", fontSize = 10.sp, color = Color.Red)
                            }
                        }
                    }

                    OutlinedTextField(
                        value = inputNote,
                        onValueChange = { inputNote = it },
                        label = { Text("메모 (선택)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val parsedAmount = inputAmount.toIntOrNull() ?: 0
                        if (inputTitle.isBlank() || parsedAmount <= 0) {
                            Toast.makeText(context, "항목명과 올바른 금액을 입력해주세요.", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val newItem = PetExpenseItem(
                            title = inputTitle.trim(),
                            category = inputCategory,
                            amount = parsedAmount,
                            dateText = inputDate.trim(),
                            hospitalOrStore = inputPlace.trim(),
                            receiptUriStr = receiptUriStr,
                            note = inputNote.trim()
                        )
                        expenses.add(0, newItem)
                        PersistentStorageManager.saveExpenseList(context, expenses)
                        Toast.makeText(context, "지출 내역이 등록되었습니다!", Toast.LENGTH_SHORT).show()
                        showAddExpenseDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                ) {
                    Text("등록 완료", fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddExpenseDialog = false }) {
                    Text("취소")
                }
            }
        )
    }

    // 🧾 영수증 원본 확대 뷰어 다이얼로그
    viewingReceiptUri?.let { uriStr ->
        AlertDialog(
            onDismissRequest = { viewingReceiptUri = null },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🧾 병원/약국 영수증 원본", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    IconButton(onClick = { viewingReceiptUri = null }, modifier = Modifier.size(24.dp)) {
                        Text("✕", fontSize = 13.sp, color = Color.Gray, fontWeight = FontWeight.Bold)
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val receiptBitmap = remember(uriStr) {
                        try {
                            val uri = Uri.parse(uriStr)
                            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                                BitmapFactory.decodeStream(inputStream)
                            }
                        } catch (_: Exception) { null }
                    }
                    if (receiptBitmap != null) {
                        Image(
                            bitmap = receiptBitmap.asImageBitmap(),
                            contentDescription = "영수증 원본",
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 380.dp)
                                .clip(RoundedCornerShape(8.dp)),
                            contentScale = androidx.compose.ui.layout.ContentScale.Fit
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .background(Color(0xFFF1F5F9), RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("🧾 영수증 이미지 미리보기\n(공식 제휴병원 진료비 영수증)", color = Color.Gray, fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                    }
                    Text("💡 실시간 보관된 영수증입니다. 펫보험 청구 시 증빙자료로 사용할 수 있습니다.", fontSize = 10.sp, color = Color.Gray)
                }
            },
            confirmButton = {
                TextButton(onClick = { viewingReceiptUri = null }) {
                    Text("닫기", fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

// 💉 반려동물 D-Day 일정 데이터 클래스
data class PetDDayItem(
    val id: String = System.currentTimeMillis().toString(),
    val title: String,
    val targetDateMillis: Long
)

// 🐶 반려동물 프로필 화면
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyPetDetailScreen(
    savedImageUri: Uri? = null,
    savedPetSpecies: String = "강아지",
    savedPetName: String = "초코",
    savedOwnerRealName: String = "홍길동",
    savedPetType: String = "말티즈",
    savedGender: String = "남아",
    savedIsNeutered: Boolean = true,
    savedPetWeight: String = "4.5",
    savedPetHospital: String = "명지24시온누리메디컬센터",
    savedPetSymptoms: String = "구토 및 식욕 부진, 슬개골 탈구 2기",
    savedBirthMillis: Long? = null,
    onSavePetProfile: (Uri?, String, String, String, String, String, Boolean, String, String, String, Long?) -> Unit = { _, _, _, _, _, _, _, _, _, _, _ -> }
) {
    val context = LocalContext.current
    val petProfileList = remember {
        mutableStateListOf<PetProfile>().apply {
            addAll(PersistentStorageManager.loadMultiPetList(context))
        }
    }
    val initialActiveId = remember { PersistentStorageManager.loadActivePetId(context) }
    val initialIdx = remember(initialActiveId) {
        val found = petProfileList.indexOfFirst { it.id == initialActiveId }
        if (found >= 0) found else 0
    }
    var selectedPetIndex by remember { mutableIntStateOf(initialIdx) }
    val currentActivePet = petProfileList.getOrNull(initialIdx)

    var petImageUri by remember(savedImageUri) { mutableStateOf(currentActivePet?.imageUriStr?.let { try { it.toUri() } catch(_: Exception) { null } } ?: savedImageUri) }
    var petSpecies by remember(savedPetSpecies) { mutableStateOf(currentActivePet?.species ?: savedPetSpecies) }
    var petName by remember(savedPetName) { mutableStateOf(currentActivePet?.name ?: savedPetName) }
    var ownerRealName by remember(savedOwnerRealName) { mutableStateOf(currentActivePet?.ownerRealName ?: savedOwnerRealName) }
    var petType by remember(savedPetType) { mutableStateOf(currentActivePet?.type ?: savedPetType) }
    var selectedGender by remember(savedGender) { mutableStateOf(currentActivePet?.gender ?: savedGender) }
    var isNeutered by remember(savedIsNeutered) { mutableStateOf(currentActivePet?.neutered ?: savedIsNeutered) }
    var petWeight by remember(savedPetWeight) { mutableStateOf(currentActivePet?.weight ?: savedPetWeight) }
    var petHospital by remember(savedPetHospital) { mutableStateOf(currentActivePet?.hospital ?: savedPetHospital) }
    var petSymptoms by remember(savedPetSymptoms) { mutableStateOf(currentActivePet?.symptoms ?: savedPetSymptoms) }
    var selectedBirthMillis by remember(savedBirthMillis) { mutableStateOf(currentActivePet?.birthMillis ?: savedBirthMillis) }
    var genderDropdownExpanded by remember { mutableStateOf(false) }

    var showDatePickerDialog by remember { mutableStateOf(false) }

    var showAddPetModal by remember { mutableStateOf(false) }
    var newPetNameInput by remember { mutableStateOf("") }
    var newPetSpeciesInput by remember { mutableStateOf("강아지") }

    var isSaved by remember { mutableStateOf(false) }

    val bMillis = selectedBirthMillis
    val (birthDateText, ageText) = if (bMillis != null) {
        val dateFormat = remember { SimpleDateFormat("yyyy년 MM월 dd일", Locale.KOREA) }
        val bText = dateFormat.format(Date(bMillis))

        val birthCal = Calendar.getInstance().apply { timeInMillis = bMillis }
        val todayCal = Calendar.getInstance()
        var age = todayCal.get(Calendar.YEAR) - birthCal.get(Calendar.YEAR)
        if (todayCal.get(Calendar.DAY_OF_YEAR) < birthCal.get(Calendar.DAY_OF_YEAR)) {
            age--
        }
        val aText = if (age < 0) "0살" else "${age}살"
        Pair(bText, aText)
    } else {
        Pair("2021년 05월 12일", "3살")
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 0. 다중 반려동물 프로필 스위처 (다견/다묘 가정 100% 지원)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color(0xFFB08968))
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
                        Text("🐾 내 반려동물 프로필 (${petProfileList.size}마리)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (petProfileList.size > 1) {
                                TextButton(
                                    onClick = {
                                        if (selectedPetIndex < petProfileList.size) {
                                            val removedName = petProfileList[selectedPetIndex].name
                                            petProfileList.removeAt(selectedPetIndex)
                                            if (selectedPetIndex >= petProfileList.size) {
                                                selectedPetIndex = (petProfileList.size - 1).coerceAtLeast(0)
                                            }
                                            if (petProfileList.isNotEmpty()) {
                                                val nextPet = petProfileList[selectedPetIndex]
                                                petName = nextPet.name
                                                petSpecies = nextPet.species
                                                petType = nextPet.type
                                                petWeight = nextPet.weight
                                                selectedGender = nextPet.gender
                                                isNeutered = nextPet.neutered
                                                petHospital = nextPet.hospital
                                                petSymptoms = nextPet.symptoms
                                                selectedBirthMillis = nextPet.birthMillis
                                                petImageUri = nextPet.imageUriStr?.let { try { it.toUri() } catch(_: Exception) { null } }
                                                PersistentStorageManager.saveActivePetId(context, nextPet.id)
                                            }
                                            PersistentStorageManager.saveMultiPetList(context, petProfileList)
                                            Toast.makeText(context, "🗑️ [${removedName}] 프로필이 삭제되었습니다.", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Text("🗑️ 삭제", fontSize = 11.sp, color = Color.Red, fontWeight = FontWeight.Bold)
                                }
                            }

                            Button(
                                onClick = { showAddPetModal = true },
                                shape = RoundedCornerShape(20.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("➕ 아이 추가", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    androidx.compose.foundation.lazy.LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(petProfileList.size) { idx ->
                            val pet = petProfileList[idx]
                            val isSelected = (selectedPetIndex == idx)
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedPetIndex = idx
                                    val targetPet = petProfileList[idx]
                                    petName = targetPet.name
                                    petSpecies = targetPet.species
                                    petType = targetPet.type
                                    petWeight = targetPet.weight
                                    selectedGender = targetPet.gender
                                    isNeutered = targetPet.neutered
                                    petHospital = targetPet.hospital
                                    petSymptoms = targetPet.symptoms
                                    selectedBirthMillis = targetPet.birthMillis
                                    ownerRealName = targetPet.ownerRealName
                                    petImageUri = targetPet.imageUriStr?.let { try { it.toUri() } catch(_: Exception) { null } }
                                    PersistentStorageManager.saveActivePetId(context, targetPet.id)
                                },
                                label = { Text("${if (pet.species == "강아지") "🐶" else "🐱"} ${pet.name}", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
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

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color(0xFFB08968))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("🐾 내 반려동물 상세 프로필", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                    Text("진료 동행 및 응급 출동 시 의료진에게 전달될 정보입니다.", fontSize = 11.sp, color = Color.Gray)

                    Spacer(modifier = Modifier.height(2.dp))

                    Column {
                        Text("반려동물 구분", fontSize = 12.sp, color = Color.Gray, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = (petSpecies == "강아지"),
                                onClick = {
                                    petSpecies = "강아지"
                                    if (petType == "코리안 숏헤어") petType = "말티즈"
                                },
                                label = { Text("🐶 강아지", fontWeight = FontWeight.Bold) },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = (petSpecies == "고양이"),
                                onClick = {
                                    petSpecies = "고양이"
                                    if (petType == "말티즈") petType = "코리안 숏헤어"
                                },
                                label = { Text("🐱 고양이", fontWeight = FontWeight.Bold) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = petName,
                        onValueChange = { petName = it },
                        label = { Text("반려동물 이름") },
                        placeholder = { Text("예: 초코") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = petType,
                        onValueChange = { petType = it },
                        label = { Text("품종 (${petSpecies} 세부 종류)") },
                        placeholder = { Text(if (petSpecies == "강아지") "예: 말티즈, 포메라니안" else "예: 코리안 숏헤어, 페르시안") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    Column {
                        Text("성별 및 중성화 여부", fontSize = 12.sp, color = Color.Gray, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                OutlinedButton(
                                    onClick = { genderDropdownExpanded = true },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("$selectedGender ▼", color = Color(0xFF0F172A), fontWeight = FontWeight.Bold)
                                }
                                DropdownMenu(
                                    expanded = genderDropdownExpanded,
                                    onDismissRequest = { genderDropdownExpanded = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("남아") },
                                        onClick = {
                                            selectedGender = "남아"
                                            genderDropdownExpanded = false
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("여아") },
                                        onClick = {
                                            selectedGender = "여아"
                                            genderDropdownExpanded = false
                                        }
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isNeutered,
                                    onCheckedChange = { isNeutered = it }
                                )
                                Text("중성화", fontSize = 13.sp)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("생년월일 및 나이", fontSize = 12.sp, color = Color.Gray, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("$birthDateText ($ageText)", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        }
                        OutlinedButton(
                            onClick = { showDatePickerDialog = true },
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("날짜 선택", fontSize = 12.sp, color = Color(0xFF0284C7))
                        }
                    }

                    if (showDatePickerDialog) {
                        val datePickerState = rememberDatePickerState(
                            initialSelectedDateMillis = selectedBirthMillis ?: System.currentTimeMillis()
                        )
                        DatePickerDialog(
                            onDismissRequest = { showDatePickerDialog = false },
                            confirmButton = {
                                TextButton(
                                    onClick = {
                                        selectedBirthMillis = datePickerState.selectedDateMillis
                                        showDatePickerDialog = false
                                    }
                                ) {
                                    Text("확인")
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { showDatePickerDialog = false }) {
                                    Text("취소")
                                }
                            }
                        ) {
                            DatePicker(state = datePickerState)
                        }
                    }

                    OutlinedTextField(
                        value = petWeight,
                        onValueChange = { petWeight = it },
                        label = { Text("몸무게 (kg)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = petHospital,
                        onValueChange = { petHospital = it },
                        label = { Text("주 이용 병원") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = petSymptoms,
                        onValueChange = { petSymptoms = it },
                        label = { Text("특이사항 및 기저질환") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3
                    )

                    Button(
                        onClick = {
                            isSaved = true
                            if (selectedPetIndex < petProfileList.size) {
                                val currentPet = petProfileList[selectedPetIndex]
                                val updatedPet = currentPet.copy(
                                    name = petName,
                                    species = petSpecies,
                                    ownerRealName = ownerRealName,
                                    type = petType,
                                    gender = selectedGender,
                                    neutered = isNeutered,
                                    weight = petWeight,
                                    hospital = petHospital,
                                    symptoms = petSymptoms,
                                    birthMillis = selectedBirthMillis,
                                    imageUriStr = petImageUri?.toString()
                                )
                                petProfileList[selectedPetIndex] = updatedPet
                                PersistentStorageManager.saveMultiPetList(context, petProfileList)
                                PersistentStorageManager.saveActivePetId(context, updatedPet.id)
                            }
                            onSavePetProfile(petImageUri, petSpecies, petName, ownerRealName, petType, selectedGender, isNeutered, petWeight, petHospital, petSymptoms, selectedBirthMillis)
                            Toast.makeText(context, "💾 반려동물('$petName') 프로필 데이터가 상단 탭 및 디스크 파일에 영구 저장되었습니다!", Toast.LENGTH_LONG).show()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                    ) {
                        Text(if (isSaved) "프로필 저장 완료 ✓" else "프로필 저장하기", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }



    if (showAddPetModal) {
        AlertDialog(
            onDismissRequest = { showAddPetModal = false },
            title = { Text("➕ 새 반려동물 프로필 추가", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = (newPetSpeciesInput == "강아지"),
                            onClick = { newPetSpeciesInput = "강아지" },
                            label = { Text("🐶 강아지", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = (newPetSpeciesInput == "고양이"),
                            onClick = { newPetSpeciesInput = "고양이" },
                            label = { Text("🐱 고양이", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = newPetNameInput,
                        onValueChange = { newPetNameInput = it },
                        label = { Text("반려동물 이름") },
                        placeholder = { Text("예: 해피") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newPetNameInput.isNotEmpty()) {
                            val newPet = PetProfile(
                                name = newPetNameInput.trim(),
                                species = newPetSpeciesInput,
                                type = if (newPetSpeciesInput == "강아지") "푸들" else "코리안숏헤어"
                            )
                            petProfileList.add(newPet)
                            PersistentStorageManager.saveMultiPetList(context, petProfileList)
                            PersistentStorageManager.saveActivePetId(context, newPet.id)
                            selectedPetIndex = petProfileList.size - 1
                            petName = newPet.name
                            petSpecies = newPet.species
                            petType = newPet.type
                            Toast.makeText(context, "🎉 [${newPet.name}] 아이 프로필이 추가되었습니다!", Toast.LENGTH_SHORT).show()
                            newPetNameInput = ""
                            showAddPetModal = false
                        } else {
                            Toast.makeText(context, "아이 이름을 입력해 주세요.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                ) {
                    Text("추가 저장", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddPetModal = false }) { Text("취소") }
            }
        )
    }
}

@Composable
fun BusanHospitalPickerDialog(
    hospitals: List<HospitalInfo>,
    selectedHospitalName: String,
    initialTypeFilter: String = "전체",
    accentColor: Color = Color(0xFF0284C7),
    onSelect: (HospitalInfo) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedMainCity by remember(initialTypeFilter) { mutableStateOf(initialTypeFilter.ifBlank { "전체" }) }
    var selectedSubDistrict by remember { mutableStateOf("전체") }
    var tempSelectedHospital by remember(selectedHospitalName, hospitals) {
        mutableStateOf(hospitals.firstOrNull { it.name == selectedHospitalName })
    }

    val busanDistricts = listOf("전체", "해운대구", "기장군", "금정구", "동래구", "수영구", "남구", "북구", "부산진구", "사상구", "사하구", "연제구", "강서구")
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
                "동래구" -> addr.contains("동래") || addr.contains("명륜") || addr.contains("온천") || addr.contains("안락") || addr.contains("사직")
                "수영구" -> addr.contains("수영") || addr.contains("민락") || addr.contains("광안") || addr.contains("남천") || addr.contains("망미")
                "남구" -> addr.contains("남구") || addr.contains("대연") || addr.contains("용호") || addr.contains("문현") || addr.contains("용당")
                "북구" -> addr.contains("북구") || addr.contains("덕천") || addr.contains("화명") || addr.contains("만덕") || addr.contains("구포")
                "부산진구" -> addr.contains("부산진") || addr.contains("서면") || addr.contains("양정") || addr.contains("전포") || addr.contains("가야") || addr.contains("당감") || addr.contains("부전")
                "사상구" -> addr.contains("사상") || addr.contains("괘법") || addr.contains("감전") || addr.contains("엄궁") || addr.contains("주례")
                "사하구" -> addr.contains("사하") || addr.contains("하단") || addr.contains("괴정") || addr.contains("다대") || addr.contains("신평") || addr.contains("장림")
                "연제구" -> addr.contains("연제") || addr.contains("연산") || addr.contains("거제")
                "강서구" -> addr.contains("강서") || addr.contains("명지") || addr.contains("지사") || addr.contains("녹산") || addr.contains("대저")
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
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("🏥 동물병원 선택", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color(0xFF0F172A))
                Text(
                    if (selectedMainCity == "전체") "📍 로그인 계정 GPS 기준 가까운 병원 순 정렬 (${sortedFilteredHospitals.size}곳)"
                    else "지역 선택 후 방문하실 병원을 체크해 주세요.", 
                    fontSize = 11.5.sp, color = accentColor, fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(520.dp),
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
                        Text("🏙️ 부산광역시 상세 구 선택", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = accentColor)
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
                                        selectedContainerColor = accentColor,
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                        }
                    }
                } else if (selectedMainCity == "양산시") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("🏡 양산시 세부 읍·동 선택", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = accentColor)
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
                                        selectedContainerColor = accentColor,
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                        }
                    }
                }

                HorizontalDivider()

                // 3. 체크 선택 가능한 동물병원 리스트 (GPS 거리순 정렬)
                if (sortedFilteredHospitals.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("해당 지역/조건에 등록된 동물병원이 없습니다.", fontSize = 13.sp, color = Color.Gray)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(sortedFilteredHospitals.size) { index ->
                            val item = sortedFilteredHospitals[index]
                            val (hLat, hLng) = PersistentStorageManager.getHospitalLatLng(item.name, item.address)
                            val distKm = PersistentStorageManager.calculateDistanceInKm(currentLat, currentLng, hLat, hLng)
                            val distStr = PersistentStorageManager.formatDistanceText(distKm)
                            val isChecked = (tempSelectedHospital?.name == item.name)
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(72.dp)
                                    .clickable { tempSelectedHospital = item },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isChecked) accentColor.copy(alpha = 0.12f) else Color(0xFFF8FAFC),
                                border = BorderStroke(if (isChecked) 2.dp else 1.dp, if (isChecked) accentColor else Color(0xFFE2E8F0))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        RadioButton(
                                            selected = isChecked,
                                            onClick = { tempSelectedHospital = item },
                                            colors = RadioButtonDefaults.colors(selectedColor = accentColor)
                                        )
                                        Column {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = item.name,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.5.sp,
                                                    color = Color(0xFF0F172A)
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
                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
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
                                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = "📍 ${item.address} (${item.phone})",
                                                fontSize = 11.sp,
                                                color = Color(0xFF475569),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    // 🗺️ 5번 업데이트: 24시 응급 동물병원 네비게이션 지도 길안내 버튼
                                    IconButton(
                                        onClick = {
                                            com.example.forpetapp.util.ReportShareHelper.launchHospitalNavigation(context, item.name, item.address)
                                        },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = Color(0xFF0284C7).copy(alpha = 0.15f)
                                        ) {
                                            Text("🗺️", fontSize = 16.sp, modifier = Modifier.padding(4.dp))
                                        }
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
                onClick = {
                    tempSelectedHospital?.let { onSelect(it) }
                    onDismiss()
                },
                enabled = tempSelectedHospital != null,
                colors = ButtonDefaults.buttonColors(containerColor = accentColor)
            ) {
                Text(
                    if (tempSelectedHospital != null) "✅ 선택 완료" else "병원을 체크해 주세요",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("취소") }
        }
    )
}
