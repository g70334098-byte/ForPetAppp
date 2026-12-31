@file:Suppress(
    "UNUSED_PARAMETER",
    "UNUSED_VARIABLE",
    "DEPRECATION",
    "SimpleDateFormat",
    "OPT_IN_IS_NOT_SPECIFIED",
    "SpellCheckingInspection",
    "RemoveRedundantQualifierName",
    "UnnecessaryOptInAnnotation",
    "UseSharedPreferencesEdit",
    "CommitPrefEdits",
    "ApplySharedPref",
    "KDocMissingDocumentation"
)

package com.baldong.app

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import com.baldong.app.data.firebase.FirebaseSyncManager
import com.baldong.app.data.model.BookingItem
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// =========================================================================
// 👤 1. 가드 전용 마이페이지 & 주간 정산 신청 대시보드 (중복 방지 + 기간 필터 + 관리자 장부 연동)
// =========================================================================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuardMyPageTabScreen(
    guardName: String,
    carPlate: String,
    driverOrders: List<BookingItem>,
    guardDocId: String = "",
    adminNetOverride: Int? = null,
    cloudBankAccount: String = "",
    onOrdersSettledLocally: (List<String>, String) -> Unit = { _, _ -> },
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val pref = remember { context.getSharedPreferences("BaljagukAppDiskPrefs", Context.MODE_PRIVATE) }
    val bankAccountPrefKey = "guard_bank_account_${guardName.trim()}"
    var bankAccountInput by remember(guardName, cloudBankAccount) {
        val savedAccount = pref.getString(bankAccountPrefKey, null)?.takeIf { it.isNotBlank() }
            ?: cloudBankAccount.takeIf { it.isNotBlank() }
            ?: ""
        mutableStateOf(savedAccount)
    }

    // 📅 정산 내역 기간 필터 (0=미정산 완료, 1=이번 주, 2=이번 달, 3=전체 완료)
    var settlementPeriodFilter by remember { mutableIntStateOf(0) }

    val allCompletedOrders = remember(driverOrders, guardName) {
        filterEligibleGuardOrders(driverOrders, guardName, completedOnly = true, unsettledOnly = false)
            .sortedByDescending { parseOrderDateTimeMillis(it) }
    }
    val claimableOrders = remember(allCompletedOrders) {
        allCompletedOrders.filter { !it.isSettled }
    }
    val inProgressOrders = remember(driverOrders, guardName) {
        filterEligibleGuardOrders(driverOrders, guardName, completedOnly = false, unsettledOnly = true)
            .filter { !(it.isCompleted || it.status.contains("귀가 완료") || it.status.contains("정산 완료")) }
    }

    val filteredHistoryOrders = remember(allCompletedOrders, settlementPeriodFilter) {
        when (settlementPeriodFilter) {
            0 -> allCompletedOrders.filter { !it.isSettled }
            1 -> allCompletedOrders.filter { isOrderWithinDays(it, 7) }
            2 -> allCompletedOrders.filter { isOrderThisMonth(it) }
            else -> allCompletedOrders
        }
    }

    val claimableGross = remember(claimableOrders) {
        claimableOrders.sumOf { calculateGuardOrderGrossAmount(it) }
    }
    val claimableNet = remember(claimableOrders) {
        claimableOrders.sumOf { calculateGuardOrderNetPayout(it) }
    }
    val claimableFee = (claimableGross - claimableNet).coerceAtLeast(0)
    val filteredNetSum = remember(filteredHistoryOrders) {
        filteredHistoryOrders.sumOf { calculateGuardOrderNetPayout(it) }
    }
    val inProgressNetEst = remember(inProgressOrders) {
        inProgressOrders.sumOf { calculateGuardOrderNetPayout(it) }
    }

    val wonFmt = remember { NumberFormat.getNumberInstance(Locale.KOREA) }
    var isSubmittingSettlement by remember { mutableStateOf(false) }
    val settlementHistory = remember { mutableStateListOf<FirebaseSyncManager.GuardSettlementRequest>() }

    DisposableEffect(guardName) {
        val listener = FirebaseSyncManager.listenToGuardSettlementRequests(guardName) { list ->
            settlementHistory.clear()
            settlementHistory.addAll(list)
        }
        onDispose { listener?.remove() }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. 실제 로그인 가드 프로필 카드 (Cloud guard_accounts 실시간 연동)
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(shape = CircleShape, color = Color(0xFF0284C7)) {
                                Text("👨‍✈️", fontSize = 24.sp, modifier = Modifier.padding(10.dp))
                            }
                            Column {
                                Text(guardName, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color.White)
                                Text(carPlate, fontSize = 11.5.sp, color = Color(0xFF38BDF8))
                                if (guardDocId.isNotBlank()) {
                                    Text("☁️ 관리자 DB 연동 계정 ($guardDocId)", fontSize = 10.sp, color = Color(0xFF94A3B8))
                                }
                            }
                        }
                        Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFF166534)) {
                            Text(
                                "✅ 완료 ${allCompletedOrders.size}건",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        // 2. 정산 가능 수입 상자 (완료·미정산 건만 집계하여 중복 신청 원천 방지)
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
                            Text("정산 가능 실수령액 (완료·미정산 80%)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF166534))
                        }
                        Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFF166534)) {
                            Text("미정산 ${claimableOrders.size}건", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                    }

                    Text(
                        text = "${wonFmt.format(claimableNet)}원",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 28.sp,
                        color = Color(0xFF15803D)
                    )

                    HorizontalDivider(color = Color(0xFFBBF7D0))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("완료·미정산 결제액 (100%):", fontSize = 12.sp, color = Color(0xFF334155))
                        Text("${wonFmt.format(claimableGross)}원", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("회사 수수료 (기본 20% · 거리 10% 차감):", fontSize = 12.sp, color = Color(0xFFDC2626))
                        Text("-${wonFmt.format(claimableFee)}원", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626))
                    }
                    if (inProgressOrders.isNotEmpty()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("⏳ 진행 중 예정 수입 (${inProgressOrders.size}건):", fontSize = 11.5.sp, color = Color(0xFF0369A1))
                            Text("+${wonFmt.format(inProgressNetEst)}원 (완료 후 정산)", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF0369A1))
                        }
                    }
                    if (adminNetOverride != null && adminNetOverride > 0) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("☁️ 관리자 장부 반영 적립금:", fontSize = 11.5.sp, color = Color(0xFF4338CA))
                            Text("${wonFmt.format(adminNetOverride)}원", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF4338CA))
                        }
                    }

                    Button(
                        enabled = !isSubmittingSettlement && claimableNet > 0,
                        onClick = {
                            val trimmedAcc = bankAccountInput.trim()
                            if (trimmedAcc.isBlank()) {
                                Toast.makeText(context, "먼저 아래에서 입금 계좌번호를 입력·저장해 주세요.", Toast.LENGTH_LONG).show()
                                return@Button
                            }
                            if (claimableOrders.isEmpty() || claimableNet <= 0) {
                                Toast.makeText(context, "정산 신청할 완료·미정산 운행 건이 없습니다.", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            val targetIds = claimableOrders.map { it.id }
                            isSubmittingSettlement = true
                            FirebaseSyncManager.submitGuardSettlementRequest(
                                guardName = guardName,
                                carPlate = carPlate,
                                bankAccount = trimmedAcc,
                                grossAmount = claimableGross,
                                netAmount = claimableNet,
                                orderCount = claimableOrders.size,
                                orderIds = targetIds
                            ) { ok, msg ->
                                isSubmittingSettlement = false
                                if (ok) {
                                    onOrdersSettledLocally(targetIds, "settle_done")
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF166534))
                    ) {
                        Text(
                            when {
                                isSubmittingSettlement -> "⏳ 클라우드 정산 신청 접수 중..."
                                claimableNet <= 0 -> "정산 신청할 미정산 완료 콜 없음"
                                else -> "💸 미정산 ${claimableOrders.size}건 입금 신청 (${wonFmt.format(claimableNet)}원)"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }

        // 2-1. 실제 Firestore 주간 정산 신청 이력
        if (settlementHistory.isNotEmpty()) {
            item {
                Text("🧾 내 주간 정산 입금 신청 이력 (${settlementHistory.size}건)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
            }
            items(settlementHistory.take(5), key = { it.id }) { req ->
                val dateText = SimpleDateFormat("MM/dd HH:mm", Locale.KOREA).format(Date(req.requestedAt))
                val isPaid = req.status.contains("완료")
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, if (isPaid) Color(0xFF86EFAC) else Color(0xFFFDE68A))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("${wonFmt.format(req.netAmount)}원 (${req.orderCount}건)", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = Color(0xFF0F172A))
                            Text("🏦 ${req.bankAccount}", fontSize = 11.sp, color = Color(0xFF475569), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("🕒 신청: $dateText", fontSize = 10.5.sp, color = Color.Gray)
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isPaid) Color(0xFFDCFCE7) else Color(0xFFFEF3C7)
                        ) {
                            Text(
                                if (isPaid) "✅ ${req.status}" else "⏳ ${req.status}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isPaid) Color(0xFF15803D) else Color(0xFFB45309),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        // 3. 기간별 정산 내역 필터 & 리스트
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("📅 완료 운행 정산 내역 (${filteredHistoryOrders.size}건)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
                    Text("합계 ${wonFmt.format(filteredNetSum)}원", fontWeight = FontWeight.ExtraBold, fontSize = 12.5.sp, color = Color(0xFF15803D))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        0 to "미정산 (${claimableOrders.size})",
                        1 to "최근 7일",
                        2 to "이번 달",
                        3 to "전체 완료 (${allCompletedOrders.size})"
                    ).forEach { (idx, label) ->
                        FilterChip(
                            selected = settlementPeriodFilter == idx,
                            onClick = { settlementPeriodFilter = idx },
                            label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                        )
                    }
                }
            }
        }

        if (filteredHistoryOrders.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("해당 기간의 완료 운행 콜 내역이 없습니다.", fontSize = 13.sp, color = Color.Gray)
                }
            }
        } else {
            items(filteredHistoryOrders, key = { it.id }) { order ->
                val orderPrice = calculateGuardOrderGrossAmount(order)
                val paidExtra = if (order.extraFeeAmount > 0 && order.extraFeePaid) order.extraFeeAmount else 0
                val guardEarn = calculateGuardOrderNetPayout(order)
                val feeAmt = (orderPrice - guardEarn).coerceAtLeast(0)

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, if (order.isSettled) Color(0xFFCBD5E1) else Color(0xFF86EFAC))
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
                            Text(order.serviceType, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = Color(0xFF0284C7), modifier = Modifier.weight(1f))
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = if (order.isSettled) Color(0xFFE2E8F0) else Color(0xFFDCFCE7)
                            ) {
                                Text(
                                    if (order.isSettled) "✓ 정산 신청됨" else if (order.distanceSurcharge > 0) "미정산 · 거리90%" else "미정산 · 80%",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (order.isSettled) Color(0xFF475569) else Color(0xFF15803D),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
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
                            val extraHint = if (paidExtra > 0) " · 추가금 +${wonFmt.format(paidExtra)}원 포함" else ""
                            Text("결제 ${wonFmt.format(orderPrice)}원$extraHint (수수료 -${wonFmt.format(feeAmt)}원)", fontSize = 11.sp, color = Color.Gray, modifier = Modifier.weight(1f))
                            Text("+${wonFmt.format(guardEarn)}원", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = Color(0xFF15803D))
                        }
                    }
                }
            }
        }

        // 4. 정산 계좌 등록 및 로그아웃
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
                        placeholder = { Text("예: 신한 110-123-456789 (예금주: 홍길동)") },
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
                            pref.edit { putString(bankAccountPrefKey, trimmedAccount) }
                            FirebaseSyncManager.saveGuardBankAccountToCloud(
                                guardName = guardName,
                                carPlate = carPlate,
                                bankAccount = trimmedAccount,
                                guardDocId = guardDocId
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
                        onClick = {
                            startOrStopGuardGpsService(context, false)
                            onLogout()
                        },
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
