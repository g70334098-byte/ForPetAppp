@file:Suppress(
    "UNUSED_PARAMETER",
    "UNUSED_VARIABLE",
    "DEPRECATION",
    "OPT_IN_IS_NOT_SPECIFIED",
    "SpellCheckingInspection",
    "RemoveRedundantQualifierName",
    "UnnecessaryOptInAnnotation",
    "KDocMissingDocumentation",
    "UseUriToUri"
)

package com.baldong.app

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import com.baldong.app.data.model.HospitalInfo

// =========================================================================
// ❓ 1. 홈 자주 묻는 질문 & 요금 가이드 다이얼로그
// =========================================================================
@Composable
fun HomeFaqDialog(
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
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
                                Text("• 🚨 긴급출동 (운영시간 내): 59,000원 (09:00~19:00 운영시간 내 최우선 즉시 배차)", fontSize = 11.sp, color = Color(0xFFDC2626), fontWeight = FontWeight.Bold)
                                Text("• 🚗 미예약 당일 이동: 42,000원 (당일 즉시 픽업 & 현장 수속)", fontSize = 11.sp, color = Color(0xFFD97706), fontWeight = FontWeight.Bold)
                                Text("• 📅 예약 진료 (예약 O): 35,000원 (지정 일시 1:1 수석가드 안심 동행)", fontSize = 11.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Bold)
                                Text("• 🚕 이동 거리: 왕복 총 10km 무료 (초과 1km당 850원 · 카카오내비 추천경로 사전 확정)", fontSize = 10.5.sp, color = Color(0xFF92400E), fontWeight = FontWeight.Bold)
                                Text("• 🛣️ 유료도로 통행료: 부산·양산 터널/대교 전액 무료 (회사 부담 · 시외 특수구간 사전 협의)", fontSize = 10.5.sp, color = Color(0xFF059669), fontWeight = FontWeight.Bold)
                                Text("• ⏱️ 병원 대기: 기본 30분 무료 포함 (종료 5분 전 푸시 안내 · 초과 10분당 3,000원)", fontSize = 10.5.sp, color = Color(0xFF15803D), fontWeight = FontWeight.Bold)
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
                        question = "Q3. 예약 취소·환불 및 통행료 규정이 궁금합니다.",
                        answer = "• 취소 규정: 가드 출동 개시 전 100% 무료 환불(포인트·쿠폰 복원) / 출동 개시 후 취소 시 기본료 30% 공제 / 현장 도착 후 취소·15분 이상 노쇼 시 기본료 50% 공제\n• 거리 요금: 카카오내비(Kakao Navi) 추천경로 기준 왕복 10km 무료, 초과 1km당 850원 사전 확정(체증·우회 사후 추가금 0원)\n• 통행료: 부산·양산 관내 터널·대교 통행료는 전액 발자국동행이 부담합니다. (거가대교·타 시·도 고속도로만 사전 협의)"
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
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
            ) {
                Text("확인", fontWeight = FontWeight.Bold)
            }
        }
    )
}

// =========================================================================
// 🏥 2. 제휴 동물병원 상세 정보 다이얼로그
// =========================================================================
@Composable
fun HomeHospitalDetailDialog(
    hospital: HospitalInfo,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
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

                // ✨ 부가 서비스 & 특이사항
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
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
            ) {
                Text("확인", fontWeight = FontWeight.Bold)
            }
        }
    )
}

// =========================================================================
// 🏷️ 3. 투명 정찰제 상세 요금 & 대기시간 요금 안내 다이얼로그
// =========================================================================
@Composable
fun HomePricingDetailDialog(
    onDismiss: () -> Unit
) {
    AlertDialog(
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.95f),
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("🏷️", fontSize = 22.sp)
                Column {
                    Text("발자국동행 투명 안심 요금표", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Color(0xFF0F172A))
                    Text("카카오내비 추천경로 기준 사전 확정 정찰제", fontSize = 11.sp, color = Color(0xFF92400E), fontWeight = FontWeight.Bold)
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
                // 0. 🚕 발자국동행 공식 거리 측정 기준 배너 (카카오내비 시그니처 다크/옐로우 카드)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF191919),
                    border = BorderStroke(1.5.dp, Color(0xFFFEE500))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            "🚕 발자국동행 공식 거리 측정 기준",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFEE500)
                        )
                        Text(
                            "카카오내비 추천 경로 기준",
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        Text(
                            "예약 시 카카오내비(Kakao Navi) 실시간 추천 경로 왕복 거리로 요금이 사전 확정됩니다. 운행 중 교통체증·우회 및 부산·양산 시내 유료도로 통행료는 사후 추가 청구되지 않습니다.",
                            fontSize = 10.5.sp,
                            color = Color(0xFFE2E8F0),
                            lineHeight = 15.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFF292524),
                                border = BorderStroke(1.dp, Color(0xFFFEE500).copy(alpha = 0.45f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 6.dp, horizontal = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("왕복 무료", fontSize = 9.5.sp, color = Color(0xFFCBD5E1))
                                    Text("10.0 km", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFFEE500))
                                }
                            }
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFF292524),
                                border = BorderStroke(1.dp, Color(0xFFFEE500).copy(alpha = 0.45f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 6.dp, horizontal = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("초과 1km당", fontSize = 9.5.sp, color = Color(0xFFCBD5E1))
                                    Text("850원", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFFEE500))
                                }
                            }
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFF292524),
                                border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.5f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 6.dp, horizontal = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("시내 통행료", fontSize = 9.5.sp, color = Color(0xFFCBD5E1))
                                    Text("0원 (회사부담)", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF34D399), maxLines = 1)
                                }
                            }
                        }
                    }
                }

                // 1. ⏱️ 병원 대기시간 요금 규정 (기본 30분 무료 · 초과 시 10분당 3,000원 / 30분당 8,000원)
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
                            Text("• 기본 병원 대기시간:", fontSize = 12.sp, color = Color(0xFF78350F))
                            Text("30분 무료 기본 포함 (+0원)", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF15803D))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("• 30분 초과 대기 요금:", fontSize = 12.sp, color = Color(0xFF78350F))
                            Text("10분당 3,000원 / 30분당 8,000원", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFB45309))
                        }
                        Text(
                            "※ 병원 도착 후 접수부터 진료/처방 수납 완료 시점까지의 실제 가드 대기시간 기준 (기본 30분 무료 초과분부터 투명하게 정산됩니다).",
                            fontSize = 10.sp,
                            color = Color(0xFFB45309),
                            lineHeight = 14.sp
                        )
                    }
                }

                // 2. 🚗 기본 서비스 운임 (3대 트림 & 기본 10km 무료 / 1km당 850원 추가)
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
                            Text("35,000원", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0F172A), softWrap = false, maxLines = 1)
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
                            Text("42,000원", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0F172A), softWrap = false, maxLines = 1)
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
                            Text("59,000원", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0F172A), softWrap = false, maxLines = 1)
                        }

                        HorizontalDivider()
                        Text("🚕 이동 거리 요금: 왕복 총 10km 무료 (편도 약 5km 이내)", fontSize = 11.sp, color = Color(0xFF92400E), fontWeight = FontWeight.Bold)
                        Text("※ 픽업지→병원→픽업지 카카오내비 추천경로 기준 사전 확정 · 10km 초과 시 1km당 850원 (100원 반올림 · 운행 중 추가금 0원)", fontSize = 10.sp, color = Color(0xFFB45309), lineHeight = 14.sp)
                        Text("🐾 다둥이 동행 추가: 일반 +15,000원/마리 · 긴급 +25,000원/마리", fontSize = 11.sp, color = Color(0xFF334155))
                        Text("⏱️ 대기시간 패키지: 총 2시간 +20,000원 / 총 3시간 +35,000원 (기본 30분 포함 · 선결제)", fontSize = 11.sp, color = Color(0xFF334155))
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
                        Text("• 12.1kg 이상: +10,000원 추가 (중·대형견 세이프티 가드 배차)", fontSize = 11.sp, color = Color(0xFFD97706), fontWeight = FontWeight.Bold)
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
                        Text("• 부산·양산 유료도로 통행료 100% 회사 부담 (고객 추가금 0원)", fontSize = 11.sp, color = Color(0xFF15803D), fontWeight = FontWeight.Bold)
                        Text("• 실시간 안심 바디캠 모니터링 시청", fontSize = 11.sp, color = Color(0xFF15803D))
                        Text("• 수의사 진료 소견 리포트 & 영수증/처방전 사진 전송", fontSize = 11.sp, color = Color(0xFF15803D))
                        HorizontalDivider(color = Color(0xFFBBF7D0))
                        Text("📋 취소·환불 기준: 출동 전 100% 무료 · 출동 후 기본료 30% · 현장도착/노쇼 50% 공제", fontSize = 10.sp, color = Color(0xFF166534), lineHeight = 14.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF191919)),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("확인 닫기", fontWeight = FontWeight.Bold, color = Color(0xFFFEE500))
            }
        }
    )
}

// =========================================================================
// 🐾 4. 서비스 트림 선택 다이얼로그
// =========================================================================
@Composable
fun HomeBookingNoticeDialog(
    onSelectTrim: (isReserved: Boolean, trimLabel: String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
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

                // 1. 📅 예약 진료 동행 (35,000원)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectTrim(true, "📅 예약 진료 (예약 O)") },
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF0F9FF)),
                    border = BorderStroke(1.5.dp, Color(0xFF0284C7))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("📅", fontSize = 18.sp)
                            Text("예약 진료 동행 (35,000원)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0284C7))
                        }
                        Text("지정 일시 자택 픽업 & 수석 가드 1:1 진료 동행", fontSize = 11.sp, color = Color(0xFF0369A1))
                    }
                }

                // 2. 🚗 당일 미예약 이동 (42,000원)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectTrim(false, "🚗 미예약 이동 (당일)") },
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFBEB)),
                    border = BorderStroke(1.5.dp, Color(0xFFF59E0B))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("🚗", fontSize = 18.sp)
                            Text("당일 미예약 이동 (42,000원)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFFD97706))
                        }
                        Text("당일 현장 접수, 인근 추천 병원 동행 및 이동 케어", fontSize = 11.sp, color = Color(0xFFB45309))
                    }
                }

                // 3. 🚨 긴급출동 (59,000원)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectTrim(true, "🚨 긴급출동 (운영시간 내)") },
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
                    border = BorderStroke(1.5.dp, Color(0xFFEF4444))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("🚨", fontSize = 18.sp)
                            Text("긴급출동 (59,000원 | 09:00~19:00)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFFDC2626))
                        }
                        Text("운영시간 내 최우선 케어카 즉시 배차 (※ 19시 이후 심야 출동 불가)", fontSize = 11.sp, color = Color(0xFF991B1B))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("취소", color = Color.Gray)
            }
        }
    )
}

// =========================================================================
// 📢 5. 발자국동행 공식 공지사항 다이얼로그
// =========================================================================
@Composable
fun HomeNoticeDialog(
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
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
            Button(onClick = onDismiss, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))) {
                Text("확인", fontWeight = FontWeight.Bold)
            }
        }
    )
}
