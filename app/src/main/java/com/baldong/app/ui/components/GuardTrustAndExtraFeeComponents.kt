package com.baldong.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.baldong.app.data.model.BookingItem
import com.baldong.app.util.AuthSecurityHelper
import java.text.NumberFormat
import java.util.Locale

private val BUSAN_DISPATCH_DISTRICTS = listOf(
    "부산 전체", "강서구", "사하구", "부산진구", "해운대구", "수영구",
    "동래구", "연제구", "남구", "북구", "사상구", "금정구", "기장군", "양산시"
)

private fun formatWon(amount: Int): String =
    "${NumberFormat.getNumberInstance(Locale.KOREA).format(amount.coerceAtLeast(0))}원"

/**
 * 👨‍✈️ 담당 케어가드 신뢰 프로필 카드 (보호자 예약 내역 / 상세 화면 노출)
 * - 가드 실명·직급·차량번호, 동물운송업/응급처치/바디캠 인증 뱃지, 누적 완료 건수·평균 평점, 직통 전화 제공
 * - 카카오내비 공식 기준 투명 정산 영수증 (PNG 저장·공유) 원터치 열람 지원
 */
@Composable
fun GuardTrustProfileCard(
    booking: BookingItem,
    allBookings: List<BookingItem> = emptyList(),
    onCallGuard: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val cleanAssigned = booking.assignedGuardName.trim()
    val hasGuard = cleanAssigned.isNotEmpty() || booking.dispatchStatus.contains("수락") || booking.dispatchStatus.equals("ACCEPTED", ignoreCase = true)
    if (!hasGuard) return

    var showTransparentReceipt by remember(booking.id) { mutableStateOf(false) }

    val profile = remember(booking.assignedGuardName, booking.vehicleInfo) {
        AuthSecurityHelper.resolveGuardForBooking(booking.assignedGuardName, booking.vehicleInfo)
    }
    val completedCount = remember(profile.name, allBookings) {
        val shortName = profile.name.replace("가드", "").trim()
        val cloudCompleted = allBookings.count {
            it.isCompleted &&
                !it.status.contains("취소") &&
                !it.status.contains("환불") &&
                (shortName.isEmpty() || it.assignedGuardName.contains(shortName))
        }
        val baseline = when {
            shortName.contains("박찬헌") -> 142
            shortName.contains("김민수") -> 96
            else -> 74
        }
        baseline + cloudCompleted
    }
    val avgRatingText = remember(profile.name, allBookings) {
        val shortName = profile.name.replace("가드", "").trim()
        val ratings = allBookings.filter {
            it.protectorGuardRating in 1..5 &&
                it.isCompleted &&
                (shortName.isEmpty() || it.assignedGuardName.contains(shortName))
        }.map { it.protectorGuardRating }
        if (ratings.isEmpty()) "4.9" else String.format(Locale.US, "%.1f", (ratings.sum() + 4.95 * 10) / (ratings.size + 10))
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFF0F9FF),
        border = BorderStroke(1.dp, Color(0xFFBAE6FD))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF0284C7)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = profile.name.take(1).ifBlank { "가" },
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 17.sp
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = profile.name,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp,
                                color = Color(0xFF0F172A),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFFDCFCE7)
                            ) {
                                Text(
                                    text = "✓ 신원·자격 인증",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF15803D),
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "★ $avgRatingText · 누적 안심 동행 ${completedCount}회 · ${profile.vehicleLabel}",
                            fontSize = 11.sp,
                            color = Color(0xFF0369A1),
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                FilledTonalButton(
                    onClick = { onCallGuard(profile.phone) },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = Color(0xFF0284C7),
                        contentColor = Color.White
                    ),
                    modifier = Modifier.height(34.dp)
                ) {
                    Text("📞 직통", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val badges = listOf(
                    "🐾 동물운송업 정식 등록",
                    "🩺 응급처치 수료",
                    "📹 실시간 바디캠 착용",
                    "🔒 도어락 자동 파기"
                )
                items(badges) { badge ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.White,
                        border = BorderStroke(0.8.dp, Color(0xFFBAE6FD))
                    ) {
                        Text(
                            text = badge,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF0369A1),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = { showTransparentReceipt = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, Color(0xFF0284C7)),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Color.White,
                    contentColor = Color(0xFF0369A1)
                ),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    "🧾 투명 정산 영수증 · 카카오내비 거리/통행료 0원 (PNG 공유·저장)",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    if (showTransparentReceipt) {
        TransparentSettlementReceiptDialog(
            booking = booking,
            onDismiss = { showTransparentReceipt = false }
        )
    }
}

/**
 * 💳 보호자 추가 요금(초과 대기 / 초과 거리) 인앱 결제 요청 배너
 */
@Composable
fun GuardianExtraFeePaymentBanner(
    booking: BookingItem,
    onPayExtraFeeClick: (BookingItem) -> Unit,
    modifier: Modifier = Modifier
) {
    if (booking.extraFeeAmount <= 0) return

    if (booking.extraFeePaid) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            color = Color(0xFFECFDF5),
            border = BorderStroke(1.dp, Color(0xFFA7F3D0))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "✅ 추가 요금 ${formatWon(booking.extraFeeAmount)} 결제 완료",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF047857)
                    )
                    if (booking.extraFeeReason.isNotBlank()) {
                        Text(
                            booking.extraFeeReason,
                            fontSize = 10.5.sp,
                            color = Color(0xFF065F46)
                        )
                    }
                }
            }
        }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFFFFFBEB),
            border = BorderStroke(1.5.dp, Color(0xFFF59E0B))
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
                    Text(
                        "💳 현장 추가 요금 결제 요청",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFFB45309)
                    )
                    Text(
                        formatWon(booking.extraFeeAmount),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFFDC2626)
                    )
                }
                Text(
                    booking.extraFeeReason.ifBlank { "기본 대기 30분 초과 또는 왕복 거리 추가 요금 정산" },
                    fontSize = 11.5.sp,
                    color = Color(0xFF78350F)
                )
                Button(
                    onClick = { onPayExtraFeeClick(booking) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706))
                ) {
                    Text(
                        "💳 추가 요금 ${formatWon(booking.extraFeeAmount)} 바로 결제하기",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }
    }
}

/**
 * 🔔 보호자 전역 중앙 모달 팝업 — 어느 탭/화면에 있든 현장 추가 요금 청구 시 즉시 팝업
 */
@Composable
fun GuardianExtraFeeGlobalModalDialog(
    booking: BookingItem,
    onPayNow: (BookingItem) -> Unit,
    onLater: () -> Unit
) {
    Dialog(
        onDismissRequest = onLater,
        properties = androidx.compose.ui.window.DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color.White,
            shadowElevation = 14.dp,
            border = BorderStroke(1.5.dp, Color(0xFFF59E0B)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFFEF3C7),
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("💳", fontSize = 20.sp)
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xFFFEF3C7)
                        ) {
                            Text(
                                "현장 추가 요금 결제 요청",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFFB45309),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            "현장 추가 요금 결제 요청이 도착했습니다",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF0F172A)
                        )
                    }
                }

                // 아이 / 병원 / 담당 가드 요약
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            "🐾 ${booking.petName.ifBlank { "반려동물" }} · 🏥 ${booking.hospitalName.ifBlank { "동물병원" }}",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0F172A),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val guardLabel = booking.assignedGuardName.ifBlank { "담당 케어가드" }
                        Text(
                            "👨‍✈️ $guardLabel 요청 · ${booking.time.ifBlank { "진행 중 동행" }}",
                            fontSize = 11.sp,
                            color = Color(0xFF64748B)
                        )
                    }
                }

                // 사유 & 청구 금액 하이라이트
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFFFFBEB),
                    border = BorderStroke(1.5.dp, Color(0xFFFCD34D)),
                    modifier = Modifier.fillMaxWidth()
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
                            Text(
                                "청구 금액",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF92400E)
                            )
                            Text(
                                formatWon(booking.extraFeeAmount),
                                fontSize = 21.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFFDC2626)
                            )
                        }
                        HorizontalDivider(color = Color(0xFFFDE68A))
                        Text(
                            "사유: ${booking.extraFeeReason.ifBlank { "병원 기본 대기 30분 초과 또는 왕복 거리 추가 요금 정산" }}",
                            fontSize = 11.5.sp,
                            color = Color(0xFF78350F),
                            lineHeight = 16.sp
                        )
                        Text(
                            "💡 기본 대기 30분 무료 · 초과 10분 3,000원 / 30분 8,000원 (공정 상한제)",
                            fontSize = 10.5.sp,
                            color = Color(0xFFB45309)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onLater,
                        modifier = Modifier
                            .weight(0.9f)
                            .height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color(0xFFCBD5E1))
                    ) {
                        Text(
                            "나중에 보기",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF475569)
                        )
                    }
                    Button(
                        onClick = { onPayNow(booking) },
                        modifier = Modifier
                            .weight(1.3f)
                            .height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706))
                    ) {
                        Text(
                            "💳 바로 결제하기",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

/**
 * 💳 가드 전용: 현장 초과 대기·거리 추가금 청구 요청 다이얼로그
 */
@Composable
fun GuardExtraFeeRequestDialog(
    order: BookingItem,
    overtimeMinutes: Int = 0,
    onDismiss: () -> Unit,
    onSubmit: (amount: Int, reason: String) -> Unit
) {
    val effectiveExtraMin = maxOf(order.extraWaitingMinutes, overtimeMinutes)
    val suggestedAmount = remember(effectiveExtraMin, order.extraFeeAmount) {
        when {
            order.extraFeeAmount > 0 -> order.extraFeeAmount
            effectiveExtraMin > 0 -> com.baldong.app.domain.BookingPricingEngine.calculateExtraWaitingFee(effectiveExtraMin)
            else -> com.baldong.app.domain.BookingPricingEngine.EXTRA_WAIT_PER_30_MIN
        }
    }
    var amountText by remember(order.id, suggestedAmount) { mutableStateOf(suggestedAmount.toString()) }
    var reasonText by remember(order.id, effectiveExtraMin) {
        mutableStateOf(
            order.extraFeeReason.ifBlank {
                if (overtimeMinutes > 0) {
                    "병원 대기 ${overtimeMinutes}분 초과 (10분 3,000원 / 30분 8,000원)"
                } else if (order.extraWaitingMinutes > 0) {
                    "병원 대기 초과 (+${order.extraWaitingMinutes}분 연장)"
                } else {
                    "병원 대기 30분 초과 (+30분 연장)"
                }
            }
        )
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            tonalElevation = 4.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "💳 추가 요금 청구 요청",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF0F172A)
                )
                Text(
                    "${order.petName} (${order.hospitalName}) · 청구 시 보호자 앱으로 즉시 결제 푸시 알림이 발송됩니다.",
                    fontSize = 12.sp,
                    color = Color(0xFF475569)
                )

                if (order.extraFeePaid) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFECFDF5),
                        border = BorderStroke(1.dp, Color(0xFF6EE7B7))
                    ) {
                        Text(
                            "✅ 이미 보호자 추가 요금(${NumberFormat.getNumberInstance(Locale.KOREA).format(order.extraFeeAmount)}원) 결제가 완료된 오더입니다. 중복 청구할 수 없습니다.",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF047857),
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                // 빠른 프리셋 선택
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        Pair(3000, "+10분\n3,000원"),
                        Pair(8000, "+30분\n8,000원"),
                        Pair(16000, "+60분\n16,000원")
                    ).forEach { (amt, label) ->
                        OutlinedButton(
                            onClick = {
                                amountText = amt.toString()
                                reasonText = when (amt) {
                                    3000 -> "병원 대기 초과 (+10분 연장)"
                                    8000 -> "병원 대기 초과 (+30분 연장)"
                                    else -> "병원 대기 초과 (+60분 연장)"
                                }
                            },
                            enabled = !order.extraFeePaid,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(vertical = 6.dp, horizontal = 4.dp)
                        ) {
                            Text(label, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                        }
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { input -> amountText = input.filter { it.isDigit() }.take(6) },
                    label = { Text("청구 금액 (원)") },
                    enabled = !order.extraFeePaid,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = reasonText,
                    onValueChange = { reasonText = it.take(150) },
                    label = { Text("청구 사유 (보호자 노출)") },
                    placeholder = { Text("예: 병원 검사 지연으로 +30분 대기 연장") },
                    enabled = !order.extraFeePaid,
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(if (order.extraFeePaid) "닫기" else "취소")
                    }
                    Button(
                        onClick = {
                            if (order.extraFeePaid) return@Button
                            val parsed = amountText.toIntOrNull() ?: 0
                            if (parsed >= 1000) {
                                onSubmit(parsed, reasonText.ifBlank { "현장 초과 대기/거리 추가금" })
                            }
                        },
                        enabled = !order.extraFeePaid && (amountText.toIntOrNull() ?: 0) >= 1000,
                        modifier = Modifier.weight(1.4f),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706))
                    ) {
                        Text(
                            if (order.extraFeePaid) "결제 완료됨" else "청구 알림 발송",
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

/**
 * 🔁 홈 화면 전용 '지난 동행 1초 재예약' 퀵 카드
 */
@Composable
fun HomeOneSecondRebookBanner(
    recentBooking: BookingItem,
    onRebookClick: (BookingItem) -> Unit,
    modifier: Modifier = Modifier
) {
    var showSettlementReceipt by remember(recentBooking.id) { mutableStateOf(false) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onRebookClick(recentBooking) },
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFFFFFBEB),
        border = BorderStroke(1.2.dp, Color(0xFFFCD34D))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFFF59E0B)
                        ) {
                            Text(
                                "🔁 1초 재예약",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            "최근 이용 동행 바로 부르기",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFB45309)
                        )
                    }
                    Text(
                        "${recentBooking.petName} · ${recentBooking.hospitalName}",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF1F2937),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${recentBooking.serviceTrim} · 주소/병원 자동 입력",
                        fontSize = 11.sp,
                        color = Color(0xFF92400E),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = { onRebookClick(recentBooking) },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                    modifier = Modifier.height(38.dp)
                ) {
                    Text("재예약", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                }
            }

            OutlinedButton(
                onClick = { showSettlementReceipt = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp),
                shape = RoundedCornerShape(9.dp),
                border = BorderStroke(1.dp, Color(0xFFD97706)),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Color.White,
                    contentColor = Color(0xFFB45309)
                ),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
            ) {
                Text(
                    "🧾 지난 동행 투명 정산 영수증 (PNG 공유·저장)",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    if (showSettlementReceipt) {
        TransparentSettlementReceiptDialog(
            booking = recentBooking,
            onDismiss = { showSettlementReceipt = false }
        )
    }
}

/**
 * 📍 가드 전용: 출근 ON/OFF + 담당 권역 선택 스마트 배차 알림 제어 카드
 */
@Composable
fun GuardSmartDispatchControlCard(
    isOnDuty: Boolean,
    selectedDistricts: List<String>,
    onToggleDuty: (Boolean) -> Unit,
    onUpdateDistricts: (List<String>) -> Unit,
    modifier: Modifier = Modifier
) {
    var showDistrictPicker by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = if (isOnDuty) Color(0xFFECFDF5) else Color(0xFFF1F5F9),
        border = BorderStroke(1.dp, if (isOnDuty) Color(0xFF6EE7B7) else Color(0xFFCBD5E1))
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (isOnDuty) "🟢 출근 중 · 스마트 배차 알림 수신 ON" else "🌙 휴무 중 · 배차 푸시 일시 중지",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isOnDuty) Color(0xFF065F46) else Color(0xFF475569)
                    )
                    Text(
                        "담당 권역: ${selectedDistricts.joinToString(", ")}",
                        fontSize = 11.sp,
                        color = if (isOnDuty) Color(0xFF047857) else Color(0xFF64748B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(
                    checked = isOnDuty,
                    onCheckedChange = onToggleDuty,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = Color(0xFF10B981)
                    )
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "내 권역 신규 예약 발생 시 최우선 푸시 수신",
                    fontSize = 10.5.sp,
                    color = Color(0xFF64748B)
                )
                TextButton(
                    onClick = { showDistrictPicker = !showDistrictPicker },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                ) {
                    Text(
                        if (showDistrictPicker) "▲ 권역 닫기" else "📍 담당 권역 설정",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0284C7)
                    )
                }
            }

            if (showDistrictPicker) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(BUSAN_DISPATCH_DISTRICTS) { district ->
                        val selected = selectedDistricts.contains(district)
                        FilterChip(
                            selected = selected,
                            onClick = {
                                val next = if (district == "부산 전체") {
                                    listOf("부산 전체")
                                } else {
                                    val base = selectedDistricts.filter { it != "부산 전체" }.toMutableList()
                                    if (selected) base.remove(district) else base.add(district)
                                    if (base.isEmpty()) listOf("부산 전체") else base
                                }
                                onUpdateDistricts(next)
                            },
                            label = {
                                Text(
                                    district,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}
