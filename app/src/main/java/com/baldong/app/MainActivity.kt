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

import com.baldong.app.ui.auth.LoginScreen
import com.baldong.app.ui.auth.SignUpScreen
import com.baldong.app.data.firebase.FirebaseSyncManager
import com.baldong.app.data.model.*
import com.baldong.app.service.BaldongFirebaseMessagingService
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

class MainActivity : ComponentActivity() {

    private var widgetBookingLaunchNonce by mutableIntStateOf(0)
    private var careCalendarLaunchNonce by mutableIntStateOf(0)
    private var deepLinkTrackingUrl by mutableStateOf<String?>(null)

    private fun extractTrackingDeepLink(incoming: Intent?): String? {
        val data = incoming?.data ?: return null
        val scheme = data.scheme?.lowercase(Locale.ROOT) ?: return null
        val host = data.host?.lowercase(Locale.ROOT) ?: return null
        val path = data.path?.lowercase(Locale.ROOT) ?: ""
        return if (scheme == "https" && (host == "baldong.com" || host == "www.baldong.com") && path.startsWith("/track")) {
            data.toString()
        } else {
            null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        if (intent?.getBooleanExtra(BaldongAppWidgetProvider.EXTRA_OPEN_BOOKING_TAB, false) == true) {
            widgetBookingLaunchNonce += 1
        }
        if (intent?.getBooleanExtra("open_care_calendar", false) == true) {
            careCalendarLaunchNonce += 1
        }
        extractTrackingDeepLink(intent)?.let { url ->
            deepLinkTrackingUrl = url
        }

        try {
            KakaoSdk.init(this, "a1f087e3d3c32d7724ebbcc750b89649")
        } catch (_: Exception) {}

        // 🛡️ Firebase Crashlytics 실시간 크래시 모니터링 초기화 및 컨텍스트 키 설정
        try {
            val crashlytics = com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance()
            crashlytics.setCrashlyticsCollectionEnabled(true)
            val savedUid = PersistentStorageManager.loadUserId(this)
            if (savedUid.isNotBlank()) {
                crashlytics.setUserId(savedUid)
            }
            crashlytics.setCustomKey("app_package", packageName)
            crashlytics.setCustomKey("sdk_int", android.os.Build.VERSION.SDK_INT)
        } catch (_: Exception) {}

        // 🔐 Firestore/Storage 보안 규칙 통과용 Firebase Auth 세션 보장 (미로그인 시 익명 세션 확보)
        try {
            val auth = com.google.firebase.auth.FirebaseAuth.getInstance()
            if (auth.currentUser == null) {
                auth.signInAnonymously()
            }
        } catch (_: Exception) {}

        // 🏥 186개 제휴 병원 원격 Firestore 실시간 동기화 시작 (오프라인 캐시 우선 + 실시간 패치)
        try {
            com.baldong.app.data.firebase.RemoteHospitalSyncManager.startListening(this)
        } catch (_: Exception) {}

        // 🔔 FCM 원격 푸시 토큰 취득 및 사용자 알림 ON/OFF 설정에 맞춘 토픽 구독 동기화
        try {
            val pushEnabled = getSharedPreferences("BaljagukAppDiskPrefs", MODE_PRIVATE)
                .getBoolean("push_notifications_enabled", true)
            val fcm = com.google.firebase.messaging.FirebaseMessaging.getInstance()
            if (pushEnabled) {
                fcm.subscribeToTopic("all_users")
            } else {
                fcm.unsubscribeFromTopic("all_users")
            }
            fcm.token
                .addOnSuccessListener { token ->
                    if (!token.isNullOrBlank()) {
                        getSharedPreferences("BaljagukAppDiskPrefs", MODE_PRIVATE)
                            .edit { putString("fcm_device_token", token) }
                        val uid = PersistentStorageManager.loadUserId(this)
                        if (uid.isNotBlank()) {
                            FirebaseSyncManager.saveUserFcmToken(uid, token)
                        }
                    }
                }
        } catch (_: Exception) {}

        // 안드로이드 13+ (API 33+) 시스템 푸시 알림 수신 권한 자동 요청
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }

        setContent {
            com.baldong.app.ui.theme.BaldongTheme {
                BaldongApp(
                    widgetBookingLaunchNonce = widgetBookingLaunchNonce,
                    careCalendarLaunchNonce = careCalendarLaunchNonce,
                    deepLinkTrackingUrl = deepLinkTrackingUrl,
                    onResetWidgetBookingLaunch = { widgetBookingLaunchNonce = 0 },
                    onResetCareCalendarLaunch = { careCalendarLaunchNonce = 0 },
                    onDismissDeepLinkTracking = { deepLinkTrackingUrl = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(BaldongAppWidgetProvider.EXTRA_OPEN_BOOKING_TAB, false)) {
            widgetBookingLaunchNonce += 1
        }
        if (intent.getBooleanExtra("open_care_calendar", false)) {
            careCalendarLaunchNonce += 1
        }
        extractTrackingDeepLink(intent)?.let { url ->
            deepLinkTrackingUrl = url
        }
    }
}



/**
 * 🚪 로그아웃 시 Google · Kakao · Firebase Auth 외부 세션을 함께 종료하여
 * 타 계정 재가입·재로그인 시 이전 계정 캐시/토큰/스태프 UID 혼입을 방지
 */
private fun signOutExternalAuthSessions(context: Context) {
    try {
        val gso = com.google.android.gms.auth.api.signin.GoogleSignInOptions.Builder(
            com.google.android.gms.auth.api.signin.GoogleSignInOptions.DEFAULT_SIGN_IN
        ).requestEmail().build()
        com.google.android.gms.auth.api.signin.GoogleSignIn.getClient(context, gso).signOut()
    } catch (_: Exception) {}
    try {
        com.kakao.sdk.user.UserApiClient.instance.logout {}
    } catch (_: Exception) {}
    try {
        com.google.firebase.auth.FirebaseAuth.getInstance().signOut()
    } catch (_: Exception) {}
}

@Composable
fun BaldongApp(
    widgetBookingLaunchNonce: Int = 0,
    careCalendarLaunchNonce: Int = 0,
    deepLinkTrackingUrl: String? = null,
    onResetWidgetBookingLaunch: () -> Unit = {},
    onResetCareCalendarLaunch: () -> Unit = {},
    onDismissDeepLinkTracking: () -> Unit = {}
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("forpet_prefs", Context.MODE_PRIVATE) }
    var isOnboarded by remember { mutableStateOf(prefs.getBoolean("is_onboarded", false)) }
    var isTermsAgreed by remember { mutableStateOf(prefs.getBoolean("is_terms_agreed", false)) }

    var currentScreen by androidx.compose.runtime.saveable.rememberSaveable {
        mutableStateOf(
            when {
                !isOnboarded -> ScreenState.ONBOARDING
                else -> ScreenState.LOGIN
            }
        )
    }
    var isGuestMode by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var isAdminUser by remember { mutableStateOf(false) }
    var currentAdminName by remember { mutableStateOf("최지훈 대표님") }
    var securityWarningMessage by remember { mutableStateOf<String?>(null) }
    var isLargeFontMode by remember { mutableStateOf(PersistentStorageManager.loadLargeFontMode(context)) }

    // 🚀 필수/권장 최신 버전 체크 및 APK/플레이스토어 업데이트 상태
    var isUpdateRequired by remember { mutableStateOf(false) }
    var isRecommendedUpdateAvailable by remember { mutableStateOf(false) }
    var isRecommendedUpdateDismissed by remember { mutableStateOf(false) }
    var requiredLatestVersionName by remember { mutableStateOf("") }
    var updateNoticeMessage by remember { mutableStateOf("") }
    var androidUpdateUrl by remember { mutableStateOf("") }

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
            BuildConfig.VERSION_CODE.toLong()
        }
        val currentAppVersionName = packageInfo?.versionName ?: BuildConfig.VERSION_NAME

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
            BuildConfig.VERSION_CODE.toLong()
        }
        val versionListener = FirebaseSyncManager.listenToAppVersionConfig { minVersionCode, latestVersionCode, latestVersionName, updateMessage, updateUrl ->
            requiredLatestVersionName = latestVersionName
            updateNoticeMessage = updateMessage
            androidUpdateUrl = updateUrl
            if (appVerCode < minVersionCode) {
                isUpdateRequired = true
                isRecommendedUpdateAvailable = false
            } else if (appVerCode < latestVersionCode) {
                isUpdateRequired = false
                isRecommendedUpdateAvailable = true
            } else {
                isUpdateRequired = false
                isRecommendedUpdateAvailable = false
            }
        }
        onDispose {
            versionListener?.remove()
        }
    }

    fun openAppUpdateDestination() {
        val customUrl = androidUpdateUrl.trim()
        if (customUrl.startsWith("https://")) {
            try {
                val urlIntent = Intent(Intent.ACTION_VIEW, customUrl.toUri()).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                context.startActivity(urlIntent)
                return
            } catch (_: Exception) {}
        }
        val packageName = context.packageName
        try {
            val marketIntent = Intent(Intent.ACTION_VIEW, "market://details?id=$packageName".toUri()).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            context.startActivity(marketIntent)
        } catch (_: Exception) {
            try {
                val webIntent = Intent(Intent.ACTION_VIEW, "https://play.google.com/store/apps/details?id=$packageName".toUri()).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                context.startActivity(webIntent)
            } catch (_: Exception) {
                Toast.makeText(context, "브라우저나 스토어를 열 수 없습니다. baldong.com에서 최신 앱을 설치해 주세요.", Toast.LENGTH_LONG).show()
            }
        }
    }

    // 🔴 강제 업데이트 또는 🔵 권장 업데이트 모달
    val showUpdateDialog = isUpdateRequired || (isRecommendedUpdateAvailable && !isRecommendedUpdateDismissed)
    if (showUpdateDialog) {
        val isApkDirect = androidUpdateUrl.lowercase().contains(".apk")
        AlertDialog(
            onDismissRequest = {
                if (!isUpdateRequired) isRecommendedUpdateDismissed = true
            },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("🚀", fontSize = 22.sp)
                    Text(
                        if (isUpdateRequired) "필수 최신 버전 업데이트" else "새 버전 업데이트 안내",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = Color(0xFF0F172A)
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isUpdateRequired) Color(0xFFFEF2F2) else Color(0xFFF0F9FF),
                        border = BorderStroke(1.dp, if (isUpdateRequired) Color(0xFFFECACA) else Color(0xFFBAE6FD)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                if (isUpdateRequired) "⚠️ 발자국동행 최신 버전 필수 안내 (v$requiredLatestVersionName)"
                                else "✨ 발자국동행 최신 버전 출시 (v$requiredLatestVersionName)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = if (isUpdateRequired) Color(0xFFB91C1C) else Color(0xFF0369A1)
                            )
                            Text(
                                if (isUpdateRequired) "보안 강화 및 실시간 예약·가드 관제 연동을 위해 최신 버전 설치가 필요합니다."
                                else "안정화 패치와 새로운 기능이 반영되었습니다. 지금 업데이트를 권장합니다.",
                                fontSize = 11.sp,
                                color = if (isUpdateRequired) Color(0xFF7F1D1D) else Color(0xFF0C4A6E)
                            )
                        }
                    }

                    Text(
                        updateNoticeMessage.ifEmpty {
                            "새로운 기능 개선 및 서비스 안정화가 반영된 최신 버전(${requiredLatestVersionName})이 출시되었습니다."
                        },
                        fontSize = 13.sp,
                        color = Color(0xFF334155),
                        lineHeight = 18.sp
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { openAppUpdateDestination() },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                ) {
                    Text(
                        if (isApkDirect) "최신 설치 파일 지금 다운로드" else "지금 업데이트하기",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            },
            dismissButton = if (!isUpdateRequired) {
                {
                    TextButton(onClick = { isRecommendedUpdateDismissed = true }) {
                        Text("나중에 하기", color = Color(0xFF64748B), fontWeight = FontWeight.Medium)
                    }
                }
            } else null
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
                        // 약관 동의는 회원가입 단계에서 1회만 진행 (중복 동의 제거)
                        prefs.edit {
                            putBoolean("is_onboarded", true)
                            putBoolean("is_terms_agreed", true)
                        }
                        isOnboarded = true
                        isTermsAgreed = true
                        currentScreen = ScreenState.LOGIN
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
                        isGuestMode = false
                        isAdminUser = isAdmin
                        currentAdminName = adminName
                        showPetSetupOnSignUp = false
                        currentScreen = if (isDedicatedAdminWorkspace) {
                            ScreenState.ADMIN
                        } else {
                            ScreenState.MAIN
                        }
                    },
                    onDriverLoginSuccess = {
                        isGuestMode = false
                        currentScreen = ScreenState.DRIVER
                    },
                    onNavigateToSignUp = {
                        isGuestMode = false
                        currentScreen = ScreenState.SIGNUP
                    },
                    onBrowseAsGuest = {
                        isGuestMode = true
                        isAdminUser = false
                        showPetSetupOnSignUp = false
                        currentScreen = ScreenState.MAIN
                    }
                )
                ScreenState.SIGNUP -> SignUpScreen(
                    onSignUpSuccess = { isAdmin, isDedicatedAdminWorkspace, adminName, isNewUser ->
                        isGuestMode = false
                        isAdminUser = isAdmin
                        currentAdminName = adminName
                        showPetSetupOnSignUp = isNewUser
                        currentScreen = if (isDedicatedAdminWorkspace) {
                            ScreenState.ADMIN
                        } else {
                            ScreenState.MAIN
                        }
                    },
                    onBackToLogin = { currentScreen = ScreenState.LOGIN }
                )
                ScreenState.MAIN -> BaldongMainScreen(
                    isAdminUser = isAdminUser,
                    isGuestMode = isGuestMode,
                    isLargeFontMode = isLargeFontMode,
                    showPetSetupOnSignUp = showPetSetupOnSignUp,
                    initialTab = when {
                        careCalendarLaunchNonce > 0 -> 2
                        widgetBookingLaunchNonce > 0 -> 1
                        else -> 0
                    },
                    widgetLaunchNonce = widgetBookingLaunchNonce,
                    careCalendarLaunchNonce = careCalendarLaunchNonce,
                    onToggleLargeFontMode = { enabled ->
                        isLargeFontMode = enabled
                        PersistentStorageManager.saveLargeFontMode(context, isLargeFontMode)
                    },
                    onLogout = {
                        if (!isGuestMode) {
                            PersistentStorageManager.clearUserSession(context)
                            signOutExternalAuthSessions(context)
                        }
                        isGuestMode = false
                        isAdminUser = false
                        onResetWidgetBookingLaunch()
                        onResetCareCalendarLaunch()
                        showPetSetupOnSignUp = false
                        currentScreen = ScreenState.LOGIN
                    }
                )
                ScreenState.DRIVER -> DriverMainDashboardScreen(
                    onLogout = {
                        // 로그아웃 시 백그라운드 GPS 포그라운드 서비스 즉시 종료, 관제 지도 오프라인 전환 및 가드 세션 정리
                        val guardPrefs = context.getSharedPreferences("BaljagukAppDiskPrefs", Context.MODE_PRIVATE)
                        val savedGuardId = guardPrefs.getString("logged_guard_id", null) ?: ""
                        val savedGuardName = guardPrefs.getString("last_logged_guard_name", null)
                            ?: guardPrefs.getString("logged_guard_name", null)
                            ?: ""
                        val savedPlate = guardPrefs.getString("logged_guard_plate", null) ?: ""
                        val lastLat = guardPrefs.getString("guard_last_lat", null)?.toDoubleOrNull() ?: 35.0957
                        val lastLng = guardPrefs.getString("guard_last_lng", null)?.toDoubleOrNull() ?: 128.9182
                        val logoutCompleted = java.util.concurrent.atomic.AtomicBoolean(false)
                        val finishGuardLogout: () -> Unit = {
                            if (logoutCompleted.compareAndSet(false, true)) {
                                android.os.Handler(android.os.Looper.getMainLooper()).post {
                                    guardPrefs.edit {
                                        putBoolean("is_guard_authorized_device", false)
                                        putBoolean("guard_is_on_duty", false)
                                        remove("logged_guard_id")
                                        remove("last_logged_guard_name")
                                        remove("logged_guard_name")
                                        remove("logged_guard_plate")
                                    }
                                    try {
                                        context.stopService(Intent(context, com.baldong.app.service.GuardGpsForegroundService::class.java))
                                    } catch (_: Exception) {}
                                    signOutExternalAuthSessions(context)
                                    onResetWidgetBookingLaunch()
                                    currentScreen = ScreenState.LOGIN
                                }
                            }
                        }
                        if (savedGuardName.isNotBlank()) {
                            // 가드 오프라인·isOnDuty=false 동기화가 가드 세션 권한으로 완료된 뒤 FirebaseAuth 로그아웃 (최대 1.5초 타임아웃 보장)
                            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
                                { finishGuardLogout() },
                                1500L
                            )
                            com.baldong.app.data.firebase.FirebaseSyncManager.updateGuardDutyStatus(
                                guardName = savedGuardName,
                                carPlate = savedPlate,
                                isOnline = false,
                                lat = lastLat,
                                lng = lastLng,
                                guardDocId = savedGuardId
                            ) { _ ->
                                finishGuardLogout()
                            }
                        } else {
                            finishGuardLogout()
                        }
                    }
                )
                ScreenState.ADMIN -> AdminMainDashboardScreen(
                    adminName = currentAdminName,
                    onLogout = {
                        isAdminUser = false
                        signOutExternalAuthSessions(context)
                        onResetWidgetBookingLaunch()
                        onResetCareCalendarLaunch()
                        currentScreen = ScreenState.LOGIN
                    }
                )
            }

            if (!deepLinkTrackingUrl.isNullOrBlank()) {
                androidx.compose.ui.window.Dialog(
                    onDismissRequest = onDismissDeepLinkTracking,
                    properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
                ) {
                    var trackedWebView by remember { mutableStateOf<android.webkit.WebView?>(null) }
                    DisposableEffect(Unit) {
                        onDispose {
                            try {
                                trackedWebView?.stopLoading()
                                trackedWebView?.loadUrl("about:blank")
                                trackedWebView?.destroy()
                            } catch (_: Exception) {}
                            trackedWebView = null
                        }
                    }
                    Surface(modifier = Modifier.fillMaxSize(), color = Color.White) {
                        Column(modifier = Modifier.fillMaxSize().systemBarsPadding()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFF0F172A))
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "🐾 가족 실시간 케어 위치 추적",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                                TextButton(onClick = onDismissDeepLinkTracking) {
                                    Text("닫기 ✕", color = Color(0xFFFBBF24), fontWeight = FontWeight.Bold)
                                }
                            }
                            AndroidView(
                                modifier = Modifier.fillMaxSize(),
                                factory = { ctx ->
                                    android.webkit.WebView(ctx).apply {
                                        settings.javaScriptEnabled = true
                                        settings.domStorageEnabled = true
                                        settings.allowFileAccess = false
                                        settings.allowContentAccess = false
                                        settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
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
                                                trackedWebView = null
                                                return true
                                            }

                                            override fun shouldOverrideUrlLoading(
                                                view: android.webkit.WebView?,
                                                request: android.webkit.WebResourceRequest?
                                            ): Boolean {
                                                val uri = request?.url ?: return true
                                                val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
                                                val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
                                                return !(scheme == "https" && (host == "baldong.com" || host.endsWith(".baldong.com")))
                                            }
                                        }
                                        loadUrl(deepLinkTrackingUrl)
                                        trackedWebView = this
                                    }
                                },
                                update = { wv ->
                                    if (wv.url != deepLinkTrackingUrl) {
                                        wv.loadUrl(deepLinkTrackingUrl)
                                    }
                                }
                            )
                        }
                    }
                }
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
