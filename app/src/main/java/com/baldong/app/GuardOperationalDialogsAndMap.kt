@file:Suppress(
    "UNUSED_PARAMETER",
    "UNUSED_VARIABLE",
    "DEPRECATION",
    "SetJavaScriptEnabled",
    "SimpleDateFormat",
    "OPT_IN_IS_NOT_SPECIFIED",
    "SpellCheckingInspection",
    "RemoveRedundantQualifierName",
    "UnnecessaryOptInAnnotation",
    "KDocMissingDocumentation",
    "UseUriToUri"
)

package com.baldong.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import com.baldong.app.data.firebase.FirebaseSyncManager
import com.baldong.app.data.model.BookingItem
import com.baldong.app.data.model.ChatMessage
import com.baldong.app.util.AuthSecurityHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// =========================================================================
// 🚨 3. 현장 응급 호출 (SOS) 다이얼로그
// =========================================================================
@Composable
fun GuardEmergencySosDialog(
    guardName: String,
    carPlate: String,
    lat: Double,
    lng: Double,
    areaLabel: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var sosReason by remember { mutableStateOf("이송 중 반려동물 응급 증상 발생") }
    var isSendingSos by remember { mutableStateOf(false) }

    val emergencyHospitals = listOf(
        Triple("부산 24시 동행동물의료센터 (북구 덕천)", "0507-1481-7599", "부산 북구 덕천동 561-2"),
        Triple("부산 24시 연산동물의료센터 (연제구)", "051-791-0175", "부산 연제구 연산동 1953-1"),
        Triple("24시 이솔동물의료센터 (사하구 하단)", "051-711-7566", "부산 사하구 하단동 534-7"),
        Triple("해바른동물메디컬센터 24시 (해운대)", "051-998-0075", "부산 해운대구 우동 524-5"),
        Triple("24시 리본동물의료센터 (동래 명륜)", "051-711-0006", "부산 동래구 명륜동 506-13")
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("🚨", fontSize = 22.sp)
                Text("현장 응급 호출 (SOS)", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = Color(0xFFDC2626))
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFFEF2F2),
                    border = BorderStroke(1.dp, Color(0xFFFECACA)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("📍 현재 GPS: $areaLabel", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF991B1B))
                        OutlinedTextField(
                            value = sosReason,
                            onValueChange = { sosReason = it },
                            label = { Text("긴급 상황 내용", fontSize = 11.sp) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        Button(
                            enabled = !isSendingSos,
                            onClick = {
                                isSendingSos = true
                                FirebaseSyncManager.sendGuardSosAlert(
                                    guardName = guardName,
                                    carPlate = carPlate,
                                    lat = lat,
                                    lng = lng,
                                    reason = sosReason.ifBlank { "긴급 호출" }
                                ) { ok ->
                                    isSendingSos = false
                                    Toast.makeText(
                                        context,
                                        if (ok) "🚨 현재 GPS 위치와 함께 본사 관제실에 긴급 SOS가 접수되었습니다!"
                                        else "SOS 클라우드 전송 실패 — 아래 직통 전화로 즉시 연락하세요!",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                if (isSendingSos) "⏳ 긴급 위치 전송 중..." else "📡 본사 관제실 긴급 SOS 알림 전송",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = Color.White
                            )
                        }
                    }
                }

                // 본사 관제실 & 119 직통 전화
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = { dialPhoneSafely(context, AuthSecurityHelper.OFFICIAL_SUPPORT_PHONE) },
                        modifier = Modifier.weight(1.3f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F172A)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("📞 본사 관제실 직통", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    OutlinedButton(
                        onClick = { dialPhoneSafely(context, "119") },
                        modifier = Modifier.weight(0.7f),
                        border = BorderStroke(1.dp, Color(0xFFDC2626)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("🚑 119", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626))
                    }
                }

                Text("🏥 부산 24시 응급 거점 동물병원 즉시 연결", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = Color(0xFF0F172A))

                emergencyHospitals.forEach { (name, phone, addr) ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(name, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = Color(0xFF0F172A))
                                Text(phone, fontSize = 10.5.sp, color = Color(0xFF0284C7))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(
                                    onClick = { dialPhoneSafely(context, phone) },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("📞 전화", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF16A34A))
                                }
                                TextButton(
                                    onClick = { launchExternalNavApp(context, "tmap", addr) },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("🧭 내비", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2563EB))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("닫기", fontWeight = FontWeight.Bold) }
        }
    )
}

// =========================================================================
// 📱 4. 가드 전용 원터치 안심 문자 / 알림톡 발송 팝업
// =========================================================================
@Composable
fun GuardQuickNotificationDialog(
    order: BookingItem,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val phone = remember(order.ownerPhone, order.ownerName, order.symptomNote) {
        resolveOrderOwnerPhone(order)
    }

    val templates = listOf(
        "🚗 픽업 출발" to "[발자국동행] ${order.petName} 아이 픽업을 위해 발동 케어카가 자택으로 출발했습니다. (예상 15분 후 도착)",
        "🐾 픽업 완료" to "[발자국동행] ${order.petName} 아이를 안전하게 인계받아 케어카에 탑승했습니다. ${order.hospitalName}(으)로 이동 중이며 앱에서 실시간 바디캠 라이브를 보실 수 있습니다.",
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
                Text(
                    "수신: ${order.ownerName}" + if (phone.isNotBlank()) " ($phone)" else " (전화번호 미등록)",
                    fontSize = 11.sp,
                    color = Color(0xFF0284C7)
                )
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
                                            timestamp = SimpleDateFormat("a hh:mm", Locale.KOREA).format(Date())
                                        )
                                        FirebaseSyncManager.sendChatMessage(order.id, chatMsg)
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
                                        if (phone.isBlank()) {
                                            Toast.makeText(context, "보호자 전화번호가 등록되어 있지 않습니다.", Toast.LENGTH_SHORT).show()
                                            return@Button
                                        }
                                        try {
                                            val smsIntent = Intent(Intent.ACTION_SENDTO).apply {
                                                data = Uri.parse("smsto:$phone")
                                                putExtra("sms_body", text)
                                            }
                                            context.startActivity(smsIntent)
                                        } catch (_: Exception) {
                                            try {
                                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_TEXT, text)
                                                }
                                                context.startActivity(Intent.createChooser(shareIntent, "안심 문자 발송"))
                                            } catch (_: Exception) {
                                                Toast.makeText(context, "문자 또는 공유 앱을 열 수 없습니다.", Toast.LENGTH_SHORT).show()
                                            }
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

// =========================================================================
// 🗺️ 5. 가드 전용 186개 병원 실시간 관제 지도 (내비 스킴 연동 + 실시간 GPS 반영)
// =========================================================================
@Composable
fun GuardMapScreen(
    guardName: String = "",
    guardLat: Double = 35.0957,
    guardLng: Double = 128.9182
) {
    val context = LocalContext.current
    val pref = remember { context.getSharedPreferences("BaljagukAppDiskPrefs", Context.MODE_PRIVATE) }
    var carLat by remember {
        mutableDoubleStateOf(if (guardLat > 1.0) guardLat else pref.getString("guard_last_lat", null)?.toDoubleOrNull() ?: 35.0830000)
    }
    var carLng by remember {
        mutableDoubleStateOf(if (guardLng > 1.0) guardLng else pref.getString("guard_last_lng", null)?.toDoubleOrNull() ?: 128.8950000)
    }

    var webViewRef by remember { mutableStateOf<android.webkit.WebView?>(null) }
    var selectedLocationKey by remember { mutableStateOf("all") }

    // 실시간 가드 GPS 변경 시 지도 차량 핀 자동 갱신
    LaunchedEffect(guardLat, guardLng) {
        if (guardLat > 1.0 && guardLng > 1.0) {
            carLat = guardLat
            carLng = guardLng
            try {
                webViewRef?.evaluateJavascript("if (typeof updateCarGps === 'function') { updateCarGps($carLat, $carLng); }", null)
            } catch (_: Exception) {}
        }
    }

    // 🛡️ 컴포저블 이탈 시 WebView 메모리 안전 해제 (현재 로그인 가드 전용 GPS 구독)
    DisposableEffect(guardName) {
        val gpsListener = FirebaseSyncManager.listenToGuardGps(guardName = guardName) { lat, lng ->
            if (lat > 1.0 && lng > 1.0) {
                carLat = lat
                carLng = lng
                try {
                    webViewRef?.evaluateJavascript("if (typeof updateCarGps === 'function') { updateCarGps($lat, $lng); }", null)
                } catch (_: Exception) {}
            }
        }
        onDispose {
            gpsListener?.remove()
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
        // 관제 헤더 카드 (186개 전체 병원 현행화)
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
                    Text("🗺️ 가드 전용 186개 병원 실시간 관제 지도", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 14.5.sp)
                    Surface(shape = RoundedCornerShape(20.dp), color = Color(0xFF10B981)) {
                        Text("🟢 관리자 지도 연동", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                    }
                }
                Text("부산·양산 186개 제휴 병원 정밀 좌표 및 T-Map 길안내가 실시간 GPS와 연동됩니다.", fontSize = 11.sp, color = Color(0xFF94A3B8))
            }
        }

        // 빠른 핀 이동 선택 칩
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                "car" to "🚙 내 케어카",
                "hosp1" to "🏥 덕천 동행",
                "hosp2" to "🏥 연산 연산",
                "hosp3" to "🏥 하단 이솔",
                "hosp4" to "🏥 하단오거리",
                "hosp5" to "🏥 명지 이로운",
                "hosp6" to "🏥 양산 에스",
                "hosp7" to "🏥 양산 힐스",
                "hosp8" to "🏥 동래 리본",
                "hosp86" to "🏥 해운대 해바른",
                "all" to "🗺️ 전체 보기"
            ).forEach { (key, label) ->
                FilterChip(
                    selected = (selectedLocationKey == key),
                    onClick = {
                        selectedLocationKey = key
                        try {
                            webViewRef?.evaluateJavascript("focusLocation('$key');", null)
                        } catch (_: Exception) {}
                    },
                    label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                )
            }
        }

        // 고화질 실시간 관제 지도 뷰어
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
                        settings.allowContentAccess = false
                        @Suppress("DEPRECATION")
                        settings.allowFileAccessFromFileURLs = false
                        @Suppress("DEPRECATION")
                        settings.allowUniversalAccessFromFileURLs = false
                        settings.setSupportZoom(false)
                        settings.builtInZoomControls = false
                        settings.displayZoomControls = false
                        settings.cacheMode = android.webkit.WebSettings.LOAD_NO_CACHE
                        settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        webChromeClient = object : android.webkit.WebChromeClient() {
                            override fun onConsoleMessage(consoleMessage: android.webkit.ConsoleMessage?): Boolean {
                                if (BuildConfig.DEBUG) {
                                    android.util.Log.d("GuardMapWebView", "${consoleMessage?.message()} (Line ${consoleMessage?.lineNumber()})")
                                }
                                return true
                            }
                        }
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
                                    view?.evaluateJavascript("if (typeof initMapEngine === 'function') { initMapEngine(); } updateCarGps($carLat, $carLng);", null)
                                } catch (_: Exception) {}
                            }

                            // 🧭 tel:, tmap://, kakaomap://, kakaonavi://, nmap:// 모두 외부 앱/폴백 실행
                            override fun shouldOverrideUrlLoading(view: android.webkit.WebView?, request: android.webkit.WebResourceRequest?): Boolean {
                                val url = request?.url?.toString() ?: return false
                                return when {
                                    url.startsWith("tel:") -> {
                                        dialPhoneSafely(ctx, url.removePrefix("tel:"))
                                        true
                                    }
                                    url.startsWith("tmap://") || url.startsWith("kakaomap://") ||
                                        url.startsWith("kakaonavi://") || url.startsWith("nmap://") -> {
                                        try {
                                            ctx.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).apply {
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            })
                                        } catch (_: Exception) {
                                            val nameParam = request.url.getQueryParameter("name")
                                                ?: request.url.getQueryParameter("q")
                                                ?: request.url.getQueryParameter("query")
                                                ?: ""
                                            if (nameParam.isNotBlank()) {
                                                launchExternalNavApp(ctx, "naver", nameParam)
                                            } else {
                                                Toast.makeText(ctx, "내비게이션 앱이 설치되어 있지 않습니다.", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                        true
                                    }
                                    else -> false
                                }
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
