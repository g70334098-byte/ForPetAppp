@file:Suppress(
    "UNUSED_PARAMETER",
    "UNUSED_VARIABLE",
    "DEPRECATION",
    "OPT_IN_IS_NOT_SPECIFIED",
    "SpellCheckingInspection",
    "KDocMissingDocumentation"
)

package com.baldong.app

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import com.baldong.app.data.firebase.AdminOpsSyncManager
import com.baldong.app.data.firebase.FirebaseSyncManager
import com.baldong.app.data.model.BookingItem
import com.baldong.app.util.AuthSecurityHelper
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun parseWonAmount(priceText: String): Int {
    val wonMatch = Regex("""([\d,]+)\s*원""").find(priceText)
    if (wonMatch != null) {
        return wonMatch.groupValues[1].replace(",", "").toIntOrNull() ?: 0
    }
    return 0
}

private fun formatAdminTimestamp(millis: Long): String {
    if (millis <= 0L) return "-"
    return try {
        SimpleDateFormat("MM/dd HH:mm", Locale.KOREA).format(Date(millis))
    } catch (_: Exception) {
        "-"
    }
}

// 👑 총괄 관리자 전용 통합 대시보드 화면 (전면 오류 수정 & 실시간 서버 제어 버전)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminMainDashboardScreen(adminName: String = "최지훈 대표님", onLogout: () -> Unit) {
    val context = LocalContext.current
    var selectedAdminTab by remember { mutableIntStateOf(0) } // 0: 예약/배차, 1: 회원/포인트, 2: 정산/SOS, 3: 공지/푸시
    var lastAdminBackPressTime by remember { mutableLongStateOf(0L) }
    var searchQuery by remember { mutableStateOf("") }
    var syncErrorMessage by remember { mutableStateOf<String?>(null) }

    // 확인 팝업 상태들
    var orderToCancel by remember { mutableStateOf<BookingItem?>(null) }
    var orderToSettleOrRefund by remember { mutableStateOf<BookingItem?>(null) }
    var memberForCustomPoints by remember { mutableStateOf<FirebaseSyncManager.AdminCloudUser?>(null) }

    // 공지/푸시 작성 상태
    var broadcastTitle by remember { mutableStateOf("") }
    var broadcastBody by remember { mutableStateOf("") }
    var isSendingBroadcast by remember { mutableStateOf(false) }

    BackHandler(enabled = (selectedAdminTab != 0)) {
        selectedAdminTab = 0
    }

    BackHandler(enabled = (selectedAdminTab == 0)) {
        val now = System.currentTimeMillis()
        if (now - lastAdminBackPressTime < 2000L) {
            onLogout()
        } else {
            lastAdminBackPressTime = now
            Toast.makeText(context, "한 번 더 누르면 관리자 로그아웃됩니다.", Toast.LENGTH_SHORT).show()
        }
    }

    val adminMembersList = remember { mutableStateListOf<FirebaseSyncManager.AdminCloudUser>() }
    val adminBookingOrders = remember {
        mutableStateListOf<BookingItem>().apply {
            addAll(PersistentStorageManager.loadBookingList(context, "ADMIN_ALL"))
        }
    }
    val sosAlerts = remember { mutableStateListOf<AdminOpsSyncManager.GuardSosAlert>() }
    val settlementRequests = remember { mutableStateListOf<FirebaseSyncManager.GuardSettlementRequest>() }
    val guardLiveStatuses = remember { mutableStateListOf<AdminOpsSyncManager.GuardLiveStatus>() }

    // ☁️ 실시간 Cloud Firestore 오더·회원·SOS·정산신청·가드출근상태 동기화 리스너
    DisposableEffect(Unit) {
        val userListener = FirebaseSyncManager.listenToCloudUsersDetailed(
            onUsersUpdated = { cloudUsers ->
                syncErrorMessage = null
                adminMembersList.clear()
                adminMembersList.addAll(cloudUsers)
            },
            onError = { errMsg ->
                syncErrorMessage = "회원 DB 동기화 오류: $errMsg (관리자 재로그인 후 다시 시도해 주세요)"
            }
        )
        val orderListener = FirebaseSyncManager.listenToCloudOrders { cloudOrders ->
            adminBookingOrders.clear()
            adminBookingOrders.addAll(cloudOrders)
            PersistentStorageManager.saveBookingList(context, cloudOrders, "ADMIN_ALL")
        }
        val sosListener = AdminOpsSyncManager.listenToGuardSosAlerts { alerts ->
            sosAlerts.clear()
            sosAlerts.addAll(alerts)
        }
        val settlementListener = AdminOpsSyncManager.listenToAllSettlementRequests { reqs ->
            settlementRequests.clear()
            settlementRequests.addAll(reqs)
        }
        val guardLiveListeners = AdminOpsSyncManager.listenToAllGuardLiveStatuses { statuses ->
            guardLiveStatuses.clear()
            guardLiveStatuses.addAll(statuses)
        }
        onDispose {
            userListener?.remove()
            orderListener?.remove()
            sosListener?.remove()
            settlementListener?.remove()
            guardLiveListeners.forEach { it.remove() }
        }
    }

    // 💰 환불/취소 건을 제외한 정확한 원화 금액 합산
    val isExcludedOrder: (BookingItem) -> Boolean = { order ->
        order.dispatchStatus.equals("REFUNDED", ignoreCase = true) ||
            order.dispatchStatus.equals("CANCELLED", ignoreCase = true) ||
            order.status.contains("환불") ||
            order.status.contains("취소")
    }
    val todayTotalAmount = adminBookingOrders
        .filterNot(isExcludedOrder)
        .sumOf { order ->
            parseWonAmount(order.estimatedPrice) +
                if (order.extraFeeAmount > 0 && order.extraFeePaid) order.extraFeeAmount else 0
        }
    val formattedTotalAmount = NumberFormat.getNumberInstance(Locale.KOREA).format(todayTotalAmount)
    val activeOrdersCount = adminBookingOrders.count { !it.isCompleted && !isExcludedOrder(it) }
    val activeSosAlerts = sosAlerts.filter { it.isActive }
    val pendingSettlementCount = settlementRequests.count { it.status == "입금 대기" }

    val filteredOrders = remember(adminBookingOrders.toList(), searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) adminBookingOrders.toList()
        else adminBookingOrders.filter {
            it.petName.contains(q, ignoreCase = true) ||
                it.ownerName.contains(q, ignoreCase = true) ||
                it.hospitalName.contains(q, ignoreCase = true) ||
                it.assignedGuardName.contains(q, ignoreCase = true) ||
                it.status.contains(q, ignoreCase = true)
        }
    }

    val filteredMembers = remember(adminMembersList.toList(), searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) adminMembersList.toList()
        else adminMembersList.filter {
            it.name.contains(q, ignoreCase = true) ||
                it.phone.contains(q, ignoreCase = true) ||
                it.email.contains(q, ignoreCase = true) ||
                it.petSummary.contains(q, ignoreCase = true)
        }
    }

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
                            Text("발자국동행 총괄 관리자 대시보드", fontWeight = FontWeight.Bold, fontSize = 15.5.sp)
                        }
                        Text("대표 계정: $adminName (Firebase 실인증 관리자)", fontSize = 11.sp, color = Color(0xFFD97706), fontWeight = FontWeight.Bold)
                    }
                },
                actions = {
                    TextButton(onClick = onLogout) {
                        Text("로그아웃", color = Color(0xFFDC2626), fontSize = 13.sp, fontWeight = FontWeight.Bold)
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
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 🚨 1. 가드 현장 응급 SOS 실시간 긴급 수신 배너 (미처리 SOS 발생 시 최상단 고정 노출)
            if (activeSosAlerts.isNotEmpty()) {
                val topSos = activeSosAlerts.first()
                val matchedGuard = AuthSecurityHelper.guardDirectory.firstOrNull {
                    it.name == topSos.guardName || topSos.guardName.contains(it.name.substringBefore(" "))
                }
                val guardPhone = matchedGuard?.phone ?: AuthSecurityHelper.OFFICIAL_SUPPORT_PHONE

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFDC2626),
                    border = BorderStroke(2.dp, Color(0xFFFCA5A5))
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
                            Text(
                                "🚨 가드 현장 응급 SOS 수신 (${activeSosAlerts.size}건)",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.5.sp,
                                color = Color.White
                            )
                            Text(
                                formatAdminTimestamp(topSos.createdAt),
                                fontSize = 11.sp,
                                color = Color(0xFFFEE2E2),
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            "👨‍✈️ ${topSos.guardName}${if (topSos.carPlate.isNotBlank()) " (${topSos.carPlate})" else ""} · ${topSos.reason}",
                            fontSize = 12.sp,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (topSos.lat > 1.0 && topSos.lng > 1.0) {
                            Text(
                                "📍 GPS: ${String.format(Locale.US, "%.5f", topSos.lat)}, ${String.format(Locale.US, "%.5f", topSos.lng)}",
                                fontSize = 11.sp,
                                color = Color(0xFFFECACA)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Button(
                                onClick = {
                                    val dialNum = guardPhone.replace(Regex("[^0-9+]"), "")
                                    try {
                                        context.startActivity(Intent(Intent.ACTION_DIAL, "tel:$dialNum".toUri()))
                                    } catch (_: Exception) {
                                        Toast.makeText(context, "전화 앱 실행 실패", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFFB91C1C)),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                            ) {
                                Text("📞 가드 전화", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                            }
                            if (topSos.lat > 1.0 && topSos.lng > 1.0) {
                                Button(
                                    onClick = {
                                        try {
                                            val mapUrl = "https://map.naver.com/v5/search/${topSos.lat},${topSos.lng}"
                                            context.startActivity(Intent(Intent.ACTION_VIEW, mapUrl.toUri()))
                                        } catch (_: Exception) {
                                            Toast.makeText(context, "지도 열기 실패", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF991B1B), contentColor = Color.White),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                                ) {
                                    Text("📍 위치 지도", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Button(
                                onClick = {
                                    AdminOpsSyncManager.resolveGuardSosAlert(topSos.id, adminName) { ok ->
                                        Toast.makeText(
                                            context,
                                            if (ok) "✅ [${topSos.guardName}] SOS 긴급 호출이 확인/처리 완료되었습니다."
                                            else "❌ SOS 상태 반영 실패 (권한/네트워크 확인)",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A), contentColor = Color.White),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                            ) {
                                Text("✅ 처리 완료", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }
            }

            // 동기화 오류 알림 배너 (문제 발생 시 투명하게 노출)
            syncErrorMessage?.let { err ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFFEF2F2),
                    border = BorderStroke(1.dp, Color(0xFFFCA5A5))
                ) {
                    Text(
                        "⚠️ $err",
                        color = Color(0xFFB91C1C),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            // 요약 대시보드 카드 + 🟢 가드 실시간 출근/운행 상태 바
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("📊 발자국동행 실시간 실적 & 운용 현황", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF38BDF8))
                    HorizontalDivider(color = Color.White.copy(alpha = 0.2f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("👥 실가입 회원", fontSize = 10.sp, color = Color(0xFF94A3B8))
                            Text("${adminMembersList.size} 명", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("🚘 진행/전체 오더", fontSize = 10.sp, color = Color(0xFF94A3B8))
                            Text("$activeOrdersCount / ${adminBookingOrders.size} 건", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF4ADE80))
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("💰 유효 결제액", fontSize = 10.sp, color = Color(0xFF94A3B8))
                            Text("${formattedTotalAmount}원", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFFFBBF24))
                        }
                    }

                    // 🟢 3. 가드별 실시간 출근/운행 가능 상태 스트립
                    HorizontalDivider(color = Color.White.copy(alpha = 0.15f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val onlineCount = AuthSecurityHelper.guardDirectory.count { profile ->
                            guardLiveStatuses.firstOrNull {
                                it.guardName == profile.name || it.guardName.contains(profile.name.substringBefore(" "))
                            }?.isOnline == true
                        }
                        Text(
                            "가드 출근($onlineCount/${AuthSecurityHelper.guardDirectory.size}):",
                            fontSize = 10.5.sp,
                            color = Color(0xFF94A3B8),
                            fontWeight = FontWeight.Bold
                        )
                        AuthSecurityHelper.guardDirectory.forEach { profile ->
                            val live = guardLiveStatuses.firstOrNull {
                                it.guardName == profile.name || it.guardName.contains(profile.name.substringBefore(" "))
                            }
                            val isOn = live?.isOnline == true
                            val districts = live?.serviceDistricts?.takeIf { it.isNotEmpty() } ?: listOf("부산 전체")
                            val distSummary = if (districts.size <= 2) districts.joinToString("·")
                                else "${districts.take(2).joinToString("·")} 외 ${districts.size - 2}"
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = if (isOn) Color(0xFF14532D) else Color(0xFF1E293B),
                                border = BorderStroke(1.dp, if (isOn) Color(0xFF22C55E) else Color(0xFF475569))
                            ) {
                                Text(
                                    "${if (isOn) "🟢" else "⚫"} ${profile.name.substringBefore(" ")} · ${if (isOn) "운행중" else "퇴근"} · 📍$distSummary",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isOn) Color(0xFF86EFAC) else Color(0xFFCBD5E1),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 상단 4개 탭 (예약/배차 · 회원/포인트 · 정산/SOS · 공지/푸시)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = (selectedAdminTab == 0),
                    onClick = { selectedAdminTab = 0 },
                    label = { Text("🚘 예약/배차", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
                )
                FilterChip(
                    selected = (selectedAdminTab == 1),
                    onClick = { selectedAdminTab = 1 },
                    label = { Text("👥 회원/포인트", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
                )
                val opsBadge = pendingSettlementCount + activeSosAlerts.size
                FilterChip(
                    selected = (selectedAdminTab == 2),
                    onClick = { selectedAdminTab = 2 },
                    label = {
                        Text(
                            if (opsBadge > 0) "💸 정산/SOS ($opsBadge)" else "💸 정산/SOS",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (opsBadge > 0 && selectedAdminTab != 2) Color(0xFFDC2626) else Color.Unspecified,
                            maxLines = 1
                        )
                    }
                )
                FilterChip(
                    selected = (selectedAdminTab == 3),
                    onClick = { selectedAdminTab = 3 },
                    label = { Text("📢 공지/푸시", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
                )
            }

            // 검색 바 (예약/회원 탭 공용)
            if (selectedAdminTab == 0 || selectedAdminTab == 1) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            if (selectedAdminTab == 0) "🔍 반려동물·보호자·병원·가드명 검색" else "🔍 회원명·전화번호·이메일·반려동물 검색",
                            fontSize = 12.sp
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            TextButton(onClick = { searchQuery = "" }) {
                                Text("✕", fontWeight = FontWeight.Bold, color = Color.Gray)
                            }
                        }
                    }
                )
            }

            when (selectedAdminTab) {
                0 -> {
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
                                Text("🚘 전체 예약 및 배차 통제 목록", fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = Color(0xFF0F172A))
                                Text("표시 ${filteredOrders.size}건", fontSize = 12.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Bold)
                            }
                        }

                        if (filteredOrders.isEmpty()) {
                            item {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color.White,
                                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                                ) {
                                    Text(
                                        "표시할 예약/배차 건이 없습니다.",
                                        fontSize = 12.sp,
                                        color = Color.Gray,
                                        modifier = Modifier.padding(24.dp)
                                    )
                                }
                            }
                        } else {
                            items(filteredOrders, key = { it.id }) { order ->
                                val resolvedGuard = AuthSecurityHelper.resolveGuardForBooking(order.assignedGuardName, order.vehicleInfo)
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
                                                Text(
                                                    order.serviceType,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF0284C7),
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                            Text(
                                                order.status,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (
                                                    order.status.contains("환불") ||
                                                    order.status.contains("거절") ||
                                                    order.status.contains("취소") ||
                                                    order.dispatchStatus.equals("CANCELLED", ignoreCase = true) ||
                                                    order.dispatchStatus.equals("REFUNDED", ignoreCase = true)
                                                ) Color(0xFFDC2626) else Color(0xFF16A34A),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        HorizontalDivider()

                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(if (order.species == "강아지") "🐶" else "🐱", fontSize = 22.sp)
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text("${order.petName} (${order.ownerName})", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                                Text("🏥 방문 병원: ${order.hospitalName}", fontSize = 12.sp, color = Color(0xFF334155))
                                                Text("👨‍✈️ 배차 가드: ${order.assignedGuardName.ifBlank { resolvedGuard.name }} (${resolvedGuard.plateNumber})", fontSize = 11.5.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.SemiBold)
                                                Text("⏰ 일시: ${order.time} | 💳 ${order.estimatedPrice}", fontSize = 11.sp, color = Color.Gray)
                                                if (order.extraFeeAmount > 0) {
                                                    val formattedExtra = NumberFormat.getNumberInstance(Locale.KOREA).format(order.extraFeeAmount)
                                                    val extraReasonSuffix = if (order.extraFeeReason.isNotBlank()) " (${order.extraFeeReason})" else ""
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = if (order.extraFeePaid) Color(0xFFDCFCE7) else Color(0xFFFEE2E2)
                                                    ) {
                                                        Text(
                                                            if (order.extraFeePaid) "💳 추가금 +${formattedExtra}원 완납$extraReasonSuffix"
                                                            else "⏳ 추가금 +${formattedExtra}원 미결제$extraReasonSuffix",
                                                            fontSize = 10.5.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (order.extraFeePaid) Color(0xFF15803D) else Color(0xFFB91C1C),
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            val canDispatchGuard = !order.isCompleted &&
                                                !order.status.contains("취소") &&
                                                !order.status.contains("환불") &&
                                                !order.dispatchStatus.contains("취소")
                                            Button(
                                                enabled = canDispatchGuard,
                                                onClick = {
                                                    val guards = AuthSecurityHelper.guardDirectory.filter { !it.isDeleted }
                                                    if (guards.isEmpty()) {
                                                        Toast.makeText(context, "배정 가능한 활성 가드가 없습니다.", Toast.LENGTH_SHORT).show()
                                                        return@Button
                                                    }
                                                    val currentIdx = guards.indexOfFirst { it.name == order.assignedGuardName }
                                                    val nextGuard = guards[(currentIdx + 1) % guards.size]
                                                    FirebaseSyncManager.respondToGuardDispatch(
                                                        context = context,
                                                        booking = order,
                                                        accept = true,
                                                        guardName = nextGuard.name,
                                                        carPlate = nextGuard.vehicleLabel,
                                                        allowAdminReassign = true,
                                                        onResultWithMessage = { _, msg ->
                                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                                        }
                                                    )
                                                },
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(8.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                                            ) {
                                                Text(
                                                    if (canDispatchGuard) "👨‍✈️ 가드 배차" else "배차 불가",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }

                                            Button(
                                                onClick = { orderToSettleOrRefund = order },
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(8.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                                            ) {
                                                Text("💳 정산/환불", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }

                                            Button(
                                                onClick = { orderToCancel = order },
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(8.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                                            ) {
                                                Text("🗑️ DB 삭제", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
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
                                Text("👥 전체 가입 회원 DB 및 포인트 제어", fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = Color(0xFF0F172A))
                                Text("총 ${filteredMembers.size}명", fontSize = 12.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Bold)
                            }
                        }

                        if (filteredMembers.isEmpty()) {
                            item {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color.White,
                                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                                ) {
                                    Text(
                                        "조회된 가입 회원이 없습니다.",
                                        fontSize = 12.sp,
                                        color = Color.Gray,
                                        modifier = Modifier.padding(24.dp)
                                    )
                                }
                            }
                        } else {
                            items(filteredMembers, key = { it.docId }) { member ->
                                val providerBadge = when (member.provider) {
                                    "Google" -> "🔴 Google"
                                    "Kakao" -> "💛 카카오톡"
                                    "Naver" -> "💚 네이버"
                                    else -> "🔐 일반"
                                }
                                val formattedMemberPts = NumberFormat.getNumberInstance(Locale.KOREA).format(member.points)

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
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("👤", fontSize = 20.sp)
                                                Column {
                                                    Text(member.name, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                                    Text("📞 ${member.phone}", fontSize = 12.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Bold)
                                                }
                                            }

                                            Surface(shape = RoundedCornerShape(20.dp), color = Color(0xFFFEF3C7)) {
                                                Text(
                                                    "💰 ${formattedMemberPts}P",
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 12.sp,
                                                    color = Color(0xFFD97706),
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                                )
                                            }
                                        }

                                        Text(
                                            "$providerBadge${if (member.email.isNotBlank()) " · ${member.email}" else ""}",
                                            fontSize = 11.5.sp,
                                            color = Color(0xFF475569)
                                        )
                                        Text(
                                            "🐾 등록 반려동물: ${member.petSummary}",
                                            fontSize = 11.5.sp,
                                            color = Color(0xFF64748B)
                                        )

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    val dialNum = member.phone.replace(Regex("[^0-9+]"), "")
                                                    if (dialNum.isBlank()) {
                                                        Toast.makeText(context, "등록된 연락처가 없습니다.", Toast.LENGTH_SHORT).show()
                                                    } else {
                                                        try {
                                                            context.startActivity(Intent(Intent.ACTION_DIAL, "tel:$dialNum".toUri()))
                                                        } catch (_: Exception) {
                                                            Toast.makeText(context, "전화 걸기 실패", Toast.LENGTH_SHORT).show()
                                                        }
                                                    }
                                                },
                                                modifier = Modifier.weight(0.8f),
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 6.dp)
                                            ) {
                                                Text("📞 전화", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                                            }

                                            Button(
                                                onClick = {
                                                    FirebaseSyncManager.adminAdjustUserPointsInCloud(
                                                        targetDocId = member.docId,
                                                        deltaPoints = 3000,
                                                        reasonTitle = "📸 [관리자 검토 승인] 생생후기 (사진+글) 3,000P 지급"
                                                    ) { ok, newPts ->
                                                        Toast.makeText(
                                                            context,
                                                            if (ok) "✅ [${member.name}]님께 +3,000P 실지급 완료! (보유: ${newPts}P)"
                                                            else "❌ 포인트 지급 실패 (권한 또는 회원 문서 확인 필요)",
                                                            Toast.LENGTH_LONG
                                                        ).show()
                                                    }
                                                },
                                                modifier = Modifier.weight(1.1f),
                                                shape = RoundedCornerShape(8.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                                                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 6.dp)
                                            ) {
                                                Text("📸 +3천P", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                            }

                                            Button(
                                                onClick = {
                                                    FirebaseSyncManager.adminAdjustUserPointsInCloud(
                                                        targetDocId = member.docId,
                                                        deltaPoints = 10000,
                                                        reasonTitle = "📝 [관리자 검토 승인] 블로그/유튜브 포스팅 10,000P 지급"
                                                    ) { ok, newPts ->
                                                        Toast.makeText(
                                                            context,
                                                            if (ok) "✅ [${member.name}]님께 +10,000P 실지급 완료! (보유: ${newPts}P)"
                                                            else "❌ 포인트 지급 실패 (권한 또는 회원 문서 확인 필요)",
                                                            Toast.LENGTH_LONG
                                                        ).show()
                                                    }
                                                },
                                                modifier = Modifier.weight(1.1f),
                                                shape = RoundedCornerShape(8.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED)),
                                                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 6.dp)
                                            ) {
                                                Text("📝 +1만P", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                            }

                                            OutlinedButton(
                                                onClick = { memberForCustomPoints = member },
                                                modifier = Modifier.weight(0.95f),
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 6.dp)
                                            ) {
                                                Text("💰 직접조정", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    // 💸 탭 2: 가드 주간 정산 승인/반려 & 🚨 SOS 응급 호출 관제 이력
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
                                Text("💸 가드 주간 정산 입금 신청 승인", fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = Color(0xFF0F172A))
                                Text("대기 ${pendingSettlementCount}건 / 총 ${settlementRequests.size}건", fontSize = 11.5.sp, color = Color(0xFFD97706), fontWeight = FontWeight.Bold)
                            }
                        }

                        if (settlementRequests.isEmpty()) {
                            item {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color.White,
                                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                                ) {
                                    Text(
                                        "접수된 가드 정산 입금 신청 내역이 없습니다.",
                                        fontSize = 12.sp,
                                        color = Color.Gray,
                                        modifier = Modifier.padding(18.dp)
                                    )
                                }
                            }
                        } else {
                            items(settlementRequests, key = { it.id }) { req ->
                                val isPending = req.status == "입금 대기"
                                val isApproved = req.status.contains("완료") || req.status.contains("승인")
                                val nf = NumberFormat.getNumberInstance(Locale.KOREA)
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(1.dp, if (isPending) Color(0xFFF59E0B) else Color(0xFFE2E8F0)),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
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
                                            Text("👨‍✈️ ${req.guardName} (${req.carPlate})", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = Color(0xFF0F172A))
                                            Surface(
                                                shape = RoundedCornerShape(20.dp),
                                                color = when {
                                                    isApproved -> Color(0xFFDCFCE7)
                                                    isPending -> Color(0xFFFEF3C7)
                                                    else -> Color(0xFFFEE2E2)
                                                }
                                            ) {
                                                Text(
                                                    req.status,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = when {
                                                        isApproved -> Color(0xFF15803D)
                                                        isPending -> Color(0xFFB45309)
                                                        else -> Color(0xFFB91C1C)
                                                    },
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            "🏦 입금 계좌: ${req.bankAccount.ifBlank { "계좌 미입력" }}",
                                            fontSize = 12.sp,
                                            color = Color(0xFF334155),
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            "💰 실지급액(80%): ${nf.format(req.netAmount)}원 (총매출 ${nf.format(req.grossAmount)}원 · ${req.orderCount}건) · ${formatAdminTimestamp(req.requestedAt)}",
                                            fontSize = 11.5.sp,
                                            color = Color(0xFF0284C7),
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (isPending) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Button(
                                                    onClick = {
                                                        AdminOpsSyncManager.updateSettlementRequestStatus(req.id, "입금 완료", adminName) { ok ->
                                                            Toast.makeText(
                                                                context,
                                                                if (ok) "✅ [${req.guardName}] ${nf.format(req.netAmount)}원 입금 완료 처리됨 (가드 앱 즉시 반영)"
                                                                else "❌ 정산 승인 처리 실패",
                                                                Toast.LENGTH_LONG
                                                            ).show()
                                                        }
                                                    },
                                                    modifier = Modifier.weight(1f),
                                                    shape = RoundedCornerShape(8.dp),
                                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                                                    contentPadding = PaddingValues(vertical = 8.dp)
                                                ) {
                                                    Text("✅ 입금 완료 승인", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                                }
                                                OutlinedButton(
                                                    onClick = {
                                                        AdminOpsSyncManager.updateSettlementRequestStatus(req.id, "반려", adminName) { ok ->
                                                            Toast.makeText(
                                                                context,
                                                                if (ok) "⚠️ [${req.guardName}] 정산 신청이 반려 처리되었습니다."
                                                                else "❌ 정산 반려 처리 실패",
                                                                Toast.LENGTH_SHORT
                                                            ).show()
                                                        }
                                                    },
                                                    modifier = Modifier.weight(0.6f),
                                                    shape = RoundedCornerShape(8.dp),
                                                    border = BorderStroke(1.dp, Color(0xFFDC2626)),
                                                    contentPadding = PaddingValues(vertical = 8.dp)
                                                ) {
                                                    Text("❌ 반려", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("🚨 가드 현장 SOS 응급 호출 이력", fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = Color(0xFF0F172A))
                                Text("미처리 ${activeSosAlerts.size}건", fontSize = 11.5.sp, color = Color(0xFFDC2626), fontWeight = FontWeight.Bold)
                            }
                        }

                        if (sosAlerts.isEmpty()) {
                            item {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color.White,
                                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                                ) {
                                    Text(
                                        "접수된 현장 SOS 호출 이력이 없습니다. (정상 안전 운행 중)",
                                        fontSize = 12.sp,
                                        color = Color(0xFF16A34A),
                                        modifier = Modifier.padding(18.dp)
                                    )
                                }
                            }
                        } else {
                            items(sosAlerts, key = { it.id }) { alert ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = if (alert.isActive) Color(0xFFFEF2F2) else Color.White),
                                    border = BorderStroke(1.dp, if (alert.isActive) Color(0xFFEF4444) else Color(0xFFE2E8F0))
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
                                                "${if (alert.isActive) "🚨" else "✅"} ${alert.guardName} (${alert.carPlate})",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = if (alert.isActive) Color(0xFFB91C1C) else Color(0xFF0F172A)
                                            )
                                            Text(
                                                "${alert.status} · ${formatAdminTimestamp(alert.createdAt)}",
                                                fontSize = 10.5.sp,
                                                color = if (alert.isActive) Color(0xFFDC2626) else Color(0xFF64748B),
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Text(alert.reason, fontSize = 12.sp, color = Color(0xFF334155))
                                        if (alert.lat > 1.0 && alert.lng > 1.0) {
                                            Text(
                                                "📍 GPS: ${String.format(Locale.US, "%.5f", alert.lat)}, ${String.format(Locale.US, "%.5f", alert.lng)}",
                                                fontSize = 11.sp,
                                                color = Color(0xFF64748B)
                                            )
                                        }
                                        if (alert.isActive) {
                                            Button(
                                                onClick = {
                                                    AdminOpsSyncManager.resolveGuardSosAlert(alert.id, adminName) { ok ->
                                                        Toast.makeText(
                                                            context,
                                                            if (ok) "✅ SOS 처리 완료 반영됨" else "❌ 처리 실패",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                                },
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(8.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                                                contentPadding = PaddingValues(vertical = 6.dp)
                                            ) {
                                                Text("✅ 현장 확인 및 SOS 해제 처리", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    // 📢 탭 3: 전체 회원 공지/푸시 알림 발송
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("📢 전체 회원 공지 & 푸시 알림 발송", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                                Text(
                                    "작성된 공지는 실시간 알림 서버에 저장되며, 공지 이력 및 푸시 알림으로 전달됩니다.",
                                    fontSize = 11.5.sp,
                                    color = Color(0xFF64748B),
                                    lineHeight = 16.sp
                                )

                                OutlinedTextField(
                                    value = broadcastTitle,
                                    onValueChange = { broadcastTitle = it },
                                    label = { Text("공지 제목") },
                                    placeholder = { Text("예: 🐾 [발자국동행] 봄철 심장사상충 예방접종 이벤트 안내") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                OutlinedTextField(
                                    value = broadcastBody,
                                    onValueChange = { broadcastBody = it },
                                    label = { Text("공지 내용") },
                                    placeholder = { Text("회원들에게 전달할 안내 문구를 입력해 주세요.") },
                                    minLines = 3,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Button(
                                    enabled = !isSendingBroadcast && broadcastTitle.isNotBlank() && broadcastBody.isNotBlank(),
                                    onClick = {
                                        isSendingBroadcast = true
                                        FirebaseSyncManager.sendFcmBroadcastNotification(
                                            context = context,
                                            title = broadcastTitle.trim(),
                                            body = broadcastBody.trim(),
                                            targetAudience = "전체 가입 회원 (${adminMembersList.size}명)"
                                        ) { ok ->
                                            isSendingBroadcast = false
                                            if (ok) {
                                                broadcastTitle = ""
                                                broadcastBody = ""
                                                Toast.makeText(context, "📢 전체 공지/푸시 발송이 서버에 정상 등록되었습니다!", Toast.LENGTH_LONG).show()
                                            } else {
                                                Toast.makeText(context, "❌ 공지 전송 실패: 네트워크 또는 관리자 권한을 확인해 주세요.", Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                                ) {
                                    Text(
                                        if (isSendingBroadcast) "전송 중..." else "🚀 전체 회원 공지/푸시 발송하기",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 🗑️ 예약 DB 영구 삭제 확인 팝업
    orderToCancel?.let { target ->
        AlertDialog(
            onDismissRequest = { orderToCancel = null },
            title = { Text("🗑️ 예약 영구 삭제 확인", fontWeight = FontWeight.Bold, color = Color(0xFFDC2626)) },
            text = {
                Text(
                    "[${target.petName} / ${target.hospitalName}] 예약을 Firestore 서버 DB에서 완전히 삭제하시겠습니까?\n(삭제 후 복구할 수 없습니다.)",
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    onClick = {
                        FirebaseSyncManager.deleteOrderFromCloud(target.id)
                        adminBookingOrders.removeAll { it.id == target.id }
                        PersistentStorageManager.saveBookingList(context, adminBookingOrders, "ADMIN_ALL")
                        orderToCancel = null
                        Toast.makeText(context, "🗑️ [${target.petName}] 예약이 서버 DB에서 영구 삭제되었습니다.", Toast.LENGTH_SHORT).show()
                    }
                ) { Text("영구 삭제", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { orderToCancel = null }) { Text("취소") }
            }
        )
    }

    // 💳 정산 완료 / 100% 환불 취소 실반영 팝업
    orderToSettleOrRefund?.let { target ->
        val isAlreadyRefundedOrCancelled =
            target.dispatchStatus.equals("REFUNDED", ignoreCase = true) ||
                target.dispatchStatus.equals("CANCELLED", ignoreCase = true) ||
                target.status.contains("환불") ||
                target.status.contains("취소")
        AlertDialog(
            onDismissRequest = { orderToSettleOrRefund = null },
            title = { Text("💳 정산 완료 / 환불 취소 처리", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${target.petName} · ${target.hospitalName}", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("결제 내역: ${target.estimatedPrice}", fontSize = 12.sp, color = Color(0xFF475569))
                    if (isAlreadyRefundedOrCancelled) {
                        Text(
                            "⚠️ 이미 취소 또는 환불 처리된 주문입니다. 중복 포인트 환원을 방지하기 위해 환불 취소 버튼이 비활성화되었습니다.",
                            fontSize = 11.5.sp,
                            color = Color(0xFFDC2626),
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        Text("원하시는 처리 방식을 선택하면 Firestore 서버에 즉시 반영되며, 환불 취소 시 사용된 포인트도 자동 환원됩니다.", fontSize = 11.5.sp, color = Color.Gray)
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        enabled = !isAlreadyRefundedOrCancelled,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                        onClick = {
                            FirebaseSyncManager.adminSettleOrRefundOrder(target, isRefund = false) { ok, msg ->
                                Toast.makeText(context, if (ok) msg else "❌ $msg", Toast.LENGTH_LONG).show()
                            }
                            orderToSettleOrRefund = null
                        }
                    ) { Text("✅ 정산 완료", fontSize = 12.sp, fontWeight = FontWeight.Bold) }

                    Button(
                        enabled = !isAlreadyRefundedOrCancelled,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                        onClick = {
                            FirebaseSyncManager.adminSettleOrRefundOrder(target, isRefund = true) { ok, msg ->
                                Toast.makeText(context, if (ok) msg else "❌ $msg", Toast.LENGTH_LONG).show()
                            }
                            orderToSettleOrRefund = null
                        }
                    ) { Text(if (isAlreadyRefundedOrCancelled) "환불 완료됨" else "↩️ 환불 취소", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                }
            },
            dismissButton = {
                TextButton(onClick = { orderToSettleOrRefund = null }) { Text("닫기") }
            }
        )
    }

    // 💰 회원 포인트 직접 지급/차감 팝업
    memberForCustomPoints?.let { targetMember ->
        var isDeductMode by remember(targetMember.docId) { mutableStateOf(false) }
        var amountInput by remember(targetMember.docId) { mutableStateOf("") }
        var reasonInput by remember(targetMember.docId) { mutableStateOf("관리자 특별 포인트 조정") }

        AlertDialog(
            onDismissRequest = { memberForCustomPoints = null },
            title = { Text("💰 [${targetMember.name}] 포인트 직접 조정", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("현재 보유: ${NumberFormat.getNumberInstance(Locale.KOREA).format(targetMember.points)}P", fontSize = 12.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = !isDeductMode,
                            onClick = { isDeductMode = false },
                            label = { Text("➕ 지급", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = isDeductMode,
                            onClick = { isDeductMode = true },
                            label = { Text("➖ 차감", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = amountInput,
                        onValueChange = { amountInput = it },
                        label = { Text(if (isDeductMode) "차감할 포인트 (숫자만 입력, 예: 1000)" else "지급할 포인트 (숫자만 입력, 예: 5000)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = reasonInput,
                        onValueChange = { reasonInput = it },
                        label = { Text("지급/차감 사유") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isDeductMode) Color(0xFFDC2626) else Color(0xFF0284C7)
                    ),
                    onClick = {
                        val rawNum = amountInput.trim().toIntOrNull()
                        val delta = when {
                            rawNum == null || rawNum == 0 -> 0
                            isDeductMode -> -kotlin.math.abs(rawNum)
                            else -> rawNum
                        }
                        if (delta == 0) {
                            Toast.makeText(context, "0보다 큰 숫자를 입력해 주세요.", Toast.LENGTH_SHORT).show()
                        } else {
                            FirebaseSyncManager.adminAdjustUserPointsInCloud(
                                targetDocId = targetMember.docId,
                                deltaPoints = delta,
                                reasonTitle = reasonInput.trim().ifBlank { "관리자 포인트 조정" }
                            ) { ok, newPts ->
                                Toast.makeText(
                                    context,
                                    if (ok) "✅ [${targetMember.name}]님 포인트 반영 완료! (보유: ${newPts}P)"
                                    else "❌ 포인트 반영 실패 (권한/네트워크 확인)",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                            memberForCustomPoints = null
                        }
                    }
                ) { Text(if (isDeductMode) "차감 적용" else "지급 적용", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { memberForCustomPoints = null }) { Text("취소") }
            }
        )
    }
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true)
@Composable
fun AdminMainDashboardPreview() {
    AdminMainDashboardScreen(adminName = "최지훈 대표님", onLogout = {})
}
