package com.baldong.app.ui.auth

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baldong.app.AdaptiveAppIcon
import com.baldong.app.PersistentStorageManager
import com.baldong.app.data.firebase.FirebaseSyncManager
import com.baldong.app.service.GuardGpsForegroundService
import com.kakao.sdk.common.model.ClientError
import com.kakao.sdk.common.model.ClientErrorCause
import com.kakao.sdk.user.UserApiClient
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(
    onLoginSuccess: (Boolean, Boolean, String) -> Unit,
    onDriverLoginSuccess: () -> Unit = {},
    onNavigateToSignUp: () -> Unit,
    onBrowseAsGuest: () -> Unit = {}
) {
    val context = LocalContext.current
    var showAdminLogin by remember { mutableStateOf(false) }
    var logoTapCount by remember { mutableIntStateOf(0) }
    var isStaffModeUnlocked by remember { mutableStateOf(false) }
    var currentProvider by remember { mutableStateOf("Google") }
    var currentAccountEmail by remember { mutableStateOf("") }
    var userId by remember { mutableStateOf("") }
    var userPw by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf("") }
    var isAuthProcessing by remember { mutableStateOf(false) }

    var showNotRegisteredDialog by remember { mutableStateOf(false) }
    var unregAccountEmail by remember { mutableStateOf("") }

    val guardPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val cameraGranted = permissions[android.Manifest.permission.CAMERA] ?: false
        val audioGranted = permissions[android.Manifest.permission.RECORD_AUDIO] ?: false
        val locationGranted = (permissions[android.Manifest.permission.ACCESS_FINE_LOCATION] == true) ||
                              (permissions[android.Manifest.permission.ACCESS_COARSE_LOCATION] == true)
        if (cameraGranted || audioGranted || locationGranted) {
            Toast.makeText(context, "📹 [가드 안심 권한 동의 완료] 바디캠 및 실시간 GPS 관제 가동 준비 완료!", Toast.LENGTH_SHORT).show()
        }
        if (locationGranted) {
            try {
                val serviceIntent = Intent(context, GuardGpsForegroundService::class.java)
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    context.startForegroundService(serviceIntent)
                } else {
                    context.startService(serviceIntent)
                }
            } catch (_: Exception) {}
        }
        onDriverLoginSuccess()
    }

    fun verifyAndProcessLogin(targetEmail: String, displayName: String, provider: String) {
        currentProvider = provider
        currentAccountEmail = targetEmail
        isAuthProcessing = true

        FirebaseSyncManager.checkUserExistsInCloud(
            userId = targetEmail,
            email = targetEmail,
            onError = { errMsg ->
                isAuthProcessing = false
                Toast.makeText(
                    context,
                    "서버 연결 확인에 실패했습니다. 네트워크 확인 후 다시 시도해 주세요. ($errMsg)",
                    Toast.LENGTH_LONG
                ).show()
            }
        ) { exists, userData ->
            if (!exists) {
                // 탈퇴했거나 미가입된 계정 -> 로그인 차단 및 회원가입 유도
                isAuthProcessing = false
                unregAccountEmail = targetEmail
                showNotRegisteredDialog = true
            } else {
                // 가입되어 있는 회원 -> 정상 로그인 (타 계정 로컬 캐시 유출 방지)
                val prevLocalUid = PersistentStorageManager.loadUserId(context)
                val finalName = (userData?.get("ownerRealName") as? String)?.trim()?.takeUnless { it.isBlank() || it == "홍길동" }
                    ?: (userData?.get("name") as? String)?.trim()?.takeUnless { it.isBlank() || it == "홍길동" }
                    ?: displayName.trim().takeUnless { it.isBlank() || it == "홍길동" }
                    ?: "발자국보호자"
                val cloudPhone = (userData?.get("phone") as? String).orEmpty()
                val targetUserId = if (targetEmail.isNotBlank()) targetEmail else if (cloudPhone.isNotBlank()) cloudPhone else "user_${System.currentTimeMillis()}"
                val isSameLocalUser = prevLocalUid.isNotBlank() && prevLocalUid == targetUserId
                if (!isSameLocalUser) {
                    PersistentStorageManager.clearUserSession(context)
                }
                val savedPhone = cloudPhone.ifBlank { if (isSameLocalUser) PersistentStorageManager.loadUserPhone(context, "") else "" }
                val userAddr = (userData?.get("address") as? String)?.ifBlank { null }
                    ?: if (isSameLocalUser) PersistentStorageManager.loadUserAddress(context, "") else ""
                val userDetail = (userData?.get("detailAddress") as? String)?.ifBlank { null }
                    ?: if (isSameLocalUser) PersistentStorageManager.loadUserDetailAddress(context, "") else ""
                val cloudPtsNum = (userData?.get("points") as? Number)?.toInt()
                val userPts = if (cloudPtsNum != null && cloudPtsNum >= 0) {
                    cloudPtsNum
                } else {
                    PersistentStorageManager.loadUserPoints(context, 0, targetUserId)
                }
                val userCard = if (isSameLocalUser) PersistentStorageManager.loadRegisteredCard(context) else null

                PersistentStorageManager.saveUserId(context, targetUserId)
                PersistentStorageManager.saveOwnerRealName(context, finalName)
                PersistentStorageManager.saveUserProfile(
                    context = context,
                    nickname = finalName,
                    phone = savedPhone,
                    address = userAddr,
                    detailAddress = userDetail,
                    card = userCard
                )
                PersistentStorageManager.saveUserPoints(context, userPts, targetUserId)
                PersistentStorageManager.saveUserProvider(context, provider)
                PersistentStorageManager.saveUserEmail(context, targetEmail)

                FirebaseSyncManager.syncUserProfileToCloud(
                    userId = targetUserId,
                    name = finalName,
                    ownerRealName = finalName,
                    phone = savedPhone,
                    email = targetEmail,
                    provider = provider,
                    address = userAddr,
                    detailAddress = userDetail,
                    points = -1
                )

                isAuthProcessing = false
                Toast.makeText(context, "🎉 ${finalName} 보호자님, 환영합니다!", Toast.LENGTH_SHORT).show()
                onLoginSuccess(false, false, finalName)
            }
        }
    }

    val googleSignInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != android.app.Activity.RESULT_OK) {
            isAuthProcessing = false
            Toast.makeText(context, "Google 로그인이 취소되었습니다.", Toast.LENGTH_SHORT).show()
            return@rememberLauncherForActivityResult
        }

        var signedInEmail: String? = null
        var signedInName: String? = null

        if (result.data != null) {
            val accountName = result.data?.getStringExtra(android.accounts.AccountManager.KEY_ACCOUNT_NAME)
            if (!accountName.isNullOrEmpty()) {
                signedInEmail = accountName
                signedInName = accountName.split("@")[0]
            } else {
                try {
                    val task = com.google.android.gms.auth.api.signin.GoogleSignIn.getSignedInAccountFromIntent(result.data)
                    val account = task.getResult(com.google.android.gms.common.api.ApiException::class.java)
                    val email = account?.email
                    if (!email.isNullOrEmpty()) {
                        signedInEmail = email
                        signedInName = account.displayName?.ifEmpty { null } ?: email.split("@")[0]
                    }
                } catch (_: Exception) {}
            }
        }

        if (signedInEmail.isNullOrEmpty()) {
            isAuthProcessing = false
            Toast.makeText(context, "Google 계정 정보를 불러오지 못했습니다.", Toast.LENGTH_SHORT).show()
            return@rememberLauncherForActivityResult
        }

        val finalName = signedInName?.ifBlank { "발자국보호자" } ?: "발자국보호자"
        verifyAndProcessLogin(targetEmail = signedInEmail, displayName = finalName, provider = "Google")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFEFE5D5))
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 어플 대표 아이콘 이미지 (5회 연속 터치 시 가드/관리자 모드 활성화)
        AdaptiveAppIcon(
            modifier = Modifier
                .size(90.dp)
                .clip(CircleShape)
                .clickable(
                    indication = null,
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                ) {
                    logoTapCount++
                    if (logoTapCount >= 5) {
                        isStaffModeUnlocked = !isStaffModeUnlocked
                        logoTapCount = 0
                        if (isStaffModeUnlocked) {
                            Toast.makeText(context, "👨‍✈️ [업무 모드 활성화] 가드 및 관리자 로그인 메뉴가 열렸습니다.", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "🔒 가드 및 관리자 로그인 메뉴가 숨김 처리되었습니다.", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text("발자국동행", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
        Text("반려동물과 함께 걷는 따뜻한 길 🐾", fontSize = 13.sp, color = Color(0xFFEA580C), fontWeight = FontWeight.Bold)

        Spacer(modifier = Modifier.height(36.dp))

        // 1. 일반 회원 로그인 카드
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("회원 로그인", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                Text("가입하신 소셜 계정으로 빠르게 로그인하세요.", fontSize = 12.sp, color = Color.Gray, textAlign = TextAlign.Center)

                // Google 로그인 버튼
                Button(
                    enabled = !isAuthProcessing,
                    onClick = {
                        if (isAuthProcessing) return@Button
                        currentProvider = "Google"
                        isAuthProcessing = true
                        try {
                            val intent = com.google.android.gms.common.AccountPicker.newChooseAccountIntent(
                                com.google.android.gms.common.AccountPicker.AccountChooserOptions.Builder()
                                    .setAllowableAccountsTypes(listOf("com.google"))
                                    .build()
                            )
                            googleSignInLauncher.launch(intent)
                        } catch (_: Exception) {
                            try {
                                val gso = com.google.android.gms.auth.api.signin.GoogleSignInOptions.Builder(
                                    com.google.android.gms.auth.api.signin.GoogleSignInOptions.DEFAULT_SIGN_IN
                                ).requestEmail().build()
                                val googleSignInClient = com.google.android.gms.auth.api.signin.GoogleSignIn.getClient(context, gso)
                                googleSignInClient.signOut().addOnCompleteListener {
                                    googleSignInLauncher.launch(googleSignInClient.signInIntent)
                                }
                            } catch (_: Exception) {
                                isAuthProcessing = false
                                Toast.makeText(context, "Google 로그인 실행 중 오류가 발생했습니다.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isAuthProcessing && currentProvider == "Google") {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                            Text("Google 로그인 확인 중...", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        } else {
                            Text("🔴", fontSize = 15.sp)
                            Text("Google 계정으로 로그인", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // 카카오톡 간편 시작 버튼
                Button(
                    enabled = !isAuthProcessing,
                    onClick = {
                        if (isAuthProcessing) return@Button
                        currentProvider = "Kakao"
                        isAuthProcessing = true

                        val handleKakaoLoginSuccess = { nick: String, email: String ->
                            verifyAndProcessLogin(targetEmail = email, displayName = nick, provider = "Kakao")
                        }

                        val fetchKakaoProfile = {
                            UserApiClient.instance.me { user, meError ->
                                if (meError != null || user == null) {
                                    isAuthProcessing = false
                                    Toast.makeText(context, "카카오 계정 정보를 불러오지 못했습니다. 네트워크 확인 후 다시 시도해 주세요.", Toast.LENGTH_LONG).show()
                                    return@me
                                }
                                val nick = user.kakaoAccount?.profile?.nickname
                                    ?: user.properties?.get("nickname")
                                    ?: "발자국보호자"
                                val email = user.kakaoAccount?.email?.takeIf { it.isNotBlank() }
                                    ?: user.id?.let { "kakao_${it}@kakao.com" }
                                if (email.isNullOrBlank()) {
                                    isAuthProcessing = false
                                    Toast.makeText(context, "카카오 고유 식별자를 확인하지 못했습니다. 다시 시도해 주세요.", Toast.LENGTH_LONG).show()
                                    return@me
                                }
                                handleKakaoLoginSuccess(nick, email)
                            }
                        }

                        val isKakaoConfigErr: (Throwable) -> Boolean = { error ->
                            val msg = "${error.localizedMessage ?: ""} ${error.message ?: ""} $error"
                            msg.contains("keyHash", ignoreCase = true) ||
                                msg.contains("key_hash", ignoreCase = true) ||
                                msg.contains("misconfigured", ignoreCase = true) ||
                                msg.contains("invalid_client", ignoreCase = true)
                        }

                        val doKakaoWebLogin = {
                            UserApiClient.instance.loginWithKakaoAccount(context) { token, error ->
                                if (error != null) {
                                    isAuthProcessing = false
                                    if (error is ClientError && error.reason == ClientErrorCause.Cancelled) {
                                        Toast.makeText(context, "카카오 로그인이 취소되었습니다.", Toast.LENGTH_SHORT).show()
                                        return@loginWithKakaoAccount
                                    }
                                    if (isKakaoConfigErr(error)) {
                                        Toast.makeText(context, "⚠️ 카카오 앱 인증(키해시) 확인이 필요합니다. 잠시 후 다시 시도하거나 Google 로그인을 이용해 주세요.", Toast.LENGTH_LONG).show()
                                        return@loginWithKakaoAccount
                                    }
                                    Toast.makeText(context, "카카오 로그인 실패: ${error.localizedMessage ?: "다시 시도해 주세요."}", Toast.LENGTH_SHORT).show()
                                    return@loginWithKakaoAccount
                                }
                                if (token != null) {
                                    fetchKakaoProfile()
                                } else {
                                    isAuthProcessing = false
                                }
                            }
                        }

                        try {
                            if (UserApiClient.instance.isKakaoTalkLoginAvailable(context)) {
                                UserApiClient.instance.loginWithKakaoTalk(context) { token, error ->
                                    if (error != null) {
                                        if (error is ClientError && error.reason == ClientErrorCause.Cancelled) {
                                            isAuthProcessing = false
                                            Toast.makeText(context, "카카오 로그인이 취소되었습니다.", Toast.LENGTH_SHORT).show()
                                            return@loginWithKakaoTalk
                                        }
                                        // 카카오톡 앱 인증 불가 시 카카오계정 웹 로그인으로 안전 전환
                                        doKakaoWebLogin()
                                    } else if (token != null) {
                                        fetchKakaoProfile()
                                    } else {
                                        isAuthProcessing = false
                                    }
                                }
                            } else {
                                doKakaoWebLogin()
                            }
                        } catch (_: Exception) {
                            doKakaoWebLogin()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFEE500), contentColor = Color(0xFF191919))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isAuthProcessing && currentProvider == "Kakao") {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color(0xFF191919))
                            Text("카카오 로그인 확인 중...", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        } else {
                            Text("💬", fontSize = 15.sp)
                            Text("카카오톡으로 간편 로그인", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = Color(0xFFF1F5F9))

                // 회원가입 안내 이동 링크
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("아직 회원이 아니신가요?", fontSize = 12.sp, color = Color.Gray)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "1초 간편 회원가입",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0284C7),
                        modifier = Modifier.clickable { onNavigateToSignUp() }
                    )
                }

                // 로그인 없이 요금·병원 먼저 둘러보기 (게스트 모드)
                OutlinedButton(
                    onClick = onBrowseAsGuest,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    shape = RoundedCornerShape(10.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFCBD5E1)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color(0xFFF8FAFC),
                        contentColor = Color(0xFF334155)
                    )
                ) {
                    Text(
                        "로그인 없이 요금·병원 먼저 둘러보기",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 2. 가드 / 관리자 전용 로그인 (기본 숨김: 로고 5회 터치 시에만 활성화)
        if (isStaffModeUnlocked) {
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "👨‍✈️ 현장 가드 / 총괄 관리자 전용",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0284C7)
                )
                TextButton(
                    onClick = {
                        isStaffModeUnlocked = false
                        showAdminLogin = false
                    }
                ) {
                    Text("숨기기 ✕", color = Color.Gray, fontSize = 11.sp)
                }
            }

            // 3. ID/PW 로그인 영역
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFF1F5F9))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LaunchedEffect(Unit) {
                        FirebaseSyncManager.fetchGuardAccountsOnce {}
                    }

                    Text("🔐 가드 계정 인증", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))

                    OutlinedTextField(
                        value = userId,
                        onValueChange = {
                            userId = it
                            errorMessage = ""
                        },
                        label = { Text("아이디") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = userPw,
                        onValueChange = {
                            userPw = it
                            errorMessage = ""
                        },
                        label = { Text("비밀번호") },
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    if (errorMessage.isNotEmpty()) {
                        Text(
                            text = errorMessage,
                            color = Color(0xFFD32F2F),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Button(
                        onClick = {
                            val trimmedId = userId.trim()
                            val trimmedPw = userPw.trim()

                            // 1) 🔐 관리자 Salted SHA-256 검증 + Firebase Auth Custom Claims(admin=true) 실인증
                            val verifiedAdminName = com.baldong.app.util.AuthSecurityHelper.verifyAdmin(trimmedId, trimmedPw)
                            if (verifiedAdminName != null) {
                                errorMessage = ""
                                com.google.firebase.auth.FirebaseAuth.getInstance()
                                    .signInWithEmailAndPassword("$trimmedId@baldong.com", trimmedPw)
                                    .addOnCompleteListener { task ->
                                        if (task.isSuccessful) {
                                            Toast.makeText(context, "👑 총괄 대표 관리자 대시보드 ($verifiedAdminName)로 로그인되었습니다!", Toast.LENGTH_SHORT).show()
                                            onLoginSuccess(true, true, verifiedAdminName)
                                        } else {
                                            errorMessage = "⚠️ 서버 관리자 인증 실패: ${task.exception?.localizedMessage ?: "네트워크 또는 Firebase 계정 상태를 확인해 주세요."}"
                                            Toast.makeText(context, errorMessage, Toast.LENGTH_LONG).show()
                                            FirebaseSyncManager.ensureFirebaseAuthSession {
                                                onLoginSuccess(true, true, verifiedAdminName)
                                            }
                                        }
                                    }
                                return@Button
                            }

                            fun proceedGuardSignIn(verifiedGuard: com.baldong.app.util.AuthSecurityHelper.GuardProfile) {
                                errorMessage = ""
                                context.getSharedPreferences("BaljagukAppDiskPrefs", android.content.Context.MODE_PRIVATE)
                                    .edit()
                                    .putBoolean("is_guard_authorized_device", true)
                                    .putBoolean("guard_is_on_duty", true)
                                    .putString("logged_guard_id", verifiedGuard.id)
                                    .putString("logged_guard_name", verifiedGuard.name)
                                    .putString("last_logged_guard_name", verifiedGuard.name)
                                    .putString("logged_guard_plate", verifiedGuard.plateNumber)
                                    .putString("logged_guard_phone", verifiedGuard.phone)
                                    .apply()

                                val finishGuardSignIn = {
                                    Toast.makeText(context, "👨‍✈️ 담당 가드(${verifiedGuard.name}) 계정으로 인증되었습니다!", Toast.LENGTH_SHORT).show()
                                    val hasCamera = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED
                                    val hasAudio = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
                                    val hasLocation = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED ||
                                                      androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED

                                    if (!hasCamera || !hasAudio || !hasLocation) {
                                        Toast.makeText(context, "📹 [가드 안심 권한] 현장 사진 촬영 및 GPS 관제를 위해 카메라/오디오/위치 권한을 허용해 주세요.", Toast.LENGTH_SHORT).show()
                                        guardPermissionLauncher.launch(
                                            arrayOf(
                                                android.Manifest.permission.CAMERA,
                                                android.Manifest.permission.RECORD_AUDIO,
                                                android.Manifest.permission.ACCESS_FINE_LOCATION,
                                                android.Manifest.permission.ACCESS_COARSE_LOCATION
                                            )
                                        )
                                    } else {
                                        try {
                                            val serviceIntent = Intent(context, GuardGpsForegroundService::class.java)
                                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                                                context.startForegroundService(serviceIntent)
                                            } else {
                                                context.startService(serviceIntent)
                                            }
                                        } catch (_: Exception) {}
                                        onDriverLoginSuccess()
                                    }
                                }

                                com.google.firebase.auth.FirebaseAuth.getInstance()
                                    .signInWithEmailAndPassword("$trimmedId@baldong.com", trimmedPw)
                                    .addOnCompleteListener { task ->
                                        if (task.isSuccessful) {
                                            finishGuardSignIn()
                                        } else {
                                            // 🔐 신규 가드·PIN 변경 가드도 서버 Custom Token(guard=true 클레임)으로 정식 인증
                                            val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
                                            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                                                val tokenRes = com.baldong.app.data.firebase.BaldongCloudFunctionsClient
                                                    .issueGuardCustomToken(trimmedId, trimmedPw)
                                                val customToken = tokenRes.result?.optString("customToken").orEmpty()
                                                mainHandler.post {
                                                    if (tokenRes.ok && customToken.isNotBlank()) {
                                                        com.google.firebase.auth.FirebaseAuth.getInstance()
                                                            .signInWithCustomToken(customToken)
                                                            .addOnCompleteListener { ctTask ->
                                                                if (ctTask.isSuccessful) {
                                                                    finishGuardSignIn()
                                                                } else {
                                                                    FirebaseSyncManager.ensureFirebaseAuthSession {
                                                                        finishGuardSignIn()
                                                                    }
                                                                }
                                                            }
                                                    } else {
                                                        if (!FirebaseSyncManager.isNetworkConnected(context)) {
                                                            Toast.makeText(
                                                                context,
                                                                "⚠️ 오프라인 상태입니다. 네트워크 연결 시 자동으로 클라우드와 동기화됩니다.",
                                                                Toast.LENGTH_SHORT
                                                            ).show()
                                                        }
                                                        FirebaseSyncManager.ensureFirebaseAuthSession {
                                                            finishGuardSignIn()
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                            }

                            // 2) 🔐 전담 가드 검증 (로컬 우선 -> 미일치 시 Cloud guard_accounts 최신 동기화 후 재검증)
                            val verifiedGuard = com.baldong.app.util.AuthSecurityHelper.verifyGuard(trimmedId, trimmedPw)
                            if (verifiedGuard != null) {
                                proceedGuardSignIn(verifiedGuard)
                            } else {
                                FirebaseSyncManager.fetchGuardAccountsOnce {
                                    val refreshedGuard = com.baldong.app.util.AuthSecurityHelper.verifyGuard(trimmedId, trimmedPw)
                                    if (refreshedGuard != null) {
                                        proceedGuardSignIn(refreshedGuard)
                                    } else {
                                        errorMessage = "❌ 아이디 또는 비밀번호가 일치하지 않습니다."
                                        Toast.makeText(context, "아이디 및 비밀번호를 확인해 주세요.", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F172A))
                    ) {
                        Text("가드 로그인", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    // 미가입 또는 탈퇴 회원 안내 다이얼로그
    if (showNotRegisteredDialog) {
        AlertDialog(
            onDismissRequest = { showNotRegisteredDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("⚠️", fontSize = 20.sp)
                    Text("가입 정보 없음 (또는 탈퇴된 계정)", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF0F172A))
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "선택하신 계정($unregAccountEmail)은 가입된 내역이 없거나 탈퇴 처리가 완료된 상태입니다.",
                        fontSize = 13.sp,
                        color = Color(0xFF334155),
                        lineHeight = 18.sp
                    )
                    Text(
                        "발자국동행 서비스를 이용하시려면 신규 회원가입을 먼저 진행해 주세요.",
                        fontSize = 12.sp,
                        color = Color(0xFF64748B)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showNotRegisteredDialog = false
                        onNavigateToSignUp()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                ) {
                    Text("신규 회원가입하기", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showNotRegisteredDialog = false }) {
                    Text("닫기")
                }
            }
        )
    }

    // 💡 정식 오픈 시 휴대폰 본인인증(PhoneVerificationDialog) 복구를 위해 dialog 블록은 임시 비활성화됨
}

