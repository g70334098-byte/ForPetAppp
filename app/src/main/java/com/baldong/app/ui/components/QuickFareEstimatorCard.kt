package com.baldong.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import com.baldong.app.PersistentStorageManager
import com.baldong.app.data.model.HospitalInfo
import com.baldong.app.domain.BookingPricingEngine
import com.baldong.app.domain.HospitalDistanceEngine
import java.text.NumberFormat
import java.util.Locale

/**
 * 🧮 2-2. 홈 화면 10초 예상 요금 계산기
 * - 출발 지역(저장 주소 또는 부산·양산 16개 권역) + 제휴 동물병원 + 트림 선택 → 카카오내비 추천경로 기준 왕복 거리·총 예상 요금 즉시 산출
 * - "이 조건으로 바로 예약하기" 원터치 연동 (게스트 모드에서도 자유롭게 계산 후 예약 시 로그인 안내)
 */
@Composable
fun QuickFareEstimatorCard(
    hospitals: List<HospitalInfo>,
    savedPickupAddress: String,
    defaultHospitalName: String,
    defaultPetWeightKg: Double,
    onBookWithEstimate: (pickupAreaOrAddress: String, hospital: HospitalInfo, trimType: String, waitingPackageHours: Int) -> Unit
) {
    val context = LocalContext.current
    val nf = remember { NumberFormat.getNumberInstance(Locale.KOREA) }

    val quickDistricts = remember {
        listOf(
            "해운대구", "수영구", "부산진구", "동래구", "남구",
            "연제구", "금정구", "사하구", "북구", "사상구",
            "강서구(명지)", "기장군", "서구", "동구", "중구", "영도구", "양산시"
        )
    }

    val hasSavedAddress = savedPickupAddress.isNotBlank()
    var selectedOriginLabel by remember(savedPickupAddress) {
        mutableStateOf(
            if (hasSavedAddress) savedPickupAddress else "해운대구"
        )
    }
    var selectedTrimType by remember { mutableStateOf("📅 예약 진료 (예약 O)") }
    var selectedWaitingPackage by remember { mutableIntStateOf(0) } // 0: 기본 30분 무료, 2: 총 2시간(+20,000원), 3: 총 3시간(+35,000원)
    var selectedHospital by remember(hospitals, defaultHospitalName) {
        mutableStateOf(
            if (defaultHospitalName.isNotBlank()) {
                hospitals.firstOrNull { it.name.contains(defaultHospitalName, ignoreCase = true) }
            } else {
                null
            }
        )
    }
    var isExpanded by remember { mutableStateOf(false) }
    var showHospitalPicker by remember { mutableStateOf(false) }
    var hospitalQuery by remember { mutableStateOf("") }

    var distanceEstimate by remember { mutableStateOf<HospitalDistanceEngine.RoundTripEstimate?>(null) }

    LaunchedEffect(selectedOriginLabel, selectedHospital) {
        val h = selectedHospital
        if (h == null) {
            distanceEstimate = null
        } else {
            val resolved = resolvePickupToHospitalEstimate(
                context = context,
                pickupAddress = selectedOriginLabel,
                hospitalName = h.name,
                hospitalAddress = h.address
            )
            if (resolved != null) {
                distanceEstimate = resolved
            } else {
                val originCoords = HospitalDistanceEngine.resolveAddressFallbackLatLng(selectedOriginLabel)
                    ?: (35.1576 to 129.0591)
                val hospCoords = PersistentStorageManager.getHospitalLatLng(h.name, h.address)
                distanceEstimate = HospitalDistanceEngine.estimateRoundTripDistanceAndFare(
                    pickupLat = originCoords.first,
                    pickupLng = originCoords.second,
                    hospitalLat = hospCoords.first,
                    hospitalLng = hospCoords.second,
                    isExactAddress = false
                )
            }
        }
    }

    val safeWeight = defaultPetWeightKg.takeIf { it > 0.0 } ?: 4.5
    val breakdown = remember(selectedTrimType, selectedWaitingPackage, safeWeight, distanceEstimate) {
        BookingPricingEngine.calculatePrice(
            serviceTrim = selectedTrimType,
            isMultiPet = false,
            petCount = 1,
            waitingPackageHours = selectedWaitingPackage,
            couponDiscount = 0,
            requestedPoints = 0,
            availableUserPoints = 0,
            petWeightKg = safeWeight,
            distanceSurcharge = distanceEstimate?.distanceSurcharge ?: 0
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.2.dp, Color(0xFFB08968)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 접기/펼치기 헤더 (기본 접힘 상태 — 터치 시 부드럽게 열림/닫힘)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isExpanded = !isExpanded },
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
                        Text(
                            "10초 예상 요금 계산기",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.5.sp,
                            color = Color(0xFF0F172A)
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFF191919)
                        ) {
                            Text(
                                "🚕 카카오내비 기준",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFFFEE500),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                softWrap = false,
                                maxLines = 1
                            )
                        }
                    }
                    Text(
                        if (isExpanded) "카카오내비 추천경로 기준 왕복 10km 무료 · 초과 1km당 850원"
                        else "카카오내비 기준 출발지·병원별 왕복 거리와 요금을 미리 계산해 보세요",
                        fontSize = 11.sp,
                        color = Color(0xFF64748B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isExpanded) Color(0xFFF1F5F9) else Color(0xFFFFFBEB),
                    border = BorderStroke(
                        1.dp,
                        if (isExpanded) Color(0xFFCBD5E1) else Color(0xFFF59E0B)
                    )
                ) {
                    Text(
                        text = if (isExpanded) "접기 ▴" else "계산기 열기 ▾",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isExpanded) Color(0xFF475569) else Color(0xFF92400E),
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        softWrap = false,
                        maxLines = 1
                    )
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(color = Color(0xFFE2E8F0))

                    // 1) 출발 지역 선택 (저장 주소 우선 + 부산·양산 빠른 권역 칩)
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("1. 출발 지역", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF334155))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (hasSavedAddress) {
                                val isSavedSelected = selectedOriginLabel == savedPickupAddress
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = if (isSavedSelected) Color(0xFF0F766E) else Color(0xFFF1F5F9),
                                    border = BorderStroke(1.dp, if (isSavedSelected) Color(0xFF0F766E) else Color(0xFFCBD5E1)),
                                    modifier = Modifier.clickable { selectedOriginLabel = savedPickupAddress }
                                ) {
                                    Text(
                                        "내 기본 주소",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSavedSelected) Color.White else Color(0xFF334155),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                            quickDistricts.forEach { district ->
                                val isSelected = selectedOriginLabel == district
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = if (isSelected) Color(0xFF0F766E) else Color(0xFFF8FAFC),
                                    border = BorderStroke(1.dp, if (isSelected) Color(0xFF0F766E) else Color(0xFFE2E8F0)),
                                    modifier = Modifier.clickable { selectedOriginLabel = district }
                                ) {
                                    Text(
                                        district,
                                        fontSize = 11.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) Color.White else Color(0xFF475569),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }

                    // 2) 방문할 동물병원 선택
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("2. 방문할 동물병원", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF334155))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, if (selectedHospital != null) Color(0xFF0F766E) else Color(0xFFCBD5E1)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showHospitalPicker = true }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 11.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = selectedHospital?.name ?: "제휴 동물병원을 선택해 주세요 (부산·양산 ${hospitals.size}곳)",
                                        fontSize = 12.5.sp,
                                        fontWeight = if (selectedHospital != null) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selectedHospital != null) Color(0xFF0F172A) else Color(0xFF94A3B8),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    selectedHospital?.let { h ->
                                        Text(
                                            text = "${h.region} · ${h.address}",
                                            fontSize = 10.5.sp,
                                            color = Color(0xFF64748B),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("선택 ➔", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F766E))
                            }
                        }
                    }

                    // 3) 서비스 트림 3종
                    val trimOptions = remember {
                        listOf(
                            Triple("📅 예약 진료 (예약 O)", "예약 진료", "35,000원"),
                            Triple("🚗 당일 이동 (미예약)", "미예약 당일", "42,000원"),
                            Triple("🚨 긴급 출동 (응급)", "긴급출동", "59,000원")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        trimOptions.forEach { (trimValue, shortLabel, priceLabel) ->
                            val isSelected = selectedTrimType == trimValue
                            val accent = when {
                                trimValue.contains("긴급") -> Color(0xFFDC2626)
                                trimValue.contains("미예약") -> Color(0xFFD97706)
                                else -> Color(0xFF0F766E)
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) accent else Color(0xFFF1F5F9),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { selectedTrimType = trimValue }
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(1.dp)
                                ) {
                                    Text(
                                        text = shortLabel,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) Color.White else Color(0xFF334155),
                                        maxLines = 1
                                    )
                                    Text(
                                        text = priceLabel,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isSelected) Color.White.copy(alpha = 0.95f) else accent,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    // 3-2) 병원 대기 패키지 선택 (기본 30분 무료 / 총 2시간 +20,000원 / 총 3시간 +35,000원)
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("3. 병원 대기 옵션", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF334155))
                        val waitingOptions = remember {
                            listOf(
                                Triple(0, "기본 30분", "무료 포함"),
                                Triple(2, "총 2시간", "+20,000원"),
                                Triple(3, "총 3시간", "+35,000원")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            waitingOptions.forEach { (hours, title, priceText) ->
                                val isSelected = selectedWaitingPackage == hours
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) Color(0xFF0284C7) else Color(0xFFF8FAFC),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) Color(0xFF0284C7) else Color(0xFFE2E8F0)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { selectedWaitingPackage = hours }
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(1.dp)
                                    ) {
                                        Text(
                                            text = title,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) Color.White else Color(0xFF334155),
                                            maxLines = 1
                                        )
                                        Text(
                                            text = priceText,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isSelected) Color.White.copy(alpha = 0.92f) else Color(0xFF0284C7),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 4) 실시간 카카오내비 계산 결과 요약 박스
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFFFFBEB),
                        border = BorderStroke(1.2.dp, Color(0xFFF59E0B)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val est = distanceEstimate
                            if (selectedHospital != null && est != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "${if (est.isRealNavi) "🚕 카카오내비 왕복" else "예상 왕복 약"} ${String.format(Locale.US, "%.1f", est.roundTripRoadKm)}km (편도 약 ${est.estimatedOneWayMinutes}분)",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFF78350F)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (est.distanceSurcharge > 0) Color(0xFF191919) else Color(0xFF059669)
                                    ) {
                                        Text(
                                            text = if (est.distanceSurcharge > 0) "+${nf.format(est.distanceSurcharge)}원 확정" else "거리 무료",
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (est.distanceSurcharge > 0) Color(0xFFFEE500) else Color.White,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = if (est.distanceSurcharge > 0) {
                                        "${est.sourceLabel} · 10km 무료 초과 ${String.format(Locale.US, "%.1f", est.excessKm)}km × 850원 확정 · 통행료 0원"
                                    } else {
                                        "${est.sourceLabel} · 왕복 10km 이내 무료 (초과 1km당 850원 · 통행료 0원)"
                                    },
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (est.distanceSurcharge > 0) Color(0xFFB45309) else Color(0xFF047857)
                                )
                            } else {
                                Text(
                                    "🚕 병원을 선택하시면 카카오내비 추천경로 왕복 거리(10km 무료 · 초과 1km당 850원 · 통행료 0원)로 사전 확정됩니다.",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color(0xFF92400E)
                                )
                            }

                            HorizontalDivider(color = Color(0xFFFDE68A))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        "예상 총 동행 요금",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0F172A)
                                    )
                                    Text(
                                        "기본 ${nf.format(breakdown.basePrice)}원" +
                                            (if (breakdown.waitingPackagePrice > 0) " + 대기 ${nf.format(breakdown.waitingPackagePrice)}원" else "") +
                                            (if (breakdown.weightSurcharge > 0) " + 체중 ${nf.format(breakdown.weightSurcharge)}원" else "") +
                                            (if (breakdown.distanceSurcharge > 0) " + 거리 ${nf.format(breakdown.distanceSurcharge)}원" else ""),
                                        fontSize = 10.sp,
                                        color = Color(0xFF64748B)
                                    )
                                }
                                Text(
                                    "${nf.format(breakdown.grossTotal)}원",
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF0F766E)
                                )
                            }

                            Button(
                                onClick = {
                                    val targetHospital = selectedHospital
                                    if (targetHospital == null) {
                                        showHospitalPicker = true
                                    } else {
                                        val formattedOrigin = when {
                                            selectedOriginLabel == savedPickupAddress -> savedPickupAddress
                                            selectedOriginLabel.contains("양산") -> "경남 $selectedOriginLabel"
                                            else -> "부산 $selectedOriginLabel"
                                        }
                                        onBookWithEstimate(
                                            formattedOrigin,
                                            targetHospital,
                                            selectedTrimType,
                                            selectedWaitingPackage
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(42.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F766E))
                            ) {
                                Text(
                                    text = if (selectedHospital != null) "이 조건으로 바로 예약하기 ➔" else "동물병원 선택하고 견적 확인하기",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showHospitalPicker) {
        val filtered = remember(hospitals, hospitalQuery) {
            val q = hospitalQuery.trim()
            if (q.isEmpty()) hospitals
            else hospitals.filter {
                it.name.contains(q, ignoreCase = true) ||
                    it.region.contains(q, ignoreCase = true) ||
                    it.address.contains(q, ignoreCase = true)
            }
        }
        AlertDialog(
            onDismissRequest = { showHospitalPicker = false },
            title = {
                Text("방문할 동물병원 선택", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = hospitalQuery,
                        onValueChange = { hospitalQuery = it },
                        placeholder = { Text("병원명 또는 구/동 검색 (예: 해운대, 24시)", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filtered.take(80), key = { "${it.name}_${it.address}" }) { h ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFF8FAFC),
                                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedHospital = h
                                        showHospitalPicker = false
                                    }
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            h.name,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = Color(0xFF0F172A),
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (h.type.contains("24시") || h.name.contains("24시")) {
                                            Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFFFEE2E2)) {
                                                Text("24시", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626), modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                                            }
                                        }
                                    }
                                    Text(
                                        "${h.region} · ${h.address}",
                                        fontSize = 10.5.sp,
                                        color = Color(0xFF64748B),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHospitalPicker = false }) {
                    Text("닫기")
                }
            }
        )
    }
}
