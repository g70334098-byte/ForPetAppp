package com.baldong.app.streaming

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.view.SurfaceHolder
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.baldong.app.data.firebase.FirebaseSyncManager
import com.baldong.app.data.model.BookingItem
import com.pedro.common.ConnectChecker
import com.pedro.encoder.input.video.CameraHelper
import com.pedro.library.rtmp.RtmpCamera2
import com.pedro.library.view.OpenGlView
import kotlinx.coroutines.delay
import java.util.Locale

private enum class BroadcastQuality(
    val label: String,
    val width: Int,
    val height: Int,
    val fps: Int,
    val bitrate: Int
) {
    HD_720P("720p 안정 (2.5Mbps)", 1280, 720, 30, 2_500_000),
    FHD_1080P("1080p 고화질 (4.5Mbps)", 1920, 1080, 30, 4_500_000)
}

private enum class BroadcastConnectionState {
    IDLE,
    CONNECTING,
    LIVE,
    ERROR
}

private fun Context.findHostActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

/**
 * 📹 발자국동행 가드 앱 내장 YouTube RTMPS 직접 바디캠 송출 화면
 * - 별도 외부 방송 앱 없이 가드 휴대폰 카메라 → YouTube RTMPS 서버 직접 송출
 * - 스트림 키는 가드 기기 로컬에만 안전 저장 (Firestore 미업로드)
 * - 송출 시작 시 시청용 YouTube URL을 활성 배차 오더 + guard_live에 자동 동기화
 */
@Composable
fun GuardBodycamBroadcasterDialog(
    guardAccountId: String,
    guardName: String,
    carPlate: String,
    liveLat: Double,
    liveLng: Double,
    activeOrders: List<BookingItem>,
    onOrderBodycamUrlUpdated: (orderIds: List<String>, watchUrl: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    val savedConfig = remember(guardAccountId) {
        YouTubeStreamHelper.loadGuardConfig(context, guardAccountId)
    }

    var ingestUrl by remember { mutableStateOf(savedConfig.ingestUrl) }
    var streamKey by remember { mutableStateOf(savedConfig.streamKey) }
    var watchUrl by remember { mutableStateOf(savedConfig.watchUrl) }
    var showStreamKey by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(savedConfig.streamKey.isBlank()) }

    var selectedQuality by remember { mutableStateOf(BroadcastQuality.HD_720P) }
    var connectionState by remember { mutableStateOf(BroadcastConnectionState.IDLE) }
    var statusMessage by remember { mutableStateOf("대기 중 · 카메라 준비됨") }
    var liveBitrateKbps by remember { mutableLongStateOf(0L) }
    var liveElapsedSec by remember { mutableIntStateOf(0) }
    var isAudioMuted by remember { mutableStateOf(false) }
    var isTorchOn by remember { mutableStateOf(false) }
    var isSurfaceReady by remember { mutableStateOf(false) }
    var rtmpCameraRef by remember { mutableStateOf<RtmpCamera2?>(null) }

    // 연동할 활성 배차 선택 (기본: 진행 중 전체 오더)
    var selectedOrderId by remember(activeOrders) {
        mutableStateOf(activeOrders.firstOrNull()?.id ?: "")
    }
    var syncAllActiveOrders by remember { mutableStateOf(true) }

    var hasPermissions by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val camOk = grants[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val micOk = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        hasPermissions = camOk && micOk
        if (!hasPermissions) {
            statusMessage = "카메라 및 마이크 권한을 허용해야 바디캠 송출이 가능합니다."
        }
    }

    LaunchedEffect(Unit) {
        if (!hasPermissions) {
            permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
        }
    }

    // 화면 꺼짐 방지 (바디캠 송출 중 유지)
    DisposableEffect(Unit) {
        val window = context.findHostActivity()?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // LIVE 경과 타이머
    LaunchedEffect(connectionState) {
        if (connectionState == BroadcastConnectionState.LIVE) {
            liveElapsedSec = 0
            while (connectionState == BroadcastConnectionState.LIVE) {
                delay(1000L)
                liveElapsedSec += 1
            }
        } else {
            liveElapsedSec = 0
            liveBitrateKbps = 0L
        }
    }

    val targetOrderIds: List<String> = remember(activeOrders, syncAllActiveOrders, selectedOrderId) {
        if (syncAllActiveOrders) {
            activeOrders.map { it.id }
        } else if (selectedOrderId.isNotBlank()) {
            listOf(selectedOrderId)
        } else {
            emptyList()
        }
    }

    fun syncCloudLiveState(isLive: Boolean) {
        val trimmedWatch = watchUrl.trim()
        FirebaseSyncManager.syncBodycamLiveStatus(
            orderIds = targetOrderIds,
            watchUrl = trimmedWatch,
            isLive = isLive,
            guardAccountId = guardAccountId,
            guardName = guardName,
            carPlate = carPlate,
            lat = liveLat,
            lng = liveLng
        )
        if (isLive && trimmedWatch.isNotBlank() && targetOrderIds.isNotEmpty()) {
            onOrderBodycamUrlUpdated(targetOrderIds, trimmedWatch)
        }
    }

    fun stopBroadcastCleanly(userInitiated: Boolean = true) {
        val cam = rtmpCameraRef
        try {
            if (cam != null && cam.isStreaming) {
                cam.stopStream()
            }
            if (isTorchOn) {
                try { cam?.disableLantern() } catch (_: Exception) {}
                isTorchOn = false
            }
        } catch (_: Exception) {}
        if (connectionState == BroadcastConnectionState.LIVE || connectionState == BroadcastConnectionState.CONNECTING) {
            syncCloudLiveState(isLive = false)
        }
        connectionState = BroadcastConnectionState.IDLE
        if (userInitiated) {
            statusMessage = "송출 종료됨 · 유튜브 보관함에 자동 저장됩니다."
        }
    }

    fun startBroadcast() {
        val cam = rtmpCameraRef
        if (cam == null || !isSurfaceReady) {
            Toast.makeText(context, "카메라 미리보기가 아직 준비 중입니다. 잠시 후 다시 시도해 주세요.", Toast.LENGTH_SHORT).show()
            return
        }
        val config = YouTubeStreamHelper.GuardStreamConfig(
            ingestUrl = ingestUrl.trim().ifBlank { YouTubeStreamHelper.DEFAULT_YOUTUBE_RTMPS_INGEST },
            streamKey = streamKey.trim(),
            watchUrl = watchUrl.trim()
        )
        YouTubeStreamHelper.saveGuardConfig(context, guardAccountId, config)

        val fullUrl = config.buildFullRtmpsUrl()
        if (fullUrl.isBlank()) {
            showSettingsSheet = true
            Toast.makeText(context, "유튜브 스트림 키를 먼저 입력해 주세요.", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            if (cam.isStreaming) {
                cam.stopStream()
            }
            val rotation = CameraHelper.getCameraOrientation(context)
            val audioReady = cam.prepareAudio(128 * 1024, 44100, true)
            val videoReady = cam.prepareVideo(
                selectedQuality.width,
                selectedQuality.height,
                selectedQuality.fps,
                selectedQuality.bitrate,
                2,
                rotation
            )
            if (audioReady && videoReady) {
                if (isAudioMuted) {
                    cam.disableAudio()
                } else {
                    cam.enableAudio()
                }
                connectionState = BroadcastConnectionState.CONNECTING
                statusMessage = "YouTube RTMPS 서버 연결 중..."
                cam.startStream(fullUrl)
            } else {
                connectionState = BroadcastConnectionState.ERROR
                statusMessage = "인코더 준비 실패 (해상도 720p로 변경 후 재시도해 주세요)"
                Toast.makeText(context, "카메라/오디오 인코더 초기화에 실패했습니다.", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            connectionState = BroadcastConnectionState.ERROR
            statusMessage = "송출 시작 오류: ${e.localizedMessage ?: "알 수 없는 오류"}"
        }
    }

    // Dialog 닫힐 때 카메라/스트림 완전 해제
    DisposableEffect(Unit) {
        onDispose {
            try {
                rtmpCameraRef?.let { cam ->
                    if (cam.isStreaming) {
                        cam.stopStream()
                        syncCloudLiveState(isLive = false)
                    }
                    if (cam.isOnPreview) {
                        cam.stopPreview()
                    }
                }
            } catch (_: Exception) {}
            rtmpCameraRef = null
        }
    }

    val connectChecker = remember {
        object : ConnectChecker {
            override fun onConnectionStarted(url: String) {
                mainHandler.post {
                    connectionState = BroadcastConnectionState.CONNECTING
                    statusMessage = "YouTube RTMPS 핸드셰이크 진행 중..."
                }
            }

            override fun onConnectionSuccess() {
                mainHandler.post {
                    connectionState = BroadcastConnectionState.LIVE
                    statusMessage = "🔴 YouTube 실시간 바디캠 송출 중!"
                    syncCloudLiveState(isLive = true)
                    Toast.makeText(context, "🔴 유튜브 바디캠 실시간 송출이 시작되었습니다!", Toast.LENGTH_SHORT).show()
                }
            }

            override fun onConnectionFailed(reason: String) {
                mainHandler.post {
                    try { rtmpCameraRef?.stopStream() } catch (_: Exception) {}
                    connectionState = BroadcastConnectionState.ERROR
                    statusMessage = "연결 실패: $reason (스트림 키·네트워크·24시간 활성화 확인)"
                    syncCloudLiveState(isLive = false)
                    Toast.makeText(context, "유튜브 연결 실패: $reason", Toast.LENGTH_LONG).show()
                }
            }

            override fun onNewBitrate(bitrate: Long) {
                mainHandler.post {
                    liveBitrateKbps = bitrate / 1000L
                }
            }

            override fun onDisconnect() {
                mainHandler.post {
                    if (connectionState == BroadcastConnectionState.LIVE) {
                        syncCloudLiveState(isLive = false)
                    }
                    connectionState = BroadcastConnectionState.IDLE
                    statusMessage = "송출 연결 종료됨"
                }
            }

            override fun onAuthError() {
                mainHandler.post {
                    try { rtmpCameraRef?.stopStream() } catch (_: Exception) {}
                    connectionState = BroadcastConnectionState.ERROR
                    statusMessage = "유튜브 인증 오류: 스트림 키를 다시 확인해 주세요."
                    syncCloudLiveState(isLive = false)
                }
            }

            override fun onAuthSuccess() {
                mainHandler.post {
                    statusMessage = "유튜브 인증 완료 · 스트림 송출 준비"
                }
            }
        }
    }

    val elapsedText = remember(liveElapsedSec) {
        val h = liveElapsedSec / 3600
        val m = (liveElapsedSec % 3600) / 60
        val s = liveElapsedSec % 60
        String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
    }

    Dialog(
        onDismissRequest = {
            stopBroadcastCleanly(userInitiated = false)
            onDismiss()
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            // 1. 풀스크린 실시간 카메라 OpenGlView
            if (hasPermissions) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        OpenGlView(ctx).apply {
                            val camera = RtmpCamera2(this, connectChecker)
                            rtmpCameraRef = camera
                            holder.addCallback(object : SurfaceHolder.Callback {
                                override fun surfaceCreated(holder: SurfaceHolder) {}

                                override fun surfaceChanged(
                                    holder: SurfaceHolder,
                                    format: Int,
                                    width: Int,
                                    height: Int
                                ) {
                                    isSurfaceReady = true
                                    try {
                                        if (!camera.isOnPreview) {
                                            camera.startPreview(
                                                CameraHelper.Facing.BACK,
                                                selectedQuality.width,
                                                selectedQuality.height
                                            )
                                        }
                                    } catch (e: Exception) {
                                        statusMessage = "카메라 프리뷰 오류: ${e.localizedMessage ?: ""}"
                                    }
                                }

                                override fun surfaceDestroyed(holder: SurfaceHolder) {
                                    isSurfaceReady = false
                                    try {
                                        if (camera.isStreaming) {
                                            camera.stopStream()
                                            mainHandler.post { syncCloudLiveState(isLive = false) }
                                        }
                                        if (camera.isOnPreview) {
                                            camera.stopPreview()
                                        }
                                    } catch (_: Exception) {}
                                }
                            })
                        }
                    }
                )
            } else {
                // 권한 미허용 시 안내 화면
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("📹", fontSize = 48.sp)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "바디캠 직접 송출을 위해 카메라·마이크 권한이 필요합니다",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = {
                            permissionLauncher.launch(
                                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                    ) {
                        Text("권한 허용하기", fontWeight = FontWeight.Bold)
                    }
                }
            }

            // 2. 상단 LIVE 상태 HUD 바
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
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
                            shape = RoundedCornerShape(6.dp),
                            color = when (connectionState) {
                                BroadcastConnectionState.LIVE -> Color(0xFFDC2626)
                                BroadcastConnectionState.CONNECTING -> Color(0xFFD97706)
                                BroadcastConnectionState.ERROR -> Color(0xFF7F1D1D)
                                BroadcastConnectionState.IDLE -> Color(0xFF334155)
                            }
                        ) {
                            Text(
                                text = when (connectionState) {
                                    BroadcastConnectionState.LIVE -> "🔴 LIVE · $elapsedText"
                                    BroadcastConnectionState.CONNECTING -> "🟡 연결 중..."
                                    BroadcastConnectionState.ERROR -> "⚠️ 연결 오류"
                                    BroadcastConnectionState.IDLE -> "⚪ 대기 중"
                                },
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 11.5.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        if (connectionState == BroadcastConnectionState.LIVE && liveBitrateKbps > 0) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color.Black.copy(alpha = 0.65f)
                            ) {
                                Text(
                                    "${liveBitrateKbps} kbps",
                                    color = Color(0xFF4ADE80),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            modifier = Modifier.clickable { showSettingsSheet = !showSettingsSheet },
                            shape = RoundedCornerShape(8.dp),
                            color = Color.White.copy(alpha = 0.18f)
                        ) {
                            Text(
                                "⚙️ 키/링크 설정",
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        Surface(
                            modifier = Modifier.clickable {
                                stopBroadcastCleanly(userInitiated = false)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = Color.White.copy(alpha = 0.18f)
                        ) {
                            Text(
                                "✕ 닫기",
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Text(
                    text = "$guardName · $statusMessage",
                    color = Color(0xFFE2E8F0),
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // 3. 유튜브 RTMPS 키/시청 링크 설정 오버레이 카드
            if (showSettingsSheet) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .align(Alignment.Center)
                        .heightIn(max = 520.dp),
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF0F172A).copy(alpha = 0.96f),
                    border = BorderStroke(1.dp, Color(0xFF334155))
                ) {
                    Column(
                        modifier = Modifier
                            .padding(16.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "🎬 YouTube RTMPS 바디캠 설정",
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp
                            )
                            Text(
                                "닫기 ✕",
                                color = Color(0xFF94A3B8),
                                fontSize = 12.sp,
                                modifier = Modifier.clickable { showSettingsSheet = false }
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF1E293B)
                        ) {
                            Text(
                                "💡 구독자 0명도 송출 가능 (단, 유튜브 스튜디오 최초 라이브 24시간 활성화 1회 필요)\n" +
                                    "🔒 스트림 키는 이 휴대폰에만 암호화 없이 로컬 보관되며 보호자·서버로 전송되지 않습니다.",
                                color = Color(0xFFBAE6FD),
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                modifier = Modifier.padding(10.dp)
                            )
                        }

                        // RTMPS 서버 주소
                        Text("RTMPS 서버 URL (기본값 권장)", color = Color(0xFFCBD5E1), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = ingestUrl,
                            onValueChange = { ingestUrl = it },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text(YouTubeStreamHelper.DEFAULT_YOUTUBE_RTMPS_INGEST, fontSize = 12.sp) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = Color(0xFF38BDF8),
                                unfocusedBorderColor = Color(0xFF475569)
                            )
                        )

                        // 스트림 키
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("유튜브 스트림 키 (필수 · 로컬 전용)", color = Color(0xFFFCA5A5), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            Text(
                                if (showStreamKey) "숨기기" else "보기",
                                color = Color(0xFF38BDF8),
                                fontSize = 11.sp,
                                modifier = Modifier.clickable { showStreamKey = !showStreamKey }
                            )
                        }
                        OutlinedTextField(
                            value = streamKey,
                            onValueChange = { streamKey = it },
                            singleLine = true,
                            visualTransformation = if (showStreamKey) VisualTransformation.None else PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("xxxx-xxxx-xxxx-xxxx-xxxx", fontSize = 12.sp) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = Color(0xFFEF4444),
                                unfocusedBorderColor = Color(0xFF475569)
                            )
                        )

                        // 보호자 시청용 유튜브 링크
                        Text("보호자·관제실 시청용 유튜브 링크 또는 채널 ID", color = Color(0xFF86EFAC), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = watchUrl,
                            onValueChange = { watchUrl = it },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("https://youtube.com/live/... 또는 UC채널ID", fontSize = 12.sp) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = Color(0xFF22C55E),
                                unfocusedBorderColor = Color(0xFF475569)
                            )
                        )

                        // 화질 선택
                        Text("송출 화질 (차량 이동 중 720p 권장)", color = Color(0xFFCBD5E1), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BroadcastQuality.entries.forEach { q ->
                                val selected = selectedQuality == q
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable(enabled = connectionState != BroadcastConnectionState.LIVE) {
                                            selectedQuality = q
                                        },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) Color(0xFF0284C7) else Color(0xFF1E293B),
                                    border = BorderStroke(1.dp, if (selected) Color(0xFF38BDF8) else Color(0xFF475569))
                                ) {
                                    Text(
                                        q.label,
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp)
                                    )
                                }
                            }
                        }

                        // 활성 배차 연동 옵션
                        if (activeOrders.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "진행 중 배차 ${activeOrders.size}건에 시청 링크 자동 연동",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Switch(
                                    checked = syncAllActiveOrders,
                                    onCheckedChange = { syncAllActiveOrders = it }
                                )
                            }
                            if (!syncAllActiveOrders) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    activeOrders.forEach { order ->
                                        val picked = selectedOrderId == order.id
                                        Surface(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { selectedOrderId = order.id },
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (picked) Color(0xFF0369A1) else Color(0xFF1E293B)
                                        ) {
                                            Text(
                                                "${if (picked) "✅ " else "○ "}${order.petName} · ${order.hospitalName} (${order.ownerName})",
                                                color = Color.White,
                                                fontSize = 11.5.sp,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Button(
                            onClick = {
                                YouTubeStreamHelper.saveGuardConfig(
                                    context,
                                    guardAccountId,
                                    YouTubeStreamHelper.GuardStreamConfig(
                                        ingestUrl = ingestUrl.trim().ifBlank { YouTubeStreamHelper.DEFAULT_YOUTUBE_RTMPS_INGEST },
                                        streamKey = streamKey.trim(),
                                        watchUrl = watchUrl.trim()
                                    )
                                )
                                if (connectionState == BroadcastConnectionState.LIVE) {
                                    syncCloudLiveState(isLive = true)
                                }
                                showSettingsSheet = false
                                Toast.makeText(context, "✅ 유튜브 바디캠 설정이 안전하게 저장되었습니다.", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                        ) {
                            Text("저장 후 카메라로 돌아가기", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 4. 하단 카메라 제어 + 송출 시작/중지 컨트롤 바
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(Color.Black.copy(alpha = 0.65f))
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 카메라 전환
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable {
                            try {
                                rtmpCameraRef?.switchCamera()
                            } catch (e: Exception) {
                                Toast.makeText(context, "카메라 전환 불가: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                            }
                        }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("🔄", fontSize = 18.sp)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("전/후면", color = Color.White, fontSize = 10.5.sp)
                    }

                    // 마이크 음소거
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable {
                            val nextMuted = !isAudioMuted
                            isAudioMuted = nextMuted
                            try {
                                if (nextMuted) rtmpCameraRef?.disableAudio() else rtmpCameraRef?.enableAudio()
                            } catch (_: Exception) {}
                        }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(if (isAudioMuted) Color(0xFFDC2626) else Color.White.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(if (isAudioMuted) "🔇" else "🎙️", fontSize = 18.sp)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(if (isAudioMuted) "음소거됨" else "마이크 ON", color = Color.White, fontSize = 10.5.sp)
                    }

                    // 플래시(손전등)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable {
                            val cam = rtmpCameraRef ?: return@clickable
                            try {
                                if (isTorchOn) {
                                    cam.disableLantern()
                                    isTorchOn = false
                                } else {
                                    cam.enableLantern()
                                    isTorchOn = true
                                }
                            } catch (_: Exception) {
                                Toast.makeText(context, "현재 카메라에서는 플래시를 사용할 수 없습니다.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(if (isTorchOn) Color(0xFFF59E0B) else Color.White.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("🔦", fontSize = 18.sp)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(if (isTorchOn) "라이트 ON" else "라이트", color = Color.White, fontSize = 10.5.sp)
                    }
                }

                // 메인 송출 시작/종료 버튼
                val isLiveOrConnecting = connectionState == BroadcastConnectionState.LIVE ||
                    connectionState == BroadcastConnectionState.CONNECTING
                Button(
                    onClick = {
                        if (isLiveOrConnecting) {
                            stopBroadcastCleanly(userInitiated = true)
                        } else {
                            startBroadcast()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isLiveOrConnecting) Color(0xFF475569) else Color(0xFFDC2626)
                    )
                ) {
                    Text(
                        text = when (connectionState) {
                            BroadcastConnectionState.LIVE -> "⏹ 유튜브 바디캠 송출 종료"
                            BroadcastConnectionState.CONNECTING -> "⏳ 연결 취소"
                            else -> "🔴 유튜브 바디캠 실시간 송출 시작"
                        },
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp
                    )
                }
            }
        }
    }
}
